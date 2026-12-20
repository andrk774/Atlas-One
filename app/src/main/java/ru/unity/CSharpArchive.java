package ru.unity;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import static ru.unity.UnityFile.*;

/** Recover copies and approximations into separate directories in a local ZIP.
 * Project mode sanitizes each relative path component. Input/digest problems are per-entry;
 * cancellation, output failures and overall limits abort the temporary export.
 */
final class CSharpArchive {
    private final ManagedBackend backend;
    private List<Catalog.Source> sources;
    private ProjectLayout layout;
    int classes,bases,properties,contracts,enums,values,hints,methodCount;
    UnityWorkspace workspace;
    int calls,loops,names,constructors,vectors;
    private final StringBuilder list=new StringBuilder("# Module.Method\texpected\targuments (integer values separated by tabs)\n");
    private final Map<String,Catalog.Source> candidates=new HashMap<>();
    private final Set<String> restored=new HashSet<>();
    void project(File file,List<Catalog.Source> inputs)throws IOException{
        layout=new ProjectLayout();workspace=new UnityWorkspace(layout,this::projectEntry);write(file,inputs);
    }
    int full,signatureCount,unresolved,fromElf;
    private final Catalog catalog;
    CSharpArchive(){this(null);}
    CSharpArchive(ManagedBackend backend){this(backend,null);}
    CSharpArchive(ManagedBackend backend,Catalog catalog){this.backend=backend;this.catalog=catalog;}
    private static final int MAX_ENTRIES=16000, MAX_OUTPUT=128*MB, MAX_INPUT=512*MB;
    private final Map<String,String> digests=new HashMap<>();
    private final List<Pending> pending=new ArrayList<>();
    private final StringBuilder log=new StringBuilder();
    private ZipOutputStream zip;
    private int output,read,items;
    int files,embedded,matched,missing,assemblies,translated,skipped,reports,errors;

