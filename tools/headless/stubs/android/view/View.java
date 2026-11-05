package android.view;

import android.content.Context;

public class View {

    public static final int SYSTEM_UI_FLAG_LAYOUT_STABLE = 0x00000100;
    public static final int SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN = 0x00000400;
    public static final int SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION = 0x00000200;
    public static final int SYSTEM_UI_FLAG_HIDE_NAVIGATION = 0x00000002;
    public static final int SYSTEM_UI_FLAG_FULLSCREEN = 0x00000004;
    public static final int SYSTEM_UI_FLAG_IMMERSIVE_STICKY = 0x00001000;
    public static final int INVISIBLE = 4;
    public static final int VISIBLE = 0;
    public static final int GONE = 8;

    protected final Context context;
    private boolean keepScreenOn;
    private int width, height;

    public View(Context context) {
        this.context = context;
    }

    public Context getContext() { return context; }
    public void setSystemUiVisibility(int flags) { }
    public void setKeepScreenOn(boolean on) { keepScreenOn = on; }
    public boolean isKeepScreenOn() { return keepScreenOn; }
    public void setVisibility(int visibility) { }
    public void requestLayout() { }
    public void invalidate() { }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public void layout(int left, int top, int right, int bottom) {
        int oldW = width, oldH = height;
        width = Math.max(0, right - left);
        height = Math.max(0, bottom - top);
        if (oldW != width || oldH != height) onSizeChanged(width, height, oldW, oldH);
    }
    protected void onSizeChanged(int w, int h, int oldW, int oldH) { }
    public void setBackgroundColor(int color) { }

    public void setFocusable(boolean focusable) { }
    public boolean isFocusable() { return false; }

    /** Message queue is a no-op headlessly: callbacks simply never fire. */
    public boolean post(Runnable r) { return true; }

    public boolean postDelayed(Runnable r, long delayMs) { return true; }

    public void removeCallbacks(Runnable r) { }

    public boolean onTouchEvent(MotionEvent event) { return false; }

    /** No window in a headless build: the cutout geometry is simply absent. */
    public WindowInsets getRootWindowInsets() { return null; }

    /** API 29; accepted and ignored. The game only uses it for OS gesture edges. */
    public void setSystemGestureExclusionRects(java.util.List<android.graphics.Rect> rects) { }
}
