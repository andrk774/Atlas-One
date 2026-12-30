package ru.fraza.translate;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.speech.RecognizerIntent;
import android.speech.tts.*;
import android.text.*;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONArray;
import androidx.core.graphics.ColorUtils;
import ru.atlas.one.Design;
import ru.atlas.one.LocalUsers;
import ru.atlas.one.OnePalette;
import ru.atlas.one.R;
import ru.atlas.one.UserPicker;
import ru.fraza.CardBridge46;
import ru.tools.FieldDialog;
import static ru.fraza.translate.Engine46.*;

public final class TranslatorActivity extends Activity {
    private static final int TALK=146;
    private static final String OWNER="ru.fraza.translate.owner";
    private static final String[] DECODE_IDS={"auto","fast","beam"};
    private static final String[] DECODE_NAMES={"Авто","Быстро","Два варианта"};
    private String owner;
    private boolean standalone;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final ExecutorService modelIo=Executors.newSingleThreadExecutor();
    private Future<?> job;
    private OnePalette c;
    private SharedPreferences store;
    private LinearLayout body,head;
    private LinearLayout editors,sourceCard,outputCard;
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
        return new Intent(a,TranslatorActivity.class).putExtra("text",text).putExtra(OWNER,LocalUsers.session(a));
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
        owner=LocalUsers.bind(this);
        boolean stale=saved!=null&&!owner.equals(saved.getString(OWNER))||
            getIntent().hasExtra(OWNER)&&!owner.equals(extra(OWNER));
        super.onCreate(stale?null:saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if(stale){discard();return;}
        getIntent().putExtra(OWNER,owner);
        c=new OnePalette(this);c.apply(this);store=prefs(this);
        originals=getIntent().getStringArrayListExtra("rows");batch=originals!=null;
        returnText=getIntent().getBooleanExtra("return",false);
        if(batch&&!validRows(originals)){toast("До 100 строк, 3 500 знаков в каждой, суммарно до 16 000");finish();return;}
        mainText=batch?String.join("\n",originals):extra("text");
        if(!batch&&mainText.length()>3500){toast("Выберите фрагмент до 3 500 знаков");finish();return;}
        video=extra("video");ms=getIntent().getLongExtra("ms",0);book=extra("book");
        standalone=!batch&&!returnText&&mainText.isEmpty()&&video.isEmpty()&&book.isEmpty();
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
        // Only the explicit, profile-bound state below can restore a translation.
        root.setSaveFromParentEnabled(false);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
            Rect r=ru.tools.SystemBars.edges(i);v.setPadding(r.left,r.top,r.right,r.bottom);return i;});
        head=box(true);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(dp(10),dp(8),dp(10),dp(8));
        root.addView(centered(head));header();
        scroll=new ScrollView(this);
        body=box(false);body.setPadding(dp(14),dp(2),dp(14),dp(32));
        scroll.addView(centered(body));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);draw();refreshPackages();
    }
    private FrameLayout centered(View content){
        FrameLayout wrap=new FrameLayout(this){
            @Override protected void onMeasure(int w,int h){
                getChildAt(0).getLayoutParams().width=Math.min(dp(1040),MeasureSpec.getSize(w));
                super.onMeasure(w,h);
            }
        };
        wrap.addView(content,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER_HORIZONTAL));
        return wrap;
    }
    private void header(){
        head.removeAllViews();
        ImageButton back=Design.back(this,c,this::finish);
        head.addView(back,lp(dp(48),dp(48)));
        String user=LocalUsers.name(this,owner);
        LinearLayout identity=box(true);
        identity.setPadding(dp(10),dp(3),dp(6),dp(3));identity.setGravity(Gravity.CENTER_VERTICAL);
        identity.addView(UserPicker.avatar(this,owner),dp(40),dp(40));
        LinearLayout labels=box(false);labels.setPadding(dp(10),0,0,0);weight(identity,labels);
        TextView title=text("Переводчик",21,c.ink,true);title.setPadding(0,0,0,0);
        title.setMaxLines(1);title.setAutoSizeTextTypeUniformWithConfiguration(14,21,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        labels.addView(title,lp(-1,-2));
        TextView name=text(user,14,c.muted,false);name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);
        name.setPadding(0,0,0,0);labels.addView(name,lp(-2,-2));
        identity.setContentDescription("Переводчик. Профиль "+user+(standalone?". Сменить профиль":""));
        identity.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        identity.setTag("translator-user");
        labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        if(standalone){
            name.setCompoundDrawablesRelative(null,null,Design.glyph(this,R.drawable.drop_down,c.muted,16),null);
            name.setCompoundDrawablePadding(dp(3));
            identity.setFocusable(true);identity.setBackground(Design.action(this,Color.TRANSPARENT,0,c.accent,18));
            identity.setOnClickListener(v->UserPicker.show(this,()->{
                if(!current()){clearPrivateState();LocalUsers.restart(this);}
                else header();
            }));
        }
        weight(head,identity);
        ImageButton help=new ImageButton(this);help.setContentDescription("Помощь");
        help.setImageDrawable(Design.glyph(this,R.drawable.one_info,c.muted,24));
        help.setBackground(Design.action(this,Color.TRANSPARENT,0,c.accent,16));
        help.setOnClickListener(v->help());head.addView(help,dp(48),dp(48));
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
    private LinearLayout panel(int surface,int edge){
        LinearLayout area=box(false);
        area.setPadding(dp(15),dp(4),dp(15),dp(9));
        area.setBackground(Design.panel(this,surface,edge,22));
        return area;
    }
    private void arrangeEditors(){
        boolean wide=getResources().getConfiguration().screenWidthDp>=700;
        editors.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(perform.getParent()!=null)((ViewGroup)perform.getParent()).removeView(perform);
        LinearLayout.LayoutParams a=wide?new LinearLayout.LayoutParams(0,-1,1):lp(-1,-2);
        LinearLayout.LayoutParams b=wide?new LinearLayout.LayoutParams(0,-1,1):lp(-1,-2);
        if(wide)b.setMarginStart(dp(14));else b.topMargin=dp(10);
        sourceCard.setLayoutParams(a);outputCard.setLayoutParams(b);
        input.setMinLines(wide?5:2);result.setMinLines(wide?5:2);
        LinearLayout.LayoutParams button=lp(-1,-2);button.topMargin=dp(10);
        if(wide)body.addView(perform,body.indexOfChild(editors)+1,button);
        else editors.addView(perform,1,button);
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(editors!=null&&body!=null&&editors.getParent()==body)arrangeEditors();
    }
    private LinearLayout actions(LinearLayout area,int color){
        View rule=new View(this);rule.setBackgroundColor(color);
        area.addView(rule,lp(-1,dp(1)));
        LinearLayout strip=row(area);strip.setPadding(0,dp(5),0,0);
        return strip;
    }
    private static final String MIC="M9 6 A3 3 0 0 1 15 6 V11 A3 3 0 0 1 9 11 Z M5 10 V11 A7 7 0 0 0 19 11 V10 M12 18 V22";
    private static final String PLAY="M3 9 H7 L12 5 V19 L7 15 H3 Z M16 9 Q19 12 16 15 M19 6 Q25 12 19 18";
    private static final String PHOTO="M3 7 H7 L9 4 H15 L17 7 H21 V20 H3 Z M16 13 A4 4 0 1 1 8 13 A4 4 0 1 1 16 13";
    private static final String STOP="M6 5 H18 Q19 5 19 6 V18 Q19 19 18 19 H6 Q5 19 5 18 V6 Q5 5 6 5";
    private static final String COPY="M9 9 H21 V21 H9 Z M15 5 V3 H3 V15 H5";
    private android.graphics.drawable.Drawable outline(String data,int color,int size){
        Path path=androidx.core.graphics.PathParser.createPathFromPathData(data);
        android.graphics.drawable.ShapeDrawable icon=new android.graphics.drawable.ShapeDrawable(
            new android.graphics.drawable.shapes.PathShape(path,24,24));
        Paint p=icon.getPaint();p.setColor(color);p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.9f);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
        icon.setBounds(0,0,dp(size),dp(size));return icon;
    }
    private void iconOnly(TextView action,android.graphics.drawable.Drawable drawable){
        action.setContentDescription(action.getText());action.setText(null);
        action.setCompoundDrawablesRelative(drawable,null,null,null);
        action.setCompoundDrawablePadding(0);action.setPadding(dp(13),0,dp(13),0);
    }
    private TextView tool(String label,String icon,int tint,Runnable run){
        TextView b=action(label,run);
        b.setTextSize(13);b.setTextColor(tint);b.setPadding(dp(1),dp(5),dp(1),dp(4));
        b.setCompoundDrawables(null,outline(icon,tint,20),null,null);b.setCompoundDrawablePadding(dp(3));
        return b;
    }
    private TextView text(String s,int sp,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(sp);v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(0,dp(3),0,dp(3));v.setLineSpacing(0,1.06f);return v;
    }
    private TextView action(String name,Runnable run){
        TextView b=text(name,14,c.accent,true);b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));b.setMinWidth(dp(48));b.setPadding(dp(7),dp(5),dp(7),dp(5));
        b.setFocusable(true);b.setOnClickListener(v->{if(current())run.run();else discard();});
        android.util.TypedValue v=new android.util.TypedValue();
        if(getTheme().resolveAttribute(android.R.attr.selectableItemBackground,v,true)&&v.resourceId!=0)b.setForeground(getDrawable(v.resourceId));
        return b;
    }
    private TextView primary(String label,Runnable run){
        TextView b=action(label,run);b.setTextSize(17);b.setBackground(bg(c.accent,18));b.setTextColor(OnePalette.foreground(c.accent));b.setMinHeight(dp(52));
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
        if(!current()){discard();return;}
        body.removeAllViews();status=null;approve=null;result=null;input=null;topMic=bottomMic=null;provider=null;
        editors=sourceCard=outputCard=null;perform=null;
        LinearLayout nav=row(body);nav.setBackground(bg(c.card,17));nav.setPadding(dp(4),dp(4),dp(4),dp(4));
        String[] pages={batch?"Фрагменты":"Текст","Диалог","Ещё"};
        for(int i=0;i<3;i++){
            if(i==1&&(batch||returnText))continue;
            int index=i;
            TextView tab=action(pages[i],()->{
                if(screen==index)return;
                cancel();stopAudio();screen=index;dialogReverse=false;draw();scroll.scrollTo(0,0);
            });
            if(index==screen){
                int tint=ColorUtils.blendARGB(c.card,c.accent,c.light?.12f:.15f);
                tab.setBackground(bg(tint,14));tab.setTextColor(Design.readable(c.accent,tint));tab.setSelected(true);
            }else tab.setTextColor(c.muted);
            weight(nav,tab);
        }
        if(screen==2){tools();return;}
        android.content.res.Configuration config=getResources().getConfiguration();
        int panelWidth=config.screenWidthDp>=700?(config.screenWidthDp-14)/2:config.screenWidthDp;
        boolean compact=(panelWidth-58)<230*config.fontScale;
        LinearLayout linguas=row(body);linguas.setPadding(0,dp(11),0,dp(11));
        fromButton=action(name(from)+"  ▾",()->chooseLanguage(true));toButton=action(name(to)+"  ▾",()->chooseLanguage(false));
        fromButton.setContentDescription("Исходный язык · "+name(from));
        toButton.setContentDescription("Язык перевода · "+name(to));
        for(TextView choice:new TextView[]{fromButton,toButton}){
            choice.setTextColor(c.ink);choice.setTextSize(compact?14:16);choice.setMaxLines(2);choice.setEllipsize(TextUtils.TruncateAt.END);
            if(compact)choice.setPadding(0,dp(4),0,dp(4));
        }
        swap=action("⇄",this::swap);swap.setTextSize(24);swap.setContentDescription("Поменять языки местами");
        swap.setBackground(Design.panel(this,c.card,c.edge,24));
        weight(linguas,fromButton);linguas.addView(swap);weight(linguas,toButton);
        int tint=ColorUtils.blendARGB(c.card,c.accent,c.light?.075f:.07f);
        int line=ColorUtils.blendARGB(c.card,c.accent,.28f);
        int accent=Design.readable(c.accent,tint);
        editors=box(false);body.addView(editors,lp(-1,-2));
        LinearLayout start=sourceCard=panel(c.card,c.edge);editors.addView(start);
        LinearLayout top=row(start);
        modeText=text(sourceLabel(from),14,c.muted,true);weight(top,modeText);
        if(!batch){
            TextView clear=action("Очистить",()->{cancel();stopAudio();detach();input.setText("");clearResult();});
            clear.setTextColor(c.muted);clear.setCompoundDrawablesRelative(Design.glyph(this,R.drawable.one_clear,c.muted,16),null,null,null);
            clear.setCompoundDrawablePadding(dp(4));top.addView(clear);
            if(compact)iconOnly(clear,Design.glyph(this,R.drawable.one_clear,c.muted,22));
        }
        input=field("Введите текст",mainText);
        input.setTextSize(21);input.setId(View.generateViewId());modeText.setLabelFor(input.getId());
        script(input,from);
        if(batch){input.setKeyListener(null);input.setTextIsSelectable(true);}
        start.addView(input,lp(-1,-2));
        if(!batch){
            LinearLayout icons=actions(start,c.edge);
            topMic=tool(screen==1?"Говорить · "+from:"Микрофон",MIC,c.accent,()->listen(false));weight(icons,topMic);
            topMic.setContentDescription("Говорить · "+name(from));
            if(screen==1)topMic.setBackground(bg(c.edge,14));
            TextView read=tool("Прочитать",PLAY,c.accent,()->speak(input.getText().toString(),from.equals(AUTO)?lastSource:from));
            read.setContentDescription("Прочитать оригинал");weight(icons,read);
            if(screen==0&&!returnText){
                TextView photo=tool("Фото",PHOTO,c.accent,()->Photo46.open(this));
                if(compact)icons.addView(photo);else weight(icons,photo);
            }
        }
        perform=primary("Перевести",()->{if(busy)cancel();else translate(false);});
        LinearLayout finish=outputCard=panel(tint,line);editors.addView(finish);
        LinearLayout bottomTitle=row(finish);
        TextView targetLabel=text((screen==1?"Собеседник":"Перевод")+"  ·  "+to.toUpperCase(Locale.ROOT),14,accent,true);
        weight(bottomTitle,targetLabel);
        TextView copy=action("Копировать",()->{
            if(!translated.trim().isEmpty()){
                ClipData clip=ClipData.newPlainText("Перевод",translated);getSystemService(android.content.ClipboardManager.class).setPrimaryClip(clip);toast("Скопировано");
            }else toast("Сначала переведите текст");
        });
        copy.setTextColor(accent);copy.setCompoundDrawablesRelative(outline(COPY,accent,17),null,null,null);
        copy.setCompoundDrawablePadding(dp(6));bottomTitle.addView(copy);
        if(compact)iconOnly(copy,outline(COPY,accent,22));
        result=field("Здесь появится перевод",translated);result.setTextColor(c.ink);result.setTextSize(21);
        result.setHintTextColor(Design.readable(c.muted,tint));result.setId(View.generateViewId());targetLabel.setLabelFor(result.getId());
        script(result,to);
        if(batch){result.setKeyListener(null);result.setTextIsSelectable(true);}
        if(screen==1)result.setRotation(180);
        finish.addView(result,lp(-1,-2));
        if(!batch){
            LinearLayout controls=actions(finish,line);
            if(screen==1){
                bottomMic=tool("Говорить",MIC,accent,()->listen(true));bottomMic.setContentDescription("Говорить · "+name(to));
                bottomMic.setBackground(bg(c.card,14));weight(controls,bottomMic);
            }
            TextView read=tool("Прочитать",PLAY,accent,()->speak(translated,to));
            read.setContentDescription("Прочитать перевод");weight(controls,read);
            if(compact&&screen==1)controls=row(finish);
            TextView speed=action(slow?"0,7×":"1×",()->{});speed.setTextColor(accent);
            speed.setBackground(bg(c.card,24));
            speed.setContentDescription("Скорость озвучивания");
            speed.setOnClickListener(v->{slow=!slow;speed.setText(slow?"0,7×":"1×");});controls.addView(speed);
            TextView stop=tool("Стоп",STOP,accent,this::stopAudio);
            if(screen==1&&!compact)controls.addView(stop,lp(-2,-2));else weight(controls,stop);
        }
        arrangeEditors();
        status=text("",14,c.muted,false);status.setPadding(dp(5),dp(11),dp(5),dp(10));status.setGravity(Gravity.CENTER);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);body.addView(status);
        provider=action(title(choice)+"  ▾",this::engines);provider.setBackground(bg(c.card,15));body.addView(provider,lp(-1,-2));
        if(batch||returnText){
            approve=primary(batch?"Применить переводы":"Использовать перевод",this::accept);
            enableApply();
        }else{
            LinearLayout quick=row(body);
            weight(quick,action("В карточки",this::saveCard));
            weight(quick,action("Языки офлайн",this::offline));
            if(standalone&&screen==0){
                TextView corrections=action("Мои исправления",this::editCorrection);
                corrections.setTag("translator-correction");
                corrections.setBackground(bg(c.card,15));
                corrections.setContentDescription("Сохранить или удалить исправление для этой фразы");
                body.addView(corrections,lp(-1,-2));
            }
        }
        if(!batch){
            observe(input,()->{
                if(internal)return;
                cancel();mainText=input.getText().toString();clearResult();modeText.setText(sourceLabel(from));statusLine();
            });
            observe(result,()->{
                if(!internal){if(busy)cancel();translated=result.getText().toString();outputs=null;enableApply();}
            });
        }
        statusLine();
    }
    private String sourceLabel(String tag){
        if(batch)return originals.size()+" фрагм.";
        return (screen==1?"Вы":"Оригинал")+"  ·  "+(AUTO.equals(tag)?"Авто":tag.toUpperCase(Locale.ROOT));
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
            note("●  "+first+(Bilingual495.index(from,to)>=0?Bilingual495.label(pairMode()):Neural48.label(from,to))+"  ·  без загрузок");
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
        items.add("Дополнительные письменности и модели\nВыбрать язык и направление перевода");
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
            else chooseExperiment(i);
        }).setNegativeButton("Закрыть",null).show();
    }
    private void chooseExperiment(int group){
        if(!Neural48.present(this)){toast("В этой сборке нет моделей");return;}
        List<Neural48.Language> options=new ArrayList<>();
        Map<String,Neural48.Language> catalog=Neural48.languages(this);
        for(Neural48.Language a:catalog.values())if(group==6?a.isOpus():group==7?a.klingon()||a.meitei()||a.code.equals("iu-Latn")&&a.isMad():a.isMad())options.add(a);
        options.sort(Comparator.comparing(a->name(a.code)));
        String[] labels=new String[options.size()];
        for(int i=0;i<labels.length;i++){
            Neural48.Language a=options.get(i);
            labels[i]=name(a.code)+" · "+a.code+"\n"+a.engine()+" · "+a.key();
        }
        new FieldDialog(this).setTitle((group==6?"OPUS":group==7?"Другие модели":"MADLAD")+" · "+labels.length)
            .setItems(labels,(dialog,i)->{
                Neural48.Language a=options.get(i);
                String source=Neural48.route(catalog.get(from),a)?from:"en";
                String dest=Neural48.route(a,catalog.get(to))?to:"en";
                new FieldDialog(this).setTitle(name(a.code))
                    .setMessage(a.description+"\n\nПеревод экспериментальный. При смене письменности возможны неточности. Проверяйте результат.")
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
            String details=a.description+(a.pivot()?"\nДля перевода на другой язык возможен промежуточный шаг через английский.":"");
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
    private String pairMode(){return store.getString(Bilingual495.KEY,Bilingual495.AUTO);}
    private static final String[] PAIR_IDS={Bilingual495.AUTO,Bilingual495.DIRECT,Bilingual495.GENERAL};
    private static final String[] PAIR_NAMES={"Авто","OPUS-MT","NLLB"};
    private int pairIndex(){return Math.max(0,Arrays.asList(PAIR_IDS).indexOf(pairMode()));}
    private void selectPairModel(){
        String[] options={
            "Авто\nДля обычных фраз сначала OPUS-MT. Для строк с цифрами, ссылками и кодом сначала NLLB. При отклонении результата доступна вторая локальная попытка.",
            "OPUS-MT\nОтдельные модели для русского и английского. Только выбранная модель.",
            "NLLB\nМногоязычная модель. Учитывает выбранный режим поиска перевода NLLB."
        };
        int active=pairIndex();
        new FieldDialog(this).setTitle("Русский ↔ английский").setAdapter(new ru.tools.ChoiceList(options).selected(active),(d,i)->{
            if(!current()){discard();return;}
            if(i==active)return;
            store.edit().putString(Bilingual495.KEY,PAIR_IDS[i]).apply();
            draw();
        }).setNegativeButton("Отмена",null).show();
    }
    private int decodeMode(){
        return Math.max(0,Arrays.asList(DECODE_IDS).indexOf(store.getString("decode493","auto")));
    }
    private void decoding(){
        String[] options={
            "Авто\nДля коротких фраз на пути к английскому сравниваются два варианта. В других направлениях второй поиск запускается, если проверка отклонила первый ответ.",
            "Быстро\nОдин вариант для всех направлений.",
            "Два варианта\nДля фраз до 32 токенов NLLB сравнит два варианта на всех языках. Это может занять больше времени."
        };
        int active=decodeMode();
        new FieldDialog(this).setTitle("Как переводить с NLLB").setAdapter(new ru.tools.ChoiceList(options).selected(active),(d,i)->{
            if(!current()){discard();return;}
            if(i==active)return;
            store.edit().putString("decode493",DECODE_IDS[i]).apply();
            draw();
        }).setNegativeButton("Отмена",null).show();
    }
    private void tools(){
        LinearLayout l=card();
        l.addView(text("Языки и перевод",18,c.ink,true));
        if(Neural48.present(this))l.addView(text("Нейроперевод включён в APK · " +Neural48.size(this)+". NLLB предназначена для некоммерческих исследований.",14,c.muted,false));
        l.addView(text("Сразу после установки доступны словари для "+Offline47.languages(this).size()+" языковых кодов. Объём словаря зависит от пары.",14,c.muted,false));
        l.addView(action("Языки офлайн",this::offline));
        if(Neural48.present(this)){
            l.addView(action("Русский ↔ английский · "+PAIR_NAMES[pairIndex()],this::selectPairModel));
            l.addView(text("Обе модели работают без интернета. Чтобы сравнить ответы, смените модель и повторите перевод. Настройка сохраняется в вашем профиле.",14,c.muted,false));
        }
        l.addView(action("NLLB · "+DECODE_NAMES[decodeMode()],this::decoding));
        l.addView(text("NLLB показывает один перевод. Для коротких фраз модель может дополнительно оценить, насколько точно каждый вариант передаёт исходные слова. Проверяйте важные детали.",14,c.muted,false));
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
    private void editCorrection(){
        if(!standalone||screen!=0||busy||!current())return;
        String source=AUTO.equals(from)?lastSource:from,target=to;
        if(source.isEmpty()||source.equals(AUTO)||source.equals(target)){
            toast("Выберите оба языка или сначала переведите текст.");return;
        }
        String original=mainText,answer=translated;
        if(original.trim().isEmpty()){
            toast("Введите исходную фразу и отредактируйте её перевод.");return;
        }
        String old=Corrections496.forPair(this,source,target).get(original);
        boolean glossary=new Glossary(this,source,target).exact(original)!=null;
        if(old==null&&glossary){info("Мой глоссарий","Для этой фразы уже есть термин. Измените его в глоссарии.");return;}
        if(old==null&&answer.trim().isEmpty()){
            toast("Введите свой вариант в поле перевода.");return;
        }
        boolean save=!glossary&&!answer.trim().isEmpty()&&!answer.equals(old);
        int token=serial;
        String message="Только для профиля «"+LocalUsers.name(this,owner)+"» · "+source+" → "+target+
                "\n\nВ режиме «Автовыбор» используется точное совпадение, включая регистр и пробелы. "+
                "Исправления хранятся на устройстве отдельно от истории. До "+Corrections496.MAX+" записей."+
                (glossary?"\nЗапись глоссария имеет приоритет.":"")+
                "\n\nОригинал\n"+original+(old!=null?"\n\nСохранено\n"+old:"")+
                (save?"\n\nНовый вариант\n"+answer:"");
        FieldDialog dialog=new FieldDialog(this).setTitle("Мои исправления").setMessage(message);
        if(save)dialog.setPositiveButton(old==null?"Сохранить":"Обновить",(d,n)->
                writeCorrection(token,source,target,original,answer,answer));
        if(old!=null)dialog.setNeutralButton("Удалить",(d,n)->
                writeCorrection(token,source,target,original,answer,null));
        dialog.setNegativeButton("Отмена",null);
        AlertDialog confirm=dialog.create();
        if(confirm.getWindow()!=null)confirm.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        confirm.show();
    }
    private void writeCorrection(int token,String source,String target,String original,String shown,String value){
        if(!live(token)||!standalone||screen!=0||busy||!original.equals(mainText)||!shown.equals(translated)
                ||!source.equals(AUTO.equals(from)?lastSource:from)||!target.equals(to))return;
        if(!Corrections496.set(this,source,target,original,value)){
            toast("Не удалось изменить запись. Проверьте длину текста и свободное место в списке.");return;
        }
        note(value==null?"Исправление удалено":"Исправление сохранено для режима «Автовыбор»");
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
        if(!current()){discard();return;}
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
    private boolean live(int token){return !isFinishing()&&!isDestroyed()&&token==serial&&current();}
    private void translate(boolean reverse){
        if(busy)return;
        final ArrayList<String> rows=batch?new ArrayList<>(originals):new ArrayList<>(Collections.singletonList(reverse?translated:mainText));
        if(!validRows(rows)){note("Введите непустой текст до 3 500 знаков");return;}
        String a=reverse?to:from,b=reverse?from:to,engine=choice;
        if(b.equals(AUTO)){note("Выберите язык собеседника");return;}
        final int token=++serial;
        boolean useCorrections=standalone&&screen==0;
        updateBusy(true);note("Выбираю движок…");
        job=io.submit(()->{
            try{
                Plan p=plan(this,rows,a,b,engine,useCorrections);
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
                    modeText.setText(sourceLabel(lastSource));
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
        if(!current()){discard();return;}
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
                if(isFinishing()||isDestroyed()||token!=audioToken||!current())return;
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
    private boolean current(){return owner!=null&&owner.equals(LocalUsers.active(this));}
    private void clearPrivateState(){
        cancel();stopAudio();setResult(RESULT_CANCELED);
        internal=true;
        if(input!=null)input.setText("");
        if(result!=null)result.setText("");
        mainText=translated=lastSource=speechFrom=speechTo="";
        originals=outputs=null;detach();
        getIntent().replaceExtras((Bundle)null);
        if(body!=null)body.removeAllViews();
        if(head!=null)head.removeAllViews();
    }
    private void discard(){clearPrivateState();finish();}
    @Override protected void onResume(){
        super.onResume();
        if(!current())discard();
    }
    @Override protected void onRestoreInstanceState(Bundle saved){
        if(!isFinishing()&&current()&&owner.equals(saved.getString(OWNER)))super.onRestoreInstanceState(saved);
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        out.putString(OWNER,owner);
        if(current()&&!batch&&mainText.length()<=14000&&translated.length()<=14000){
            out.putString("input",mainText);out.putString("result",translated);out.putString("last",lastSource);
            out.putInt("screen",screen);out.putBoolean("reverse",dialogReverse);
            out.putString("speechFrom",speechFrom);out.putString("speechTo",speechTo);
            out.putBoolean("detached",video.isEmpty()&&book.isEmpty());out.putString("from",from);out.putString("to",to);
        }
    }
    @Override protected void onPause(){stopAudio();super.onPause();}
    @Override protected void onDestroy(){
        cancel();io.shutdownNow();modelIo.shutdownNow();stopAudio();
        if(synth!=null)synth.shutdown();
        super.onDestroy();
    }
}
