package ru.reliz;
import android.content.*;
import android.net.Uri;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;
public class Main extends Desk{
    static String[] projects(SharedPreferences p){return p.getAll().keySet().stream().filter(s->s.startsWith("https://")).sorted().toArray(String[]::new);}
    private OfflineSet offline;
    @Override protected void onActivityResult(int code,int result,Intent intent){
        super.onActivityResult(code,result,intent);
        if(code==677&&result==RESULT_OK&&intent!=null&&intent.getData()!=null&&offline!=null)offline.export(intent.getData());
    }
    static HttpURLConnection connection(String url)throws Exception{return connection(url,false);}
    static HttpURLConnection connection(String url,boolean all)throws Exception{
        Uri u=Uri.parse(url);
        boolean git="github.com".equals(u.getHost());String path=u.getPath().substring(1);
        String api=git?"https://api.github.com/repos/"+path+"/releases/latest":"https://gitlab.com/api/v4/projects/"+Uri.encode(path)+"/releases/permalink/latest";
        if(all)api=api.substring(0,api.indexOf("/releases/")+9)+"?per_page=30";
        HttpURLConnection c=(HttpURLConnection)new URL(api).openConnection();c.setConnectTimeout(7000);c.setReadTimeout(9000);c.setRequestProperty("User-Agent","Reliz-Android/0.6");
        c.setInstanceFollowRedirects(false);
        return c;
    }
    static JSONObject select(JSONArray list,boolean preview)throws Exception{
        for(int n=0;n<list.length();n++){
            JSONObject item=list.getJSONObject(n);
            if(!item.optBoolean("draft")&&(preview||!item.optBoolean("prerelease"))&&!item.optString("tag_name").isEmpty())return item;
        }
        throw new IOException("Нет доступного релиза для выбранного канала");
    }
    static JSONObject release(String url,boolean preview)throws Exception{
        if(!preview||!url.startsWith("https://github.com/"))return release(url);
        HttpURLConnection c=connection(url,true);
        try{return select(new JSONArray(text(c.getInputStream())),true);}finally{c.disconnect();}
    }
    static JSONObject release(String url)throws Exception{
        HttpURLConnection c=connection(url);
        try{
            JSONObject j=new JSONObject(text(c.getInputStream()));
            return j;
        }finally{c.disconnect();}
    }
    void changes(String url){
        String previous=get(url);
        work(()->{
            HttpURLConnection c=connection(url,true);
            try{
                JSONArray versions=new JSONArray(text(c.getInputStream()));
                List<String[]> notes=new ArrayList<>();
                boolean github=url.startsWith("https://github.");
                for(int n=0;n<versions.length();n++){
                    JSONObject row=versions.getJSONObject(n);String tag=row.getString("tag_name");
                    if(row.optBoolean("draft")||row.optBoolean("prerelease")&&!prefs.getBoolean("preview"+url,false))continue;
                    if(previous.equals(tag))break;
                    notes.add(new String[]{tag,row.optString(github?"body":"description",""),url+(github?"/releases/tag/":"/-/releases/")+Uri.encode(tag)});
                }
                return notes;
            }finally{c.disconnect();}
        },notes->{
            if(notes.isEmpty()){say("После просмотренной версии нет новых выпусков");return;}
            StringBuilder summary=new StringBuilder();
            for(String[] row:notes)summary.append(row[0]).append("\n").append(row[2]).append("\n").append(row[1]).append("\n\n");
            new ru.tools.FieldDialog(this).setTitle("После "+previous+" • до 30 выпусков").setMessage(summary.toString())
                .setPositiveButton("Закрыть",null).setNeutralButton("Открыть выпуск",(d,k)->menu("В браузере",notes.stream().map(row->row[0]).toArray(String[]::new),
                    n->open(new Intent(Intent.ACTION_VIEW,Uri.parse(notes.get(n)[2]))))).show();
        });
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
            String[] item=History.refresh(p,url);
            synchronized(Main.class){
            if(!old.equals(p.getString(url,""))||!seen.equals(p.getString("new"+url,"")))continue;
            if(p.contains(url)&&!item[0].equals(p.getString("new"+url,""))){
                if(!old.equals(item[0])&&History.notify(p,url,item[0])){
                    count++;p.edit().putString("alert"+url,item[0]).putString("pending"+url,item[0]).apply();
                }
                p.edit().putString("new"+url,item[0]).apply();
            }
            }
        }catch(Exception unavailable){failed++;}
        String changes=count==0?"":"Изменились релизы • "+count;
        if(failed==0)return changes;
        return changes+(changes.isEmpty()?"":"\n")+"Недоступные проекты • "+failed;
    }
    void init(){
        offline=new OfflineSet(this);
        key(ru.atlas.one.R.drawable.bt_folder,"Офлайн-набор APK",offline::show);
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
                try{History.save(prefs,url,r,"");}catch(JSONException ignored){}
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
                    ()->work(()->latest(url),v->confirm(v[1]+"\n\nДобавить подписку?",()->{
                        prefs.edit().putString(url,v[0]).putString("new"+url,v[0]).apply();
                        try{History.save(prefs,url,v,"");}catch(JSONException ignored){}
                    })));
            });
        }));
        key(ru.atlas.one.R.drawable.bt_folder,"Мои проекты",this::list);
        key(ru.atlas.one.R.drawable.bt_add,"Импорт списка подписок",()->ask("По одному адресу в строке","",this::importList));
        key(ru.atlas.one.R.drawable.wifi_refresh,"Проверить все",()->{say("Проверяю…");work(()->check(prefs),s->{say(s.isEmpty()?"Изменений не получено":s);list();});});
        key(ru.atlas.one.R.drawable.bt_clock,"Уведомления • вкл / выкл",()->Reminder.schedule(this,true));
        key(ru.atlas.one.R.drawable.bt_clock,"Частота уведомлений",()->menu("При включённых напоминаниях",new String[]{"Ежедневно","Еженедельная сводка"},i->{
            prefs.edit().putBoolean("weekly",i==1).putLong("digestTime",System.currentTimeMillis()).apply();
            say(i==1?"Сводка раз в неделю":"Ежедневно");
        }));
        key(ru.atlas.one.R.drawable.atlas_devices,"Список для другого телефона",()->open(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,String.join("\n",projects(prefs))),"Поделиться")));
    }
    static synchronized boolean markRead(SharedPreferences store,String url,String tag){
        if(!store.contains(url))return false;
        store.edit().putString(url,tag).putString("new"+url,tag).apply();
        return true;
    }
    void importList(String raw){
        Set<String> add=new LinkedHashSet<>();
        StringBuilder report=new StringBuilder();
        for(String line:raw.split("\\r?\\n")){
            String u=line.trim().replaceAll("/+$","");
            if(u.isEmpty())continue;
            boolean valid=Sources.known(u)?Sources.valid(u.substring(u.lastIndexOf('/')+1)):
                u.matches("https://(github|gitlab)[.]com/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")&&!u.matches(".*/[.]{1,2}(/.*)?");
            String state=!valid?"Недопустимый":prefs.contains(u)||!add.add(u)?"Уже в списке":"Новый";
            report.append(state).append(" • ").append(u).append("\n");
        }
        if(add.isEmpty()){show("Новых подписок нет",report.toString());return;}
        confirm(report+"\nДобавить новых подписок • "+add.size()+"? При следующей проверке будут загружены сведения о версиях.",()->{
            SharedPreferences.Editor edit=prefs.edit();
            for(String u:add)if(!prefs.contains(u))edit.putString(u,"").putString("new"+u,"");
            edit.apply();list();
        });
    }
    void list(){
        String[] urls=projects(prefs);
        menu("Подписки",Arrays.stream(urls).map(u->u.substring(8)+"\n"+get(u)+(get(u).equals(get("new"+u))?"":" → "+get("new"+u))+
            "\nПоследняя удачная проверка • "+History.date(prefs.getLong("time"+u,0))+
            (get("error"+u).isEmpty()?"":"\nОшибка • "+get("error"+u))).toArray(String[]::new),i->{
            String url=urls[i],latestTag=get("new"+url);
            boolean silent=prefs.getBoolean("silent"+url,false),skip=!latestTag.isEmpty()&&latestTag.equals(get("skip"+url));
            List<String> options=new ArrayList<>(Arrays.asList("Проверить и прочитать","Открыть страницу в браузере","Отписаться",
                silent?"Включить уведомления проекта":"Отключить уведомления проекта",
                skip?"Отменить пропуск "+latestTag:"Пропустить "+latestTag,"Архив описаний и поиск"));
            if(!Sources.known(url)){options.add("Файлы и проверка APK");options.add("Изменения с просмотренной версии");}
            boolean preview=prefs.getBoolean("preview"+url,false);
            if(url.startsWith("https://github.com/")&&!Sources.known(url))options.add(preview?"Только стабильные версии":"Учитывать предварительные версии");
            int cached=options.size();
            options.add("Последнее описание без сети");
            int rules=options.size();
            if(!Sources.known(url))options.add("Правила выбора APK");
            menu(url,options.toArray(new String[0]),k->{
                if(k==cached){show("Сохранённая версия",History.offline(prefs,url));return;}
                if(k==rules){rules(url,()->list());return;}
                if(k==0)work(()->History.refresh(prefs,url),r->{if(markRead(prefs,url,r[0]))show(r[0],r[1]);});
                if(k==1)open(new Intent(Intent.ACTION_VIEW,Uri.parse(Sources.known(url)?url:url+(url.startsWith("https://gitlab.")?"/-/releases":"/releases"))));
                if(k==2)confirm("Отписаться от "+url+"?",()->{synchronized(Main.class){
                    SharedPreferences.Editor edit=prefs.edit();
                    for(String key:new String[]{"","new","alert","silent","skip","notes","time","error","etag","pending","preview","apk.rule.","apk.pin.","apk.floor."})edit.remove(key+url);
                    edit.apply();
                }});
                if(k==3){prefs.edit().putBoolean("silent"+url,!silent).apply();list();}
                if(k==4){put("skip"+url,skip?"":latestTag);list();}
                if(k==5)ask("Поиск • оставьте пустым для всех записей","",needle->show("До 12 последних выпусков",History.search(prefs,url,needle)));
                if(k==6)work(()->release(url,preview),result->assets(url,result));
                if(k==7)changes(url);
                if(k==8){prefs.edit().putBoolean("preview"+url,!preview).remove("etag"+url).remove("pending"+url).apply();list();}
            });
        });
    }
    static boolean isApk(String name,String url){
        String path=Uri.parse(url).getLastPathSegment();
        return path!=null&&path.toLowerCase(Locale.ROOT).endsWith(".apk")&&name.toLowerCase(Locale.ROOT).endsWith(".apk");
    }
    static final String[] FILTERS={"Показать всё","Скрыть debug и чужие ABI","Сначала universal, скрыть debug и чужие ABI","Скрыть debug, чужие и неизвестные ABI"};
    void rules(String source,Runnable refresh){
        int rule=prefs.getInt("apk.rule."+source,0);
        new ru.tools.FieldDialog(this).setTitle("Правило для "+Uri.parse(source).getPath())
            .setNeutralButton("Привязка APK",(dialog,which)->{
                String pin=prefs.getString("apk.pin."+source,"");
                if(pin.isEmpty()){say("Привязка появится после подтверждения первого APK");return;}
                confirm("Проверенный пакет и сертификат\n"+pin+"\nСбросить привязку для этого источника?",()->{
                    prefs.edit().remove("apk.pin."+source).remove("apk.floor."+source).apply();refresh.run();
                });
            })
            .setAdapter(new ru.tools.ChoiceList(FILTERS).selected(rule),(d,n)->{
                prefs.edit().putInt("apk.rule."+source,n).apply();refresh.run();
            }).show();
    }
    static String excluded(String name,int rank,int rule){
        if(rule==0)return "";
        if(java.util.regex.Pattern.compile("(?i)(^|[-_. ])(debug|test|unsigned|androidtest)([-_. ]|$)").matcher(name).find())return "тестовый или неподписанный APK";
        if(rank==30)return "другая архитектура";
        if(rule==3&&rank>10)return "архитектура неизвестна";
        return "";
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
        int rule=prefs.getInt("apk.rule."+source,0);
        StringBuilder skipped=new StringBuilder();
        order.sort(Comparator.comparingInt(n->{
            int rank=AbiChoice.rank(list.optJSONObject(n).optString("name",""),supported);
            return rule==2&&rank==10?-1:rank;
        }));
        for(int n:order){
            JSONObject item=list.optJSONObject(n);
            String url=item.optString(git?"browser_download_url":"url",""),name=item.optString("name","Файл");
            long size=item.optLong("size",-1);String sha=item.optString("digest","").replaceFirst("^sha256:","");
            if(!sha.matches("(?i)[0-9a-f]{64}"))sha="";
            int rank=AbiChoice.rank(name,supported);
            String reason=isApk(name,url)?excluded(name,rank,rule):"";
            if(!reason.isEmpty()){skipped.append(name).append(" · ").append(reason).append('\n');continue;}
            urls.add(url);names.add(name);sizes.add(size);hashes.add(sha);
            String hint=rank<10?"APK • соответствует архитектуре телефона "+supported[rank]:rank==10?"APK • универсальный для разных архитектур":rank==30?"APK • другая архитектура":"APK";
            titles.add((titles.isEmpty()&&rank<=10&&isApk(name,url)?"★ Рекомендуется • ":"")+(isApk(name,url)?hint:"Данные")+" • "+name+"\n"+(size<0?"Размер неизвестен":size+" Б"));
        }
        int actions=titles.size();
        titles.add("Правила выбора APK · "+FILTERS[rule]);
        if(skipped.length()!=0)titles.add("Почему скрыты файлы · "+(order.size()-actions));
        menu(release.optString("tag_name")+" • "+android.os.Build.SUPPORTED_ABIS[0],titles.toArray(new String[0]),i->{
            if(i==actions){rules(source,()->assets(source,release));return;}
            if(i>actions){show("По имени файла • "+FILTERS[rule],skipped.toString());return;}
            String link=urls.get(i),name=names.get(i),sha=hashes.get(i);
            String detail=source+"\n"+titles.get(i)+"\n"+link+"\nSHA-256 • "+(sha.isEmpty()?"не опубликован":sha);
            if(!isApk(name,link)){
                boolean part=name.toLowerCase(Locale.ROOT).matches(".*[.]apk[.][0-9]{3}");
                String hint=part?"Это часть APK. Скачайте все части одного выпуска и объедините их по инструкции издателя. Перед установкой сверьте SHA-256 готового APK.":"Это вложение нельзя установить как APK.";
                show("Вложение без проверки APK",hint+"\n\n"+detail);
                return;
            }
            String msg="Предварительная оценка по имени. Устройство • "+java.util.Arrays.toString(supported)+" · Android API "+android.os.Build.VERSION.SDK_INT+". После загрузки проверим содержимое APK.\n"+detail;
            if(AbiChoice.rank(name,supported)==30)msg+="\nИмя указывает на другую архитектуру. Проверим содержимое.";
            int checksum=names.contains("SHA256SUMS")?names.indexOf("SHA256SUMS"):names.indexOf("SHA256SUMS.txt");
            if(sha.isEmpty()&&checksum>=0)msg+="\nДо скачивания проверим точное имя в "+names.get(checksum)+".";
            confirm(msg+"\n\nСкачать и передать на проверку в «Пакет»?",()->{
                say("Скачиваю выбранный файл…");
                work(()->{
                    String expected=sha.isEmpty()&&checksum>=0?Assets.manifest(urls.get(checksum),name):sha;
                    Uri downloaded=Assets.download(this,link,expected,sizes.get(i),name);
                    ApkCompatibility.Checked apk=ApkCompatibility.inspect(new File(getCacheDir(),downloaded.getPathSegments().get(0)+".apk"),this);
                    apk.verify(prefs.getString("apk.pin."+source,""),prefs.getLong("apk.floor."+source,0));
                    return new android.util.Pair<>(downloaded,apk);
                },verified->confirm(verified.second.report+(prefs.contains("apk.pin."+source)?"\nПривязка совпадает.":"\nПервая привязка. Сверьте пакет и отпечаток с издателем.")+"\n\nПодтвердить для этого источника и открыть в «Пакете»?",()->{
                    Uri uri=verified.first;
                    try{
                        verified.second.verify(prefs.getString("apk.pin."+source,""),prefs.getLong("apk.floor."+source,0));
                        offline.remember(uri,name,link,release.optString("tag_name"));
                        prefs.edit().putString("apk.pin."+source,verified.second.identity).putLong("apk.floor."+source,verified.second.version).apply();
                    }catch(Exception failure){say(failure.getMessage());return;}
                    try{startActivity(new Intent("ru.paket.CHECK").setClassName("ru.atlas.one","ru.paket.Main").setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
                    catch(Exception e){say("Нужен Пакет 0.10 или новее");}
                }));
            });
        });
    }
}
