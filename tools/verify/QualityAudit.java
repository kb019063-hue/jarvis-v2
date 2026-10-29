import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RasterSink;
import com.arena.duelist.*;
import java.lang.reflect.*;
import java.util.ArrayList;

/**
 * Regression probe for the v0.3.33 adaptive render-scale work.
 *
 * A real HUAWEI ANE-LX1 (Android 9, 2280x1080) recorded ~23 fps and 100%
 * dropped frames in v0.3.32. AUTO now walks the internal resolution down when
 * measured frame cost is over budget; fixed HIGH/BALANCED/PERFORMANCE modes
 * give the player the choice. This proves the maths, the fallback, the
 * offscreen path, and — most importantly — that pointer hitboxes are unchanged.
 */
public final class QualityAudit {
    static int checks, fails;

    static void check(String name, boolean ok, String detail) {
        checks++;
        if (!ok) fails++;
        System.out.println((ok ? "PASS " : "FAIL ") + name
                + (detail.isEmpty() ? "" : "  [" + detail + "]"));
    }

    static Object invoke(Object o, String n, Class<?>[] t, Object... a) {
        try {
            Method m = o.getClass().getDeclaredMethod(n, t);
            m.setAccessible(true);
            return m.invoke(o, a);
        } catch (InvocationTargetException e) {
            throw new RuntimeException(e.getCause());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static void call(Object o, String n, Class<?>[] t, Object... a) {
        invoke(o, n, t, a);
    }

    static Object field(Object o, String n) {
        try {
            Class<?> c = o.getClass();
            while (c != null) {
                try {
                    Field f = c.getDeclaredField(n);
                    f.setAccessible(true);
                    return f.get(o);
                } catch (NoSuchFieldException e) {
                    c = c.getSuperclass();
                }
            }
            throw new NoSuchFieldException(n);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static float fl(Object o, String n) {
        return ((Number) field(o, n)).floatValue();
    }

    static final class Host implements Game.Host {
        final ArrayList<String> marks = new ArrayList<String>();
        public void announce(String text) { }
        public void setBright(boolean on) { }
        public void vibrate(int ms) { }
        public void sfx(int id) { }
        @Override public void markDiagnostics(String e) { marks.add(e); }
    }

    static Game boot(int pw, int ph) {
        Game g = new Game(new Context(), new Host());
        g.resize(pw, ph);
        call(g, "debugSeed", new Class<?>[] { long.class }, 31L);
        return g;
    }

    static Game inMatch(int pw, int ph) {
        Game g = boot(pw, ph);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
        call(g, "debugSuppressPickups", new Class<?>[] {});
        call(g, "debugStartFight", new Class<?>[] {});
        return g;
    }

    static void switchArena(Game g, int idx) {
        try {
            Field i = Game.class.getDeclaredField("arenaIndex");
            i.setAccessible(true);
            i.setInt(g, idx);
            Field a = Game.class.getDeclaredField("arena");
            a.setAccessible(true);
            a.set(g, Maps.ALL[idx]);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static float scale(Game g) {
        return (Float) invoke(g, "effectiveRenderScale", new Class<?>[] {});
    }

    static boolean lowDetail(Game g) {
        return (Boolean) invoke(g, "lowDetail", new Class<?>[] {});
    }

    static void feed(Game g, int frames, long spentNs) {
        for (int i = 0; i < frames; i++) {
            call(g, "noteFrameTime", new Class<?>[] { long.class }, spentNs);
        }
    }

    /** Minimal display-list counter: transform ops are free, paint ops cost. */
    static final class CountSink implements RasterSink {
        int ops;
        public int save() { return 1; }
        public void restore() { }
        public void translate(float dx, float dy) { }
        public void scale(float sx, float sy) { }
        public void rotate(float d) { }
        public void rect(float l, float t, float r, float b, int c, float sw, boolean s) { ops++; }
        public void roundRect(float l, float t, float r, float b, float rad, int c, float sw, boolean s) { ops++; }
        public void oval(float l, float t, float r, float b, int c, float sw, boolean s) { ops++; }
        public void line(float x1, float y1, float x2, float y2, int c, float w, boolean rc) { ops++; }
        public void fill(float l, float t, float r, float b, int top, int bot) { ops++; }
        public void path(float[] xs, float[] ys, boolean[] mv, int n, int c, float sw, boolean s) { ops++; }
        public void arc(float l, float t, float r, float b, float st, float swp, boolean pie, int c, float sw, boolean s) { ops++; }
        public void text(String s, float x, float y, int c, float size, boolean bold, Paint.Align a) { ops++; }
        public Object image() { return null; }
    }

    static int countOps(Game g) {
        CountSink sink = new CountSink();
        Canvas.SINK = sink;
        try {
            g.draw(new Canvas());
        } finally {
            Canvas.SINK = null;
        }
        return sink.ops;
    }

    static int backdropOps(Game g) {
        CountSink sink = new CountSink();
        Canvas.SINK = sink;
        try {
            call(g, "drawBackdrop", new Class<?>[] { Painter.class }, new Painter(new Canvas()));
        } finally {
            Canvas.SINK = null;
        }
        return sink.ops;
    }

    /** Snapshot of every live hitbox, for comparing full-res vs scaled draws. */
    @SuppressWarnings("unchecked")
    static String hitboxes(Game g) {
        StringBuilder b = new StringBuilder();
        ArrayList<Object> btns = (ArrayList<Object>) field(g, "uiBtns");
        int n = (Integer) field(g, "uiBtnCount");
        for (int i = 0; i < n; i++) {
            Object btn = btns.get(i);
            android.graphics.RectF r = (android.graphics.RectF) field(btn, "r");
            b.append(field(btn, "action")).append(':')
                    .append(Math.round(r.left)).append(',').append(Math.round(r.top))
                    .append(',').append(Math.round(r.right)).append(',')
                    .append(Math.round(r.bottom)).append(';');
        }
        return b.toString();
    }

    /** Centre of the button carrying `action` on the last drawn screen. */
    @SuppressWarnings("unchecked")
    static float[] centerOf(Game g, int action) {
        ArrayList<Object> btns = (ArrayList<Object>) field(g, "uiBtns");
        int n = (Integer) field(g, "uiBtnCount");
        for (int i = 0; i < n; i++) {
            Object btn = btns.get(i);
            if (((Integer) field(btn, "action")) != action) continue;
            android.graphics.RectF r = (android.graphics.RectF) field(btn, "r");
            return new float[] { (r.left + r.right) * 0.5f, (r.top + r.bottom) * 0.5f };
        }
        return null;
    }

    public static void main(String[] args) {
        // 1. Defaults and fixed modes.
        {
            Game g = boot(2280, 1080);
            check("AUTO is the default quality", g.profile.quality == Profile.QUALITY_AUTO,
                    "quality=" + g.profile.quality);
            check("AUTO starts at full resolution", Math.abs(scale(g) - 1f) < 0.001f,
                    "scale=" + scale(g));
            check("full resolution does not enable low detail", !lowDetail(g), "");
            for (int q = 0; q < Profile.QUALITY_COUNT; q++) {
                g.profile.quality = q;
                float want = q == Profile.QUALITY_AUTO ? 1f : Profile.QUALITY_SCALES[q];
                check("quality " + Profile.QUALITY_NAMES[q] + " maps to its scale",
                        Math.abs(scale(g) - want) < 0.001f, "scale=" + scale(g));
            }
            g.profile.quality = Profile.QUALITY_PERFORMANCE;
            check("performance mode enables low detail", lowDetail(g), "");
        }

        // 2. AUTO reacts within 90 slow posted frames, but waits for sustained
        // fast combat before recovering. Menus must not undo a combat tier.
        {
            Game g = inMatch(2280, 1080);
            Host h = (Host) field(g, "host");
            feed(g, 30, 35_000_000L);
            check("30 slow frames move AUTO down one tier", Math.abs(scale(g) - 0.82f) < 0.001f,
                    "scale=" + scale(g));
            check("tier change is recorded for the device report",
                    h.marks.contains("quality_auto_82"), h.marks.toString());
            feed(g, 1, 1_000_000L);
            check("one fast frame cannot bounce the scale back",
                    Math.abs(scale(g) - 0.82f) < 0.001f, "scale=" + scale(g));
            feed(g, 29, 35_000_000L);
            check("sustained load moves promptly to the next tier",
                    Math.abs(scale(g) - 0.66f) < 0.001f, "scale=" + scale(g));
            feed(g, 30, 35_000_000L);
            check("90 slow frames reach the smallest tier",
                    Math.abs(scale(g) - 0.55f) < 0.001f, "scale=" + scale(g));
            check("bottom tier lowers the particle budget",
                    ((Integer) invoke(field(g, "fx"), "budget", new Class<?>[] {})) <= 96,
                    "budget=" + invoke(field(g, "fx"), "budget", new Class<?>[] {}));
            feed(g, 210, 6_000_000L);
            check("recovery requires eight fast windows", Math.abs(scale(g) - 0.55f) < 0.001f,
                    "scale=" + scale(g));
            feed(g, 30, 6_000_000L);
            check("sustained fast combat recovers one tier", Math.abs(scale(g) - 0.66f) < 0.001f,
                    "scale=" + scale(g));
            feed(g, 480, 6_000_000L);
            check("fast combat walks AUTO back to full resolution",
                    Math.abs(scale(g) - 1f) < 0.001f, "scale=" + scale(g));
            check("return to full resolution restores the particle budget",
                    ((Integer) invoke(field(g, "fx"), "budget", new Class<?>[] {})) == 384,
                    "budget=" + invoke(field(g, "fx"), "budget", new Class<?>[] {}));

            Game menu = boot(2280, 1080);
            feed(menu, 90, 35_000_000L);
            feed(menu, 900, 6_000_000L);
            check("cheap menus do not undo a combat quality tier",
                    Math.abs(scale(menu) - 0.55f) < 0.001f, "scale=" + scale(menu));
        }

        // 3. Fixed modes ignore measured frame cost entirely.
        {
            Game g = boot(2280, 1080);
            g.profile.quality = Profile.QUALITY_HIGH;
            feed(g, 900, 60_000_000L);
            check("HIGH never adapts", Math.abs(scale(g) - 1f) < 0.001f, "scale=" + scale(g));
            g.profile.quality = Profile.QUALITY_BALANCED;
            feed(g, 900, 60_000_000L);
            check("BALANCED never adapts", Math.abs(scale(g) - 0.82f) < 0.001f,
                    "scale=" + scale(g));
        }

        // 4. Low detail actually emits fewer Canvas paint operations.
        {
            Game hi = inMatch(2280, 1080);
            hi.profile.quality = Profile.QUALITY_HIGH;
            int full = countOps(hi);
            Game lo = inMatch(2280, 1080);
            lo.profile.quality = Profile.QUALITY_PERFORMANCE;
            int lite = countOps(lo);
            check("low-detail frame issues fewer draw calls", lite < full,
                    "full=" + full + " low=" + lite);
            check("low-detail still draws a real scene", lite > 40, "ops=" + lite);

            // Measure the backdrop itself, not the many unchanged fighters,
            // controls and platforms that also contribute to full-frame counts.
            Game cityHi = inMatch(2280, 1080);
            cityHi.profile.quality = Profile.QUALITY_HIGH;
            switchArena(cityHi, 1);
            int cityFull = backdropOps(cityHi);
            Game cityLo = inMatch(2280, 1080);
            cityLo.profile.quality = Profile.QUALITY_PERFORMANCE;
            switchArena(cityLo, 1);
            int cityLite = backdropOps(cityLo);
            check("low detail halves the city backdrop's draw operations",
                    cityLite < cityFull * 0.6f && cityFull <= 60,
                    "full=" + cityFull + " low=" + cityLite);
        }

        // 5. Offscreen target is sized from the surface and recreated on resize.
        {
            Game g = inMatch(2280, 1080);
            g.profile.quality = Profile.QUALITY_PERFORMANCE;
            g.draw(new Canvas());
            Object bmp = field(g, "offscreenBitmap");
            int w = (Integer) invoke(bmp, "getWidth", new Class<?>[] {});
            int hh = (Integer) invoke(bmp, "getHeight", new Class<?>[] {});
            check("offscreen fallback matches 0.55 x view",
                    w == Math.round(2280 * 0.55f) && hh == Math.round(1080 * 0.55f),
                    w + "x" + hh);
            Object first = field(g, "offscreenBitmap");
            g.resize(1280, 720);
            g.draw(new Canvas());
            Object second = field(g, "offscreenBitmap");
            check("resize recreates the offscreen target", first != second, "");
            int w2 = (Integer) invoke(second, "getWidth", new Class<?>[] {});
            check("new target matches the new view", w2 == Math.round(1280 * 0.55f),
                    "w=" + w2);
            g.draw(new Canvas());
            check("consecutive frames reuse the target (no per-frame allocation)",
                    field(g, "offscreenBitmap") == second, "");
        }

        // 6. The whole point of scaling inside Game: hit-testing is untouched.
        {
            int[][] sizes = { { 800, 480 }, { 1600, 720 }, { 2400, 1080 },
                    { 1024, 1024 }, { 720, 720 } };
            for (int[] s : sizes) {
                Game hi = boot(s[0], s[1]);
                hi.profile.quality = Profile.QUALITY_HIGH;
                call(hi, "act", new Class<?>[] { int.class }, 5); // A_SETTINGS
                hi.draw(new Canvas());
                String a = hitboxes(hi);
                Game lo = boot(s[0], s[1]);
                lo.profile.quality = Profile.QUALITY_PERFORMANCE;
                call(lo, "act", new Class<?>[] { int.class }, 5);
                lo.draw(new Canvas());
                String b = hitboxes(lo);
                check("hitboxes identical at " + s[0] + "x" + s[1], a.equals(b),
                        a.equals(b) ? "" : "differ");
                check("graphics button present at " + s[0] + "x" + s[1],
                        centerOf(lo, 272) != null,
                        centerOf(lo, 272) == null ? "A_QUALITY missing" : "found");
            }
        }

        // 7. The Settings control cycles all four modes and persists.
        {
            Game g = boot(1600, 720);
            call(g, "act", new Class<?>[] { int.class }, 5);
            float inv = 720f / 540f;
            int[] want = { Profile.QUALITY_HIGH, Profile.QUALITY_BALANCED,
                    Profile.QUALITY_PERFORMANCE, Profile.QUALITY_AUTO };
            boolean ok = true;
            for (int i = 0; i < want.length; i++) {
                g.draw(new Canvas());
                float[] c = centerOf(g, 272);
                if (c == null) { ok = false; break; }
                g.pointerDown(1, c[0] * inv, c[1] * inv);
                g.pointerUp(1, c[0] * inv, c[1] * inv);
                if (g.profile.quality != want[i]) {
                    ok = false;
                    System.out.println("  step " + i + " got " + g.profile.quality
                            + " wanted " + want[i]);
                }
            }
            check("graphics button cycles through all four modes", ok, "");
            g.profile.quality = Profile.QUALITY_BALANCED;
            g.profile.save();
            Profile reloaded = new Profile(new Context());
            check("quality survives a profile reload",
                    reloaded.quality == Profile.QUALITY_BALANCED,
                    "quality=" + reloaded.quality);
        }

        // 8. The readability floor protects small windows from tiny buffers.
        {
            int[] heights = { 320, 480, 720, 1080 };
            boolean readable = true;
            for (int height : heights) {
                Game g = boot(height * 2, height);
                g.profile.quality = Profile.QUALITY_PERFORMANCE;
                float pixels = scale(g) * height;
                if (pixels + 0.01f < Math.min(360f, height)) readable = false;
            }
            check("small screens retain at least 360 render pixels when possible", readable, "");
        }

        // 9. Clamped persisted ordinals (a corrupt pref must not crash draw()).
        {
            Game g = boot(1600, 720);
            g.profile.quality = 99;
            float s = scale(g);
            check("out-of-range quality falls back to a safe scale",
                    s > 0.5f && s <= 1.001f, "scale=" + s);
            g.draw(new Canvas());
            check("out-of-range quality still draws", true, "");
        }

        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) {
            System.exit(1);
        }
    }
}
