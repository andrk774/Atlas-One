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
            Uri tree=list.get(i);
            h.confirm("Односторонняя синхронизация","Все вложенные файлы, включая скрытые, из "+h.dir+" → "+Network.label(tree)+". Совпадающие имена пропускаются.","Копировать",()->h.task("Синхронизация",()->{
                Sync sync=new Sync();sync.cr=h.getContentResolver();sync.tree=tree;
                sync.collect(h.dir,0);sync.push(h.dir,DocumentsContract.getTreeDocumentId(tree));return sync.count;
            },n->h.toast("Скопировано • "+n)));
        });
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
    void push(File dir,String id)throws Exception{
        Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,id);
        Map<String,String> names=new HashMap<>();
        try(Cursor c=cr.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree,id),new String[]{Document.COLUMN_DISPLAY_NAME,Document.COLUMN_DOCUMENT_ID,Document.COLUMN_MIME_TYPE},null,null,null)){
            if(c==null)throw new IOException();
            while(c.moveToNext())names.put(c.getString(0),Document.MIME_TYPE_DIR.equals(c.getString(2))?c.getString(1):null);
        }
        for(File f:snapshot.get(dir)){
            Ops.check();Ops.regular(f);String name=f.getName();
            if(names.containsKey(name)){if(f.isDirectory()&&names.get(name)!=null)push(f,names.get(name));continue;}
            Uri dest=DocumentsContract.createDocument(cr,parent,f.isDirectory()?Document.MIME_TYPE_DIR:Share.type(f),name);
            if(dest==null)throw new IOException("Запись недоступна");
            if(f.isDirectory())push(f,DocumentsContract.getDocumentId(dest));
            else try(InputStream in=new FileInputStream(f);OutputStream out=cr.openOutputStream(dest)){
                Ops.pipe(in,out,Long.MAX_VALUE);count++;
            }catch(Exception e){try{DocumentsContract.deleteDocument(cr,dest);}catch(Exception ignored){}throw e;}
        }
    }
}
