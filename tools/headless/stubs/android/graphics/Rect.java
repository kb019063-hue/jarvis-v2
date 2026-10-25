package android.graphics;

public class Rect {
    public static int ALLOCATED;

    public int left;
    public int top;
    public int right;
    public int bottom;

    public Rect() {
        ALLOCATED++;
    }

    public Rect(int l, int t, int r, int b) {
        ALLOCATED++;
        set(l, t, r, b);
    }

    public void set(int l, int t, int r, int b) {
        left = l;
        top = t;
        right = r;
        bottom = b;
    }

    public int width() { return right - left; }
    public int height() { return bottom - top; }
    public int centerX() { return (left + right) / 2; }
    public int centerY() { return (top + bottom) / 2; }
}
