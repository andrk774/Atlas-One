package ru.volna;

import android.app.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.android.controller.ActivityController;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,35,36})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class LightFlowTest {
    ActivityController<LightActivity> owner;
    LightActivity screen;
    @Before public void open(){
        owner=Robolectric.buildActivity(LightActivity.class).setup();screen=owner.get();idle();
    }
    @After public void close(){owner.pause().stop().destroy();}
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(250,TimeUnit.MILLISECONDS);}
    private AlertDialog dialog(){return (AlertDialog)ShadowDialog.getLatestDialog();}
    private void click(int index){
        idle();
        AlertDialog window=dialog();
        assertNotNull(window);assertTrue(window.isShowing());
        ListView list=window.getListView();
        assertTrue(index<list.getAdapter().getCount());
        list.performItemClick(list.getAdapter().getView(index,null,list),index,index);idle();
    }
    private EditText input(String tag){return dialog().getWindow().getDecorView().findViewWithTag(tag);}
    @Test public void addSaveReopenAndRemoveWithoutSending(){
        screen.devices.add();click(0);
        input("address").setText("203.0.113.5");dialog().getButton(-1).performClick();
        assertTrue(dialog().isShowing());assertTrue(screen.store.devices().isEmpty());
        input("address").setText("192.168.20.5");input("nickname").setText("Потолок");input("room").setText("Кабинет");
        dialog().getButton(-1).performClick();idle();assertEquals("192.168.20.5",screen.selected);
        owner.recreate();screen=owner.get();idle();
        assertEquals("Потолок",screen.store.label(screen.selected));assertEquals("Кабинет",screen.store.zone(screen.selected));
        screen.devices.manage();click(0);click(2);dialog().getButton(-1).performClick();idle();
        assertTrue(screen.store.devices().isEmpty());assertEquals("",screen.selected);assertFalse(screen.sending.get());
    }
    @Test public void previewEffectAndRestore(){
        screen.fx.performClick();click(3);assertEquals(3,screen.scene.fx);
        screen.brightness.setProgress(54);
        screen.preview(screen.scene.brightness(54));owner.recreate();screen=owner.get();idle();
        assertEquals(3,screen.scene.fx);assertEquals(54,screen.scene.level);assertFalse(screen.sending.get());
    }
    @Test public void leavingCancelsMicrophoneAndLatePermission(){
        java.util.concurrent.atomic.AtomicBoolean active=screen.live;
        active.set(true);
        owner.pause().stop();
        assertFalse(active.get());
        screen.onRequestPermissionsResult(LightActivity.MIC,new String[]{android.Manifest.permission.RECORD_AUDIO},new int[]{0});
        assertSame(active,screen.live);
        assertFalse(active.get());
        owner.restart().start().resume();
    }
    @Test public void cancelMicrophone(){
        screen.music.performClick();assertTrue(dialog().isShowing());assertFalse(screen.live.get());
        dialog().getButton(-2).performClick();idle();assertFalse(screen.live.get());
    }
    @Test public void cancelVoicePower(){
        screen.tools.text("Выключи свет");dialog().getButton(-1).performClick();idle();
        assertTrue(dialog().isShowing());assertTrue(screen.power);assertFalse(screen.sending.get());
        dialog().getButton(-2).performClick();idle();assertTrue(screen.power);
    }
    @Test public void irScreen(){
        screen.remote.performClick();assertTrue(dialog().isShowing());
        View panel=dialog().getWindow().getDecorView();
        for(int i=0;i<24;i++){
            View key=panel.findViewWithTag("ir"+i);assertNotNull(key);assertEquals(LedRemote.supported(screen),key.isEnabled());
        }
        assertFalse(screen.sending.get());
    }
    @Test public void ruleSlotsAndCancellation()throws Exception{
        screen.store.put("192.168.11.2","Комната","Стол");
        for(int i=0;i<LightJob.COUNT;i++)LightJob.create(screen,"room/Стол",false,23,i);
        try{LightJob.create(screen,"*",true,1,2);fail();}catch(IllegalStateException expected){}
        LightJob.cancel(screen,1);LightJob.create(screen,"*",true,10,5);
        assertTrue(screen.store.db.getString("daily1","").contains("10"));
        for(int i=0;i<LightJob.COUNT;i++)LightJob.cancel(screen,i);
        assertFalse(screen.store.db.contains("daily1"));
    }
}
