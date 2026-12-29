package ru.torrent;

import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import ru.atlas.one.R;
import ru.atlas.one.OnePalette;

/** Native controls with the same ink, mint and pastel accents as the launcher. */
final class TransferStyle {
    static final int WHITE=0xfff3f6fc,MINT=0xff85e9d0,DIM=0xffafbed4,BLUE=0xff92c7ff,PURPLE=0xffc3b2ff,AMBER=0xffffc986;
    final Torrents a;
    TransferStyle(Torrents activity){a=activity;}
    int dp(int n){return a.dp(n);}
    TextView bold(String text,int size,int color){
        TextView t=a.text(text,size,color);t.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));return t;
    }
    ImageView icon(int id,int color,int pad){
        ImageView i=new ImageView(a);i.setImageResource(id);i.setColorFilter(color);
        int p=dp(pad);i.setPadding(p,p,p,p);i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return i;
    }
    void click(View v,String label,Runnable action){
        v.setContentDescription(label);v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        v.setFocusable(true);v.setClickable(true);v.setOnClickListener(x->action.run());
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x33b2f9ef),null,a.box(0xffffffff,17)));
        v.setOnFocusChangeListener((b,on)->{if(on){GradientDrawable border=a.box(0,17);border.setStroke(dp(2),MINT);b.setForeground(border);}
            else b.setForeground(new RippleDrawable(ColorStateList.valueOf(0x33b2f9ef),null,a.box(0xffffffff,17)));});
    }
    void bar(LinearLayout root){
        LinearLayout bar=a.row();root.addView(bar);
        ImageView back=icon(R.drawable.bt_back,WHITE,11);
        click(back,"Назад",a::finish);bar.addView(back,dp(48),dp(48));a.gap(bar,5);
        a.grow(bar,bold("Торренты",a.getResources().getConfiguration().screenWidthDp<355?21:25,WHITE));
        ImageView info=icon(R.drawable.one_info,DIM,13),settings=icon(R.drawable.bt_sliders,MINT,13);
        click(info,"Справка",a::explain);click(settings,"Настройки передач",a.tools::settings);
        bar.addView(info,dp(48),dp(48));settings.setBackground(a.box(0xff1c3236,16));bar.addView(settings,dp(48),dp(48));
    }
    void shortcut(LinearLayout row,int res,String label,int tint,Runnable task){
        LinearLayout g=a.col();g.setGravity(Gravity.CENTER_HORIZONTAL);g.setPadding(0,dp(10),0,dp(9));
        ImageView icon=icon(res,tint,10);icon.setBackground(a.box(0x18000000|(tint&0xffffff),15));
        g.addView(icon,dp(44),dp(44));a.gap(g,6);TextView t=a.text(label,13,WHITE);t.setGravity(Gravity.CENTER);
        g.addView(t);click(g,label,task);a.grow(row,g);
    }
    TextView action(String title,int res,boolean primary,Runnable work){
        TextView b=a.button(title,primary,work);
        if(a.getResources().getConfiguration().fontScale<=1.18f&&a.getResources().getConfiguration().screenWidthDp>=350){
            OnePalette palette=new OnePalette(a);
            int tint=primary?OnePalette.foreground(palette.accent):palette.accent;
            Drawable d=a.getDrawable(res).mutate();d.setTint(tint);d.setBounds(0,0,dp(19),dp(19));
            b.setCompoundDrawablesRelative(d,null,null,null);b.setCompoundDrawablePadding(dp(6));
            b.setPadding(dp(12),dp(10),dp(12),dp(10));
        }
        return b;
    }
    void actions(LinearLayout root){
        LinearLayout add=a.row();root.addView(add);
        a.grow(add,action("Magnet",R.drawable.bt_magnet,true,a::magnet));a.gap(add,10);
        a.grow(add,action("Файл .torrent",R.drawable.bt_paper,false,a::pick));a.gap(root,6);
        LinearLayout row=a.row();root.addView(row);
        shortcut(row,R.drawable.one_search,"Поиск",BLUE,a.tools::search);
        shortcut(row,R.drawable.bt_add,"Создать",MINT,a.tools::make);
        android.content.res.Configuration config=a.getResources().getConfiguration();
        if((config.screenWidthDp-34)/config.fontScale<248){
            row=a.row();root.addView(row);
        }
        shortcut(row,R.drawable.bt_server,"Серверы",PURPLE,a.tools::servers);
        shortcut(row,R.drawable.bt_folder,"Папка",AMBER,()->a.folder(null));
    }
    private TextView period,reason;
    private LinearLayout card;
    void schedule(LinearLayout root){
        card=a.col();int p=dp(17);card.setPadding(p,dp(15),p,dp(15));
        ru.atlas.one.OnePalette palette=new ru.atlas.one.OnePalette(a);
        if(ru.atlas.one.SectionAppearance.mode(a)==0)card.setBackground(new Waves());
        else card.setBackground(ru.atlas.one.Design.banner(a,palette,palette.accent));
        click(card,"Автоматизация",a.tools::automation);
        LinearLayout header=a.row();card.addView(header);
        header.addView(icon(R.drawable.bt_clock,MINT,0),dp(20),dp(20));a.gap(header,9);
        a.grow(header,bold("Автоматизация",16,WHITE));header.addView(icon(R.drawable.bt_next,MINT,0),dp(20),dp(20));
        a.gap(card,11);period=bold("",23,WHITE);card.addView(period);a.gap(card,4);
        reason=a.text("",13,MINT);card.addView(reason);root.addView(card,-1,-2);refresh();
    }
    void refresh(){
        if(card==null)return;
        Policy p=a.policy;
        String window=p.auto()?(p.from()==p.until()?"Весь день":Rules.time(p.from())+" – "+Rules.time(p.until())):"Настроить график";
        String days=p.days()==127?"Ежедневно":p.days()==31?"Будни":p.days()==96?"Выходные":"По дням недели";
        String why=p.blocked();
        String state=p.auto()?days+"  ·  "+(why.isEmpty()?"Условия выполнены":why):"Расписание  ·  Зарядка  ·  RSS";
        if(p.auto()&&p.prefs.getBoolean("rss",false))state+="  ·  RSS";
        if(!window.contentEquals(period.getText()))period.setText(window);
        if(!state.contentEquals(reason.getText()))reason.setText(state);
        card.setContentDescription("Автоматизация. "+window+". "+state);
    }
    final class Waves extends Drawable {
        final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path=new Path();
        public void draw(Canvas c){
            RectF area=new RectF(getBounds());float w=area.width(),h=area.height();
            if(w<1||h<1)return;
            brush.setStyle(Paint.Style.FILL);
            brush.setShader(new LinearGradient(0,0,w,h,0xff163331,0xff20344a,Shader.TileMode.CLAMP));
            c.drawRoundRect(area,dp(21),dp(21),brush);
            path.reset();path.addRoundRect(area,dp(21),dp(21),Path.Direction.CW);
            c.save();c.clipPath(path);
            brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(dp(1));
            brush.setShader(new LinearGradient(w*.5f,0,w,0,new int[]{0x009be6e4,0x2682bdeb,0x7379f9ce},null,Shader.TileMode.CLAMP));
            for(int i=0;i<14;i++){
                path.reset();path.moveTo(.47f*w,h*(.78f+i*.033f));
                path.cubicTo(w*.64f,h*(.28f+i*.032f),w*.79f,h*(1.55f-i*.069f),w*1.05f,h*(.29f+i*.036f));
                c.drawPath(path,brush);
            }
            c.restore();brush.setShader(null);
        }
        public void setAlpha(int alpha){brush.setAlpha(alpha);}
        public void setColorFilter(ColorFilter filter){brush.setColorFilter(filter);}
        @SuppressWarnings("deprecation") // Drawable.getOpacity is abstract.
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    void progress(LinearLayout card,Jobs.Item job,Transfer.Live live,long have,long total,String status){
        int color=job.done&&!job.needsCopy()?MINT:live!=null?BLUE:AMBER;
        int id=job.done&&!job.needsCopy()?R.drawable.bt_done:live!=null?R.drawable.one_torrent:R.drawable.bt_pause;
        LinearLayout top=a.row();ImageView image=icon(id,color,9);image.setBackground(a.box(0x19000000|(color&0xffffff),14));
        top.addView(image,dp(40),dp(40));a.gap(top,12);LinearLayout item=a.col();a.grow(top,item);
        TextView title=bold(job.name,16,WHITE);title.setMaxLines(3);title.setEllipsize(android.text.TextUtils.TruncateAt.END);item.addView(title);
        a.gap(item,4);item.addView(a.text(status,13,color));card.addView(top);a.gap(card,14);
        int pct=total<=0?0:(int)Math.min(100,100d*have/total);
        ProgressBar bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
        LayerDrawable layers=new LayerDrawable(new Drawable[]{a.box(0xff354358,5),
            new android.graphics.drawable.ScaleDrawable(a.box(MINT,5),Gravity.START,1f,-1f)});
        layers.setId(0,android.R.id.background);layers.setId(1,android.R.id.progress);bar.setProgressDrawable(layers);
        bar.setMax(1000);bar.setIndeterminate(total<=0&&live!=null);bar.setProgress(total<=0?0:(int)(1000d*have/total));card.addView(bar,-1,dp(7));
        a.gap(card,8);LinearLayout meta=a.row();card.addView(meta);
        a.grow(meta,a.text(total<=0?"Размер уточняется":Torrents.size(have)+" из "+Torrents.size(total),13,DIM));
        if(total>0)meta.addView(bold(pct+"%",14,MINT));
    }
}
