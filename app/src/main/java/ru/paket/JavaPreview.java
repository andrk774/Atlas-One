package ru.paket;

import java.io.*;
import java.util.function.Consumer;
import java.util.concurrent.CancellationException;
import jadx.api.*;
import jadx.core.dex.instructions.IfNode;
import jadx.core.dex.instructions.IfOp;
import jadx.core.dex.instructions.InsnType;
import jadx.core.dex.instructions.args.*;
import jadx.core.dex.nodes.InsnNode;
import jadx.core.dex.nodes.MethodNode;
import jadx.core.dex.visitors.AbstractVisitor;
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
                    // Load the direct base in this DEX as context. Keep the cap on nested classes.
                    java.util.Set<String> parents=new java.util.HashSet<>();
                    data.visitClasses(c->{
                        if(Thread.currentThread().isInterrupted())throw new CancellationException();
                        if(head.equals(c.getType())||descriptor.equals(c.getType())){
                            String type=c.getSuperType();
                            if(type!=null&&type.endsWith(";")&&!type.startsWith("Ljava/")&&!type.startsWith("Landroid/"))parents.add(type);
                        }
                    });
                    data.visitClasses(c->{
                        if(Thread.currentThread().isInterrupted())throw new CancellationException();
                        String name=c.getType();
                        if(name.equals(descriptor))found[0]=true;
                        boolean related=parents.contains(name);
                        for(String parent:parents)if(name.startsWith(parent.substring(0,parent.length()-1)+"$"))related=true;
                        if(name.equals(head)||name.startsWith(children)||related){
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
            engine.getRoot().getPasses().add(new BooleanFlags());
            if(!found[0])throw new IOException("Класс не найден в этом DEX");
            JavaClass target=engine.searchJavaClassByOrigFullName(root);
            if(target==null)target=engine.searchJavaClassByOrigFullName(dotted);
            if(target==null)throw new IOException("JADX не смог разрешить класс. Откройте Smali.");
            String code=target.getCode();
            if(code==null||code.trim().isEmpty())throw new IOException("Нет вывода Java. Откройте Smali.");
            ApkIndex.alive();
            if(engine.getErrorsCount()>0||engine.getWarnsCount()>0)
                code="// Приблизительный результат JADX. Ошибок: "+engine.getErrorsCount()+", предупреждений: "+engine.getWarnsCount()+". Сверьте со Smali.\n"+code;
            return code.length()>ApkIndex.TEXT?code.substring(0,ApkIndex.TEXT)+ApkIndex.MORE:code;
        }
    }

    // JADX 1.4.7 sometimes types a DEX 0/1 flag as Object[], producing "? 1 : null".
    // Work on SSA before emission. Leave reference, mixed-use and shared variables alone.
    private static final class BooleanFlags extends AbstractVisitor {
        @Override public void visit(MethodNode method){
            if(method.isNoCode()||method.getSVars()==null)return;
            for(SSAVar v:method.getSVars()){
                if(!ArgType.OBJECT_ARRAY.equals(v.getTypeInfo().getType())||
                        !v.isCodeVarSet()||v.getCodeVar().getSsaVars().size()!=1||
                        v.isTypeImmutable()||v.isUsedInPhi()||v.getUseList().isEmpty())continue;
                InsnNode def=v.getAssignInsn();
                if(def==null||def.getType()!=InsnType.TERNARY||def.getArgsCount()!=2)continue;
                if(!((literal(def.getArg(0),1)&&literal(def.getArg(1),0))||
                        (literal(def.getArg(0),0)&&literal(def.getArg(1),1))))continue;
                if(!onlyZeroTests(v))continue;
                v.setType(ArgType.BOOLEAN);
                v.getCodeVar().setType(ArgType.BOOLEAN);
                for(int i=0;i<2;i++)def.setArg(i,literal(def.getArg(i),1)?LiteralArg.litTrue():LiteralArg.litFalse());
                for(RegisterArg use:v.getUseList()){
                    InsnNode cmp=use.getParentInsn();
                    cmp.setArg(cmp.getArg(0)==use?1:0,LiteralArg.litFalse());
                }
            }
        }
        private static boolean literal(InsnArg arg,int value){
            return arg instanceof LiteralArg&&((LiteralArg)arg).getLiteral()==value;
        }
        private static boolean onlyZeroTests(SSAVar v){
            for(RegisterArg use:v.getUseList()){
                if(!(use.getParentInsn() instanceof IfNode))return false;
                IfNode cmp=(IfNode)use.getParentInsn();
                if((cmp.getOp()!=IfOp.EQ&&cmp.getOp()!=IfOp.NE)||cmp.getArgsCount()!=2)return false;
                if(cmp.getArg(0)!=use&&cmp.getArg(1)!=use)return false;
                if(!literal(cmp.getArg(cmp.getArg(0)==use?1:0),0))return false;
            }
            return true;
        }
    }
}
