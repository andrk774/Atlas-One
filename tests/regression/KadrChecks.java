package ru.kadr;
import org.junit.*;
import static org.junit.Assert.*;
import android.app.*;
import android.os.*;
import android.view.*;
import android.content.*;
import android.media.MediaRecorder;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.*;
import java.util.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=29) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class KadrChecks {
 public static class Host extends Main {
  Intent call;
  @Override public ComponentName startForegroundService(Intent i){call=i;return i.getComponent();}
  Intent start(){call=null;onActivityResult(5,RESULT_OK,new Intent());assertNotNull(call);return call;}
 }
 Host h;Capture s;org.robolectric.android.controller.ActivityController<Host> c;
 @Before public void setup(){c=Robolectric.buildActivity(Host.class).setup();h=c.get();s=Robolectric.buildService(Capture.class).create().get();}
 @After public void end(){if(c!=null)c.close();}
 @Test @Config(sdk=28) public void legacy(){assertFalse(h.internal.isEnabled());}
 @Test public void internal(){assertTrue(h.internal.isEnabled());h.internal.setChecked(true);h.mic.setChecked(true);Intent i=h.start();assertTrue(i.getBooleanExtra("internal",false));assertTrue(i.getBooleanExtra("mic",false));}
 @Test public void mix(){ByteBuffer out=ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN);assertEquals(10,Mix.combine(new short[]{32767,-32768,10,700,30},5,new short[]{32767,-32768,-10,200},4,out));out.flip();short[] samples=new short[5];out.asShortBuffer().get(samples);assertArrayEquals(new short[]{32767,-32768,0,450,30},samples);assertEquals(0,Mix.combine(null,0,null,0,out));}
 @Test public void front(){h.front.setChecked(true);assertTrue(h.start().getBooleanExtra("front",false));Layers l=new Layers(s);try{l.front();assertNotNull(l.preview.getSurfaceTextureListener());assertEquals(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,l.params(100).type);}finally{l.close();}}
 @Test public void highRes(){Display d=h.getWindowManager().getDefaultDisplay();Shadows.shadowOf(d).setRealWidth(2160);Shadows.shadowOf(d).setRealHeight(3840);for(int k=3;k<=4;k++){h.settings.edit().putInt("size",k).commit();Intent i=h.start();assertEquals(k==3?1440:2160,i.getIntExtra("width",-1));assertEquals(k==3?2560:3840,i.getIntExtra("height",-1));}}
 @Test public void codec(){assertEquals(MediaRecorder.VideoEncoder.H264,s.videoCodec());h.settings.edit().putBoolean("hevc",true).commit();assertEquals(MediaRecorder.VideoEncoder.HEVC,s.videoCodec());}
 @Test public void ink()throws Exception{
  Layers l=new Layers(s);
  try{l.draw();View v=l.ink;var pressed=v.getClass().getDeclaredField("pressed");var path=v.getClass().getDeclaredField("path");pressed.setAccessible(true);path.setAccessible(true);
   for(int a:new int[]{0,2,1}){MotionEvent e=MotionEvent.obtain(100,120,a,20+30*a,80,0);assertTrue(v.onTouchEvent(e));e.recycle();assertEquals(a!=1,pressed.getBoolean(v));}
   assertFalse(((android.graphics.Path)path.get(v)).isEmpty());l.draw();assertNull(l.ink);
  }finally{l.close();}
 }
 @Test public void parameters()throws Exception{
  File second=File.createTempFile("second",".mp4");assertEquals(0,Studio.parameters(1,"",second).length);assertEquals(2,Studio.parameters(0,"0.5 2",null).length);assertEquals(4,Studio.parameters(2,"0 0 2 2",null).length);assertEquals(1,Studio.parameters(3,"0",null).length);
  for(String x:new String[]{"1:","0:1","0:1 0","0:-1 2","2:0 0 0 1","2:0 0 1.5 2","3:1 2","3:NaN","9:1"}){try{Studio.parameters(x.charAt(0)-48,x.substring(2),null);fail(x);}catch(IOException expected){}}
 }
 @Test public void rtmp(){h.studio.stream="rtmp://localhost/stream";h.front.setChecked(true);h.mic.setChecked(true);h.internal.setChecked(true);Intent i=h.start();assertEquals("rtmp://localhost/stream",i.getStringExtra("stream"));for(String key:List.of("mic","internal","front"))assertFalse(i.getBooleanExtra(key,true));assertNull(h.studio.stream);}
 @Test public void bubble(){for(int k=0;k<3;k++){h.settings.edit().putInt("style",k).commit();s.showBubble();assertNotNull(s.floating);assertEquals((int)(new int[]{54,44,64}[k]*s.getResources().getDisplayMetrics().density),s.floating.getLayoutParams().width);s.wm.removeView(s.floating);s.floating=null;}}
 @Test public void trial(){h.timeline.test=true;h.onActivityResult(5,Activity.RESULT_CANCELED,null);assertNull(h.call);assertFalse(h.timeline.test);h.timeline.test=true;assertTrue(h.start().getBooleanExtra("test",false));assertFalse(h.start().getBooleanExtra("test",true));}
 @Test public void clean(){h.clean.setChecked(true);h.front.setChecked(true);h.bubble.setChecked(true);Intent i=h.start();assertTrue(i.getBooleanExtra("clean",false));for(String k:List.of("front","bubble"))assertFalse(i.getBooleanExtra(k,true));}
}
