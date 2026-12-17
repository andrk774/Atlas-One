package ru.unity;

import java.util.*;

/** Two additional, closed forms. Only fully matched register-only computations
 * are emitted. Stop at an unknown branch, target, stack use or instruction. */
final class ArmFlow {
    static final class Target {
        final String method;
        final int args;
        Target(String method,int args){this.method=method;this.args=args;}
    }
    static String call(int[] c,long start,String[] args,Map<Long,Target> targets){
        int p=0,end=c.length;
        if(end<5||c[--end]!=0xd65f03c0)return null;
        if(c[p]==0xd503233f){
            if(c[--end]!=0xd50323bf)return null;
            p++;
        }else if(c[p]==0xd503245f)p++;
        if(end-p<4||c[p++]!=0xa9bf7bfd||c[p++]!=0x910003fd||c[--end]!=0xa8c17bfd)return null;
        if((c[p]&0xfc000000)!=0x94000000)return null;
        long dst=start+4L*(p+(c[p]<<6>>6));
        Target t=targets.get(dst);
        if(t==null||t.args<0||t.args>args.length||dst==start)return null;
        String call=t.method+"("+String.join(", ",Arrays.copyOf(args,t.args))+")";
        int[] tail=Arrays.copyOfRange(c,p+1,end+1);
        tail[tail.length-1]=0xd65f03c0;
        return ArmExpression.read(tail,new String[]{call});
    }

    // Clang's signed, pre-tested, single accumulator loop. The unsigned
    // latch compares the decremented (count+1) with one, even at INT_MAX.
    static String loop(int[] c,String[] a){
        if(a.length<2)return null;
        int i=c[0]==0xd503245f?1:0;
        if(c.length-i!=12)return null;
        int test=c[i],move=c[i+1],guard=c[i+2],init=c[i+3],seed=c[i+4],body=c[i+5];
        if(test!=0x7100041f||guard!=0x5400010b||(init&~31)!=0x11000400||
           (move&0xffe00000)!=0x52800000||(seed&0xffe0001f)!=0x52800000)return null;
        int bias=move&31,counter=init&31;
        if(bias<a.length||bias==31||counter<a.length||counter==31||bias==counter)return null;
        if(c[i+6]!=(0x51000400|counter<<5|counter)||c[i+7]!=(0x7100041f|counter<<5)||
           c[i+8]!=0x54ffffa8||c[i+9]!=0xd65f03c0||c[i+10]!=seed||c[i+11]!=0xd65f03c0)return null;
        int multiplier=body>>>16&31;
        if(multiplier==0||multiplier>=a.length||body!=(0x1b000000|multiplier<<16|bias<<10))return null;
        String acc=local("accumulator",a),left=local("remaining",a);
        return "int "+acc+" = "+(seed>>>5&65535)+";\n"+
            "        for (int "+left+" = @"+a[0]+"; "+left+" > 0; --"+left+") {\n"+
            "            "+acc+" = "+acc+" * @"+a[multiplier]+" + "+(move>>>5&65535)+";\n"+
            "        }\n        return "+acc+";";
    }
    private static String local(String id,String[] args){
        while(Arrays.asList(args).contains(id))id+="_";
        return id;
    }
    static String[] names(String[] raw,String method,boolean loop){
        String[] out=raw.clone();
        Set<String> used=new HashSet<>();
        for(int i=0;i<out.length;i++){
            if(!out[i].matches("[A-Za-z_][A-Za-z_0-9]{0,63}")||out[i].matches("(?i)(arg|param|v|var|a)\\d+")
                ||out[i].startsWith("__")||!used.add(out[i]))out[i]=null;
        }
        String name=method.toLowerCase(Locale.ROOT);
        for(int i=0;i<out.length;i++)if(out[i]==null){
            String role;
            if(loop)role=i==0?"count":i==1?"factor":"input";
            else if((name.contains("limit")||name.contains("clamp"))&&out.length==3)
                role=i==0?"value":i==1?"minimum":"maximum";
            else if(out.length==2)role=i==0?"left":"right";
            else role=out.length==1?"value":"input"+(i+1);
            String unique=role;
            for(int k=2;!used.add(unique);k++)unique=role+k;
            out[i]=unique;
        }
        return out;
    }
}
