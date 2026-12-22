package ru.marshrut;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.json.*;
import java.io.*;
import java.util.zip.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class Trip33Test {
    @Test public void offlineBundle()throws Exception{
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        String input="[[\"Старт • вода\",\"0\",\"0\"],[\"Финиш\",\"0\",\"1\"]]";
        TripBundle.build(buf,input,null);
        try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(buf.toByteArray()))){
            assertEquals("route.gpx",in.getNextEntry().getName());assertTrue(new String(in.readAllBytes(),"UTF-8").contains("Старт • вода"));
            assertEquals("stops.json",in.getNextEntry().getName());assertEquals(input,new String(in.readAllBytes(),"UTF-8"));assertNull(in.getNextEntry());
        }
    }
    @Test public void rejectsEmpty()throws Exception{assertThrows(IOException.class,()->TripBundle.build(new ByteArrayOutputStream(),"[]",null));}
    @Test public void rejectUnrelatedMap()throws Exception{
        File f=File.createTempFile("badmap",".zip");
        try(FileOutputStream out=new FileOutputStream(f)){
            TripBundle.build(out,"[['Start',0,0],['End',0,1]]",new ByteArrayInputStream("<unrelated/>".getBytes("UTF-8")));
        }
        File good=File.createTempFile("trip",".zip");
        try(FileOutputStream out=new FileOutputStream(good)){TripBundle.build(out,"[['Start',0,0],['End',0,1]]",null);}
        android.util.AtomicFile holder=new android.util.AtomicFile(good);
        assertThrows(IOException.class,()->TripBundle.save(holder,f));
        assertTrue(TripBundle.read(holder).contains("Start"));
    }
}
