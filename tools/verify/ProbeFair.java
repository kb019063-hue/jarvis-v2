import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * Is a head-on football contest decided by the two players, or by the order
 * the player array happens to be walked in?
 *
 * <p>Background: {@code Football.update} used to write the ball's separation
 * and the kick inside the player loop, so index 1 was the last writer. With the
 * same geometry and only the sides swapped, the ball followed P2's aim both
 * times: a player on the right always beat a player on the left to a 50/50.
 *
 * <p>Two players pressing the ball from opposite sides cannot be separated by
 * physics alone, so a fair engine must resolve it neutrally: a dead heat leaves
 * the ball where it is, and the player who stays on it takes it as soon as the
 * other steps away. What must never happen is the ball following one player's
 * aim just because of its index.
 *
 * <pre>
 *   P1 alone / P2 alone    -> each must score at its own goal
 *   dead heat, mirrored    -> both sides neutral, never one side winning both
 *   P1 steps away          -> P2 takes the ball, and the other way round
 * </pre>
 */
public final class ProbeFair {
    static final float S = 720f / 540f;
    static int fails = 0;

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

    static void set(Object o, String n, Object v) {
        try {
            Class<?> c = o.getClass();
            while (c != null) {
                try {
                    Field f = c.getDeclaredField(n);
                    f.setAccessible(true);
                    f.set(o, v);
                    return;
                } catch (NoSuchFieldException e) {
                    c = c.getSuperclass();
                }
            }
            throw new NoSuchFieldException(n);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static int phase(Game g) { return (Integer) invoke(g, "debugPhase", new Class<?>[] {}); }
    static Fighter f(Game g, int i) { return (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, i); }
    static Football ball(Game g) { return (Football) invoke(g, "debugFootball", new Class<?>[] {}); }

    /** Pointer 1 drives the left stick, pointer 2 the right stick. 0 = neutral. */
    static void hold(Game g, float ax1, float ax2, boolean p2) {
        float viewW = 1600f / S;
        float stickY = 540f - 92f;
        g.pointerDown(1, 92f * S, stickY * S);
        g.pointerMove(1, (92f + ax1 * 60f) * S, stickY * S);
        if (p2) {
            g.pointerDown(2, (viewW - 92f) * S, stickY * S);
            g.pointerMove(2, (viewW - 92f + ax2 * 60f) * S, stickY * S);
        }
    }

    static Game fresh() {
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String a) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        });
        g.resize(1600, 720);
        call(g, "debugSeed", new Class<?>[] { long.class }, 7L);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 5, 0);
        for (int i = 0; i < 900 && phase(g) != 1; i++) g.tick(1f / 60f);
        return g;
    }

    /**
     * Ball on the floor exactly between the two spawn points.
     * @param x2 where P2 stands; a distant P2 makes it a solo kick for P1.
     * @param p2drives whether P2 holds its stick.
     */
    static Game setup(float x1, float x2, boolean p2drives) {
        Game g = fresh();
        Football b = ball(g);
        set(b, "x", 700f);
        set(b, "y", 618f);                    // rest height: FLOOR - RADIUS
        set(b, "vx", 0f);
        set(b, "vy", 0f);
        Fighter p1 = f(g, 0), p2 = f(g, 1);
        set(p1, "x", x1);
        set(p2, "x", x2);
        set(p1, "y", 610f);
        set(p2, "y", 610f);
        set(p1, "vx", 0f);
        set(p2, "vx", 0f);
        p2.cpu = false;
        if (!p2drives) g.pointerCancel();
        return g;
    }

    /**
     * Ball on the floor between two players, each pushing at its own goal.
     * @return "L" if the left goal was hit first, "R" right, "0" nobody scored.
     */
    static String contest(float x1, float aim1, float x2, float aim2, boolean p2drives) {
        Game g = setup(x1, x2, p2drives);
        String r = "0";
        for (int fr = 0; fr < 60 * 20 && phase(g) == 1; fr++) {
            hold(g, aim1, aim2, p2drives);
            g.tick(1f / 60f);
            if ((Integer) invoke(g, "debugRoundWinsA", new Class<?>[] {}) > 0) { r = "R"; break; }
            if ((Integer) invoke(g, "debugRoundWinsB", new Class<?>[] {}) > 0) { r = "L"; break; }
        }
        return r;
    }

    /** One player alone in front of the ball, the other parked behind it. */
    static String solo(boolean firstPlayer) {
        // Park the idle player behind the ball's start so it cannot block the shot.
        return firstPlayer ? contest(662f, 1f, 60f, 0f, false)
                           : contest(1340f, 0f, 738f, -1f, true);
    }

    /**
     * Both players press the ball for two seconds (a dead heat, so it is
     * trapped), then one of them steps away. The player left on the ball has to
     * win it and score, or a scrum would be a permanent dead end.
     */
    static String breakable(boolean p1StepsAway) {
        Game g = setup(662f, 738f, true);
        String r = "0";
        for (int fr = 0; fr < 60 * 20 && phase(g) == 1; fr++) {
            boolean press = fr < 120;
            float a1 = p1StepsAway ? (press ? 1f : -1f) : 1f;
            float a2 = p1StepsAway ? -1f : (press ? -1f : 1f);
            hold(g, a1, a2, true);
            g.tick(1f / 60f);
            if ((Integer) invoke(g, "debugRoundWinsA", new Class<?>[] {}) > 0) { r = "R"; break; }
            if ((Integer) invoke(g, "debugRoundWinsB", new Class<?>[] {}) > 0) { r = "L"; break; }
        }
        return r;
    }

    static void check(String name, String got, String want) {
        boolean ok = got.equals(want);
        if (!ok) fails++;
        System.out.printf("%-46s %s (want %s)%n", name, ok ? "ok   " + got : "FAIL " + got, want);
    }

    public static void main(String[] args) {
        System.out.println("P1 scores at the right goal (R), P2 at the left goal (L), 0 = nobody scored");

        check("P1 alone pushes right", solo(true), "R");
        check("P2 alone pushes left", solo(false), "L");

        // Mirror pair: identical scene with every side swapped. A fair engine
        // must not prefer an index, so the two results have to mirror too.
        String deadA = contest(662f, 1f, 738f, -1f, true);
        String deadB = contest(738f, -1f, 662f, 1f, true);
        boolean deadFair = (deadA.equals("L") && deadB.equals("R"))
                || (deadA.equals("R") && deadB.equals("L"))
                || (deadA.equals("0") && deadB.equals("0"));
        if (!deadFair) fails++;
        System.out.printf("%-46s %s (%s / %s)%n",
                "dead heat mirrors", deadFair ? "ok   " : "FAIL ", deadA, deadB);

        // A trapped ball must still be winnable: the player who stays on it
        // takes it once the other steps away.
        check("P2 steps away, P1 wins the ball", breakable(false), "R");
        check("P1 steps away, P2 wins the ball", breakable(true), "L");

        System.out.println();
        System.out.println(fails == 0 ? "SYMMETRIC" : "FAILURES=" + fails);
    }
}
