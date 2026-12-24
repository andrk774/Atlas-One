package ru.volna;

import java.util.*;
import java.util.regex.*;
import java.nio.charset.StandardCharsets;

/** Model and packet facts for interoperability. No pairing secrets, boot or firmware commands. */
final class JblProfile {
    static final UUID DIS=bt(0x180a), MODEL=bt(0x2a24), FW=bt(0x2a26), BRAND=bt(0x2a29),
        HARDWARE=bt(0x2a27),SOFTWARE=bt(0x2a28),
        SUPPLY=UUID.fromString("7dd2f744-16c4-4c58-88a4-0fafecc78343"),
        BATTERY=bt(0x180f), LEVEL=bt(0x2a19), PRO=bt(0xfddf), CCC=bt(0x2902),
        BUS=UUID.fromString("6409d79d-cd28-479c-a639-92f9e1948b43"),
        EQ=pa("d22441166342"), PRESET=pa("d22441188636"), BASS=pa("d66666622643"),
        VOLUME=pa("d11332244338"), DUCK=pa("d22441199776"), TWS=pa("d113324680ba"),
        AFS=UUID.fromString("40e2b030-1a42-33aa-ad55-d77777799888"),
        LIMIT=UUID.fromString("40e2b030-1a42-33aa-ad55-d55555511246");
    static UUID bt(int id){return new UUID(((long)id<<32)|0x1000L,0x800000805f9b34fbL);}
    static UUID pa(String id){return UUID.fromString("40e2b030-1a42-33aa-ad33-"+id);}
    static final int STATUS=20,PROGRAM=19,LED=30,FIRMWARE=252,GAIN=18,QUIET=25,
        BOOST=38,POWER=31,POLARITY=23,DELAY=22;
    private static final int[][] MAX_LEVEL={{},{32,64,64,64,64,32,32,25},{32,64,64,64,32,25},
        {32,32,32,32,32},{32,36,36},{32,36,36},{32,36,36}};
    static final String[] KEYS={"","5.4.2.0","5.3.2.0","6.3.8.0","6.2.9.0","6.2.9.0","6.2.9.0",
        "5.2.0.0","5.2.0.0","5.2.0.0","5.2.0.0","5.2.0.0","5.1.5.0","5.1.1.0","5.1.1.0"};
    static final String[] TWS_MIN={"","5.3.2.0","5.2.4.0","6.2.0.0","6.2.1.0","6.2.1.0","6.2.1.0"};
    static final String[] GENERATIONS={"Connect","Connect+","PartyBoost"};
    static final String[] CONSUMER={"FLIP3 PULSE2 XTREME","CHARGE3 CHARGE4 FLIP4 BOOMBOX XTREME2 PULSE3",
            "FLIP5 PULSE4 BOOMBOX2 XTREME3 CHARGE5 FLIP6 PULSE5 BOOMBOX3"};
    static String normalized(String s){
        return s==null?"":s.toUpperCase(Locale.ROOT).replaceAll("[ ._/-]","").replaceFirst("^JBL","");
    }
    static int model(String s){
        String name=normalized(s);
        if(name.equals("EONONEMKII"))return 2;
        for(int i=1;i<MixState.MODELS.length;i++)if(normalized(MixState.MODELS[i]).equals(name))return i;
        return 0;
    }
    static String generation(String s){
        String key=normalized(s);
        for(int i=0;i<CONSUMER.length;i++)for(String name:CONSUMER[i].split(" "))if(name.equals(key))return GENERATIONS[i];
        return "";
    }
    static String text(byte[] bytes){
        if(bytes==null||bytes.length>100)return "";
        String s=new String(bytes,StandardCharsets.UTF_8).replaceFirst("\\x00+$","").trim();
        return s.matches("[\\p{L}\\p{N} A-Za-z.,_()/:+\\-]{1,60}")?s:"";
    }
    static int[] version(String value){
        if(value==null)return null;
        Matcher m=Pattern.compile("(?i)^(?:FW[ -]?)?v?([0-9]{1,4}(?:[.][0-9]{1,4}){2,3})(?: *[(][0-9]+[)])?$").matcher(value.trim());
        if(!m.matches())return null;
        int[] result=new int[4];int i=0;
        for(String p:m.group(1).split("[.]"))result[i++]=Integer.parseInt(p);
        return result;
    }
    static int compare(String a,String b){
        int[] x=version(a),y=version(b);if(x==null||y==null)throw new IllegalArgumentException();
        for(int i=0;i<4;i++)if(x[i]!=y[i])return Integer.compare(x[i],y[i]);
        return 0;
    }
    static String tws(int m,String fw){
        if(m<1||m>=TWS_MIN.length)return "Нет подтверждения TWS для этой модели";
        String min=TWS_MIN[m];
        if(version(fw)==null)return "Для TWS нужна прошивка от "+min;
        return (compare(fw,min)<0?"Для TWS нужна прошивка от ":"TWS • версия соответствует минимуму ")+min;
    }
    static String pair(int a,String fa,int b,String fb){
        if(!direct(a)||!direct(b))return "Для одной из моделей нет подтверждения TWS в руководстве HARMAN.";
        if(version(fa)==null||version(fb)==null)return "Уточните прошивки обеих колонок.";
        if(compare(fa,TWS_MIN[a])<0||compare(fb,TWS_MIN[b])<0)return "Минимум TWS не пройден. Проверьте обновления.";
        if(a!=b)return "Обе версии подходят по отдельности. Работа разных моделей в паре не подтверждена.";
        return "Модели совпадают, обе версии подходят по таблице. Проверьте создание пары в JBL Pro Connect.";
    }
    static String check(int model,String fw){
        if(model<=0||model>=KEYS.length)return "Выберите известную модель JBL Pro";
        String ref=KEYS[model];
        if(version(fw)==null)return "Для сравнения нужна версия устройства. В документе JBL указана "+ref;
        int c=compare(fw,ref);
        return "JBL Pro Connect 3.0 • "+ref+"\n"+(c<0?"В документе JBL есть более новая совместимая версия. Проверьте доступность у производителя.":
            c>0?"Версия устройства выше указанной в документе.":"Совпадает с версией из документа JBL.");
    }
    static boolean direct(int m){return m>=1&&m<=6;}
    static boolean bus(int m){return m>=7&&m<=14;}
    static String[] presets(int m){
        String names;
        if(m>=1&&m<=3)names="Custom|Flat|Speech|KTV|DJ|Cafe|Brighter|Darker";
        else if(direct(m))names="Custom|Flat|Speech|DJ|Cafe|KTV|Monitor|On Wall";
        else if(m>=7&&m<=11)names="Custom|Flat|Speech|KTV|DJ|Brighter|Darker";
        else if(m==12)names="Custom|Flat|EON 710/712|EON 715|80 Hz|100 Hz|120 Hz|Wall|Corner|Cardioid";
        else if(m==13||m==14)names="Custom|Flat|80 Hz|100 Hz|120 Hz|Cardioid";
        else return new String[0];
        return names.split("[|]");
    }
    static int code(UUID uuid){return EQ.equals(uuid)?STATUS:PRESET.equals(uuid)?PROGRAM:BASS.equals(uuid)?-1:0;}
    static int scalar(int model,int key,byte[] bytes){
        if(bytes==null||bytes.length!=1)return -1;
        int n=bytes[0]&255;
        if(key==STATUS&&model>0&&model<=14||(key==LED||key==BOOST||key==POWER)&&model>=7&&model<=11||key==-1&&model>=4&&model<=6)return n<=1?n:-1;
        if(key==PROGRAM)return n<presets(model).length?n:-1;
        if((key==QUIET||key==POLARITY)&&model>=12&&model<=14)return n<=1?n:-1;
        if(key==DELAY&&model==12)return n<=50?n:-1;
        if(key==GAIN&&model>=12&&model<=14)return n<=53?n:-1;
        return -1;
    }
    // The mixer channel, Bluetooth input and master have different hardware taper curves.
    static int db(int m,int channel,int index){
        if(m>=12&&m<=14&&channel==0&&index>=0&&index<=53){
            if(index<=2)return new int[]{-100,-80,-70}[index];
            return index<29?2*index-70:index-41;
        }
        if(!direct(m)||channel<0||channel>=MAX_LEVEL[m].length||index<0||index>MAX_LEVEL[m][channel])
            throw new IllegalArgumentException();
        if(channel==0){
            if(index<=7)return new int[]{-100,-80,-65,-55,-50,-45,-40,-37}[index];
            int offset=m<4?50:51;
            return Math.min(index*2-offset,index-32);
        }
        if(m==3)return new int[]{-81,-80,-65,-55,-47,-39,-31,-25,-20,-17,-14,-11,-9,-7,-5,-4,-3,-2,-1,0,1,3,5,7,9,11,13,15,17,19,21,23,26}[index];
        if(MAX_LEVEL[m][channel]==25)return index==0?-100:index<12?index*4-74:index*2-50;
        if(MAX_LEVEL[m][channel]==32)return new int[]{-100,-80,-70,-60,-50,-40,-30,-26,-22,-20,-18,-16,-14,-12,-10,-8,-6,-4,-2,0,2,4,6,8,10,12,14,16,20,24,28,32,36}[index];
        if(index<3)return new int[]{-100,-80,-70}[index];
        return index*2-72;
    }
    static String describe(int m,UUID key,byte[] v){
        if(v==null||!direct(m))return "";
        if(VOLUME.equals(key)){
            int n=MixState.INPUTS[m];
            if(v.length!=2*(n+1))return "";
            StringBuilder desc=new StringBuilder();
            for(int i=0;i<=n;i++){
                int level=v[i]&255,mute=v[n+1+i]&255;
                int max=MAX_LEVEL[m][i];
                if(mute>1||level>max)return "";
                desc.append(i==0?"Мастер":"\nВход "+i).append("   ").append(mute==1?"Mute":db(m,i,level)+" дБ   ·   "+level+"/"+max);
            }
            return desc.toString();
        }
        if(SUPPLY.equals(key)&&(m==2||m==3)&&v.length==2)return "Питание • код "+(v[0]&255)+"   ·   батарея "+(v[1]&255);
        if(TWS.equals(key)&&v.length==14)return "TWS • код состояния "+(v[0]&255)+"  ·  канал "+(v[1]&255);
        if(AFS.equals(key)&&m!=3&&v.length==(m<=2?7:2))return flag("AFS",v[0]);
        if(LIMIT.equals(key)&&m<=2&&v.length==9)return flag("Лимитер",v[0]);
        if(DUCK.equals(key)&&v.length==(m==1?8:m<=3?7:6))return v[3]==0?"Приглушение выключено":v[3]==1?"Приглушение включено":"";
        return "";
    }
    static String flag(String label,int n){return n==0?label+" выключен":n==1?label+" включён":"";}

