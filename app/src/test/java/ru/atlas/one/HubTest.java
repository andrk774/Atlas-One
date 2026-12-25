package ru.atlas.one;
import android.view.*;
import android.database.sqlite.SQLiteDatabase;
import android.database.Cursor;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class HubTest {
    @Test public void dashboardOrder(){
        List<Section> a=Dashboard.order("DEVICES,DEVICES,UNKNOWN,LIGHT");
        assertEquals(18,a.size());assertEquals(Section.DEVICES,a.get(0));assertEquals(Section.LIGHT,a.get(1));
    }
    @Test public void designs()throws Exception {
        for(String name:new String[]{"Светлая","AMOLED","Тёмная"}){
            RuntimeEnvironment.getApplication().getSharedPreferences("atlas.one.launcher",0).edit().putString("theme",name).apply();
            try(org.robolectric.android.controller.ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class).setup()){
                View v=c.get().findViewById(android.R.id.content);OneTest.layout(v,390,844);
                assertNotNull(v.findViewWithTag("DEVICES"));
                OneTest.picture(v,390,844,name.startsWith("С")?"theme-light":name.startsWith("A")?"theme-black":"theme-dark");
            }
        }
    }
    @Test public void hub()throws Exception{
        try(org.robolectric.android.controller.ActivityController<Hub> c=Robolectric.buildActivity(Hub.class).setup()){
            View v=c.get().findViewById(android.R.id.content);
            OneTest.layout(v,390,900);OneTest.picture(v,390,900,"hub");
            assertTrue((c.get().getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
            assertNull(Shadows.shadowOf(c.get()).getNextStartedActivity());
        }
    }
    @Test public void peerScreen()throws Exception{
        try(org.robolectric.android.controller.ActivityController<Peer> c=Robolectric.buildActivity(Peer.class).setup()){
            View v=c.get().findViewById(android.R.id.content);
            OneTest.layout(v,390,850);OneTest.picture(v,390,850,"peer");
            assertNull(Shadows.shadowOf(c.get()).getNextStartedActivity());
        }
    }
    @Test public void invite()throws Exception{
        String tail="|12345|"+String.join("",Collections.nCopies(64,"a"))+"|"+String.join("",Collections.nCopies(48,"3"));
        assertEquals("192.168.0.2",Peer.invite("ATLAS15|192.168.0.2"+tail)[1]);
        for(String bad:new String[]{"ATLAS15|8.8.8.8"+tail,"ATLAS15|192.168.4.5|1","ATLAS15|example.com"+tail,"other|10.0.0.1"+tail}){
            try{Peer.invite(bad);fail();}catch(java.io.IOException ok){}
        }
    }
    @Test public void origin()throws Exception{
        assertEquals("https://home.example:8123",HomeLink.origin("https://home.example:8123/"));
        for(String bad:new String[]{"http://home.example","https://user@ha","https://ha/query","https://ha/?abc"}){
            try{HomeLink.origin(bad);fail();}catch(java.io.IOException ok){}
        }
    }
    @Test public void cell()throws Exception{
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            db.execSQL("CREATE TABLE \"a b\"(\"a\"\"b\" TEXT UNIQUE)");
            db.execSQL("INSERT INTO \"a b\" VALUES ('first'),('second')");
            Workbench.update(db,"a b","a\"b","1","new value");
            try{Workbench.update(db,"a b","a\"b","2","new value");fail();}catch(android.database.SQLException ok){}
            try(Cursor c=db.rawQuery("SELECT * FROM \"a b\" ORDER BY rowid",null)){
                assertTrue(c.moveToFirst());assertEquals("new value",c.getString(0));
                assertTrue(c.moveToNext());assertEquals("second",c.getString(0));
            }
        }
    }
}
