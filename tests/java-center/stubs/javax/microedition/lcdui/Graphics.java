package javax.microedition.lcdui;
public class Graphics {
    public native void setColor(int rgb);
    public native void fillRect(int x,int y,int w,int h);
    public native void drawString(String text,int x,int y,int anchor);
}
