package ru.unity;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.*;
import static ru.unity.UnityFile.*;

/** Standard runtime materials without an editor prefix, little endian, 64-bit path IDs. */
final class MaterialInfo {
    static String pointer(In r){return pointer(r,null,null);}
    static String pointer(In r,Catalog.Asset from,java.util.Map<Long,Catalog.Asset> local){
        int file=r.i();long id=r.l();
        String ref="файл "+file+" · ID "+id;
        if(local==null)return ref;
        if(id==0)return ref+" · пусто";
        if(file!=0)return ref+" · внешняя ссылка";
        Catalog.Asset match=local.get(id);
        return ref+(match==null?" · не найдено":" · "+match.label()+" ("+match.len+" Б)");
    }
    static java.util.Map<Long,Catalog.Asset> local(Catalog.Asset from,java.util.List<Catalog.Asset> list){
        java.util.Map<Long,Catalog.Asset> same=new java.util.HashMap<>();
        for(Catalog.Asset a:list)if(a.source==from.source&&java.util.Objects.equals(from.node,a.node)){
            if(same.containsKey(a.id))same.put(a.id,null);else same.put(a.id,a);
        }
        return same;
    }
    static String links(Catalog catalog,Catalog.Asset selected)throws IOException{
        java.util.Map<Long,Catalog.Asset> local=local(selected,catalog.objects);
        byte[] bytes=catalog.bytes(selected);
        if(selected.type==137){
            if(selected.version==null||!selected.version.startsWith("2022.3.")||!selected.little)
                return "SkinnedMeshRenderer · эта раскладка не поддерживается. Ожидается Unity 2022.3 LE.";
            try{
                In rig=Scene.input(bytes);
                StringBuilder out=new StringBuilder("SkinnedMeshRenderer #"+selected.id+"\n");
                rig.skip(68);
                int count=rig.size(256);
                for(int i=0;i<count;i++){
                    int at=rig.pos();
                    out.append("\nМатериал → ").append(pointer(rig,selected,local));
                    Catalog.Asset material=rig.buf.getInt(at)==0?local.get(rig.buf.getLong(at+4)):null;
                    if(material!=null&&material.type==21&&i<8&&material.len<=1024*1024)
                        out.append("\n").append(read(catalog.bytes(material),material.version,material,local));
                    if(out.length()>24000)throw new IOException("Слишком много свойств материала");
                }
                rig.skip(56);
                out.append("\nMesh → ").append(pointer(rig,selected,local));
                int bones=rig.size(8192);
                out.append("\nКостей · ").append(bones);
                for(int i=0;i<bones;i++){
                    String bone=pointer(rig,selected,local);
                    if(i<96)out.append("\n").append(i+1).append(" → ").append(bone);
                }
                if(bones>96)out.append("\nПоказаны первые 96");
                rig.skip(4L*rig.size(65536));
                out.append("\nКорень → ").append(pointer(rig,selected,local));
                if(rig.buf.remaining()!=28)throw new IOException("Неизвестная раскладка");
                return out.toString();
            }catch(java.nio.BufferUnderflowException|IOException bad){
                return "Неполные данные или неподдерживаемая структура SkinnedMeshRenderer";
            }
        }
        if(selected.type==21)return read(bytes,selected.version,selected,local);
        In r=Scene.input(bytes);
        if(selected.type==33&&bytes.length==24)return "MeshFilter #"+selected.id+"\nGameObject → "+
            pointer(r,selected,local)+"\nMesh → "+pointer(r,selected,local);
        if(selected.type==1&&selected.version!=null&&selected.version.matches("20[12][0-9]\\..*")){
            int count=r.size(1024);
            StringBuilder out=new StringBuilder("GameObject #"+selected.id);
            for(int i=0;i<count;i++)out.append("\n→ ").append(pointer(r,selected,local));
            return out.toString();
        }
        return "Неизвестный формат объекта. Связи не определены.";
    }
    static final class Slot {
        final String key;
        final Catalog.Entry texture;
        final float u,v,x,y;
        Slot(String key,Catalog.Entry texture,In r)throws IOException{
            this.key=key;this.texture=texture;
            u=Scene.value(r);v=Scene.value(r);x=Scene.value(r);y=Scene.value(r);
        }
    }
    static Sheet inspect(byte[] bytes,Catalog.Asset a){
        Sheet s=new Sheet();
        try{read(bytes,a.version,a,null,Collections.emptyMap(),s);}
        catch(IOException|RuntimeException bad){s.incomplete=true;}
        return s;
    }
    static final class Sheet {
        boolean incomplete=true;
        final Set<Long> localTextures=new LinkedHashSet<>();
        String name,details,issue;
        final Map<String,Integer> colors=new LinkedHashMap<>();
        final List<Slot> slots=new ArrayList<>();
        int[] globe;
        String base;
    }
    static Sheet preview(Catalog catalog,Catalog.Asset asset)throws IOException{
        Map<Long,Catalog.Asset> local=local(asset,catalog.objects);
        Map<Long,Catalog.Entry> textures=new HashMap<>();
        for(Catalog.Entry entry:catalog.entries){
            if(entry.src!=asset.source||!Objects.equals(entry.tex.node,asset.node))continue;
            Catalog.Asset linked=local.get(entry.tex.id);
            if(linked!=null&&linked.type==28)textures.put(entry.tex.id,entry);
        }
        Sheet sheet=new Sheet();
        sheet.details=read(catalog.bytes(asset),asset.version,asset,local,textures,sheet);
        // Albedo only. Never treat a normal or roughness map as the base colour.
        Slot base=null;
        for(Slot slot:sheet.slots){
            if(slot.key.equals("_BaseMap")){base=slot;break;}
            if(slot.key.equals("_MainTex"))base=slot;
        }
        int[] pixels=null;
        if(base!=null){
            try{pixels=catalog.decode(base.texture);sheet.base=base.key;}
            catch(InterruptedIOException e){throw e;}
            catch(IOException|RuntimeException ex){sheet.issue=Catalog.message(ex);}
        }
        Integer tint=sheet.colors.get("_BaseColor");
        if(tint==null)tint=sheet.colors.get("_Color");
        if(tint!=null||pixels!=null)sheet.globe=sphere(tint==null?0xffffffff:tint,base,pixels);
        return sheet;
    }
    static final int SIDE=256;
    private static int byteValue(float x){return Math.max(0,Math.min(255,Math.round(x*255)));}
    private static int repeat(double f,int size){return Math.min(size-1,(int)((f-Math.floor(f))*size));}
    private static int[] sphere(int tint,Slot slot,int[] pixels)throws IOException{
        int[] image=new int[SIDE*SIDE];
        for(int row=0;row<SIDE;row++){
            check();
            double y=1-(row+.5)*2/SIDE;
            for(int col=0;col<SIDE;col++){
                double x=(col+.5)*2/SIDE-1,z2=1-x*x-y*y;
                if(z2<=0)continue;
                double z=Math.sqrt(z2);
                int map=0xffffffff;
                if(pixels!=null){
                    Texture t=slot.texture.tex;
                    int i=repeat((.5+Math.atan2(x,z)/(2*Math.PI))*slot.u+slot.x,t.width);
                    int j=repeat((.5+Math.asin(y)/Math.PI)*slot.v+slot.y,t.height);
                    map=pixels[(t.height-1-j)*t.width+i];
                }
                float light=(float)(.33+.67*Math.max(0,-.4*x+.55*y+.73*z));
                int value=((map>>>24)*(tint>>>24)/255)<<24;
                for(int shift=0;shift<=16;shift+=8)
                    value|=Math.round(((map>>>shift)&255)*((tint>>>shift)&255)*light/255)<<shift;
                image[row*SIDE+col]=value;
            }
        }
        return image;
    }
    static String read(byte[] bytes,String version)throws IOException{
        return read(bytes,version,null,null);
    }
    static String read(byte[] bytes,String version,Catalog.Asset from,Map<Long,Catalog.Asset> local)throws IOException{
        return read(bytes,version,from,local,Collections.emptyMap(),new Sheet());
    }
    private static String read(byte[] bytes,String version,Catalog.Asset from,Map<Long,Catalog.Asset> local,
                               Map<Long,Catalog.Entry> texturesById,Sheet sheet)throws IOException{
        In r=Scene.input(bytes);
        String name=r.string(),shader=pointer(r,from,local);sheet.name=name;
        StringBuilder result=new StringBuilder(name).append("\nShader • ").append(shader);
        try{
            if(version==null||!version.matches("20(19|20|21|22)\\..*"))return result+"\nДополнительные свойства этой версии не поддерживаются";
            int year=Integer.parseInt(version.substring(0,4));
            if(year>2021||year==2021&&!version.startsWith("2021.1.")&&!version.startsWith("2021.2.")){
                for(int group=0;group<2;group++)for(int n=r.size(1024);n>0;n--)r.string();
            }else r.string();
            r.skip(12);
            for(int i=r.size(1024);i>0;i--){r.string();r.string();}
            for(int i=r.size(1024);i>0;i--)r.string();
            StringBuilder body=new StringBuilder();
            int textures=r.size(256);
            for(int i=0;i<textures;i++){
                String key=r.string();
                int at=r.pos();
                String ref=pointer(r,from,local);
                long id=r.buf.getLong(at+4);
                if(id!=0&&r.buf.getInt(at)==0)sheet.localTextures.add(id);
                Catalog.Entry linked=id!=0&&r.buf.getInt(at)==0?texturesById.get(id):null;
                Slot slot=new Slot(key,linked,r);
                if(linked!=null)sheet.slots.add(slot);
                if(body.length()<24000)body.append("\n").append(key).append(" → ").append(ref)
                    .append("\n  UV × ").append(slot.u).append(", ").append(slot.v)
                    .append(" · сдвиг ").append(slot.x).append(", ").append(slot.y);
            }
            if(year>=2021)for(int n=r.size(1024);n>0;n--){
                String key=r.string();int value=r.i();
                if(body.length()<24000)body.append("\n").append(key).append(" · ").append(value);
            }
            for(int i=r.size(2048);i>0;i--){
                String key=r.string();float value=Scene.value(r);
                if(body.length()<6000)body.append("\n").append(key).append(" · ").append(value);
            }
            for(int i=r.size(512);i>0;i--){
                String key=r.string();StringBuilder rgba=new StringBuilder();
                int argb=0;
                for(int n=0;n<4;n++){
                    float value=Scene.value(r);rgba.append(' ').append(value);
                    argb|=byteValue(value)<<(n==3?24:16-8*n);
                }
                sheet.colors.put(key,argb);
                if(body.length()<12000)body.append("\n").append(key).append(" · RGBA").append(rgba);
            }
            sheet.incomplete=false;
            return result+"\nТекстурных свойств · "+textures+body;
        }catch(IOException|RuntimeException unsupported){
            sheet.colors.clear();sheet.slots.clear();
            return result+"\nНе удалось разобрать блок свойств для этой версии";
        }
    }
}
