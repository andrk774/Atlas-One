package ru.paket;
import android.app.*;
import ru.atlas.one.R;
import android.app.usage.*;
import android.content.*;
import android.content.pm.*;
import android.content.res.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.*;
import java.io.*;
import java.text.DateFormat;
import java.util.*;
import java.util.zip.*;
import org.json.*;
import org.xmlpull.v1.XmlPullParser;

final class Workbench {
    Installer current;final Main h; final SharedPreferences hist; final ru.tools.Hub hub;
    List<String> batch=new ArrayList<>();
    Workbench(Main a){
        h=a;hist=h.getSharedPreferences("versions",0);
        hub=new ru.tools.Hub(h,"Установка APKS|Два APK|Копии|История|Разрешения|Память|Редкие|Экспорт|Проверка APK|Отдельные APK|Журнал установки|Сравнить обновления|Релизы|Рост размера APK|Симулятор APKS","Install APKS|Compare APKs|Backups|History|Permissions|Storage|Rare apps|Export|Inspect APK|Separate APKs|Install log|Compare updates|Releases|APK size trends|Simulate APKS",
            ()->pick(31),()->pick(32),this::select,()->h.report("История",hist.getString("@log","Изменений пока нет")),()->audit(0),()->audit(1),()->audit(2),()->save(34,"apps.json"),()->pick(11),()->pick(37),this::journal,()->pick(39),()->{
                try{h.startActivity(new Intent().setClassName("ru.atlas.one","ru.reliz.Main"));}catch(Exception e){h.toast("Установите «Релизы» для подписки на GitHub и GitLab");}
            },()->pick(40),()->pick(41));
    }
    void pick(int n){
        if(n==32)h.toast("Выберите два APK одновременно");
        if(n==40)h.toast("Выберите от двух до десяти версий одного приложения");
        if(n==41)h.toast("Выберите комплект .apks с toc.pb. Установка не запускается.");
        try{h.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,n==32||n==37||n==39||n==40),n);}catch(Exception e){h.toast("Нет системного диалога");}
    }
    void save(int n,String filename){
        try{h.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(n==38?"text/plain":n==34?"application/json":"application/zip").putExtra(Intent.EXTRA_TITLE,filename),n);}catch(Exception e){h.toast("Нет приложения для сохранения");}
    }
    static Set<String> perms(PackageInfo p){return p.requestedPermissions==null?new TreeSet<>():new TreeSet<>(Arrays.asList(p.requestedPermissions));}
    static String delta(Set<String> before,Set<String> after){
        Set<String> add=new TreeSet<>(after),lost=new TreeSet<>(before);add.removeAll(before);lost.removeAll(after);
        return "Добавлены "+add+"\nУбраны "+lost;
    }
    static final Object SCAN_LOCK=new Object();
    final class HistoryBatch{
        SharedPreferences.Editor changes;
        String log;
        void add(PackageInfo item)throws Exception{
            String id=item.packageName;
            String old=hist.getString(id,null);
            Set<String> current=perms(item);
            String data=new JSONObject().put("version",Main.version(item))
                .put("permissions",new JSONArray(current)).toString();
            if(data.equals(old))return;
            if(old!=null){
                JSONObject prev=new JSONObject(old);
                JSONArray a=prev.getJSONArray("permissions");
                Set<String> prior=new TreeSet<>();
                for(int i=0;i<a.length();i++)prior.add(a.getString(i));
                String entry=DateFormat.getDateTimeInstance().format(new Date(item.lastUpdateTime))+"  "+id+"\n"
                    +prev.getLong("version")+" → "+Main.version(item)+"\n"+delta(prior,current)+"\n\n";
                String next=entry+(log==null?hist.getString("@log",""):log);
                log=next.substring(0,Math.min(100000,next.length()));
            }
            if(changes==null)changes=hist.edit();
            changes.putString(id,data);
        }
        void save(){
            if(changes==null)return;
            if(log!=null)changes.putString("@log",log);
            changes.apply();
        }
    }
    void history(PackageInfo item)throws Exception{
        synchronized(SCAN_LOCK){
            HistoryBatch batch=new HistoryBatch();
            batch.add(item);batch.save();
        }
    }
    void select(){
        List<Main.App> items=new ArrayList<>(h.shown);boolean[] on=new boolean[items.size()];
        new ru.tools.FieldDialog(h).setTitle("Копии APK без данных").setMultiChoiceItems(items.stream().map(x->x.title).toArray(String[]::new),on,(d,i,b)->on[i]=b)
          .setPositiveButton("В ZIP",(d,n)->{batch.clear();for(int i=0;i<on.length;i++)if(on[i])batch.add(items.get(i).id);if(!batch.isEmpty())save(33,"packages.zip");}).setNegativeButton("Отмена",null).show();
    }
    void audit(int type){
        if(type!=0&&!ru.tools.Platform.usage(h)){
            new ru.tools.FieldDialog(h).setTitle("Статистика Android").setMessage("Для просмотра места и времени использования разрешите доступ к статистике и повторите действие.").setNegativeButton("Отмена",null).setPositiveButton("Открыть",(d,i)->h.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))).show();return;
        }
        List<Main.App> apps=new ArrayList<>(h.all);
        h.job(()->{
            StringBuilder s=new StringBuilder();long now=System.currentTimeMillis(),month=30L*86400000;
            Map<String,UsageStats> stats=type!=2?null:h.getSystemService(UsageStatsManager.class).queryAndAggregateUsageStats(now-month,now);
            for(Main.App a:apps)try{
                if(type==0){
                    PackageInfo pkg=h.pm.getPackageInfo(a.id,PackageManager.GET_PERMISSIONS);
                    for(String perm:perms(pkg))try{
                        PermissionInfo info=h.pm.getPermissionInfo(perm,0);
                        if(ru.tools.Platform.dangerous(info)||perm.matches(".*(SYSTEM_ALERT_WINDOW|REQUEST_INSTALL_PACKAGES|MANAGE_EXTERNAL_STORAGE|PACKAGE_USAGE_STATS)"))
                            s.append(a.title+"  ·  "+perm+"\n");
                    }catch(Exception ignored){}
                }else if(type==1){
                    StorageStats st=h.getSystemService(StorageStatsManager.class).queryStatsForPackage(h.pm.getApplicationInfo(a.id,0).storageUuid,a.id,android.os.Process.myUserHandle());
                    s.append(a.title+"\nПрограмма "+Main.mb(st.getAppBytes())+"  ·  данные "+Main.mb(st.getDataBytes())+"  ·  из них кэш "+Main.mb(st.getCacheBytes())+"\n\n");
                }else if(stats!=null&&!a.system){
                    UsageStats u=stats.get(a.id);if(u==null||u.getTotalTimeInForeground()<300000)s.append(a.title+"  ·  "+(u==null?"нет данных":u.getTotalTimeInForeground()/1000+" с")+"\n");
                }
            }catch(Exception ignored){}
            return s.length()==0?"Нет доступных данных":s.toString();
        },s->h.report(new String[]{"Запрошенные разрешения","Хранилище Android","Менее 5 мин за 30 дней"}[type],s));
    }
    static String manifest(Resources r)throws Exception{
        StringBuilder text=new StringBuilder();
        try(XmlResourceParser xml=r.getAssets().openXmlResourceParser("AndroidManifest.xml")){
            int depth=0;
            for(int t=xml.getEventType();t!=XmlPullParser.END_DOCUMENT&&text.length()<250000;t=xml.next()){
                if(t==XmlPullParser.START_TAG){
                    text.append("<").append(xml.getName());depth++;
                    for(int k=0;k<xml.getAttributeCount();k++)text.append(" ").append(xml.getAttributeName(k)).append("=\"").append(xml.getAttributeValue(k)).append("\"");
                    text.append(">\n");
                }else if(t==XmlPullParser.END_TAG){depth--;text.append("</").append(xml.getName()).append(">\n");}
            }
        }
        return text.toString();
    }
    static String breakdown(List<File> apks)throws Exception{
        Map<String,Long> sizes=new TreeMap<>();Set<String> abi=new TreeSet<>(),libs=new TreeSet<>();int count=0;
        for(File f:apks)try(ZipFile zip=new ZipFile(f)){
            Enumeration<? extends ZipEntry> it=zip.entries();
            while(it.hasMoreElements()){
                if(++count>200000)throw new IOException("Слишком много записей");
                ZipEntry e=it.nextElement();String n=e.getName();String[] parts=n.split("/",3);
                if(n.startsWith("lib/")&&parts.length==3){abi.add(parts[1]);if(libs.size()<500)libs.add(parts[2]);}
                String key=n.startsWith("lib/")?"Библиотеки":n.endsWith(".dex")?"DEX":n.startsWith("assets/")?"Assets":n.startsWith("res/")||n.equals("resources.arsc")?"Ресурсы":"Остальное";
                sizes.merge(key,Math.max(0,e.getCompressedSize()),Long::sum);
            }
        }
        StringBuilder text=new StringBuilder();
        for(String k:sizes.keySet())text.append(k+"   "+Main.mb(sizes.get(k))+"\n");
        return text+"\nABI пакета "+abi+"\nУстройство "+Arrays.toString(Build.SUPPORTED_ABIS)+"\n"+(abi.isEmpty()?"Нативных библиотек нет":Collections.disjoint(abi,Arrays.asList(Build.SUPPORTED_ABIS))?"Нет совпадения ABI":"Есть совпадение ABI")+"\n\n"+android.text.TextUtils.join("\n",libs);
    }
    void resources(android.view.View anchor,Main.App app){
        h.menus.show(anchor,"Состав APK",new String[]{"AndroidManifest.xml","Размеры, библиотеки и ABI","Значок и ресурсы"},
            new int[]{R.drawable.drop_code,R.drawable.drop_chip,R.drawable.bt_folder},-1,n->{
            h.job(()->{
                ApplicationInfo info=h.pm.getApplicationInfo(app.id,0);
                if(n==0)return manifest(h.pm.getResourcesForApplication(info));
                if(n==1)return breakdown(Main.files(info));
                StringBuilder s=new StringBuilder();
                for(File f:Main.files(info))try(ZipFile z=new ZipFile(f)){
                    Enumeration<? extends ZipEntry> all=z.entries();
                    while(all.hasMoreElements()&&s.length()<120000){String name=all.nextElement().getName();if(name.startsWith("res/")||name.startsWith("assets/"))s.append(name+"\n");}
                }
                return s.toString();
            },s->{if(n!=2)h.report(app.title,s);else try{new ru.tools.FieldDialog(h).setIcon(h.pm.getApplicationIcon(app.id)).setTitle(app.title).setMessage(s).setPositiveButton("OK",null).show();}catch(Exception e){h.toast("Нет данных");}});
        });
    }
    static int componentFlags(){
        return PackageManager.GET_ACTIVITIES|PackageManager.GET_SERVICES|PackageManager.GET_RECEIVERS|PackageManager.GET_PROVIDERS|PackageManager.MATCH_DISABLED_COMPONENTS;
    }
    static void components(Set<String> out,String kind,ComponentInfo[] list){
        if(list!=null)for(ComponentInfo c:list)out.add(kind+" • "+c.name+(c.exported?" • внеш.":""));
    }
    static Set<String> facts(PackageInfo p,File file)throws IOException{
        Set<String> out=new TreeSet<>();
        for(String value:perms(p))out.add("Разрешение • "+value);
        components(out,"Служба",p.services);components(out,"Приёмник",p.receivers);
        components(out,"Экран",p.activities);components(out,"Поставщик",p.providers);
        try(ZipFile zip=new ZipFile(file)){
            Enumeration<? extends ZipEntry> files=zip.entries();
            while(files.hasMoreElements()){
                ZipEntry entry=files.nextElement();
                if(entry.getName().matches("lib/[^/]+/[^/]+\\.so"))out.add("Библиотека • "+entry.getName()+" • CRC "+Long.toHexString(entry.getCrc()));
            }
        }
        return out;
    }
    private String growth(ClipData list)throws Exception{
        if(list==null||list.getItemCount()<2||list.getItemCount()>10)throw new IOException("Нужно от двух до десяти APK");
        SortedMap<Long,long[][]> versions=new TreeMap<>();String pkg=null;
        for(int i=0;i<list.getItemCount();i++){
            Uri uri=list.getItemAt(i).getUri();
            if(uri==null||!"content".equals(uri.getScheme()))throw new IOException("Выберите локальные APK");
            File file=File.createTempFile("trend-",".apk",h.getCacheDir());
            try{
                try(InputStream in=h.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(file)){
                    if(in==null)throw new IOException("Нет доступа");
                    Main.copy(in,out,Math.min(1L<<30,file.getUsableSpace()-(32L<<20)));
                }
                PackageInfo info=h.pm.getPackageArchiveInfo(file.getPath(),0);
                if(info==null)throw new IOException("Нужен APK с манифестом");
                if(pkg!=null&&!pkg.equals(info.packageName))throw new IOException("Выберите один и тот же пакет");
                pkg=info.packageName;
                if(versions.put(Main.version(info),ApkReview.components(file))!=null)throw new IOException("Повтор кода версии");
            }finally{file.delete();}
        }
        return pkg+"\n"+ApkReview.growth(versions);
    }
    private String simulate(Uri uri,Toc profile)throws Exception{
        if(uri==null||!"content".equals(uri.getScheme()))throw new IOException("Нет доступа к комплекту");
        File temp=File.createTempFile("sim-",".apks",h.getCacheDir());
        try{
            try(InputStream in=h.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(temp)){
                if(in==null)throw new IOException("Нет доступа");
                Main.copy(in,out,Math.min(2L<<30,temp.getUsableSpace()-(32L<<20)));
            }
            try(ZipFile zip=new ZipFile(temp)){
                ZipEntry entry=zip.getEntry("toc.pb");
                if(entry==null)throw new IOException("В комплекте нет toc.pb");
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                try(InputStream in=zip.getInputStream(entry)){Main.copy(in,bytes,4000000);}
                Map<String,String> reasons=new TreeMap<>();
                Set<String> chosen=profile.choose(bytes.toByteArray(),reasons);
                StringBuilder report=new StringBuilder("Без установки • API "+profile.sdk+" • "+profile.abis.get(0)+" • "+profile.dpi+" dpi • "+profile.langs.get(0));
                for(String name:chosen){
                    if(zip.getEntry(name)==null)throw new IOException("Отсутствует часть • "+name);
                    report.append("\n\n").append(name).append("\n").append(reasons.get(name));
                }
                return report.toString();
            }
        }finally{temp.delete();}
    }
    private void simulator(Uri uri){
        LinearLayout body=ru.tools.Fields.body(h);
        String[] labels={"ABI","Плотность экрана, dpi","Язык, например ru"};
        String[] initial={Build.SUPPORTED_ABIS[0],Integer.toString(h.getResources().getDisplayMetrics().densityDpi),Locale.getDefault().getLanguage()};
        EditText[] fields=new EditText[3];
        for(int i=0;i<3;i++){
            EditText field=fields[i]=new EditText(h);field.setSingleLine(true);field.setText(initial[i]);ru.tools.Fields.label(field,labels[i]);body.addView(field);
        }
        new ru.tools.FieldDialog(h).setTitle("Симулятор • без установки").setView(body)
            .setNegativeButton("Отмена",null).setPositiveButton("Подобрать",(d,i)->{
                String[] values=new String[3];
                for(int j=0;j<3;j++)values[j]=fields[j].getText().toString().trim();
                h.job(()->simulate(uri,Toc.simulation(values[0],values[1],values[2],Build.VERSION.SDK_INT)),text->h.report("Подходящие части",text));
            }).show();
    }
    void result(int code,Intent data){
        Uri uri=data.getData();
        if(code==40){h.job(()->growth(data.getClipData()),text->h.report("Размеры по версиям",text));return;}
        if(code==41){simulator(uri);return;}
        if(code==32){
            ClipData list=data.getClipData();if(list==null||list.getItemCount()!=2){h.toast("Нужны два файла");return;}
            h.job(()->h.compareFiles(list.getItemAt(0).getUri(),list.getItemAt(1).getUri()),
                    s->h.report("APK 1 → APK 2",s));return;
        }
        if(uri==null)return;
        List<Main.App> items=new ArrayList<>(h.all);List<String> ids=new ArrayList<>(batch);
        h.job(()->{
            try(OutputStream out=h.getContentResolver().openOutputStream(uri,"wt")){
                if(code==33){
                    if(ids.isEmpty())throw new IOException("Выберите приложения повторно");
                    try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(out))){
                        z.setLevel(1);
                        for(String pkg:ids)for(File f:Main.files(h.pm.getApplicationInfo(pkg,0))){
                            z.putNextEntry(new ZipEntry(pkg+"/"+f.getName()));try(InputStream in=new FileInputStream(f)){Main.copy(in,z,Long.MAX_VALUE);}z.closeEntry();
                        }
                    }
                }else{
                    JSONArray json=new JSONArray();
                    for(Main.App a:items)json.put(new JSONObject().put("name",a.title).put("package",a.id).put("version",a.version).put("bytes",a.size));
                    out.write(json.toString(2).getBytes("UTF-8"));
                }
            }
            return true;
        },ok->h.toast("Сохранено"));
    }
    void journal(){
        String text=h.getSharedPreferences("journal",0).getString("log","Событий пока нет");
        new ru.tools.FieldDialog(h).setTitle("Журнал установки").setMessage(text).setPositiveButton("Экспорт",(d,i)->save(38,"install-log.txt")).setNegativeButton("Закрыть",null).show();
    }
    void load(Intent data,boolean archive){
        current=new Installer(h);current.entry(data,archive);
    }
}
