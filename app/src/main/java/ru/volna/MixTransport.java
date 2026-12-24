package ru.volna;

import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;
import static ru.volna.MixState.*;

/** Files remain private to this foreground console. One serial worker owns codecs, files and AudioTrack. */
final class MixTransport {
    static final class Sources implements Closeable {
        final RandomAccessFile[] src=new RandomAccessFile[N];
        final short[][] inputs=new short[N][];
        final byte[] block=new byte[BLOCK*4];
        final ShortBuffer pcm=ByteBuffer.wrap(block).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        Sources(File[] files,long pos)throws IOException{
            try{
                for(int i=0;i<N;i++)if(files[i]!=null){
                    src[i]=new RandomAccessFile(files[i],"r");src[i].seek(pos*4);
                    inputs[i]=new short[BLOCK*2];
                }
            }catch(IOException e){close();throw e;}
        }
        void read(int frames)throws IOException{
            for(int i=0;i<N;i++)if(src[i]!=null){
                int read=0;
                while(read<frames*4){
                    int n=src[i].read(block,read,frames*4-read);
                    if(n<=0)break;
                    read+=n;
                }
                Arrays.fill(block,read,frames*4,(byte)0);
                pcm.clear();pcm.get(inputs[i],0,frames*2);
            }
        }
        public void close(){
            for(RandomAccessFile f:src)if(f!=null)try{f.close();}catch(IOException ignored){}
        }
    }
    static byte[] wav(long frames)throws IOException{
        if(frames<=0||frames>(0xffffffffL-36)/4)throw new IOException("WAV превышает 4 ГиБ");
        int bytes=(int)(frames*4);
        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0x46464952).putInt(bytes+36).putInt(0x45564157).putInt(0x20746d66).putInt(16)
            .putShort((short)1).putShort((short)2).putInt(RATE).putInt(RATE*4).putShort((short)4)
            .putShort((short)16).putInt(0x61746164).putInt(bytes).array();
    }
    final ProMixer owner;
    final AudioManager audio;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final File[] files=new File[N];
    final long[] lengths=new long[N];
    final File dir;
    final Handler ui=new Handler(Looper.getMainLooper());
    volatile MixState snapshot;
    volatile MixEngine engine;
    volatile long cursor;
    volatile int epoch;
    volatile boolean mic,repeat,disposed;
    volatile String routed="";
    volatile float micLevel;
    AudioDeviceInfo device;
    boolean playing,busy;
    AudioFocusRequest focus;
    MixTransport(ProMixer host){
        owner=host;audio=owner.getSystemService(AudioManager.class);
        dir=new File(owner.getCacheDir(),"mixer-"+UUID.randomUUID());
        worker.execute(()->{
            File[] old=dir.getParentFile().listFiles(f->f.isDirectory()&&f.getName().startsWith("mixer-")&&
                    f.lastModified()<System.currentTimeMillis()-86400000L);
            if(old!=null)for(File f:old)clean(f);
        });
    }
    static void clean(File dir){
        File[] list=dir.listFiles();
        if(list!=null)for(File f:list)if(f.getName().matches("(source-|play-).*\\.(bin|pcm)"))f.delete();
        dir.delete();
    }
    long length(){long n=0;for(long l:lengths)n=Math.max(l,n);return n;}
    void stop(){
        epoch++;playing=false;micLevel=0;engine=null;routed="";
        if(focus!=null){audio.abandonAudioFocusRequest(focus);focus=null;}
    }
    void close(){
        stop();disposed=true;mic=false;ui.removeCallbacksAndMessages(null);
        worker.execute(()->clean(dir));worker.shutdown();
    }
    void remove(int slot){
        if(busy)return;
        stop();File old=files[slot];files[slot]=null;lengths[slot]=0;cursor=0;
        if(old!=null)worker.execute(old::delete);
    }
    void load(List<Uri> uris,int first,long cap){
        if(busy||uris.isEmpty())return;
        stop();busy=true;owner.update();
        worker.execute(()->{
            ArrayList<File> next=new ArrayList<>();String message=null;
            try{
                long used=0;
                for(int i=0;i<N;i++)if(i<first||i>=first+uris.size())used+=lengths[i]*4;
                for(Uri u:uris){
                    if(disposed)return;
                    if(!"content".equals(u.getScheme())||first+next.size()>=N||cap-used<1048576)throw new IOException();
                    File file=LocalMedia.convert(owner,u,false,dir,cap-used);
                    next.add(file);used+=file.length();
                    if(file.length()%4!=0)throw new IOException();
                }
            }catch(Exception|LinkageError e){
                for(File f:next)f.delete();
                next.clear();message="Не удалось открыть дорожки. Проверьте формат, лимит кэша и свободное место.";
            }
            String error=message;
            ui.post(()->{
                if(disposed)return;
                busy=false;cursor=0;
                for(int i=0;i<next.size();i++){
                    int j=first+i;File old=files[j];files[j]=next.get(i);lengths[j]=files[j].length()/4;
                    if(old!=null)worker.execute(old::delete);
                }
                if(error!=null)owner.hint(error);
                owner.drawPage();
            });
        });
    }
    void play(){
        if(playing||busy||length()==0)return;
        int id=++epoch;
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes()).setOnAudioFocusChangeListener(v->{
                if(v<0&&id==epoch){stop();owner.update();}
            },ui).build();
        if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
            stop();owner.hint("Аудиовыход занят другим приложением");return;
        }
        if(cursor>=length())cursor=0;
        playing=true;
        long start=cursor;File[] tracks=files.clone();long total=length();AudioDeviceInfo target=device;
        worker.execute(()->stream(id,tracks,start,total,target,null,null));
    }
    static AudioAttributes attributes(){
        return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    }
    void export(Uri uri){
        if(busy||length()==0)return;
        stop();busy=true;int id=epoch;
        File[] tracks=files.clone();long total=length();MixState frozen=snapshot;
        // Include the speaker delay and up to 4 s of effect tails in offline renders.
        total+=frozen.out().set[DELAY]*RATE/1000;
        for(int[] a:frozen.ch)if(a[ECHO]+a[CHORUS]+a[REVERB]>0){total+=RATE*4;break;}
        long frames=total;
        worker.execute(()->stream(id,tracks,0,frames,null,uri,frozen));
    }
    float microphone(AudioRecord rec,short[] sound)throws IOException{
        int count=rec.read(sound,0,sound.length,AudioRecord.READ_NON_BLOCKING);
        if(count<0)throw new IOException();
        int peak=0;for(int i=0;i<count;i++)peak=Math.max(peak,Math.abs((int)sound[i]));
        return peak/32768f;
    }
    void stream(int id,File[] tracks,long start,long total,AudioDeviceInfo target,Uri file,MixState frozen){
        boolean render=file!=null;AudioTrack out=null;AudioRecord rec=null;
        String error=null;
        try{
            if(disposed||id!=epoch)return;
            MixEngine fx=new MixEngine();
            if(!render){
                try{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);}catch(RuntimeException ignored){}
                out=new AudioTrack.Builder().setAudioAttributes(attributes())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(Math.max(16384,2*AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT))).build();
                if(target!=null&&!out.setPreferredDevice(target))throw new IOException();
                if(disposed||id!=epoch)return;
                out.play();engine=fx;
            }
            try(Sources src=new Sources(tracks,start);
                OutputStream save=render?new BufferedOutputStream(Objects.requireNonNull(owner.getContentResolver().openOutputStream(file,"wt"))):null){
                if(render)save.write(wav(total));
                short[] output=new short[BLOCK*2],sense=new short[BLOCK*3];
                long pos=start,check=0;
                while(pos<total&&!disposed&&epoch==id){
                    if(!render&&mic&&rec==null){
                        int size=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                        rec=new AudioRecord(MediaRecorder.AudioSource.MIC,RATE,AudioFormat.CHANNEL_IN_MONO,
                                AudioFormat.ENCODING_PCM_16BIT,Math.max(8192,size*2));
                        rec.startRecording();
                        if(rec.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException();
                    }
                    if(!mic&&rec!=null){rec.release();rec=null;}
                    int frames=(int)Math.min(BLOCK,total-pos);
                    src.read(frames);
                    float trigger=rec==null?0:microphone(rec,sense);
                    fx.mix(render?frozen:snapshot,src.inputs,frames,trigger,output,render);
                    if(render){
                        src.pcm.clear();src.pcm.put(output,0,frames*2);save.write(src.block,0,frames*4);
                    }else{
                        if(check++%20==0){
                            AudioDeviceInfo d=out.getRoutedDevice();
                            if(d!=null){
                                if(target!=null&&target.getId()!=d.getId())throw new IOException();
                                routed=d.getProductName().toString();
                            }
                        }
                        int off=0;
                        while(off<frames*2&&id==epoch){
                            int n=out.write(output,off,frames*2-off,AudioTrack.WRITE_BLOCKING);
                            if(n<=0)throw new IOException();
                            off+=n;
                        }
                        if(epoch==id){cursor=pos+frames;micLevel=trigger;}
                    }
                    pos+=frames;
                    if(!render&&repeat&&pos>=total){pos=0;for(RandomAccessFile f:src.src)if(f!=null)f.seek(0);}
                }
                if(out!=null&&epoch==id)out.stop();
            }
        }catch(Exception|LinkageError e){
            error=render?"Ошибка экспорта. Проверьте доступ и место на диске.":"Звук остановлен. Проверьте выход, файлы и разрешение микрофона.";
        }finally{
            if(rec!=null)try{rec.release();}catch(RuntimeException ignored){}
            if(out!=null)try{out.release();}catch(RuntimeException ignored){}
            if(!render)try{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DEFAULT);}catch(RuntimeException ignored){}
            String msg=error;
            ui.post(()->{
                if(disposed||id!=epoch)return;
                if(render){busy=false;owner.hint(msg==null?"Микс WAV сохранён":msg);}
                else{stop();if(msg==null)cursor=0;else owner.hint(msg);}
                owner.update();
            });
        }
    }
}
