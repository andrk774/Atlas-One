package ru.nositel;

import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.BooleanSupplier;

/** All offsets and lengths count bytes actually read, independent of provider metadata. */
final class ImageReader {
    static final int BLOCK=4*1024*1024;
    static final int LIMIT=1<<20;
    static void check(BooleanSupplier cancel)throws InterruptedIOException{
        if(Thread.currentThread().isInterrupted()||cancel.getAsBoolean())throw new InterruptedIOException("Чтение остановлено");
    }
    static InputStream require(InputStream in)throws IOException{
        if(in==null)throw new IOException("Нет доступа к файлу");
        return in;
    }
    static String hex(byte[] bytes){
        StringBuilder s=new StringBuilder();
        for(byte b:bytes)s.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));
        return s.toString();
    }
    static final class Result {
        long length;
        String sha;
    }
    static Result digest(InputStream in,int buffer,BooleanSupplier cancel)throws Exception{
        require(in);
        if(buffer<=0||buffer>BLOCK)throw new IOException("Некорректный размер буфера");
        check(cancel);
        Result result=new Result();
        byte[] data=new byte[buffer];
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        for(int n;(n=in.read(data))!=-1;){
            check(cancel);
            if(n==0)throw new IOException("Поток не возвращает данные");
            result.length+=n;md.update(data,0,n);
        }
        check(cancel);
        result.sha=hex(md.digest());
        return result;
    }
    static int fill(InputStream in,byte[] bytes,BooleanSupplier cancel)throws IOException{
        int pos=0;
        while(pos<bytes.length){
            check(cancel);
            int n=in.read(bytes,pos,bytes.length-pos);
            if(n<0)break;
            if(n==0)throw new IOException("Поток не возвращает данные");
            pos+=n;
        }
        check(cancel);
        return pos;
    }
    static String compare(InputStream a,InputStream b,BooleanSupplier cancel)throws IOException{
        require(a);require(b);
        byte[] x=new byte[65536],y=new byte[x.length];
        long pos=0,changed=0,start=-1;
        StringBuilder ranges=new StringBuilder();
        for(;;){
            int n=fill(a,x,cancel),m=fill(b,y,cancel),both=Math.min(n,m);
            for(int i=0;i<both;i++,pos++){
                if(x[i]!=y[i]){changed++;if(start<0)start=pos;}
                else if(start>=0){range(ranges,start,pos);start=-1;}
            }
            if(both<x.length){
                if(start>=0)range(ranges,start,pos);
                if(n!=m){
                    long end=pos+Math.abs(n-m);
                    InputStream more=n>m?a:b;
                    for(int count;(count=fill(more,x,cancel))>0;)end+=count;
                    ranges.append("\nЛишние байты в ").append(n>m?"первом":"втором").append(" • ").append(pos).append("–").append(end-1);
                }
                return "Разных байтов в общей части • "+changed+"\nСмещения с нуля, границы включены"+ranges;
            }
        }
    }
    static void range(StringBuilder out,long start,long end){
        if(out.length()<6000){
            out.append('\n').append(start).append("–").append(end-1);
            if(out.length()>=6000)out.append("\nПоказано начало списка");
        }
    }
    // A map contains consecutive length + SHA-256 records and a zero terminator.
    static String blocks(InputStream in,DataOutputStream save,DataInputStream prior,BooleanSupplier cancel)throws Exception{
        require(in);
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        byte[] buf=new byte[BLOCK],old=new byte[32];
        long pos=0;int changed=0,blocks=0;
        boolean oldEnd=prior==null,newEnd=false,shortBlock=false;
        StringBuilder ranges=new StringBuilder();
        while(true){
            check(cancel); // The previous map can continue after the current image ends.
            int n=newEnd?0:fill(in,buf,cancel);
            newEnd=n<BLOCK;
            int before=oldEnd?0:prior.readInt();
            if(before<0||before>BLOCK)throw new IOException("Неверная длина блока");
            if(shortBlock&&before!=0)throw new IOException("Неполный блок допустим только в конце карты");
            shortBlock=before>0&&before<BLOCK;
            oldEnd=before==0;
            if(n==0&&before==0)break;
            if(++blocks>LIMIT)throw new IOException("Превышен предел карты 4 ТиБ");
            if(before!=0)prior.readFully(old);
            md.update(buf,0,n);byte[] hash=md.digest();
            if(save!=null){save.writeInt(n);save.write(hash);}
            if(prior!=null&&(before!=n||!Arrays.equals(hash,old))){
                changed++;range(ranges,pos,pos+Math.max(n,before));
            }
            pos+=BLOCK;
        }
        if(prior!=null&&prior.read()!=-1)throw new IOException("Лишние данные в карте");
        check(cancel);
        if(save!=null){save.writeInt(0);save.flush();return "Карта сохранена • блоков "+blocks;}
        return "Различаются блоки • "+changed+" из "+blocks+"\nСмещения с нуля, границы включены"+ranges;
    }
    static String speed(InputStream in,BooleanSupplier cancel)throws IOException{
        require(in);
        byte[] buf=new byte[BLOCK];
        List<Double> rates=new ArrayList<>();long bytes=0;
        while(rates.size()<128){
            long start=System.nanoTime();
            int n=fill(in,buf,cancel);
            long ns=Math.max(1,System.nanoTime()-start);
            if(n==0)break;
            rates.add(n*1e9/ns/1048576);bytes+=n;
            if(n<BLOCK)break;
        }
        if(bytes==0)throw new IOException("Файл пуст. Скорость не измерена.");
        Collections.sort(rates);int n=rates.size();
        double median=(rates.get((n-1)/2)+rates.get(n/2))/2;
        return String.format(Locale.getDefault(),"Медиана %.2f МиБ/с\nВыборка • %d блоков, %d байт\nНа результат влияет системный кэш.",median,n,bytes);
    }
    static String budget(long data,long free,long reserve){
        if(data<0||free<0||reserve<0)throw new IllegalArgumentException("Введите неотрицательное число байт");
        java.math.BigInteger delta=java.math.BigInteger.valueOf(free).subtract(java.math.BigInteger.valueOf(reserve)).subtract(java.math.BigInteger.valueOf(data));
        return (delta.signum()<0?"Не хватает ":"Останется ")+delta.abs()+" байт";
    }
}
