package ru.volna;

import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.nio.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static ru.volna.MixState.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ProMixerTest {
    @Test public void sceneRoundtripAndBounds()throws Exception{
        MixState m=new MixState();m.names[0]="Голос 🎤";m.ch[0][REVERB]=23;m.group[1]=3;
        for(int i=1;i<10;i++)m.zones.add(new Zone(i));
        m.selected=7;m.out().eq[2]=120;
        String data=m.encode();assertEquals(data,MixState.decode(data).encode());assertEquals(data,m.copy().encode());
        assertThrows(Exception.class,()->MixState.decode(data+"[]"));
        assertThrows(Exception.class,()->MixState.decode("[[[[[[[["));
        assertThrows(IOException.class,()->MixScenes.read(new ByteArrayInputStream(new byte[32769])));
        m.main[MASTER]=7;assertThrows(Exception.class,()->MixState.decode(m.encode()));
        m.main[MASTER]=-6;m.out().eq[2]=0;assertThrows(Exception.class,()->MixState.decode(m.encode()));
    }
    @Test public void allSpeakerProfiles()throws Exception{
        for(int i=0;i<15;i++){
            MixState m=new MixState();m.out().model(i);
            MixState r=MixState.decode(m.encode());assertEquals(MODELS[i],r.out().title);
            assertEquals(EQ[i]*3,r.out().eq.length);assertEquals(i>=12?100:0,r.out().set[LP]);
        }
    }
    void render(ProMixer host,String name,int width,int height)throws Exception{
        View v=host.root;
        v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        v.layout(0,0,width,height);
        if(host.full){
            host.sizeBank(host.scroll.getHeight());
            v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
            v.layout(0,0,width,height);
            assertTrue(host.expandedDesk.getChildAt(14).getBottom()<=host.scroll.getHeight());
        }
        assertTrue(host.play.getWidth()>0);assertTrue(host.scroll.getHeight()>0);
        assertTrue(host.nav.getChildAt(host.nav.getChildCount()-1).getRight()<=host.nav.getWidth());
        if(System.getenv("SCREENSHOTS")==null)return;
        Bitmap b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        try(FileOutputStream out=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),"mixer-"+name+".png"))){
            v.draw(new Canvas(b));assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
        }finally{b.recycle();}
    }
    @Test public void consoleNavigation()throws Exception{
        try(ActivityController<ProMixer> activity=Robolectric.buildActivity(ProMixer.class).setup()){
            ProMixer host=activity.get();
            for(int i=0;i<5;i++){
                host.root.findViewWithTag("mix-page"+i).performClick();assertEquals(i,host.tab);
                render(host,"page"+i,392,846);render(host,"small"+i,320,640);
            }
            host.tab=0;host.full=true;host.structure();render(host,"wide",844,390);
            host.back();assertFalse(host.full);
            host.advanced=false;host.structure();assertNotNull(host.nav.findViewWithTag("mix-page0"));assertNull(host.nav.findViewWithTag("mix-page1"));
            assertNull(host.nav.findViewWithTag("mix-page2"));assertNotNull(host.nav.findViewWithTag("mix-page3"));
            assertNotNull(host.nav.findViewWithTag("mix-page4"));
            host.transport.mic=true;activity.pause();assertFalse(host.transport.mic);
        }
    }
    @Test public void userScenesStayWithinLibrary()throws Exception{
        try(ActivityController<ProMixer> activity=Robolectric.buildActivity(ProMixer.class).setup()){
            ProMixer host=activity.get();host.page(4);
            host.scenes.put("Зал",host.mix.encode(),null);
            host.scenes.put("Улица",host.mix.encode(),"Зал");
            assertEquals(Collections.singletonList("Улица"),host.scenes.names());
            host.scenes.limit=1;host.scenes.put("Ещё",host.mix.encode(),null);
            assertEquals(1,host.scenes.names().size());
            MixState old=host.mix;host.apply(new MixState());assertSame(old,host.undo);
            assertNull(host.transport.engine);
        }
    }
    @Test public void entryFromAudioCenter(){
        try(ActivityController<Home> h=Robolectric.buildActivity(Home.class).setup()){
            Home home=h.get();home.openAudioCenter();
            home.center.root.findViewWithTag("mixer").performClick();
            assertEquals(ProMixer.class.getName(),Shadows.shadowOf(home).getNextStartedActivity().getComponent().getClassName());
        }
    }

    @Test public void libraryMergeAndEqChoices()throws Exception{
        try(ActivityController<ProMixer> activity=Robolectric.buildActivity(ProMixer.class).setup()){
            ProMixer host=activity.get();host.page(4);MixScenes library=host.scenes;
            host.mix.out().eq=bands(6);
            library.put("Голос",host.mix.encode(),null);
            Map<String,String> file=MixScenes.parseLibrary(library.book());
            assertEquals(18,MixState.decode(file.get("Голос")).out().eq.length);
            file.put("Голос",new MixState().encode());file.put("Выступление",new MixState().encode());
            library.mergeConfirmed(file,false);
            assertEquals(18,MixState.decode(MixScenes.parseLibrary(library.book()).get("Голос")).out().eq.length);
            library.mergeConfirmed(file,true);
            assertEquals(36,MixState.decode(MixScenes.parseLibrary(library.book()).get("Голос")).out().eq.length);
            assertThrows(Exception.class,()->MixScenes.parseLibrary(library.book()+"[]"));
            assertEquals(2,library.names().size());
        }
    }
    @Test @Config(sdk=26) public void androidEight(){
        try(ActivityController<ProMixer> activity=Robolectric.buildActivity(ProMixer.class).setup()){
            ProMixer h=activity.get();
            for(int i=0;i<5;i++){h.page(i);assertTrue(h.body.getChildCount()>0);}
        }
    }
    @Test public void renderThroughDocumentProvider()throws Exception{
        try(ActivityController<ProMixer> activity=Robolectric.buildActivity(ProMixer.class).setup()){
            ProMixer host=activity.get();MixTransport tr=host.transport;
            File tmp=File.createTempFile("mix-test",".pcm",host.getCacheDir());
            try(FileOutputStream target=new FileOutputStream(tmp)){target.write(new byte[3200]);}
            android.net.Uri uri=android.net.Uri.parse("content://fixture/items/test");
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            Shadows.shadowOf(host.getContentResolver()).registerOutputStream(uri,bytes);
            File[] tracks=new File[N];tracks[0]=tmp;
            tr.stream(tr.epoch,tracks,0,800,null,uri,host.mix);
            assertEquals(3244,bytes.size());assertEquals(3200,ByteBuffer.wrap(bytes.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).getInt(40));
            assertTrue(tmp.delete());
        }
    }
}
