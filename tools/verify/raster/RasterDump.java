package raster;

import android.graphics.Paint;
import android.graphics.RasterSink;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayDeque;

/**
 * Writes every Canvas call to a text display list instead of painting.
 *
 * android.jar has no java.awt and the only javac available cannot read the
 * JDK's own class files, so the rasteriser lives in Python
 * (tools/verify/render_menu.py). This class is the bridge: one line per call,
 * in the same coordinate space the game drew in.
 */
public final class RasterDump implements RasterSink {

    private final BufferedWriter out;
    private int depth;
    private final ArrayDeque<String> stack = new ArrayDeque<String>();

    public RasterDump(String path, int width, int height) throws IOException {
        out = new BufferedWriter(new FileWriter(path));
        out.write("SIZE " + width + " " + height + "\n");
    }

    private void w(String s) {
        try {
            out.write(s);
            out.write('\n');
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static String col(int argb) {
        return Integer.toHexString(argb);
    }

    public void close() {
        try {
            out.flush();
            out.close();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public int save() { w("SAVE"); return 1; }
    public void restore() { w("RESTORE"); }
    public void translate(float dx, float dy) { w("TRANSLATE " + dx + " " + dy); }
    public void scale(float sx, float sy) { w("SCALE " + sx + " " + sy); }
    public void rotate(float deg) { w("ROTATE " + deg); }

    public void rect(float l, float t, float r, float b, int color, float stroke, boolean isStroke) {
        w((isStroke ? "SRECT " : "RECT ") + l + " " + t + " " + r + " " + b + " " + stroke + " " + col(color));
    }

    public void roundRect(float l, float t, float r, float b, float rad, int color,
                          float stroke, boolean isStroke) {
        w((isStroke ? "SRRECT " : "RRECT ") + l + " " + t + " " + r + " " + b + " " + rad + " "
                + stroke + " " + col(color));
    }

    public void oval(float l, float t, float r, float b, int color, float stroke, boolean isStroke) {
        w((isStroke ? "SOVAL " : "OVAL ") + l + " " + t + " " + r + " " + b + " " + stroke + " " + col(color));
    }

    public void line(float x1, float y1, float x2, float y2, int color, float width, boolean roundCap) {
        w("LINE " + x1 + " " + y1 + " " + x2 + " " + y2 + " " + width + " " + (roundCap ? 1 : 0) + " " + col(color));
    }

    public void fill(float l, float t, float r, float b, int top, int bottom) {
        w("GRAD " + l + " " + t + " " + r + " " + b + " " + col(top) + " " + col(bottom));
    }

    public void path(float[] xs, float[] ys, boolean[] move, int count, int color,
                     float stroke, boolean isStroke) {
        StringBuilder sb = new StringBuilder();
        sb.append(isStroke ? "SPATH " : "PATH ");
        sb.append(count).append(' ').append(stroke).append(' ').append(col(color));
        for (int i = 0; i < count; i++) {
            sb.append(' ').append(xs[i]).append(' ').append(ys[i]).append(' ').append(move[i] ? 1 : 0);
        }
        w(sb.toString());
    }

    public void arc(float l, float t, float r, float b, float start, float sweep, boolean pie,
                    int color, float stroke, boolean isStroke) {
        w((isStroke ? "SARC " : "ARC ") + l + " " + t + " " + r + " " + b + " " + start + " " + sweep + " "
                + (pie ? 1 : 0) + " " + stroke + " " + col(color));
    }

    public void text(String s, float x, float y, int color, float size, boolean bold, Paint.Align align) {
        if (s == null || s.isEmpty()) return;
        int a = align == Paint.Align.CENTER ? 1 : (align == Paint.Align.RIGHT ? 2 : 0);
        w("TEXT " + size + " " + (bold ? 1 : 0) + " " + a + " " + col(color) + " " + x + " " + y
                + " " + esc(s));
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\n", " ");
    }

    public Object image() { return null; }
}
