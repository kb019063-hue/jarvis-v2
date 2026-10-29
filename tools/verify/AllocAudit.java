import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * Allocation-budget gate for real draw calls.
 *
 * Draw only instruments Path/RectF/Paint/LinearGradient. This probe uses the
 * JDK's per-thread allocation counter to catch the String/StringBuilder churn
 * that those counters cannot see. The budgets are deliberately generous for
 * JIT/JDK variance but far below the ~0.6-1.5 KB/frame the old HUD produced.
 */
public final class AllocAudit {
    static int checks, fails;
    static Object bean;
    static Method allocated;

    static void check(String name, boolean ok, String detail) {
        checks++;
        if (!ok) fails++;
        System.out.println((ok ? "PASS " : "FAIL ") + name
                + (detail.isEmpty() ? "" : "  [" + detail + "]"));
    }

    static long now() {
        try {
            return (Long) allocated.invoke(bean);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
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

    static void call(Object o, String n, Class<?>[] t, Object... a) {
        try {
            Method m = o.getClass().getDeclaredMethod(n, t);
            m.setAccessible(true);
            m.invoke(o, a);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static double measure(String label, Game g, android.graphics.Canvas c, int frames) {
        for (int i = 0; i < 500; i++) g.draw(c);   // warm up JIT
        long empty0 = now();
        for (int i = 0; i < frames; i++) { }
        long empty = now() - empty0;
        long start = now();
        for (int i = 0; i < frames; i++) g.draw(c);
        long used = now() - start - empty;
        double perFrame = (double) used / frames;
        System.out.printf("%-20s %8.1f bytes/frame  (%d frames)%n", label, perFrame, frames);
        return perFrame;
    }

    static void budget(String label, double perFrame, double maxBytes) {
        check(label + " stays inside the allocation budget", perFrame <= maxBytes,
                String.format("%.1f <= %.1f bytes/frame", perFrame, maxBytes));
    }

    public static void main(String[] args) throws Exception {
        Class<?> mf = Class.forName("java.lang.management.ManagementFactory");
        bean = mf.getMethod("getThreadMXBean").invoke(null);
        Class<?> mx = Class.forName("com.sun.management.ThreadMXBean");
        allocated = mx.getMethod("getCurrentThreadAllocatedBytes");
        Game g = newGame();
        android.graphics.Canvas c = new android.graphics.Canvas();
        double title = measure("title", g, c, 5000);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
        call(g, "debugStartFight", new Class<?>[] {});
        double duel = measure("duel HUD", g, c, 5000);
        call(g, "debugConfigureParty", new Class<?>[] { int.class, int.class }, 0, 4);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 6, 0);
        call(g, "debugStartFight", new Class<?>[] {});
        double party = measure("4P party HUD", g, c, 5000);
        // Exercise all four new presentations simultaneously with active
        // simulated bodies, rather than measuring only Classic spawn poses.
        for (int i = 0; i < 5; i++) g.tick(1f / 60f);
        Method getFighter = Game.class.getDeclaredMethod("debugFighter", int.class);
        getFighter.setAccessible(true);
        for (int i = 0; i < CharacterMotion.COUNT; i++) {
            Fighter f = (Fighter) getFighter.invoke(g, i);
            f.character = i;
            f.spawnT = 0f;
            for (int frame = 0; frame < 30; frame++) {
                f.input(i % 2 == 0 ? 1f : -1f, 1f, 0f, false, false, false);
                f.update(1f / 60f, Maps.ALL[0], true, true);
            }
        }
        double characters = measure("4 character styles", g, c, 5000);

        // Force all new overlay paths live simultaneously (including numeric
        // particles and mutable labels); static HUD-only measurements could
        // otherwise miss an allocation that happens only during combat.
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
        call(g, "debugStartFight", new Class<?>[] {});
        for (int i = 0; i < 5; i++) g.tick(1f / 60f);
        g.feel.heat = 85f;
        g.feel.setHealthPct(0.1f);
        g.feel.onHit(0, 1, 26f, 1f, -0.2f, Weapons.SWORD, false, false, 600f, 300f);
        g.feel.onSwingStart(1, Weapons.HAMMER, 650f, 300f, true);
        g.feel.onShot(true, 200f, 300f, 1000f, 0f, 500f, 300f);
        g.feel.onKO(1, 0, 650f, 300f, 1f, 0f, Weapons.SWORD, 5, false, 0.1f);
        g.feel.onReward(650f, 300f);
        g.feel.onComboBreak(5);
        Field fxField = Game.class.getDeclaredField("fx");
        fxField.setAccessible(true);
        Particles fx = (Particles) fxField.get(g);
        fx.floatNumber(600f, 300f, 26, 0xFFFFFFFF, 1f);
        double feel = measure("active feel FX", g, c, 5000);

        budget("title", title, 32.0);
        budget("duel HUD", duel, 64.0);
        budget("4P party HUD", party, 128.0);
        budget("4 character styles", characters, 128.0);
        budget("active feel FX", feel, 64.0);
        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) System.exit(1);
    }
}
