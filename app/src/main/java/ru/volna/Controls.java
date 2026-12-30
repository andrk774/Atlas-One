package ru.volna;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import android.speech.RecognizerIntent;
import org.json.*;
import java.util.*;
import java.io.*;

final class Controls {
    final Player p;
    final List<String> urls=new ArrayList<>(),titles=new ArrayList<>();
    final List<JSONArray> entries=new ArrayList<>();
    TimedText captions=new TimedText();
    final CaptionBridge46 bridge=new CaptionBridge46();
    private int firstFile,secondFile;
    void cancelTranslations(boolean clear){
        translation=null;pending=false;batch=-1;
        bridge.invalidate(clear);
        if(p.voice!=null)p.voice.cancelTranslation();
    }
    String captionKey;
    int captionDelay;
    void timing(){
        String key=captionKey;
        int track=p.player.getSpuTrack();
        if(key==null&&track<0){p.hint("Сначала выберите дорожку субтитров");return;}
        String setting=key!=null?key:"spu/"+Playlist.token(p.uri.toString())+"/"+track;
        p.ask("Сдвиг субтитров • "+p.prefs().getInt(setting,0)+" мс","От −60000 до 60000 мс",value->{
            try{
                int delay=Integer.parseInt(value);
                if(Math.abs((long)delay)>60000)throw new NumberFormatException();
                p.prefs().edit().putInt(setting,delay).apply();
                if(key==null)p.player.setSpuDelay(delay*1000L);
                else if(key.equals(captionKey))captionDelay=delay;
            }catch(NumberFormatException invalid){p.hint("Введите целое число от −60000 до 60000");}
        });
    }
    int lastSpu=Integer.MIN_VALUE;
    TimedText second=new TimedText();
    String secondKey;
    int secondDelay;
    boolean inverted;
    void arrange(){
        int height=p.lyric.getRootView().getHeight();
        if(height<=0)return;
        for(TextView view:new TextView[]{p.lyric,p.secondLyric}){
            boolean above=(view==p.lyric)==inverted;
            FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)view.getLayoutParams();
            lp.gravity=Gravity.CENTER_HORIZONTAL|(above?Gravity.TOP:Gravity.BOTTOM);
            int margin=Math.min(p.dp(65),height/8);
            lp.topMargin=above?margin:0;lp.bottomMargin=above?0:margin;
            view.setTranslationY(0);view.setMaxHeight(Math.max(1,height/2-margin));view.setLayoutParams(lp);
        }
    }
    void readSecond(Uri file){
        final int version=++secondFile;
        cancelTranslations(false);
        new Thread(()->{
            try(InputStream in=p.getContentResolver().openInputStream(file)){
                TimedText text=TimedText.parse(new String(Library.bytes(in,3000000),"UTF-8"));
                if(text.lines.isEmpty())throw new IOException();
                p.runOnUiThread(()->{
                    if(p.isDestroyed()||secondFile!=version)return;
                    cancelTranslations(false);second=text;secondKey="sub/"+Playlist.token(file.toString());secondDelay=p.prefs().getInt(secondKey,0);arrange();
                });
            }catch(Exception bad){p.runOnUiThread(()->{if(!p.isDestroyed()&&secondFile==version)p.hint("Нужен файл SRT, VTT или LRC в UTF-8");});}
        }).start();
    }
    void dual(){
        p.choose("Две дорожки",new String[]{"Загрузить вторую","Поменять верх и низ","Размер первой","Размер второй","Сдвиг второй","Убрать вторую"},i->{
            if(i==0){
                try{p.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),743);}
                catch(Exception unavailable){p.hint("Нет выбора файлов");}
                return;
            }
            if(secondKey==null){p.hint("Загрузите вторую дорожку");return;}
            if(i==1){inverted=!inverted;arrange();}
            if(i==2||i==3)p.choose("Размер",new String[]{"14","18","22","26","32"},j->
                (i==2?p.lyric:p.secondLyric).setTextSize(new int[]{14,18,22,26,32}[j]));
            if(i==4)p.ask("Сдвиг второй • "+secondDelay+" мс","От −60000 до 60000",value->{
                try{
                    int delay=Integer.parseInt(value);if(Math.abs((long)delay)>60000)throw new NumberFormatException();
                    secondDelay=delay;p.prefs().edit().putInt(secondKey,delay).apply();
                }catch(NumberFormatException bad){p.hint("Проверьте число");}
            });
            if(i==5){
                secondFile++;cancelTranslations(false);second=new TimedText();secondKey=null;inverted=false;arrange();p.lyric.setMaxHeight(Integer.MAX_VALUE);
            }
        });
    }
    Provider translation;boolean pending;long batch;
    private JSONArray playingEntry;
    int index=-1;
    long last,played,stationTime;
    boolean locked,changing,wasPlaying;
    float zoom=1;
    final Runnable sleep;
    Controls(Player player){
        p=player;sleep=()->{if(p.player!=null&&p.player.isPlaying())p.player.pause();p.hint("Таймер сна");};
        if(!p.hidden)try{
            JSONArray rows=new JSONArray(p.prefs().getString("queue","[]"));
            for(int i=0;i<rows.length();i++){
                JSONArray row=rows.getJSONArray(i);
                String title=row.getString(0),url=row.getString(1);
                if(url.trim().isEmpty())continue;
                urls.add(url);titles.add(title);entries.add(row);
            }
            String url=p.uri.toString();
            int selected=p.getIntent().getIntExtra("queueIndex",-2);
            // A removed entry stays detached even if an identical URL remains.
            if(selected!=-1){
                index=selected>=0&&selected<urls.size()&&url.equals(urls.get(selected))?selected:urls.indexOf(url);
                if(index>=0)playingEntry=entries.get(index);
            }
        }catch(Exception corrupt){urls.clear();titles.clear();entries.clear();index=-1;}
    }
    static int destination(int current,int size,int step,boolean wrap){
        if(size==0||current>=size||size==1&&current==0)return -1;
        if(current<0)return step<0?size-1:0;
        int next=current+step;
        if(wrap)return Math.floorMod(next,size);
        return next<0||next>=size?-1:next;
    }
    int playingIndex(){
        for(int i=0;i<entries.size();i++)if(entries.get(i)==playingEntry)return i;
        return -1;
    }
    void persistQueue(){
        index=playingIndex();
        p.getIntent().putExtra("queueIndex",index);
        JSONArray saved=new JSONArray();
        for(JSONArray row:entries)saved.put(row);
        p.prefs().edit().putString("queue",saved.toString()).apply();
    }
    void editQueue(){
        if(p.hidden||p.kids())return;
        if(urls.isEmpty()){p.hint("Очередь пуста");return;}
        new QueueEditor(this).show();
    }
    void next(int step,boolean wrap){
        int n=destination(index,urls.size(),step,wrap);
        if(n<0){if(wrap)p.hint("Нет других источников");return;}
        go(n);
    }
    void go(int n){
        if(changing||p.isFinishing()||p.isDestroyed())return;
        changing=true;
        p.startActivity(new Intent(p,Player.class).putExtra("live",p.live).putExtra("title",titles.get(n)).putExtra("url",urls.get(n))
            .putExtra("queueIndex",n)
            .putExtra("stationMs",p.getIntent().getIntExtra("stationMs",0))
            .putExtra("routeSkip",p.getIntent().getBooleanExtra("routeSkip",false))
            .putExtra("sleep",p.until),android.app.ActivityOptions.makeCustomAnimation(
                p,android.R.anim.fade_in,android.R.anim.fade_out).toBundle());
        p.finish();
    }
    void tick(long pos,long len){
        long now=android.os.SystemClock.elapsedRealtime();
        if(p.player.isPlaying()&&!p.background){
            if(last>0){
                long delta=Math.min(1000,now-last);played+=delta;
                int stationMs=p.getIntent().getIntExtra("stationMs",0);
                if(stationMs>0&&p.live&&(stationTime+=delta)>=stationMs&&!p.requested){
                    stationTime=0;
                    if(index+1>=urls.size()){p.player.pause();p.hint("Маршрут завершён");}else next(1,false);
                }
            }
            if(played>=10000)flush();
            if(p.music&&p.flag("fade")&&len>0&&!p.live){
                long remain=index>=0&&index<urls.size()-1?len-pos:3000;
                int volume=(int)Math.max(0,Math.min(100,Math.min(pos,remain)/20));
                if(volume!=p.player.getVolume())p.player.setVolume(volume);
            }
        }
        last=now;
        if(!p.background&&p.player.isPlaying())Intelligence.translate(p,pos);
        if(!p.hidden&&!p.kids()){
            int track=p.player.getSpuTrack();
            if(lastSpu!=Integer.MIN_VALUE&&track!=lastSpu)cancelTranslations(false);
            if(track!=lastSpu&&track>=0)p.player.setSpuDelay(p.prefs().getInt("spu/"+Playlist.token(p.uri.toString())+"/"+track,0)*1000L);
            lastSpu=track;
        }
        String other=second.current(pos-secondDelay);
        if(!other.contentEquals(p.secondLyric.getText()))p.secondLyric.setText(other);
        p.secondLyric.setVisibility(other.isEmpty()?View.GONE:View.VISIBLE);
        String text=captions.current(pos-captionDelay);
        p.extra.tick(pos);p.voice.tick(pos,text);
        TimedText original=p.extra.original.lines.isEmpty()?captions:p.extra.original;
        String orig=original.current(pos-captionDelay);
        String local=bridge.current(original,pos-captionDelay);
        if(!local.isEmpty()&&!local.equals(orig))text=orig+"\n"+local;
        else if(p.flag("dual")&&!orig.isEmpty()&&!orig.equals(text))text=orig+"\n"+text;
        if(!text.contentEquals(p.lyric.getText()))p.lyric.setText(text);
        p.lyric.setVisibility(text.isEmpty()?View.GONE:View.VISIBLE);
    }
    void flush(){
        if(played>0&&!p.hidden){
            String k=p.music?"audio":"video";
            p.prefs().edit().putLong(k,p.prefs().getLong(k,0)+played).apply();
        }
        played=0;last=0;
    }
    void audio(){
        p.choose("Звук",new String[]{"Эквалайзер и пресеты","Объёмный звук","Нормализация громкости","Отключить эффекты","Спектр • включить / выключить","Таймер сна","Текст песни • LRC / субтитры","Распознать музыку","Радио • случайный город","Профили наушников и WLED","Аудиоцентр"},i->{
            if(i>=6&&(p.kids()||p.hidden)){p.hint("Недоступно в этом режиме");return;}
            if(i==8)RadioTrip.start(p);
            if(i==10){p.openAudioCenter();return;}
            if(i==9)p.extra.profiles();
            if(i==0)p.audio.equalizer();
            if(i>=1&&i<=3){
                p.prefs().edit().putString("sound",new String[]{"","space","normalize",""}[i]).apply();
                p.restart();
            }
            if(i==4)p.audio.spectrum();
            if(i==5)p.choose("Остановить через",new String[]{"15 минут","30 минут","45 минут","60 минут","90 минут","Отменить"},n->{
                p.handler.removeCallbacks(sleep);
                int min=new int[]{15,30,45,60,90,0}[n];p.until=min==0?0:android.os.SystemClock.elapsedRealtime()+min*60000L;
                if(min>0)p.handler.postDelayed(sleep,min*60000L);
                p.hint(min==0?"Таймер отменён":"Таймер • "+min+" мин");
            });
            if(i==6)pickText();
            if(i==7)try{p.startActivity(new Intent("android.intent.action.MUSIC_SEARCH"));}
            catch(Exception e){p.hint("Нужен совместимый сервис распознавания музыки");}
        });
    }
    void video(){
        p.choose("Видео",new String[]{"Цвет, контраст и насыщенность","Кадр PNG","GIF • 3 секунды","Добавить закладку","Перейти к закладке","Заблокировать касания","Субтитры SRT / VTT / LRC","Найти сцену по тексту","Автопоиск субтитров в папке","Пауза эфира • TimeShift","ИИ и текст","Сдвиг выбранных субтитров","Две локальные дорожки","Перевести текущую реплику","Перевод и экспорт SRT"},i->{
            if((p.kids()||p.hidden)&&i!=0&&i!=5&&i!=9){p.hint("Недоступно в этом режиме");return;}
            if(i==0)picture();
            if(i==1||i==2)p.frames.export(i==2);
            if(i==3||i==4)marks(i==3);
            if(i==5){locked=true;p.controls(false);p.unlock.setVisibility(View.VISIBLE);p.hint("Удерживайте замок для разблокировки");}
            if(i==6)pickText();
            if(i==7)search();
            if(i==8)try{p.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),33);}catch(Exception e){p.hint("Нет выбора папки");}
            if(i==9){if(p.player.isPlaying())p.player.pause();else p.playSelected();p.hint("Сдвиг зависит от потока и буфера LibVLC");}
            if(i==10)Intelligence.menu(p);if(i==11)timing();if(i==12)dual();
            if(i==13)bridge.menu(p);
            if(i==14)ru.fraza.translate.Subtitles46.open(p);
        });
    }
    void picture(){
        LinearLayout form=p.box(false);float[] fx=effects(p);
        String[] labels={"Яркость","Контраст","Насыщенность"};
        for(int i=0;i<3;i++){
            final int n=i;TextView t=p.label(labels[i]+" • "+Math.round(fx[i]*100)+"%",15,0xffffffff);
            SeekBar b=new SeekBar(p);b.setMax(200);b.setProgress(Math.round(fx[i]*100));form.addView(t);form.addView(b,-1,p.dp(48));
            b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onProgressChanged(SeekBar s,int v,boolean user){fx[n]=v/100f;t.setText(labels[n]+" • "+v+"%");}
                public void onStartTrackingTouch(SeekBar s){}
                public void onStopTrackingTouch(SeekBar s){}
            });
        }
        new ru.tools.FieldDialog(p).setTitle("Изображение • перезапуск").setView(form)
            .setPositiveButton("Применить",(d,n)->{p.prefs().edit().putString("fx",fx[0]+","+fx[1]+","+fx[2]).apply();p.restart();})
            .setNegativeButton("Сбросить",(d,n)->{p.prefs().edit().remove("fx").apply();p.restart();}).show();
    }
    static float[] effects(Player p){
        float[] fx={1,1,1};
        try{String[] s=p.prefs().getString("fx","1,1,1").split(",");for(int i=0;i<3;i++){
            float n=Float.parseFloat(s[i]);if(n>=0&&n<=2)fx[i]=n;
        }}catch(Exception ignored){}
        return fx;
    }
    void marks(boolean add){
        if(!p.player.isSeekable()){p.hint("Источник без перемотки");return;}
        String k="marks"+p.key;
        TreeSet<String> marks=new TreeSet<>(p.prefs().getStringSet(k,Collections.emptySet()));
        if(add){
            long pos=Math.max(0,p.player.getTime());
            marks.add(String.format(Locale.ROOT,"%014d",pos));p.prefs().edit().putStringSet(k,marks).apply();
            p.hint("Закладка • "+p.clock(pos));return;
        }
        if(marks.isEmpty()){p.hint("Закладок пока нет");return;}
        String[] values=marks.toArray(new String[0]);
        p.choose("Закладки",marks.stream().map(x->p.clock(Long.parseLong(x))).toArray(String[]::new),i->p.silence.seekBookmark(Long.parseLong(values[i])));
    }
    void voice(){
        wasPlaying=p.player.isPlaying();
        try{p.startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ru-RU").putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true)
            .putExtra(RecognizerIntent.EXTRA_PROMPT,"Пауза, продолжить, вперёд, назад, следующий"),32);}
        catch(Exception e){p.hint("Установите сервис распознавания речи");}
    }
    void command(Intent intent){
        ArrayList<String> names=intent.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if(names==null||names.isEmpty())return;
        String cmd=names.get(0).toLowerCase(Locale.ROOT);
        if(cmd.contains("пауз")||cmd.contains("стоп")){if(p.player.isPlaying())p.player.pause();return;}
        if(cmd.contains("следующ")){next(1,true);return;}
        if(cmd.contains("назад"))p.jump(-10000);
        else if(cmd.contains("впер"))p.jump(10000);
        else if(!cmd.contains("продолж")&&!cmd.contains("игра"))p.hint("Команда не распознана");
        if(cmd.contains("продолж")||cmd.contains("игра"))p.playSelected();
        else if(wasPlaying&&!p.routePaused)p.player.play();
    }
    void pickText(){
        try{p.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),29);}
        catch(Exception e){p.hint("Нет выбора файлов");}
    }
    void search(){
        if(captions.lines.isEmpty()){p.hint("Загрузите текст или субтитры");return;}
        p.ask("Найти сцену","Слова из субтитров",q->{
            List<Long> results=captions.find(q);
            if(results.isEmpty()){p.hint("Ничего не найдено");return;}
            p.choose("Результаты",results.stream().map(t->p.clock(t)+"  "+captions.current(t)).toArray(String[]::new),n->p.player.setTime(Math.max(0,results.get(n)+captionDelay)));
        });
    }
    void read(Uri data,boolean folder){
        final int version=++firstFile;
        cancelTranslations(false);
        new Thread(()->{
            try{
                Uri file=data;
                if(folder){
                    String name=p.getIntent().getStringExtra("title").replaceFirst("\\.[^.]+$","").toLowerCase(Locale.ROOT);
                    Uri children=android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(data,android.provider.DocumentsContract.getTreeDocumentId(data));
                    file=null;
                    try(android.database.Cursor cursor=p.getContentResolver().query(children,new String[]{"document_id","_display_name"},null,null,null)){
                        while(cursor.moveToNext()){
                            String f=cursor.getString(1).toLowerCase(Locale.ROOT);
                            if(f.startsWith(name+".")&&f.matches(".*\\.(srt|vtt|lrc)")){
                                file=android.provider.DocumentsContract.buildDocumentUriUsingTree(data,cursor.getString(0));break;
                            }
                        }
                    }
                }
                if(file==null)throw new IOException();
                try(InputStream in=p.getContentResolver().openInputStream(file)){
                    TimedText text=TimedText.parse(new String(Library.bytes(in,3000000),"UTF-8"));
                    if(text.lines.isEmpty())throw new IOException();
                    String setting="sub/"+Playlist.token(file.toString());
                    p.runOnUiThread(()->{if(p.isDestroyed()||firstFile!=version)return;cancelTranslations(true);captionKey=setting;captionDelay=p.prefs().getInt(setting,0);translation=null;p.extra.original.lines.clear();captions=text;p.hint("Текст загружен");});
                }
            }catch(Exception e){p.runOnUiThread(()->{if(!p.isDestroyed()&&firstFile==version)p.hint("Нужен файл SRT, VTT или LRC в UTF-8");});}
        }).start();
    }
}