    private static class Pending {
        final String label,path,original;
        final PortableSources.Reference ref;
        Pending(String label,String path,PortableSources.Reference ref,String original){
            this.original=original;
            this.label=label;this.path=path;this.ref=ref;
        }
    }
    private String clean(String s){
        return s.substring(0,Math.min(s.length(),512)).replaceAll("[\\p{Cntrl}\\p{Cf}\\p{Zl}\\p{Zp}]","_");
    }
    private void log(String text)throws IOException{
        need(log.length()+text.length()<4*MB,"Слишком много строк в отчёте. Выберите меньшую папку.");
        log.append(text).append('\n');
    }
    private void problem(String where,IOException e)throws IOException{
        if(e instanceof InterruptedIOException)throw e;
        check();errors++;
        if(layout!=null)layout.record("Ошибка разбора",clean(where),"",clean(String.valueOf(e.getMessage())));
        log("Пропуск   "+clean(where)+"   "+clean(String.valueOf(e.getMessage())));
    }
    private static String hash(String algorithm,byte[] bytes)throws IOException{
        try{
            StringBuilder hex=new StringBuilder();
            for(byte b:MessageDigest.getInstance(algorithm).digest(bytes))
                hex.append(Integer.toHexString(256+(b&255)).substring(1));
            return hex.toString();
        }catch(NoSuchAlgorithmException e){throw new IOException(e);}
    }
    private void projectEntry(String path,byte[] bytes)throws IOException{
        need(++items<=MAX_ENTRIES,"Слишком много документов проекта");put(path,bytes);
    }
    private void put(String path,byte[] bytes)throws IOException{
        check();
        need(bytes.length<=MAX_OUTPUT-output,"Результат превышает 128 МиБ. Выберите меньшую папку.");
        output+=bytes.length;
        ZipEntry entry=new ZipEntry(path);entry.setTime(315532800000L);
        zip.putNextEntry(entry);
        for(int p=0;p<bytes.length;p+=32768){
            check();zip.write(bytes,p,Math.min(32768,bytes.length-p));
        }
        zip.closeEntry();
    }
    private String save(String area,String name,String ext,byte[] bytes,String origin,boolean source)throws IOException{
        need(++items<=MAX_ENTRIES,"Слишком много документов. Выберите часть проекта.");
        String stem=baseName(name);
        int dot=stem.lastIndexOf('.');
        if(dot>0)stem=stem.substring(0,dot);
        String path=layout==null?area+"/"+items+"/"+UnityExport.safe(stem)+ext:layout.path(area,name,stem,ext,items);
        String sha=hash("SHA-256",bytes);
        put(path,bytes);
        if(source){
            if(layout!=null){
                if(area.equals("files"))workspace.structure.source(name,path);
                String relative=UnityWorkspace.relative(name);
                if(relative==null&&area.equals("embedded"))relative=recoveredName(baseName(name));
                if(relative!=null)workspace.copy(relative,bytes,sha,area.equals("embedded")?"Оригинал из PDB":"Оригинал из папки");
            }
            digests.putIfAbsent("SHA-256/"+sha,path);
            digests.putIfAbsent("SHA-1/"+hash("SHA-1",bytes),path);
        }
        if(layout!=null)layout.record(ProjectLayout.status(area),clean(origin),path,"SHA-256 "+sha);
        log(path+"   SHA-256 "+sha+"   "+clean(origin));
        return path;
    }
    private void portable(byte[] raw,String path)throws IOException{
        PortableSources pdb;
        try{pdb=new PortableSources(raw);}
        catch(IOException ex){problem(path,ex);return;}
        if(pdb.names.isEmpty()){problem(path,new IOException("Нет документов C#"));return;}
        for(int i=0;i<pdb.names.size();i++){
            check();
            String name=pdb.names.get(i);
            byte[] bytes;
            if(!pdb.embedded(i)){
                need(pending.size()<MAX_ENTRIES,"Слишком много ссылок PDB");
                try{pending.add(new Pending(name,path,pdb.reference(i),layout==null?name:pdb.sourcePath(i)));}
                catch(IOException ex){problem(path+" / "+name,ex);}
                continue;
            }
            try{bytes=pdb.extract(i);}
            catch(IOException ex){problem(path+" / "+name,ex);continue;}
            save("embedded",layout==null?name:pdb.sourcePath(i),".cs",bytes,path+" / "+name,true);embedded++;
        }
    }
    private void assembly(byte[] raw,String path)throws IOException{
        byte[] symbols=null;
        try{symbols=PortableSources.insideDll(raw);}
        catch(IOException ex){problem(path+" / PDB",ex);}
        if(symbols!=null)portable(symbols,path);
        if(backend!=null){
            byte[] result=null;
            try{result=backend.code(raw,sources);}
            catch(InterruptedIOException ex){throw ex;}
            catch(IOException ex){problem(path+" / ILSpy",ex);}
            if(result!=null){
                save("ilspy",path,".ilspy.cs",result,path,false);
                full++;return;
            }
        }
        Managed m;
        try{m=new Managed(raw);}
        catch(IOException ex){problem(path+" / IL",ex);return;}
        save("decompiled",path,".decompiled.cs",m.result(),path,false);
        assemblies++;translated+=m.translated;skipped+=m.skipped;
        log("    Переведено методов "+m.translated+"   Пропущено "+m.skipped);
    }
    private void metadata(byte[] raw,String path)throws IOException{
        Il2CppIndex index;
        try{index=new Il2CppIndex(raw);}
        catch(IOException ex){problem(path,ex);return;}
        index.attach(catalog);
        for(Il2CppIndex.Assembly img:index.assemblies){
            check();
            Il2CppIndex.Report r;
            SignatureMap map=null;
            try{map=SignatureMap.find(sources,img.name,backend);}
            catch(InterruptedIOException ex){throw ex;}
            catch(IOException ex){problem(img.name+" / Сигнатуры",ex);}
            try{r=index.declarations(img,map);}
            catch(IOException ex){problem(path+" / "+img.name,ex);continue;}
            save("il2cpp",img.name,".structure.cs.txt",r.bytes(),path+" / "+img.name,false);
            methodCount+=r.methods;
            calls+=r.calls;loops+=r.loops;names+=r.renames;constructors+=r.constructors;
            classes+=r.parts.size();bases+=r.bases;properties+=r.properties;contracts+=r.contracts;
            enums+=r.enums;values+=r.values;hints+=r.hints;
            if(layout!=null){
                int id=items;
                String outline=TypeOutline.generate(r,id);
                if(!outline.isEmpty())result("Analysis/Contracts/Module"+id+".cs",outline,"Каркас классов",img.name);
                if(r.coverage.length()>0){
                    for(String row:r.coverage.toString().split("\n")){
                        String[] cells=row.split("\t",-1);
                        if(cells.length==5&&!cells[4].isEmpty()){
                            need(list.length()<2*MB,"Слишком много проверок");
                            list.append("# Module"+id+"."+cells[4]+"\t?");int n=Integer.parseInt(cells[2]);
                            for(int k=0;k<n;k++)list.append("\targ"+k);
                            list.append("\n");
                        }
                    }
                    String methods="\ufeffНомер\tМетод\tАргументы\tРезультат\tИмя C#\n"+r.coverage;
                    result("Analysis/IL2CPP/"+id+"/Methods.tsv",methods,"Методы",img.name);
                }
                if(r.code.length()>0){
                    String code="// Atlas One. Approximate expressions from named ARM64 methods.\n"+
                        "namespace AtlasEstimates { public static class Module"+id+" {\n"+r.code+"} }\n";
                    result("Analysis/ARM64/Module"+id+".cs",code,"Оценки ARM64",img.name);
                }
                for(Il2CppIndex.Part part:r.parts){
                    check();need(++items<=MAX_ENTRIES,"Слишком много типов. Выберите меньший набор.");
                    String dest=layout.declaration(id,part);
                    byte[] bytes=r.text.substring(part.start,part.end).getBytes(StandardCharsets.UTF_8);
                    put(dest,bytes);
                    layout.record("Объявление "+part.kind,clean(img.name)+" / "+part.namespace+" / "+part.type,
                        dest,"SHA-256 "+hash("SHA-256",bytes));
                }
            }
            reports++;
            fromElf+=r.fromElf;signatureCount+=r.supplemented;
            unresolved+=r.unknown;
        }
    }
    private void result(String name,String text,String status,String src)throws IOException{
        byte[] bytes=text.getBytes(StandardCharsets.UTF_8);projectEntry(name,bytes);
        layout.record(status,src,name,"SHA-256 "+hash("SHA-256",bytes));
    }
    private static String recoveredName(String name){
        return UnityWorkspace.relative("Assets/Recovered/"+baseName(name));
    }
    private byte[] readCopy(Catalog.Source src,int limit)throws IOException{
        need(read<MAX_INPUT,"Объём входных файлов превышает 512 МиБ");
        int allowed=Math.min(limit,MAX_INPUT-read);
        try{byte[] data=Managed.read(src,allowed);read+=data.length;return data;}
        catch(IOException ex){
            if(allowed<limit)throw new IOException("Объём чтения превысил 512 МиБ",ex);
            read+=allowed;problem(src.path,ex);return null;
        }
    }
    private void solution()throws IOException{
        if(catalog!=null&&catalog.checks.size()==1){
            Catalog.Source tests=catalog.checks.get(0);
            byte[] raw=readCopy(tests,MB);
            if(raw!=null)for(String row:new String(raw,StandardCharsets.UTF_8).split("\\r?\\n")){
                check();if(row.startsWith("#")||row.trim().isEmpty())continue;
                if(row.length()>320||!row.matches("Module[0-9]{1,5}[.]M[0-9]{1,8}_[A-Za-z0-9_]{1,128}(\t-?[0-9]{1,10}){1,9}")){
                    problem(tests.path,new IOException("Некорректный формат AtlasChecks.tsv"));break;
                }
                list.append(row).append('\n');vectors++;
            }
        }else if(catalog!=null&&catalog.checks.size()>1)problem("AtlasChecks.tsv",new IOException("Несколько файлов проверок"));
        result("Review/Atlas.Review.sln",ReviewSolution.SLN,"Решение","Atlas One");
        result("Review/Atlas.Review.csproj",ReviewSolution.PROJECT,"Проект .NET","Atlas One");
        result("Review/AtlasCheck.cs",ReviewSolution.RUN,"Сравнение","Atlas One");
        result("Review/Checks.tsv",list.toString(),"Тестовые данные","Atlas One");
    }
    private void extras()throws IOException{
        if(catalog==null)return;
        for(Catalog.Source src:catalog.descriptors){
            check();byte[] bytes=readCopy(src,2*MB);if(bytes==null)continue;
            String name=layout.unique(ProjectLayout.folder(src.path,false),baseName(src.path),".txt");
            projectEntry(name,bytes);
            layout.record("Описание проекта",src.path,name,"SHA-256 "+hash("SHA-256",bytes));
            workspace.structure.descriptor(src.path,name,bytes);
        }
        for(Catalog.Source src:catalog.projectFiles){
            check();byte[] bytes=readCopy(src,16*MB);if(bytes==null)continue;
            workspace.copy(UnityWorkspace.relative(src.path),bytes,hash("SHA-256",bytes),"Файл Unity");
        }
        for(Catalog.Source src:catalog.backups){
            check();
            String lower=src.path.toLowerCase(Locale.ROOT);
            if(lower.endsWith(".pdb")||lower.endsWith(".pdb.bak")){
                byte[] symbols=readCopy(src,16*MB);
                if(symbols!=null)portable(symbols,src.path);
                continue;
            }
            byte[] bytes=readCopy(src,4*MB);if(bytes==null)continue;
            if(src.path.toLowerCase(Locale.ROOT).endsWith(".cs")){
                String path=save("files",src.path,".cs",bytes,src.path,true);files++;
                candidates.put(path,src);
            }else{
                String path="Резерв / "+src.path;
                for(String alg:new String[]{"SHA-1","SHA-256"})digests.putIfAbsent(alg+"/"+hash(alg,bytes),path);
                candidates.put(path,src);
            }
        }
    }
    private String restore(Pending p,String match)throws IOException{
        Catalog.Source src=candidates.get(match);
        if(src==null)return match;
        String relative=UnityWorkspace.relative(p.original);
        boolean located=relative!=null;
        if(!located)relative=recoveredName(p.label);
        if(relative==null||!restored.add(match+"\n"+relative))return match;
        byte[] bytes=readCopy(src,4*MB);
        if(bytes==null)return null;
        if(!p.ref.matches(bytes)){problem(src.path,new IOException("Документ изменился после проверки"));return null;}
        String sha=hash("SHA-256",bytes);
        if(!located&&workspace.containsSource(sha))return match;
        workspace.copy(relative,bytes,sha,"Оригинал по хешу PDB");
        return match;
    }
    private void collect(Catalog.Source s)throws IOException{
        check();
        String ext=baseName(s.path).toLowerCase(Locale.ROOT);
        boolean meta=ext.equals("global-metadata.dat"),cs=ext.endsWith(".cs");
        int max=(meta?32:cs?4:16)*MB;
        byte[] raw;
        need(read<MAX_INPUT,"Объём входных файлов превышает 512 МиБ");
        int allowed=Math.min(max,MAX_INPUT-read);
        try{raw=Managed.read(s,allowed);}
        catch(IOException ex){
            if(allowed<max)throw new IOException("Не удалось прочитать файл в пределах 512 МиБ",ex);
            read+=allowed;problem(s.path,ex);return;
        }
        read+=raw.length;
        if(cs){
            String saved=save("files",s.path,".cs",raw,s.path,true);files++;
            if(layout!=null)candidates.put(saved,s);
        }else if(meta)metadata(raw,s.path);
        else if(ext.endsWith(".pdb"))portable(raw,s.path);
        else if(ext.endsWith(".dll"))assembly(raw,s.path);
    }
    void write(File file,List<Catalog.Source> inputs)throws IOException{
        need(zip==null&&(!inputs.isEmpty()||layout!=null&&catalog!=null&&catalog.hasProject()),"Выберите файлы C# или метаданные");
        try(ZipOutputStream stream=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(file)))){
            zip=stream;sources=inputs;
            for(Catalog.Source src:inputs)collect(src);
            if(layout!=null)extras();
            for(Pending p:pending){
                check();
                String hex=p.ref.hex(),match=digests.get(p.ref.digest+"/"+hex);
                if(layout!=null&&match!=null)match=restore(p,match);
                if(match!=null)matched++;else missing++;
                if(layout!=null)layout.record(match==null?"Нет исходника":"Совпадение по хешу PDB",
                    clean(p.path)+" / "+clean(p.label),match==null?"":match,p.ref.digest+" "+hex);
                log("PDB   "+clean(p.path)+" / "+clean(p.label)+"   "+p.ref.digest+" "+hex+"   "+
                    (match==null?"Копия не найдена":match));
            }
            String header="Атлас One · C#\n\n"+
                "files — копии выбранных .cs без изменений. Файлов "+files+".\n"+
                "embedded — проверенные вложения Portable PDB. Файлов "+embedded+".\n"+
                "Ссылки PDB без вложений. Совпадений по хешу "+matched+", отсутствует "+missing+".\n"+
                "ilspy — C# из "+full+" DLL. Проверьте результат и зависимости.\n"+
                "decompiled — приближённый код из "+assemblies+" DLL. Методов "+translated+", пропущено "+skipped+".\n"+
                "il2cpp — схемы и помеченные оценки. Сборок "+reports+".\n"+
                "Типов из ELF "+fromElf+", дополнено по DLL "+signatureCount+", не определено "+unresolved+".\n"+
                "Ошибок чтения и разбора "+errors+".\n"+
                "Включены материалы из всего выбранного набора. Принадлежность к одной сборке не гарантируется.\n"+
                "Не запускайте непроверенный код. Хеши подтверждают совпадение данных, а не их безопасность.\n\n";
            header+="Типов IL2CPP "+classes+", базовых классов "+bases+", связей с интерфейсами "+contracts+
                ", свойств "+properties+", перечислений "+enums+", числовых значений "+values+".\n"+
                "Оценок выражений ARM64 "+hints+". Это предположения по машинному коду. Точная исходная запись неизвестна.\n\n";
            if(layout!=null){
                solution();workspace.finish();
                put("INDEX.tsv",layout.bytes());
                header="Атлас One · Восстановление проекта Unity\n\n"+
                    "Sources/Local — копии .cs с относительными путями. Sources/Embedded — проверенные вложения PDB.\n"+
                    "Analysis — декомпиляция и схемы. Раздел Types содержит объявления по пространствам имён.\n"+
                    "INDEX.tsv — результат для каждого документа, совпадения PDB, пропуски и ошибки.\n"+
                    workspace.summary()+
                    "Review — решение .NET 8 для проверки вычислений. Из каталога Review выполните dotnet build Atlas.Review.sln, затем dotnet run --no-build -- Checks.tsv.\n"+
                    "Строка Checks.tsv содержит имя метода, ожидаемое значение и аргументы через табуляцию. Замените шаблоны реальными значениями и уберите #. Тестов "+vectors+".\n"+
                    "Analysis/Contracts — каркасы для чтения, заглушки выбрасывают исключение. Не включены в компиляцию.\n"+
                    "Конструкторов "+constructors+", циклов "+loops+", вызовов "+calls+", методов с предложенными именами "+names+".\n"+
                    "Analysis/ARM64 — гипотезы в C#. В Methods.tsv указаны пропуски и причины.\n"+
                    "Перед импортом в Unity просмотрите код, включая редакторские скрипты.\n\n"+
                    header.substring(header.indexOf("Ссылки PDB")).replace("ilspy —","ILSpy —").replace("decompiled —","Basic —").replace("il2cpp —","IL2CPP —");
            }
            put("README.txt",(header+log).getBytes(StandardCharsets.UTF_8));
        }finally{sources=null;candidates.clear();restored.clear();pending.clear();digests.clear();log.setLength(0);}
    }
}
