package ru.paket;
import com.android.apksig.ApkVerifier;
import com.android.apksig.internal.apk.AndroidBinXmlParser;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.security.*;
import java.nio.ByteBuffer;
class ApkPart {
    final File file;final String name;
    String pkg="",split="",parent="",requires="";int sdk=1;
    long version;
    boolean feature;
    Set<String> permissions=new TreeSet<>(),dependencies=new TreeSet<>(),types=new TreeSet<>();
    byte[] hash;
    ApkPart(File f,String name)throws Exception{
        this.file=f;this.name=name;hash=digest(f);
        try(ZipFile z=new ZipFile(f)){
            ZipEntry e=z.getEntry("AndroidManifest.xml");
            if(e==null||e.getSize()<8||e.getSize()>(8<<20))throw new IOException("Не найден манифест • "+name);
            byte[] b=new byte[(int)e.getSize()];try(DataInputStream in=new DataInputStream(z.getInputStream(e))){in.readFully(b);}
            AndroidBinXmlParser p=new AndroidBinXmlParser(ByteBuffer.wrap(b));
            while(p.next()!=AndroidBinXmlParser.EVENT_END_DOCUMENT){
                if(p.getEventType()!=AndroidBinXmlParser.EVENT_START_ELEMENT)continue;
                String tag=p.getName();
                for(int j=0;j<p.getAttributeCount();j++){
                    String k=p.getAttributeName(j);
                    int type=p.getAttributeValueType(j);
                    String val=type==AndroidBinXmlParser.VALUE_TYPE_STRING?p.getAttributeStringValue(j):"";
                    if(tag.equals("manifest")){
                        if(k.equals("package"))pkg=val;
                        if(k.equals("split"))split=val;
                        if(k.equals("versionCode"))version|=p.getAttributeIntValue(j)&0xffffffffL;
                        if(k.equals("versionCodeMajor"))version|=(long)p.getAttributeIntValue(j)<<32;
                        if(k.equals("configForSplit"))parent=val;
                        if(k.equals("isFeatureSplit"))feature=p.getAttributeBooleanValue(j);
                        if(k.equals("requiredSplitTypes"))requires=val;
                        if(k.equals("splitTypes"))types.addAll(Arrays.asList(val.split(",")));
                    }
                    if(tag.equals("uses-sdk")&&k.equals("minSdkVersion")&&type==AndroidBinXmlParser.VALUE_TYPE_INT)sdk=p.getAttributeIntValue(j);
                    if(tag.startsWith("uses-permission")&&k.equals("name"))permissions.add(val);
                    if(tag.equals("uses-split")&&k.equals("name"))dependencies.add(val);
                }
            }
        }
        if(pkg.isEmpty())throw new IOException("Нет идентификатора пакета");
        if(!parent.isEmpty()&&!parent.equals("base"))dependencies.add(parent);
    }
    static byte[] digest(File f)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}
        return md.digest();
    }
    String role(){
        if(split.isEmpty())return "Базовый APK";
        if(feature)return "Модуль • "+split;
        String suffix=split.substring(split.lastIndexOf('.')+1);
        if(Arrays.asList(Toc.ABI).contains(suffix.replace('_','-'))||suffix.equals("x86_64"))return "Процессор • "+suffix;
        if(suffix.endsWith("dpi"))return "Экран • "+suffix;
        if(suffix.matches("[a-z]{2,3}([_-]r?[A-Z]{2})?"))return "Язык • "+suffix;
        return "Другая часть • "+split;
    }
    private ApkVerifier.Result verified;
    String updateStatus(android.content.pm.PackageInfo installed,int api)throws Exception{
        if(!pkg.equals(installed.packageName))return "Другой пакет";
        Set<String> before=new TreeSet<>(),after=certs(api);
        for(String id:Main.signers(installed))before.add(id.toLowerCase(Locale.ROOT));
        if(before.isEmpty())return "Подпись установки неизвестна";
        if(before.equals(after))return "Подпись совпадает";
        if(api<28||before.size()!=1||after.size()!=1)return "Несовместимые подписи";
        com.android.apksig.SigningCertificateLineage chain=verified.getSigningCertificateLineage();
        if(chain==null)return "Нет подтверждённой смены ключа";
        List<java.security.cert.X509Certificate> history=chain.getCertificatesInLineage();
        boolean ancestor=false;
        for(java.security.cert.X509Certificate certificate:history){
            String id=Main.hex(MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded())).toLowerCase(Locale.ROOT);
            if(after.contains(id))return ancestor?"Подтверждена смена ключа":"Несовместимые подписи";
            if(before.contains(id)&&chain.getSignerCapabilities(certificate).hasInstalledData())ancestor=true;
        }
        return "Цепочка для этой версии Android не подтверждена";
    }
    static boolean compatible(String status){
        return status.equals("Подпись совпадает")||status.equals("Подтверждена смена ключа");
    }
    Set<String> certs(int api)throws Exception{
        try{
            ApkVerifier.Result r=new ApkVerifier.Builder(file).setMinCheckedPlatformVersion(api).setMaxCheckedPlatformVersion(api).build().verify();
            if(!r.isVerified())throw new IOException("Ошибка подписи • "+name);
            verified=r;Set<String> set=new TreeSet<>();
            for(java.security.cert.X509Certificate c:r.getSignerCertificates()){
                byte[] bytes=MessageDigest.getInstance("SHA-256").digest(c.getEncoded());
                StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02x",b&255));set.add(s.toString());
            }
            if(set.isEmpty())throw new IOException("Нет сертификата • "+name);
            return set;
        }catch(LinkageError e){throw new IOException("Модуль проверки подписи несовместим с Android");}
    }
    static ApkPart validate(List<ApkPart> parts,int api)throws Exception{
        ApkPart base=null;Set<String> ids=new HashSet<>(),types=new TreeSet<>();
        for(ApkPart part:parts){
            if(!ids.add(part.split))throw new IOException("Дублируется часть • "+part.name);
            if(part.split.isEmpty())base=part;types.addAll(part.types);
        }
        if(base==null)throw new IOException("Выберите базовый APK");
        for(ApkPart part:parts)if(!base.pkg.equals(part.pkg)||base.version!=part.version)
            throw new IOException("Несовместимые файлы • "+base.name+" ("+base.version+") и "+part.name+" ("+part.version+")");
        Set<String> certs=base.certs(api);
        for(ApkPart part:parts){
            if(part.sdk>api)throw new IOException("Требуется API "+part.sdk+" • "+part.name);
            if(!ids.containsAll(part.dependencies))throw new IOException("Нужен модуль "+part.dependencies+" • "+part.name);
            for(String type:part.requires.split(","))if(!type.trim().isEmpty()&&!types.contains(type.trim()))throw new IOException("Отсутствует обязательная часть "+type);
            if(part!=base&&!certs.equals(part.certs(api)))throw new IOException("Разные подписи • "+part.name);
            if(!MessageDigest.isEqual(part.hash,digest(part.file)))throw new IOException("Файл изменён • "+part.name);
        }
        return base;
    }
}
