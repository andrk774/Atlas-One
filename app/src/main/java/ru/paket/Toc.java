package ru.paket;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

// Subset of android.bundle BuildApksResult. Unrecognized targeting requires manual review.
final class Toc {
    static final String[] ABI={"","armeabi","armeabi-v7a","arm64-v8a","x86","x86_64","mips","mips64","riscv64"};
    static final int[] DENSITY={0,0,120,160,213,240,320,480,640};
    static final class Node {
        final Map<Integer,List<byte[]>> fields=new HashMap<>();
        final Map<Integer,Integer> ints=new HashMap<>();
        static int var(ByteArrayInputStream in)throws IOException{
            return var(in,false);
        }
        static int var(ByteArrayInputStream in,boolean scalar)throws IOException{
            int r=0;
            for(int i=0;i<(scalar?10:5);i++){
                int b=in.read();
                if(b<0||(!scalar&&i==4&&b>15)||(scalar&&i==9&&b>1))break;
                if(i<5)r|=(b&127)<<(7*i);
                if(b<128)return r;
            }
            throw new IOException("Некорректное число в toc.pb");
        }
        Node(byte[] bytes)throws IOException{
            ByteArrayInputStream in=new ByteArrayInputStream(bytes);
            int count=0;
            while(in.available()>0){
                int tag=var(in),id=tag>>>3;
                if(id==0||++count>20000)throw new IOException("toc.pb");
                switch(tag&7){
                    case 0:ints.put(id,var(in,true));break;
                    case 2:int n=var(in);if(n<0||n>in.available())throw new IOException("toc.pb");byte[] val=new byte[n];if(n>0)in.read(val);fields.computeIfAbsent(id,k->new ArrayList<>()).add(val);break;
                    case 1:if(in.skip(8)!=8)throw new EOFException("toc.pb");break;
                    case 5:if(in.skip(4)!=4)throw new EOFException("toc.pb");break;
                    default:throw new IOException("toc.pb");
                }
            }
        }
        List<byte[]> list(int key){return fields.getOrDefault(key,Collections.emptyList());}
        byte[] raw(int key){return list(key).isEmpty()?new byte[0]:list(key).get(0);}
        Node node(int key)throws IOException{return new Node(raw(key));}
        String str(int key){return new String(raw(key),StandardCharsets.UTF_8);}
        int num(int key){return ints.getOrDefault(key,0);}
    }
    int sdk,dpi;List<String> abis,langs;
    Toc(int sdk,int dpi,List<String> abis,List<String> langs){this.sdk=sdk;this.dpi=dpi;this.abis=abis;this.langs=langs;}
    int value(byte[] b,int type)throws IOException{
        Node n=new Node(b);
        if(type==1)return n.node(1).num(1);
        if(type==2)return n.num(1);
        if(n.num(2)>0)return n.num(2);
        int alias=n.num(1);
        if(alias<0||alias>=DENSITY.length)throw new IOException("Неизвестная плотность экрана");
        return DENSITY[alias];
    }
    boolean better(int x,int y){
        if(y==0)return true;if(x==0)return false;
        int lo=Math.min(x,y),hi=Math.max(x,y);
        return (dpi>=hi||dpi>lo&&(2L*lo-dpi)*hi<=(long)dpi*dpi)?x==hi:x==lo;
    }
    boolean match(Node t,boolean variant)throws Exception{
        for(int id:t.fields.keySet()){
            Node f=t.node(id);
            if(!variant&&id==3){
                boolean ok=false;
                for(String lang:langs){
                    boolean hit=false,other=false;
                    for(byte[] b:f.list(1))hit|=lang.equals(new String(b,StandardCharsets.UTF_8));
                    for(byte[] b:f.list(2))other|=lang.equals(new String(b,StandardCharsets.UTF_8));
                    ok|=hit||f.list(1).isEmpty()&&!other;
                }
                if(!ok)return false;continue;
            }
            int type=variant?id:id==1?2:id==4?3:id==5?1:0;
            if(type>3||type==0)throw new IOException("Неизвестное условие toc.pb");
            Set<Integer> own=new HashSet<>(),all=new HashSet<>();
            for(byte[] b:f.list(1))own.add(value(b,type));all.addAll(own);
            for(byte[] b:f.list(2))all.add(value(b,type));
            int best=0;
            if(type==1){for(int n:all)if(n<=sdk)best=Math.max(best,n);}
            if(type==2){for(String abi:abis){int n=Arrays.asList(ABI).indexOf(abi);if(n>0&&all.contains(n)){best=n;break;}}}
            if(type==3){for(int n:all)if(better(n,best))best=n;}
            if(!own.contains(best)&&!(best==0&&own.isEmpty()))return false;
        }return true;
    }
    static Toc simulation(String abi,String density,String language,int sdk)throws IOException{
        if(Arrays.asList(ABI).indexOf(abi)<=0)throw new IOException("Неизвестная ABI");
        if(!density.matches("[1-9][0-9]{1,3}"))throw new IOException("Укажите плотность в dpi");
        String tag=language.toLowerCase(Locale.ROOT);
        if(!tag.matches("[a-z]{2,3}"))throw new IOException("Укажите код языка, например ru");
        return new Toc(sdk,Integer.parseInt(density),Collections.singletonList(abi),Collections.singletonList(tag));
    }
    private String explain(Node target)throws IOException{
        List<String> reasons=new ArrayList<>();
        for(int id:new TreeSet<>(target.fields.keySet())){
            if(id==1)reasons.add("ABI "+String.join(", ",abis));
            if(id==3)reasons.add("язык "+String.join(", ",langs));
            if(id==4){
                List<String> density=new ArrayList<>();
                for(byte[] value:target.node(id).list(1))density.add(String.valueOf(value(value,3)));
                reasons.add((density.isEmpty()?"резервная плотность":String.join("/",density)+" dpi")+" для "+dpi+" dpi");
            }
            if(id==5)reasons.add("Android API "+sdk);
        }
        return reasons.isEmpty()?"общая часть модуля":String.join(" • ",reasons);
    }
    Set<String> choose(byte[] bytes)throws Exception{return choose(bytes,null);}
    Set<String> choose(byte[] bytes,Map<String,String> reasons)throws Exception{
        Node root=new Node(bytes);Set<String> output=new TreeSet<>();int matches=0;
        if(!root.list(3).isEmpty())throw new IOException("Наборы ресурсов");
        for(byte[] raw:root.list(1)){
            Node variant=new Node(raw);if(!match(variant.node(1),true))continue;
            if(++matches>1)throw new IOException("Несколько вариантов");
            for(byte[] set:variant.list(2)){
                Node group=new Node(set),meta=group.node(1);
                if(meta.num(6)==2||meta.num(2)==1)continue;
                if(meta.num(3)==1||meta.raw(5).length>0)throw new IOException("Условный модуль");
                for(byte[] file:group.list(2)){
                    Node desc=new Node(file);
                    if(desc.list(3).isEmpty()&&desc.list(4).isEmpty())throw new IOException("Особый формат");
                    Node target=desc.node(1);
                    if(match(target,false)){
                        String name=desc.str(2);
                        output.add(name);
                        if(reasons!=null)reasons.put(name,explain(target));
                    }
                }
            }
        }
        if(output.isEmpty())throw new IOException("Нет конфигурации");return output;
    }
}
