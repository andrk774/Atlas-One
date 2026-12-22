package ru.kadr;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import java.io.*;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
public class Video extends ContentProvider {
    static File sheet(Context c,File file)throws Exception{
        MediaMetadataRetriever reader=new MediaMetadataRetriever();
        Bitmap page=Bitmap.createBitmap(1200,1080,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(page);canvas.drawColor(0xff101721);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        paint.setColor(Color.WHITE);paint.setTextSize(18);paint.setTypeface(Typeface.MONOSPACE);
        File dest=new File(dir(c),"Кадры-"+System.currentTimeMillis()+".png");
        boolean complete=false;
        try{
            reader.setDataSource(file.getPath());
            long duration=Long.parseLong(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            for(int i=0;i<12;i++){
                int x=i%3*400,y=i/3*270;
                long ms=duration*(2*i+1)/24;
                Bitmap frame=Build.VERSION.SDK_INT>=27?
                    reader.getScaledFrameAtTime(ms*1000,MediaMetadataRetriever.OPTION_CLOSEST,384,222):
                    reader.getFrameAtTime(ms*1000,MediaMetadataRetriever.OPTION_CLOSEST);
                if(frame==null)throw new IOException("Кадр недоступен");
                float ratio=Math.min(384f/frame.getWidth(),222f/frame.getHeight());
                float halfW=frame.getWidth()*ratio/2,halfH=frame.getHeight()*ratio/2;
                canvas.drawBitmap(frame,null,new RectF(x+200-halfW,y+119-halfH,x+200+halfW,y+119+halfH),paint);
                frame.recycle();canvas.drawText(Studio.stamp(ms),x+8,y+255,paint);
            }
            try(FileOutputStream out=new FileOutputStream(dest)){
                if(!page.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("Не удалось создать PNG");
            }
            complete=true;return dest;
        }finally{if(!complete)dest.delete();page.recycle();reader.release();}
    }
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
