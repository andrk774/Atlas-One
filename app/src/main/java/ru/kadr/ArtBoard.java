package ru.kadr;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;
import static ru.kadr.Folio.*;
import static ru.kadr.CanvasLab.*;

final class ArtBoard extends View {
    final Creative a;
    final Folio f;
    Bitmap bitmap;
    final RectF area=new RectF();
    final ArrayList<float[]> points=new ArrayList<>();
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final int[] swatches={0xff141629,0xffffffff,0xffe94057,0xfffd863d,0xffffcc36,0xff188975,0xff126de5,0xff854de6,0xfff1599e};
    ArtBoard(Creative owner,Bitmap b){
        super(owner);a=owner;f=a.project;bitmap=b;resize();
        setContentDescription("Холст. "+BRUSHES[a.tool]+". Активный слой "+f.layer().optString("name"));
    }
    void resize(){
        int h=getResources().getDisplayMetrics().heightPixels;
        setLayoutParams(new LinearLayout.LayoutParams(-1,Math.max(a.dp(206),Math.min(a.dp(480),(int)(h*.38)))));
    }
    @Override protected void onDraw(Canvas c){
        int w=getWidth(),h=getHeight();
        float k=Math.min((float)w/f.w(),(float)h/f.h());
        float x=(w-k*f.w())/2,y=(h-k*f.h())/2;
        area.set(x,y,w-x,h-y);p.setColor(a.card);
        c.drawRoundRect(0,0,w,h,a.dp(12),a.dp(12),p);
        c.save();c.clipRect(area);
        int step=a.dp(12);
        for(int j=0;j<h;j+=step)for(int i=0;i<w;i+=step){
            p.setColor(((j+i)/step%2)==0?0xffdae0e8:0xfff1f4f9);
            c.drawRect(i,j,i+step,j+step,p);
        }
        c.translate(x,y);c.scale(k,k);
        if(bitmap!=null)c.drawBitmap(bitmap,null,new Rect(0,0,f.w(),f.h()),p);
        if(!points.isEmpty()){
            Paint path=new Paint(Paint.ANTI_ALIAS_FLAG);
            float[] prev=points.get(0);
            if(a.tool==5){
                float[] end=points.get(points.size()-1);
                path.setColor(0xff3885ff);path.setStrokeWidth(4/k);
                c.drawLine(prev[0],prev[1],end[0],end[1],path);
            }else for(float[] point:points){
                stroke(c,path,a.tool==3?0:a.tool,a.tool==3?0xffbababa:a.ink,a.brush,prev,point);prev=point;
            }
        }
        c.restore();
    }
    @Override public boolean performClick(){super.performClick();return true;}
    void sample(float x,float y,float pressure,boolean stylus){
        float k=f.w()/area.width();
        points.add(new float[]{Math.max(0,Math.min(f.w()-1,(x-area.left)*k)),
            Math.max(0,Math.min(f.h()-1,(y-area.top)*k)),stylus?Math.max(.12f,Math.min(1.5f,pressure)):1f});
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(a.busy||bitmap==null||area.isEmpty())return false;
        int what=event.getActionMasked();
        if(what==MotionEvent.ACTION_DOWN){
            if(!area.contains(event.getX(),event.getY()))return false;
            points.clear();getParent().requestDisallowInterceptTouchEvent(true);
        }
        if(what==MotionEvent.ACTION_CANCEL||event.getPointerCount()>1){
            points.clear();getParent().requestDisallowInterceptTouchEvent(false);invalidate();return true;
        }
        if(what!=MotionEvent.ACTION_DOWN&&points.isEmpty())return true;
        boolean pen=event.getToolType(0)==MotionEvent.TOOL_TYPE_STYLUS;
        if(points.size()<12000){
            for(int i=0;i<event.getHistorySize();i++)sample(event.getHistoricalX(i),event.getHistoricalY(i),event.getHistoricalPressure(i),pen);
            sample(event.getX(),event.getY(),event.getPressure(),pen);
        }
        if(what==MotionEvent.ACTION_UP){
            performClick();getParent().requestDisallowInterceptTouchEvent(false);
            ArrayList<float[]> path=new ArrayList<>(points);points.clear();
            float[] at=path.get(0);
            if(a.tool==8){
                a.ink=bitmap.getPixel((int)at[0],(int)at[1])|0xff000000;a.tool=0;rebuild();
            }else if(f.layer().has("slot")&&!f.layer().has("src")&&a.tool==5)a.pick(Creative.LAYER_OPEN);
            else a.onStroke(path);
        }
        invalidate();return true;
    }
    void rebuild(){a.savedScroll=a.scroll.getScrollY();a.editor(bitmap);}
    void show(){
        a.body.addView(this);
        a.space(a.body,6);
        if(f.kind()==ANIM)frames();
        if(f.kind()==PHOTO)photo();
        else if(f.kind()!=ANIM)a.strip(new String[]{"В видео","Отразить слой"},i->{
            if(i==0)a.photoMovie();
            else a.change("Отражение",()->set(f.layer(),"flip",!f.layer().optBoolean("flip")));
        });
        if(f.kind()==DESIGN)design();
        a.strip(new String[]{BRUSHES[a.tool]+"  ▾",a.brush+" px","Слои · "+f.layers().length(),"+ Фото","+ Текст","Размер и поворот","Фон"},i->{
            if(i==0)a.menu("Инструмент",BRUSHES,n->{a.tool=n;rebuild();});
            if(i==1)a.sliders("Кисть и заливка",new String[]{"Размер, пикс.","Допуск цвета"},new int[][]{{1,140,a.brush},{0,170,a.tolerance}},
                v->{a.brush=v[0];a.tolerance=v[1];rebuild();});
            if(i==2)layersMenu();
            if(i==3)a.pick(Creative.LAYER_OPEN);
            if(i==4){
                if(f.layer().has("text"))a.menu("Текст",new String[]{"Новая надпись","Изменить текст слоя"},n->text(n==1));
                else text(false);
            }
            if(i==5)transform();
            if(i==6)a.menu("Фон холста",new String[]{"Прозрачный","Белый","Чёрный","Выбранный цвет"},n->
                a.change("Фон",()->set(f.doc,"paper",new int[]{0,Color.WHITE,Color.BLACK,a.ink}[n])));
        });
        LinearLayout colors=a.box(true);
        for(int ink:swatches){
            TextView chip=a.label(ink==a.ink?"●":"",16,ru.atlas.one.OnePalette.foreground(ink));
            chip.setGravity(Gravity.CENTER);chip.setContentDescription(String.format(Locale.ROOT,"Цвет #%06X",ink&0xffffff));
            chip.setBackground(a.fill(ink,20));chip.setFocusable(true);chip.setOnClickListener(v->{a.ink=ink;rebuild();});
            a.space(colors,3);colors.addView(chip,new LinearLayout.LayoutParams(0,a.dp(36),1));
        }
        a.body.addView(colors);a.space(a.body,6);
        a.line("Слой "+(f.selected()+1)+"  ·  "+f.layer().optString("name")+(f.layer().optBoolean("hidden")?"  ·  скрыт":""),
            "Выбрать, изменить порядок или прозрачность",this::layersMenu);
        a.line(String.format(Locale.ROOT,"Свой цвет   #%06X",a.ink&0xffffff),"Палитра RGB",()->a.sliders("Цвет кисти",new String[]{"Красный","Зелёный","Синий"},
            new int[][]{{0,255,Color.red(a.ink)},{0,255,Color.green(a.ink)},{0,255,Color.blue(a.ink)}},v->{a.ink=Color.rgb(v[0],v[1],v[2]);rebuild();}));
        if(f.kind()==DESIGN)a.body.addView(a.label("Для вставки фотографии нажмите «Элементы» и выберите нужную ячейку. Для перемещения перетащите выбранный слой.",13,a.dim));
        a.body.addView(a.label("Рисуйте пальцем или стилусом. Рисование на тексте или макете превращает выбранный слой в растровый. Жест можно отменить.",13,a.dim));
    }
    void layersMenu(){
        List<String> list=new ArrayList<>(Arrays.asList("+ Новый слой","Копия слоя","Выше","Ниже",
            f.layer().optBoolean("hidden")?"Показать":"Скрыть","Размер и поворот","Переименовать","Удалить слой"));
        int count=f.layers().length();
        for(int i=count-1;i>=0;i--)list.add((f.selected()==i?"✓  ":"")+(i+1)+"   "+f.layers().optJSONObject(i).optString("name"));
        a.menu("Слои снизу вверх · "+count,list.toArray(new String[0]),n->{
            int i=f.selected();
            if(n>=8){set(f.frame(),"selected",count-1-(n-8));rebuild();return;}
            if(n==5){transform();return;}
            if(n==6){a.ask("Название слоя",f.layer().optString("name"),s->a.change("Название слоя",()->set(f.layer(),"name",s)));return;}
            a.change(list.get(n),()->{
                if(n==0)f.add(obj("name","Слой "+(count+1)));
                if(n==1)f.add(Folio.copy(f.layer()));
                if(n==2||n==3){
                    int other=n==2?i+1:i-1;
                    if(other<0||other>=count)throw new IOException("Достигнута граница");
                    JSONObject l=f.layer();f.layers().put(i,f.layers().get(other));f.layers().put(other,l);
                    set(f.frame(),"selected",other);
                }
                if(n==4)set(f.layer(),"hidden",!f.layer().optBoolean("hidden"));
                if(n==7){
                    f.layers().remove(i);set(f.frame(),"selected",Math.max(0,i-1));
                    if(f.layers().length()==0)f.add(obj("name","Слой 1"));
                }
            });
        });
    }
    void transform(){
        JSONObject l=f.layer();
        a.sliders("Положение слоя",new String[]{"По горизонтали, %","По вертикали, %","Размер, %","Поворот, °","Непрозрачность, %"},
            new int[][]{{-100,100,l.optInt("x")},{-100,100,l.optInt("y")},{5,300,l.optInt("scale",100)},
                {-180,180,l.optInt("angle")%360},{0,100,l.optInt("alpha",100)}},
            v->a.change("Положение слоя",()->{
                String[] keys={"x","y","scale","angle","alpha"};for(int i=0;i<keys.length;i++)set(l,keys[i],v[i]);
            }));
    }
    void text(boolean edit){
        a.ask("Текст на холсте",edit?f.layer().optString("text"):"",s->{
            a.tool=5;
            a.change("Надпись",()->{
                if(edit)set(f.layer(),"text",s);
                else f.add(title(s,a.ink,0,12));
            });
        });
    }
    void design(){
        a.strip(new String[]{"Элементы","Текст","Цвет элемента","Добавить круг","Сменить макет"},n->{
            if(n==0){
                String[] labels=new String[f.layers().length()];
                for(int i=0;i<labels.length;i++)labels[i]=f.layers().optJSONObject(i).optString("name");
                a.menu("Элемент макета",labels,i->{
                    set(f.frame(),"selected",i);rebuild();if(f.layer().has("slot"))a.pick(Creative.LAYER_OPEN);
                });
            }
            if(n==1)text(f.layer().has("text"));
            if(n==2){
                if(!f.layer().has("text")&&!f.layer().has("circle")){a.toast("Выберите текст или круг");return;}
                a.change("Цвет",()->set(f.layer(),"color",a.ink));
            }
            if(n==3)a.change("Круг",()->f.add(obj("name","Круг","circle",true,"color",a.ink,"scale",35)));
            if(n==4)a.menu("Макет",TEMPLATES,i->a.change(TEMPLATES[i],()->template(f,i)));
        });
    }
    void photo(){
        JSONObject l=f.layer();
        a.strip(new String[]{"Коррекция","Фильтры","Ретушь","Убрать фон","Обрезать","Повернуть"},i->{
            if(i==0)a.sliders("Цвет слоя",new String[]{"Яркость","Контраст, %","Насыщенность, %"},new int[][]{
                {-100,100,l.optInt("light")},{0,200,l.optInt("contrast",100)},{0,220,l.optInt("sat",100)}},
                v->a.change("Коррекция",()->{set(l,"light",v[0]);set(l,"contrast",v[1]);set(l,"sat",v[2]);}));
            if(i==1)a.menu("Фильтр",FILTERS,n->a.change(FILTERS[n],()->set(l,"filter",n)));
            if(i==2||i==3){a.tool=i==2?6:7;rebuild();a.toast(i==2?"Проведите по участку для смягчения":"Коснитесь фона. Допуск цвета регулируется в размере кисти.");}
            if(i==4)a.menu("Обрезка по центру · объединит слои",new String[]{"1 × 1","16 × 9","9 × 16","4 × 3"},n->a.change("Кадрирование",
                ()->crop(f,new int[]{1,16,9,4}[n],new int[]{1,9,16,3}[n],false)));
            if(i==5)a.change("Поворот холста",()->crop(f,1,1,true));
        });
        a.strip(new String[]{"Автосвет","Баланс","Отразить","В видео","Сброс цвета"},i->{
            if(i==0)a.change("Автосвет",()->CutExtras.autoLight(f));
            if(i==1)a.sliders("Баланс белого",new String[]{"Температура","Оттенок"},new int[][]{
                {-100,100,l.optInt("warm")},{-100,100,l.optInt("tone")}},
                v->a.change("Баланс",()->{set(l,"warm",v[0]);set(l,"tone",v[1]);}));
            if(i==2)a.change("Отражение",()->set(l,"flip",!l.optBoolean("flip")));
            if(i==3)a.photoMovie();
            if(i==4)a.change("Сброс цвета",()->{
                for(String key:new String[]{"light","contrast","filter","sat","warm","tone"})l.remove(key);
            });
        });
    }
    void frames(){
        int pos=f.doc.optInt("frame"),total=f.frames().length();
        a.strip(new String[]{"Кадр "+(pos+1)+" / "+total,"+ Копия","+ Пустой","Ключи","▶ MP4",f.doc.optInt("fps")+" к/с","Удалить кадр"},i->{
            if(i==0){
                String[] labels=new String[total];for(int n=0;n<total;n++)labels[n]=(n==pos?"✓  ":"")+"Кадр "+(n+1);
                a.menu("Кадры",labels,n->{set(f.doc,"frame",n);a.refresh();});
            }
            if(i==1||i==2)a.change("Новый кадр",()->{
                if(total>=MAX_FRAMES)throw new IOException("Максимум 90 кадров");
                JSONArray frames=new JSONArray();
                for(int n=0;n<total;n++){
                    frames.put(f.frames().get(n));if(n==pos)frames.put(i==1?Folio.copy(f.frame()):blank());
                }
                set(f.doc,"frames",frames);set(f.doc,"frame",pos+1);
            });
            if(i==3)a.sliders("Движение до ключевого кадра",new String[]{"Кадров до цели","Сдвиг X, %","Сдвиг Y, %","Поворот, °"},
                new int[][]{{1,36,8},{-100,100,30},{-100,100,0},{-360,360,0}},
                v->a.change("Ключевые кадры",()->tween(f,v[0],v[1],v[2],v[3])));
            if(i==4)a.produce("mp4",true);
            if(i==5)a.sliders("Скорость",new String[]{"Кадров в секунду"},new int[][]{{1,30,f.doc.optInt("fps")}},
                v->a.change("Частота кадров",()->set(f.doc,"fps",v[0])));
            if(i==6)a.change("Удалён кадр",()->{
                if(total==1)throw new IOException("Нужен хотя бы один кадр");
                f.frames().remove(pos);set(f.doc,"frame",Math.max(0,pos-1));
            });
        });
    }
}
