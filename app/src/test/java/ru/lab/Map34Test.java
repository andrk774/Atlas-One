package ru.lab;
import java.io.*;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class Map34Test {
    @Test public void cyclesWithoutExecution()throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(out)){
            for(int i=0;i<3;i++){
                zip.putNextEntry(new ZipEntry("m"+i+".py"));
                zip.write(("import m"+(i+1)%3+"\nraise Exception()\n").getBytes("UTF-8"));zip.closeEntry();
            }
        }
        assertEquals(3,LocalMap.imports(new ByteArrayInputStream(out.toByteArray())).split("ЦИКЛ",-1).length-1);
    }
    @Test public void declarationsOnly(){
        String diff=LocalMap.compare("public void F(int size) {}\npublic int X { get; set; }\npublic void Same() {}",
            "public void F(long size) {}\npublic int X { get; private set; }\npublic void Same() {}");
        assertTrue(diff.contains("int size")&&diff.contains("long size")&&diff.contains("private set"));assertFalse(diff.contains("Same"));
    }
}
