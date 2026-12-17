package ru.paket;

import java.io.*;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;

public final class Rebuild {
    static void check(boolean valid,String message){
        if(!valid)throw new AssertionError(message);
        System.out.println("PASS "+message);
    }
    static void reject(Checked op,String message)throws Exception{
        try{op.run();throw new AssertionError(message);}catch(IOException good){check(true,message);}
    }
    interface Checked {void run()throws Exception;}
    public static void main(String[] args)throws Exception{
        File dir=new File(args[0]),input=new File(dir,"input.apk");
        byte[] start=Files.readAllBytes(input.toPath());
        ApkIndex src=new ApkIndex(input);
        ApkProject project=new ApkProject(src);
        check(project.files.contains("assets/readme.txt")&&project.files.contains("res/raw/config.json"),"asset and raw support");
        reject(()->project.text("assets/binary.txt"),"reject binary as text");
        reject(()->project.edit("AndroidManifest.xml","fake"),"noneditable entry");
        reject(()->project.edit("../asset.txt","fake"),"unknown path");
        project.edit("assets/readme.txt","Тест 🧭");project.undo("assets/readme.txt");
        check(project.count()==0&&project.text("assets/readme.txt").equals("hello\n"),"discard an edit");
        project.edit("assets/readme.txt","Тест 🧭");
        project.edit("res/raw/config.json","{}");
        for(String s:project.files){
            if(s.startsWith("string/title ")&&project.text(s).equals("Same"))project.edit(s,"Atlas • Студия 🧭");
            if(s.startsWith("string/other "))project.edit(s,"Longer than the old string");
            if(s.startsWith("string/styled "))throw new AssertionError("styled");
        }
        check(project.count()==4,"independent edits including two compiled strings");
        KeyStore ks=KeyStore.getInstance("PKCS12");
        char[] pw=Files.readAllLines(new File(dir,"local.pass").toPath()).get(0).toCharArray();
        try(FileInputStream in=new FileInputStream(new File(dir,"local.p12"))){ks.load(in,pw);}
        PrivateKey key=(PrivateKey)ks.getKey("local",pw);
        X509Certificate cert=(X509Certificate)ks.getCertificate("local");
        File result=project.build(dir,key,cert);
        ApkIndex out=new ApkIndex(result);
        ApkProject saved=new ApkProject(out);
        check(Arrays.equals(start,Files.readAllBytes(input.toPath())),"original identical");
        check(saved.text("assets/readme.txt").equals("Тест 🧭")&&saved.text("res/raw/config.json").equals("{}"),"reopen UTF-8 edits");
        String table=out.resources();
        check(table.contains("string/title = Atlas • Студия 🧭")&&table.contains("string/title = Пример")&&table.contains("string/same = Same")&&table.contains("string/other = Longer than the old string"),"localized string changed without changing aliases or translations");
        check(Arrays.equals(src.bytes("AndroidManifest.xml",10000),out.bytes("AndroidManifest.xml",10000)),"manifest unchanged");
        Files.move(result.toPath(),new File(dir,"result.apk").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        project.clear();reject(()->project.build(dir,key,cert),"reject empty rebuild");
    }
}
