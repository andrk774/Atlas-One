package ru.atlas.one;
import android.app.*;
import android.content.*;
import android.appwidget.*;
import android.widget.*;
import java.util.*;
public class TileWidget extends AppWidgetProvider {
    static void pick(Activity a){
        List<Section> options=new ArrayList<>(Arrays.asList(Section.values()));options.remove(Section.ROAD);
        String[] names=new String[options.size()];for(int j=0;j<names.length;j++)names[j]=options.get(j).label;
        new ru.tools.FieldDialog(a).setTitle("Раздел для виджета").setItems(names,(d,i)->{
            Section s=options.get(i);
            LinearLayout l=ru.tools.Fields.body(a);EditText name=new EditText(a);name.setText(s.label);ru.tools.Fields.label(name,"Название");
            l.addView(name);CheckBox theme=new CheckBox(a);theme.setText("Светлый фон");theme.setTextColor(ru.tools.Fields.INK);l.addView(theme);
            new ru.tools.FieldDialog(a).setTitle("Виджет на рабочем столе").setMessage("Настройка применяется ко всем виджетам быстрого запуска Атлас One.").setView(l).setPositiveButton("Применить",(x,j)->{
                a.getSharedPreferences("tile",0).edit().putString("section",s.name()).putString("title",name.getText().toString()).putBoolean("light",theme.isChecked()).apply();
                AppWidgetManager m=AppWidgetManager.getInstance(a);ComponentName c=new ComponentName(a,TileWidget.class);
                new TileWidget().onUpdate(a,m,m.getAppWidgetIds(c));
                if(m.isRequestPinAppWidgetSupported())m.requestPinAppWidget(c,null,null);
                else Toast.makeText(a,"Добавьте виджет через рабочий стол",Toast.LENGTH_LONG).show();
            }).setNegativeButton("Отмена",null).show();
        }).show();
    }
    public void onUpdate(Context c,AppWidgetManager m,int[] ids){
        SharedPreferences p=c.getSharedPreferences("tile",0);Section s=Section.valueOf(p.getString("section","DEVICES"));
        boolean light=p.getBoolean("light",false);
        RemoteViews v=new RemoteViews("android",android.R.layout.simple_list_item_1);
        v.setTextViewText(android.R.id.text1,"  ◈  "+p.getString("title",s.label));
        v.setTextColor(android.R.id.text1,light?0xff00695d:0xff85e9d0);
        v.setInt(android.R.id.text1,"setBackgroundColor",light?0xfff3f6fc:0xff0c1729);
        v.setOnClickPendingIntent(android.R.id.text1,PendingIntent.getActivity(c,190,new Intent(c,s.screen),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        m.updateAppWidget(ids,v);
    }
}
