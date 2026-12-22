package ru.fraza;
import android.content.*;
import java.io.*;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class Plan34Test {
    final Context ctx=RuntimeEnvironment.getApplication();
    final SharedPreferences prefs=ctx.getSharedPreferences("test34",0);

    @Test public void importOnlyAfterConfirmation()throws Exception{
        File f=new File(ctx.getFilesDir(),"review34.tsv");
        new Main.ImportPlan("old\tстарый").save(f);
        Main.ImportPlan p=new Main.ImportPlan("a\tб\ninvalid\nc\tд\n");
        assertEquals(2,p.valid);assertEquals(2,p.first);assertEquals(1,p.invalid);
        assertEquals("old\tстарый\n",Desk.text(new FileInputStream(f)));
        p.save(f);assertEquals("a\tб\nc\tд\n",Desk.text(new FileInputStream(f)));
        try{new Main.ImportPlan("broken");fail();}catch(IOException expected){}
    }
    @Test public void doubleGradeAndUndo(){
        prefs.edit().putString("cardA","a").putInt("lvlcardA",3).putLong("atcardA",50).apply();
        assertTrue(Main.grade(prefs,"cardA",50,3,true,200));
        assertFalse(Main.grade(prefs,"cardA",50,3,true,203));
        assertEquals(4,prefs.getInt("lvlcardA",0));assertTrue(Main.undoGrade(prefs));
        assertEquals(3,prefs.getInt("lvlcardA",0));assertEquals(50,prefs.getLong("atcardA",0));assertFalse(Main.undoGrade(prefs));
    }
}
