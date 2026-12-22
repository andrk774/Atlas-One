package ru.lab;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.security.MessageDigest;
import java.util.*;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

final class LocalTools {
    static String utf8(byte[] raw)throws IOException{
        try{return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(raw)).toString();}
        catch(CharacterCodingException ex){throw new IOException("Ожидается текст в UTF-8. Бинарные файлы можно сравнить по SHA-256.");}
    }
    static String hash(InputStream in)throws Exception{
        MessageDigest h=MessageDigest.getInstance("SHA-256");
        byte[] b=new byte[65536];int n;
        while((n=in.read(b))!=-1){if(Thread.interrupted())throw new InterruptedIOException();h.update(b,0,n);}
        StringBuilder s=new StringBuilder();
        for(byte v:h.digest())s.append(String.format(Locale.ROOT,"%02x",v&255));
        return s.toString();
    }
    static String hash(String text)throws Exception{return hash(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));}
    static String diff(String left,String right)throws Exception{
        if(left.equals(right))return "Файлы совпадают\nSHA-256\n"+hash(left);
        String[] a=left.split("\n",-1),b=right.split("\n",-1);
        int start=0,m=a.length,n=b.length;
        while(start<m&&start<n&&a[start].equals(b[start]))start++;
        while(m>start&&n>start&&a[m-1].equals(b[n-1])){m--;n--;}
        int rows=m-start+1,cols=n-start+1;
        boolean exact=(long)rows*cols<=3000000L;
        int[] lengths=exact?new int[rows*cols]:null;
        if(exact)for(int i=m-1;i>=start;i--)for(int j=n-1;j>=start;j--){
            int q=(i-start)*cols+j-start;
            lengths[q]=a[i].equals(b[j])?1+lengths[q+cols+1]:Math.max(lengths[q+1],lengths[q+cols]);
        }
        StringBuilder out=new StringBuilder("− Редактор   + Второй файл\n");
        if(!exact)out.append("Большой фрагмент сравнивается по номерам строк.\n");
        int i=start,j=start;
        while(i<m||j<n){
            if(out.length()>80000){out.append("… Показана часть отличий\n");break;}
            if(i<m&&j<n&&a[i].equals(b[j])){i++;j++;continue;}
            int q=(i-start)*cols+j-start;
            if(j>=n||i<m&&(exact?lengths[q+cols]>=lengths[q+1]:i<=j))line(out,"−",i,a[i++]);
            else line(out,"+",j,b[j++]);
        }
        return out+"\nSHA-256  A\n"+hash(left)+"\n\nSHA-256  B\n"+hash(right);
    }
    static void line(StringBuilder out,String sign,int number,String text){
        out.append(sign).append(' ').append(number+1).append("  ").append(text.replace("\r","␍")).append('\n');
    }
    static final class Profile extends DefaultHandler {
        static final Set<String> KEYS=new HashSet<>(Arrays.asList("publishaot","publishtrimmed","selfcontained","publishselfcontained","publishsinglefile","publishreadytorun","runtimeidentifier","runtimeidentifiers","targetframework","targetframeworks","outputtype","invariantglobalization","isaotcompatible","publishprotocol","stripSymbols".toLowerCase(Locale.ROOT),"configuration","enableaotanalyzer","enabletrimanalyzer","trimmode"));
        final Map<String,String> props=new LinkedHashMap<>();
        StringBuilder report=new StringBuilder(),value=new StringBuilder();
        int depth,conditional;boolean root;
        String condition="";
        final Map<String,Map<String,String>> byConfig=new LinkedHashMap<>();
        @Override public void startElement(String ns,String local,String q,Attributes attrs)throws SAXException{
            if(++depth>80)throw new SAXException("Слишком много вложенных элементов");
            if(depth==1&&!"Project".equals(local))throw new SAXException("Ожидается XML с корневым элементом Project");
            if(depth==2)root="PropertyGroup".equals(local);
            if(conditional==0&&attrs.getValue("Condition")!=null){
                conditional=depth;condition=attrs.getValue("Condition").replace(" ","").replace("'","").toLowerCase(Locale.ROOT);
            }else if(conditional!=0&&attrs.getValue("Condition")!=null)condition="nested";
            if("Import".equals(local)||"Choose".equals(local))report.append("• Внешнее или условное правило пропущено\n");
            value.setLength(0);
        }
        @Override public void characters(char[] buf,int off,int n){if(value.length()<1024)value.append(buf,off,Math.min(n,1024));}
        @Override public void endElement(String ns,String local,String q){
            String key=local.toLowerCase(Locale.ROOT),v=value.toString().trim();
            if(depth==3&&root&&KEYS.contains(key)){
                boolean dynamic=conditional!=0||v.contains("$(")||v.contains("@(");
                report.append(local).append(" = ").append(v).append(dynamic?"  • зависит от условий\n":"\n");
                if(!dynamic)props.put(key,v.toLowerCase(Locale.ROOT));
                if(conditional!=0){
                    if((condition.equals("$(configuration)==debug")||condition.equals("$(configuration)==release"))&&!v.contains("$(")&&!v.contains("@(")){
                        byConfig.computeIfAbsent(condition.substring(condition.indexOf("==")+2),n->new LinkedHashMap<>()).put(key,v);
                    }else report.append("  • условие MSBuild не вычислено\n");
                }
            }
            if(conditional==depth)conditional=0;
            depth--;
        }
        void read(String xml)throws Exception{
            if(xml.contains("<!DOCTYPE")||xml.contains("<!ENTITY"))throw new IOException("DTD и внешние сущности отключены");
            SAXParserFactory f=SAXParserFactory.newInstance();f.setNamespaceAware(true);f.setValidating(false);
            XMLReader reader=f.newSAXParser().getXMLReader();
            reader.setEntityResolver((a,b)->{throw new SAXException("Внешние файлы отключены");});
            reader.setContentHandler(this);reader.setErrorHandler(this);
            reader.parse(new InputSource(new StringReader(xml.startsWith("\ufeff")?xml.substring(1):xml)));
        }
        String get(String key){return props.getOrDefault(key,"");}
        boolean yes(String key){return get(key).equals("true");}
        String summary(){
            StringBuilder s=new StringBuilder("NATIVE AOT\n");
            s.append(yes("publishaot")?"PublishAot включён явно.\n":"Включение PublishAot не подтверждено.\n");
            if(get("runtimeidentifier").isEmpty())s.append("• Уточните RuntimeIdentifier для целевой ОС и архитектуры.\n");
            if("false".equals(get("publishtrimmed")))s.append("⚠ PublishTrimmed=false несовместим с Native AOT.\n");
            if("false".equals(get("selfcontained"))||"false".equals(get("publishselfcontained")))s.append("⚠ Для Native AOT нужна автономная публикация.\n");
            if(yes("publishsinglefile"))s.append("⚠ Уберите PublishSingleFile для Native AOT.\n");
            if(yes("publishreadytorun"))s.append("• Проверьте лишний параметр PublishReadyToRun.\n");
            if(!get("targetframework").matches("net([7-9]|[1-9][0-9]+)\\..*"))s.append("• Проверьте целевую платформу .NET 7+ и поддержку RID.\n");
            if("library".equals(get("outputtype")))s.append("• Для нативной библиотеки проверьте NativeLib и экспорт функций.\n");
            for(Map.Entry<String,Map<String,String>> group:byConfig.entrySet()){
                s.append("\n").append(group.getKey().toUpperCase(Locale.ROOT)).append(" · явные условия\n");
                for(Map.Entry<String,String> row:group.getValue().entrySet())s.append(row.getKey()).append(" = ").append(row.getValue()).append('\n');
            }
            return s+"\nСВОЙСТВА\n"+report+"\nПроверены явные значения. Условия, SDK, импорты и параметры командной строки не вычислялись. MSBuild не запускался.";
        }
    }
}
