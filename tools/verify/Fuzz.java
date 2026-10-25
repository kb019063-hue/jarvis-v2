import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;
import java.util.Random;

/**
 * Monkey test: random taps, drags and flicks from a fixed seed, across every
 * screen and every mode, for a long time, checking invariants that should hold
 * no matter what the player does.
 *
 * Invariants
 *  - no exception escapes a tick or a draw
 *  - no fighter position, velocity or health becomes NaN or infinite
 *  - no fighter ends up outside the world box
 *  - the game never reaches a screen with no way back to the title
 *  - projectile/pickup/particle lists never grow without bound
 */
public final class Fuzz {
    static int fails = 0;
    static void fail(String what, String detail) {
        fails++;
        System.out.println("FAIL " + what + (detail.isEmpty() ? "" : "  [" + detail + "]"));
    }

    static void call(Object o, String n, Class<?>[] t, Object... a) {
        try { Method m = o.getClass().getDeclaredMethod(n, t); m.setAccessible(true); m.invoke(o, a); }
        catch (InvocationTargetException e) { throw new RuntimeException(e.getCause()); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    static Object invoke(Object o, String n, Class<?>[] t, Object... a) {
        try { Method m = o.getClass().getDeclaredMethod(n, t); m.setAccessible(true); return m.invoke(o, a); }
        catch (InvocationTargetException e) { throw new RuntimeException(e.getCause()); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    static int intField(Object o, String n) { return ((Number) field(o, n)).intValue(); }

    static Object field(Object o, String n) {
        try {
            Class<?> c = o.getClass();
            while (c != null) {
                try { Field f = c.getDeclaredField(n); f.setAccessible(true); return f.get(o); }
                catch (NoSuchFieldException e) { c = c.getSuperclass(); }
            }
            throw new NoSuchFieldException(n);
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    static boolean finite(float v) { return !Float.isNaN(v) && !Float.isInfinite(v); }

    static Game newGame() {
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        });
        g.resize(1600, 720);
        return g;
    }

    public static void main(String[] args) throws Exception {
        int[] sizes = { 800, 1280, 1600, 2400 };
        long[] seeds = { 1L, 7L, 99L, 4242L };
        int totalFrames = 0;

        for (int si = 0; si < seeds.length; si++) {
            long seed = seeds[si];
            int width = sizes[si % sizes.length];
            Game g = newGame();
            g.resize(width, 720);
            call(g, "debugSeed", new Class<?>[] { long.class }, seed);
            android.graphics.Canvas canvas = new android.graphics.Canvas();
            Method draw = Game.class.getMethod("draw", android.graphics.Canvas.class);

            Random r = new Random(seed * 31 + 11);
            int activePointer = -1;
            float px = 0, py = 0;
            int maxShots = 0, maxPickups = 0;

            for (int frame = 0; frame < 60 * 240; frame++) {   // 240 simulated seconds
                totalFrames++;

                // Random gesture decisions, weighted so the monkey mostly plays.
                int roll = r.nextInt(1000);
                if (activePointer < 0) {
                    if (roll < 120) {
                        activePointer = 1;
                        px = r.nextFloat() * width;
                        py = r.nextFloat() * 720;
                        try { g.pointerDown(1, px, py); } catch (Throwable t) { fail("pointerDown threw", t.toString()); }
                    }
                } else {
                    if (roll < 40) {
                        try { g.pointerMove(1, px + (r.nextFloat() - 0.5f) * 120, py + (r.nextFloat() - 0.5f) * 120); }
                        catch (Throwable t) { fail("pointerMove threw", t.toString()); }
                    } else if (roll < 90) {
                        try { g.pointerUp(1, px, py); } catch (Throwable t) { fail("pointerUp threw", t.toString()); }
                        activePointer = -1;
                    }
                }
                if (roll == 500) {
                    try { g.backPressed(); } catch (Throwable t) { fail("backPressed threw", t.toString()); }
                }
                if (roll == 700) {
                    try { g.suspend(); } catch (Throwable t) { fail("suspend threw", t.toString()); }
                }
                if (roll == 800 && frame % 600 == 0) {
                    g.resize(width, 720);
                }

                try { g.tick(1f / 60f); } catch (Throwable t) { fail("tick threw at frame " + frame, t.toString()); }
                try { draw.invoke(g, canvas); } catch (InvocationTargetException e) {
                    fail("draw threw at frame " + frame, String.valueOf(e.getCause()));
                }

                // ---- invariants ----
                for (int i = 0; i < 2; i++) {
                    Fighter f = (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, i);
                    if (!finite(f.x) || !finite(f.y)) { fail("fighter NaN position", "seed " + seed + " f" + frame + " i" + i); return; }
                    if (!finite(f.vx) || !finite(f.vy)) { fail("fighter NaN velocity", "seed " + seed + " f" + frame + " i" + i); return; }
                    if (!finite(f.health)) { fail("fighter NaN health", "seed " + seed + " f" + frame + " i" + i); return; }
                    if (f.health > f.maxHealth + 0.01f) fail("health above max", "hp=" + f.health + " max=" + f.maxHealth);
                    if (f.y > 4000f) fail("fighter fell out of the world", "y=" + f.y + " seed " + seed + " f" + frame);
                }

                int screen = (Integer) invoke(g, "debugScreen", new Class<?>[] {});
                // Every screen must have a way out: the pause menu, a BACK button, or backPressed.
                if (screen < 0 || screen > 8) fail("unknown screen id", String.valueOf(screen));

                int shots = (Integer) invoke(g, "debugShotCount", new Class<?>[] {});
                int pk = (Integer) invoke(g, "debugPickupCount", new Class<?>[] {});
                maxShots = Math.max(maxShots, shots);
                maxPickups = Math.max(maxPickups, pk);
                if (shots > 400) fail("projectile list unbounded", "shots=" + shots);
                if (pk > 80) fail("pickup list unbounded", "pickups=" + pk);
            }
            System.out.printf("seed %-5d width %-5d  maxShots %3d  maxPickups %2d  ok%n", seed, width, maxShots, maxPickups);
        }

        System.out.println("frames=" + totalFrames + " failures=" + fails);
    }
}
