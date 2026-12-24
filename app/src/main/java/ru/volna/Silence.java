package ru.volna;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;
import java.io.IOException;

/** Optional second decoder for local spoken audio. No output capture or microphone. */
final class Silence {
    static final int MIN_MS=1600, PAD=240;
    static final class Detector {
        long began=-1,end=-1;
        final ArrayList<long[]> spans=new ArrayList<>();
        void sample(long from,long until,boolean silent){
            if(from<0||until<=from)return;
            if(end>=0&&(from<end-40||from>end+50))began=-1;
            if(silent){
                if(began<0)began=from;
            }else{
                if(began>=0&&end-began>=MIN_MS)spans.add(new long[]{began+PAD,end-PAD});
                began=-1;
            }
            end=until;
        }
        void finish(){if(began>=0)sample(end,end+1,false);}
        static boolean quiet(ByteBuffer pcm){
            while(pcm.remaining()>=2)if(Math.abs((int)pcm.getShort())>100)return false;
            return true;
        }
    }
    final Player p;
    final String key;
    volatile long position;
    volatile boolean closed;
    volatile long generation;
    volatile List<long[]> skips=Collections.emptyList();
    volatile boolean failed;
    long jumped=-1,lastPosition=-1;
    Future<?> job;
    static final ExecutorService executor=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"Atlas spoken audio");t.setDaemon(true);return t;});
    Silence(Player player){
        p=player;key="spoken.skip."+Playlist.token(p.uri.toString());
    }
    boolean enabled(){return p.prefs().getBoolean(key,false);}
    boolean local(){return "file".equalsIgnoreCase(p.uri.getScheme())||"content".equalsIgnoreCase(p.uri.getScheme());}
    void option(){
        if(!local()){p.hint("Скачайте выпуск и откройте локальную аудиозапись");return;}
        boolean on=enabled();
        new ru.tools.FieldDialog(p).setTitle("Паузы в подкасте")
          .setMessage("Для этой записи пропускать тишину от 1,6 с, оставляя короткие паузы. Локальный анализ увеличивает нагрузку. Музыка и другие записи не изменятся.")
          .setNegativeButton("Отмена",null).setPositiveButton(on?"Выключить":"Включить",(d,n)->{
              p.prefs().edit().putBoolean(key,!on).apply();
              stop();failed=false;
              p.hint(on?"Пропуск выключен":"Включено для этой записи");
          }).show();
    }
    private long bookmark=-1;
    void seekBookmark(long mark){
        bookmark=mark;
        p.player.setTime(mark);
    }
    static boolean preserves(long mark,long pos){
        return mark>=0&&pos>=mark-750&&pos<=mark+2500;
    }
    void tick(long pos,boolean playing){
        if(!playing||pos<0||!p.music||p.live||p.hidden||p.dragging||p.cast.connected()||!p.player.isSeekable()||p.kids()||failed||!local()||!enabled())return;
        position=pos;
        if(job!=null&&job.isDone()&&pos<lastPosition-2000)stop();
        lastPosition=pos;
        if(job==null){
            long serial=++generation;
            closed=false;
            job=executor.submit(()->{
                try{scan(p.getApplicationContext(),p.uri,serial);}
                catch(Exception e){
                    if(!cancelled())p.handler.post(()->{
                        if(serial==generation&&!closed&&!p.isDestroyed()){failed=true;p.hint("Анализ пауз недоступен для этого формата");}
                    });
                }
            });
        }
        if(pos<jumped-3000||pos>jumped+500)jumped=-1;
        // Bookmarks refer to source media time, independent of playback speed.
        if(preserves(bookmark,pos))return;
        if(pos>bookmark+2500)bookmark=-1;
        long target=target(skips,pos);
        if(target>pos+200&&target!=jumped){jumped=target;p.player.setTime(target);}
    }
    static long target(List<long[]> spans,long pos){
        for(long[] pair:spans)if(pos>=pair[0]&&pos<pair[1])return pair[1];
        return pos;
    }
    void stop(){
        generation++;closed=true;
        if(job!=null)job.cancel(true);
        job=null;skips=Collections.emptyList();jumped=-1;bookmark=-1;
    }
    boolean cancelled(){return closed||Thread.currentThread().isInterrupted();}
    private void scan(Context c,Uri uri,long serial)throws Exception{
        MediaExtractor src=new MediaExtractor();
        MediaCodec codec=null;
        try{
            src.setDataSource(c,uri,null);
            MediaFormat format=null;
            for(int i=0;i<src.getTrackCount();i++){
                MediaFormat f=src.getTrackFormat(i);
                if(f.getString(MediaFormat.KEY_MIME).startsWith("audio/")){format=f;src.selectTrack(i);break;}
            }
            if(format==null||cancelled())throw new IOException();
            codec=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            codec.configure(format,null,null,0);codec.start();
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            long head=position;
            src.seekTo(head*1000,MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            int hz=format.getInteger(MediaFormat.KEY_SAMPLE_RATE),channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            boolean ended=false;Detector detector=new Detector();
            int stale=0;
            while(generation==serial&&!cancelled()){
                long pos=position;
                if(pos>head+40000||pos<head-36000){
                    src.seekTo(pos*1000,MediaExtractor.SEEK_TO_PREVIOUS_SYNC);codec.flush();
                    detector=new Detector();head=pos;ended=false;skips=Collections.emptyList();
                }
                if(head>pos+30000){Thread.sleep(450);continue;}
                if(!ended){
                    int input=codec.dequeueInputBuffer(5000);
                    if(input>=0){
                        ByteBuffer block=codec.getInputBuffer(input);block.clear();
                        int size=src.readSampleData(block,0);
                        if(size<0){ended=true;codec.queueInputBuffer(input,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);}
                        else{
                            codec.queueInputBuffer(input,0,size,src.getSampleTime(),0);src.advance();
                        }
                    }
                }
                int output=codec.dequeueOutputBuffer(info,5000);
                if(output==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    MediaFormat f=codec.getOutputFormat();
                    hz=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);channels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    if(f.containsKey(MediaFormat.KEY_PCM_ENCODING)&&f.getInteger(MediaFormat.KEY_PCM_ENCODING)!=AudioFormat.ENCODING_PCM_16BIT)throw new IOException();
                }
                if(output<0){if(++stale>900)throw new IOException();continue;}
                stale=0;
                boolean last=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
                int before=detector.spans.size();
                if(info.size>0&&hz>0&&channels>0){
                    ByteBuffer pcm=codec.getOutputBuffer(output).order(ByteOrder.LITTLE_ENDIAN);
                    long start=info.presentationTimeUs/1000;
                    head=start+info.size*1000L/(2L*hz*channels);
                    detector.sample(start,head,Detector.quiet(pcm));
                }
                codec.releaseOutputBuffer(output,false);
                if(last)detector.finish();
                if(before!=detector.spans.size()&&generation==serial&&!cancelled()){
                    detector.spans.removeIf(pair->pair[1]<pos-5000);
                    skips=new ArrayList<>(detector.spans);
                }
                if(last)return;
            }
        }finally{
            try{if(codec!=null)codec.release();}finally{src.release();}
        }
    }
}
