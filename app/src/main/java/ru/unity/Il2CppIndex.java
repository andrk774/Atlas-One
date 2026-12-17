package ru.unity;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static ru.unity.UnityFile.*;

/** Standard Unity metadata, optionally supplemented by a named ELF type table
 * and matching managed signatures. Hints are kept separate from the original sources. */
final class Il2CppIndex {
    String note;
    private UnitySignatures cpp;
    private NativeTypes nativeTypes;
    void attach(Catalog catalog)throws IOException{
        if(catalog==null||nativeTypes!=null)return;
        try{
            File file=catalog.typeLibrary();
            if(file!=null){
                nativeTypes=new NativeTypes(file,this,types.count);
                if(!catalog.cpp.isEmpty()){
                    UnitySignatures declarations=new UnitySignatures();
                    declarations.load(catalog.cpp);cpp=declarations;
                }
            }
        }catch(InterruptedIOException e){throw e;}
        catch(IOException|IllegalArgumentException e){note="ELF. "+Catalog.message(e);}
    }
    String definition(int index)throws IOException{
        int p=types.record(index);
        String ns=name(p+4);
        return (ns.isEmpty()?"":ns+".")+name(p);
    }
    String genericName(int index)throws IOException{
        Table params=new Table(12,16);
        String value=name(params.record(index)+4);
        need(!value.isEmpty(),"Пустое имя параметра");
        return value;
    }
    final int version;
    final List<Assembly> assemblies=new ArrayList<>();
    private final ByteBuffer data;
    private final Table strings,types,fields,methods,parameters,props,interfaces,fieldValues,constants,containers;
    final class Table {
        final int at,count,stride;
        Table(int pair,int width)throws IOException{
            int n=data.getInt(12+8*pair);
            at=data.getInt(8+8*pair);stride=width;
            range(at,n,data.capacity());
            need(n%width==0&&(n==0||at>=176),"Неизвестная разметка таблиц IL2CPP");
            count=n/width;
        }
        int record(int i)throws IOException{
            range(i,1,count);return at+i*stride;
        }
    }
    static final class Assembly {
        final String name;
        final int start,count;
        Assembly(String name,int start,int count){this.name=name;this.start=start;this.count=count;}
    }
    private int u16(int p){return data.getShort(p)&65535;}
    private String name(int pointer)throws IOException{
        int p=strings.record(data.getInt(pointer)),end=p;
        while(end<strings.at+strings.count&&data.get(end)!=0){
            need(++end-p<=1024,"Слишком длинное имя IL2CPP");
        }
        need(end<strings.at+strings.count,"Обрезанное имя IL2CPP");
        return new String(data.array(),p,end-p,StandardCharsets.UTF_8).replaceAll("[\\p{Cntrl}\\p{Cf}\\p{Zl}\\p{Zp}]","_");
    }
    Il2CppIndex(byte[] bytes)throws IOException{
        data=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        need(bytes.length>=176&&data.getInt(0)==0xfab11baf,"Нет стандартного заголовка IL2CPP");
        version=data.getInt(4);
        need(version==29||version==31,"Версия метаданных "+version+". Поддерживаются стандартные таблицы 29 и 31.");
        strings=new Table(2,1);methods=new Table(5,version==31?36:32);
        parameters=new Table(10,12);fields=new Table(11,12);types=new Table(19,88);
        props=new Table(4,20);interfaces=new Table(16,4);containers=new Table(14,16);
        fieldValues=new Table(7,12);constants=new Table(8,1);
        Table images=new Table(20,40);
        need(images.count>0&&images.count<=4096&&types.count>0,"В метаданных нет поддерживаемых сборок");
        for(int i=0;i<images.count;i++){
            check();int p=images.record(i),start=data.getInt(p+8),count=data.getInt(p+12);
            if(count==0)continue;
            range(start,count,types.count);
            assemblies.add(new Assembly(name(p),start,count));
        }
        need(!assemblies.isEmpty(),"Нет описаний типов");
        assemblies.sort(Comparator.comparing((Assembly a)->!a.name.equalsIgnoreCase("Assembly-CSharp.dll"))
            .thenComparing(a->a.name,String.CASE_INSENSITIVE_ORDER));
    }
    static final class Part {
        final String namespace,type,kind;
        final int start,end;
        Part(String ns,String type,String kind,int start,int end){
            namespace=ns;this.type=type;this.kind=kind;this.start=start;this.end=end;
        }
    }

