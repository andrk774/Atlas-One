package ru.sstv;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;

public class Sstv extends Activity {
    LinearLayout main;ImageView image;TextView status;Button save,mic,wav;
    Spinner picker,channel; Uri incoming;
    Bitmap bitmap;volatile Thread job;boolean listening;
    int dp(int n){return (int)(n*getResources().getDisplayMetrics().density);}
    TextView label(String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(0,dp(8),0,dp(8));main.addView(t);return t;
    }
    Button button(String s,Runnable action){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(0xff101620);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff72e9cf));
        b.setOnClickListener(v->action.run());main.addView(b,-1,dp(56));return b;
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xff101620);
        main=new LinearLayout(this);main.setOrientation(1);main.setPadding(dp(20),dp(24),dp(20),dp(24));
        scroll.addView(main);setContentView(scroll);
        label("SSTV    /    Приём",14,0xff72e9cf);
        label("Режим сигнала",24,Color.WHITE).setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout modes=ru.tools.Fields.section(this);main.addView(modes,-1,-2);
        picker=ru.tools.Fields.spinner(this);picker.setAdapter(new ArrayAdapter<>(picker.getContext(),ru.atlas.one.R.layout.field_choice,Robot36.Mode.values()));
        modes.addView(ru.tools.Fields.choice("Режим",picker),-1,-2);
        channel=ru.tools.Fields.spinner(this);
        channel.setContentDescription("Канал WAV");
        channel.setAdapter(new ArrayAdapter<>(channel.getContext(),ru.atlas.one.R.layout.field_choice,
                new String[]{"WAV • оба канала","WAV • левый канал","WAV • правый канал"}));
        modes.addView(ru.tools.Fields.choice("Канал",channel),-1,-2);
        incoming=getIntent().getData();
        if(incoming!=null){Uri initial=incoming;button("Принять выбранный WAV",()->start(initial));}
        image=new ImageView(this);image.setBackgroundColor(0xff192733);
        image.setContentDescription("Принимаемое изображение");
        main.addView(image,-1,Math.min(dp(350),(getResources().getDisplayMetrics().widthPixels-dp(40))*3/4));
        status=label("Включите приём до начала передачи",16,Color.WHITE);
        mic=button("Приём с микрофона",()->{
            if(job!=null){stop();return;}
            if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0)
                requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},4);
            else start(null);
        });
        wav=button("Открыть WAV",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE),1));
        save=button("Сохранить PNG",()->startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("image/png").putExtra(Intent.EXTRA_TITLE,"Robot36.png"),2));
        save.setEnabled(false);
        label("Выберите режим перед приёмом. Поддерживается WAV PCM 16 бит, моно или стерео. Обрабатываются первые 6 минут. Звук остаётся на устройстве.",14,0xffa5b5cb);
        button("Назад",this::finish);

    }
    public void onRequestPermissionsResult(int code,String[] names,int[] result){
        super.onRequestPermissionsResult(code,names,result);
        if(code!=4||isFinishing()||isDestroyed())return;
        if(result.length>0&&result[0]==0)start(null);else status.setText("Микрофон недоступен. Выберите WAV.");
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        if(code==1){start(data.getData());return;}
        if(code!=2||bitmap==null||job!=null)return;
        final Bitmap frame=bitmap;final Uri target=data.getData();
        if(target.equals(incoming)){status.setText("Выберите новый файл для PNG");return;}
        mic.setEnabled(false);wav.setEnabled(false);save.setEnabled(false);
        status.setText("Сохранение PNG…");
        job=new Thread(()->{
            Thread owner=Thread.currentThread();
            boolean ok=false;
            try(OutputStream out=getContentResolver().openOutputStream(target,"wt")){
                if(out==null||!frame.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();
                ok=true;
            }catch(Exception e){ok=false;}
            final boolean saved=ok;
            runOnUiThread(()->{if(job==owner){mic.setEnabled(true);idle(saved?"PNG сохранён":"Ошибка сохранения PNG");}});
        });
        job.start();
    }
    void idle(String msg){
        job=null;listening=false;channel.setEnabled(true);picker.setEnabled(true);status.setText(msg);mic.setText("Приём с микрофона");wav.setEnabled(true);save.setEnabled(bitmap!=null);
    }
    void stop(){if(job!=null){job.interrupt();idle("Остановлено");}}
    protected void onStop(){if(listening)stop();super.onStop();}
    protected void onDestroy(){stop();super.onDestroy();}
    void start(Uri uri){
        if(job!=null)return;
        final int audioChannel=channel.getSelectedItemPosition();channel.setEnabled(false);
        if(uri!=null)incoming=uri;
        final Robot36.Mode selected=(Robot36.Mode)picker.getSelectedItem();picker.setEnabled(false);listening=uri==null;bitmap=null;image.setImageDrawable(null);
        status.setText(listening?"Слушаю эфир…":"Декодирование WAV…");
        mic.setText("Остановить");wav.setEnabled(false);save.setEnabled(false);
        job=new Thread(()->{
            Thread owner=Thread.currentThread();
            final long[] last={0};
            Robot36.Listener listener=(pixels,rows)->{
                long now=SystemClock.uptimeMillis();
                if(rows<selected.h&&rows%8==0&&now-last[0]<120)return;
                last[0]=now;
                runOnUiThread(()->{
                if(job!=owner)return;
                bitmap=Bitmap.createBitmap(pixels,selected.w,selected.h,Bitmap.Config.ARGB_8888);image.setImageBitmap(bitmap);
                status.setText("Принято строк • "+rows+" / "+selected.h);
                });
            };
            try{
                Robot36 r;
                if(uri==null)r=listen(listener,selected);
                else try(InputStream in=getContentResolver().openInputStream(uri)){
                    if(in==null)throw new IOException();
                    r=Robot36.wav(in,listener,selected,audioChannel);
                    if(r.rows>0&&r.rows<selected.h){
                        int rows=r.rows;int[] finalPixels=r.pixels;
                        runOnUiThread(()->{if(job==owner){bitmap=Bitmap.createBitmap(finalPixels,selected.w,selected.h,Bitmap.Config.ARGB_8888);image.setImageBitmap(bitmap);}});
                    }
                }
                runOnUiThread(()->{if(job==owner){idle(r.rows==0?"Сигнал SSTV не обнаружен":r.rows==selected.h?"Кадр принят":"Неполный кадр • "+r.rows+" / "+selected.h);
                    if(r.losses>0)new ru.tools.FieldDialog(this).setTitle("Интервалы синхронизации").setMessage("Удлинённых интервалов · "+r.losses+" (первые 10)"+r.gaps).setPositiveButton("Закрыть",null).show();
                }});
            }catch(EOFException truncated){
                runOnUiThread(()->{if(job==owner)idle("Запись пуста или оборвана");});
            }catch(Exception ex){runOnUiThread(()->{if(job==owner)idle(uri==null?"Проверьте доступ к микрофону":"Не удалось прочитать WAV PCM 16 бит");});}
        });job.start();
    }
    Robot36 listen(Robot36.Listener listener,Robot36.Mode mode)throws IOException{
        int rate=16000,mono=AudioFormat.CHANNEL_IN_MONO,fmt=AudioFormat.ENCODING_PCM_16BIT;
        if(AudioRecord.getMinBufferSize(rate,mono,fmt)<1)rate=44100;
        AudioRecord rec=new AudioRecord(MediaRecorder.AudioSource.MIC,rate,mono,fmt,Math.max(16384,AudioRecord.getMinBufferSize(rate,mono,fmt)*2));
        try{
            Robot36 r=new Robot36(rate,listener,mode);short[] buf=new short[1024];
            rec.startRecording();
            while(r.rows<mode.h&&r.n<rate*360&&!Thread.currentThread().isInterrupted()){
                int n=rec.read(buf,0,buf.length);if(n<=0)throw new IOException();
                for(int i=0;i<n;i++)r.accept(buf[i]);
            }
            r.finish();return r;
        }finally{rec.release();}
    }
}
