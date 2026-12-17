package ru.torrent;

import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;

/** Single-file BitTorrent v1. The original file is only read, one piece at a time. */
final class TorrentMaker {
    static final int PIECE=1024*1024;
    static String safeName(String name){
        String clean=name==null?"":name.replaceAll("[/\\\\:\\p{Cntrl}\\p{Cf}]","_").trim();
        if(clean.isEmpty()||clean.equals(".")||clean.equals(".."))clean="file.bin";
        while(clean.getBytes(StandardCharsets.UTF_8).length>220)clean=clean.substring(0,clean.offsetByCodePoints(clean.length(),-1));
        return clean;
    }
    static byte[] make(String name,InputStream in)throws Exception{
        ByteArrayOutputStream pieces=new ByteArrayOutputStream();
        MessageDigest sha=MessageDigest.getInstance("SHA-1");
        byte[] buf=new byte[65536];int pos=0,n;long size=0;
        while((n=in.read(buf,0,Math.min(PIECE-pos,buf.length)))!=-1){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Остановлено");
            if(n==0||pieces.size()>Engine.MAX_META-1024)throw new IOException("Невозможно прочитать источник или превышен размер описи");
            sha.update(buf,0,n);pos+=n;size+=n;
            if(pos==PIECE){pieces.write(sha.digest());pos=0;}
        }
        if(size==0)throw new IOException("Выбран пустой файл");
        if(pos>0)pieces.write(sha.digest());
        byte[] label=safeName(name).getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        out.write(("d4:infod6:lengthi"+size+"e4:name"+label.length+":").getBytes(StandardCharsets.US_ASCII));
        out.write(label);
        out.write(("12:piece lengthi"+PIECE+"e6:pieces"+pieces.size()+":").getBytes(StandardCharsets.US_ASCII));
        pieces.writeTo(out);out.write('e');out.write('e');return out.toByteArray();
    }
}
