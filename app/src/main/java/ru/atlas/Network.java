package ru.atlas;
import android.content.*;
import android.net.Uri;
import android.database.Cursor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.util.*;

final class Network {
    static List<Uri> saved(FilesActivity h){
        List<Uri> list=new ArrayList<>();
        for(UriPermission p:h.getContentResolver().getPersistedUriPermissions())
            if(p.isReadPermission()&&DocumentsContract.isTreeUri(p.getUri()))list.add(p.getUri());
        return list;
    }
    static String label(Uri tree){return tree.getAuthority()+" • "+DocumentsContract.getTreeDocumentId(tree);}
    static void menu(FilesActivity h){
        List<Uri> list=saved(h);List<String> labels=new ArrayList<>();
        labels.add("+ Подключить через Android");
        for(Uri t:list)labels.add(label(t));
        h.choose("Сетевые папки",labels.toArray(new String[0]),n->{
            if(n==0){
                h.confirm("SMB • SFTP • WebDAV","Сначала настройте подключение в приложении, которое предоставляет папки Android. В боковом меню системного окна выберите провайдера и папку.","Выбрать",()->{
                    try{h.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(67),30);}
                    catch(Exception ex){h.error(ex);}
                });return;
            }
            Uri tree=list.get(n-1);
            h.choose(label(tree),new String[]{"Обзор и загрузка","Отключить"},i->{
                if(i==0)browse(h,tree,DocumentsContract.getTreeDocumentId(tree),new ArrayList<>());
                else try{
                    for(UriPermission p:h.getContentResolver().getPersistedUriPermissions())if(tree.equals(p.getUri()))
                        h.getContentResolver().releasePersistableUriPermission(tree,p.isWritePermission()?3:1);
                }catch(Exception e){h.error(e);}
            });
        });
    }
    static void attach(FilesActivity h,Intent data){
        try{
            Uri tree=data.getData();h.getContentResolver().takePersistableUriPermission(tree,data.getFlags()&3);
            browse(h,tree,DocumentsContract.getTreeDocumentId(tree),new ArrayList<>());
        }catch(Exception e){h.error(e);}
    }
    static void browse(FilesActivity h,Uri tree,String id,List<String> parents){
        h.task("Открываю подключённую папку",()->{
            List<String[]> entries=new ArrayList<>();
            try(Cursor c=h.getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(tree,id),
                    new String[]{Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE},null,null,null)){
                if(c==null)throw new IOException("Провайдер недоступен");
                while(c.moveToNext()){
                    Ops.check();entries.add(new String[]{c.getString(0),c.getString(1),c.getString(2)});
                }
            }
            return entries;
        },entries->{
            List<String> labels=new ArrayList<>();labels.add(parents.isEmpty()?"← Подключения":"↑ Вверх");
            for(String[] x:entries)labels.add((Document.MIME_TYPE_DIR.equals(x[2])?"▸  ":"")+x[1]);
            h.choose(id,labels.toArray(new String[0]),n->{
                if(n==0){if(parents.isEmpty())menu(h);else browse(h,tree,parents.remove(parents.size()-1),parents);return;}
                String[] x=entries.get(n-1);
                if(Document.MIME_TYPE_DIR.equals(x[2])){parents.add(id);browse(h,tree,x[0],parents);}
                else h.confirm("Скачать "+x[1]+"?",h.dir.getPath(),"Скачать",()->h.importFile(DocumentsContract.buildDocumentUriUsingTree(tree,x[0])));
            });
        });
    }
    static void upload(FilesActivity h,File f){
        if(!f.isFile()){h.toast("Сначала упакуйте папку");return;}
        List<Uri> list=saved(h);if(list.isEmpty()){menu(h);return;}
        List<String> labels=new ArrayList<>();for(Uri t:list)labels.add(label(t));
        h.choose("Отправить "+f.getName(),labels.toArray(new String[0]),n->{
            Uri t=list.get(n);
            h.confirm("Отправить копию?",f+"\n→ "+label(t),"Отправить",()->h.task("Отправка",()->{
                ContentResolver cr=h.getContentResolver();
                Uri u=DocumentsContract.createDocument(cr,DocumentsContract.buildDocumentUriUsingTree(t,DocumentsContract.getTreeDocumentId(t)),Share.type(f),f.getName());
                if(u==null)throw new IOException("Нет доступа на запись");
                try(InputStream in=new FileInputStream(f);OutputStream out=cr.openOutputStream(u)){
                    if(out==null)throw new IOException("Не удалось открыть документ");
                    Ops.pipe(in,out,Long.MAX_VALUE);
                }catch(Exception e){try{DocumentsContract.deleteDocument(cr,u);}catch(Exception ignored){}throw e;}
                return true;
            },ok->h.toast("Копия отправлена")));
        });
    }
}
