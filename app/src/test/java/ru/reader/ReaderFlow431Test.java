package ru.reader;

import android.content.*;
import android.net.Uri;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk={28,35})
public class ReaderFlow431Test {
    private void check(Integer target,int expected)throws Exception{
        Context context=RuntimeEnvironment.getApplication();
        String uri="content://reader/file";String[] text={"Один","Два","Три"};
        SharedPreferences p=context.getSharedPreferences("data.reader",0);
        BookPosition.save(p,uri,BookPosition.key(text),2);
        Shadows.shadowOf(context.getContentResolver()).registerInputStreamSupplier(Uri.parse(uri),
            ()->new ByteArrayInputStream(String.join("\n",text).getBytes(StandardCharsets.UTF_8)));
        Intent i=new Intent(context,Main.class).putExtra("book",uri);
        if(target!=null)i.putExtra("paragraph",target.intValue());
        try(ActivityController<Main> c=Robolectric.buildActivity(Main.class,i).setup()){
            Main a=c.get();
            for(int j=0;j<400&&a.rows.length==0;j++){Thread.sleep(12);Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();}
            assertEquals(3,a.rows.length);assertEquals(expected,a.pos);
            assertEquals(text[expected],a.content.getText().toString());assertEquals(expected,p.getInt(uri,-1));
        }
    }
    @Test public void continueFromKnowledge()throws Exception{check(null,2);}
    @Test public void explicitFirstParagraphFromCard()throws Exception{check(0,0);}
    @Test public void explicitMiddleFromCard()throws Exception{check(1,1);}
}
