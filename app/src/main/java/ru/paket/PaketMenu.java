package ru.paket;

import android.app.AlertDialog;
import android.graphics.drawable.*;
import ru.tools.FieldDialog;
import ru.tools.ChoiceList;
import android.text.TextUtils;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import java.util.function.IntConsumer;
import ru.atlas.one.R;
import ru.tools.StudioUI;
import ru.tools.Fields;

/** One choice dialog per activity. Choice state belongs to Main, never to a recycled row. */
final class PaketMenu {
    private static final int ACTIVE=Fields.TINT;
    private final Main host;
    private AlertDialog current;

    PaketMenu(Main host){this.host=host;}
    private int dp(int n){return host.dp(n);}
    Drawable icon(int id,int size,int tint){
        Drawable d=host.getDrawable(id).mutate();
        d.setTint(tint);d.setBounds(0,0,dp(size),dp(size));return d;
    }
    void style(TextView button,String title){
        button.setCompoundDrawablePadding(dp(3));
        button.setPaddingRelative(dp(6),0,dp(6),0);
        button.setMaxLines(1);button.setEllipsize(TextUtils.TruncateAt.END);
        button.setAutoSizeTextTypeUniformWithConfiguration(11,15,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        button.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View v,AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(v,info);
                info.setClassName(Spinner.class.getName());info.setCanOpenPopup(true);
                info.setContentDescription(title+", "+button.getText()+(button.isActivated()?", раскрыто":", свернуто"));
            }
        });
        expanded(button,false);
    }
    private void expanded(TextView button,boolean open){
        ru.atlas.one.OnePalette p=new ru.atlas.one.OnePalette(host);
        ru.atlas.one.Design.managed(button);button.setActivated(open);button.setTextColor(p.ink);
        button.setCompoundDrawablesRelative(null,null,icon(open?R.drawable.drop_up:R.drawable.drop_down,18,p.accent),null);
        if(open){
            GradientDrawable rim=host.fill(p.card,16);rim.setStroke(dp(2),p.accent);button.setBackground(rim);
        }else button.setBackground(ru.atlas.one.Design.action(host,p.card,p.edge,p.accent,16));
    }
    void close(){if(current!=null)current.dismiss();}

    void show(View anchor,String title,String[] labels,int[] icons,int selected,IntConsumer choose){
        if(host.isFinishing()||host.isDestroyed()||!anchor.isAttachedToWindow()||labels.length==0)return;
        close();
        final boolean choice=selected>=0;
        ChoiceList rows=new ChoiceList(labels).icons(icons).selected(selected);
        AlertDialog popup=new FieldDialog(host).setTitle(title).setAdapter(rows,(d,i)->{
            if(d!=current||host.isFinishing()||host.isDestroyed())return;
            choose.accept(i);
        }).create();
        View.OnAttachStateChangeListener lifecycle=new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){popup.dismiss();}
        };
        popup.setOnDismissListener(d->{
            anchor.removeOnAttachStateChangeListener(lifecycle);
            if(current==popup){
                current=null;
                if(choice)expanded((TextView)anchor,false);
            }
        });
        current=popup;anchor.addOnAttachStateChangeListener(lifecycle);
        if(choice)expanded((TextView)anchor,true);
        popup.show();StudioUI.reveal(popup.getListView());
    }
}
