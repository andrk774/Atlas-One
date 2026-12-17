package ru.tools;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import ru.atlas.one.R;

/** Shared visual language for Atlas forms and read-only property lists. */
public final class Fields {
    public static final int INK=0xff282f39, LABEL=0xff60738b, BLUE=0xff1062d5,
            RULE=0xffd9e1eb, PAPER=Color.WHITE, TINT=0xffedf4ff;
    static final int FULL=-1, WRAP=-2;
    private Fields(){}
    static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    static int inset(Context c){return dp(c,c.getResources().getConfiguration().screenWidthDp>=520?26:19);}
    static GradientDrawable surface(Context c,int fill,int edge,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(c,radius));
        if(edge!=0)g.setStroke(Math.max(1,dp(c,1)),edge);
        return g;
    }
    static StateListDrawable focus(Context c,boolean inline){
        StateListDrawable bg=new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused},surface(c,inline?PAPER:0xfff4f8ff,BLUE,inline?14:8));
        bg.addState(new int[]{android.R.attr.state_pressed},surface(c,TINT,0,8));
        bg.addState(new int[0],surface(c,inline?PAPER:Color.TRANSPARENT,inline?RULE:0,inline?14:8));
        return bg;
    }
    static ColorStateList toggle(){
        return new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{BLUE,LABEL});
    }
    static TextView text(Context c,CharSequence value,int color,int size,boolean bold){
        TextView v=new TextView(c);
        v.setText(value);v.setTextColor(color);v.setTextSize(size);v.setIncludeFontPadding(false);
        v.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return v;
    }
    public static LinearLayout body(Context c){
        LinearLayout layout=new LinearLayout(c);layout.setOrientation(LinearLayout.VERTICAL);
        layout.setTag(Fields.class);return layout;
    }
    public static LinearLayout section(Context c){
        LinearLayout box=new LinearLayout(c);box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(surface(c,PAPER,RULE,16));int pad=inset(c);
        box.setPadding(pad,dp(c,10),pad,dp(c,12));return box;
    }
    public static TextView heading(Context c,String title){
        TextView v=text(c,title,INK,15,true);v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(0,dp(c,18),0,dp(c,10));return v;
    }
    public static TextView note(Context c,String value){
        TextView v=text(c,value,LABEL,14,false);
        v.setLineSpacing(dp(c,2),1);v.setPadding(0,dp(c,9),0,dp(c,10));return v;
    }
    public static TextView detail(LinearLayout box,String name,CharSequence value){
        TextView v=text(box.getContext(),TextUtils.isEmpty(value)?"Не указано":value,INK,15,false);
        v.setTextIsSelectable(true);v.setPadding(dp(v.getContext(),6),0,0,0);
        box.addView(new Row(name,v),FULL,WRAP);return v;
    }
    /** The keyed tag never replaces the app's own field identifier. */
    public static void label(View v,String title){v.setTag(R.id.field_label,title);}
    public static void paper(EditText e){
        Context c=e.getContext();e.setTextColor(INK);e.setHintTextColor(LABEL);
        e.setHighlightColor(0xffbdd9ff);e.setLinkTextColor(BLUE);
        e.setBackgroundTintList(null);e.setBackground(focus(c,true));
        e.setMinHeight(dp(c,48));
        if(android.os.Build.VERSION.SDK_INT>=29){
            GradientDrawable caret=new GradientDrawable();caret.setColor(BLUE);caret.setSize(Math.max(2,dp(c,2)),dp(c,22));
            e.setTextCursorDrawable(caret);
        }
    }
    public static void search(EditText e){
        Context c=e.getContext();paper(e);e.setPadding(dp(c,14),dp(c,8),dp(c,14),dp(c,8));
    }
    public static void searchBar(LinearLayout shell,EditText e){
        paper(e);e.setBackground(null);shell.setBackground(focus(e.getContext(),true));
        shell.setAddStatesFromChildren(true);
        for(int i=0;i<shell.getChildCount();i++){
            View v=shell.getChildAt(i);if(v instanceof ImageView)((ImageView)v).setColorFilter(BLUE);
        }
    }
    public static Context light(Context c){return new ContextThemeWrapper(c,R.style.FieldSheet);}
    public static Spinner spinner(Context c){
        return new ChoiceSpinner(c);
    }
    public static Spinner spinner(Context c,String[] names,String[] values){
        ChoiceSpinner field=new ChoiceSpinner(c);field.describe(names,values);return field;
    }
    public static View choice(String name,Spinner spinner){
        if(spinner.getTag(R.id.field_label)==null)label(spinner,name);
        spinner.setBackgroundTintList(ColorStateList.valueOf(BLUE));spinner.setMinimumHeight(dp(spinner.getContext(),48));
        return new Row(name,spinner);
    }
    static View field(View field){
        CharSequence caption=(CharSequence)field.getTag(R.id.field_label);
        if(field instanceof Spinner){
            if(TextUtils.isEmpty(caption))caption=field.getContentDescription();
            return choice(TextUtils.isEmpty(caption)?"Выбор":caption.toString(),(Spinner)field);
        }
        EditText e=(EditText)field;Context c=e.getContext();CharSequence hint=e.getHint();
        if(TextUtils.isEmpty(caption)){
            if(!TextUtils.isEmpty(hint)){caption=hint;hint="";}
            else caption="Значение";
        }
        paper(e);e.setTextSize(15);e.setMinHeight(dp(c,48));
        e.setPadding(dp(c,6),dp(c,9),dp(c,6),dp(c,9));e.setBackground(focus(c,false));
        e.setHint(TextUtils.isEmpty(hint)?"Введите":hint);
        e.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        return new Row(caption,e);
    }
    /** Keep the actual widget, its validation, focus, autofill and visibility intact. */
    static final class Row extends LinearLayout {
        final TextView name;
        final View value;
        final LayoutParams left=new LayoutParams(0,WRAP);
        final LayoutParams right=new LayoutParams(0,WRAP);
        Row(CharSequence label,View control){
            super(control.getContext());value=control;
            name=text(getContext(),label,LABEL,15,false);
            if(control.getId()==NO_ID)control.setId(generateViewId());
            name.setLabelFor(control.getId());
            setGravity(Gravity.CENTER_VERTICAL);setBaselineAligned(false);
            setMinimumHeight(dp(getContext(),control instanceof EditText||control instanceof Spinner?50:42));
            addView(name,left);addView(control,right);
        }
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            if(value.getVisibility()==GONE){setMeasuredDimension(0,0);return;}
            int width=MeasureSpec.getSize(widthSpec);
            float scale=getResources().getConfiguration().fontScale;
            boolean stack=width<dp(getContext(),248)*scale;
            int dir=stack?VERTICAL:HORIZONTAL;
            if(getOrientation()!=dir)setOrientation(dir);
            int split=Math.round(width*.355f);
            left.width=stack?FULL:split;right.width=stack?FULL:width-split;
            name.setPaddingRelative(0,dp(getContext(),stack?10:6),dp(getContext(),stack?0:7),dp(getContext(),stack?4:6));
            right.bottomMargin=stack?dp(getContext(),8):0;
            super.onMeasure(widthSpec,heightSpec);
        }
    }
}
