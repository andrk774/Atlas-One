package ru.paket;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/** Stream each relevant ZIP entry, retaining small digest strings and DEX counts only. */
final class ArchiveMetrics {
    final Map<String,String> dex=new TreeMap<>(),resources=new HashMap<>(),nativeFiles=new TreeMap<>();
    final Set<String> components=new TreeSet<>();
    long resourceBytes,dexBytes,classes,methods,unknownDex,size;
    String sha;
    private static final int HEADER=112;
    static String hex(byte[] b){
        char[] alphabet="0123456789abcdef".toCharArray(), out=new char[2*b.length];
        for(int i=0;i<b.length;i++){out[2*i]=alphabet[(b[i]&255)>>>4];out[2*i+1]=alphabet[b[i]&15];}
        return new String(out);
    }
    private void countDex(byte[] header,long length){
        ByteBuffer h=ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        // Standard DEX 035–040. Container DEX 041 is hashed but not counted.
        if(length<HEADER || h.getInt(0)!=0x0a786564 || header[7]!=0 ||
           header[4]!='0'||!((header[5]=='3' && header[6]>='5'&&header[6]<='9') ||
                           (header[5]=='4' && header[6]=='0')) ||
           h.getInt(32)!=length||h.getInt(36)!=HEADER||h.getInt(40)!=0x12345678 ||
           !fits(h,88,8,length)||!fits(h,96,32,length)){unknownDex++;return;}
        classes+=h.getInt(96); methods+=h.getInt(88);
    }
    private static boolean fits(ByteBuffer b,int index,int width,long length){
        int n=b.getInt(index),offset=b.getInt(index+4);
        return n==0?offset==0:n>0&&offset>=HEADER&&offset%4==0&&offset+(long)n*width<=length;
    }
    void read(File file)throws Exception{
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        size=file.length();
        byte[] buf=new byte[65536],header=new byte[HEADER];
        try(InputStream in=new FileInputStream(file)){
            for(int n;(n=in.read(buf))>=0;){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                digest.update(buf,0,n);
            }
        }
        sha=hex(digest.digest());
        long compressedBudget=1L<<30,storedBudget=Math.min(size,ApkSize.MAX),names=0;
        try(ZipFile zip=new ZipFile(file)){
            if(zip.size()>60000)throw new IOException("Слишком много записей APK");
            Enumeration<? extends ZipEntry> entries=zip.entries();
            while(entries.hasMoreElements()){
                ZipEntry e=entries.nextElement();
                if(e.isDirectory())continue;
                String path=e.getName();
                if(path.length()>1024||(names+=path.length())>3000000||path.indexOf('\n')>=0||path.indexOf('\r')>=0)
                    throw new IOException("Некорректный список файлов");
                Map<String,String> group;
                if(path.endsWith(".dex"))group=dex;
                else if(path.startsWith("lib/")&&path.endsWith(".so"))group=nativeFiles;
                else if(path.startsWith("res/")||path.startsWith("assets/")||path.equals("resources.arsc")||path.equals("AndroidManifest.xml"))group=resources;
                else continue;
                // Large offline models are stored as-is. Keep the original 1 GiB cap for inflated data.
                boolean stored=e.getMethod()==ZipEntry.STORED;
                long budget=stored?storedBudget:compressedBudget;
                if(e.getSize()<0||e.getSize()>budget||group.containsKey(path))throw new IOException("Превышен лимит распаковки или дублируется путь");
                CRC32 crc=new CRC32();
                long total=0;
                try(InputStream in=zip.getInputStream(e)){
                    for(int n;(n=in.read(buf))>=0;){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                        if((budget-=n)<0||total+n>e.getSize())throw new IOException("Размер не совпадает");
                        if(group==dex&&total<HEADER)System.arraycopy(buf,0,header,(int)total,Math.min(HEADER-(int)total,n));
                        total+=n;crc.update(buf,0,n);digest.update(buf,0,n);
                    }
                }
                if(total!=e.getSize()||crc.getValue()!=e.getCrc())throw new IOException("Ошибка CRC при чтении APK");
                if(stored)storedBudget=budget;else compressedBudget=budget;
                group.put(path,hex(digest.digest()));
                if(group==dex){dexBytes+=total;countDex(header,total);}
                if(group==resources)resourceBytes+=total;
            }
        }
    }
    String summary(){
        return size+" Б · SHA-256\n"+sha+"\nDEX • "+dex.size()+" файлов · "+dexBytes+" Б"+
               "\nКлассы • "+classes+" · Ссылки на методы • "+methods+
               (unknownDex==0?"":"\nDEX без распознанного заголовка • "+unknownDex)+
               "\nРесурсы и манифест • "+resources.size()+" файлов · "+resourceBytes+" Б";
    }
    String changes(ArchiveMetrics other){
        return "\n\nПервый APK • "+summary()+"\n\nВторой APK • "+other.summary()+
               Main.groupDiff("DEX",dex,other.dex)+Main.resourceDiff(resources,other.resources)+
               Main.groupDiff("Нативные библиотеки",nativeFiles,other.nativeFiles)+
               "\n\nКомпоненты Android\n"+Workbench.delta(components,other.components);
    }
}
