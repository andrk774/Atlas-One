package ru.atlas;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.graphics.Typeface;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.net.URI;
import java.util.*;
import java.io.*;
import static ru.atlas.FilesActivity.*;

final class SshDesk {
    final FilesActivity h;
    final SharedPreferences prefs;
    final List<SshTab> tabs=new ArrayList<>();
    Dialog dialog;
    LinearLayout body,hosts;
    SshTab current,peer;
    boolean split;
    String query="";
    SshDesk(FilesActivity h){this.h=h;prefs=h.getSharedPreferences("ssh_profiles",0);}
    void open(){
        if(dialog!=null&&dialog.isShowing())return;
        dialog=new Dialog(h,android.R.style.Theme_Material_NoActionBar);
        Window w=dialog.getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ru.tools.Platform.resize(w);
        body=h.box(false);body.setBackgroundColor(BG);int p=h.dp(12);body.setPadding(p,p,p,p);
        dialog.setContentView(body);
        dialog.setOnCancelListener(d->{if(!tabs.isEmpty())h.toast("Сеансы открыты. Нажмите SSH для возврата.");});
        dialog.show();
        render();
    }
    void dispose(){for(SshTab t:tabs)t.close();tabs.clear();if(dialog!=null)dialog.dismiss();}
    void add(LinearLayout l,String label,boolean selected,Runnable action){
        l.addView(h.button(label,selected,action));h.gap(l,6);
    }
    LinearLayout strip(){
        HorizontalScrollView sc=new HorizontalScrollView(h);
        sc.setHorizontalScrollBarEnabled(false);
        LinearLayout l=h.box(true);sc.addView(l);body.addView(sc,FULL,AUTO);return l;
    }
    void switchTo(SshTab tab){
        if(tab!=null&&current!=null&&tab!=current)peer=current;
        current=tab;render();
    }
    void pane(LinearLayout row,SshTab tab){
        LinearLayout panel=h.box(false);
        for(View v:new View[]{tab.status,tab.web})if(v.getParent()!=null)((ViewGroup)v.getParent()).removeView(v);
        boolean active=tab==current;
        panel.addView(h.button((active?"Ввод • ":"Выбрать • ")+tab.name,active,()->switchTo(tab)));
        panel.addView(tab.status,FULL,h.dp(36));
        tab.web.setFocusableInTouchMode(active);tab.web.setFocusable(active);
        tab.web.setOnTouchListener((v,event)->{
            if(active)return false;
            if(event.getActionMasked()==MotionEvent.ACTION_UP)switchTo(tab);return true;
        });
        panel.addView(tab.web,new LinearLayout.LayoutParams(FULL,0,1));
        row.addView(panel,new LinearLayout.LayoutParams(0,FULL,1));
        if(tab.loaded.getCount()==0)tab.js("size()");
    }
    void render(){
        if(body==null||h.isDestroyed())return;
        if(current==null && records("host/").isEmpty() && tabs.isEmpty())dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        body.removeAllViews();
        LinearLayout line=h.box(true);
        add(line,"‹",false,()->{if(current!=null)switchTo(null);else dialog.cancel();});
        TextView title=h.text(current==null?"Серверы":current.name,21,WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);
        h.flex(line,title);
        if(current==null)add(line,"＋ Хост",true,()->edit(null));
        else {
            SshTab t=current;
            add(line,"•••",false,()->actions(t));
            add(line,"×",false,()->h.confirm("Закрыть сеанс?",t.name,"Закрыть",()->{tabs.remove(t);t.close();switchTo(null);}));
        }
        body.addView(line,FULL,AUTO);h.gap(body,10);
        LinearLayout nav=strip();
        add(nav,"Хосты",current==null,()->switchTo(null));
        for(SshTab t:tabs)add(nav,(tabs.indexOf(t)+1)+" · "+t.name,t==current,()->switchTo(t));
        if(current!=null&&tabs.size()<4)add(nav,"＋ Вкладка",false,()->switchTo(null));
        if(current!=null&&tabs.size()>=2)add(nav,split?"Одна панель":"Две панели",split,()->{split=!split;render();});
        if(current==null){
            add(nav,"Termux ↗",false,()->{try{Intent it=h.getPackageManager().getLaunchIntentForPackage("com.termux");if(it==null)it=new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/termux/termux-app/releases"));h.startActivity(it);}catch(Exception e){h.toast("Нет приложения для открытия");}});
            add(nav,"Ключи",false,this::keys);
            add(nav,"Заметки",false,()->snippets(null));
            add(nav,"Оформление",false,this::theme);
            h.gap(body,10);
            EditText search=h.field("Поиск по имени, адресу или группе",query);
            ru.tools.Fields.search(search);body.addView(search,FULL,AUTO);
            search.addTextChangedListener(new TextWatcher(){
                public void beforeTextChanged(CharSequence s,int a,int b,int c){}
                public void afterTextChanged(Editable e){}
                public void onTextChanged(CharSequence s,int a,int b,int c){query=s.toString();refresh();}
            });
            ScrollView sc=new ScrollView(h);hosts=h.box(false);sc.addView(hosts);
            body.addView(sc,new LinearLayout.LayoutParams(FULL,0,1));refresh();
        }else{
            SshTab t=current;
            LinearLayout pair=h.box(true);body.addView(pair,new LinearLayout.LayoutParams(FULL,0,1));
            if(split&&tabs.size()>=2){
                if(peer==current||!tabs.contains(peer))for(SshTab other:tabs)if(other!=current){peer=other;break;}
                boolean first=tabs.indexOf(current)<tabs.indexOf(peer);
                pane(pair,first?current:peer);h.gap(pair,6);pane(pair,first?peer:current);
            }else pane(pair,current);
            LinearLayout keys=strip();
            String[] names={"Esc","Ctrl","Tab","←","↑","↓","→","↵","Del","Home","End"};
            String[] vals={"\033","Ctrl","\t","\033[D","\033[A","\033[B","\033[C","\r","\177","\033[H","\033[F"};
            for(int i=0;i<names.length;i++){String value=vals[i];add(keys,names[i],false,()->t.js("key("+org.json.JSONObject.quote(value)+")"));}
            t.web.requestFocus();if(t.loaded.getCount()==0)t.js("size();focusTerm()");
        }
    }
    String val(String id,String suffix){return id==null?"":prefs.getString(id+suffix,"");}
    void refresh(){
        hosts.removeAllViews();
        List<String> all=records("host/");
        all.removeIf(id->id.contains(":"));
        all.sort((a,b)->{
            int f=Boolean.compare(prefs.getBoolean(b+":fav",false),prefs.getBoolean(a+":fav",false));
            return f!=0?f:val(a,":group").compareToIgnoreCase(val(b,":group"));
        });
        int count=0;
        for(String id:all){
            String addr=val(id,":user")+"@"+val(id,":host")+" · "+val(id,":port");
            String name=val(id,""),group=val(id,":group");
            if(!(name+" "+group+" "+addr).toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT)))continue;
            count++;
            boolean star=prefs.getBoolean(id+":fav",false);
            h.gap(hosts,12);LinearLayout card=h.box(false);int p=h.dp(15);
            card.setPadding(p,p,p,p);card.setBackground(h.round(CARD,18));
            card.addView(h.text((star?"★  ":"")+"SSH    /    "+(group.isEmpty()?"Личные":group),12,ACCENT));
            h.gap(card,6);TextView label=h.text(name,21,WHITE);label.setTypeface(Typeface.DEFAULT_BOLD);card.addView(label);
            card.addView(h.text(addr,14,DIM));h.gap(card,14);
            LinearLayout row=h.box(true);
            h.flex(row,h.button("Терминал",true,()->login(id,false)));h.gap(row,6);
            add(row,"SFTP",false,()->login(id,true));
            List<SshTab> active=new ArrayList<>();
            for(SshTab t:tabs)if(t.id.equals(id))active.add(t);
            List<String> options=new ArrayList<>(Arrays.asList("Изменить",star?"Снять звезду":"В избранное","Удалить профиль","Создать похожий профиль"));
            for(SshTab t:active)options.add("Перейти во вкладку "+(tabs.indexOf(t)+1)+" · "+t.name);
            add(row,"•••",false,()->h.choose(name,options.toArray(new String[0]),n->{
                if(n>=4){switchTo(active.get(n-4));return;}
                if(n==3){edit(id,true);return;}
                if(n==0)edit(id);
                if(n==1){prefs.edit().putBoolean(id+":fav",!star).apply();refresh();}
                if(n==2)h.confirm("Удалить профиль?",name,"Удалить",()->{
                    SharedPreferences.Editor e=prefs.edit();for(String k:prefs.getAll().keySet())if(k.equals(id)||k.startsWith(id+":"))e.remove(k);
                    e.apply();refresh();});
            }));
            card.addView(row);hosts.addView(card,FULL,AUTO);
        }
        if(count==0){
            h.gap(hosts,26);
            hosts.addView(h.text(all.isEmpty()?"Подключите свой сервер":"Совпадений нет",21,WHITE));
            h.gap(hosts,8);hosts.addView(h.text(all.isEmpty()?"Введите адрес и отпечаток SHA-256, полученный от администратора. Пароль запрашивается при подключении.":"Измените запрос.",15,DIM));
            if(all.isEmpty()){h.gap(hosts,18);hosts.addView(h.button("Добавить сервер",true,()->edit(null)));}
        }
        h.gap(hosts,20);
        hosts.addView(h.button("Проверить терминал без сервера",false,()->{
            if(tabs.size()>=4){h.toast("Открыто четыре вкладки");return;}
            try{
                SshTab t=new SshTab(this,"","Демо");
                tabs.add(t);switchTo(t);t.start(null);
            }catch(Exception e){h.toast("Не удалось открыть WebView");}
        }));
    }
    List<String> records(String prefix){
        List<String> list=new ArrayList<>();
        for(String k:prefs.getAll().keySet())if(k.startsWith(prefix)&&!k.contains(":"))list.add(k);
        list.sort((a,b)->val(a,"").compareToIgnoreCase(val(b,"")));return list;
    }
    void edit(String id){edit(id,false);}
    void edit(String id,boolean duplicate){
        LinearLayout form=h.box(false);form.setPadding(h.dp(18),0,h.dp(18),0);
        String[] tips={"Название","Группа","Адрес хоста","Порт","Пользователь","Отпечаток SHA256:…","Папка SFTP"};
        String[] suffix={"",":group",":host",":port",":user",":pin",":path"};
        EditText[] fields=new EditText[tips.length];
        for(int i=0;i<tips.length;i++){
            String s=val(id,suffix[i]);if(s.isEmpty()&&i==3)s="22";if(s.isEmpty()&&i==6)s="/";
            if(duplicate&&i==0)s="Копия · "+s;
            if(i==2)form.addView(ru.tools.Fields.heading(h,"Подключение"));
            if(i==5)form.addView(ru.tools.Fields.heading(h,"Проверка и файлы"));
            fields[i]=h.field(tips[i],s);form.addView(fields[i]);
        }
        fields[3].setInputType(InputType.TYPE_CLASS_NUMBER);
        ScrollView sc=new ScrollView(h);sc.addView(form);
        AlertDialog box=new ru.tools.FieldDialog(h).setTitle("Профиль SSH").setView(sc).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).show();
        box.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        box.getButton(-1).setOnClickListener(v->{
            String[] a=new String[tips.length];for(int i=0;i<a.length;i++)a[i]=fields[i].getText().toString().trim();
            try{SshProfile.address(a[2],a[3],a[4],a[5],a[6]);}catch(Exception e){h.toast("Проверьте адрес, порт, логин, отпечаток SHA256 и путь от /");return;}
            if(a[0].isEmpty())a[0]=a[2];
            if(a[0].length()>80||a[1].length()>80){h.toast("Название и группа · до 80 символов");return;}
            String key=id==null||duplicate?"host/"+UUID.randomUUID():id;
            SharedPreferences.Editor e=prefs.edit();for(int i=0;i<a.length;i++)e.putString(key+suffix[i],a[i]);
            e.apply();query="";box.dismiss();render();
        });
    }
    void keys(){
        List<String> ids=records("key/");
        List<String> labels=new ArrayList<>();labels.add("＋ Выбрать файл ключа");
        for(String k:ids)labels.add(val(k,""));
        h.choose("Ключи • ссылки Android",labels.toArray(new String[0]),i->{
            if(i==0){
                try{h.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").addFlags(65),738);}
                catch(Exception e){h.toast("Выбор документов недоступен");}
            }else{
                String k=ids.get(i-1);
                h.confirm("Убрать ключ из Атласа?",val(k,"")+" • Файл останется на устройстве.","Убрать",()->{
                    Uri uri=Uri.parse(val(k,":uri"));
                    prefs.edit().remove(k).remove(k+":uri").apply();
                    try{h.getContentResolver().releasePersistableUriPermission(uri,1);}catch(Exception ignored){}
                });
            }
        });
    }
    void attach(Uri uri){
        if(uri==null||!"content".equals(uri.getScheme()))return;
        for(String key:records("key/"))if(val(key,":uri").equals(uri.toString())){h.toast("Ключ уже добавлен");return;}
        h.ask("Название ключа","",label->{
            if(label.isEmpty())return;
            try{
                h.getContentResolver().takePersistableUriPermission(uri,1);
                String key="key/"+UUID.randomUUID();
                prefs.edit().putString(key,label).putString(key+":uri",uri.toString()).apply();
                h.toast("Ссылка добавлена. Ключ проверяется при входе.");
            }catch(Exception e){h.toast("Поставщик не дал постоянный доступ к файлу");}
        });
    }
    void login(String id,boolean files){
        if(val(id,"").isEmpty()){h.toast("Профиль удалён");return;}
        if(!files&&tabs.size()>=4){h.toast("Закройте одну из четырёх вкладок");return;}
        List<String> keys=records("key/");List<String> modes=new ArrayList<>();modes.add("Пароль");
        for(String k:keys)modes.add("Ключ • "+val(k,""));
        h.choose(val(id,":user")+"@"+val(id,":host"),modes.toArray(new String[0]),i->{
            EditText input=h.field(i==0?"Пароль":"Пароль ключа, если задан","");
            input.setInputType(129);input.setSaveEnabled(false);input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
            AlertDialog d=new ru.tools.FieldDialog(h).setTitle(modes.get(i)).setView(input).setNegativeButton("Отмена",null)
            .setPositiveButton("Подключиться",(a,b)->{
                try{
                    URI endpoint=SshProfile.address(val(id,":host"),val(id,":port"),val(id,":user"),val(id,":pin"),val(id,":path"));
                    Server server=new Server(endpoint.toASCIIString(),val(id,":user"),input.getText().toString(),val(id,":pin"));
                    if(i>0){server.key=Uri.parse(val(keys.get(i-1),":uri"));server.keys=h.getContentResolver();}
                    if(files){
                        if(h.selected.size()==1&&h.selected.iterator().next().isFile()){
                            File f=h.selected.iterator().next();
                            h.choose("SFTP",new String[]{"Открыть папку","Подготовить отправку "+f.getName()},x->server.show(h,"",x==0?null:f));
                        }else server.show(h,"",null);
                    }else{
                        SshTab tab=new SshTab(this,id,val(id,""));
                        tabs.add(tab);switchTo(tab);tab.start(server);
                    }
                }catch(Exception e){h.toast("Проверьте профиль и наличие Android System WebView");}
                finally{input.setText("");}
            }).create();
            d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();
        });
    }
    void snippets(SshTab tab){
        List<String> ids=records("note/");List<String> names=new ArrayList<>();names.add("＋ Новая заготовка");
        for(String k:ids)names.add(val(k,""));
        h.choose("Заготовки без паролей",names.toArray(new String[0]),n->{
            if(n==0){h.ask("Текст без секретов","",s->{if(!s.isEmpty()&&s.length()<4096)prefs.edit().putString("note/"+UUID.randomUUID(),s).apply();});return;}
            String k=ids.get(n-1);
            h.choose(val(k,""),tab==null?new String[]{"Удалить","Изменить"}:new String[]{"Удалить","Изменить","Вставить без Enter"},i->{
                if(i==0)prefs.edit().remove(k).apply();
                if(i==1)h.ask("Изменить",val(k,""),s->{if(!s.isEmpty()&&s.length()<4096)prefs.edit().putString(k,s).apply();});
                if(i==2)tab.send(val(k,"").replaceAll("\\p{Cntrl}"," "));
            });
        });
    }
    void renameTab(SshTab tab){
        EditText field=h.field("Название вкладки",tab.name);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(48)});
        AlertDialog prompt=new ru.tools.FieldDialog(h).setTitle("Переименовать вкладку").setView(field)
            .setPositiveButton("Применить",(d,i)->{
                String label=field.getText().toString().trim();
                if(!label.isEmpty()&&tabs.contains(tab)){tab.name=label;render();}
            }).setNegativeButton("Отмена",null).create();
        prompt.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);prompt.show();
    }
    final Map<SshTab,LinkedList<String>> histories=new WeakHashMap<>();
    private void commandHistory(SshTab tab){
        if(tab.closed||tab!=current)return;
        LinkedList<String> entries=histories.get(tab);
        List<String> labels=new ArrayList<>(Arrays.asList("Ввести команду",entries==null?"Включить историю этой вкладки":"Отключить и забыть","Очистить историю вкладки"));
        if(entries!=null)labels.addAll(entries);
        AlertDialog menu=new ru.tools.FieldDialog(h).setTitle(tab.name+" • команды в памяти до закрытия")
            .setItems(labels.toArray(new String[0]),(d,n)->{
                if(tab.closed||tab!=current)return;
                if(n==1){
                    if(entries!=null)histories.remove(tab);
                    else histories.put(tab,new LinkedList<>());
                    commandHistory(tab);return;
                }
                if(n==2){if(entries!=null)entries.clear();commandHistory(tab);return;}
                EditText field=h.field("Без паролей и ключей",n==0?"":labels.get(n));
                field.setSaveEnabled(false);field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
                field.setSingleLine(true);
                AlertDialog prompt=new ru.tools.FieldDialog(h).setTitle("Вставить без Enter")
                    .setMessage(entries==null?"История отключена":"Только команды из этого поля сохраняются в памяти вкладки.")
                    .setView(field).setNegativeButton("Отмена",null).setPositiveButton("Вставить",(a,b)->{
                        if(tab.closed||current!=tab)return;
                        String line=field.getText().toString().replaceAll("\\p{Cntrl}"," ");
                        if(line.trim().isEmpty()||line.length()>4096)return;
                        if(entries!=null){entries.remove(line);entries.addFirst(line);if(entries.size()>30)entries.removeLast();}
                        tab.send(line);
                    }).create();
                prompt.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);prompt.show();
            }).create();
        menu.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);menu.show();
    }
    void actions(SshTab t){
        if(t.id.isEmpty()){h.choose(t.name,new String[]{"Оформление","Переименовать вкладку"},i->{if(i==0)theme();else renameTab(t);});return;}
        h.choose(t.name,new String[]{"Заготовки","Оформление","Открыть SFTP","Переподключиться","Закрыть все вкладки","Переименовать вкладку","Новая вкладка этого профиля","Команды и история"},n->{
            if(n==7)commandHistory(t);
            if(n==5)renameTab(t);
            if(n==6)login(t.id,false);
            if(n==3&&val(t.id,"").isEmpty()){h.toast("Профиль удалён");return;}
            if(n==0)snippets(t);
            if(n==1)theme();
            if(n==2)login(t.id,true);
            if(n==3)h.confirm("Разорвать старый сеанс?",t.name,"Переподключиться",()->{tabs.remove(t);t.close();switchTo(null);login(t.id,false);});
            if(n==4)h.confirm("Отключиться от всех серверов?","Вкладки будут закрыты.","Закрыть",()->{for(SshTab x:tabs)x.close();tabs.clear();switchTo(null);});
        });
    }
    void theme(){
        h.choose("Терминал",new String[]{"Бирюзовый","Чёрный","Светлый","Шрифт 12","Шрифт 14","Шрифт 18","Шрифт 22"},i->{
            if(i<3)prefs.edit().putInt("palette",i).apply();
            else prefs.edit().putInt("font",new int[]{12,14,18,22}[i-3]).apply();
            for(SshTab t:tabs)t.theme();
        });
    }
}
