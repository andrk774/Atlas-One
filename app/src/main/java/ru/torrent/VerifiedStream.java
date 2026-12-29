package ru.torrent;

import java.io.*;

/** Wait only for hash-checked pieces of the file being viewed. Never return a sparse hole. */
final class VerifiedStream implements Closeable {
    interface Pieces {boolean ready(int piece)throws IOException;void request(int piece)throws IOException;}
    final Selection.Part part;
    final int block;
    final Pieces pieces;
    final File file;
    private RandomAccessFile reader;
    volatile boolean closed;
    VerifiedStream(Selection.Part part,int block,File file,Pieces pieces){
        this.part=part;this.file=file;this.block=block;this.pieces=pieces;
    }
    long contiguous(long position)throws IOException{
        if(position<0)throw new IOException("Некорректное смещение");
        if(block<=0)throw new IOException("Неверная длина части");
        long cursor=position;
        while(!closed&&cursor<part.size){
            long absolute=cursor+part.offset;
            if(!pieces.ready((int)(absolute/block)))break;
            cursor+=Math.min(part.size-cursor,block-absolute%block);
        }
        return Math.max(0,cursor-position);
    }
    int read(long pos,byte[] out,int offset,int length)throws IOException{
        if(pos<0||offset<0||length<0||length>out.length-offset)throw new IOException("Некорректный диапазон");
        if(block<=0)throw new IOException("Неверная длина части");
        if(length==0)return 0;
        if(pos>=part.size)return -1;
        long global=part.offset+pos;int piece=(int)(global/block);
        int n=(int)Math.min(Math.min(part.size-pos,length),block-global%block);
        long until=System.nanoTime()+40000000000L;
        boolean requested=false;
        while(!closed){
            if(pieces.ready(piece)){
                synchronized(this){
                    if(closed)break;
                    if(reader==null&&file.isFile())reader=new RandomAccessFile(file,"r");
                    if(reader!=null&&reader.length()>=pos+n){
                        reader.seek(pos);reader.readFully(out,offset,n);return n;
                    }
                }
            }else if(!requested){pieces.request(piece);requested=true;}
            if(System.nanoTime()-until>=0)throw new IOException("Часть не получена");
            try{Thread.sleep(100);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException();}
        }
        throw new InterruptedIOException("Просмотр закрыт");
    }
    public synchronized void close()throws IOException{closed=true;if(reader!=null)reader.close();}
}
