package ru.atlas.one;
import android.app.Activity;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.webkit.WebView;

/** Only in -PatlasDiagnostic=true assembleDebug. Never log content or location. */
public final class DiagnosticApp extends ru.tools.Guard {
    private boolean recorded;
    private int visible;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private long last;
    private final Runnable probe=new Runnable(){
        @Override public void run(){
            long now=SystemClock.uptimeMillis();
            if(last!=0&&now-last>1000)Log.w("AtlasTiming","queue_delay_ms="+(now-last-250));
            last=now;ui.postDelayed(this,250);
        }
    };
    @Override public void onCreate(){
        super.onCreate();
        if(android.os.Process.myUid()%100000>=90000)return;
        Log.i("AtlasTiming","app_create_ms="+(SystemClock.elapsedRealtime()-android.os.Process.getStartElapsedRealtime()));
    }
    @Override public void onActivityStarted(Activity a){
        super.onActivityStarted(a);
        if(++visible==1){last=0;ui.post(probe);}
        if(!recorded&&a instanceof Dashboard){
            View root=a.getWindow().getDecorView();
            root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
                public boolean onPreDraw(){
                    root.getViewTreeObserver().removeOnPreDrawListener(this);
                    recorded=true;
                    Log.i("AtlasTiming","dashboard_pre_draw_ms="+(SystemClock.elapsedRealtime()-android.os.Process.getStartElapsedRealtime()));
                    return true;
                }
            });
        }
    }
    @Override public void onActivityStopped(Activity a){
        if(--visible==0)ui.removeCallbacks(probe);
        super.onActivityStopped(a);
    }
    private void watch(View v){
        if(v instanceof WebView)leakcanary.AppWatcher.INSTANCE.getObjectWatcher().expectWeaklyReachable(v,"Closed WebView");
        else if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++)watch(g.getChildAt(i));
        }
    }
    @Override public void onActivityDestroyed(Activity a){
        watch(a.getWindow().getDecorView());
        super.onActivityDestroyed(a);
    }
}
