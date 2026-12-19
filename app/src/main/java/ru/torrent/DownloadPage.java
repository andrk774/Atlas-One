package ru.torrent;

import android.content.Intent;
import android.os.*;
import android.widget.*;
import ru.tools.Downloads;
import java.util.*;

public final class DownloadPage extends ru.atlas.one.SheetPage {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final LinkedHashMap<Object,TextView> rows=new LinkedHashMap<>();
    private Jobs torrents;
    private Policy policy;
    private final Runnable update=new Runnable(){
        public void run(){
            Set<Object> seen=new HashSet<>();
            for(Downloads.Item item:Downloads.list()){
                seen.add(item);
                TextView row=rows.computeIfAbsent(item,k->action("",()->{
                    if(item.active())confirm("Отменить загрузку?",item.destination,item::cancel);
                    else startActivity(new Intent(DownloadPage.this,item.protocol.equals("HTTPS")?ru.reliz.Main.class:ru.atlas.FilesActivity.class));
                }));
                String label=item.label()+(item.active()?"\nОтменить…":"\nОткрыть раздел");
                if(!label.contentEquals(row.getText()))row.setText(label);
            }
            for(Jobs.Item item:torrents.list()){
                seen.add(item.id);
                TextView row=rows.computeIfAbsent(item.id,k->action("",()->startActivity(new Intent(DownloadPage.this,Torrents.class))));
                Transfer.Live live=Transfer.status(item.id);
                String note=live!=null?live.info:policy.waiting(item.id)?"В расписании · "+item.note:item.note;
                String label="BitTorrent · "+item.name+"\n"+(item.destination.isEmpty()?"Атлас / Torrents":item.destination)+"\n"+
                    (live==null?"0":Long.toString(live.rate/1024))+" КиБ/с · "+note+"\nОткрыть управление";
                if(!label.contentEquals(row.getText()))row.setText(label);
            }
            for(Object k:new ArrayList<>(rows.keySet()))if(!seen.contains(k))page.removeView(rows.remove(k));
            status.setText(seen.isEmpty()?"Очередь пуста. Начните загрузку в нужном разделе.":"Всего "+seen.size()+" · для сетевых файлов показан текущий запуск приложения");
            ui.postDelayed(this,1500);
        }
    };
    @Override public void onCreate(Bundle b){
        super.onCreate(b);showPage("Все загрузки","");torrents=new Jobs(this);policy=new Policy(this);
        action("HTTP(S) · Релизы",()->startActivity(new Intent(this,ru.reliz.Main.class)));
        action("FTP, SFTP и WebDAV · Атлас",()->startActivity(new Intent(this,ru.atlas.FilesActivity.class)));
        action("Торренты · пауза и продолжение",()->startActivity(new Intent(this,Torrents.class)));
    }
    @Override protected void onStart(){super.onStart();update.run();}
    @Override protected void onStop(){ui.removeCallbacks(update);super.onStop();}
}
