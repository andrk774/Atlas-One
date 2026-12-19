package ru.atlas.one;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.*;
import android.widget.*;
import ru.tools.SystemBars;

/** Apply launcher surfaces to section landing pages, leaving media, maps and dialogs alone. */
public final class SectionAppearance {
    private final boolean light;
    private final int window,card;
    private SectionAppearance(int mode){
        light=mode==1;
        window=light?0xffeff4f9:Color.BLACK;
        card=light?Color.WHITE:0xff101010;
    }
    public static int mode(Context c){
        String t=c.getSharedPreferences("atlas.one.launcher",0).getString("theme","Тёмная");
        if("AMOLED".equals(t))return 2;
        if("Системная".equals(t))return (c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES?0:1;
        return "Светлая".equals(t)?1:0;
    }
    public static void install(Activity a){
        boolean landing=false;
        for(Section s:Section.values())if(s.screen==a.getClass()){landing=true;break;}
        if(!landing)return;
        int m=mode(a);
        ViewGroup content=a.findViewById(android.R.id.content);
        if(content.getTag(R.id.section_theme)!=null)return;
        content.setTag(R.id.section_theme,m);
        SectionAppearance style=m==0?null:new SectionAppearance(m);
        if(style!=null){
            SystemBars.colors(a.getWindow(),style.window,style.window);
            SystemBars.lightIconsOnDark(a.getWindow(),!style.light,!style.light);
            content.setBackgroundColor(style.window);
        }
        Runnable refresh=()->paint(content,style,0);
        refresh.run();
        content.getViewTreeObserver().addOnGlobalLayoutListener(refresh::run);
    }
    private static void paint(View v,SectionAppearance style,int level){
        if(v instanceof android.webkit.WebView||v instanceof SurfaceView||v instanceof TextureView)return;
        if(v.hasOnClickListeners()&&v.isEnabled()&&!v.isFocusable())v.setFocusable(true);
        if(style!=null&&level>0){
            Drawable bg=v.getBackground();
            if(bg!=v.getTag(R.id.section_surface)||v.getTag(R.id.section_theme)==null){
                style.surface(v,bg,level);
                v.setTag(R.id.section_surface,v.getBackground());
                v.setTag(R.id.section_theme,style.light);
            }
        }
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++)paint(group.getChildAt(i),style,level+1);
        }
    }
    void surface(View v,Drawable bg,int level){
        if(v instanceof ImageView){
            if(light&&v.hasOnClickListeners())((ImageView)v).setColorFilter(bg instanceof GradientDrawable?0xff80eacc:0xff00695d);
            return;
        }
        if(v.hasOnClickListeners()&&!(v instanceof EditText)&&!(v instanceof CompoundButton)&&bg instanceof RippleDrawable){
            v.setBackground(ru.tools.StudioUI.action(v,card,light?0xff00695d:0xff80eacc,
                Math.round(15*v.getResources().getDisplayMetrics().density)));
        }else if(bg instanceof ColorDrawable&&Color.alpha(((ColorDrawable)bg).getColor())==255){
            v.setBackgroundColor(level<=2?window:card);
        }else if(bg instanceof GradientDrawable){
            GradientDrawable g=(GradientDrawable)bg.mutate();
            if(level==1||(g.getColor()!=null&&Color.alpha(g.getColor().getDefaultColor())==255))
                g.setColor(level==1?window:card);
            else if(Build.VERSION.SDK_INT>=29&&g.getColors()!=null)
                g.setColors(new int[]{card,card});
        }
        if(v instanceof TextView){
            TextView t=(TextView)v;
            int ink=light?0xff142339:0xffeef5ff;
            if(t.hasOnClickListeners())ink=light?0xff00695d:0xff80eacc;
            t.setTextColor(ink);
            t.setHintTextColor(light?0xff53667d:0xffaebdd0);
            for(Drawable d:t.getCompoundDrawables())if(d!=null)d.mutate().setTint(ink);
        }
    }
}
