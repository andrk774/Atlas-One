package ru.kadr;

import android.content.Context;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Invoked on the editing worker after disclosure and explicit user confirmation. */
final class CutVoice {
    static Voice local(Set<Voice> choices,String language){
        Voice best=null;
        if(choices!=null)for(Voice v:choices){
            if(v==null||v.isNetworkConnectionRequired()||!language.equals(v.getLocale().getLanguage()))continue;
            if(v.getFeatures()!=null&&v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))continue;
            if(best==null||best.getQuality()<v.getQuality())best=v;
        }
        return best;
    }
    static void create(Context app,Folio f,String text,String lang,int cursor)throws Exception{
        CountDownLatch ready=new CountDownLatch(1),rendered=new CountDownLatch(1);
        AtomicBoolean connected=new AtomicBoolean(),ok=new AtomicBoolean();
        File out=f.asset("audio");
        TextToSpeech tts=new TextToSpeech(app.getApplicationContext(),status->{
            connected.set(status==TextToSpeech.SUCCESS);ready.countDown();
        });
        try{
            if(!ready.await(12,TimeUnit.SECONDS)||!connected.get())throw new IOException("Не удалось запустить синтезатор речи");
            Voice voice=local(tts.getVoices(),lang);
            if(voice==null||tts.setVoice(voice)!=TextToSpeech.SUCCESS)
                throw new IOException("Установите офлайн-голос выбранного языка в настройках синтеза речи Android");
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                @Override public void onStart(String id){}
                @Override public void onDone(String id){ok.set(true);rendered.countDown();}
                @SuppressWarnings("deprecation") @Override public void onError(String id){rendered.countDown();}
            });
            if(tts.synthesizeToFile(text,new Bundle(),out,"atlas-voice")!=TextToSpeech.SUCCESS||
                !rendered.await(45,TimeUnit.SECONDS)||!ok.get()||out.length()==0)
                throw new IOException("Системный голос не создал запись");
            Montage.add(f,out,2);
            Folio.set(f.doc,"audioAt",cursor);Folio.set(f.doc,"musicFade",0);
        }finally{tts.stop();tts.shutdown();}
    }
}
