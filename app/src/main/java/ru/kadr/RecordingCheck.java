package ru.kadr;

import android.graphics.Bitmap;
import android.media.*;
import android.os.Build;
import java.io.*;

/** Lightweight structural checks. An audio track can still contain silence. */
final class RecordingCheck {
    static final String MISSING_AUDIO="Нет звуковой дорожки";
    private static long duration(MediaFormat f) {
        return f.containsKey(MediaFormat.KEY_DURATION) ? f.getLong(MediaFormat.KEY_DURATION) : -1;
    }

    static String warning(long videoUs,long soundUs,boolean requested,boolean frames) {
        if(videoUs<=0 || !frames)return "Не удалось проверить кадры MP4";
        if(requested && soundUs<=0)return MISSING_AUDIO;
        if(soundUs>0 && Math.abs(videoUs-soundUs)>300000)
            return "Длительность звука отличается на "+(Math.abs(videoUs-soundUs)/1000)+" мс";
        return "";
    }

    // Track lengths alone cannot reveal an offset between the first samples.
    static String timing(long video,long audio,long v0,long a0,boolean requested,boolean frames){
        if(!frames||video<=0||audio<=0)return warning(video,audio,requested,frames);
        if(v0<0||a0<0)return "Не удалось проверить метки времени дорожек";
        long shift=a0-v0;
        if(Math.abs(shift)>100000)
            return "Звук начинается на "+Math.abs(shift)/1000+" мс "+(shift>0?"позже":"раньше")+" видео";
        long end=audio-video+shift;
        if(Math.abs(end)>100000)return "Конец звука отличается на "+Math.abs(end)/1000+" мс";
        return warning(video,audio,requested,frames);
    }
    static final class Pts {
        long start=-1,last=-1,back,duplicates,count;
        void add(long us){
            if(us<0)return;
            if(count==0)start=us;
            else if(us<last)back++;
            else if(us==last)duplicates++;
            last=us;count++;
        }
        String describe(String label){
            return label+" • "+count+" меток, первая и последняя "+start+" / "+last+" мкс, назад "+back+", повторы "+duplicates+"\n";
        }
    }
    static void timeline(MediaExtractor e,int track,String label,StringBuilder details)throws IOException{
        e.selectTrack(track);
        try{
            e.seekTo(0,MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            Pts pts=new Pts();
            while(e.getSampleTime()>=0){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Проверка прервана");
                pts.add(e.getSampleTime());
                if(!e.advance())break;
            }
            details.append(pts.describe(label));
            if(pts.back>0)details.append("Есть перестановки PTS. Для видео возможна переупорядоченная выдача B-кадров.\n");
        }finally{e.unselectTrack(track);}
    }
    static int delayMs(long elapsedUs,int samples){
        if(elapsedUs<=0||samples<=0)return 0;
        long delta=elapsedUs-samples*1000000L/44100;
        // Do not generate long silent sections on a stalled device.
        return delta>0&&delta<=2000000?(int)(delta/1000):0;
    }
    // At a resume boundary the first unpaused block may straddle a pause.
    // Positive means pad a gap, negative means discard overlapping samples.
    static int resumeCorrection(long videoMs,long written,int initialDelay,int samples){
        long expected=Math.max(0,videoMs-initialDelay)*44100L/1000;
        long delta=expected-written-samples;
        return Math.abs(delta)<=88200?(int)delta:0;
    }
    static String filter(long bytes,long durationUs,int delay){
        if(bytes<=0||durationUs<=0)return "anull";
        int offset=delay>0&&delay<=2000&&delay*1000L<durationUs?delay:0;
        double rate=tempo(bytes,durationUs-offset*1000L);
        String chain=rate==1?"":"atempo="+rate;
        if(offset>0)chain+=(chain.isEmpty()?"":",")+"adelay="+offset;
        return chain.isEmpty()?"anull":chain;
    }
    private static long first(MediaExtractor e,int track){
        e.selectTrack(track);
        try{
            e.seekTo(0,MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            return e.getSampleTime();
        }finally{e.unselectTrack(track);}
    }

    static long videoDuration(File file)throws IOException{
        MediaExtractor e=new MediaExtractor();
        try{
            e.setDataSource(file.getPath());
            for(int i=0;i<e.getTrackCount();i++){
                MediaFormat f=e.getTrackFormat(i);
                if(f.getString(MediaFormat.KEY_MIME).startsWith("video/"))return duration(f);
            }
            return -1;
        }finally{e.release();}
    }

    // Only used for a short trial. Read sample timestamps without allocating frame buffers.
    static String trialInfo(File file){return trialInfo(file,null);}
    static int[] budget(int w,int h,int fps,int bits,int limit){
        if(limit<=0)return new int[]{w,h,fps,bits};
        int edge=Math.max(w,h);
        int max=limit==1?1280:854;
        int rate=Math.min(fps,limit==1?24:15);
        int x=edge<=max?w:Math.max(16,w*max/edge/16*16);
        int y=edge<=max?h:Math.max(16,h*max/edge/16*16);
        return new int[]{x,y,rate,Math.min(bits,limit==1?3000000:1500000)};
    }
    static int pressure(int target,int frames,long us){
        if(us<2000000||frames<1||frames>=4096||target<=0)return -1;
        double ratio=frames*1000000.0/us/target;
        return ratio<.45?2:ratio<.8?1:0;
    }
    static String trialInfo(File file,java.util.function.BiConsumer<Integer,Long> measure){
        MediaExtractor extractor=new MediaExtractor();
        try{
            extractor.setDataSource(file.getPath());
            for(int i=0;i<extractor.getTrackCount();i++){
                MediaFormat f=extractor.getTrackFormat(i);
                if(!f.getString(MediaFormat.KEY_MIME).startsWith("video/"))continue;
                extractor.selectTrack(i);
                int frames=0;
                while(extractor.getSampleTime()>=0 && frames<4096){
                    frames++;
                    if(!extractor.advance())break;
                }
                if(measure!=null)measure.accept(frames,duration(f));
                return summary(file.length(),duration(f),frames);
            }
        }catch(Exception ignored){ /* The saved file can still be opened manually. */ }
        finally{extractor.release();}
        return summary(0,0,0);
    }
    static String summary(long bytes,long durationUs,int frames){
        if(durationUs<=0||frames<=0||frames>=4096)return "Не удалось оценить частоту кадров и размер за час.";
        double seconds=durationUs/1000000d;
        String summary=String.format(java.util.Locale.getDefault(),
                "Видео %.2f с • %d кадр. • %.1f кадр/с",seconds,frames,frames/seconds);
        if(frames<5 || seconds<1)return summary+"\nСлишком мало данных для оценки размера. Повторите с движением на экране.";
        return summary+"\nПри таком же содержимом за час около "+Math.round(bytes/1048576d*3600/seconds)+" МиБ.";
    }

    static final String UNVERIFIED="Проверка MP4 не завершена";
    static boolean verified(String message){return !UNVERIFIED.equals(message)&&!warning(0,0,false,false).equals(message);}
    static String inspect(File file,boolean sound){
        return inspect(file,sound,null);
    }
    static final class Report{
        final java.util.List<long[]> gaps=new java.util.ArrayList<>();
        final String text;
        Report(File file)throws IOException{
            MediaExtractor e=new MediaExtractor();
            try{
                e.setDataSource(file.getPath());
                for(int i=0;i<e.getTrackCount();i++){
                    MediaFormat format=e.getTrackFormat(i);
                    if(!format.getString(MediaFormat.KEY_MIME).startsWith("video/"))continue;
                    e.selectTrack(i);long previous=-1;
                    while(e.getSampleTime()>=0&&gaps.size()<2000){
                        long next=e.getSampleTime();
                        if(previous>=0&&next-previous>=250000)gaps.add(new long[]{previous/1000,(next-previous)/1000});
                        previous=Math.max(previous,next);
                        if(!e.advance())break;
                    }
                    break;
                }
            }finally{e.release();}
            text=report(file)+"\nИнтервалы между кадрами от 250 мс • "+gaps.size()+(gaps.size()==2000?"+":"")+
                "\nСтатичный экран тоже может давать редкие кадры.";
        }
    }
    static String report(File file){
        StringBuilder details=new StringBuilder();
        String warning=inspect(file,false,details);
        if(!warning.isEmpty())details.append(warning);
        return details.toString().trim();
    }
    static String offsets(long video,long audio,long v0,long a0){
        if(audio<=0)return "Без звуковой дорожки";
        if(v0<0||a0<0)return "Нет начальных меток времени";
        return String.format(java.util.Locale.getDefault(),
            "Звук относительно видео\nНачало  %+.1f мс   •   Конец  %+.1f мс",
            (a0-v0)/1000d,(audio-video+a0-v0)/1000d);
    }
    static String inspect(File file,boolean sound,StringBuilder details){
        try{
            long video=-1,audio=-1,v0=-1,a0=-1;
            MediaExtractor e=new MediaExtractor();
            try{
                e.setDataSource(file.getPath());
                for(int i=0;i<e.getTrackCount();i++){
                    MediaFormat f=e.getTrackFormat(i);
                    String type=f.getString(MediaFormat.KEY_MIME);
                    if(type.startsWith("video/")){video=duration(f);v0=first(e,i);if(details!=null)timeline(e,i,"Видео",details);}
                    if(type.startsWith("audio/")){audio=duration(f);a0=first(e,i);if(details!=null)timeline(e,i,"Аудио",details);}
                }
            }finally{e.release();}
            if(video<=0)return warning(video,audio,sound,false);
            MediaMetadataRetriever r=new MediaMetadataRetriever();
            try{
                r.setDataSource(file.getPath());
                long[] times=video>=1000000?new long[]{0,video/2,video-50000}:new long[]{0,Math.max(0,video-50000)};
                for(long t:times){
                    Bitmap b=Build.VERSION.SDK_INT>=27
                        ?r.getScaledFrameAtTime(t,MediaMetadataRetriever.OPTION_CLOSEST,160,160)
                        :r.getFrameAtTime(t,MediaMetadataRetriever.OPTION_CLOSEST);
                    if(b==null)return warning(video,audio,sound,false);
                    b.recycle();
                }
                if(details!=null){
                    details.append(times.length==3?"Проверены кадры в начале, середине и конце.\n":"Проверены начальный и конечный кадры.\n");
                    details.append(offsets(video,audio,v0,a0)).append('\n');
                    if(audio>0)details.append("Сравниваем метки дорожек. Наличие речи и совпадение с изображением проверьте при просмотре.\n");
                }
            }finally{r.release();}
            return timing(video,audio,v0,a0,sound,true);
        }catch(Exception | OutOfMemoryError failure){return UNVERIFIED;}
    }

    // Prefer the user's resolution and frame rate. Only reduce unsupported requests.
    static int[] supported(int w,int h,int fps,int bitrate,boolean hevc){
        String mime=hevc?MediaFormat.MIMETYPE_VIDEO_HEVC:MediaFormat.MIMETYPE_VIDEO_AVC;
        try{
            MediaCodecList codecs=new MediaCodecList(MediaCodecList.REGULAR_CODECS);
            for(int edge:new int[]{Math.max(w,h),3840,2560,1920,1280,854}){
                if(edge>Math.max(w,h))continue;
                int x=Math.max(16,(int)((long)w*edge/Math.max(w,h))/16*16);
                int y=Math.max(16,(int)((long)h*edge/Math.max(w,h))/16*16);
                for(int rate:new int[]{fps,30,24}){
                    if(rate>fps)continue;
                    MediaFormat f=MediaFormat.createVideoFormat(mime,x,y);
                    f.setInteger(MediaFormat.KEY_FRAME_RATE,rate);
                    f.setInteger(MediaFormat.KEY_BIT_RATE,bitrate);
                    f.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
                    f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,2);
                    if(codecs.findEncoderForFormat(f)!=null)return new int[]{x,y,rate};
                }
            }
        }catch(RuntimeException ignored){/* Vendor capabilities may be incomplete. */}
        return new int[]{w,h,fps};
    }

    // Correct small clock drift only. Leave large mismatches visible in the report.
    static double tempo(long bytes,long us){
        if(bytes<=0||us<=0)return 1;
        double ratio=(bytes/88200.0)/(us/1000000.0);
        return ratio>=0.98 && ratio<=1.02 && Math.abs(ratio-1)>0.0001 ? ratio:1;
    }
}
