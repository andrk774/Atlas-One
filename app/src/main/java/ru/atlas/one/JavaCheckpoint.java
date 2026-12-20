package ru.atlas.one;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Deterministic MIDlets only. Store user input, never guest object graphs or host handles. */
final class JavaCheckpoint {
    static final int DOWN=1, UP=2, PRESS=3, DRAG=4, RELEASE=5, TICK=6;
    static final int LIMIT=1024;
    final List<int[]> events=new ArrayList<>();
    final byte[] initial;
    byte[] expected;
    boolean overflow;
    JavaCheckpoint(byte[] records){initial=records;}
    void add(int kind,int x,int y){
        if(events.size()>=LIMIT)overflow=true;
        else events.add(new int[]{kind,x,y});
    }
    static void dispatch(PocketVM vm,int kind,int x,int y){
        if(kind==TICK)vm.tick();
        else if(kind==DOWN||kind==UP)vm.key(x,kind==DOWN);
        else if(kind>=PRESS&&kind<=RELEASE)vm.pointer(kind,x,y);
        else throw PocketVM.error("Неизвестное действие");
    }
    static byte[] fingerprint(PocketVM vm)throws IOException{
        MessageDigest hash=JavaLibrary.digest();
        hash.update(vm.save());
        for(String line:vm.drawing){hash.update((byte)0);hash.update(line.getBytes(StandardCharsets.UTF_8));}
        return hash.digest();
    }
    byte[] encode(PocketVM vm)throws IOException{
        if(overflow)throw new IOException("Для точки возврата доступно до 1024 действий. Записи RMS продолжают сохраняться.");
        if(vm.screen==null||vm.window!=null)throw new IOException("Точка возврата доступна только в играх Java ME.");
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(b);
        out.writeInt(1);out.writeInt(initial.length);out.write(initial);
        out.writeInt(events.size());
        for(int[] e:events){out.writeByte(e[0]);out.writeInt(e[1]);out.writeInt(e[2]);}
        out.write(fingerprint(vm));
        return b.toByteArray();
    }
    static JavaCheckpoint decode(byte[] bytes)throws IOException{
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes));
        if(in.readInt()!=1)throw new IOException("Неизвестная версия точки возврата");
        int len=in.readInt();
        if(len<0||len>65536)throw new IOException("Неверный размер RMS");
        byte[] initial=new byte[len];in.readFully(initial);
        JavaCheckpoint state=new JavaCheckpoint(initial);
        int n=in.readInt();
        if(n<0||n>LIMIT)throw new IOException("Неверная длина сеанса");
        for(int k=0;k<n;k++)state.add(in.readUnsignedByte(),in.readInt(),in.readInt());
        state.expected=new byte[32];in.readFully(state.expected);
        if(in.available()!=0)throw new IOException("Лишние данные точки возврата");
        return state;
    }
    void replay(PocketVM vm)throws IOException{
        long deadline=System.nanoTime()+3000000000L;
        for(int[] e:events){
            if(System.nanoTime()>deadline)throw new IOException("Слишком долгий повтор сеанса");
            dispatch(vm,e[0],e[1],e[2]);vm.audio.clear();
        }
        if(!Arrays.equals(expected,fingerprint(vm)))throw new IOException("Игра не повторила состояние. Проверьте размер экрана и коды клавиш либо запустите обычным способом.");
    }
}
