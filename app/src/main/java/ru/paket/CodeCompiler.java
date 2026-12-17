package ru.paket;

import java.io.*;
import java.util.*;
import org.antlr.runtime.*;
import org.antlr.runtime.tree.CommonTreeNodeStream;
import org.codehaus.janino.SimpleCompiler;
import org.jf.dexlib2.Opcodes;
import org.jf.dexlib2.dexbacked.DexBackedDexFile;
import org.jf.dexlib2.iface.ClassDef;
import org.jf.dexlib2.writer.builder.DexBuilder;
import org.jf.dexlib2.writer.io.MemoryDataStore;
import org.jf.dexlib2.writer.pool.DexPool;
import org.jf.smali.*;
import com.android.dx.cf.direct.DirectClassFile;
import com.android.dx.cf.direct.StdAttributeFactory;
import com.android.dx.command.dexer.DxContext;
import com.android.dx.dex.cf.CfOptions;
import com.android.dx.dex.cf.CfTranslator;
import com.android.dx.dex.DexOptions;

/** Compiler inputs are strings. Never link or run application classes in the editor process. */
final class CodeCompiler {
    private CodeCompiler(){}
    static final class Source {
        final String dex,name,key;
        final boolean java;
        final int api;
        Source(String file,String cls,boolean asJava,int sdk){
            dex=file;name=cls;java=asJava;api=sdk;
            key=(java?"Java":"Smali")+" · "+file+" · "+cls;
        }
        String descriptor(){return "L"+name.replace('.','/')+";";}
        String initial(ApkIndex apk,File cache)throws Exception{
            String s=java?JavaPreview.read(apk,dex,name,cache):apk.smali(dex,name);
            if(s.endsWith(ApkIndex.MORE))throw new IOException("Показана только часть класса. Редактирование фрагмента невозможно.");
            return s;
        }
        byte[] compile(String source)throws IOException{
            try{
                ApkIndex.alive();
                byte[] result=java?compileJava(name,source):compileSmali(source,api);
                DexBackedDexFile parsed=new DexBackedDexFile(null,result);
                if(parsed.getClasses().size()!=1||!parsed.getClasses().iterator().next().getType().equals(descriptor()))
                    throw new IOException("Сохраните пакет и имя класса. Для вложенных классов используйте Smali.");
                return result;
            }catch(IOException e){throw e;}
            catch(NullPointerException|IndexOutOfBoundsException e){
                throw new IOException(java?"Проверьте синтаксис Java и доступность используемых классов.":
                    "Проверьте синтаксис Smali, имя класса и описания методов.",e);
            }
            catch(Exception|LinkageError|AssertionError e){
                String message=e.getMessage();
                if(message==null||message.length()>400)message=e.getClass().getSimpleName();
                throw new IOException((java?"Java":"Smali")+" · "+message,e);
            }
        }
    }
    private static byte[] compileJava(String cls,String source)throws Exception{
        SimpleCompiler compiler=new SimpleCompiler();
        compiler.setParentClassLoader(new ClassLoader(String.class.getClassLoader()){});
        compiler.setSourceVersion(8);compiler.setTargetVersion(8);
        compiler.setDebuggingInformation(true,true,false);
        compiler.cook(cls+".java",new StringReader(source));
        Map<String,byte[]> files=compiler.getBytecodes();
        if(files.size()!=1||!files.containsKey(cls))
            throw new IOException("Нужен один самостоятельный класс с исходным именем. Для вложенных классов откройте Smali.");
        ApkIndex.alive();
        byte[] code=files.get(cls);
        DirectClassFile input=new DirectClassFile(code,cls.replace('.','/')+".class",true);
        input.setAttributeFactory(StdAttributeFactory.THE_ONE);
        input.getMagic();
        DexOptions options=new DexOptions();options.minSdkVersion=23;
        CfOptions cf=new CfOptions();cf.optimize=false;
        com.android.dx.dex.file.DexFile file=new com.android.dx.dex.file.DexFile(options);
        file.add(CfTranslator.translate(new DxContext(),input,code,cf,options,file));
        return file.toDex(null,false);
    }
    private static byte[] compileSmali(String source,int api)throws Exception{
        smaliFlexLexer lexer=new smaliFlexLexer(new StringReader(source),api);
        lexer.setSuppressErrors(true);
        CommonTokenStream stream=new CommonTokenStream(lexer);
        final String[] issue={null};
        smaliParser parser=new smaliParser(stream){
            @Override public void emitErrorMessage(String m){if(issue[0]==null)issue[0]=m;}
        };
        parser.setApiLevel(api);parser.setVerboseErrors(false);
        smaliParser.smali_file_return result=parser.smali_file();
        if(parser.getNumberOfSyntaxErrors()!=0||lexer.getNumberOfSyntaxErrors()!=0||result.getTree()==null)
            throw new IOException(issue[0]!=null?issue[0]:"Проверьте синтаксис Smali");
        DexBuilder dex=new DexBuilder(Opcodes.forApi(api));
        CommonTreeNodeStream nodes=new CommonTreeNodeStream(result.getTree());nodes.setTokenStream(stream);
        smaliTreeWalker walk=new smaliTreeWalker(nodes){
            @Override public void emitErrorMessage(String m){if(issue[0]==null)issue[0]=m;}
        };
        walk.setApiLevel(api);walk.setDexBuilder(dex);walk.setVerboseErrors(false);
        ClassDef cls=walk.smali_file();
        if(cls==null||walk.getNumberOfSyntaxErrors()!=0||issue[0]!=null)
            throw new IOException(issue[0]!=null?issue[0]:"Не удалось собрать Smali");
        MemoryDataStore out=new MemoryDataStore();dex.writeTo(out);return out.getData();
    }
    static byte[] merge(ApkIndex apk,String path,Map<String,byte[]> edits)throws IOException{
        DexBackedDexFile original=apk.readDex(path);
        DexPool pool=new DexPool(original.getOpcodes());
        Set<String> pending=new HashSet<>(edits.keySet());
        for(ClassDef cls:original.getClasses()){
            ApkIndex.alive();String descriptor=cls.getType();
            if(pending.remove(descriptor)){
                ClassDef newer=new DexBackedDexFile(null,edits.get(descriptor)).getClasses().iterator().next();
                if(!newer.getType().equals(descriptor))throw new IOException("Имя класса изменилось");
                pool.internClass(newer);
            }else pool.internClass(cls);
        }
        if(!pending.isEmpty())throw new IOException("Класс не найден в исходном DEX");
        MemoryDataStore output=new MemoryDataStore();pool.writeTo(output);
        byte[] result=output.getData();
        if(new DexBackedDexFile(null,result).getClasses().size()!=original.getClasses().size())
            throw new IOException("Количество классов изменилось");
        return result;
    }
}
