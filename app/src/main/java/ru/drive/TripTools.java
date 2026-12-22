package ru.drive;

import android.content.SharedPreferences;
import android.media.MediaMetadata;
import android.media.MediaMetadataRetriever;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.*;
import android.widget.EditText;
import java.util.*;
import java.util.function.*;
import org.json.*;
import static ru.drive.Library.*;

/** Phone-side collection tools. Metadata inspection never opens an HTTP URL. */
final class TripTools {
    final DriveActivity a;
    final SharedPreferences prefs;
    TripTools(DriveActivity a){this.a=a;prefs=settings(a);}
    void options(List<String> names,List<Runnable> tasks){
        names.add("Перемотка по категориям");tasks.add(this::step);
        names.add("После паузы • вернуть 8 с книги");tasks.add(()->choose("После какого перерыва?",new String[]{"Отключить","1 мин","5 мин","15 мин","30 мин"},
            i->prefs.edit().putInt("context",new int[]{0,1,5,15,30}[i]).apply()));
        names.add("Темп отдельного урока");tasks.add(()->load(this::lesson));
        names.add("Проверить доступ без сети");tasks.add(()->scan(0));
        names.add("Выпуски на время поездки");tasks.add(()->ask("Продолжительность поездки в минутах","45",value->{
            try{int n=Integer.parseInt(value);if(n<=0||n>1440)throw new NumberFormatException();scan(n);}
            catch(NumberFormatException e){a.toast("Укажите от 1 до 1440 минут");}
        }));
        names.add("Резерв для интернет-радио");tasks.add(()->load(this::backup));
        names.add("Мои поездки");tasks.add(()->load(this::queues));
        names.add("Послушать снова • отметить момент");tasks.add(this::mark);
        names.add("Сохранённые моменты");tasks.add(()->load(this::marks));
    }
    void choose(String title,String[] names,IntConsumer pick){
        if(names.length==0){a.toast("Список пуст");return;}
        new ru.tools.FieldDialog(a).setTitle(title).setItems(names,(d,n)->pick.accept(n)).show();
    }
    void ask(String title,String value,Consumer<String> save){
        EditText field=new EditText(a);field.setText(value);field.setSingleLine();
        new ru.tools.FieldDialog(a).setTitle(title).setView(field).setNegativeButton("Отмена",null)
            .setPositiveButton("Далее",(d,i)->save.accept(field.getText().toString().trim())).show();
    }
    boolean allowedNow(){return a.started&&!a.isDestroyed()&&allowed(a)&&a.owner.equals(profile(a));}
    void load(Consumer<List<Track>> action){
        a.worker.execute(()->{
            try{
                List<Track> tracks=read(a);
                a.ui.post(()->{if(allowedNow())action.accept(tracks);});
            }catch(Exception failure){a.ui.post(()->{if(allowedNow())a.toast("Коллекция недоступна");});}
        });
    }
    void step(){
        String[] categories={MUSIC,BOOK,POD,"Лекции"};
        choose("Категория",categories,i->choose("Шаг в обе стороны",new String[]{"5 с","10 с","15 с","30 с","60 с"},
            j->prefs.edit().putInt("step/"+categories[i],new int[]{5,10,15,30,60}[j]).apply()));
    }
    void lesson(List<Track> items){
        items.removeIf(t->!LESSON.equals(t.group));
        if(items.isEmpty()){a.toast("Включите озвучивание карточек «Фразы»");return;}
        choose("Урок",items.stream().map(t->t.title).toArray(String[]::new),i->choose("Темп со следующего запуска",
            new String[]{"0,75×","1×","1,25×","1,5×"},j->prefs.edit().putFloat("speed/"+items.get(i).id,new float[]{.75f,1,1.25f,1.5f}[j]).apply()));
    }
    static long localDuration(DriveActivity a,Track t){
        MediaMetadataRetriever r=new MediaMetadataRetriever();
        try{
            if(t.source.startsWith("content://"))r.setDataSource(a,Uri.parse(t.source));
            else r.setDataSource(t.source);
            return Math.max(0,Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)));
        }catch(Exception failure){return 0;}
        finally{try{r.release();}catch(Exception ignored){}}
    }
    void scan(int minutes){
        a.toast("Проверяю доступные файлы…");
        a.worker.execute(()->{
            long total=0,limit=minutes*60000L;
            List<Track> chosen=new ArrayList<>();
            StringBuilder online=new StringBuilder(),missing=new StringBuilder(),titles=new StringBuilder();
            try{
                for(Track t:read(a)){
                    if(Thread.currentThread().isInterrupted())return;
                    if(t.speech()||minutes>0&&!POD.equals(t.group))continue;
                    if(t.live()||link(t.source)){online.append("\n").append(t.title);continue;}
                    long length=localDuration(a,t);
                    if(length==0){missing.append("\n").append(t.title);continue;}
                    if(minutes>0&&length>limit-total)continue;
                    chosen.add(t);total+=length;
                    if(minutes>0)titles.append("\n").append(t.title).append(" • ").append(a.clock(length));
                }
            }catch(Exception failure){a.ui.post(()->{if(allowedNow())a.toast("Ошибка чтения коллекции");});return;}
            String text=minutes==0?"Аудиофайлы • "+chosen.size()+" • "+a.clock(total)
                +"\nДокументы облачных провайдеров могут требовать сеть.\n\nИнтернет"+(online.length()==0?" • нет":online)
                +"\n\nНе удалось проверить"+(missing.length()==0?" • нет":missing)
                :"Местные выпуски • "+a.clock(total)+"\nОсталось • "+a.clock(limit-total)+titles;
            a.ui.post(()->{
                if(!allowedNow())return;
                ru.tools.FieldDialog d=new ru.tools.FieldDialog(a).setTitle(minutes==0?"Готовность к поездке":"Подборка на "+minutes+" мин").setMessage(text);
                if(minutes>0&&!chosen.isEmpty())d.setPositiveButton("Сохранить поездку",(x,n)->save(chosen));
                d.setNegativeButton("Закрыть",null).show();
            });
        });
    }
    void backup(List<Track> tracks){
        List<Track> radio=new ArrayList<>(),songs=new ArrayList<>();
        for(Track t:tracks){
            if(t.live())radio.add(t);
            else if(MUSIC.equals(t.group)&&!link(t.source))songs.add(t);
        }
        if(radio.isEmpty()){a.toast("Добавьте интернет-радио");return;}
        choose("Станция",radio.stream().map(t->t.title).toArray(String[]::new),i->{
            String key="fallback/"+radio.get(i).id;
            boolean[] selected=new boolean[songs.size()];
            try{
                List<Track> old=DriveService.tripTracks(songs,prefs.getString(key,"[]"));
                for(int j=0;j<songs.size();j++)selected[j]=old.contains(songs.get(j));
            }catch(Exception ignored){}
            new ru.tools.FieldDialog(a).setTitle("Местный альбом после 15 с обрыва")
                .setMultiChoiceItems(songs.stream().map(t->t.title).toArray(String[]::new),selected,(d,k,on)->selected[k]=on)
                .setPositiveButton("Сохранить",(d,k)->{
                    JSONArray ids=new JSONArray();
                    for(int j=0;j<songs.size();j++)if(selected[j])ids.put(songs.get(j).id);
                    prefs.edit().putString(key,ids.toString()).apply();
                }).setNeutralButton("Отключить",(d,k)->prefs.edit().remove(key).apply()).setNegativeButton("Отмена",null).show();
        });
    }
    void save(List<Track> items){
        ask("Название поездки","",name->{
            if(name.isEmpty()||name.length()>50||prefs.contains("trip/"+name)){a.toast("Укажите новое название до 50 символов");return;}
            JSONArray ids=new JSONArray();
            for(Track t:items)ids.put(t.id);
            prefs.edit().putString("trip/"+name,ids.toString()).apply();a.toast("Поездка сохранена");
        });
    }
    void queues(List<Track> tracks){
        List<String> names=new ArrayList<>();names.add("Новая поездка");names.add("Вернуться ко всей коллекции");
        for(String key:prefs.getAll().keySet())if(key.startsWith("trip/"))names.add(key.substring(5));
        choose("Поездки",names.toArray(new String[0]),n->{
            if(n==0){
                boolean[] selected=new boolean[tracks.size()];
                new ru.tools.FieldDialog(a).setTitle("Записи по порядку коллекции")
                    .setMultiChoiceItems(tracks.stream().map(t->t.title).toArray(String[]::new),selected,(d,i,on)->selected[i]=on)
                    .setPositiveButton("Далее",(d,k)->{
                        List<Track> chosen=new ArrayList<>();
                        for(int i=0;i<tracks.size();i++)if(selected[i])chosen.add(tracks.get(i));
                        if(chosen.isEmpty())a.toast("Выберите хотя бы одну запись");else save(chosen);
                    }).setNegativeButton("Отмена",null).show();
                return;
            }
            DriveService.stopLocal();
            String trip=n==1?"":names.get(n);
            prefs.edit().putString("activeTrip",trip).apply();
            a.show(DriveService.ROOT,trip.isEmpty()?"Коллекция":trip);
        });
    }
    void mark(){
        if(a.controller==null)return;
        MediaMetadata m=a.controller.getMetadata();PlaybackState state=a.controller.getPlaybackState();
        if(m==null||state==null||(state.getActions()&PlaybackState.ACTION_SEEK_TO)==0){a.toast("Выберите запись с перемоткой");return;}
        long at=state.getPosition()+(long)(state.getPlaybackSpeed()*(SystemClock.elapsedRealtime()-state.getLastPositionUpdateTime()));
        String id=m.getString(MediaMetadata.METADATA_KEY_MEDIA_ID);
        prefs.edit().putString("again/"+System.currentTimeMillis(),id+"/"+Math.max(0,at)).apply();
        a.toast("Отмечено • "+a.clock(at));
    }
    void marks(List<Track> tracks){
        List<String> names=new ArrayList<>();List<Runnable> actions=new ArrayList<>();
        for(Map.Entry<String,?> entry:prefs.getAll().entrySet())if(entry.getKey().startsWith("again/")){
            String[] pair=String.valueOf(entry.getValue()).split("/");
            int i=find(tracks,pair[0]);if(i<0||pair.length!=2)continue;
            try{
                Track t=tracks.get(i);long ms=Long.parseLong(pair[1]);
                names.add(a.clock(ms)+" • "+t.title);
                actions.add(()->{
                    if(a.controller==null)return;
                    Bundle extras=new Bundle();extras.putLong("bookmark",ms);
                    a.controller.getTransportControls().playFromMediaId(t.id,extras);
                });
            }catch(NumberFormatException ignored){}
        }
        choose("Послушать снова • в пределах текущей очереди",names.toArray(new String[0]),i->actions.get(i).run());
    }
}
