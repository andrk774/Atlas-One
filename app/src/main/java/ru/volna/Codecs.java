package ru.volna;

import android.app.*;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import org.videolan.libvlc.interfaces.IMedia;
import java.util.*;

final class Codecs {
    static final String[] modes={"Авто • резервный программный режим","Аппаратное ускорение","Программный декодер LibVLC"};
    static int mode(Player p){
        float[] fx=Controls.effects(p);
        if(fx[0]!=1||fx[1]!=1||fx[2]!=1||p.getIntent().getBooleanExtra("software",false))return 2;
        return p.prefs().getInt("decoder",0);
    }
    static void show(Player p){
        p.choose("Декодирование",new String[]{"Режим • "+modes[mode(p)],"Кодеки и параметры дорожек","Системные декодеры Android","Совместимая копия через FFmpeg"},n->{
            if(n==0)p.choose("Режим • перезапуск",modes,i->{
                if(p.requested){p.hint("Сначала остановите запись");return;}
                p.getIntent().removeExtra("software");
                if(i!=2&&p.prefs().contains("fx")){p.prefs().edit().remove("fx").apply();p.hint("Цветовые фильтры отключены для аппаратного ускорения");}
                p.prefs().edit().putInt("decoder",i).apply();p.restart();
            });
            if(n==1)tracks(p);
            if(n==2)system(p);
            if(n==3)compatible(p);
        });
    }
    static void tracks(Player p){
        IMedia m=p.player.getMedia();if(m==null)return;
        StringBuilder text=new StringBuilder();
        try{
            for(int i=0;i<m.getTrackCount();i++){
                IMedia.Track t=m.getTrack(i);if(t==null)continue;
                if(t instanceof IMedia.VideoTrack){
                    IMedia.VideoTrack v=(IMedia.VideoTrack)t;
                    text.append("Видео • ").append(v.width).append(" × ").append(v.height);
                    if(v.frameRateDen>0)text.append(String.format(Locale.ROOT," • %.2f кадр/с",(double)v.frameRateNum/v.frameRateDen));
                }else if(t instanceof IMedia.AudioTrack){
                    IMedia.AudioTrack a=(IMedia.AudioTrack)t;
                    text.append("Аудио • ").append(a.channels).append(" кан. • ").append(a.rate).append(" Гц");
                }else text.append("Текст");
                text.append("\n").append(t.codec==null?"—":t.codec.trim().toUpperCase(Locale.ROOT));
                if(t.language!=null)text.append(" • ").append(t.language);
                if(t.bitrate>0)text.append(" • ").append(t.bitrate/1000).append(" кбит/с");
                text.append("\n\n");
            }
        }finally{m.release();}
        new ru.tools.FieldDialog(p).setTitle("Дорожки").setMessage(text.length()==0?"Источник пока не предоставил параметры дорожек":text.toString()).setPositiveButton("Готово",null).show();
    }
    static void system(Player p){
        SortedSet<String> types=new TreeSet<>();
        for(MediaCodecInfo info:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos())
            if(!info.isEncoder())Collections.addAll(types,info.getSupportedTypes());
        new ru.tools.FieldDialog(p).setTitle("Декодеры Android • без LibVLC")
            .setMessage(android.text.TextUtils.join("\n",types)).setPositiveButton("Готово",null).show();
    }
    static void compatible(Player p){
        if(p.hidden||p.kids()||!p.frames.local()){p.hint("Доступно для локальных файлов в основном режиме");return;}
        String base=p.prefs().getString("server","");
        if(base.isEmpty()){p.hint("Настройте свой сервер в разделе «Видео и субтитры → ИИ и текст»");return;}
        new ru.tools.FieldDialog(p).setTitle("Копия MP4 • H.264 / AAC")
            .setMessage("Отправить весь локальный файл до 128 МБ на "+base+" для перекодирования? Сохранится новая копия с первой видеодорожкой и первой аудиодорожкой.")
            .setPositiveButton("Выбрать место",(d,i)->{
                try{p.startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).setType("video/mp4")
                    .putExtra(android.content.Intent.EXTRA_TITLE,"Volna-compatible.mp4"),35);}catch(Exception e){p.hint("Не удалось выбрать файл");}
            }).setNegativeButton("Отмена",null).show();
    }
}
