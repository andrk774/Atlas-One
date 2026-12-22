package ru.paket;

import com.android.apksig.ApkSigner;
import com.android.apksig.ApkVerifier;
import com.android.apksig.internal.apk.AndroidBinXmlParser;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.zip.*;
import static ru.paket.ApkIndex.require;

/** A transaction on a private snapshot of a single APK. No original file writes. */
final class ApkProject {
    private static final int M=1048576;
    private final ApkIndex apk;
    private ResourceStrings strings;
    private final Map<String,CodeCompiler.Source> sources=new HashMap<>();
    private final Map<String,byte[]> compiled=new HashMap<>();
    private File sourceCache;
    String code(String dex,String name,boolean java,File cache)throws Exception{
        if(!apk.dex.contains(dex))throw new IOException("Нет выбранного DEX");
        if(java&&name.contains("$"))throw new IOException("Вложенный класс редактируется в Smali");
        sourceCache=cache;
        CodeCompiler.Source src=new CodeCompiler.Source(dex,name,java,apk.readDex(dex).getOpcodes().api);
        sources.put(src.key,src);return src.key;
    }
    String draftCode(String dex,String name,boolean java){
        for(String key:compiled.keySet()){
            CodeCompiler.Source src=sources.get(key);
            if(src!=null&&src.dex.equals(dex)&&src.name.equals(name)&&src.java==java)return draft.get(key);
        }
        return null;
    }
    void rememberOriginal(String key,String text)throws IOException{
        if(!isCode(key)||changed(key))return;
        if(text.endsWith(ApkIndex.MORE))throw new IOException("Показана только часть класса. Редактирование фрагмента невозможно.");
        cachedKey=key;cachedOriginal=text;
    }
    boolean isCode(String name){return sources.containsKey(name);}
    private byte[] updatedDex(String path)throws IOException{
        Map<String,byte[]> edits=new HashMap<>();
        for(String key:compiled.keySet()){
            CodeCompiler.Source src=sources.get(key);
            if(src!=null&&src.dex.equals(path))edits.put(src.descriptor(),compiled.get(key));
        }
        return edits.isEmpty()?null:CodeCompiler.merge(apk,path,edits);
    }
    private final Map<String,String> draft=new LinkedHashMap<>();
    final List<String> files=new ArrayList<>();
    // Text values and compiled buffers are immutable after staging. Snapshot the maps
    // together so a restore cannot combine updated text with another DEX revision.
    static final class Snapshot {
        final Map<String,String> text;
        final Map<String,byte[]> bytes;
        Snapshot(Map<String,String> draft,Map<String,byte[]> compiled){
            text=new LinkedHashMap<>(draft);bytes=new HashMap<>(compiled);
        }
    }
    private Snapshot working=new Snapshot(Collections.emptyMap(),Collections.emptyMap());
    private Snapshot attempt,unfinished,manual;
    String pendingName,pendingText;
    Snapshot snapshot(){return new Snapshot(draft,compiled);}
    void saveSnapshot(){manual=snapshot();}
    boolean hasSnapshot(){return manual!=null;}
    boolean hasUnfinished(){return unfinished!=null;}
    void beginBuild(){attempt=snapshot();}
    void accepted(){if(attempt!=null)working=attempt;attempt=null;}
    void restore(int kind)throws IOException{
        Snapshot next=kind==0?working:kind==1?manual:unfinished;
        if(next==null)throw new IOException("Нет снимка");
        unfinished=snapshot();
        draft.clear();draft.putAll(next.text);
        compiled.clear();compiled.putAll(next.bytes);
    }
    String changeDigest()throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        for(Map.Entry<String,String> row:new TreeMap<>(draft).entrySet()){
            md.update(row.getKey().getBytes(StandardCharsets.UTF_8));md.update((byte)0);
            md.update(row.getValue().getBytes(StandardCharsets.UTF_8));md.update((byte)0);
        }
        return ArchiveMetrics.hex(md.digest());
    }
    String warning="";
    private String cachedKey,cachedOriginal;
    static String shortText(String full){
        String first=full.length()>65?full.substring(0,64)+"…":full;
        return first.replace('\n',' ').replace('\r',' ');
    }
    String preview(String name){
        String value=draft.get(name);
        if(value!=null)return shortText(value);
        return strings==null?"":strings.samples.getOrDefault(name,"");
    }
    ApkProject(ApkIndex apk)throws Exception{
        this.apk=apk;
        AndroidBinXmlParser manifest=new AndroidBinXmlParser(ByteBuffer.wrap(apk.bytes("AndroidManifest.xml",8*M)));
        boolean ok=false;
        while(manifest.next()!=AndroidBinXmlParser.EVENT_END_DOCUMENT){
            if(manifest.getEventType()!=AndroidBinXmlParser.EVENT_START_ELEMENT)continue;
            String tag=manifest.getName();
            if("manifest".equals(tag))ok=true;
            if("uses-split".equals(tag))throw split();
            for(int k=0;k<manifest.getAttributeCount();k++){
                String name=manifest.getAttributeName(k);
                if("manifest".equals(tag)&&("split".equals(name)||"requiredSplitTypes".equals(name))
                        &&!manifest.getAttributeStringValue(k).isEmpty())throw split();
                if("isSplitRequired".equals(name)&&manifest.getAttributeValueType(k)==AndroidBinXmlParser.VALUE_TYPE_BOOLEAN
                        &&manifest.getAttributeBooleanValue(k))throw split();
            }
        }
        require(ok);files.add(ManifestEditor.PATH);
        if(apk.sizes.containsKey("resources.arsc")){
            try{
                strings=new ResourceStrings(apk.bytes("resources.arsc",Math.min(24*M,(int)Math.min(Integer.MAX_VALUE,Runtime.getRuntime().maxMemory()/10))));
                files.addAll(strings.slots.keySet());
            }catch(IOException|RuntimeException e){warning="Таблица ресурсов доступна только для просмотра.";strings=null;}
        }
        long total=0;
        for(String file:apk.entries){
            long size=apk.sizes.get(file);
            if(size<0||size>(2L<<30)-total)throw new IOException("Содержимое APK больше 2 ГиБ");
            total+=size;
            if(file.startsWith("/")||file.contains("\\")||("/"+file+"/").contains("/../"))throw new IOException("Недопустимое имя в APK");
            if((file.startsWith("assets/")||file.matches("res/raw(?:-[^/]+)?/[^/]+"))
                &&file.toLowerCase(Locale.ROOT).matches(".+\\.(txt|json|csv|xml|ini|cfg|conf|md|yaml|yml|properties|toml|html|css|svg|srt|vtt|tsv|log|sql|js)")
                &&size<=M)files.add(file);
        }
    }
    private static IOException split(){return new IOException("Для сборки выберите одиночный APK без split-компонентов");}
    boolean changed(String name){return draft.containsKey(name);}
    int count(){return draft.size();}
    void clear(){draft.clear();compiled.clear();}
    void undo(String name){draft.remove(name);compiled.remove(name);}
    List<String> changes(){return new ArrayList<>(draft.keySet());}
    private String original(String name)throws IOException{
        if(name.equals(cachedKey))return cachedOriginal;
        if(isCode(name)||ManifestEditor.PATH.equals(name)){
            try{
                String value=isCode(name)?sources.get(name).initial(apk,sourceCache):apk.xml(name);
                if(value.endsWith(ApkIndex.MORE))throw new IOException("Слишком большой документ");
                cachedOriginal=value;cachedKey=name;return value;
            }catch(IOException e){throw e;}catch(Exception e){throw new IOException("Не удалось открыть исходный текст",e);}
        }
        if(!files.contains(name))throw new IOException("Этот элемент доступен только для чтения");
        if(name.startsWith("string/"))return strings.text(name);
        String s=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(apk.bytes(name,M))).toString();
        if(s.indexOf(0)!=-1)throw new IOException("Двоичный файл нельзя открыть как текст");
        cachedOriginal=s;cachedKey=name;return s;
    }
    String text(String name)throws IOException{String base=original(name);return draft.getOrDefault(name,base);}
    void edit(String name,String text)throws IOException{
        String old=original(name);
        if(old.equals(text)){undo(name);return;}
        if(name.startsWith("string/")&&!ApkReview.args(old).equals(ApkReview.args(text)))
            throw new IOException("Изменены параметры подстановки • "+name+" • нужны "+ApkReview.args(old));
        if(text.indexOf(0)!=-1||!StandardCharsets.UTF_8.newEncoder().canEncode(text))throw new IOException("Нужен корректный текст UTF-8");
        int bytes=text.getBytes(StandardCharsets.UTF_8).length;
        if(bytes>(name.startsWith("string/")?32767:M))throw new IOException("Текст слишком длинный");
        int total=text.length();
        for(String key:draft.keySet())if(!key.equals(name))total+=draft.get(key).length();
        if(total>4*M)throw new IOException("Слишком много изменений в одном проекте");
        byte[] binary=null;
        if(ManifestEditor.PATH.equals(name))binary=ManifestEditor.compile(apk,text);
        if(isCode(name)){
            CodeCompiler.Source current=sources.get(name);
            for(String key:compiled.keySet()){
                CodeCompiler.Source other=sources.get(key);
                if(other!=null&&!key.equals(name)&&other.dex.equals(current.dex)&&other.name.equals(current.name))
                    throw new IOException("У класса уже есть правка в другом языке. Сначала отмените её.");
            }
            binary=current.compile(text);
        }
        ApkIndex.alive();
        if(binary!=null)compiled.put(name,binary);
        draft.put(name,text);
    }
    private static boolean signature(String file){
        String n=file.toUpperCase(Locale.ROOT);
        return n.equals("META-INF/MANIFEST.MF")||n.matches("META-INF/[^/]+\\.(SF|RSA|DSA|EC)")||
            n.startsWith("META-INF/SIG-")||n.equals("STAMP-CERT-SHA256");
    }
    private void pack(File dest,Map<String,byte[]> fingerprints)throws Exception{
        byte[] table=null;
        for(String key:draft.keySet())if(key.startsWith("string/")){table=strings.replace(draft);break;}
        try(ZipFile source=new ZipFile(apk.source);
            ZipOutputStream archive=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(dest),65536))){
            byte[] buffer=new byte[65536];archive.setLevel(4);
            Enumeration<? extends ZipEntry> items=source.entries();
            while(items.hasMoreElements()){
                ApkIndex.alive();ZipEntry item=items.nextElement();String name=item.getName();
                if(item.isDirectory()||signature(name))continue;
                byte[] data=name.endsWith(".dex")?updatedDex(name):
                    ManifestEditor.PATH.equals(name)?compiled.get(name):
                    name.equals("resources.arsc")?table:
                    draft.containsKey(name)&&!name.startsWith("string/")?draft.get(name).getBytes(StandardCharsets.UTF_8):null;
                if(data!=null)fingerprints.put(name,MessageDigest.getInstance("SHA-256").digest(data));
                ZipEntry entry=new ZipEntry(name);
                if(item.getMethod()==ZipEntry.STORED||name.equals("resources.arsc")){
                    entry.setMethod(ZipEntry.STORED);
                    if(data!=null){CRC32 crc=new CRC32();crc.update(data);entry.setSize(data.length);entry.setCrc(crc.getValue());}
                    else{entry.setSize(item.getSize());entry.setCrc(item.getCrc());}
                }
                archive.putNextEntry(entry);
                if(data!=null)archive.write(data);
                else try(InputStream in=source.getInputStream(item)){
                    int n;long total=0;CRC32 check=new CRC32();
                    while((n=in.read(buffer))!=-1){
                        ApkIndex.alive();total+=n;require(total<=item.getSize());
                        archive.write(buffer,0,n);check.update(buffer,0,n);
                    }
                    require(total==item.getSize()&&check.getValue()==item.getCrc());
                }
                archive.closeEntry();
            }
        }
    }
    File build(File dir,PrivateKey key,X509Certificate cert)throws Exception{
        if(draft.isEmpty())throw new IOException("Нет изменений для сборки");
        if(dir.getUsableSpace()<2*apk.source.length()+16L*M)throw new IOException("Освободите место для двух временных копий APK");
        File unsigned=File.createTempFile("pack-",".apk",dir),result=null;boolean ok=false;
        try{
            Map<String,byte[]> fingerprints=new HashMap<>();pack(unsigned,fingerprints);ApkIndex.alive();
            result=File.createTempFile("export-",".apk",dir);
            // Keep the Android-compatible apksig 8.7 API declared by Gradle.
            @SuppressWarnings("deprecation")
            ApkSigner.SignerConfig signer=new ApkSigner.SignerConfig.Builder("ATLAS",key,Collections.singletonList(cert)).build();
            new ApkSigner.Builder(Collections.singletonList(signer))
                .setInputApk(unsigned).setOutputApk(result).setMinSdkVersion(26)
                .setV1SigningEnabled(false).setV2SigningEnabled(true).setV3SigningEnabled(true).setV4SigningEnabled(false)
                .setAlignmentPreserved(false).setLibraryPageAlignmentBytes(16384).build().sign();
            ApkIndex.alive();
            ApkVerifier.Result check=new ApkVerifier.Builder(result).setMinCheckedPlatformVersion(26).setMaxCheckedPlatformVersion(35).build().verify();
            if(!check.isVerified()||!check.isVerifiedUsingV2Scheme()||!check.isVerifiedUsingV3Scheme()
                    ||check.getSignerCertificates().size()!=1||!check.getSignerCertificates().contains(cert))
                throw new IOException("Не удалось подтвердить новую подпись APK");
            ApkIndex out=new ApkIndex(result);ApkProject saved=new ApkProject(out);
            for(Map.Entry<String,String> row:draft.entrySet()){
                String name=row.getKey();
                if(!isCode(name)&&!name.equals(ManifestEditor.PATH))require(row.getValue().equals(saved.text(name)));
            }
            try(ZipFile built=new ZipFile(result)){
                for(Map.Entry<String,byte[]> pair:fingerprints.entrySet()){
                    MessageDigest hash=MessageDigest.getInstance("SHA-256");
                    try(InputStream in=built.getInputStream(built.getEntry(pair.getKey()))){
                        byte[] block=new byte[65536];int n;
                        while((n=in.read(block))!=-1){ApkIndex.alive();hash.update(block,0,n);}
                    }
                    require(MessageDigest.isEqual(hash.digest(),pair.getValue()));
                }
            }
            for(String file:apk.entries)if(!signature(file)){
                require(out.sizes.containsKey(file));
                if(!fingerprints.containsKey(file))require(out.sizes.get(file).equals(apk.sizes.get(file)));
            }
            ok=true;return result;
        }finally{
            unsigned.delete();if(!ok&&result!=null)result.delete();
        }
    }
}
