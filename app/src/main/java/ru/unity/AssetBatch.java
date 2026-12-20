package ru.unity;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.zip.*;
import static ru.unity.UnityFile.*;

/** Produce a local ZIP without ever opening a path from an asset on the filesystem. */
final class AssetBatch {
    enum Kind {
        ORIGINAL("Файлы проекта без изменений"), TEXTURE("Текстуры · PNG"), MESH("Модели · OBJ"),
        AUDIO("Звук · WAV"), MATERIAL("Свойства материалов · TXT");
        final String name;
        Kind(String name){this.name=name;}
    }
    interface Sound {
        void write(Catalog.Asset asset,UnityAudio clip,File file)throws IOException;
    }
    private final Catalog catalog;
    private final Sound sound;
    private final Set<String> files=new HashSet<>(),folders=new HashSet<>();
    private final StringBuilder index=new StringBuilder("\ufeffТип\tИсточник\tID\tФайл в ZIP\tОшибка\n");
    private long left=256L*MB;
    int saved,skipped;
    AssetBatch(Catalog catalog,Sound sound){this.catalog=catalog;this.sound=sound;}
    static Kind kind(Catalog.Asset a){
        switch(a.type){
            case 43:return Kind.MESH;
            case 83:return Kind.AUDIO;
            case 21:return Kind.MATERIAL;
            default:return null;
        }
    }
    int count(Kind kind){
        switch(kind){
            case ORIGINAL:return catalog.projectFiles.size();
            case TEXTURE:return catalog.entries.size();
            default:
                int count=0;
                for(Catalog.Asset a:catalog.objects)if(kind(a)==kind)count++;
                return count;
        }
    }
    private static String relative(String raw)throws IOException{
        String safe=UnityWorkspace.relative("Assets/"+raw);
        need(safe!=null&&safe.equals("Assets/"+raw),"Недопустимый или длинный путь");
        return raw;
    }
    private void reserve(String path)throws IOException{
        String key=Normalizer.normalize(path,Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        need(!files.contains(key)&&!folders.contains(key),"Совпадение имён в ZIP");
        for(int i=key.indexOf('/');i>=0;i=key.indexOf('/',i+1))
            need(!files.contains(key.substring(0,i)),"Файл совпадает с папкой");
        files.add(key);
        for(int i=key.indexOf('/');i>=0;i=key.indexOf('/',i+1))folders.add(key.substring(0,i));
    }
    private static String cell(String s){
        String v=s.replaceAll("[\\p{Cntrl}\\p{Cf}\\p{Zl}\\p{Zp}]"," ").trim();
        if(v.length()>2048)v=v.substring(0,2048);
        return !v.isEmpty()&&"=+-@".indexOf(v.charAt(0))>=0?"'"+v:v;
    }
    private String convert(Kind kind,Catalog.Source src,Catalog.Entry texture,Catalog.Asset asset,File tmp)throws IOException{
        String source=relative(src.path);
        if(kind==Kind.ORIGINAL){
            // Only entries admitted by UnityWorkspace's extension and path checks.
            need(UnityWorkspace.accepts(source),"Файл вне проекта");
            try(InputStream in=src.open();OutputStream out=new FileOutputStream(tmp)){
                need(in!=null,"Нет доступа к файлу");copy(in,out,32L*MB);
            }
            return "Original/"+source;
        }
        String node=texture!=null?texture.tex.node:asset.node;
        long id=texture!=null?texture.tex.id:asset.id;
        String path="Converted/"+source+"/";
        if(node!=null&&!node.equals(baseName(source)))path+=relative(node)+"/";
        String name,ext;
        switch(kind){
            case TEXTURE:
                Texture t=texture.tex;name=t.name;ext=".png";
                try(OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))){
                    Png.write(catalog.decode(texture),t.width,t.height,out);
                }
                break;
            case MESH:
                Scene.Mesh mesh=new Scene.Mesh(catalog.bytes(asset),asset.version);
                name=mesh.name;ext=".obj";UnityExport.obj(mesh,tmp);break;
            case AUDIO:
                UnityAudio clip=new UnityAudio(catalog.bytes(asset));
                name=clip.name;ext=".wav";sound.write(asset,clip,tmp);break;
            case MATERIAL:
                byte[] raw=catalog.bytes(asset);
                name=Scene.input(raw).string();ext=".mat.txt";
                try(OutputStream out=new FileOutputStream(tmp)){
                    out.write(MaterialInfo.read(raw,asset.version).getBytes(StandardCharsets.UTF_8));
                }
                break;
            default:throw new IOException("Неизвестный тип");
        }
        return path+id+"_"+UnityExport.safe(name)+ext;
    }
    private static void copy(InputStream in,OutputStream out,long limit)throws IOException{
        byte[] buffer=new byte[65536];int n;
        while((n=in.read(buffer))!=-1){
            check();need(n>0&&(limit-=n)>=0,"Файл превышает лимит копирования");
            out.write(buffer,0,n);
        }
    }
    private void entry(ZipOutputStream zip,File dir,Kind kind,Catalog.Source src,Catalog.Entry texture,Catalog.Asset asset)throws IOException{
        check();
        need(dir.getUsableSpace()>16L*MB,"Недостаточно места для архива");
        String id=texture!=null?""+texture.tex.id:asset!=null?""+asset.id:"";
        index.append(kind.name).append('\t').append(cell(src.path)).append('\t').append(id).append('\t');
        need(index.length()<4*MB,"Слишком много строк описи");
        File temp=File.createTempFile("atlas-item-",".tmp",dir);
        try{
            String name;
            try{
                name=convert(kind,src,texture,asset,temp);
                reserve(name);
            }catch(InterruptedIOException e){throw e;}
            catch(IOException|RuntimeException e){
                skipped++;index.append('\t').append(cell(Catalog.message(e))).append('\n');return;
            }
            long size=temp.length();
            need((left-=size)>=0,"Выберите меньше ресурсов. Лимит — 256 МиБ до сжатия");
            need(dir.getUsableSpace()>size+8L*MB,"Недостаточно места для архива");
            zip.putNextEntry(new ZipEntry(name));
            try(InputStream in=new FileInputStream(temp)){copy(in,zip,size);}
            zip.closeEntry();
            index.append(cell(name)).append("\t\n");saved++;
        }finally{temp.delete();}
    }
    void write(File file,EnumSet<Kind> selected,Exporter.Update update)throws IOException{
        int total=0,n=0;
        for(Kind k:selected)total+=count(k);
        need(total>0&&total<=20000,"Выберите от 1 до 20 000 ресурсов");
        File dir=file.getParentFile();
        try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(file)))){
            zip.setLevel(1);
            if(selected.contains(Kind.ORIGINAL))for(Catalog.Source src:catalog.projectFiles){
                entry(zip,dir,Kind.ORIGINAL,src,null,null);update.show(++n,total);
            }
            if(selected.contains(Kind.TEXTURE))for(Catalog.Entry tex:catalog.entries){
                entry(zip,dir,Kind.TEXTURE,tex.src,tex,null);update.show(++n,total);
            }
            for(Catalog.Asset a:catalog.objects){
                Kind k=kind(a);if(k==null||!selected.contains(k))continue;
                entry(zip,dir,k,a.source,null,a);update.show(++n,total);
            }
            need(saved>0,"Не удалось сохранить ресурсы. Проверьте формат, пути и доступное место.");
            zip.putNextEntry(new ZipEntry("ASSETS.tsv"));zip.write(index.toString().getBytes(StandardCharsets.UTF_8));zip.closeEntry();
        }
    }
}
