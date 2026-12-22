package ru.volna;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.widget.*;
import android.text.*;
import java.util.*;
import static ru.volna.Playlist.Item;

final class MediaIndex {
    final Home h;
    int pending; long lastScan=-60000;
    volatile int generation;
    volatile int searchId;
    List<Item> items=new ArrayList<>();
    MediaIndex(Home h){this.h=h;}
    String[] permissions(){
        if(Build.VERSION.SDK_INT<33)return new String[]{"android.permission.READ_EXTERNAL_STORAGE"};
        List<String> p=new ArrayList<>(Arrays.asList("android.permission.READ_MEDIA_VIDEO","android.permission.READ_MEDIA_AUDIO","android.permission.READ_MEDIA_IMAGES"));
        if(Build.VERSION.SDK_INT>=34)p.add("android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
        return p.toArray(new String[0]);
    }
    boolean allowed(){for(String p:permissions())if(h.checkSelfPermission(p)==0)return true;return false;}
    void open(){
        if(h.kids())return;
        h.choose("Медиатека устройства",new String[]{"Видео и музыка","Видео","Музыка",h.option("index","Обновлять при возврате"),"Настроить доступ","Фото","Запасной декодер FFmpeg","По годам и месяцам","Альбомы и издания"},i->{
            if(i==6){LocalMedia.choose(h);return;}
            if(i==3){h.prefs().edit().putBoolean("index",!h.flag("index")).apply();if(!h.flag("index")){items.clear();generation++;return;}}
            pending=i==3||i==4?0:i;
            if(i==4||!allowed()||(i==5&&Build.VERSION.SDK_INT>=33&&h.checkSelfPermission("android.permission.READ_MEDIA_IMAGES")!=0&&(Build.VERSION.SDK_INT<34||h.checkSelfPermission("android.permission.READ_MEDIA_VISUAL_USER_SELECTED")!=0))){h.requestPermissions(permissions(),85);return;}
            scan(i==3?0:i);
        });
    }
    void scan(int show){
        if(h.kids()||!allowed()){items.clear();if(show>=0)h.hint("Разрешите доступ к медиафайлам");return;}
        long now=android.os.SystemClock.elapsedRealtime();
        if(show<0&&now-lastScan<60000)return;
        lastScan=now;
        int id=++generation;
        if(show>=0)h.hint("Читаю медиатеку…");
        new Thread(()->{
            List<Item> next=new ArrayList<>();
            for(int kind:show==5?new int[]{2}:new int[]{0,1}){
                boolean music=kind==1,photo=kind==2;
                Uri base=photo?MediaStore.Images.Media.EXTERNAL_CONTENT_URI:music?MediaStore.Audio.Media.EXTERNAL_CONTENT_URI:MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
                String[] cols=music?new String[]{"_id","_display_name","artist","album","date_added"}:new String[]{"_id","_display_name","date_added"};
                try(Cursor c=h.getContentResolver().query(base,cols,null,null,null)){
                    if(c!=null)while(c.moveToNext()){
                        if(id!=generation)return;if(next.size()>=50000)break;
                        String name=c.getString(1);if(name==null)continue;
                        Item item=new Item(name,ContentUris.withAppendedId(base,c.getLong(0)).toString(),photo?"Фото":music?"Музыка · "+c.getString(2)+" · "+c.getString(3):"Видео");
                        if(music){item.artist=c.getString(2);item.album=c.getString(3);}
                        long seconds=c.getLong(music?4:2);
                        if(seconds>0)item.month=java.time.YearMonth.from(java.time.Instant.ofEpochSecond(seconds).atZone(java.time.ZoneId.systemDefault())).toString();
                        next.add(item);
                    }
                }catch(SecurityException ignored){}catch(Exception ex){h.runOnUiThread(()->h.hint("Часть медиатеки недоступна"));}
            }
            next.sort(Comparator.comparing(x->x.title,String.CASE_INSENSITIVE_ORDER));
            h.runOnUiThread(()->{if(h.isDestroyed()||h.kids()||generation!=id)return;items=next;if(show>=0){if(next.size()>=50000)h.hint("Показаны первые 50 000 файлов");display(show);}});
        }).start();
    }
    static String standard(String album){
        return album.replaceFirst("(?iu)[ (\\[—-]*(?:deluxe|expanded|special|расширенное|специальное)(?: edition| издание)?[)\\]]*$","").trim();
    }
    void calendar(){
        SortedMap<String,SortedMap<String,List<Item>>> years=new TreeMap<>(Collections.reverseOrder());
        for(Item x:items)if(x.month.length()==7)
            years.computeIfAbsent(x.month.substring(0,4),key->new TreeMap<>()).computeIfAbsent(x.month,key->new ArrayList<>()).add(x);
        if(years.isEmpty()){h.hint("Нет дат добавления");return;}
        String[] labels=years.keySet().toArray(new String[0]);
        h.choose("Год добавления",labels,i->{
            Map<String,List<Item>> months=years.get(labels[i]);String[] names=months.keySet().toArray(new String[0]);
            h.choose("Месяц",names,j->display(7,months.get(names[j])));
        });
    }
    void albums(){
        SortedMap<String,SortedMap<String,List<Item>>> albums=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for(Item x:items)if(x.album!=null&&!x.album.isEmpty())
            albums.computeIfAbsent(x.artist+" • "+standard(x.album),key->new TreeMap<>()).computeIfAbsent(x.album,key->new ArrayList<>()).add(x);
        if(albums.isEmpty()){h.hint("Нет альбомов");return;}
        String[] labels=albums.keySet().toArray(new String[0]);
        h.choose("Альбом",labels,i->{
            Map<String,List<Item>> editions=albums.get(labels[i]);String[] names=editions.keySet().toArray(new String[0]);
            h.choose("Издание",names,j->display(8,editions.get(names[j])));
        });
    }
    void display(int filter){
        if(filter==7){calendar();return;}
        if(filter==8){albums();return;}
        List<Item> all=new ArrayList<>();
        for(Item x:items)if(filter==5||filter==0||(filter==1)==x.group.equals("Видео"))all.add(x);
        display(filter,all);
    }
    void display(int filter,List<Item> all){
        if(all.isEmpty()){h.hint("Нет доступных файлов. Проверьте разрешения");return;}
        LinearLayout box=new LinearLayout(h);box.setOrientation(1);EditText q=new EditText(h);ru.tools.Fields.label(q,"Поиск");q.setHint("Файл, исполнитель или альбом");q.setSingleLine();box.addView(q);
        if(filter==8){
            ImageView cover=new ImageView(h);box.addView(cover,-1,h.dp(110));
            new Thread(()->{
                android.media.MediaMetadataRetriever reader=new android.media.MediaMetadataRetriever();
                try{
                    reader.setDataSource(h,Uri.parse(all.get(0).url));
                    byte[] image=reader.getEmbeddedPicture();if(image==null)return;
                    android.graphics.BitmapFactory.Options opt=new android.graphics.BitmapFactory.Options();
                    opt.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(image,0,image.length,opt);
                    opt.inJustDecodeBounds=false;opt.inSampleSize=Math.max(1,Math.max(opt.outWidth,opt.outHeight)/320);
                    android.graphics.Bitmap bitmap=android.graphics.BitmapFactory.decodeByteArray(image,0,image.length,opt);
                    h.runOnUiThread(()->{if(!h.isDestroyed())cover.setImageBitmap(bitmap);});
                }catch(Exception ignored){}finally{try{reader.release();}catch(Exception ignored){}}
            }).start();
        }
        ListView list=new ListView(h);box.addView(list,-1,h.dp(370));
        List<Item> shown=new ArrayList<>();
        ArrayAdapter<String> rows=new ArrayAdapter<>(ru.tools.Fields.light(h),android.R.layout.simple_list_item_1);list.setAdapter(rows);
        Runnable update=()->{
            String s=q.getText().toString().toLowerCase(Locale.ROOT);
            shown.clear();rows.setNotifyOnChange(false);rows.clear();
            for(Item x:all)if((x.title+" "+x.group).toLowerCase(Locale.ROOT).contains(s)){shown.add(x);rows.add(x.title+"\n"+x.group);}
            rows.notifyDataSetChanged();
        };
        q.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int i,int j,int k){}
            public void onTextChanged(CharSequence s,int i,int j,int k){}
            public void afterTextChanged(Editable e){update.run();}
        });update.run();
        AlertDialog dialog=new ru.tools.FieldDialog(h).setTitle("На устройстве • "+all.size()).setView(box).setNegativeButton("Закрыть",null).show();
        list.setOnItemClickListener((a,v,i,id)->{
            if(filter==5){Item x=shown.get(i);if(!h.kids())ru.tools.Photo.show(h,Uri.parse(x.url),x.title);return;}
            if(filter!=7&&filter!=8)dialog.dismiss();int start=Math.max(0,i-50);
            h.launch(shown.get(i),shown.subList(start,Math.min(shown.size(),start+200)),false);
        });
    }
    void shows(){
        h.choose("Телепрограмма",new String[]{"Найти по названию или каналу","Мои темы"},mode->{
            if(mode==0){h.ask("Поиск передач","Название или канал",this::findShows);return;}
            String[] topics={"Спорт","Наука","Кино","Музыка","Новости","Природа","История"};
            String[] keys={"спорт|футбол|хоккей|sport","наук|науч|science","кино|фильм|movie","музык|music","новост|news","природ|nature","истори|history"};
            boolean[] selected=new boolean[topics.length];
            for(int i=0;i<topics.length;i++)selected[i]=h.prefs().getBoolean("topic/"+i,false);
            new ru.tools.FieldDialog(h).setTitle("Мои темы").setMultiChoiceItems(topics,selected,(d,i,on)->selected[i]=on)
                .setPositiveButton("Расписание",(d,n)->{
                    List<String> terms=new ArrayList<>();
                    android.content.SharedPreferences.Editor edit=h.prefs().edit();
                    for(int j=0;j<selected.length;j++){edit.putBoolean("topic/"+j,selected[j]);if(selected[j])terms.add(keys[j]);}
                    edit.apply();findShows(String.join("|",terms));
                }).setNegativeButton("Отмена",null).show();
        });
    }
    void findShows(String value){
            String[] terms=value.split("[|]");
            String query=value.trim().toLowerCase(Locale.ROOT);if(query.isEmpty())return;
            int token=++searchId;
            List<Item> stations=new ArrayList<>(h.channels);Guide guide=h.guide;
            new Thread(()->{
            Comparator<Map.Entry<Item,Guide.Show>> byTime=Comparator.comparingLong(x->x.getValue().start);
            PriorityQueue<Map.Entry<Item,Guide.Show>> best=new PriorityQueue<>(301,byTime.reversed());
            long now=System.currentTimeMillis();
            for(Item station:stations)for(Guide.Show show:guide.find(station))
                if(show.stop>now&&matches(station.title+" "+show.title+" "+show.topics+" "+show.description,terms))
                {
                    if(token!=searchId)return;
                    if(best.size()<300||best.peek().getValue().start>show.start){
                        best.add(new AbstractMap.SimpleEntry<>(station,show));if(best.size()>300)best.poll();
                    }
                }
            List<Map.Entry<Item,Guide.Show>> matches=new ArrayList<>(best);
            matches.sort(Comparator.comparingLong(x->x.getValue().start));
            h.runOnUiThread(()->{
            if(token!=searchId||h.isDestroyed()||h.isFinishing()||h.kids())return;
            if(matches.isEmpty()){h.hint("Нет совпадений. Проверьте XMLTV");return;}
            h.choose("Эфир и расписание • "+matches.size(),matches.stream().limit(300).map(e->Extras.line(h,e.getValue())+"\n"+e.getKey().title).toArray(String[]::new),n->{
                Map.Entry<Item,Guide.Show> row=matches.get(n);Schedule.action(h,row.getKey(),row.getValue());
            });
            });
            }).start();
    }
    static boolean matches(String data,String[] terms){
        String lower=data.toLowerCase(Locale.ROOT);
        for(String term:terms)if(!term.isEmpty()&&lower.contains(term.toLowerCase(Locale.ROOT)))return true;
        return false;
    }
}
