package org.videolan.libvlc;
/** Test-only recorder of player commands. Never compiled into the app. */
public class MediaPlayer {
 public static class Event{public int type;public Event(int type){this.type=type;}}
 public static class Equalizer{public float[] amp=new float[3];public static Equalizer create(){return new Equalizer();}public static int getBandCount(){return 3;}public boolean setAmp(int n,float x){amp[n]=x;return true;}}
 public boolean playing=true,seek=true;public long time,delay;
 public boolean setAudioDelay(long d){delay=d;return true;}
 public boolean setEqualizer(Equalizer e){return true;}
 public boolean isPlaying(){return playing;}
 public boolean isSeekable(){return seek;}
 public long setTime(long t){return time=t;}
 public long getTime(){return time;}
 public void pause(){playing=false;}
}
