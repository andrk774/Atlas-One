package ru.atlas;

import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import org.junit.*;
import static org.junit.Assert.*;

public class LargeText37Test {
    @Test public void cyrillicFiveMiBEditAndUndo()throws Exception{
        Path root=Files.createTempDirectory("atlas-editor");
        Path file=root.resolve("test.java"),copy=root.resolve("copy.java");
        try{
            byte[] data="// пример — строка\r\n".getBytes("UTF-8");
            try(OutputStream out=new BufferedOutputStream(Files.newOutputStream(file))){
                for(int i=0;i<5*1024*1024;i+=data.length)out.write(data);
            }
            try(TextDocument pages=new TextDocument(file.toFile(),root.toFile(),false)){
                assertTrue(pages.count>=80);
                String before=pages.read(40);
                pages.put(40,"// русский\r\n"+before);
                assertTrue(pages.read(40).startsWith("// русский\r\n"));
                pages.put(40,before);
                for(int i=0;i<pages.count;i++)assertFalse(pages.read(i).contains("\ufffd"));
                pages.publish(copy.toFile(),false);
                assertArrayEquals(Ops.digest(file.toFile()),Ops.digest(copy.toFile()));
            }
        }finally{
            Files.deleteIfExists(copy);Files.deleteIfExists(file);Files.deleteIfExists(root);
        }
    }
}
