package android.view;

/** Pointer events as the game receives them: id, x and y only. */
public class MotionEvent {

    public static final int ACTION_DOWN = 0;
    public static final int ACTION_UP = 1;
    public static final int ACTION_MOVE = 2;
    public static final int ACTION_CANCEL = 3;
    public static final int ACTION_POINTER_DOWN = 5;
    public static final int ACTION_POINTER_UP = 6;

    private final int action;
    private final int pointerCount;
    private final int[] ids;
    private final float[] xs;
    private final float[] ys;

    public MotionEvent(int action, int[] ids, float[] xs, float[] ys) {
        this.action = action;
        this.ids = ids;
        this.xs = xs;
        this.ys = ys;
        this.pointerCount = ids.length;
    }

    /** Index of the pointer that went down or up. */
    public int getActionIndex() {
        return 0;
    }

    public int getActionMasked() {
        return action;
    }

    public int getAction() {
        return action;
    }

    public int getPointerCount() {
        return pointerCount;
    }

    public int getPointerId(int index) {
        return ids[index];
    }

    public float getX(int index) {
        return xs[index];
    }

    public float getY(int index) {
        return ys[index];
    }

    public int findPointerIndex(int id) {
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] == id) {
                return i;
            }
        }
        return -1;
    }
}
