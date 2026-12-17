package ru.volna;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import static ru.volna.Playlist.Item;

final class Library {
    static final ThreadPoolExecutor images=new ThreadPoolExecutor(3,3,20,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(32),new ThreadPoolExecutor.DiscardOldestPolicy());
    static {images.allowCoreThreadTimeOut(true);}
    static final int LOGO_BYTES=(int)Math.min(6L<<20,Math.max(1L<<20,Runtime.getRuntime().maxMemory()/32));
    static final android.util.LruCache<String,Bitmap> cache=new android.util.LruCache<String,Bitmap>(LOGO_BYTES){
        @Override protected int sizeOf(String url,Bitmap b){return b.getAllocationByteCount();}
    };
    static final String[] settings={"style","accent","motion","left","eco","auto","fade","autoplay","logos","eq","sound","fx","look","density","shape","decoder"};
    static final class Request { volatile boolean obsolete; }
    static void logo(Home h,String url,TextView v){
        Object prior=v.getTag();
        if(prior instanceof Request)((Request)prior).obsolete=true;
        v.setTag(null);
        if(!url.startsWith("https://"))return;
        Bitmap cached=cache.get(url);
        if(cached!=null){show(v,cached);return;}
        Request request=new Request();v.setTag(request);
        java.lang.ref.WeakReference<TextView> badge=new java.lang.ref.WeakReference<>(v);
        images.execute(()->{
            if(request.obsolete||badge.get()==null)return;
            try{
                URLConnection c=new URL(url).openConnection();c.setConnectTimeout(5000);c.setReadTimeout(5000);
                byte[] bytes;
                try(InputStream in=c.getInputStream()){bytes=bytes(in,512000);}
                if(request.obsolete)return;
                BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);o.inSampleSize=1;
                while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>160)o.inSampleSize*=2;
                o.inJustDecodeBounds=false;Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);
                if(b!=null){
                    cache.put(url,b);
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                        TextView target=badge.get();
                        if(target!=null&&target.getTag()==request&&!request.obsolete
                                &&!((Home)target.getContext()).isDestroyed())show(target,b);
                    });
                }
            }catch(Exception ignored){}
        });
    }
    static void show(TextView v,Bitmap b){
        v.setText("");android.graphics.drawable.BitmapDrawable d=new android.graphics.drawable.BitmapDrawable(v.getResources(),b);
        d.setGravity(android.view.Gravity.CENTER);v.setBackground(d);
    }
    static byte[] bytes(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
        while((n=in.read(buf))!=-1){if(out.size()+n>max)throw new IOException();out.write(buf,0,n);}
        return out.toByteArray();
    }
    static void xtream(Home h){
        LinearLayout form=h.box(false);EditText host=new EditText(h),user=new EditText(h),password=new EditText(h);
        ru.tools.Fields.label(host,"Провайдер");host.setHint("https://provider.example");user.setHint("Логин");password.setHint("Пароль");password.setInputType(129);
        for(EditText e:new EditText[]{host,user,password}){e.setSingleLine();form.addView(e,-1,-2);}
        new ru.tools.FieldDialog(h).setTitle("Xtream Codes • HTTPS").setView(form)
            .setMessage("Адрес доступа с данными входа сохранится в приложении для обновления списка.")
            .setPositiveButton("Загрузить",(d,i)->{
                String base=host.getText().toString().trim();
                if(!base.startsWith("https://")||!Playlist.valid(base)){h.hint("Требуется HTTPS");return;}
                h.load(Uri.parse(base).buildUpon().appendPath("get.php").appendQueryParameter("username",user.getText().toString())
                    .appendQueryParameter("password",password.getText().toString()).appendQueryParameter("type","m3u_plus")
                    .appendQueryParameter("output","ts").build());
            }).setNegativeButton("Отмена",null).show();
    }
    static void menu(Home h,int index){
        switch(index){
            case 5:Style.choose(h);break;
            case 6:
                h.choose("Медиа",new String[]{"Выбрать файлы в плейлист","Сохранить текущий список","Открыть плейлист","Мультиэкран • 2–4 источника"},i->{
                    if(i==0)h.pick(4);
                    if(i==1)saveNamed(h,new ArrayList<>(h.shown));
                    if(i==2)named(h);
                    if(i==3)multi(h,h.shown);
                });break;
            case 7:
                h.choose("Профиль "+(h.profile+1),new String[]{"Сменить профиль","Скрытая медиатека","Сохранить настройки","Восстановить настройки"},i->{
                    if(i==0)h.choose("Профиль",new String[]{"Основной","Второй","Третий","Четвёртый"},n->{
                        h.getSharedPreferences("account",0).edit().putInt("profile",n).apply();h.recreate();
                    });
                    if(i==1)Vault.open(h);
                    if(i==2)try{h.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").putExtra(Intent.EXTRA_TITLE,"Volna.json"),5);}catch(Exception ex){h.hint("Нет выбора файлов");}
                    if(i==3)h.pick(6);
                });break;
            case 8:h.choose("Сортировать по",new String[]{"Названию","Группе","Стране"},i->{
                h.channels.sort(Comparator.comparing((Item x)->i==1?x.group:i==2?x.country:x.title,String.CASE_INSENSITIVE_ORDER).thenComparing(x->x.title));
                h.save("channels",h.channels);h.select(1);
            });break;
            case 9:new ru.tools.FieldDialog(h).setTitle("Статистика профиля").setMessage("Музыка • "+duration(h,"audio")+"\nВидео • "+duration(h,"video")+"\nКаналов • "+h.channels.size()+"\nВ избранном • "+h.stars.size()).setPositiveButton("Готово",null).show();break;
            case 10:Schedule.list(h);break;
            case 11:h.choose("Радио и сеть",new String[]{"Интернет-радио по ссылке","NAS • SMB, FTP или WebDAV по адресу","Облачный файл","Открыть ссылку из QR-кода","Передать файл по Wi-Fi","Синхронизация плейлистов","Пульт для телевизора","Радио мира • карта и поиск"},i->{
                if(i<=1)h.link(false);
                if(i==2)h.pick(1);
                if(i==3)try{h.startActivityForResult(new Intent("com.google.zxing.client.android.SCAN").putExtra("SCAN_MODE","QR_CODE_MODE"),8);}catch(Exception e){h.hint("Нужен сканер с поддержкой ZXing Intent");}
                if(i==4)h.pick(9);
                if(i==5)Network.sync(h);if(i==6)new Remote().phone(h);
                if(i==7)new RadioDesk(h.broadcast).form();
            });break;
        }
    }
    static String duration(Home h,String k){
        long s=h.prefs().getLong(k,0)/1000;
        return String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60);
    }
    static void saveNamed(Home h,List<Item> items){
        if(items.isEmpty()){h.hint("Список пуст");return;}
        h.ask("Название плейлиста","Например, В дорогу",name->{h.save("mix:"+name,items);h.hint("Сохранено • "+name);});
    }
    static String[] mixes(Home h){
        return h.prefs().getAll().keySet().stream().filter(k->k.startsWith("mix:")).map(k->k.substring(4)).sorted().toArray(String[]::new);
    }
    static void named(Home h){
        String[] mixes=mixes(h);
        if(mixes.length==0){h.hint("Сначала сохраните плейлист");return;}
        h.choose("Плейлисты",mixes,n->{
            String key="mix:"+mixes[n];List<Item> items=h.read(key);
            h.choose(mixes[n],new String[]{"Воспроизвести с…","Мультиэкран","Удалить плейлист"},i->{
                if(i==0)h.choose(mixes[n],items.stream().map(x->x.title).toArray(String[]::new),j->h.launch(items.get(j),items,false));
                if(i==1)multi(h,items);
                if(i==2)h.prefs().edit().remove(key).apply();
            });
        });
    }
    static void multi(Home h,List<Item> items){
        List<Item> copy=new ArrayList<>(items);
        if(copy.size()<2){h.hint("Нужно минимум два источника в списке");return;}
        ArrayList<String> urls=new ArrayList<>();
        new ru.tools.FieldDialog(h).setTitle("Выберите 2–4 источника").setMultiChoiceItems(copy.stream().map(x->x.title).toArray(String[]::new),null,
            (d,n,on)->{String url=copy.get(n).url;if(on)urls.add(url);else urls.remove(url);})
            .setPositiveButton("Открыть",(d,i)->{
                if(urls.size()<2||urls.size()>4){h.hint("Нужно от 2 до 4 источников");return;}
                h.startActivity(new Intent(h,Multi.class).putStringArrayListExtra("urls",urls));
            }).show();
    }
    static Item item(Home h,Uri u){
        try{h.getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
        String title="Медиафайл";
        try(Cursor c=h.getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))title=c.getString(0);
        }catch(Exception ignored){}
        return new Item(title,u.toString(),"Файл");
    }
    static void result(Home h,int code,Intent data){
        Uri u=data.getData();
        try{
            if(code==8){
                String link=data.getStringExtra("SCAN_RESULT");
                if(!Playlist.valid(link))throw new IOException();
                new ru.tools.FieldDialog(h).setTitle("Открыть поток?").setMessage(link).setPositiveButton("Открыть",(d,n)->h.play(new Item(Uri.parse(link).getHost(),link,"QR"))).setNegativeButton("Отмена",null).show();return;
            }
            if(code==9){Network.send(h,u);return;}
            if(code==7){Vault.add(h,item(h,u));return;}
            if(code==4){
                List<Item> list=new ArrayList<>();ClipData clip=data.getClipData();
                if(clip==null)list.add(item(h,u));
                else for(int i=0;i<clip.getItemCount();i++)list.add(item(h,clip.getItemAt(i).getUri()));
                saveNamed(h,list);return;
            }
            if(code==5){
                JSONObject obj=new JSONObject();Map<String,?> all=h.prefs().getAll();
                for(String key:settings)if(all.containsKey(key))obj.put(key,all.get(key));
                try(OutputStream out=h.getContentResolver().openOutputStream(u,"wt")){out.write(obj.toString().getBytes("UTF-8"));}
                h.hint("Настройки сохранены");
            }else if(code==6){
                JSONObject obj;
                try(InputStream in=h.getContentResolver().openInputStream(u)){obj=new JSONObject(new String(bytes(in,64000),"UTF-8"));}
                SharedPreferences.Editor e=h.prefs().edit();
                for(String key:settings)if(obj.has(key)){
                    if(key.equals("look")||key.equals("density")||key.equals("shape")||key.equals("decoder")){int index=obj.getInt(key);if(index<0||index>2)throw new IOException();e.putInt(key,index);}
                    else if(key.equals("style")||key.equals("accent")){
                        int n=obj.getInt(key);
                        if(n<0||n>(key.equals("style")?Style.names.length-1:0xffffff))throw new IOException();
                        e.putInt(key,n);
                    }else if(key.equals("eq")||key.equals("sound")||key.equals("fx"))e.putString(key,obj.getString(key));
                    else e.putBoolean(key,obj.getBoolean(key));
                }
                e.apply();h.recreate();
            }
        }catch(Exception e){h.hint("Не удалось обработать файл или ссылку");}
    }
}
