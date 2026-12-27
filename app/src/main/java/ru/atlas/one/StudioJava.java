package ru.atlas.one;

import java.util.*;
import org.json.*;
import org.objectweb.asm.tree.*;

/** Only interpreted guest bytecode. Never load a submitted class into the application. */
public final class StudioJava {
    private StudioJava(){}
    public static final class Result {
        public final int total,passed;
        public final String report;
        Result(int count,int ok,String details){total=count;passed=ok;report=details;}
        public boolean success(){return passed==total && total>0;}
    }
    public static Result run(String source,String method,String examples)throws Exception {
        if(source.length()>24000||examples.length()>4096||!method.matches("[a-zA-Z_$][a-zA-Z0-9_$]{0,99}"))
            throw new IllegalArgumentException("Метод Java, код до 24 000 знаков и примеры до 4 096 знаков");
        JSONArray rows=new JSONArray(examples);
        if(rows.length()==0||rows.length()>30)throw new IllegalArgumentException("Укажите от 1 до 30 примеров");
        Map<String,byte[]> code=PocketVM.compile(source);
        if(code.size()!=1)throw new IllegalArgumentException("Для проверки нужен один класс Java");
        StringBuilder out=new StringBuilder();
        int ok=0;
        for(int n=0;n<rows.length();n++){
            JSONArray row=rows.getJSONArray(n),args=row.getJSONArray(0);
            if(row.length()!=2||!(row.get(1) instanceof Integer)||args.length()>8)
                throw new IllegalArgumentException("Нужны целые числа int и до 8 аргументов");
            StringBuilder sig=new StringBuilder("(");
            Object[] argv=new Object[args.length()];
            for(int j=0;j<argv.length;j++){
                if(!(args.get(j) instanceof Integer))throw new IllegalArgumentException("Аргумент должен быть int");
                argv[j]=args.get(j);sig.append('I');
            }
            String desc=sig.append(")I").toString();
            PocketVM vm=new PocketVM(new JavaLibrary.Profile());
            vm.load(code.values().iterator().next());
            ClassNode type=vm.types.values().iterator().next();
            MethodNode target=null;
            for(MethodNode m:type.methods)
                if((m.access&9)==9&&method.equals(m.name)&&desc.equals(m.desc))target=m;
            if(target==null)throw new IllegalArgumentException("Не найден public static int "+method+" для "+argv.length+" аргументов int");
            vm.reset();vm.init(type.name);
            Object actual=vm.run(target,null,argv);
            boolean pass=row.get(1).equals(actual);
            if(pass)ok++;
            out.append(pass?"✓  ":"×  ").append(method).append(Arrays.toString(argv))
               .append(" → ").append(actual).append(pass?"":"   ожидалось "+row.get(1)).append('\n');
        }
        return new Result(rows.length(),ok,out.toString());
    }
}
