package ru.atlas;

import android.app.AlertDialog;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.*;
import java.util.zip.*;
import java.io.*;
import java.nio.file.*;
import java.util.function.Consumer;

final class BackupPlan {
    static final class Part{
        final File file;
        final String path;
        final long bytes,time;
        final boolean folder;
        Part(File f,String name){
            file=f;folder=f.isDirectory();path=name+(folder?"/":"");
            bytes=folder?0:f.length();time=f.lastModified();
        }
    }
    final List<Part> contents=new ArrayList<>();
    final List<String> skipped=new ArrayList<>();
    final Set<String> paths=new HashSet<>();
    long bytes;int files,visited;
    void add(File f,String key,int depth)throws IOException{
        Ops.check();
        if(++visited>20000)throw new IOException("Выберите не более 20 000 объектов");
        if(depth>80||TrashStore.inTrash(f)||Files.isSymbolicLink(f.toPath())||!f.canRead()||!f.isFile()&&!f.isDirectory()
            ||key.contains("\\")||key.contains(":")||key.startsWith("/")||Arrays.asList(key.split("/")).contains("..")){
            skipped.add(key);return;
        }
        // Apply the same component rules as Packs.safe before offering a restorable ZIP.
        try{Ops.name(f.getName());}
        catch(IOException invalid){skipped.add(key);return;}
        if(!paths.add(key))throw new IOException("Одинаковое имя в копии • "+key);
        Part part=new Part(f,key);
        if(part.folder){
            File[] children=f.listFiles();
            if(children==null){skipped.add(key);return;}
            contents.add(part);
            for(File child:children)add(child,key+"/"+child.getName(),depth+1);
        }else{contents.add(part);files++;bytes=Math.addExact(bytes,part.bytes);}
    }
    String report(){
        StringBuilder text=new StringBuilder("Файлов • "+files+"\nРазмер • "+bytes+" байт\nПропущено • "+skipped.size()+"\n");
        for(String s:skipped)text.append("\n− ").append(s);
        text.append("\n\nВ ZIP войдут только перечисленные файлы и папки. ZIP без пароля. Настройки приложений и права Android не входят.\n");
        for(Part part:contents)text.append("\n").append(part.path).append(part.folder?"":" • "+part.bytes+" Б");
        return text.toString();
    }
    File write(File dest,Ops.Progress progress)throws IOException{
        if(contents.isEmpty())throw new IOException("Нет доступных данных");
        File temp=File.createTempFile(".atlas-backup-", ".tmp",dest.getParentFile());
        byte[] buf=new byte[65536];
        try{
            try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))){
                for(Part p:contents){
                    Ops.check();progress.report(p.path);Ops.regular(p.file);
                    if(p.folder!=p.file.isDirectory()||!p.folder&&(p.file.length()!=p.bytes||p.file.lastModified()!=p.time))
                        throw new IOException("Состав изменился • "+p.path);
                    ZipEntry entry=new ZipEntry(p.path);entry.setTime(p.time);out.putNextEntry(entry);
                    if(!p.folder){
                        long count=0;
                        try(InputStream in=Files.newInputStream(p.file.toPath(),LinkOption.NOFOLLOW_LINKS)){
                            for(int n;(n=in.read(buf))!=-1;){
                                Ops.check();count+=n;
                                if(count>p.bytes)throw new IOException("Изменён файл • "+p.path);
                                out.write(buf,0,n);
                            }
                        }
                        if(count!=p.bytes||p.file.lastModified()!=p.time)throw new IOException("Файл изменился • "+p.path);
                    }
                    out.closeEntry();
                }
            }
            try(ZipFile check=new ZipFile(temp)){
                if(check.size()!=contents.size())throw new IOException("Состав ZIP изменился");
                for(Part p:contents){
                    progress.report("Проверка • "+p.path);
                    ZipEntry e=check.getEntry(p.path);
                    if(e==null||e.getSize()!=p.bytes)throw new IOException("Повреждена запись • "+p.path);
                    CRC32 crc=new CRC32();
                    try(InputStream in=check.getInputStream(e)){for(int n;(n=in.read(buf))!=-1;){Ops.check();crc.update(buf,0,n);}}
                    if(crc.getValue()!=e.getCrc())throw new IOException("Ошибка CRC • "+p.path);
                }
            }
            Ops.check();Ops.move(temp,dest);return dest;
        }finally{if(temp.exists())temp.delete();}
    }
    static void menu(FilesActivity h){
        h.choose("Резервные копии",new String[]{"Состав открытой папки","Выбрать файл","Восстановить ZIP в новую папку"},i->{
            if(i==0)preview(h,null);
            else h.tools.pick(f->{
                if(i==1)preview(h,Collections.singletonList(f));
                else if(f.getName().toLowerCase(Locale.ROOT).endsWith(".zip"))h.readArchive(f,false,null,null);
                else h.toast("Выберите ZIP");
            });
        });
    }
    static void preview(FilesActivity h,List<File> selected){
        if(h.root)return;
        final File dir=h.dir;
        h.task("Проверяю состав",()->{
            BackupPlan plan=new BackupPlan();
            for(File f:selected==null?Arrays.asList(Ops.list(dir)):selected)plan.add(f,f.getName(),0);
            return plan;
        },plan->{
            TextView t=h.text(plan.report(),14,FilesActivity.WHITE);
            t.setPadding(h.dp(20),h.dp(14),h.dp(20),h.dp(14));t.setTextIsSelectable(true);t.setSingleLine(false);
            ScrollView scroll=new ScrollView(h);scroll.addView(t);
            AlertDialog.Builder b=new ru.tools.FieldDialog(h).setTitle("Состав копии").setView(scroll).setNegativeButton("Отмена",null);
            if(!plan.contents.isEmpty())b.setPositiveButton("Создать ZIP",(dialog,i)->h.ask("Сохранить рядом с файлами","Backup-"+System.currentTimeMillis()+".zip",name->{
                if(name.isEmpty())return;
                h.task("Создаю и проверяю ZIP",()->plan.write(Ops.child(dir,name.toLowerCase(Locale.ROOT).endsWith(".zip")?name:name+".zip"),h::progress),
                    file->{h.toast("ZIP проверен • "+file.getName());h.go(dir);});
            }));
            b.show();
        });
    }
}
