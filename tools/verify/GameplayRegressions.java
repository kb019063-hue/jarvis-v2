import android.content.Context;
import android.content.MemoryPrefs;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * Regression probes for gameplay defects that the broad battery did not catch:
 * Crown Rush objective banking, Arms Race timeout scoring, and redundant
 * synchronous profile writes at a match result.
 */
public final class GameplayRegressions {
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

    static boolean b(Game g, String n) {
        return (Boolean) invoke(g, n, new Class<?>[] {});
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
        call(g, "debugSeed", new Class<?>[] { long.class }, 7L);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, mode, 0);
        call(g, "debugSuppressPickups", new Class<?>[] {});
        call(g, "debugStartFight", new Class<?>[] {});
        return g;
    }

    static void setCarrier(Game g, int idx) {
        try {
            Field carrier = Game.class.getDeclaredField("crownCarrier");
            carrier.setAccessible(true);
            carrier.setInt(g, idx);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static void crownCarrierDeathForfeitsTime() {
        Game g = boot(8);
        Fighter p = f(g, 0), rival = f(g, 1);
        float[] hold = (float[]) field(g, "crownHold");
        hold[0] = 11.9f;
        hold[1] = 0f;
        setCarrier(g, 0);
        // Real combat sequence: Fighter.damage() -> kill() clears attribution,
        // then Game.recordCombatHit() re-arms it for the rival.
        p.health = p.maxHealth = 100f;
        p.damage(999f, 0f, 0f, true);
        recordHit(g, rival, p, 999f);
        for (int i = 0; i < 3; i++) g.tick(1f / 60f);
        float after = (Float) invoke(g, "debugCrownHold", new Class<?>[] { int.class }, 0);
        float rivalHold = (Float) invoke(g, "debugCrownHold", new Class<?>[] { int.class }, 1);
        check("crown carrier K.O. forfeits banked time", after < 0.1f,
                "before=11.9s after=" + after + "s");
        check("combat K.O. is attributed to the rival",
                (Integer) invoke(g, "debugLastHitBy", new Class<?>[] { int.class }, 0) == 1,
                "lastHitBy=" + invoke(g, "debugLastHitBy", new Class<?>[] { int.class }, 0));
        check("attributed crown K.O. still pays the documented rival bonus", rivalHold >= 2.4f,
                "rival=" + rivalHold + "s");
        check("dead carrier drops the crown", i(g, "debugCrownCarrier") == -1,
                "carrier=" + i(g, "debugCrownCarrier"));

        // A self-inflicted/environmental death must not farm the +2.5s bonus.
        Game self = boot(8);
        Fighter sp = f(self, 0);
        float[] selfHold = (float[]) field(self, "crownHold");
        selfHold[0] = 11.9f;
        selfHold[1] = 0f;
        setCarrier(self, 0);
        sp.kill(0);
        for (int i = 0; i < 3; i++) self.tick(1f / 60f);
        float selfRival = (Float) invoke(self, "debugCrownHold", new Class<?>[] { int.class }, 1);
        check("self-inflicted crown death pays no rival bonus", selfRival < 0.1f,
                "rival=" + selfRival + "s");
        check("self-inflicted crown death has no K.O. attribution",
                (Integer) invoke(self, "debugLastHitBy", new Class<?>[] { int.class }, 0) == -1,
                "lastHitBy=" + invoke(self, "debugLastHitBy", new Class<?>[] { int.class }, 0));
    }

    static void recordHit(Game g, Fighter attacker, Fighter target, float dealt) {
        call(g, "recordCombatHit",
                new Class<?>[] { Fighter.class, Fighter.class, float.class, boolean.class },
                attacker, target, dealt, false);
    }

    static void armsRaceTimeoutUsesDamageThenHealth() {
        Game g = boot(10);
        Fighter p = f(g, 0), c = f(g, 1);
        p.health = p.maxHealth = 100f;
        c.health = c.maxHealth = 100f;
        call(g, "debugSetGunGameTier", new Class<?>[] { int.class, int.class }, 0, 2);
        call(g, "debugSetGunGameTier", new Class<?>[] { int.class, int.class }, 1, 2);
        recordHit(g, p, c, 20f);
        recordHit(g, c, p, 5f);
        call(g, "debugSetRoundClock", new Class<?>[] { float.class }, 0f);
        g.tick(1f / 60f);
        check("equal Arms Race tier tracks both damage totals",
                (Float) invoke(g, "debugMatchDamageDealt", new Class<?>[] {}) == 20f
                        && (Float) invoke(g, "debugMatchDamageTaken", new Class<?>[] {}) == 5f,
                "dealt=" + invoke(g, "debugMatchDamageDealt", new Class<?>[] {})
                        + " taken=" + invoke(g, "debugMatchDamageTaken", new Class<?>[] {}));
        check("equal Arms Race tier does not draw when damage differs",
                !b(g, "debugDrawn") && i(g, "debugRoundWinsA") == 1,
                "drawn=" + b(g, "debugDrawn") + " score="
                        + i(g, "debugRoundWinsA") + "-" + i(g, "debugRoundWinsB"));

        Game tier = boot(10);
        Fighter tp = f(tier, 0), tc = f(tier, 1);
        tp.health = tp.maxHealth = 100f;
        tc.health = tc.maxHealth = 100f;
        call(tier, "debugSetGunGameTier", new Class<?>[] { int.class, int.class }, 0, 1);
        call(tier, "debugSetGunGameTier", new Class<?>[] { int.class, int.class }, 1, 3);
        recordHit(tier, tp, tc, 60f);
        recordHit(tier, tc, tp, 1f);
        call(tier, "debugSetRoundClock", new Class<?>[] { float.class }, 0f);
        tier.tick(1f / 60f);
        check("higher Arms Race tier outranks raw damage at timeout",
                !b(tier, "debugDrawn") && i(tier, "debugRoundWinsB") == 1,
                "drawn=" + b(tier, "debugDrawn") + " score="
                        + i(tier, "debugRoundWinsA") + "-" + i(tier, "debugRoundWinsB"));
    }

    static void matchResultsUseOneCommit() {
        Game win = boot(0);
        int before = MemoryPrefs.COMMIT_COUNT;
        call(win, "endMatch", new Class<?>[] { boolean.class }, true);
        int winCommits = MemoryPrefs.COMMIT_COUNT - before;
        check("victory persists with one synchronous commit", winCommits == 1,
                "commits=" + winCommits);

        Game draw = boot(0);
        before = MemoryPrefs.COMMIT_COUNT;
        call(draw, "endDraw", new Class<?>[] {});
        int drawCommits = MemoryPrefs.COMMIT_COUNT - before;
        check("draw persists with one synchronous commit", drawCommits == 1,
                "commits=" + drawCommits);
    }

    public static void main(String[] args) {
        crownCarrierDeathForfeitsTime();
        armsRaceTimeoutUsesDamageThenHealth();
        matchResultsUseOneCommit();
        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) System.exit(1);
    }
}
