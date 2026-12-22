package ru.atlas.one;

import android.media.*;
import android.media.projection.MediaProjection;
import android.os.Build;
import java.io.*;

/** PCM of playback explicitly allowed by Android. Never selects a microphone. */
final class PlaybackPipe {
    static final int RATE=24000, MAX=19200;
    static final int METADATA=-34,REQUEST_METADATA=126;
    private PlaybackPipe(){}
    static void flush(AudioTrack audio){
        if(audio!=null)try{audio.pause();audio.flush();}catch(IllegalStateException ignored){}
    }
    static final class Rate {
        private long since=-1,last=-1;
        private int count;
        String measured="ожидание";
        String sample(long now,boolean frame){
            if(since<0)since=now;
            if(frame){count++;last=now;}
            if(now-since>=1000){
                measured=count==0?"ожидание":String.format(java.util.Locale.getDefault(),"%.1f кадр/с",1000.0*count/(now-since));
                count=0;since=now;
            }
            if(last<0||now-last>=1000)measured="ожидание";
            return measured;
        }
    }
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

    /** The acknowledgement includes encoding, network, decode and display work.
     * Empty keep-alives do not count as successful video frames. */
    static final class Adaptive {
        private static final int[] EDGES={360,480,720,960}, FPS={4,5,10,15};
        private final int ceiling;
        private int level,late,early;
        int jpeg;
        Adaptive(int mode){
            ceiling=level=Math.max(1,Math.min(3,mode+1));
            jpeg=maximum();
        }
        private int maximum(){return 48+level*10;}
        int fps(){return FPS[level];}
        int edge(){return EDGES[level];}
        void sample(long elapsed){
            jpeg=quality(jpeg,elapsed,fps(),maximum());
            late=elapsed>1000/fps()?late+1:0;
            // Make sure the next frame rate is attainable before increasing it.
            early=level<ceiling&&elapsed<700/FPS[level+1]?early+1:0;
            if(late>=3&&level>0){
                level--;late=early=0;jpeg=Math.min(jpeg,maximum());
            }else if(early>=15){
                level++;late=early=0;
            }
        }
    }
}
