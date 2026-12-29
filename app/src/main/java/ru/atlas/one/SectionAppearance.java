package ru.atlas.one;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.*;
import android.widget.*;
import ru.tools.Fields;

/** Apply the active palette to legacy surfaces and new children, never to media or colour samples. */
public final class SectionAppearance {
    private final OnePalette p;
    private final boolean sheet;
    private final int accent;
    private SectionAppearance(Activity a,Section section){
        p=new OnePalette(a);
        sheet=a instanceof SheetPage||a instanceof Peer;
        accent=section==Section.CAPTURE?Design.readable(0xffff9b8a,p.card):p.accent;
    }
    public static int mode(Context c){
        String t=c.getSharedPreferences("atlas.one.launcher",0).getString("theme","Тёмная");
        if("AMOLED".equals(t))return 2;
        if("Системная".equals(t))return (c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES?0:1;
        return "Светлая".equals(t)?1:0;
    }
    public static void install(Activity a){
        Section section=null;
        for(Section s:Section.values())if(s.screen==a.getClass()){section=s;break;}
        if(section==null&&!(a instanceof SheetPage||a instanceof Peer||a instanceof LimitsActivity))return;
        ViewGroup content=a.findViewById(android.R.id.content);
        if(content.getTag(R.id.section_theme)!=null)return;
        SectionAppearance style=new SectionAppearance(a,section);
        content.setTag(R.id.section_theme,style);
        style.p.apply(a);
        content.setBackgroundColor(style.p.window);
        // These pages own their native palettes, including the user's custom media themes.
        if(section==Section.KNOWLEDGE||section==Section.AI||section==Section.MEDIA||section==Section.ROAD||section==Section.DEVICES||section==Section.LUMEN)return;
        Runnable refresh=()->style.paint(content,0);
        refresh.run();
        content.getViewTreeObserver().addOnGlobalLayoutListener(refresh::run);
    }
    private void paint(View v,int level){
        if(v.getTag(R.id.design_managed)!=null||v instanceof android.webkit.WebView||v instanceof SurfaceView||v instanceof TextureView)return;
        if(v.hasOnClickListeners()&&v.isEnabled()&&!v.isFocusable())v.setFocusable(true);
        if(level>0){
            Drawable bg=v.getBackground();
            if(bg!=v.getTag(R.id.section_surface)||v.getTag(R.id.section_theme)==null){
                surface(v,bg,level);
                v.setTag(R.id.section_surface,v.getBackground());
                v.setTag(R.id.section_theme,Boolean.TRUE);
            }
        }
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++)paint(group.getChildAt(i),level+1);
        }
    }
    private static int solid(Drawable bg){
        if(bg instanceof ColorDrawable)return ((ColorDrawable)bg).getColor();
        if(bg instanceof GradientDrawable){
            ColorStateList fill=((GradientDrawable)bg).getColor();
            return fill==null?0:fill.getDefaultColor();
        }
        if(bg instanceof RippleDrawable&&((RippleDrawable)bg).getNumberOfLayers()>0)
            return solid(((RippleDrawable)bg).getDrawable(0));
        if(bg instanceof StateListDrawable)return solid(bg.getCurrent());
        return 0;
    }
    private int foreground(int old){
        if(old==Fields.INK||old==0xff214465||old==0xff202938)return p.ink;
        if(old==Fields.LABEL)return p.muted;
        if(old==Fields.BLUE||old==0xff144f9b)return accent;
        if(old==0xffa03434||old==0xffaf3241)return p.light?0xffaa2935:0xffff9c9c;
        int r=Color.red(old),g=Color.green(old),b=Color.blue(old);
        if(Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))>55)return Design.readable(old,p.card);
        return Color.luminance(old)>.8?p.ink:p.muted;
    }
    private void surface(View v,Drawable bg,int level){
        Context c=v.getContext();
        if(v instanceof SeekBar){
            SeekBar bar=(SeekBar)v;
            bar.setThumbTintList(ColorStateList.valueOf(accent));
            bar.setProgressTintList(ColorStateList.valueOf(accent));
            bar.setProgressBackgroundTintList(ColorStateList.valueOf(p.track()));
            return;
        }
        if(v instanceof ImageView){
            ImageView icon=(ImageView)v;
            if(icon.getDrawable() instanceof VectorDrawable&&p.light&&icon.getDrawable().getIntrinsicWidth()<=Design.dp(c,32)){
                if(solid(bg)==0xff22504e)icon.setBackground(Design.panel(c,Design.mix(p.card,p.accent,.12f),0,15));
                int original=solid(bg);
                if(Color.alpha(original)==255&&Color.luminance(original)<.12)icon.setBackground(Design.panel(c,Design.mix(p.card,p.accent,.12f),0,15));
                int tone=Color.alpha(original)>0&&Color.alpha(original)<128?Design.readable(original,p.card):accent;
                icon.setColorFilter(tone);
            }
            return;
        }
        if(v instanceof EditText){
            if(!sheet)return;
            EditText edit=(EditText)v;
            edit.setTextColor(p.ink);edit.setHintTextColor(p.muted);
            edit.setBackground(Design.action(c,p.card,p.edge,p.accent,14));
            return;
        }
        int fill=solid(bg);
        if(Build.VERSION.SDK_INT>=24&&bg instanceof GradientDrawable&&((GradientDrawable)bg).getShape()==GradientDrawable.OVAL)return;
        if(v instanceof Spinner){if(v.getForeground()!=null)v.getForeground().mutate().setTint(p.accent);return;}
        if(fill==Fields.RULE&&v.getClass()==View.class){v.setBackgroundColor(p.edge);return;}
        boolean opaque=Color.alpha(fill)==255;
        boolean base=level==1;
        boolean primary=opaque&&v instanceof TextView&&v.hasOnClickListeners()
                &&(fill==0xff155fc5||(!sheet&&Color.luminance(fill)>.34&&Color.luminance(fill)<.96));
        if(base&&bg instanceof ColorDrawable)v.setBackgroundColor(p.window);
        else if(primary){
            v.setBackground(Design.action(c,accent,0,OnePalette.foreground(accent),16));
        }else if(!Fields.hasPaperSurface(v)&&v.hasOnClickListeners()&&!(v instanceof CompoundButton)&&(bg instanceof RippleDrawable||bg instanceof GradientDrawable&&opaque)){
            if(fill!=0||v instanceof TextView)v.setBackground(Design.action(c,p.card,p.edge,accent,16));
        }else if(bg instanceof ColorDrawable&&opaque){
            if(level<=2)v.setBackgroundColor(p.window);
            else if(Color.luminance(fill)<.14)v.setBackgroundColor(p.card);
        }else if(bg instanceof GradientDrawable){
            GradientDrawable shape=(GradientDrawable)bg.mutate();
            if(opaque){
                shape.setColor(base?p.window:p.card);
                if(Fields.hasPaperSurface(v))shape.setStroke(Design.dp(c,1),p.edge);
            }else if(Build.VERSION.SDK_INT>=29&&shape.getColors()!=null){
                shape.setColors(new int[]{Design.mix(p.card,accent,.13f),p.card});
                shape.setStroke(Design.dp(c,1),p.edge);
            }
        }
        if(v instanceof TextView){
            TextView t=(TextView)v;
            if(sheet&&bg instanceof StateListDrawable&&t.hasOnClickListeners()&&!(v instanceof CompoundButton)){
                t.setBackground(Design.action(c,p.card,p.edge,accent,16));
            }
            int old=t.getCurrentTextColor();
            int ink=primary?OnePalette.foreground(accent):foreground(old);
            if(v instanceof CompoundButton){
                CompoundButton cb=(CompoundButton)v;
                ColorStateList check=new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{accent,p.muted});
                if(cb instanceof Switch){
                    ((Switch)cb).setThumbTintList(check);
                    ((Switch)cb).setTrackTintList(ColorStateList.valueOf(Design.mix(p.card,p.muted,.34f)));
                }else cb.setButtonTintList(check);
            }
            if(ink!=old)t.setTextColor(ink);
            for(Drawable d:t.getCompoundDrawablesRelative())if(d!=null&&!(d instanceof BitmapDrawable))
                d.mutate().setTint(primary?ink:accent);
        }
    }
}
