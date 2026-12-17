package ru.paket;

import java.io.*;
import java.util.*;
import java.util.zip.*;

public class ApkPreview {
    static void check(boolean value,String label){
        if(!value)throw new AssertionError(label);
        System.out.println("PASS "+label);
    }
    public static void main(String[] args)throws Exception{
        File source=new File(args[0]);
        ApkIndex apk=new ApkIndex(source);
        check(apk.dex.size()>1&&apk.entries.size()>30,"multidex index");
        String text=apk.xml("AndroidManifest.xml");
        check(text.contains("ru.atlas.one")&&text.contains("android:name=")&&text.contains("</manifest>"),"compiled AndroidManifest.xml");
        String table=apk.resources();
        check(table.contains("drawable/one_box")&&table.contains("string/"),"ARSC resource IDs, types and names");
        int layouts=0;
        for(String xml:apk.entries)if(xml.startsWith("res/")&&xml.endsWith(".xml")){
            if(!apk.xml(xml).contains("<"))throw new AssertionError(xml);
            layouts++;
        }
        check(layouts>0,"compiled XML files "+layouts);
        boolean main=false;
        for(String n:apk.dex){
            List<String> classes=apk.classes(n);
            try(ZipFile zip=new ZipFile(source);DataInputStream in=new DataInputStream(zip.getInputStream(zip.getEntry(n)))){
                byte[] header=new byte[100];in.readFully(header);
                int count=java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(96);
                check(classes.size()>0&&classes.size()==count,n+" "+classes.size()+" classes");
            }
            if(classes.contains("ru.paket.ApkViewer")){
                check(apk.smali(n,"ru.paket.ApkViewer").contains(".method"),"viewer class to Smali");
            }
            if(classes.contains("ru.paket.Main")){
                String smali=apk.smali(n,"ru.paket.Main");
                check(smali.contains(".class")&&smali.contains("Lru/paket/Main;")&&smali.contains(".method")&&smali.contains("onCreate("),"class to Smali");
                main=true;
            }
        }
        check(main,"package viewer class found");
        try{apk.bytes("MISSING",100);throw new AssertionError();}catch(IOException expected){check(true,"missing entry rejected");}
        try{apk.bytes("classes.dex",8);throw new AssertionError();}catch(IOException expected){check(true,"bounded preview");}
        File invalid=File.createTempFile("preview-",".apk");
        try{
            try(ZipOutputStream zip=new ZipOutputStream(new FileOutputStream(invalid))){
                zip.putNextEntry(new ZipEntry("AndroidManifest.xml"));zip.write(new byte[27]);zip.closeEntry();
                zip.putNextEntry(new ZipEntry("classes.dex"));zip.write(new byte[112]);zip.closeEntry();
            }
            ApkIndex bad=new ApkIndex(invalid);
            try{bad.xml("AndroidManifest.xml");throw new AssertionError();}catch(Exception expected){check(true,"invalid XML rejected");}
            try{bad.classes("classes.dex");throw new AssertionError();}catch(Exception expected){check(true,"invalid DEX rejected");}
        }finally{invalid.delete();}
    }
}
