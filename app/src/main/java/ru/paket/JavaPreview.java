package ru.paket;

import java.io.*;
import java.util.function.Consumer;
import java.util.concurrent.CancellationException;
import jadx.api.*;
import jadx.api.plugins.input.data.*;
import jadx.plugins.input.dex.DexInputPlugin;

/** The only input to JADX is the selected DEX, never the original APK or filesystem paths from it. */
final class JavaPreview {
    private JavaPreview(){}
    static String read(ApkIndex apk,String file,String dotted,File cache)throws Exception{
        if(!apk.dex.contains(file))throw new IOException("Выберите DEX");
        String root=dotted.split("\\$",2)[0];
        if(root.isEmpty())root=dotted;
        String prefix="L"+root.replace('.','/');
        String descriptor="L"+dotted.replace('.','/')+";";
        int budget=(int)Math.min(48L<<20,Runtime.getRuntime().maxMemory()/4);
        byte[] bytes=apk.bytes(file,budget);
        if(bytes.length<112)throw new IOException("Повреждён DEX");
        JadxArgs cfg=new JadxArgs();cfg.setThreadsCount(1);
        cfg.setOutDir(cache);cfg.setSkipFilesSave(true);cfg.setSkipResources(true);
        cfg.setDeobfuscationOn(false);cfg.setInlineAnonymousClasses(false);
        cfg.setInlineMethods(false);cfg.setUseSourceNameAsClassAlias(false);
        cfg.setAllowInlineKotlinLambda(false);
        try(JadxDecompiler engine=new JadxDecompiler(cfg)){
            ILoadResult data=new DexInputPlugin().loadDex(bytes,"input.dex");
            boolean[] found={false};
            engine.addCustomLoad(new ILoadResult(){
                @Override public void visitClasses(Consumer<IClassData> sink){
                    String head=prefix+";",children=prefix+"$";int[] n={0};
                    data.visitClasses(c->{
                        if(Thread.currentThread().isInterrupted())throw new CancellationException();
                        String name=c.getType();
                        if(name.equals(descriptor))found[0]=true;
                        if(name.equals(head)||name.startsWith(children)){
                            if(++n[0]>256)throw new IllegalStateException("Слишком много вложенных классов");
                            sink.accept(c);
                        }
                    });
                }
                @Override public boolean isEmpty(){return false;}
                @Override public void visitResources(Consumer<IResourceData> consumer){}
                @Override public void close()throws IOException{data.close();}
            });
            engine.load();ApkIndex.alive();
            if(!found[0])throw new IOException("Класс не найден в этом DEX");
            JavaClass target=engine.searchJavaClassByOrigFullName(root);
            if(target==null)target=engine.searchJavaClassByOrigFullName(dotted);
            if(target==null)throw new IOException("JADX не смог разрешить класс. Откройте Smali.");
            String code=target.getCode();
            if(code==null||code.trim().isEmpty())throw new IOException("Нет вывода Java. Откройте Smali.");
            ApkIndex.alive();
            return code.length()>ApkIndex.TEXT?code.substring(0,ApkIndex.TEXT)+ApkIndex.MORE:code;
        }
    }
}
