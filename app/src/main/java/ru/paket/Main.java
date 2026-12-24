package ru.paket;
import android.app.*;
import ru.atlas.one.R;
import android.os.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.net.Uri;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

public class Main extends Base {
    Workbench bench;
    final PaketMenu menus=new PaketMenu(this);
    static final String[] sorts={"По имени","По размеру"};
    final List<App> all=new ArrayList<>(),shown=new ArrayList<>();
    PackageManager pm;
    BaseAdapter rows;
    TextView total,filter,order;
    EditText search;
    int type;
    boolean bySize, sorted, sortedBySize;
    String selected;
    volatile int scan;
    static final String[] types={"Все","Мои","Системные"};
    static class App {
        String title,id,version;boolean system;long size;
        String key;
    }
    static String mb(long bytes){return String.format(Locale.getDefault(),"%.1f МБ",bytes/1048576.0);}
    static List<File> files(ApplicationInfo info){
        List<File> a=new ArrayList<>();a.add(new File(info.sourceDir));
        if(info.splitSourceDirs!=null)for(String f:info.splitSourceDirs)a.add(new File(f));return a;
    }
    protected void onCreate(Bundle state){
        super.onCreate(state);pm=getPackageManager();if(state!=null)selected=state.getString("selected");
        bench=new Workbench(this);screen("Пакет",bench.hub.english()?"App manager and APK inspector":"Удерживайте «APK» для сравнения двух файлов",0xff94dccb,false);
        heading.addView(bench.hub.key());
        if(state!=null){type=Math.max(0,Math.min(types.length-1,state.getInt("type")));bySize=state.getBoolean("bySize");}
        android.content.res.Configuration config=getResources().getConfiguration();
        boolean compact=config.screenWidthDp<390 || config.fontScale>1.15f;
        if(config.screenHeightDp<440){
            body.getChildAt(1).setVisibility(View.GONE);
            body.getChildAt(2).setVisibility(View.GONE);
        }
        LinearLayout tools=box(true);
        filter=button(types[type],false,()->menus.show(filter,"Фильтр",types,
            new int[]{R.drawable.drop_all,R.drawable.drop_user,R.drawable.drop_chip},type,n->{
                type=n;filter.setText(types[n]);refresh();
            }));
        order=button(sorts[bySize?1:0],false,()->menus.show(order,"Сортировка",sorts,
            new int[]{R.drawable.drop_name,R.drawable.drop_size},bySize?1:0,n->{
                bySize=n==1;order.setText(sorts[n]);refresh();
            }));
        menus.style(filter,"Фильтр");menus.style(order,"Сортировка");
        boolean stack=config.screenWidthDp<310 || (config.screenWidthDp<430 && config.fontScale>1.25f);
        flex(tools,filter);space(tools,6);flex(tools,order);
        if(!stack)space(tools,6);
        TextView open=button("Открыть APK",true,()->{
            try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),11);}
            catch(Exception e){toast("Системный выбор файла недоступен");}
        });
        open.setOnLongClickListener(v->{
            try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),74);}
            catch(ActivityNotFoundException e){toast("Нет средства выбора файлов");}
            return true;
        });
        open.setPaddingRelative(dp(5),dp(4),dp(5),dp(4));
        if(state==null&&getIntent().getBooleanExtra("pair",false)){getIntent().removeExtra("pair");open.performLongClick();}
        if(compact && !stack){
            filter.setPaddingRelative(dp(4),0,dp(3),0);
            order.setPaddingRelative(dp(4),0,dp(3),0);
            open.setText("+ APK");
            open.setContentDescription("Открыть APK для проверки");
        }
        if(!stack){
            if(compact)tools.addView(open,new LinearLayout.LayoutParams(dp(72),-2));
            else flex(tools,open);
        }
        body.addView(tools);
        if(stack){space(body,6);body.addView(open,-1,-2);}
        space(body,10);search=new EditText(this);search.setSingleLine();search.setHint(compact?"Имя или ID":"Название или ID приложения");search.setTextSize(16);search.setTextColor(white);search.setHintTextColor(dim);
        search.setBackground(fill(card,16));search.setPadding(dp(15),dp(9),dp(15),dp(9));search.setMinHeight(dp(48));
        if(state!=null)search.setText(state.getString("search",""));ru.tools.Fields.search(search);body.addView(search);
        total=label("Сканирование…",13,dim);body.addView(total);
        ListView list=new ListView(this);list.setDividerHeight(dp(1));body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        rows=new BaseAdapter(){
            public int getCount(){return shown.size();}
            public App getItem(int i){return shown.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup parent){
                App a=getItem(i);LinearLayout line=(LinearLayout)old;
                if(line==null){
                    line=box(true);line.setPadding(0,dp(10),0,dp(10));
                    TextView icon=label("",20,accent);icon.setGravity(Gravity.CENTER);icon.setBackground(fill(card,15));line.addView(icon,dp(46),dp(46));space(line,12);
                    LinearLayout text=box(false);flex(line,text);
                    for(int j=0;j<2;j++){TextView t=label("",j==0?16:12,j==0?white:dim);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);text.addView(t);}
                    line.addView(label("",12,accent));
                    ImageView more=new ImageView(Main.this);more.setImageDrawable(menus.icon(R.drawable.drop_more,20,dim));
                    more.setScaleType(ImageView.ScaleType.FIT_CENTER);more.setPadding(dp(6),0,0,0);
                    more.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    line.addView(more,dp(27),dp(32));
                }
                ((TextView)line.getChildAt(0)).setText(a.title.isEmpty()?"•":a.title.substring(0,a.title.offsetByCodePoints(0,1)).toUpperCase(Locale.ROOT));
                LinearLayout text=(LinearLayout)line.getChildAt(2);
                ((TextView)text.getChildAt(0)).setText(a.title);((TextView)text.getChildAt(1)).setText(a.id+"  ·  "+a.version);
                ((TextView)line.getChildAt(3)).setText(mb(a.size));return line;
            }
        };
        if(state==null&&"ru.paket.CHECK".equals(getIntent().getAction())){
            Uri received=getIntent().getData();
            if(received!=null&&"content".equals(received.getScheme())&&"ru.atlas.one.assets".equals(received.getAuthority()))
                new ru.tools.FieldDialog(this).setMessage("Сравнить APK из Релизов с установленной версией? Файл не будет установлен.").setNegativeButton("Отмена",null)
                    .setPositiveButton("Проверить",(d,n)->new Updates(this).load(new Intent().setData(received))).show();
        }
        if(state==null&&"ru.paket.INSTALL_SET".equals(getIntent().getAction()))new ru.tools.FieldDialog(this).setMessage("Проверить переданный архив приложений?").setNegativeButton("Отмена",null).setPositiveButton("Проверить",(d,n)->bench.load(getIntent(),true)).show();
        list.setAdapter(rows);list.setOnItemClickListener((l,v,i,id)->{
            if(v!=null && i>=0 && i<shown.size())actions(v,shown.get(i));
        });
        search.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){refresh();}
            public void beforeTextChanged(CharSequence s,int i,int j,int k){}
            public void onTextChanged(CharSequence s,int i,int j,int k){}
        });
    }
    protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("selected",selected);b.putString("search",search.getText().toString());b.putBoolean("bySize",bySize);b.putInt("type",type);}
    protected void onResume(){
        super.onResume();int ticket=++scan;
        if(!enqueue(()->{
            Map<String,App> found=new HashMap<>();
            // Serialize scans across activity recreation. Never block the UI thread.
            synchronized(Workbench.SCAN_LOCK){
                if(ticket!=scan)return found;
                Workbench.HistoryBatch history=bench.new HistoryBatch();
                for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
                    if(ticket!=scan)return found;
                    ApplicationInfo info=r.activityInfo.applicationInfo;
                    if(found.containsKey(info.packageName))continue;
                    App a=new App();a.id=info.packageName;a.title=a.id;
                    try{CharSequence label=info.loadLabel(pm);if(label!=null&&label.length()!=0)a.title=label.toString();}
                    catch(android.content.res.Resources.NotFoundException gone){continue;}
                    try{
                        PackageInfo item=pm.getPackageInfo(a.id,PackageManager.GET_PERMISSIONS);
                        a.version=item.versionName==null?String.valueOf(version(item)):item.versionName;
                        history.add(item);
                    }catch(Exception ignored){continue;}
                    a.system=(info.flags&ApplicationInfo.FLAG_SYSTEM)!=0;
                    if(info.sourceDir==null)continue;
                    for(File f:files(info))a.size+=f.length();
                    a.key=(a.title+" "+a.id).toLowerCase(Locale.ROOT);found.put(a.id,a);
                }
                if(ticket==scan)history.save();
            }
            return found;
        },map->{if(ticket==scan){all.clear();all.addAll(map.values());sorted=false;refresh();}}))total.setText("Список не обновлён. Повторите после завершения задач.");
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        menus.close();
        super.onConfigurationChanged(config);
    }
    @Override protected void onStop(){menus.close();super.onStop();}
    protected void onDestroy(){menus.close();scan++;super.onDestroy();}
    void refresh(){
        if(!sorted||sortedBySize!=bySize){
            Comparator<App> names=Comparator.comparing(a->a.key);
            all.sort(bySize?Comparator.comparingLong((App a)->a.size).reversed().thenComparing(names):names);
            sortedBySize=bySize;sorted=true;
        }
        shown.clear();String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);long bytes=0;
        for(App a:all)if((type==0||a.system==(type==2))&&a.key.contains(q)){shown.add(a);bytes+=a.size;}
        total.setText("Найдено "+shown.size()+"   ·   Размер APK "+mb(bytes));rows.notifyDataSetChanged();
    }
    @SuppressWarnings("deprecation") // Pre-28 package metadata API.
    public static int flags(){return PackageManager.GET_PERMISSIONS|(Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES);}
    void actions(View anchor,App a){
        menus.show(anchor,a.title,new String[]{"Сведения и подпись","Разрешения","Сохранить копию APK","Открыть приложение","Настройки и удаление в Android","Манифест, ресурсы, библиотеки","Просмотр APK и DEX"},
            new int[]{R.drawable.one_info,R.drawable.drop_shield,R.drawable.drop_download,
                R.drawable.drop_launch,R.drawable.bt_sliders,R.drawable.drop_layers,R.drawable.drop_code},-1,n->{
            if(n==6){
                try{
                    List<File> parts=files(pm.getApplicationInfo(a.id,0));
                    String[] labels=new String[parts.size()];
                    for(int k=0;k<labels.length;k++)labels[k]=parts.get(k).getName();
                    if(parts.size()==1)preview(a.id,0);else menus.show(anchor,"Выберите часть APK",labels,new int[]{R.drawable.one_box},-1,i->preview(a.id,i));
                }catch(Exception e){toast("Приложение недоступно");}
                return;
            }
            if(n==5){bench.resources(anchor,a);return;}
            try{
                if(n==3){Intent i=pm.getLaunchIntentForPackage(a.id);if(i!=null)startActivity(i);return;}
                if(n==4){startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+a.id)));return;}
                if(n==2){
                    selected=a.id;
                    boolean split=files(pm.getApplicationInfo(a.id,0)).size()>1;
                    startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(split?"application/zip":"application/vnd.android.package-archive")
                        .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,a.id+(split?".zip":".apk")),12);return;
                }
                job(()->{
                    PackageInfo p=pm.getPackageInfo(a.id,flags());
                    if(n==0)return summary(p);
                    List<String> labels=new ArrayList<>();
                    if(p.requestedPermissions!=null)for(int j=0;j<p.requestedPermissions.length;j++){
                        boolean granted=p.requestedPermissionsFlags!=null&&(p.requestedPermissionsFlags[j]&PackageInfo.REQUESTED_PERMISSION_GRANTED)!=0;
                        labels.add((granted?"✓  ":"—  ")+p.requestedPermissions[j]);
                    }
                    return labels.isEmpty()?"Нет запрошенных разрешений":TextUtils.join("\n\n",labels);
                },s->report(a.title,s));
            }catch(Exception e){toast("Действие недоступно");}
        });
    }
    static String hex(byte[] bytes){
        StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02X",b&255));return s.toString();
    }
    @SuppressWarnings("deprecation") // Pre-28 package metadata API.
    public static Set<String> signers(PackageInfo p)throws Exception{
        android.content.pm.Signature[] certs=Build.VERSION.SDK_INT>=28?(p.signingInfo==null?null:p.signingInfo.getApkContentsSigners()):p.signatures;
        Set<String> set=new TreeSet<>();
        if(certs!=null)for(android.content.pm.Signature cert:certs)set.add(hex(MessageDigest.getInstance("SHA-256").digest(cert.toByteArray())));
        return set;
    }
    @SuppressWarnings("deprecation") // Pre-28 package metadata API.
    public static long version(PackageInfo p){return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    static String summary(PackageInfo p)throws Exception{
        Set<String> ids=signers(p);
        return p.packageName+"\nВерсия "+p.versionName+" ("+version(p)+")\nМинимальный API "+p.applicationInfo.minSdkVersion+"  ·  Целевой API "+p.applicationInfo.targetSdkVersion+
            "\n\nSHA-256 сертификата\n"+(ids.isEmpty()?"Нет данных":TextUtils.join("\n",ids));
    }
    private String pendingHtml;
    static String html(String comparison){
        String filtered=comparison.replaceAll("(?i)content://[^\\s]+|/(?:data|sdcard|storage|mnt|home|user)/[^\\s]+","[локальный путь]");
        return "<!doctype html><html lang=ru><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"+
            "<title>Атлас One · Сравнение APK</title><style>body{font:16px system-ui;background:#f5f8fc;color:#192947;margin:6%}h1{color:#00695e;font-size:23px}pre{font:inherit;background:white;padding:20px;border-radius:16px;white-space:pre-wrap;overflow-wrap:anywhere}</style>"+
            "<h1>Сравнение APK</h1><pre>"+android.text.TextUtils.htmlEncode(filtered)+"</pre></html>";
    }
    static String permissionNotes(String[] before,String[] after){
        StringBuilder out=new StringBuilder();
        for(String value:only(after,before)){
            if(!value.startsWith("android.permission."))continue;
            String label;
            switch(value.substring(19)){
                case "CAMERA":label="съёмка камерой";break;
                case "RECORD_AUDIO":label="запись с микрофона";break;
                case "READ_CONTACTS":case "WRITE_CONTACTS":label="доступ к контактам";break;
                case "ACCESS_FINE_LOCATION":case "ACCESS_COARSE_LOCATION":case "ACCESS_BACKGROUND_LOCATION":label="местоположение";break;
                case "READ_SMS":case "RECEIVE_SMS":case "SEND_SMS":label="работа с СМС";break;
                case "MANAGE_EXTERNAL_STORAGE":label="широкий доступ к файлам";break;
                case "SYSTEM_ALERT_WINDOW":label="окна поверх других приложений";break;
                case "READ_MEDIA_IMAGES":case "READ_MEDIA_VIDEO":label="доступ к фото или видео";break;
                case "REQUEST_INSTALL_PACKAGES":label="запрос установки приложений";break;
                default:continue;
            }
            out.append("• ").append(value.substring(19)).append(" — ").append(label).append("\n");
        }
        return out.length()==0?"": "\n\nНовые чувствительные разрешения • выборка\n"+out+"Запрос в манифесте не означает выдачу доступа.";
    }
    void report(String title,String content){
        TextView text=label(content,15,white);text.setTextIsSelectable(true);text.setPadding(dp(22),dp(14),dp(22),dp(12));ScrollView scroll=new ScrollView(this);scroll.addView(text);
        AlertDialog.Builder dialog=new ru.tools.FieldDialog(this).setTitle(title).setView(scroll).setPositiveButton("Готово",null);
        String marker="\n\nОбщие разрешения\n";
        int common=content.lastIndexOf(marker);
        if("Сравнение APK".equals(title)&&common>=0){
            LinearLayout view=new LinearLayout(this);view.setOrientation(LinearLayout.VERTICAL);
            CheckBox filter=new CheckBox(this);filter.setText("Только изменения разрешений");filter.setTextColor(white);
            filter.setOnCheckedChangeListener((v,on)->{text.setText(on?content.substring(0,common):content);scroll.scrollTo(0,0);});
            view.addView(filter);view.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            dialog.setView(view);
        }
        if("Сравнение APK".equals(title))dialog.setNeutralButton("Экспорт HTML",(d,n)->{
            pendingHtml=html(content);
            try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/html").putExtra(Intent.EXTRA_TITLE,"Atlas-APK.html"),76);}
            catch(ActivityNotFoundException ex){pendingHtml=null;toast("Выбор файла недоступен");}
        });
        dialog.show();
    }
    void preview(String pkg,int index){
        startActivity(new Intent(this,ApkViewer.class).putExtra("package",pkg).putExtra("part",index));
    }
    private PackageInfo archive(Uri uri,ArchiveMetrics metrics)throws Exception{
        if(uri==null||!"content".equals(uri.getScheme()))throw new IOException("Нужен локальный APK");
        File temp=File.createTempFile("compare-", ".apk",getCacheDir());
        try{
            try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(temp)){
                if(in==null)throw new IOException("Файл недоступен");
                copy(in,out,Math.min(1L<<30,temp.getUsableSpace()-(32L<<20)));
            }
            PackageInfo p=pm.getPackageArchiveInfo(temp.getPath(),flags()|Workbench.componentFlags());
            if(p==null)throw new IOException("Не удалось прочитать APK");
            metrics.read(temp);
            Workbench.components(metrics.components,"Служба",p.services);
            Workbench.components(metrics.components,"Экран",p.activities);
            Workbench.components(metrics.components,"Приёмник",p.receivers);
            Workbench.components(metrics.components,"Поставщик",p.providers);
            return p;
        }finally{temp.delete();}
    }
    static Set<String> only(String[] a,String[] b){
        Set<String> result=new TreeSet<>();
        if(a!=null)Collections.addAll(result,a);
        if(b!=null)result.removeAll(Arrays.asList(b));return result;
    }
    static String resourceDiff(Map<String,String> left,Map<String,String> right){
        return groupDiff("Ресурсы и манифест",left,right);
    }
    static String groupDiff(String label,Map<String,String> left,Map<String,String> right){
        Set<String> paths=new TreeSet<>(left.keySet());paths.addAll(right.keySet());
        StringBuilder report=new StringBuilder();int changed=0,removed=0,added=0;
        for(String path:paths){
            String mark;
            if(!left.containsKey(path)){added++;mark="+ ";}
            else if(!right.containsKey(path)){removed++;mark="− ";}
            else if(!left.get(path).equals(right.get(path))){changed++;mark="≈ ";}
            else continue;
            if(changed+removed+added<=80)report.append("\n").append(mark).append(path);
        }
        return "\n\n"+label+" • SHA-256\nДобавлено "+added+" · удалено "+removed+" · изменено "+changed+
                (added+removed+changed>80?"\nПервые 80 отличий":"")+report;
    }
    static String rotation(PackageInfo old,PackageInfo next)throws Exception{
        if(Build.VERSION.SDK_INT<28||next.signingInfo==null||next.signingInfo.hasMultipleSigners()||
                !Objects.equals(old.packageName,next.packageName)||signers(old).size()!=1||signers(next).size()!=1)return "";
        android.content.pm.Signature[] history=next.signingInfo.getSigningCertificateHistory();
        if(history!=null)for(android.content.pm.Signature cert:history){
            String fp=hex(MessageDigest.getInstance("SHA-256").digest(cert.toByteArray()));
            if(signers(old).contains(fp)&&!signers(next).contains(fp))return " • Android подтвердил прежний сертификат в истории второго APK";
        }
        return "";
    }
    String compareFiles(Uri first,Uri second)throws Exception{
        ArchiveMetrics firstRes=new ArchiveMetrics(),secondRes=new ArchiveMetrics();
        PackageInfo a=archive(first,firstRes),b=archive(second,secondRes);
        Set<String> left=signers(a),right=signers(b);
        Set<String> shared=only(a.requestedPermissions,null);
        shared.retainAll(only(b.requestedPermissions,null));
        String cert=left.isEmpty()||right.isEmpty()?"Недостаточно данных":left.equals(right)?"Совпадают":"Отличаются"+rotation(a,b);
        return (a.packageName.equals(b.packageName)?"":"Разные пакеты • обновление невозможно.\n\n")+"1  "+a.packageName+" • "+a.versionName+" ("+version(a)+")"+
            "\n2  "+b.packageName+" • "+b.versionName+" ("+version(b)+")"+
            "\n\nСертификаты • "+cert+"\n1  "+left+"\n2  "+right+
            permissionNotes(a.requestedPermissions,b.requestedPermissions)+
            "\n\nРазрешения только в первом\n"+only(a.requestedPermissions,b.requestedPermissions)+
            "\n\nРазрешения только во втором\n"+only(b.requestedPermissions,a.requestedPermissions)+firstRes.changes(secondRes)+"\n\nОбщие разрешения\n"+shared;
    }
    static String compare(PackageManager pm,File temp)throws Exception{
            PackageInfo p=pm.getPackageArchiveInfo(temp.getPath(),flags());
            if(p==null)throw new IOException("Нужен отдельный APK с читаемой подписью");
            String comparison;
            try{
                PackageInfo other=pm.getPackageInfo(p.packageName,flags());
                Set<String> ids=signers(p);
                Set<String> extra=new TreeSet<>();
                if(p.requestedPermissions!=null)Collections.addAll(extra,p.requestedPermissions);
                if(other.requestedPermissions!=null)extra.removeAll(Arrays.asList(other.requestedPermissions));
                comparison="Установлено "+other.versionName+" ("+version(other)+")\n"+(version(p)>version(other)?"Версия новее":version(p)<version(other)?"Версия старее":"Код версии совпадает")+
                    "\n"+new ApkPart(temp,"APK").updateStatus(other,Build.VERSION.SDK_INT)+
                    "\nНовые разрешения • "+extra.size()+"\n"+TextUtils.join("\n",extra);
            }catch(PackageManager.NameNotFoundException e){comparison="Установленная версия не найдена среди доступных приложений.";}
            return summary(p)+"\n\n"+comparison+"\n\nSHA-256 файла\n"+hex(ApkPart.digest(temp))+"\n\n"+Workbench.breakdown(Collections.singletonList(temp))+"\n\nСовпадение подписи не гарантирует безопасность приложения.";
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);if(bench.hub.result(code,result,data))return;if(result!=RESULT_OK||data==null)return;
        if(code==76){
            String value=pendingHtml;pendingHtml=null;
            if(value==null||data.getData()==null){toast("Повторите сравнение APK");return;}
            job(()->{
                try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
                    if(out==null)throw new IOException("Нет доступа для записи");
                    out.write(value.getBytes("UTF-8"));
                }
                return true;
            },ok->toast("Отчёт HTML сохранён"));return;
        }
        if(code==74){
            ClipData pair=data.getClipData();
            if(pair==null||pair.getItemCount()!=2){toast("Выберите ровно два APK");return;}
            job(()->compareFiles(pair.getItemAt(0).getUri(),pair.getItemAt(1).getUri()),
                text->report("Сравнение APK",text));return;
        }
        if(code==39){new Updates(this).load(data);return;}
        if(code==31||code==37){bench.load(data,code==31);return;}
        if(code==38&&data.getData()!=null){job(()->{try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){out.write(getSharedPreferences("journal",0).getString("log","").getBytes("UTF-8"));}return true;},x->toast("Журнал сохранён"));return;}
        if(code==32||code==40||code==41){bench.result(code,data);return;}
        if(data.getData()==null)return;
        Uri uri=data.getData();
        if(code>=31&&code<=34){bench.result(code,data);return;}if(code==11){
            if(!"content".equals(uri.getScheme())){toast("Выберите APK через системный диалог");return;}
            startActivity(new Intent(this,ApkViewer.class).setData(uri));
        }
        else if(code==12&&selected!=null){
            String pkg=selected;
            job(()->{
                List<File> apk=files(pm.getApplicationInfo(pkg,0));
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null)throw new IOException("Запись недоступна");
                    if(apk.size()==1){try(InputStream in=new FileInputStream(apk.get(0))){copy(in,out,Long.MAX_VALUE);}}
                    else try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(out))){
                        zip.setLevel(1);
                        for(File f:apk){zip.putNextEntry(new ZipEntry(f.getName()));try(InputStream in=new FileInputStream(f)){copy(in,zip,Long.MAX_VALUE);}zip.closeEntry();}
                    }
                }
                return true;
            },ok->toast("Копия сохранена без пользовательских данных"));
        }
    }
}
