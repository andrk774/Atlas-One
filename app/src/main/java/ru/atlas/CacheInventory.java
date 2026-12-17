package ru.atlas;
import java.io.*;
import java.util.*;
import java.nio.file.Files;
import java.util.zip.*;

// Inventory only. Never unpacks or executes archive entries.
final class CacheInventory {
    final Map<String,Set<String>> versions=new TreeMap<>();
    final Set<String> empty=new TreeSet<>();
    int total,flags;
    long size;
    void observe(String path,long length)throws IOException{
        if(++total>200000)throw new IOException("Лимит 200 000 записей");
        if(!path.endsWith("/__data")&&!path.equals("__data"))return;
        String[] parts=path.split("/");
        if(parts.length<3){flags++;return;}
        String name=parts[parts.length-3],hash=parts[parts.length-2];
        if(name.isEmpty()||name.length()>256||!hash.matches("[0-9A-Fa-f]{32}")){flags++;return;}
        if(length<=0){empty.add(name+"/"+hash);return;}
        if(!versions.computeIfAbsent(name,k->new TreeSet<>()).add(hash.toLowerCase(Locale.ROOT)))flags++;
        else size=Math.addExact(size,length);
    }
    void directory(File root,String prefix,int depth)throws IOException{
        if(depth>60)throw new IOException("Слишком много уровней");
        for(File f:Ops.list(root)){
            Ops.check();if(Files.isSymbolicLink(f.toPath()))continue;
            if(f.isDirectory())directory(f,prefix+f.getName()+"/",depth+1);
            else observe(prefix+f.getName(),f.length());
        }
    }
    void archive(File zip)throws IOException{
        try(ZipFile z=new ZipFile(zip)){
            Enumeration<? extends ZipEntry> entries=z.entries();
            while(entries.hasMoreElements()){Ops.check();ZipEntry e=entries.nextElement();observe(e.getName().replace('\\','/'),e.getSize());}
        }
    }
    String report(){
        int n=0;for(Set<String> v:versions.values())n+=v.size();
        StringBuilder s=new StringBuilder("Имен пакетов • "+versions.size()+"\nПар имя + версия • "+n+"\nДополнительных версий • "+(n-versions.size())+"\nПустых • "+empty.size()+"\nНеоднозначных записей • "+flags+"\nОбъём • "+Ops.size(size)+"\n\nСчитаются непустые файлы имя/хеш из 32 символов/__data. Содержимое, версия игры и полнота не подтверждены. Для проверки комплекта нужен эталонный перечень имён и версий.\n");
        for(String k:versions.keySet()){
            if(s.length()>120000){s.append("\nСписок сокращён");break;}
            s.append("\n"+k+" • "+String.join(", ",versions.get(k)));
        }
        return s.toString();
    }
}
