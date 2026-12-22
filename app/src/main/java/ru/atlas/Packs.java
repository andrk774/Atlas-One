package ru.atlas;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.io.outputstream.SplitOutputStream;
import net.lingala.zip4j.io.outputstream.ZipOutputStream;
import net.lingala.zip4j.model.*;
import net.lingala.zip4j.model.enums.*;
import me.zhanghai.android.libarchive.*;

final class Packs {
    static final String[] EXT={".zip",".7z",".tar",".tar.gz",".tar.xz",".tar.bz2",".tar.lz4",".tar.zst"};
    static final Set<String> ZIP_TYPES=new HashSet<>(Arrays.asList("zip","apk","jar","cbz","epub"));
    static final Set<String> OTHER_TYPES=new HashSet<>(Arrays.asList("rar","7z","tar","gz","tgz","bz2","tbz2","xz","txz","zst","iso","cab","cpio","lz4","lzma","cbr"));
    static String ext(File f){String s=f.getName();int i=s.lastIndexOf('.');return i<0?"":s.substring(i+1).toLowerCase(Locale.ROOT);}
    static boolean zip(File f){return ZIP_TYPES.contains(ext(f));}
    static boolean known(File f){String x=ext(f);return ZIP_TYPES.contains(x)||OTHER_TYPES.contains(x);}
    static class Entry {
        final String path;final boolean folder;final long length;
        Entry(String path,boolean folder,long length){this.path=path;this.folder=folder;this.length=length;}
        public String toString(){return (folder?"▸  ":"")+path+(folder?"":"   ·   "+Ops.size(length));}
    }
    static String estimate(List<Entry> entries,String choice,long available)throws IOException{
        long bytes=0;int unknown=0,count=0;
        for(Entry e:entries)if(!e.folder&&(choice==null||choice.equals(e.path))){
            count++;
            if(e.length<0)unknown++;
            else if(Long.MAX_VALUE-bytes<e.length)throw new IOException("Слишком большой архив");
            else bytes+=e.length;
        }
        return "Файлов • "+count+"\nИзвестный объём • "+bytes+" Б\nБез размера • "+unknown+"\nДоступно • "+available+" Б";
    }
    interface Visitor {void visit(File file,String path)throws IOException;}
    static void visit(File f,String path,Visitor fn,int depth)throws IOException{
        Ops.check();Ops.regular(f);Ops.name(f.getName());
        if(depth>100)throw new IOException("Слишком глубокая вложенность");
        fn.visit(f,path);
        if(f.isDirectory())for(File child:Ops.list(f))visit(child,path+"/"+child.getName(),fn,depth+1);
    }
    static void pack(List<File> files,File dest,int format,char[] password,Ops.Progress progress)throws IOException{
        pack(files,dest,format,password,progress,0);
    }
    static void pack(List<File> files,File dest,int format,char[] password,Ops.Progress progress,long split)throws IOException{
        for(File f:files)if(dest.getCanonicalFile().toPath().startsWith(f.getCanonicalFile().toPath()))throw new IOException("Выберите другую папку");
        File work=Files.createTempDirectory(dest.getParentFile().toPath(),".atlas-").toFile();
        File tmp=new File(work,split>0?dest.getName().replaceFirst("[.]parts$",""):dest.getName());
        try{
            if(format==0){
                try(OutputStream os=split>0?new SplitOutputStream(tmp,split):new BufferedOutputStream(new FileOutputStream(tmp));ZipOutputStream out=new ZipOutputStream(os,password)){
                    Visitor write=(f,path)->{
                        progress.report(path);
                        ZipParameters params=new ZipParameters();params.setFileNameInZip(path+(f.isDirectory()?"/":""));
                        params.setLastModifiedFileTime(f.lastModified());
                        if(!f.isDirectory()&&password!=null&&password.length>0){
                            params.setEncryptFiles(true);params.setEncryptionMethod(EncryptionMethod.AES);
                            params.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256);
                        }
                        out.putNextEntry(params);
                        if(!f.isDirectory())try(InputStream in=new FileInputStream(f)){Ops.pipe(in,out,Long.MAX_VALUE);}
                        out.closeEntry();
                    };
                    for(File f:files)visit(f,f.getName(),write,0);
                }
            }else nativeWrite(files,tmp,format,progress);
            Ops.check();
            if(split>0)Ops.move(work,dest);else Ops.move(tmp,dest);
        }finally{Ops.discard(work);}
    }
    static void nativeWrite(List<File> files,File tmp,int format,Ops.Progress progress)throws IOException{
        long a=Archive.writeNew();
        try{
            Archive.setCharset(a,"UTF-8".getBytes(StandardCharsets.UTF_8));
            if(format==1)Archive.writeSetFormat7zip(a);else Archive.writeSetFormatPaxRestricted(a);
            if(format==3)Archive.writeAddFilterGzip(a);
            if(format==4)Archive.writeAddFilterXz(a);
            if(format==5)Archive.writeAddFilterBzip2(a);
            if(format==6)Archive.writeAddFilterLz4(a);
            if(format==7)Archive.writeAddFilterZstd(a);
            Archive.writeOpenFileName(a,tmp.getAbsolutePath().getBytes(StandardCharsets.UTF_8));
            byte[] data=new byte[65536];ByteBuffer bytes=ByteBuffer.allocateDirect(data.length);
            Visitor write=(f,path)->{
                progress.report(path);long entry=ArchiveEntry.new2(a);
                try{
                    boolean folder=f.isDirectory();
                    ArchiveEntry.setPathname(entry,(path+(folder?"/":"")).getBytes(StandardCharsets.UTF_8));
                    ArchiveEntry.setFiletype(entry,folder?ArchiveEntry.AE_IFDIR:ArchiveEntry.AE_IFREG);
                    ArchiveEntry.setPerm(entry,folder?0755:0644);ArchiveEntry.setSize(entry,folder?0:f.length());
                    ArchiveEntry.setMtime(entry,f.lastModified()/1000,0);
                    Archive.writeHeader(a,entry);
                    if(!folder)try(InputStream in=new FileInputStream(f)){
                        int n;while((n=in.read(data))!=-1){
                            Ops.check();bytes.clear();bytes.put(data,0,n);bytes.flip();
                            Archive.writeData(a,bytes);
                            if(bytes.hasRemaining())throw new IOException("Неполная запись");
                        }
                    }
                    Archive.writeFinishEntry(a);
                }finally{ArchiveEntry.free(entry);}
            };
            for(File f:files)visit(f,f.getName(),write,0);
            Archive.writeClose(a);
        }finally{Archive.writeFree(a);}
    }
    static File safe(File root,String path)throws IOException{
        if(path==null||path.isEmpty()||path.startsWith("/")||path.startsWith("\\")||path.matches("^[a-zA-Z]:.*"))throw new IOException("Небезопасный путь в архиве");
        File out=root;int depth=0;
        for(String part:path.replace('\\','/').split("/")){
            if(part.isEmpty()||part.equals("."))continue;
            if(++depth>100)throw new IOException("Слишком глубокая вложенность");
            out=new File(out,Ops.name(part));
            if(Files.isSymbolicLink(out.toPath()))throw new IOException("Ссылки в архиве запрещены");
        }
        if(!out.getCanonicalFile().toPath().startsWith(root.getCanonicalFile().toPath()))throw new IOException("Выход за границы папки");
        return out;
    }
    static class Sink {
        final File root;final String choice;final Ops.Progress progress;
        final List<Entry> entries=new ArrayList<>();
        long remaining;
        int read;boolean verify;
        Sink(File root,String choice,Ops.Progress progress){
            this.root=root;this.choice=choice;this.progress=progress;
            remaining=root==null?0:Math.min(32L<<30,Math.max(0,root.getUsableSpace()-(16L<<20)));
        }
        File accept(String path,boolean dir,long size)throws IOException{
            Ops.check();if(++read>50000)throw new IOException("Более 50 000 записей");
            if(verify){progress.report(path);return dir?null:new File(".");}
            if(root==null){entries.add(new Entry(path,dir,size));return null;}
            if(choice!=null&&!choice.equals(path))return null;
            File dest=safe(root,path);File folder=dir?dest:dest.getParentFile();
            if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("Не удалось создать папку");
            if(dir)return null;
            if(dest.equals(root)||dest.exists())throw new IOException("Повтор имени в архиве");
            if(size>remaining)throw new IOException("Недостаточно места или превышен лимит 32 ГБ");
            progress.report(path);return dest;
        }
    }
    static List<Entry> unpack(File src,File dest,String choice,char[] password,Ops.Progress progress)throws IOException{
        return process(src,dest,choice,password,progress,false);
    }
    static void verify(File src,char[] password,Ops.Progress progress)throws IOException{
        process(src,null,null,password,progress,true);
    }
    static OutputStream output(Sink sink,File file)throws IOException{
        if(sink.verify)return new OutputStream(){
            public void write(int b){}
            public void write(byte[] b,int off,int len){}
        };
        return Files.newOutputStream(file.toPath(),StandardOpenOption.CREATE_NEW);
    }
    static List<Entry> process(File src,File dest,String choice,char[] password,Ops.Progress progress,boolean verify)throws IOException{
        if(ext(src).equals("rar")){
            volumes(src);
            if(dest!=null)verify(src,password,progress);
        }
        File tmp=dest==null?null:Files.createTempDirectory(dest.getParentFile().toPath(),".atlas-").toFile();
        Sink sink=new Sink(tmp,choice,progress);sink.verify=verify;if(verify)sink.remaining=32L<<30;
        try{
            if(zip(src)){
                int errors=0;StringBuilder failures=new StringBuilder();
                try(ZipFile z=new ZipFile(src,password)){
                    for(FileHeader h:z.getFileHeaders()){
                        File out=sink.accept(h.getFileName(),h.isDirectory(),h.getUncompressedSize());
                        if(out==null)continue;
                        try(InputStream in=z.getInputStream(h);OutputStream stream=output(sink,out)){
                            long n=0;byte[] bytes=new byte[65536];
                            for(int len;(len=in.read(bytes))!=-1;){
                                Ops.check();
                                if((sink.remaining-=len)<0)throw new IOException("Превышен лимит размера");
                                stream.write(bytes,0,len);n+=len;
                            }
                            if(n!=h.getUncompressedSize())throw new IOException("Неполная запись");
                        }catch(InterruptedIOException stop){throw stop;}
                        catch(IOException bad){
                            if(!verify||sink.remaining<0)throw bad;
                            errors++;
                            if(errors<=20)failures.append("\n").append(h.getFileName()).append(" • ").append(bad.getMessage());
                        }
                    }
                }
                if(errors>0)throw new IOException("Ошибок • "+errors+" из "+sink.read+failures);
            }else nativeRead(src,sink,password);
            Ops.check();
            if(tmp!=null){
                if(choice!=null&&Ops.list(tmp).length==0)throw new IOException("Запись не найдена");
                Ops.move(tmp,dest);
            }
            return sink.entries;
        }finally{if(tmp!=null)Ops.discard(tmp);}
    }
    static void nativeRead(File src,Sink sink,char[] password)throws IOException{
        long a=Archive.readNew();
        try{
            Archive.setCharset(a,"UTF-8".getBytes(StandardCharsets.UTF_8));
            Archive.readSupportFilterAll(a);
            boolean rar=false;
            if(ext(src).equals("rar"))try(DataInputStream in=new DataInputStream(new FileInputStream(src))){
                rar=src.length()>=7&&in.readInt()==0x52617221&&in.readUnsignedShort()==0x1a07;
            }
            if(rar){Archive.readSupportFormatRar(a);Archive.readSupportFormatRar5(a);}
            else Archive.readSupportFormatAll(a);
            if(src.getName().toLowerCase(Locale.ROOT).matches(".*\\.(gz|xz|bz2|zst|lzma|lz4)"))Archive.readSupportFormatRaw(a);
            if(password!=null&&password.length>0)Archive.readAddPassphrase(a,new String(password).getBytes(StandardCharsets.UTF_8));
            List<File> volumes=rar?volumes(src):Collections.singletonList(src);
            if(volumes.size()>1){
                byte[][] names=new byte[volumes.size()][];
                for(int i=0;i<names.length;i++)names[i]=volumes.get(i).getAbsolutePath().getBytes(StandardCharsets.UTF_8);
                Archive.readOpenFileNames(a,names,65536);
            }else Archive.readOpenFileName(a,src.getAbsolutePath().getBytes(StandardCharsets.UTF_8),65536);
            ByteBuffer buf=ByteBuffer.allocateDirect(65536);byte[] data=new byte[65536];
            long entry;
            while((entry=Archive.readNextHeader(a))!=0){
                Ops.check();String path=ArchiveEntry.pathnameUtf8(entry);
                if(path==null)path=new String(ArchiveEntry.pathname(entry),StandardCharsets.UTF_8);
                int type=ArchiveEntry.filetype(entry);
                if(ArchiveEntry.hardlink(entry)!=null||ArchiveEntry.symlink(entry)!=null||(type!=ArchiveEntry.AE_IFREG&&type!=ArchiveEntry.AE_IFDIR)){
                    if(sink.root!=null)throw new IOException("Архив содержит ссылку или специальный файл");
                    Archive.readDataSkip(a);continue;
                }
                long size=ArchiveEntry.sizeIsSet(entry)?ArchiveEntry.size(entry):-1;
                File out=sink.accept(path,type==ArchiveEntry.AE_IFDIR,size);
                if(out==null){Archive.readDataSkip(a);continue;}
                try(OutputStream stream=output(sink,out)){
                    long written=0;
                    while(true){
                        Ops.check();buf.clear();Archive.readData(a,buf);int n=buf.position();
                        if(n==0)break;
                        if((sink.remaining-=n)<0)throw new IOException("Недостаточно места");
                        buf.flip();buf.get(data,0,n);stream.write(data,0,n);written+=n;
                    }
                    if(size>=0&&written!=size)throw new IOException("Неверный размер записи");
                }
            }
        }finally{Archive.readFree(a);}
    }
    static List<File> volumes(File src)throws IOException{
        String name=src.getName();
        java.util.regex.Matcher split=java.util.regex.Pattern.compile("(?i)^(.*\\.part)([0-9]{1,6})\\.rar$").matcher(name);
        boolean parts=split.matches();String prefix=parts?split.group(1):name.substring(0,name.length()-3)+"r";
        int width=parts?split.group(2).length():2;
        java.util.regex.Pattern pattern=java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(prefix)+"([0-9]{1,6})"+(parts?"\\.rar":""),java.util.regex.Pattern.CASE_INSENSITIVE);
        TreeMap<Integer,File> siblings=new TreeMap<>();
        for(File file:Ops.list(src.getParentFile())){
            java.util.regex.Matcher m=pattern.matcher(file.getName());
            if(!m.matches())continue;
            Ops.regular(file);int ix=Integer.parseInt(m.group(1));
            if(ix>4096||siblings.put(ix,file)!=null)throw new IOException("Неоднозначная нумерация томов");
        }
        List<File> files=new ArrayList<>();
        if(!parts)files.add(src);
        if(siblings.isEmpty()&&parts)throw new IOException("Том недоступен");
        if(!siblings.isEmpty())for(int n=parts?1:0;n<=siblings.lastKey();n++){
            File f=siblings.get(n);
            if(f==null)throw new IOException("Отсутствует том "+prefix+String.format(Locale.ROOT,"%0"+width+"d",n)+(parts?".rar":""));
            files.add(f);
        }
        if(files.isEmpty()||!files.get(0).equals(src))throw new IOException("Выберите первый том RAR");
        return files;
    }
}
