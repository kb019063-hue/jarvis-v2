package com.arena.duelist;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

/** Thin drawing helper over Canvas. All calls use world/virtual units. */
public final class Painter {

    public Canvas c;
    /** Scratch rect reused by every oval: this is a per-frame draw path. */
    private final RectF ovalRect = new RectF();
    public final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    public final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    public final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    /**
     * Built once. Typeface.create() returns a new object rather than a cached
     * one, so configure() used to allocate a Typeface on every drawn frame.
     * The allocation probes only count Path/RectF/Paint/gradients, so that
     * per-frame garbage was invisible to them.
     */
    private static final Typeface BOLD_TEXT =
            Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD);
    private int alphaScale = 255;

    private static final int GRAD_CACHE_SIZE = 24;
    private final int[] gradKeyX = new int[GRAD_CACHE_SIZE];
    private final int[] gradKeyY = new int[GRAD_CACHE_SIZE];
    private final int[] gradKeyH = new int[GRAD_CACHE_SIZE];
    private final int[] gradKeyTop = new int[GRAD_CACHE_SIZE];
    private final int[] gradKeyBot = new int[GRAD_CACHE_SIZE];
    private final LinearGradient[] gradShaders = new LinearGradient[GRAD_CACHE_SIZE];
    private int gradCount;
    private int gradNext;

    public Painter(Canvas c) {
        this.c = c;
        configure();
    }

    private void configure() {
        p.setAntiAlias(true);
        p.setStyle(Paint.Style.FILL);
        line.setAntiAlias(true);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        text.setAntiAlias(true);
        text.setTypeface(BOLD_TEXT);
        text.setColor(0xFFFFFFFF);
    }

    private int tint(int color) {
        if (alphaScale >= 255) {
            return color;
        }
        int a = (((color >>> 24) * alphaScale) + 127) / 255;
        return (a << 24) | (color & 0x00FFFFFF);
    }

    /**
     * Points this painter at a new frame's canvas and restores exactly the
     * state a freshly constructed Painter would have. Draw used to allocate a
     * new Painter (and three Paints) every frame; this is the reset that makes
     * reuse safe. Note it is not {@link #reset()}, which only clears alpha and
     * shaders and is called in the middle of a frame.
     */
    public void beginFrame(Canvas c) {
        this.c = c;
        alphaScale = 255;
        p.reset();
        line.reset();
        text.reset();
        configure();
    }

    public int color(int argb) {
        return argb;
    }

    public void fill(int color) {
        p.setShader(null);
        p.setColor(tint(color));
    }

    public void fillShader(Shader s) {
        p.setShader(s);
    }

    public int currentAlpha() {
        return alphaScale;
    }

    public int applyAlpha(int color) {
        return tint(color);
    }

    public void alpha(int alpha) {
        alphaScale = Math.max(0, Math.min(255, alpha));
        p.setAlpha(alphaScale);
        line.setAlpha(alphaScale);
    }

    public void reset() {
        alphaScale = 255;
        p.setAlpha(255);
        line.setAlpha(255);
        p.setShader(null);
    }

    public void rect(RectF r, int color) {
        p.setShader(null);
        p.setColor(tint(color));
        c.drawRect(r, p);
    }

    public void rect(float x, float y, float w, float h, int color) {
        p.setShader(null);
        p.setColor(tint(color));
        c.drawRect(x, y, x + w, y + h, p);
    }

    public void rrect(float x, float y, float w, float h, float rad, int color) {
        p.setShader(null);
        p.setColor(tint(color));
        c.drawRoundRect(x, y, x + w, y + h, rad, rad, p);
    }

    public void rrectStroke(float x, float y, float w, float h, float rad, float width, int color) {
        line.setColor(tint(color));
        line.setStrokeWidth(width);
        c.drawRoundRect(x, y, x + w, y + h, rad, rad, line);
    }

    public void oval(float cx, float cy, float rx, float ry, int color) {
        p.setShader(null);
        p.setColor(tint(color));
        ovalRect.set(cx - rx, cy - ry, cx + rx, cy + ry);
        c.drawOval(ovalRect, p);
    }

    public void circle(float x, float y, float r, int color) {
        p.setShader(null);
        p.setColor(tint(color));
        c.drawCircle(x, y, r, p);
    }

    public void stroke(float x1, float y1, float x2, float y2, float w, int color) {
        line.setColor(tint(color));
        line.setStrokeWidth(w);
        c.drawLine(x1, y1, x2, y2, line);
    }

    public void dot(float x, float y, float r, int color) {
        line.setColor(tint(color));
        line.setStrokeWidth(r * 2);
        line.setStrokeCap(Paint.Cap.ROUND);
        c.drawPoint(x, y, line);
    }

    public void path(Path path, int color) {
        p.setShader(null);
        p.setColor(tint(color));
        c.drawPath(path, p);
    }

    public float textSize;

    public void size(float s) {
        text.setTextSize(s);
        textSize = s;
    }

    public void align(Paint.Align a) {
        text.setTextAlign(a);
    }

    public void text(String s, float x, float y, int color) {
        text.setShader(null);
        text.setColor(tint(color));
        c.drawText(s, x, y, text);
    }

    /** Allocation-free variant for reusable {@link TextBuf} labels. */
    public void text(CharSequence s, float x, float y, int color) {
        text.setShader(null);
        text.setColor(tint(color));
        c.drawText(s, 0, s.length(), x, y, text);
    }

    public void textCenter(String s, float cx, float y, int color) {
        text.setShader(null);
        text.setColor(tint(color));
        text.setTextAlign(Paint.Align.CENTER);
        c.drawText(s, cx, y, text);
        text.setTextAlign(Paint.Align.LEFT);
    }

    /** Allocation-free centred variant for reusable {@link TextBuf} labels. */
    public void textCenter(CharSequence s, float cx, float y, int color) {
        text.setShader(null);
        text.setColor(tint(color));
        text.setTextAlign(Paint.Align.CENTER);
        c.drawText(s, 0, s.length(), cx, y, text);
        text.setTextAlign(Paint.Align.LEFT);
    }

    public void textShadowCenter(String s, float cx, float y, int color, float shadow) {
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(tint(0x99000000));
        c.drawText(s, cx + shadow, y + shadow, text);
        text.setColor(tint(color));
        c.drawText(s, cx, y, text);
        text.setTextAlign(Paint.Align.LEFT);
    }

    /** Allocation-free shadowed/centred variant for reusable {@link TextBuf} labels. */
    public void textShadowCenter(CharSequence s, float cx, float y, int color, float shadow) {
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(tint(0x99000000));
        c.drawText(s, 0, s.length(), cx + shadow, y + shadow, text);
        text.setColor(tint(color));
        c.drawText(s, 0, s.length(), cx, y, text);
        text.setTextAlign(Paint.Align.LEFT);
    }

    public void textShadow(String s, float x, float y, int color, float shadow) {
        text.setColor(tint(0x99000000));
        c.drawText(s, x + shadow, y + shadow, text);
        text.setColor(tint(color));
        c.drawText(s, x, y, text);
    }

    /** Allocation-free shadowed variant for reusable {@link TextBuf} labels. */
    public void textShadow(CharSequence s, float x, float y, int color, float shadow) {
        text.setColor(tint(0x99000000));
        c.drawText(s, 0, s.length(), x + shadow, y + shadow, text);
        text.setColor(tint(color));
        c.drawText(s, 0, s.length(), x, y, text);
    }

    /** Measures a reusable label without turning it into a String. */
    public float measureText(TextBuf b) {
        return text.measureText(b.array(), 0, b.length());
    }

    /** Measures any label, preferring the char[] path for TextBuf. */
    public float measureText(CharSequence s) {
        if (s instanceof TextBuf) {
            return text.measureText(((TextBuf) s).array(), 0, s.length());
        }
        return text.measureText(s, 0, s.length());
    }

    public void gradient(float x, float y, float w, float h, int top, int bottom) {
        int tc = tint(top);
        int bc = tint(bottom);
        int ky = Math.round(y * 4f);
        int kh = Math.round(h * 4f);
        LinearGradient shader = null;
        for (int i = 0; i < gradCount; i++) {
            if (gradKeyY[i] == ky && gradKeyH[i] == kh
                    && gradKeyTop[i] == tc && gradKeyBot[i] == bc) {
                shader = gradShaders[i];
                break;
            }
        }
        if (shader == null) {
            shader = new LinearGradient(0f, y, 0f, y + h, tc, bc, Shader.TileMode.CLAMP);
            int slot = gradCount < GRAD_CACHE_SIZE ? gradCount++ : gradNext;
            gradNext = (slot + 1) % GRAD_CACHE_SIZE;
            gradKeyX[slot] = 0;
            gradKeyY[slot] = ky;
            gradKeyH[slot] = kh;
            gradKeyTop[slot] = tc;
            gradKeyBot[slot] = bc;
            gradShaders[slot] = shader;
        }
        p.setColor(0xFFFFFFFF);
        p.setShader(shader);
        c.drawRect(x, y, x + w, y + h, p);
        p.setShader(null);
    }

    public static int withAlpha(int color, int a) {
        return (color & 0x00FFFFFF) | ((a & 0xFF) << 24);
    }

    public static int mix(int a, int b, float t) {
        int ar = Color.red(a), ag = Color.green(a), ab = Color.blue(a);
        int br = Color.red(b), bg = Color.green(b), bb = Color.blue(b);
        int r = (int) (ar + (br - ar) * t);
        int g = (int) (ag + (bg - ag) * t);
        int bl = (int) (ab + (bb - ab) * t);
        return Color.rgb(clamp(r), clamp(g), clamp(bl));
    }

    public static int clamp(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }

    /**
     * Allocation-free HSV conversion. Particles.confetti() used to allocate a
     * three-float array for each of 120 pieces through Color.HSVToColor().
     * This mirrors Android's HSV sector formula without the temporary object.
     */
    public static int hsv(float hue, float saturation, float value) {
        float h = ((hue % 360f) + 360f) % 360f / 60f;
        float s = Math.max(0f, Math.min(1f, saturation));
        float v = Math.max(0f, Math.min(1f, value));
        int sector = (int) Math.floor(h);
        float f = h - sector;
        float p = v * (1f - s);
        float q = v * (1f - s * f);
        float t = v * (1f - s * (1f - f));
        float r, g, b;
        switch (sector % 6) {
            case 0: r = v; g = t; b = p; break;
            case 1: r = q; g = v; b = p; break;
            case 2: r = p; g = v; b = t; break;
            case 3: r = p; g = q; b = v; break;
            case 4: r = t; g = p; b = v; break;
            default: r = v; g = p; b = q; break;
        }
        return Color.argb(255, (int) (r * 255f), (int) (g * 255f), (int) (b * 255f));
    }
}
