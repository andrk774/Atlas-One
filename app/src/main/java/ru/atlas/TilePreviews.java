package ru.atlas;

import android.graphics.*;
import android.util.LruCache;
import java.io.File;
import java.util.concurrent.*;

/** One decoder, bounded queue, no on-disk cache. Only ordinary local images. */
final class TilePreviews {
    final ThreadPoolExecutor work=new ThreadPoolExecutor(1,1,10,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(30),new ThreadPoolExecutor.DiscardPolicy());
    final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(4*1024*1024){
        @Override protected int sizeOf(String k,Bitmap b){return b.getAllocationByteCount();}
    };
    TilePreviews(){work.allowCoreThreadTimeOut(true);}
    static int sample(int w,int h,int edge){
        if(w<=0||h<=0||edge<1||w>65536||h>65536)return 0;
        int s=1;
        while(Math.max(w,h)/s>edge*2)s*=2;
        return s;
    }
    void load(Badge view,File f,int pixels){
        if(!"Фото".equals(view.media)||work.isShutdown())return;
        int edge=Math.min(192,pixels);
        long token=view.sequence;
        if(view.request!=null)view.request.cancel(false);
        work.purge();
        view.request=work.submit(()->{
            try{
                if(!f.isFile()||java.nio.file.Files.isSymbolicLink(f.toPath())||token!=view.sequence)return;
                String key=f.getPath()+"\0"+f.length()+"/"+f.lastModified()+"/"+edge;
                Bitmap image=cache.get(key);
                if(image==null){
                    BitmapFactory.Options opt=new BitmapFactory.Options();
                    opt.inJustDecodeBounds=true;
                    BitmapFactory.decodeFile(f.getPath(),opt);
                    int step=sample(opt.outWidth,opt.outHeight,edge);
                    if(step==0||token!=view.sequence||work.isShutdown())return;
                    opt.inSampleSize=step;opt.inJustDecodeBounds=false;
                    image=BitmapFactory.decodeFile(f.getPath(),opt);
                    if(image==null||work.isShutdown())return;
                    cache.put(key,image);
                }
                Bitmap ready=image;
                view.post(()->{if(token==view.sequence&&!work.isShutdown()){view.thumb=ready;view.invalidate();}});
            }catch(RuntimeException unreadable){/* Keep the file type badge. */}
        });
    }
    void close(){work.shutdownNow();cache.evictAll();}
}
