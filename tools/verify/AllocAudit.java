import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * Diagnostic: measures heap bytes allocated by repeated real draw calls.
 *
 * tools/verify/Draw only instruments Path/RectF/Paint/LinearGradient. This
 * probe uses the JDK's per-thread allocation counter to expose the strings and
 * StringBuilders built every frame by HUD/menu text. It is intentionally not a
 * pass/fail gate: JIT and host JVM differences affect the exact byte count.
 */
public final class AllocAudit {
    static Object bean;
    static Method allocated;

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

    static void measure(String label, Game g, android.graphics.Canvas c, int frames) {
        for (int i = 0; i < 500; i++) g.draw(c);   // warm up JIT
        long empty0 = now();
        for (int i = 0; i < frames; i++) { }
        long empty = now() - empty0;
        long start = now();
        for (int i = 0; i < frames; i++) g.draw(c);
        long used = now() - start - empty;
        System.out.printf("%-20s %8.1f bytes/frame  (%d frames)%n",
                label, (double) used / frames, frames);
    }

    public static void main(String[] args) throws Exception {
        Class<?> mf = Class.forName("java.lang.management.ManagementFactory");
        bean = mf.getMethod("getThreadMXBean").invoke(null);
        Class<?> mx = Class.forName("com.sun.management.ThreadMXBean");
        allocated = mx.getMethod("getCurrentThreadAllocatedBytes");
        Game g = newGame();
        android.graphics.Canvas c = new android.graphics.Canvas();
        measure("title", g, c, 5000);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
        call(g, "debugStartFight", new Class<?>[] {});
        measure("duel HUD", g, c, 5000);
        call(g, "debugConfigureParty", new Class<?>[] { int.class, int.class }, 0, 4);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 6, 0);
        call(g, "debugStartFight", new Class<?>[] {});
        measure("4P party HUD", g, c, 5000);
    }
}
