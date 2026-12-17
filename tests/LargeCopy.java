package ru.atlas;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
public final class LargeCopy {
 public static void main(String[] args)throws Exception {
  File root=Files.createTempDirectory(Paths.get(args[0]),"atlas-copy-").toFile();
  File src=new File(root,"source.bin"),dst=new File(root,"copy.bin");
  long len=(4L<<30)+1729;
  try{
   try(RandomAccessFile x=new RandomAccessFile(src,"rw")){
    x.setLength(len);x.writeUTF("Atlas One");x.seek((4L<<30)-2);x.writeLong(0x3926117313465694L);
    x.seek(len-1);x.write(73);
   }
   MessageDigest a=MessageDigest.getInstance("SHA-256"),b=MessageDigest.getInstance("SHA-256");
   try(InputStream in=new DigestInputStream(new FileInputStream(src),a);OutputStream out=new FileOutputStream(dst)){
    if(Ops.pipe(in,out,len)!=len||dst.length()!=len)throw new IOException("size");
   }
   try(InputStream in=new DigestInputStream(new FileInputStream(dst),b)){
    byte[] buf=new byte[131072];while(in.read(buf)!=-1){}
   }
   byte[] h=a.digest();if(!Arrays.equals(h,b.digest()))throw new IOException("hash mismatch");
   System.out.println("PASS Ops.pipe • temporary Linux filesystem • "+len+" B • SHA-256 "+HexFormat.of().formatHex(h));
  }finally{Files.deleteIfExists(src.toPath());Files.deleteIfExists(dst.toPath());Files.deleteIfExists(root.toPath());}
 }
}
