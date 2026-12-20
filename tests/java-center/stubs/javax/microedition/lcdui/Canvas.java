package javax.microedition.lcdui;
public abstract class Canvas extends Displayable {
    public native void repaint();
    protected abstract void paint(Graphics graphics);
    protected void keyPressed(int key) {}
}
