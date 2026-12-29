package ru.tools;

import android.content.Context;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import ru.atlas.one.R;
import static ru.tools.Fields.*;

/** One list item per action. Optional captions and section titles never shift indices. */
public final class ChoiceList extends BaseAdapter {
    private final CharSequence[] values;
    private CharSequence[] names;
    private String[] headings;
    private int[] icons,colors,iconColors;
    private int height=54, size=16;
    int selected=-1;
    public ChoiceList(CharSequence[] values){this.values=values;}
    public ChoiceList selected(int position){
        if(position>=0&&position<values.length)selected=position;
        return this;
    }
    public ChoiceList captions(String... titles){
        if(titles.length!=values.length)throw new IllegalArgumentException("caption count");
        names=titles;return this;
    }
    public ChoiceList heading(int index,String name){
        if(headings==null)headings=new String[values.length];
        headings[index]=name;return this;
    }
    public ChoiceList icons(int[] resources){icons=resources;return this;}
    public ChoiceList iconColors(int[] tints){
        if(tints.length!=values.length)throw new IllegalArgumentException("icon tint count");
        iconColors=tints;return this;
    }
    public ChoiceList colors(int[] swatches){colors=swatches;return this;}
    public ChoiceList density(int minDp,int sp){height=Math.max(48,minDp);size=sp;return this;}
    // Carry the active group forward once, even when thousands of rows share one heading.
    String[] searchKeys(){
        String[] keys=new String[values.length];
        String group="";
        for(int i=0;i<values.length;i++){
            if(headings!=null&&!TextUtils.isEmpty(headings[i]))group=headings[i];
            keys[i]=(group+" "+(names==null?"":names[i])+" "+values[i]).toLowerCase(java.util.Locale.ROOT);
        }
        return keys;
    }
    public int getCount(){return values.length;}
    public CharSequence getItem(int i){return values[i];}
    public long getItemId(int i){return i;}
    private static Drawable icon(Context c,int id,int color,int edge){
        Drawable d=c.getDrawable(id).mutate();d.setTint(color);d.setBounds(0,0,dp(c,edge),dp(c,edge));return d;
    }
    @Override public View getView(int i,View reuse,ViewGroup parent){
        Context c=parent.getContext();boolean checked=selected==i;
        TextView value;
        View item;
        if(names==null&&headings==null&&reuse instanceof TextView){
            value=(TextView)reuse;item=value;
        }else{
            value=text(c,"",INK,size,false);
            value.setMinHeight(dp(c,height));
            value.setPaddingRelative(0,dp(c,11),0,dp(c,11));
            value.setCompoundDrawablePadding(dp(c,10));value.setLineSpacing(dp(c,2),1);
            item=names==null?value:new Fields.Row(names[i],value);
            if(headings!=null&&!TextUtils.isEmpty(headings[i])){
                LinearLayout group=new LinearLayout(c);group.setOrientation(LinearLayout.VERTICAL);
                TextView section=Fields.heading(c,headings[i]);
                section.setPadding(0,dp(c,i==0?4:16),0,dp(c,9));
                group.addView(section,FULL,WRAP);group.addView(item,FULL,WRAP);item=group;
            }
            item.setLayoutParams(new AbsListView.LayoutParams(FULL,WRAP));
        }
        value.setText(values[i]);
        value.setSelected(checked);
        value.setBackground(checked?surface(c,TINT,0,11):null);
        value.setPaddingRelative(dp(c,8),dp(c,11),dp(c,8),dp(c,11));
        value.setTextColor(checked?BLUE:INK);
        value.setTypeface(android.graphics.Typeface.create(checked?"sans-serif-medium":"sans-serif",android.graphics.Typeface.NORMAL));
        Drawable start=null;
        if(icons!=null&&icons.length>0)start=icon(c,icons[icons.length==1?0:i],iconColors!=null?iconColors[i]:checked?BLUE:LABEL,22);
        if(colors!=null){
            GradientDrawable dot=surface(c,colors[i],RULE,12);
            dot.setBounds(0,0,dp(c,20),dp(c,20));start=dot;
        }
        value.setCompoundDrawablesRelative(start,null,checked?icon(c,R.drawable.bt_done,BLUE,19):null,null);
        return item;
    }
}
