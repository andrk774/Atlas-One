package javax.microedition.lcdui;
public class Display {
    public static native Display getDisplay(javax.microedition.midlet.MIDlet midlet);
    public native void setCurrent(Displayable displayable);
}