    // JBL framed transport. CRC-16/XMODEM is the wire error check, low byte first.
    static int crc(byte[] b,int count){
        int value=0;
        for(int i=0;i<count;i++){
            value^=(b[i]&255)<<8;
            for(int j=0;j<8;j++)value=(value<<1^((value&0x8000)==0?0:0x1021))&65535;
        }
        return value;
    }
    static byte[] seal(byte[] a){
        int c=crc(a,a.length-2);a[a.length-2]=(byte)c;a[a.length-1]=(byte)(c>>8);return a;
    }
    static byte[] query(int m,int key){
        if(!bus(m)||key<0)throw new IllegalArgumentException();
        if(key==FIRMWARE)return seal(new byte[]{-86,-4,31,7,0,0,0});
        if(scalar(m,key,new byte[]{0})!=0)throw new IllegalArgumentException();
        return seal(new byte[]{-86,-15,31,9,0,(byte)key,0,0,0});
    }
    static byte[] setting(int m,int key,int value){
        if((key!=STATUS&&key!=PROGRAM&&key!=-1&&key!=LED&&key!=BOOST&&key!=POWER&&key!=QUIET&&key!=DELAY)||value<0||value>255
                ||scalar(m,key,new byte[]{(byte)value})!=value)throw new IllegalArgumentException();
        return direct(m)?new byte[]{(byte)value}:seal(new byte[]{-86,-17,31,10,0,(byte)key,1,(byte)value,0,0});
    }
    static byte[] response(byte[] a,int key){
        int size=key==FIRMWARE?15:9;
        if(a==null||a.length!=size||a[0]!=-86||a[1]!=(key==FIRMWARE?-3:-14)||a[2]!=31||a[3]!=size||a[4]!=0||
            (a[5]&255)!=(key==FIRMWARE?7:key)||crc(a,size-2)!=((a[size-2]&255)|((a[size-1]&255)<<8)))return null;
        return Arrays.copyOfRange(a,6,size-2);
    }
}
