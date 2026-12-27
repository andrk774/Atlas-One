package ru.tools;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import static ru.tools.AiNet.*;
import static ru.tools.AiMemory.*;

final class AiDeveloper {
    static final int MAX_FILE=512*1024, MAX_PROJECT=6*1024*1024;
    static final Pattern SOURCE=Pattern.compile("(?i).+\\.(java|kt|kts|gradle|cs|py|js|ts|go|rs|cpp|c|h|php|xml|html|json|toml|txt|yaml|yml|md|css|sh|rb|swift|dart)$");
    static final Pattern DEP=Pattern.compile("(?:implementation|api|classpath|testImplementation|compileOnly)\\s*\\(?\\s*['\"]([^'\"\\r\\n]+)|(?:^|\\s)([\\w.-]+(?:==|>=|~=)[\\w.\\-+]+)");
    static final String[][] RULES={
        {"catch\\s*\\([^)]{0,150}\\)\\s*\\{\\s*\\}","Пустой catch может скрывать ошибку"},
        {"\\bThread\\.sleep\\(|\\brunBlocking\\s*\\{","Проверьте, не блокируется ли интерфейс"},
        {"\\b(?:readAllBytes|readText|readBytes|readLines|decodeFile|decodeStream)\\(","Проверьте объём данных, рассмотрите потоковое чтение"},
        {"static\\s+(?:final\\s+)?(?:Activity|Context|View|Bitmap)\\b","Проверьте время жизни статической ссылки"},
        {"\\b(?:FileInputStream|FileOutputStream|BufferedReader)\\(","Проверьте закрытие ресурса при ошибке"},
        {"(?:==|!=)\\s*\"","В Java сравнивайте содержимое строк через equals"},
        {"\\b(?:GlobalScope\\.|new Thread\\()","Свяжите фоновую задачу с жизненным циклом"},
        {"\\b(?:FIXME|TODO)\\b","Незавершённая задача"}
    };
    static final Pattern[] patterns=new Pattern[RULES.length];
    static{for(int i=0;i<RULES.length;i++)patterns[i]=Pattern.compile(RULES[i][0]);}
    final Map<String,String> files=new LinkedHashMap<>(), hashes=new HashMap<>(),blocks=new HashMap<>(), versions=new TreeMap<>();
    final Set<String> deps=new LinkedHashSet<>(),issues=new LinkedHashSet<>();
    int skipped,lines,size;
    void warn(String where,String what){if(issues.size()<90)issues.add(clip(where,110)+" · "+what);}
    static String hash(String s)throws Exception{
        return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes(s)));
    }
    void dependency(String file,String name,String version){
        if(deps.size()>=200)return;
        deps.add(clip(name+" "+version,180));
        String found=versions.put(name,version);
        if(found!=null&&!found.equals(version))warn(file,"Разные версии "+clip(name,120)+" · "+clip(found,50)+" и "+clip(version,50));
        if(version.endsWith("+")||version.matches("(?i).*(latest|snapshot|\\*).*"))warn(file,"Плавающая версия "+clip(name,140));
    }
    void add(String name,String content)throws Exception{
        require(!files.containsKey(name),"Совпали имена файлов");
        int bytes=bytes(content).length;
        require(bytes<=MAX_FILE&&files.size()<220&&size+bytes<=MAX_PROJECT,"Проект превышает лимит");
        size+=bytes;
        files.put(name,content);
        String copy=hashes.put(hash(content),name);
        if(copy!=null&&!content.trim().isEmpty())warn(name,"Копия "+clip(copy,110));
        if(name.endsWith("package.json")){
            try{
                org.json.JSONObject pkg=new org.json.JSONObject(content);
                for(String key:new String[]{"dependencies","devDependencies"}){
                    org.json.JSONObject set=pkg.optJSONObject(key);
                    if(set!=null)for(Iterator<String> it=set.keys();it.hasNext()&&deps.size()<200;){
                        String k=it.next();dependency(name,k,set.optString(k));
                    }
                }
            }catch(org.json.JSONException e){warn(name,"Проверьте синтаксис JSON");}
        }
        int n=0;List<String> block=new ArrayList<>();
        try(BufferedReader reader=new BufferedReader(new StringReader(content))){
            for(String raw;(raw=reader.readLine())!=null;){
                n++;lines++;
                require(lines<=120000,"Более 120 000 строк");
                if(raw.length()>2500){warn(name,"Длинные строки пропущены");continue;}
                String line=raw.trim();
                if(line.isEmpty()||line.startsWith("//")&&!line.contains("TODO"))continue;
                String at=name+" · "+n;
                Matcher dep=DEP.matcher(line);
                if(dep.find()){
                    String[] parts=dep.group(1)!=null?dep.group(1).split(":"):dep.group(2).split("==|>=|~=");
                    if(parts.length==3)dependency(at,parts[0]+":"+parts[1],parts[2]);
                    if(parts.length==2)dependency(at,parts[0],parts[1]);
                }
                for(int i=0;i<patterns.length;i++){
                    if(i==5&&!(name.endsWith(".java")||name.equals("Фрагмент")))continue;
                    if(patterns[i].matcher(line).find())warn(at,RULES[i][1]);
                }
                if(line.length()>4&&blocks.size()<12000){
                    block.add(line);
                    if(block.size()==6){
                        String other=blocks.put(hash(String.join("\n",block)),at);
                        if(other!=null)warn(at,"Повтор блока из 6 строк, см. "+clip(other,100));
                        block.remove(0);
                    }
                }
            }
        }
    }
    static String utf8(byte[] data)throws Exception{
        return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
    }
    static AiDeveloper parse(InputStream in,String name)throws Exception{
        AiDeveloper project=new AiDeveloper();
        BufferedInputStream buffer=new BufferedInputStream(in);
        buffer.mark(4);
        boolean archive=buffer.read()=='P'&&buffer.read()=='K'&&buffer.read()==3&&buffer.read()==4;
        buffer.reset();
        if(archive){
            int total=0,n=0;
            try(ZipInputStream z=new ZipInputStream(buffer)){
                for(ZipEntry e;(e=z.getNextEntry())!=null;){
                    String path=e.getName().replace('\\','/');
                    require(++n<=400&&path.length()<=250&&!path.startsWith("/")&&!path.contains("../")&&!path.matches("(?s).*\\p{Cntrl}.*"),"Неподходящий путь или более 400 элементов");
                    byte[] data=read(z,Math.min(MAX_FILE,MAX_PROJECT-total));
                    total+=data.length;
                    if(e.isDirectory())continue;
                    if(!SOURCE.matcher(path).matches()||path.matches("(?i).*(?:^|/)(?:secrets|local\\.properties|\\.env|google-services\\.json)(?:\\..*)?$")){
                        project.skipped++;continue;
                    }
                    try{project.add(path,utf8(data));}catch(java.nio.charset.CharacterCodingException ignored){project.skipped++;}
                }
            }
        }else project.add(name,utf8(read(buffer,MAX_FILE)));
        require(!project.files.isEmpty(),"В архиве нет поддерживаемых исходников UTF-8");
        return project;
    }
    String report(){
        StringBuilder sb=new StringBuilder("Статический обзор · без запуска кода\n");
        sb.append("Файлы · ").append(files.size()).append("   Строки · ").append(lines).append("   Байты · ").append(size).append("\nПропущено · ").append(skipped);
        sb.append("\n\nНаблюдения · ").append(issues.size()).append(" из первых 90 возможных\n");
        if(issues.isEmpty())sb.append("По локальным правилам совпадений нет\n");
        for(String issue:issues)sb.append("• ").append(issue).append('\n');
        sb.append("\nЗависимости · ").append(deps.size()).append("\n");
        for(String dep:deps)sb.append(dep).append('\n');
        sb.append("\nСтруктура проекта\n");
        for(String path:files.keySet())sb.append(path).append('\n');
        return clip(sb.toString(),24000);
    }
    static String tidy(String s){
        return s.replaceAll("(?<![\\t ])[\\t ]++(?=\\r?\\n|\\z)","").replaceAll("(?<![\\r\\n])[\\r\\n]++\\z","")+(s.contains("\r\n")?"\r\n":"\n");
    }
    static String diff(String a,String b){
        String[] old=a.split("\n",-1),next=b.split("\n",-1);
        StringBuilder out=new StringBuilder();int changes=0;
        for(int i=0;i<Math.max(old.length,next.length);i++){
            String x=i<old.length?old[i]:null,y=i<next.length?next[i]:null;
            if(Objects.equals(x,y))continue;
            changes++;
            if(changes<=20)out.append("\nСтрока ").append(i+1).append("\n− ").append(show(x)).append("\n+ ").append(show(y)).append('\n');
        }
        return "Различающихся позиций · "+changes+"\nПервые 20, пробелы обозначены точками\n"+out;
    }
    static String show(String x){return x==null?"∅":clip(x,180).replace(" ","·").replace("\t","→");}
    static String tests(String text){
        Matcher python=Pattern.compile("(?m)^def\\s+([a-zA-Z_]\\w*)\\s*\\(([^)\\n]{0,240})\\)").matcher(text);
        if(python.find()){
            String fn=python.group(1);
            String args=python.group(2).trim();
            int n=args.isEmpty()?0:args.split(",").length;
            StringBuilder b=new StringBuilder("# Сохраните функцию в subject.py. Уточните входы и ожидаемые значения.\nimport pytest\nfrom subject import "+fn+"\n\n@pytest.mark.parametrize('args, expected', [\n");
            for(int i:new int[]{0,1,-1})b.append("    ([").append(String.join(", ",Collections.nCopies(n,Integer.toString(i)))).append("], ...),\n");
            return b+" ])\ndef test_"+fn+"(args, expected):\n    if expected is ...:\n        pytest.skip('Задайте ожидаемый результат')\n    assert "+fn+"(*args) == expected\n";
        }
        Matcher method=Pattern.compile("\\b(?:fun|function|void|String|boolean|int|long|double)\\s+(\\w+)\\s*\\(").matcher(text);
        String name=method.find()?method.group(1):"Target";
        return "import org.junit.*;\n\npublic class "+name+"Test {\n"+
            "    @Test public void typicalInput() {\n        Assume.assumeTrue(\"Укажите вход и результат для "+name+"\", false);\n    }\n"+
            "    @Test public void boundaryInput() {\n        Assume.assumeTrue(\"Проверьте пустые и предельные значения\", false);\n    }\n"+
            "    @Test public void invalidInput() {\n        Assume.assumeTrue(\"Укажите ожидаемую ошибку\", false);\n    }\n}";
    }

    // Values are data, never source expressions from the example field.
    static String literal(Object value,boolean python)throws Exception{
        if(value instanceof String){
            String s=(String)value;
            require(!s.matches("(?s).*\\p{Cntrl}.*"),"Строки должны быть без управляющих символов");
            return "\""+s.replace("\\","\\\\").replace("\"","\\\"")+"\"";
        }
        if(value instanceof Boolean)return python?((boolean)value?"True":"False"):value.toString();
        require(value instanceof Integer||python&&value instanceof Long,"Используйте целые числа, строки или логические значения");
        return value.toString();
    }
    static String examples(String body,String data)throws Exception{
        Matcher fn=Pattern.compile("(?m)^def\\s+([a-zA-Z_]\\w*)\\s*\\(").matcher(body);
        boolean python=fn.find();
        String method="",className="";
        if(python)method=fn.group(1);
        else{
            Matcher type=Pattern.compile("\\bclass\\s+([A-Za-z_]\\w*)").matcher(body);
            Matcher java=Pattern.compile("\\bpublic\\s+static\\s+(int|String|boolean)\\s+([A-Za-z_]\\w*)\\s*\\(").matcher(body);
            require(type.find()&&java.find(),"Нужна Python-функция или публичный статический метод Java с результатом int, String или boolean");
            method=java.group(2);className=type.group(1);
        }
        StringBuilder out=new StringBuilder();
        if(python)out.append("from subject import ").append(method).append("\n\n");
        else{
            Matcher pkg=Pattern.compile("(?m)^\\s*package\\s+([A-Za-z_][\\w.]*)\\s*;").matcher(body);
            if(pkg.find())out.append("package ").append(pkg.group(1)).append(";\n\n");
            out.append("import org.junit.Test;\nimport static org.junit.Assert.assertEquals;\n\npublic class ").append(className).append("Test {\n");
        }
        org.json.JSONArray cases=new org.json.JSONArray(data);
        require(cases.length()>0&&cases.length()<=30,"Нужно от 1 до 30 примеров");
        for(int i=0;i<cases.length();i++){
            org.json.JSONArray test=cases.getJSONArray(i);
            require(test.length()==2,"Формат примера [[входы], результат]");
            org.json.JSONArray args=test.getJSONArray(0);
            List<String> inputs=new ArrayList<>();
            for(int j=0;j<args.length();j++)inputs.add(literal(args.get(j),python));
            String expected=literal(test.get(1),python);
            String call=method+"("+String.join(", ",inputs)+")";
            if(python)out.append("\ndef test_").append(method).append("_").append(i+1).append("():\n    assert ").append(call).append(" == ").append(expected).append("\n");
            else out.append("    @Test public void case").append(i+1).append("() {\n        assertEquals(").append(expected).append(", ").append(className).append(".").append(call).append(");\n    }\n");
        }
        return python?out.toString():out.append("}\n").toString();
    }
}
