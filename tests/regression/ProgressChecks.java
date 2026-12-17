package ru.atlas;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import android.os.*;
import android.view.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.time.Duration;
import java.util.concurrent.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk={28,35}) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class ProgressChecks{
 void waitFor(FilesActivity h)throws Exception{
  for(int k=0;k<300&&h.worker!=null;k++){Thread.sleep(10);Shadows.shadowOf(Looper.getMainLooper()).idle();}
  assertNull(h.worker);
 }
 @Test public void accessibilityAndCompletion()throws Exception{
  try(var c=Robolectric.buildActivity(FilesActivity.class).setup()){
   FilesActivity h=c.get();waitFor(h);
   int access=h.main.getImportantForAccessibility(),focus=h.main.getDescendantFocusability();
   CountDownLatch finish=new CountDownLatch(1);int[] count={0};
   h.task("Проверка",()->{if(!finish.await(8,TimeUnit.SECONDS))throw new IllegalStateException();return 5;},x->count[0]+=x,false);
   try{
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(420));
    assertTrue(h.loading.isShowing());assertNull(h.loading.pause);assertNull(h.loading.cancel);
    assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,h.main.getImportantForAccessibility());
    assertEquals(ViewGroup.FOCUS_BLOCK_DESCENDANTS,h.main.getDescendantFocusability());
   }finally{finish.countDown();}
   waitFor(h);assertNull(h.loading);assertEquals(5,count[0]);
   assertEquals(access,h.main.getImportantForAccessibility());assertEquals(focus,h.main.getDescendantFocusability());
   h.task("Быстро",()->2,x->count[0]+=x);waitFor(h);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
   assertNull(h.loading);assertEquals(7,count[0]);
  }
 }
}
