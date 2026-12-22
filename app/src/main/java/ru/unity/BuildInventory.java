package ru.unity;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import static ru.unity.UnityFile.*;

/** A read-only inventory. IDs are scoped by serialized file and node. */
public final class BuildInventory {
    public final Map<String,String> files=new TreeMap<>();
    public final List<String> missing=new ArrayList<>();
    public int skipped;
    public static BuildInventory inspect(Context c,Uri uri)throws Exception{
        try(Catalog data=new Catalog(c.getCacheDir())){
            new Documents(c.getContentResolver(),data).single(uri);
            data.scan((i,n,k)->{});
            return scan(data);
        }
    }
    static BuildInventory scan(Catalog c)throws Exception{
        BuildInventory report=new BuildInventory();
        report.skipped=c.problems.size();
        Map<Catalog.Source,Map<String,Set<Long>>> known=new IdentityHashMap<>();
        Map<Catalog.Source,Map<String,Map<Long,Catalog.Entry>>> textures=new IdentityHashMap<>();
        for(Catalog.Asset a:c.objects)known.computeIfAbsent(a.source,k->new HashMap<>())
                .computeIfAbsent(a.node,k->new HashSet<>()).add(a.id);
        for(Catalog.Entry e:c.entries)textures.computeIfAbsent(e.src,k->new HashMap<>())
                .computeIfAbsent(e.tex.node,k->new HashMap<>()).put(e.tex.id,e);
        int chars=0;
        for(Catalog.Asset a:c.objects){
            check();
            if(a.type!=21&&a.type!=28)continue;
            String path=a.source.path+"/"+a.node+"/#"+a.id+(a.type==21?".mat":".texture2d");
            need(report.files.size()<10000&&path.length()<=1024&&(chars+=path.length())<=2000000,"Выберите меньший набор");
            need(!report.files.containsKey(path),"Неоднозначный путь • "+path);
            MessageDigest hash=MessageDigest.getInstance("SHA-256");
            long length=a.len;
            try{
                byte[] raw=c.bytes(a);
                hash.update(raw);
                if(a.type==21){
                    MaterialInfo.Sheet sheet=MaterialInfo.inspect(raw,a);
                    if(sheet.incomplete)report.skipped++;
                    else for(long ref:sheet.localTextures){
                        if(!known.get(a.source).get(a.node).contains(ref)){
                            need(report.missing.size()<2000,"Слишком много ссылок");
                            report.missing.add(path+" → #"+ref);
                        }
                    }
                }else{
                    Catalog.Entry e=textures.getOrDefault(a.source,Collections.emptyMap())
                            .getOrDefault(a.node,Collections.emptyMap()).get(a.id);
                    if(e==null)report.skipped++;
                    else if(e.tex.sidecar!=null&&e.side==null){
                        report.missing.add(path+" → "+e.tex.sidecar);
                        throw new IOException("Отсутствует внешний файл");
                    }else if(e.tex.offset<a.at||e.tex.offset>=a.at+a.len||e.side!=null){
                        hash.update(c.streamed(e));length+=e.tex.size;
                    }
                }
                report.files.put(path,length+" "+String.format(Locale.ROOT,"%064x",new java.math.BigInteger(1,hash.digest())));
            }catch(InterruptedIOException ex){throw ex;}
             catch(IOException|RuntimeException bad){report.files.put(path,"?");report.skipped++;}
        }
        need(!report.files.isEmpty(),"Нет доступных объектов Material или Texture2D");
        if(c.objectCount>c.objects.size())report.skipped++;
        return report;
    }
}
