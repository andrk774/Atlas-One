package ru.paket;
import java.util.*;

/** Keep open prefixes independent of the temporary flat search results. */
final class ApkTree {
    final Set<String> expanded=new HashSet<>();
    boolean active;
    int scroll;
    void toggle(String folder){
        if(!expanded.add(folder))expanded.remove(folder);
    }
    List<String> rows(List<String> files){
        Set<String> rows=new LinkedHashSet<>();
        for(String file:files){
            int pos=0;
            while(true){
                int slash=file.indexOf('/',pos);
                if(slash<0){rows.add(file);break;}
                String folder=file.substring(0,slash+1);
                rows.add(folder);
                if(!expanded.contains(folder))break;
                pos=slash+1;
            }
        }
        return new ArrayList<>(rows);
    }
    String label(String path){
        String stripped=path.endsWith("/")?path.substring(0,path.length()-1):path;
        StringBuilder prefix=new StringBuilder();
        for(int i=0;i<stripped.length()&&prefix.length()<16;i++)if(stripped.charAt(i)=='/')prefix.append("  ");
        if(path.endsWith("/"))prefix.append(expanded.contains(path)?"▾  ":"▸  ");
        return prefix+stripped.substring(stripped.lastIndexOf('/')+1);
    }
}
