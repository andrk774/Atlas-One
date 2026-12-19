package ru.volna;

import android.media.audiofx.*;
import android.os.Build;

/** Applies attenuation only to the local LibVLC AudioTrack session. */
final class PlayerEffects {
    private final int session;
    private Stereo stereo;
    private Virtualizer virtualizer;
    String balanceIssue="",spaceIssue="";
    PlayerEffects(int session){this.session=session;}
    void update(AudioTuning t){
        balanceIssue=spaceIssue="";
        if(t.balance==0)clearBalance();
        else if(session<=0||Build.VERSION.SDK_INT<28)balanceIssue="Для баланса нужна стереосессия Android 9+";
        else try{
            if(stereo==null)stereo=new Stereo(session);
            stereo.set(t.balance);
        }catch(RuntimeException|LinkageError unavailable){
            clearBalance();balanceIssue="Баланс недоступен для этого выхода";
        }
        if(t.space==0)clearSpace();
        else try{
            if(session<=0)throw new IllegalStateException();
            if(virtualizer==null)virtualizer=new Virtualizer(0,session);
            if(virtualizer.getStrengthSupported())virtualizer.setStrength((short)(t.space*10));
            else spaceIssue="На этом устройстве эффект можно только включить или выключить";
            if(virtualizer.setEnabled(true)!=AudioEffect.SUCCESS||!virtualizer.getEnabled())
                throw new IllegalStateException();
        }catch(RuntimeException|LinkageError unavailable){
            clearSpace();spaceIssue="Объёмный звук недоступен для этого выхода";
        }
    }
    private static final class Stereo {
        final DynamicsProcessing effect;
        Stereo(int session){
            DynamicsProcessing.Config config=new DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,2,false,0,false,0,false,0,false).build();
            effect=new DynamicsProcessing(0,session,config);
        }
        void set(int pan){
            if(effect.getChannelCount()!=2)throw new IllegalStateException();
            effect.setInputGainbyChannel(0,AudioTuning.attenuation(pan));
            effect.setInputGainbyChannel(1,AudioTuning.attenuation(-pan));
            if(effect.setEnabled(true)!=AudioEffect.SUCCESS||!effect.getEnabled())throw new IllegalStateException();
        }
        void release(){effect.release();}
    }
    private void clearBalance(){
        if(stereo!=null){try{stereo.release();}catch(RuntimeException ignored){}stereo=null;}
    }
    private void clearSpace(){
        if(virtualizer!=null){try{virtualizer.release();}catch(RuntimeException ignored){}virtualizer=null;}
    }
    void close(){clearBalance();clearSpace();}
}
