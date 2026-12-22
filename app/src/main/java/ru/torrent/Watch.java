package ru.torrent;
import android.app.*;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;

public final class Watch extends Activity implements SurfaceHolder.Callback {
    private MediaPlayer player;
    private VerifiedStream source;
    private TextView info;
    private SurfaceView screen;
    private Button play;
    private SeekBar seek;
    private boolean prepared;
    private int position;
    private final java.util.concurrent.ExecutorService probe=java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile boolean probing;
    @Override protected void onDestroy(){probe.shutdownNow();super.onDestroy();}
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable ticks=new Runnable(){
        public void run(){
            if(!prepared||player==null)return;
            if(!seek.isPressed())seek.setProgress(player.getCurrentPosition());
            VerifiedStream stream=source;
            int duration=player.getDuration(),elapsed=player.getCurrentPosition();
            if(!probing&&stream!=null){
                probing=true;
                probe.execute(()->{
                    try{
                        long position=duration>0?(long)(stream.part.size*(double)elapsed/duration):0;
                        long bytes=stream.contiguous(position);
                        String stock=duration>0?"≈ "+(long)(bytes*(double)duration/stream.part.size/1000)+" с по среднему битрейту":Torrents.size(bytes);
                        main.post(()->{if(source==stream&&prepared)info.setText(stream.part.name+"\nПроверено подряд • "+stock);});
                    }catch(IOException ignored){}finally{probing=false;}
                });
            }
            main.postDelayed(this,1000);
        }
    };
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setBackgroundColor(0xff0c1019);
        if(Build.VERSION.SDK_INT>=35)body.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Rect bounds=ru.tools.SystemBars.edges(i);v.setPadding(bounds.left,bounds.top,bounds.right,bounds.bottom);return i;});
        info=new TextView(this);info.setTextColor(0xff85e9d0);info.setTextSize(16);info.setPadding(22,24,22,22);
        body.addView(info);screen=new SurfaceView(this);FrameLayout frame=new FrameLayout(this);
        frame.addView(screen,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));body.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        play=new Button(this);play.setText("Пауза");play.setEnabled(false);row.addView(play);
        seek=new SeekBar(this);row.addView(seek,new LinearLayout.LayoutParams(0,-2,1));
        Button back=new Button(this);back.setText("Назад");back.setOnClickListener(v->finish());row.addView(back);body.addView(row);
        play.setOnClickListener(v->{if(!prepared)return;if(player.isPlaying()){player.pause();play.setText("Пуск");}else{player.start();play.setText("Пауза");}});
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar v){}
            public void onProgressChanged(SeekBar v,int p,boolean b){}
            public void onStopTrackingTouch(SeekBar v){if(prepared)player.seekTo(v.getProgress());}
        });
        setContentView(body);screen.getHolder().addCallback(this);
    }
    public void surfaceCreated(SurfaceHolder h){open(h);}
    private void open(SurfaceHolder h){
        if(player!=null)return;
        try{
            Transfer.Live live=Transfer.status(getIntent().getStringExtra("id"));
            Engine engine=live==null?null:live.engine;
            if(engine==null||engine.layout==null)throw new IOException("Откройте загруженный файл из папки");
            Jobs.Item job=new Jobs(this).get(live.id);
            int index=getIntent().getIntExtra("index",-1);Selection.Part found=null;
            for(Selection.Part f:engine.layout.rows)if(f.index==index&&Selection.wanted(job.mask,index)&&f.video())found=f;
            if(found==null)throw new IOException("Видео недоступно");
            final Selection.Part video=found;
            final VerifiedStream stream=new VerifiedStream(video,engine.layout.block,video.in(live.path),new VerifiedStream.Pieces(){
                public boolean ready(int piece)throws IOException{
                    if(live.verified)return true;
                    try{return engine.ready(piece);}catch(IOException closed){if(live.verified)return true;throw closed;}
                }
                public void request(int piece)throws IOException{if(!live.verified)engine.request(piece);}
            });
            source=stream;info.setText("Буферизация • "+video.name);
            MediaPlayer mp=player=new MediaPlayer();
            mp.setDisplay(h);mp.setScreenOnWhilePlaying(true);
            mp.setOnPreparedListener(p->{
                if(p!=player)return;
                prepared=true;info.setText(video.name);play.setEnabled(true);play.setText("Пауза");
                seek.setMax(Math.max(0,p.getDuration()));if(position>0)p.seekTo(position);
                fit();p.start();main.post(ticks);
            });
            mp.setOnCompletionListener(p->play.setText("Пуск"));
            mp.setOnErrorListener((p,w,e)->{info.setText("Часть видео недоступна или формат не поддержан. Откройте готовый файл через «Волну».");prepared=false;play.setEnabled(false);return true;});
            mp.setDataSource(new MediaDataSource(){
                public int readAt(long pos,byte[] b,int o,int n)throws IOException{return stream.read(pos,b,o,n);}
                public long getSize(){return video.size;}
                public void close()throws IOException{stream.close();}
            });
            mp.prepareAsync();
        }catch(Exception e){release();info.setText("Проверьте загрузку и повторите просмотр");}
    }
    void fit(){
        if(!prepared)return;
        int w=player.getVideoWidth(),h=player.getVideoHeight();View frame=(View)screen.getParent();
        if(w>0&&h>0&&frame.getWidth()>0&&frame.getHeight()>0){
            float s=Math.min(frame.getWidth()/(float)w,frame.getHeight()/(float)h);
            screen.setLayoutParams(new FrameLayout.LayoutParams((int)(s*w),(int)(s*h),Gravity.CENTER));
        }
    }
    public void surfaceChanged(SurfaceHolder h,int f,int w,int h2){fit();}
    public void surfaceDestroyed(SurfaceHolder h){release();}
    void release(){
        if(source!=null)try{source.close();}catch(IOException ignored){}
        source=null;main.removeCallbacks(ticks);
        if(player!=null){
            if(prepared)try{position=player.getCurrentPosition();}catch(RuntimeException ignored){}
            player.release();player=null;
        }
        prepared=false;play.setEnabled(false);
    }
    @Override protected void onStop(){release();super.onStop();}
    @Override protected void onStart(){super.onStart();SurfaceHolder h=screen.getHolder();if(h.getSurface()!=null&&h.getSurface().isValid())open(h);}
}
