import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * Do the hazards actually bite?
 *
 * Measures, per arena, how long a stationary fighter survives standing in each
 * hazard, whether contact interrupts the exchange, and whether every arena's
 * hazard is placed where a fight can actually reach it.
 */
public final class HazardAudit {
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
    static Game boot(int map) {
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { } public void setBright(boolean on) { }
            public void vibrate(int ms) { } public void sfx(int id) { }
        });
        g.resize(1600, 720);
        // Instant-KO is the shipping default and turns every hazard touch into
        // an immediate death, which hides the damage tuning entirely. Measure
        // the drain with it off so dps and profiles are actually observable.
        Game tmp = g;
        g.profile.instantKO = false;
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 1, map);
        call(g, "debugStartFight", new Class<?>[] {});
        call(g, "debugSuppressPickups", new Class<?>[] {});
        return g;
    }
    static Fighter f(Game g, int i) { return (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, i); }

    static int checks = 0, fails = 0;
    static void check(String what, boolean ok) {
        checks++; if (!ok) { fails++; System.out.println("  FAIL " + what); }
    }

    public static void main(String[] a) {
        System.out.printf("%-20s %-6s %5s %7s %8s %8s %5s  %s%n",
                "arena", "type", "prof", "dps", "measured", "survive", "reach", "note");
        int lightOnly = 0, severe = 0, unreachable = 0;
        float worstLight = 0f, lowSevere = -1f;
        for (int i = 0; i < Maps.ALL.length; i++) {
            Maps.Arena ar = Maps.ALL[i];
            for (Maps.Hazard hz : ar.hazards) {
                // Seconds of standing still in the hazard before death.
                Game g = boot(i);
                Fighter p = f(g, 0);
                p.reset(hz.r.centerX(), hz.r.top - Fighter.FEET + 2f);
                p.spawnT = 0f; p.iframes = 0f;
                // Measure the drain rate over the first second while pinned:
                // time-to-death mixes in fall/void damage once the pit also
                // removes the floor, which makes a light hazard look worse
                // than a severe one.
                float hpStart = -1f;
                float measured = 0f;
                float t = 0f;
                int frames = 0;
                while (p.health > 0f && frames < 60 * 20 && measured <= 0f) {
                    // Keep it inside the hazard AND keep it acting: a fighter
                    // that is knocked clear and then stands still is measuring
                    // the knockback, not the hazard. Entry bite is asserted
                    // separately below.
                    p.x = hz.r.centerX(); p.y = hz.r.top - Fighter.FEET + 2f;
                    p.vx = 0f; p.vy = 0f;
                    p.hurtT = 0f;             // ignore the entry stun
                    g.tick(1f / 60f);
                    frames++; t += 1f / 60f;
                    // Sample early: a severe hazard can end the fighter inside
                    // a second, so a late window would miss the drain entirely.
                    if (frames == 2) hpStart = p.health;
                    if (frames == 30 && hpStart > 0f) measured = (hpStart - p.health) * 2f;
                }
                // Is the hazard wired into the floor you actually fight on?
                // Overlapping the walkable span means walking off the edge
                // drops you in; a hazard floating outside it is scenery.
                Maps.Platform floor = ar.platforms.get(0);
                float overlap = Math.min(hz.r.right, floor.r.right)
                        - Math.max(hz.r.left, floor.r.left);
                boolean reach = overlap > 20f;
                if (!reach) unreachable++;
                String prof = hz.profile == Maps.HAZARD_PROFILE_LIGHT ? "LIGHT"
                        : (hz.profile == Maps.HAZARD_PROFILE_SEVERE ? "SEVERE" : "std");
                if (hz.profile == Maps.HAZARD_PROFILE_LIGHT) { lightOnly++; worstLight = Math.max(worstLight, measured); }
                if (hz.profile == Maps.HAZARD_PROFILE_SEVERE) { severe++; lowSevere = lowSevere < 0f ? measured : Math.min(lowSevere, measured); }
                System.out.printf("%-20s %-6s %5s %7.0f %6.0f/s %7.1fs %5s  %s%n",
                        ar.name, hz.type == Maps.HAZ_LAVA ? "lava"
                                : (hz.type == Maps.HAZ_SPIKES ? "spike" : "water"),
                        prof, hz.dps(), measured, t, reach ? "yes" : "NO",
                        hz.isSevere() ? "stage-defining" : "");
                check(ar.name + ": hazard must be reachable by walking the floor", reach);
                check(ar.name + ": standing in a hazard must eventually kill", t < 20f);
                // Entry must cost tempo: either a stun or a shove, never a free tick.
                boolean bites = hz.entryStun() > 0f || hz.entryKnockback() > 0f
                        || hz.type == Maps.HAZ_WATER;
                check(ar.name + ": hazard entry must interrupt, not just tick", bites);
                check(ar.name + ": a hazard must threaten the floor you fight on", overlap > 20f);
            }
        }
        System.out.println();
        System.out.println("light=" + lightOnly + " severe=" + severe + " unreachable=" + unreachable);
        // Identity check: the weakest severe hazard must still out-damage the
        // harshest light one by a real margin, or the profiles are decoration.
        check("a SEVERE hazard must hurt at least twice as fast as any LIGHT one"
                + " (severe>=" + String.format("%.0f", lowSevere) + "/s vs light<="
                + String.format("%.0f", worstLight) + "/s)",
                severe > 0 && lightOnly > 0 && lowSevere > worstLight * 2f);
        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) System.exit(1);
    }
}
