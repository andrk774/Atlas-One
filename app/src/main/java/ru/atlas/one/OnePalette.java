package ru.atlas.one;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import androidx.core.graphics.ColorUtils;
import ru.tools.SystemBars;

/** The dashboard and tools use the same surface, text and contrast pairs. */
public final class OnePalette {
    static final String PREFS = "atlas.one.launcher";
    static final String[] ACCENTS = {"Мята", "Синий", "Лиловый", "Оранжевый", "Из обоев", "Свой цвет"};
    private static final int[] DAY = {0xff00695e,0xff125bc1,0xff673cb2,0xff9c4105};
    private static final int[] NIGHT = {0xff70e5cc,0xff91caff,0xffd5b9ff,0xffffbe85};
    public final boolean light;
    public final int window, card, ink, muted, edge, accent;

    static long boundary(java.util.Calendar now){
        java.util.Calendar next=(java.util.Calendar)now.clone();
        int h=now.get(java.util.Calendar.HOUR_OF_DAY);
        if(h>=22)next.add(java.util.Calendar.DATE,1);
        next.set(java.util.Calendar.HOUR_OF_DAY,h<7||h>=22?7:22);next.set(java.util.Calendar.MINUTE,0);
        next.set(java.util.Calendar.SECOND,0);next.set(java.util.Calendar.MILLISECOND,0);return next.getTimeInMillis();
    }
    static String effective(android.content.SharedPreferences p,java.util.Calendar now){
        int mode=p.getInt("night.mode",0);
        if(mode==0||p.getLong("night.override",0)>now.getTimeInMillis())return p.getString("theme","Тёмная");
        int hour=now.get(java.util.Calendar.HOUR_OF_DAY);
        return hour>=7&&hour<22?"Светлая":mode==2?"AMOLED":mode==3?"Сумерки":"Тёмная";
    }
    public OnePalette(Context c) {
        this(c,effective(c.getSharedPreferences(PREFS,0),java.util.Calendar.getInstance()),c.getSharedPreferences(PREFS,0).getInt("accent",0));
    }
    OnePalette(Context c,String theme,int index){
        this(c,theme,index,c.getSharedPreferences(PREFS,0).getInt("accentSeed",0xff8364e8));
    }
    OnePalette(Context c,String theme,int index,int custom){
        int mode="Светлая".equals(theme)?1:"AMOLED".equals(theme)?2:"Системная".equals(theme)&&
            (c.getResources().getConfiguration().uiMode&48)==16?1:0;
        light = mode == 1;
        boolean dusk="Сумерки".equals(theme);
        int seed=index==4?systemSeed(c):custom|0xff000000;
        boolean dynamic=index==4||index==5;
        int bg = dusk ? 0xff212134 : light ? 0xfff3f6fb : mode == 2 ? Color.BLACK : 0xff0c1320;
        int panel = dusk ? 0xff313149 : light ? Color.WHITE : mode == 2 ? 0xff0a0a0a : 0xff192436;
        int rule = dusk ? 0xff484863 : light ? 0xffdde6f0 : mode == 2 ? 0xff2d2d2d : 0xff2a384d;
        window=dynamic&&mode!=2?ColorUtils.blendARGB(bg,seed,.045f):bg;
        card=dynamic?ColorUtils.blendARGB(panel,seed,.065f):panel;
        edge=dynamic?ColorUtils.blendARGB(rule,seed,.16f):rule;
        ink = dusk ? 0xffeeebff : light ? 0xff172a43 : 0xfff2f6ff;
        muted = dusk ? 0xffc4bddc : light ? 0xff53677e : 0xffafc0d6;
        
        accent = dynamic?contrast(seed,card,window):dusk&&index==0?0xffc1adff:(light ? DAY : NIGHT)[index >= 0 && index < DAY.length ? index : 0];
    }

    public int track(){
        return ColorUtils.blendARGB(card,muted,light?.86f:.68f);
    }

    static int systemSeed(Context c){
        if(android.os.Build.VERSION.SDK_INT>=31)
            return c.getColor(android.R.color.system_accent1_500);
        return 0xff4085c8;
    }
    static int contrast(int color,int surface,int bg){
        int end=foreground(surface);
        for(int n=0;n<=40;n++){
            int trial=ColorUtils.blendARGB(color,end,n/40f);
            if(ColorUtils.calculateContrast(trial,surface)>=4.5&&ColorUtils.calculateContrast(trial,bg)>=4.5)return trial;
        }
        return end;
    }
    public void apply(Activity a) {
        SystemBars.colors(a.getWindow(),window,window);
        SystemBars.lightIconsOnDark(a.getWindow(),!light,!light);
    }

    /** Preserve the hue as far as possible for icons, including user-selected colors. */
    public static int icon(int tint, int background) {
        int target = foreground(background);
        for (int i=0; i<10; i++) {
            int color = ColorUtils.blendARGB(tint,target,i/10f);
            if (ColorUtils.calculateContrast(color,background) >= 3.1) return color;
        }
        return target;
    }

    public static int foreground(int color) {
        return ColorUtils.calculateContrast(Color.WHITE,color) >= 4.5 ? Color.WHITE : Color.BLACK;
    }
}
