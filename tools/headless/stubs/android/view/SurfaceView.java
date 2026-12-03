package android.view;

import android.content.Context;

public class SurfaceView extends View {

    private final Holder holder = new Holder();

    public SurfaceView(Context context) {
        super(context);
    }

    public SurfaceHolder getHolder() {
        return holder;
    }

    /** A holder with no backing surface: lockCanvas always returns null. */
    private final class Holder implements SurfaceHolder {
        private final Surface surface = new Surface();
        private int width = -1, height = -1;

        public Surface getSurface() { return surface; }

        public android.graphics.Canvas lockCanvas() { return null; }
        public android.graphics.Canvas lockHardwareCanvas() { return null; }
        public void unlockCanvasAndPost(android.graphics.Canvas canvas) { }
        public void addCallback(Callback callback) { }
        public void setFixedSize(int w, int h) { width = w; height = h; }
        public void setSizeFromLayout() { width = height = -1; }
        public int getSurfaceWidth() { return width < 0 ? getWidth() : width; }
        public int getSurfaceHeight() { return height < 0 ? getHeight() : height; }
    }
}
