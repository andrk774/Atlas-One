package ru.atlas.one;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.*;
import android.widget.*;
import androidx.core.graphics.ColorUtils;

/** Shared controls for native pages. Keep media, custom tile colours and system dialogs independent. */
public final class Design {
    private Design(){}
    public static int dp(Context c,int value){return Math.round(value*c.getResources().getDisplayMetrics().density);}
    static int mix(int a,int b,float t){return ColorUtils.blendARGB(a,b,t);}
    public static int readable(int source,int surface){
        int ink=source|0xff000000;
        if(ColorUtils.calculateContrast(ink,surface)>=4.55)return ink;
        if(Color.luminance(surface)>.4){
            float[] hsl=new float[3];
            ColorUtils.colorToHSL(ink,hsl);
            if(hsl[1]>.14f){
                hsl[1]=Math.min(.85f,hsl[1]);
                for(hsl[2]=.54f;hsl[2]>.1f;hsl[2]-=.015f){
                    int shade=ColorUtils.HSLToColor(hsl);
                    if(ColorUtils.calculateContrast(shade,surface)>=4.55)return shade;
                }
            }
        }
        int end=Color.luminance(surface)>.4?0xff0a1933:0xfff5faff;
        for(int i=0;i<20;i++){
            int candidate=mix(ink,end,i*.05f);
            if(ColorUtils.calculateContrast(candidate,surface)>=4.55)return candidate;
        }
        return OnePalette.foreground(surface);
    }
    public static <V extends View> V managed(V v){v.setTag(R.id.design_managed,Boolean.TRUE);return v;}
    public static GradientDrawable panel(Context c,int color,int edge,int radius){
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(color);shape.setCornerRadius(dp(c,radius));
        if(edge!=0)shape.setStroke(dp(c,1),edge);
        return shape;
    }
    public static Drawable action(Context c,int surface,int edge,int tint,int radius){
        StateListDrawable states=new StateListDrawable();
        GradientDrawable focus=panel(c,surface,0,radius);
        focus.setStroke(dp(c,2),tint);
        states.addState(new int[]{android.R.attr.state_focused},focus);
        states.addState(new int[]{-android.R.attr.state_enabled},panel(c,surface,edge,radius));
        states.addState(new int[0],panel(c,surface,edge,radius));
        return new RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(tint,43)),states,panel(c,Color.WHITE,0,radius));
    }
    public static Drawable glyph(Context c,int res,int tint,int size){
        Drawable d=c.getDrawable(res).mutate();
        d.setTint(tint);d.setBounds(0,0,dp(c,size),dp(c,size));return d;
    }
    public static ImageButton back(Activity a,OnePalette p,Runnable exit){
        ImageButton b=managed(new ImageButton(a));
        b.setContentDescription("Назад");
        b.setImageDrawable(glyph(a,R.drawable.bt_back,p.ink,22));
        b.setBackground(action(a,p.card,p.edge,p.accent,16));
        b.setOnClickListener(v->exit.run());
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(a,48),dp(a,48));
        params.setMarginEnd(dp(a,12));b.setLayoutParams(params);return b;
    }

    // Rounded colour wash with a small contour motif. Paint and clipping path are reused on redraw.
    static final class Contours extends Drawable {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path clip=new Path();
        final RectF frame=new RectF(),oval=new RectF();
        final int base,tint,radius;
        final boolean large;
        Shader shade;
        Contours(Context c,int base,int tint,int radius,boolean large){
            this.base=base;this.tint=tint;this.radius=dp(c,radius);this.large=large;
            paint.setStrokeWidth(Math.max(1,c.getResources().getDisplayMetrics().density*.95f));
        }
        @Override protected void onBoundsChange(Rect b){
            frame.set(b);clip.rewind();
            if(b.isEmpty())return;
            clip.addRoundRect(frame,radius,radius,Path.Direction.CW);
            shade=new LinearGradient(b.left,b.bottom,b.right,b.top,base,mix(base,tint,large?.18f:.095f),Shader.TileMode.CLAMP);
        }
        @Override public void draw(Canvas canvas){
            if(frame.isEmpty())return;
            int save=canvas.save();
            canvas.clipPath(clip);
            paint.setStyle(Paint.Style.FILL);paint.setShader(shade);canvas.drawRect(frame,paint);paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            float h=Math.min(frame.height(),frame.width());
            float x=frame.right+h*.06f,y=frame.top-h*.11f;
            canvas.rotate(28,x,y);
            for(int i=0;i<5;i++){
                float r=h*((large?.48f:.29f)+i*(large?.105f:.063f));
                oval.set(x-r*1.35f,y-r,x+r*1.35f,y+r);
                paint.setColor(ColorUtils.setAlphaComponent(tint,(large?44:29)-i*5));
                canvas.drawOval(oval,paint);
            }
            canvas.restoreToCount(save);
        }
        @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
        @Override public void setAlpha(int value){paint.setAlpha(value);invalidateSelf();}
        @SuppressWarnings("deprecation") @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    public static Drawable banner(Context c,OnePalette p,int tint){
        return new Contours(c,p.card,tint,22,true);
    }
    static Drawable tile(Context c,OnePalette p,int tint){
        StateListDrawable states=new StateListDrawable();
        GradientDrawable line=panel(c,Color.TRANSPARENT,0,20);line.setStroke(dp(c,3),p.accent);
        states.addState(new int[]{android.R.attr.state_focused},new LayerDrawable(new Drawable[]{new Contours(c,p.card,tint,20,false),line}));
        states.addState(new int[0],new Contours(c,p.card,tint,20,false));
        return new RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(tint,45)),states,panel(c,Color.WHITE,0,20));
    }
    /** Reusable header, description and menu for the six task lists. */
    public static final class Tasks {
        private final Activity a;
        private final OnePalette p;
        private final int accent;
        public final LinearLayout body;
        public final TextView info;
        private int index;
        public Tasks(Activity a,String category){
            this.a=a;
            p=new OnePalette(a);p.apply(a);
            Section item=null;
            for(Section s:Section.values())if(s.screen.isInstance(a)){item=s;break;}
            if(item==null)throw new IllegalArgumentException("Unknown Atlas section");
            accent=readable(item.tint,p.card);
            ScrollView host=managed(new ScrollView(a));host.setFillViewport(true);
            host.setBackgroundColor(p.window);host.setVerticalScrollBarEnabled(false);
            host.setOnApplyWindowInsetsListener((v,i)->{
                Rect bounds=ru.tools.SystemBars.edges(i);
                v.setPadding(bounds.left,bounds.top,bounds.right,bounds.bottom);return i;
            });
            body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);
            int pad=Math.max(dp(a,16),dp(a,(a.getResources().getConfiguration().screenWidthDp-680)/2));
            body.setPadding(pad,dp(a,14),pad,dp(a,32));host.addView(body);
            LinearLayout header=new LinearLayout(a);header.setGravity(Gravity.CENTER_VERTICAL);
            header.addView(back(a,p,a::finish));
            LinearLayout stack=new LinearLayout(a);stack.setOrientation(LinearLayout.VERTICAL);
            TextView subtitle=word(category,11,accent,true);subtitle.setLetterSpacing(.08f);stack.addView(subtitle);
            TextView title=word(item.label,27,p.ink,true);
            if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);
            stack.addView(title);
            header.addView(stack,new LinearLayout.LayoutParams(0,-2,1));
            ImageView emblem=new ImageView(a);emblem.setImageDrawable(glyph(a,item.icon,accent,26));
            emblem.setBackground(panel(a,mix(p.card,item.tint,.16f),0,17));
            emblem.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            if(a.getResources().getConfiguration().screenWidthDp>=350)header.addView(emblem,dp(a,50),dp(a,50));
            body.addView(header,-1,-2);
            info=word("",15,p.muted,false);info.setPadding(dp(a,2),dp(a,15),dp(a,2),dp(a,11));
            info.setLineSpacing(dp(a,3),1);body.addView(info,-1,-2);a.setContentView(host);
        }
        private TextView word(String s,int size,int ink,boolean bold){
            TextView t=new TextView(a);t.setText(s);t.setTextColor(ink);t.setTextSize(size);
            if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setIncludeFontPadding(false);return t;
        }
        public TextView button(String s,int icon,Runnable fn){
            boolean main=index++==0;
            int ink=main?OnePalette.foreground(accent):p.ink;
            TextView t=word(s,16,ink,main);
            t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);t.setMinHeight(dp(a,main?60:56));
            t.setPaddingRelative(dp(a,16),dp(a,13),dp(a,14),dp(a,13));
            t.setCompoundDrawablePadding(dp(a,13));
            t.setCompoundDrawablesRelative(glyph(a,icon,main?ink:accent,22),null,
                glyph(a,R.drawable.bt_next,main?ink:p.muted,18),null);
            t.setBackground(action(a,main?accent:p.card,main?0:p.edge,main?ink:accent,17));
            t.setFocusable(true);t.setOnClickListener(v->fn.run());
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
            lp.topMargin=dp(a,index==2?16:8);body.addView(t,lp);
            return t;
        }
    }
}
