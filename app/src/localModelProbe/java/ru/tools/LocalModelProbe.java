package ru.tools;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.widget.*;
import com.google.ai.edge.litertlm.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Opt-in, foreground-only experiment using the official LiteRT-LM API, no model bundled. */
public final class LocalModelProbe extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final LocalModelSession http=new LocalModelSession();
    private final AtomicBoolean cancelled=new AtomicBoolean();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private volatile InputStream input;
    private volatile Conversation conversation;
    private Engine engine;
    private boolean busy,visible;
    private long initMs;
    private TextView report;
    private EditText prompt,port;
    private File model;
    private String llamaResult="Пока нет результата",liteResult="Пока нет результата";
    private interface Job {String run()throws Exception;}

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);model=new File(getFilesDir(),"probe-model.litertlm");
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(24,24,24,24);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);setContentView(scroll);
        TextView title=new TextView(this);title.setText("Сравнение: llama-server / LiteRT-LM CPU");title.setTextSize(23);panel.addView(title);
        TextView note=new TextView(this);note.setText("Эксперимент. Выберите собственную совместимую .litertlm модель. GGUF остаётся у внешнего llama-server. Запрос выполняется только по кнопке. Результаты скорости не оценивают качество.");panel.addView(note);
        prompt=new EditText(this);prompt.setHint("Один запрос для обоих runtime");prompt.setText("Объясни назначение кэша в двух предложениях.");panel.addView(prompt);
        port=new EditText(this);port.setHint("Порт llama-server");port.setText("8080");panel.addView(port);
        button(panel,"Установить локальный файл .litertlm",()->{if(!busy)startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),10);});
        button(panel,"Удалить незавершённую копию",()->{if(!busy)new AlertDialog.Builder(this).setMessage("Удалить только временную копию от прерванной установки? Готовая модель сохранится.").setNegativeButton("Нет",null).setPositiveButton("Удалить",(d,w)->run(()->{java.nio.file.Files.deleteIfExists(new File(getFilesDir(),"probe-model.litertlm.part").toPath());return "Временная копия удалена";})).show();});
        button(panel,"Память и установленная модель",()->show(memory()+"\nФайл: "+(model.isFile()?model.length()+" байт":"не установлен")+"\nLiteRT-LM: "+(engine==null?"выгружена":"готова")));
        button(panel,"Проверить llama-server",()->{String p=port.getText().toString();run(()->http.health(p));});
        button(panel,"Ответ llama-server",()->{String p=port.getText().toString(),q=prompt.getText().toString();run(()->llamaResult="Запрос: "+q+"\n"+http.streamedAnswer(p,q));});
        button(panel,"Ответ LiteRT-LM CPU",()->{String q=prompt.getText().toString();run(()->liteResult="Запрос: "+q+"\n"+local(q));});
        button(panel,"Сравнить последние результаты",()->show("LLAMA-SERVER\n"+llamaResult+"\n\nLITERT-LM\n"+liteResult+"\n\nСравнивайте одинаковые запросы и явно выбранные модели; результаты хранятся только в памяти этого экрана."));
        button(panel,"Отмена / выгрузка",()->{cancel();if(!busy)run(()->{unload();return "Модель выгружена. Файл сохранён.";});});
        report=new TextView(this);report.setTextIsSelectable(true);report.setText("Готово к проверке. Модели не скачиваются автоматически.");panel.addView(report);
    }
    private void button(LinearLayout panel,String title,Runnable action){Button b=new Button(this);b.setText(title);b.setOnClickListener(v->action.run());panel.addView(b);}
    private void show(String text){if(visible&&!isDestroyed())report.setText(text);}
    private void post(String text){handler.post(()->show(text));}
    private ActivityManager.MemoryInfo ram(){ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(info);return info;}
    private String memory(){ActivityManager.MemoryInfo info=ram();return "Свободно RAM: "+info.availMem/1048576+" МиБ · lowMemory="+info.lowMemory+"\nДиск: "+getFilesDir().getUsableSpace()/1048576+" МиБ. Память конкретной модели заранее не гарантируется.";}
    private void run(Job job){
        if(busy){show("Предыдущая операция ещё завершается");return;}
        busy=true;cancelled.set(false);show("Выполняется…");
        worker.execute(()->{String text;try{text=job.run();}catch(Exception|LinkageError e){text="Не выполнено: "+e.getClass().getSimpleName()+" · "+e.getMessage();}
            if(cancelled.get())unload();String result=text;handler.post(()->{busy=false;show(result);});});
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(request!=10||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();run(()->{
            String name="";long size=-1;
            try(Cursor cursor=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
                if(cursor!=null&&cursor.moveToFirst()){name=cursor.getString(0);if(!cursor.isNull(1))size=cursor.getLong(1);}
            }
            if(name==null||!name.toLowerCase(java.util.Locale.ROOT).endsWith(".litertlm"))throw new IOException("Выберите .litertlm, не GGUF");
            ActivityManager.MemoryInfo ram=ram();ModelInstall.preflight(size,getFilesDir().getUsableSpace(),ram.availMem,ram.lowMemory);
            unload();long total=size;AtomicLong last=new AtomicLong();
            try(InputStream source=getContentResolver().openInputStream(uri)){
                if(source==null)throw new IOException("Файл недоступен");input=source;
                ModelInstall.copy(source,model,size,cancelled::get,n->{long now=SystemClock.elapsedRealtime();if(now-last.get()>250){last.set(now);post("Установка: "+(n*100/total)+"% · "+n+" / "+total+" байт");}});
            }finally{input=null;}
            return "Файл установлен атомарно. Совместимость подтвердится только после загрузки LiteRT-LM.\n"+memory();
        });
    }
    private String local(String text)throws Exception {
        if(!model.isFile())throw new IOException("Сначала установите модель");
        ActivityManager.MemoryInfo info=ram();if(info.lowMemory||info.availMem<ModelInstall.RESERVE)throw new IOException("Мало RAM");
        AtomicLong sampledPeak=new AtomicLong();ScheduledExecutorService sampler=Executors.newSingleThreadScheduledExecutor();
        sampler.scheduleAtFixedRate(()->{Debug.MemoryInfo m=new Debug.MemoryInfo();Debug.getMemoryInfo(m);sampledPeak.accumulateAndGet(m.getTotalPss(),Math::max);},0,200,TimeUnit.MILLISECONDS);
        boolean cold=engine==null;
        try {
            if(cold){post("Инициализация LiteRT-LM CPU… Отмена выполнится после возврата native-вызова.");
                ExperimentalFlags.INSTANCE.setEnableBenchmark(true);
                Engine created=new Engine(new EngineConfig(model.getAbsolutePath(),new Backend.CPU(),null,null,1024,null,getCacheDir().getAbsolutePath()));
                long start=System.nanoTime();try{created.initialize();engine=created;}catch(Exception|LinkageError e){if(created.isInitialized())created.close();throw e;}
                initMs=(System.nanoTime()-start)/1000000L;
            }
            if(cancelled.get())throw new CancellationException("Отменено после инициализации");
            CountDownLatch done=new CountDownLatch(1);AtomicReference<Throwable> failure=new AtomicReference<>();
            StringBuffer answer=new StringBuffer();AtomicLong first=new AtomicLong(-1);long start=System.nanoTime();
            try(Conversation chat=engine.createConversation(new ConversationConfig())) {
                conversation=chat;
                chat.sendMessageAsync(text,new MessageCallback(){
                    public void onMessage(com.google.ai.edge.litertlm.Message message){String value=message.toString();if(!value.isEmpty()){first.compareAndSet(-1,(System.nanoTime()-start)/1000000L);if(answer.length()<10000)answer.append(value);}}
                    public void onDone(){done.countDown();}
                    public void onError(Throwable error){failure.set(error);done.countDown();}
                },java.util.Collections.emptyMap(),null,null,null,256);
                long deadline=SystemClock.elapsedRealtime()+120000;
                while(!done.await(100,TimeUnit.MILLISECONDS))if(cancelled.get()||SystemClock.elapsedRealtime()>deadline){chat.cancelProcess();throw new CancellationException("Генерация остановлена");}
                if(failure.get()!=null)throw new IOException("Ошибка runtime",failure.get());
                String benchmark="Метрики native runtime не получены";
                try{BenchmarkInfo b=chat.getBenchmarkInfo();benchmark="Native TTFT: "+measure(b.getTimeToFirstTokenInSecond(),"с")+" · decode: "+measure(b.getLastDecodeTokensPerSecond(),"ток/с")+" · prefill: "+measure(b.getLastPrefillTokensPerSecond(),"ток/с")+" · выходных токенов: "+b.getLastDecodeTokenCount();}catch(RuntimeException ignored){}
                return answer+"\n\nRuntime LiteRT-LM 0.18.1 · CPU · контекст 1024, максимум ответа 256\n"
                    +(cold?"Новый engine: "+initMs+" мс (состояние файлового кэша неизвестно)":"Повторный запрос к готовому engine")
                    +"\nПервый фрагмент: "+(first.get()<0?"не получен":first.get()+" мс")+" · запрос: "+((System.nanoTime()-start)/1000000L)+" мс"
                    +"\nМаксимум выборок PSS приложения каждые 200 мс: "+sampledPeak.get()/1024+" МиБ (не точный пик модели)"
                    +"\n"+benchmark+"\nКачество ответа оценивайте отдельно.";
            }finally{conversation=null;}
        }finally{sampler.shutdownNow();}
    }
    private static String measure(double value,String unit){return Double.isFinite(value)&&value>0?String.format(java.util.Locale.ROOT,"%.3f %s",value,unit):"не сообщено";}
    private void cancel(){cancelled.set(true);http.cancel();InputStream stream=input;if(stream!=null)try{stream.close();}catch(IOException ignored){}show("Остановка запрошена. Native-инициализация может завершиться позже; модель будет выгружена.");}
    private void unload(){if(engine!=null){try{engine.close();}finally{engine=null;}}}
    @Override protected void onStart(){super.onStart();visible=true;}
    @Override protected void onStop(){visible=false;cancel();worker.execute(this::unload);super.onStop();}
    @Override protected void onDestroy(){worker.shutdown();handler.removeCallbacksAndMessages(null);super.onDestroy();}
}
