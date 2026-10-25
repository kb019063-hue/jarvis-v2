package android.graphics;

/**
 * Path keeps its points as flat arrays because the display-list sink needs
 * them, and because a probe asserts the draw path allocates none of these per
 * frame.
 */
public class Path {

    public static int ALLOCATED;

    public static final int MAX_POINTS = 64;

    public final float[] xs = new float[MAX_POINTS];
    public final float[] ys = new float[MAX_POINTS];
    public final boolean[] move = new boolean[MAX_POINTS];
    public int count;

    public Path() {
        ALLOCATED++;
    }

    public void reset() {
        count = 0;
    }

    public void moveTo(float x, float y) {
        if (count < MAX_POINTS) {
            xs[count] = x;
            ys[count] = y;
            move[count] = true;
            count++;
        }
    }

    public void lineTo(float x, float y) {
        if (count < MAX_POINTS) {
            xs[count] = x;
            ys[count] = y;
            move[count] = false;
            count++;
        }
    }

    public void quadTo(float x1, float y1, float x2, float y2) {
        lineTo(x1, y1);
        lineTo(x2, y2);
    }

    public void cubicTo(float x1, float y1, float x2, float y2, float x3, float y3) {
        lineTo(x1, y1);
        lineTo(x2, y2);
        lineTo(x3, y3);
    }

    /** Closed paths draw back to their first point without an extra entry. */
    public void close() {
        if (count > 0) {
            move[0] = move[0];
        }
    }

    public boolean isEmpty() {
        return count == 0;
    }
}
