package ru.atlas.one;

import android.media.*;
import android.media.projection.MediaProjection;
import android.os.Build;
import java.io.*;

/** PCM of playback explicitly allowed by Android. Never selects a microphone. */
final class PlaybackPipe {
    static final int RATE=24000, MAX=19200;
    private PlaybackPipe(){}
    static AudioRecord capture(MediaProjection projection){
        if(Build.VERSION.SDK_INT<29)return null;
        AudioRecord record=null;
        try{
            AudioPlaybackCaptureConfiguration config=new AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME).build();
            AudioFormat fmt=new AudioFormat.Builder().setSampleRate(RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build();
            record=new AudioRecord.Builder().setAudioPlaybackCaptureConfig(config)
                .setAudioFormat(fmt).setBufferSizeInBytes(Math.max(MAX,AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT))).build();
            record.startRecording();
            if(record.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING)return record;
        }catch(RuntimeException ignored){}
        if(record!=null)record.release();
        return null;
    }
    static AudioTrack player(){
        AudioTrack track=null;
        try{
            AudioFormat fmt=new AudioFormat.Builder().setSampleRate(RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build();
            int min=AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
            track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).build()).setAudioFormat(fmt).setBufferSizeInBytes(Math.max(min,MAX)).build();
            track.play();return track;
        }catch(RuntimeException e){if(track!=null)track.release();return null;}
    }
    static int read(DataInputStream in,byte[] buffer)throws IOException{
        int size=in.readUnsignedShort();
        if(size>buffer.length||(size&1)!=0)throw new IOException("Неверный блок звука");
        in.readFully(buffer,0,size);return size;
    }
    static int quality(int q,long elapsed,int fps,int max){
        if(elapsed>1000/fps)return Math.max(38,q-5);
        if(elapsed<650/fps)return Math.min(max,q+1);
        return q;
    }
}
