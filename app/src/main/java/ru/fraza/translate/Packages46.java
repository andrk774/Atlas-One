package ru.fraza.translate;

import com.google.mlkit.nl.translate.TranslateRemoteModel;
import android.app.*;
import android.widget.*;
import android.os.*;
import com.google.mlkit.common.model.*;
import java.util.*;
import java.util.concurrent.*;
import ru.tools.FieldDialog;
import static ru.fraza.translate.Engine46.*;

/** The Google download task has no public cancellation token. If stopped, discard the new model on completion. */
final class Packages46 {
    private static final Map<String,Boolean> active=new ConcurrentHashMap<>();
    private final Activity host;
    private final Runnable refresh;
    private final ExecutorService io;
    Packages46(Activity host,ExecutorService io,Runnable refresh){this.host=host;this.io=io;this.refresh=refresh;}
    void list(String from,String to){
        io.execute(()->{
            try{
                Set<String> have=installed();
                Map<String,Long> bytes=sizes(host);
                ArrayList<String> ids=new ArrayList<>(local().keySet());ids.remove("en");
                ids.sort(Comparator.comparing((String s)->!(s.equals(from)||s.equals(to))).thenComparing(Engine46::name));
                String[] labels=new String[ids.size()];
                for(int i=0;i<ids.size();i++){
                    String id=ids.get(i);
                    Boolean cancel=active.get(id);
                    String size=String.format(RU,"%.1f МиБ",bytes.getOrDefault(id,31457280L)/1048576d);
                    labels[i]=name(id)+"  ·  "+id+"\n"+(cancel!=null?(cancel?"Отмена запрошена":"Загрузка…"):have.contains(id)?"Установлен":"Скачать")+"  ·  ≈ "+size;
                }
                host.runOnUiThread(()->{
                    if(host.isFinishing()||host.isDestroyed())return;
                    new FieldDialog(host).setTitle("Языки офлайн · "+ids.size()).setItems(labels,(d,i)->{
                        String id=ids.get(i);
                        if(active.containsKey(id)){
                            new FieldDialog(host).setTitle("Отменить загрузку?").setMessage("ML Kit может завершить передачу. После загрузки новый пакет будет удалён.")
                                .setPositiveButton("Отменить загрузку",(x,k)->{active.replace(id,true);toast("Отмена запрошена");})
                                .setNegativeButton("Продолжить",null).show();
                        }else if(have.contains(id))confirmDelete(id);
                        else new FieldDialog(host).setTitle(name(id)).setMessage(labels[i]+"\n\nЗагрузка с серверов Google. Английский — базовый язык. Для пары без английского нужны оба пакета.")
                                .setPositiveButton("По Wi-Fi",(x,k)->download(id,true))
                                .setNeutralButton("Любая сеть",(x,k)->download(id,false)).setNegativeButton("Назад",null).show();
                    }).setNegativeButton("Закрыть",null).show();
                });
            }catch(Exception|LinkageError bad){host.runOnUiThread(()->toast("Не удалось получить список пакетов ML Kit"));}
        });
    }
    private void toast(String message){
        if(host.isDestroyed())return;
        Toast.makeText(host,message,Toast.LENGTH_LONG).show();refresh.run();
    }
    private void confirmDelete(String id){
        new FieldDialog(host).setTitle("Удалить пакет?").setMessage(name(id)+" · без пакета перевод на устройстве для этого языка станет недоступен.")
            .setNegativeButton("Оставить",null).setPositiveButton("Удалить",(x,k)->{
                try{RemoteModelManager.getInstance().deleteDownloadedModel(model(id))
                    .addOnCompleteListener(task->toast(task.isSuccessful()?"Пакет удалён":"Не удалось удалить пакет"));}
                catch(RuntimeException e){toast("Не удалось удалить пакет");}
            }).show();
    }
    private void download(String id,boolean wifi){
        if(active.putIfAbsent(id,false)!=null)return;
        try{
            DownloadConditions.Builder b=new DownloadConditions.Builder();if(wifi)b.requireWifi();
            RemoteModelManager manager=RemoteModelManager.getInstance();
            TranslateRemoteModel m=model(id);
            toast(name(id)+" · загрузка запрошена. Для отмены выберите язык повторно.");
            manager.download(m,b.build()).addOnCompleteListener(task->{
                boolean cancelled=Boolean.TRUE.equals(active.remove(id));
                if(cancelled&&task.isSuccessful()){
                    manager.deleteDownloadedModel(m).addOnCompleteListener(del->toast(del.isSuccessful()?"Загрузка отменена, пакет удалён":"Проверьте удаление пакета"));
                }else toast(task.isSuccessful()?name(id)+" · пакет готов":"Не удалось скачать пакет. Проверьте сеть и место.");
            });
        }catch(RuntimeException bad){active.remove(id);toast("Загрузка недоступна");}
    }
}
