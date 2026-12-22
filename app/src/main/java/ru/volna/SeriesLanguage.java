package ru.volna;

import java.util.Locale;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.interfaces.IMedia;

final class SeriesLanguage {
    static String series(String title){
        if(title==null)return "";
        return title.toLowerCase(Locale.ROOT).replaceFirst("[.][^.]{2,4}$","")
            .replaceFirst("(?iu)[ ._-]*(?:s[0-9]{1,2}e[0-9]+|серия[ ._-]*[0-9]+|episode[ ._-]*[0-9]+|[0-9]+$).*","").trim();
    }
    static String language(Player p,int id,boolean audio){
        if(id<0)return "off";
        IMedia media=p.player.getMedia();
        if(media==null)return "";
        try{
            for(int i=0;i<media.getTrackCount();i++){
                IMedia.Track t=media.getTrack(i);
                if(t!=null&&t.id==id&&(audio?t instanceof IMedia.AudioTrack:t instanceof IMedia.SubtitleTrack))
                    return t.language==null?"":t.language;
            }
        }finally{media.release();}
        return "";
    }
    static String key(Player p,boolean audio){
        String series=series(p.getIntent().getStringExtra("title"));
        return series.isEmpty()?"":"series/"+Playlist.token(series)+(audio?"/audio":"/sub");
    }
    static void remember(Player p,int id,boolean audio){
        if(p.live||p.hidden||p.kids())return;
        String name=key(p,audio),lang=language(p,id,audio);
        if(name.isEmpty()||lang.isEmpty())return;
        p.prefs().edit().putString(name,lang).apply();
        p.hint("Выбор сохранён для сериала");
    }
    static void restore(Player p){
        if(p.live||p.hidden||p.kids()||p.player==null||p.background)return;
        for(boolean audio:new boolean[]{true,false}){
            String lang=p.prefs().getString(key(p,audio),"");
            if(lang.isEmpty())continue;
            MediaPlayer.TrackDescription[] tracks=audio?p.player.getAudioTracks():p.player.getSpuTracks();
            boolean found=false;
            if(tracks!=null)for(MediaPlayer.TrackDescription t:tracks)if(lang.equals(language(p,t.id,audio))){
                found=audio?p.player.setAudioTrack(t.id):p.player.setSpuTrack(t.id);break;
            }
            if(!found&&!"off".equals(lang))p.hint("Нет "+(audio?"звука":"субтитров")+" на языке "+lang+". Оставлен выбор плеера.");
        }
    }
}
