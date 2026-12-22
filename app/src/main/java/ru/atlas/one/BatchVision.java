package ru.atlas.one;

import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import ru.tools.FieldDialog;
import ru.tools.Fields;

/** Sequential queue. Keep only measurements and annotations, never a bitmap per item. */
public final class BatchVision extends SheetPage {
    final List<Uri> files=new ArrayList<>();
    final List<VisionData> results=new ArrayList<>();
    final int[] duplicates=new int[50];
    volatile boolean paused;
    boolean running,reuse;
    long elapsed,waited,pauseStart;
    int attempts;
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
        showPage("Фотографии • офлайн","Выберите до 50 снимков. Перед распознаванием проверим одинаковые файлы. Порог COCO • 50 %. Закрытие экрана очищает очередь.");
        action("Выбрать фотографии",()->{
            Runnable pick=()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),1);
            if(files.isEmpty())pick.run();else confirm("Заменить очередь?","Текущие результаты будут очищены.",pick);
        });
        toggle=action("Начать",this::process);
        toggle.setOnClickListener(v->{if(running){paused=true;toggle.setText("Пауза после текущего фото…");}else if(toggle.isEnabled())process();});
        action("Результаты и проверка рамок",()->photos(null));
        action("По классам объектов",this::groups);
        action("Ошибки и повторная обработка",this::errors);
        action("Сохранить текстовый отчёт",()->export(2));
        action("Экспорт COCO JSON",()->export(3));
        if(state!=null){
            ArrayList<String> saved=state.getStringArrayList("queue"),ready=state.getStringArrayList("records");
            int[] copies=state.getIntArray("duplicates");
            if(saved!=null&&ready!=null&&saved.size()<=50&&saved.size()>=ready.size()&&!saved.isEmpty()){
                try{
                    for(String row:ready)results.add(VisionData.read(row));
                    for(String path:saved)files.add(Uri.parse(path));
                    if(copies!=null&&copies.length==50)System.arraycopy(copies,0,duplicates,0,50);
                    reuse=state.getBoolean("reuse");elapsed=state.getLong("elapsed");waited=state.getLong("waited");
                    attempts=state.getInt("attempts");pauseStart=state.getLong("pauseStart");
                    summary();
                }catch(Exception bad){files.clear();results.clear();status.setText("Выберите фотографии повторно");}
            }
        }
    }
    @Override protected void onSaveInstanceState(Bundle state){
        paused=true;
        ArrayList<String> saved=new ArrayList<>(),ready=new ArrayList<>();
        for(Uri uri:files)saved.add(uri.toString());
        try{
            for(VisionData data:results)ready.add(data.save());
            state.putStringArrayList("queue",saved);state.putStringArrayList("records",ready);
            state.putIntArray("duplicates",duplicates);state.putBoolean("reuse",reuse);
            state.putLong("elapsed",elapsed);state.putLong("waited",waited);state.putInt("attempts",attempts);state.putLong("pauseStart",pauseStart);
        }catch(Exception ignored){}
        super.onSaveInstanceState(state);
    }
    private long now(){return SystemClock.elapsedRealtime();}
    private String progress(){
        int errors=0;
        for(VisionData data:results)if(!data.error.isEmpty())errors++;
        long average=attempts==0?0:elapsed/attempts,remaining=(files.size()-results.size())*average;
        return "Обработано "+results.size()+" из "+files.size()+" • ошибок "+errors+
            "\nВ среднем "+average+" мс • осталось ≈ "+((remaining+999)/1000)+" с"+
            "\nОжидание и паузы • "+((waited+(pauseStart>0?now()-pauseStart:0))/1000)+" с";
    }
    private void summary(){
        running=false;toggle.setEnabled(true);
        boolean end=files.size()==results.size();
        if(!end&&pauseStart==0)pauseStart=now();
        toggle.setText(end?"Обработка завершена":"Продолжить");
        status.setText((end?"Завершено":"Пауза")+" • "+progress());
    }
    private String fileName(int pos){
        try(android.database.Cursor cursor=getContentResolver().query(files.get(pos),new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(cursor!=null&&cursor.moveToFirst())return VisionData.filename(cursor.getString(0),pos+1);
        }catch(RuntimeException ignored){}
        return VisionData.filename(null,pos+1);
    }
    private String digest(Uri uri)throws Exception{
        MessageDigest hash=MessageDigest.getInstance("SHA-256");byte[] buffer=new byte[65536];
        try(InputStream in=getContentResolver().openInputStream(uri)){
            if(in==null)throw new IOException();
            for(int n;(n=in.read(buffer))!=-1;){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                hash.update(buffer,0,n);
            }
        }
        return Base64.getEncoder().encodeToString(hash.digest());
    }
    private void checkCopies(){
        toggle.setEnabled(false);Arrays.fill(duplicates,-1);
        long start=now();
        work(()->{
            Map<String,Integer> known=new HashMap<>();int copies=0;
            for(int i=0;i<files.size()&&!Thread.currentThread().isInterrupted();i++){
                try{
                    String key=digest(files.get(i));
                    Integer previous=known.putIfAbsent(key,i);
                    if(previous!=null){duplicates[i]=previous;copies++;}
                }catch(Exception ignored){/* Report this file's read error separately during inference. */}
            }
            return copies;
        },copies->{
            waited=now()-start;pauseStart=now();toggle.setEnabled(true);
            if(copies==0){process();return;}
            status.setText("Найдено совпадений по SHA-256 • "+copies);
            new FieldDialog(this).setTitle("Одинаковые снимки • "+copies)
                .setMessage("Сохранить для каждой копии отдельный результат одного распознавания?")
                .setPositiveButton("Один анализ",(d,n)->{reuse=true;process();})
                .setNegativeButton("По отдельности",(d,n)->process()).show();
        });
    }
    VisionData recognize(int pos,VisionData duplicate){
        Vision vision=null;VisionData data;
        try{
            String current=reuse?digest(files.get(pos)):"";
            if(duplicate!=null&&duplicate.error.isEmpty()&&duplicate.digest.equals(current)){
                data=VisionData.read(duplicate.save());
                // Manual edits belong to the reviewed photo, never to an unreviewed copy.
                for(VisionData.Hit hit:data.hits){hit.edit="";hit.rejected=false;}
            }
            else{
                vision=Vision.photo(this,files.get(pos));
                data=vision.infer(this,vision.full());data.digest=current;
            }
        }catch(Exception|LinkageError|OutOfMemoryError e){
            data=new VisionData();
            data.error=e instanceof SecurityException?"Нет доступа. Откройте снимок повторно.":
                e instanceof OutOfMemoryError?"Недостаточно памяти":e instanceof IOException&&e.getMessage()!=null?
                e.getMessage():"Не удалось распознать • "+e.getClass().getSimpleName();
        }finally{if(vision!=null)vision.source.recycle();}
        data.name=fileName(pos);return data;
    }
    void process(){
        if(!toggle.isEnabled()||running)return;
        if(files.size()<=results.size()){status.setText(files.isEmpty()?"Сначала выберите фотографии":"Очередь обработана • "+progress());return;}
        if(pauseStart>0){waited+=now()-pauseStart;pauseStart=0;}
        running=true;paused=false;toggle.setText("Пауза");
        List<VisionData> batch=new ArrayList<>(results);
        work(()->{
            for(int n=batch.size();n<files.size()&&!paused&&!Thread.currentThread().isInterrupted();n++){
                long start=now();
                VisionData previous=reuse&&duplicates[n]>=0&&duplicates[n]<batch.size()?batch.get(duplicates[n]):null;
                VisionData data=recognize(n,previous);batch.add(data);
                long time=now()-start;
                runOnUiThread(()->{
                    if(!running||isDestroyed())return;
                    elapsed+=time;attempts++;results.add(data);status.setText(progress());
                });
            }
            return true;
        },ok->summary());
    }
    private void errors(){
        List<String> labels=new ArrayList<>();List<Integer> broken=new ArrayList<>();
        for(int i=0;i<results.size();i++)if(!results.get(i).error.isEmpty()){
            broken.add(i);labels.add("Фото "+(i+1)+" • "+results.get(i).error);
        }
        if(broken.isEmpty()){status.setText("Нет ошибок обработки");return;}
        new FieldDialog(this).setTitle("Ошибки • выберите для повтора").setItems(labels.toArray(new String[0]),(d,index)->{
            int pos=broken.get(index);
            new FieldDialog(this).setTitle(results.get(pos).name).setMessage(results.get(pos).error).setNegativeButton("Закрыть",null)
                .setPositiveButton("Повторить",(dialog,n)->{
                    long start=now();toggle.setEnabled(false);
                    if(pauseStart>0){waited+=start-pauseStart;pauseStart=0;}
                    work(()->recognize(pos,null),data->{
                        elapsed+=now()-start;attempts++;results.set(pos,data);
                        summary();if(!data.error.isEmpty())errors();
                    });
                }).show();
        }).show();
    }
    private void groups(){
        Map<String,VisionData.Group> grouped=VisionData.groups(results,50);
        if(grouped.isEmpty()){status.setText("Нет подтверждённых объектов");return;}
        List<String> labels=new ArrayList<>();List<VisionData.Group> groups=new ArrayList<>(grouped.values());
        grouped.forEach((name,group)->labels.add(name+" • фото "+group.photos.size()+" • объектов "+group.count));
        new FieldDialog(this).setTitle("Классы").setItems(labels.toArray(new String[0]),(d,pos)->photos(groups.get(pos).photos)).show();
    }
    private void photos(Set<Integer> filter){
        List<Integer> positions=new ArrayList<>();List<String> lines=new ArrayList<>();
        for(int i=0;i<results.size();i++){
            if(filter!=null&&!filter.contains(i))continue;
            VisionData data=results.get(i);positions.add(i);
            lines.add("Фото "+(i+1)+" • "+data.name+"\n"+data.description(50,true));
        }
        if(lines.isEmpty()){status.setText("Сначала обработайте фотографии");return;}
        new FieldDialog(this).setTitle("Фотографии • "+positions.size()).setItems(lines.toArray(new String[0]),(d,i)->review(positions.get(i))).show();
    }
    private void review(int pos){
        VisionData data=results.get(pos);
        if(!data.error.isEmpty()){errors();return;}
        toggle.setEnabled(false);
        work(()->{
            try{
                if(!data.digest.isEmpty()&&!data.digest.equals(digest(files.get(pos))))return null;
                return Vision.photo(this,files.get(pos));
            }
            catch(Exception|OutOfMemoryError bad){return null;}
        },vision->{
            toggle.setEnabled(true);
            LinearLayout panel=Fields.body(this);
            Vision.Frame frame=vision==null?null:new Vision.Frame(this,vision.source,false);
            if(frame!=null){frame.data=data;panel.addView(frame,-1,dp(220));}
            else panel.addView(Fields.note(this,"Снимок недоступен, показаны сохранённые результаты"));
            if(!data.warning.isEmpty())panel.addView(Fields.note(this,data.warning));
            int index=0;
            for(VisionData.Hit hit:data.hits)if(hit.score>=.5f){
                String number=(++index)+". ";
                TextView row=Fields.heading(this,number+hit.description());row.setMinHeight(dp(48));row.setFocusable(true);
                row.setOnClickListener(v->{
                    EditText field=new EditText(this);field.setText(hit.title());field.setSingleLine();
                    field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(60)});
                    new FieldDialog(this).setTitle("Модель • "+hit.label+" • "+Math.round(100*hit.score)+" %")
                        .setView(field).setNegativeButton("Отмена",null)
                        .setNeutralButton(hit.rejected?"Вернуть":"Отклонить",(d,n)->{
                            hit.rejected=!hit.rejected;row.setText(number+hit.description());if(frame!=null)frame.invalidate();
                        }).setPositiveButton("Исправить",(d,n)->{
                            String label=field.getText().toString().trim();
                            hit.edit=hit.label.equals(label)?"":label;hit.rejected=false;row.setText(number+hit.description());
                            if(frame!=null)frame.invalidate();
                        }).show();
                });
                panel.addView(row);
            }
            if(data.hits.stream().noneMatch(hit->hit.score>=.5f))panel.addView(Fields.note(this,data.description(50,true)));
            new FieldDialog(this).setTitle("Фото "+(pos+1)+" • нажмите подпись для правки").setView(panel).setPositiveButton("Готово",null).show();
            status.setText(progress());
        });
    }
    private void export(int code){
        if(results.isEmpty()){status.setText("Нет результатов");return;}
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(code==2?"text/plain":"application/json").putExtra(Intent.EXTRA_TITLE,code==2?"Atlas-Objects.txt":"annotations.json"),code);
    }
    private String text(){
        StringBuilder report=new StringBuilder();
        for(int i=0;i<results.size();i++)report.append("Фото ").append(i+1).append(" • ").append(results.get(i).name).append('\n')
            .append(results.get(i).description(50,true)).append("\n\n");
        return report.toString();
    }
    @Override protected void onStop(){paused=true;super.onStop();}
    @Override protected void onActivityResult(int c,int r,Intent i){
        super.onActivityResult(c,r,i);
        if(r!=RESULT_OK||i==null)return;
        if(c==1){
            List<Uri> next=selection(i);
            if(next.isEmpty()||next.size()>50){status.setText("Выберите от 1 до 50 фотографий");return;}
            files.clear();files.addAll(next);results.clear();elapsed=waited=pauseStart=0;attempts=0;reuse=false;
            toggle.setText("Начать");checkCopies();
        }else if((c==2||c==3)&&i.getData()!=null&&"content".equals(i.getData().getScheme())){
            toggle.setEnabled(false);
            work(()->{
                try{
                    String payload=c==2?text():VisionData.coco(results,50);
                    RestoreTrial.requireEmpty(getContentResolver(),i.getData());
                    try(OutputStream out=getContentResolver().openOutputStream(i.getData())){
                        if(out==null)throw new IOException();
                        out.write(payload.getBytes(StandardCharsets.UTF_8));return "Отчёт сохранён";
                    }
                }catch(Exception bad){return "Не удалось сохранить отчёт. Выберите новый документ.";}
            },s->{toggle.setEnabled(true);status.setText(s);});
        }
    }
}
