package ru.volna;
import ru.atlas.one.R;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;

public class Widget extends AppWidgetProvider {
    public void onUpdate(Context c,AppWidgetManager manager,int[] ids){
        RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.widget);
        PendingIntent open=PendingIntent.getActivity(c,0,new Intent(c,Home.class),PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.open,open);v.setOnClickPendingIntent(R.id.brand,open);
        v.setOnClickPendingIntent(R.id.recent,PendingIntent.getActivity(c,1,new Intent(c,Home.class).putExtra("recent",true),PendingIntent.FLAG_IMMUTABLE));
        manager.updateAppWidget(ids,v);
    }
}