    private String generic(int row,boolean method,int owner)throws IOException{
        if(row<0||containers.count==0)return "";
        int p=containers.record(row);
        need(data.getInt(p)==owner&&data.getInt(p+8)==(method?1:0),"Неверный владелец обобщённого типа");
        int count=data.getInt(p+4),start=data.getInt(p+12);
        need(count>=1&&count<=256,"Число обобщённых параметров");
        StringBuilder s=new StringBuilder("<");
        for(int i=0;i<count;i++){
            if(i>0)s.append(", ");
            s.append(genericName(start+i));
        }
        return s.append('>').toString();
    }

    private String extra(int key)throws IOException{
        String direct=typeName(key);
        if(nativeTypes!=null&&(direct.startsWith("Type#")||direct.equals("?"))){
            String found=nativeTypes.get(key);
            if(found!=null)return found;
        }
        return direct;
    }
    private String declaring(int p)throws IOException{
        int owner=data.getInt(p+12);
        return owner<0?"":extra(owner);
    }
    private void parents(Report out,int p,boolean isEnum,boolean isStruct)throws IOException{
        int parent=data.getInt(p+16);
        boolean first=true;
        if(parent>=0&&!isEnum&&!isStruct){
            String base=extra(parent);
            if(!base.equals("System.Object")){
                out.add(" : "+base);out.bases++;first=false;
            }
        }
        int start=data.getInt(p+52),n=u16(p+76);
        if(n>0)range(start,n,interfaces.count);
        for(int j=0;j<n;j++){
            if((j&127)==0)check();
            out.add((first?" : ":", ")+extra(data.getInt(interfaces.record(start+j))));
            first=false;out.contracts++;
        }
    }
    private int accessor(int index,int owner,int start,int count)throws IOException{
        if(index==-1)return -1;
        range(index,1,count);
        int m=methods.record(start+index);
        need(data.getInt(m+4)==owner,"Принадлежность свойства");
        return m;
    }
    private void properties(Report out,int p,int owner,int start,int count,SignatureMap map,int token)throws IOException{
        int n=u16(p+66),first=data.getInt(p+44);
        if(n>0)range(first,n,props.count);
        for(int j=0;j<n;j++){
            check();int a=props.record(first+j);
            int g=accessor(data.getInt(a+4),owner,start,count),s=accessor(data.getInt(a+8),owner,start,count);
            need(g>=0||s>=0,"Свойство без методов");
            int m=g>=0?g:s,params=u16(m+methods.stride-2);
            int pos=data.getInt(m+(version==31?16:12));
            if(params!=0)range(pos,params,parameters.count);
            need(g>=0||params>0,"Параметр значения отсутствует");
            int key=g>=0?data.getInt(g+8):data.getInt(parameters.record(pos+params-1)+8);
            String type=extra(key);
            if(map!=null&&token!=0&&(type.startsWith("Type#")||type.equals("?"))){
                String[] matched=match(map,token,m,params,pos);
                if(matched!=null)type=matched[g>=0?3:4+2*(params-1)];
            }
            int flags=u16(m+methods.stride-8);
            if(g>=0&&s>=0){
                int sf=u16(s+methods.stride-8);
                if((sf&7)>(flags&7))flags=sf;
            }
            out.add("    "+modifiers(flags)+type+" "+name(a));
            int indexes=params-(g<0?1:0);
            if(indexes>0){
                out.add("[");
                for(int k=0;k<indexes;k++){
                    int v=parameters.record(pos+k);
                    out.add((k>0?", ":"")+extra(data.getInt(v+8))+" "+name(v));
                }
                out.add("]");
            }
            out.add(" { "+(g>=0?"get; ":"")+(s>=0?"set; ":"")+"}\n");out.properties++;
        }
    }
    private String[] match(SignatureMap map,int owner,int m,int n,int param)throws IOException{
        if(owner==0||map==null)return null;
        String[] matched=map.match(owner,data.getInt(m+methods.stride-12),name(m),n);
        for(int k=0;matched!=null&&k<n;k++){
            String arg=name(parameters.record(param+k));
            if(!arg.isEmpty()&&!arg.equals(matched[5+k*2]))matched=null;
        }
        return matched;
    }
    private long[] defaults;
    private String enumValue(int field,String underlying)throws IOException{
        if(defaults==null){
            need(fieldValues.count<=1000000,"Слишком много констант");
            defaults=new long[fieldValues.count];
            for(int i=0;i<defaults.length;i++){
                if((i&1023)==0)check();
                defaults[i]=((long)data.getInt(fieldValues.record(i))<<32)|i;
            }
            Arrays.sort(defaults);
        }
        int i=Arrays.binarySearch(defaults,(long)field<<32);
        if(i<0)i=-i-1;
        if(i>=defaults.length||(defaults[i]>>32)!=field)return null;
        int row=fieldValues.record((int)defaults[i]),off=data.getInt(row+8);
        if(off<0)return null;
        String type=extra(data.getInt(row+4));
        if(!type.startsWith("System."))type=underlying;
        int at=constants.record(off);
        ByteBuffer buf=data.duplicate().order(ByteOrder.LITTLE_ENDIAN);
        buf.position(at);buf.limit(constants.at+constants.count);
        try{
            switch(type){
                case "System.SByte":return Byte.toString(buf.get());
                case "System.Byte":return Integer.toString(buf.get()&255);
                case "System.Int16":return Short.toString(buf.getShort());
                case "System.UInt16":return Integer.toString(buf.getShort()&65535);
                case "System.Int64":return Long.toString(buf.getLong());
                case "System.UInt64":return Long.toUnsignedString(buf.getLong());
                case "System.UInt32":return Integer.toUnsignedString(compressed(buf));
                case "System.Int32":{
                    int v=compressed(buf);
                    return Integer.toString((v>>>1)^-(v&1));
                }
                default:return null;
            }
        }catch(BufferUnderflowException e){throw new IOException("Обрезанная константа перечисления");}
    }
    private static int compressed(ByteBuffer b)throws IOException{
        int x=b.get()&255;
        if(x<128)return x;
        if(x<192)return ((x&63)<<8)|(b.get()&255);
        if(x<224)return ((x&31)<<24)|((b.get()&255)<<16)|((b.get()&255)<<8)|(b.get()&255);
        if(x==240)return b.getInt();
        if(x==254||x==255)return x-256;
        throw new IOException("Формат константы IL2CPP");
    }
    static final class Report {
        final List<Part> parts=new ArrayList<>();
        int bases,contracts,properties,enums,values,hints;
        final StringBuilder code=new StringBuilder(),coverage=new StringBuilder();
        final StringBuilder text=new StringBuilder();
        int fields,methods,resolved,supplemented,unknown,fromElf,loops,calls,renames,constructors;
        void add(String s)throws IOException{
            need(text.length()+s.length()<=2*MB,"Опись сборки слишком велика");
            text.append(s);
        }
        byte[] bytes(){return text.toString().getBytes(StandardCharsets.UTF_8);}
    }
    // By-value type indices are not row numbers. Keep a separate, compact sorted
    // lookup. Generic instances, pointers and arrays may have no such definition.
    private long[] typeMap;
    private void indexTypes()throws IOException{
        if(typeMap!=null)return;
        long[] sorted=new long[types.count];
        for(int i=0;i<sorted.length;i++){
            if((i&1023)==0)check();
            int key=data.getInt(types.record(i)+8);
            sorted[i]=((long)key<<32)|(long)i;
        }
        Arrays.sort(sorted);typeMap=sorted;
    }
    private String typeName(int key)throws IOException{
        if(key<0)return "?";
        int i=Arrays.binarySearch(typeMap,(long)key<<32);
        if(i<0)i=-i-1;
        if(i==typeMap.length||(typeMap[i]>>32)!=key||
            (i+1<typeMap.length&&(typeMap[i+1]>>32)==key))return "Type#"+key;
        int p=types.record((int)typeMap[i]);
        String ns=name(p+4);
        return (ns.isEmpty()?"":ns+".")+name(p);
    }
    private String resolve(Report out,int key,String extra)throws IOException{
        String primary=typeName(key);
        if(primary.equals("?")||primary.startsWith("Type#")){
            if(nativeTypes!=null){
                String fromElf=nativeTypes.get(key);
                if(fromElf!=null){out.fromElf++;return fromElf;}
            }
            if(extra!=null&&!extra.isEmpty()&&!extra.startsWith("!")){
                out.supplemented++;return extra;
            }
            out.unknown++;return primary;
        }
        out.resolved++;return primary;
    }
    private boolean skipHints;
    private Set<String> ambiguousNames,duplicateArity;
    private String reason;
    private String[] arguments;
    private String loop;
    private boolean called,renamed;
    private String fail(String why){reason=why;return null;}
    private String hint(String type,String method,int m,int n,int param,String safe)throws IOException{
        loop=null;called=renamed=false;
        reason="Нет подтверждённого выражения";
        if(nativeTypes==null||!nativeTypes.hasLeaves())return fail("Нет подходящих символов ARM64");
        if(skipHints)return fail("Превышен объём таблицы");
        if(n>8||(u16(m+methods.stride-8)&16)==0||!extra(data.getInt(m+8)).equals("System.Int32"))
            return fail("Вне поддерживаемых сигнатур Int32");
        if(ambiguousNames==null){
            Set<String> seen=new HashSet<>(),duplicates=new HashSet<>();
            duplicateArity=new HashSet<>();
            if(methods.count>125000){skipHints=true;return null;}
            int remaining=4*MB;
            for(int i=0;i<methods.count;i++){
                if((i&255)==0)check();
                int pos=methods.record(i),owner=types.record(data.getInt(pos+4));
                String id=name(owner)+"_"+name(pos);
                if((remaining-=id.length())<0){skipHints=true;return null;}
                if(id.length()<=154){
                    if(!seen.add("N"+id))duplicates.add(id);
                    String signature=id+"/"+u16(pos+methods.stride-2);
                    if(!seen.add("A"+signature))duplicateArity.add(signature);
                }
            }
            ambiguousNames=duplicates;
        }
        String id=type+"_"+method;
        if(ambiguousNames.contains(id)){
            if(duplicateArity.contains(id+"/"+n)||cpp==null)return fail("Неоднозначная перегрузка");
            id=cpp.find(id,n);
            if(id==null||id.isEmpty())return fail("Нет однозначной сигнатуры C++");
        }
        String[] args=new String[n];
        for(int j=0;j<n;j++){
            int k=parameters.record(param+j);
            if(!extra(data.getInt(k+8)).equals("System.Int32"))return null;
            args[j]=name(k);
        }
        int[] code=nativeTypes.instructions(id);
        if(code==null)return fail("Нет однозначного символа ARM64");
        boolean counted=ArmFlow.loop(code,args)!=null;
        arguments=ArmFlow.names(args,method,counted);
        renamed=!Arrays.equals(arguments,args);
        if(counted){
            loop=ArmFlow.loop(code,arguments);reason="Цикл ARM64";return loop;
        }
        String result=ArmExpression.read(code,arguments);
        if(result==null){
            result=nativeTypes.call(id,arguments,code);
            if(result==null)return fail("Неподдерживаемые инструкции или неизвестный вызов");
            called=true;reason="Вызов ARM64";
        }else{
            nativeTypes.remember(id,safe,n);reason="Оценка ARM64";
        }
        return result;
    }
    private String modifiers(int flags){
        String[] access={"","private ","private protected ","internal ","protected ","protected internal ","public ",""};
        return access[flags&7]+((flags&16)!=0?"static ":"")+((flags&0x400)!=0?"abstract ":"");
    }
    Report report(Assembly image)throws IOException{return describe(image,false,null);}
    Report declarations(Assembly image)throws IOException{return describe(image,true,null);}
    Report declarations(Assembly image,SignatureMap map)throws IOException{return describe(image,true,map);}
    private Report describe(Assembly image,boolean detailed,SignatureMap map)throws IOException{
        need(map==null||map.assembly.equalsIgnoreCase(image.name),"Сигнатуры другой сборки");
        Report out=new Report();
        if(nativeTypes!=null)nativeTypes.beginAssembly();
        if(detailed){
            indexTypes();
            out.add("// IL2CPP v"+version+" • "+image.name+"\n");
            out.add("// Схема объявлений. Точные тела методов отсутствуют. Type# обозначает неизвестный тип.\n");
        }else out.add("IL2CPP v"+version+" • "+image.name+"\nОпись имён. Исходный код и тела методов отсутствуют.\n");
        for(int i=image.start;i<image.start+image.count;i++){
            check();int p=types.record(i);
            String ns=name(p+4),type=name(p);
            int owner=map==null?0:map.owner(data.getInt(p+84),ns,type);
            int firstField=data.getInt(p+32),firstMethod=data.getInt(p+36);
            int nf=u16(p+68),nm=u16(p+64),begin=out.text.length();
            if(nf!=0)range(firstField,nf,fields.count);
            if(nm!=0)range(firstMethod,nm,methods.count);
            int flags=data.getInt(p+28),bits=data.getInt(p+80);
            boolean isEnum=(bits&2)!=0,isStruct=(bits&1)!=0;
            String kind=(flags&32)!=0?"interface":isEnum?"enum":isStruct?"struct":"class";
            String underlying="?",shown=type;
            if(detailed){
                String generics=generic(data.getInt(p+24),false,i);
                if(!generics.isEmpty())shown=type.replaceFirst("`[0-9]+$","")+generics;
                String outer=declaring(p);
                out.add("\n"+(ns.isEmpty()?"":"namespace "+ns+" {\n"));
                if(!outer.isEmpty())out.add("// Вложенный тип в "+outer+"\n");
                out.add(((flags&7)==1?"public ":"")+kind+" "+shown);
                if(isEnum){
                    out.enums++;
                    for(int j=0;j<nf;j++){
                        int f=fields.record(firstField+j);
                        if(name(f).equals("value__")){underlying=extra(data.getInt(f+4));out.add(" : "+underlying);break;}
                    }
                }
                parents(out,p,isEnum,isStruct);
                out.add(" {\n");
            }else out.add("\nТип "+(ns.isEmpty()?"":ns+".")+type+"\n");
            for(int j=0;j<nf;j++){
                if((j&255)==0)check();
                int f=fields.record(firstField+j);
                if(detailed&&isEnum){
                    if(name(f).equals("value__"))continue;
                    String number=enumValue(firstField+j,underlying);
                    out.add("    "+name(f)+(number==null?",  // значение неизвестно":" = "+number+",")+"\n");
                    if(number!=null)out.values++;
                }else if(detailed){
                    String[] matched=owner==0?null:map.match(owner,data.getInt(f+8),name(f),-1);
                    out.add("    "+resolve(out,data.getInt(f+4),matched==null?null:matched[3])+" "+name(f)+";\n");
                }else out.add("  Поле   "+name(f)+"\n");
            }
            out.fields+=nf;
            if(detailed)properties(out,p,i,firstMethod,nm,map,owner);
            for(int j=0;j<nm;j++){
                if((j&255)==0)check();
                int m=methods.record(firstMethod+j);
                need(data.getInt(m+4)==i,"Несовпадение типа и метода IL2CPP");
                int param=data.getInt(m+(version==31?16:12)),n=u16(m+methods.stride-2);
                if(n!=0)range(param,n,parameters.count);
                String member=name(m);
                String[] matched=match(map,owner,m,n,param);
                if(detailed){
                    boolean ctor=member.equals(".ctor")||member.equals(".cctor");
                    String signature=ctor?type:resolve(out,data.getInt(m+8),matched==null?null:matched[3])+" "+member;
                    out.add("    "+modifiers(u16(m+methods.stride-8))+signature+
                        generic(data.getInt(m+methods.stride-16),true,firstMethod+j)+"(");
                }else out.add("  Метод  "+member+"(");
                for(int k=0;k<n;k++){
                    if((k&255)==0)check();
                    int argRecord=parameters.record(param+k);
                    String arg=name(argRecord);
                    String prefix=detailed?resolve(out,data.getInt(argRecord+8),matched==null?null:matched[4+2*k])+" ":"";
                    out.add((k==0?"":", ")+prefix+(arg.isEmpty()?"?":arg));
                }
                out.add(detailed?");\n":")\n");out.methods++;
                if(detailed){
                    if(member.equals(".ctor")||member.equals(".cctor"))out.constructors++;
                    String label=(ns+"."+type+"."+member).replaceAll("[^A-Za-z0-9_.]","_");
                    int ordinal=firstMethod+j;
                    String safe="M"+ordinal+"_"+member.replaceAll("[^A-Za-z0-9_]","_");
                    String expression=hint(type,member,m,n,param,safe);
                    if(renamed&&expression!=null){reason+=" · имена предложены";out.renames++;}
                    need(out.coverage.length()<2*MB,"Слишком большой отчёт методов");
                    out.coverage.append(ordinal+"\t"+label+"\t"+n+"\t"+reason+"\t"+(expression==null?"":safe)+"\n");
                    if(expression!=null){
                        out.hints++;
                        if(loop!=null)out.loops++;
                        if(called)out.calls++;
                        need(out.code.length()<2*MB,"Слишком много выражений");
                        out.code.append("    public static int "+safe+"(");
                        for(int k=0;k<arguments.length;k++)
                            out.code.append((k==0?"":", ")+"int @"+arguments[k]);
                        if(loop!=null)out.code.append(") { unchecked {\n        "+loop+"\n    } }\n");
                        else out.code.append(") { return unchecked("+expression.replaceAll("(?<![A-Za-z0-9_])([A-Za-z_][A-Za-z_0-9]*)","@$1")+"); }\n");
                        if(loop!=null)out.add("    // "+reason+"\n    // "+loop.replace("\n","\n    // ")+"\n");
                        else out.add("    // "+reason+" → return "+expression+";\n");
                    }
                }
            }
            if(detailed){
                need(out.parts.size()<50000,"Слишком много типов в сборке");
                out.add(ns.isEmpty()?"}\n":"}\n}\n");
                out.parts.add(new Part(ns,shown,kind,begin,out.text.length()));
            }
        }
        if(detailed)out.add("\n// Типы из таблиц IL2CPP  "+out.resolved+"   Из ELF  "+out.fromElf+"   Из DLL  "+out.supplemented+"   Не определено  "+out.unknown+"\n");
        if(detailed&&note!=null)out.add("// "+note.replace('\n',' ').replace('\r',' ')+"\n");
        return out;
    }
}
