package ru.atlas;

import java.util.*;

/** Local completions for a single page. No project scan, persistence or network. */
final class CodeHints {
    private final String language;
    private final String[] vocabulary;

    private CodeHints(String language,String words){
        this.language=language;
        vocabulary=words.split(" ");
    }

    static CodeHints forExtension(String extension){
        switch(extension.toLowerCase(Locale.ROOT)){
            case "java":return new CodeHints("Java","public private protected package import static final class interface enum abstract extends implements override Override void boolean byte char double float int long short String StringBuilder System List ArrayList Map HashMap Object Exception throws throw try catch finally synchronized volatile transient native instanceof super this new null true false for while do if else switch case break continue default return assert record var");
            case "kt":case "kts":return new CodeHints("Kotlin","fun val var class object data interface sealed companion private protected public internal override open abstract suspend inline reified lateinit const lazy package import typealias by get set when if else is in as for while do break continue return try catch finally throw init constructor super this true false null String Int Boolean Double Long Float Unit Any List Map MutableList listOf mutableListOf println require let run apply also with");
            case "py":case "pyw":return new CodeHints("Python","def class return import from as async await lambda yield for while if elif else match case try except finally raise assert pass continue break and or not in is with global nonlocal del True False None self __init__ __name__ print isinstance str int bool float list tuple dict set range enumerate len open input super zip sorted reversed filter map");
            case "xml":return new CodeHints("XML","LinearLayout FrameLayout RelativeLayout ScrollView TextView EditText ImageView Button View manifest application activity service provider intent-filter action category uses-permission resources string style item color dimen xmlns:android android:id android:text android:name android:layout_width android:layout_height android:layout_weight android:orientation android:gravity android:padding android:visibility android:background android:textColor android:exported match_parent wrap_content vertical horizontal true false");
            case "smali":return new CodeHints("Smali",".class .super .source .field .method .end .annotation .implements .locals .registers .param .line .prologue .catch public private protected static final constructor method annotation invoke-direct invoke-static invoke-virtual invoke-super invoke-interface move-result move-result-object move-object const-string const/4 const/16 new-instance new-array check-cast iget-object iput-object sget-object sput-object return return-void return-object if-eqz if-nez goto throw");
            default:return null;
        }
    }

    private boolean part(char c){
        if(Character.isJavaIdentifierPart(c))return true;
        return ("XML".equals(language)&&(c==':'||c=='-'))||("Smali".equals(language)&&(c=='-'||c=='/'||c=='.'));
    }
    int start(CharSequence text,int cursor){
        int i=cursor;
        while(i>0&&cursor-i<=80&&part(text.charAt(i-1)))i--;
        return i;
    }
    List<String> suggest(CharSequence text,int cursor){
        if(cursor<=0||cursor>text.length())return Collections.emptyList();
        int start=start(text,cursor);
        if(start==cursor||cursor-start>80)return Collections.emptyList();
        String prefix=text.subSequence(start,cursor).toString();
        Set<String> result=new LinkedHashSet<>();
        for(String word:vocabulary){
            if(word.length()>prefix.length()&&word.regionMatches(true,0,prefix,0,prefix.length()))result.add(word);
            if(result.size()==6)break;
        }
        // Include identifiers from nearby code. Never turn a clipped token into a suggestion.
        int limit=Math.min(text.length(),cursor+2048);
        for(int i=Math.max(0,start-2048);i<limit&&result.size()<10;){
            if(!part(text.charAt(i))){i++;continue;}
            int begin=i;
            while(i<limit&&part(text.charAt(i)))i++;
            if((begin>0&&part(text.charAt(begin-1)))||(i<text.length()&&part(text.charAt(i))))continue;
            if(i-begin<=prefix.length()||i-begin>80||begin==start)continue;
            String name=text.subSequence(begin,i).toString();
            if(name.startsWith(prefix))result.add(name);
        }
        return new ArrayList<>(result);
    }
}
