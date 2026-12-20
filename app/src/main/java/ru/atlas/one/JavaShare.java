package ru.atlas.one;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Single-file, read-only grants for explicitly selected external Java applications. */
public final class JavaShare extends ContentProvider {
    static File dir(Context c){return new File(c.getFilesDir(),"java-center");}
    static Uri uri(String id,String name){
        return new Uri.Builder().scheme("content").authority("ru.atlas.one.javashare").appendPath(id)
            .appendPath(JavaLibrary.clean(name).replaceAll("[^\\p{L}0-9._ -]","_")).build();
    }
    File file(Uri uri){
        if(uri.getPathSegments().size()!=2)throw new SecurityException();
        String id=uri.getPathSegments().get(0);
        if(!id.matches(JavaLibrary.ID))throw new SecurityException();
        File f=new File(dir(getContext()),id);
        if(!f.isFile())throw new SecurityException();return f;
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){
        switch(JavaLibrary.ext(file(uri).getName())){
        case "jar":return "application/java-archive";
        case "class":return "application/java-vm";
        case "jad":return "text/vnd.sun.j2me.app-descriptor";
        default:return "text/x-java-source";
        }
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] columns,String s,String[] args,String sort){
        File f=file(uri);
        if(columns==null)columns=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor data=new MatrixCursor(columns);
        MatrixCursor.RowBuilder row=data.newRow();
        for(String col:columns)row.add(OpenableColumns.DISPLAY_NAME.equals(col)?uri.getLastPathSegment():OpenableColumns.SIZE.equals(col)?f.length():null);
        return data;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
