package ru.torrent;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

final class Tools {
    final Torrents a;
    final SharedPreferences p;
    private byte[] pending;
    static final int MINT=0xff85e9d0,WHITE=0xfff3f6fc,DIM=0xffbac9dd;
    Tools(Torrents a){this.a=a;p=a.policy.prefs;}
    LinearLayout form(){
        LinearLayout group=a.col();int pad=a.dp(20);
        group.setPadding(pad,pad,pad,pad);return group;
    }
    ScrollView scroll(LinearLayout group){
        ScrollView v=new ScrollView(a);v.addView(group);return v;
    }
    Switch check(String title,boolean value){
        Switch c=new Switch(a);c.setTextColor(WHITE);c.setText(title);c.setTextSize(16);
        c.setChecked(value);c.setMinHeight(a.dp(52));c.setSwitchPadding(a.dp(12));
        c.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
        c.setThumbTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{MINT,DIM}));
        c.setTrackTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{0xff316a61,0xff37455b}));
        return c;
    }
    void note(LinearLayout group,String line){
        TextView t=a.text(line,14,DIM);t.setTypeface(android.graphics.Typeface.create("sans-serif",0));
        t.setLineSpacing(a.dp(2),1);group.addView(t);a.gap(group,9);
    }
    EditText edit(LinearLayout group,String label,String value,String hint,int type){
        EditText input=new EditText(a);input.setSingleLine(true);input.setInputType(type);input.setText(value);
        input.setSaveEnabled(false);input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        ru.tools.Fields.label(input,label);input.setHint(hint);
        group.addView(input);return input;
    }
    static String val(EditText input){return input.getText().toString().trim();}
    EditText number(LinearLayout g,String label,String key,int def){
        return edit(g,label,String.valueOf(p.getInt(key,def)),"",InputType.TYPE_CLASS_NUMBER);
    }
    static int num(EditText e,int min,int max)throws IOException{
        try{int n=Integer.parseInt(val(e));if(n>=min&&n<=max)return n;}
        catch(NumberFormatException ignored){}
        e.requestFocus();throw new IOException("Допустимое значение от "+min+" до "+max);
    }
    interface Save{void apply()throws Exception;}
    void saveForm(String title,LinearLayout g,Save save){
        AlertDialog d=new ru.tools.FieldDialog(a).setTitle(title).setView(scroll(g))
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).show();
        d.getButton(-1).setOnClickListener(v->{
            try{save.apply();a.refresh();d.dismiss();}
            catch(Exception ex){a.toast(ex instanceof IOException?ex.getMessage():"Не удалось сохранить настройки");}
        });
    }
    String treeName(String uri){
        if(uri.isEmpty())return "Только в «Атласе»";
        try{return DocumentsContract.getTreeDocumentId(Uri.parse(uri));}
        catch(Exception ex){return "Выберите папку ещё раз";}
    }
    void budget(){
        LinearLayout g=form();
        note(g,MobileBudget.summary(p));
        EditText limit=number(g,"За месяц, МиБ · 0 без лимита",MobileBudget.LIMIT,0);
        EditText day=number(g,"День сброса · от 1 до 31",MobileBudget.DAY,1);
        note(g,"Считаем приём и отдачу торрентов, включая раздачи и описание magnet. Данные берём у клиента, поэтому они могут отличаться от счёта оператора. При смене сети учитываем весь переходный интервал.");
        note(g,"После достижения лимита передача продолжится только по Wi-Fi. Возможен расход до следующего замера. В коротком месяце сбросим счётчик в последний день. Изменение даты сохраняет текущий расход.");
        saveForm("Мобильный трафик",g,()->MobileBudget.configure(p,num(limit,0,MobileBudget.MAX_MIB),num(day,1,31)));
    }
    void settings(){
        LinearLayout g=form();
        Switch wifi=check("Только по Wi-Fi",p.getBoolean("wifi",false));g.addView(wifi);
        EditText bat=number(g,"Пауза при заряде до, % • 0 выключает","battery",15);
        note(g,"Порог действует при работе от батареи.");
        g.addView(a.button("Лимиты передачи и доступа",false,a::limits));
        a.gap(g,16);
        note(g,"Новые загрузки остаются в «Моих файлах». После завершения можно сохранять вторую копию на SD или USB. Смену папки применяем сразу.");
        TextView folder=a.text(treeName(a.policy.tree()),15,MINT);g.addView(folder);a.gap(g,8);
        a.pair(g,"Выбрать",()->pick(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),Torrents.TREE),
            "Без копии",()->{p.edit().remove("tree").apply();folder.setText(treeName(""));},false);
        g.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){folderLabel=folder;}
            public void onViewDetachedFromWindow(View v){if(folderLabel==folder)folderLabel=null;}
        });
        saveForm("Настройки передач",g,()->p.edit().putBoolean("wifi",wifi.isChecked())
            .putInt("battery",num(bat,0,100)).apply());
    }
    private TextView folderLabel;
    static String feedUrl(String url)throws IOException{
        okhttp3.HttpUrl uri=Sources.https(url);
        if(uri.query()!=null||uri.fragment()!=null||url.length()>2048)throw new IOException("Используйте публичную ленту без параметров и ключей");
        return uri.toString();
    }
    private TextView section(String title){
        TextView view=a.text(title,17,WHITE);
        android.graphics.drawable.Drawable icon=a.getDrawable(title.startsWith("Подписка")?ru.atlas.one.R.drawable.bt_rss:ru.atlas.one.R.drawable.bt_sliders).mutate();
        icon.setTint(ru.tools.Fields.BLUE);icon.setBounds(0,0,a.dp(19),a.dp(19));view.setCompoundDrawables(icon,null,null,null);
        view.setCompoundDrawablePadding(a.dp(9));
        view.setPadding(0,a.dp(14),0,a.dp(10));return view;
    }
    private ToggleButton day(int i,String name){
        String[] full={"Понедельник","Вторник","Среда","Четверг","Пятница","Суббота","Воскресенье"};
        ToggleButton b=new ToggleButton(a);b.setTextOn(name);b.setTextOff(name);b.setAllCaps(false);
        b.setContentDescription(full[i]);b.setTextSize(15);b.setMinHeight(a.dp(48));b.setMinimumWidth(0);b.setMinWidth(0);
        b.setPadding(0,0,0,0);
        Runnable paint=()->{b.setBackground(a.box(b.isChecked()?ru.tools.Fields.BLUE:ru.tools.Fields.TINT,12));
            b.setTextColor(b.isChecked()?android.graphics.Color.WHITE:ru.tools.Fields.INK);};
        b.setChecked((a.policy.days()&(1<<i))!=0);
        b.setOnCheckedChangeListener((v,on)->paint.run());paint.run();return b;
    }
    void automation(){
        LinearLayout g=form();
        Switch auto=check("Возобновлять по расписанию",a.policy.auto()),plug=check("Только при зарядке",p.getBoolean("plug",false));
        g.addView(auto);
        Switch shortest=check("Сначала с меньшим остатком",p.getBoolean("shortest",false));
        g.addView(shortest);
        note(g,"Запустите нужные задания один раз. Ручная пауза снимает задание с автозапуска.");
        String[] days={"Пн","Вт","Ср","Чт","Пт","Сб","Вс"};
        ToggleButton[] chosen=new ToggleButton[7];
        LinearLayout week=null;
        for(int i=0;i<7;i++){
            if(i==0||i==4){week=a.row();g.addView(week);a.gap(g,7);}
            else a.gap(week,7);
            chosen[i]=day(i,days[i]);a.grow(week,chosen[i]);
        }
        a.gap(g,8);
        EditText from=edit(g,"Начало",Rules.time(a.policy.from()),"22:00",InputType.TYPE_CLASS_DATETIME|InputType.TYPE_DATETIME_VARIATION_TIME);
        EditText until=edit(g,"Конец",Rules.time(a.policy.until()),"07:00",InputType.TYPE_CLASS_DATETIME|InputType.TYPE_DATETIME_VARIATION_TIME);
        from.setContentDescription("Время начала");until.setContentDescription("Время окончания");
        note(g,"Время местное. Одинаковое время означает весь день. Для ночи выберите день начала.");
        g.addView(plug);
        g.addView(section("Очередь и хранение"));
        note(g,a.summary()+"\n"+treeName(a.policy.tree()));
        a.pair(g,"Лимиты и копии",this::settings,"Пауза всем",()->{
            new ru.tools.FieldDialog(a).setTitle("Остановить все передачи?")
                .setMessage("Задания в расписании тоже встанут на паузу. Новые записи RSS продолжат поступать, если включена автозагрузка.")
                .setPositiveButton("Пауза",(d,k)->{a.pauseAll();a.toast("Задания приостановлены");})
                .setNegativeButton("Отмена",null).show();
        },false);
        g.addView(section("Подписка RSS или Atom"));
        Switch rss=check("Загружать совпадения из RSS",p.getBoolean("rss",false));g.addView(rss);
        note(g,"Нужны расписание и доверенная лента. Скачиваются и старые совпадения. Загружаются все файлы. Участники видят ваш IP.");
        EditText feed=edit(g,"Публичный адрес HTTPS",p.getString("feed",""),"https://…",17);
        if(!feeds().isEmpty())g.addView(a.button("Из подписок",false,()->chooseFeed(feed)));
        EditText filter=edit(g,"Фраза в названии",p.getString("term",""),"Минимум 2 символа",1);
        EditText omit=edit(g,"Исключить слова через запятую",p.getString("exclude",""),"трейлер, черновик",1);
        g.addView(a.button("Настроить лимиты RSS",false,a::limits));
        a.gap(g,8);
        g.addView(a.button("Проверить ленту",false,()->{
            String address=val(feed),query=val(filter),ignore=val(omit);
            if(query.length()<2){a.toast("Введите минимум два символа для поиска");return;}
            a.task(()->Automation.preview(a.policy,address,query,ignore),hits->{
                StringBuilder s=new StringBuilder("Правило • "+query+"\nИсключить • "+ignore+"\nТолько просмотр названий. Размер и повторы проверяются при добавлении.\n");
                for(int i=0;i<Math.min(hits.size(),30);i++)s.append("\n• ").append(hits.get(i).name);
                if(hits.size()>30)s.append("\n…");
                new ru.tools.FieldDialog(a).setTitle("Совпадений • "+hits.size()).setMessage(s)
                    .setPositiveButton("Закрыть",null).show();
            });
        }));
        a.gap(g,10);note(g,"Android проверяет очередь примерно каждые 15 минут. Возможны задержки.");note(g,p.getString("last","Проверок по расписанию ещё не было"));
        saveForm("Автоматизация",g,()->{
            boolean enabled=auto.isChecked(),active=enabled&&rss.isChecked();
            int mask=0;for(int i=0;i<7;i++)if(chosen[i].isChecked())mask|=1<<i;
            if(enabled&&mask==0)throw new IOException("Выберите хотя бы один день");
            int start=enabled?Rules.minute(val(from)):a.policy.from();
            int finish=enabled?Rules.minute(val(until)):a.policy.until();
            String term=val(filter),url=active?feedUrl(val(feed)):p.getString("feed","");
            if(active&&term.length()<2)throw new IOException("Укажите фильтр для автозагрузки");
            SharedPreferences.Editor change=p.edit().putBoolean("shortest",shortest.isChecked());
            if(!url.equals(p.getString("feed",""))||!term.equals(p.getString("term",""))||!val(omit).equals(p.getString("exclude","")))
                change.remove("feedCursor");
            change.putBoolean("auto",enabled).putBoolean("plug",plug.isChecked())
                .putInt("days",mask==0?127:mask).putInt("startMinute",start).putInt("endMinute",finish).putBoolean("rss",active)
                .putString("feed",url).putString("term",term).putString("exclude",val(omit))
                .apply();
            try{
                Automation.configure(a,a.policy);
                if(enabled)for(Transfer.Live live:Transfer.active.values()){
                    if(!live.seeding&&!live.manual&&!live.scheduled)a.policy.enqueue(live.id,true);
                }
            }
            catch(Exception failure){p.edit().putBoolean("auto",false).putBoolean("rss",false).apply();a.policy.clearQueue();throw failure;}
            a.toast(enabled?"Расписание включено":"Автоматизация выключена");
        });
    }
    Set<String> feeds(){return new TreeSet<>(p.getStringSet("feeds",Collections.emptySet()));}
    void chooseFeed(EditText input){
        String[] sources=feeds().toArray(new String[0]);
        if(sources.length==0){a.toast("Сохранённых лент пока нет");return;}
        new ru.tools.FieldDialog(a).setTitle("Подписки").setItems(sources,(d,i)->input.setText(sources[i])).show();
    }
    void search(){
        LinearLayout g=form();
        EditText term=edit(g,"Название или часть названия","","Что ищем?",1);
        g.addView(a.button("Поиск в Internet Archive",true,()->{
            String q=val(term);a.task(()->Sources.archive(q),this::results);
        }));
        a.gap(g,24);
        EditText feed=edit(g,"Публичная лента RSS или Atom","","https://…",17);
        note(g,"Для просмотра всей ленты оставьте поиск пустым. Подписка сохраняется на телефоне. Автозагрузка включается отдельно.");
        a.pair(g,"Подписки",()->chooseFeed(feed),"Обновить",()->{
            String url=val(feed),q=val(term);a.task(()->Sources.feed(feedUrl(url),q),this::results);
        },false);
        a.gap(g,8);
        a.pair(g,"Сохранить",()->{
            try{Set<String> list=feeds();list.add(feedUrl(val(feed)));p.edit().putStringSet("feeds",list).apply();a.toast("Лента сохранена");}
            catch(IOException e){a.toast(e.getMessage());}
        },"Отписаться",()->{
            try{String url=feedUrl(val(feed));Set<String> list=feeds();list.remove(url);
                SharedPreferences.Editor ed=p.edit().putStringSet("feeds",list);
                if(url.equals(p.getString("feed","")))ed.putBoolean("rss",false).remove("feed");
                ed.apply();feed.setText("");a.toast("Лента удалена");
            }catch(IOException e){a.toast(e.getMessage());}
        },false);
        g.addView(a.button("Все подписки без повторов",false,()->{
            String query=val(term);Set<String> saved=feeds();
            new ru.tools.FieldDialog(a).setTitle("Сравнить идентификаторы?")
                .setMessage("Будут прочитаны ленты и до 30 описаний .torrent. Остальные ссылки сравниваются по адресу. Загрузка содержимого раздач не начнётся.")
                .setPositiveButton("Сравнить",(d,n)->a.task(()->Sources.combined(saved,query),this::results))
                .setNegativeButton("Отмена",null).show();
        }));
        new ru.tools.FieldDialog(a).setTitle("Поиск и RSS").setView(scroll(g)).setNegativeButton("Закрыть",null).show();
    }
    void results(List<Sources.Result> rows){
        if(rows.isEmpty()){a.toast("Нет совпадений с .torrent или magnet");return;}
        String[] names=new String[rows.size()];for(int i=0;i<names.length;i++)names[i]=rows.get(i).name;
        new ru.tools.FieldDialog(a).setTitle("Найдено • "+rows.size()).setItems(names,(d,i)->{
            String link=rows.get(i).link;
            if(link.startsWith("magnet:?")){a.inspect(link,null);return;}
            a.task(()->{
                byte[] raw=Sources.fetch(link);Engine.Meta m=Engine.parse(null,raw);
                Selection files=new Selection(m.params.getTorrentInfo());
                return (Runnable)()->a.confirm(m,null,raw,files);
            },Runnable::run);
        }).show();
    }
    void pick(Intent intent,int code){
        try{a.startActivityForResult(intent,code);}
        catch(RuntimeException e){a.toast("Системный выбор файла недоступен");}
    }
    void make(){
        new ru.tools.FieldDialog(a).setTitle("Создать .torrent").setMessage("Выберите один локальный файл. «Атлас» рассчитает хеши частей и сохранит описание без трекеров. Публикация и раздача автоматически не начинаются.")
            .setPositiveButton("Выбрать",(d,k)->pick(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),Torrents.MAKE))
            .setNegativeButton("Отмена",null).show();
    }
    void activityResult(int code,int result,Intent data){
        if(result!=Activity.RESULT_OK||data==null||data.getData()==null||!"content".equals(data.getScheme())){
            if(code==Torrents.OUTPUT)pending=null;return;
        }
        Uri u=data.getData();ContentResolver cr=a.getContentResolver();
        if(code==Torrents.TREE){
            try{
                if(!DocumentsContract.isTreeUri(u))throw new SecurityException();
                cr.takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                p.edit().putString("tree",u.toString()).apply();
                if(folderLabel!=null)folderLabel.setText(treeName(u.toString()));
                a.toast("Папка для новых копий выбрана");
            }catch(Exception ex){a.toast("Нет постоянного доступа к папке");}
        }else if(code==Torrents.MAKE){
            a.task(()->{
                String key=OpenableColumns.DISPLAY_NAME,name=null;long length=-1;
                try(Cursor c=cr.query(u,new String[]{key,OpenableColumns.SIZE},null,null,null)){
                    if(c!=null&&c.moveToFirst()){name=c.getString(0);if(!c.isNull(1))length=c.getLong(1);}
                }
                String file=TorrentMaker.safeName(name);
                String[] previews={TorrentMaker.describe(length,262144),TorrentMaker.describe(length,TorrentMaker.PIECE)};
                return (Runnable)()->new ru.tools.FieldDialog(a).setTitle("Размер части • "+file)
                    .setItems(previews,(d,n)->a.task(()->{
                        byte[] resultBytes;
                        try(InputStream in=cr.openInputStream(u)){resultBytes=TorrentMaker.make(file,in,n==0?262144:TorrentMaker.PIECE);}
                        Engine.parse(null,resultBytes);return resultBytes;
                    },bytes->{
                        pending=bytes;
                        pick(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("application/x-bittorrent").putExtra(Intent.EXTRA_TITLE,file+".torrent"),Torrents.OUTPUT);
                    })).setNegativeButton("Отмена",null).show();
            },Runnable::run);
        }else if(code==Torrents.OUTPUT){
            byte[] bytes=pending;pending=null;
            if(bytes==null){a.toast("Выберите исходный файл заново");return;}
            a.task(()->{
                try(OutputStream out=cr.openOutputStream(u,"wt")){out.write(bytes);}
                try(InputStream in=cr.openInputStream(u)){
                    if(!Arrays.equals(bytes,Jobs.read(in)))throw new IOException("Файл записан с ошибкой");
                }
                return true;
            },ok->a.toast("Файл .torrent сохранён и проверен"));
        }
    }
    void pieces(Engine engine,Selection files,int page){
        int start=page*64,count=(int)(1+(files.total-1)/files.block);
        a.task(()->{
            String[] rows=new String[Math.min(64,count-start)];
            for(int i=0;i<rows.length;i++){
                int piece=start+i;
                rows[i]="№ "+(piece+1)+" • "+(engine.ready(piece)?"Проверено":engine.damaged.contains(piece)?"Повреждено • ожидает повтора":"Не проверено");
            }
            return rows;
        },rows->{
            AlertDialog.Builder dialog=new ru.tools.FieldDialog(a).setTitle("Карта частей • всего "+count)
                .setItems(rows,(d,i)->{
                    long begin=(long)(start+i)*files.block,end=Math.min(files.total,begin+files.block);
                    StringBuilder detail=new StringBuilder("Смещения • "+begin+" – "+(end-1)+" Б");
                    for(Selection.Part part:files.rows)if(part.offset<end&&part.offset+part.size>begin)
                        detail.append("\n").append(part.name);
                    new ru.tools.FieldDialog(a).setTitle(rows[i]).setMessage(detail)
                        .setPositiveButton("К карте",(dlg,k)->pieces(engine,files,page)).show();
                }).setNegativeButton("Закрыть",null);
            if(page>0)dialog.setNeutralButton("Назад",(d,k)->pieces(engine,files,page-1));
            if(start+64<count)dialog.setPositiveButton("Далее",(d,k)->pieces(engine,files,page+1));
            dialog.show();
        });
    }
    void detail(Jobs.Item job){
        LinearLayout g=form();Transfer.Live l=Transfer.status(job.id);
        ru.tools.Fields.detail(g,"Название",job.name);
        ru.tools.Fields.detail(g,"Состояние",l!=null?l.info:job.note);a.gap(g,12);
        if(l!=null){
            g.addView(ru.tools.Fields.heading(a,"Передача"));
            ru.tools.Fields.detail(g,"Пиры",String.valueOf(l.peers));
            ru.tools.Fields.detail(g,"Сиды",String.valueOf(l.seeds));
            ru.tools.Fields.detail(g,"Части",String.valueOf(l.parts));
            ru.tools.Fields.detail(g,"Загрузка",Torrents.size(l.rate)+"/с");
            ru.tools.Fields.detail(g,"Отдача",Torrents.size(l.up)+"/с");
            ru.tools.Fields.detail(g,"Осталось",Rules.eta(l.total-l.have,l.average));
            ru.tools.Fields.detail(g,"Трекеры",l.trackers);
            Engine session=l.engine;Selection layout=session==null?null:session.layout;
            if(layout!=null)g.addView(a.button("Карта частей",false,()->pieces(session,layout,0)));
            if(layout!=null&&!job.done){
                ArrayList<Selection.Part> videos=new ArrayList<>();
                for(Selection.Part file:layout.rows)if(file.video()&&Selection.wanted(job.mask,file.index))videos.add(file);
                if(!videos.isEmpty()){
                    g.addView(a.button("Смотреть во время загрузки",true,()->{
                        String[] titles=new String[videos.size()];for(int i=0;i<titles.length;i++)titles[i]=videos.get(i).name;
                        new ru.tools.FieldDialog(a).setTitle("Выберите видео").setItems(titles,(d,i)->
                            a.startActivity(new Intent(a,Watch.class).putExtra("id",job.id).putExtra("index",videos.get(i).index))).show();
                    }));a.gap(g,14);
                }
            }
        }
        ru.tools.Fields.detail(g,"Трафик раздачи",MobileBudget.report(p,job.id));
        g.addView(ru.tools.Fields.heading(a,"Хранение"));
        if(job.done&&job.metadata&&!job.needsCopy()&&l==null)
            g.addView(a.button("Перенести на накопитель",false,()->new TorrentFiles(a).relocate(job)));
        if(!job.volume.isEmpty())ru.tools.Fields.detail(g,"Папка раздачи",job.volume+"/"+job.id);
        ru.tools.Fields.detail(g,"Папка копии",treeName(job.destination));
        ru.tools.Fields.detail(g,"Хеш",job.id);
        AlertDialog.Builder b=new ru.tools.FieldDialog(a).setTitle("Сведения о передаче").setView(scroll(g)).setNegativeButton("Закрыть",null);
        if(l==null){
            b.setNeutralButton("Убрать",(d,k)->a.forget(job));
            if(job.done&&job.metadata&&!job.needsCopy())b.setPositiveButton("Раздавать",(d,k)->new ru.tools.FieldDialog(a).setTitle("Начать раздачу?")
                .setMessage("Участники увидят ваш IP-адрес. Раздачу можно остановить в карточке передачи.")
                .setPositiveButton("Начать",(x,y)->a.start(job.id,Transfer.SEED)).setNegativeButton("Отмена",null).show());
        }
        b.show();
    }
    void servers(){
        new ru.tools.FieldDialog(a).setTitle("Удалённое управление")
            .setItems(new String[]{"qBittorrent  ·  ПК или NAS","Transmission  ·  ПК или NAS","Подключиться к «Атласу»","Открыть доступ к очереди телефона"},(d,i)->{
                if(i<2)login(i==0);else if(i==2)Nearby.join(this);else Nearby.host(this);
            }).show();
    }
    void login(boolean qb){
        LinearLayout g=form();
        note(g,"Укажите HTTPS-адрес веб-интерфейса с сертификатом, которому доверяет Android. Можно использовать частную сеть или VPN. Данные входа действуют только для текущего подключения.");
        EditText addr=edit(g,"Адрес сервера","","https://nas.example.org:8443",17);
        EditText user=edit(g,"Пользователь","","Имя",1);
        EditText pass=edit(g,"Пароль","","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new ru.tools.FieldDialog(a).setTitle(qb?"qBittorrent":"Transmission").setView(scroll(g)).setNegativeButton("Отмена",null)
            .setPositiveButton("Подключить",(d,i)->{
                String url=val(addr),id=val(user),password=pass.getText().toString();pass.setText("");
                a.task(()->{
                    Remote r=new Remote(url,qb,id,password);List<Remote.Row> rows=r.list();
                    String capabilities=r.capabilities();
                    return (Runnable)()->new ru.tools.FieldDialog(a).setTitle("Сервер • "+r.title()).setMessage("Файлы хранятся на сервере.\n"+capabilities+"\nУдаление данных и изменение настроек сервера из приложения недоступны.")
                        .setPositiveButton("К очереди",(d2,k2)->panel(r,rows)).show();
                },Runnable::run);
            }).show();
    }
    interface Connection {
        String title();
        List<Remote.Row> list()throws Exception;
        void toggle(Remote.Row row,boolean resume)throws Exception;
    }
    void panel(Connection r,List<Remote.Row> rows){
        String[] labels=new String[rows.size()];
        for(int i=0;i<labels.length;i++)labels[i]=rows.get(i).toString();
        AlertDialog.Builder dialog=new ru.tools.FieldDialog(a).setTitle("Удалённая очередь • "+r.title()+"  ·  "+rows.size());
        if(rows.isEmpty())dialog.setMessage("Очередь пуста");
        else dialog.setItems(labels,(d,i)->{
            Remote.Row row=rows.get(i);
            new ru.tools.FieldDialog(a).setTitle(row.name).setMessage(row.progress+"%   •   "+row.state)
                .setPositiveButton("Старт",(x,k)->update(r,()->r.toggle(row,true)))
                .setNegativeButton("Пауза",(x,k)->update(r,()->r.toggle(row,false)))
                .setNeutralButton("Назад",(x,k)->panel(r,rows)).setOnCancelListener(x->panel(r,rows)).show();
        });
        if(r instanceof Remote)dialog.setNeutralButton("Magnet",(d,k)->{
            LinearLayout g=form();EditText link=edit(g,"Добавить на сервер","","magnet:?",17);
            new ru.tools.FieldDialog(a).setTitle(r.title()).setView(scroll(g))
                .setPositiveButton("Отправить",(x,n)->{String m=val(link);update(r,()->((Remote)r).submit(m));})
                .setNegativeButton("Назад",(x,n)->panel(r,rows)).show();
        });
        dialog.setPositiveButton("Обновить",(d,k)->update(r,()->{})).setNegativeButton("Выйти",null).show();
    }
    void update(Connection r,Save op){
        a.task(()->{op.apply();return r.list();},rows->panel(r,rows));
    }
}
