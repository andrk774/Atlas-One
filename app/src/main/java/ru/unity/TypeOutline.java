package ru.unity;

import java.io.IOException;
import java.util.*;
import java.util.regex.*;
import static ru.unity.UnityFile.*;

/** Generate review-only C# contracts from the already validated declaration model.
 * No free-form input text is copied into executable code. Unsupported syntax stays
 * in the associated .cs.txt report. */
final class TypeOutline {
    private static final String ID="[A-Za-z_][A-Za-z0-9_]{0,120}";
    private static final String PATH=ID+"(?:\\."+ID+"){0,24}";
    private static final String ACCESS="(?:(?:public|private|internal|protected|static|abstract|virtual|sealed|override|extern) ){0,6}";
    private static final Pattern PROPERTY=Pattern.compile(ACCESS+"("+PATH+") ("+ID+") \\{ (get; )?(set; )?\\}");
    private static final Pattern METHOD=Pattern.compile("("+ACCESS+")(?:(("+PATH+")) )?("+ID+")\\(([^()]*)\\);");
    private static final Pattern BASE=Pattern.compile("(?:(?:public )?(?:class|interface|struct)) "+ID+" : (.+) \\{");
    private static final String STUB="{ throw new global::System.NotSupportedException(); }";
    private static String name(String path){return "@"+path.replace(".",".@");}
    private static String type(String t){
        if(t.equals("System.Void"))return "void";
        if(t.matches("System\\.(Int16|Int32|Int64|UInt16|UInt32|UInt64|String|Char|Single|Double|Decimal|Boolean|Byte|SByte|Object)"))
            return "global::"+t;
        return "object";
    }
    private static String parameters(String text){
        if(text.isEmpty())return "";
        String[] pairs=text.split(", ",-1);
        if(pairs.length>128)return null;
        StringBuilder out=new StringBuilder();
        Set<String> taken=new HashSet<>();
        for(int i=0;i<pairs.length;i++){
            String[] p=pairs[i].split(" ",-1);
            if(p.length!=2||!p[0].matches(PATH)||p[0].equals("System.Void"))return null;
            String id=p[1].matches(ID)?p[1]:"arg"+i;
            while(!taken.add(id))id+="_";
            out.append(i==0?"":", ").append(type(p[0])).append(" @").append(id);
        }
        return out.toString();
    }
    static String generate(Il2CppIndex.Report report,int unit)throws IOException{
        Map<String,String> known=new HashMap<>();
        for(Il2CppIndex.Part p:report.parts){
            if(p.type.matches(ID)&&(p.namespace.isEmpty()||p.namespace.matches(PATH))&&
                    (p.kind.equals("class")||p.kind.equals("interface")||p.kind.equals("struct"))){
                String full=(p.namespace.isEmpty()?"":p.namespace+".")+p.type;
                if(known.put(full,p.kind)!=null)known.put(full,"");
            }
        }
        StringBuilder out=new StringBuilder();
        for(Il2CppIndex.Part p:report.parts){
            check();
            String full=(p.namespace.isEmpty()?"":p.namespace+".")+p.type;
            if(!p.kind.equals(known.get(full)))continue;
            String[] lines=report.text.substring(p.start,p.end).split("\n");
            String root="AtlasContracts.Module"+unit;
            out.append("namespace "+root+(p.namespace.isEmpty()?"":"."+name(p.namespace))+" {\n");
            out.append("public "+p.kind+" @"+p.type);
            boolean first=true;
            for(String line:lines){
                Matcher parents=BASE.matcher(line);
                if(parents.matches())for(String rel:parents.group(1).split(", ")){
                    if(!known.containsKey(rel)||known.get(rel).isEmpty()||rel.equals(full))continue;
                    out.append(first?" : ":", ").append("global::"+root+"."+name(rel));first=false;
                }
            }
            out.append(" {\n");
            boolean contract=p.kind.equals("interface");
            for(String line:lines){
                if(!line.startsWith("    ")||line.length()>2048)continue;
                String row=line.trim();
                Matcher prop=PROPERTY.matcher(row),method=METHOD.matcher(row);
                if(prop.matches()&&!prop.group(1).equals("System.Void")){
                    String access=contract?"":row.contains("static ")?"public static ":"public ";
                    out.append("    "+access+type(prop.group(1))+" @"+prop.group(2)+" { ");
                    if(prop.group(3)!=null)out.append(contract?"get; ":"get "+STUB+" ");
                    if(prop.group(4)!=null)out.append(contract?"set; ":"set "+STUB+" ");
                    out.append("}\n");
                }else if(method.matches()){
                    String member=method.group(4),args=parameters(method.group(5));
                    if(args==null||member.startsWith("get_")||member.startsWith("set_"))continue;
                    boolean ctor=method.group(2)==null,stat=method.group(1).contains("static ");
                    if(ctor&&(!member.equals(p.type)||contract||stat))continue;
                    if(contract&&stat)continue;
                    String prefix=contract?"":stat?"public static ":"public ";
                    out.append("    "+prefix+(ctor?"":type(method.group(2))+" ")+"@"+member+"("+args+")"+(contract?";":" "+STUB)+"\n");
                }
                need(out.length()<3*MB,"Слишком большая схема классов");
            }
            out.append("}\n}\n");
        }
        return out.length()==0?"":"// Review only. Generated stubs throw. Unknown types use object.\n"+out;
    }
}
