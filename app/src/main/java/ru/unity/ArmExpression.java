package ru.unity;

import java.util.BitSet;

/** Pure symbolic evaluation of complete, short, named ARM64 integer functions.
 * No loads, stores, stack, calls, backward edges or undefined register reads.
 * Every reachable path has to return a known value. */
final class ArmExpression {
    private static final class Unsupported extends Exception {}
    private static void require(boolean ok)throws Unsupported{if(!ok)throw new Unsupported();}
    private final int[] code;
    private final BitSet seen=new BitSet();
    private int budget=128;
    private ArmExpression(int[] code){this.code=code;}
    static String read(int[] code,String[] args){
        if(code.length==0||code.length>32||args.length>8)return null;
        String[] regs=new String[32];regs[31]="0";
        System.arraycopy(args,0,regs,0,args.length);
        ArmExpression run=new ArmExpression(code);
        try{
            String result=run.walk(0,regs,null,null);
            for(int i=0;i<code.length;i++)if(!run.seen.get(i)&&code[i]!=0xd503201f)return null;
            return result.startsWith("(")?result.substring(1,result.length()-1):result;
        }catch(Unsupported ignored){return null;}
    }
    private static String value(String[] regs,int i)throws Unsupported{
        require(regs[i]!=null);return regs[i];
    }
    private static String bounded(String text)throws Unsupported{
        require(text.length()<=2048);return text;
    }
    private static String op(String a,String sym,String b)throws Unsupported{
        return bounded("("+a+" "+sym+" "+b+")");
    }
    private static String choose(String condition,String yes,String no)throws Unsupported{
        return bounded("("+condition+" ? "+yes+" : "+no+")");
    }
    private static String condition(String a,String b,int c)throws Unsupported{
        require(a!=null&&b!=null);
        switch(c){
            case 0:return op(a,"==",b);
            case 1:return op(a,"!=",b);
            case 10:return op(a,">=",b);
            case 11:return op(a,"<",b);
            case 12:return op(a,">",b);
            case 13:return op(a,"<=",b);
            default:throw new Unsupported();
        }
    }
    private String walk(int pc,String[] r,String left,String right)throws Unsupported{
        while(pc<code.length){
            require(pc>=0&&--budget>=0);seen.set(pc);
            int w=code[pc],d=w&31,n=w>>>5&31,m=w>>>16&31;
            if(w==0xd65f03c0)return value(r,0);
            if(w==0xd503201f||(pc==0&&w==0xd503245f)){pc++;continue;}
            if((w&0xfc000000)==0x14000000){
                int delta=w<<6>>6;require(delta>0&&delta<code.length);pc+=delta;continue;
            }
            boolean flags=(w&0xff000010)==0x54000000;
            if(flags||(w&0x7e000000)==0x34000000&&w>=0){
                int delta=w<<8>>13;require(delta>0&&pc+delta<code.length);
                String predicate=flags?condition(left,right,w&15):op(value(r,d),(w&0x1000000)==0?"==":"!=","0");
                return choose(predicate,walk(pc+delta,r.clone(),left,right),walk(pc+1,r,left,right));
            }
            if((w&0xffe0fc1f)==0x6b00001f){left=value(r,n);right=value(r,m);pc++;continue;}
            if((w&0xffc0001f)==0x7100001f){require(n!=31);left=value(r,n);right=""+(w>>>10&4095);pc++;continue;}
            require(d!=31);
            int imm=w>>>5&65535;
            int form=w&0xffe0fc00;
            if((w&0xffe00000)==0x52800000)r[d]=""+imm;
            else if((w&0xffe00000)==0x12800000)r[d]=""+(~imm);
            else if((w&0xbfc00000)==0x11000000){
                require(n!=31);
                r[d]=op(value(r,n),w>>>30==0?"+":"-",""+(w>>>10&4095));
            }else if(form==0x0b000000||form==0x4b000000)
                r[d]=op(value(r,n),form==0x0b000000?"+":"-",value(r,m));
            else if(form==0x2a000000&&n==31)r[d]=value(r,m);
            else if(form==0x0a000000||form==0x2a000000||form==0x4a000000)
                r[d]=op(value(r,n),form==0x0a000000?"&":form==0x2a000000?"|":"^",value(r,m));
            else if((w&0xffe08000)==0x1b000000){
                int a=w>>>10&31;
                String product=op(value(r,n),"*",value(r,m));
                r[d]=a==31?product:op(product,"+",value(r,a));
            }else if((w&0xffe00c00)==0x1a800000||(w&0xffe00c00)==0x1a800400||
                     (w&0xffe00c00)==0x5a800400||(w&0xffe00c00)==0x5a800000){
                String a=value(r,n),b=value(r,m);
                if((w&0x40000000)!=0)b=(w&1024)!=0?op("0","-",b):bounded("(~"+b+")");
                else if((w&1024)!=0)b=op(b,"+","1");
                r[d]=choose(condition(left,right,w>>>12&15),a,b);
            }else throw new Unsupported();
            pc++;
        }
        throw new Unsupported();
    }
}
