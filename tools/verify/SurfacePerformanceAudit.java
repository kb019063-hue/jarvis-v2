import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RasterSink;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.SurfaceHolder;
import com.arena.duelist.*;

/**
 * Structural checks for the v0.4.1 low-resolution Surface path. These prove
 * sizing, transforms, fallback, touch and the cheaper effect choices; they do
 * NOT time Android's compositor or establish a phone frame rate.
 */
public final class SurfacePerformanceAudit {
    static int checks, failures;
    static final Class<?>[] NONE = new Class<?>[0];

    static void check(String name, boolean ok, String detail) {
        checks++;
        if (!ok) failures++;
        System.out.println((ok ? "PASS " : "FAIL ") + name
                + (detail.isEmpty() ? "" : "  [" + detail + "]"));
    }

    static boolean near(float a, float b) { return Math.abs(a - b) < 0.001f; }

    static final class SizedCanvas extends Canvas {
        final int width, height;
        int bitmapBlits, scales;
        float firstScaleX, firstScaleY;
        SizedCanvas(int width, int height) { this.width = width; this.height = height; }
        @Override public int getWidth() { return width; }
        @Override public int getHeight() { return height; }
        @Override public void scale(float sx, float sy) {
            if (scales++ == 0) { firstScaleX = sx; firstScaleY = sy; }
            super.scale(sx, sy);
        }
        @Override public void drawBitmap(Bitmap bitmap, Rect src, RectF dst, Paint paint) {
            bitmapBlits++;
            super.drawBitmap(bitmap, src, dst, paint);
        }
    }

    static void surfaceDraw(Game g, Canvas c) {
        QualityAudit.call(g, "drawToSurface", new Class<?>[]{Canvas.class}, c);
    }

    /** Records full-screen flash and the first world rotation, not timing. */
    static final class EffectsSink implements RasterSink {
        final float viewW, viewH;
        float firstRotation = Float.NaN;
        int fullFlashes, localBlooms;
        EffectsSink(float viewW, float viewH) { this.viewW = viewW; this.viewH = viewH; }
        public int save() { return 1; }
        public void restore() { }
        public void translate(float dx, float dy) { }
        public void scale(float sx, float sy) { }
        public void rotate(float d) { if (Float.isNaN(firstRotation)) firstRotation = d; }
        public void rect(float l, float t, float r, float b, int c, float sw, boolean s) {
            if (!s && c == 0x2DFFFFFF && near(l, 0f) && near(t, 0f)
                    && near(r, viewW) && near(b, viewH)) fullFlashes++;
        }
        public void roundRect(float l, float t, float r, float b, float rad, int c, float sw, boolean s) { }
        public void oval(float l, float t, float r, float b, int c, float sw, boolean s) {
            if (!s && c == 0x2DFFFFFF && near(r - l, 120f) && near(b - t, 120f)) localBlooms++;
        }
        public void line(float x1, float y1, float x2, float y2, int c, float w, boolean rc) { }
        public void fill(float l, float t, float r, float b, int top, int bot) { }
        public void path(float[] xs, float[] ys, boolean[] mv, int n, int c, float sw, boolean s) { }
        public void arc(float l, float t, float r, float b, float st, float swp, boolean pie, int c, float sw, boolean s) { }
        public void text(String s, float x, float y, int c, float size, boolean bold, Paint.Align a) { }
        public Object image() { return null; }
    }

    static EffectsSink captureEffects(Game g, int width, int height) {
        EffectsSink sink = new EffectsSink(2280f / 2f, 540f);
        Canvas.SINK = sink;
        try { surfaceDraw(g, new SizedCanvas(width, height)); }
        finally { Canvas.SINK = null; }
        return sink;
    }

