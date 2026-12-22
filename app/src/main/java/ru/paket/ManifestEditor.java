package ru.paket;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/** Update values of existing binary XML attributes. Preserve unknown chunks, namespaces and IDs. */
final class ManifestEditor {
    static final String PATH="AndroidManifest.xml";
    static List<String> references(String xml){
        Set<String> refs=new LinkedHashSet<>();
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("@(?:0x[0-9A-Fa-f]{8}|string/[a-zA-Z0-9_.]+)").matcher(xml);
        while(m.find())refs.add(m.group());
        return new ArrayList<>(refs);
    }
    static String source(String key,String language,Map<String,String> translations){
        String base=translations.getOrDefault("default","Нет базового значения");
        String value=translations.get(language);
        if(value==null&&language.contains("-"))value=translations.get(language.split("-",2)[0]);
        return key+"\nЯзык • "+language+"\n"+(value==null?"Используется базовое значение":value)+"\n\nПо умолчанию\n"+base;
    }
    private static final String ANDROID="http://schemas.android.com/apk/res/android";
    private static final String SHAPE="Сохраните исходные теги, порядок и набор атрибутов. Можно менять значения.";
    private static final class Tag{
        final String name;
        final int depth;
        final Map<String,String> values=new TreeMap<>();
        Tag(int depth,String name){this.depth=depth;this.name=name;}
    }
    private static List<Tag> parse(String text)throws Exception{
        if(text.length()>ApkIndex.TEXT||text.contains("<!DOCTYPE")||text.contains("<!ENTITY"))
            throw new IOException("Недопустимый размер XML или объявление DTD");
        SAXParserFactory f=SAXParserFactory.newInstance();f.setNamespaceAware(true);
        f.setValidating(false);
        XMLReader reader=f.newSAXParser().getXMLReader();
        List<Tag> tags=new ArrayList<>();
        DefaultHandler handler=new DefaultHandler(){
            int depth;
            @Override public InputSource resolveEntity(String pub,String system)throws SAXException{throw new SAXException("Внешние сущности отключены");}
            @Override public void startElement(String uri,String name,String q,Attributes a)throws SAXException{
                if(depth>128||tags.size()>=20000)throw new SAXException("Слишком сложный XML");
                Tag t=new Tag(depth++,uri+"|"+name);
                for(int j=0;j<a.getLength();j++)
                    t.values.put(a.getURI(j)+"|"+a.getLocalName(j),a.getValue(j));
                tags.add(t);
            }
            @Override public void endElement(String u,String n,String q){depth--;}
            @Override public void characters(char[] ch,int off,int len)throws SAXException{
                for(int i=off;i<off+len;i++)if(!Character.isWhitespace(ch[i]))throw new SAXException(SHAPE);
            }
        };
        reader.setEntityResolver(handler);reader.setContentHandler(handler);reader.setErrorHandler(handler);
        reader.parse(new InputSource(new StringReader(text)));return tags;
    }
    private static void same(Tag old,Tag next)throws IOException{
        if(!old.name.equals(next.name)||old.depth!=next.depth||!old.values.keySet().equals(next.values.keySet()))throw new IOException(SHAPE);
    }
    private static void length(ByteArrayOutputStream out,int n){
        if(n>=128)out.write((n>>8)|128);out.write(n&255);
    }
    private static void append(ByteArrayOutputStream out,String s,boolean eight)throws IOException{
        byte[] data=s.getBytes(eight?StandardCharsets.UTF_8:StandardCharsets.UTF_16LE);
        if(s.length()>32767||eight&&data.length>32767)throw new IOException("Слишком длинное значение XML");
        if(eight){length(out,s.length());length(out,data.length);}
        else{out.write(s.length()&255);out.write(s.length()>>8);}
        out.write(data);out.write(0);if(!eight)out.write(0);
    }
    private static int number(int type,String name,String v)throws IOException{
        try{
            if(type==18){
                if(v.equals("true"))return -1;if(v.equals("false"))return 0;
            }else if(type==16||type==17){
                long n=Long.decode(v);
                if(n>=Integer.MIN_VALUE&&n<=0xffffffffL){
                    if(name.equals("versionCode")&&(n<1||n>Integer.MAX_VALUE))throw new IOException("Неверный versionCode");
                    return (int)n;
                }
            }else if((type==1||type==7)&&v.matches("@0x[0-9a-fA-F]{8}"))return (int)Long.parseLong(v.substring(3),16);
        }catch(NumberFormatException ignored){}
        throw new IOException("Проверьте тип и значение атрибута "+name);
    }
    static byte[] compile(ApkIndex apk,String xml)throws IOException{
        try{
            byte[] bytes=apk.bytes(PATH,8<<20);
            ApkIndex.Binary b=new ApkIndex.Binary(bytes);
            if(b.u(0)!=3)throw new IOException("Для сборки нужен двоичный манифест Android");
            List<Tag> before=parse(b.xml()),after=parse(xml);
            if(before.size()!=after.size())throw new IOException(SHAPE);
            int pos=0,base=b.u(2);ApkIndex.Binary.Pool pool=b.new Pool(base,bytes.length);
            if(b.i(base+12)!=0)throw new IOException("Форматированный пул XML не поддерживается");
            ByteArrayOutputStream extra=new ByteArrayOutputStream();
            List<Integer> offsets=new ArrayList<>();boolean changed=false;
            for(int at=pool.stop,next;at<bytes.length;at=next){
                ApkIndex.alive();next=b.end(at,bytes.length);if(b.u(at)!=258)continue;
                Tag old=before.get(pos),updated=after.get(pos++);same(old,updated);
                int p=at+b.u(at+2),first=p+b.u(p+8);
                for(int j=0;j<b.u(p+12);j++){
                    int a=first+j*b.u(p+10);
                    String name=pool.get(b.i(a+4)),ns=pool.get(b.i(a)),id=ns+"|"+name;
                    String v=updated.values.get(id);
                    if(v==null)throw new IOException(SHAPE);
                    if(v.equals(old.values.get(id)))continue;
                    if(old.name.equals("|manifest")&&name.equals("package"))throw new IOException("Имя пакета должно остаться прежним");
                    int type=b.octet(a+15);
                    if(type==3||((type==1||type==7)&&ns.equals(ANDROID)&&name.equals("label")&&!v.startsWith("@"))){
                        int index=pool.count+offsets.size();offsets.add(pool.stop-pool.start+extra.size());
                        append(extra,v,pool.eight);b.b.putInt(a+8,index);b.b.put(a+15,(byte)3);b.b.putInt(a+16,index);
                    }else{
                        b.b.putInt(a+8,-1);b.b.putInt(a+16,number(type,name,v));
                    }
                    changed=true;
                }
            }
            if(!changed)throw new IOException("Измените значение атрибута. Пробелы и комментарии не меняют APK.");
            while(extra.size()%4!=0)extra.write(0);
            int indexEnd=pool.offsets+pool.count*4,shift=offsets.size()*4,delta=shift+extra.size();
            ByteBuffer result=ByteBuffer.allocate(bytes.length+delta).order(ByteOrder.LITTLE_ENDIAN);
            result.put(bytes,0,indexEnd);for(int off:offsets)result.putInt(off);
            result.put(bytes,indexEnd,pool.stop-indexEnd);result.put(extra.toByteArray());result.put(bytes,pool.stop,bytes.length-pool.stop);
            result.putInt(4,b.i(4)+delta);result.putInt(base+4,b.i(base+4)+delta);
            result.putInt(base+8,pool.count+offsets.size());result.putInt(base+16,b.i(base+16)&~1);result.putInt(base+20,b.i(base+20)+shift);
            List<Tag> decoded=parse(new ApkIndex.Binary(result.array()).xml());
            if(decoded.size()!=after.size())throw new IOException(SHAPE);
            for(int i=0;i<after.size();i++){
                same(after.get(i),decoded.get(i));
                if(!after.get(i).values.equals(decoded.get(i).values))throw new IOException("После записи XML значение изменилось. Сохраните исходный формат чисел.");
            }
            return result.array();
        }catch(IOException ex){throw ex;}
        catch(SAXParseException ex){throw new IOException("XML, строка "+ex.getLineNumber()+", столбец "+ex.getColumnNumber()+" · "+ex.getMessage(),ex);}
        catch(Exception ex){throw new IOException("Не удалось записать манифест · "+ex.getMessage(),ex);}
    }
}
