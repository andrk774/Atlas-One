package ru.fraza.translate;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.speech.RecognizerIntent;
import android.speech.tts.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONArray;
import ru.atlas.one.OnePalette;
import ru.fraza.CardBridge46;
import ru.tools.FieldDialog;
import static ru.fraza.translate.Engine46.*;

public final class TranslatorActivity extends Activity {
    private static final int TALK=146;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final ExecutorService modelIo=Executors.newSingleThreadExecutor();
    private Future<?> job;
    private OnePalette c;
    private SharedPreferences store;
    private LinearLayout body,head;
    private ScrollView scroll;
    private EditText input,result;
    private TextView fromButton,toButton,provider,status,modeText,swap,perform,approve,topMic,bottomMic;
    private String from,to,choice,lastSource="",speechFrom="",speechTo="";
    private String video="",book="";
    private int paragraph,chapter,serial,screen;
    private long ms;
    private boolean returnText,batch,busy,internal,dialogReverse,slow;
    private String mainText="",translated="";
    private ArrayList<String> originals,outputs;
    private TextToSpeech synth;
    private boolean synthReady;
    private Packages46 packages;
    private Set<String> have=new HashSet<>();
    private static Intent intent(Activity a,String text){
        return new Intent(a,TranslatorActivity.class).putExtra("text",text);
    }
    public static void open(Activity a,String text,String origin,long ms,String book,int paragraph,int chapter){
        a.startActivity(intent(a,text).putExtra("video",origin).putExtra("ms",ms).putExtra("book",book)
                .putExtra("paragraph",paragraph).putExtra("chapter",chapter));
    }
    @SuppressWarnings("deprecation")
    public static void request(Activity a,String text,int requestCode){
        a.startActivityForResult(intent(a,text).putExtra("return",true),requestCode);
    }
    @SuppressWarnings("deprecation")
    public static void requestBatch(Activity a,ArrayList<String> rows,int requestCode){
        a.startActivityForResult(intent(a,"").putStringArrayListExtra("rows",rows),requestCode);
    }
    private String extra(String key){String s=getIntent().getStringExtra(key);return s==null?"":s;}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        c=new OnePalette(this);c.apply(this);store=prefs(this);
        originals=getIntent().getStringArrayListExtra("rows");batch=originals!=null;
        returnText=getIntent().getBooleanExtra("return",false);
        if(batch&&!validRows(originals)){toast("До 100 строк, 3 500 знаков в каждой, суммарно до 16 000");finish();return;}
        mainText=batch?String.join("\n",originals):extra("text");
        if(!batch&&mainText.length()>3500){toast("Выберите фрагмент до 3 500 знаков");finish();return;}
        video=extra("video");ms=getIntent().getLongExtra("ms",0);book=extra("book");
        paragraph=getIntent().getIntExtra("paragraph",0);chapter=getIntent().getIntExtra("chapter",0);
        from=store.getString("from","en");to=store.getString("to","ru");choice=store.getString("engine",AUTO);
        Offline47.languages(this);
        if(!choice.equals(AUTO)&&!choice.equals(LOCAL)&&!choice.equals(Offline47.ID)&&!choice.equals(Neural48.ID)&&!Cloud46.providers(this).contains(choice))choice=AUTO;
        if(saved!=null&&!batch){mainText=saved.getString("input",mainText);translated=saved.getString("result","");lastSource=saved.getString("last","");}
        if(saved!=null&&!batch){
            screen=saved.getInt("screen");dialogReverse=saved.getBoolean("reverse");
            speechFrom=saved.getString("speechFrom","");speechTo=saved.getString("speechTo","");
            if(saved.getBoolean("detached"))detach();from=saved.getString("from",from);to=saved.getString("to",to);
        }
        packages=new Packages46(this,modelIo,this::refreshPackages);
        LinearLayout root=box(false);root.setBackgroundColor(c.window);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
            Rect r=ru.tools.SystemBars.edges(i);v.setPadding(r.left,r.top,r.right,r.bottom);return i;});
        head=box(true);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(dp(6),dp(6),dp(8),dp(4));root.addView(head);
        TextView back=action("‹",this::finish);back.setTextSize(29);back.setContentDescription("Назад");head.addView(back);
        weight(head,text("Переводчик",21,c.ink,true));
        TextView help=action("?",this::help);help.setContentDescription("Помощь");head.addView(help);
        scroll=new ScrollView(this);
        FrameLayout frame=new FrameLayout(this);
        body=box(false);body.setPadding(dp(14),dp(2),dp(14),dp(32));
        frame.addView(body,new FrameLayout.LayoutParams(Math.min(dp(780),getResources().getDisplayMetrics().widthPixels),-2,Gravity.CENTER_HORIZONTAL));
        scroll.addView(frame);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);draw();refreshPackages();
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(body!=null){
            ViewGroup.LayoutParams p=body.getLayoutParams();
            p.width=Math.min(dp(780),getResources().getDisplayMetrics().widthPixels);
            body.setLayoutParams(p);
        }
    }
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private static LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w,h);}
    private void weight(LinearLayout row,View item){row.addView(item,new LinearLayout.LayoutParams(0,-2,1));}
    private LinearLayout box(boolean horizontal){
        LinearLayout row=new LinearLayout(this);row.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);return row;
    }
    private LinearLayout row(LinearLayout parent){
        LinearLayout line=box(true);line.setGravity(Gravity.CENTER_VERTICAL);parent.addView(line,lp(-1,-2));return line;
    }
    private GradientDrawable bg(int tint,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(tint);d.setCornerRadius(dp(radius));return d;
    }
    private LinearLayout card(){
        LinearLayout area=box(false);area.setPadding(dp(15),dp(10),dp(15),dp(11));area.setBackground(bg(c.card,21));
        LinearLayout.LayoutParams p=lp(-1,-2);p.topMargin=dp(10);body.addView(area,p);return area;
    }
    private TextView text(String s,int sp,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(sp);v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(0,dp(3),0,dp(3));v.setLineSpacing(0,1.06f);return v;
    }
    private TextView action(String name,Runnable run){
        TextView b=text(name,14,c.accent,true);b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));b.setMinWidth(dp(48));b.setPadding(dp(7),dp(5),dp(7),dp(5));
        b.setFocusable(true);b.setOnClickListener(v->run.run());
        android.util.TypedValue v=new android.util.TypedValue();
        if(getTheme().resolveAttribute(android.R.attr.selectableItemBackground,v,true)&&v.resourceId!=0)b.setForeground(getDrawable(v.resourceId));
        return b;
    }
    private TextView primary(String label,Runnable run){
        TextView b=action(label,run);b.setTextSize(16);b.setBackground(bg(c.accent,16));b.setTextColor(OnePalette.foreground(c.accent));
        LinearLayout.LayoutParams p=lp(-1,-2);p.topMargin=dp(10);body.addView(b,p);return b;
    }
    private EditText field(String hint,String s){
        EditText v=new EditText(this);v.setHint(hint);v.setTextColor(c.ink);v.setHintTextColor(c.muted);
        v.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        v.setFilters(new InputFilter[]{new InputFilter.LengthFilter(60000)});
        v.setTextSize(19);v.setMinLines(2);v.setMaxLines(6);v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        v.setBackground(null);v.setPadding(0,dp(7),0,dp(5));v.setGravity(Gravity.START|Gravity.TOP);v.setText(s);
        v.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);v.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        v.setSaveEnabled(false);return v;
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void info(String title,String s){new FieldDialog(this).setTitle(title).setMessage(s).setPositiveButton("Понятно",null).show();}
    private void note(String s){if(status!=null)status.setText(s);}
    private void help(){
        info("Перевод и данные","«Нейроперевод офлайн» переводит новые предложения на телефоне. При выборе этого движка текст остаётся на устройстве. Список языков и ограничений есть в меню «Языки офлайн». Модели могут ошибаться, особенно при переводе через английский. Проверяйте важные сведения.\n\nВстроенный словарь работает сразу. У каждого языка свой набор слов и готовых фраз. Подсказки для пары откроются в «Языки офлайн». Словарь использует английские соответствия. В дословном переводе порядок слов сохраняется, незнакомые фрагменты остаются в оригинале.\n\n"+
            "Модели NLLB и OPUS в полной сборке работают без загрузок. В режиме «На устройстве» также используются уже установленные модели ML Kit. Сначала учитываются ваши личные термины.\n\n"+
            "После личного глоссария автовыбор сначала проверяет встроенную нейросеть. Если настроен внешний сервис, он может быть предложен для новой фразы. Перед отправкой потребуется подтверждение.\n\n"+
            "Для микрофона используется системное распознавание. Его собственные условия обработки голоса зависят от устройства. В «Ещё» доступны модели, сервисы и личные термины.");
    }
    private void draw(){
        body.removeAllViews();status=null;approve=null;result=null;input=null;topMic=bottomMic=null;provider=null;
        LinearLayout nav=row(body);nav.setBackground(bg(c.card,17));nav.setPadding(dp(4),dp(4),dp(4),dp(4));
        String[] pages={batch?"Фрагменты":"Текст","Диалог","Ещё"};
        for(int i=0;i<3;i++){
            if(i==1&&(batch||returnText))continue;
            int index=i;
            TextView tab=action(pages[i],()->{
                if(screen==index)return;
                cancel();stopAudio();screen=index;dialogReverse=false;draw();scroll.scrollTo(0,0);
            });
            if(index==screen){tab.setBackground(bg(c.edge,14));tab.setSelected(true);}else tab.setTextColor(c.muted);
            weight(nav,tab);
        }
        if(screen==2){tools();return;}
        LinearLayout linguas=row(body);linguas.setPadding(0,dp(7),0,0);
        fromButton=action(name(from)+"  ▾",()->chooseLanguage(true));toButton=action(name(to)+"  ▾",()->chooseLanguage(false));
        swap=action("⇄",this::swap);swap.setTextSize(24);swap.setContentDescription("Поменять языки местами");
        weight(linguas,fromButton);linguas.addView(swap);weight(linguas,toButton);
        LinearLayout start=card();LinearLayout top=row(start);
        modeText=text(batch?originals.size()+" фрагм.":name(from),14,c.muted,true);weight(top,modeText);
        if(!batch)top.addView(action("Очистить",()->{cancel();detach();input.setText("");clearResult();}));
        input=field("Введите текст",mainText);
        script(input,from);
        if(batch){input.setKeyListener(null);input.setTextIsSelectable(true);}
        start.addView(input,lp(-1,-2));
        if(!batch){
            LinearLayout icons=row(start);
            topMic=action(screen==1?"Говорить · "+from:"Микрофон",()->listen(false));weight(icons,topMic);
            weight(icons,action("Прочитать",()->speak(input.getText().toString(),from.equals(AUTO)?lastSource:from)));
            if(screen==0&&!returnText)weight(icons,action("Фото",()->Photo46.open(this)));
        }
        perform=primary("Перевести",()->{if(busy)cancel();else translate(false);});
        LinearLayout finish=card();LinearLayout bottomTitle=row(finish);
        weight(bottomTitle,text(name(to),14,c.accent,true));
        bottomTitle.addView(action("Копировать",()->{
            if(!translated.trim().isEmpty()){
                ClipData clip=ClipData.newPlainText("Перевод",translated);getSystemService(android.content.ClipboardManager.class).setPrimaryClip(clip);toast("Скопировано");
            }else toast("Сначала переведите текст");
        }));
        result=field("Здесь появится перевод",translated);result.setTextColor(c.accent);
        script(result,to);
        if(batch){result.setKeyListener(null);result.setTextIsSelectable(true);}
        if(screen==1)result.setRotation(180);
        finish.addView(result,lp(-1,-2));
        if(!batch){
            LinearLayout controls=row(finish);
            if(screen==1){bottomMic=action("Говорить",()->listen(true));bottomMic.setContentDescription("Говорить · "+name(to));weight(controls,bottomMic);}
            weight(controls,action("Прочитать",()->speak(translated,to)));
            TextView speed=action(slow?"0,7×":"1×",()->{});
            speed.setContentDescription("Скорость озвучивания");
            speed.setOnClickListener(v->{slow=!slow;speed.setText(slow?"0,7×":"1×");});controls.addView(speed);
            weight(controls,action("Стоп",this::stopAudio));
        }
        status=text("",14,c.muted,false);status.setPadding(dp(5),dp(9),dp(5),dp(3));body.addView(status);
        provider=action(title(choice)+"  ▾",this::engines);provider.setBackground(bg(c.card,15));body.addView(provider,lp(-1,-2));
        if(batch||returnText){
            approve=primary(batch?"Применить переводы":"Использовать перевод",this::accept);
            enableApply();
        }else{
            LinearLayout quick=row(body);
            weight(quick,action("В карточки",this::saveCard));
            weight(quick,action("Языки офлайн",this::offline));
        }
        if(!batch){
            observe(input,()->{
                if(internal)return;
                cancel();mainText=input.getText().toString();clearResult();statusLine();
            });
            observe(result,()->{
                if(!internal){if(busy)cancel();translated=result.getText().toString();outputs=null;enableApply();}
            });
        }
        statusLine();
    }
    private static void observe(EditText v,Runnable run){
        v.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence x,int a,int b,int c){}
            public void onTextChanged(CharSequence x,int a,int b,int c){}
            public void afterTextChanged(Editable e){run.run();}
        });
    }
    private void enableApply(){
        if(approve!=null){
            boolean ready=!busy&&(batch?outputs!=null:!translated.trim().isEmpty());
            approve.setEnabled(ready);approve.setAlpha(ready?1:.45f);
        }
    }
    private void clearResult(){
        internal=true;translated="";outputs=null;lastSource="";
        if(result!=null)result.setText("");internal=false;enableApply();
    }
    private void detach(){video="";book="";ms=0;paragraph=chapter=0;}
    private void statusLine(){
        if(screen==2||busy)return;
        if(from.equals(AUTO)){note("Для определения языка введите фразу.");return;}
        if(choice.equals(AUTO)&&Neural48.manual(this,from,to)&&Offline47.available(this,from,to)){
            note("●  Словарь · Для эксперимента выберите «Нейроперевод офлайн»");
        }else if((choice.equals(AUTO)||choice.equals(Neural48.ID))&&Neural48.available(this,from,to)){
            String first=choice.equals(AUTO)&&Neural48.opus(this,from,to)&&Offline47.available(this,from,to)
                    ?"Готовая фраза или ":"";
            note("●  "+first+Neural48.label(from,to)+"  ·  без загрузок");
        }else if(choice.equals(Neural48.ID))note(Neural48.unavailable(this,from,to));
        else if(choice.equals(AUTO)||choice.equals(LOCAL)||choice.equals(Offline47.ID)){
            if(!choice.equals(Offline47.ID)&&have.containsAll(Arrays.asList(from,to)))note("●  Google ML Kit  ·  на устройстве");
            else if(Offline47.available(this,from,to))note("●  Встроенный словарь  ·  без загрузки");
            else note("Для этой пары нужен совместимый сервис или глоссарий.");
        }else note("Сеть только после подтверждения отправки.");
    }
    private void script(TextView v,String tag){
        if(tag.equals("tlh-Piqd"))try{
            v.setTypeface(Typeface.createFromAsset(getAssets(),"language/atlas-piqd.otf"));
        }catch(RuntimeException missing){note("Шрифт письма пикад недоступен");}
    }
    private void offline(){
        if(busy){toast("Дождитесь перевода или отмените его");return;}
        String source=from.equals(AUTO)?lastSource:from;
        List<String> items=new ArrayList<>();
        items.add("Включить встроенный словарь\nБез скачивания и обращения к сервисам");
        items.add("Примеры для пары  ·  "+(source.isEmpty()?"?":source)+" → "+to);
        items.add("Все словари в APK  ·  "+Offline47.languages(this).size());
        items.add("Источники и лицензии");
        items.add("Нейроперевод офлайн\n"+(Neural48.present(this)?"Включить · без загрузок":"Нужна полная сборка"));
        items.add("Языки нейроперевода и ограничения");
        items.add("OPUS · экспериментально\nВыбрать язык и перевести без сети");
        if(Neural48.hasMad(this))items.add("MADLAD · экспериментально\nВыбрать язык в сборке Full");
        new FieldDialog(this).setTitle("Языки офлайн").setItems(items.toArray(new String[0]),(d,i)->{
            if(i==0){
                choice=Offline47.ID;store.edit().putString("engine",choice).apply();screen=0;draw();
                toast("Встроенный словарь включён");
            }else if(i==1){
                if(source.isEmpty()){toast("Сначала выберите исходный язык");return;}
                examples(source,to);
            }else if(i==2){
                Map<String,Offline47.Language> all=Offline47.languages(this);
                List<String> codes=new ArrayList<>(all.keySet());
                codes.sort(Comparator.comparing(Engine46::name));
                String[] labels=new String[codes.size()];
                for(int k=0;k<codes.size();k++){
                    Offline47.Language lang=all.get(codes.get(k));
                    labels[k]=lang.name+" · "+lang.tag+"\nСлов и фраз с английским · "+lang.count;
                }
                new FieldDialog(this).setTitle("Словари в APK").setItems(labels,(v,k)->{
                    String dest=codes.get(k);
                    if(dest.equals(from)){toast("Этот язык уже выбран как исходный");return;}
                    to=dest;choice=Offline47.ID;store.edit().putString("engine",choice).apply();
                    persistLanguages();clearResult();stopAudio();screen=0;draw();
                }).show();
            }else if(i==3)credits();
            else if(i==4){
                if(!Neural48.present(this)){toast("В этой сборке нет моделей");return;}
                choice=Neural48.ID;store.edit().putString("engine",choice).apply();
                clearResult();screen=0;draw();
            }else if(i==5)neuralLanguages();
            else chooseExperiment(i==6);
        }).setNegativeButton("Закрыть",null).show();
    }
    private void chooseExperiment(boolean opus){
        if(!Neural48.present(this)){toast("В этой сборке нет моделей");return;}
        List<Neural48.Language> options=new ArrayList<>();
        Map<String,Neural48.Language> catalog=Neural48.languages(this);
        for(Neural48.Language a:catalog.values())if(opus?a.isOpus():a.isMad())options.add(a);
        options.sort(Comparator.comparing(a->name(a.code)));
        String[] labels=new String[options.size()];
        for(int i=0;i<labels.length;i++){
            Neural48.Language a=options.get(i);
            labels[i]=name(a.code)+" · "+a.code+"\n"+a.engine()+" · "+a.key();
        }
        new FieldDialog(this).setTitle((opus?"OPUS":"MADLAD")+" · "+labels.length)
            .setItems(labels,(dialog,i)->{
                Neural48.Language a=options.get(i);
                String source=Neural48.route(catalog.get(from),a)?from:"en";
                String dest=Neural48.route(a,catalog.get(to))?to:"en";
                new FieldDialog(this).setTitle(name(a.code))
                    .setMessage(a.description+"\n\nПеревод экспериментальный. Если оба языка отличаются от английского, перевод идёт через него. Проверяйте результат.")
                    .setPositiveButton(source+" → "+a.code,(v,j)->experiment(source,a.code))
                    .setNeutralButton(a.code+" → "+dest,(v,j)->experiment(a.code,dest))
                    .setNegativeButton("Отмена",null).show();
            }).setNegativeButton("Закрыть",null).show();
    }
    private void experiment(String source,String dest){
        if(busy)return;
        stopAudio();detach();from=source;to=dest;choice=Neural48.ID;
        store.edit().putString("engine",choice).apply();
        persistLanguages();clearResult();screen=0;draw();
    }
    private void neuralLanguages(){
        List<Neural48.Language> languages=new ArrayList<>(Neural48.languages(this).values());
        languages.sort(Comparator.comparing(a->name(a.code)));
        String[] labels=new String[languages.size()];
        int total=0;
        for(int i=0;i<labels.length;i++){
            Neural48.Language a=languages.get(i);
            if(a.supported())total++;
            String engine=!a.supported()?"Только словарь":a.engine()+(a.experimental()?" · экспериментально":"");
            labels[i]=name(a.code)+" · "+a.code+"\n"+engine;
        }
        new FieldDialog(this).setTitle("Нейроперевод · "+total+" из "+labels.length).setItems(labels,(dialog,i)->{
            Neural48.Language a=languages.get(i);
            String details=a.description+(a.experimental()?"\nВ парах без английского перевод идёт через него. Возможна потеря смысла.":"");
            if(a.supported())details+="\nМетка модели · "+a.key();
            info(name(a.code),details);
        }).setNegativeButton("Закрыть",null).show();
    }
    private void credits(){
        try(java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(
                getAssets().open("licenses/offline47.txt"),java.nio.charset.StandardCharsets.UTF_8))){
            StringBuilder out=new StringBuilder();String line;
            while((line=reader.readLine())!=null)out.append(line).append('\n');
            try(java.io.BufferedReader license=new java.io.BufferedReader(new java.io.InputStreamReader(
                    getAssets().open("licenses/neural48.txt"),java.nio.charset.StandardCharsets.UTF_8))){
                StringBuilder neural=new StringBuilder();
                while((line=license.readLine())!=null)neural.append(line).append('\n');
                info("Модели и словари",neural+"\n"+out);
            }
        }catch(java.io.IOException missing){toast("Описание недоступно");}
    }
    private void examples(String source,String dest){
        int token=++serial;updateBusy(true);
        job=io.submit(()->{
            try{
                Offline47.Pair dict=Offline47.load(this,source,dest);
                ArrayList<Offline47.Entry> rows=new ArrayList<>();
                ArrayList<String> labels=new ArrayList<>();
                for(Offline47.Entry entry:dict.entries.values()){
                    rows.add(entry);labels.add(entry.original+"\n"+entry.meaning);
                    if(rows.size()==300)break;
                }
                runOnUiThread(()->{
                    if(!live(token))return;
                    updateBusy(false);
                    new FieldDialog(this).setTitle(source+" → "+dest+" · примеры").setItems(labels.toArray(new String[0]),(dialog,k)->{
                        if(batch||returnText)return;
                        Runnable insert=()->{
                            detach();stopAudio();screen=0;from=source;to=dest;persistLanguages();
                            mainText=rows.get(k).original;translated=rows.get(k).meaning;lastSource=source;draw();
                            note("Встроенный словарь  ·  пример");
                        };
                        if(mainText.isEmpty()&&translated.isEmpty())insert.run();
                        else new FieldDialog(this).setTitle("Заменить текст примером?").setNegativeButton("Отмена",null)
                            .setPositiveButton("Заменить",(d,i)->insert.run()).show();
                    }).setNegativeButton("Закрыть",null).show();
                });
            }catch(Exception ex){failed(token,ex);}
        });
    }
    private void refreshPackages(){
        if(isFinishing()||isDestroyed())return;
        modelIo.execute(()->{try{
            Set<String> available=installed();
            runOnUiThread(()->{if(isDestroyed())return;have=available;if(translated.isEmpty())statusLine();});
        }catch(Exception|LinkageError ignored){}});
    }
    private void tools(){
        LinearLayout l=card();
        l.addView(text("Языки и перевод",18,c.ink,true));
        if(Neural48.present(this))l.addView(text("Нейроперевод включён в APK · " +Neural48.size(this)+". NLLB предназначена для некоммерческих исследований.",14,c.muted,false));
        l.addView(text("Сразу после установки доступны словари для "+Offline47.languages(this).size()+" языковых кодов. Объём словаря зависит от пары.",14,c.muted,false));
        l.addView(action("Языки офлайн",this::offline));
        l.addView(action("Дополнительно · модели ML Kit",()->packages.list(from,to)));
        l.addView(action("Движок · "+title(choice),this::engines));
        l.addView(action("Настроить сервисы",this::services));
        l.addView(action("Мой глоссарий",this::terms));
        if(!batch&&!returnText){
            LinearLayout files=card();
            files.addView(text("Работа с файлами",18,c.ink,true));
            files.addView(action("Фото, скриншот или PDF",()->Photo46.open(this)));
            files.addView(action("Субтитры SRT",()->Subtitles46.open(this)));
            LinearLayout history=card();
            history.addView(text("История на телефоне",18,c.ink,true));
            Switch keep=new Switch(this);keep.setTextColor(c.ink);keep.setMinHeight(dp(48));keep.setText("Сохранять переводы");
            keep.setChecked(store.getBoolean("remember",false));
            keep.setOnCheckedChangeListener((v,checked)->store.edit().putBoolean("remember",checked).apply());
            history.addView(keep);history.addView(text("До 30 текстов. Файлы и пакетные задания сюда не попадают.",14,c.muted,false));
            history.addView(action("Открыть историю",this::history));
            history.addView(action("Очистить историю",()->new FieldDialog(this).setTitle("Удалить историю?")
                .setMessage("Карточки и глоссарий сохранятся.").setNegativeButton("Отмена",null)
                .setPositiveButton("Удалить",(d,i)->{store.edit().remove("history").apply();toast("История очищена");}).show()));
            LinearLayout tests=card();
            tests.addView(text("Сравнение движков",18,c.ink,true));
            tests.addView(text("Одна и та же подборка, время перевода и PSS процесса. Сеть только с отдельного согласия.",14,c.muted,false));
            tests.addView(action("Проверить на этом устройстве",this::benchmark));
        }
    }
    private JSONArray saved(){
        try{return new JSONArray(store.getString("history","[]"));}catch(Exception bad){return new JSONArray();}
    }
    private void remember(){
        if(batch||returnText||!video.isEmpty()||!book.isEmpty()||!store.getBoolean("remember",false))return;
        JSONArray old=saved(),next=new JSONArray().put(new JSONArray().put(lastSource).put(to).put(mainText).put(translated));
        for(int i=0;i<old.length()&&next.length()<30;i++){
            JSONArray row=old.optJSONArray(i);
            if(row!=null&&!(mainText.equals(row.optString(2))&&to.equals(row.optString(1))&&lastSource.equals(row.optString(0))))next.put(row);
        }
        store.edit().putString("history",next.toString()).apply();
    }
    private void history(){
        JSONArray all=saved();String[] names=new String[all.length()];
        if(names.length==0){toast("История пуста");return;}
        for(int i=0;i<names.length;i++){JSONArray pair=all.optJSONArray(i);names[i]=pair==null?"—":pair.optString(2)+"\n"+pair.optString(3);}
        new FieldDialog(this).setTitle("История").setItems(names,(d,i)->{
            JSONArray item=all.optJSONArray(i);if(item==null)return;
            detach();from=item.optString(0);to=item.optString(1);mainText=item.optString(2);translated=item.optString(3);
            lastSource=from;screen=0;draw();note("Сохранённый перевод");
        }).show();
    }
    private void terms(){
        if(from.equals(AUTO)){info("Выберите язык","Укажите исходный язык вместо автоматического определения.");return;}
        Glossary g=new Glossary(this,from,to);
        ArrayList<String> entries=new ArrayList<>(g.entries.keySet());
        List<String> labels=new ArrayList<>();labels.add("＋  Добавить термин");
        for(String s:entries)labels.add(s+" → "+g.entries.get(s));
        new FieldDialog(this).setTitle("Термины · "+from+" → "+to).setItems(labels.toArray(new String[0]),(d,i)->{
            String old=i==0?"":entries.get(i-1);
            LinearLayout wrap=box(false);EditText first=field("Имя или выражение",old);
            EditText second=field("Перевод",g.entries.getOrDefault(old,""));
            wrap.addView(first);wrap.addView(second);
            FieldDialog editor=new FieldDialog(this).setTitle("Точное написание").setView(wrap);
            editor.setPositiveButton("Сохранить",(v,n)->{
                String a=first.getText().toString().trim(),b=second.getText().toString().trim();
                if(a.isEmpty()||b.isEmpty()||a.length()>100||b.length()>150||a.contains("ATX46")||b.contains("ATX46")||
                        old.isEmpty()&&!g.entries.containsKey(a)&&g.entries.size()>=100){toast("До 100 терминов. Заполните оба поля короткими фразами.");return;}
                if(!a.equals(old)&&g.entries.containsKey(a)){toast("Этот термин уже есть");return;}
                g.entries.remove(old);g.entries.put(a,b);g.store(this);toast("Термин сохранён");
            });
            if(i>0)editor.setNeutralButton("Удалить",(x,n)->{g.entries.remove(old);g.store(this);toast("Термин удалён");});
            editor.setNegativeButton("Отмена",null).show();
        }).setNegativeButton("Закрыть",null).show();
    }
    private void engines(){
        List<String> ids=new ArrayList<>(Arrays.asList(AUTO,Offline47.ID,LOCAL,Neural48.ID));ids.addAll(Cloud46.providers(this));
        String[] items=new String[ids.size()+1];
        for(int i=0;i<ids.size();i++){
            String id=ids.get(i);
            items[i]=(id.equals(choice)?"✓  ":"")+title(id)+(i==0?" · сначала локально":i==1?" · без загрузки":i==2?" · ML Kit и словарь":i==3?(Neural48.present(this)?" · в APK":" · нет моделей"):
                    from.equals(AUTO)||Cloud46.supports(this,id,from,to)?"":" · нет пары");
        }
        items[items.length-1]="Настроить сервисы";
        new FieldDialog(this).setTitle("Движок перевода").setItems(items,(d,i)->{
            if(i==ids.size()){services();return;}
            cancel();clearResult();choice=ids.get(i);store.edit().putString("engine",choice).apply();draw();
        }).show();
    }
    private void services(){
        cancel();
        Cloud46.settings(this,()->{
            if(isDestroyed()||isFinishing())return;
            if(!choice.equals(LOCAL)&&!choice.equals(Offline47.ID)&&!choice.equals(AUTO)&&!choice.equals(Neural48.ID)&&!Cloud46.providers(this).contains(choice)){
                choice=LOCAL;store.edit().putString("engine",choice).apply();
            }
            draw();
        });
    }
    private void chooseLanguage(boolean source){
        List<String> codes=languages(this);
        if(source&&screen!=1)codes.add(0,AUTO);
        Map<String,Offline47.Language> built=Offline47.languages(this);
        List<String> text=new ArrayList<>();
        for(String id:codes){
            String status=id.equals(AUTO)?"":built.containsKey(id)?"  ·  словарь в APK"+(have.contains(id)&&!"en".equals(id)?" + ML Kit":""):"  ·  сервис";
            Neural48.Language mode=Neural48.languages(this).get(id);
            if(mode!=null&&mode.supported()&&Neural48.present(this))status="  ·  "+mode.engine()+(mode.experimental()?" • эксперимент":"")+status;
            text.add(id.equals(AUTO)?"Определить по тексту":name(id)+"  ·  "+id+status+(ocrSupported(id)?"  ·  OCR":""));
        }
        new FieldDialog(this).setTitle(source?"Исходный язык":"Язык перевода").setItems(text.toArray(new String[0]),(d,i)->{
            String id=codes.get(i);
            if(id.equals(source?from:to))return;
            if(id.equals(source?to:from)){swap();return;}
            cancel();stopAudio();
            if(source)from=id;else to=id;
            clearResult();persistLanguages();draw();
        }).setNegativeButton("Закрыть",null).show();
    }
    static boolean ocrSupported(String tag){
        Locale locale=Locale.forLanguageTag(tag);
        if("zh".equals(locale.getLanguage()))return true;
        try{return OcrModel46.INDEX.containsKey(locale.getISO3Language());}
        catch(MissingResourceException unknown){return false;}
    }
    private void persistLanguages(){store.edit().putString("from",from).putString("to",to).apply();}
    private void swap(){
        String original=from.equals(AUTO)?lastSource:from;
        if(original.isEmpty()){toast("Сначала выберите исходный язык");return;}
        cancel();stopAudio();
        String old=mainText;
        boolean swapText=!batch&&!translated.trim().isEmpty();
        if(swapText){mainText=translated;detach();}
        from=to;to=original;clearResult();if(swapText){translated=old;lastSource=from;}
        persistLanguages();draw();
    }
    private void saveCard(){
        if(mainText.trim().isEmpty()||translated.trim().isEmpty()){toast("Заполните текст и перевод");return;}
        LinearLayout wrap=box(false);
        EditText original=field("Оригинал",mainText),translation=field("Перевод",translated);
        EditText source=field("Название источника (необязательно)","");
        source.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});
        wrap.addView(original);wrap.addView(translation);wrap.addView(source);
        boolean hasBook=!book.isEmpty(),linked=hasBook||!video.isEmpty();
        CheckBox keep=new CheckBox(this);keep.setChecked(linked);
        if(linked){
            keep.setText(hasBook?"Привязать к абзацу "+(paragraph+1):"Привязать к видео · "+ms/1000+" с");
            wrap.addView(keep);
        }
        new FieldDialog(this).setTitle("Карточка для повторения").setView(wrap)
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(dialog,i)->{
                String a=original.getText().toString().trim(),b=translation.getText().toString().trim();
                if(a.isEmpty()||b.isEmpty()||a.length()>14000||b.length()>14000){toast("Укажите обе фразы до 14 000 знаков");return;}
                boolean retain=keep.isChecked();
                boolean created=CardBridge46.save(this,a,b,retain?video:"",retain?ms:0,retain?book:"",
                    retain?paragraph:0,retain?chapter:0,lastSource.isEmpty()?from:lastSource,to,source.getText().toString().trim());
                toast(created?"Карточка сохранена":"Такая карточка уже есть");
            }).show();
    }
    private void accept(){
        if(busy)return;
        Intent reply=new Intent();
        if(batch){
            if(outputs==null||outputs.size()!=originals.size())return;
            reply.putStringArrayListExtra("translations",outputs);
        }else{
            if(translated.trim().isEmpty())return;
            reply.putExtra("translation",translated);
        }
        setResult(RESULT_OK,reply);finish();
    }
    private void updateBusy(boolean value){
        busy=value;
        if(perform!=null)perform.setText(value?"Отменить":"Перевести");
        enableApply();
    }
    private void cancel(){
        serial++;
        if(job!=null)job.cancel(true);
        if(busy){updateBusy(false);note("Перевод отменён");}
    }
    private boolean live(int token){return !isFinishing()&&!isDestroyed()&&token==serial;}
    private void translate(boolean reverse){
        if(busy)return;
        final ArrayList<String> rows=batch?new ArrayList<>(originals):new ArrayList<>(Collections.singletonList(reverse?translated:mainText));
        if(!validRows(rows)){note("Введите непустой текст до 3 500 знаков");return;}
        String a=reverse?to:from,b=reverse?from:to,engine=choice;
        if(b.equals(AUTO)){note("Выберите язык собеседника");return;}
        final int token=++serial;
        updateBusy(true);note("Выбираю движок…");
        job=io.submit(()->{
            try{
                Plan p=plan(this,rows,a,b,engine);
                runOnUiThread(()->{if(live(token))confirmPlan(p,token,()->execute(p,token,reverse));});
            }catch(Exception|LinkageError err){failed(token,err);}
        });
    }
    private void confirmPlan(Plan p,int token,Runnable accepted){
        if(!p.remote()){accepted.run();return;}
        AtomicDecision decision=new AtomicDecision();
        ScrollView wrap=new ScrollView(this);TextView payload=text(title(p.engine)+"\n"+p.destination+"\n\n"+
            "Возможна плата. Будет отправлено "+p.send.size()+" фрагм. · "+p.from+" → "+p.to+"\n\n"+
            String.join("\n\n",p.send),15,c.ink,false);
        payload.setTextIsSelectable(true);wrap.addView(payload);
        AlertDialog d=new FieldDialog(this).setTitle("Передать текст сервису?").setView(wrap)
            .setNegativeButton("Отмена",null).setPositiveButton("Отправить",(dialog,i)->{
                decision.approved=true;if(live(token))accepted.run();
            }).create();
        d.setOnDismissListener(v->{if(!decision.approved&&live(token))cancel();});d.show();
    }
    private static final class AtomicDecision {boolean approved;}
    private void execute(Plan p,int token,boolean reverse){
        note(title(p.engine)+" · перевожу…");
        job=io.submit(()->{
            try{
                long start=SystemClock.elapsedRealtime();
                ArrayList<String> results=Engine46.run(this,p,true,n->{
                    if(batch)runOnUiThread(()->{if(live(token))note("Переведено "+n+" из "+p.rows.size());});
                });
                long elapsed=SystemClock.elapsedRealtime()-start;
                int length=0;for(String s:results)length+=s.length();
                if(length>60000)throw new Failure("Ответ слишком большой. Уменьшите число фрагментов.");
                runOnUiThread(()->{
                    if(!live(token))return;
                    updateBusy(false);internal=true;lastSource=reverse?from:p.from;
                    if(reverse){mainText=results.get(0);input.setText(mainText);}
                    else{outputs=results;translated=String.join("\n",results);result.setText(translated);}
                    internal=false;enableApply();
                    modeText.setText(batch?originals.size()+" фрагм.":name(lastSource));
                    note(p.description()+"  ·  "+p.from+" → "+p.to+"  ·  "+elapsed+" мс"+
                            (!p.glossary.entries.isEmpty()&&!p.engine.equals(TERMS)?"  ·  с глоссарием":""));
                    remember();
                });
            }catch(Exception|LinkageError err){failed(token,err);}
        });
    }
    private void failed(int token,Throwable err){
        runOnUiThread(()->{
            if(!live(token))return;
            updateBusy(false);
            String s=err instanceof Failure?err.getMessage():"Перевод не выполнен. Проверьте пакеты, настройки и сеть.";
            if(screen==2)info("Проверка",s);else note(s);
        });
    }

    @SuppressWarnings("deprecation")
    private void listen(boolean reverse){
        if(busy||batch)return;
        if(from.equals(AUTO)){note("Для микрофона укажите оба языка вручную.");return;}
        stopAudio();
        String lang=reverse?to:from;
        new FieldDialog(this).setTitle("Распознавание речи · "+name(lang))
            .setMessage("Откроется системный микрофон. Запросим распознавание без сети. Системная служба может использовать интернет по своим настройкам. Можно ввести текст вручную.")
            .setNegativeButton("Клавиатура",null)
            .setPositiveButton("Продолжить",(d,i)->{
                Intent voice=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE,lang);
                dialogReverse=reverse;speechFrom=from;speechTo=to;
                try{startActivityForResult(voice,TALK);}
                catch(RuntimeException unavailable){note("Распознавание речи недоступно. Введите текст с клавиатуры.");}
            }).show();
    }
    @Override protected void onActivityResult(int code,int resultCode,Intent data){
        super.onActivityResult(code,resultCode,data);
        if(code!=TALK||input==null||result==null||!speechFrom.equals(from)||!speechTo.equals(to))return;
        speechFrom="";speechTo="";
        String s="";
        if(resultCode==RESULT_OK&&data!=null)try{
            ArrayList<String> words=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(words!=null&&!words.isEmpty()&&words.get(0)!=null)s=words.get(0).trim();
        }catch(RuntimeException ignored){}
        if(s.isEmpty()||s.length()>3500){note("Речь не распознана или запись отменена. Введите текст вручную.");return;}
        cancel();detach();internal=true;outputs=null;
        translated=dialogReverse?s:"";mainText=dialogReverse?"":s;
        result.setText(translated);input.setText(mainText);internal=false;enableApply();
        translate(dialogReverse);
    }
    private int audioToken;
    private void stopAudio(){
        audioToken++;
        if(synth!=null)try{synth.stop();}catch(RuntimeException ignored){}
    }
    private void speak(String text,String lang){
        stopAudio();
        if(text.trim().isEmpty()||lang.isEmpty()){note("Заполните поле и выберите язык.");return;}
        int token=audioToken;
        if(synthReady){readAloud(text,lang);return;}
        try{
            if(synth!=null)synth.shutdown();
            synth=new TextToSpeech(this,code->getWindow().getDecorView().post(()->{
                if(isFinishing()||isDestroyed()||token!=audioToken)return;
                synthReady=code==TextToSpeech.SUCCESS;
                if(synthReady)readAloud(text,lang);else note("Синтез речи недоступен.");
            }));
        }catch(RuntimeException unavailable){note("Не удалось открыть синтезатор речи.");}
    }
    private void readAloud(String text,String lang){
        Locale locale=Locale.forLanguageTag(lang);
        Voice best=null;
        try{
            Set<Voice> voices=synth.getVoices();
            if(voices!=null)for(Voice v:voices){
                Locale l=v.getLocale();
                if(v.isNetworkConnectionRequired()||!l.getLanguage().equals(locale.getLanguage()))continue;
                if(!locale.getScript().isEmpty()&&!locale.getScript().equals(l.getScript()))continue;
                if(l.equals(locale)){best=v;break;}
                if(best==null||best.getQuality()<v.getQuality())best=v;
            }
            if(best==null||synth.setVoice(best)!=TextToSpeech.SUCCESS){
                note("Нет установленного офлайн-голоса · "+name(lang));return;
            }
            synth.setSpeechRate(slow?.7f:1f);
            int max=TextToSpeech.getMaxSpeechInputLength();
            for(int pos=0;pos<text.length();){
                int end=Math.min(pos+max,text.length());
                if(end<text.length()&&Character.isHighSurrogate(text.charAt(end-1)))end--;
                if(synth.speak(text.substring(pos,end),pos==0?TextToSpeech.QUEUE_FLUSH:TextToSpeech.QUEUE_ADD,
                        null,"voice46-"+audioToken+"-"+pos)!=TextToSpeech.SUCCESS){
                    stopAudio();note("Голос недоступен · "+name(lang));return;
                }
                pos=end;
            }
        }catch(RuntimeException err){note("Проверьте голосовые пакеты в настройках Android.");}
    }
    static final List<String> EXAMPLES=Collections.unmodifiableList(Arrays.asList(
        "There are 17 books, not 70.", "Do not turn off the light.",
        "The train leaves at 08:45 on 12 May.", "This file is 125 MB."));
    private void benchmark(){
        if(busy){cancel();toast("Проверка остановлена");return;}
        ArrayList<String> ids=new ArrayList<>();ids.add(LOCAL);if(Neural48.present(this))ids.add(Neural48.ID);
        for(String id:Cloud46.providers(this))if(Cloud46.supports(this,id,"en","ru"))ids.add(id);
        ArrayList<String> labels=new ArrayList<>();
        for(String id:ids)labels.add(title(id)+"\n"+store.getString("test."+id,"Ещё не проверен"));
        new FieldDialog(this).setTitle("Два прохода · EN → RU").setItems(labels.toArray(new String[0]),(v,i)->{
            int token=++serial;
            String id=ids.get(i);
            updateBusy(true);
            toast("Идёт проверка. Повторное нажатие остановит её.");
            job=io.submit(()->{
                try{
                    if(id.equals(LOCAL)&&!installed().contains("ru"))throw new Failure("Скачайте пакет русского языка.");
                    Glossary empty=new Glossary(this,"en","ru");empty.entries.clear();
                    ArrayList<String> twice=new ArrayList<>(EXAMPLES);twice.addAll(EXAMPLES);
                    Plan p=new Plan(this,"en","ru",id,twice,empty);
                    runOnUiThread(()->{if(live(token))confirmPlan(p,token,()->measure(p,token));});
                }catch(Exception|LinkageError failure){failed(token,failure);}
            });
        }).setNegativeButton("Закрыть",null).show();
    }
    private void measure(Plan p,int token){
        job=io.submit(()->{
            try{
                int n=EXAMPLES.size();
                long[] times=new long[3];long before=Debug.getPss();
                times[0]=SystemClock.elapsedRealtime();
                List<String> rows=Engine46.run(this,p,true,i->{if(i%n==0)times[i/n]=SystemClock.elapsedRealtime();});
                String summary=(times[1]-times[0])+" / "+(times[2]-times[1])+" мс · PSS "+before+" → "+Debug.getPss()+" КиБ";
                StringBuilder report=new StringBuilder("Первый и повторный проход\n"+summary+
                    "\nЭто замер внутри приложения. Для холодного старта завершите процесс перед тестом.\n\nПроверьте числа, время и отрицания.");
                for(int i=0;i<n;i++){
                    report.append("\n\n").append(EXAMPLES.get(i)).append("\n").append(rows.get(i));
                    if(!rows.get(i).equals(rows.get(i+n)))report.append("\nПовтор · ").append(rows.get(i+n));
                }
                runOnUiThread(()->{if(live(token)){
                    updateBusy(false);store.edit().putString("test."+p.engine,summary).apply();info(title(p.engine),report.toString());
                }});
            }catch(Exception|LinkageError err){failed(token,err);}
        });
    }
    @Override protected void onSaveInstanceState(Bundle out){
        if(!batch&&mainText.length()<=14000&&translated.length()<=14000){
            out.putString("input",mainText);out.putString("result",translated);out.putString("last",lastSource);
            out.putInt("screen",screen);out.putBoolean("reverse",dialogReverse);
            out.putString("speechFrom",speechFrom);out.putString("speechTo",speechTo);
            out.putBoolean("detached",video.isEmpty()&&book.isEmpty());out.putString("from",from);out.putString("to",to);
        }
        super.onSaveInstanceState(out);
    }
    @Override protected void onPause(){stopAudio();super.onPause();}
    @Override protected void onDestroy(){
        cancel();io.shutdownNow();modelIo.shutdownNow();stopAudio();
        if(synth!=null)synth.shutdown();
        super.onDestroy();
    }
}
