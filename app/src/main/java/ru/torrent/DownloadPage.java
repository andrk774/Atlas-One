package ru.torrent;

import android.content.Intent;
import android.os.*;
import android.widget.*;
import ru.tools.Downloads;
import ru.tools.FieldDialog;
import java.util.*;

public final class DownloadPage extends ru.atlas.one.SheetPage {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final LinkedHashMap<Object,TextView> rows=new LinkedHashMap<>();
    private Jobs torrents;
    private Policy policy;
    private static final String[] FILTERS={"Все источники","Сетевые файлы","Торренты"};
    private int filter;
    private TextView selected;
    private void refresh(){
        selected.setText(FILTERS[filter]);
        ui.removeCallbacks(update);update.run();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        state.putInt("source.filter",filter);super.onSaveInstanceState(state);
    }
    private final Runnable update=new Runnable(){
        public void run(){
            Set<Object> seen=new HashSet<>();
            DownloadProgress totalProgress=new DownloadProgress();
            if(filter!=2)for(Downloads.Item item:Downloads.list()){
                totalProgress.add(item.progressKey(),item.received(),item.expected());
                seen.add(item);
                TextView row=rows.computeIfAbsent(item,k->action("",()->network(item)));
                String controls=item.controllable()?(item.paused()?"Продолжить":"Пауза")+" · Отменить":
                    item.active()?"":item.canRetry()?"Повторить…":"Открыть раздел";
                String label=item.label()+"\n"+controls;
                if(!label.contentEquals(row.getText()))row.setText(label);
            }
            if(filter!=1)for(Jobs.Item item:torrents.list()){
                seen.add(item.id);
                TextView row=rows.computeIfAbsent(item.id,k->action("",()->torrent(item.id)));
                Transfer.Live live=Transfer.status(item.id);
                long have=live==null?item.have:live.have,total=live==null?item.total:live.total;
                totalProgress.add("torrent."+item.id,have,total);
                String note=live!=null?live.info:policy.waiting(item.id)?"В расписании · "+item.note:item.note;
                String progress=total<=0?"Размер уточняется":Math.min(100,(int)(100.0*have/total))+"% · "+Torrents.size(have)+" из "+Torrents.size(total);
                String source=item.fromFeed?"RSS":item.magnet?"magnet":".torrent";
                String name=item.name.contains("://")||item.name.contains("?")||item.name.contains("@")?item.id.substring(0,12):item.name;
                String label="BitTorrent · "+source+" · "+name+"\n"+progress+" · "+
                    (live==null?"0":Long.toString(live.rate/1024))+" КиБ/с\n"+note+"\nУправление…";
                if(!label.contentEquals(row.getText()))row.setText(label);
            }
            for(Object k:new ArrayList<>(rows.keySet()))if(!seen.contains(k))page.removeView(rows.remove(k));
            String summary=seen.isEmpty()?"Нет загрузок по выбранному фильтру":totalProgress.summary()+
                (filter==2?"":"\nСетевые файлы за текущий запуск. Повторы HTTPS одного и того же файла учтены по последней попытке.");
            if(!summary.contentEquals(status.getText()))status.setText(summary);
            ui.postDelayed(this,1000);
        }
    };
    private void network(Downloads.Item item){
        if(item.controllable()){
            boolean pause=!item.paused();
            new FieldDialog(this).setTitle(item.destination)
                .setMessage("Пауза приостанавливает чтение. При долгом ожидании сервер может закрыть соединение.")
                .setPositiveButton(pause?"Пауза":"Продолжить",(d,i)->item.pause(pause))
                .setNegativeButton("Закрыть",null)
                .setNeutralButton("Отменить загрузку",(d,i)->confirm("Отменить загрузку?",item.destination,item::cancel)).show();
        }else if(item.canRetry()){
            confirm("Повторить загрузку?",item.label(),()->item.retry(this));
        }else if(!item.active()){
            startActivity(new Intent(this,item.protocol.equals("HTTPS")?ru.reliz.Main.class:ru.atlas.FilesActivity.class));
        }
    }
    private void torrent(String id){
        Jobs.Item item=torrents.get(id);
        if(item==null)return;
        boolean running=Transfer.owns(id)||policy.waiting(id);
        android.app.AlertDialog.Builder menu=new FieldDialog(this).setTitle("BitTorrent")
            .setMessage("При загрузке полученные части передаются другим участникам. Им виден IP-адрес.")
            .setNegativeButton("К торрентам",(d,i)->startActivity(new Intent(this,Torrents.class)));
        if(running)menu.setPositiveButton("Пауза",(d,i)->pause(id));
        else if(item.eligible())menu.setPositiveButton(item.have>0?"Продолжить":"Повторить",(d,i)->{
            try{
                if(Transfer.owns(id))return;
                startForegroundService(new Intent(this,Transfer.class).setAction(Transfer.START).putExtra("id",id));
                policy.enqueue(id,true);
            }catch(RuntimeException failure){Toast.makeText(this,"Android не разрешил запуск",Toast.LENGTH_LONG).show();}
        });
        if(!item.done)menu.setNeutralButton("Отменить",(d,i)->confirm("Отменить загрузку?",
            "Удалим задание и незавершённые части. Готовые файлы останутся на месте.",()->{
                pause(id);
                work(()->{
                    for(int n=0;n<100&&Transfer.owns(id);n++)Thread.sleep(100);
                    torrents.forget(id);return true;
                },ok->Toast.makeText(this,"Загрузка отменена",Toast.LENGTH_SHORT).show());
            }));
        menu.show();
    }
    private void pause(String id){
        policy.enqueue(id,false);Transfer.pause(id);
        if(!Transfer.owns(id)){
            Jobs.Item item=torrents.get(id);
            if(item!=null&&!item.done){item.note="Пауза";torrents.save(item);}
        }
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);showPage("Все загрузки","");torrents=new Jobs(this);policy=new Policy(this);
        filter=b==null?0:b.getInt("source.filter",0);
        if(filter<0||filter>=FILTERS.length)filter=0;
        selected=choiceRow("Показывать",()->new FieldDialog(this).setTitle("Источники")
            .setItems(FILTERS,(d,i)->{filter=i;refresh();}).setNegativeButton("Отмена",null).show());
        action("HTTP(S) · Релизы",()->startActivity(new Intent(this,ru.reliz.Main.class)));
        action("FTP, SFTP и WebDAV · Атлас",()->startActivity(new Intent(this,ru.atlas.FilesActivity.class)));
        action("Торренты · пауза и продолжение",()->startActivity(new Intent(this,Torrents.class)));
    }
    @Override protected void onStart(){super.onStart();refresh();}
    @Override protected void onStop(){ui.removeCallbacks(update);super.onStop();}
}
