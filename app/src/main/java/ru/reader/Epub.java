package ru.reader;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.net.URI;
import java.util.*;
import java.util.zip.*;

/** Text-only EPUB. Respect spine order and never load external resources. */
final class Epub {
    private static final int LIMIT=4_000_000;
    private final ZipFile zip;
    private int remaining=LIMIT;
    private Epub(ZipFile zip){this.zip=zip;}
    static String read(File cache,InputStream source)throws Exception{return read(cache,source,null);}
    static String read(File cache,InputStream source,NavigableMap<Integer,Integer> chapters)throws Exception{
        if(source==null)throw new IOException("Нет доступа к книге");
        try(BufferedInputStream in=new BufferedInputStream(source)){
            in.mark(4);int first=in.read(),second=in.read();in.reset();
            if(first!='P'||second!='K')return Desk.text(in);
            File tmp=File.createTempFile("book-",".epub",cache);
            try{
                try(OutputStream out=new FileOutputStream(tmp)){
                    byte[] block=new byte[32768];int n;long size=0;
                    while((n=in.read(block))!=-1){
                        if((size+=n)>100L*1024*1024)throw new IOException("EPUB больше 100 МиБ");
                        out.write(block,0,n);
                    }
                }
                try(ZipFile z=new ZipFile(tmp)){return new Epub(z).text(chapters);}
            }finally{tmp.delete();}
        }
    }
    private XmlPullParser xml(String path)throws Exception{
        ZipEntry item=zip.getEntry(path);
        if(item==null||item.isDirectory())throw new IOException("В EPUB отсутствует документ");
        if(item.getSize()<0||item.getSize()>remaining)throw new IOException("Текст EPUB больше 4 МБ");
        String body=Desk.text(zip.getInputStream(item));remaining-=item.getSize();
        if(body.contains("<!ENTITY")||body.contains("<!DOCTYPE")&&!body.contains("<!DOCTYPE html>"))
            throw new IOException("Описание DTD не поддерживается");
        XmlPullParser x=Xml.newPullParser();
        x.setInput(new StringReader(body.replace("<!DOCTYPE html>","").replace("&nbsp;"," ")));
        return x;
    }
    private String text(NavigableMap<Integer,Integer> chapters)throws Exception{
        XmlPullParser x=xml("META-INF/container.xml");
        String opf=null;
        for(int e=x.next();e!=XmlPullParser.END_DOCUMENT;e=x.next())if(e==XmlPullParser.START_TAG&&"rootfile".equals(x.getName())){
            opf=x.getAttributeValue(null,"full-path");break;
        }
        if(opf==null)throw new IOException("Нет оглавления EPUB");
        Map<String,String> files=new HashMap<>();List<String> spine=new ArrayList<>();
        x=xml(opf);
        for(int e=x.next();e!=XmlPullParser.END_DOCUMENT;e=x.next()){
            if(e!=XmlPullParser.START_TAG)continue;
            if("item".equals(x.getName())){
                String type=x.getAttributeValue(null,"media-type");
                if("application/xhtml+xml".equals(type)||"text/html".equals(type))
                    files.put(x.getAttributeValue(null,"id"),x.getAttributeValue(null,"href"));
            }
            if("itemref".equals(x.getName()))spine.add(x.getAttributeValue(null,"idref"));
            if(spine.size()>2000||files.size()>4000)throw new IOException("Слишком много глав");
        }
        StringBuilder result=new StringBuilder();
        int chapter=0;
        for(String id:spine){
            ++chapter;
            String ref=files.get(id);if(ref==null)continue;
            URI uri=new URI(null,null,opf,null).resolve(ref);
            if(uri.isAbsolute()||uri.getAuthority()!=null||uri.getPath().startsWith("/"))continue;
            x=xml(uri.getPath());
            if(chapters!=null)chapters.put(result.length(),chapter);
            boolean body=false;int skip=0;
            for(int e=x.next();e!=XmlPullParser.END_DOCUMENT;e=x.next()){
                String tag=x.getName();
                if(e==XmlPullParser.START_TAG&&"body".equals(tag))body=true;
                if(!body)continue;
                if(skip>0){if(e==XmlPullParser.END_TAG&&x.getDepth()==skip)skip=0;continue;}
                if(e==XmlPullParser.START_TAG&&("style".equals(tag)||"script".equals(tag))){skip=x.getDepth();continue;}
                if(e==XmlPullParser.TEXT)result.append(x.getText());
                if(e==XmlPullParser.START_TAG&&"br".equals(tag)||e==XmlPullParser.END_TAG&&tag.matches("p|div|h[1-6]|li|body"))result.append('\n');
                if(e==XmlPullParser.END_TAG&&"body".equals(tag))body=false;
            }
        }
        if(result.toString().trim().isEmpty())throw new IOException("Нет читаемых глав EPUB");
        return result.toString();
    }
}
