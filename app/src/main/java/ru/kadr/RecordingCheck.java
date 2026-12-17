package ru.kadr;

import android.graphics.Bitmap;
import android.media.*;
import android.os.Build;
import java.io.*;

/** Lightweight structural checks. An audio track can still contain silence. */
final class RecordingCheck {
    private static long duration(MediaFormat f) {
        return f.containsKey(MediaFormat.KEY_DURATION) ? f.getLong(MediaFormat.KEY_DURATION) : -1;
    }

    static String warning(long videoUs,long soundUs,boolean requested,boolean frames) {
        if(videoUs<=0 || !frames)return "Не удалось проверить кадры MP4";
        if(requested && soundUs<=0)return "Нет звуковой дорожки";
        if(soundUs>0 && Math.abs(videoUs-soundUs)>300000)
            return "Длительность звука отличается на "+(Math.abs(videoUs-soundUs)/1000)+" мс";
        return "";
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

    static String inspect(File file,boolean sound){
        try{
            long video=-1,audio=-1;
            MediaExtractor e=new MediaExtractor();
            try{
                e.setDataSource(file.getPath());
                for(int i=0;i<e.getTrackCount();i++){
                    MediaFormat f=e.getTrackFormat(i);
                    String type=f.getString(MediaFormat.KEY_MIME);
                    if(type.startsWith("video/"))video=duration(f);
                    if(type.startsWith("audio/"))audio=duration(f);
                }
            }finally{e.release();}
            if(video<=0)return warning(video,audio,sound,false);
            MediaMetadataRetriever r=new MediaMetadataRetriever();
            try{
                r.setDataSource(file.getPath());
                for(long t:new long[]{0,Math.max(0,video-50000)}){
                    Bitmap b=Build.VERSION.SDK_INT>=27
                        ?r.getScaledFrameAtTime(t,MediaMetadataRetriever.OPTION_CLOSEST,160,160)
                        :r.getFrameAtTime(t,MediaMetadataRetriever.OPTION_CLOSEST);
                    if(b==null)return warning(video,audio,sound,false);
                    b.recycle();
                }
            }finally{r.release();}
            return warning(video,audio,sound,true);
        }catch(Exception | OutOfMemoryError failure){return "Проверка MP4 не завершена";}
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
