import javax.microedition.lcdui.*;
import javax.microedition.midlet.MIDlet;
import javax.microedition.rms.RecordStore;

public final class Orbit extends MIDlet {
    public void startApp(){Display.getDisplay(this).setCurrent(new Board());}
    public void pauseApp(){}
    public void destroyApp(boolean unconditional){}
}
final class Board extends Canvas {
    int x=1,y=2,points;
    Board(){
        try{
            RecordStore r=RecordStore.openRecordStore("orbit",true);
            if(r.getNumRecords()>0){
                byte[] data=r.getRecord(1);
                x=data[0];y=data[1];points=data[2]&255;
            }
            r.closeRecordStore();
        }catch(Exception ignored){}
    }
    protected void keyPressed(int code){
        if(code==-1||code=='2')y=(y+4)%5;
        if(code==-2||code=='8')y=(y+1)%5;
        if(code==-3||code=='4')x=(x+4)%5;
        if(code==-4||code=='6')x=(x+1)%5;
        if(code==-5||code=='5'){points=0;x=1;y=2;}
        if(x==(points*3+2)%5&&y==(points+2)%5)points=(points+1)&255;
        try{
            RecordStore r=RecordStore.openRecordStore("orbit",true);
            byte[] data={(byte)x,(byte)y,(byte)points};
            if(r.getNumRecords()==0)r.addRecord(data,0,3);
            else r.setRecord(1,data,0,3);
            r.closeRecordStore();
        }catch(Exception ignored){}
        repaint();
    }
    protected void paint(Graphics g){
        int w=getWidth(),h=getHeight(),s=Math.min(w-20,h-62)/5;
        int left=(w-s*5)/2,top=(h-s*5)/2;
        g.setColor(0x101f39);g.fillRect(0,0,w,h);
        g.setColor(0xffffff);g.drawString("ОРБИТА    "+points,w/2,8,17);
        g.setColor(0x274368);
        for(int i=0;i<25;i++)g.fillRect(left+i%5*s+1,top+i/5*s+1,s-2,s-2);
        g.setColor(0xffbf54);g.fillRect(left+((points*3+2)%5)*s+s/3,top+((points+2)%5)*s+s/3,s/3,s/3);
        g.setColor(0x55edc8);g.fillRect(left+x*s+4,top+y*s+4,s-8,s-8);
        g.setColor(0xc5d5ed);g.drawString("5   ·   сначала",w/2,h-25,17);
    }
}
