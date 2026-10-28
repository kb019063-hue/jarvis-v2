package android.graphics;

/**
 * A Canvas that records instead of painting.
 *
 * With SINK null every call is a no-op and the game runs on a plain JVM. With
 * a sink installed (tools/verify/raster/RasterDump) every call is written out
 * as a display list, so the exact draw code the phone runs can be rasterised
 * on a machine with no Android and no AWT.
 */
public class Canvas {

    public static RasterSink SINK;

    /** The surface size the headless run is pretending to have. */
    public static int WIDTH = 1600;
    public static int HEIGHT = 720;

    private Bitmap target;

    public Canvas() {
    }

    public Canvas(Object bitmap) {
        if (bitmap instanceof Bitmap) target = (Bitmap) bitmap;
    }

    public int save() {
        return SINK == null ? 1 : SINK.save();
    }

    public void restore() {
        if (SINK != null) {
            SINK.restore();
        }
    }

    public void restoreToCount(int count) {
        restore();
    }

    public void translate(float dx, float dy) {
        if (SINK != null) {
            SINK.translate(dx, dy);
        }
    }

    public void scale(float sx, float sy) {
        if (SINK != null) {
            SINK.scale(sx, sy);
        }
    }

    public void rotate(float degrees) {
        if (SINK != null) {
            SINK.rotate(degrees);
        }
    }

    public void clipRect(float l, float t, float r, float b) {
    }

    public int getWidth() { return target == null ? WIDTH : target.getWidth(); }

    public int getHeight() { return target == null ? HEIGHT : target.getHeight(); }

    public void drawRect(RectF rect, Paint paint) {
        drawRect(rect.left, rect.top, rect.right, rect.bottom, paint);
    }

    public void drawRect(float l, float t, float r, float b, Paint paint) {
        if (SINK == null || paint == null) {
            return;
        }
        if (paint.getShader() instanceof LinearGradient) {
            LinearGradient g = (LinearGradient) paint.getShader();
            SINK.fill(l, t, r, b, g.startColor, g.endColor);
            return;
        }
        SINK.rect(l, t, r, b, paint.effectiveColor(), paint.getStrokeWidth(), paint.isStroke());
    }

    public void drawRoundRect(float l, float t, float r, float b, float rx, float ry, Paint paint) {
        if (SINK != null && paint != null) {
            SINK.roundRect(l, t, r, b, rx, paint.effectiveColor(), paint.getStrokeWidth(),
                    paint.isStroke());
        }
    }

    public void drawRoundRect(RectF rect, float rx, float ry, Paint paint) {
        drawRoundRect(rect.left, rect.top, rect.right, rect.bottom, rx, ry, paint);
    }

    public void drawOval(RectF rect, Paint paint) {
        drawOval(rect.left, rect.top, rect.right, rect.bottom, paint);
    }

    public void drawOval(float l, float t, float r, float b, Paint paint) {
        if (SINK != null && paint != null) {
            SINK.oval(l, t, r, b, paint.effectiveColor(), paint.getStrokeWidth(), paint.isStroke());
        }
    }

    public void drawCircle(float cx, float cy, float radius, Paint paint) {
        if (SINK != null && paint != null) {
            SINK.oval(cx - radius, cy - radius, cx + radius, cy + radius,
                    paint.effectiveColor(), paint.getStrokeWidth(), paint.isStroke());
        }
    }

    public void drawLine(float x1, float y1, float x2, float y2, Paint paint) {
        if (SINK != null && paint != null) {
            SINK.line(x1, y1, x2, y2, paint.effectiveColor(), paint.getStrokeWidth(),
                    paint.getStrokeCap() == Paint.Cap.ROUND);
        }
    }

    public void drawPoint(float x, float y, Paint paint) {
        if (SINK != null && paint != null) {
            float r = Math.max(0.5f, paint.getStrokeWidth() * 0.5f);
            SINK.oval(x - r, y - r, x + r, y + r, paint.effectiveColor(), 0f, false);
        }
    }

    public void drawPath(Path path, Paint paint) {
        if (SINK != null && paint != null && path != null && path.count > 0) {
            float[] xs = new float[path.count];
            float[] ys = new float[path.count];
            boolean[] move = new boolean[path.count];
            System.arraycopy(path.xs, 0, xs, 0, path.count);
            System.arraycopy(path.ys, 0, ys, 0, path.count);
            System.arraycopy(path.move, 0, move, 0, path.count);
            SINK.path(xs, ys, move, path.count, paint.effectiveColor(),
                    paint.getStrokeWidth(), paint.isStroke());
        }
    }

    /**
     * Android's drawArc takes degrees and a useCenter flag. The renderer wants
     * an explicit pie switch, so the flag is passed straight through.
     */
    public void drawArc(float l, float t, float r, float b, float startAngle, float sweepAngle,
                        boolean useCenter, Paint paint) {
        if (SINK != null && paint != null) {
            SINK.arc(l, t, r, b, startAngle, sweepAngle, useCenter, paint.effectiveColor(),
                    paint.getStrokeWidth(), paint.isStroke());
        }
    }

    public void drawArc(RectF oval, float startAngle, float sweepAngle, boolean useCenter, Paint paint) {
        drawArc(oval.left, oval.top, oval.right, oval.bottom, startAngle, sweepAngle, useCenter, paint);
    }

    public void drawText(String text, float x, float y, Paint paint) {
        if (SINK != null && paint != null && text != null && text.length() > 0) {
            SINK.text(text, x, y, paint.effectiveColor(), paint.getTextSize(), paint.isBold(),
                    paint.getTextAlign());
        }
    }

    /**
     * Android copies a generic CharSequence into a thread-local char[] before
     * rasterising. With SINK null (the normal headless case) that is a no-op,
     * so reusable TextBuf labels stay allocation-free here too.
     */
    public void drawText(CharSequence seq, int start, int end, float x, float y, Paint paint) {
        if (SINK != null && paint != null && seq != null && end > start) {
            SINK.text(seq.subSequence(start, end).toString(), x, y, paint.effectiveColor(),
                    paint.getTextSize(), paint.isBold(), paint.getTextAlign());
        }
    }

    public void drawBitmap(Bitmap bitmap, float left, float top, Paint paint) {
    }

    /** Scaled blit used by the adaptive render-scale path; headless has no pixels. */
    public void drawBitmap(Bitmap bitmap, Rect src, RectF dst, Paint paint) {
    }

    public void drawColor(int color) {
    }
}
