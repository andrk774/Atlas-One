package ru.atlas.one;
import android.app.Activity;
import android.os.*;
import android.net.Uri;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;
import androidx.media3.ui.PlayerView;
import java.util.Collections;

/** Opt-in A/B player. No content from intents, saved URLs or remote telemetry. */
public final class MediaProbe extends Activity {
    private ExoPlayer player;
    private MediaSession session;
    private PlayerView surface;
    private TextView result;
    private long start,first,stall,buffered,seek;
    private int stalls;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        EditText source=field("HTTPS • поток HLS",root),captions=field("Субтитры WebVTT • HTTPS, необязательно",root);
        Button launch=new Button(this);launch.setText("Открыть поток");root.addView(launch);
        result=new TextView(this);root.addView(result);
        surface=new PlayerView(this);root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
        launch.setOnClickListener(v->{
            release();
            try{
                MediaItem.Builder item=new MediaItem.Builder().setUri(address(source)).setMimeType(MimeTypes.APPLICATION_M3U8);
                if(captions.length()!=0)item.setSubtitleConfigurations(Collections.singletonList(
                    new MediaItem.SubtitleConfiguration.Builder(address(captions)).setMimeType(MimeTypes.TEXT_VTT)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()));
                first=stall=buffered=seek=stalls=0;
                start=SystemClock.elapsedRealtime();
                player=new ExoPlayer.Builder(this).build();surface.setPlayer(player);
                session=new MediaSession.Builder(this,player).build();
                player.addListener(new Player.Listener(){
                    @Override public void onPlaybackStateChanged(int s){
                        long now=SystemClock.elapsedRealtime();
                        if(s==Player.STATE_BUFFERING&&first!=0&&stall==0){stall=now;stalls++;}
                        if(s==Player.STATE_READY){
                            if(first==0)first=now-start;
                            if(stall!=0){buffered+=now-stall;stall=0;}
                            result.setText("До READY "+first+" мс • буферизаций "+stalls+" / "+buffered+" мс • переходов "+seek);
                        }
                    }
                    @Override public void onPositionDiscontinuity(Player.PositionInfo from,Player.PositionInfo to,int reason){
                        if(reason==Player.DISCONTINUITY_REASON_SEEK)seek++;
                    }
                    @Override public void onPlayerError(PlaybackException e){result.setText("Ошибка "+e.getErrorCodeName());}
                });
                result.setText("Подготовка…");player.setMediaItem(item.build());player.prepare();player.play();
            }catch(RuntimeException e){release();result.setText("Проверьте HTTPS-адрес и доступность проигрывателя");}
        });
    }
    static EditText field(String hint,LinearLayout root){
        EditText t=new EditText(root.getContext());t.setSingleLine();t.setHint(hint);t.setSaveEnabled(false);root.addView(t);return t;
    }
    static Uri address(EditText t){
        Uri u=Uri.parse(t.getText().toString().trim());
        if(!"https".equals(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null)throw new IllegalArgumentException();
        return u;
    }
    void release(){
        if(session!=null){session.release();session=null;}
        if(player!=null){surface.setPlayer(null);player.release();player=null;}
    }
    @Override public void onStop(){release();super.onStop();}
}
