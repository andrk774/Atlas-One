package ru.fraza.translate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import ru.fraza.translate.Neural48.Language;

/** Host audit of route eligibility only. No weights, model execution or quality claims.
 * Run with the compiled app on the classpath. Optional argument is the assets directory.
 * TSV on stdout. Each direction counts distinct language codes, not distinct models.
 */
public final class Catalog496 {
    private static Map<String,String[]> read(Path path) throws Exception {
        Map<String,String[]> rows=new LinkedHashMap<>();
        for(String line:Files.readAllLines(path)){
            String[] f=line.split("\\t",4);
            if(f.length!=4||f[0].isBlank()||f[1].isBlank()||rows.put(f[0],f)!=null)
                throw new IllegalArgumentException("Malformed or duplicate row in "+path+": "+line);
        }
        if(rows.size()!=233)throw new IllegalStateException(path+" has "+rows.size()+" codes");
        return rows;
    }

    private static void count(Language[] langs,int[][] counts,boolean full){
        int supported=0,manualCodes=0,aliases=0,auto=0,manual=0;
        int offset=full?4:0;
        for(int i=0;i<langs.length;i++){
            Language a=langs[i];
            if(a.supported())supported++;
            if(a.manual())manualCodes++;
            for(int j=0;j<langs.length;j++){
                Language b=langs[j];
                boolean same=a.tag.equals(b.tag);
                if(i!=j&&a.supported()&&same)aliases++;
                boolean ok=Neural48.route(a,b);
                if(ok!=(i!=j&&a.supported()&&b.supported()&&!same))
                    throw new IllegalStateException(a.code+" -> "+b.code);
                if(!ok)continue;
                boolean explicit=a.manual()||b.manual();
                int column=offset+(explicit?2:0);
                counts[i][column]++;
                counts[j][column+1]++;
                if(explicit)manual++;else auto++;
            }
        }
        if(auto+manual!=supported*(supported-1)-aliases)throw new IllegalStateException("Route count");
        System.err.printf("%s codes=%d manualCodes=%d aliasPairsExcluded=%d auto=%d manual=%d total=%d%n",
                full?"Full":"Universal",supported,manualCodes,aliases,auto,manual,auto+manual);
    }

    public static void main(String[] args)throws Exception{
        Path assets=Path.of(args.length==0?"app/src/main/assets":args[0]);
        Map<String,String[]> routes=read(assets.resolve("neural48/routes.tsv"));
        Map<String,String[]> dict=read(assets.resolve("language/offline47/index.tsv"));
        if(!routes.keySet().equals(dict.keySet()))throw new IllegalStateException("Dictionary/route codes differ");
        Language[] full=new Language[routes.size()],universal=new Language[full.length];
        int k=0;
        for(String[] row:routes.values()){
            full[k]=new Language(row);
            // Mirror Neural48.languages() when the MADLAD assets are absent.
            universal[k]=full[k].optional()?new Language(new String[]{row[0],"-","none",""}):full[k];
            if(Integer.parseInt(dict.get(row[0])[2])<=0)throw new IllegalStateException(row[0]);
            k++;
        }
        int[][] counts=new int[k][8];
        count(universal,counts,false);
        count(full,counts,true);
        StringBuilder tsv=new StringBuilder("code\ttag\tdict_entries");
        for(String build:new String[]{"universal","full"})
            for(String mode:new String[]{"auto","manual"})
                tsv.append("\t").append(build).append("_").append(mode).append("_out\t")
                        .append(build).append("_").append(mode).append("_in");
        for(int i=0;i<k;i++){
            Language a=full[i];
            tsv.append("\n").append(a.code).append("\t").append(a.tag).append("\t").append(dict.get(a.code)[2]);
            for(int j=0;j<8;j++){
                if(counts[i][j]!=counts[i][j^1])throw new IllegalStateException("Asymmetric: "+a.code);
                tsv.append("\t").append(counts[i][j]);
            }
        }
        System.out.println(tsv);
    }
}
