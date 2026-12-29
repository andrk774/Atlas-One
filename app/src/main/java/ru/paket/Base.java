package ru.paket;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.function.Consumer;
abstract class Base extends ru.tools.BackActivity {
    int bg=0xff0c1018,card=0xff192131,white=0xfff7f9ff,dim=0xffa9b7cd;
    int accent;
    LinearLayout body;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable fill(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    LinearLayout box(boolean row){LinearLayout l=new LinearLayout(this);l.setOrientation(row?0:1);if(row)l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView label(String s,int size,int color){
        TextView v=new TextView(this);v.setText(s);v.setTextColor(color);v.setTextSize(size);
        v.setGravity(Gravity.CENTER_VERTICAL);v.setPadding(0,dp(4),0,dp(4));return v;
    }
    TextView button(String name,boolean primary,Runnable fn){
        TextView v=label(name,15,primary?bg:white);v.setGravity(Gravity.CENTER);v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setBackground(ru.tools.StudioUI.action(v,primary?accent:card,primary?white:accent,dp(16)));
        v.setPadding(dp(12),dp(9),dp(12),dp(9));v.setMinHeight(dp(50));v.setOnClickListener(x->fn.run());v.setFocusable(true);return v;
    }
    void flex(LinearLayout row,View v){row.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    void space(LinearLayout row,int n){row.addView(new Space(this),dp(n),dp(n));}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    LinearLayout heading;
    TextView screen(String title,String sub,int tint,boolean scroll){
        accent=tint;if(ru.tools.Hub.prefs(this).contains("theme")){ru.tools.Hub style=new ru.tools.Hub(this,"x","x",()->{});accent=style.accent();bg=style.background();}body=box(false);body.setPadding(dp(18),dp(16),dp(18),dp(14));
        View root=body;if(scroll){ScrollView host=new ScrollView(this);host.addView(body);root=host;}
        root.setBackgroundColor(bg);
        root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Rect bounds=ru.tools.SystemBars.edges(i);v.setPadding(v==body?dp(18)+bounds.left:bounds.left,bounds.top+(v==body?dp(16):0),bounds.right+(v==body?dp(18):0),bounds.bottom+(v==body?dp(14):0));return i;
        });
        setContentView(root);heading=box(true);
        heading.addView(ru.atlas.one.Design.back(this,new ru.atlas.one.OnePalette(this),this::navigateBack));
        TextView name=label(title,26,white);name.setTypeface(Typeface.DEFAULT_BOLD);
        if(Build.VERSION.SDK_INT>=28)name.setAccessibilityHeading(true);
        flex(heading,name);body.addView(heading);
        if(!sub.isEmpty()){body.addView(label(sub,14,accent));space(body,12);}
        return name;
    }
    interface Work<T>{T run()throws Exception;}
    <T> void job(Work<T> work,Consumer<T> finish){enqueue(work,finish);}
    <T> boolean enqueue(Work<T> work,Consumer<T> finish){
        return ru.tools.StudioUI.submit(this,()->{
            try{T result=work.run();runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())finish.accept(result);});}
            catch(Exception e){runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())toast("Ошибка • "+(e.getMessage()==null?"Проверьте доступ и свободное место":e.getMessage()));});}
        });
    }
    static long copy(InputStream in,OutputStream out,long limit)throws IOException{
        byte[] b=new byte[65536];int n;long total=0;
        if(in==null)throw new IOException("Файл недоступен");
        while((n=in.read(b))!=-1){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Копирование отменено");
            if(n==0)throw new IOException("Поток не возвращает данные");
            if(n>limit-total)throw new IOException("Недостаточно места или файл слишком большой");
            total+=n;out.write(b,0,n);
        }
        return total;
    }
    void menu(String title,String[] names,java.util.function.IntConsumer choose){
        ru.tools.StudioUI.menu(this,title,names,choose);
    }
}
