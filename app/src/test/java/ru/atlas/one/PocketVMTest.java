package ru.atlas.one;

import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.jar.*;
import javax.tools.ToolProvider;
import static org.junit.Assert.*;
import static ru.atlas.one.JavaLibrary.*;

public class PocketVMTest {
    @Rule public TemporaryFolder tmp=new TemporaryFolder();
    ByteArrayInputStream stream(String text){return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));}
    File compiled(String body,int release)throws Exception{
        File d=tmp.newFolder();File src=new File(d,"Hello.java");
        Files.write(src.toPath(),("public class Hello { public static void main(String[] a) {"+body+"} }").getBytes(StandardCharsets.UTF_8));
        assertEquals(0,ToolProvider.getSystemJavaCompiler().run(null,null,null,"--release",String.valueOf(release),src.getPath()));
        return new File(d,"Hello.class");
    }
    File demo(){
        File f=new File("app/src/main/assets/java-center/Orbit.jar");
        if(!f.exists())f=new File("src/main/assets/java-center/Orbit.jar");
        return f;
    }
    @Test public void java17LoopAndArguments()throws Exception{
        File f=compiled("int k=0; for(int j=0;j<5;j++) k+=j; System.out.println(a[0]+\"=\"+k);",17);
        PocketVM vm=new PocketVM(new Profile());vm.start(new FileInputStream(f),"class","",false,"sum");
        assertEquals("sum=10\n",vm.log.toString());
    }
    @Test public void java21Jar()throws Exception{
        File f=compiled("System.out.print(\"Java 21\");",21);
        java.util.jar.Manifest mf=new java.util.jar.Manifest();mf.getMainAttributes().putValue("Manifest-Version","1.0");mf.getMainAttributes().putValue("Main-Class","Hello");
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        try(JarOutputStream zip=new JarOutputStream(buf,mf)){zip.putNextEntry(new JarEntry("Hello.class"));Files.copy(f.toPath(),zip);}
        Info info=add(tmp.getRoot(),"x.jar",new ByteArrayInputStream(buf.toByteArray()),null);
        assertEquals(65,info.major);assertEquals("Hello",info.main);assertEquals(2,info.count);
        PocketVM vm=new PocketVM(new Profile());vm.start(new ByteArrayInputStream(buf.toByteArray()),"jar",info.main,false,"");
        assertEquals("Java 21",vm.log.toString());
    }
    @Test public void exampleFromSource()throws Exception{
        PocketVM vm=new PocketVM(new Profile());vm.start(stream(JavaCenter.SAMPLE),"java","",false,"");
        assertEquals("Сумма от 1 до 10\n55\n",vm.log.toString());
    }
    @Test public void editorStringConcat()throws Exception{
        PocketVM vm=new PocketVM(new Profile());
        String code="public class Sum { public static void main(String[] args) { int n=Integer.parseInt(args[0]); System.out.println(\"Сумма = \"+n); }}";
        vm.start(stream(code),"java","",false,"55");assertEquals("Сумма = 55\n",vm.log.toString());
    }
    @Test public void syntaxError()throws Exception{
        assertThrows(Exception.class,()->PocketVM.compile("public class {}"));
    }
    @Test public void gameMoveAndRestore()throws Exception{
        Profile profile=new Profile();PocketVM vm=new PocketVM(profile);
        vm.start(new FileInputStream(demo()),"jar","Orbit",true,"");
        assertTrue(vm.drawing.toString().contains("ОРБИТА    0"));
        vm.key(-4,true);vm.key(-4,false);assertTrue(vm.drawing.toString().contains("ОРБИТА    1"));
        profile.records=vm.save();assertTrue(profile.records.length>0);
        PocketVM resumed=new PocketVM(Profile.restore("demo",profile.backup("demo")));
        resumed.start(new FileInputStream(demo()),"jar","Orbit",true,"");
        assertEquals(vm.drawing,resumed.drawing);
        resumed.key(53,true);assertTrue(resumed.drawing.toString().contains("ОРБИТА    0"));
    }
    @Test public void jadLocalPairOnly()throws Exception{
        String jad="MIDlet-Name: Орбита\nMIDlet-1: Орбита,,Orbit\nMIDlet-Jar-Size: "+demo().length()+"\nMIDlet-Jar-URL: https://example.invalid/play.jar";
        Info desc=add(tmp.getRoot(),"app.jad",stream(jad),null);
        try(InputStream in=new FileInputStream(demo())){
            Info jar=add(tmp.getRoot(),"app.jar",in,desc);assertEquals("Orbit",jar.midlet);
            desc.jarSize++;assertThrows(IOException.class,()->desc.pair(jar));
        }
    }
    @Test public void badProfilesRejected()throws Exception{
        Profile p=new Profile();p.keys=2;p.args="Два аргумента";
        byte[] data=p.backup("abc");assertEquals(p.args,Profile.restore("abc",data).args);
        assertThrows(IOException.class,()->Profile.restore("other",data));
        data[12]^=1;assertThrows(IOException.class,()->Profile.restore("abc",data));
        p.mapping="1 2";assertThrows(IOException.class,()->p.backup("abc"));
    }
    @Test public void traversalAndBadClassRejected()throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        try(JarOutputStream jar=new JarOutputStream(b)){jar.putNextEntry(new JarEntry("../text"));}
        assertThrows(IOException.class,()->add(tmp.getRoot(),"x.jar",new ByteArrayInputStream(b.toByteArray()),null));
        assertThrows(IOException.class,()->add(tmp.getRoot(),"x.class",stream("oops"),null));
        assertEquals(0,tmp.getRoot().list().length);
    }
    @Test public void memoryAndTimeLimits()throws Exception{
        for(String body:new String[]{"while(true){}","int[] n=new int[9000000];"}){
            PocketVM vm=new PocketVM(new Profile());File f=compiled(body,17);
            assertThrows(IllegalArgumentException.class,()->vm.start(new FileInputStream(f),"class","",false,""));
        }
    }
    @Test public void hostApisUnavailable()throws Exception{
        File f=compiled("System.out.print(System.getProperty(\"user.name\"));",17);PocketVM vm=new PocketVM(new Profile());
        assertThrows(IllegalArgumentException.class,()->vm.start(new FileInputStream(f),"class","",false,""));
        assertEquals("",vm.log.toString());
    }
    @Test public void swingMessage()throws Exception{
        File f=compiled("javax.swing.JOptionPane.showMessageDialog(null,\"Swing\");",17);
        PocketVM vm=new PocketVM(new Profile());vm.start(new FileInputStream(f),"class","",false,"");
        assertEquals("Swing",vm.log.toString());assertTrue(vm.drawing.toString().contains("Swing"));
    }
    @Test public void wideArgumentsAndConversions()throws Exception{
        File f=compiled("long x=Long.parseLong(a[0]); double v=x/2.0; System.out.print(v);",17);
        PocketVM vm=new PocketVM(new Profile());
        vm.start(new FileInputStream(f),"class","",false,"3");
        assertEquals("1.5",vm.log.toString());
    }
    @Test public void mixedArrays()throws Exception{
        File f=compiled("long[] r=new long[2];r[1]=Long.parseLong(a[0]);float[] b=new float[2];b[0]=Float.parseFloat(a[1]);System.out.print(Math.round(r[1]*b[0]));",21);
        PocketVM vm=new PocketVM(new Profile());
        vm.start(new FileInputStream(f),"class","",false,"7 2.5");
        assertEquals("18",vm.log.toString());
    }
    @Test public void comparisonsAndWideConstants()throws Exception{
        File f=compiled("double d=Double.parseDouble(a[0]);long n=12345678901L;System.out.print(d>=0.1 && n>999999999L);",21);
        PocketVM vm=new PocketVM(new Profile());
        vm.start(new FileInputStream(f),"class","",false,"NaN");
        assertEquals("false",vm.log.toString());
    }
    @Test public void caseAndWhitespace()throws Exception{
        File f=compiled("String x=a[0].trim().toUpperCase(java.util.Locale.ROOT);if(x.startsWith(\"AT\"))System.out.print(x);",17);
        PocketVM vm=new PocketVM(new Profile());
        vm.start(new FileInputStream(f),"class","",false,"atlas");
        assertEquals("ATLAS",vm.log.toString());
    }
    @Test public void gameActionsAndCustomCodes()throws Exception{
        Profile p=new Profile();p.mapping="-11 -12 -13 -14 -15";
        PocketVM vm=new PocketVM(p);
        int[] actions={1,6,2,5,8};
        for(int i=0;i<5;i++){
            int k=actions[i];
            assertEquals(k,vm.action("28465".charAt(i)));assertEquals(k,vm.action(-11-i));
            assertEquals(-11-i,vm.code(k));
        }
        assertEquals(0,vm.action(-99));assertEquals(0,vm.action(35));
    }
    @Test public void translateAndArc()throws Exception{
        PocketVM vm=new PocketVM(new Profile());
        String gfx=PocketVM.LCD+"Graphics";
        vm.builtin(gfx,"translate","(II)V",null,new Object[]{3,7});
        vm.builtin(gfx,"fillArc","(IIIIII)V",null,new Object[]{1,3,5,5,10,80});
        assertEquals("fillArc 0 4 10 5 5 10 80",vm.drawing.get(0));
        vm.builtin(gfx,"drawLine","(IIII)V",null,new Object[]{0,1,3,4});
        assertEquals("drawLine 0 3 8 6 11 ",vm.drawing.get(1));
    }
    @Test public void labelRefreshAfterAdding()throws Exception{
        File f=compiled("javax.swing.JFrame frame=new javax.swing.JFrame(\"Numbers\");javax.swing.JLabel label=new javax.swing.JLabel(\"Before\");frame.add(label);label.setText(\"After\");frame.setVisible(true);",17);
        PocketVM vm=new PocketVM(new Profile());
        vm.start(new FileInputStream(f),"class","",false,"");
        assertTrue(vm.drawing.toString().contains("After"));
        assertFalse(vm.drawing.toString().contains("Before"));
    }
    @Test public void localSwingActions()throws Exception{
        PocketVM vm=new PocketVM(new Profile());
        InputStream jar=getClass().getResourceAsStream("/java-center/Counter21.jar");assertNotNull(jar);
        vm.start(jar,"jar","Counter21",false,"");
        assertEquals(Arrays.asList("Прибавить","Сбросить"),vm.labels);
        vm.click(0);vm.click(0);
        assertTrue(vm.drawing.toString().contains("Счёт 2"));
        vm.click(1);
        assertTrue(vm.drawing.toString().contains("Счёт 0"));
        assertThrows(IllegalArgumentException.class,()->vm.click(5));
    }
    @Test public void layoutsAndScalePersist()throws Exception{
        Profile p=new Profile();p.fullscreen=true;p.scale=2;p.keys=3;
        p.layout=new StringBuilder(KEYS).reverse().toString();p.mapping="-10 -20 -30 -40 -50";
        Profile copy=Profile.restore("test",p.backup("test"));
        assertEquals(p.layout,copy.layout);assertEquals(2,copy.scale);assertTrue(copy.fullscreen);
        assertEquals(-30,copy.key('←'));assertEquals(35,copy.key('#'));
        p.layout=p.layout.replace('↑','↓');assertThrows(IOException.class,()->p.backup("test"));
    }
    @Test public void legacyProfileStillReadable()throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(b);
        out.writeUTF("AtlasJava1");out.writeUTF("game");out.writeInt(0);out.writeInt(1);out.writeInt(2);out.writeInt(1);
        out.writeUTF("abc");out.writeUTF("-1 -2 -3 -4 -5");out.writeInt(2);out.writeShort(0);
        out.write(digest().digest(b.toByteArray()));
        Profile p=Profile.restore("game",b.toByteArray());
        assertEquals("abc",p.args);assertEquals(KEYS,p.layout);assertEquals(2,p.records.length);
    }
    @Test public void releaseSpecificConsole()throws Exception{
        for(int version:new int[]{8,11,17,21}){
            String body="System.out.print(System.getProperty(\"java.specification.version\"));"+
                (version>=11?"System.out.print(a[0].strip().repeat(2));":"System.out.print(a[0].trim());");
            PocketVM vm=new PocketVM(new Profile());
            vm.start(new FileInputStream(compiled(body,version)),"class","",false,"x");
            assertEquals(version==8?"1.8x":version+"xx",vm.log.toString());
        }
    }
    @Test public void collectionsFromEightToTwentyOne()throws Exception{
        String[] bodies={
            "for(String x:java.util.Arrays.asList(\"1\",\"2\")) System.out.print(x);",
            "for(Integer x:java.util.List.of(1,2)) System.out.print(x.intValue());",
            "System.out.print(java.util.List.copyOf(java.util.List.of(12)).get(0));",
            "var x=java.util.List.of(2,1).reversed();System.out.print(x.getFirst());System.out.print(Math.clamp(x.getLast(),0,2));"
        };
        int index=0;
        for(int release:new int[]{8,11,17,21}){
            PocketVM vm=new PocketVM(new Profile());
            vm.start(new FileInputStream(compiled(bodies[index++],release)),"class","",false,"");
            assertEquals("12",vm.log.toString());
        }
    }
    @Test public void unsupportedClassAndMissingEntryPoint()throws Exception{
        byte[] bytes=Files.readAllBytes(compiled("System.out.print(1);",17).toPath());bytes[7]=66;
        Info info=add(tmp.getRoot(),"Future.class",new ByteArrayInputStream(bytes),null);
        assertTrue(info.diagnose().contains("Java 22"));
        assertThrows(IllegalArgumentException.class,()->new PocketVM(new Profile()).load(bytes));
        java.util.jar.Manifest manifest=new java.util.jar.Manifest();manifest.getMainAttributes().putValue("Manifest-Version","1.0");
        manifest.getMainAttributes().putValue("Main-Class","unknown.App");
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        try(JarOutputStream jar=new JarOutputStream(b,manifest)){jar.putNextEntry(new JarEntry("note"));}
        assertTrue(add(tmp.getRoot(),"missing.jar",new ByteArrayInputStream(b.toByteArray()),null).diagnose().contains("unknown.App"));
    }
    @Test public void awtAndSwingControls()throws Exception{
        String body="java.awt.Frame frame=new java.awt.Frame(\"Test\");"+
            "java.awt.TextField name=new java.awt.TextField(\"Hi\");"+
            "javax.swing.JCheckBox toggle=new javax.swing.JCheckBox(\"Check\");"+
            "java.awt.Label result=new java.awt.Label(\"Old\");java.awt.Button go=new java.awt.Button(\"Go\");"+
            "go.addActionListener(e->result.setText(toggle.isSelected()?name.getText():\"Off\"));"+
            "frame.add(name);frame.add(toggle);frame.add(result);frame.add(go);frame.setVisible(true);";
        PocketVM vm=new PocketVM(new Profile());vm.start(new FileInputStream(compiled(body,17)),"class","",false,"");
        assertEquals(Arrays.asList(3,1,0),vm.kinds);
        vm.edit(0,"Updated");vm.click(1);vm.click(2);
        assertTrue(vm.drawing.toString(),vm.drawing.toString().contains("Updated"));
        vm.click(1);vm.click(2);assertTrue(vm.drawing.toString().contains("Off"));
    }
    @Test public void touchCanvasSpriteAndReplay()throws Exception{
        File d=tmp.newFolder();
        String[] packages={"javax.microedition.lcdui","javax.microedition.lcdui","javax.microedition.lcdui",
            "javax.microedition.lcdui.game","javax.microedition.lcdui.game","javax.microedition.midlet",""};
        String[] names={"Graphics","Image","Display","GameCanvas","Sprite","MIDlet","TestGame"};
        String[] bodies={
            "public void fillRect(int x,int y,int w,int h){}",
            "public static Image createImage(String path){return null;}",
            "public static Display getDisplay(Object o){return null;}public void setCurrent(Object o){}",
            "public GameCanvas(boolean b){}public int getKeyStates(){return 0;}public Graphics getGraphics(){return null;}public void flushGraphics(){}",
            "public Sprite(Image image,int w,int h){}public void nextFrame(){}public void setPosition(int x,int y){}public void paint(Graphics g){}",
            "",
            "public void startApp(){Display.getDisplay(this).setCurrent(new Board());}"+
            "} class Board extends GameCanvas{ Sprite sprite;Board(){super(false);sprite=new Sprite(Image.createImage(\"/s.png\"),8,8);}"+
            "void pointerPressed(int x,int y){sprite.nextFrame();sprite.setPosition(x,y);paintBoard();}"+
            "void pointerDragged(int x,int y){sprite.setPosition(x,y);paintBoard();}"+
            "void keyPressed(int c){sprite.setPosition(getKeyStates(),10);paintBoard();}"+
            "void paintBoard(){Graphics g=getGraphics();g.fillRect(0,0,240,320);sprite.paint(g);flushGraphics();}"};
        List<String> args=new ArrayList<>(Arrays.asList("--release","8","-d",d.getPath()));
        for(int k=0;k<names.length;k++){
            File file=new File(d,names[k]+".java");
            String src=(packages[k].isEmpty()?"":"package "+packages[k]+";")+"import javax.microedition.lcdui.*;import javax.microedition.lcdui.game.*;"+
                "public class "+names[k]+(k==6?" extends javax.microedition.midlet.MIDlet":"")+"{"+bodies[k]+"}";
            Files.write(file.toPath(),src.getBytes(StandardCharsets.UTF_8));args.add(file.getPath());
        }
        assertEquals(0,ToolProvider.getSystemJavaCompiler().run(null,null,null,args.toArray(new String[0])));
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        try(JarOutputStream jar=new JarOutputStream(b)){
            for(String file:new String[]{"TestGame.class","Board.class"}){
                jar.putNextEntry(new JarEntry(file));Files.copy(new File(d,file).toPath(),jar);
            }
            jar.putNextEntry(new JarEntry("s.png"));
            DataOutputStream image=new DataOutputStream(jar);
            for(int word:new int[]{0x89504e47,0x0d0a1a0a,13,0x49484452,16,8})image.writeInt(word);
        }
        PocketVM vm=new PocketVM(new Profile());
        vm.start(new ByteArrayInputStream(b.toByteArray()),"jar","TestGame",true,"");
        JavaCheckpoint state=new JavaCheckpoint(new byte[0]);
        vm.pointer(JavaCheckpoint.PRESS,9,21);state.add(JavaCheckpoint.PRESS,9,21);
        assertTrue(vm.drawing.toString(),vm.drawing.contains("region 0 9 21 8 8 8 0 0 s.png"));
        vm.pointer(JavaCheckpoint.DRAG,4,18);state.add(JavaCheckpoint.DRAG,4,18);
        vm.pointer(JavaCheckpoint.RELEASE,4,18);state.add(JavaCheckpoint.RELEASE,4,18);
        assertTrue(vm.drawing.contains("region 0 4 18 8 8 8 0 0 s.png"));
        JavaCheckpoint saved=JavaCheckpoint.decode(state.encode(vm));
        vm.key(-4,true);assertTrue(vm.drawing.contains("region 0 32 10 8 8 8 0 0 s.png"));
        PocketVM resumed=new PocketVM(new Profile());
        resumed.start(new ByteArrayInputStream(b.toByteArray()),"jar","TestGame",true,"");
        saved.replay(resumed);
        assertTrue(resumed.drawing.contains("region 0 4 18 8 8 8 0 0 s.png"));
    }
    @Test public void mmapiOnlyUsesBoundedLocalMedia()throws Exception{
        PocketVM vm=new PocketVM(new Profile());
        String player=JavaGame.PLAYER,manager=JavaGame.MEDIA+"Manager";
        for(String name:new String[]{"song.mid","sound.wav"}){
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            DataOutputStream header=new DataOutputStream(out);
            if(name.endsWith(".mid")){header.writeInt(0x4d546864);header.writeInt(6);}
            else{header.writeInt(0x52494646);header.writeInt(64);header.writeInt(0x57415645);}
            header.write(new byte[32]);
            vm.game.register(name,out.toByteArray());
            PocketVM.Obj stream=vm.game.resource("/"+name,"",false);
            PocketVM.Obj p=(PocketVM.Obj)vm.builtin(manager,"createPlayer","",null,new Object[]{stream,"audio"});
            vm.builtin(player,"setLoopCount","",p,new Object[]{-1});vm.builtin(player,"start","",p,new Object[]{});
            assertTrue(vm.audio.get(vm.audio.size()-1).endsWith(" -1 "+name));
            vm.builtin(player,"stop","",p,new Object[]{});assertTrue(vm.audio.get(vm.audio.size()-1).endsWith(" 0 "+name));
        }
        assertThrows(IllegalArgumentException.class,()->vm.builtin(manager,"createPlayer","",null,new Object[]{"https://example.invalid/a.wav"}));
    }
}
