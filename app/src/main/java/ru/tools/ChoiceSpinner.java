package ru.tools;

import android.app.AlertDialog;
import android.content.Context;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import ru.atlas.one.R;

/** Keep native Spinner selection and callbacks. Replace only its choice window. */
final class ChoiceSpinner extends Spinner {
    private AlertDialog dialog;
    private String[] captions,values;
    ChoiceSpinner(Context c){
        super(Fields.light(c),Spinner.MODE_DIALOG);
        setBackgroundTintList(null);
        setBackground(Fields.focus(c,false));
        android.graphics.drawable.Drawable arrow=c.getDrawable(R.drawable.drop_down).mutate();
        arrow.setTint(Fields.BLUE);setForeground(arrow);
        setForegroundGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        setPaddingRelative(0,0,Math.max(arrow.getIntrinsicWidth(),Fields.dp(c,21)),0);
        setMinimumHeight(Fields.dp(c,52));
    }
    void describe(String[] names,String[] details){captions=names;values=details;}
    @Override public boolean performClick(){
        SpinnerAdapter source=getAdapter();
        if(!isEnabled()||!isAttachedToWindow()||source==null||source.getCount()==0)return false;
        if(dialog!=null&&dialog.isShowing())return true;
        CharSequence title=getPrompt();
        if(TextUtils.isEmpty(title))title=getContentDescription();
        if(TextUtils.isEmpty(title))title=(CharSequence)getTag(R.id.field_label);
        if(TextUtils.isEmpty(title))title="Выбор";
        int count=source.getCount();
        String[] items=new String[count];
        for(int i=0;i<count;i++)items[i]=String.valueOf(source.getItem(i));
        boolean paired=values!=null&&captions!=null&&values.length==count&&captions.length==count;
        ChoiceList choices=new ChoiceList(paired?values:items).selected(getSelectedItemPosition());
        if(paired)choices.captions(captions);
        AlertDialog popup=new FieldDialog(getContext(),this).setTitle(title).setAdapter(choices,(d,i)->{
            if(isAttachedToWindow()&&isEnabled()&&getAdapter()==source&&i<source.getCount()
                    &&items[i].equals(String.valueOf(source.getItem(i))))setSelection(i);
        }).create();
        if(getRootView().getLayoutParams() instanceof WindowManager.LayoutParams &&
                ((((WindowManager.LayoutParams)getRootView().getLayoutParams()).flags&WindowManager.LayoutParams.FLAG_SECURE)!=0))
            popup.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog=popup;setActivated(true);
        popup.setOnDismissListener(d->{
            if(dialog==popup){dialog=null;setActivated(false);}
        });
        popup.show();return true;
    }
    @Override protected void onDetachedFromWindow(){
        if(dialog!=null){dialog.dismiss();dialog=null;setActivated(false);}
        super.onDetachedFromWindow();
    }
}
