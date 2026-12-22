package ru.fraza;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.speech.tts.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

final class Practice {
    final Main a;
    TextToSpeech tts;
    Practice(Main a){this.a=a;}
    void close(){if(tts!=null){tts.stop();tts.shutdown();tts=null;}}
    static String deck(SharedPreferences prefs,String id){return prefs.getString("deck/"+id,"Общая");}
    static final class Workload {
        final List<String> due=new ArrayList<>(),fresh=new ArrayList<>();
        int spent;
        int slots(int limit){return Math.min(fresh.size(),Math.max(0,limit-spent));}
    }
    static Map<String,Workload> loads(SharedPreferences prefs,long now){
        Map<String,Workload> all=new TreeMap<>();
        long today=day(now);
        for(String id:Main.ids(prefs,false)){
            Workload load=all.computeIfAbsent(deck(prefs,id),k->new Workload());
            long scheduled=prefs.getLong("at"+id,0);
            if(scheduled==0)load.fresh.add(id);
            else if(scheduled<=now)load.due.add(id);
            if(prefs.getLong("first/"+id,-1)==today)load.spent++;
        }
        return all;
    }
    static long day(long now){return Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay();}
    static int limit(SharedPreferences prefs,String deck){return prefs.getInt("limit/"+deck,Integer.MAX_VALUE);}
    static String[] due(SharedPreferences prefs){
        Map<String,Workload> map=loads(prefs,System.currentTimeMillis());
        List<String> ids=new ArrayList<>();
        for(Workload deck:map.values())ids.addAll(deck.due);
        for(Map.Entry<String,Workload> entry:map.entrySet()){
            Workload load=entry.getValue();
            ids.addAll(load.fresh.subList(0,load.slots(limit(prefs,entry.getKey()))));
        }
        return ids.toArray(new String[0]);
    }
    void decks(){
        Map<String,Workload> map=loads(a.prefs,System.currentTimeMillis());
        List<String> names=new ArrayList<>(map.keySet()),labels=new ArrayList<>();
        for(String name:names){
            Workload d=map.get(name);int limit=limit(a.prefs,name);
            labels.add(name+" • повторить "+d.due.size()+" • новых сегодня "+d.slots(limit)+" из "+d.fresh.size());
        }
        a.menu("Колоды • дневная нагрузка",labels.toArray(new String[0]),i->{
            String name=names.get(i);Workload d=map.get(name);
            a.menu(name,new String[]{"Повторить","Дневной лимит новых","Без ограничения"},j->{
                if(j==0){
                    if(!d.due.isEmpty())a.review(d.due.get(0));
                    else if(d.slots(limit(a.prefs,name))>0)a.review(d.fresh.get(0));
                    else a.say("Нет доступных карточек на сегодня");
                }
                if(j==1)a.ask("Новых за день • 0–1000","10",value->{
                    int n=Integer.parseInt(value);
                    if(n<0||n>1000){a.say("Укажите от 0 до 1000");return;}
                    a.prefs.edit().putInt("limit/"+name,n).apply();decks();
                });
                if(j==2){a.prefs.edit().remove("limit/"+name).apply();decks();}
            });
        });
    }
    void card(String id,JSONArray row){
        a.menu("Тренировка и настройки",new String[]{"Пропустить два слова","Обратная карточка","Исправить текст пары",
            "Диктант без сети","Переместить в колоду","Контекст видеореплики"},i->{
                if(i==0)cloze(row.optString(0));
                if(i==1)reverse(id,row);
                if(i==2)a.ask("Фраза",row.optString(0),first->a.ask("Перевод",row.optString(1),second->{
                    if(first.isEmpty()||second.isEmpty())return;
                    updatePair(id,first,second);
                }));
                if(i==3)dictation(row.optString(0));
                if(i==4)a.ask("Название колоды",deck(a.prefs,id),s->{if(!s.isEmpty())a.put("deck/"+id,s);});
                if(i==5)a.ask("Секунд до и после метки • 0–60","2 3",s->{
                    String[] values=s.trim().split("\\s+");
                    if(values.length!=2){a.say("Нужны два числа");return;}
                    int before=Integer.parseInt(values[0]),after=Integer.parseInt(values[1]);
                    if(before<0||after<0||before>60||after>60||before+after==0){a.say("Проверьте длительность");return;}
                    a.prefs.edit().putInt("before/"+id,before).putInt("after/"+id,after).apply();
                    a.say("Контекст сохранён");
                });
        });
    }
    void updatePair(String id,String first,String second){
        if(!a.prefs.contains(id))return;
        try{
            String paired=a.get("reverse/"+id);
            SharedPreferences.Editor editor=a.prefs.edit().putString(id,new JSONArray(a.get(id)).put(0,first).put(1,second).toString());
            if(!paired.isEmpty()&&a.prefs.contains(paired)){
                editor.putString(paired,new JSONArray(a.get(paired)).put(0,second).put(1,first).toString());
            }
            editor.apply();a.say("Изменения сохранены");
        }catch(JSONException e){a.error(e);}
    }
    void reverse(String id,JSONArray row){
        String paired=a.get("reverse/"+id);
        if(a.prefs.contains(paired)){a.review(paired);return;}
        if(row.optString(1).trim().isEmpty()){a.say("Сначала укажите перевод");return;}
        try{
            String other="card"+UUID.randomUUID();
            String value=new JSONArray(row.toString()).put(0,row.optString(1)).put(1,row.optString(0)).toString();
            a.prefs.edit().putString("reverse/"+id,other).putString("reverse/"+other,id)
                .putString("deck/"+other,deck(a.prefs,id)).putString(other,value).apply();
            a.review(other);
        }catch(Exception e){a.error(e);}
    }
    static final Pattern WORD=Pattern.compile("[\\p{L}\\p{M}\\p{N}]+");
    static List<String> words(String sentence){
        List<String> words=new ArrayList<>();
        Matcher m=WORD.matcher(sentence);
        while(m.find())words.add(m.group());
        return words;
    }
    void cloze(String text){
        List<String> words=words(text);
        if(words.size()<2){a.say("Нужны хотя бы два слова");return;}
        boolean[] check=new boolean[words.size()];
        new ru.tools.FieldDialog(a).setTitle("Выберите два пропуска")
            .setMultiChoiceItems(words.toArray(new String[0]),check,(d,i,on)->check[i]=on)
            .setPositiveButton("Начать",(d,k)->{
                List<String> hidden=new ArrayList<>();
                Matcher matcher=WORD.matcher(text);StringBuffer prompt=new StringBuffer();int index=0;
                while(matcher.find())if(check[index++]){
                    hidden.add(matcher.group());matcher.appendReplacement(prompt,"〔"+hidden.size()+"〕");
                }
                matcher.appendTail(prompt);
                if(hidden.size()!=2){a.say("Выберите ровно два слова");return;}
                LinearLayout form=new LinearLayout(a);form.setOrientation(LinearLayout.VERTICAL);
                for(String answer:hidden){
                    EditText input=new EditText(a);form.addView(input);
                    Button hint=new Button(a);hint.setText("Подсказка");
                    hint.setOnClickListener(v->hint.setText(answer.substring(0,answer.offsetByCodePoints(0,1))+"…"));
                    Button checkWord=new Button(a);checkWord.setText("Проверить слово");
                    checkWord.setOnClickListener(v->checkWord.setText(answer.equalsIgnoreCase(input.getText().toString().trim())?"Верно":"Попробуйте ещё"));
                    LinearLayout line=new LinearLayout(a);line.addView(hint);line.addView(checkWord);form.addView(line);
                }
                new ru.tools.FieldDialog(a).setTitle("Пропуски").setMessage(prompt.toString()).setView(form)
                    .setPositiveButton("Завершить",null).show();
            }).setNegativeButton("Отмена",null).show();
    }
    static String differences(String expected,String typed){
        List<String> ref=words(expected),actual=words(typed);StringBuilder lines=new StringBuilder();
        for(int i=0;i<Math.max(ref.size(),actual.size());i++){
            String want=i<ref.size()?ref.get(i):"—",got=i<actual.size()?actual.get(i):"—";
            if(!want.equalsIgnoreCase(got))lines.append(i+1).append(" • ").append(got).append(" → ").append(want).append('\n');
        }
        return lines.length()==0?"Все слова совпали":lines.toString();
    }
    void install(){
        a.confirm("Нет установленного локального голоса. Открыть установку голосовых данных?",()->
            a.open(new Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)));
    }
    void dictation(String text){
        close();
        tts=new TextToSpeech(a,status->a.runOnUiThread(()->{
            if(a.isDestroyed()||a.isFinishing()||tts==null)return;
            if(status!=TextToSpeech.SUCCESS||tts.getVoices()==null){install();return;}
            List<Voice> voices=new ArrayList<>();
            for(Voice voice:tts.getVoices())if(!voice.isNetworkConnectionRequired()&&!voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))voices.add(voice);
            if(voices.isEmpty()){install();return;}
            voices.sort(Comparator.comparing(v->v.getLocale().getDisplayName()));
            a.menu("Локальный голос",voices.stream().map(v->v.getLocale().getDisplayName()+" • "+v.getName()).toArray(String[]::new),n->{
                if(tts==null||tts.setVoice(voices.get(n))!=TextToSpeech.SUCCESS){install();return;}
                Runnable play=()->{if(tts!=null&&tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"dictation")<0)install();};
                EditText field=new EditText(a);field.setHint("Введите услышанное");
                AlertDialog d=new ru.tools.FieldDialog(a).setTitle("Диктант").setView(field)
                    .setPositiveButton("Проверить",(dlg,i)->a.show("Сверка слов",differences(text,field.getText().toString())))
                    .setNeutralButton("Повторить",null).setNegativeButton("Отмена",null).show();
                d.getButton(-3).setOnClickListener(v->play.run());d.setOnDismissListener(x->close());play.run();
            });
        }));
    }
    static final class Cue{
        final long time;
        final String text;
        Cue(long time,String text){this.time=time;this.text=text;}
    }
    static List<Cue> subtitles(String raw){
        List<Cue> results=new ArrayList<>();
        Pattern stamp=Pattern.compile("^(?:[0-9]+\\n)?(\\d{1,3}):(\\d{2}):(\\d{2})[,.](\\d{3})\\s*-->[^\\n]*\\n([\\s\\S]+)$");
        for(String block:raw.replace("\r","").replace("\ufeff","").split("\\n[ \\t]*\\n+")){
            Matcher match=stamp.matcher(block.trim());if(!match.matches())continue;
            String text=match.group(5).replaceAll("<[^>]*>","").trim();
            if(text.isEmpty())continue;
            long time=Long.parseLong(match.group(1))*3600000+Long.parseLong(match.group(2))*60000+
                Long.parseLong(match.group(3))*1000+Long.parseLong(match.group(4));
            results.add(new Cue(time,text));if(results.size()>=10000)break;
        }
        return results;
    }
    void importSrt(Uri uri){
        a.work(()->subtitles(Main.text(a.getContentResolver().openInputStream(uri))),lines->{
            if(lines.isEmpty()){a.say("Нет реплик SRT");return;}
            boolean[] on=new boolean[lines.size()];
            new ru.tools.FieldDialog(a).setTitle("Выберите реплики")
                .setMultiChoiceItems(lines.stream().map(c->c.time/1000+" с • "+c.text).toArray(String[]::new),on,(d,i,b)->on[i]=b)
                .setPositiveButton("В колоду",(d,n)->a.ask("Название колоды","Субтитры",name->{
                    if(name.isEmpty())return;
                    SharedPreferences.Editor edit=a.prefs.edit();int count=0;
                    for(int i=0;i<on.length;i++)if(on[i]){
                        Cue line=lines.get(i);String id="card"+UUID.randomUUID();
                        edit.putString("deck/"+id,name).putString(id,new JSONArray().put(line.text).put("").put(line.time).put("").toString());
                        count++;
                    }
                    edit.apply();a.say("Добавлено • "+count+". Укажите перевод в настройках карточки.");
                })).setNegativeButton("Отмена",null).show();
        });
    }
    void mistakes(){
        a.menu("Неделя ошибок",new String[]{"Текущая неделя","Прошлая неделя","Две недели назад","Три недели назад"},i->{
            long first=LocalDate.now().with(DayOfWeek.MONDAY).minusWeeks(i).toEpochDay();
            Map<String,Integer> scores=new HashMap<>();
            for(String id:Main.ids(a.prefs,false)){
                int total=0;
                for(int k=0;k<7;k++)total+=a.prefs.getInt("error/"+(first+k)+"/"+id,0);
                if(total>0)scores.put(id,total);
            }
            List<String> list=new ArrayList<>(scores.keySet());list.sort((x,y)->Integer.compare(scores.get(y),scores.get(x)));
            if(list.isEmpty()){a.say("Нет отмеченных ошибок за неделю");return;}
            exercise(list.subList(0,Math.min(10,list.size())),0,0);
        });
    }
    void exercise(List<String> items,int index,int right){
        String key="score/"+String.join(",",items);
        if(index==items.size()){
            int previous=a.prefs.getInt(key,-1);
            a.show("Тренировка ошибок","Верно • "+right+" из "+items.size()+"\n"+(previous<0?"Первый результат для этого набора":"Изменение • "+(right-previous)));
            a.prefs.edit().putInt(key,right).apply();return;
        }
        try{
            JSONArray row=new JSONArray(a.get(items.get(index)));
            a.ask(row.getString(0),"",answer->{
                String expected=row.optString(1);boolean correct=Main.norm(expected).equals(Main.norm(answer));
                a.confirm((correct?"Верно":"Ответ • "+expected)+"\nСледующее задание",()->exercise(items,index+1,right+(correct?1:0)));
            });
        }catch(Exception e){a.error(e);}
    }
}
