package ru.volna;

import android.hardware.ConsumerIrManager;
import android.content.Context;

final class LedRemote {
    // NEC timings, 24-key RGB handset, captured bytes 00 F7 xx ~xx (MSB first).
    static final String[] BUTTONS={"Светлее","Темнее","Выкл.","Вкл.","Красный","Зелёный","Синий","Белый",
        "Охра","Лайм","Индиго","Вспышка","Коралл","Бирюза","Пурпур","Строб","Персик","Мята","Розовый","Плавно",
        "Жёлтый","Лазурь","Лиловый","Волна"};
    static final int[] CODE={0,128,64,192,32,160,96,224,16,144,80,208,48,176,112,240,8,136,72,200,40,168,104,232};
    static final int[] COLORS={0x5c6575,0x384456,0xc43454,0x176553,0xe52d39,0x15ab62,0x365fed,0xffffff,
        0xbb6020,0xb2f04f,0x3841ce,0x344256,0xfa6045,0x14bfbd,0xb039bf,0x344256,0xff9959,0x56ffd0,0xff5da4,0x344256,
        0xffdb33,0x42c1ff,0xb48aff,0x344256};
    static int[] pulse(int index){
        if(index<0||index>=CODE.length)throw new IllegalArgumentException();
        int word=0x00f70000|(CODE[index]<<8)|(CODE[index]^0xff);
        int[] us=new int[67];us[0]=9000;us[1]=4500;
        for(int i=0;i<32;i++){
            us[2+2*i]=560;us[3+2*i]=(word&(1<<(31-i)))==0?560:1690;
        }
        us[66]=560;return us;
    }
    static boolean supported(Context c){
        try{
            if(!c.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_CONSUMER_IR))return false;
            ConsumerIrManager ir=c.getSystemService(ConsumerIrManager.class);
            if(ir==null||!ir.hasIrEmitter())return false;
            ConsumerIrManager.CarrierFrequencyRange[] ranges=ir.getCarrierFrequencies();
            if(ranges==null)return true;
            for(ConsumerIrManager.CarrierFrequencyRange r:ranges)
                if(r.getMinFrequency()<=38000&&r.getMaxFrequency()>=38000)return true;
        }catch(RuntimeException unavailable){}
        return false;
    }
    static void send(Context c,int index){
        if(!supported(c))throw new IllegalStateException();
        c.getSystemService(ConsumerIrManager.class).transmit(38000,pulse(index));
    }
}
