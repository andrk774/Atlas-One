package ru.unity;

import java.io.IOException;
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
    static String read(byte[] bytes,String version)throws IOException{
        return read(bytes,version,null,null);
    }
    static String read(byte[] bytes,String version,Catalog.Asset from,java.util.Map<Long,Catalog.Asset> local)throws IOException{
        In r=Scene.input(bytes);
        String name=r.string(),shader=pointer(r,from,local);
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
                body.append("\n").append(r.string()).append(" → ").append(pointer(r,from,local));
                for(int j=0;j<4;j++)Scene.value(r);
            }
            if(year>=2021)for(int n=r.size(1024);n>0;n--){r.string();r.i();}
            for(int i=r.size(2048);i>0;i--){
                String key=r.string();float value=Scene.value(r);
                if(body.length()<6000)body.append("\n").append(key).append(" · ").append(value);
            }
            for(int i=r.size(512);i>0;i--){
                String key=r.string();StringBuilder rgba=new StringBuilder();
                for(int n=0;n<4;n++)rgba.append(' ').append(Scene.value(r));
                if(body.length()<12000)body.append("\n").append(key).append(" · RGBA").append(rgba);
            }
            return result+"\nТекстурных свойств · "+textures+body;
        }catch(IOException|RuntimeException unsupported){
            return result+"\nНе удалось разобрать блок свойств для этой версии";
        }
    }
}
