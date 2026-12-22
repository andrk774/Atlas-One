package ru.kadr;
import android.app.*;
import android.content.*;
import android.media.*;
import android.graphics.*;
import java.io.*;
import java.util.*;
class Timeline {
    final Main a;final Studio s;
    MediaRecorder mic;File source,voice;MediaPlayer player;
    boolean test;
    Timeline(Main a,Studio s){this.a=a;this.s=s;}
    void menu(){
        if(Capture.running){a.toast("Закончите запись");return;}
        a.menu("Студия",new String[]{"Проба • 5 секунд","Удалить интервалы","Голосовой комментарий","Маска по времени","Шаблон • титр и знак","Подпись по времени","Размытие по времени","Монтаж нескольких клипов","Обрезка по кадрам","Главы из моментов"},i->{
            if(i==7){new ClipTools(a).project();return;}
            if(i==0){test=true;a.ask();return;}
            s.pick(f->{
                if(i==1)s.ask("Вырезать интервалы в секундах","1-2 4-5",t->edit(f,i,t,null));
                if(i==2)narrate(f);
                if(i==8)new ClipTools(a).trim(f);
                if(i==9)new ClipTools(a).chapters(f);
                if(i==5)s.ask("Начало, конец в секундах и подпись","5 12 Пример",t->edit(f,i,t,null));
                if(i==6)s.ask("Начало, конец в секундах и X Y ширина высота","5 12 20 20 200 100",t->edit(f,i,t,null));
                if(i==3)s.ask("Секунда X Y ширина высота • по строке на точку","0 20 20 200 100\n3 50 100 200 100",t->edit(f,i,t,null));
                if(i==4)s.ask("Титр в начале и конце / текст логотипа",a.settings.getString("caption","Урок / Студия"),t->{
                    if(t.length()>100||t.isEmpty())return;
                    a.settings.edit().putString("caption",t).apply();edit(f,i,t,null);
                });
            });
        });
    }
    void narrate(File f){
        if(a.checkSelfPermission("android.permission.RECORD_AUDIO")!=0){a.requestPermissions(new String[]{"android.permission.RECORD_AUDIO"},77);a.toast("После разрешения выберите запись ещё раз");return;}
        new ru.tools.FieldDialog(a).setTitle("Комментарий").setMessage("При воспроизведении начнётся запись голоса. Используйте наушники.")
            .setNegativeButton("Отмена",null).setPositiveButton("Начать",(x,j)->{
                try{
                    source=f;voice=File.createTempFile("voice-",".m4a",a.getCacheDir());
                    player=new MediaPlayer();player.setDataSource(f.getPath());player.prepare();
                    mic=ru.tools.Platform.recorder(a);mic.setAudioSource(1);mic.setOutputFormat(2);mic.setAudioEncoder(3);mic.setOutputFile(voice.getPath());mic.prepare();
                    AlertDialog d=new ru.tools.FieldDialog(a).setTitle("● Запись комментария").setMessage("Сохраните, чтобы свести звук с оригиналом.").setPositiveButton("Сохранить",(q,v)->stop(true)).setNegativeButton("Отмена",(q,v)->stop(false)).setOnCancelListener(q->stop(false)).show();
                    player.setOnCompletionListener(mp->{d.dismiss();stop(true);});mic.start();player.start();
                }catch(Exception e){stop(false);a.toast("Проверьте доступ к микрофону");}
            }).show();
    }
    void stop(boolean keep){
        if(player!=null){player.release();player=null;}
        if(mic!=null){try{mic.stop();}catch(Exception e){keep=false;}mic.release();mic=null;}
        File v=voice;voice=null;if(v!=null){if(keep)checkMix(source,v);else v.delete();}
    }
    void checkMix(File clip,File voice){
        a.toast("Проверяю пики звука…");
        a.job(()->{
            File raw=File.createTempFile("peak-",".f32",a.getCacheDir());
            try{
                Studio.ff("-i",clip.getPath(),"-i",voice.getPath(),"-filter_complex",
                    "[0:a][1:a]amix=inputs=2:duration=shortest:normalize=0","-vn","-ar","16000","-ac","1","-f","f32le",raw.getPath());
                StringBuilder peaks=new StringBuilder();
                try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(raw)))){
                    long last=-1,count=raw.length()/4;
                    for(long sample=0;sample<count;sample++){
                        float value=Float.intBitsToFloat(Integer.reverseBytes(in.readInt()));
                        if(Math.abs(value)>=1&&sample/16000!=last){
                            last=sample/16000;peaks.append(last).append(" с  ");
                            if(peaks.length()>480)break;
                        }
                    }
                }
                return peaks.toString();
            }catch(Exception unsupported){return "Анализ недоступен. Можно уменьшить уровень профилактически.";}
            finally{raw.delete();}
        },peaks->{
            if(peaks.isEmpty()){edit(clip,2,"",voice);return;}
            new ru.tools.FieldDialog(a).setTitle("Риск перегрузки при сложении").setMessage(peaks)
                .setPositiveButton("Уменьшить на 6 дБ",(d,n)->edit(clip,2,"lower",voice))
                .setNeutralButton("Без изменения",(d,n)->edit(clip,2,"",voice))
                .setNegativeButton("Отмена",(d,n)->voice.delete()).setOnCancelListener(d->voice.delete()).show();
        });
    }
    static String num(double x){return String.format(Locale.ROOT,"%.3f",x);}
    static String mask(String data,double duration)throws IOException{
        StringBuilder graph=new StringBuilder();double prev=-1;
        String[] lines=data.trim().split("\n+");
        if(lines.length>40)throw new IOException("До 40 точек");
        for(int i=0;i<lines.length;i++){
            String[] v=lines[i].trim().split(" +");
            if(v.length!=5)throw new IOException("Ожидается пять чисел в строке");
            double start=Double.parseDouble(v[0]),end=i+1<lines.length?Double.parseDouble(lines[i+1].trim().split(" +")[0]):duration;
            if(!(start>=0&&start>prev&&start<end&&end<=duration+.01))throw new IOException("Проверьте время точек");
            prev=start;
            for(int j=1;j<5;j++)if(!v[j].matches("[0-9]{1,5}")||j>=3&&Integer.parseInt(v[j])==0)throw new IOException("Проверьте размеры");
            if(i>0)graph.append(",");
            graph.append("drawbox=x="+v[1]+":y="+v[2]+":w="+v[3]+":h="+v[4]+":color=black:t=fill:enable='between(t,"+num(start)+","+num(end)+")'");
        }return graph.toString();
    }
    static String cuts(String data,double duration,boolean audio)throws IOException{
        StringBuilder g=new StringBuilder(),links=new StringBuilder();int n=0;double from=0;
        String[] parts=data.trim().split("\\s+");
        for(int i=0;i<=parts.length;i++){
            if(n>50)throw new IOException("Слишком много фрагментов для монтажа");
            double to=duration,next=duration;
            if(i<parts.length){
                String[] range=parts[i].split("-",-1);
                if(range.length!=2||range[0].isEmpty()||range[1].isEmpty())
                    throw new IOException("Введите пары начало-конец");
                try{
                    to=Double.parseDouble(range[0]);
                    next=Double.parseDouble(range[1]);
                }catch(NumberFormatException bad){
                    throw new IOException("Введите время в секундах",bad);
                }
                if(!(from<=to&&next<=duration&&next>to))throw new IOException("Проверьте границы и порядок");
                if(num(to).equals(num(next)))throw new IOException("Удаляемый интервал слишком короткий");
            }
            if(to>from){
                if(num(to).equals(num(from)))throw new IOException("Сохраняемый интервал слишком короткий");
                String span="=start="+num(from)+":end="+num(to);
                g.append("[0:v]trim"+span+",setpts=PTS-STARTPTS[v"+n+"];");links.append("[v"+n+"]");
                if(audio){g.append("[0:a]atrim"+span+",asetpts=PTS-STARTPTS[a"+n+"];");links.append("[a"+n+"]");}
                n++;
            }from=next;
        }
        if(n==0)throw new IOException("Удалён весь ролик");
        return g.toString()+links+"concat=n="+n+":v=1:a="+(audio?1:0);
    }
    static String[] cutCommand(String file,String data,double duration,boolean audio,String dest)throws IOException{
        // concat uses microseconds. MPEG-4 accepts a time-base denominator up to 65535.
        // Keep frame timestamps without generating a frame for every encoder tick.
        return new String[]{"-i",file,"-filter_complex",cuts(data,duration,audio),
            "-c:v","mpeg4","-enc_time_base:v","1:60000","-fps_mode:v","vfr",
            "-q:v","3","-c:a","aac",dest};
    }
    static void bitmap(File out,String text,int width,int height)throws Exception{
        Bitmap bmp=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(bmp);Paint p=new Paint(3);p.setColor(0xb3021825);c.drawRoundRect(0,0,width,height,14,14,p);
        p.setColor(0xff98fff0);p.setTextSize(height*.55f);p.setTextAlign(Paint.Align.CENTER);
        if(p.measureText(text)>width-20)p.setTextSize(p.getTextSize()*(width-20)/p.measureText(text));
        c.drawText(text,width/2f,height/2f-(p.ascent()+p.descent())/2,p);
        try(FileOutputStream stream=new FileOutputStream(out)){
            java.nio.ByteBuffer buf=java.nio.ByteBuffer.allocate(bmp.getByteCount());bmp.copyPixelsToBuffer(buf);stream.write(buf.array());
        }finally{bmp.recycle();}
    }
    void edit(File src,int mode,String data,File track){
        a.toast("Создаю копию…");
        a.job(()->{
            File tmp=File.createTempFile("copy-",".mp4",a.getCacheDir()),title=File.createTempFile("title-",".raw",a.getCacheDir()),logo=File.createTempFile("logo-",".raw",a.getCacheDir());
            MediaMetadataRetriever r=new MediaMetadataRetriever();
            try{
                r.setDataSource(src.getPath());
                double len=Long.parseLong(r.extractMetadata(9))/1000d;boolean audio="yes".equals(r.extractMetadata(16));
                String f=src.getPath(),dest=tmp.getPath();
                if(mode==1)Studio.ff(cutCommand(f,data,len,audio,dest));
                if(mode==2){
                    String graph=audio?"[1:a]apad,asplit[side][voice];[0:a][side]sidechaincompress=threshold=0.025:ratio=8[low];[low][voice]amix=inputs=2:duration=first:normalize=0[out]":"[1:a]apad[out]";
                    if("lower".equals(data))graph=graph.replace("[out]",",volume=0.5[out]");
                    Studio.ff("-i",f,"-i",track.getPath(),"-filter_complex",graph,"-map","0:v","-map","[out]","-c:v","copy","-c:a","aac","-t",num(len),dest);
                }
                if(mode==3)Studio.ff("-i",f,"-vf",mask(data,len),"-c:v","mpeg4","-q:v","3","-c:a","copy",dest);
                if(mode==5||mode==6){
                    String[] args=data.split("\\s+",3);
                    if(args.length!=3||args[2].isEmpty())throw new IOException("Проверьте параметры");
                    double start=Double.parseDouble(args[0]),end=Double.parseDouble(args[1]);
                    if(!(0<=start&&start<end&&end<=len))throw new IOException("Проверьте время наложения");
                    String span=":enable='between(t,"+num(start)+","+num(end)+")'";
                    if(mode==5){
                        int w=Math.min(640,Integer.parseInt(r.extractMetadata(18))*4/5);
                        bitmap(title,args[2],w,80);
                        Studio.ff("-i",f,"-f","rawvideo","-pixel_format","rgba","-video_size",w+"x80","-i",title.getPath(),
                            "-filter_complex","[0:v][1:v]overlay=(W-w)/2:H-h-22"+span,"-c:v","mpeg4","-q:v","3","-c:a","copy",dest);
                    }else{
                        String[] n=Studio.parameters(2,args[2],null);
                        int width=Integer.parseInt(r.extractMetadata(18)),height=Integer.parseInt(r.extractMetadata(19));
                        if(Integer.parseInt(n[0])+Integer.parseInt(n[2])>width||Integer.parseInt(n[1])+Integer.parseInt(n[3])>height)
                            throw new IOException("Область выходит за края кадра");
                        Studio.ff("-i",f,"-filter_complex","[0:v]split[base][box];[box]crop="+n[2]+":"+n[3]+":"+n[0]+":"+n[1]+",gblur=sigma=24:steps=2[blur];[base][blur]overlay="+n[0]+":"+n[1]+span,"-c:v","mpeg4","-q:v","3","-c:a","copy",dest);
                    }
                }
                if(mode==4){
                    String[] parts=data.split("/",2);int w=Math.min(640,Integer.parseInt(r.extractMetadata(18))*4/5),l=Math.max(48,w/3);
                    bitmap(title,parts[0],w,80);bitmap(logo,parts.length==2?parts[1]:"Кадр",l,42);
                    Studio.ff("-i",f,"-f","rawvideo","-pixel_format","rgba","-video_size",w+"x80","-i",title.getPath(),"-f","rawvideo","-pixel_format","rgba","-video_size",l+"x42","-i",logo.getPath(),
                        "-filter_complex","[0:v][1:v]overlay=(W-w)/2:(H-h)/2:enable='lt(t,2)+gt(t,"+num(len-2)+")'[v];[v][2:v]overlay=W-w-12:12","-c:v","mpeg4","-q:v","3","-c:a","copy",dest);
                }
                File out=new File(Video.dir(a),"Kadr-"+System.currentTimeMillis()+".mp4");
                if(tmp.length()==0||!tmp.renameTo(out))throw new IOException("Не удалось сохранить");return out;
            }finally{r.release();title.delete();logo.delete();tmp.delete();if(track!=null)track.delete();}
        },out->{a.refresh();a.open(out,0);});
    }
}
