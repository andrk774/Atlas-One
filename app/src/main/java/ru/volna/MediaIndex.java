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
        h.choose("Медиатека устройства",new String[]{"Видео и музыка","Видео","Музыка",h.option("index","Обновлять при возврате"),"Настроить доступ","Фото","Запасной декодер FFmpeg"},i->{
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
                String[] cols=music?new String[]{"_id","_display_name","artist","album"}:new String[]{"_id","_display_name"};
                try(Cursor c=h.getContentResolver().query(base,cols,null,null,null)){
                    if(c!=null)while(c.moveToNext()){
                        if(id!=generation)return;if(next.size()>=50000)break;
                        String name=c.getString(1);if(name==null)continue;
                        next.add(new Item(name,ContentUris.withAppendedId(base,c.getLong(0)).toString(),photo?"Фото":music?"Музыка · "+c.getString(2)+" · "+c.getString(3):"Видео"));
                    }
                }catch(SecurityException ignored){}catch(Exception ex){h.runOnUiThread(()->h.hint("Часть медиатеки недоступна"));}
            }
            next.sort(Comparator.comparing(x->x.title,String.CASE_INSENSITIVE_ORDER));
            h.runOnUiThread(()->{if(h.isDestroyed()||h.kids()||generation!=id)return;items=next;if(show>=0){if(next.size()>=50000)h.hint("Показаны первые 50 000 файлов");display(show);}});
        }).start();
    }
    void display(int filter){
        List<Item> all=new ArrayList<>();
        for(Item x:items)if(filter==5||filter==0||(filter==1)==x.group.equals("Видео"))all.add(x);
        if(all.isEmpty()){h.hint("Нет доступных файлов. Проверьте разрешения");return;}
        LinearLayout box=new LinearLayout(h);box.setOrientation(1);EditText q=new EditText(h);ru.tools.Fields.label(q,"Поиск");q.setHint("Файл, исполнитель или альбом");q.setSingleLine();box.addView(q);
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
            dialog.dismiss();int start=Math.max(0,i-50);
            h.launch(shown.get(i),shown.subList(start,Math.min(shown.size(),start+200)),false);
        });
    }
    void shows(){
        h.ask("Поиск передач","Название или канал",value->{
            String query=value.trim().toLowerCase(Locale.ROOT);if(query.isEmpty())return;
            int token=++searchId;
            List<Item> stations=new ArrayList<>(h.channels);Guide guide=h.guide;
            new Thread(()->{
            Comparator<Map.Entry<Item,Guide.Show>> byTime=Comparator.comparingLong(x->x.getValue().start);
            PriorityQueue<Map.Entry<Item,Guide.Show>> best=new PriorityQueue<>(301,byTime.reversed());
            long now=System.currentTimeMillis();
            for(Item station:stations)for(Guide.Show show:guide.find(station))
                if(show.stop>now&&(station.title+" "+show.title).toLowerCase(Locale.ROOT).contains(query))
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
        });
    }
}
