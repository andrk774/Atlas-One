package ru.volna;

import android.view.*;
import android.media.AudioManager;
import android.provider.Settings;

final class Gestures extends GestureDetector.SimpleOnGestureListener implements View.OnTouchListener {
    final Player p;
    final GestureDetector detector;
    final AudioManager audio;
    final ScaleGestureDetector scale;
    boolean pinching,subtitle;float downY,offset;
    final int max;
    int mode,volume;
    float light,origin;
    long target;
    Gestures(Player screen){
        p=screen;
        scale=new ScaleGestureDetector(p,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            public boolean onScale(ScaleGestureDetector d){
                if(subtitle){
                    float sp=sp(p.lyric);
                    p.lyric.setTextSize(Math.max(12f,Math.min(54f,sp*d.getScaleFactor())));return true;
                }
                if(p.player==null||p.music)return false;
                p.panel.zoom=Math.max(.25f,Math.min(4f,p.panel.zoom*d.getScaleFactor()));
                p.player.setScale(p.panel.zoom);return true;
            }
        });
        detector=new GestureDetector(p,this);detector.setIsLongpressEnabled(false);
        audio=(AudioManager)p.getSystemService(Player.AUDIO_SERVICE);
        max=Math.max(1,audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
    }
    public boolean onTouch(View v,MotionEvent e){
        if(p.panel.locked||p.player==null)return true;
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
            pinching=false;
            subtitle=p.lyric.getVisibility()==View.VISIBLE&&e.getX()>=p.lyric.getX()&&e.getX()<=p.lyric.getX()+p.lyric.getWidth()&&
                e.getY()>=p.lyric.getY()&&e.getY()<=p.lyric.getY()+p.lyric.getHeight();
            downY=e.getY();origin=e.getX();offset=p.lyric.getTranslationY();mode=0;
        }
        if(e.getPointerCount()>1)pinching=true;
        scale.onTouchEvent(e);
        if(pinching){p.feedback.setVisibility(View.GONE);p.frames.hide();return true;}
        if(subtitle){
            float x=e.getX()-origin,y=e.getY()-downY;
            if(mode==0&&Math.max(Math.abs(x),Math.abs(y))>p.dp(8))mode=Math.abs(x)>Math.abs(y)?4:5;
            if(mode==5&&p.panel.second.lines.isEmpty())p.lyric.setTranslationY(Math.max(-p.lyric.getTop(),Math.min(v.getHeight()-p.lyric.getBottom(),offset+y)));
            if(e.getActionMasked()==MotionEvent.ACTION_UP&&mode==4&&Math.abs(x)>p.dp(30)&&p.player.isSeekable()){
                Long key=p.panel.captions.adjacent(p.player.getTime()-p.panel.captionDelay,x<0);
                if(key!=null)p.player.setTime(Math.max(0,key+p.panel.captionDelay));
            }
            return true;
        }
        detector.onTouchEvent(e);
        if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){
            p.frames.hide();
            if(mode==1&&p.live&&Math.abs(e.getX()-origin)>p.feedback.getWidth()*.22f&&e.getActionMasked()==MotionEvent.ACTION_UP)p.panel.next(e.getX()<origin?1:-1,true);
            else if(mode==1&&target>=0&&e.getActionMasked()==MotionEvent.ACTION_UP)p.player.setTime(target);
            if(mode!=0)p.feedback.setVisibility(View.GONE);
            mode=0;
        }
        return true;
    }
    public boolean onDown(MotionEvent e){
        origin=e.getX();mode=0;target=-1;volume=audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        light=p.getWindow().getAttributes().screenBrightness;
        if(light<0)light=Settings.System.getInt(p.getContentResolver(),Settings.System.SCREEN_BRIGHTNESS,128)/255f;
        return true;
    }
    public boolean onSingleTapConfirmed(MotionEvent e){
        if(p.player!=null)p.controls(p.top.getVisibility()!=View.VISIBLE);
        return true;
    }
    public boolean onDoubleTap(MotionEvent e){
        if(p.player!=null)p.jump(e.getX()<p.feedback.getWidth()/2f?-10000:10000);
        return true;
    }
    public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy){
        if(a==null||p.player==null)return false;
        float w=Math.max(1,p.feedback.getWidth()),h=Math.max(1,p.feedback.getHeight());
        float x=b.getX()-a.getX(),y=a.getY()-b.getY();
        if(mode==0)mode=Math.abs(x)>Math.abs(y)?1:a.getX()<w/2?2:3;
        String msg;
        if(mode==1){
            long len=p.player.getLength();
            if(p.live)msg=x<0?"Следующий канал":"Предыдущий канал";
            else if(!p.player.isSeekable()||len<=0)msg="Прямой эфир";
            else{
                target=Math.min(len,Math.max(0L,p.player.getTime()+(long)(x/w*Math.min(len,120000))));
                msg=p.clock(target);p.frames.show(target);
            }
        }else if(mode==2){
            WindowManager.LayoutParams lp=p.getWindow().getAttributes();
            lp.screenBrightness=Math.max(.02f,Math.min(1,light+y/h));
            p.getWindow().setAttributes(lp);msg="Яркость   "+Math.round(lp.screenBrightness*100)+"%";
        }else{
            int n=Math.max(0,Math.min(max,Math.round(volume+y/h*max)));
            try{audio.setStreamVolume(AudioManager.STREAM_MUSIC,n,0);}catch(SecurityException ignored){}
            msg="Громкость   "+audio.getStreamVolume(AudioManager.STREAM_MUSIC)*100/max+"%";
        }
        p.feedback.setText(msg);p.feedback.setVisibility(View.VISIBLE);return true;
    }

    @SuppressWarnings("deprecation") // Android 14 introduced nonlinear font scaling.
    private static float sp(android.widget.TextView view){
        android.util.DisplayMetrics m=view.getResources().getDisplayMetrics();
        return android.os.Build.VERSION.SDK_INT>=34?android.util.TypedValue.deriveDimension(
            android.util.TypedValue.COMPLEX_UNIT_SP,view.getTextSize(),m):view.getTextSize()/m.scaledDensity;
    }
}
