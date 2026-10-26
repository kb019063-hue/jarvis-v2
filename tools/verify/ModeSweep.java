import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;
import java.util.Random;

/**
 * Long-run seeded sweep for the five newer modes that Soak does not cover.
 * Checks termination, state finiteness and bounded transient lists.
 */
public final class ModeSweep {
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

    static int i(Game g, String n) {
        return (Integer) invoke(g, n, new Class<?>[] {});
    }

    static Fighter f(Game g, int n) {
        return (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, n);
    }

    static boolean finite(float v) {
        return !Float.isNaN(v) && !Float.isInfinite(v);
    }

    static Game newGame() {
        Game.Host host = new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        };
        Game g = new Game(new Context(), host);
        g.resize(1600, 720);
        return g;
    }

    static void run(String label, int mode, int map, long seed) {
        Game g = newGame();
        Random r = new Random(seed * 131L + mode);
        Throwable crash = null;
        int frames = 0, maxShots = 0, maxPickups = 0;
        boolean ended = false;
        try {
            call(g, "debugSeed", new Class<?>[] { long.class }, seed);
            call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, mode, map);
            call(g, "debugSuppressPickups", new Class<?>[] {});
            call(g, "debugSetRoundClock", new Class<?>[] { float.class }, 20f);
            call(g, "debugStartFight", new Class<?>[] {});
            float scale = 720f / 540f;
            for (; frames < 60 * 150; frames++) {
                if (frames % 37 == 0) g.pointerDown(1, (60 + r.nextFloat() * 520) * scale,
                        (380 + r.nextFloat() * 150) * scale);
                if (frames % 37 == 12) g.pointerMove(1, (60 + r.nextFloat() * 520) * scale,
                        (380 + r.nextFloat() * 150) * scale);
                if (frames % 37 == 24) g.pointerUp(1, (60 + r.nextFloat() * 520) * scale,
                        (380 + r.nextFloat() * 150) * scale);
                g.tick(1f / 60f);
                maxShots = Math.max(maxShots, i(g, "debugShotCount"));
                maxPickups = Math.max(maxPickups, i(g, "debugPickupCount"));
                if (i(g, "debugScreen") == 6) {
                    ended = true;
                    break;
                }
            }
        } catch (Throwable t) {
            crash = t;
        }
        String detail = "frames=" + frames + " shots=" + maxShots + " pickups=" + maxPickups;
        check(label + " seed " + seed + " terminates cleanly", crash == null && ended,
                crash == null ? detail : detail + " crash=" + crash);
        if (crash == null) {
            boolean stateOk = true;
            int count = i(g, "debugActiveFighterCount");
            for (int k = 0; k < count; k++) {
                Fighter ft = f(g, k);
                if (!finite(ft.x) || !finite(ft.y) || !finite(ft.vx) || !finite(ft.vy)
                        || !finite(ft.health)) {
                    stateOk = false;
                    break;
                }
            }
            check(label + " seed " + seed + " finite fighters", stateOk, "count=" + count);
            check(label + " seed " + seed + " bounded transients",
                    maxShots <= 400 && maxPickups <= 80, "shots=" + maxShots + " pickups=" + maxPickups);
        }
    }

    public static void main(String[] args) {
        String[] names = { "party", "koout", "crown", "bombtag", "gungame" };
        int[] modes = { 6, 7, 8, 9, 10 };
        long[] seeds = { 1L, 7L, 42L };
        for (int m = 0; m < modes.length; m++) {
            for (long seed : seeds) {
                run(names[m], modes[m], (int) (seed % Maps.ALL.length), seed);
            }
        }
        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) System.exit(1);
    }
}
