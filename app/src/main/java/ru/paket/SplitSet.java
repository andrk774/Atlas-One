package ru.paket;

import java.io.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

final class SplitSet {
    interface Sink { OutputStream open(int i) throws IOException; }
    static final long LIMIT=2L<<30;
    static final class Part {
        final String name;
        final long size;
        final byte[] digest;
        Part(String name,long size,byte[] digest){this.name=name;this.size=size;this.digest=digest;}
    }
    static List<Part> scan(InputStream source, List<Part> expected,boolean[] selected,Sink sink)throws Exception {
        List<Part> parts=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        long remaining=LIMIT;
        byte[] buf=new byte[65536];
        int entries=0;
        try(ZipInputStream in=new ZipInputStream(new BufferedInputStream(source))){
            ZipEntry e;
            while((e=in.getNextEntry())!=null){
                if(++entries>10000)throw new IOException("Слишком много записей");
                String name=e.getName();
                boolean apk=!e.isDirectory()&&name.toLowerCase(Locale.ROOT).endsWith(".apk");
                int i=parts.size();
                if(apk){
                    if(i>=160||name.length()>512||!seen.add(name))throw new IOException("Повтор имени или превышен лимит частей");
                    if(expected!=null&&(i>=expected.size()||!expected.get(i).name.equals(name)))throw changed();
                }
                MessageDigest hash=apk?MessageDigest.getInstance("SHA-256"):null;
                long size=0;
                try(OutputStream out=apk&&expected!=null&&selected[i]?sink.open(i):null){
                    int n;
                    while((n=in.read(buf))!=-1){
                        if((remaining-=n)<0)throw new IOException("Содержимое превышает 2 ГиБ");
                        size+=n;
                        if(apk)hash.update(buf,0,n);
                        if(out!=null)out.write(buf,0,n);
                    }
                    if(apk){
                        if(size==0)throw new IOException("Пустой APK");
                        byte[] digest=hash.digest();
                        if(expected!=null&&!MessageDigest.isEqual(digest,expected.get(i).digest))throw changed();
                        parts.add(new Part(name,size,digest));
                    }
                }
            }
        }
        if(parts.isEmpty())throw new IOException("Выберите APKS с файлами APK внутри");
        if(expected!=null&&expected.size()!=parts.size())throw changed();
        return parts;
    }
    static IOException changed(){return new IOException("Комплект изменился. Выберите его заново.");}
}
