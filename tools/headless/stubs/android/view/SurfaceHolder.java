package android.view;

import android.graphics.Canvas;

public interface SurfaceHolder {

    interface Callback {
        void surfaceCreated(SurfaceHolder holder);
        void surfaceChanged(SurfaceHolder holder, int format, int width, int height);
        void surfaceDestroyed(SurfaceHolder holder);
    }

    android.view.Surface getSurface();

    Canvas lockCanvas();
    default Canvas lockHardwareCanvas() { return lockCanvas(); }
    void unlockCanvasAndPost(Canvas canvas);
    void addCallback(Callback callback);
    void setFixedSize(int width, int height);
    void setSizeFromLayout();
    int getSurfaceWidth();
    int getSurfaceHeight();
}
