package ru.torrent;

import org.libtorrent4j.*;
import java.io.*;
import java.util.*;

/** Indices always refer to the original libtorrent order, including padding. */
final class Selection {
    static final class Part {
        final int index;
        final String name;
        final long size,offset;
        Part(int i,String path,long size,long offset){this.index=i;this.name=path;this.size=size;this.offset=offset;}
        boolean video(){
            String n=name.toLowerCase(Locale.ROOT);
            return n.endsWith(".mp4")||n.endsWith(".m4v")||n.endsWith(".mkv")||n.endsWith(".webm")||n.endsWith(".3gp");
        }
        File in(File root)throws IOException{
            File f=new File(root,name),resolved=f.getCanonicalFile(),base=root.getCanonicalFile();
            if(!resolved.toPath().startsWith(base.toPath())||!resolved.equals(new File(base,name)))throw new IOException("Изменился путь файла");
            return f;
        }
    }
    final List<Part> rows=new ArrayList<>();
    final int count,block;
    final long total;
    Selection(TorrentInfo ti)throws IOException{
        Engine.validate(ti);total=ti.totalSize();count=ti.numFiles();block=ti.pieceLength();
        FileStorage store=ti.files();
        for(int i=0;i<count;i++){
            if(store.fileFlags(i).and_(FileStorage.FLAG_PAD_FILE).non_zero())continue;
            rows.add(new Part(i,store.filePath(i),store.fileSize(i),store.fileOffset(i)));
        }
    }
    static long extra(List<Part> rows,boolean[] selected,long total,int block){
        long end=0,additional=0;
        for(int i=0;i<rows.size();i++)if(selected[i]){
            Part part=rows.get(i);
            if(part.size==0)continue;
            long start=part.offset/block*block;
            long last=(part.offset+part.size-1)/block;
            long next=Math.min(total,(last+1)*block);
            additional+=Math.max(0,next-Math.max(start,end))-part.size;
            end=Math.max(end,next);
        }
        return Math.max(0,additional);
    }
    static boolean template(String name,String extensions){
        String path=name.toLowerCase(Locale.ROOT);
        for(String value:extensions.toLowerCase(Locale.ROOT).split("[,; ]+")){
            String suffix=value.replaceFirst("^[*]?[.]?","");
            if(!suffix.isEmpty()&&path.endsWith("."+suffix))return true;
        }
        return false;
    }
    static boolean wanted(String mask,int i){return mask.isEmpty()||i<mask.length()&&mask.charAt(i)=='1';}
    long sum(String mask)throws IOException{
        if(!mask.isEmpty()&&mask.length()!=count)throw new IOException("Изменилось число файлов");
        long sum=0;
        for(Part f:rows)if(wanted(mask,f.index))sum=Math.addExact(sum,f.size);
        if(sum==0)throw new IOException("Выберите хотя бы один непустой файл");
        return sum;
    }
    static Priority[] priorities(String mask)throws IOException{
        if(mask.isEmpty()||mask.length()>50000||!mask.matches("[01]+")||mask.indexOf('1')<0)throw new IOException("Ошибка выбора файлов");
        Priority[] v=new Priority[mask.length()];
        for(int i=0;i<v.length;i++)v[i]=wanted(mask,i)?Priority.DEFAULT:Priority.IGNORE;
        return v;
    }
}
