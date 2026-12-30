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
    private final Map<Activity,Integer> previousVisibility=new WeakHashMap<>();
    private void hide(Activity a){
        View view=a.findViewById(android.R.id.content);
        if(view==null)return;
        previousVisibility.putIfAbsent(a,view.getVisibility());
        view.setVisibility(View.INVISIBLE);
    }
    private void restore(Activity a){
        Integer previous=previousVisibility.remove(a);
        View view=a.findViewById(android.R.id.content);
        if(previous!=null&&view!=null&&view.getVisibility()==View.INVISIBLE)view.setVisibility(previous);
    }
    private void cancelPrompt(Activity a){
        CancellationSignal signal=asking.remove(a);
        if(signal!=null)signal.cancel();
    }
    public void onActivityCreated(Activity a,Bundle b){
        String current=ru.atlas.one.LocalUsers.bind(a);
        if(b!=null&&b.containsKey("atlas.user.id")&&!current.equals(b.getString("atlas.user.id"))){
            b.clear();
            if(!(a instanceof ru.atlas.one.Dashboard)){a.finish();return;}
        }
    }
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
    private boolean stale(Activity a){
        if(!ru.atlas.one.LocalUsers.bind(a).equals(ru.atlas.one.LocalUsers.active(a))){
            hide(a);
            if(!(a instanceof ru.atlas.one.Dashboard))a.finish();
            return true;
        }
        return false;
    }
    public void onActivityStarted(Activity a){
        if(stale(a))return;
        ru.atlas.one.SectionAppearance.install(a);
        int choice=ru.atlas.one.LocalUsers.prefs(a,"atlas.one.launcher").getInt("font",0);
        if(choice>0&&choice<4)font(a.findViewById(android.R.id.content),new String[]{"sans-serif","serif","sans-serif-condensed","monospace"}[choice]);
        if(Build.VERSION.SDK_INT<28||!Hub.prefs(a).getBoolean("lock",false)){
            cancelPrompt(a);unlocked.remove(a);restore(a);return;
        }
        if(unlocked.contains(a)||asking.containsKey(a))return;
        hide(a);
        a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        CancellationSignal signal=new CancellationSignal();asking.put(a,signal);
        new BiometricPrompt.Builder(a).setTitle("Доступ • Unlock").setNegativeButton("Закрыть",a.getMainExecutor(),(x,n)->{if(asking.remove(a,signal))a.finish();}).build()
            .authenticate(signal,a.getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r){
                    if(!asking.remove(a,signal)||a.isDestroyed()||a.isFinishing())return;
                    unlocked.add(a);restore(a);
                }
                public void onAuthenticationError(int e,CharSequence msg){if(asking.remove(a,signal))a.finish();}
            });
    }
    public void onActivityStopped(Activity a){
        unlocked.remove(a);cancelPrompt(a);
        if(Build.VERSION.SDK_INT>=28&&Hub.prefs(a).getBoolean("lock",false))hide(a);
    }
    public void onActivityDestroyed(Activity a){unlocked.remove(a);cancelPrompt(a);previousVisibility.remove(a);}
    public void onActivityPaused(Activity a){ru.atlas.one.LocalHealth.leave(a);}
    public void onActivityResumed(Activity a){if(!stale(a))ru.atlas.one.LocalHealth.enter(a);}
    public void onActivitySaveInstanceState(Activity a,Bundle b){b.putString("atlas.user.id",ru.atlas.one.LocalUsers.bind(a));}
}
