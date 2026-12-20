package ru.volna;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.function.Consumer;
import org.json.*;
import ru.volna.Playlist.Item;
class Broadcast{
    Home h;ru.tools.Hub hub;
    Broadcast(Home owner){
        h=owner;hub=new ru.tools.Hub(h,"Телегид TV|Буфер эфира|Фоновая запись|Остановить всё|Резервный эфир|Проверка канала|Радио|Фильм|Позиции|Сервер ИИ|Эфир и спорт",
        "TV guide|Timeshift|Background DVR|Stop all|Fallback|Test channel|Radio|Movie|Bookmarks|AI server|Sports and streams",
        ()->guide(0,0),()->channel(x->capture(x,true)),()->channel(x->capture(x,false)),
        ()->h.stopService(new Intent(h,Dvr.class)),()->channel(x->h.ask("Резерв для "+x.title,"URL или - для отмены",s->{
            if(s.equals("-"))h.prefs().edit().remove("alt:"+x.url).apply();
            else if(Playlist.valid(s))h.prefs().edit().putString("alt:"+x.url,s).apply();else h.hint("Проверьте адрес");})),
        ()->channel(this::check),()->new RadioDesk(this).form(),
        ()->h.ask("iTunes • постер и описание","Название фильма",this::movie),this::positions,()->Provider.choose(h),()->Extras.settings(h));
    }
    void channel(Consumer<Item> fn){
        if(h.channels.isEmpty()){h.hint("Добавьте IPTV-плейлист");return;}
        h.choose("Каналы • ● запись",h.channels.stream().map(x->(Dvr.active.containsKey(x.url)?"● ":"")+x.title).toArray(String[]::new),i->fn.accept(h.channels.get(i)));
    }
    void capture(Item x,boolean delay){
        if(!Playlist.valid(x.url))return;
        java.util.function.LongConsumer run=until->{
            if(h.kids())return;
            try{h.startForegroundService(new Intent(h,Dvr.class).putExtra("dir",h.recordings().getPath())
                    .putExtra("url",x.url).putExtra("shift",delay).putExtra("until",until));}
            catch(RuntimeException denied){h.hint("Android не разрешил запись в фоне");}
        };
        Runnable start=()->run.accept(0);
        File f=Dvr.active.get(x.url);
        if(f!=null){
            if(f.isDirectory()){start.run();return;}
            h.choose("Буфер • "+x.title,new String[]{"Смотреть с начала","Остановить и сохранить"},i->{
                if(i==1)start.run();else if(f.length()<18800)h.hint("Подождите заполнения буфера");else h.launch(new Item(x.title,Uri.fromFile(f).toString(),"Буфер"),Collections.emptyList(),false);
            });return;
        }
        if(Dvr.active.size()>=h.prefs().getInt("streams",3)){h.hint("Лимит потоков занят");return;}if(android.os.Build.VERSION.SDK_INT>=33&&h.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)h.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},711);
        if(delay){
            new ru.tools.FieldDialog(h).setTitle(x.title).setMessage("Прямой HTTP(S) MPEG-TS • до 2 ГиБ. Выберите канал повторно для просмотра с паузой и перемоткой. Буфер останется в записях.")
                .setPositiveButton("Старт",(d,n)->start.run()).setNegativeButton("Отмена",null).show();
            return;
        }
        long now=System.currentTimeMillis();
        List<String> labels=new ArrayList<>(Arrays.asList("15 минут","30 минут","1 час","2 часа","До остановки • до 6 ч работы службы"));
        Guide.Show current=h.guide.find(x).stream().filter(s->s.start<=now&&s.stop>now&&s.stop<=now+21600000).findFirst().orElse(null);
        if(current!=null)labels.add("До конца передачи • "+Extras.line(h,current));
        h.choose("Записать • "+x.title,labels.toArray(new String[0]),i->{
            if(Dvr.active.containsKey(x.url)){h.hint("Канал уже записывается");return;}
            if(i==5){if(current.stop>System.currentTimeMillis())run.accept(current.stop);else h.hint("Передача закончилась");}
            else if(i==4)start.run();
            else run.accept(System.currentTimeMillis()+new int[]{15,30,60,120}[i]*60000L);
        });
    }
    void guide(int page,int shift){
        Dialog d=new Dialog(h,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        LinearLayout col=h.box(false);col.setPadding(16,16,16,16);col.setBackgroundColor(h.BG);
        LinearLayout nav=h.box(true);col.addView(nav);
        long t=System.currentTimeMillis()/1800000*1800000+shift*3600000L;
        String[] buttons={"×","−1 ч",android.text.format.DateFormat.format("dd.MM HH:mm",t).toString(),"+1 ч","↑","↓"};
        for(int i=0;i<buttons.length;i++){
            int k=i;h.flex(nav,h.button(buttons[i],i==2,v->{d.dismiss();if(k!=0)guide(k==4?Math.max(0,page-1):k==5&&(page+1)*32<h.channels.size()?page+1:page,k==1?shift-1:k==3?shift+1:k==2?0:shift);}));
        }
        ScrollView sc=new ScrollView(h);HorizontalScrollView horizontal=new HorizontalScrollView(h);LinearLayout rows=h.box(false);
        horizontal.addView(rows);sc.addView(horizontal);col.addView(sc);
        if(h.channels.isEmpty())rows.addView(h.label("Добавьте IPTV и XMLTV",18,h.WHITE));
        for(int i=page*32;i<Math.min(page*32+32,h.channels.size());i++){
            Item x=h.channels.get(i);LinearLayout row=h.box(true);rows.addView(row);
            row.addView(h.button(x.title,true,v->{d.dismiss();h.launch(x,h.channels,true);}),h.dp(154),h.dp(64));
            long cursor=t;
            for(Guide.Show show:h.guide.find(x)){
                long begin=Math.max(cursor,show.start),end=Math.min(t+10800000,show.stop);
                if(end<=begin)continue;
                if(begin>cursor)h.gap(row,(int)((begin-cursor)/12000));
                TextView view=h.button(Extras.line(h,show),false,v->Schedule.action(h,x,show));view.setMaxLines(2);
                row.addView(view,h.dp(Math.max(1,(int)((end-begin)/12000))),h.dp(64));cursor=end;
            }
            if(cursor==t)row.addView(h.label("   Нет программы",14,h.DIM));h.gap(rows,4);
        }
        d.setContentView(col);d.show();
    }
    void check(Item x){
        if(!x.url.matches("https?://.+")){h.hint("Проверка доступна для HTTP(S)");return;}
        new Thread(()->{
            String status="Нет ответа";
            try{
                HttpURLConnection c=(HttpURLConnection)new URL(x.url).openConnection();c.setConnectTimeout(7000);c.setReadTimeout(7000);
                try(InputStream in=c.getInputStream()){if(in.read()>=0)status="Есть данные";}finally{c.disconnect();}
            }catch(Exception ignored){}
            String result=status;h.runOnUiThread(()->{h.prefs().edit().putString("health:"+x.url,result).apply();h.hint(result);h.refresh();});
        }).start();
    }
    byte[] get(String url)throws Exception{return catalogBytes(url);}
    static byte[] catalogBytes(String url)throws Exception{
        if(!url.startsWith("https://"))throw new IOException();
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setRequestProperty("User-Agent","VolnaAndroid/0.15");c.setConnectTimeout(8000);c.setReadTimeout(12000);
        try(InputStream in=c.getInputStream()){return Library.bytes(in,2000000);}finally{c.disconnect();}
    }
    // A reply may arrive after the activity has been closed or recreated.
    void catalogResult(Runnable reply){
        h.runOnUiThread(()->{if(!h.isDestroyed()&&!h.isFinishing()&&!h.kids())reply.run();});
    }
    void radio(String q){
        new Thread(()->{
            try{
                JSONArray r=new JSONArray(new String(get("https://de1.api.radio-browser.info/json/stations/search?hidebroken=true&limit=50&name="+Uri.encode(q)),"UTF-8"));
                List<Item> list=new ArrayList<>();
                for(int i=0;i<r.length();i++){JSONObject obj=r.getJSONObject(i);String link=obj.optString("url_resolved");if(Playlist.valid(link))list.add(new Item(obj.optString("name"),link,"Прямой эфир"));}
                if(list.isEmpty()){
                    catalogResult(()->h.hint(r.length()==0?"По запросу нет станций":"Нет подходящих адресов потоков"));
                    return;
                }
                catalogResult(()->h.choose("Радио",list.stream().map(x->x.title).toArray(String[]::new),i->h.launch(list.get(i),list,true)));
            }catch(JSONException invalid){catalogResult(()->h.hint("Некорректный ответ радиокаталога"));}
            catch(Exception e){catalogResult(()->h.hint("Радиокаталог недоступен. Проверьте сеть и повторите поиск"));}
        }).start();
    }
    void movie(String q){
        String query=q==null?"":q.trim();
        if(query.isEmpty()){h.hint("Введите название фильма");return;}
        new Thread(()->{
            try{
                JSONArray matches=new JSONObject(new String(get("https://itunes.apple.com/search?media=movie&limit=1&term="+Uri.encode(query)),"UTF-8")).getJSONArray("results");
                if(matches.length()==0){catalogResult(()->h.hint("Фильмов не найдено. Попробуйте другое название"));return;}
                JSONObject film=matches.getJSONObject(0);
                String art=film.optString("artworkUrl100","");
                Bitmap poster=null;
                if(art.startsWith("https://")){
                    try{
                        byte[] data=get(art.replace("100x100","400x400"));
                        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
                        BitmapFactory.decodeByteArray(data,0,data.length,bounds);
                        if(bounds.outWidth>0&&bounds.outWidth<=1600&&bounds.outHeight>0&&bounds.outHeight<=2400)
                            poster=BitmapFactory.decodeByteArray(data,0,data.length);
                    }catch(IOException unavailable){/* The text can still be displayed. */}
                }
                Bitmap cover=poster;
                catalogResult(()->{
                    AlertDialog.Builder dialog=new ru.tools.FieldDialog(h).setTitle(film.optString("trackName",query))
                        .setMessage(film.optString("longDescription",film.optString("shortDescription","Нет описания")))
                        .setPositiveButton("Закрыть",null);
                    if(cover!=null){
                        ImageView image=new ImageView(h);image.setImageBitmap(cover);image.setAdjustViewBounds(true);
                        dialog.setView(image);
                    }
                    dialog.show();
                });
            }catch(JSONException invalid){catalogResult(()->h.hint("Каталог вернул некорректный ответ"));}
            catch(Exception unavailable){catalogResult(()->h.hint("Каталог фильмов недоступен. Проверьте подключение"));}
        }).start();
    }
    void positions(){
        h.choose("Позиции • JSON через облачную папку",new String[]{"Экспортировать","Импортировать и заменить совпадения"},i->{
            Intent intent=new Intent(i==0?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).setType("application/json");
            if(i==0)intent.putExtra(Intent.EXTRA_TITLE,"volna-positions.json");h.startActivityForResult(intent,727+i);
        });
    }
    static String hash(String id)throws Exception{return android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(id.getBytes("UTF-8")),2);}
    boolean result(int code,int result,Intent data){
        if(hub.result(code,result,data))return true;
        if(code!=727&&code!=728)return false;
        if(result==Activity.RESULT_OK&&data!=null&&!h.kids())new Thread(()->{
            try{
                if(code==727){
                    JSONObject json=new JSONObject();
                    for(Map.Entry<String,?> e:h.prefs().getAll().entrySet())if(e.getKey().startsWith("position:")&&e.getValue() instanceof Long)json.put(hash(e.getKey()),e.getValue());
                    try(OutputStream out=h.getContentResolver().openOutputStream(data.getData(),"wt")){out.write(json.toString().getBytes("UTF-8"));}
                }else try(InputStream in=h.getContentResolver().openInputStream(data.getData())){
                    JSONObject json=new JSONObject(new String(Library.bytes(in,1000000),"UTF-8"));SharedPreferences.Editor ed=h.prefs().edit();
                    Iterator<String> keys=json.keys();while(keys.hasNext()){String k=keys.next();if(k.length()==44)ed.putLong("import:"+k,Math.max(0,json.getLong(k)));}ed.apply();
                }
                h.runOnUiThread(()->h.hint("Позиции сохранены"));
            }catch(Exception e){h.runOnUiThread(()->h.hint("Ошибка файла позиций"));}
        }).start();
        return true;
    }
}
