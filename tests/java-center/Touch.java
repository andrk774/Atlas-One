import javax.microedition.lcdui.*;
import javax.microedition.midlet.MIDlet;
import javax.microedition.media.*;

public final class Touch extends MIDlet {
    public void startApp(){Display.getDisplay(this).setCurrent(new Keys());}
    public void pauseApp(){}
    public void destroyApp(boolean unconditional){}
}
final class Keys extends Canvas {
    private int note=-1;
    private Player sound;
    protected void pointerPressed(int x,int y){play(x*3/getWidth());}
    protected void pointerDragged(int x,int y){
        int key=x*3/getWidth();
        if(key!=note)play(key);
    }
    protected void keyPressed(int c){if(c>='1' && c<='3')play(c-'1');}
    private void play(int key){
        note=key;
        try{
            if(sound!=null)sound.close();
            String file=note==0?"/do.wav":note==1?"/mi.wav":"/sol.wav";
            sound=Manager.createPlayer(getClass().getResourceAsStream(file),"audio/x-wav");
            sound.start();
        }catch(Exception ignored){}
        repaint();
    }
    protected void paint(Graphics g){
        int w=getWidth(),h=getHeight();
        g.setColor(0x101c32);g.fillRect(0,0,w,h);
        g.setColor(0xe8f2ff);g.drawString("ТРИ НОТЫ",w/2,20,17);
        for(int i=0;i<3;i++){
            g.setColor(i==note?0x57ddbf:0xe8f2ff);
            g.fillRect(w*i/3+4,60,w/3-8,h-72);
            g.setColor(0x11233b);g.drawString(i==0?"До":i==1?"Ми":"Соль",w*(i*2+1)/6,h/2,17);
        }
    }
}
