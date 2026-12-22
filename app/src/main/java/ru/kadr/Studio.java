package ru.kadr;
import android.app.*;
import android.content.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;
import java.net.*;
import com.antonkarpenko.ffmpegkit.*;
import org.json.*;
class Studio{
    Main a;ru.tools.Hub hub;String stream;
    Studio(Main a){
        this.a=a;
        hub=new ru.tools.Hub(a,"Обрезать|Склеить|Размыть область|Кадр в PNG|ИИ очистка звука|Субтитры SRT|Эфир RTMP|Касания|Стиль кнопки",
            "Trim|Join|Blur region|Frame to PNG|AI denoise|SRT subtitles|RTMP live|Show taps|Button style",
            ()->pick(f->ask("Начало и длительность в секундах","0 10",s->edit(f,0,s,null))),
            ()->pick(f->pick(g->edit(f,1,"",g))),
            ()->pick(f->ask("X Y ширина высота в пикселях","0 0 200 100",s->edit(f,2,s,null))),
            ()->pick(f->ask("Время кадра в секундах","1",s->edit(f,3,s,null))),
            ()->remote(4),()->remote(5),()->ask("Трансляция без звука • адрес RTMP с ключом","rtmp://",s->{
                if(Capture.running){a.toast("Сначала остановите запись");return;}if(!s.matches("rtmp://[^/ ]+/.+"))return;
                new ru.tools.FieldDialog(a).setMessage("Передать экран на выбранный сервер? RTMP без TLS не шифрует данные. Пауза недоступна.")
                    .setPositiveButton("Начать",(d,i)->{stream=s;a.ask();}).setNegativeButton("Отмена",null).show();
            }),()->{a.toast("В параметрах разработчика включите «Показывать касания»");
                try{a.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));}catch(Exception e){a.toast("Параметры разработчика недоступны");}},
            ()->a.menu("Плавающая кнопка",new String[]{"Коралл • 54","Индиго • 44","Бирюза • 64"},i->a.settings.edit().putInt("style",i).apply()));
    }
    void remote(int mode){pick(f->ask("Отправить звук на ваш HTTPS-сервер Волны","https://",s->edit(f,mode,s,null)));}
    void pick(Consumer<File> cb){
        File[] files=Video.dir(a).listFiles(f->f.getName().startsWith("Kadr-")&&f.getName().endsWith(".mp4"));
        if(files==null||files.length==0){a.toast("Сначала сделайте запись");return;}
        Arrays.sort(files,Collections.reverseOrder());
        a.menu("Выберите запись",Arrays.stream(files).map(File::getName).toArray(String[]::new),i->cb.accept(files[i]));
    }
    void ask(String title,String value,Consumer<String> cb){
        EditText t=new EditText(a);
        if("rtmp://".equals(value)){
            t.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
            t.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
            t.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
            t.setSaveEnabled(false);
        }
        t.setText(value);
        new ru.tools.FieldDialog(a).setTitle(title).setView(t).setPositiveButton("Продолжить",(d,i)->cb.accept(t.getText().toString().trim())).setNegativeButton("Отмена",null).show();
    }
    static void ff(String... args)throws IOException{
        ArrayList<String> cmd=new ArrayList<>(Arrays.asList("-nostdin","-loglevel","error","-y"));Collections.addAll(cmd,args);
        try{if(!ReturnCode.isSuccess(FFmpegKit.executeWithArguments(cmd.toArray(new String[0])).getReturnCode()))throw new IOException("Проверьте параметры и совместимость дорожек");}
        catch(LinkageError e){throw new IOException("Модуль кодирования недоступен");}
    }
    static void frame(File src,File dest,double seconds)throws Exception{
        android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();
        try(FileOutputStream out=new FileOutputStream(dest)){
            r.setDataSource(src.getPath());
            android.graphics.Bitmap bitmap=r.getFrameAtTime((long)(seconds*1000000),android.media.MediaMetadataRetriever.OPTION_CLOSEST);
            if(bitmap==null||!bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out))throw new IOException("Не удалось декодировать кадр");
            bitmap.recycle();
        }finally{r.release();}
    }
    static String stamp(long t){return String.format(Locale.ROOT,"%02d:%02d:%02d,%03d",t/3600000,t/60000%60,t/1000%60,t%1000);}
    static String[] parameters(int mode,String input,File other)throws IOException{
        if(mode==1){
            if(other==null||!other.isFile())throw new IOException("Выберите второй ролик");
            return new String[0];
        }
        if(mode==4||mode==5)return new String[0];
        int expected=mode==0?2:mode==2?4:mode==3?1:-1;
        String[] fields=input==null?new String[0]:input.trim().split("\\s+");
        if(fields.length!=expected)throw new IOException("Проверьте число параметров");
        for(String field:fields){
            if(!field.matches(mode==2?"[0-9]{1,6}":"[0-9]{1,6}([.][0-9]+)?"))
                throw new IOException("Введите неотрицательные числа через пробел");
        }
        if(mode==0&&Double.parseDouble(fields[1])<=0)throw new IOException("Длительность должна быть больше нуля");
        if(mode==2&&(Integer.parseInt(fields[2])==0||Integer.parseInt(fields[3])==0))
            throw new IOException("Ширина и высота должны быть больше нуля");
        return fields;
    }
    void edit(File f,int mode,String input,File other){
        a.toast("Обработка копии…");
        a.job(()->{
            String ext=mode==3?".png":mode==5?".srt":".mp4";
            File tmp=File.createTempFile("edit-",ext,a.getCacheDir()),aux=File.createTempFile("aux-",".tmp",a.getCacheDir());
            File dest=new File(Video.dir(a),"Kadr-"+System.currentTimeMillis()+ext);
            String src=f.getPath(),out=tmp.getPath();
            try{
                String[] n=parameters(mode,input,other);
                if(mode==0)ff("-i",src,"-ss",n[0],"-t",n[1],"-c:v","mpeg4","-q:v","3","-c:a","aac",out);
                if(mode==1){
                    java.nio.file.Files.write(aux.toPath(),("file '"+src+"'\nfile '"+other.getPath()+"'\n").getBytes("UTF-8"));
                    ff("-f","concat","-safe","0","-i",aux.getPath(),"-c","copy",out);
                }
                if(mode==2)ff("-i",src,"-filter_complex","[0:v]split[base][box];[box]crop="+n[2]+":"+n[3]+":"+n[0]+":"+n[1]+",gblur=sigma=18:steps=2[blur];[base][blur]overlay="+n[0]+":"+n[1],"-c:v","mpeg4","-q:v","3","-c:a","copy",out);
                if(mode==3)frame(f,tmp,Double.parseDouble(n[0]));
                if(mode>=4){
                    URL url=new URL(input+(mode==4?"/denoise_ai":"/transcribe"));
                    if(!url.getProtocol().equals("https"))throw new IOException("Нужен HTTPS");
                    ff("-i",src,"-vn","-ac","1","-c:a","aac","-f","mp4",aux.getPath());
                    if(aux.length()>32000000)throw new IOException("Сначала обрежьте ролик");
                    HttpURLConnection c=ru.tools.AiRoute.open(a,url);
                    try{
                    c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(250000);
                    c.setDoOutput(true);c.setFixedLengthStreamingMode(aux.length());c.setRequestProperty("Content-Type","application/octet-stream");
                    try(OutputStream o=c.getOutputStream();InputStream in=new FileInputStream(aux)){Base.copy(in,o,32000000);}
                    if(c.getResponseCode()/100!=2)throw new IOException("Ошибка сервиса • "+c.getResponseCode());
                    try(InputStream in=c.getInputStream();OutputStream o=new FileOutputStream(aux)){Base.copy(in,o,mode==5?4000000:128000000);}
                    }finally{c.disconnect();}
                    if(mode==4)ff("-i",src,"-i",aux.getPath(),"-map","0:v","-map","1:a","-c","copy",out);
                    else{
                        JSONArray rows=new JSONObject(new String(java.nio.file.Files.readAllBytes(aux.toPath()),"UTF-8")).getJSONArray("rows");
                        if(rows.length()==0||rows.length()%2!=0)throw new IOException("Неполный ответ сервиса субтитров");
                        try(PrintWriter w=new PrintWriter(tmp,"UTF-8")){
                            for(int i=0;i+1<rows.length();i+=2){JSONArray r=rows.getJSONArray(i);
                                w.println(i/2+1);w.println(stamp(r.getLong(0))+" --> "+stamp(rows.getJSONArray(i+1).getLong(0)));w.println(r.getString(1));w.println();}
                            if(w.checkError())throw new IOException("Не удалось сохранить субтитры");
                        }
                    }
                }
                if(tmp.length()==0||!tmp.renameTo(dest))throw new IOException("Нет результата");
                return dest;
            }finally{tmp.delete();aux.delete();}
        },file->{a.refresh();if(mode==3||mode==5){a.exporting=file;a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mode==3?"image/png":"text/plain").putExtra(Intent.EXTRA_TITLE,file.getName()),9);}else a.toast("Копия сохранена");});
    }
}
