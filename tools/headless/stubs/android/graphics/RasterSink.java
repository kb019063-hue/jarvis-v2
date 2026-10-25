package android.graphics;

/**
 * Receives every Canvas call. With no sink installed the stubs are silent
 * no-ops, which is what lets the whole game be drawn in a plain JVM.
 *
 * tools/verify/raster/RasterDump implements this and writes a text display
 * list; tools/verify/render_menu.py turns that into PNGs.
 */
public interface RasterSink {
    int save();
    void restore();
    void translate(float dx, float dy);
    void scale(float sx, float sy);
    void rotate(float deg);
    void rect(float l, float t, float r, float b, int color, float stroke, boolean isStroke);
    void roundRect(float l, float t, float r, float b, float rad, int color, float stroke, boolean isStroke);
    void oval(float l, float t, float r, float b, int color, float stroke, boolean isStroke);
    void line(float x1, float y1, float x2, float y2, int color, float width, boolean roundCap);
    void fill(float l, float t, float r, float b, int top, int bottom);
    void path(float[] xs, float[] ys, boolean[] move, int count, int color, float stroke, boolean isStroke);
    void arc(float l, float t, float r, float b, float start, float sweep, boolean pie, int color, float stroke, boolean isStroke);
    void text(String s, float x, float y, int color, float size, boolean bold, Paint.Align align);
    Object image();
}
