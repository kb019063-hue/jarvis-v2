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
    private static final class Holder implements SurfaceHolder {
        private final Surface surface = new Surface();

        public Surface getSurface() { return surface; }

        public android.graphics.Canvas lockCanvas() { return null; }
        public void unlockCanvasAndPost(android.graphics.Canvas canvas) { }
        public void addCallback(Callback callback) { }
        public int getSurfaceWidth() { return 0; }
        public int getSurfaceHeight() { return 0; }
    }
}
