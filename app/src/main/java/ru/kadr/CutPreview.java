package ru.kadr;

import android.view.*;
import android.graphics.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.util.*;
import static ru.kadr.Folio.*;
import static ru.kadr.CutPlan.*;

/** Fast source scrubbing is separate from the encoded preview, which runs the export graph. */
final class CutPreview extends View {
    final Creative a;
    final Folio f;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    Bitmap image;
    final int span;
    final TextView position;
    final SeekBar seek;
    final Tracks lanes;
    int ticket;
    int selected;
    String asset;
    boolean failed;
    CutPreview(Creative owner){
        super(owner);a=owner;f=a.project;span=Math.max(1,ms(f));
        a.cursor=Math.min(span-1,Math.max(0,a.cursor));
        setBackground(a.fill(0xff111a29,18));setClipToOutline(true);
        setFocusable(true);setContentDescription("Кадр исходника. Нажмите для просмотра с эффектами");
        setOnClickListener(v->{if(!a.busy)a.produce("mp4",true);});
        position=a.label("",14,a.white);position.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);
        position.setGravity(Gravity.CENTER);
        seek=new SeekBar(a);seek.setMax(span-1);seek.setContentDescription("Позиция монтажа");
        seek.setMinimumHeight(a.dp(40));seek.setKeyProgressIncrement(Math.min(span,100));
        lanes=new Tracks();
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar v,int val,boolean user){if(user&&!a.busy)move(val);}
            public void onStartTrackingTouch(SeekBar v){}
            public void onStopTrackingTouch(SeekBar v){load();}
        });
    }
    void show(){
        a.body.addView(this,-1,a.dp(188));a.space(a.body,5);
        LinearLayout controls=a.box(true);
        controls.addView(a.action("◀",false,()->move(start(f,Math.max(0,selected-1)))));
        a.flex(controls,position);
        controls.addView(a.action("▶",false,()->move(start(f,Math.min(f.clips().length()-1,selected+1)))));
        controls.getChildAt(0).setContentDescription("Предыдущий клип");controls.getChildAt(2).setContentDescription("Следующий клип");
        a.body.addView(controls);a.body.addView(seek);
        a.body.addView(lanes,-1,a.dp(134));a.space(a.body,9);
        move(a.cursor);
    }
    static String clock(int t){
        return String.format(Locale.ROOT,"%02d:%02d.%01d",t/60000,t/1000%60,t/100%10);
    }
    void move(int t){
        a.cursor=Math.max(0,Math.min(span-1,t));selected=at(f,a.cursor);
        position.setText(clock(a.cursor)+" / "+clock(span));
        seek.setProgress(a.cursor);lanes.invalidate();
        lanes.setContentDescription("Клип "+(selected+1)+" из "+f.clips().length()+", позиция "+a.cursor+" мс");
        removeCallbacks(loader);postDelayed(loader,140);
        if(!Objects.equals(asset,f.clips().optJSONObject(selected).optString("src"))){image=null;failed=false;}
        ticket++;invalidate();
    }
    final Runnable loader=this::load;
    void load(){
        removeCallbacks(loader);
        if(!isAttachedToWindow()||a.busy||a.project!=f||a.isDestroyed())return;
        int token=++ticket;
        JSONObject c=copy(f.clips().optJSONObject(selected));
        int time=source(c,a.cursor-start(f,selected));
        if(c.optBoolean("still")&&image!=null&&Objects.equals(asset,c.optString("src")))return;
        ru.tools.StudioUI.submit(a,()->{
            Bitmap b=null;
            try{
                File file=f.file(c.getString("src"));
                if(file.isFile())b=c.optBoolean("still")?BitmapFactory.decodeFile(file.getPath()):frame(file,time);
            }catch(Exception|OutOfMemoryError ignored){}
            final Bitmap result=b;
            a.runOnUiThread(()->{
                if(token!=ticket||!isAttachedToWindow()||a.project!=f||a.isDestroyed()){
                    if(result!=null)result.recycle();return;
                }
                asset=c.optString("src");image=result;failed=result==null;invalidate();
            });
        });
    }
    @Override protected void onDetachedFromWindow(){ticket++;removeCallbacks(loader);image=null;super.onDetachedFromWindow();}
    void tag(Canvas c,String text,float x,float y,int bg){
        paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(a.dp(12));paint.setTextAlign(Paint.Align.LEFT);
        float w=paint.measureText(text)+a.dp(20);
        paint.setColor(bg);c.drawRoundRect(x,y,x+w,y+a.dp(26),a.dp(9),a.dp(9),paint);
        paint.setColor(Color.WHITE);c.drawText(text,x+a.dp(10),y+a.dp(17),paint);
    }
    @Override protected void onDraw(Canvas canvas){
        if(a.busy||a.project!=f)return;
        int w=getWidth(),h=getHeight();
        if(image!=null){
            float scale=Math.min(w/(float)image.getWidth(),h/(float)image.getHeight());
            float x=(w-image.getWidth()*scale)/2,y=(h-image.getHeight()*scale)/2;
            canvas.drawBitmap(image,null,new RectF(x,y,w-x,h-y),paint);
        }else{
            paint.setTextSize(a.dp(13));paint.setTextAlign(Paint.Align.CENTER);paint.setColor(0xffe0eafe);
            canvas.drawText(failed?"Кадр недоступен":"Чтение кадра…",w/2f,h/2f,paint);
        }
        tag(canvas,"Исходник  ·  "+(selected+1)+" / "+f.clips().length(),a.dp(10),a.dp(10),0xdd182132);
        tag(canvas,"▶  С эффектами",a.dp(10),h-a.dp(36),0xeb2259bf);
    }
    final class Tracks extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final int[] colors={0xff9dcaff,0xffd9bcff,0xff89e3d0,0xffffcc94};
        final int[] empty={0xff263d5a,0xff3b3253,0xff213f40,0xff463929};
        final String[] labels={"V1","V2","A1","T1"};
        Tracks(){super(a);setBackground(a.fill(0xff141f30,15));}
        float x(int time){return a.dp(34)+time/(float)span*(getWidth()-a.dp(45));}
        float y(int i){return a.dp(10+i*29);}
        void block(Canvas c,int row,int t,int end,String word,boolean highlight){
            if(t>=span||t>=end)return;
            float left=x(t),right=x(Math.min(span,end)),top=y(row);
            p.setStyle(Paint.Style.FILL);p.setColor(colors[row]);
            c.drawRoundRect(left,top,Math.max(left+1,right-1),top+a.dp(24),a.dp(5),a.dp(5),p);
            if(highlight){
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(a.dp(2));p.setColor(Color.WHITE);
                c.drawRoundRect(left,top,right,top+a.dp(24),a.dp(5),a.dp(5),p);p.setStyle(Paint.Style.FILL);
            }
            if(right-left>a.dp(19)){
                c.save();c.clipRect(left,top,right-3,top+a.dp(24));
                p.setColor(0xff13283e);
                String s=word.replace('\n',' ');float available=Math.max(0,right-left-a.dp(10));
                if(p.measureText(s)>available){
                    int count=p.breakText(s,true,Math.max(0,available-p.measureText("…")),null);
                    s=s.substring(0,count)+"…";
                }
                c.drawText(s,left+a.dp(6),top+a.dp(16),p);c.restore();
            }
        }
        @Override protected void onDraw(Canvas c){
            if(a.busy||a.project!=f)return;
            p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(a.dp(11));
            for(int i=0;i<4;i++){
                p.setColor(colors[i]);c.drawText(labels[i],a.dp(10),y(i)+a.dp(16),p);
                p.setColor(empty[i]);c.drawRoundRect(x(0),y(i),x(span),y(i)+a.dp(24),a.dp(5),a.dp(5),p);
            }
            for(int i=0;i<f.clips().length();i++){
                int end=i+1==f.clips().length()?span:start(f,i+1);
                block(c,0,start(f,i),end,(i+1)+(f.clips().optJSONObject(i).optBoolean("still")?"  Фото":"  Клип"),i==selected);
            }
            if(f.doc.has("pip")){
                int t=f.doc.optInt("pipAt");block(c,1,t,t+f.doc.optInt("pipLength",f.doc.optInt("pipDuration",span)),"Наложение",false);
            }
            if(f.doc.has("audio")){
                int t=f.doc.optInt("audioAt");block(c,2,t,t+f.doc.optInt("audioDuration",span)-f.doc.optInt("audioTrim"),"Аудио",false);
            }
            JSONArray cues=titles(f);
            for(int i=0;i<cues.length();i++){
                JSONObject entry=cues.optJSONObject(i);
                block(c,3,entry.optInt("at"),entry.optInt("to"),entry.optString("text"),false);
            }
            p.setColor(0xfff7fbff);p.setStrokeWidth(a.dp(2));float x=x(a.cursor);
            c.drawLine(x,a.dp(6),x,getHeight()-a.dp(5),p);c.drawCircle(x,a.dp(6),a.dp(4),p);
        }
        @Override public boolean performClick(){super.performClick();return true;}
        @Override public boolean onTouchEvent(MotionEvent e){
            if(a.busy)return false;
            if(e.getActionMasked()==MotionEvent.ACTION_CANCEL)return true;
            getParent().requestDisallowInterceptTouchEvent(true);
            move((int)(span*((e.getX()-x(0))/(x(span)-x(0)))));
            if(e.getActionMasked()==MotionEvent.ACTION_UP){performClick();load();}
            return true;
        }
    }
}
