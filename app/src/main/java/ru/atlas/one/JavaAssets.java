package ru.atlas.one;

import android.graphics.*;
import android.media.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Only assets from the original archive. Never pass a guest string to a file or URI API. */
final class JavaAssets {
    final Map<String,Bitmap> images=new java.util.concurrent.ConcurrentHashMap<>();
    final Map<String,byte[]> sounds=new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<Integer,MediaPlayer> players=new HashMap<>();
    private int available=12<<20;
    private void load(ZipFile jar,String name,boolean image)throws IOException{
        if((image?images:sounds).containsKey(name))return;
        ZipEntry entry=jar.getEntry(name);
        if(!JavaGame.candidate(name)||entry==null||entry.getSize()>JavaGame.MAX_RESOURCE)throw new IOException("Недоступный ресурс JAR");
        byte[] bytes=JavaLibrary.read(jar.getInputStream(entry),JavaGame.MAX_RESOURCE);
        int[] shape=JavaGame.format(bytes);
        if(shape==null||image!=(shape[0]>0))throw new IOException("Неизвестный формат в JAR");
        int cost=image?shape[0]*shape[1]*4:bytes.length;
        if(cost>available||images.size()+sounds.size()>=128)throw new IOException("Лимит ресурсов игры 12 МиБ");
        available-=cost;
        if(!image){sounds.put(name,bytes);return;}
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
        if(options.outWidth!=shape[0]||options.outHeight!=shape[1])throw new IOException("Повреждён PNG");
        options.inJustDecodeBounds=false;options.inPreferredConfig=Bitmap.Config.ARGB_8888;
        Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
        if(bitmap==null)throw new IOException("Не удалось прочитать PNG");
        images.put(name,bitmap);
    }
    void prepare(File file,JavaSandbox.Frame frame)throws IOException{
        Set<String> png=new LinkedHashSet<>(),audio=new LinkedHashSet<>();
        for(String line:frame.draw)if(line.startsWith("region ")){
            String name=line.split(" ",10)[9];if(!images.containsKey(name))png.add(name);
        }
        for(String line:frame.audio){
            String name=line.split(" ",3)[2];if(!sounds.containsKey(name))audio.add(name);
        }
        if(!png.isEmpty()||!audio.isEmpty())try(ZipFile jar=new ZipFile(file)){
            for(String name:png)load(jar,name,true);
            for(String name:audio)load(jar,name,false);
        }
    }
    static final class Source extends MediaDataSource {
        private final byte[] data;
        Source(byte[] data){this.data=data;}
        @Override public long getSize(){return data.length;}
        @Override public int readAt(long at,byte[] target,int offset,int size){
            if(at<0||at>=data.length)return -1;
            int n=Math.min(size,data.length-(int)at);System.arraycopy(data,(int)at,target,offset,n);return n;
        }
        @Override public void close(){}
    }
    private void release(int id,MediaPlayer player){
        if(players.get(id)==player){players.remove(id);player.release();}
    }
    void play(List<String> events,Runnable failed){
        for(String event:events){
            String[] parts=event.split(" ",3);int id=Integer.parseInt(parts[0]),loops=Integer.parseInt(parts[1]);
            MediaPlayer old=players.remove(id);if(old!=null)old.release();
            if(loops==0)continue;
            if(players.size()>=4){failed.run();continue;}
            MediaPlayer player=new MediaPlayer();players.put(id,player);
            try{
                player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
                player.setDataSource(new Source(sounds.get(parts[2])));
                player.setOnPreparedListener(p->{if(players.get(id)==p){p.setLooping(loops<0);p.start();}});
                int[] left={loops};
                player.setOnCompletionListener(p->{
                    if(players.get(id)!=p)return;
                    if(--left[0]>0)p.start();else release(id,p);
                });
                player.setOnErrorListener((p,what,extra)->{release(id,p);failed.run();return true;});
                player.prepareAsync();
            }catch(RuntimeException ex){release(id,player);failed.run();}
        }
    }
    void stop(){
        for(MediaPlayer player:players.values())player.release();
        players.clear();
    }
    static void region(Canvas canvas,Paint paint,Bitmap png,float x,float y,int width,int height,int sx,int sy,int transform){
        if(png==null||width<=0||height<=0||sx<0||sy<0||sx>png.getWidth()-width||sy>png.getHeight()-height)return;
        canvas.save();
        canvas.translate(x,y);
        // MIDP TRANS_* flags flip the source axes before any axis swap.
        if((transform&4)!=0){canvas.rotate(90);canvas.scale(1,-1);}
        if((transform&2)!=0){canvas.translate(width,0);canvas.scale(-1,1);}
        if((transform&1)!=0){canvas.translate(0,height);canvas.scale(1,-1);}
        canvas.drawBitmap(png,new Rect(sx,sy,sx+width,sy+height),new Rect(0,0,width,height),paint);
        canvas.restore();
    }
}
