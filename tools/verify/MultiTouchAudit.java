import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;
import java.util.Random;

/**
 * Four simultaneous pointers in a real 4-human Party match, with random
 * cancels and resizes. Fuzz now also uses four pointer IDs; this probe pins the
 * specific 4P layout and checks every active fighter, not just fighters 0/1.
 */
public final class MultiTouchAudit {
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
            Field f = o.getClass().getDeclaredField(n);
            f.setAccessible(true);
            return f.get(o);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static int i(Game g, String n) {
        return (Integer) invoke(g, n, new Class<?>[] {});
    }

    static Fighter f(Game g, int n) {
        return (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, n);
    }

    static boolean finite(float v) { return !Float.isNaN(v) && !Float.isInfinite(v); }

    static Game boot() {
        Game.Host host = new Game.Host() {
            public void announce(String text) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        };
        Game g = new Game(new Context(), host);
        g.resize(1600, 720);
        call(g, "debugSeed", new Class<?>[] { long.class }, 4242L);
        call(g, "debugConfigureParty", new Class<?>[] { int.class, int.class }, 0, 4);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 6, 0);
        call(g, "debugSuppressPickups", new Class<?>[] {});
        call(g, "debugStartFight", new Class<?>[] {});
        return g;
    }

    static int pointerOf(Object stick) {
        return (Integer) field(stick, "pointer");
    }

    public static void main(String[] args) throws Exception {
        Game g = boot();
        android.graphics.Canvas canvas = new android.graphics.Canvas();
        Method draw = Game.class.getMethod("draw", android.graphics.Canvas.class);
        Random r = new Random(90210L);
        int[] ids = { 11, 12, 13, 14 };
        float[] baseX = { 80f, 1120f, 80f, 1120f };
        float[] baseY = { 460f, 460f, 146f, 146f };
        float s = 720f / 540f;
        Throwable crash = null;
        int maxShots = 0;
        boolean[] held = new boolean[4];

        check("4P Party activates four fighters", i(g, "debugActiveFighterCount") == 4,
                "count=" + i(g, "debugActiveFighterCount"));
        check("Config B is disabled for 4P Party",
                !(Boolean) invoke(g, "debugConfigBActive", new Class<?>[] {}),
                "configB=" + invoke(g, "debugConfigBActive", new Class<?>[] {}));

        for (int frame = 0; frame < 60 * 90 && crash == null; frame++) {
            try {
                if (frame % 97 == 0) {
                    int width = new int[] { 800, 1280, 1600, 2400 }[r.nextInt(4)];
                    g.resize(width, 720);
                }
                for (int k = 0; k < 4; k++) {
                    float px = (baseX[k] + (r.nextFloat() - 0.5f) * 80f) * s;
                    float py = (baseY[k] + (r.nextFloat() - 0.5f) * 60f) * s;
                    if (!held[k] && r.nextFloat() < 0.10f) {
                        g.pointerDown(ids[k], px, py);
                        held[k] = true;
                    } else if (held[k] && r.nextFloat() < 0.06f) {
                        g.pointerUp(ids[k], px, py);
                        held[k] = false;
                    } else if (held[k]) {
                        g.pointerMove(ids[k], px, py);
                    }
                }
                if (frame % 211 == 210) {
                    g.pointerCancel();
                    held = new boolean[4];
                }
                g.tick(1f / 60f);
                draw.invoke(g, canvas);
                maxShots = Math.max(maxShots, i(g, "debugShotCount"));
                int n = i(g, "debugActiveFighterCount");
                for (int k = 0; k < n; k++) {
                    Fighter ft = f(g, k);
                    if (!finite(ft.x) || !finite(ft.y) || !finite(ft.vx) || !finite(ft.vy)
                            || !finite(ft.health)) {
                        throw new IllegalStateException("non-finite fighter " + k + " at frame " + frame);
                    }
                }
            } catch (Throwable t) {
                crash = t;
            }
        }

        check("four-pointer 4P soak completes without exceptions", crash == null,
                crash == null ? "maxShots=" + maxShots : "crash=" + crash);
        check("projectile list stays bounded", maxShots <= 400, "maxShots=" + maxShots);
        Object[] sticks = {
                field(g, "stickA"), field(g, "stickB"), field(g, "stickC"), field(g, "stickD")
        };
        boolean clean = true;
        for (Object stick : sticks) {
            if (pointerOf(stick) != -1) clean = false;
        }
        check("pointerCancel leaves no stale stick pointers", clean,
                "pointers=" + pointerOf(sticks[0]) + "," + pointerOf(sticks[1]) + ","
                        + pointerOf(sticks[2]) + "," + pointerOf(sticks[3]));

        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) System.exit(1);
    }
}
