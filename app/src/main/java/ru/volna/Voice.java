package ru.volna;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.speech.tts.TextToSpeech;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;
class Voice{
    final Player p;
    TextToSpeech speaker;String last="";boolean ready,busy;
    volatile boolean translate;
    private int generation;
    void cancelTranslation(){translate=busy=false;batch=-1;generation++;}
    long batch=-1;
    Voice(Player player){p=player;}
    void menu(){
        p.choose("Кино • ИИ",new String[]{speaker==null?"Читать субтитры по-русски":"Выключить озвучку",translate?"Остановить перевод":"Перевод речи • файл","ИИ-увеличение видео ×2","Отключить автопоиск субтитров","Провайдер и сервер"},i->{
            if(i==4){Provider.choose(p);return;}
            if(i==3){p.prefs().edit().remove("subsTree").apply();return;}
            if(i==0){
                if(speaker!=null){closeTts();return;}
                speaker=new TextToSpeech(p,status->{
                    if(speaker==null)return;
                    ready=status==0&&speaker.setLanguage(new Locale("ru","RU"))>=0;
                    p.hint(ready?"Читаю текущие строки. Для перевода включите перевод речи.":"Установите русский голос Android");
                });return;
            }
            if(i==1&&translate){cancelTranslation();return;}
            String server=p.prefs().getString("server","");
            if(!p.frames.local()||server.isEmpty()){p.hint("Выберите локальное видео и настройте сервер Волны");return;}
            new ru.tools.FieldDialog(p).setTitle("Передать данные?").setMessage((i==1?"Звук по 20 секунд во время просмотра":"Видео до 30 секунд и 640×480 для создания копии")+" → "+server)
                .setPositiveButton("Отправить",(d,n)->{
                    if(i==1){p.panel.cancelTranslations(false);translate=true;}
                    else p.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("video/mp4").putExtra(Intent.EXTRA_TITLE,"Volna-2x.mp4"),736);
                }).setNegativeButton("Отмена",null).show();
        });
    }
    void closeTts(){ready=false;if(speaker!=null)speaker.shutdown();speaker=null;last="";}
    void tick(long pos,String text){
        if(ready&&p.player!=null&&p.player.isPlaying()&&!text.equals(last)){
            last=text;if(!last.isEmpty())speaker.speak(last,TextToSpeech.QUEUE_FLUSH,null,"volna");
        }
        if(!translate||busy||pos<0||pos/16000==batch)return;
        busy=true;batch=pos/16000;long offset=batch*16000;final int revision=generation;
        new Thread(()->{
            File file=null;
            try{
                file=Intelligence.audio(p,offset,true);
                HttpURLConnection c=(HttpURLConnection)ru.tools.AiRoute.open(p,new URL(p.prefs().getString("server","")+"/interpret"));
                c.setInstanceFollowRedirects(false);c.setReadTimeout(90000);c.setConnectTimeout(9000);c.setFixedLengthStreamingMode(file.length());c.setDoOutput(true);c.setRequestProperty("Content-Type","application/octet-stream");
                try(InputStream in=new FileInputStream(file);OutputStream out=c.getOutputStream()){Intelligence.copy(in,out);}
                TreeMap<Long,String> lines=new TreeMap<>();
                try(InputStream in=c.getInputStream()){
                    JSONArray rows=new JSONObject(new String(Library.bytes(in,1000000),"UTF-8")).getJSONArray("rows");
                    for(int i=0;i<rows.length();i++){JSONArray row=rows.getJSONArray(i);lines.put(offset+row.getLong(0),row.getString(1));}
                }finally{c.disconnect();}
                p.runOnUiThread(()->{if(p.isDestroyed()||generation!=revision)return;if(translate)p.panel.captions.lines.putAll(lines);busy=false;});
            }catch(Exception e){p.runOnUiThread(()->{if(p.isDestroyed()||generation!=revision)return;cancelTranslation();p.hint("Перевод недоступен");});}finally{if(file!=null)file.delete();}
        }).start();
    }
}
