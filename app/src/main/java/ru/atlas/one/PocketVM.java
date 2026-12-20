package ru.atlas.one;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.codehaus.janino.SimpleCompiler;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

/**
 * Small offline interpreter. Guest bytecode stays data, including for Java source.
 * No class loading, reflection, fallback invocation, host I/O or host object handles.
 */
final class PocketVM {
    static final String LCD="javax/microedition/lcdui/", RMS="javax/microedition/rms/RecordStore";
    final Map<String,ClassNode> types=new HashMap<>();
    final Map<String,Object> globals=new HashMap<>();
    final Set<String> initialized=new HashSet<>();
    final StringBuilder log=new StringBuilder();
    final List<String> drawing=new ArrayList<>();
    final List<String> audio=new ArrayList<>();
    final JavaGame game=new JavaGame();
    private final List<String> buffer=new ArrayList<>(),front=new ArrayList<>();
    private boolean buffering,repaint,midlet;
    private long gameTime;
    private final ArrayDeque<Obj> pending=new ArrayDeque<>();
    private int held,latched,release=8;
    private int clipX,clipY,clipW,clipH;
    final List<Integer> kinds=new ArrayList<>();
    final Map<String,ArrayList<byte[]>> stores=new LinkedHashMap<>();
    final int width,height;
    final int[] keyCodes;
    private static final int[] ACTIONS={1,6,2,5,8};
    private static final String GAME_KEYS="28465";
    private int originX,originY;
    int action(int code){
        for(int k=0;k<keyCodes.length;k++)if(keyCodes[k]==code)return ACTIONS[k];
        int n=GAME_KEYS.indexOf(code);
        return n<0?0:ACTIONS[n];
    }
    int code(int action){
        for(int k=0;k<ACTIONS.length;k++)if(ACTIONS[k]==action)return keyCodes[k];
        throw error("Неизвестное игровое действие");
    }
    int remaining,steps,color,depth;
    long until;
    Obj screen,window;
    final List<Obj> buttons=new ArrayList<>();
    final List<String> labels=new ArrayList<>();
    private final Map<Obj,List<Obj>> widgets=new IdentityHashMap<>();
    private final Map<Obj,Obj> listeners=new IdentityHashMap<>();
    private final Map<Obj,Handle> callbacks=new IdentityHashMap<>();
    private final Map<Obj,Object[]> captures=new IdentityHashMap<>();
    static final class Obj {
        final String type;
        final Map<String,Object> fields=new HashMap<>();
        String text="";
        Obj(String t){type=t;}
        public String toString(){return text;}
    }
    static IllegalArgumentException error(String message){return new IllegalArgumentException(message);}
    static IllegalArgumentException unsupported(String name){return error("Локальный режим не поддерживает "+name+". Откройте в совместимой среде.");}
    PocketVM(JavaLibrary.Profile profile)throws IOException{
        profile.validate();keyCodes=profile.codes();width=JavaLibrary.WIDTH[profile.size];height=JavaLibrary.HEIGHT[profile.size];
        clipW=width;clipH=height;
        remaining=JavaLibrary.HEAP[profile.heap]<<20;
        if(profile.records.length>0){
            DataInputStream in=new DataInputStream(new ByteArrayInputStream(profile.records));
            int count=in.readUnsignedShort();if(count>32)throw error("Много хранилищ");
            for(int i=0;i<count;i++){
                String name=in.readUTF();ArrayList<byte[]> rows=new ArrayList<>();stores.put(name,rows);
                int n=in.readUnsignedShort();if(n>256)throw error("Много записей");
                for(int j=0;j<n;j++){byte[] row=new byte[in.readUnsignedShort()];in.readFully(row);rows.add(row);}
            }
            if(in.available()!=0)throw error("Неверное сохранение");
        }
    }
    byte[] save()throws IOException{
        if(stores.isEmpty())return new byte[0];
        ByteArrayOutputStream b=new ByteArrayOutputStream();DataOutputStream d=new DataOutputStream(b);
        d.writeShort(stores.size());
        for(Map.Entry<String,ArrayList<byte[]>> e:stores.entrySet()){
            d.writeUTF(e.getKey());d.writeShort(e.getValue().size());
            for(byte[] data:e.getValue()){d.writeShort(data.length);d.write(data);}
        }
        if(b.size()>65536)throw error("Предел сохранений 64 КиБ");
        return b.toByteArray();
    }
    void budget(int bytes){
        if(bytes<0||bytes>remaining)throw error("Достигнут лимит выделений памяти");
        remaining-=bytes;
    }
    void load(byte[] code){
        budget(code.length);
        if(code.length<10||JavaGame.word(code,0)!=0xcafebabe)throw error("Повреждён CLASS");
        int major=(code[6]&255)*256+(code[7]&255);
        if(major<45||major>65)throw error("CLASS "+major+" вне диапазона 45–65. Пересоберите для Java 8, 11, 17 или 21.");
        if(code[4]==-1&&code[5]==-1)throw unsupported("экспериментальные возможности Java");
        release=Math.max(release,major-44);
        ClassReader reader=new ClassReader(code);
        ClassNode cn=new ClassNode();
        reader.accept(cn,ClassReader.SKIP_FRAMES|ClassReader.SKIP_DEBUG);
        if(types.size()>=256||cn.name.startsWith("java/")||cn.name.startsWith("javax/")||types.put(cn.name,cn)!=null)
            throw error("Недопустимое имя или слишком много классов");
        for(FieldNode f:cn.fields)if(f.value!=null)globals.put(cn.name+"."+f.name,f.value);
    }
    static Map<String,byte[]> compile(String source)throws Exception{
        SimpleCompiler c=new SimpleCompiler();
        c.setParentClassLoader(new ClassLoader(String.class.getClassLoader()){});
        c.setSourceVersion(8);c.setTargetVersion(8);
        c.cook(new StringReader(source));return c.getBytecodes();
    }
    void start(InputStream src,String ext,String entry,boolean me,String args)throws Exception{
        midlet=me;
        if(ext.equals("java")){
            String source=new String(JavaLibrary.read(src,JavaLibrary.SOURCE),StandardCharsets.UTF_8);
            for(byte[] code:compile(source).values())load(code);
        }else if(ext.equals("class"))load(JavaLibrary.read(src,524288));
        else if(ext.equals("jar")){
            try(ZipInputStream zip=new ZipInputStream(src)){
                int cap=32<<20;int count=0;
                for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                    if(++count>JavaLibrary.MAX_ENTRIES)throw error("Превышен лимит записей");
                    boolean cls=e.getName().endsWith(".class")&&!e.getName().startsWith("META-INF/")&&!e.getName().equals("module-info.class");
                    boolean resource=me&&JavaGame.candidate(e.getName());
                    byte[] buf=new byte[8192];int n,size=0;ByteArrayOutputStream code=new ByteArrayOutputStream();
                    while((n=zip.read(buf))!=-1){
                        if((cap-=n)<0||cls&&code.size()+n>524288)throw error("Превышен лимит распаковки");
                        size+=n;
                        if(cls)code.write(buf,0,n);
                        else if(resource&&code.size()<24)code.write(buf,0,Math.min(n,24-code.size()));
                    }
                    if(cls){
                        try{load(code.toByteArray());}
                        catch(RuntimeException ex){throw error(JavaLibrary.clean(e.getName())+" — "+(ex.getMessage()==null?"повреждён CLASS":ex.getMessage()));}
                    }else if(resource&&size<=JavaGame.MAX_RESOURCE)game.register(e.getName(),code.toByteArray());
                }
            }
        }else throw error("Выберите исполняемый файл");
        reset();
        String name=entry.replace('.','/');
        if(me){
            if(!types.containsKey(name))throw error("Не найден MIDlet "+name);
            Obj app=new Obj(name);init(name);
            invoke(name,"<init>","()V",app,new Object[0]);
            invoke(name,"startApp","()V",app,new Object[0]);paint();
        }else{
            if(name.isEmpty())for(ClassNode cn:types.values())if(main(cn)){
                if(!name.isEmpty())throw error("Несколько main. Укажите Main-Class в манифесте");
                name=cn.name;
            }
            if(!main(types.get(name)))throw error((name.isEmpty()?"Нет точки входа":name.replace('/','.')+" — класс отсутствует или нет main")+". Нужен public static void main(String[]) либо MIDlet-1 в манифесте JAR.");
            init(name);invoke(name,"main","([Ljava/lang/String;)V",null,new Object[]{args.trim().isEmpty()?new Object[0]:args.trim().split("\\s+")});
        }
    }
    static boolean main(ClassNode cn){
        if(cn==null)return false;
        for(MethodNode m:cn.methods)if(m.name.equals("main")&&m.desc.equals("([Ljava/lang/String;)V")&&(m.access&9)==9)return true;
        return false;
    }
    void init(String name){
        if(types.containsKey(name)&&initialized.add(name)){
            for(MethodNode m:types.get(name).methods)if(m.name.equals("<clinit>"))run(m,null,new Object[0]);
        }
    }
    // Lambda targets are interpreted guest methods only. Never link a JVM method handle.
    private Obj lambda(InvokeDynamicInsnNode node,Object[] params){
        String type=Type.getReturnType(node.desc).getInternalName();
        if(!("java/lang/Runnable".equals(type)||"java/awt/event/ActionListener".equals(type))
            ||node.bsmArgs.length!=3||!(node.bsmArgs[1] instanceof Handle))throw unsupported(node.name);
        Handle h=(Handle)node.bsmArgs[1];
        if(h.getTag()!=H_INVOKESTATIC||!types.containsKey(h.getOwner()))throw unsupported("цель лямбда-выражения");
        budget(128+params.length*8);
        Obj guest=new Obj(type);callbacks.put(guest,h);captures.put(guest,params);return guest;
    }
    private void callListener(Obj callback,Obj event){
        Handle h=callbacks.get(callback);
        if(h==null){
            if(event==null)invoke(callback.type,"run","()V",callback,new Object[0]);
            else invoke(callback.type,"actionPerformed","(Ljava/awt/event/ActionEvent;)V",callback,new Object[]{event});
            return;
        }
        Object[] saved=captures.get(callback);
        Object[] args=Arrays.copyOf(saved,saved.length+(event==null?0:1));
        if(event!=null)args[saved.length]=event;
        invoke(h.getOwner(),h.getName(),h.getDesc(),null,args);
    }
    static boolean toggle(Obj item){
        return item.type.equals("javax/swing/JCheckBox")||item.type.equals("javax/swing/JRadioButton")||
            item.type.equals("javax/swing/JToggleButton")||item.type.equals("java/awt/Checkbox");
    }
    static boolean editable(Obj item){
        return item.type.equals("javax/swing/JTextField")||item.type.equals("javax/swing/JTextArea")||
            item.type.equals("java/awt/TextField")||item.type.equals("java/awt/TextArea");
    }
    void edit(int index,String text){
        if(index<0||index>=buttons.size()||!editable(buttons.get(index))||text==null||text.length()>512)throw error("Поле недоступно");
        Obj field=buttons.get(index);
        if(JavaGame.get(field,"locked")!=0||JavaGame.get(field,"disabled")!=0)return;
        budget(32+text.length()*2);field.text=text;
    }
    void click(int index){
        if(index<0||index>=buttons.size())throw error("Кнопка недоступна");
        reset();Obj button=buttons.get(index);
        if(JavaGame.get(button,"disabled")!=0)return;
        if(toggle(button))button.fields.put("selected",1-JavaGame.get(button,"selected"));
        Obj event=new Obj("java/awt/event/ActionEvent");event.fields.put("source",button);
        Obj callback=listeners.get(button);
        if(callback!=null)callListener(callback,event);
        renderWindow();
    }
    private void renderWindow(){
        drawing.clear();buttons.clear();labels.clear();kinds.clear();
        if(window==null)return;
        color=0x1c334f;
        Deque<Obj> queue=new ArrayDeque<>();queue.add(window);
        Set<Obj> seen=Collections.newSetFromMap(new IdentityHashMap<>());
        int row=0;
        while(!queue.isEmpty()){
            Obj item=queue.removeFirst();
            if(!seen.add(item)||seen.size()>64)throw unsupported("структуру компонентов");
            if(JavaGame.get(item,"hidden")!=0)continue;
            if(item.type.equals("javax/swing/JButton")||item.type.equals("java/awt/Button")||toggle(item)||editable(item)){
                if(buttons.size()>=16)throw error("Допускается до 16 полей и кнопок");
                int kind=toggle(item)?1+JavaGame.get(item,"selected"):editable(item)?(item.type.endsWith("Area")?4:3):0;
                kinds.add(kind+8*JavaGame.get(item,"disabled")+16*JavaGame.get(item,"locked"));
                buttons.add(item);labels.add(editable(item)?item.text.substring(0,Math.min(512,item.text.length())):JavaLibrary.clean(item.text));
            }else if(item.type.equals("javax/swing/JProgressBar")){
                draw("drawString",12,14+22*row++,20,0,JavaGame.get(item,"value")+" / "+item.fields.getOrDefault("max",100));
            }else if(!item.text.isEmpty())draw("drawString",12,14+22*row++,20,0,item.text);
            List<Obj> children=widgets.get(item);
            if(children!=null)for(int k=children.size()-1;k>=0;k--)queue.addFirst(children.get(k));
        }
    }
    void reset(){steps=200000;until=System.nanoTime()+1500000000L;}
    void key(int code,boolean down){
        if(window!=null){if(down)click(code);return;}
        if(screen==null||screen.type.equals(LCD+"Form"))return;
        reset();int a=action(code),bit=a==0?0:1<<a;
        if(down){held|=bit;latched|=bit;}else held&=~bit;
        if(JavaGame.get(screen,"suppress")==0)invoke(screen.type,down?"keyPressed":"keyReleased","(I)V",screen,new Object[]{code});
        paint();
    }
    void pointer(int kind,int x,int y){
        if(screen==null||x<0||x>=width||y<0||y>=height)return;
        reset();String method=kind==JavaCheckpoint.PRESS?"pointerPressed":kind==JavaCheckpoint.DRAG?"pointerDragged":"pointerReleased";
        invoke(screen.type,method,"(II)V",screen,new Object[]{x,y});paint();
    }
    boolean requested(){return screen!=null&&(repaint||!pending.isEmpty());}
    void tick(){
        if(!requested())return;
        reset();gameTime+=50;
        Obj callback=pending.pollFirst();
        if(callback!=null)callListener(callback,null);
        paint();
    }
    void paint(){
        repaint=false;drawing.clear();color=0;originX=originY=clipX=clipY=0;clipW=width;clipH=height;
        if(screen!=null){
            if(screen.type.equals(LCD+"Form")||screen.type.equals(LCD+"Alert")){
                log.setLength(0);output(screen.text);
            }else invoke(screen.type,"paint","(Ljavax/microedition/lcdui/Graphics;)V",screen,new Object[]{new Obj(LCD+"Graphics")});
        }
    }
    void output(String s){
        if(s.length()+log.length()>16384)throw error("Вывод превышает 16 КиБ текста");
        log.append(s);
    }
    static int i(Object x){return ((Number)x).intValue();}
    static String text(Object x,String desc){
        if("C".equals(desc))return String.valueOf((char)i(x));
        if("Z".equals(desc))return String.valueOf(i(x)!=0);
        return String.valueOf(x);
    }
    Object invoke(String owner,String name,String desc,Obj receiver,Object[] a){
        String cl=owner;
        while(types.containsKey(cl)){
            ClassNode cn=types.get(cl);
            for(MethodNode m:cn.methods)if(m.name.equals(name)&&m.desc.equals(desc))return run(m,receiver,a);
            if(cl.equals(cn.superName))throw error("Повторяющийся базовый класс");
            cl=cn.superName;if(--steps<0)throw error("Лимит инструкций");
        }
        if(cl==null)throw error("Не найден класс "+owner);
        buffering=receiver!=null&&receiver.fields.containsKey("buffer")||
            a.length>0&&a[0] instanceof Obj&&((Obj)a[0]).fields.containsKey("buffer");
        try{return builtin(cl,name,desc,receiver,a);}
        finally{buffering=false;}
    }
    Object builtin(String c,String n,String desc,Obj o,Object[] a){
        if(c.equals(JavaGame.SPRITE))return JavaGame.sprite(this,n,o,a);
        if(c.startsWith(JavaGame.MEDIA))return game.play(this,n,o,a);
        if(n.equals("getClass")&&o!=null){Obj type=new Obj("java/lang/Class");type.text=o.type;return type;}
        if(c.equals("java/lang/Class")&&n.equals("getResourceAsStream")){
            budget(128);return game.resource((String)a[0],o.text.substring(0,o.text.lastIndexOf('/')+1),false);
        }
        if(c.equals("java/io/InputStream")&&n.equals("close"))return null;
        if(c.equals("java/lang/System")&&n.equals("getProperty")){
            if("java.version".equals(a[0])||"java.specification.version".equals(a[0]))return release==8?"1.8":String.valueOf(release);
            if("microedition.profiles".equals(a[0]))return "MIDP-2.0";
            if("microedition.configuration".equals(a[0]))return "CLDC-1.1";
            throw unsupported("System.getProperty для данных устройства");
        }
        if(c.equals("java/lang/System")&&n.equals("currentTimeMillis")&&midlet)return gameTime;
        if(c.equals("java/lang/System")&&n.equals("arraycopy")){
            int count=i(a[4]);if(count<0||count>steps)throw error("Лимит копирования");
            steps-=count;System.arraycopy((Object[])a[0],i(a[1]),(Object[])a[2],i(a[3]),count);return null;
        }
        if(n.equals("<init>")&&(c.equals("java/lang/Object")||c.equals("java/lang/Record")||c.startsWith("java/awt/")||c.equals("javax/microedition/midlet/MIDlet")||c.startsWith(LCD)||c.startsWith("javax/swing/")||c.equals("java/lang/StringBuilder")||c.equals("java/lang/StringBuffer"))){
            if(a.length>0&&a[0] instanceof String)o.text=(String)a[0];
            if(c.equals(JavaGame.CANVAS))o.fields.put("suppress",a[0]);
            if(toggle(o)&&a.length>1&&a[1] instanceof Integer)o.fields.put("selected",i(a[1])==0?0:1);
            if(c.equals("javax/swing/JProgressBar")&&a.length>=2)o.fields.put("max",a[a.length-1]);
            if(c.equals(LCD+"Alert")&&a.length>1&&a[1]!=null)o.text+="\n"+a[1];
            if(c.equals("javax/swing/JScrollPane")&&a.length>0&&a[0] instanceof Obj)widgets.put(o,new ArrayList<>(Collections.singletonList((Obj)a[0])));
            return null;
        }
        if(c.equals("java/io/PrintStream")&&(n.equals("println")||n.equals("print"))){
            output((a.length==0?"":text(a[0],desc.substring(1,2)))+(n.equals("println")?"\n":""));return null;
        }
        if(c.equals("java/lang/StringBuilder")||c.equals("java/lang/StringBuffer")){
            if(n.equals("append")){String s=text(a[0],desc.substring(1,2));budget(16+2*(s.length()+o.text.length()));o.text+=s;return o;}
            if(n.equals("toString"))return o.text;
        }
        if(c.equals("java/lang/String")&&n.equals("valueOf"))return text(a[0],desc.substring(1,2));
        if(c.equals("java/lang/Integer")&&n.equals("parseInt"))return Integer.parseInt((String)a[0],a.length==2?i(a[1]):10);
        if(c.equals("java/lang/Long")&&n.equals("parseLong"))return Long.parseLong((String)a[0],a.length==2?i(a[1]):10);
        if(c.equals("java/lang/Double")&&n.equals("parseDouble"))return Double.parseDouble((String)a[0]);
        if(c.equals("java/lang/Float")&&n.equals("parseFloat"))return Float.parseFloat((String)a[0]);
        if(c.equals("java/lang/Integer")&&n.equals("toString")&&a.length==2)return Integer.toString(i(a[0]),i(a[1]));
        if((c.equals("java/lang/Integer")||c.equals("java/lang/Long")||c.equals("java/lang/Float")||c.equals("java/lang/Double"))&&n.equals("toString")&&a.length==1)return a[0].toString();
        if(c.equals("java/lang/Math"))return JavaNumbers.math(n,desc,a);
        if(JavaLists.handles(c,n))return JavaLists.call(this,n,desc,o,a);
        if(c.equals("java/util/Objects")&&n.equals("requireNonNull")){
            if(a[0]==null)throw error("Ожидалось значение вместо null");
            return a[0];
        }
        if(c.equals("java/lang/Integer")||c.equals("java/lang/Long")||c.equals("java/lang/Double")||c.equals("java/lang/Float")){
            if(n.equals("valueOf")&&a.length==1&&a[0] instanceof Number){
                budget(128);Obj box=new Obj(c);box.fields.put("number",a[0]);box.text=a[0].toString();return box;
            }
            if(o!=null&&o.fields.get("number") instanceof Number){
                Number value=(Number)o.fields.get("number");
                switch(n){
                case "intValue":return value.intValue();
                case "longValue":return value.longValue();
                case "doubleValue":return value.doubleValue();
                case "floatValue":return value.floatValue();
                case "toString":return o.text;
                }
            }
        }
        if(c.equals("java/awt/event/ActionEvent")){
            if(n.equals("getSource"))return o.fields.get("source");
            if(n.equals("getActionCommand"))return ((Obj)o.fields.get("source")).text;
        }
        if((c.equals("javax/swing/SwingUtilities")||c.equals("java/awt/EventQueue"))&&n.equals("invokeLater")){callListener((Obj)a[0],null);return null;}
        if(c.startsWith("javax/swing/")||c.startsWith("java/awt/")){
            if(n.equals("isSelected")||n.equals("getState"))return JavaGame.get(o,"selected");
            if(n.equals("setSelected")||n.equals("setState")){o.fields.put("selected",i(a[0])==0?0:1);if(window!=null)renderWindow();return null;}
            if(n.equals("setEditable")||n.equals("setEnabled")){o.fields.put(n.equals("setEditable")?"locked":"disabled",i(a[0])==0?1:0);if(window!=null)renderWindow();return null;}
            if(n.equals("isEnabled"))return 1-JavaGame.get(o,"disabled");
            if(n.equals("setValue")||n.equals("setMaximum")){o.fields.put(n.equals("setValue")?"value":"max",a[0]);if(window!=null)renderWindow();return null;}
            if(n.equals("getValue"))return JavaGame.get(o,"value");
            if(n.equals("append")){budget(32+(o.text.length()+String.valueOf(a[0]).length())*2);o.text+=a[0];if(window!=null)renderWindow();return null;}
            if(n.equals("setContentPane")){widgets.put(o,new ArrayList<>(Collections.singletonList((Obj)a[0])));if(window!=null)renderWindow();return null;}
            if(n.equals("setLayout")||n.equals("setBounds")||n.equals("setLocation")||n.equals("setResizable")||n.equals("setColumns")||n.equals("setRows"))return null;
            if(n.equals("showMessageDialog")){output(String.valueOf(a[1]));popup(String.valueOf(a[1]));return null;}
            if(n.equals("getText")||n.equals("getLabel")||n.equals("getTitle"))return o.text;
            if(n.equals("getContentPane"))return o;
            if(n.equals("setText")||n.equals("setLabel")||n.equals("setTitle")){
                o.text=String.valueOf(a[0]);if(window!=null)renderWindow();return null;
            }
            if(n.equals("add")){
                int idx=a.length==2&&a[0] instanceof String?1:0;
                Obj child=(Obj)a[idx];budget(48);
                List<Obj> children=widgets.computeIfAbsent(o,k->new ArrayList<>());
                if(children.size()>=64)throw error("Слишком много элементов");
                children.add(child);if(window!=null)renderWindow();return child;
            }
            if(n.equals("addActionListener")){
                if(listeners.containsKey(o))throw unsupported("несколько обработчиков одной кнопки");
                listeners.put(o,(Obj)a[0]);return null;
            }
            if(n.equals("setVisible")){
                if(c.endsWith("Frame")||c.endsWith("Dialog"))window=i(a[0])!=0?o:null;
                else o.fields.put("hidden",i(a[0])==0?1:0);
                renderWindow();return null;
            }
            if(n.equals("dispose")){window=null;renderWindow();return null;}
            if(n.equals("pack")||n.equals("setDefaultCloseOperation")||n.equals("setSize")||n.equals("setLocationRelativeTo"))return null;
        }
        if(c.equals(RMS))return rms(n,o,a);
        if(c.startsWith(LCD)){
            switch(n){
            case "getDisplay":return new Obj(c);
            case "getCurrent":return screen;
            case "isShown":return screen==o?1:0;
            case "isColor":case "hasPointerEvents":case "hasPointerMotionEvents":case "isDoubleBuffered":return 1;
            case "numColors":return 16777216;
            case "hasRepeatEvents":return 0;
            case "pointerPressed":case "pointerReleased":case "pointerDragged":case "showNotify":case "hideNotify":return null;
            case "getKeyStates":{int keys=held|latched;latched=0;return keys;}
            case "getGraphics":{
                if(!c.equals(JavaGame.CANVAS))throw unsupported("изменяемые изображения");
                Obj graphics=new Obj(LCD+"Graphics");graphics.fields.put("buffer",1);return graphics;
            }
            case "flushGraphics":front.clear();front.addAll(buffer);return null;
            case "paint":if(c.equals(JavaGame.CANVAS)){drawing.addAll(front);return null;}break;
            case "createImage":
                if(a.length==1&&a[0] instanceof String){budget(128);return game.resource((String)a[0],"",true);}
                throw unsupported("создание изображения без пути в JAR");
            case "drawImage":{
                Obj img=(Obj)a[0];JavaGame.region(this,img,0,0,JavaGame.get(img,"w"),JavaGame.get(img,"h"),0,i(a[1]),i(a[2]),i(a[3]));return null;
            }
            case "drawRegion":JavaGame.region(this,(Obj)a[0],i(a[1]),i(a[2]),i(a[3]),i(a[4]),i(a[5]),i(a[6]),i(a[7]),i(a[8]));return null;
            case "getDefaultFont":case "getFont":return new Obj(LCD+"Font");
            case "setFont":return null;
            case "charWidth":return 8;
            case "stringWidth":return ((String)a[0]).length()*8;
            case "getBaselinePosition":return 13;
            case "getClipX":return clipX-originX;
            case "getClipY":return clipY-originY;
            case "getClipWidth":return clipW;
            case "getClipHeight":return clipH;
            case "setClip":case "clipRect":{
                int x=i(a[0])+originX,y=i(a[1])+originY;
                int left=n.equals("setClip")?0:clipX,top=n.equals("setClip")?0:clipY;
                int right=n.equals("setClip")?width:clipX+clipW,bottom=n.equals("setClip")?height:clipY+clipH;
                clipX=Math.max(left,x);clipY=Math.max(top,y);
                clipW=Math.max(0,Math.min(right,x+i(a[2]))-clipX);clipH=Math.max(0,Math.min(bottom,y+i(a[3]))-clipY);
                draw("clip",clipX-originX,clipY-originY,clipW,clipH,"");return null;
            }
            case "setCurrent":{
                Obj previous=screen;screen=(Obj)a[0];
                if(previous!=screen){
                    if(previous!=null)invoke(previous.type,"hideNotify","()V",previous,new Object[0]);
                    if(screen!=null)invoke(screen.type,"showNotify","()V",screen,new Object[0]);
                }
                return null;
            }
            case "getWidth":return c.equals(JavaGame.IMAGE)?JavaGame.get(o,"w"):width;
            case "getHeight":return c.equals(JavaGame.IMAGE)?JavaGame.get(o,"h"):c.equals(LCD+"Font")?16:height;
            case "callSerially":
                if(pending.size()>=8)throw error("Слишком много событий Display");
                pending.addLast((Obj)a[0]);return null;
            case "repaint":repaint=true;return null;
            case "setFullScreenMode":case "serviceRepaints":case "keyPressed":case "keyReleased":return null;
            case "getGameAction":return action(i(a[0]));
            case "getKeyCode":return code(i(a[0]));
            case "getKeyName":{
                int v=i(a[0]);if(v>=32&&v<127)return Character.toString((char)v);
                switch(action(v)){case 1:return "UP";case 6:return "DOWN";case 2:return "LEFT";case 5:return "RIGHT";case 8:return "FIRE";default:return Integer.toString(v);}
            }
            case "getColor":return color&0xffffff;
            case "getRedComponent":return (color>>16)&255;
            case "getGreenComponent":return (color>>8)&255;
            case "getBlueComponent":return color&255;
            case "translate":originX+=i(a[0]);originY+=i(a[1]);return null;
            case "getTranslateX":return originX;
            case "getTranslateY":return originY;
            case "setGrayScale":color=(i(a[0])&255)*0x010101;return null;
            case "getGrayScale":return (((color>>16)&255)+((color>>8)&255)+(color&255))/3;
            case "append":budget(2*(o.text.length()+String.valueOf(a[0]).length())+16);o.text+="\n"+a[0];return 0;
            case "setColor":color=a.length==1?i(a[0]):(i(a[0])<<16)|(i(a[1])<<8)|i(a[2]);return null;
            case "fillRect":case "drawRect":case "drawLine":draw(n,i(a[0]),i(a[1]),i(a[2]),i(a[3]),"");return null;
            case "fillArc":case "drawArc":case "fillRoundRect":case "drawRoundRect":
                draw(n,i(a[0]),i(a[1]),i(a[2]),i(a[3]),i(a[4])+" "+i(a[5]));return null;
            case "drawChar":draw("drawString",i(a[1]),i(a[2]),i(a[3]),0,Character.toString((char)i(a[0])));return null;
            case "drawSubstring":draw("drawString",i(a[3]),i(a[4]),i(a[5]),0,((String)a[0]).substring(i(a[1]),i(a[1])+i(a[2])));return null;
            case "drawString":draw(n,i(a[1]),i(a[2]),i(a[3]),0,String.valueOf(a[0]));return null;
            }
        }
        throw unsupported(c+"."+n);
    }
    void popup(String value){
        color=0x1c334f;int y=25;
        for(String line:value.split("\n")){draw("drawString",12,y,20,0,line);y+=22;}
    }
    void draw(String name,int x,int y,int w,int h,String s){
        List<String> destination=buffering?buffer:drawing;
        if(buffering&&name.equals("fillRect")&&x+originX==0&&y+originY==0&&w>=width&&h>=height&&clipW==width&&clipH==height)buffer.clear();
        if(destination.size()>=256||s.length()>200)throw error("Слишком сложный кадр");
        x+=originX;y+=originY;
        if(name.equals("drawLine")){w+=originX;h+=originY;}
        destination.add(name+" "+color+" "+x+" "+y+" "+w+" "+h+" "+s);
    }
    Object rms(String n,Obj o,Object[] a){
        if(n.equals("openRecordStore")){
            String key=(String)a[0];
            if(key.length()>64||!stores.containsKey(key)&&(stores.size()>=32||i(a[1])==0))throw error("Недоступное хранилище");
            stores.computeIfAbsent(key,k->new ArrayList<>());
            Obj result=new Obj(RMS);result.text=key;return result;
        }
        ArrayList<byte[]> rows=stores.get(o.text);
        if(n.equals("closeRecordStore"))return null;
        if(n.equals("getNumRecords"))return rows.size();
        if(n.equals("getRecord")){
            byte[] row=rows.get(i(a[0])-1);budget(16+8*row.length);
            Object[] vals=new Object[row.length];for(int k=0;k<row.length;k++)vals[k]=(int)row[k];return vals;
        }
        if(n.equals("addRecord")||n.equals("setRecord")){
            int base=n.equals("addRecord")?0:1;
            int offset=i(a[base+1]),size=i(a[base+2]);
            if(size<0||size>32768||base==0&&rows.size()>=256)throw error("Лимит записей");
            budget(32+size);byte[] data=new byte[size];
            for(int j=0;j<size;j++)data[j]=(byte)i(((Object[])a[base])[offset+j]);
            if(base==1)rows.set(i(a[0])-1,data);else rows.add(data);
            return rows.size();
        }
        throw unsupported(n);
    }
    Object run(MethodNode m,Obj self,Object[] args){
        if(++depth>48||m.maxStack>512||m.maxLocals>512)throw error("Предел стека Java");
        if(!m.tryCatchBlocks.isEmpty()&&m.tryCatchBlocks.size()>64)throw unsupported("сложную обработку исключений");
        Object[] vars=new Object[m.maxLocals],s=new Object[m.maxStack+4];int p=0;
        int first=(m.access&ACC_STATIC)==0?1:0;if(first==1)vars[0]=self;
        Type[] formal=Type.getArgumentTypes(m.desc);
        if(formal.length!=args.length)throw error("Неверное число аргументов");
        for(int k=0;k<formal.length;k++){vars[first]=args[k];first+=formal[k].getSize();}
        try{
            for(AbstractInsnNode pc=m.instructions.getFirst();pc!=null;){
                if(--steps<0||(steps%256==0&&(System.nanoTime()>until||Thread.currentThread().isInterrupted())))throw error("Превышено время или число инструкций");
                AbstractInsnNode next=pc.getNext();int op=pc.getOpcode();
                switch(op){
                case -1:case NOP:case CHECKCAST:break;
                case LCONST_0:case LCONST_1:s[p++]=(long)(op-LCONST_0);break;
                case FCONST_0:case FCONST_1:case FCONST_2:s[p++]=(float)(op-FCONST_0);break;
                case DCONST_0:case DCONST_1:s[p++]=(double)(op-DCONST_0);break;
                case ACONST_NULL:s[p++]=null;break;
                case ICONST_M1:case ICONST_0:case ICONST_1:case ICONST_2:case ICONST_3:case ICONST_4:case ICONST_5:s[p++]=op-ICONST_0;break;
                case BIPUSH:case SIPUSH:s[p++]=((IntInsnNode)pc).operand;break;
                case LDC:{
                    Object v=((LdcInsnNode)pc).cst;
                    if(v instanceof Type){Obj klass=new Obj("java/lang/Class");klass.text=((Type)v).getInternalName();v=klass;}
                    if(!(v instanceof Number||v instanceof String||v instanceof Obj))throw unsupported("тип константы");
                    s[p++]=v;break;
                }
                case DUP2:
                    if(JavaNumbers.wide(s[p-1])){s[p]=s[p-1];p++;}
                    else{s[p]=s[p-2];s[p+1]=s[p-1];p+=2;}break;
                case POP2:p-=JavaNumbers.wide(s[p-1])?1:2;break;
                case DUP_X1:{Object a=s[p-1];s[p]=a;s[p-1]=s[p-2];s[p-2]=a;p++;break;}
                case DUP:s[p]=s[p-1];p++;break;
                case POP:p--;break;
                case LLOAD:case DLOAD:case FLOAD:case ILOAD:case ALOAD:s[p++]=vars[((VarInsnNode)pc).var];break;
                case LSTORE:case DSTORE:case FSTORE:case ISTORE:case ASTORE:vars[((VarInsnNode)pc).var]=s[--p];break;
                case IINC:{IincInsnNode v=(IincInsnNode)pc;vars[v.var]=i(vars[v.var])+v.incr;break;}
                case LNEG:case FNEG:case DNEG:case I2F:case I2D:case I2L:case L2I:case L2F:case L2D:
                case D2I:case D2L:case D2F:case F2L:case F2D:case F2I:
                    s[p-1]=JavaNumbers.unary(op,(Number)s[p-1]);break;
                case LADD:case LSUB:case LMUL:case LDIV:case LREM:case LSHL:case LSHR:case LUSHR:case LAND:case LOR:case LXOR:
                case FADD:case FSUB:case FMUL:case FDIV:case FREM:case DADD:case DSUB:case DMUL:case DDIV:case DREM:
                case LCMP:case DCMPL:case DCMPG:case FCMPG:case FCMPL:
                    s[p-2]=JavaNumbers.binary(op,(Number)s[p-2],(Number)s[p-1]);p--;break;
                case INEG:s[p-1]=-i(s[p-1]);break;
                case I2C:s[p-1]=i(s[p-1])&65535;break;
                case I2B:s[p-1]=(int)(byte)i(s[p-1]);break;
                case I2S:s[p-1]=(int)(short)i(s[p-1]);break;
                case IADD:case ISUB:case IMUL:case IDIV:case IREM:case IXOR:case IAND:case IOR:case ISHL:case ISHR:case IUSHR:{
                    int b=i(s[--p]),a=i(s[p-1]);
                    s[p-1]=op==IADD?a+b:op==ISUB?a-b:op==IMUL?a*b:op==IDIV?a/b:op==IREM?a%b:op==IXOR?a^b:
                        op==IAND?a&b:op==IOR?a|b:op==ISHL?a<<b:op==ISHR?a>>b:a>>>b;break;
                }
                case IFNULL:case IFNONNULL:if((s[--p]==null)==(op==IFNULL))next=((JumpInsnNode)pc).label;break;
                case IF_ACMPEQ:case IF_ACMPNE:if((s[--p]==s[--p])==(op==IF_ACMPEQ))next=((JumpInsnNode)pc).label;break;
                case IFEQ:case IFNE:case IFLT:case IFGE:case IFGT:case IFLE:
                case IF_ICMPEQ:case IF_ICMPNE:case IF_ICMPLT:case IF_ICMPGE:case IF_ICMPGT:case IF_ICMPLE:{
                    int b=op>=IF_ICMPEQ?i(s[--p]):0,a=i(s[--p]),cond=op>=IF_ICMPEQ?op-IF_ICMPEQ:op-IFEQ;
                    if(cond==0?a==b:cond==1?a!=b:cond==2?a<b:cond==3?a>=b:cond==4?a>b:a<=b)next=((JumpInsnNode)pc).label;
                    break;
                }
                case GOTO:next=((JumpInsnNode)pc).label;break;
                case TABLESWITCH:{TableSwitchInsnNode t=(TableSwitchInsnNode)pc;int k=i(s[--p])-t.min;next=k>=0&&k<t.labels.size()?t.labels.get(k):t.dflt;break;}
                case LOOKUPSWITCH:{LookupSwitchInsnNode t=(LookupSwitchInsnNode)pc;int k=t.keys.indexOf(i(s[--p]));next=k<0?t.dflt:t.labels.get(k);break;}
                case NEW:{String t=((TypeInsnNode)pc).desc;init(t);budget(96);s[p++]=new Obj(t);break;}
                case NEWARRAY:case ANEWARRAY:{
                    int n=i(s[p-1]);if(n<0||n>remaining/8)throw error("Недостаточно памяти для массива");
                    budget(n*8+32);Object[] arr=new Object[n];if(op==NEWARRAY)Arrays.fill(arr,JavaNumbers.initial(((IntInsnNode)pc).operand));s[p-1]=arr;break;
                }
                case ARRAYLENGTH:s[p-1]=((Object[])s[p-1]).length;break;
                case FALOAD:case LALOAD:case DALOAD:case SALOAD:case AALOAD:case IALOAD:case BALOAD:case CALOAD:{int k=i(s[--p]);s[p-1]=((Object[])s[p-1])[k];break;}
                case FASTORE:case LASTORE:case DASTORE:case SASTORE:case AASTORE:case IASTORE:case BASTORE:case CASTORE:{Object v=s[--p];int k=i(s[--p]);if(op==BASTORE)v=(int)(byte)i(v);if(op==CASTORE)v=(int)(char)i(v);if(op==SASTORE)v=(int)(short)i(v);((Object[])s[--p])[k]=v;break;}
                case GETSTATIC:case PUTSTATIC:case GETFIELD:case PUTFIELD:{
                    FieldInsnNode f=(FieldInsnNode)pc;String key=f.owner+"."+f.name;
                    if(key.equals("java/lang/System.out")||key.equals("java/lang/System.err")){s[p++]=new Obj("java/io/PrintStream");break;}
                    if(op==GETSTATIC&&key.equals("java/util/Locale.ROOT")){s[p++]=new Obj("java/util/Locale");break;}
                    if(!types.containsKey(f.owner))throw unsupported(key);
                    init(f.owner);
                    boolean put=op==PUTFIELD||op==PUTSTATIC;
                    Object value=put?s[--p]:null;
                    Map<String,Object> fields=op==PUTFIELD||op==GETFIELD?((Obj)s[--p]).fields:globals;
                    if(put){if(!fields.containsKey(key))budget(64+key.length()*2);fields.put(key,value);}
                    else s[p++]=fields.getOrDefault(key,JavaNumbers.zero(f.desc.charAt(0)));
                    break;
                }
                case INVOKEDYNAMIC:{
                    InvokeDynamicInsnNode node=(InvokeDynamicInsnNode)pc;
                    if(node.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory")&&node.bsm.getName().equals("metafactory")){
                        int count=Type.getArgumentTypes(node.desc).length;
                        p-=count;Object captured=lambda(node,Arrays.copyOfRange(s,p,p+count));s[p++]=captured;break;
                    }
                    if(!node.bsm.getOwner().equals("java/lang/invoke/StringConcatFactory")||!"makeConcatWithConstants".equals(node.name))throw unsupported(node.name);
                    Type[] ts=Type.getArgumentTypes(node.desc);
                    String recipe=(String)node.bsmArgs[0];int k=0,j=1;
                    StringBuilder b=new StringBuilder();p-=ts.length;
                    for(int q=0;q<recipe.length();q++){
                        char ch=recipe.charAt(q);
                        if(ch==1){b.append(text(s[p+k],ts[k].getDescriptor()));k++;}
                        else if(ch==2)b.append(node.bsmArgs[j++]);else b.append(ch);
                        if(b.length()>65536)throw error("Строка слишком длинная");
                    }
                    budget(16+2*b.length());s[p++]=b.toString();break;
                }
                case INVOKESTATIC:case INVOKEVIRTUAL:case INVOKEINTERFACE:case INVOKESPECIAL:{
                    MethodInsnNode f=(MethodInsnNode)pc;
                    int count=Type.getArgumentTypes(f.desc).length;
                    Object[] params=Arrays.copyOfRange(s,p-count,p);p-=count;
                    Object target=null;
                    if(op==INVOKESTATIC)init(f.owner);else target=Objects.requireNonNull(s[--p]);
                    Object result;
                    if(target instanceof String){
                        String str=(String)target;
                        if(f.name.equals("length"))result=str.length();
                        else if(f.name.equals("equals"))result=str.equals(params[0])?1:0;
                        else if(f.name.equals("charAt"))result=(int)str.charAt(i(params[0]));
                        else if(f.name.equals("trim")){budget(24+str.length()*2);result=str.trim();}
                        else if(f.name.equals("toLowerCase")||f.name.equals("toUpperCase")){
                            Locale locale=params.length==0?Locale.getDefault():Locale.ROOT;
                            String changed=f.name.equals("toLowerCase")?str.toLowerCase(locale):str.toUpperCase(locale);
                            budget(24+changed.length()*2);result=changed;
                        }
                        else if(f.name.equals("startsWith"))result=str.startsWith((String)params[0],params.length>1?i(params[1]):0)?1:0;
                        else if(f.name.equals("endsWith"))result=str.endsWith((String)params[0])?1:0;
                        else if(f.name.equals("equalsIgnoreCase"))result=str.equalsIgnoreCase((String)params[0])?1:0;
                        else if(f.name.equals("isEmpty"))result=str.isEmpty()?1:0;
                        else if(f.name.equals("contains"))result=str.contains((String)params[0])?1:0;
                        else if(f.name.equals("compareTo"))result=str.compareTo((String)params[0]);
                        else if(f.name.equals("hashCode"))result=str.hashCode();
                        else if(f.name.equals("indexOf"))result=params[0] instanceof String?str.indexOf((String)params[0],params.length>1?i(params[1]):0):str.indexOf(i(params[0]),params.length>1?i(params[1]):0);
                        else if(f.name.equals("isBlank")||f.name.equals("strip")||f.name.equals("stripLeading")||f.name.equals("stripTrailing")){
                            int start=0,end=str.length();
                            if(!f.name.equals("stripTrailing"))while(start<end&&Character.isWhitespace(str.charAt(start)))start++;
                            if(!f.name.equals("stripLeading"))while(end>start&&Character.isWhitespace(str.charAt(end-1)))end--;
                            if(f.name.equals("isBlank"))result=start==end?1:0;
                            else{budget(24+(end-start)*2);result=str.substring(start,end);}
                        }else if(f.name.equals("repeat")){
                            int n=i(params[0]);
                            if(n<0||(long)n*str.length()>65536)throw error("Неверная длина повторения");
                            if(str.isEmpty())result="";
                            else{
                                budget(24+n*str.length()*2);
                                StringBuilder repeated=new StringBuilder();
                                for(int j=0;j<n;j++)repeated.append(str);
                                result=repeated.toString();
                            }
                        }
                        else if(f.name.equals("concat")){
                            String other=(String)params[0];
                            budget(24+2*(str.length()+other.length()));
                            result=str.concat(other);
                        }else if(f.name.equals("substring")){
                            int from=i(params[0]),to=params.length>1?i(params[1]):str.length();
                            if(from<0||to<from||to>str.length())throw error("Границы строки");
                            budget(24+2*(to-from));result=str.substring(from,to);
                        }else if(f.name.equals("toString"))result=str;
                        else throw unsupported(f.name);
                    }else{
                        Obj receiver=(Obj)target;
                        String owner=op==INVOKEVIRTUAL||op==INVOKEINTERFACE?receiver.type:f.owner;
                        result=invoke(owner,f.name,f.desc,receiver,params);
                    }
                    if(!f.desc.endsWith("V"))s[p++]=result;
                    break;
                }
                case FRETURN:case LRETURN:case DRETURN:case ARETURN:case IRETURN:return s[--p];
                case RETURN:return null;
                default:throw unsupported("инструкцию JVM "+op);
                }
                pc=next;
            }
            throw error("Нет инструкции возврата");
        }catch(IllegalArgumentException ex){
            if(depth==1)throw error(m.name+"() — "+ex.getMessage());
            throw ex;
        }finally{depth--;}
    }
}
