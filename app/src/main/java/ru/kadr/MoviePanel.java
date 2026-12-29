package ru.kadr;

import org.json.*;
import java.io.*;
import java.util.*;
import static ru.kadr.Folio.*;
import static ru.kadr.Montage.*;
import static ru.kadr.CutPlan.*;

final class MoviePanel {
    final Creative a;
    final Folio f;
    final JSONObject d;
    CutPreview stage;
    MoviePanel(Creative owner){a=owner;f=a.project;d=f.doc;}

    void show(){
        if(f.clips().length()==0){
            a.primary("＋   Видео из галереи",()->a.pick(Creative.CLIP));
            a.line("Собрать из фотографий","Выберите сразу несколько снимков",()->a.pick(Creative.STILLS));
            a.line("Пример «Дорога в горах»","Три сцены, зум, переходы и титры  ·  6,6 с",
                ()->a.change("Учебный монтаж",()->CutExtras.sample(f)));
            a.body.addView(a.label("Оригиналы остаются в галерее. Копии и история правок хранятся на этом устройстве.",14,a.dim));
            return;
        }
        stage=new CutPreview(a);stage.show();
        a.strip(new String[]{"Клип  ▾","Разрезать","＋ Видео","＋ Фото","Текст","Звук","Переход"},i->{
            int k=stage.selected;
            switch(i){
                case 0:cut(k);break;
                case 1:a.change("Разрез",()->split(f,k,a.cursor-start(f,k)));break;
                case 2:a.pick(Creative.CLIP);break;
                case 3:a.pick(Creative.STILLS);break;
                case 4:captions();break;
                case 5:audio();break;
                case 6:transition(k);break;
            }
        });
        int[] sz=size(f);
        a.line("Формат и качество",RATIOS[d.optInt("ratio")]+"   ·   "+sz[0]+" × "+sz[1]+"   ·   "+d.optInt("rate",30)+" к/с",this::format);
        a.line("V1   Основная дорожка","Порядок, скорость, цвет и движение",this::clips);
        a.line("V2   Наложение",d.has("pip")?"С "+CutPreview.clock(d.optInt("pipAt"))+"   ·   "+KEY[d.optInt("key")]:"Видео, наклейка и хромакей",this::overlay);
        a.line("A1   Звук",d.has("audio")?"С "+CutPreview.clock(d.optInt("audioAt"))+"   ·   микс "+d.optInt("mix",65)+"%":"Файл, озвучка, микшер и шумоподавление",this::audio);
        a.line("T1   Текст и субтитры","Подписей "+titles(f).length()+"   ·   "+(d.optBoolean("burn",true)?"видны в видео":"отдельно в SRT"),this::captions);
        a.line("Позиция указателя","Перейти к точному времени в миллисекундах",()->a.ask("Позиция, мс",""+a.cursor,value->{
            try{stage.move(Integer.parseInt(value));a.scroll.smoothScrollTo(0,0);}
            catch(NumberFormatException bad){a.toast("Введите целое число миллисекунд");}
        }));
        if(titles(f).length()>0||d.has("audio")||d.has("pip"))
            a.line("Вместить в ролик","Укоротить выходящие за границы титры и сдвинуть поздние дорожки",()->
                a.confirm("Подогнать дорожки?","Титры, начинающиеся за пределами видео, будут убраны. Действие можно отменить.",
                "Подогнать",()->a.change("Подгонка",()->fitTracks(f))));
        a.line("Автомонтаж","Под акценты звука или по длительности",this::automatic);
        a.line("Переходы","Выбрать один для всех склеек",this::allTransitions);
    }
    void option(JSONObject o,String key,String title,String[] choices){
        a.menu(title,choices,i->a.change(title+" · "+choices[i],()->set(o,key,i)));
    }
    void numbers(JSONObject o,String key,String title,int[] values,String unit){
        String[] labels=new String[values.length];
        for(int i=0;i<labels.length;i++)labels[i]=values[i]+unit;
        a.menu(title,labels,i->a.change(title+" · "+labels[i],()->set(o,key,values[i])));
    }
    void fields(JSONObject o,String title,String[] names,String[] keys,int[][] ranges){
        a.sliders(title,names,ranges,v->a.change(title,()->{
            for(int i=0;i<keys.length;i++)set(o,keys[i],v[i]);
        }));
    }
    void toggle(JSONObject o,String key,String name,boolean def){
        a.change(name,()->set(o,key,!o.optBoolean(key,def)));
    }
    String mark(boolean yes){return yes?"  ✓":"";}
    void format(){
        a.menu("Настройки видео",new String[]{"Пропорции · "+RATIOS[d.optInt("ratio")],
            "Качество · "+EXPORT[d.optInt("quality",1)],"Частота · "+d.optInt("rate",30)+" к/с","Сохранить MP4"},i->{
            if(i==0)option(d,"ratio","Пропорции",RATIOS);
            if(i==1)option(d,"quality","Качество",EXPORT);
            if(i==2)numbers(d,"rate","Частота",FPS," к/с");
            if(i==3)a.produce("mp4",false);
        });
    }
    void clips(){
        String[] rows=new String[f.clips().length()];
        for(int i=0;i<rows.length;i++){
            JSONObject c=f.clips().optJSONObject(i);
            rows[i]=(i+1)+"  ·  "+(c.optBoolean("still")?"Фото":"Видео")+"  ·  "+time(length(c))+" с  ·  "+c.optInt("speed",100)+"%";
        }
        a.menu("Выберите фрагмент",rows,i->{stage.move(start(f,i));cut(i);});
    }
    void allTransitions(){
        a.menu("Для всех склеек",TRANSITIONS,i->a.change(TRANSITIONS[i],()->{
            set(d,"transition",i);
            for(int k=0;k<f.clips().length();k++)f.clips().getJSONObject(k).remove("in");
        }));
    }
    void transition(int i){
        if(f.clips().length()<2){a.toast("Добавьте второй клип");return;}
        int k=Math.max(1,i);
        option(f.clips().optJSONObject(k),"in","Между "+k+" и "+(k+1),TRANSITIONS);
    }
    void cut(int k){
        JSONObject c=f.clips().optJSONObject(k);
        boolean photo=c.optBoolean("still");
        ArrayList<String> tools=new ArrayList<>(Arrays.asList(photo?"Длительность":"Обрезка","Кадр и поворот",
            "Фильтр · "+FILTERS[c.optInt("effect")],"Цвет","Ключевые кадры зума","Переход","Копировать","Переместить","Убрать"));
        if(!photo)Collections.addAll(tools,"Скорость · "+c.optInt("speed",100)+"%","Скорость по участкам","Стоп-кадр на 2 с",
            "Обратный ход"+mark(c.optBoolean("reverse")),"Стабилизация"+mark(c.optBoolean("steady")),"Громкость и затухание");
        a.menu("Клип "+(k+1)+"  ·  "+time(length(c))+" с",tools.toArray(new String[0]),i->{
            switch(i){
                case 0:trim(c);break;
                case 1:frameMenu(c);break;
                case 2:option(c,"effect","Фильтр",FILTERS);break;
                case 3:fields(c,"Цвет",new String[]{"Яркость","Контраст","Насыщенность"},new String[]{"light","contrast","sat"},
                    new int[][]{{-80,80,c.optInt("light")},{0,200,c.optInt("contrast",100)},{0,200,c.optInt("sat",100)}});break;
                case 4:fields(c,"Зум и центр кадра",new String[]{"В начале, %","В конце, %","По горизонтали, %","По вертикали, %"},
                    new String[]{"z0","z1","panX","panY"},new int[][]{{100,300,c.optInt("z0",100)},{100,300,c.optInt("z1",100)},
                    {0,100,c.optInt("panX",50)},{0,100,c.optInt("panY",50)}});break;
                case 5:transition(k);break;
                case 6:a.change("Копия",()->{replace(f,k,c,copy(c));a.cursor=start(f,k+1);});break;
                case 7:move(k);break;
                case 8:a.confirm("Убрать клип?","Вернуть его можно через историю проекта.","Убрать",()->a.change("Убран клип",()->replace(f,k)));break;
                case 9:numbers(c,"speed","Скорость",SPEEDS,"%");break;
                case 10:a.sliders("Три равные части исходника",new String[]{"Начало, %","Середина, %","Конец, %"},
                    new int[][]{{25,400,100},{25,400,50},{25,400,150}},v->a.change("Скорость по участкам",()->{ramp(f,k,v);a.cursor=start(f,k);}));break;
                case 11:a.change("Стоп-кадр",()->{freeze(f,k,a.cursor-start(f,k));a.cursor=start(f,k+1);});break;
                case 12:if(c.optInt("end")-c.optInt("start")>8000){a.toast("Для реверса оставьте до 8 с исходника");return;}
                    toggle(c,"reverse","Обратный ход",false);break;
                case 13:toggle(c,"steady","Стабилизация",false);break;
                case 14:if(!c.optBoolean("sound")){a.toast("У клипа нет звука");return;}
                    fields(c,"Звук клипа",new String[]{"Громкость, %","Нарастание, мс","Затухание, мс"},new String[]{"gain","inFade","outFade"},
                        new int[][]{{0,200,c.optInt("gain",100)},{0,5000,c.optInt("inFade")},{0,5000,c.optInt("outFade")}});break;
            }
        });
    }
    void frameMenu(JSONObject c){
        a.menu("Кадр",new String[]{FILL[c.optInt("fill")]+"  ▾","Повернуть на 90°","Отразить"+mark(c.optBoolean("mirror"))},i->{
            if(i==0)option(c,"fill","Заполнение кадра",FILL);
            if(i==1)a.change("Поворот",()->set(c,"turn",(c.optInt("turn")+1)%4));
            if(i==2)toggle(c,"mirror","Отражение",false);
        });
    }
    void trim(JSONObject c){
        if(c.optBoolean("still")){
            a.sliders("Время на экране",new String[]{"Длительность, мс"},new int[][]{{200,30000,c.optInt("end")-c.optInt("start")}},
                v->a.change("Длительность",()->{set(c,"start",0);set(c,"duration",v[0]);set(c,"end",v[0]);}));return;
        }
        int end=c.optInt("duration");
        a.sliders("Обрезка",new String[]{"Начало, мс","Конец, мс"},new int[][]{{0,end-200,c.optInt("start")},{200,end,c.optInt("end")}},
            v->a.change("Границы клипа",()->{
                if(v[1]-v[0]<200)throw new IOException("Оставьте хотя бы 0,2 с");
                if(c.optBoolean("reverse")&&v[1]-v[0]>8000)throw new IOException("Отключите реверс или оставьте до 8 с");
                set(c,"start",v[0]);set(c,"end",v[1]);
            }));
    }
    void move(int k){
        String[] slots=new String[f.clips().length()];
        for(int i=0;i<slots.length;i++)slots[i]="Позиция "+(i+1)+mark(k==i);
        a.menu("Переместить клип",slots,i->{if(i!=k)a.change("Порядок",()->{
            JSONArray list=f.clips();Object clip=list.remove(k);
            for(int j=list.length();j>i;j--)list.put(j,list.get(j-1));
            list.put(i,clip);a.cursor=start(f,i);
        });});
    }
    static void fitTracks(Folio f)throws Exception{
        int end=ms(f);
        if(end<=0)throw new IOException("Добавьте клип");
        JSONArray t=titles(f);
        for(int j=t.length()-1;j>=0;j--){
            JSONObject cue=t.getJSONObject(j);
            if(cue.optInt("at")>=end)t.remove(j);
            else if(cue.optInt("to")>end)set(cue,"to",end);
        }
        for(String key:new String[]{"audio","pip"})if(f.doc.has(key)&&f.doc.optInt(key+"At")>=end)
            set(f.doc,key+"At",Math.max(0,end-1000));
    }
    void chooseOverlay(){
        a.menu("Наложение",new String[]{"Видео без звука","Наклейка из изображения"},i->a.pick(i==0?Creative.PIP:Creative.STICKER));
    }
    void overlay(){
        if(!d.has("pip")){chooseOverlay();return;}
        a.menu(d.optBoolean("pipStill")?"Наклейка":"Второе видео без звука",new String[]{"Позиция и длина","Размер и прозрачность","Угол","Хромакей · "+KEY[d.optInt("key")],
                "Чувствительность","Заменить","Убрать"},i->{
            int span=d.optInt("pipDuration",Math.max(100,Math.min(ms(f),7200000)));
            if(i==0)fields(d,"Наложение",new String[]{"Начало в ролике, мс","Длина, мс"},new String[]{"pipAt","pipLength"},
                new int[][]{{0,ms(f)-1,d.optInt("pipAt")},{100,span,d.optInt("pipLength",span)}});
            if(i==1)fields(d,"Наложение",new String[]{"Размер, %","Непрозрачность, %"},new String[]{"pipSize","opacity"},
                new int[][]{{10,100,d.optInt("pipSize",33)},{0,100,d.optInt("opacity",100)}});
            if(i==2)option(d,"corner","Угол",new String[]{"Справа вверху","Слева вверху","Слева внизу","Справа внизу"});
            if(i==3)option(d,"key","Убрать цвет",KEY);
            if(i==4)fields(d,"Хромакей",new String[]{"Чувствительность, %"},new String[]{"keyStrength"},new int[][]{{1,80,d.optInt("keyStrength",21)}});
            if(i==5)chooseOverlay();
            if(i==6)a.change("Без наложения",()->{d.remove("pip");d.remove("pipAt");d.remove("pipLength");d.remove("pipDuration");d.remove("pipStill");});
        });
    }
    void audio(){
        boolean extra=d.has("audio");
        String[] tools={"Аудиофайл","Взять звук из видео","Микшер","Очистка речи V1"+mark(d.optBoolean("clean")),
            "Озвучить текст","Начало и затухание A1","Убрать A1"};
        a.menu("Звук",Arrays.copyOf(tools,extra?7:5),i->{
            if(i==0)a.pick(Creative.AUDIO);
            if(i==1)a.pick(Creative.SOUND_VIDEO);
            if(i==2)fields(d,"Микшер",new String[]{"Клипы, %","Дорожка A1, %"},new String[]{"volume","mix"},
                new int[][]{{0,150,d.optInt("volume",100)},{0,150,d.optInt("mix",65)}});
            if(i==3)toggle(d,"clean","Очистка речи",false);
            if(i==4)voice("",a.cursor);
            if(i==5)fields(d,"Дорожка A1",new String[]{"Начало в ролике, мс","Пропустить в файле, мс","Нарастание и спад, мс"},
                new String[]{"audioAt","audioTrim","musicFade"},new int[][]{{0,ms(f)-1,d.optInt("audioAt")},
                    {0,d.optInt("audioDuration",Math.max(1,Math.min(ms(f),7200000)))-1,d.optInt("audioTrim")},{0,5000,d.optInt("musicFade")}});
            if(i==6)a.change("Без A1",()->{d.remove("audio");d.remove("audioAt");d.remove("audioDuration");d.remove("audioTrim");});
        });
    }
    void voice(String text,int when){
        a.ask("Озвучить на дорожке A1",text,s->a.menu("Язык системного голоса",new String[]{"Русский","Английский","Язык телефона"},i->{
            String lang=i==0?"ru":i==1?"en":Locale.getDefault().getLanguage();
            a.confirm("Озвучить текст?","Текст получит выбранный в Android синтезатор речи. Используется голос без требования сети. Запись на A1 начнётся с "+CutPreview.clock(when)+
                (d.has("audio")?" и заменит текущую дорожку.":"."),"Озвучить",()->
                a.change("Озвучка",()->CutVoice.create(a,f,s,lang,when)));
        }));
    }
    void captions(){
        JSONArray list=titles(f);
        String[] rows=new String[4+list.length()];
        rows[0]="＋ Подпись на указателе";rows[1]="Импорт SRT";rows[2]="Сохранить SRT";rows[3]="Показывать в видео"+mark(d.optBoolean("burn",true));
        for(int j=0;j<list.length();j++){
            JSONObject c=list.optJSONObject(j);
            rows[j+4]=CutPreview.clock(c.optInt("at"))+"   "+c.optString("text")+(c.optInt("to")>ms(f)?"  ⚠ вне ролика":"");
        }
        a.menu("Текст и субтитры",rows,i->{
            if(i==0)a.ask("Новая подпись","",s->a.change("Подпись",()->addTitle(f,title(s,a.cursor,Math.min(ms(f),a.cursor+2000)))));
            if(i==1)a.pick(Creative.CAPTIONS);
            if(i==2)a.produce("srt",false);
            if(i==3)toggle(d,"burn","Титры в видео",true);
            if(i>=4)cue(i-4);
        });
    }
    void cue(int k){
        JSONObject c=titles(f).optJSONObject(k);
        stage.move(c.optInt("at"));
        a.menu("Подпись "+(k+1),new String[]{"Изменить текст","Время","Цвет и фон","Шрифт","Высота и размер","Убрать","Озвучить на A1"},i->{
            if(i==0)a.ask("Подпись",c.optString("text"),s->a.change("Текст",()->set(c,"text",s)));
            if(i==1)a.sliders("Время подписи",new String[]{"Начало, мс","Конец, мс"},new int[][]{{0,ms(f)-1,c.optInt("at")},{1,ms(f),c.optInt("to")}},
                v->a.change("Время подписи",()->{if(v[1]<=v[0])throw new IOException("Конец должен быть позже начала");set(c,"at",v[0]);set(c,"to",v[1]);}));
            if(i==2)option(c,"style","Оформление",STYLES);
            if(i==3)option(c,"font","Шрифт",new String[]{"Гротеск","С засечками","Моноширинный"});
            if(i==4)fields(c,"Оформление",new String[]{"Сверху вниз, %","Размер, %"},new String[]{"y","size"},
                new int[][]{{0,100,c.optInt("y",82)},{3,13,c.optInt("size",6)}});
            if(i==5)a.change("Убрана подпись",()->titles(f).remove(k));
            if(i==6)voice(c.optString("text"),a.cursor);
        });
    }
    void automatic(){
        String[] modes={"По 1 секунде","По 2 секунды","По 3 секунды","Акценты A1 · около 1 с","Акценты A1 · около 2 с"};
        a.menu("Автомонтаж",Arrays.copyOf(modes,d.has("audio")?5:3),i->
            a.confirm("Изменить длительности?","Склейки станут прямыми. После сокращения ролика проверьте титры и наложения. Правки можно отменить.",
                "Собрать",()->a.change("Автомонтаж",()->{
                    CutExtras.auto(f,(i%3+1)*1000,i>=3?CutExtras.analyse(f,a.getCacheDir()):null);
                    a.cursor=0;
                })));
    }
}
