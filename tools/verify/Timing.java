import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * Does the simulation actually behave the same at different frame rates?
 *
 * The game advertises a fixed 60 Hz simulation, and its physics is driven by
 * whatever dt the surface hands it, clamped at 0.05 s. A phone that drops to
 * 30 fps, or a 120 Hz panel, must not change the outcome of a seeded match; if
 * it does, damage, jump height or knockback is being integrated per frame
 * rather than per second.
 */
public final class Timing {
    static int checks = 0, fails = 0;
    static void check(String n, boolean ok, String d) {
        checks++;
        if (!ok) { fails++; System.out.println("FAIL " + n + (d.isEmpty() ? "" : "  [" + d + "]")); }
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
    static Fighter f(Game g, int i) { return (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, i); }

    static Game boot(int mode, int map, long seed) {
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        });
        g.resize(1600, 720);
        call(g, "debugSeed", new Class<?>[] { long.class }, seed);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, mode, map);
        call(g, "debugSuppressPickups", new Class<?>[] {});
        return g;
    }

    /** Runs exactly `seconds` of simulated time at a given step. */
    static void run(Game g, float step, float seconds) {
        int n = Math.round(seconds / step);
        for (int i = 0; i < n; i++) g.tick(step);
    }

    public static void main(String[] args) {
        float[] rates = { 1f / 30f, 1f / 60f, 1f / 120f, 1f / 144f };

        // ---- 1. jump apex must not depend on the step size ----
        float[] apex = new float[rates.length];
        float[] landTime = new float[rates.length];
        for (int r = 0; r < rates.length; r++) {
            Game g = boot(0, 0, 5);
            call(g, "debugStartFight", new Class<?>[] {});
            Fighter p = f(g, 0);
            p.spawnT = 0f;
            p.onGround = true;
            p.jump();
            float best = p.y;
            int frames = 0;
            for (int i = 0; i < Math.round(2.0f / rates[r]); i++) {
                g.tick(rates[r]);
                frames++;
                if (p.y < best) best = p.y;
                if (p.onGround && i > 3) { landTime[r] = frames * rates[r]; break; }
            }
            apex[r] = best;
        }
        System.out.print("jump apex by frame rate:");
        for (int r = 0; r < rates.length; r++) System.out.printf("  %dfps %.1f", Math.round(1f / rates[r]), apex[r]);
        System.out.println();
        float minApex = Math.min(Math.min(apex[0], apex[1]), Math.min(apex[2], apex[3]));
        float maxApex = Math.max(Math.max(apex[0], apex[1]), Math.max(apex[2], apex[3]));
        check("jump apex is frame-rate independent (< 12 px spread)", maxApex - minApex < 12f,
                String.format("spread %.1f px", maxApex - minApex));

        System.out.print("air time by frame rate:");
        for (int r = 0; r < rates.length; r++) System.out.printf("  %dfps %.2fs", Math.round(1f / rates[r]), landTime[r]);
        System.out.println();

        // ---- 2. a scripted duel lands the same damage at every rate ----
        double[] dmg = new double[rates.length];
        for (int r = 0; r < rates.length; r++) {
            Game g = boot(0, 0, 42);
            call(g, "debugStartFight", new Class<?>[] {});
            Fighter p = f(g, 0);
            Fighter c = f(g, 1);
            c.cpu = false;
            p.spawnT = c.spawnT = 0f;
            p.maxHealth = p.health = 100000f;
            c.maxHealth = c.health = 100000f;
            p.reset(700, Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET);
            c.reset(760, Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET);
            p.giveWeapon(Weapons.SWORD);
            float hp0 = c.health;
            for (int i = 0; i < Math.round(6f / rates[r]); i++) {
                // hold the stick at the opponent, exactly as a player would
                p.input(1f, 0f, 0f, false, true, false);
                g.tick(rates[r]);
            }
            dmg[r] = hp0 - c.health;
        }
        System.out.print("sword damage in 6 s:");
        for (int r = 0; r < rates.length; r++) System.out.printf("  %dfps %.1f", Math.round(1f / rates[r]), dmg[r]);
        System.out.println();
        double dmin = Math.min(Math.min(dmg[0], dmg[1]), Math.min(dmg[2], dmg[3]));
        double dmax = Math.max(Math.max(dmg[0], dmg[1]), Math.max(dmg[2], dmg[3]));
        check("damage per second is frame-rate independent (< 15 % spread)",
                dmin > 0 && (dmax - dmin) / dmax < 0.15,
                String.format("%.1f .. %.1f (%.0f%%)", dmin, dmax, 100 * (dmax - dmin) / Math.max(1, dmax)));

        // ---- 2b. clock drift with NO combat at all (isolates hit-stop) ----
        float[] idle = new float[rates.length];
        for (int r = 0; r < rates.length; r++) {
            Game g = boot(0, 0, 3);
            call(g, "debugStartFight", new Class<?>[] {});
            Fighter p = f(g, 0), c = f(g, 1);
            c.cpu = false;
            p.reset(200, Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET);
            c.reset(1900, Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET);
            p.spawnT = c.spawnT = 0f;
            run(g, rates[r], 10f);
            idle[r] = fieldFloat(g, "roundClock");
        }
        System.out.print("idle round clock after 10 s:");
        for (int r = 0; r < rates.length; r++) System.out.printf("  %dfps %.2f", Math.round(1f / rates[r]), idle[r]);
        System.out.println();

        // ---- 3. the round clock must advance in wall time, not frames ----
        // Fighters are made effectively immortal so the round cannot end early
        // and park on the result screen, which would stop the simulation.
        float[] round = new float[rates.length];
        for (int r = 0; r < rates.length; r++) {
            Game g = boot(0, 0, 3);
            call(g, "debugStartFight", new Class<?>[] {});
            Fighter p = f(g, 0), c = f(g, 1);
            p.maxHealth = p.health = 100000f;
            c.maxHealth = c.health = 100000f;
            run(g, rates[r], 10f);
            round[r] = fieldFloat(g, "roundClock");
            check("combat did not end the round early at " + Math.round(1f / rates[r]) + " fps",
                    (Integer) invoke(g, "debugPhase", new Class<?>[] {}) == 1,
                    "phase=" + invoke(g, "debugPhase", new Class<?>[] {}));
        }
        System.out.print("round clock after 10 s:");
        for (int r = 0; r < rates.length; r++) System.out.printf("  %dfps %.1f", Math.round(1f / rates[r]), round[r]);
        System.out.println();
        float cmin = Math.min(Math.min(round[0], round[1]), Math.min(round[2], round[3]));
        float cmax = Math.max(Math.max(round[0], round[1]), Math.max(round[2], round[3]));
        check("round clock tracks wall time (< 0.6 s spread)", cmax - cmin < 0.6f,
                String.format("%.1f .. %.1f", cmin, cmax));

        // ---- 4. extreme steps must not explode the simulation ----
        for (float step : new float[] { 0.05f, 0.2f, 1.0f }) {
            Game g = boot(0, 0, 9);
            call(g, "debugStartFight", new Class<?>[] {});
            boolean ok = true;
            for (int i = 0; i < 400; i++) {
                g.tick(step);
                for (int k = 0; k < 2; k++) {
                    Fighter x = f(g, k);
                    if (Float.isNaN(x.x) || Float.isNaN(x.y) || Float.isInfinite(x.y)) ok = false;
                }
            }
            check("a " + step + " s step does not destabilise the sim", ok, "NaN in fighter state");
        }

        System.out.println("checks=" + checks + " failures=" + fails);
    }

    static float fieldFloat(Game g, String name) {
        try {
            Field f = Game.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.getFloat(g);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
}
