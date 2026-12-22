package ru.tools;

import android.app.AlertDialog;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import ru.atlas.one.R;
import static ru.tools.Fields.*;

/** A native AlertDialog, with a shared header, form rows and the platform button lifecycle. */
public final class FieldDialog extends AlertDialog.Builder {
    private CharSequence title, message;
    private View content;
    private boolean cancelable=true,hasChoices;
    private int selection=-1;
    @Override public FieldDialog setItems(CharSequence[] items,DialogInterface.OnClickListener listener){
        return setAdapter(new ChoiceList(items),listener);
    }
    @Override public FieldDialog setAdapter(ListAdapter adapter,DialogInterface.OnClickListener listener){
        hasChoices=true;
        selection=adapter instanceof ChoiceList?((ChoiceList)adapter).selected:-1;
        super.setAdapter(adapter,listener);return this;
    }
    @Override public FieldDialog setMultiChoiceItems(CharSequence[] items,boolean[] checked,DialogInterface.OnMultiChoiceClickListener listener){
        hasChoices=true;super.setMultiChoiceItems(items,checked,listener);return this;
    }
    private final View opener;
    private final boolean secure;
    public FieldDialog(Context c){this(c,null);}
    FieldDialog(Context c,View source){
        super(c,R.style.FieldSheet);
        while(c instanceof ContextWrapper&&!(c instanceof android.app.Activity)){
            Context base=((ContextWrapper)c).getBaseContext();
            if(base==null||base==c)break;
            c=base;
        }
        android.app.Activity activity=c instanceof android.app.Activity?(android.app.Activity)c:null;
        opener=source!=null?source:activity!=null?activity.getCurrentFocus():null;
        secure=activity!=null&&(activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0;
    }
    @Override public FieldDialog setTitle(CharSequence s){title=s;super.setTitle(s);return this;}
    @Override public FieldDialog setTitle(int res){return setTitle(getContext().getText(res));}
    @Override public FieldDialog setMessage(CharSequence s){message=s;super.setMessage(s);return this;}
    @Override public FieldDialog setView(View v){content=v;return this;}
    @Override public FieldDialog setCancelable(boolean b){cancelable=b;super.setCancelable(b);return this;}
    public static void updateTitle(AlertDialog d,CharSequence label){
        d.setTitle(label);TextView title=d.findViewById(R.id.field_title);if(title!=null)title.setText(label);
    }
    @Override public AlertDialog create(){
        Context c=getContext();int pad=inset(c);
        boolean tall=c.getResources().getConfiguration().screenHeightDp>=550;
        if(TextUtils.isEmpty(title))setTitle(hasChoices?"Выбор":"Атлас One");
        TextView close=null;
        if(!TextUtils.isEmpty(title)){
            LinearLayout header=new LinearLayout(c);header.setOrientation(LinearLayout.VERTICAL);
            header.setPadding(pad,dp(c,tall?19:9),pad,dp(c,hasChoices?0:9));
            LinearLayout top=new LinearLayout(c);top.setGravity(Gravity.CENTER_VERTICAL);
            TextView name=text(c,title,INK,20,true);name.setId(R.id.field_title);
            if(Build.VERSION.SDK_INT>=28)name.setAccessibilityHeading(true);
            name.setMaxLines(3);name.setEllipsize(TextUtils.TruncateAt.END);
            top.addView(name,new LinearLayout.LayoutParams(0,WRAP,1));
            if(cancelable){
                close=text(c,"×",BLUE,30,false);close.setContentDescription("Закрыть");close.setId(R.id.field_close);
                close.setGravity(Gravity.CENTER);close.setFocusable(true);close.setBackground(focus(c,false));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(c,48),dp(c,48));
                lp.setMarginEnd(-dp(c,10));top.addView(close,lp);
            }
            header.addView(top,FULL,WRAP);top.setMinimumHeight(dp(c,48));
            View line=new View(c);line.setBackgroundColor(RULE);
            LinearLayout.LayoutParams rule=new LinearLayout.LayoutParams(FULL,Math.max(1,dp(c,1)));
            rule.topMargin=dp(c,tall?12:5);header.addView(line,rule);
            super.setCustomTitle(header);
        }
        if(content!=null)super.setView(prepare(content));
        AlertDialog d=super.create();
        if(close!=null)close.setOnClickListener(v->d.cancel());
        Window w=d.getWindow();
        if(w!=null){
            int width=c.getResources().getDisplayMetrics().widthPixels;
            int margin=Math.max(dp(c,12),Math.round(width*.045f));
            if(content!=null)w.setSoftInputMode(0x10 /* adjustResize for input forms */);
            if(secure)w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            w.setBackgroundDrawable(surface(c,PAPER,RULE,20));w.setDimAmount(.68f);
            w.getDecorView().setClipToOutline(true);
            if(!StudioUI.motion(c))w.setWindowAnimations(0);
            if(Build.VERSION.SDK_INT>=28)w.getDecorView().setAccessibilityPaneTitle(title);
            if(opener!=null)w.getDecorView().addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
                public void onViewAttachedToWindow(View v){}
                public void onViewDetachedFromWindow(View v){
                    opener.post(()->{
                        if(!opener.isAttachedToWindow()||!opener.isShown())return;
                        if(!opener.isInTouchMode())opener.requestFocus();
                        android.view.accessibility.AccessibilityManager m=opener.getContext().getSystemService(android.view.accessibility.AccessibilityManager.class);
                        if(m!=null&&m.isTouchExplorationEnabled()){
                            opener.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS,null);
                            if(opener instanceof android.widget.Spinner)
                                opener.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_SELECTED);
                        }
                    });
                }
            });
            // Installing the themed decor may reset a dialog to WRAP_CONTENT.
            w.setLayout(Math.min(dp(c,534),width-2*margin),WRAP);
        }
        if(cancelable)d.setOnKeyListener((dialog,key,event)->{
            if(key!=KeyEvent.KEYCODE_ESCAPE)return false;
            if(event.getAction()==KeyEvent.ACTION_UP)dialog.cancel();
            return true;
        });
        d.setOnShowListener(ignored->{
            ListView list=d.getListView();
            if(list!=null){
                list.setDivider(null);list.setDividerHeight(0);
                list.setSelector(surface(c,TINT,0,11));
                if(list.getChoiceMode()==ListView.CHOICE_MODE_MULTIPLE){
                    // Style only attached rows. Stripping the native adapter would lose check state.
                    list.getViewTreeObserver().addOnGlobalLayoutListener(()->{
                        for(int i=0;i<list.getChildCount();i++){
                            View child=list.getChildAt(i);
                            if(!(child instanceof CheckedTextView))continue;
                            CheckedTextView row=(CheckedTextView)child;
                            if(row.getMinHeight()==dp(c,54)&&row.getCurrentTextColor()==INK)continue;
                            row.setMinHeight(dp(c,54));row.setTextSize(16);row.setTextColor(INK);
                            row.setCheckMarkTintList(toggle());row.setSingleLine(false);
                            row.setPaddingRelative(0,dp(c,10),dp(c,4),dp(c,10));
                        }
                    });
                }
                list.setPaddingRelative(pad,dp(c,tall?17:8),pad,dp(c,tall?25:10));
                list.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
                if(!TextUtils.isEmpty(title))list.setContentDescription(title);
                if(selection>=0&&selection<list.getCount()){
                    list.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
                    list.setItemChecked(selection,true);
                    if(!list.isInTouchMode()){list.requestFocus();list.setSelection(selection);}
                    if(Build.VERSION.SDK_INT>=30)list.setStateDescription("Выбран пункт "+(selection+1)+" из "+list.getCount());
                    if(selection>3)list.setSelectionFromTop(selection,dp(c,52));
                }
            }
            for(int id:new int[]{-1,-2,-3}){
                Button b=d.getButton(id);if(b==null)continue;
                b.setAllCaps(false);b.setTextColor(id==-2?LABEL:BLUE);b.setTextSize(15);
                b.setMinHeight(dp(c,48));b.setMinWidth(0);
                if(id==-1&&b.getVisibility()==View.VISIBLE){
                    b.setTextColor(BLUE);
                    b.setBackground(ru.atlas.one.Design.action(c,TINT,0,BLUE,14));
                    b.setPaddingRelative(dp(c,16),dp(c,9),dp(c,16),dp(c,9));
                }
                b.setSingleLine(false);b.setMaxLines(4);b.setFocusable(true);
                if(id!=-1&&b.getVisibility()==View.VISIBLE)b.setBackground(ru.atlas.one.Design.action(c,PAPER,0,BLUE,12));
            }
            TextView body=d.findViewById(android.R.id.message);
            if(body!=null){body.setTextColor(INK);body.setTextSize(16);body.setLineSpacing(dp(c,3),1);}
        });
        return d;
    }
    private View prepare(View original){
        Context c=getContext();View v=original;
        if(v instanceof EditText||v instanceof Spinner){
            LinearLayout body=new LinearLayout(c);body.setOrientation(LinearLayout.VERTICAL);
            body.addView(v,FULL,WRAP);v=body;
        }
        boolean scroll=v instanceof ScrollView;
        View inner=scroll?((ScrollView)v).getChildAt(0):v;
        if(inner==null)return v;
        if(inner instanceof LinearLayout&&((LinearLayout)inner).getOrientation()==LinearLayout.VERTICAL){
            LinearLayout box=(LinearLayout)inner;
            boolean inputs=false,hasList=false;
            for(int i=0;i<box.getChildCount();i++){
                View child=box.getChildAt(i);
                if(child instanceof EditText||child instanceof Spinner){
                    box.removeViewAt(i);box.addView(field(child),i,new LinearLayout.LayoutParams(FULL,WRAP));
                    inputs=true;
                }
                if(child instanceof AdapterView&&!(child instanceof Spinner)||child instanceof ScrollView)hasList=true;
            }
            if(inputs||box.getTag()==Fields.class){
                int pad=inset(c);box.setPadding(pad,dp(c,6),pad,dp(c,15));
                if(inputs&&!TextUtils.isEmpty(message)){
                    box.addView(note(c,message.toString()),0);super.setMessage((CharSequence)null);
                }
                if(!scroll&&!hasList){
                    ScrollView frame=new ScrollView(c);frame.addView(box,FULL,WRAP);v=frame;
                }
            }
        }
        contrast(inner);
        return v;
    }
    // Labels created with the activity's dark theme need a foreground for white paper.
    // Leave photos, lists, colored remotes and custom buttons on their own backgrounds.
    private void contrast(View v){
        if(v instanceof Fields.Row||v instanceof AdapterView||v instanceof EditText)return;
        if(v instanceof CompoundButton){
            CompoundButton b=(CompoundButton)v;
            if(b instanceof CheckBox||b instanceof RadioButton||b instanceof Switch){
                b.setTextColor(INK);b.setButtonTintList(toggle());b.setMinHeight(dp(v.getContext(),52));b.setTextSize(16);
                if(b instanceof Switch){
                    ((Switch)b).setThumbTintList(toggle());
                    ((Switch)b).setTrackTintList(ColorStateList.valueOf(0xffc8d7ea));
                }
            }
        }else if(v instanceof TextView){
            TextView t=(TextView)v;
            if(t.getBackground()==null&&Color.luminance(t.getCurrentTextColor())>.18){
                t.setTextColor(t.hasOnClickListeners()?BLUE:t.getTextSize()<dp(t.getContext(),15)?LABEL:INK);
                t.setLinkTextColor(BLUE);
            }
        }else if(v instanceof LinearLayout||v instanceof ScrollView){
            if(v.getBackground()!=null)return;
            ViewGroup box=(ViewGroup)v;
            for(int i=0;i<box.getChildCount();i++)contrast(box.getChildAt(i));
        }
    }
}
