package ru.volna;

import android.media.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Adaptive onset detector. Audio stays inside the read loop. */
final class BeatMeter {
    boolean alternate;
    private int calibration;
    private double noise,mean=0.016;
    void calibrate(){calibration=16000;noise=0;}
    private long last=-1000;
    boolean update(short[] data,int length,long time){
        if(length<=0)return false;
        double sum=0;
        for(int i=0;i<length;i++)sum+=(double)data[i]*data[i];
        double rms=Math.sqrt(sum/length)/32768;
        if(calibration>0){
            noise+=rms*Math.min(calibration,length)/16000;
            calibration-=length;mean=noise;
            return false;
        }
        boolean hit=rms>Math.max(Math.max(.016,noise*1.45),mean*1.7)&&time-last>=275;
        mean+=.1*(rms-mean);if(hit)last=time;
        return hit;
    }
    void listen(AtomicBoolean live,Runnable beat){
        if(!live.get())return;
        final int mono=AudioFormat.CHANNEL_IN_MONO,pcm=AudioFormat.ENCODING_PCM_16BIT;
        int min=AudioRecord.getMinBufferSize(16000,mono,pcm);
        if(min<=0)throw new IllegalStateException();
        AudioRecord audio=new AudioRecord(MediaRecorder.AudioSource.MIC,16000,mono,pcm,Math.max(4096,min*2));
        try{
            if(audio.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException();
            if(!live.get())return;
            audio.startRecording();
            if(audio.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException();
            calibrate();short[] samples=new short[640];
            while(live.get()&&!Thread.currentThread().isInterrupted()){
                int size=audio.read(samples,0,samples.length,AudioRecord.READ_NON_BLOCKING);
                if(!live.get())break;
                if(size==0){android.os.SystemClock.sleep(10);continue;}
                if(size<0)throw new IllegalStateException();
                if(update(samples,size,android.os.SystemClock.elapsedRealtime())&&live.get())beat.run();
            }
        }finally{
            try{if(audio.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING)audio.stop();}
            finally{audio.release();}
        }
    }
}
