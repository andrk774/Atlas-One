package ru.atlas;
import android.appwidget.*;
import android.app.*;
import android.content.*;
import android.widget.*;
public class FolderWidget extends AppWidgetProvider{
    static void pin(FilesActivity h){
        AppWidgetManager m=AppWidgetManager.getInstance(h);ComponentName name=new ComponentName(h,FolderWidget.class);
        new FolderWidget().onUpdate(h,m,m.getAppWidgetIds(name));
        if(m.isRequestPinAppWidgetSupported())m.requestPinAppWidget(name,null,null);else h.toast("Добавьте виджет через рабочий стол");
    }
    public void onUpdate(Context c,AppWidgetManager m,int[] ids){
        RemoteViews v=new RemoteViews("android",android.R.layout.simple_list_item_1);
        v.setTextViewText(android.R.id.text1,"▸ Атлас • "+new java.io.File(c.getSharedPreferences("settings",0).getString("widget","")).getName());
        v.setInt(android.R.id.text1,"setBackgroundColor",0xff192936);v.setTextColor(android.R.id.text1,0xff82ffe9);
        v.setOnClickPendingIntent(android.R.id.text1,PendingIntent.getActivity(c,14,new Intent(c,FilesActivity.class).setAction("ru.atlas.folder"),PendingIntent.FLAG_IMMUTABLE));
        for(int id:ids)m.updateAppWidget(id,v);
    }
}
