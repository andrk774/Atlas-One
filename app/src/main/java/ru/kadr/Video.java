package ru.kadr;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import java.io.*;
public class Video extends ContentProvider {
    static File dir(Context c){File d=new File(c.getFilesDir(),"recordings");d.mkdirs();return d;}
    static Uri uri(File f){return new Uri.Builder().scheme("content").authority("ru.atlas.one.video").appendPath(f.getName()).build();}
    public boolean onCreate(){return true;}
    File resolve(Uri u){
        String n=u.getLastPathSegment();
        if(n==null||!n.matches("Kadr-[0-9]+[.]mp4"))throw new SecurityException();
        return new File(dir(getContext()),n);
    }
    public String getType(Uri u){return "video/mp4";}
    public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!mode.equals("r"))throw new SecurityException();return ParcelFileDescriptor.open(resolve(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Cursor query(Uri uri,String[] cols,String where,String[] args,String order){
        File f=resolve(uri);if(cols==null)cols=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor cursor=new MatrixCursor(cols);MatrixCursor.RowBuilder row=cursor.newRow();
        for(String col:cols){if(col.equals(OpenableColumns.DISPLAY_NAME))row.add(f.getName());else if(col.equals(OpenableColumns.SIZE))row.add(f.length());else row.add(null);}
        return cursor;
    }
    public int delete(Uri u,String w,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String w,String[] a){throw new UnsupportedOperationException();}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
}
