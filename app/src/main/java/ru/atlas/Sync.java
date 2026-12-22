package ru.atlas;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.util.*;
import java.nio.file.Files;
class Sync{
    static void start(FilesActivity h){
        List<Uri> list=Network.saved(h);if(list.isEmpty()){Network.menu(h);return;}
        h.choose("Копировать недостающие файлы в…",list.stream().map(Network::label).toArray(String[]::new),i->{
            preview(h,h.dir,list.get(i));
        });
    }
    static void preview(FilesActivity h,File source,Uri tree){
        String root=DocumentsContract.getTreeDocumentId(tree);
        Sync sync=new Sync();sync.cr=h.getContentResolver();sync.tree=tree;
        h.task("Сравниваю папки",()->{
            sync.collect(source,0);
            return sync.inspect(source,root);
        },before->h.confirm("Односторонняя синхронизация",source+" → "+Network.label(tree)+
            "\nПроверено объектов • "+sync.total+". Уже есть • "+before.size()+
            ". Копируются только отсутствующие объекты, включая скрытые.","Копировать",()->
            h.task("Перепроверка версий",()->{
                File changed=firstChange(before,sync.inspect(source,root));
                if(changed==null)sync.push(source,root);
                return changed;
            },changed->{
                if(changed==null)h.toast("Скопировано • "+sync.count);
                else h.confirm("Изменилась цель • "+changed.getName(),changed+
                    "\nКопирование не начато. Заново сравнить папки и пропустить существующие версии?",
                    "Сравнить заново",()->preview(h,source,tree));
            })));
    }
    static File firstChange(Map<File,String> before,Map<File,String> now){
        Set<File> paths=new LinkedHashSet<>(before.keySet());paths.addAll(now.keySet());
        for(File path:paths)if(!Objects.equals(before.get(path),now.get(path)))return path;
        return null;
    }
    Map<File,String> inspect(File dir,String id)throws Exception{
        Map<File,String> result=new LinkedHashMap<>();
        Map<String,String> entries=children(id);
        byte[] buf=new byte[65536];
        for(File f:snapshot.get(dir)){
            Ops.check();
            String token=entries.get(f.getName());
            if(token==null)continue;
            String child=token.substring(1);
            if(token.startsWith("D")){
                result.put(f,token);
                if(f.isDirectory())result.putAll(inspect(f,child));
            }else{
                java.security.MessageDigest sha=java.security.MessageDigest.getInstance("SHA-256");
                try(InputStream in=cr.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree,child))){
                    if(in==null)throw new IOException("Не прочитан • "+f.getName());
                    for(int n;(n=in.read(buf))!=-1;){Ops.check();sha.update(buf,0,n);}
                }
                result.put(f,token+" "+Base64.getEncoder().encodeToString(sha.digest()));
            }
        }
        return result;
    }
    Uri tree;ContentResolver cr;int count,total;Map<File,List<File>> snapshot=new HashMap<>();
    void collect(File dir,int depth)throws Exception{
        if(depth>50)throw new IOException("Слишком много уровней");
        List<File> files=new ArrayList<>();snapshot.put(dir,files);
        for(File f:Ops.list(dir)){
            Ops.check();if(++total>20000)throw new IOException("Слишком много файлов");
            if(Files.isSymbolicLink(f.toPath()))continue;Ops.regular(f);files.add(f);if(f.isDirectory())collect(f,depth+1);
        }
    }
    Map<String,String> children(String id)throws Exception{
        Map<String,String> names=new HashMap<>();
        try(Cursor c=cr.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree,id),new String[]{Document.COLUMN_DISPLAY_NAME,Document.COLUMN_DOCUMENT_ID,Document.COLUMN_MIME_TYPE},null,null,null)){
            if(c==null||c.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING)||c.getExtras().containsKey(DocumentsContract.EXTRA_ERROR))
                throw new IOException("Не удалось получить полный список");
            while(c.moveToNext()){
                if(c.isNull(0)||c.isNull(1)||names.put(c.getString(0),(Document.MIME_TYPE_DIR.equals(c.getString(2))?"D":"F")+c.getString(1))!=null)
                    throw new IOException("Неоднозначная запись • "+c.getString(0));
            }
        }
        return names;
    }
    void push(File dir,String id)throws Exception{
        Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,id);
        Map<String,String> names=children(id);
        for(File f:snapshot.get(dir)){
            Ops.check();Ops.regular(f);String name=f.getName();
            if(names.containsKey(name)){if(f.isDirectory()&&names.get(name).startsWith("D"))push(f,names.get(name).substring(1));continue;}
            Uri dest=DocumentsContract.createDocument(cr,parent,f.isDirectory()?Document.MIME_TYPE_DIR:Share.type(f),name);
            if(dest==null)throw new IOException("Запись недоступна");
            if(f.isDirectory())push(f,DocumentsContract.getDocumentId(dest));
            else try(InputStream in=new FileInputStream(f);OutputStream out=cr.openOutputStream(dest)){
                Ops.pipe(in,out,Long.MAX_VALUE);count++;
            }catch(Exception e){try{DocumentsContract.deleteDocument(cr,dest);}catch(Exception ignored){}throw e;}
        }
    }
}
