package ru.paket;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import java.io.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.nio.file.Files;
import java.util.*;
public final class CodeRoundTrip{
 static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);System.out.println("PASS "+text);}
 interface Test {void run() throws Exception;}
 static void reject(Test test,String message)throws Exception{
    try{test.run();throw new AssertionError(message);}catch(IOException e){check(true,message+" "+e.getMessage());}
 }
 public static void main(String[] args)throws Exception{
    File d=new File(args[0]);File f=new File(d,"code.apk");byte[] before=Files.readAllBytes(f.toPath());
    ApkIndex a=new ApkIndex(f);ApkProject project=new ApkProject(a);
    String java=project.code("classes.dex","demo.atlas.sample.Welcome",true,d);
    String smali=project.code("classes.dex","demo.atlas.sample.Answer",false,d);
    String x="AndroidManifest.xml";
    String j=project.text(java),s=project.text(smali),xml=project.text(x);
    check(j.contains("First")&&s.contains("0x15")&&xml.contains("original"),"before");
    reject(()->project.edit(java,"bad syntax"),"invalid Java");
    reject(()->project.edit(smali,".class invalid"),"invalid Smali");
    reject(()->project.edit(x,"<manifest>"),"broken XML");
    reject(()->project.edit(x,xml.replace("versionCode=\"1\"","versionCode=\"bad\"")),"bad version");
    reject(()->project.edit(x,xml.replace("demo.atlas.sample","demo.atlas.other")),"package name preserved");
    reject(()->project.edit(x,xml.replace("</application>","<extra/></application>")),"new tag");
    reject(()->project.edit(smali,s.replace("sample/Answer;","sample/Other;")),"class name preserved");
    check(project.count()==0,"errors keep clean draft");
    project.edit(java,j.replace("First","Second"));
    project.edit(smali,s.replace("0x15","0x2a"));
    project.edit(x,xml.replace("original","changed").replace("versionCode=\"1\"","versionCode=\"2\"").replace("Demo","Новый заголовок"));
    project.edit("assets/note.txt","edited");
    String other=project.code("classes.dex","demo.atlas.sample.Welcome",false,d);
    reject(()->project.edit(other,project.text(other).replace("First","Third")),"two languages cannot overwrite one class");
    check(project.count()==4,"four pending edits");
    reject(()->project.edit(java,"no class"),"invalid replacement");
    check(project.text(java).contains("Second"),"valid draft retained");
    char[] pw=Files.readAllLines(new File(d,"local.pass").toPath()).get(0).toCharArray();
    KeyStore store=KeyStore.getInstance("PKCS12");try(InputStream in=new FileInputStream(new File(d,"local.p12"))){store.load(in,pw);}
    File out=project.build(d,(PrivateKey)store.getKey("local",pw),(X509Certificate)store.getCertificate("local"));
    ApkIndex r=new ApkIndex(out);
    check(Arrays.equals(before,Files.readAllBytes(f.toPath())),"input unchanged");
    check(r.xml(x).contains("Новый заголовок")&&r.xml(x).contains("changed")&&r.xml(x).contains("versionCode=\"2\""),"manifest and integer");
    check(JavaPreview.read(r,"classes.dex","demo.atlas.sample.Welcome",d).contains("Second"),"Java actually compiled");
    check(r.smali("classes.dex","demo.atlas.sample.Answer").contains("0x2a"),"Smali actually assembled");
    check(r.classes("classes.dex").equals(a.classes("classes.dex")),"all class IDs retained");
    check(new ApkProject(r).text("assets/note.txt").equals("edited"),"asset changed too");
    project.undo(java);check(project.count()==3&&project.text(java).equals(j),"undo Java");
    project.clear();check(project.count()==0&&project.text(x).equals(xml),"undo all");
    Files.move(out.toPath(),new File(d,"updated.apk").toPath(),REPLACE_EXISTING);
 }
}
