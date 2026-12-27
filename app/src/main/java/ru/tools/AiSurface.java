package ru.tools;

import android.app.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import static ru.tools.AiNet.require;
import static ru.tools.AiMemory.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import ru.atlas.one.*;

abstract class AiSurface extends Activity {
    OnePalette p;
    LinearLayout list;
    ScrollView scroll;
    TextView status,result;
    boolean busy;
    SharedPreferences prefs;
    static final int MATCH=-1,WRAP=-2;
    int dp(int units){return Math.round(units*getResources().getDisplayMetrics().density);}
    int tone(int day,int night){return p.light?day:night;}
    int blend(int a,int b,float fraction){return androidx.core.graphics.ColorUtils.blendARGB(a,b,fraction);}
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        p=new OnePalette(this);p.apply(this);
        prefs=getSharedPreferences("atlas.ai.41",MODE_PRIVATE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    abstract void back();
    @SuppressWarnings("deprecation") @Override public void onBackPressed(){back();}
    LinearLayout stack(boolean horizontal){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(horizontal)l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    TextView label(String s,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextColor(color);v.setTextSize(size);
        v.setIncludeFontPadding(false);v.setLineSpacing(dp(2),1.03f);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return v;
    }
    <T extends View>T add(T v,int top){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(MATCH,WRAP);
        params.topMargin=dp(top);list.addView(v,params);return v;
    }
    void click(View v,Runnable action){
        v.setFocusable(true);
        v.setOnClickListener(w->{if(!busy)action.run();else toast("Дождитесь окончания операции");});
    }
    void start(String title){
        LinearLayout root=stack(false);root.setBackgroundColor(p.window);
        root.setOnApplyWindowInsetsListener((v,in)->{
            Rect e=SystemBars.edges(in);
            v.setPadding(e.left,e.top,e.right,e.bottom);return in;
        });
        LinearLayout bar=stack(true);bar.setPadding(dp(16),dp(10),dp(16),dp(6));
        bar.addView(Design.back(this,p,this::back));
        TextView heading=label(title.equals("Интернет-исследователь")?"Интернет-\u200Bисследователь":title,23,p.ink,true);
        bar.addView(heading,new LinearLayout.LayoutParams(0,WRAP,1));
        root.addView(bar);
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);
        list=stack(false);list.setPadding(dp(16),dp(4),dp(16),dp(44));
        scroll.addView(list,new ScrollView.LayoutParams(MATCH,WRAP));
        root.addView(scroll,new LinearLayout.LayoutParams(MATCH,0,1));
        root.addOnLayoutChangeListener((v,x,y,r,b,ox,oy,or,ob)->{
            int side=Math.max(dp(16),(r-x-dp(710))/2);
            if(list.getPaddingLeft()!=side){
                list.setPadding(side,dp(4),side,dp(44));
                bar.setPadding(side,dp(10),side,dp(6));
            }
        });
        status=label("",14,p.accent,true);status.setGravity(Gravity.CENTER);status.setPadding(dp(12),dp(12),dp(12),dp(16));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);status.setVisibility(View.GONE);
        root.addView(status);
        result=null;
        setContentView(root);
        StudioUI.reveal(scroll);
    }
    void hint(String s){TextView v=add(label(s,14,p.muted,false),8);v.setLineSpacing(dp(3),1.06f);}
    void group(String title){add(label(title,17,p.ink,true),22);}
    void tile(int icon,int color,String title,String subtitle,Runnable onClick){
        LinearLayout l=stack(true);l.setPadding(dp(14),dp(14),dp(14),dp(14));
        l.setBackground(StudioUI.action(l,p.card,p.accent,dp(20)));
        ImageView glyph=new ImageView(this);glyph.setImageDrawable(Design.glyph(this,icon,color,23));
        glyph.setBackground(Design.action(this,blend(p.card,color,.12f),0,color,14));
        glyph.setPadding(dp(8),dp(8),dp(8),dp(8));l.addView(glyph,dp(44),dp(44));
        LinearLayout copy=stack(false);copy.setPadding(dp(13),0,dp(6),0);
        TextView heading=label(title,16,p.ink,true);
        if(title.equals("Интернет-исследователь"))heading.setText("Интернет-\u200Bисследователь");
        copy.addView(heading);
        TextView sub=label(subtitle,13,p.muted,false);sub.setPadding(0,dp(4),0,0);copy.addView(sub);
        l.addView(copy,new LinearLayout.LayoutParams(0,WRAP,1));
        ImageView arrow=new ImageView(this);arrow.setImageDrawable(StudioUI.arrow(p.muted,false));
        l.addView(arrow,dp(17),dp(17));click(l,onClick);add(l,9);
    }
    void hero(Runnable onClick){
        FrameLayout panel=new FrameLayout(this);
        GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff263053,0xff383371,0xff574598});
        gradient.setCornerRadius(dp(26));
        panel.setBackground(gradient);
        panel.addView(new View(this){
            final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c){
                float cx=getWidth()-dp(54),cy=getHeight()/2f;
                c.save();c.translate(cx,cy);c.rotate(-35);
                pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(dp(1));
                for(int i=0;i<6;i++){
                    pen.setColor(0x48c9bcff-i*0x08000000);
                    int w=dp(51+i*13),h=dp(30+i*9);
                    c.drawOval(-w,-h,w,h,pen);c.rotate(6);
                }
                c.restore();
                Drawable d=Design.glyph(AiSurface.this,R.drawable.atlas_ai,0xffe2daff,48);
                d.setBounds((int)cx-dp(24),(int)cy-dp(24),(int)cx+dp(24),(int)cy+dp(24));d.draw(c);
            }
        },MATCH,MATCH);
        panel.setClipToOutline(true);
        LinearLayout content=stack(false);content.setPadding(dp(20),dp(19),dp(89),dp(19));
        TextView tag=label("АССИСТЕНТ",11,0xffcdc7ff,true);tag.setLetterSpacing(.13f);content.addView(tag);
        TextView title=label("Новая задача",24,Color.WHITE,true);title.setPadding(0,dp(8),0,dp(6));content.addView(title);
        content.addView(label("Подвести итог, найти идеи или продолжить работу",14,0xffe6e3ff,false));
        TextView action=label("Открыть  →",14,0xff29284c,true);action.setGravity(Gravity.CENTER);
        action.setBackground(StudioUI.action(action,0xffeeeaff,0xffa7ffe2,dp(19)));
        action.setPadding(dp(16),dp(10),dp(16),dp(10));action.setClickable(false);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(WRAP,WRAP);params.topMargin=dp(15);
        content.addView(action,params);panel.addView(content);click(panel,onClick);add(panel,10);
    }
    EditText field(String name,String value,int lines){
        TextView title=add(label(name,14,p.muted,true),15);
        EditText e=new EditText(this);e.setId(View.generateViewId());e.setSaveEnabled(false);
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);title.setLabelFor(e.getId());
        e.setTextSize(16);e.setTextColor(p.ink);e.setHintTextColor(p.muted);
        e.setMinHeight(dp(51));e.setSingleLine(lines==1);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|(lines==1?0:InputType.TYPE_TEXT_FLAG_MULTI_LINE));
        if(lines!=1){e.setMinLines(lines);e.setMaxLines(lines+5);e.setGravity(Gravity.TOP|Gravity.START);}
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(lines>1?60000:600)});
        e.setText(value);
        e.setBackground(Design.action(this,p.card,p.edge,p.accent,15));
        e.setPadding(dp(14),dp(13),dp(14),dp(13));
        return add(e,6);
    }
    EditText secret(String name){
        EditText e=field(name,"",1);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);return e;
    }
    String val(EditText e){return e.getText().toString().trim();}
    TextView button(String title,boolean primary,Runnable action){
        TextView b=label(title,15,primary?OnePalette.foreground(p.accent):p.accent,true);
        b.setBackground(Design.action(this,primary?p.accent:p.card,primary?0:p.edge,p.accent,16));
        b.setGravity(Gravity.CENTER);b.setMinHeight(dp(50));b.setPadding(dp(14),dp(12),dp(14),dp(12));
        click(b,action);return add(b,10);
    }
    TextView picker(String title,String[] values,int initial,java.util.function.IntConsumer selected){
        add(label(title,14,p.muted,true),15);
        TextView control=label(values[initial],16,p.ink,true);
        control.setGravity(Gravity.CENTER_VERTICAL);control.setPadding(dp(15),dp(14),dp(15),dp(14));
        control.setCompoundDrawablesRelativeWithIntrinsicBounds(null,null,Design.glyph(this,R.drawable.drop_down,p.muted,18),null);
        control.setBackground(Design.action(this,p.card,p.edge,p.accent,15));control.setMinHeight(dp(50));
        click(control,()->StudioUI.menu(this,title,values,n->{control.setText(values[n]);selected.accept(n);}));
        return add(control,6);
    }
    void message(String s){
        status.setText(s);status.setVisibility(s.isEmpty()?View.GONE:View.VISIBLE);
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    void confirm(String title,String text,String yes,Runnable action){
        new FieldDialog(this).setTitle(title).setMessage(text).setNegativeButton("Отмена",null)
            .setPositiveButton(yes,(d,n)->{if(!busy)action.run();}).show();
    }
    <T> void work(Callable<T> job,Consumer<T> done){
        if(busy)return;
        busy=true;message("Выполняется…");
        if(!StudioUI.submit(this,()->{
            try{
                T response=job.call();
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing())return;
                    busy=false;message("");done.accept(response);
                });
            }catch(Exception|StackOverflowError e){
                String msg=e instanceof AiNet.Problem?e.getMessage():e instanceof java.security.GeneralSecurityException?
                    "Не удалось открыть защищённую память":e instanceof java.net.SocketTimeoutException?
                    "Источник не ответил вовремя":e instanceof java.nio.charset.CharacterCodingException?"Выберите текст в UTF-8":
                    e instanceof org.json.JSONException?"Не удалось разобрать ответ источника":
                    "Операция не завершена. Проверьте данные, сеть и права доступа.";
                runOnUiThread(()->{if(!isDestroyed()&&!isFinishing()){busy=false;message(msg);}});
            }
        })){busy=false;message("");}
    }
    private Consumer<Uri> imported;
    private byte[] exportData;
    private Runnable onSaved;
    String displayName(Uri uri){
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))return clip(c.getString(0).replaceAll("[/\\\\\\p{Cntrl}]","_"),180);
        }catch(Exception ignored){}
        return "Фрагмент";
    }
    @SuppressWarnings("deprecation") void pick(Consumer<Uri> callback){
        imported=callback;
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),41);}
        catch(ActivityNotFoundException e){toast("Нет приложения для открытия файлов");imported=null;}
    }
    @SuppressWarnings("deprecation") void export(String name,String text){
        exportBytes(name,"text/plain",bytes(text),()->toast("Файл сохранён"));
    }
    @SuppressWarnings("deprecation") void exportBytes(String name,String mime,byte[] data,Runnable saved){
        exportData=data;onSaved=saved;
        try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime)
            .putExtra(Intent.EXTRA_TITLE,name),42);}
        catch(ActivityNotFoundException e){toast("Нет приложения для сохранения");exportData=null;onSaved=null;}
    }
    @SuppressWarnings("deprecation") @Override protected void onActivityResult(int code,int ok,Intent intent){
        super.onActivityResult(code,ok,intent);
        Consumer<Uri> callback=imported;byte[] data=exportData;Runnable saved=onSaved;onSaved=null;
        imported=null;exportData=null;
        if(ok!=RESULT_OK||intent==null||intent.getData()==null)return;
        Uri uri=intent.getData();
        if(!"content".equals(uri.getScheme())){toast("Нужен системный поставщик документов");return;}
        if(code==41&&callback!=null)callback.accept(uri);
        else if(code==42&&data!=null)work(()->{
            try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                require(out!=null,"Не удалось записать файл");out.write(data);
            }return true;
        },okWritten->saved.run());
        else toast("Выберите файл заново");
    }
}
