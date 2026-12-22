package ru.atlas.one;
import android.app.*;
import android.content.*;
import android.appwidget.*;
import android.widget.*;
import java.util.*;
public class TileWidget extends AppWidgetProvider {
    static void refresh(Context c){
        try{AppWidgetManager m=AppWidgetManager.getInstance(c);new TileWidget().onUpdate(c,m,m.getAppWidgetIds(new ComponentName(c,TileWidget.class)));}
        catch(RuntimeException ignored){}
    }
    static void pick(Activity a){
        int[] ids=a.getSystemService(AppWidgetManager.class).getAppWidgetIds(new ComponentName(a,TileWidget.class));
        if(ids.length==0){configure(a,0);return;}
        String[] labels=new String[ids.length+1];labels[0]="Добавить виджет";
        for(int j=0;j<ids.length;j++)
            labels[j+1]="#"+ids[j]+"  "+settings(a,ids[j]).getString("title","Атлас One");
        new ru.tools.FieldDialog(a).setTitle("Виджеты").setItems(labels,(d,i)->configure(a,i==0?0:ids[i-1])).show();
    }
    private static SharedPreferences settings(Context c,int id){
        return c.getSharedPreferences(id==0?"tile":"tile."+id,0);
    }
    private static void configure(Activity a,int id){
        List<Section> options=new ArrayList<>(Arrays.asList(Section.values()));options.remove(Section.ROAD);
        String[] names=new String[options.size()];for(int j=0;j<names.length;j++)names[j]=options.get(j).label;
        new ru.tools.FieldDialog(a).setTitle("Раздел для виджета").setItems(names,(d,i)->{
            Section s=options.get(i);
            LinearLayout l=ru.tools.Fields.body(a);EditText name=new EditText(a);name.setText(s.label);ru.tools.Fields.label(name,"Название");
            l.addView(name);CheckBox theme=new CheckBox(a);theme.setText("Светлый фон");theme.setTextColor(ru.tools.Fields.INK);l.addView(theme);
            if(id!=0){
                SharedPreferences cfg=settings(a,id);
                theme.setChecked(cfg.getBoolean("light",false));
                if(s.name().equals(cfg.getString("section","")))name.setText(cfg.getString("title",s.label));
            }
            new ru.tools.FieldDialog(a).setTitle(id==0?"Новый виджет":"Виджет #"+id).setView(l).setPositiveButton("Применить",(x,j)->{
                String title=name.getText().toString().trim();
                settings(a,id).edit().putString("section",s.name()).putString("title",title.isEmpty()?s.label:title).putBoolean("light",theme.isChecked()).apply();
                AppWidgetManager m=AppWidgetManager.getInstance(a);ComponentName c=new ComponentName(a,TileWidget.class);
                if(id!=0)new TileWidget().onUpdate(a,m,new int[]{id});
                else if(m.isRequestPinAppWidgetSupported())m.requestPinAppWidget(c,null,null);
                else Toast.makeText(a,"Добавьте виджет через рабочий стол",Toast.LENGTH_LONG).show();
            }).setNegativeButton("Отмена",null).show();
        }).show();
    }
    public void onUpdate(Context c,AppWidgetManager m,int[] ids){
        for(int id:ids){
            SharedPreferences p=settings(c,id);
            if(!p.contains("section")){
                SharedPreferences def=settings(c,0);
                p.edit().putString("section",def.getString("section","DEVICES"))
                    .putString("title",def.getString("title","Атлас One"))
                    .putBoolean("light",def.getBoolean("light",false)).apply();
            }
            Section s;
            try{s=Section.valueOf(p.getString("section","DEVICES"));}
            catch(IllegalArgumentException e){s=Section.DEVICES;}
            boolean light=p.getBoolean("light",false);
            RemoteViews v=new RemoteViews("android",android.R.layout.simple_list_item_1);
            SharedPreferences home=c.getSharedPreferences(OnePalette.PREFS,0);
            boolean hidden=home.getBoolean("hide."+s.name(),false);
            v.setTextViewCompoundDrawables(android.R.id.text1,hidden?R.drawable.atlas_folder:s.icon,0,0,0);
            v.setTextViewText(android.R.id.text1,"  "+p.getString("title",s.label)+" · "+(hidden?"Скрыто":LayoutProfiles.NAMES[home.getInt("layout.active",0)]));
            v.setTextColor(android.R.id.text1,light?0xff00695d:0xff85e9d0);
            v.setInt(android.R.id.text1,"setBackgroundColor",light?0xfff3f6fc:0xff0c1729);
            v.setOnClickPendingIntent(android.R.id.text1,PendingIntent.getActivity(c,id,
                new Intent(c,hidden?Dashboard.class:s.screen),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
            m.updateAppWidget(id,v);
        }
    }
    @Override public void onDeleted(Context c,int[] ids){
        for(int id:ids)c.deleteSharedPreferences("tile."+id);
    }
}
