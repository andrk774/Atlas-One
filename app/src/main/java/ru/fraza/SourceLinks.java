package ru.fraza;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.widget.Toast;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

/** Card columns 3 and 4 store video and book URIs. Column 7 is optional on older cards. */
public final class SourceLinks {
    static String label(String uri){
        return "Источник "+UUID.nameUUIDFromBytes(uri.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString().substring(0,8);
    }
    static long[] range(long mark,long duration,int before,int after){
        long middle=Math.max(0,Math.min(mark,duration));
        return new long[]{Math.max(0,middle-1000L*before),Math.min(duration,middle+1000L*after)};
    }
    static void preview(Main a,Uri uri,long mark,int before,int after){
        if(!"content".equals(uri.getScheme())){a.say("Выберите локальное видео");return;}
        android.widget.VideoView video=new android.widget.VideoView(a);
        android.widget.FrameLayout box=new android.widget.FrameLayout(a);box.addView(video,-1,a.dp(230));
        android.app.AlertDialog dialog=new ru.tools.FieldDialog(a).setTitle(label(uri.toString())).setView(box)
            .setPositiveButton("Закрыть",null).setNeutralButton("Снова",null).show();
        android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
        dialog.setOnDismissListener(d->{ui.removeCallbacksAndMessages(null);video.stopPlayback();});
        video.setOnErrorListener((p,w,e)->{a.say("Не удалось открыть видео. Проверьте доступ к источнику");dialog.dismiss();return true;});
        video.setOnPreparedListener(p->{
            if(!dialog.isShowing())return;
            long[] span=range(mark,p.getDuration(),before,after);
            if(span[0]>=span[1]){a.say("Время вне видео");dialog.dismiss();return;}
            Runnable stop=new Runnable(){public void run(){
                if(!dialog.isShowing())return;
                if(video.getCurrentPosition()>=span[1]||!video.isPlaying()){video.pause();return;}
                ui.postDelayed(this,35);
            }};
            Runnable play=()->{
                ui.removeCallbacksAndMessages(null);
                p.seekTo(span[0],android.media.MediaPlayer.SEEK_CLOSEST);
            };
            p.setOnSeekCompleteListener(player->{
                if(!dialog.isShowing())return;
                video.start();ui.postDelayed(stop,35);
            });
            dialog.getButton(-3).setOnClickListener(v->play.run());play.run();
        });
        video.setVideoURI(uri);
    }
    private final String old;
    private final Uri next;
    private final boolean book;
    private final Map<String,String> before,after=new LinkedHashMap<>();
    private boolean excerpts;
    final int count;
    private SourceLinks(String old,Uri next,boolean book,Map<String,String> rows){
        this.old=old;this.next=next;this.book=book;before=rows;
        count=rows.size()-(rows.containsKey("undoCard")?1:0);
    }
    static String hash(InputStream source)throws Exception{
        if(source==null)throw new IOException("Нет доступа к файлу");
        try(InputStream in=source){
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            byte[] bytes=new byte[65536];
            boolean empty=true;
            for(int n;(n=in.read(bytes))!=-1;){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                if(n==0)throw new IOException("Чтение остановлено");
                digest.update(bytes,0,n);empty=false;
            }
            if(empty)throw new IOException("Файл пуст");
            return Base64.getEncoder().encodeToString(digest.digest());
        }
    }
    static void fingerprint(Activity host,String id,Uri source,String original){
        Context app=host.getApplicationContext();
        SharedPreferences cards=ru.atlas.one.LocalUsers.prefs(host,"data.fraza");
        ru.tools.StudioUI.submit(host,()->{
            try{
                String digest=hash(app.getContentResolver().openInputStream(source));
                String updated=new JSONArray(original).put(7,digest).toString();
                host.runOnUiThread(()->{
                    if(original.equals(cards.getString(id,"")))cards.edit().putString(id,updated).apply();
                });
            }catch(Exception unavailable){
                host.runOnUiThread(()->{
                    if(!host.isDestroyed()&&!host.isFinishing())
                        Toast.makeText(host,"Не удалось сохранить контрольную сумму файла.",Toast.LENGTH_LONG).show();
                });
            }
        });
    }
    private static Map<String,String> linked(SharedPreferences prefs,String old,boolean book){
        Map<String,String> rows=new LinkedHashMap<>();
        for(Map.Entry<String,?> entry:prefs.getAll().entrySet()){
            String key=entry.getKey();
            if(!key.startsWith("card")&&!"undoCard".equals(key))continue;
            String raw=String.valueOf(entry.getValue());
            try{if(old.equals(new JSONArray(raw).optString(book?4:3)))rows.put(key,raw);}
            catch(JSONException ignored){}
        }
        return rows;
    }
    public static SourceLinks prepare(Context context,String old,boolean book,Uri next)throws Exception{
        if(!old.startsWith("content://")||!"content".equals(next.getScheme()))
            throw new IOException("Выберите файл через системное меню.");
        SharedPreferences cards=ru.atlas.one.LocalUsers.prefs(context,"data.fraza");
        SourceLinks change=new SourceLinks(old,next,book,linked(cards,old,book));
        if(change.count==0)throw new IOException("Нет связанных карточек во «Фразе».");
        ContentResolver resolver=context.getContentResolver();
        String digest=hash(resolver.openInputStream(next));
        boolean known=false;
        for(Map.Entry<String,String> entry:change.before.entrySet()){
            JSONArray row=new JSONArray(entry.getValue());
            String saved=row.optString(7);
            if(!saved.isEmpty()){
                if(!digest.equals(saved))throw mismatch();
                known=true;
            }
            row.put(book?4:3,next.toString()).put(7,digest);
            change.after.put(entry.getKey(),row.toString());
        }
        if(!known){
            String previous=null;
            try{previous=hash(resolver.openInputStream(Uri.parse(old)));}
            catch(IOException|SecurityException unavailable){ /* A moved document may no longer exist. */ }
            if(previous!=null){
                if(!previous.equals(digest))throw mismatch();
            }else{
                if(!book)throw new IOException("У старых карточек нет контрольной суммы, а исходное видео недоступно. Проверить совпадение нельзя.");
                Map<Integer,Integer> chapters=new HashMap<>();
                String[] parts=ru.reader.Main.paragraphs(context,next,chapters);
                for(String raw:change.before.values()){
                    JSONArray row=new JSONArray(raw);
                    int index=row.optInt(5,-1),chapter=row.optInt(6);
                    String phrase=row.optString(0).trim();
                    if(index<0||index>=parts.length||phrase.length()<8||!parts[index].contains(phrase)
                        ||chapter>0&&chapter!=chapters.getOrDefault(index,0))throw mismatch();
                }
                change.excerpts=true;
            }
        }
        return change;
    }
    private static IOException mismatch(){return new IOException("Источник не совпадает. Карточки не изменены.");}
    boolean apply(Context context){
        SharedPreferences cards=ru.atlas.one.LocalUsers.prefs(context,"data.fraza");
        if(!before.equals(linked(cards,old,book)))return false;
        SharedPreferences.Editor editor=cards.edit();
        for(Map.Entry<String,String> entry:after.entrySet())editor.putString(entry.getKey(),entry.getValue());
        editor.apply();
        if(book&&!old.equals(next.toString())){
            SharedPreferences reader=context.getSharedPreferences("data.reader",0);
            SharedPreferences.Editor update=reader.edit();
            if(old.equals(reader.getString("doc","")))update.putString("doc",next.toString());
            if(reader.contains(old))update.putInt(next.toString(),reader.getInt(old,0));
            String prefix="marks."+old+".";
            for(Map.Entry<String,?> e:reader.getAll().entrySet())if(e.getKey().startsWith(prefix)){
                String suffix=e.getKey().substring(prefix.length());
                String dest="marks."+next+"."+suffix;
                if(suffix.matches("[0-9]+")&&!reader.contains(dest)&&e.getValue() instanceof String)
                    update.putString(dest,(String)e.getValue());
            }
            update.apply();
        }
        return true;
    }
    public void confirm(Activity host,Runnable done){
        String check=excerpts?"Совпали фрагменты и номера абзацев. У старых карточек нет контрольной суммы.":"Контрольная сумма SHA-256 совпала.";
        new ru.tools.FieldDialog(host).setTitle(book?"Привязать книгу?":"Привязать видео?")
            .setMessage(check+"\nОбновить карточки ("+count+") и сохранить прогресс повторения?")
            .setNegativeButton("Отмена",null).setPositiveButton("Привязать",(d,n)->{
                if(host.isDestroyed()||host.isFinishing())return;
                try{host.getContentResolver().takePersistableUriPermission(next,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
                catch(RuntimeException unavailable){
                    Toast.makeText(host,"Нет постоянного доступа к файлу. Выберите другой источник.",Toast.LENGTH_LONG).show();return;
                }
                boolean saved=apply(host);
                Toast.makeText(host,saved?"Обновлено карточек • "+count:"Карточки изменились. Повторите выбор.",Toast.LENGTH_LONG).show();
                if(saved)done.run();
            }).show();
    }
}