    public static void main(String[] args) {
        // Native-sized, pending-resize and requested-size buffers all cover the
        // whole view. Only the pending/unsupported case needs a software blit.
        {
            Game g = QualityAudit.inMatch(2280, 1080);
            g.profile.quality = Profile.QUALITY_PERFORMANCE;
            SizedCanvas pending = new SizedCanvas(2280, 1080);
            surfaceDraw(g, pending);
            Object fallback = QualityAudit.field(g, "offscreenBitmap");
            check("pending/ignored Surface resize uses the established bitmap fallback",
                    pending.bitmapBlits == 1 && fallback != null, "blits=" + pending.bitmapBlits);
            SizedCanvas stillPending = new SizedCanvas(1505, 713);
            surfaceDraw(g, stillPending);
            check("fallback scales correctly into an intermediate Surface",
                    stillPending.bitmapBlits == 1 && near(stillPending.firstScaleX, 1505f / 2280f)
                            && near(stillPending.firstScaleY, 713f / 1080f)
                            && QualityAudit.field(g, "offscreenBitmap") == fallback, "");
            SizedCanvas direct = new SizedCanvas(1254, 594);
            surfaceDraw(g, direct);
            check("requested-size Surface draws directly with no full-screen CPU blit",
                    direct.bitmapBlits == 0 && QualityAudit.field(g, "offscreenBitmap") == null, "");
            check("direct Surface applies the actual buffer/view transform",
                    near(direct.firstScaleX, 1254f / 2280f)
                            && near(direct.firstScaleY, 594f / 1080f), "");
            g.profile.quality = Profile.QUALITY_HIGH;
            SizedCanvas beforeGrowth = new SizedCanvas(1254, 594);
            surfaceDraw(g, beforeGrowth);
            SizedCanvas grown = new SizedCanvas(2280, 1080);
            surfaceDraw(g, grown);
            check("HIGH remains drawable before and after the Surface grows",
                    beforeGrowth.bitmapBlits == 0 && grown.bitmapBlits == 0
                            && near(grown.firstScaleX, 1f) && near(grown.firstScaleY, 1f), "");
        }

        // If an OEM ignores fixed sizing and the fallback cannot allocate,
        // do not provoke another OOM on every subsequent frame.
        {
            Game g = QualityAudit.inMatch(2280, 1080);
            g.profile.quality = Profile.QUALITY_PERFORMANCE;
            int before = Bitmap.CREATE_ATTEMPTS;
            Bitmap.FAIL_CREATION = true;
            SizedCanvas first = new SizedCanvas(2280, 1080);
            SizedCanvas second = new SizedCanvas(2280, 1080);
            try {
                surfaceDraw(g, first);
                surfaceDraw(g, second);
            } finally {
                Bitmap.FAIL_CREATION = false;
            }
            check("failed fallback allocation is not retried every frame",
                    Bitmap.CREATE_ATTEMPTS == before + 1 && first.bitmapBlits == 0
                            && second.bitmapBlits == 0 && QualityAudit.field(g, "offscreenBitmap") == null, "");
            g.resize(2000, 1000);
            SizedCanvas resized = new SizedCanvas(2000, 1000);
            surfaceDraw(g, resized);
            check("view resize permits a fresh fallback allocation",
                    Bitmap.CREATE_ATTEMPTS == before + 2 && resized.bitmapBlits == 1, "");
        }

        // This verifies both the registered hitboxes and an actual physical-
        // view-pixel tap after the direct, scaled draw on several aspect ratios.
        {
            int[][] sizes = { {2280,1080}, {1600,720}, {800,480}, {720,720}, {640,360} };
            boolean hitboxes = true, taps = true, transforms = true, noBlits = true;
            for (int[] size : sizes) {
                int w = size[0], h = size[1];
                Game g = QualityAudit.boot(w, h);
                QualityAudit.call(g, "act", new Class<?>[]{int.class}, 5); // Settings
                g.profile.quality = Profile.QUALITY_HIGH;
                surfaceDraw(g, new SizedCanvas(w, h));
                String high = QualityAudit.hitboxes(g);
                g.profile.quality = Profile.QUALITY_PERFORMANCE;
                float rs = ((Number) QualityAudit.invoke(g, "surfaceRenderScale", NONE)).floatValue();
                int bw = Math.round(w * rs), bh = Math.round(h * rs);
                SizedCanvas low = new SizedCanvas(bw, bh);
                surfaceDraw(g, low);
                hitboxes &= high.equals(QualityAudit.hitboxes(g));
                transforms &= near(low.firstScaleX, bw / (float) w) && near(low.firstScaleY, bh / (float) h);
                noBlits &= low.bitmapBlits == 0 && QualityAudit.field(g, "offscreenBitmap") == null;
                float[] p = QualityAudit.centerOf(g, 930); // COMBAT FEEL
                if (p == null) { taps = false; continue; }
                float pixelsPerUnit = h / 540f;
                g.pointerDown(17, p[0] * pixelsPerUnit, p[1] * pixelsPerUnit);
                g.pointerUp(17, p[0] * pixelsPerUnit, p[1] * pixelsPerUnit);
                taps &= (Boolean) QualityAudit.field(g, "feelOpen");
            }
            check("direct scaling preserves settings hitboxes at five sizes", hitboxes, "");
            check("touch uses physical view coordinates after Surface scaling", taps, "");
            check("all direct Surface transforms use actual rounded buffer sizes", transforms, "");
            check("small-screen readability floor also uses direct rendering", noBlits, "");
        }

        // Surface callbacks report buffer size; only view-size changes may
        // resize the logical game or reset its camera and offscreen resources.
        {
            GameView v = new GameView(new Context());
            v.layout(0, 0, 2280, 1080);
            Game g = v.game();
            SurfaceHolder holder = v.getHolder();
            g.profile.quality = Profile.QUALITY_PERFORMANCE;
            QualityAudit.call(v, "updateSurfaceSize", NONE);
            check("PERFORMANCE requests a 1254x594 buffer for a 2280x1080 view",
                    holder.getSurfaceWidth() == 1254 && holder.getSurfaceHeight() == 594,
                    holder.getSurfaceWidth() + "x" + holder.getSurfaceHeight());
            g.draw(new Canvas());
            Object original = QualityAudit.field(g, "offscreenBitmap");
            v.surfaceChanged(holder, 1, 1254, 594);
            check("buffer-only callback retains full view coordinates and camera resources",
                    near(((Number) QualityAudit.field(g, "w")).floatValue(), 2280f)
                            && near(((Number) QualityAudit.field(g, "h")).floatValue(), 1080f)
                            && QualityAudit.field(g, "offscreenBitmap") == original, "");
            v.layout(0, 0, 1800, 900);
            check("view resize updates both viewport and fixed buffer",
                    near(((Number) QualityAudit.field(g, "w")).floatValue(), 1800f)
                            && near(((Number) QualityAudit.field(g, "h")).floatValue(), 900f)
                            && holder.getSurfaceWidth() == 990 && holder.getSurfaceHeight() == 495, "");
            v.surfaceDestroyed(holder);
            v.surfaceCreated(holder);
            check("surface recreation reapplies the requested size",
                    holder.getSurfaceWidth() == 990 && holder.getSurfaceHeight() == 495, "");
            g.profile.quality = Profile.QUALITY_HIGH;
            QualityAudit.call(v, "updateSurfaceSize", NONE);
            check("HIGH restores the view-sized buffer", holder.getSurfaceWidth() == 1800
                    && holder.getSurfaceHeight() == 900, "");
        }

        // Force the exact same hit in both tiers. The new lean path preserves
        // contact feedback but avoids full-screen alpha and world rotation.
        {
            Game high = QualityAudit.inMatch(2280, 1080);
            Game lean = QualityAudit.inMatch(2280, 1080);
            high.profile.quality = Profile.QUALITY_HIGH;
            lean.profile.quality = Profile.QUALITY_PERFORMANCE;
            for (Game g : new Game[]{high, lean}) {
                g.feel.flash = 0.5f;
                g.feel.koFlash = 0f;
                g.feel.tilt = 1.234f;
                g.feel.hitTier = 2;
                g.feel.sparkX = 700f;
                g.feel.sparkY = 300f;
            }
            EffectsSink hi = captureEffects(high, 2280, 1080);
            EffectsSink lo = captureEffects(lean, 1254, 594);
            check("HIGH retains the original full-screen impact flash and tilt",
                    hi.fullFlashes == 1 && near(hi.firstRotation, 1.234f),
                    "flash=" + hi.fullFlashes + " rotation=" + hi.firstRotation);
            check("lean tier replaces full-screen blending with a local impact bloom",
                    lo.fullFlashes == 0 && lo.localBlooms == 1,
                    "full=" + lo.fullFlashes + " bloom=" + lo.localBlooms);
            check("lean tier avoids rotating the entire world during an impact",
                    !near(lo.firstRotation, 1.234f), "first rotation=" + lo.firstRotation);
            check("lean rendering does not alter the impact state or realism setting",
                    near(lean.feel.tilt, 1.234f) && near(lean.feel.flash, 0.5f)
                            && lean.feel.realism && lean.feel.readAttacks, "");
        }

        System.out.println("checks=" + checks + " failures=" + failures);
        if (failures > 0) System.exit(1);
    }
}
