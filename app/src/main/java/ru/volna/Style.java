package ru.volna;

import android.animation.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.app.*;

final class Style extends Drawable {
    static final String[] names={"Волна • тёмная","Neon Wave","Liquid Glass","Black AMOLED","Retro Vinyl","Cyberpunk","Cinema","Minimal","Aurora","Spectrum","Premium Gold","Светлая"};
    static final int[][] colors={
        {0x090e1c,0x1a2339,0x63ebcb,0x192d45},{0x070c21,0x182646,0x00fbfc,0x4c1f89},
        {0x142941,0x415676,0xb3efff,0x476295},{0,0x101010,0x7ceacc,0},
        {0x221711,0x402921,0xffaf67,0x663326},{0x170a23,0x391941,0xff6bcf,0x51136a},
        {0x0e0d12,0x241f28,0xff8277,0x421526},{0x151718,0x27292c,0xe3e4e7,0x151718},
        {0x071229,0x172b44,0x83ffd1,0x116158},{0x110f27,0x282347,0xc4abff,0x473e94},
        {0x0b0907,0x28211a,0xffd288,0x48341c},{0xf3f6ff,0xffffff,0x006858,0xd7e9ff}};
    final Screen s;
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path wave=new Path();
    final ValueAnimator animator=ValueAnimator.ofFloat(0,1);
    float phase;long last;Shader gradient;boolean eco;
    protected void onBoundsChange(Rect b){gradient=null;}
    Style(Screen screen){
        s=screen;
        animator.setDuration(15000);animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new android.view.animation.LinearInterpolator());
        animator.addUpdateListener(a->{long now=android.os.SystemClock.uptimeMillis();if(now-last>=40){last=now;phase=(float)a.getAnimatedValue();invalidateSelf();}});
    }
    void animate(boolean visible){
        eco=s.flag("eco");if(visible&&s.flag("motion")&&!eco&&s.style!=3&&s.style!=7)animator.start();
        else animator.cancel();
    }
    public void draw(Canvas c){
        int w=getBounds().width(),h=getBounds().height();
        if(w*h==0)return;
        p.setStyle(Paint.Style.FILL);p.setAlpha(255);
        if(gradient==null)gradient=new LinearGradient(0,0,w*.6f,h,0xff000000|colors[s.style][3],s.BG,Shader.TileMode.CLAMP);p.setShader(gradient);
        c.drawRect(0,0,w,h,p);
        if(s.style==3||s.style==7||eco)return;
        p.setShader(null);p.setStyle(Paint.Style.STROKE);
        for(int i=0;i<14;i++){
            wave.reset();wave.moveTo(0,h*.67f);
            float t=(float)Math.sin(phase*6.283+i*.12);
            wave.cubicTo(w*.38f,h*(.41f+.14f*t),w*.58f,h*(.98f-i*.025f),w,h*(.68f+.1f*t));
            p.setColor((s.MINT&0xffffff)|0x1a000000);p.setStrokeWidth(s.dp(1));c.drawPath(wave,p);
        }
    }
    public void setAlpha(int a){}
    public void setColorFilter(ColorFilter f){}
    @SuppressWarnings("deprecation") // Drawable.getOpacity is abstract.
        public int getOpacity(){return PixelFormat.OPAQUE;}
    static void choose(Home h){
        h.choose("Оформление",new String[]{"Тема","Цвет акцента",h.option("motion","Анимированный фон"),h.option("left","Кнопки слева"),h.option("eco","Экономия заряда"),h.option("logos","Загружать логотипы каналов"),h.option("auto","Автообновление последнего списка при запуске"),h.option("autoplay","Следующий файл автоматически"),h.option("fade","Плавное затухание между треками"),h.option("covers","Искать обложки в iTunes • отправлять исполнителя и название"),"Выпадающие списки • форма и стиль"},i->{
            if(i==10){Drop.settings(h);return;}
            if(i==0)Drop.show(h,null,"Тема",names,h.style,n->{h.prefs().edit().putInt("style",n).remove("accent").apply();h.recreate();});
            else if(i==1)h.choose("Акцент",new String[]{"Как в теме","Мята","Лаванда","Персик","Голубой","Лимон"},n->{
                h.prefs().edit().putInt("accent",new int[]{0,0x63ebcb,0xb6a0ff,0xffae8a,0x69d6ff,0xffda60}[n]).apply();h.recreate();
            });
            else{
                String key=new String[]{"motion","left","eco","logos","auto","autoplay","fade","covers"}[i-2];
                h.prefs().edit().putBoolean(key,!h.flag(key)).apply();h.recreate();
            }
        });
    }
}
