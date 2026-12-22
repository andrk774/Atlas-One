package ru.atlas;

import java.io.*;
import java.nio.file.*;
import java.nio.channels.*;
import java.util.*;

final class Ops {
    interface Meter {void tick(int bytes)throws IOException;}
    static final ThreadLocal<Meter> meter=new ThreadLocal<>();
    interface Progress { void report(String text) throws IOException; }
    static void check()throws InterruptedIOException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Операция отменена");
    }
    static String name(String name)throws IOException{
        if(name==null||name.trim().isEmpty()||name.equals(".")||name.equals("..")||name.matches("(?s).*[\\\\/\\x00-\\x1f].*"))
            throw new IOException("Недопустимое имя");
        return name;
    }
    static File child(File dir,String name)throws IOException{
        File file=new File(dir,name(name));
        if(Files.isSymbolicLink(file.toPath())||file.exists())throw new IOException("Уже существует • "+name);
        return file;
    }
    static File[] list(File dir)throws IOException{
        File[] all=dir.listFiles();if(all==null)throw new IOException("Нет доступа к папке "+dir.getName());
        return all;
    }
    static void regular(File file)throws IOException{
        if(Files.isSymbolicLink(file.toPath())||(!file.isDirectory()&&!file.isFile()))throw new IOException("Ссылки и специальные файлы пропущены • "+file.getName());
    }
    static long pipe(InputStream in,OutputStream out,long limit)throws IOException{
        return pipe(in,out,limit,new byte[65536]);
    }
    private static long pipe(InputStream in,OutputStream out,long limit,byte[] data)throws IOException{
        int n;long count=0;
        Meter counter=meter.get();
        while((n=in.read(data))!=-1){check();count+=n;if(count>limit)throw new IOException("Превышен лимит размера");out.write(data,0,n);if(counter!=null)counter.tick(n);}
        return count;
    }
    static void move(File from,File to)throws IOException{
        if(to.exists()||Files.isSymbolicLink(to.toPath()))throw new IOException("Имя занято • "+to.getName());
        Files.move(from.toPath(),to.toPath());
    }
    static void discard(File f){
        if(!Files.isSymbolicLink(f.toPath())&&f.isDirectory()){
            File[] parts=f.listFiles();if(parts!=null)for(File x:parts)discard(x);
        }
        f.delete();
    }
    static byte[] digest(File f)throws IOException{
        return digest(f,new byte[65536]);
    }
    private static byte[] digest(File f,byte[] buffer)throws IOException{
        regular(f);
        try(InputStream in=new FileInputStream(f)){
            java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
            int n;
            while((n=in.read(buffer))!=-1){check();md.update(buffer,0,n);}
            return md.digest();
        }catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);}
    }
    static void verify(File src,File dst)throws IOException{
        verify(src,dst,new byte[65536]);
    }
    private static void verify(File src,File dst,byte[] buffer)throws IOException{
        if(src.length()!=dst.length()||!Arrays.equals(digest(src,buffer),digest(dst,buffer)))throw new IOException("Копия отличается • "+src.getName());
    }
    static void copy(File from,File to,Progress progress,int depth)throws IOException{
        copy(from,to,progress,depth,new byte[65536]);
    }
    // The buffer belongs to a single serial copy job. Both independent SHA-256 reads remain.
    private static void copy(File from,File to,Progress progress,int depth,byte[] buffer)throws IOException{
        check();regular(from);
        if(depth>100)throw new IOException("Слишком глубокая вложенность");
        progress.report(from.getName());
        if(from.isDirectory()){
            if(!to.mkdir())throw new IOException("Не удалось создать папку");
            for(File f:list(from))copy(f,child(to,f.getName()),progress,depth+1,buffer);
        }else try(InputStream in=new FileInputStream(from);
                 FileChannel out=FileChannel.open(to.toPath(),StandardOpenOption.WRITE,StandardOpenOption.CREATE_NEW)){
            pipe(in,Channels.newOutputStream(out),Long.MAX_VALUE,buffer);
            out.force(true);
        }
        if(from.isFile())verify(from,to,buffer);
        to.setLastModified(from.lastModified());
    }
    static void preflight(List<File> files,File dir)throws IOException{
        if(!dir.isDirectory())throw new IOException("Папка назначения недоступна");
        Path target=dir.getCanonicalFile().toPath();
        Set<String> names=new HashSet<>();
        Set<Path> sources=new HashSet<>();
        for(File src:files){
            check();regular(src);child(dir,src.getName());
            Path source=src.getCanonicalFile().toPath();
            if(!names.add(src.getName())||!sources.add(source))
                throw new IOException("Два объекта с одним именем • "+src.getName());
            if(target.startsWith(source))throw new IOException("Папка назначения внутри исходной");
        }
        for(Path source:sources){
            check();
            for(Path parent=source.getParent();parent!=null;parent=parent.getParent())
                if(sources.contains(parent))throw new IOException("Выбраны папка и её содержимое • "+source.getFileName());
        }
    }
    static void transfer(List<File> files,File dir,boolean cut,Progress progress)throws IOException{
        transfer(files,dir,cut,progress,cut?null:new byte[65536]);
    }
    static void transfer(List<File> files,File dir,boolean cut,Progress progress,byte[] buffer)throws IOException{
        if(!cut&&(buffer==null||buffer.length==0))throw new IllegalArgumentException("Missing copy buffer");
        preflight(files,dir);
        for(File src:files){
            check();File dest=child(dir,src.getName());
            if(cut&&sameVolume(src,dir))move(src,dest);
            else{
                if(buffer==null||buffer.length==0)buffer=new byte[65536];
                staged(src,dest,cut,progress,buffer);
            }
        }
    }
    private static boolean sameVolume(File src,File dir){
        try{
            Object dev=Files.getAttribute(src.toPath(),"unix:dev",LinkOption.NOFOLLOW_LINKS);
            return dev!=null&&dev.equals(Files.getAttribute(dir.toPath(),"unix:dev"));
        }catch(IOException|RuntimeException unknown){return false;}
    }
    // A cross-volume Files.move may unlink its input before the final path can be checked.
    static void staged(File src,File dest,boolean cut,Progress progress,byte[] buffer)throws IOException{
        File temp=child(dest.getParentFile(),".atlas-"+UUID.randomUUID());
        try{
            copy(src,temp,progress,0,buffer);
            check();move(temp,dest);
        }finally{discard(temp);}
        if(!cut)return;
        progress.report("Сверка • "+dest.getName());
        // Check the entire published tree before deleting even its first source file.
        verifyTree(src,dest,buffer,0,false);
        verifyTree(src,dest,buffer,0,true);
    }
    private static void verifyTree(File src,File dest,byte[] buffer,int depth,boolean remove)throws IOException{
        check();regular(src);regular(dest);
        if(depth>100||src.isDirectory()!=dest.isDirectory())throw new IOException("Изменился путь • "+src);
        if(src.isDirectory()){
            File[] entries=list(src);
            if(entries.length!=list(dest).length)throw new IOException("Изменился состав папки • "+src);
            for(File entry:entries)verifyTree(entry,new File(dest,entry.getName()),buffer,depth+1,remove);
        }else verify(src,dest,buffer);
        if(remove){
            check();regular(dest);
            Files.delete(src.toPath()); // Never discard new files created during the transfer.
        }
    }
    static String size(long bytes){
        if(bytes<0)return "—";
        String[] units={"Б","КБ","МБ","ГБ","ТБ"};double n=bytes;int i=0;
        while(n>=1024&&i<units.length-1){n/=1024;i++;}
        return String.format(Locale.getDefault(),i==0?"%.0f %s":"%.1f %s",n,units[i]);
    }
}
