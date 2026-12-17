package ru.most;
import android.net.Uri;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import java.util.*;
import java.nio.file.*;
import java.util.zip.*;
import java.security.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=28) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class MostChecks {
 @Test public void packAndRead()throws Exception{
  Main h=Robolectric.buildActivity(Main.class).get();ByteArrayOutputStream out=new ByteArrayOutputStream();h.left=10;
  try(ZipOutputStream z=new ZipOutputStream(out)){
   for(String name:List.of("a","b")){Uri u=Uri.parse("content://qa.files/"+name);Shadows.shadowOf(h.getContentResolver()).registerInputStream(u,new ByteArrayInputStream(name.getBytes()));h.file(z,u,h.clean(name));}
  }
  assertEquals(8,h.left);
  try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))){for(String name:List.of("a","b")){assertEquals(name,in.getNextEntry().getName());assertEquals(name,new String(in.readAllBytes()));}assertNull(in.getNextEntry());}
 }
 @Test public void interruptedStream()throws Exception{
  byte[] data=new byte[150123];new Random(3).nextBytes(data);File f=File.createTempFile("recv",".part");
  try(OutputStream out=new FileOutputStream(f)){
   try{Main.pipe(new ByteArrayInputStream(data,0,73127),out,data.length);fail();}catch(EOFException expected){}
  }
  assertEquals(73127,f.length());int start=(int)f.length();
  try(OutputStream out=new FileOutputStream(f,true)){Main.pipe(new ByteArrayInputStream(data,start,data.length-start),out,data.length-start);}
  assertArrayEquals(data,Files.readAllBytes(f.toPath()));
  assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)),Main.digest(f));
 }
}
