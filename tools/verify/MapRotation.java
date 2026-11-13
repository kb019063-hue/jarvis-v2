import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * Random-arena rotation: with RANDOM ARENA on, every played round and every
 * REMATCH must land on a freshly drawn arena. It used to pin to whichever map
 * was rolled at START, so a "random" match was one random pick repeated.
 */
public final class MapRotation {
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
    static Game boot() {
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { } public void setBright(boolean on) { }
            public void vibrate(int ms) { } public void sfx(int id) { }
        });
        g.resize(1600, 720);
        return g;
    }
    static int arenaIdx(Game g) { return (Integer) invoke(g, "debugArenaIndex", new Class<?>[] {}); }

    static int checks = 0, fails = 0;
    static void check(String what, boolean ok) {
        checks++;
        if (!ok) { fails++; System.out.println("  FAIL " + what); }
    }

    public static void main(String[] a) {
        // 1. Round-to-round rotation inside one match.
        Game g = boot();
        call(g, "debugSeed", new Class<?>[] { long.class }, 11L);
        call(g, "debugStartRandomMatch", new Class<?>[] { int.class }, 1);
        int first = arenaIdx(g);
        java.util.Set<Integer> seen = new java.util.LinkedHashSet<Integer>();
        seen.add(first);
        // A match is best-of-three, so walk whole matches: rounds rotate inside
        // a match and REMATCH starts a fresh one. 12 matches x 2 rounds is far
        // more than enough to see the pool being used.
        int sameInARow = 0;
        for (int match = 0; match < 12; match++) {
            for (int round = 0; round < 2; round++) {
                int before = arenaIdx(g);
                int roundBefore = (Integer) invoke(g, "debugRoundNumber", new Class<?>[] {});
                call(g, "debugForceRoundWin", new Class<?>[] { int.class }, 0);
                int roundAfter = (Integer) invoke(g, "debugRoundNumber", new Class<?>[] {});
                // A second win ends the match instead of starting a round, so
                // only an actual round advance can be judged for repetition.
                if (roundAfter != roundBefore) {
                    int after = arenaIdx(g);
                    if (after == before) sameInARow++;
                    seen.add(after);
                }
            }
            call(g, "debugRematch", new Class<?>[] {});
            seen.add(arenaIdx(g));
        }
        System.out.println("round rotation: distinct arenas seen = " + seen.size()
                + " over 12 matches");
        check("random arena must change as rounds advance (saw " + seen.size()
                + " distinct, expected a spread of the pool)", seen.size() >= 10);
        check("consecutive rounds must never replay the same arena (saw "
                + sameInARow + " repeats)", sameInARow == 0);

        // 2. REMATCH must redraw rather than pin the same map.
        Game h = boot();
        call(h, "debugSeed", new Class<?>[] { long.class }, 3L);
        call(h, "debugStartRandomMatch", new Class<?>[] { int.class }, 1);
        java.util.Set<Integer> rematches = new java.util.LinkedHashSet<Integer>();
        rematches.add(arenaIdx(h));
        for (int i = 0; i < 5; i++) {
            call(h, "debugRematch", new Class<?>[] {});
            rematches.add(arenaIdx(h));
        }
        System.out.println("rematch rotation: visited " + rematches + " distinct=" + rematches.size());
        check("REMATCH under random arena must redraw (saw " + rematches.size() + " over 6 matches)",
                rematches.size() >= 4);

        // 3. A fixed arena must stay fixed: rotation only applies to random.
        Game f = boot();
        call(f, "debugStartMatch", new Class<?>[] { int.class, int.class }, 1, 4);
        call(f, "debugStartFight", new Class<?>[] {});
        int fixed = arenaIdx(f);
        for (int i = 0; i < 3; i++) call(f, "debugForceRoundWin", new Class<?>[] { int.class }, 0);
        check("a chosen arena must not drift between rounds", arenaIdx(f) == fixed);

        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) System.exit(1);
    }
}
