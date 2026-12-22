package ru.atlas.one;

import android.content.*;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import ru.tools.FieldDialog;

/** Process a single image at a time. The queue uses temporary system-granted URIs. */
public final class BatchVision extends SheetPage {
    final List<Uri> files=new ArrayList<>();
    final List<String> results=new ArrayList<>();
    volatile boolean paused;
    boolean running;
    TextView toggle;
    static List<Uri> selection(Intent data){
        LinkedHashSet<Uri> unique=new LinkedHashSet<>();
        if(data.getData()!=null)unique.add(data.getData());
        ClipData clip=data.getClipData();
        if(clip!=null)for(int i=0;i<clip.getItemCount();i++)unique.add(clip.getItemAt(i).getUri());
        unique.removeIf(x->x==null||!"content".equals(x.getScheme()));
        return new ArrayList<>(unique);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        showPage("Фотографии • офлайн","Выберите до 50 снимков. Модель COCO показывает объекты с оценкой от 50 %. Закрытие экрана очищает очередь.");
        action("Выбрать фотографии",()->{
            if(running){status.setText("Сначала поставьте обработку на паузу");return;}
            Runnable pick=()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),1);
            if(files.isEmpty())pick.run();else confirm("Заменить очередь?","Текущие результаты будут очищены.",pick);
        });
        toggle=action("Начать",this::process);
        toggle.setOnClickListener(v->{if(running){paused=true;toggle.setText("Пауза после текущего фото…");}else if(toggle.isEnabled())process();});
        action("Показать результаты",()->new FieldDialog(this).setTitle("Распознано на телефоне")
                .setMessage(results.isEmpty()?"Выберите фотографии":String.join("\n",results)).setPositiveButton("Готово",null).show());
        action("Сохранить отчёт",()->{
            if(running){status.setText("Сначала поставьте обработку на паузу");return;}
            if(results.isEmpty()){status.setText("Нет результатов");return;}
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/plain").putExtra(Intent.EXTRA_TITLE,"Atlas-Objects.txt"),2);
        });
        if(state!=null){
            ArrayList<String> saved=state.getStringArrayList("queue");
            ArrayList<String> ready=state.getStringArrayList("results");
            if(saved!=null&&ready!=null&&saved.size()<=50&&saved.size()>=ready.size()&&!saved.isEmpty()){
                for(String path:saved)files.add(Uri.parse(path));
                results.addAll(ready);
                toggle.setText(files.size()==results.size()?"Обработка завершена":"Продолжить");
                status.setText("Обработано • "+results.size()+" из "+files.size());
            }
        }
    }
    @Override protected void onSaveInstanceState(Bundle state){
        paused=true;
        ArrayList<String> saved=new ArrayList<>();
        for(Uri uri:files)saved.add(uri.toString());
        state.putStringArrayList("queue",saved);
        state.putStringArrayList("results",new ArrayList<>(results));
        super.onSaveInstanceState(state);
    }
    void process(){
        if(!toggle.isEnabled())return;
        if(running||files.size()<=results.size()){status.setText(files.isEmpty()?"Сначала выберите фотографии":"Очередь обработана");return;}
        running=true;paused=false;toggle.setText("Пауза");
        int start=results.size();List<Uri> batch=new ArrayList<>(files);
        work(()->{

            for(int n=start;n<batch.size()&&!paused&&!Thread.currentThread().isInterrupted();n++){
                Bitmap image=null;String result;
                try{
                    image=Vision.photo(this,batch.get(n));
                    Vision v=Vision.analyze(this,image,null);
                    result=v.description;v.result.recycle();
                }catch(Exception|LinkageError e){result="Не удалось распознать • "+e.getClass().getSimpleName();}
                finally{if(image!=null)image.recycle();}
                String entry="Фото "+(n+1)+"\n"+result+"\n";
                int done=n+1;runOnUiThread(()->{if(running&&!isDestroyed()){results.add(entry);status.setText("Обработано • "+done+" из "+batch.size());}});
            }
            return true;
        },ok->{
            running=false;
            boolean end=results.size()==files.size();
            status.setText((end?"Завершено":"Пауза")+" • "+results.size()+" из "+files.size());
            toggle.setText(end?"Обработка завершена":"Продолжить");
        });
    }
    @Override protected void onStop(){paused=true;super.onStop();}
    @Override protected void onActivityResult(int c,int r,Intent i){
        super.onActivityResult(c,r,i);
        if(r!=RESULT_OK||i==null)return;
        if(c==1){
            List<Uri> next=selection(i);
            if(next.isEmpty()||next.size()>50){status.setText("Выберите от 1 до 50 фотографий");return;}
            files.clear();files.addAll(next);results.clear();process();
        }else if(c==2&&i.getData()!=null&&"content".equals(i.getData().getScheme())){
            byte[] data=String.join("\n",results).getBytes(StandardCharsets.UTF_8);
            toggle.setEnabled(false);
            work(()->{
                try(OutputStream out=getContentResolver().openOutputStream(i.getData(),"wt")){
                    if(out==null)throw new IOException();out.write(data);return "Отчёт сохранён";
                }catch(Exception bad){return "Не удалось сохранить отчёт";}
            },s->{toggle.setEnabled(true);status.setText(s);});
        }
    }
}
