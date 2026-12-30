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
    static final String[] MODELS={"nmt.atlas48","en-mul.atlas48","mul-en.atlas48","en-gaa.atlas48","gaa-en.atlas48","en-crs.atlas48","crs-en.atlas48","en-bcl.atlas48","bcl-en.atlas48","bible.atlas48","en-ru.atlas48","ru-en.atlas48"};
    private static final long[] BYTES={618441132L,78075500L,78107740L,74475020L,74475020L,67420700L,67420700L,75134900L,75134900L,249418772L,77247660L,77247660L,1654597280L,618441132L};
    private static final int MAD=MODELS.length, TLH=MAD+1;
    static String filename(int i){return i==TLH?"tlh.atlas48":i==MAD?"mad.atlas48":MODELS[i];}
    static boolean hasMad(Context c){return installed(c,MAD);}
    static boolean hasKlingon(Context c){return installed(c,TLH);}
    static String size(Context c){
        long n=(hasMad(c)?BYTES[MAD]:0)+(hasKlingon(c)?BYTES[TLH]:0);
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
        boolean klingon(){return tag.startsWith("!tlh_");}
        boolean meitei(){return tag.equals("!mni_Beng");}
        boolean pivot(){return isOpus()||isMad()||klingon();}
        boolean experimental(){return pivot()||meitei();}
        boolean optional(){return isMad()||klingon();}
        // The extra learned language token occupies the first slot ONLY in the separate adapter model.
        String nativeTag(){return klingon()?"ace_Arab":meitei()?"mni_Beng":tag;}
        String input(String text){
            switch(code){
                case "to":return Refine499.tongan(text);
                case "tlh-Piqd":return Klingon497.toLatin(text);
                case "iu-Latn":return Inuktitut497.toSyllabics(text);
                case "mni-Mtei":return Meitei497.toBengali(text);
                default:return text;
            }
        }
        String output(String text){
            switch(code){
                case "to":return Refine499.tongan(text);
                case "tlh-Piqd":return Klingon497.toPiqd(text);
                case "iu-Latn":return Inuktitut497.toLatin(text);
                case "mni-Mtei":return Meitei497.toMeitei(text);
                default:return text;
            }
        }
        String checkPivot(String original,String result){
            if(code.equals("to"))return Refine499.english(original,result);
            // MADLAD sometimes confuses the names of the Hmong and Khmer languages.
            // Restrict correction to an explicit, unambiguous language name, outside protected spans.
            if(tag.equals("~hmn")&&original.matches("(?iu)^[\\p{L}\\p{Zs},.?!’']*\\blus +Hmoob[.!?]? *$")
                    &&!original.matches("(?iu).*\\b(Khmer|Qhab|Khab|Meem)\\b.*")
                    &&result.matches("(?i)^[a-z ,.?!’']*\\bKhmer[.!?]? *$")
                    &&!result.matches("(?i).*\\b(Khmer|Hmong)\\b.+\\bKhmer\\b.*"))
                return result.replaceFirst("(?i)\\bKhmer\\b","Hmong");
            return result;
        }
        boolean manual(){return isMad()||meitei()||tag.startsWith("+b:");}
        String engine(){
            if(klingon())return "NLLB · tlh";
            if(meitei())return "NLLB · бенгальское письмо";
            if(isMad())return "MADLAD";
            if(tag.startsWith("+b:"))return "OPUS Bible";
            if(isOpus())return "OPUS";
            return supported()?"NLLB":"Словарь";
        }
        String key(){
            if(klingon())return "tlh_Latn";
            if(isMad()&&code.equals("iu-Latn"))return "iu";
            return tag.substring(tag.indexOf(':')>=0?3:experimental()?1:0);
        }
        int index(boolean toEnglish){
            if(!pivot())return 0;
            if(klingon())return TLH;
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
    private static final java.lang.ref.WeakReference<?>[] maps=new java.lang.ref.WeakReference<?>[TLH+1];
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
                boolean full=hasMad(c),tlh=hasKlingon(c);
                for(String line;(line=in.readLine())!=null;){
                    String[] fields=line.split("\t",4);
                    if(fields.length==4&&((fields[1].startsWith("~")&&!full)||(fields[1].startsWith("!tlh_")&&!tlh))){
                        fields[1]="-";fields[2]="none";
                        fields[3]="Для этой модели нужна сборка Full. Здесь доступен словарь.";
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
        if(Bilingual495.index(from,to)>=0)return Bilingual495.label(Bilingual495.AUTO);
        if(sameWritingPair(a,b))return "Смена письменности · офлайн";
        if(!a.experimental()&&!b.experimental())return "NLLB · офлайн";
        String engines=a.tag.equals("eng_Latn")?b.engine():
                b.tag.equals("eng_Latn")||a.engine().equals(b.engine())?a.engine():a.engine()+" + "+b.engine();
        return engines+" · экспериментально"+((a.pivot()||b.pivot())&&!a.tag.equals("eng_Latn")&&!b.tag.equals("eng_Latn")
                ?" · через английский":"");
    }
    static boolean sameWritingPair(Language a,Language b){
        return (a.klingon()&&b.klingon())||(a.isMad()&&b.isMad()&&a.prefix(false).equals(b.prefix(false)))
                ||(!a.pivot()&&!b.pivot()&&a.nativeTag().equals(b.nativeTag()));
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
        if(index==0||index==TLH){
            if(tok==null)try(InputStream in=c.getAssets().open(PATH+"tokenizer48.bin")){tok=new Tokenizer48(in);}
            return new Inference48(data,tok,source,target).strategy(Engine46.prefs(c).getString("decode493","auto"));
        }
        if(index==MAD){
            if(mad==null)try(InputStream in=c.getAssets().open(PATH+"mad49.tok")){mad=new MadTokenizer49(in);}
            return new Inference48(data,mad,target);
        }
        if(!opus.containsKey(index))try(InputStream in=c.getAssets().open(
                PATH+filename(index).replace(".atlas48",".opus48"))){
            opus.put(index,new Opus48(in));
        }
        if(index==Bilingual495.EN_RU||index==Bilingual495.RU_EN)
            return new Inference48(data,opus.get(index),source,target);
        return new Inference48(data,opus.get(index),target);
    }
    private static Inference48 leg(Context c,Language lang,boolean toEnglish)throws IOException{
        int index=lang.index(toEnglish);
        if(lang.isOpus()||lang.isMad())return model(c,index,null,lang.prefix(toEnglish));
        String nativeTag=lang.nativeTag();
        return model(c,index,toEnglish?nativeTag:"eng_Latn",toEnglish?"eng_Latn":nativeTag);
    }
    private static String fromEnglish(Context c,Language b,String text)throws IOException,InterruptedException{
        Inference48 forward=leg(c,b,false);
        if(Refine499.enabled(b.tag,text,Engine46.prefs(c).getString("decode493","auto"))){
            Inference48 inverse;
            try{inverse=leg(c,b,true);}
            catch(IOException e){return forward.translate(text,Locale.ENGLISH);}
            return Refine499.translate(text,Refine499.alternateDecoder(b.tag),forward,inverse,Locale.forLanguageTag(b.code));
        }
        return forward.translate(text,Locale.ENGLISH);
    }
    private static String core(Context c,Language a,Language b,String text,Locale locale)
            throws IOException,InterruptedException{
        if(a.tag.equals("eng_Latn"))return fromEnglish(c,b,text);
        if(!a.pivot()&&!b.pivot())return model(c,0,a.nativeTag(),b.nativeTag()).translate(text,locale);
        text=a.checkPivot(text,leg(c,a,true).translate(text,locale));
        if(!b.tag.equals("eng_Latn"))text=fromEnglish(c,b,text);
        return text;
    }
    static String translate(Context c,String from,String to,String text)throws Failure,InterruptedException {
        return translate(c,from,to,text,Engine46.prefs(c).getString(Bilingual495.KEY,Bilingual495.AUTO),
                new Bilingual495.Usage());
    }
    static String translate(Context c,String from,String to,String text,String mode,Bilingual495.Usage usage)
            throws Failure,InterruptedException{
        if(!available(c,from,to))throw new Failure(unavailable(c,from,to));
        Language a=languages(c).get(from),b=languages(c).get(to);
        synchronized(lock){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            try{
                Locale locale=Locale.forLanguageTag(from);
                int direct=Bilingual495.index(from,to);
                if(direct>=0)return Bilingual495.translate(text,mode,
                        (pair,line)->model(c,pair?direct:0,a.tag,b.tag).translate(line,locale),usage);
                text=a.input(text);
                if(sameWritingPair(a,b))return b.output(text);
                return b.output(core(c,a,b,text,locale));
            }catch(UnsupportedOperationException e){
                throw new Failure("В тексте есть неизвестные модели символы. Проверьте язык и письменность.");
            }catch(Inference48.Unreliable e){
                throw new Failure("Не удалось получить надёжный перевод. Проверьте язык, отрицания, числа и единицы измерения. Попробуйте переформулировать текст.");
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
