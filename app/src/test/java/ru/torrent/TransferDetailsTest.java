package ru.torrent;

import java.io.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class TransferDetailsTest {
    @Test public void boundaryBlockIsChargedOnce()throws Exception{
        List<Selection.Part> rows=Arrays.asList(new Selection.Part(0,"a",5,0),new Selection.Part(1,"b",3,5));
        assertEquals(3,Selection.extra(rows,new boolean[]{true,false},8,4));
        assertEquals(0,Selection.extra(rows,new boolean[]{true,true},8,4));
        assertEquals(1,Selection.extra(rows,new boolean[]{false,true},8,4));
        assertTrue(Selection.template("Track.MP3","*.mp3, *.txt"));
        assertFalse(Selection.template("Track.MP3.zip","*.mp3, *.txt"));
        assertTrue(TorrentMaker.describe(262145,262144).contains("частей 2"));
    }
    @Test public void contiguousBufferEndsBeforeMissingPiece()throws Exception{
        VerifiedStream stream=new VerifiedStream(new Selection.Part(0,"file",100,3),10,null,new VerifiedStream.Pieces(){
            public boolean ready(int i){return i!=2;}
            public void request(int i){fail();}
        });
        assertThrows(IOException.class,()->stream.contiguous(-1));
        assertEquals(17,stream.contiguous(0));assertEquals(10,stream.contiguous(7));assertEquals(0,stream.contiguous(17));
    }
    @Test public void copyVerifiesWithoutOverwritingExistingTarget()throws Exception{
        File base=RuntimeEnvironment.getApplication().getCacheDir();
        File original=new File(base,"original"),copy=new File(base,"copy");
        java.nio.file.Files.write(original.toPath(),new byte[]{1,2,3});
        TorrentFiles.mirror(original,copy);
        assertArrayEquals(java.nio.file.Files.readAllBytes(original.toPath()),java.nio.file.Files.readAllBytes(copy.toPath()));
        assertThrows(IOException.class,()->TorrentFiles.mirror(original,copy));
    }
    @Test public void networkReportIsSeparatePerJob(){
        android.content.SharedPreferences prefs=RuntimeEnvironment.getApplication().getSharedPreferences("usage",0);
        MobileBudget.Counter c=new MobileBudget.Counter(prefs,false);c.job="demo";
        c.sample(111,222,false);c.sample(200,300,true);
        String report=MobileBudget.report(prefs,c.job);
        assertTrue(report.contains("111 Б"));assertTrue(report.contains("89 Б"));
        assertFalse(MobileBudget.report(prefs,"other").contains("111 Б"));
    }
}
