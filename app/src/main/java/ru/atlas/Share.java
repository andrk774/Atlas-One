package ru.atlas;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.*;
import java.util.*;

public class Share extends ContentProvider {
    static String type(File f){
        String name=f.getName().toLowerCase(Locale.ROOT);
        String media=ru.tools.Formats.mime(name);if(!media.isEmpty())return media;
        String mime=MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(name.lastIndexOf('.')+1));
        return mime==null?"application/octet-stream":mime;
    }
    static Uri uri(File file)throws IOException{
        return new Uri.Builder().scheme("content").authority("ru.atlas.one.files").appendPath(file.getCanonicalPath()).appendPath(file.getName()).build();
    }
    public boolean onCreate(){return true;}
    File file(Uri u){
        try{
            if(u.getPathSegments().size()!=2)throw new SecurityException();
            File file=new File(u.getPathSegments().get(0)).getCanonicalFile();
            if(!file.getPath().equals(u.getPathSegments().get(0))||!file.isFile()||!file.getName().equals(u.getLastPathSegment()))throw new SecurityException();
            if(file.toPath().startsWith(new File(getContext().getFilesDir(),"local").toPath())||
                file.toPath().startsWith(Environment.getExternalStorageDirectory().toPath())||
                file.getPath().startsWith("/storage/"))return file;
        }catch(IOException ignored){}
        throw new SecurityException();
    }
    public String getType(Uri u){return type(file(u));}
    public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Cursor query(Uri u,String[] cols,String sel,String[] args,String sort){
        File f=file(u);
        if(cols==null)cols=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor c=new MatrixCursor(cols);MatrixCursor.RowBuilder b=c.newRow();
        for(String col:cols){
            if(OpenableColumns.SIZE.equals(col))b.add(f.length());
            else if(OpenableColumns.DISPLAY_NAME.equals(col))b.add(f.getName());else b.add(null);
        }
        return c;
    }
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
}
