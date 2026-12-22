package ru.atlas.one;

import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.app.Dialog;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import android.content.*;
import android.text.InputFilter;
import java.util.concurrent.atomic.AtomicBoolean;
import static ru.atlas.one.JavaCheckpoint.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import ru.tools.Fields;

/** One session per screen, bounded UI queue, no hidden fallback to an external player. */
public final class JavaPlay extends SheetPage {
    final String session=UUID.randomUUID().toString();
    final ExecutorService runner=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(16));
    private String id;
    private boolean bound,closed;
    private volatile IBinder channel;
    private JavaLibrary.Profile profile;
    private long opened=android.os.SystemClock.elapsedRealtime();
    private int highWater;
    private String reason="Закрыто пользователем или Android";
    private JavaLibrary.Info item;
    private PictureView picture;
    private TextView console;
    private LinearLayout controls;
    private final JavaAssets assets=new JavaAssets();
    private final AtomicBoolean moving=new AtomicBoolean();
    private Dialog fullscreen;
    private PictureView large;
    private boolean paused,wantsTick;
    private final Runnable tick=()->event(false,TICK,0,0);
    private void schedule(){
        if(status==null)return;
        status.removeCallbacks(tick);
        if(!closed&&!paused&&wantsTick)status.postDelayed(tick,50);
    }
    private int scale;
    private String[] fields(){
        if(controls==null||controls.getChildCount()==0)return null;
        String[] values=new String[controls.getChildCount()];
        for(int k=0;k<values.length;k++)if(controls.getChildAt(k) instanceof EditText)
            values[k]=((EditText)controls.getChildAt(k)).getText().toString();
        return values;
    }
    private final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName name,IBinder service){
            if(closed)return;
            channel=service;send(true,0,false);
        }
        public void onServiceDisconnected(ComponentName name){fail("Локальный процесс остановлен");}
        public void onBindingDied(ComponentName name){fail("Связь с локальным процессом прервалась");}
    };
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);id=getIntent().getStringExtra("id");
        showPage("Java-центр","Подготовка локального запуска…");
        if(state!=null){status.setText("Сеанс завершён. Вернитесь в библиотеку для нового запуска.");return;}
        work(()->{
            File f=JavaCenter.program(this,id);profile=JavaCenter.profile(this,id);
            return JavaLibrary.inspect(f,id,JavaCenter.data(this).getString("name."+id,id));
        },info->{
            if(closed)return;item=info;scale=profile.scale;
            status.setText("Запуск без сети   ·   "+info.title);
            console=Fields.note(this,"");console.setTextColor(Fields.INK);console.setTextIsSelectable(true);
            console.setTypeface(Typeface.MONOSPACE);page.addView(console);
            picture=new PictureView();picture.setVisibility(View.GONE);
            LinearLayout.LayoutParams display=new LinearLayout.LayoutParams(-1,dp(300));
            display.setMargins(0,dp(10),0,dp(8));page.addView(picture,display);
            try{
                bound=bindService(new Intent(this,JavaSandbox.class),connection,BIND_AUTO_CREATE);
                if(!bound)fail("Android не разрешил изолированный запуск");
                else status.postDelayed(()->{if(!closed&&channel==null)fail("Нет связи с Java-центром");},10000);
            }catch(SecurityException e){fail("Изоляция недоступна на этом устройстве");}
        });
    }
    void send(boolean start,int key,boolean down){
        event(start,down?DOWN:UP,key,0);
    }
    private void event(boolean start,int kind,int x,int y){
        if(closed||channel==null)return;
        if(kind==DRAG&&!moving.compareAndSet(false,true))return;
        String[] inputs=fields();
        try{
            runner.execute(()->{
                try{
                    File file=JavaCenter.program(this,id);
                    byte[] resume=null;
                    if(start&&getIntent().getBooleanExtra("resume",false)){
                        String state=JavaCenter.data(this).getString("checkpoint."+id,null);
                        if(state==null)throw new IOException("Нет точки возврата");
                        resume=android.util.Base64.decode(state,android.util.Base64.NO_WRAP);
                    }
                    JavaSandbox.Frame f=JavaSandbox.event(channel,session,start?file:null,item,profile,kind,x,y,inputs,resume);
                    assets.prepare(file,f);
                    if(!Arrays.equals(profile.records,f.records)){
                        profile.records=f.records;
                        JavaCenter.save(this,id,profile);
                    }
                    if(f.checkpoint!=null){
                        String data=android.util.Base64.encodeToString(f.checkpoint,android.util.Base64.NO_WRAP);
                        if(!JavaCenter.data(this).edit().putString("checkpoint."+id,data).commit())throw new IOException("Недостаточно места");
                    }
                    runOnUiThread(()->{
                        if(closed||isFinishing()||isDestroyed())return;
                        highWater=Math.max(highWater,(JavaLibrary.HEAP[profile.heap]<<20)-f.remaining);
                        if(!f.active)reason="Штатное завершение";
                        status.setText(f.active?item.title+"   ·   без сети":"Выполнено   ·   без сети");
                        console.setText(f.log.isEmpty()&&f.draw.isEmpty()&&!f.active?"Программа завершилась без вывода":f.log);
                        console.setVisibility(console.length()==0?View.GONE:View.VISIBLE);
                        picture.setVisibility(f.draw.isEmpty()&&!f.active?View.GONE:View.VISIBLE);
                        picture.commands=f.draw;picture.invalidate();
                        if(large!=null){large.commands=f.draw;large.invalidate();}
                        if(!f.buttons.isEmpty())controls(f.buttons,f.kinds);
                        else if(controls!=null)controls.removeAllViews();
                        else if(start&&f.active&&!item.midlet.isEmpty())keyboard();
                        if(!paused)assets.play(f.audio,()->notice("Устройство не воспроизвело звук игры"));
                        if(f.checkpoint!=null)notice("Точка возврата сохранена");
                        wantsTick=f.tick;schedule();
                        if(!f.active)stop();
                    });
                }catch(Exception ex){
                    String message=ex.getMessage()==null?"Сеанс прерван":ex.getMessage();
                    runOnUiThread(()->{if(kind==0)notice(message);else fail(message);});
                }finally{if(kind==DRAG)moving.set(false);}
            });
        }catch(RejectedExecutionException ex){fail("Ввод слишком частый. Запустите программу заново.");}
    }
    private void notice(String message){
        if(closed)return;
        status.setText(message);Toast.makeText(this,message,Toast.LENGTH_SHORT).show();
    }
    private void controls(List<String> labels,int[] kinds){
        if(controls==null){controls=new LinearLayout(this);controls.setOrientation(LinearLayout.VERTICAL);page.addView(controls);}
        controls.removeAllViews();
        for(int k=0;k<labels.size();k++){
            int index=k,kind=kinds[k]&7;String label=labels.get(k);
            TextView field;
            if(kind==3||kind==4){
                EditText e=new EditText(Fields.light(this));Fields.paper(e);
                e.setSingleLine(kind==3);e.setMaxLines(kind==3?1:6);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(512)});
                e.setHint(kind==3?"Поле ввода":"Текст");e.setFocusable((kinds[k]&16)==0);
                e.setText(label);e.setOnEditorActionListener((v,action,key)->{send(false,index,true);return true;});field=e;
            }else{
                Button b=kind==0?new Button(Fields.light(this)):new CheckBox(Fields.light(this));
                if(b instanceof CheckBox)((CheckBox)b).setChecked(kind==2);
                b.setAllCaps(false);b.setText(label.isEmpty()?"Кнопка "+(k+1):label);b.setTextColor(Fields.BLUE);
                b.setOnClickListener(v->send(false,index,true));field=b;
            }
            field.setEnabled((kinds[k]&8)==0);controls.addView(field,-1,-2);
        }
    }
    private void keyboard(){
        keyRows(page);
        action("На весь экран",this::expand);
        action("Сохранить точку возврата",()->event(false,0,0,0));
        action("Завершить игру",this::finish);
        if(profile.fullscreen)expand();
    }
    private void keyRows(LinearLayout area){
        if(profile.keys==3)return;
        if(profile.keys!=2)keys(area,profile.layout.substring(0,5));
        if(profile.keys!=1)for(int k=5;k<17;k+=3)keys(area,profile.layout.substring(k,k+3));
    }
    private void keys(LinearLayout area,String labels){
        LinearLayout row=new LinearLayout(this);
        row.setWeightSum(labels.length());area.addView(row,-1,dp(50));
        for(int i=0;i<labels.length();i++){
            char label=labels.charAt(i);
            Button b=new Button(Fields.light(this));b.setText(String.valueOf(label));b.setPadding(0,0,0,0);
            GradientDrawable shape=new GradientDrawable();shape.setCornerRadius(dp(12));
            boolean center=label=='●';shape.setColor(center?Fields.BLUE:Color.WHITE);
            b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x334877ca),shape,null));
            b.setTextColor(center?Color.WHITE:Fields.BLUE);b.setTextSize(18);int code=profile.key(label);
            b.setOnClickListener(v->{send(false,code,true);send(false,code,false);});
            b.setOnTouchListener((v,e)->{
                int a=e.getActionMasked();
                if(a==MotionEvent.ACTION_DOWN){
                    v.getParent().requestDisallowInterceptTouchEvent(true);v.setPressed(true);send(false,code,true);
                }else if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){
                    v.setPressed(false);send(false,code,false);
                }
                return true;
            });
            LinearLayout.LayoutParams button=new LinearLayout.LayoutParams(0,-1,1);
            button.setMargins(dp(3),dp(3),dp(3),dp(3));row.addView(b,button);
        }
    }
    private Button tool(LinearLayout row,String title,Runnable run){
        Button b=new Button(Fields.light(this));b.setAllCaps(false);b.setText(title);b.setTextSize(13);b.setPadding(0,0,0,0);
        b.setOnClickListener(v->run.run());row.addView(b,new LinearLayout.LayoutParams(0,-1,1));return b;
    }
    private void expand(){
        if(closed||fullscreen!=null)return;
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        LinearLayout area=new LinearLayout(this);area.setOrientation(LinearLayout.VERTICAL);area.setBackgroundColor(Color.BLACK);
        LinearLayout bar=new LinearLayout(this);area.addView(bar,-1,dp(50));
        large=new PictureView();large.commands=picture.commands;area.addView(large,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout pad=new LinearLayout(this);pad.setOrientation(LinearLayout.VERTICAL);keyRows(pad);
        int available=getResources().getConfiguration().screenHeightDp;
        ScrollView scroll=new ScrollView(this);scroll.addView(pad);
        area.addView(scroll,-1,Math.min(dp(50*pad.getChildCount()),dp(available/2)));
        if(available<520)scroll.setVisibility(View.GONE);
        tool(bar,"Назад",dialog::dismiss);
        if(profile.keys!=3)tool(bar,"Клавиши",()->scroll.setVisibility(scroll.getVisibility()==View.GONE?View.VISIBLE:View.GONE));
        tool(bar,"Масштаб",()->{
            scale=(scale+1)%JavaLibrary.SCALES.length;picture.invalidate();if(large!=null)large.invalidate();
            int selected=scale;
            if(!closed)try{
                runner.execute(()->{
                    profile.scale=selected;
                    try{JavaCenter.save(this,id,profile);}
                    catch(IOException ex){runOnUiThread(()->notice("Не удалось сохранить масштаб"));}
                });
            }catch(RejectedExecutionException ex){notice("Не удалось сохранить масштаб");}
            notice(JavaLibrary.SCALES[scale]);
        });
        tool(bar,"Сохранить",()->event(false,0,0,0));
        dialog.setContentView(area);
        dialog.setOnDismissListener(d->{large=null;fullscreen=null;});
        Window window=dialog.getWindow();
        fullscreen=dialog;dialog.show();
        if(window!=null){
            window.setLayout(-1,-1);
            WindowInsetsControllerCompat bars=WindowCompat.getInsetsController(window,window.getDecorView());
            bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            bars.hide(WindowInsetsCompat.Type.systemBars());
        }
    }
    private void fail(String cause){
        if(closed||isFinishing()||isDestroyed())return;
        if(fullscreen!=null)fullscreen.dismiss();
        reason="Ошибка или остановка процесса";status.setText("Выполнение остановлено · "+cause);stop();
    }
    private void stop(){
        if(!closed&&id!=null&&id.length()<=128&&item!=null){
            JavaCenter.data(this).edit().putString("run."+id,reason+" · "+(android.os.SystemClock.elapsedRealtime()-opened)+" мс · "+
                ((highWater+1023)/1024)+" КиБ по счётчику выделений учебной ВМ").apply();
        }
        closed=true;schedule();channel=null;runner.shutdownNow();assets.stop();
        if(bound){bound=false;unbindService(connection);}
    }
    @Override protected void onPause(){paused=true;schedule();assets.stop();super.onPause();}
    @Override protected void onResume(){super.onResume();paused=false;schedule();}
    @Override protected void onDestroy(){if(fullscreen!=null)fullscreen.dismiss();stop();super.onDestroy();}
    final class PictureView extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        List<String> commands=Collections.emptyList();
        PictureView(){super(JavaPlay.this);setContentDescription("Экран Java");}
        final int w=JavaLibrary.WIDTH[profile.size],h=JavaLibrary.HEIGHT[profile.size];
        float sx,sy,left,top;
        private int finger=-1;
        void dimensions(){
            sx=(float)getWidth()/w;sy=(float)getHeight()/h;
            float fit=Math.min(sx,sy);
            if(scale!=1)sx=sy=scale==2&&fit>=1?(float)Math.floor(fit):fit;
            left=(getWidth()-w*sx)/2;top=(getHeight()-h*sy)/2;
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(closed||item.midlet.isEmpty())return false;
            dimensions();
            int a=e.getActionMasked();
            if(a==MotionEvent.ACTION_DOWN)finger=e.getPointerId(0);
            int pos=e.findPointerIndex(finger);if(pos<0||sx<=0||sy<=0)return false;
            int x=(int)Math.floor((e.getX(pos)-left)/sx),y=(int)Math.floor((e.getY(pos)-top)/sy);
            if(a==MotionEvent.ACTION_DOWN){
                if(x<0||x>=w||y<0||y>=h){finger=-1;return false;}
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            if(a==MotionEvent.ACTION_POINTER_DOWN||a==MotionEvent.ACTION_POINTER_UP&&e.getActionIndex()!=pos)return true;
            int kind=a==MotionEvent.ACTION_DOWN?PRESS:a==MotionEvent.ACTION_MOVE?DRAG:RELEASE;
            event(false,kind,Math.max(0,Math.min(w-1,x)),Math.max(0,Math.min(h-1,y)));
            if(kind==RELEASE)finger=-1;
            return true;
        }
        @Override protected void onDraw(Canvas c){
            dimensions();
            c.save();c.translate(left,top);c.scale(sx,sy);
            c.clipRect(0,0,w,h);c.drawColor(Color.WHITE);c.save();
            for(String instruction:commands){
                String[] args=instruction.split(" ",7);
                paint.setColor(0xff000000|Integer.parseInt(args[1]));
                paint.setStyle(Paint.Style.FILL);paint.setTextSize(14);
                float x=Integer.parseInt(args[2]),y=Integer.parseInt(args[3]);
                int a=Integer.parseInt(args[4]),b=Integer.parseInt(args[5]);
                switch(args[0]){
                    case "clip":c.restore();c.save();c.clipRect(x,y,x+a,y+b);break;
                    case "region":{
                        String[] region=args[6].split(" ",4);
                        JavaAssets.region(c,paint,assets.images.get(region[3]),x,y,a,b,Integer.parseInt(region[0]),Integer.parseInt(region[1]),Integer.parseInt(region[2]));
                        break;
                    }
                    case "drawString":
                        paint.setTextAlign((a&1)!=0?Paint.Align.CENTER:(a&8)!=0?Paint.Align.RIGHT:Paint.Align.LEFT);
                        c.drawText(args[6],x,(a&64)!=0?y:(a&32)!=0?y-paint.descent():y-paint.ascent(),paint);break;
                    case "fillArc":case "drawArc":case "fillRoundRect":case "drawRoundRect":{
                        String[] pair=args[6].split(" ",2);
                        float first=Integer.parseInt(pair[0]),second=Integer.parseInt(pair[1]);
                        boolean fill=args[0].startsWith("fill");
                        paint.setStyle(fill?Paint.Style.FILL:Paint.Style.STROKE);
                        if(args[0].endsWith("Arc"))c.drawArc(x,y,x+a,y+b,-first,-second,fill,paint);
                        else c.drawRoundRect(x,y,x+a,y+b,Math.max(0,first/2),Math.max(0,second/2),paint);
                        break;
                    }
                    case "drawLine":c.drawLine(x,y,a,b,paint);break;
                    case "drawRect":paint.setStyle(Paint.Style.STROKE);c.drawRect(x,y,x+a,y+b,paint);break;
                    case "fillRect":c.drawRect(x,y,x+a,y+b,paint);break;
                }
            }
            c.restore();c.restore();
        }
    }
}
