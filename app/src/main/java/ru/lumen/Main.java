package ru.lumen;
import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import android.animation.ValueAnimator;
public class Main extends Activity{
    static final int FRAMES=132;
    int mode,frame;
    final int[] pose=new int[4];
    static final String[] JOINTS={"Левое плечо","Левый локоть","Правое плечо","Правый локоть"};
    static final int[] LIMITS={25,90,25,90};
    int bg=0xff071322,mint=0xff7ef6d5,white=0xffeffaff;
    Scope scope;
    TextView button,status;
    ValueAnimator sweep;
    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    TextView text(String s,int size,int color){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setGravity(Gravity.CENTER);return v;
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        ru.atlas.one.OnePalette palette=new ru.atlas.one.OnePalette(this);palette.apply(this);
        bg=palette.window;white=palette.ink;mint=palette.accent;
        LinearLayout root=new LinearLayout(this);root.setBackgroundColor(bg);root.setOrientation(1);root.setPadding(dp(22),dp(16),dp(22),dp(16));
        TextView label=text("L U M E N    /    Д Е М О",13,mint);label.setTypeface(Typeface.MONOSPACE);
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(ru.atlas.one.Design.back(this,palette,this::finish));
        top.addView(label,new LinearLayout.LayoutParams(0,-2,1));root.addView(top,-1,-2);
        TextView title=text("Сканер скелета",26,white);title.setTypeface(Typeface.DEFAULT_BOLD);root.addView(title,-1,dp(48));
        String[] models={"Скелет","Орбиты","Двойная спираль"};
        title.setText(models[0]+"   ▾");title.setFocusable(true);
        title.setOnClickListener(v->new ru.tools.FieldDialog(this).setTitle("Модель").setItems(models,(d,n)->{
            mode=n;scope.setContentDescription(models[mode]);title.setText(models[n]+"   ▾");scope.invalidate();
        }).show());
        TextView batch=text("Распознать фотографии  •  офлайн",15,mint);batch.setFocusable(true);batch.setMinHeight(dp(48));
        batch.setOnClickListener(v->new ru.tools.FieldDialog(this).setTitle("Распознавание без сети")
            .setItems(new String[]{"Один снимок • камера или файл","Серия фотографий • до 50"},(d,n)->{
                if(n==0)startActivity(new android.content.Intent(this,ru.atlas.one.Hub.class).putExtra("action","CAMERA"));
                else startActivity(new android.content.Intent(this,ru.atlas.one.BatchVision.class));
            }).show());root.addView(batch,-1,-2);
        scope=new Scope();scope.setContentDescription(models[mode]);root.addView(scope,new LinearLayout.LayoutParams(-1,0,1));
        status=text("Модель 01     •     Готово",15,white);root.addView(status,-1,dp(44));
        LinearLayout controls=new LinearLayout(this);
        for(int i=0;i<3;i++){
            int action=i;TextView key=text(new String[]{"‹ Кадр","Поза","Кадр ›"}[i],15,mint);
            key.setFocusable(true);key.setContentDescription(new String[]{"Предыдущий кадр","Редактор позы","Следующий кадр"}[i]);
            key.setOnClickListener(v->{
                if(sweep!=null)sweep.cancel();
                if(action==1){mode=0;scope.setContentDescription(models[mode]);title.setText(models[0]+"   ▾");setFrame(frame);editPose();}
                else setFrame(frame+action-1);
            });
            controls.addView(key,new LinearLayout.LayoutParams(0,dp(48),1));
        }
        root.addView(controls,-1,-2);
        button=text("Запустить сканирование",17,bg);button.setTypeface(Typeface.DEFAULT_BOLD);button.setFocusable(true);
        GradientDrawable pill=new GradientDrawable();pill.setColor(mint);pill.setCornerRadius(dp(19));button.setBackground(pill);
        root.addView(button,-1,dp(54));root.addView(text("Шуточная анимация без камеры",13,palette.muted),-1,dp(36));
        button.setOnClickListener(v->{
            if(sweep!=null&&sweep.isRunning()){sweep.cancel();setFrame(frame);return;}
            if(frame==FRAMES)frame=0;
            sweep=ValueAnimator.ofInt(frame,FRAMES);
            sweep.setInterpolator(new android.view.animation.LinearInterpolator());
            sweep.setDuration(Math.max(1,4400L*(FRAMES-frame)/FRAMES));
            sweep.addUpdateListener(a->{
                setFrame((int)a.getAnimatedValue());
                if(frame<FRAMES)button.setText("Пауза");
            });
            sweep.start();
        });if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            Rect r=ru.tools.SystemBars.edges(in);v.setPadding(dp(22)+r.left,dp(16)+r.top,dp(22)+r.right,dp(16)+r.bottom);return in;
        });setContentView(root);
        if(state!=null){
            int[] saved=state.getIntArray("joints");
            if(saved!=null&&saved.length==4)for(int i=0;i<4;i++)pose[i]=Math.max(0,Math.min(LIMITS[i],saved[i]));
            mode=state.getInt("model");if(mode<0||mode>=models.length)mode=0;
            scope.setContentDescription(models[mode]);title.setText(models[mode]+"   ▾");setFrame(state.getInt("frame"));
        }
    }
    @Override protected void onSaveInstanceState(Bundle bundle){
        bundle.putInt("frame",frame);bundle.putInt("model",mode);bundle.putIntArray("joints",pose);
        super.onSaveInstanceState(bundle);
    }
    void setFrame(int value){
        frame=Math.max(0,Math.min(FRAMES,value));
        scope.f=frame/(float)FRAMES;scope.invalidate();
        status.setText("Кадр "+frame+" из "+FRAMES+"    •    "+Math.round(scope.f*100)+" %");
        button.setText(frame==FRAMES?"Повторить":frame>0?"Продолжить":"Начать");
    }
    void savePose(){
        android.content.SharedPreferences.Editor edit=getPreferences(MODE_PRIVATE).edit();
        for(int i=0;i<4;i++)edit.putInt("joint"+i,pose[i]);
        edit.apply();
    }
    boolean loadPose(){
        android.content.SharedPreferences storage=getPreferences(MODE_PRIVATE);
        if(!storage.contains("joint0"))return false;
        for(int i=0;i<4;i++)pose[i]=Math.max(0,Math.min(LIMITS[i],storage.getInt("joint"+i,0)));
        scope.invalidate();return true;
    }
    void editPose(){
        LinearLayout body=ru.tools.Fields.body(this);
        Scope preview=new Scope();preview.f=1;body.addView(preview,-1,dp(185));
        SeekBar[] bars=new SeekBar[pose.length];
        for(int i=0;i<pose.length;i++){
            int j=i;
            TextView title=ru.tools.Fields.heading(this,JOINTS[i]);body.addView(title);
            SeekBar bar=new SeekBar(this);bars[i]=bar;bar.setMax(LIMITS[i]);
            bar.setContentDescription(JOINTS[i]);bar.setProgress(pose[i]);
            Runnable refresh=()->{
                title.setText(JOINTS[j]+" • "+pose[j]+"°   (0–"+LIMITS[j]+"°)");
                preview.invalidate();scope.invalidate();
            };
            refresh.run();
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onProgressChanged(SeekBar b,int n,boolean user){pose[j]=n;refresh.run();}
                public void onStartTrackingTouch(SeekBar b){}
                public void onStopTrackingTouch(SeekBar b){}
            });
            body.addView(bar,-1,dp(44));
        }
        TextView load=ru.tools.Fields.heading(this,"Загрузить сохранённую позу");
        load.setTextColor(ru.tools.Fields.BLUE);load.setFocusable(true);
        load.setOnClickListener(v->{
            if(!loadPose()){Toast.makeText(this,"Сначала сохраните позу",Toast.LENGTH_LONG).show();return;}
            for(int i=0;i<pose.length;i++)bars[i].setProgress(pose[i]);
        });
        body.addView(load);
        new ru.tools.FieldDialog(this).setTitle("Поза скелета").setView(body)
            .setPositiveButton("Сохранить",(d,i)->savePose()).setNegativeButton("Готово",null).show();
    }
    @Override protected void onPause(){
        if(sweep!=null&&sweep.isRunning()){sweep.cancel();setFrame(frame);}
        super.onPause();
    }
    protected void onDestroy(){if(sweep!=null)sweep.cancel();super.onDestroy();}
    class Scope extends View{
        final Paint p=new Paint(3);float f;
        Scope(){super(Main.this);p.setStrokeCap(Paint.Cap.ROUND);}
        void line(Canvas c,int x,int y,int u,int v,int width){
            p.setStrokeWidth(width);c.drawLine(x,y,u,v,p);
        }
        void model(Canvas c,int color){
            p.setColor(color);
            if(mode==1){
                p.setStyle(Paint.Style.FILL);c.drawCircle(0,245,23,p);
                p.setStrokeWidth(2);
                for(int i=1;i<=5;i++){
                    float x=24+i*22,y=32+i*37;
                    p.setStyle(Paint.Style.STROKE);c.drawOval(-x,245-y,x,245+y,p);
                    p.setStyle(Paint.Style.FILL);
                    double t=i*2.1+f*6.28/i;
                    c.drawCircle(x*(float)Math.sin(t),245+y*(float)Math.cos(t),5+i,p);
                }
                return;
            }
            if(mode==2){
                p.setStyle(Paint.Style.FILL);
                int previous=0;
                for(int j=0;j<37;j++){
                    int y=29+j*12,x=(int)(95*Math.cos(j*Math.PI/9+f*6.28));
                    if(j>0){line(c,previous,y-12,x,y,5);line(c,-previous,y-12,-x,y,5);}
                    if(j%2==0)line(c,-x,y,x,y,2);
                    c.drawCircle(x,y,6,p);c.drawCircle(-x,y,6,p);previous=x;
                }
                return;
            }
            p.setColor(color);p.setStyle(Paint.Style.FILL);c.drawOval(-27,21,27,77,p);c.drawRoundRect(-17,54,17,86,6,6,p);
            p.setColor(0xff0b1c2b);c.drawCircle(-11,51,8,p);c.drawCircle(11,51,8,p);line(c,-7,70,7,70,3);
            p.setColor(color);line(c,0,92,0,223,7);
            for(int i=0;i<11;i++)line(c,-5,100+i*11,5,100+i*11,5);
            for(int sign:new int[]{1,-1}){
                c.save();c.scale(sign,1);
                line(c,5,107,48,111,7);
                int side=sign>0?0:2;
                c.save();c.rotate(-pose[side],54,117);
                line(c,54,117,70,181,8);
                c.rotate(-pose[side+1],70,181);
                line(c,73,190,86,249,5);line(c,80,190,93,246,4);
                for(int i=0;i<4;i++)line(c,84+i*4,255,80+i*7,267+i%3*4,3);
                c.restore();
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(5);
                for(int j=0;j<7;j++){
                    Path rib=new Path();rib.moveTo(8,119+j*11);rib.quadTo(58-j*3,109+j*11,44-j*2,135+j*11);c.drawPath(rib,p);
                }
                p.setStyle(Paint.Style.FILL);line(c,5,235,35,215,13);line(c,35,217,29,239,9);
                line(c,29,249,34,337,10);c.drawCircle(34,348,7,p);
                line(c,31,362,35,447,7);line(c,41,362,42,447,4);line(c,37,457,59,465,10);c.restore();
            }
        }
        protected void onDraw(Canvas c){
            float k=Math.min(getWidth()/332f,getHeight()/492f);if(k<=0)return;
            c.translate(getWidth()/2f,(getHeight()-k*492)/2);c.scale(k,k);
            p.setStyle(Paint.Style.FILL);p.setColor(0xff0b1c2b);c.drawRoundRect(-164,0,164,492,24,24,p);
            p.setColor(0xff153149);for(int x=-140;x<=140;x+=20)line(c,x,14,x,478,1);
            for(int y=26;y<480;y+=20)line(c,-150,y,150,y,1);
            p.setColor(0xff63a0ad);for(int y=26;y<480;y+=20)line(c,140,y,y%100==26?125:134,y,2);
            model(c,0xff284963);float y=12+f*468;
            c.save();c.clipRect(-160,0,160,y);model(c,0xffb8f9f1);c.restore();
            p.setShader(new LinearGradient(0,y-55,0,y,0x001eeec4,0x8832eec4,Shader.TileMode.CLAMP));
            c.drawRect(-143,Math.max(10,y-55),143,y,p);p.setShader(null);p.setColor(mint);c.drawRect(-143,y,143,y+3,p);
        }
    }
}
