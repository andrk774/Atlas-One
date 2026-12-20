package ru.atlas.one;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.os.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import ru.tools.Fields;
import ru.tools.FieldDialog;

/** A centered, scrollable panel for work with local documents and rules. */
public abstract class SheetPage extends Activity {
    protected LinearLayout page;
    protected TextView status;
    private final ExecutorService tasks=Executors.newSingleThreadExecutor();
    private boolean busy;
    protected int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    protected void showPage(String title,String info){
        FrameLayout screen=new FrameLayout(this);
        // Inline tools use the selected workspace palette. Modal forms use the shared paper layout.
        OnePalette palette=new OnePalette(this);palette.apply(this);screen.setBackgroundColor(palette.window);
        ScrollView scroller=new ScrollView(this);scroller.setId(R.id.sheet_scroll);
        screen.addView(scroller,new FrameLayout.LayoutParams(getResources().getConfiguration().screenWidthDp>720?dp(720):FrameLayout.LayoutParams.MATCH_PARENT,-1,Gravity.CENTER_HORIZONTAL));
        if(Build.VERSION.SDK_INT>=30)screen.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom);return in;
        });
        page=Fields.body(this);page.setPadding(dp(16),dp(16),dp(16),dp(24));scroller.addView(page);
        LinearLayout header=Fields.section(this);header.setBackground(Design.banner(this,palette,palette.accent));
        TextView back=new TextView(this);back.setText("‹   Назад");back.setTextSize(16);back.setTextColor(Fields.BLUE);
        back.setFocusable(true);back.setMinHeight(dp(48));back.setGravity(Gravity.CENTER_VERTICAL);back.setOnClickListener(v->finish());header.addView(back);
        TextView h=Fields.heading(this,title);h.setTextSize(23);h.setPadding(0,dp(4),0,dp(16));header.addView(h);
        View rule=new View(this);rule.setBackgroundColor(Fields.RULE);header.addView(rule,-1,Math.max(1,dp(1)));
        status=Fields.note(this,info);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);header.addView(status);page.addView(header);setContentView(screen);
    }
    protected TextView choiceRow(String label,Runnable click){
        LinearLayout box=Fields.section(this);
        TextView value=Fields.detail(box,label,"—");value.setTextIsSelectable(false);value.setFocusable(false);value.setClickable(false);
        value.setTextColor(Fields.INK);value.setCompoundDrawablesWithIntrinsicBounds(0,0,R.drawable.drop_down,0);
        if(value.getCompoundDrawables()[2]!=null)value.getCompoundDrawables()[2].mutate().setTint(Fields.BLUE);
        value.setCompoundDrawablePadding(dp(8));
        box.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo node){
                super.onInitializeAccessibilityNodeInfo(host,node);
                node.setClassName(Spinner.class.getName());node.setCanOpenPopup(true);
                node.setContentDescription(label+", "+value.getText());
            }
        });
        box.setFocusable(true);box.setMinimumHeight(dp(58));box.setGravity(Gravity.CENTER_VERTICAL);
        box.setOnClickListener(v->{if(!busy)click.run();});
        OnePalette style=new OnePalette(this);
        box.setOnFocusChangeListener((v,f)->{if(v.getBackground() instanceof GradientDrawable)((GradientDrawable)v.getBackground()).setStroke(f?dp(2):dp(1),f?style.accent:style.edge);});
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(9);page.addView(box,lp);
        return value;
    }
    protected TextView action(String label,Runnable click){
        TextView t=new TextView(this);
        t.setText(label);t.setTextColor(Fields.BLUE);t.setTextSize(16);t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(56));t.setPadding(dp(20),dp(13),dp(20),dp(13));t.setFocusable(true);
        GradientDrawable bg=new GradientDrawable();bg.setColor(Color.WHITE);bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1),Fields.RULE);
        StateListDrawable states=new StateListDrawable();
        GradientDrawable on=new GradientDrawable();on.setColor(Fields.TINT);on.setCornerRadius(dp(20));on.setStroke(dp(2),Fields.BLUE);
        states.addState(new int[]{android.R.attr.state_pressed},on);
        states.addState(new int[]{android.R.attr.state_focused},on);states.addState(new int[0],bg);
        t.setBackground(states);t.setOnClickListener(v->{if(!busy)click.run();});
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(9);page.addView(t,lp);return t;
    }
    protected <T>void work(Callable<T> job,Consumer<T> done){
        if(busy)return;
        busy=true;status.setText("Обработка…");
        tasks.execute(()->{
            try{
                T result=job.call();
                runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;status.setText("Готово");done.accept(result);});
            }catch(Exception ex){
                runOnUiThread(()->{busy=false;if(!isDestroyed())status.setText("Не завершено • "+(ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage()));});
            }
        });
    }
    protected void confirm(String title,String details,Runnable go){
        new FieldDialog(this).setTitle(title).setMessage(details).setPositiveButton("Продолжить",(d,i)->go.run()).setNegativeButton("Отмена",null).show();
    }
    @Override protected void onDestroy(){tasks.shutdownNow();super.onDestroy();}
}
