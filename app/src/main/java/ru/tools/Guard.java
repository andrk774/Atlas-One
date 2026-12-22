package ru.tools;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.hardware.biometrics.BiometricPrompt;
import java.util.*;
public class Guard extends Application implements Application.ActivityLifecycleCallbacks {
    public void onCreate(){
        super.onCreate();registerActivityLifecycleCallbacks(this);
        if(android.os.Process.myUid()%100000>=90000)return; // Isolated workers need no alarms or network observers.
        ru.atlas.one.WifiJournal.attach(this);
        ru.atlas.one.RuleJob.recover(this);
    }
    final Set<Activity> unlocked=Collections.newSetFromMap(new WeakHashMap<>());
    final Map<Activity,CancellationSignal> asking=new WeakHashMap<>();
    public void onActivityCreated(Activity a,Bundle b){}
    public static void font(View v,String family){
        if(v instanceof android.widget.TextView){
            android.widget.TextView t=(android.widget.TextView)v;
            android.graphics.Typeface before=t.getTypeface();
            if(before!=android.graphics.Typeface.MONOSPACE && !(t.getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod))
                t.setTypeface(android.graphics.Typeface.create(family,before==null?0:before.getStyle()));
        }else if(v instanceof android.view.ViewGroup && !(v instanceof android.webkit.WebView)){
            android.view.ViewGroup group=(android.view.ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++)font(group.getChildAt(i),family);
        }
    }
    public void onActivityStarted(Activity a){
        ru.atlas.one.SectionAppearance.install(a);
        int choice=getSharedPreferences("atlas.one.launcher",0).getInt("font",0);
        if(choice>0&&choice<4)font(a.findViewById(android.R.id.content),new String[]{"sans-serif","serif","sans-serif-condensed","monospace"}[choice]);
        if(Build.VERSION.SDK_INT<28||!Hub.prefs(a).getBoolean("lock",false)||unlocked.contains(a)||asking.containsKey(a))return;
        View content=a.findViewById(android.R.id.content);content.setVisibility(View.INVISIBLE);
        a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        CancellationSignal signal=new CancellationSignal();asking.put(a,signal);
        new BiometricPrompt.Builder(a).setTitle("Доступ • Unlock").setNegativeButton("Закрыть",a.getMainExecutor(),(x,n)->a.finish()).build()
            .authenticate(signal,a.getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r){
                    if(asking.remove(a)!=signal||a.isDestroyed())return;
                    unlocked.add(a);content.setVisibility(View.VISIBLE);
                }
                public void onAuthenticationError(int e,CharSequence msg){if(asking.remove(a)==signal)a.finish();}
            });
    }
    public void onActivityStopped(Activity a){
        unlocked.remove(a);CancellationSignal s=asking.remove(a);if(s!=null)s.cancel();
        if(Hub.prefs(a).getBoolean("lock",false))a.findViewById(android.R.id.content).setVisibility(View.INVISIBLE);
    }
    public void onActivityDestroyed(Activity a){unlocked.remove(a);asking.remove(a);}
    public void onActivityPaused(Activity a){ru.atlas.one.LocalHealth.leave(a);}
    public void onActivityResumed(Activity a){ru.atlas.one.LocalHealth.enter(a);}
    public void onActivitySaveInstanceState(Activity a,Bundle b){}
}
