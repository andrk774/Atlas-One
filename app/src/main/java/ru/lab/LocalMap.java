package ru.lab;
import java.util.*;
import java.io.*;
import java.util.regex.*;
import java.util.zip.*;

/** A static index over small text files. No execution, extraction or path resolution on disk. */
final class LocalMap {
    private static final Pattern IMPORT=Pattern.compile("^[ \\t]*(?:from[ \\t]+([.\\w]+)[ \\t]+)?import[ \\t]+([^#;]+)");
    private static boolean reaches(Map<String,Set<String>> graph,String node,String target,Set<String> seen){
        if(node.equals(target))return true;
        if(!seen.add(node))return false;
        for(String n:graph.getOrDefault(node,Collections.emptySet()))if(reaches(graph,n,target,seen))return true;
        return false;
    }
    static String imports(InputStream src)throws IOException{
        if(src==null)throw new IOException("Нет доступа к ZIP");
        Map<String,Set<String>> graph=new TreeMap<>();
        int total=0,entries=0,edges=0;
        try(ZipInputStream z=new ZipInputStream(src)){
            ZipEntry e;
            byte[] buf=new byte[8192];
            while((e=z.getNextEntry())!=null){
                if(++entries>1000||Thread.interrupted())throw new IOException("Слишком много файлов или отмена");
                String path=e.getName();
                boolean use=path.endsWith(".py")&&path.matches("[\\p{L}0-9_./-]{1,200}")&&!path.startsWith("/")&&!path.contains("..");
                ByteArrayOutputStream b=new ByteArrayOutputStream();
                for(int n;(n=z.read(buf))!=-1;){
                    if((total+=n)>8*1024*1024||Thread.interrupted())throw new IOException("Предел распакованных данных 8 МиБ или отмена");
                    if(use)b.write(buf,0,n);
                }
                if(!use)continue;
                String module=path.substring(0,path.length()-3).replace('/','.').replaceFirst("\\.__init__$","");
                if(graph.size()>=200||graph.containsKey(module))throw new IOException("Повтор модуля или более 200 модулей");
                Set<String> out=new TreeSet<>();graph.put(module,out);
                BufferedReader lines=new BufferedReader(new StringReader(LocalTools.utf8(b.toByteArray())));
                for(String line;(line=lines.readLine())!=null;){
                    Matcher m=IMPORT.matcher(line);if(!m.find())continue;
                    String from=m.group(1), prefix="";
                    if(from!=null&&from.startsWith(".")){
                        String pkg=path.endsWith("/__init__.py")?module:module.substring(0,Math.max(0,module.lastIndexOf('.')));
                        int dots=1;
                        while(dots<from.length()&&from.charAt(dots)=='.'&&!pkg.isEmpty()){
                            pkg=pkg.substring(0,Math.max(0,pkg.lastIndexOf('.')));
                            dots++;
                        }
                        if(pkg.isEmpty())continue;
                        prefix=pkg+".";
                        from=dots==from.length()?null:from.substring(dots);
                    }
                    String targets=from==null?m.group(2):from;
                    if(targets.length()>65536)throw new IOException("Слишком длинная строка импорта");
                    for(String token:targets.split(",")){
                        if(token.trim().isEmpty())continue;
                        String name=prefix+token.trim().split("\\s+",2)[0];
                        if(name.length()>160||!name.matches("[.\\w]+"))continue;
                        if(out.add(name)&&++edges>1200)throw new IOException("Более 1200 связей");
                    }
                }
            }
        }
        if(graph.isEmpty())throw new IOException("В ZIP нет модулей Python");
        StringBuilder report=new StringBuilder("Статические импорты от корня ZIP. Динамические вызовы и многострочные выражения не учитываются.\n");
        for(String from:graph.keySet()){
            report.append('\n').append(from).append('\n');
            for(String to:graph.get(from))report.append("  → ").append(to).append(!graph.containsKey(to)?" · вне проекта":reaches(graph,to,from,new HashSet<>())?" · ЦИКЛ":"").append('\n');
        }
        return report.toString();
    }
    private static final Pattern PUBLIC=Pattern.compile("\\bpublic\\s+([^;{}()=\\n]{1,240})(\\([^()\\n]{0,300}\\))?\\s*(?:\\{([^{}\\n]{0,160})\\}|[;{=])");
    static Set<String> api(String text){
        Set<String> found=new TreeSet<>();
        Matcher m=PUBLIC.matcher(text);
        while(m.find()){
            String decl=m.group(1).trim();
            if(m.group(2)!=null)decl+=m.group(2);
            else if(m.group(3)!=null&&m.group(3).matches(".*\\b(get|set|init)\\s*;.*"))decl+=" { "+m.group(3).trim()+" }";
            found.add(decl.replaceAll("\\s+"," "));
        }
        return found;
    }
    static String compare(String left,String right){
        Set<String> before=api(left),after=api(right);
        StringBuilder out=new StringBuilder("Предварительное сравнение простых открытых объявлений C# на одной строке. Вложенность типов, условная компиляция и тела методов не сопоставляются.\n");
        for(String item:before)if(!after.contains(item))out.append("\n− ").append(item);
        for(String item:after)if(!before.contains(item))out.append("\n+ ").append(item);
        if(before.equals(after))out.append(before.isEmpty()?"\nНет распознанных объявлений":"\nУ распознанных объявлений различий нет");
        return out.toString();
    }
}
