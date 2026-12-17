package ru.atlas;

import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.os.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

final class CleanDevice implements CleanScan.Platform {
    final Context context;
    final SharedPreferences prefs;
    CleanDevice(Context c){
        context=c.getApplicationContext();
        prefs=context.getSharedPreferences("settings",0);
    }
    @Override public boolean packageUnknown(String id){
        try{context.getPackageManager().getApplicationInfo(id,0);return false;}
        catch(PackageManager.NameNotFoundException|SecurityException ignored){return true;}
    }
    @Override public void progress(int count,String stage)throws IOException{Ops.check();}
    static Bitmap thumb(File f,int side)throws IOException {
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        try(InputStream in=new FileInputStream(f)){BitmapFactory.decodeStream(in,null,opts);}
        if(opts.outWidth<=0||opts.outHeight<=0)return null;
        int longest=Math.max(opts.outWidth,opts.outHeight);
        opts.inSampleSize=1;
        while(longest/opts.inSampleSize>side*2)opts.inSampleSize*=2;
        opts.inJustDecodeBounds=false;
        try(InputStream in=new FileInputStream(f)){return BitmapFactory.decodeStream(in,null,opts);}
    }
    @Override public CleanScan.Photo photo(File f)throws IOException{
        Bitmap b=thumb(f,60);
        if(b==null)return null;
        try{
            int ratio=Math.round(b.getWidth()*100f/b.getHeight());
            Bitmap s=Bitmap.createScaledBitmap(b,9,8,true);
            try{
                int r=0,g=0,blue=0;long bits=0;
                for(int y=0;y<8;y++){
                    int last=0;
                    for(int x=0;x<9;x++){
                        int c=s.getPixel(x,y);
                        r+=Color.red(c);g+=Color.green(c);blue+=Color.blue(c);
                        int light=Color.red(c)*3+Color.green(c)*6+Color.blue(c);
                        if(x>0)bits=(bits<<1)|(light>last?1L:0L);
                        last=light;
                    }
                }
                return new CleanScan.Photo(bits,r/72,g/72,blue/72,ratio);
            }finally{if(b!=s)s.recycle();}
        }finally{b.recycle();}
    }
    Set<String> excluded(){return new HashSet<>(prefs.getStringSet("clean.exclude",Collections.emptySet()));}
    CleanScan scan(File root,CleanScan.Platform platform)throws IOException{
        File f=root.getCanonicalFile();
        if(!root.getAbsoluteFile().equals(f))throw new IOException("Путь к папке изменился");
        return new CleanScan(platform,System.currentTimeMillis(),excluded()).run(f,f.equals(context.getCacheDir().getCanonicalFile()));
    }
    // The record is compatible with FilesActivity.trashMenu. Journal the destination before moving.
    File trash(CleanScan.Item x)throws IOException{
        x.check(excluded());
        File file=x.file;
        File dir=new File(file.getParentFile(),".AtlasTrash");
        if(Files.isSymbolicLink(dir.toPath())||(!dir.isDirectory()&&!dir.mkdir()))throw new IOException("Корзина недоступна");
        String id=UUID.randomUUID().toString();
        File record=Ops.child(dir,id);
        if(!record.mkdir())throw new IOException("Не удалось открыть корзину");
        File dest=new File(record,file.getName());
        boolean moved=false;
        try{
            if(!record.getCanonicalFile().equals(record)||!x.stable())throw new IOException("Файл изменился");
            if(!prefs.edit().putString("trash:"+id,dest.getPath()).commit())throw new IOException("Не удалось сохранить путь восстановления");
            Ops.check();
            if(!x.stable()||CleanScan.ignored(file,excluded()))throw new IOException("Файл изменился");
            Ops.move(file,dest);moved=true;
            return dest;
        }finally{
            if(!moved){
                if(!dest.exists())prefs.edit().remove("trash:"+id).commit();
                record.delete();
            }
        }
    }
    // Only this session's individually confirmed files can be purged. Never recurse.
    void resolve(CleanScan.Item item,File dest,boolean restore)throws IOException{
        File record=dest.getParentFile();
        String key="trash:"+record.getName();
        if(!dest.getPath().equals(prefs.getString(key,null))||!dest.getCanonicalFile().equals(dest)
            ||!new File(item.file.getParentFile(),".AtlasTrash").equals(record.getParentFile())
            ||!item.file.getName().equals(dest.getName()))throw new IOException("Запись корзины изменилась");
        java.nio.file.attribute.BasicFileAttributes a=CleanScan.attrs(dest);
        if(!a.isRegularFile()||a.size()!=item.bytes||a.lastModifiedTime().toMillis()!=item.time||
            !Objects.equals(a.fileKey(),item.key))throw new IOException("Файл в корзине изменился");
        if(restore)Ops.move(dest,Ops.child(item.file.getParentFile(),item.file.getName()));
        else{
            item.checkCopy(dest);
            Files.delete(dest.toPath());
        }
        record.delete();prefs.edit().remove(key).commit();
    }
    static final class Cache {
        final String id;final long bytes;
        Cache(String id,long size){this.id=id;bytes=size;}
    }
    // Optional, user-initiated inventory of external app caches. Android owns cache clearing.
    static List<Cache> cacheSizes()throws IOException{
        Root.verify();
        File parent=new File(Environment.getExternalStorageDirectory(),"Android/data");
        String path=Root.path(parent);
        ByteArrayOutputStream output=new ByteArrayOutputStream();
        Root.run("cd "+path+" && /system/bin/du -sk ./*/cache",output,2L<<20,120);
        List<Cache> result=new ArrayList<>();
        for(String line:output.toString("UTF-8").split("\n")){
            String[] parts=line.trim().split("\\s+",2);
            if(parts.length!=2||!parts[1].matches("[.]/[A-Za-z0-9_]+([.][A-Za-z0-9_]+)+/cache"))continue;
            try{
                long kb=Long.parseLong(parts[0]);
                if(kb>0&&kb<Long.MAX_VALUE/1024)result.add(new Cache(parts[1].split("/")[1],kb*1024));
            }catch(NumberFormatException ignored){}
        }
        result.sort(Comparator.comparingLong((Cache x)->x.bytes).reversed());
        return result;
    }
}
