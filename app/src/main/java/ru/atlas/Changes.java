package ru.atlas;
import java.io.*;
import java.util.*;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

final class Changes {
    static void edit(File src,File dest,File add,String name,String replacement)throws IOException{
        File tmp=File.createTempFile(".change-",".zip",dest.getParentFile());
        try{
            try(InputStream in=new FileInputStream(src);OutputStream out=new FileOutputStream(tmp)){
                Ops.pipe(in,out,Long.MAX_VALUE);
            }
            try(ZipFile zip=new ZipFile(tmp)){
                if(zip.isEncrypted()||zip.isSplitArchive())throw new IOException("Для правки нужен обычный ZIP без пароля и томов");
                if(add!=null){
                    Ops.regular(add);
                    if(!add.isFile()||zip.getFileHeader(add.getName())!=null)throw new IOException("Имя занято или выбран каталог");
                    zip.addFile(add);
                }else{
                    FileHeader entry=zip.getFileHeader(name);
                    if(entry==null||entry.isDirectory())throw new IOException("Выберите файл");
                    if(replacement==null)zip.removeFile(entry);
                    else{
                        String fresh=name.substring(0,name.lastIndexOf('/')+1)+Ops.name(replacement);
                        if(zip.getFileHeader(fresh)!=null)throw new IOException("Имя занято");
                        zip.renameFile(entry,fresh);
                    }
                }
            }
            Packs.verify(tmp,null,t->{});Ops.move(tmp,dest);
        }finally{tmp.delete();}
    }
    static Map<File,File> plan(List<File> items,String pattern)throws IOException{
        return plan(items,pattern,false,new ArrayList<>());
    }
    static Map<File,File> plan(List<File> items,String pattern,boolean fallback,List<String> missing)throws IOException{
        Map<File,File> result=candidates(items,pattern,fallback,missing);
        validate(result);return result;
    }
    static void validate(Map<File,File> result)throws IOException{
        Set<File> seen=new HashSet<>();
        for(File dest:result.values()){
            Ops.child(dest.getParentFile(),dest.getName());
            if(!seen.add(dest))throw new IOException("Повтор имени • "+dest.getName());
        }
    }
    static Map<File,File> candidates(List<File> items,String pattern,boolean fallback,List<String> missing)throws IOException{
        Map<File,File> result=new LinkedHashMap<>();int i=0;
        for(File f:items){
            Ops.regular(f);
            if(!items.get(0).getParentFile().equals(f.getParentFile()))throw new IOException("Выберите объекты в одной папке");
            String s=f.getName();int dot=f.isDirectory()?-1:s.lastIndexOf('.');
            String base=dot>0?s.substring(0,dot):s;
            String fmt=pattern;
            if(pattern.contains("{дата}")){
                String date=null;
                if(f.isFile())try{
                    android.media.ExifInterface exif=new android.media.ExifInterface(f.getPath());
                    date=exif.getAttribute(android.media.ExifInterface.TAG_DATETIME_ORIGINAL);
                }catch(IOException ignored){}
                if(date==null||!date.matches("[0-9]{4}:[0-9]{2}:[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}")){
                    missing.add(s);if(!fallback)continue;
                    date=new java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss",Locale.ROOT).format(new Date(f.lastModified()));
                }
                fmt=fmt.replace("{дата}",date.replace(':','-').replace(' ','_'));
            }
            String dest=fmt.replace("#",String.format(Locale.ROOT,"%03d",++i)).replace("*",base)+(dot>0?s.substring(dot):"");
            if(dest.equals(s))continue;
            result.put(f,new File(f.getParentFile(),Ops.name(dest)));
        }
        if(result.isEmpty()&&missing.isEmpty())throw new IOException("Нет изменений");return result;
    }
    static void rename(Map<File,File> plan)throws IOException{
        validate(plan);
        List<File> changed=new ArrayList<>();
        try{for(File f:plan.keySet()){Ops.check();Ops.move(f,plan.get(f));changed.add(f);}}
        catch(IOException e){
            Collections.reverse(changed);
            for(File f:changed)try{Ops.move(plan.get(f),f);}catch(IOException ex){e.addSuppressed(ex);}
            throw e;
        }
    }
}
