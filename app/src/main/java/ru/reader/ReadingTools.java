package ru.reader;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.os.SystemClock;
import android.speech.tts.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.*;
import java.time.*;
import java.util.*;
import org.json.JSONArray;

/** Per-book options use the full document URI. Time is counted only in the foreground. */
final class ReadingTools {
    final Main a;
    ReadingTools(Main a){this.a=a;}
    String[] parallel;
    TextView translation;
    String paired="";
    long start=-1,active,lastMove;
    int lastPage=-1,steps;
    long readingMs;
    String previous="";
    boolean resumed;
    void menu(){
        a.menu("Книга и чтение",new String[]{"Полки","Положить открытую книгу на полку","Голос и язык книги",
            "Проверить кодировку","Календарь чтения","Параллельный перевод","Следующий абзац","Предыдущий абзац"},i->{
            if(i==0){shelves(false);return;}
            if(i==4){calendar();return;}
            if(a.rows.length==0){a.say("Откройте книгу");return;}
            if(i==1)shelves(true);
            if(i==2)voices();
            if(i==3)preview(Uri.parse(a.loaded),false);
            if(i==5)parallel();
            if(i==6||i==7){a.stop();a.pos=Math.min(a.rows.length-1,Math.max(0,a.pos+(i==6?1:-1)));a.render();}
        });
    }
    static String decode(byte[] data,String charset){
        return new String(data,Charset.forName(charset)).replaceFirst("^\ufeff","");
    }
    private static final int SAMPLE_BYTES=2048;
    static boolean utf8Preview(byte[] sample){
        // The byte limit may split a character. Full document decoding is still strict.
        return !StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(sample),
            java.nio.CharBuffer.allocate(sample.length),sample.length<SAMPLE_BYTES).isError();
    }
    void preview(Uri uri,boolean opening){
        a.stop();int ticket=++a.request;
        a.work(()->{
            try(InputStream in=a.getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("Нет доступа к книге");
                byte[] buf=new byte[SAMPLE_BYTES];int used=0;
                while(used<buf.length){int n=in.read(buf,used,buf.length-used);if(n<=0)break;used+=n;}
                return Arrays.copyOf(buf,used);
            }
        },sample->{
            if(ticket!=a.request)return;
            if(Epub.zipHeader(sample)){
                if(opening)a.load(uri);else a.say("Кодировка задаётся только для текстовых книг");
                return;
            }
            String key="encoding/"+uri;
            String[] names={"UTF-8","windows-1251"};
            int first="windows-1251".equals(a.get(key))?1:0;
            if(!a.prefs.contains(key)&&!utf8Preview(sample))first=1;
            int[] selected={first};
            LinearLayout panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);
            RadioGroup options=new RadioGroup(a);
            TextView text=new TextView(a);text.setPadding(a.dp(18),0,a.dp(18),0);
            for(int i=0;i<2;i++){
                RadioButton b=new RadioButton(a);b.setText(names[i]);b.setId(i+1);options.addView(b);
            }
            panel.addView(options);panel.addView(text);
            options.setOnCheckedChangeListener((group,id)->{
                selected[0]=id-1;
                String value=decode(sample,names[selected[0]]);
                text.setText(value.substring(0,Math.min(450,value.length())));
            });
            options.check(first+1);
            new ru.tools.FieldDialog(a).setTitle("Кодировка • предпросмотр").setView(panel)
                .setPositiveButton("Читать",(d,n)->{
                    if(ticket!=a.request)return;
                    a.put(key,names[selected[0]]);a.load(uri);
                }).setNegativeButton("Отмена",null).show();
        });
    }
    void voices(){
        if(!a.ready||a.voice.getVoices()==null){a.say("Голоса недоступны");return;}
        List<Voice> local=new ArrayList<>();
        for(Voice v:a.voice.getVoices())if(!v.isNetworkConnectionRequired()&&!v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))local.add(v);
        if(local.isEmpty()){a.say("Нет установленных локальных голосов");return;}
        local.sort(Comparator.comparing(v->v.getLocale().getDisplayName()+" "+v.getName()));
        String book=a.loaded;
        a.menu("Язык книги и локальный голос",local.stream().map(v->v.getLocale().getDisplayName()+" • "+v.getName()).toArray(String[]::new),n->{
            if(!book.equals(a.loaded))return;
            Voice selected=local.get(n);
            a.stop();a.put("voice/"+book,selected.getName());a.say("Голос книги сохранён");
        });
    }
    boolean useVoice(){
        String selected=a.get("voice/"+a.loaded);
        if(selected.isEmpty()){
            Voice def=a.voice.getDefaultVoice();
            if(def!=null&&!def.isNetworkConnectionRequired()&&!def.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
                    &&a.voice.setVoice(def)==TextToSpeech.SUCCESS)return true;
        }else if(a.voice.getVoices()!=null){
            for(Voice v:a.voice.getVoices())if(v.getName().equals(selected)&&!v.isNetworkConnectionRequired()
                    &&!v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)&&a.voice.setVoice(v)==TextToSpeech.SUCCESS)return true;
        }
        a.say("Локальный голос недоступен. Выберите установленный голос книги");voices();return false;
    }
    static Map<LocalDate,Long> split(long end,long elapsed,ZoneId zone){
        Map<LocalDate,Long> totals=new LinkedHashMap<>();
        long from=end-Math.max(0,elapsed);
        while(from<end){
            LocalDate day=Instant.ofEpochMilli(from).atZone(zone).toLocalDate();
            long until=Math.min(end,day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli());
            if(until<=from)break;
            totals.put(day,until-from);from=until;
        }
        return totals;
    }
    void saveTime(){
        if(start<0)return;
        long now=SystemClock.elapsedRealtime(),delta=Math.max(0,now-start);
        start=-1;active+=delta;
        SharedPreferences.Editor edit=a.prefs.edit();
        for(Map.Entry<LocalDate,Long> e:split(System.currentTimeMillis(),delta,ZoneId.systemDefault()).entrySet()){
            String key="reading/"+e.getKey();
            edit.putLong(key,a.prefs.getLong(key,0)+e.getValue());
        }
        edit.apply();
    }
    void startTime(){if(resumed&&a.rows.length>0&&start<0)start=SystemClock.elapsedRealtime();}
    void calendar(){
        saveTime();startTime();
        TreeMap<String,Long> days=new TreeMap<>(Collections.reverseOrder());
        for(String key:a.prefs.getAll().keySet())if(key.startsWith("reading/"))days.put(key.substring(8),a.prefs.getLong(key,0));
        StringBuilder summary=new StringBuilder();
        for(String day:days.keySet()){
            long sec=days.get(day)/1000;
            summary.append(day).append(" • ").append(sec/60).append(" мин ").append(sec%60).append(" с\n");
        }
        new ru.tools.FieldDialog(a).setTitle("Чтение по дням").setMessage(days.isEmpty()?"Нет данных":summary.toString())
            .setPositiveButton("Закрыть",null).setNegativeButton("Очистить",(d,n)->a.confirm("Удалить только статистику чтения?",()->{
                SharedPreferences.Editor edit=a.prefs.edit();
                for(String key:a.prefs.getAll().keySet())if(key.startsWith("reading/"))edit.remove(key);
                edit.apply();start=-1;startTime();steps=0;readingMs=0;lastMove=active;
            })).show();
    }
    String estimate(Map<Integer,Integer> chapters){
        startTime();
        long time=active+(start<0?0:SystemClock.elapsedRealtime()-start);
        if(!previous.equals(a.loaded)){previous=a.loaded;lastPage=-1;steps=0;readingMs=0;}
        if(lastPage!=a.pos){
            if(lastPage>=0&&lastPage+1==a.pos&&time>lastMove){steps++;readingMs+=time-lastMove;}
            lastMove=time;lastPage=a.pos;
        }
        if(steps<3)return "";
        int end=a.pos+1;
        while(end<a.rows.length&&Objects.equals(chapters.get(end),chapters.get(a.pos)))end++;
        return " • до конца "+(chapters.isEmpty()?"книги":"главы")+" ≈ "+(long)Math.ceil((end-a.pos)*readingMs/60000d/steps)+" мин";
    }
    void shelves(boolean add){
        List<String> names=new ArrayList<>();
        for(String key:a.prefs.getAll().keySet())if(key.startsWith("shelf/"))names.add(key.substring(6));
        Collections.sort(names);if(add)names.add("Новая полка");
        a.menu("Книжные полки",names.toArray(new String[0]),i->{
            if(add&&i==names.size()-1)a.ask("Название полки","",name->{if(!name.isEmpty())shelf(name,true);});
            else shelf(names.get(i),add);
        });
    }
    void shelf(String name,boolean add){
        String key="shelf/"+name;List<String> books=new ArrayList<>();
        try{
            JSONArray data=new JSONArray(a.get(key));
            for(int i=0;i<data.length();i++)books.add(data.getString(i));
        }catch(Exception ignored){}
        if(add&&!books.contains(a.loaded)){
            books.add(a.loaded);a.put(key,new JSONArray(books).toString());
        }
        a.work(()->{
            List<String> labels=new ArrayList<>();
            for(String id:books){
                String title="Книга "+(labels.size()+1);
                try(android.database.Cursor cur=a.getContentResolver().query(Uri.parse(id),new String[]{"_display_name"},null,null,null)){
                    if(cur!=null&&cur.moveToFirst())title=cur.getString(0);
                }catch(Exception ignored){}
                labels.add(title);
            }
            return labels;
        },labels->a.menu(name,labels.toArray(new String[0]),i->a.menu(labels.get(i),
            new String[]{"Читать","Выше","Ниже","Убрать с полки"},action->{
                if(action==0){a.load(Uri.parse(books.get(i)));return;}
                if(action==1&&i>0)Collections.swap(books,i,i-1);
                if(action==2&&i+1<books.size())Collections.swap(books,i,i+1);
                if(action==3)books.remove(i);
                a.put(key,new JSONArray(books).toString());shelf(name,false);
            })));
    }
    String pairKey(){return "translation/"+a.loaded;}
    String positionKey(){return "pair/"+a.loaded+"|"+paired+"/";}
    void parallel(){
        a.menu("Параллельное чтение",new String[]{"Выбрать перевод","Связать с абзацем перевода","Открыть связанный абзац","Скрыть перевод"},n->{
            if(n==0){a.pick("*/*",77);return;}
            if(n==3){a.prefs.edit().remove(pairKey()).apply();clearParallel();return;}
            if(parallel==null){a.say("Выберите перевод");return;}
            if(n==2){
                int index=a.prefs.getInt(positionKey()+a.pos,-1);
                if(index<0){a.say("Пара не задана");return;}
                a.load(Uri.parse(paired),index);return;
            }
            a.ask("Номер абзаца перевода • 1–"+parallel.length,"1",value->{
                int at=Integer.parseInt(value)-1;
                if(at<0||at>=parallel.length){a.say("Абзац не найден");return;}
                a.confirm(parallel[at]+"\n\nСвязать с текущим абзацем?",()->{
                    a.prefs.edit().putInt(positionKey()+a.pos,at).apply();showPair();
                });
            });
        });
    }
    void clearParallel(){
        parallel=null;paired="";
        if(translation!=null)translation.setVisibility(android.view.View.GONE);
    }
    void readParallel(String uri){
        if(!uri.startsWith("content://"))return;
        String source=a.loaded;
        a.work(()->Main.paragraphs(a,Uri.parse(uri),new HashMap<>()),rows->{
            if(!source.equals(a.loaded)||rows.length==0)return;
            paired=uri;parallel=rows;a.put(pairKey(),uri);showPair();
        });
    }
    void showPair(){
        if(parallel==null)return;
        int next=a.prefs.getInt(positionKey()+a.pos,-1);
        if(next>=0&&next<parallel.length)a.prefs.edit().putInt(positionKey()+"last",next).apply();
        int at=next>=0?next:a.prefs.getInt(positionKey()+"last",-1);
        if(translation==null)translation=a.label("",18,new ru.atlas.one.OnePalette(a).ink);
        translation.setVisibility(android.view.View.VISIBLE);
        translation.setText((next<0?"Нет пары • последняя отметка":"Перевод")+
            (at>=0&&at<parallel.length?" • "+(at+1)+"\n"+parallel[at]:""));
    }
}
