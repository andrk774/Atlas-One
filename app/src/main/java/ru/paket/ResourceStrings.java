package ru.paket;

import java.io.*;
import java.util.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import static ru.paket.ApkIndex.require;

/** Append values to the global pool. Never change a shared string or another configuration. */
final class ResourceStrings {
    private final ApkIndex.Binary binary;
    private ApkIndex.Binary.Pool pool;
    private int start,styles,styleOffsets,styleData;
    final Map<String,String> samples=new HashMap<>();
    final Map<String,Integer> slots=new LinkedHashMap<>();
    private final Map<Integer,String> used=new HashMap<>();
    final Map<String,String> names=new LinkedHashMap<>();
    private final Map<String,Map<String,List<Integer>>> references=new HashMap<>();
    Map<String,String> resolve(String source)throws IOException{
        String key=names.getOrDefault(source.toLowerCase(Locale.ROOT),source);
        Map<String,String> values=new TreeMap<>();
        Map<String,List<Integer>> variants=references.get(key);
        if(variants==null)return values;
        for(Map.Entry<String,List<Integer>> config:variants.entrySet()){
            StringBuilder text=new StringBuilder();
            for(int id:config.getValue()){
                if(text.length()>4000){text.append("…");break;}
                if(text.length()>0)text.append("\n");
                text.append(pool.get(id));
            }
            values.put(config.getKey(),text.toString());
        }
        return values;
    }
    ResourceStrings(byte[] bytes)throws IOException{
        binary=new ApkIndex.Binary(bytes);binary.resources(this);
    }
    void pool(int at,ApkIndex.Binary.Pool table)throws IOException{
        require(pool==null);start=at;pool=table;
        styles=binary.i(at+12);styleOffsets=pool.offsets+pool.count*4;
        styleData=styles>0?start+binary.i(at+24):pool.stop;
        require(styles>=0&&styles<=pool.count&&styleOffsets+4L*styles<=pool.start&&styleData>=pool.start&&styleData<=pool.stop);
    }
    private String language(int at,int span){
        if(span<32)return "default";
        StringBuilder tag=new StringBuilder();
        for(int j=at+28;j<at+32;j++){
            int c=binary.octet(j);if(c==0)continue;
            if(c>127)return "locale";
            if(j==at+30)tag.append('-');
            tag.append((char)c);
        }
        return tag.length()==0?"default":tag.toString();
    }
    void add(String key,int chunk,int address,int index,int resourceId)throws IOException{
        require(index>=0&&index<pool.count&&address>=pool.stop);
        if(used.size()>=24000||key.length()>250)return;
        String ref="@string/"+key;
        names.put(String.format(Locale.ROOT,"@0x%08x",resourceId),ref);
        references.computeIfAbsent(ref,k->new TreeMap<>()).computeIfAbsent(language(chunk,binary.u(chunk+2)),k->new ArrayList<>()).add(index);
        if(index<styles&&binary.i(styleOffsets+index*4)!=-1)return;
        if(used.containsKey(address)){slots.remove(used.get(address));return;}
        String label="string/"+key+"  ["+language(chunk,binary.u(chunk+2))+"] · "+Integer.toHexString(address-pool.stop);
        used.put(address,label);slots.put(label,address);
        if(samples.size()<10000)samples.put(label,ApkProject.shortText(pool.get(index)));
    }
    String text(String key)throws IOException{
        Integer slot=slots.get(key);require(slot!=null);return pool.get(binary.i(slot));
    }
    private static void length(ByteArrayOutputStream out,int value){
        if(value>=128)out.write((value>>8)|128);out.write(value&255);
    }
    private void encode(ByteArrayOutputStream out,String s)throws IOException{
        byte[] value=s.getBytes(pool.eight?StandardCharsets.UTF_8:StandardCharsets.UTF_16LE);
        if(s.length()>32767||pool.eight&&value.length>32767)throw new IOException("Слишком длинная строка ресурса");
        if(pool.eight){length(out,s.length());length(out,value.length);}
        else{out.write(s.length()&255);out.write(s.length()>>8);}
        out.write(value);out.write(0);if(!pool.eight)out.write(0);
    }
    byte[] replace(Map<String,String> changes)throws IOException{
        LinkedHashMap<Integer,Integer> indices=new LinkedHashMap<>();
        ByteArrayOutputStream append=new ByteArrayOutputStream();
        for(Map.Entry<String,String> row:changes.entrySet()){
            Integer slot=slots.get(row.getKey());if(slot==null)continue;
            indices.put(slot,styleData-pool.start+append.size());encode(append,row.getValue());
        }
        require(!indices.isEmpty());
        while(append.size()%4!=0)append.write(0);
        int shift=indices.size()*4,delta=shift+append.size();
        byte[] src=binary.b.array();
        ByteBuffer out=ByteBuffer.allocate(src.length+delta).order(ByteOrder.LITTLE_ENDIAN);
        out.put(src,0,styleOffsets);
        for(int off:indices.values())out.putInt(off);
        out.put(src,styleOffsets,styleData-styleOffsets);
        out.put(append.toByteArray());out.put(src,styleData,src.length-styleData);
        out.putInt(4,binary.i(4)+delta);out.putInt(start+4,binary.i(start+4)+delta);
        out.putInt(start+8,pool.count+indices.size());out.putInt(start+16,binary.i(start+16)&~1);
        out.putInt(start+20,binary.i(start+20)+shift);
        if(styles>0)out.putInt(start+24,binary.i(start+24)+delta);
        int index=pool.count;
        for(int addr:indices.keySet())out.putInt(addr+delta,index++);
        return out.array();
    }
}
