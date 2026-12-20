package ru.atlas.one;

import static ru.atlas.one.PocketVM.*;

/** Small guest lists use interpreter values only. No host collection escapes to the guest. */
final class JavaLists {
    private static final String LIST="java/util/List",ITERATOR="java/util/Iterator";
    static boolean handles(String c,String n){
        return c.equals(LIST)||c.equals(ITERATOR)||c.equals("java/util/Arrays")&&n.equals("asList");
    }
    static Object call(PocketVM vm,String name,String desc,Obj receiver,Object[] args){
        if(receiver==null){
            if(!name.equals("of")&&!name.equals("asList")&&!name.equals("copyOf"))throw unsupported("List."+name);
            Object[] values;
            if(name.equals("copyOf"))values=(Object[])((Obj)args[0]).fields.get("values");
            else values=desc.startsWith("([")?(Object[])args[0]:args;
            if(values.length>16384)throw error("Слишком длинный список");
            vm.budget(128+values.length*8);
            Obj list=new Obj(LIST);list.fields.put("values",values.clone());return list;
        }
        Object[] values=(Object[])receiver.fields.get("values");
        if(values==null)throw unsupported("List."+name);
        int pos=JavaGame.get(receiver,"index");
        switch(name){
        case "size":return values.length;
        case "isEmpty":return values.length==0?1:0;
        case "get":case "getFirst":case "getLast":{
            int k=name.equals("get")?i(args[0]):name.equals("getFirst")?0:values.length-1;
            if(k<0||k>=values.length)throw error("Элемент списка за пределами диапазона");
            return values[k];
        }
        case "reversed":{
            vm.budget(128+values.length*8);
            Object[] reversed=new Object[values.length];
            for(int k=0;k<values.length;k++)reversed[k]=values[values.length-1-k];
            Obj result=new Obj(LIST);result.fields.put("values",reversed);return result;
        }
        case "iterator":{
            vm.budget(128);
            Obj iterator=new Obj(ITERATOR);iterator.fields.put("values",values);return iterator;
        }
        case "hasNext":return pos<values.length?1:0;
        case "next":
            if(pos>=values.length)throw error("Список закончился");
            receiver.fields.put("index",pos+1);return values[pos];
        default:throw unsupported("List."+name);
        }
    }
}
