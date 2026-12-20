package ru.unity;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;
import static ru.unity.UnityFile.*;

/** Keeps document access scoped to grants from the system picker. */
final class Documents {
    private final ContentResolver resolver;
    private final Catalog catalog;
    private final Set<String> folders=new HashSet<>();
    Documents(ContentResolver resolver,Catalog catalog){this.resolver=resolver;this.catalog=catalog;}
    private Catalog.Source source(Uri uri,String name)throws IOException{
        need("content".equals(uri.getScheme()),"Выберите локальный документ");
        return new Catalog.Source(name,null,()->resolver.openInputStream(uri));
    }
    void single(Uri uri)throws IOException{
        String name="__data";
        try(Cursor c=resolver.query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))name=c.getString(0);
        }
        Catalog.Source s=source(uri,baseName(name));
        String mime=resolver.getType(uri);
        String lower=name.toLowerCase(Locale.ROOT);
        catalog.apk=lower.endsWith(".apk")||"application/vnd.android.package-archive".equals(mime);
        if(catalog.apk||lower.endsWith(".zip")||"application/zip".equals(mime))catalog.archive(s);
        else catalog.add(s,true);
    }
    void tree(Uri root)throws IOException{
        String id=DocumentsContract.getTreeDocumentId(root),prefix="";
        // The picker may grant Assets itself instead of the project directory.
        Uri document=DocumentsContract.buildDocumentUriUsingTree(root,id);
        try(Cursor c=resolver.query(document,new String[]{Document.COLUMN_DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))prefix=Catalog.projectRoot(c.getString(0));
        }catch(IllegalArgumentException|SecurityException|UnsupportedOperationException ignored){
            // Some providers expose child listings only.
        }
        folder(root,id,prefix,0);
    }
    private void folder(Uri root,String id,String prefix,int depth)throws IOException{
        check();need(depth<=24&&folders.size()<4096,"Выберите меньшую папку");
        if(!folders.add(id))return;
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(root,id);
        String[] fields={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE};
        List<String[]> next=new ArrayList<>();
        try(Cursor c=resolver.query(children,fields,null,null,null)){
            need(c!=null,"Папка недоступна");
            while(c.moveToNext()){
                check();String child=c.getString(0),name=c.getString(1);
                if(name==null||name.equals(".")||name.equals("..")||name.contains("/")||name.contains("\\"))continue;
                if(Document.MIME_TYPE_DIR.equals(c.getString(2))){
                    need(next.size()<4096,"Слишком много подпапок");next.add(new String[]{child,prefix+name+"/"});
                }else catalog.add(source(DocumentsContract.buildDocumentUriUsingTree(root,child),prefix+name),false);
            }
        }
        for(String[] pair:next)folder(root,pair[0],pair[1],depth+1);
    }
}
