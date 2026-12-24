package ru.atlas;
import java.io.File;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class Trail36Test {
    @Test public void pathStopsAtVolume(){
        File root=new File("/disk/books"),leaf=new File(root,"work/one/two");
        List<File> f=FilesActivity.parents(root,leaf);
        assertEquals(4,f.size());assertEquals(root,f.get(0));assertEquals(leaf,f.get(3));
        assertEquals(Collections.singletonList(leaf),FilesActivity.parents(new File("/other"),leaf));
    }
}
