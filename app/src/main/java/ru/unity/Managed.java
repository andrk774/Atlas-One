package ru.unity;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static ru.unity.UnityFile.*;

/** Read ECMA-335 metadata and translate a small, explicit subset of CIL.
 * The selected DLL is data only. It is never loaded as a runtime assembly.
 */
final class Managed {
    private final ByteBuffer b;
    private int sections,nSections,strings,stringsEnd,blobs,blobsEnd,users,usersEnd;
    private int stringSize,blobSize;
    private final int[] rows=new int[64],offset=new int[18],width=new int[18];
    private final StringBuilder code=new StringBuilder();
    int translated,skipped,types;

    static byte[] read(Catalog.Source src,int limit)throws IOException{
        try(InputStream in=src.open();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            need(in!=null,"Файл недоступен");
            byte[] buf=new byte[32768];int n;
            while((n=in.read(buf))!=-1){
                check();need(n>0&&bytes.size()<=limit-n,"Файл превышает "+(limit/MB)+" МиБ");bytes.write(buf,0,n);
            }
            need(bytes.size()>0,"Пустой файл");return bytes.toByteArray();
        }
    }
    Managed(byte[] bytes)throws IOException{
        b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        try{
            metadata();
            line("// Atlas One · частичная декомпиляция Mono. Исходный текст и комментарии утрачены.");
            for(int i=1;i<=rows[2];i++){check();emitType(i);}
            need(types!=0,"В сборке не найдены классы");
        }catch(BufferUnderflowException|IndexOutOfBoundsException|IllegalArgumentException e){
            throw new IOException("Повреждена структура сборки .NET",e);
        }
    }
    byte[] result(){
        String status="// Восстановлено методов: "+translated+". Пропущено: "+skipped+".\n";
        return (status+code).getBytes(StandardCharsets.UTF_8);
    }
    private void line(String text)throws IOException{
        need(code.length()+text.length()<2*MB,"Слишком большой листинг C#");
        code.append(text).append('\n');
    }
    private int u16(int p){return b.getShort(p)&65535;}
    private int idx(int p,int n){return n==2?u16(p):b.getInt(p);}
    private int size(int id){return rows[id]<65536?2:4;}
    private int coded(int bits,int... tables){
        for(int n:tables)if(rows[n]>=(65536>>bits))return 4;
        return 2;
    }
    private int map(int rva,int length)throws IOException{
        for(int i=0;i<nSections;i++){
            int p=sections+i*40;long rel=(long)rva-b.getInt(p+12);
            if(rel>=0&&rel+length<=b.getInt(p+16)){
                long pos=rel+b.getInt(p+20);range(pos,length,b.limit());return (int)pos;
            }
        }
        throw new IOException("Раздел .NET отсутствует");
    }
    private void metadata()throws IOException{
        need(u16(0)==0x5a4d,"Это не сборка Windows PE / Mono");
        int pe=b.getInt(60);range(pe,24,b.limit());
        need(b.getInt(pe)==0x4550,"Нет заголовка PE");
        nSections=u16(pe+6);int opt=pe+24;sections=opt+u16(pe+20);
        need(nSections>0&&nSections<=96,"Некорректное число разделов PE");
        range(sections,nSections*40,b.limit());
        int magic=u16(opt);need(magic==267||magic==523,"Неизвестный тип PE");
        int cli=opt+(magic==267?96:112)+14*8;
        need(cli+8<=sections&&b.getInt(cli)!=0,"Нет данных Mono. Нужна управляемая DLL с кодом IL.");
        int header=map(b.getInt(cli),16);
        int length=b.getInt(header+12),md=map(b.getInt(header+8),length);
        need(length>=20&&b.getInt(md)==0x424a5342,"Нет метаданных CLR");
        int version=b.getInt(md+12);range(16,version,length);
        int p=md+16+((version+3)&~3);
        int count=u16(p+2);p+=4;need(count<=32,"Слишком много потоков CLR");
        int t=0,end=0;
        for(int i=0;i<count;i++){
            int off=b.getInt(p),n=b.getInt(p+4);range(off,n,length);off+=md;p+=8;
            int start=p;
            while(b.get(p)!=0){p++;need(p-start<=32,"Недопустимое имя потока CLR");}
            String key=new String(b.array(),start,p-start,StandardCharsets.US_ASCII);
            p=(p+4)&~3;need(p<=md+length,"Обрезанная таблица потоков");
            switch(key){
                case "#Strings":strings=off;stringsEnd=off+n;break;
                case "#Blob":blobs=off;blobsEnd=off+n;break;
                case "#US":users=off;usersEnd=off+n;break;
                case "#~":t=off;end=off+n;break;
            }
        }
        need(t>0&&strings!=0&&blobs!=0,"В DLL нет стандартных таблиц Mono");
        int flags=b.get(t+6);long mask=b.getLong(t+8);
        stringSize=(flags&1)==0?2:4;blobSize=(flags&4)==0?2:4;
        p=t+24;
        for(int i=0;i<64;i++)if(((mask>>>i)&1)!=0){
            rows[i]=b.getInt(p);p+=4;need(rows[i]>=0&&rows[i]<=1000000,"Слишком много записей .NET");
        }
        if((flags&64)!=0)p+=4;
        width[0]=2+stringSize+3*((flags&2)==0?2:4);
        width[1]=coded(2,0,26,35,1)+2*stringSize;
        width[2]=4+2*stringSize+coded(2,2,1,27)+size(4)+size(6);
        width[3]=size(4);width[4]=2+stringSize+blobSize;width[5]=size(6);
        width[6]=8+stringSize+blobSize+size(8);
        need(rows[3]==0&&rows[5]==0&&rows[2]<=30000&&rows[6]<=100000,"Неподдерживаемая таблица типов");
        width[7]=size(8);
        width[8]=4+stringSize;
        width[9]=size(2)+coded(2,2,1,27);
        width[10]=coded(3,2,1,26,6,27)+stringSize+blobSize;
        width[11]=2+coded(2,4,8,23)+blobSize;
        width[12]=coded(5,6,4,1,2,8,9,10,0,14,23,20,17,26,27,32,35,38,39,40,42,44,43)+coded(3,6,10)+blobSize;
        width[13]=coded(1,4,8)+blobSize;
        width[14]=2+coded(2,2,6,32)+blobSize;
        width[15]=6+size(2);
        width[16]=4+size(4);
        width[17]=blobSize;
        need(rows[7]==0&&rows[4]<=100000,"Неподдерживаемая таблица полей");
        for(int i=0;i<=17;i++){offset[i]=p;range(p,(long)width[i]*rows[i],end);p+=width[i]*rows[i];}
    }
    private String str(int p)throws IOException{
        int index=idx(p,stringSize);range(index,1,stringsEnd-strings);
        int a=strings+index,z=a;
        while(z<stringsEnd&&b.get(z)!=0){z++;need(z-a<=1024,"Длинное имя .NET");}
        need(z<stringsEnd,"Обрезанное имя .NET");
        return new String(b.array(),a,z-a,StandardCharsets.UTF_8);
    }
    private static String clean(String s){return s.replaceAll("[^\\p{L}\\p{N}_.$<>]","_");}
    private static final Set<String> KEYWORDS=new HashSet<>(Arrays.asList((
        "abstract as base bool break byte case catch char checked class const continue decimal default delegate do double else enum event explicit extern false finally fixed float for foreach goto if implicit in int interface internal is lock long namespace new null object operator out override params private protected public readonly ref return sbyte sealed short sizeof stackalloc static string struct switch this throw true try typeof uint ulong unchecked unsafe ushort using virtual void volatile while").split(" ")));
    private static String ident(String s){
        String name=s.replaceAll("[^\\p{L}\\p{N}_]","_");
        if(name.isEmpty()||Character.isDigit(name.charAt(0)))name="_"+name;
        return KEYWORDS.contains(name)?"@"+name:name;
    }
    static int compressed(ByteBuffer buf)throws IOException{
        int a=buf.get()&255;
        if(a<128)return a;
        if(a<192)return ((a&63)<<8)|(buf.get()&255);
        need(a<224,"Ошибка индекса CLR");
        return (a&31)<<24|(buf.get()&255)<<16|(buf.get()&255)<<8|(buf.get()&255);
    }
    private ByteBuffer blob(int start,int end,int index)throws IOException{
        range(index,1,end-start);
        ByteBuffer data=ByteBuffer.wrap(b.array(),start+index,end-start-index).slice();
        int len=compressed(data);range(data.position(),len,data.limit());
        data.limit(data.position()+len);return data;
    }
    private String literal(int token)throws IOException{
        need((token>>>24)==0x70,"Ожидалась строка");
        ByteBuffer data=blob(users,usersEnd,token&0xffffff);
        int size=data.remaining()-1;need(size>=0&&size<=8192&&size%2==0,"Слишком длинная строка");
        StringBuilder s=new StringBuilder("\"");
        data.order(ByteOrder.LITTLE_ENDIAN);
        while(data.remaining()>1){
            char c=data.getChar();
            if(c=='"'||c=='\\')s.append('\\').append(c);
            else if(c<32||c==127||c==0x2028||c==0x2029||c==0x85)
                s.append("\\u").append(Integer.toHexString(65536+c).substring(1));
            else s.append(c);
        }
        return s.append('"').toString();
    }
    private int methods(int row){
        return row>rows[2]?rows[6]+1:idx(offset[2]+row*width[2]-size(6),size(6));
    }
    private void emitType(int row)throws IOException{
        int p=offset[2]+(row-1)*width[2];
        String name=str(p+4),ns=str(p+4+stringSize);
        int first=methods(row),last=methods(row+1);
        need(first>=1&&last>=first&&last<=rows[6]+1,"Ошибка диапазона методов .NET");
        if(name.equals("<Module>"))return;
        types++;
        line("\n// "+clean(ns)+(ns.isEmpty()?"":".")+clean(name));
        int field=fields(row),end=fields(row+1);
        need(field>0&&field<=end&&end<=rows[4]+1,"Неверный диапазон полей");
        line("class "+ident(name)+" {");
        for(int n=field;n<end;n++){
            int fp=address(4,n);
            String fn=ident(str(fp+2));
            String declaration;
            try{
                ByteBuffer sig=blob(blobs,blobsEnd,idx(fp+2+stringSize,blobSize));
                need(sig.get()==6&&(u16(fp)&0x40)==0,"Сложное поле");
                declaration=access(u16(fp))+((u16(fp)&16)!=0?"static ":"")+type(sig)+" "+fn+";";
            }catch(IOException|RuntimeException ex){declaration="// "+fn+" — тип или значение недоступны";}
            line("    "+declaration);
        }
        for(int i=first;i<last;i++){
            check();int method=offset[6]+(i-1)*width[6];
            String member=str(method+8),expression;
            try{
                need(!member.startsWith(".")&&b.getInt(method)!=0&&(u16(method+4)&3)==0,"Не IL");
                expression=translate(method,member,first,last,field,end);
            }catch(IOException|RuntimeException e){
                skipped++;line("    // "+clean(member)+" — тело не восстановлено");continue;
            }
            translated++;line("    "+expression);
        }
        line("}");
    }
    private static String type(ByteBuffer sig)throws IOException{
        int n=sig.get()&255;
        if(n==0x1c)return "object";
        String[] names={null,"void","bool","char","sbyte","byte","short","ushort","int","uint","long","ulong","float","double","string"};
        need(n<names.length&&names[n]!=null,"Сложный тип");return names[n];
    }
    private int fields(int row){
        return row>rows[2]?rows[4]+1:idx(offset[2]+row*width[2]-size(6)-size(4),size(4));
    }
    private int address(int table,int row)throws IOException{
        need(row>0&&row<=rows[table],"Неизвестная строка CLR");
        return offset[table]+width[table]*(row-1);
    }
    private static String access(int flags){
        switch(flags&7){
            case 6:return "public ";
            case 4:return "protected ";
            case 3:return "internal ";
            default:return "private ";
        }
    }
    private final class Signature {
        final String result,name;
        final boolean stat;
        final String[] types,args;
        Signature(int m,boolean external)throws IOException{
            int start=m+(external?width[10]-stringSize-blobSize:8);
            name=ident(str(start));
            ByteBuffer sig=blob(blobs,blobsEnd,idx(start+stringSize,blobSize));
            int kind=sig.get()&255;need((kind&~32)==0,"Сложная сигнатура");stat=(kind&32)==0;
            int argc=compressed(sig);need(argc<=64,"Слишком много параметров");
            result=type(sig);types=new String[argc];args=new String[argc];
            for(int i=0;i<argc;i++){types[i]=type(sig);args[i]="arg"+i;}
            if(external)return;
            int first=idx(m+width[6]-size(8),size(8));
            int end=m+width[6]<offset[7]?idx(m+2*width[6]-size(8),size(8)):rows[8]+1;
            need(first>0&&end>=first&&end-first<=argc+1,"Параметры метода");
            Set<String> used=new HashSet<>();
            for(int i=first;i<end;i++){
                int p=address(8,i),seq=u16(p+2);
                if(seq==0||seq>argc)continue;
                String original=str(p+4);
                if(!original.isEmpty()&&used.add(ident(original)))args[seq-1]=ident(original);
            }
        }
        String declaration(int flags){
            StringBuilder d=new StringBuilder(access(flags));
            if(stat)d.append("static ");
            d.append(result).append(' ').append(name).append('(');
            for(int i=0;i<args.length;i++){
                if(i>0)d.append(", ");d.append(types[i]).append(' ').append(args[i]);
            }
            return d.append(") {").toString();
        }
    }
    private String[] locals(int token)throws IOException{
        if(token==0)return new String[0];
        need((token>>>24)==17,"Нет типов локальных переменных");
        int p=address(17,token&0xffffff);
        ByteBuffer sig=blob(blobs,blobsEnd,idx(p,blobSize));
        need(sig.get()==7,"Неизвестная сигнатура");
        int n=compressed(sig);need(n<=128,"Число переменных");
        String[] types=new String[n];
        for(int i=0;i<n;i++)types[i]=type(sig);
        return types;
    }
    private static String coerce(String type,String value){
        if(type.equals("bool")&&(value.equals("0")||value.equals("1")))return value.equals("1")?"true":"false";
        return value;
    }
    private static final class Lines {
        final TreeMap<Integer,String> statements=new TreeMap<>();
        final Map<Integer,Integer> conditional=new HashMap<>();
        final TreeSet<Integer> marks=new TreeSet<>();
        final Set<Integer> entry=new HashSet<>();
        int length,handler=-1,after=-1,leaves;
        String catchType;
        void add(int at,String line)throws IOException{
            need(line.length()<=32768&&(length+=line.length())<256*1024,"Слишком длинный метод");
            statements.put(at,line);
        }
        String label(int at)throws IOException{
            need(at>=0&&at<16384,"Переход вне метода");marks.add(at);return "L"+at;
        }
        String finish(String signature,String[] locals)throws IOException{
            need(entry.containsAll(marks),"Переход с непустым стеком");
            // Fold a conditional skip over a single return, preserving all other targets.
            for(Map.Entry<Integer,Integer> jump:conditional.entrySet()){
                int at=jump.getKey(),to=jump.getValue();
                Integer next=statements.higherKey(at);
                if(next==null||next>=to||!statements.get(next).startsWith("return "))continue;
                Integer target=statements.higherKey(next);
                if(target==null||target<to)continue;
                Integer label=marks.higher(at);
                if(label!=null&&label<=next)continue;
                String branch=statements.get(at),suffix="goto L"+to+";";
                if(!branch.endsWith(suffix))continue;
                statements.put(at,"if (!"+branch.substring(3,branch.length()-suffix.length()-1)+") "+statements.remove(next));
            }
            Set<Integer> referenced=new HashSet<>();
            java.util.regex.Pattern label=java.util.regex.Pattern.compile("goto L([0-9]{1,5});");
            for(String line:statements.values()){
                java.util.regex.Matcher match=label.matcher(line);
                while(match.find())referenced.add(Integer.parseInt(match.group(1)));
            }
            marks.retainAll(referenced);
            StringBuilder result=new StringBuilder(signature);
            for(int i=0;i<locals.length;i++)result.append("\n        ").append(locals[i]).append(" v").append(i)
                .append(" = default(").append(locals[i]).append(");");
            TreeSet<Integer> positions=new TreeSet<>(statements.keySet());positions.addAll(marks);
            if(handler>0){
                need(leaves==2&&entry.contains(handler)&&entry.contains(after),"Неполный try/catch");
                positions.add(0);positions.add(handler);positions.add(after);
            }
            for(int pc:positions){
                if(handler>0){
                    if(pc==0)result.append("\n        try {");
                    if(pc==handler)result.append("\n        } catch (").append(catchType).append(") {");
                    if(pc==after)result.append("\n        }");
                }
                if(marks.contains(pc))result.append("\n    L").append(pc).append(':');
                if(statements.containsKey(pc))result.append(pc<after?"\n            ":"\n        ").append(statements.get(pc));
            }
            return result.append("\n    }").toString();
        }
    }
    private String translate(int m,String name,int first,int end,int field,int fieldEnd)throws IOException{
        Signature sig=new Signature(m,false);
        int pos=map(b.getInt(m),1),flags=b.get(pos)&255,length,localToken=0;
        boolean extra=false;
        if((flags&3)==2){length=flags>>>2;pos++;}
        else{
            int header=u16(pos);
            extra=(flags&8)!=0;
            need((flags&3)==3&&(header>>>12)>=3,"Сложное тело");
            length=b.getInt(pos+4);localToken=b.getInt(pos+8);pos+=4*(header>>>12);
        }
        need(length>0&&length<=16384,"Размер IL");
        range(pos,length,b.limit());
        String[] local=locals(localToken);
        ByteBuffer il=ByteBuffer.wrap(b.array(),pos,length).slice().order(ByteOrder.LITTLE_ENDIAN);
        Deque<String> stack=new ArrayDeque<>();
        Lines lines=new Lines();int returns=0;
        // One small EH table, a single typed catch, both exits at the same continuation.
        if(extra){
            int z=(pos+length+3)&~3;range(z,16,b.limit());
            need(b.getInt(z)==0x1001&&b.getInt(z+4)==0,"Сложный обработчик исключений");
            lines.handler=u16(z+9);
            lines.after=lines.handler+(b.get(z+11)&255);
            need(lines.handler>0&&lines.handler==(b.get(z+8)&255)&&lines.after>lines.handler
                &&lines.after<length&&il.get(lines.handler)==0x26,"Форма try/catch");
            int token=b.getInt(z+12);need(token>>>24==1,"Тип исключения");
            int ref=address(1,token&0xffffff)+width[1]-2*stringSize;
            String simple=str(ref);
            need("System".equals(str(ref+stringSize))&&simple.matches("[A-Za-z0-9_]*Exception"),"Тип исключения");
            lines.catchType="System."+simple;
        }
        while(il.hasRemaining()){
            int pc=il.position();if(stack.isEmpty())lines.entry.add(pc);
            int op=il.get()&255;
            if(extra){
                need(op<0x2b||op>0x45,"Переход в try/catch");
                if(pc==lines.handler&&op==0x26)continue;
                if(op==0xdd||op==0xde){
                    int delta=op==0xdd?il.getInt():il.get();
                    need(stack.isEmpty()&&il.position()==(lines.leaves==0?lines.handler:lines.after)
                        &&(long)il.position()+delta==lines.after,"Выход из try/catch");
                    lines.leaves++;continue;
                }
                need(op!=0x2a||pc>=lines.after,"Возврат из try/catch");
            }
            if(op==0)continue;
            if(op==0x2a){
                need(stack.size()==(sig.result.equals("void")?0:1),"Стек возврата");
                lines.add(pc,stack.isEmpty()?"return;":"return "+coerce(sig.result,stack.pop())+";");
                returns++;continue;
            }
            String v;
            if(op>=2&&op<=5||op==14||op==16){
                int n=(op>=14?il.get()&255:op-2)-(sig.stat?0:1);
                need(n>=-1&&n<sig.args.length,"Номер параметра");
                if(op==16){need(n>=0,"this");lines.add(pc,sig.args[n]+" = "+coerce(sig.types[n],stack.pop())+";");continue;}
                v=n<0?"this":sig.args[n];
            }else if(op>=6&&op<=13||op==17||op==19){
                int n=op>=17?il.get()&255:(op-6)%4;
                need(n<local.length,"Номер переменной");v="v"+n;
                if(op>=10&&op<=13||op==19){lines.add(pc,v+" = "+coerce(local[n],stack.pop())+";");continue;}
            }else if(op==0x14)v="null";
            else if(op>=0x15&&op<=0x1e)v=""+(op-0x16);
            else if(op==0x1f)v=""+il.get();
            else if(op==0x20)v=""+il.getInt();
            else if(op==0x21)v=il.getLong()+"L";
            else if(op==0x22){float f=il.getFloat();need(Float.isFinite(f),"Float");v=f+"f";}
            else if(op==0x23){double d=il.getDouble();need(Double.isFinite(d),"Double");v=d+"d";}
            else if(op==0x72)v=literal(il.getInt());
            else if(op==0x65||op==0x66)v=(op==0x65?"-(":"~(")+stack.pop()+")";
            else if(op>=0x67&&op<=0x6e){
                String cast=new String[]{"sbyte","short","int","long","float","double","uint","ulong"}[op-0x67];
                v="("+cast+")("+stack.pop()+")";
            }else if(op==0x25){
                v=stack.element();need(v.matches("this|@?[A-Za-z0-9_]+"),"Повторное вычисление");
            }else if(op>=0x7b&&op<=0x80){
                int token=il.getInt(),row=token&0xffffff;
                need(token>>>24==4&&row>=field&&row<fieldEnd,"Внешнее поле");
                int fp=address(4,row);
                v=ident(str(fp+2));boolean store=op==0x7d||op==0x80;
                need(op!=0x7c&&op!=0x7f&&(u16(fp)&0x40)==0,"Адрес поля");
                String value=store?stack.pop():null;
                if(op<0x7e)v=stack.pop()+"."+v;
                if(store){lines.add(pc,v+" = "+value+";");continue;}
            }else if(op==0x28||op==0x6f){
                int token=il.getInt(),kind=token>>>24,row=token&0xffffff;
                need((kind==6&&row>=first&&row<end)||kind==10,"Вызов другого класса");
                int callee=address(kind,row);
                Signature target=new Signature(callee,kind==10);
                String prefix="";
                if(kind==10){
                    int parent=idx(callee,width[10]-stringSize-blobSize);
                    need((parent&7)==1,"Сложный тип вызова");
                    int ref=address(1,parent>>>3)+width[1]-2*stringSize;
                    String cls=str(ref);
                    need("System".equals(str(ref+stringSize))&&Arrays.asList("Math","String","Convert","MathF").contains(cls),"Внешняя библиотека");
                    need(!target.name.equals("_ctor"),"Конструктор");
                    prefix="System."+cls+".";
                }
                String[] argv=new String[target.types.length];
                int size=0;
                for(int i=argv.length-1;i>=0;i--){
                    argv[i]=coerce(target.types[i],stack.pop());need((size+=argv[i].length())<16384,"Вызов");
                }
                if(!target.stat)prefix=stack.pop()+".";
                v=prefix+target.name+"("+String.join(", ",argv)+")";
                if(target.result.equals("void")){lines.add(pc,v+";");continue;}
            }else if(op>=0x2b&&op<=0x44){
                int branch=op>=0x38?op-0x38:op-0x2b;
                int delta=op>=0x38?il.getInt():il.get();
                long jump=(long)il.position()+delta;range(jump,1,length);
                int to=(int)jump;
                if(branch==0&&!stack.isEmpty()&&stack.size()==1&&il.get(to)==0x2a&&!sig.result.equals("void")){
                    lines.add(pc,"return "+coerce(sig.result,stack.pop())+";");returns++;continue;
                }
                String condition="";
                if(branch==1||branch==2){
                    String value=stack.pop();
                    boolean bool=false;
                    for(int i=0;i<sig.args.length;i++)if(value.equals(sig.args[i])&&sig.types[i].equals("bool"))bool=true;
                    for(int i=0;i<local.length;i++)if(value.equals("v"+i)&&local[i].equals("bool"))bool=true;
                    condition="if ("+(bool?(branch==1?"!":"")+value:value+(branch==1?" == 0":" != 0"))+") ";
                }else if(branch!=0){
                    need(branch<=8,"Беззнаковое условие");
                    String right=stack.pop(),left=stack.pop();
                    String cmp=new String[]{"==",">=",">","<=","<","!="}[branch-3];
                    condition="if ("+left+" "+cmp+" "+right+") ";
                }
                need(stack.isEmpty(),"Слияние значений");if(branch!=0)lines.conditional.put(pc,to);lines.add(pc,condition+"goto "+lines.label(to)+";");continue;
            }else if(op==0x45){
                int count=il.getInt();need(count>=0&&count<=256&&stack.size()==1,"Таблица switch");
                int base=il.position()+count*4;
                StringBuilder cases=new StringBuilder("switch ("+stack.pop()+") {");
                for(int i=0;i<count;i++){
                    long to=(long)base+il.getInt();range(to,1,length);
                    cases.append("\n            case ").append(i).append(": goto ").append(lines.label((int)to)).append(';');
                }
                lines.add(pc,cases.append("\n        }").toString());continue;
            }else{
                String[] ops={"+","-","*","/",null,"%",null,"&","|","^","<<",">>"};
                String sign=null;
                if(op>=0x58&&op<=0x63)sign=ops[op-0x58];
                if(op==0xfe){
                    int next=il.get()&255;
                    sign=next==1?"==":next==2?">":next==4?"<":null;
                }
                need(sign!=null,"Сложный IL");
                String right=stack.pop(),left=stack.pop();
                v="("+left+" "+sign+" "+right+")";
            }
            need(v.length()<=16384&&stack.size()<=64,"Слишком сложное выражение");
            stack.push(v);
        }
        need(returns>0&&stack.isEmpty(),"Нет return");
        return lines.finish(sig.declaration(u16(m+6)),local);
    }
}
