package ru.atlas.one;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;

/** Scan calls without defining or running guest classes. Unchecked does not imply support. */
final class ApiSurvey {
    private final Set<String> local=new HashSet<>(),calls=new LinkedHashSet<>();
    private int bytes=16<<20;
    private boolean clipped;
    void scan(InputStream in)throws IOException{
        byte[] code=JavaLibrary.read(in,Math.min(524288,bytes));
        bytes-=code.length;
        if(bytes<0||local.size()>=256)throw new IOException("Слишком много классов для обзора");
        ClassReader reader=new ClassReader(code);
        String source=reader.getClassName();local.add(source);
        reader.accept(new ClassVisitor(Opcodes.ASM9){
            @Override public MethodVisitor visitMethod(int access,String method,String desc,String sig,String[] exceptions){
                return new MethodVisitor(Opcodes.ASM9){
                    @Override public void visitMethodInsn(int op,String owner,String name,String descriptor,boolean itf){
                        if(calls.size()>=1500||owner.length()+name.length()+source.length()+method.length()>350){clipped=true;return;}
                        calls.add(owner+"\t"+source+"."+method+" → "+owner+"."+name);
                    }
                };
            }
        },ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
    }
    static String inspect(File file,String ext)throws Exception{
        ApiSurvey report=new ApiSurvey();
        if("class".equals(ext)){try(InputStream in=new FileInputStream(file)){report.scan(in);}}
        else try(ZipFile zip=new ZipFile(file)){
            if(zip.size()>JavaLibrary.MAX_ENTRIES)throw new IOException("Слишком много записей");
            for(Enumeration<? extends ZipEntry> it=zip.entries();it.hasMoreElements();){
                ZipEntry e=it.nextElement();String n=e.getName();
                if(n.endsWith(".class")&&!n.startsWith("META-INF/")&&!n.equals("module-info.class"))
                    try(InputStream in=zip.getInputStream(e)){report.scan(in);}
            }
        }
        return report.summary();
    }
    String summary(){
        StringBuilder denied=new StringBuilder(),other=new StringBuilder();
        for(String call:calls){
            int at=call.indexOf('\t');String owner=call.substring(0,at);
            if(local.contains(owner))continue;
            boolean blocked=owner.startsWith("java/net/")||owner.startsWith("java/nio/file/")||owner.startsWith("java/lang/reflect/")
                ||owner.startsWith("javax/microedition/io/")||owner.startsWith("android/")||owner.equals("java/lang/ProcessBuilder");
            StringBuilder target=blocked?denied:other;
            if(target.length()<22000)target.append(call.substring(at+1).replace('/','.')).append('\n');else clipped=true;
        }
        return "Без запуска • классов "+local.size()+". Прямые вызовы без динамической диспетчеризации. Поддержка отдельных методов зависит от локальной среды."+
            (clipped?" Список сокращён.":"")+"\n\nНедоступны в PocketVM\n"+(denied.length()==0?"Не обнаружены\n":denied)+"\nВнешние вызовы • требуют проверки\n"+other;
    }
}
