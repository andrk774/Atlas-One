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
        ru.atlas.one.WifiJournal.attach(this);
    }
    final Set<Activity> unlocked=Collections.newSetFromMap(new WeakHashMap<>());
    final Map<Activity,CancellationSignal> asking=new WeakHashMap<>();
    public void onActivityCreated(Activity a,Bundle b){}
    public void onActivityStarted(Activity a){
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
    public void onActivityPaused(Activity a){}
    public void onActivityResumed(Activity a){}
    public void onActivitySaveInstanceState(Activity a,Bundle b){}
}
