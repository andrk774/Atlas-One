package ru.atlas.one;

import java.util.*;
import static ru.atlas.one.PocketVM.*;

/** Guest images, sprite sheets and media refer only to validated entries in this JAR. */
final class JavaGame {
    static final String IMAGE=LCD+"Image",SPRITE=LCD+"game/Sprite",CANVAS=LCD+"game/GameCanvas";
    static final String MEDIA="javax/microedition/media/",PLAYER=MEDIA+"Player";
    static final int MAX_RESOURCE=2<<20;
    final Map<String,int[]> media=new HashMap<>();
    private int playerId;
    static int word(byte[] a,int at){
        return (a[at]&255)<<24|(a[at+1]&255)<<16|(a[at+2]&255)<<8|(a[at+3]&255);
    }
    static boolean candidate(String name){
        String n=name.toLowerCase(Locale.ROOT);
        return name.length()<=160&&(n.endsWith(".mid")||n.endsWith(".midi")||n.endsWith(".wav")||n.endsWith(".png"));
    }
    static int[] format(byte[] b){
        if(b.length<24)return null;
        if(word(b,0)==0x89504e47&&word(b,4)==0x0d0a1a0a&&word(b,12)==0x49484452){
            int width=word(b,16),height=word(b,20);
            if(width>0&&height>0&&width<=2048&&height<=2048&&width*height<=1048576)return new int[]{width,height};
        }
        if(word(b,0)==0x4d546864&&word(b,4)==6||word(b,0)==0x52494646&&word(b,8)==0x57415645)return new int[]{0,0};
        return null;
    }
    void register(String name,byte[] header){
        int[] shape=format(header);if(shape!=null)media.put(name,shape);
    }
    Obj resource(String path,String base,boolean image){
        String name=path.startsWith("/")?path.substring(1):base+path;
        int[] size=media.get(name);
        if(size==null||image&&size[0]==0){
            if(!image)return null;
            throw error("Нет доступного PNG в JAR: "+JavaLibrary.clean(name)+" (до 2 МиБ, 1 Мп)");
        }
        Obj obj=new Obj(image?IMAGE:"java/io/InputStream");obj.text=name;
        obj.fields.put("w",size[0]);obj.fields.put("h",size[1]);return obj;
    }
    static int get(Obj obj,String key){return i(obj.fields.getOrDefault(key,0));}
    Object play(PocketVM vm,String name,Obj o,Object[] a){
        if(name.equals("createPlayer")){
            String path=a[0] instanceof Obj?((Obj)a[0]).text:String.valueOf(a[0]);
            if(path.startsWith("/"))path=path.substring(1);
            if(!media.containsKey(path)||media.get(path)[0]!=0)throw error("Нужен файл MIDI или WAV из JAR до 2 МиБ");
            Obj player=new Obj(PLAYER);player.text=path;vm.budget(192);
            player.fields.put("id",++playerId);player.fields.put("loops",1);player.fields.put("state",100);return player;
        }
        switch(name){
        case "setLoopCount":
            int loops=i(a[0]);if(loops<-1||loops==0||loops>1000)throw error("Неверное число повторов");
            o.fields.put("loops",loops);return null;
        case "getState":return get(o,"state");
        case "realize":case "prefetch":o.fields.put("state",name.equals("realize")?200:300);return null;
        case "start":case "stop":case "close":case "deallocate":
            if(vm.audio.size()>=16)throw error("Слишком много звуков за кадр");
            boolean start=name.equals("start");
            vm.audio.add(get(o,"id")+" "+(start?get(o,"loops"):0)+" "+o.text);
            o.fields.put("state",start?400:name.equals("close")?0:300);return null;
        default:throw unsupported(PLAYER+"."+name);
        }
    }
    static void region(PocketVM vm,Obj image,int sx,int sy,int w,int h,int tr,int x,int y,int anchor){
        if(!image.type.equals(IMAGE)||tr<0||tr>7||sx<0||sy<0||w<1||h<1||
            w>get(image,"w")-sx||h>get(image,"h")-sy)throw error("Область изображения за пределами PNG");
        int dw=tr>=4?h:w,dh=tr>=4?w:h;
        if((anchor&1)!=0)x-=dw/2;else if((anchor&8)!=0)x-=dw;
        if((anchor&2)!=0)y-=dh/2;else if((anchor&32)!=0)y-=dh;
        vm.draw("region",x,y,w,h,sx+" "+sy+" "+tr+" "+image.text);
    }
    static int dim(Obj o,boolean width){return get(o,width^(get(o,"tr")>=4)?"w":"h");}
    static int frames(Obj o){return get(o,"count");}
    static int sequence(Obj o){return o.fields.get("seq")==null?frames(o):((Object[])o.fields.get("seq")).length;}
    static Object sprite(PocketVM vm,String name,Obj o,Object[] a){
        switch(name){
        case "<init>":case "setImage":{
            Obj image=(Obj)a[0];
            if(image.type.equals(SPRITE)){o.fields.putAll(image.fields);return null;}
            int w=a.length==3?i(a[1]):get(image,"w"),h=a.length==3?i(a[2]):get(image,"h");
            if(!image.type.equals(IMAGE)||w<=0||h<=0||get(image,"w")%w!=0||get(image,"h")%h!=0)throw error("Неверные размеры кадра спрайта");
            o.fields.put("image",image);o.fields.put("w",w);o.fields.put("h",h);
            o.fields.put("count",get(image,"w")/w*(get(image,"h")/h));o.fields.put("frame",0);
            o.fields.remove("seq");return null;
        }
        case "setFrameSequence":{
            Object[] seq=(Object[])a[0];
            if(seq!=null){
                if(seq.length==0||seq.length>4096)throw error("Неверная длина последовательности");
                for(Object frame:seq)if(i(frame)<0||i(frame)>=frames(o))throw error("Неверный кадр");
                vm.budget(32+seq.length*8);seq=seq.clone();
            }
            o.fields.put("seq",seq);o.fields.put("frame",0);return null;
        }
        case "getRawFrameCount":return frames(o);
        case "getFrameSequenceLength":return sequence(o);
        case "getFrame":return get(o,"frame");
        case "nextFrame":case "prevFrame":case "setFrame":{
            int total=sequence(o);
            int k=name.equals("setFrame")?i(a[0]):(get(o,"frame")+total+(name.equals("nextFrame")?1:-1))%total;
            if(k<0||k>=total)throw error("Неверный кадр спрайта");
            o.fields.put("frame",k);return null;
        }
        case "getWidth":return dim(o,true);
        case "getHeight":return dim(o,false);
        case "getX":return get(o,"x");
        case "getY":return get(o,"y");
        case "setPosition":case "move":{
            boolean move=name.equals("move");
            o.fields.put("x",i(a[0])+(move?get(o,"x"):0));o.fields.put("y",i(a[1])+(move?get(o,"y"):0));return null;
        }
        case "setTransform":
            if(i(a[0])<0||i(a[0])>7)throw error("Неизвестный поворот спрайта");
            o.fields.put("tr",a[0]);return null;
        case "setVisible":o.fields.put("hide",i(a[0])==0?1:0);return null;
        case "isVisible":return 1-get(o,"hide");
        case "collidesWith":{
            if(a.length!=2||i(a[1])!=0)throw unsupported("попиксельные столкновения");
            Obj b=(Obj)a[0];
            int x=get(o,"x"),y=get(o,"y"),bx=get(b,"x"),by=get(b,"y");
            return get(o,"hide")==0&&get(b,"hide")==0&&x<bx+dim(b,true)&&bx<x+dim(o,true)&&y<by+dim(b,false)&&by<y+dim(o,false)?1:0;
        }
        case "paint":{
            if(get(o,"hide")!=0)return null;
            Obj img=(Obj)o.fields.get("image");
            Object[] seq=(Object[])o.fields.get("seq");int k=get(o,"frame");if(seq!=null)k=i(seq[k]);
            int w=get(o,"w"),h=get(o,"h"),cols=get(img,"w")/w;
            region(vm,img,k%cols*w,k/cols*h,w,h,get(o,"tr"),get(o,"x"),get(o,"y"),0);return null;
        }
        default:throw unsupported(SPRITE+"."+name);
        }
    }
}
