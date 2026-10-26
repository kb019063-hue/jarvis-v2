import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * The breaker burst is once per round/wave, not once per life. Fighter.reset()
 * must preserve burstReady; only Game.grantRoundBursts() may re-arm it.
 */
public final class BurstRegressions {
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

    static void setInt(Object o, String n, int v) {
        try {
            Field f = o.getClass().getDeclaredField(n);
            f.setAccessible(true);
            f.setInt(o, v);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static Fighter f(Game g, int n) {
        return (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, n);
    }

    static Game boot(int mode) {
        Game.Host host = new Game.Host() {
            public void announce(String text) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        };
        Game g = new Game(new Context(), host);
        g.resize(1600, 720);
        call(g, "debugSeed", new Class<?>[] { long.class }, 11L);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, mode, 0);
        call(g, "debugSuppressPickups", new Class<?>[] {});
        call(g, "debugStartFight", new Class<?>[] {});
        return g;
    }

    static void consume(Fighter p, Fighter foe) {
        p.dead = false;
        p.down = false;
        p.hurtT = 0.12f;
        if (!p.tryBurst(foe)) {
            throw new RuntimeException("tryBurst refused an eligible fighter");
        }
    }

    public static void main(String[] args) {
        Game g = boot(8); // Crown Rush: mid-round respawns call Fighter.reset()
        Fighter p = f(g, 0), foe = f(g, 1);
        check("burst is armed at match start", p.burstReady && foe.burstReady,
                "p=" + p.burstReady + " foe=" + foe.burstReady);

        consume(p, foe);
        check("using the burst consumes it", !p.burstReady, "p=" + p.burstReady);

        // Direct reset is exactly what a mid-round respawn does.
        p.reset(500f, 300f);
        check("Fighter.reset() preserves a spent burst", !p.burstReady,
                "p=" + p.burstReady);
        p.hurtT = 0.12f;
        check("spent burst cannot be reused after reset", !p.tryBurst(foe),
                "p=" + p.burstReady);

        // Drive the real Crown Rush respawn path.
        consume(foe, p);
        float[] respawn = (float[]) field(g, "crownRespawnT");
        respawn[1] = 0.01f;
        foe.dead = true;
        setInt(g, "crownCarrier", -1);
        call(g, "updateCrownRush", new Class<?>[] { float.class }, 0.02f);
        check("Crown Rush respawn does not re-arm the rival's burst", !foe.burstReady,
                "foe=" + foe.burstReady);
        check("Crown Rush respawn actually revived the fighter", !foe.dead,
                "dead=" + foe.dead);

        // A genuine round boundary re-arms every fighter.
        setInt(g, "roundWinsA", 0);
        setInt(g, "roundWinsB", 0);
        setInt(g, "roundNumber", 1);
        setInt(g, "mode", 0); // M_QUICK, so nextRound() takes the ordinary path
        call(g, "nextRound", new Class<?>[] {});
        check("nextRound() re-arms the once-per-round burst",
                p.burstReady && foe.burstReady,
                "p=" + p.burstReady + " foe=" + foe.burstReady);

        // A fresh match always starts armed, even after a spent breaker.
        p.burstReady = false;
        foe.burstReady = false;
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
        check("resetMatch() re-arms the breaker", p.burstReady && foe.burstReady,
                "p=" + p.burstReady + " foe=" + foe.burstReady);

        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) System.exit(1);
    }
}
