package ru.reader;
import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.widget.*;
import android.graphics.drawable.*;
import android.graphics.*;
import android.view.*;
import java.util.*;
import java.io.*;
import java.util.function.*;
import java.util.concurrent.Callable;

abstract class Desk extends Activity {
    SharedPreferences prefs;
    LinearLayout body;TextView info;
    final int ink=0xffF8CB85;
    int dp(int v){return (int)(v*getResources().getDisplayMetrics().density);}
    protected void onCreate(Bundle b){
        super.onCreate(b);prefs=getSharedPreferences("data.reader",0);
        ScrollView page=new ScrollView(this);page.setFillViewport(true);
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{Color.rgb(10+Color.red(ink)/14,18+Color.green(ink)/14,29+Color.blue(ink)/14),0xff0b1422,0xff0b1422}));
        body=new LinearLayout(this);body.setOrientation(1);
        int margin=Math.max(dp(18),(getResources().getDisplayMetrics().widthPixels-dp(660))/2);
        body.setPadding(margin,dp(22),margin,dp(32));page.addView(body);
        page.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        getWindow().setStatusBarColor(0xff111f2d);getWindow().setNavigationBarColor(0xff0b1422);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles=new LinearLayout(this);titles.setOrientation(LinearLayout.VERTICAL);
        header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        TextView type=new TextView(this);type.setText("ЧТЕНИЕ ВСЛУХ");type.setLetterSpacing(.10f);
        type.setTextSize(11);type.setTextColor(ink);type.setTypeface(Typeface.DEFAULT_BOLD);titles.addView(type);
        TextView title=new TextView(this);title.setText("Читатель");title.setTextSize(32);title.setTextColor(Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);titles.addView(title);
        View mark=new View(this){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            protected void onDraw(Canvas c){
                c.scale(getWidth()/48f,getHeight()/48f);
                p.setColor(ink);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(2.5f);
                c.drawRoundRect(9,9,38,39,4,4,p);c.drawLine(16,9,16,39,p);c.drawLine(22,17,31,17,p);c.drawLine(22,24,28,24,p);
            }
        };
        GradientDrawable badge=new GradientDrawable();badge.setColor((ink&0xffffff)|0x17000000);
        badge.setCornerRadius(dp(17));mark.setBackground(badge);header.addView(mark,dp(50),dp(50));
        body.addView(header,-1,-2);
        info=label("",15,0xffc3d3e6);info.setLineSpacing(dp(2),1);
        info.setPadding(0,dp(10),0,dp(10));setContentView(page);
        try{init();ru.tools.StudioUI.reveal(body);}catch(Exception e){error(e);}
    }
    abstract void init()throws Exception;
    TextView label(String s,int size,int color){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(6),0,dp(9));body.addView(v,-1,-2);return v;
    }
    TextView key(String s,Runnable action){
        boolean first=body.getChildCount()==2;TextView v=label(s,16,first?0xff081721:0xffeff5ff);
        v.setBackground(ru.tools.StudioUI.action(v,first?ink:0xff192b3f,first?Color.WHITE:ink,dp(16)));
        v.setMinHeight(dp(54));v.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);v.setFocusable(true);
        v.setPaddingRelative(dp(18),dp(13),dp(17),dp(13));v.setCompoundDrawablePadding(dp(10));
        if(first)v.setTypeface(Typeface.DEFAULT_BOLD);
        Drawable arrow=new Drawable(){
            final Paint line=new Paint(Paint.ANTI_ALIAS_FLAG);
            public void draw(Canvas c){
                c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/20f,getBounds().height()/20f);
                line.setColor(first?0xff081721:ink);line.setStrokeWidth(2);line.setStrokeCap(Paint.Cap.ROUND);
                if(first)c.drawLine(3,10,16,10,line);c.drawLine(10,4,16,10,line);c.drawLine(16,10,10,16,line);c.restore();
            }
            public void setAlpha(int alpha){line.setAlpha(alpha);}
            public void setColorFilter(ColorFilter f){line.setColorFilter(f);}
            public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        };
        arrow.setBounds(0,0,dp(18),dp(18));v.setCompoundDrawablesRelative(null,null,arrow,null);
        v.setOnClickListener(x->{try{action.run();}catch(Exception e){error(e);}});
        ((LinearLayout.LayoutParams)v.getLayoutParams()).topMargin=dp(9);return v;
    }
    void say(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void error(Exception e){say("Ошибка • "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()));}
    void show(String title,String msg){TextView t=new TextView(this);t.setText(msg);t.setTextIsSelectable(true);t.setPadding(40,20,40,20);ScrollView v=new ScrollView(this);v.addView(t);new ru.tools.FieldDialog(this).setTitle(title).setView(v).setPositiveButton("Закрыть",null).show();}
    void ask(String title,String value,Consumer<String> cb){
        EditText t=new EditText(this);t.setText(value);t.setMaxLines(7);
        new ru.tools.FieldDialog(this).setTitle(title).setView(t).setNegativeButton("Отмена",null).setPositiveButton("Готово",(d,n)->{try{cb.accept(t.getText().toString().trim());}catch(Exception e){error(e);}}).show();
    }
    void menu(String title,String[] items,IntConsumer cb){
        if(items.length==0){say("Пока пусто");return;}
        ru.tools.StudioUI.menu(this,title,items,n->{try{cb.accept(n);}catch(Exception e){error(e);}});
    }
    void confirm(String msg,Runnable yes){new ru.tools.FieldDialog(this).setMessage(msg).setNegativeButton("Отмена",null).setPositiveButton("Продолжить",(d,i)->yes.run()).show();}
    <T>void work(Callable<T> job,Consumer<T> done){
        if(!ru.tools.StudioUI.submit(this,()->{try{T v=job.call();runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())try{done.accept(v);}catch(Exception e){error(e);}});}
        catch(Exception e){runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())error(e);});}}))onQueueFull();
    }
    void onQueueFull(){}
    String get(String k){return prefs.getString(k,"");}
    void put(String k,String s){prefs.edit().putString(k,s).apply();}
    static String text(InputStream in)throws Exception{
        try(InputStream s=in;ByteArrayOutputStream b=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;
            while((n=s.read(buf))>0){if(b.size()+n>4000000)throw new IOException("Лимит текста 4 МБ");b.write(buf,0,n);}
            try {
                return java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                    .decode(java.nio.ByteBuffer.wrap(b.toByteArray())).toString();
            } catch (java.nio.charset.CharacterCodingException malformed) {
                throw new IOException("Сохраните документ в кодировке UTF-8",malformed);
            }
        }
    }
    void pick(String mime,int id){startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE),id);}
    void save(String name,String mime,int id){startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime).putExtra(Intent.EXTRA_TITLE,name),id);}
    void persist(Uri u){try{getContentResolver().takePersistableUriPermission(u,1);}catch(Exception e){say("Доступ только до перезапуска");}}
    void open(Intent i){try{startActivity(i);}catch(Exception e){say("Нет совместимого приложения");}}
}
