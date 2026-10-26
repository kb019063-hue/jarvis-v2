package android.view;

public class Window {

    public static final int FLAG_KEEP_SCREEN_ON = 0x00000080;

    private final WindowManager.LayoutParams params = new WindowManager.LayoutParams();
    private int flags;

    public void addFlags(int flags) { this.flags |= flags; }
    public void clearFlags(int flags) { this.flags &= ~flags; }
    public int getFlags() { return flags; }
    public void setStatusBarColor(int color) { }
    public void setNavigationBarColor(int color) { }
    public View getDecorView() { return new View(null); }
    public WindowManager.LayoutParams getAttributes() { return params; }
    public void setAttributes(WindowManager.LayoutParams lp) { }
    public void setFlags(int flags, int mask) { }
}
