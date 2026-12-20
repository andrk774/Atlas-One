package ru.atlas.one;

import static org.objectweb.asm.Opcodes.*;

/** Arithmetic for the interpreter. Wide values take one element on the operand
 * stack and two JVM local-variable slots. No application class is loaded. */
final class JavaNumbers {
    private JavaNumbers(){}
    static boolean wide(Object v){return v instanceof Long||v instanceof Double;}
    static Object zero(char t){
        switch(t){case 'D':return 0d;case 'F':return 0f;case 'J':return 0L;
            case 'L':case '[':return null;default:return 0;}
    }
    static Object initial(int t){
        switch(t){case T_DOUBLE:return 0d;case T_FLOAT:return 0f;case T_LONG:return 0L;default:return 0;}
    }
    static Number unary(int op,Number n){
        switch(op){
        case LNEG:return -n.longValue();case FNEG:return -n.floatValue();case DNEG:return -n.doubleValue();
        case I2L:case D2L:case F2L:return n.longValue();
        case L2I:case D2I:case F2I:return n.intValue();
        case L2D:case I2D:case F2D:return n.doubleValue();
        case D2F:case L2F:case I2F:return n.floatValue();
        default:throw PocketVM.unsupported("числовое преобразование "+op);
        }
    }
    static Number binary(int op,Number a,Number b){
        switch(op){
        case LADD:return a.longValue()+b.longValue();case LSUB:return a.longValue()-b.longValue();
        case LMUL:return a.longValue()*b.longValue();case LDIV:return a.longValue()/b.longValue();
        case LREM:return a.longValue()%b.longValue();
        case LAND:return a.longValue()&b.longValue();case LOR:return a.longValue()|b.longValue();case LXOR:return a.longValue()^b.longValue();
        case LSHL:return a.longValue()<<b.intValue();case LSHR:return a.longValue()>>b.intValue();case LUSHR:return a.longValue()>>>b.intValue();
        case DADD:return a.doubleValue()+b.doubleValue();case DSUB:return a.doubleValue()-b.doubleValue();
        case DMUL:return a.doubleValue()*b.doubleValue();case DDIV:return a.doubleValue()/b.doubleValue();
        case DREM:return a.doubleValue()%b.doubleValue();
        case FADD:return a.floatValue()+b.floatValue();case FSUB:return a.floatValue()-b.floatValue();
        case FMUL:return a.floatValue()*b.floatValue();case FDIV:return a.floatValue()/b.floatValue();
        case FREM:return a.floatValue()%b.floatValue();
        case LCMP:return Long.compare(a.longValue(),b.longValue());
        case FCMPL:case FCMPG:case DCMPL:case DCMPG:
            double x=a.doubleValue(),y=b.doubleValue();
            if(Double.isNaN(x)||Double.isNaN(y))return op==FCMPL||op==DCMPL?-1:1;
            return x==y?0:x<y?-1:1;
        default:throw PocketVM.unsupported("вычисление "+op);
        }
    }
    static Number math(String name,String desc,Object[] a){
        Number x=(Number)a[0],y=a.length>1?(Number)a[1]:0;
        switch(name+desc){
        case "clamp(JII)I":case "clamp(JJJ)J":{
            long low=y.longValue(),high=((Number)a[2]).longValue();
            if(low>high)throw PocketVM.error("Нижняя граница выше верхней");
            long value=Math.min(high,Math.max(low,x.longValue()));
            if(desc.endsWith("I"))return (int)value;
            return value;
        }
        case "sqrt(D)D":return Math.sqrt(x.doubleValue());
        case "pow(DD)D":return Math.pow(x.doubleValue(),y.doubleValue());
        case "abs(I)I":return Math.abs(x.intValue());case "abs(J)J":return Math.abs(x.longValue());
        case "abs(D)D":return Math.abs(x.doubleValue());case "abs(F)F":return Math.abs(x.floatValue());
        case "min(II)I":return Math.min(x.intValue(),y.intValue());case "max(II)I":return Math.max(x.intValue(),y.intValue());
        case "min(JJ)J":return Math.min(x.longValue(),y.longValue());case "max(JJ)J":return Math.max(x.longValue(),y.longValue());
        case "min(DD)D":return Math.min(x.doubleValue(),y.doubleValue());case "max(DD)D":return Math.max(x.doubleValue(),y.doubleValue());
        case "min(FF)F":return Math.min(x.floatValue(),y.floatValue());case "max(FF)F":return Math.max(x.floatValue(),y.floatValue());
        case "round(D)J":return Math.round(x.doubleValue());case "round(F)I":return Math.round(x.floatValue());
        case "floor(D)D":return Math.floor(x.doubleValue());case "ceil(D)D":return Math.ceil(x.doubleValue());
        default:throw PocketVM.unsupported("Math."+name);
        }
    }
}
