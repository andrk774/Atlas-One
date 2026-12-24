package ru.kadr;

import android.graphics.*;
import android.widget.*;
import android.view.*;
import java.io.*;
import org.json.*;
import static ru.kadr.Montage.*;
import static ru.kadr.Folio.*;

/** Three timeline rows share a time origin. Tapping an item opens its controls. */
final class MoviePanel {
    final Creative a;
    final Folio f;
    MoviePanel(Creative activity){a=activity;f=a.project;}
    void show(){
        a.primary("＋   Видео из галереи",()->a.pick(Creative.CLIP));
        int n=f.clips().length();
        if(n==0){
            a.body.addView(a.label("Добавьте основной ролик. Затем наложите второе видео или звук из файла. Изменения сохраняются в проекте отдельно от оригиналов.",16,a.white));return;
        }
        a.strip(new String[]{"▶ Просмотр","Переходы","Громкость","Формат"},i->{
            if(i==0)a.produce("mp4",true);
            if(i==1)a.menu("Между клипами",TRANSITIONS,k->a.change(TRANSITIONS[k],()->set(f.doc,"transition",k)));
            if(i==2)a.sliders("Громкость дорожек",new String[]{"Видео, %","Аудиофайл, %"},new int[][]{
                {0,150,f.doc.optInt("volume")},{0,150,f.doc.optInt("mix")}},
                v->a.change("Громкость",()->{set(f.doc,"volume",v[0]);set(f.doc,"mix",v[1]);}));
            if(i==3)a.menu("Формат кадра",RATIOS,k->a.change("Формат",()->set(f.doc,"ratio",k)));
        });
        a.body.addView(a.label(RATIOS[f.doc.optInt("ratio")]+"   /   30 к/с   /   "+TRANSITIONS[f.doc.optInt("transition")],14,a.dim));
        HorizontalScrollView scroll=new HorizontalScrollView(a);LinearLayout timeline=a.box(false);scroll.addView(timeline);
        LinearLayout clips=a.box(true);timeline.addView(clips);
        int width=0;
        double span=duration(f);
        double scale=Math.min(40,1600/span);
        for(int k=0;k<n;k++){
            int index=k;
            JSONObject c=f.clips().optJSONObject(k);
            int px=a.dp(Math.max(82,(int)(length(c)*scale)));
            TextView block=a.action("V"+(k+1)+"\n"+time(length(c))+" с",true,()->cut(index));
            block.setBackground(a.fill(0xffa7c7ff,10));block.setTextColor(0xff132941);
            clips.addView(block,px,-2);a.space(clips,3);width+=px+a.dp(3);
        }
        for(int track=1;track<=2;track++){
            boolean pip=track==1;String key=pip?"pip":"audio";
            boolean added=f.doc.has(key);int ms=f.doc.optInt(key+"At");
            TextView bar=a.action((pip?"V2  ·  Наложение":"A1  ·  Звук")+(added?"   /   "+time(ms/1000d)+" с":"   ＋"),false,()->overlay(pip));
            bar.setTextColor(pip?0xff242039:0xff0c3734);
            bar.setBackground(a.fill(pip?0xffd8beff:0xff97e2c6,10));bar.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            int offset=(int)(width*Math.min(.94,ms/1000d/span));
            LinearLayout row=a.box(true);a.space(row,0);row.setPadding(offset,a.dp(4),0,0);
            row.addView(bar,Math.max(a.dp(275),width-offset),-2);timeline.addView(row);
        }
        a.body.addView(scroll);a.space(a.body,10);
        a.line("Второе видео","Картинка в картинке без звука",()->overlay(true));
        a.line("Звук из файла","Дополнительная дорожка",()->overlay(false));
        for(int k=0;k<n;k++){
            JSONObject c=f.clips().optJSONObject(k);int index=k;
            a.line("Клип "+(k+1)+"   ·   "+c.optInt("speed")+"%   ·   "+FILTERS[c.optInt("effect")],
                time(c.optInt("start")/1000d)+" – "+time(c.optInt("end")/1000d)+" с",()->cut(index));
        }
    }
    void overlay(boolean pip){
        String key=pip?"pip":"audio";
        Runnable add=()->a.pick(pip?Creative.PIP:Creative.AUDIO);
        if(!f.doc.has(key)){add.run();return;}
        a.menu(pip?"Второе видео":"Звук",pip?new String[]{"Заменить","Начало","Убрать","Расположение"}:
            new String[]{"Заменить","Начало","Убрать"},i->{
            if(i==0)add.run();
            if(i==1)a.sliders("На шкале времени",new String[]{"Начало, мс"},new int[][]{
                {0,(int)(duration(f)*1000)-1,f.doc.optInt(key+"At")}},v->a.change("Начало дорожки",()->set(f.doc,key+"At",v[0])));
            if(i==2)a.change("Дорожка убрана",()->{f.doc.remove(key);f.doc.remove(key+"At");});
            if(i==3)a.menu("Угол",new String[]{"Справа вверху","Слева вверху","Слева внизу","Справа внизу"},
                n->a.change("Расположение",()->set(f.doc,"corner",n)));
        });
    }
    void cut(int index){
        JSONObject c=f.clips().optJSONObject(index);
        a.menu("Клип "+(index+1),new String[]{"Обрезать","Скорость","Эффект","Влево","Вправо","Убрать клип"},i->{
            if(i==0)a.sliders("Обрезка",new String[]{"Начало, мс","Конец, мс"},new int[][]{
                {0,c.optInt("duration")-200,c.optInt("start")},{200,c.optInt("duration"),c.optInt("end")}},
                v->a.change("Обрезка",()->{
                    if(v[1]-v[0]<200)throw new IOException("Оставьте не менее 200 мс");
                    set(c,"start",v[0]);set(c,"end",v[1]);
                }));
            if(i==1)a.menu("Скорость",new String[]{"0,5×","0,75×","1×","1,25×","1,5×","2×"},
                n->a.change("Скорость",()->set(c,"speed",SPEEDS[n])));
            if(i==2)a.menu("Обработка",FILTERS,n->a.change(FILTERS[n],()->set(c,"effect",n)));
            if(i==3||i==4)a.change("Порядок клипов",()->{
                int target=index+(i==3?-1:1);
                if(target<0||target>=f.clips().length())throw new IOException("Край дорожки");
                f.clips().put(index,f.clips().get(target));f.clips().put(target,c);
            });
            if(i==5)a.change("Убран клип",()->f.clips().remove(index));
        });
    }
}
