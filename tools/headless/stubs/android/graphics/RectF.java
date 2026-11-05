package android.graphics;

public class RectF {

    public static int ALLOCATED;

    public float left;
    public float top;
    public float right;
    public float bottom;

    public RectF() {
        ALLOCATED++;
    }

    public RectF(float l, float t, float r, float b) {
        ALLOCATED++;
        set(l, t, r, b);
    }

    public RectF(RectF src) {
        ALLOCATED++;
        set(src.left, src.top, src.right, src.bottom);
    }

    public void set(float l, float t, float r, float b) {
        left = l;
        top = t;
        right = r;
        bottom = b;
    }

    public void set(RectF src) {
        set(src.left, src.top, src.right, src.bottom);
    }

    /** Same semantics as Android: positive values shrink, negative grow. */
    public void inset(float dx, float dy) {
        left += dx;
        top += dy;
        right -= dx;
        bottom -= dy;
    }

    public void setEmpty() {
        set(0f, 0f, 0f, 0f);
    }

    public float width() { return right - left; }
    public float height() { return bottom - top; }
    public float centerX() { return (left + right) * 0.5f; }
    public float centerY() { return (top + bottom) * 0.5f; }
    public boolean isEmpty() { return left >= right || top >= bottom; }
    public boolean contains(float x, float y) { return x >= left && x < right && y >= top && y < bottom; }
    public void offset(float dx, float dy) { left += dx; top += dy; right += dx; bottom += dy; }
}
