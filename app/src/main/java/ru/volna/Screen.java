package ru.volna;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

abstract class Screen extends Activity {
    int BG=0xff090e1c, CARD=0xff1a2339, MINT=0xff63ebcb, WHITE=0xfff6faff, DIM=0xffa8bacb;
    static final int FULL=-1, AUTO=-2;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    View menuAnchor;
    AudioCenter center;
    void openAudioCenter(){
        if(kids()||center!=null||this instanceof Player&&((Player)this).hidden)return;
        center=new AudioCenter(this);center.show();
    }
    @Override public void onRequestPermissionsResult(int id,String[] names,int[] results){
        super.onRequestPermissionsResult(id,names,results);
        if(center!=null)center.permission(id,results.length>0&&results[0]==0);
    }
    @Override protected void onStop(){
        if(center!=null)center.dismiss();
        super.onStop();
    }
    int style,profile;
    protected void onCreate(android.os.Bundle b){
        super.onCreate(b);
        profile=getSharedPreferences("account",0).getInt("profile",0);
        int global=ru.atlas.one.SectionAppearance.mode(this);
        style=prefs().getInt("style",global==1?11:global==2?3:0);if(style<0||style>=Style.colors.length)style=0;
        int[] colors=Style.colors[style];
        BG=0xff000000|colors[0];CARD=(style==2?0xaa000000:0xff000000)|colors[1];
        int accent=prefs().getInt("accent",0);
        MINT=0xff000000|(accent==0?colors[2]:accent);
        if(this instanceof Home&&!prefs().contains("style")){
            ru.atlas.one.OnePalette palette=new ru.atlas.one.OnePalette(this);
            BG=palette.window;CARD=palette.card;WHITE=palette.ink;DIM=palette.muted;if(accent==0)MINT=palette.accent;
        }
        if(style==11){
            if(this instanceof Home){WHITE=0xff142337;DIM=0xff394965;
                ru.tools.SystemBars.lightIconsOnDark(getWindow(),false,true);}
            else{CARD=0xff263249;BG=0xff090e1c;MINT=0xff73e9da;}
        }
    }
    String library(){return profile==0?"library":"library"+profile;}
    SharedPreferences prefs(){return getSharedPreferences(library(),0);}
    boolean flag(String key){return prefs().getBoolean(key,key.equals("motion")||key.equals("autoplay"));}
    String option(String key,String name){return (flag(key)?"✓  ":"○  ")+name;}
    void choose(String title,String[] items,java.util.function.IntConsumer fn){
        Drop.show(this,null,title,items,-1,fn);
    }
    void ask(String title,String hint,java.util.function.Consumer<String> fn){
        EditText t=new EditText(this);t.setHint(hint);t.setSingleLine();
        new ru.tools.FieldDialog(this).setTitle(title).setView(t).setNegativeButton("Отмена",null)
            .setPositiveButton("ОК",(d,i)->{String v=t.getText().toString().trim();if(!v.isEmpty())fn.accept(v);}).show();
    }
    LinearLayout box(boolean row){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(row?0:1); l.setGravity(row?Gravity.CENTER_VERTICAL:Gravity.START);
        return l;
    }
    GradientDrawable bg(int c){
        GradientDrawable g=new GradientDrawable(); g.setColor(c); g.setCornerRadius(dp(style==5?4:style==7?8:style==2?23:15));
        if(c==CARD&&(style==2||style==1||style==10))g.setStroke(dp(1),MINT&0x55ffffff); return g;
    }
    TextView label(String s,int size,int color){
        TextView t=new TextView(this); t.setText(s); t.setTextColor(color); t.setTextSize(size);
        t.setGravity(Gravity.CENTER_VERTICAL); return t;
    }
    void focus(View v){
        v.setOnFocusChangeListener((view,on)->{
            GradientDrawable ring=bg(0x00000000);
            ring.setStroke(dp(2),WHITE);
            view.setForeground(on?ring:null);
        });
    }
    void reveal(View v){
        ru.tools.StudioUI.reveal(v);
    }
    java.io.File recordings(){
        java.io.File dir=getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES);
        java.io.File root=dir==null?getFilesDir():dir;
        if(profile==0)return root;
        java.io.File path=new java.io.File(root,library());path.mkdirs();return path;
    }
    boolean kids(){return prefs().contains("pin");}
    TextView button(String s,boolean accent,View.OnClickListener click){
        TextView t=label(s,15,accent?(Color.luminance(MINT)>.35?0xff091024:0xffffffff):WHITE);
        t.setGravity(Gravity.CENTER); t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(12),dp(9),dp(12),dp(9)); t.setMinHeight(dp(48));
        t.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x44889999),bg(accent?MINT:CARD),null));
        focus(t);t.setOnClickListener(click); t.setFocusable(true); return t;
    }
    void flex(LinearLayout l, View v){
        l.addView(v,new LinearLayout.LayoutParams(0,AUTO,1));
    }
    void gap(LinearLayout l,int size){l.addView(new Space(this),dp(size),dp(size));}
    void hint(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}
