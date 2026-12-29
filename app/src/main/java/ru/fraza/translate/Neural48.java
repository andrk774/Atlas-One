package ru.fraza.translate;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.*;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import static ru.fraza.translate.Engine46.Failure;

/** Every route is chosen before inference. There is no HTTP client, model installer or fallback. */
final class Neural48 {
    static final String ID="neural48";
    static final String PATH="neural48/";
    static final String[] MODELS={"nmt.atlas48","en-mul.atlas48","mul-en.atlas48","en-gaa.atlas48","gaa-en.atlas48","en-crs.atlas48","crs-en.atlas48","en-bcl.atlas48","bcl-en.atlas48","bible.atlas48"};
    private static final long[] BYTES={618441132L,78075500L,78107740L,74475020L,74475020L,67420700L,67420700L,75134900L,75134900L,249418772L,965486240L};
    private static final int MAD=MODELS.length;
    static String filename(int i){return i==MAD?"mad.atlas48":MODELS[i];}
    static boolean hasMad(Context c){return installed(c,MAD);}
    static String size(Context c){
        long n=hasMad(c)?BYTES[MAD]:0;
        for(int i=0;i<MAD;i++)n+=BYTES[i];
        return Math.round(n/1048576.0)+" МиБ";
    }
    static final class Language {
        final String code,tag,kind,description;
        Language(String[] fields){
            code=fields[0];tag=fields[1];kind=fields[2];description=fields[3];
        }
        boolean isOpus(){return tag.startsWith("+");}
        boolean isMad(){return tag.startsWith("~");}
        boolean experimental(){return isOpus()||isMad();}
        boolean manual(){return isMad()||tag.startsWith("+b:");}
        String engine(){
            if(isMad())return "MADLAD";
            if(tag.startsWith("+b:"))return "OPUS Bible";
            if(isOpus())return "OPUS";
            return supported()?"NLLB":"Словарь";
        }
        String key(){return tag.substring(tag.indexOf(':')>=0?3:experimental()?1:0);}
        int index(boolean toEnglish){
            if(!experimental())return 0;
            if(isMad())return MAD;
            if(tag.startsWith("+b:"))return 9;
            int base;
            switch(tag){
                case "+p:gaa":base=3;break;
                case "+p:crs":base=5;break;
                case "+p:bcl":base=7;break;
                default:base=1;
            }
            return toEnglish?base+1:base;
        }
        String prefix(boolean toEnglish){
            if(isMad())return toEnglish?"en":key();
            if(tag.startsWith("+b:"))return toEnglish?"eng":key();
            return toEnglish||tag.startsWith("+p:")?null:key();
        }
        boolean supported(){return !tag.equals("-");}
    }
    private static Map<String,Language> table;
    private static Boolean packaged;
    private static final Object lock=new Object();
    // Do not retain all previous weight mappings or tokenizer tries on a small device.
    private static final java.lang.ref.WeakReference<?>[] maps=new java.lang.ref.WeakReference<?>[MAD+1];
    private static MadTokenizer49 mad;
    private static final LinkedHashMap<Integer,Opus48> opus=new LinkedHashMap<Integer,Opus48>(4,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<Integer,Opus48> entry){return size()>2;}
    };
    private static Tokenizer48 tok;

    static synchronized Map<String,Language> languages(Context c){
        if(table==null){
            Map<String,Language> all=new LinkedHashMap<>();
            try(BufferedReader in=new BufferedReader(new InputStreamReader(
                    c.getAssets().open(PATH+"routes.tsv"),StandardCharsets.UTF_8))){
                boolean full=hasMad(c);
                for(String line;(line=in.readLine())!=null;){
                    String[] fields=line.split("\t",4);
                    if(fields.length==4&&fields[1].startsWith("~")&&!full){
                        fields[1]="-";fields[2]="none";
                        fields[3]="Для эксперимента с MADLAD нужна сборка Full. Здесь доступен словарь.";
                    }
                    if(fields.length!=4||all.put(fields[0],new Language(fields))!=null)throw new IOException();
                }
                if(all.size()!=233)throw new IOException();
            }catch(IOException e){all.clear();}
            table=Collections.unmodifiableMap(all);
        }
        return table;
    }
    private static boolean installed(Context c,int index){
        try(AssetFileDescriptor fd=c.getAssets().openFd(PATH+filename(index))){
            return fd.getLength()==BYTES[index]&&fd.getStartOffset()%4==0;
        }catch(IOException|RuntimeException missing){return false;}
    }
    static synchronized boolean present(Context c){
        if(packaged==null){
            packaged=true;
            for(int i=0;i<MAD;i++)if(!installed(c,i)){packaged=false;break;}
        }
        return packaged;
    }
    static boolean route(Language a,Language b){
        return a!=null&&b!=null&&a.supported()&&b.supported()&&!a.tag.equals(b.tag);
    }
    static boolean available(Context c,String from,String to){
        Map<String,Language> all=languages(c);
        return present(c)&&route(all.get(from),all.get(to));
    }
    static boolean opus(Context c,String from,String to){
        Map<String,Language> all=languages(c);
        Language a=all.get(from),b=all.get(to);
        return route(a,b)&&(a.isOpus()||b.isOpus());
    }
    static boolean manual(Context c,String from,String to){
        Map<String,Language> all=languages(c);
        Language a=all.get(from),b=all.get(to);
        return route(a,b)&&(a.manual()||b.manual());
    }
    static String label(String from,String to){
        Language a=table.get(from),b=table.get(to);
        if(a==null||b==null)return "Нейроперевод";
        if(a.experimental()||b.experimental())
            return ((a.isMad()||b.isMad())?(a.isOpus()||b.isOpus()?"OPUS + MADLAD":"MADLAD"):"OPUS")
                    +" · экспериментально"+(a.tag.equals("eng_Latn")||b.tag.equals("eng_Latn")?"":" · через английский");
        return "NLLB · офлайн";
    }
    static String unavailable(Context c,String from,String to){
        if(!present(c))return "В этой сборке нет полного комплекта моделей.";
        Language a=languages(c).get(from),b=languages(c).get(to);
        if(a!=null&&a.supported()&&b!=null&&a.tag.equals(b.tag))
            return "Обе записи используют один вариант языка. Выберите другое направление.";
        return "Нет нейромодели для "+from+" → "+to+". Отдельно доступен режим словаря.";
    }

    private static Inference48 model(Context c,int index,String source,String target)throws IOException {
        ByteBuffer data=maps[index]==null?null:(ByteBuffer)maps[index].get();
        if(data==null){
            try(AssetFileDescriptor fd=c.getAssets().openFd(PATH+filename(index));
                FileInputStream in=new FileInputStream(fd.getFileDescriptor())){
                if(fd.getLength()!=BYTES[index])throw new IOException();
                data=in.getChannel().map(FileChannel.MapMode.READ_ONLY,fd.getStartOffset(),fd.getLength());
                maps[index]=new java.lang.ref.WeakReference<>(data);
            }
        }
        if(index==0){
            if(tok==null)try(InputStream in=c.getAssets().open(PATH+"tokenizer48.bin")){tok=new Tokenizer48(in);}
            return new Inference48(data,tok,source,target);
        }
        if(index==MAD){
            if(mad==null)try(InputStream in=c.getAssets().open(PATH+"mad49.tok")){mad=new MadTokenizer49(in);}
            return new Inference48(data,mad,target);
        }
        if(!opus.containsKey(index))try(InputStream in=c.getAssets().open(
                PATH+filename(index).replace(".atlas48",".opus48"))){
            opus.put(index,new Opus48(in));
        }
        return new Inference48(data,opus.get(index),target);
    }
    static String translate(Context c,String from,String to,String text)throws Failure,InterruptedException {
        if(!available(c,from,to))throw new Failure(unavailable(c,from,to));
        Language a=languages(c).get(from),b=languages(c).get(to);
        synchronized(lock){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            try{
                Locale locale=Locale.forLanguageTag(from);
                if(!a.experimental()&&!b.experimental())
                    return model(c,0,a.tag,b.tag).translate(text,locale);
                String en="eng_Latn";
                if(!a.tag.equals(en)){
                    text=(a.experimental()?model(c,a.index(true),null,a.prefix(true)):model(c,0,a.tag,en)).translate(text,locale);
                }
                if(b.tag.equals(en))return text;
                return (b.experimental()?model(c,b.index(false),null,b.prefix(false)):model(c,0,en,b.tag))
                        .translate(text,Locale.ENGLISH);
            }catch(UnsupportedOperationException e){
                throw new Failure("В тексте есть неизвестные модели символы. Проверьте язык и письменность.");
            }catch(Inference48.Unreliable e){
                throw new Failure("Не удалось получить надёжный перевод. Модель вернула исходный текст, повтор, изменённые числа, другую письменность или неполный ответ.");
            }catch(IllegalStateException e){
                throw new Failure("Модель не завершила перевод. Попробуйте более короткое предложение.");
            }catch(OutOfMemoryError e){
                throw new Failure("Недостаточно памяти для модели. Закройте другие приложения.");
            }catch(IOException|RuntimeException|LinkageError e){
                throw new Failure("Не удалось открыть встроенную модель. Нужна полная сборка и достаточно памяти.");
            }
        }
    }
}
