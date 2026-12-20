package ru.kadr;
import android.media.*;
import android.media.projection.MediaProjection;
import java.io.*;
import java.nio.*;
class Mix extends Thread {
    final File pcm;
    AudioRecord system,microphone;
    volatile boolean done,failed;
    private static final class Segment {
        final long origin;
        Segment(long startMs,long elapsed){origin=startMs-elapsed;}
    }
    private volatile Segment segment;
    private int firstDelayMs;
    void resumeAt(long startMs,long elapsed){segment=new Segment(startMs,elapsed);}
    void begin(long startMs){resumeAt(startMs,0);start();}
    Mix(MediaProjection token,boolean mic,File dir)throws Exception{
        pcm=File.createTempFile("mix-",".pcm",dir);
        AudioFormat fmt=new AudioFormat.Builder().setSampleRate(44100).setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
        try{
            system=new AudioRecord.Builder().setAudioFormat(fmt).setAudioPlaybackCaptureConfig(
                new AudioPlaybackCaptureConfiguration.Builder(token).addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME).addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build()).build();

            if(mic){
                microphone=new AudioRecord.Builder().setAudioFormat(fmt).setAudioSource(MediaRecorder.AudioSource.MIC).build();

            }
        }catch(Exception e){release();pcm.delete();throw e;}
    }
    void release(){
        if(system!=null)try{system.release();}catch(RuntimeException ignored){}
        if(microphone!=null)try{microphone.release();}catch(RuntimeException ignored){}
    }
    static int combine(short[] system,int count,short[] microphone,int available,ByteBuffer bytes){
        bytes.clear();
        for(int i=0;i<count;i++)bytes.putShort(i<available?(short)((system[i]+microphone[i])/2):system[i]);
        return bytes.position();
    }
    public void run(){
        short[] a=new short[882],b=new short[882];
        ByteBuffer bytes=ByteBuffer.allocate(1764).order(ByteOrder.LITTLE_ENDIAN);
        try(OutputStream out=new BufferedOutputStream(new FileOutputStream(pcm))){
            system.startRecording();
            if(microphone!=null)microphone.startRecording();
            Segment previous=null;
            long written=0;
            int skip=0;
            while(!done){
                Segment current=segment;
                boolean paused=Capture.paused;
                int n=system.read(a,0,a.length);
                if(done)break;
                if(n<=0)throw new IOException();
                long videoMs=android.os.SystemClock.elapsedRealtime()-current.origin;
                int m=microphone==null?0:microphone.read(b,0,n,AudioRecord.READ_NON_BLOCKING);
                if(m<0)throw new IOException();
                if(!done&&!paused&&!Capture.paused&&current==segment){
                    if(previous==null)firstDelayMs=RecordingCheck.delayMs(videoMs*1000,n);
                    else if(previous!=current){
                        int adjustment=RecordingCheck.resumeCorrection(videoMs,written,firstDelayMs,n);
                        skip=Math.max(0,-adjustment);
                        if(adjustment>0){
                            java.util.Arrays.fill(bytes.array(),(byte)0);
                            while(adjustment>0){
                                int amount=Math.min(adjustment,a.length);
                                out.write(bytes.array(),0,amount*2);written+=amount;adjustment-=amount;
                            }
                        }
                    }
                    previous=current;
                    int length=combine(a,n,b,m,bytes);
                    int drop=Math.min(skip,n);
                    out.write(bytes.array(),drop*2,length-drop*2);skip-=drop;written+=n-drop;
                }
            }
        }catch(Exception e){failed=true;}finally{release();}
    }
    void merge(File src,File dest)throws Exception{
        join(3000);
        if(isAlive()||failed||pcm.length()==0)throw new IOException();
        String filter=RecordingCheck.filter(pcm.length(),RecordingCheck.videoDuration(src),firstDelayMs);
        Studio.ff("-i",src.getPath(),"-f","s16le","-ar","44100","-ac","1","-i",pcm.getPath(),"-af",filter,"-c:v","copy","-c:a","aac",dest.getPath());
    }
}
