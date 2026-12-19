package ru.volna;

import android.media.*;
import android.os.*;

/** A short stereo check or an RMS meter. Microphone samples never leave the worker. */
final class AudioProbe {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private volatile int generation;
    private Thread worker;
    static short[] tone(int channel){
        final int rate=44100,n=rate*3/4;
        short[] pcm=new short[n*2];
        for(int i=0;i<n;i++){
            double fade=Math.min(1,Math.min(i,n-1-i)/900.0);
            pcm[i*2+channel]=(short)(3000*fade*Math.sin(2*Math.PI*440*i/rate));
        }
        return pcm;
    }
    static int level(short[] pcm,int n){
        if(n<=0)return 0;
        double sum=0;
        for(int i=0;i<n;i++)sum+=(double)pcm[i]*pcm[i];
        double rms=Math.sqrt(sum/n)/32768;
        return AudioTuning.limit((int)Math.round(100+20*Math.log10(Math.max(1e-5,rms))*100/60),0,100);
    }
    interface Report {void show(int percent,String message,boolean finished);}
    private void post(int id,Report cb,int level,String text,boolean done){
        ui.post(()->{if(id==generation)cb.show(level,text,done);});
    }
    void start(int channel,Report cb){
        stop();
        final int id=generation;
        cb.show(0,channel<0?"Говорите в микрофон…":channel==0?"Левый канал…":"Правый канал…",false);
        worker=new Thread(()->{
            try{
                if(channel<0)listen(id,cb);
                else play(id,channel,cb);
            }catch(Exception|LinkageError e){
                post(id,cb,0,channel<0?"Микрофон недоступен или занят":"Не удалось воспроизвести сигнал",true);
            }
        },"volna-audio-test");
        worker.start();
    }
    private void play(int id,int channel,Report cb)throws Exception{
        short[] data=tone(channel);
        AudioTrack track=new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(44100).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setBufferSizeInBytes(data.length*2).setTransferMode(AudioTrack.MODE_STATIC).build();
        try{
            if(track.write(data,0,data.length)!=data.length)throw new IllegalStateException();
            if(id!=generation)return;
            track.play();
            long end=SystemClock.elapsedRealtime()+1600;
            while(generation==id&&track.getPlaybackHeadPosition()<data.length/2){
                if(SystemClock.elapsedRealtime()>=end)throw new IllegalStateException();
                Thread.sleep(30);
            }
            post(id,cb,0,channel==0?"Сигнал отправлен слева":"Сигнал отправлен справа",true);
        }finally{
            try{track.stop();}catch(RuntimeException ignored){}
            track.release();
        }
    }
    private void listen(int id,Report cb)throws InterruptedException{
        int size=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
        if(size<=0)throw new IllegalStateException();
        AudioRecord in=new AudioRecord(MediaRecorder.AudioSource.MIC,16000,AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,Math.max(4096,size*2));
        try{
            if(id!=generation)return;
            in.startRecording();
            if(in.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException();
            short[] data=new short[1280];int peak=0;
            long end=SystemClock.elapsedRealtime()+5000,last=0;
            while(id==generation&&SystemClock.elapsedRealtime()<end){
                int n=in.read(data,0,data.length,AudioRecord.READ_NON_BLOCKING);
                if(n<0)throw new IllegalStateException();
                if(n==0){Thread.sleep(20);continue;}
                int l=level(data,n);peak=Math.max(l,peak);
                long now=SystemClock.elapsedRealtime();if(now-last<80)continue;last=now;
                post(id,cb,l,"Микрофон • "+Math.max(1,(end-SystemClock.elapsedRealtime()+999)/1000)+" с",false);
            }
            post(id,cb,peak,peak>0?"Обнаружен сигнал":"Сигнал ниже −60 дБ или микрофон отключён",true);
        }finally{
            try{in.stop();}catch(RuntimeException ignored){}
            in.release();
        }
    }
    void stop(){generation++;if(worker!=null){worker.interrupt();worker=null;}ui.removeCallbacksAndMessages(null);}
}
