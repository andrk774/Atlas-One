package ru.volna;

import android.app.*;
import android.media.*;
import android.net.Uri;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.util.*;
import org.json.*;

final class Intelligence {
    static void menu(Player p){
        p.choose("ИИ • "+Provider.names[Provider.current(p)],new String[]{"Провайдер и ключ API","Создать субтитры по звуку","Перевести субтитры на русский","Краткое содержание по субтитрам","Найти сцену по описанию","Определить музыку по фрагменту","Перевод во время просмотра","Подавить шум • сохранить M4A","Остановить перевод"},i->{
            if(i==8){p.panel.cancelTranslations(false);p.hint("Перевод остановлен");return;}
            if(i==0){Provider.choose(p);return;}
            Provider api=new Provider(p,Provider.current(p));
            if((i==1&&(api.id==2||api.id==3||api.id==5||api.id==6))||i==5||i==7)api=new Provider(p,0);
            String url=api.url;
            if(url.isEmpty()){p.hint("Для этой функции настройте "+Provider.names[api.id]);return;}
            final Provider selected=api;
            if((i==1||i==5||i==7)&&!p.frames.local()){p.hint("Требуется локальный файл");return;}
            if(i!=1&&i!=5&&i!=7&&p.panel.captions.lines.isEmpty()){p.hint("Сначала загрузите или создайте субтитры");return;}
            String what=(i==1||i==7)?"звуковую дорожку файла":i==5?"20 секунд звука":i==6?"последовательные фрагменты субтитров до закрытия плеера":"текст субтитров";
            new ru.tools.FieldDialog(p).setTitle("Передача данных").setMessage("Отправить "+what+" на "+url+"?"+(selected.id==0?"":" Провайдер может списать плату за каждый запрос. Для перевода длинного текста будет несколько запросов.")+(i==5?" Для распознавания сервер обратится к AcoustID с отпечатком аудио.":""))
                .setPositiveButton("Отправить",(d,n)->{
                    if(i==7){
                        try{p.startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).setType("audio/mp4").putExtra(android.content.Intent.EXTRA_TITLE,"Volna-clean.m4a"),34);}
                        catch(Exception ex){p.hint("Нет выбора файла");}
                        return;
                    }
                    if(i==4)p.ask("Опишите сцену","Кто-то ищет поезд",q->run(p,selected,i,q));
                    else if(i==6){p.panel.cancelTranslations(false);p.panel.translation=selected;p.panel.pending=false;p.panel.batch=-1;translate(p,p.player.getTime());}
                    else run(p,selected,i,"");
                }).setNegativeButton("Отмена",null).show();
        });
    }
    static void translate(Player p,long time){
        Controls panel=p.panel;
        if(panel.translation==null||panel.pending||time<0||time/30000==panel.batch)return;
        panel.batch=time/30000;panel.pending=true;
        run(p,panel.translation,6,"");
    }
    static File audio(Player p,long offset,boolean clip)throws Exception{
        File temp=File.createTempFile("sound",".mp4",p.getCacheDir());
        MediaExtractor ex=new MediaExtractor();MediaMuxer mux=null;boolean ok=false;
        try{
            ex.setDataSource(p,p.uri,null);int index=-1;
            for(int i=0;i<ex.getTrackCount();i++)if(ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME).startsWith("audio/")){index=i;break;}
            if(index<0)throw new IOException();
            ex.selectTrack(index);
            if(clip)ex.seekTo(offset*1000,MediaExtractor.SEEK_TO_CLOSEST_SYNC);
            mux=new MediaMuxer(temp.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int dest=mux.addTrack(ex.getTrackFormat(index));mux.start();
            ByteBuffer buf=ByteBuffer.allocateDirect(1024*1024);MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            long start=ex.getSampleTime(),total=0;
            while(ex.getSampleTime()>=0){
                long t=ex.getSampleTime()-start;
                if(clip&&t>20000000)break;
                buf.clear();int size=ex.readSampleData(buf,0);if(size<0)break;
                if((total+=size)>128000000||p.isDestroyed())throw new IOException();
                info.set(0,size,t,0);mux.writeSampleData(dest,buf,info);ex.advance();
            }
            mux.stop();ok=true;return temp;
        }finally{ex.release();if(mux!=null)mux.release();if(!ok)temp.delete();}
    }
    static void run(Player p,Provider api,int kind,String query){
        String base=api.url;
        final String task=new String[]{"","transcribe","translate","summary","search","identify","translate"}[kind];
        final long position=Math.max(0,p.player.getTime()-(kind==6?p.panel.captionDelay:0));
        final TimedText captions=p.panel.captions;
        final TimedText source=(kind==2||kind==6)&&!p.extra.original.lines.isEmpty()?p.extra.original:captions;
        final TreeMap<Long,String> copy=new TreeMap<>(kind==6?source.lines.subMap(Math.max(0,position-10000),true,position+60000,true):source.lines);
        if(kind!=6)p.panel.cancelTranslations(false);
        final int revision=p.panel.bridge.revision();
        if(kind!=6)p.hint("Обработка…");
        new Thread(()->{
            File temp=null;
            try{
                final JSONObject response;
                if(api.id!=0){
                    if(kind==1){temp=audio(p,0,false);response=api.speech(temp);}
                    else{
                        JSONArray rows=new JSONArray();
                        for(Map.Entry<Long,String> entry:copy.entrySet())if(!entry.getValue().isEmpty())rows.put(new JSONArray().put(entry.getKey()).put(entry.getValue()));
                        response=api.text(kind,rows,query);
                    }
                }else{
                HttpURLConnection c=(HttpURLConnection)ru.tools.AiRoute.open(p,new URL(base+"/"+task));
                c.setConnectTimeout(12000);c.setReadTimeout(300000);c.setInstanceFollowRedirects(false);
                c.setRequestMethod("POST");c.setDoOutput(true);
                if(kind==1||kind==5){
                    if("audio".equals(p.getContentResolver().getType(p.uri)==null?"":p.getContentResolver().getType(p.uri).split("/")[0])&&kind==1){
                        temp=File.createTempFile("track",".audio",p.getCacheDir());
                        try(InputStream in=p.getContentResolver().openInputStream(p.uri);OutputStream out=new FileOutputStream(temp)){copy(in,out);}
                    }else temp=audio(p,position,kind==5);
                    c.setRequestProperty("Content-Type","application/octet-stream");c.setFixedLengthStreamingMode(temp.length());
                    try(InputStream in=new FileInputStream(temp);OutputStream out=c.getOutputStream()){copy(in,out);}
                }else{
                    JSONArray rows=new JSONArray();
                    for(Map.Entry<Long,String> entry:copy.entrySet())if(!entry.getValue().isEmpty())rows.put(new JSONArray().put(entry.getKey()).put(entry.getValue()));
                    JSONObject req=new JSONObject().put("rows",rows).put("query",query);
                    c.setRequestProperty("Content-Type","application/json");
                    try(OutputStream out=c.getOutputStream()){out.write(req.toString().getBytes("UTF-8"));}
                }
                try(InputStream in=c.getInputStream()){response=new JSONObject(new String(Library.bytes(in,8000000),"UTF-8"));}
                }
                p.runOnUiThread(()->{
                    if(p.isDestroyed()||p.panel.bridge.revision()!=revision||p.panel.captions!=captions||(kind==6&&p.panel.translation!=api))return;
                    p.panel.pending=false;
                    try{
                        if(kind==3||kind==5)new ru.tools.FieldDialog(p).setTitle(kind==3?"Содержание":"Музыка").setMessage(response.getString("text")).setPositiveButton("ОК",null).show();
                        else if(kind==4)p.player.setTime(response.getLong("time"));
                        else{
                            JSONArray rows=response.getJSONArray("rows");
                            if(kind==1){p.panel.cancelTranslations(true);captions.lines.clear();p.extra.original.lines.clear();}else if((kind==2||kind==6)&&p.extra.original.lines.isEmpty())p.extra.original.lines.putAll(captions.lines);
                            for(int j=0;j<rows.length();j++){
                                JSONArray row=rows.getJSONArray(j);captions.lines.put(row.getLong(0),row.getString(1));
                            }
                            if(kind!=6){p.panel.translation=null;p.panel.pending=false;}
        if(kind!=6)p.hint("Готово • "+rows.length()+" строк");
                        }
                    }catch(Exception ex){p.hint("Ответ сервера не распознан");}
                });
            }catch(Exception ex){p.runOnUiThread(()->{if(p.isDestroyed()||p.panel.bridge.revision()!=revision||p.panel.captions!=captions||(kind==6&&p.panel.translation!=api))return;p.panel.translation=null;p.panel.pending=false;p.hint(ex instanceof ru.tools.AiRoute.Offline||ex instanceof Provider.Failure?ex.getMessage():"Проверьте провайдера, формат ответа, модель и размер данных");});}
            finally{if(temp!=null)temp.delete();}
        }).start();
    }
    static void convert(Player p,Uri dest,boolean full){convert(p,dest,full,false);}
    static void convert(Player p,Uri dest,boolean full,boolean upscale){
        String base=p.prefs().getString("server","");
        if(dest.equals(p.uri)){p.hint("Выберите новый файл");return;}
        p.hint(full?"Перекодирование…":"Очистка звука…");
        new Thread(()->{
            File temp=null;
            try{
                if(full){
                    temp=File.createTempFile("video",".bin",p.getCacheDir());
                    try(InputStream in=p.getContentResolver().openInputStream(p.uri);OutputStream out=new FileOutputStream(temp)){copy(in,out);}
                }else temp=audio(p,0,false);
                HttpURLConnection c=(HttpURLConnection)ru.tools.AiRoute.open(p,new URL(base+(upscale?"/enhance":full?"/convert":"/denoise")));
                c.setConnectTimeout(12000);c.setReadTimeout(300000);c.setInstanceFollowRedirects(false);
                c.setRequestMethod("POST");c.setDoOutput(true);c.setFixedLengthStreamingMode(temp.length());
                c.setRequestProperty("Content-Type","application/octet-stream");
                try(InputStream in=new FileInputStream(temp);OutputStream out=c.getOutputStream()){copy(in,out);}
                try(InputStream in=c.getInputStream();OutputStream out=p.getContentResolver().openOutputStream(dest,"wt")){copy(in,out);}
                p.runOnUiThread(()->p.hint(full?"Копия сохранена":"Звук сохранён"));
            }catch(Exception e){p.runOnUiThread(()->p.hint("Не удалось обработать дорожку"));}finally{if(temp!=null)temp.delete();}
        }).start();
    }
    static void copy(InputStream src,OutputStream out)throws IOException{
        byte[] b=new byte[65536];int n,total=0;
        while((n=src.read(b))!=-1){if((total+=n)>128000000)throw new IOException();out.write(b,0,n);}
    }
}
