package ru.reader;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.net.URI;
import java.util.*;
import java.util.zip.*;

/** Text-only EPUB. Respect spine order and never load external resources. */
public final class Epub {
    private static final int LIMIT=4_000_000;
    private final ZipFile zip;
    private int remaining=LIMIT;
    private Epub(ZipFile zip){this.zip=zip;}
    static boolean zipHeader(byte[] sample){
        return sample.length>=4&&sample[0]=='P'&&sample[1]=='K'&&
            (sample[2]==3&&sample[3]==4||sample[2]==5&&sample[3]==6||sample[2]==7&&sample[3]==8);
    }
    public static String read(File cache,InputStream source)throws Exception{return read(cache,source,null);}
    static String read(File cache,InputStream source,NavigableMap<Integer,Integer> chapters)throws Exception{
        return read(cache,source,chapters,"UTF-8",null);
    }
    static final class Notes{
        final Map<String,String> bodies=new HashMap<>();
        final Map<Integer,String> links=new HashMap<>();
        final Map<Integer,Map<String,String>> paragraphs=new HashMap<>();
        void paragraph(int index,int start,String text){
            if(links.isEmpty())return;
            int pos=text.indexOf('〔');
            while(pos>=0){
                int end=text.indexOf('〕',pos);
                if(end<0)return;
                String target=links.get(start+pos);
                if(target!=null&&bodies.containsKey(target))paragraphs.computeIfAbsent(index,k->new LinkedHashMap<>())
                    .put(text.substring(pos,end+1),bodies.get(target));
                pos=text.indexOf('〔',end+1);
            }
        }
    }
    static String read(File cache,InputStream source,NavigableMap<Integer,Integer> chapters,String encoding,Notes notes)throws Exception{
        if(source==null)throw new IOException("Нет доступа к книге");
        try(BufferedInputStream in=new BufferedInputStream(source)){
            byte[] header=new byte[4];
            in.mark(header.length);
            for(int i=0;i<header.length;i++){
                int b=in.read();if(b<0)break;
                header[i]=(byte)b;
            }
            in.reset();
            if(!zipHeader(header))return Desk.text(in,encoding);
            File tmp=File.createTempFile("book-",".epub",cache);
            try{
                try(OutputStream out=new FileOutputStream(tmp)){
                    byte[] block=new byte[32768];int n;long size=0;
                    while((n=in.read(block))!=-1){
                        if((size+=n)>100L*1024*1024)throw new IOException("EPUB больше 100 МиБ");
                        out.write(block,0,n);
                    }
                }
                try(ZipFile z=new ZipFile(tmp)){return new Epub(z).text(chapters,notes);}
            }finally{tmp.delete();}
        }
    }
    private XmlPullParser xml(String path)throws Exception{
        ZipEntry item=zip.getEntry(path);
        if(item==null||item.isDirectory())throw new IOException("В EPUB отсутствует документ");
        if(item.getSize()<0||item.getSize()>remaining)throw new IOException("Текст EPUB больше 4 МБ");
        String body=Desk.text(zip.getInputStream(item));remaining-=item.getSize();
        body=body.replace("<!DOCTYPE html>","");
        if(body.contains("<!ENTITY")||body.contains("<!DOCTYPE"))
            throw new IOException("Описание DTD не поддерживается");
        XmlPullParser x=Xml.newPullParser();
        x.setInput(new StringReader(body.replace("&nbsp;"," ")));
        return x;
    }
    private String text(NavigableMap<Integer,Integer> chapters,Notes notes)throws Exception{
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
        int chapter=0,valid=0;
        for(String id:spine){
            ++chapter;
            String ref=files.get(id);
            URI uri=ref==null?null:new URI(null,null,opf,null).resolve(ref);
            if(uri==null||uri.isAbsolute()||uri.getAuthority()!=null||uri.getPath()==null||
                    uri.getPath().startsWith("/")||zip.getEntry(uri.getPath())==null){
                if(chapters!=null)chapters.put(result.length(),chapter);
                result.append("[Глава ").append(chapter).append(" недоступна]\n");
                if(result.length()>LIMIT)throw new IOException("Превышен размер EPUB");
                continue;
            }
            valid++;
            x=xml(uri.getPath());
            if(chapters!=null)chapters.put(result.length(),chapter);
            boolean body=false;int skip=0;
            String target=null;int targetDepth=0,targetStart=0,anchor=0;
            for(int e=x.next();e!=XmlPullParser.END_DOCUMENT;e=x.next()){
                String tag=x.getName();
                if(e==XmlPullParser.START_TAG&&"body".equals(tag))body=true;
                if(!body)continue;
                if(skip>0){if(e==XmlPullParser.END_TAG&&x.getDepth()==skip)skip=0;continue;}
                if(e==XmlPullParser.START_TAG&&("style".equals(tag)||"script".equals(tag))){skip=x.getDepth();continue;}
                if(notes!=null){
                    if(e==XmlPullParser.START_TAG){
                        String ident=x.getAttributeValue(null,"id");
                        if(ident!=null&&target==null&&notes.bodies.size()<15000&&!"body".equals(tag)){
                            target=uri.getPath()+"#"+ident;targetDepth=x.getDepth();targetStart=result.length();
                        }
                        if("a".equals(tag)){
                            String refLink=x.getAttributeValue(null,"href");
                            if(refLink!=null&&refLink.contains("#")&&notes.links.size()<15000)try{
                                URI destination=uri.resolve(refLink);
                                if(!destination.isAbsolute()&&destination.getAuthority()==null){
                                    anchor=x.getDepth();
                                    notes.links.put(result.length(),destination.getPath()+"#"+destination.getFragment());
                                    result.append('〔');
                                }
                            }catch(IllegalArgumentException ignored){}
                        }
                    }else if(e==XmlPullParser.END_TAG){
                        if(anchor>0&&x.getDepth()==anchor){result.append('〕');anchor=0;}
                        if(target!=null&&x.getDepth()==targetDepth){
                            String text=result.substring(targetStart,Math.min(targetStart+4000,result.length())).trim();
                            if(!text.isEmpty())notes.bodies.put(target,text);
                            target=null;
                        }
                    }
                }
                if(e==XmlPullParser.TEXT)result.append(x.getText());
                if(e==XmlPullParser.START_TAG&&"br".equals(tag)||e==XmlPullParser.END_TAG&&tag.matches("p|div|h[1-6]|li|body"))result.append('\n');
                if(e==XmlPullParser.END_TAG&&"body".equals(tag))body=false;
            }
        }
        if(valid==0||result.toString().trim().isEmpty())throw new IOException("Нет читаемых глав EPUB");
        return result.toString();
    }
}
