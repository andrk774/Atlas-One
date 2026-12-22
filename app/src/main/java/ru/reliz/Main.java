package ru.reliz;
import android.content.*;
import android.net.Uri;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;
public class Main extends Desk{
    static String[] projects(SharedPreferences p){return p.getAll().keySet().stream().filter(s->s.startsWith("https://")).sorted().toArray(String[]::new);}
    static JSONObject release(String url)throws Exception{
        Uri u=Uri.parse(url);
        boolean git="github.com".equals(u.getHost());String path=u.getPath().substring(1);
        String api=git?"https://api.github.com/repos/"+path+"/releases/latest":"https://gitlab.com/api/v4/projects/"+Uri.encode(path)+"/releases/permalink/latest";
        HttpURLConnection c=(HttpURLConnection)new URL(api).openConnection();c.setConnectTimeout(7000);c.setReadTimeout(9000);c.setRequestProperty("User-Agent","Reliz-Android/0.6");
        try{
            JSONObject j=new JSONObject(text(c.getInputStream()));
            return j;
        }finally{c.disconnect();}
    }
    static String[] latest(String url)throws Exception{
        if(Sources.known(url))return Sources.versions(url);
        JSONObject j=release(url);return new String[]{j.getString("tag_name"),j.optString(url.startsWith("https://github.")?"body":"description","")};
    }
    static String check(SharedPreferences p){
        int count=0,failed=0;
        for(String url:projects(p))try{
            if(Thread.currentThread().isInterrupted())break;
            String old=p.getString(url,""),seen=p.getString("new"+url,"");
            String[] item=latest(url);
            synchronized(Main.class){
            if(!old.equals(p.getString(url,""))||!seen.equals(p.getString("new"+url,"")))continue;
            if(p.contains(url)&&!item[0].equals(p.getString("new"+url,""))){
                if(!old.equals(item[0]))count++;
                p.edit().putString("new"+url,item[0]).apply();
            }
            }
        }catch(Exception unavailable){failed++;}
        String changes=count==0?"":"Изменились релизы • "+count;
        if(failed==0)return changes;
        return changes+(changes.isEmpty()?"":"\n")+"Недоступные проекты • "+failed;
    }
    void init(){
        key(ru.atlas.one.R.drawable.drop_download,"Центр загрузок",()->startActivity(new android.content.Intent(this,ru.torrent.DownloadPage.class)));
        info.setText("GitHub, GitLab, F-Droid и IzzyOnDroid. Откройте проект, чтобы прочитать изменения и отметить версию просмотренной.");
        key(ru.atlas.one.R.drawable.bt_add,"Добавить проект",()->ask("Адрес проекта","https://github.com/",s->{
            s=s.replaceAll("/+$","");
            if(!s.matches("https://(github|gitlab)\\.com/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")||s.contains("/../")||s.contains("/./")||s.endsWith("/.")||s.endsWith("/..")){say("Нужен адрес владельца и проекта");return;}
            String url=s;
            if(prefs.contains(url)){say("Проект уже в списке");return;}
            work(()->latest(url),r->{
                if(prefs.contains(url))return;
                prefs.edit().putString(url,r[0]).putString("new"+url,r[0]).apply();
                show(r[0],r[1]);
            });
        }));
        key(ru.atlas.one.R.drawable.bt_rss,"Подписка • F-Droid / IzzyOnDroid",()->ask("Имя пакета","",id->{
            if(!Sources.valid(id)){say("Укажите пакет, например org.example.app");return;}
            menu("Источник версий",new String[]{"F-Droid","IzzyOnDroid"},k->{
                String url=(k==0?Sources.FD:Sources.IZ)+id;
                if(prefs.contains(url)){say("Уже в подписках");return;}
                confirm((k==0?"Загрузить сведения о версиях "+id+" из F-Droid?":"Проверить "+id+" в IzzyOnDroid? Загрузка индекса около 15 МБ. Повторная загрузка нужна при изменении индекса после перезапуска.")+
                    "\n\nТолько информация о версиях. При включённых уведомлениях каталог проверяется и в фоне.",
                    ()->work(()->latest(url),v->confirm(v[1]+"\n\nДобавить подписку?",()->prefs.edit().putString(url,v[0]).putString("new"+url,v[0]).apply())));
            });
        }));
        key(ru.atlas.one.R.drawable.bt_folder,"Мои проекты",this::list);
        key(ru.atlas.one.R.drawable.wifi_refresh,"Проверить все",()->{say("Проверяю…");work(()->check(prefs),s->{say(s.isEmpty()?"Изменений не получено":s);list();});});
        key(ru.atlas.one.R.drawable.bt_clock,"Уведомления • вкл / выкл",()->Reminder.schedule(this,true));
        key(ru.atlas.one.R.drawable.atlas_devices,"Список для другого телефона",()->open(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,String.join("\n",projects(prefs))),"Поделиться")));
    }
    static synchronized boolean markRead(SharedPreferences store,String url,String tag){
        if(!store.contains(url))return false;
        store.edit().putString(url,tag).putString("new"+url,tag).apply();
        return true;
    }
    void list(){
        String[] urls=projects(prefs);
        menu("Подписки",Arrays.stream(urls).map(u->u.substring(8)+"\n"+get(u)+(get(u).equals(get("new"+u))?"":" → "+get("new"+u))).toArray(String[]::new),i->{
            String url=urls[i];menu(url,Sources.known(url)?new String[]{"Версия","Страница в каталоге","Отписаться"}:new String[]{"Изменения","Страница релизов","Отписаться","Файлы и проверка APK"},k->{
                if(k==0)work(()->latest(url),r->{if(markRead(prefs,url,r[0]))show(r[0],r[1]);});
                if(k==1)open(new Intent(Intent.ACTION_VIEW,Uri.parse(Sources.known(url)?url:url+(url.startsWith("https://gitlab.")?"/-/releases":"/releases"))));
                if(k==3)work(()->release(url),result->assets(url,result));
                if(k==2)confirm("Отписаться от "+url+"?",()->{synchronized(Main.class){prefs.edit().remove(url).remove("new"+url).apply();}});
            });
        });
    }
    static boolean isApk(String name,String url){
        String path=Uri.parse(url).getLastPathSegment();
        return path!=null&&path.toLowerCase(Locale.ROOT).endsWith(".apk")&&name.toLowerCase(Locale.ROOT).endsWith(".apk");
    }
    void assets(String source,JSONObject release){
        boolean git=source.startsWith("https://github.");
        JSONObject gitlab=release.optJSONObject("assets");
        JSONArray list=git?release.optJSONArray("assets"):gitlab==null?null:gitlab.optJSONArray("links");
        if(list==null||list.length()==0){say("Нет вложений в этом выпуске");return;}
        List<String> titles=new ArrayList<>(),urls=new ArrayList<>(),hashes=new ArrayList<>(),names=new ArrayList<>();
        ArrayList<Long> sizes=new ArrayList<>();
        String[] supported=android.os.Build.SUPPORTED_ABIS;
        List<Integer> order=new ArrayList<>();
        for(int n=0;n<list.length();n++)if(list.optJSONObject(n)!=null)order.add(n);
        order.sort(Comparator.comparingInt(n->AbiChoice.rank(list.optJSONObject(n).optString("name",""),supported)));
        for(int n:order){
            JSONObject item=list.optJSONObject(n);
            String url=item.optString(git?"browser_download_url":"url",""),name=item.optString("name","Файл");
            long size=item.optLong("size",-1);String sha=item.optString("digest","").replaceFirst("^sha256:","");
            if(!sha.matches("(?i)[0-9a-f]{64}"))sha="";
            urls.add(url);names.add(name);sizes.add(size);hashes.add(sha);
            int rank=AbiChoice.rank(name,supported);
            String hint=rank<10?"APK • "+supported[rank]:rank==10?"APK • универсальный":rank==30?"APK • другая архитектура":"APK";
            titles.add((titles.isEmpty()&&rank<=10&&isApk(name,url)?"★ Рекомендуется • ":"")+(isApk(name,url)?hint:"Данные")+" • "+name+"\n"+(size<0?"Размер неизвестен":size+" Б"));
        }
        menu(release.optString("tag_name")+" • "+android.os.Build.SUPPORTED_ABIS[0],titles.toArray(new String[0]),i->{
            String link=urls.get(i),name=names.get(i),sha=hashes.get(i);
            String msg="Предварительная оценка по имени. Устройство • "+java.util.Arrays.toString(supported)+" · Android API "+android.os.Build.VERSION.SDK_INT+". После загрузки проверим содержимое APK.\n"+source+"\n"+titles.get(i)+"\n"+link+"\nSHA-256 • "+(sha.isEmpty()?"не опубликован":sha);
            if(AbiChoice.rank(name,supported)==30)msg+="\nИмя указывает на другую архитектуру. Проверим содержимое.";
            if(!isApk(name,link)){show("Вложение без проверки APK",msg);return;}
            confirm(msg+"\n\nСкачать и передать на проверку в «Пакет»?",()->{
                say("Скачиваю выбранный файл…");
                work(()->{
                    Uri downloaded=Assets.download(this,link,sha,sizes.get(i),name);
                    String reason=ApkCompatibility.validate(new java.io.File(getCacheDir(),downloaded.getPathSegments().get(0)+".apk"),this);
                    return new android.util.Pair<>(downloaded,reason);
                },verified->confirm(verified.second+"\n\nОткрыть в «Пакете»?",()->{
                    Uri uri=verified.first;
                    try{startActivity(new Intent("ru.paket.CHECK").setClassName("ru.atlas.one","ru.paket.Main").setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
                    catch(Exception e){say("Нужен Пакет 0.10 или новее");}
                }));
            });
        });
    }
}
