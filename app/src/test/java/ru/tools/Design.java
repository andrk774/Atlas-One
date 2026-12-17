package ru.tools;
import org.junit.*;
import static org.junit.Assert.*;
import android.app.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.robolectric.*;
import org.robolectric.shadows.*;
import org.robolectric.annotation.*;
import org.junit.runner.RunWith;
import java.time.Duration;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class Design {
 Activity a;
 org.robolectric.android.controller.ActivityController<Activity> c;
 @Before public void setup(){c=Robolectric.buildActivity(Activity.class).setup();a=c.get();}
 @After public void done(){c.close();}
 Hub make(){return new Hub(a,"А|Б|В|Г","A|B|C|D",()->{},()->{},()->{},()->{});}
 void width(int columns){
  Hub h=make();h.show();Dialog d=ShadowDialog.getLatestDialog();
  try{
   FrameLayout f=d.findViewById(android.R.id.content);
   ScrollView sv=(ScrollView)f.getChildAt(0);LinearLayout grid=(LinearLayout)sv.getChildAt(0);
   assertEquals(12/columns+1,grid.getChildCount());
   for(int i=0;i<12/columns;i++)assertEquals(columns,((LinearLayout)grid.getChildAt(i)).getChildCount());
   assertTrue(d.getWindow().getAttributes().width<=a.getResources().getDisplayMetrics().widthPixels);
   grid.getChildAt(grid.getChildCount()-1).performClick();assertFalse(d.isShowing());
  }finally{d.dismiss();}
 }
 @Test @Config(qualifiers="w360dp-h720dp")public void phone(){width(2);}
 @Test @Config(qualifiers="w700dp-h960dp")public void tablet(){width(3);}
 @Test @Config(qualifiers="w960dp-h720dp")public void large(){width(4);}
 @Test public void styleMenu(){
  int[] choice={-1};StudioUI.menu(a,"Тест",new String[]{"Раз","Два"},i->choice[0]=i);
  AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
  assertTrue(d.isShowing()); ListView l=d.getListView();
  TextView row=(TextView)l.getAdapter().getView(1,null,l);
  assertEquals("Два",row.getText());assertEquals(Fields.INK,row.getCurrentTextColor());
  l.performItemClick(row,1,1);assertEquals(1,choice[0]);d.dismiss();
 }
 @Test public void animationAndEconomy(){
  ShadowPowerManager power=Shadows.shadowOf(a.getSystemService(PowerManager.class));power.setIsPowerSaveMode(false);
  View v=new View(a);a.setContentView(v);StudioUI.reveal(v);
  assertEquals(.4f,v.getAlpha(),.01);assertTrue(v.getTranslationY()>0);
  Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(450));
  assertEquals(1,v.getAlpha(),.01);assertEquals(0,v.getTranslationY(),.01);
  power.setIsPowerSaveMode(true);v.setAlpha(.1f);v.setTranslationY(100);StudioUI.reveal(v);
  assertEquals(1,v.getAlpha(),.01);assertEquals(0,v.getTranslationY(),.01);assertTrue(make().eco);
 }
 @Test public void biometricLifecycle(){
  Guard g=(Guard)a.getApplication();Hub.prefs(a).edit().putBoolean("lock",true).commit();
  g.onActivityStarted(a);assertEquals(View.INVISIBLE,a.findViewById(android.R.id.content).getVisibility());
  assertTrue((a.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
  CancellationSignal signal=g.asking.get(a);assertNotNull(signal);
  g.onActivityStarted(a);assertSame(signal,g.asking.get(a));
  g.onActivityStopped(a);assertTrue(signal.isCanceled());assertFalse(g.asking.containsKey(a));
 }
}
