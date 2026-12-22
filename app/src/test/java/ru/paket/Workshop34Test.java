package ru.paket;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.junit.*;
import static org.junit.Assert.*;

public class Workshop34Test {
    @Test public void selectsCoordinatesFromJavaXmlAndSmali(){
        String source="hello\nworld";
        assertEquals(7,CodeCompiler.location("File 'Foo.java', Line 2, Column 2: error",source));
        assertEquals(7,CodeCompiler.location("XML, строка 2, столбец 2 · ошибка",source));
        assertEquals(7,CodeCompiler.location("sample.smali[2,1] mismatched input",source));
        assertEquals(-1,CodeCompiler.location("Нет координат",source));
        assertEquals(-1,CodeCompiler.location("[3,1] invalid",source));
    }
    @Test public void languageAndDefaultAreVisible(){
        List<String> refs=ManifestEditor.references("<application android:label=\"@0x7f123456\" android:description=\"@string/about\"/>");
        assertEquals(Arrays.asList("@0x7f123456","@string/about"),refs);
        Map<String,String> values=new HashMap<>();values.put("ru","Название");values.put("default","Title");
        String report=ManifestEditor.source(refs.get(0),"ru-RU",values);
        assertTrue(report,report.contains("Название")&&report.contains("Title"));
        assertTrue(ManifestEditor.source(refs.get(0),"es",values).contains("Title"));
    }
    @Test public void expandedBranchesSurviveFilteringAndParentCollapse(){
        ApkTree tree=new ApkTree();tree.active=true;
        List<String> paths=Arrays.asList("assets/a.txt","res/drawable/x.png","res/layout/y.xml");
        for(String folder:Arrays.asList("assets/","res/","res/layout/"))tree.toggle(folder);
        List<String> opened=tree.rows(paths);
        assertTrue(opened.contains("res/layout/y.xml"));assertFalse(opened.contains("res/drawable/x.png"));
        assertEquals(1,paths.stream().filter(x->x.endsWith(".png")).count());
        tree.toggle("res/");assertFalse(tree.rows(paths).contains("res/layout/"));
        tree.toggle("res/");assertEquals(opened,tree.rows(paths));
    }
    @Test public void snapshotsRememberStagedTextAndMatchingBytes(){
        Map<String,String> text=new LinkedHashMap<>();text.put("notes","first");
        Map<String,byte[]> compiled=new HashMap<>();compiled.put("notes",new byte[]{8});
        ApkProject.Snapshot point=new ApkProject.Snapshot(text,compiled);
        text.put("notes","second");compiled.clear();
        assertEquals("first",point.text.get("notes"));assertArrayEquals(new byte[]{8},point.bytes.get("notes"));
    }
    @Test public void restoreAfterUnsuccessfulBuildKeepsDraft()throws Exception{
        String path=System.getenv("EDIT_SAMPLE");Assume.assumeTrue(path!=null);
        ApkProject project=new ApkProject(new ApkIndex(new File(path)));
        String key=project.files.stream().filter(k->k.startsWith("string/title  [default]")).findFirst().get();
        project.edit(key,"Working");project.beginBuild();project.accepted();
        String first=project.changeDigest();
        project.edit(key,"Draft");project.beginBuild();
        project.restore(0);assertEquals("Working",project.text(key));assertEquals(first,project.changeDigest());
        project.restore(2);assertEquals("Draft",project.text(key));assertNotEquals(first,project.changeDigest());
    }
    @Test public void largestGrowthIsPerAdjacentVersion(){
        SortedMap<Long,long[][]> releases=new TreeMap<>();
        releases.put(3L,new long[][]{{4},{5},{30},{0}});
        releases.put(1L,new long[][]{{1},{1},{1},{1}});
        releases.put(2L,new long[][]{{5},{1},{2},{1}});
        String report=ApkReview.growth(releases);
        assertTrue(report,report.contains("Код DEX на 4 Б")&&report.contains("Ресурсы на 28 Б"));
        assertTrue(report,report.indexOf("1 → 2")<report.indexOf("2 → 3"));
    }
    private static byte[] field(int id,byte[] value)throws IOException{
        assertTrue(value.length<128);
        return concat(new byte[]{(byte)(id*8+2),(byte)value.length},value);
    }
    private static byte[] concat(byte[]... parts)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        for(byte[] bytes:parts)out.write(bytes);
        return out.toByteArray();
    }
    private static byte[] part(String name,byte[] target)throws IOException{
        return field(2,concat(field(1,target),field(2,name.getBytes(StandardCharsets.UTF_8)),field(3,new byte[0])));
    }
    @Test public void simulatorExplainsOnlyMatchingParts()throws Exception{
        byte[] group=concat(part("base.apk",new byte[0]),part("arm.apk",field(1,field(1,new byte[]{8,3}))),
            part("x86.apk",field(1,field(1,new byte[]{8,4}))),part("ru.apk",field(3,field(1,new byte[]{'r','u'}))),
            part("xhdpi.apk",field(4,field(1,new byte[]{8,6}))));
        Map<String,String> explanations=new TreeMap<>();
        Set<String> selected=Toc.simulation("arm64-v8a","320","ru",35).choose(field(1,field(2,group)),explanations);
        assertEquals(4,selected.size());assertFalse(selected.contains("x86.apk"));
        assertTrue(explanations.get("arm.apk").contains("arm64-v8a"));
        assertTrue(explanations.get("xhdpi.apk").contains("320"));
        assertTrue(explanations.get("ru.apk").contains("ru"));
        assertThrows(IOException.class,()->Toc.simulation("unknown","320","ru",35));
    }
}
