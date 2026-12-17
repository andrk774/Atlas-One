package ru.paket;

import java.io.*;
import java.nio.file.Files;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.zip.*;

/** Round-trip this project's own signed APK in scratch space, then check every DEX and native library. */
public final class FullRebuild {
    static byte[] digest(ZipFile z,String n)throws Exception{
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        try(InputStream in=z.getInputStream(z.getEntry(n))){
            byte[] b=new byte[65536];int size;while((size=in.read(b))!=-1)hash.update(b,0,size);
        }
        return hash.digest();
    }
    public static void main(String[] args)throws Exception{
        File raw=new File(args[0]),credentials=new File(args[1]),scratch=new File(args[2]);
        ApkIndex index=new ApkIndex(raw);
        ApkProject project=new ApkProject(index);
        String file="assets/console/index.html";
        project.edit(file,project.text(file)+"\n");
        String edited=null;
        if(args.length>3){
            String manifest=ManifestEditor.PATH;
            project.edit(manifest,project.text(manifest).replace("versionName=\"0.14\"","versionName=\"0.14-lab\""));
            for(String dex:index.dex)if(index.classes(dex).contains("ru.volna.Car"))edited=dex;
            if(edited==null)throw new AssertionError();
            String code=project.code(edited,"ru.volna.Car",false,scratch);
            project.edit(code,project.text(code)+"\n.method private static atlasLabCaption()Ljava/lang/String;\n"+
                "    .registers 1\n    const-string v0, \"Atlas lab\"\n    return-object v0\n.end method\n");
            if(project.count()!=3)throw new AssertionError("three edits expected");
        }
        char[] pwd=Files.readAllLines(new File(credentials,"local.pass").toPath()).get(0).toCharArray();
        KeyStore ks=KeyStore.getInstance("PKCS12");
        try(InputStream in=new FileInputStream(new File(credentials,"local.p12"))){ks.load(in,pwd);}
        File result=project.build(scratch,(PrivateKey)ks.getKey("local",pwd),(X509Certificate)ks.getCertificate("local"));
        if(edited!=null){
            ApkIndex fresh=new ApkIndex(result);
            if(!fresh.xml(ManifestEditor.PATH).contains("0.14-lab")
                ||!fresh.smali(edited,"ru.volna.Car").contains("Atlas lab")
                ||!fresh.classes(edited).equals(index.classes(edited)))throw new AssertionError("edits");
            System.out.println("PASS manifest, merged "+edited+", "+fresh.classes(edited).size()+" original class names retained");
        }
        try(ZipFile original=new ZipFile(raw);ZipFile copy=new ZipFile(result)){
            int dex=0,libs=0;
            for(String n:index.entries)if(n.endsWith(".dex")||n.endsWith(".so")){
                if(!n.equals(edited)&&!Arrays.equals(digest(original,n),digest(copy,n)))throw new AssertionError(n);
                if(n.endsWith(".dex"))dex++;else libs++;
            }
            if(dex!=3||libs!=72||Arrays.equals(digest(original,file),digest(copy,file)))throw new AssertionError("Mismatch");
            System.out.println("PASS rebuilt signed copy with updated HTML, identical SHA-256 for "+(edited==null?dex:dex-1)+" DEX and "+libs+" native libraries");
        }
        Files.move(result.toPath(),new File(scratch,"rebuilt.apk").toPath());
    }
}
