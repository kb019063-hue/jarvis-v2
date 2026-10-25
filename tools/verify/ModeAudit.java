import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * End-to-end audit of every mode: start it, force each outcome, and check that
 * the state machine, the score, and the reward accounting all agree.
 *
 * The interesting failures here are not crashes but silent ones: a match that
 * pays the player twice, a round counter that goes past the round cap, a dead
 * fighter left able to act, a defeat that still records a win.
 */
public final class ModeAudit {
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
    static int i(Game g, String n) { return (Integer) invoke(g, n, new Class<?>[] {}); }
    static void seed(Game g, long s) { call(g, "debugSeed", new Class<?>[] { long.class }, s); }

    static Game boot(int mode, int map) {
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        });
        g.resize(1600, 720);
        seed(g, 7);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, mode, map);
        call(g, "debugSuppressPickups", new Class<?>[] {});
        return g;
    }

    static void step(Game g, int frames) { for (int f = 0; f < frames; f++) g.tick(1f / 60f); }

    static void toFight(Game g) {
        for (int f = 0; f < 600 && i(g, "debugPhase") != 1; f++) g.tick(1f / 60f);
    }

    static Fighter f(Game g, int n) { return (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, n); }

    /** Runs until the result screen appears, or gives up after `frames`. */
    static boolean toResult(Game g, int frames) {
        for (int i2 = 0; i2 < frames; i2++) {
            if (i(g, "debugScreen") == 6) return true;
            g.tick(1f / 60f);
        }
        return i(g, "debugScreen") == 6;
    }

    public static void main(String[] args) {
        // ---------- 1. duel: two K.O.s win the match and pay exactly once ----------
        for (int map : new int[] { 0, 5, 9 }) {
            Game g = boot(0, map);
            Profile p = g.profile;
            int coins0 = p.coins, wins0 = p.wins, losses0 = p.losses, streak0 = p.streak;
            toFight(g);
            f(g, 1).kill(0);
            step(g, 3);
            check("round 1 awards a point", i(g, "debugRoundWinsA") == 1, "wins=" + i(g, "debugRoundWinsA"));
            step(g, 200);                       // round break + countdown
            toFight(g);
            f(g, 1).kill(0);
            step(g, 400);
            check("two K.O.s end the match", toResult(g, 200), "screen=" + i(g, "debugScreen"));
            check("match win counted once", p.wins == wins0 + 1, "wins " + wins0 + " -> " + p.wins);
            check("no loss recorded on a win", p.losses == losses0, "losses " + losses0 + " -> " + p.losses);
            check("streak grew by one", p.streak == streak0 + 1, "streak " + streak0 + " -> " + p.streak);
            int paid = p.coins - coins0;
            check("win paid coins", paid > 0, "paid=" + paid);
            // The result screen must agree with the profile.
            check("score is 2-0 on the result", i(g, "debugRoundWinsA") == 2 && i(g, "debugRoundWinsB") == 0,
                    "A=" + i(g, "debugRoundWinsA") + " B=" + i(g, "debugRoundWinsB"));
        }

        // ---------- 2. duel: the player losing pays once and resets the streak ----------
        {
            Game g = boot(0, 0);
            Profile p = g.profile;
            p.streak = 5;
            int wins0 = p.wins, losses0 = p.losses, coins0 = p.coins;
            toFight(g);
            f(g, 0).kill(0);
            step(g, 220);
            toFight(g);
            f(g, 0).kill(0);
            check("two player K.O.s end the match", toResult(g, 400), "screen=" + i(g, "debugScreen"));
            check("loss counted once", p.losses == losses0 + 1, "losses " + losses0 + " -> " + p.losses);
            check("no win recorded on a loss", p.wins == wins0, "wins " + wins0 + " -> " + p.wins);
            check("loss resets the streak", p.streak == 0, "streak=" + p.streak);
            check("a loss still pays something", p.coins > coins0, "paid=" + (p.coins - coins0));
        }

        // ---------- 3. draw: a double K.O. awards no point and replays ----------
        {
            Game g = boot(0, 0);
            toFight(g);
            for (int round = 0; round < 3; round++) {
                f(g, 0).kill(0);
                f(g, 1).kill(0);
                step(g, 3);
                check("double K.O. awards no point (round " + round + ")",
                        i(g, "debugRoundWinsA") == 0 && i(g, "debugRoundWinsB") == 0,
                        "A=" + i(g, "debugRoundWinsA") + " B=" + i(g, "debugRoundWinsB"));
                step(g, 220);
                toFight(g);
            }
            check("replayed draws do not reach the result screen early", i(g, "debugScreen") == 5,
                    "screen=" + i(g, "debugScreen"));
        }

        // ---------- 4. survival: waves advance, the run ends on death ----------
        {
            Game g = boot(2, 3);
            Profile p = g.profile;
            int coins0 = p.coins;
            toFight(g);
            for (int wave = 0; wave < 3; wave++) {
                f(g, 1).kill(0);
                step(g, 130);                    // 1.8 s break + spawn
                toFight(g);
            }
            check("waves advanced", i(g, "debugWave") == 4, "wave=" + i(g, "debugWave"));
            check("survival paid per takedown", p.coins >= coins0 + 60, "paid=" + (p.coins - coins0));
            f(g, 0).kill(0);
            check("a player death ends survival", toResult(g, 300), "screen=" + i(g, "debugScreen"));
            check("survival defeat is recorded", p.losses > 0, "losses=" + p.losses);
        }

        // ---------- 5. boss: five bosses in order, then the tournament ends ----------
        {
            Game g = boot(3, 8);
            toFight(g);
            for (int n = 0; n < 5; n++) {
                check("boss " + n + " is on the field", !f(g, 1).dead, "dead at " + n);
                f(g, 1).kill(0);
                step(g, 140);
                toFight(g);
            }
            check("five boss takedowns end the tournament", toResult(g, 400), "screen=" + i(g, "debugScreen"));
            check("all five counted", i(g, "debugBossesDefeated") == 5, "defeated=" + i(g, "debugBossesDefeated"));
        }

        // ---------- 6. football: first to three, and the clock ends it ----------
        {
            Game g = boot(4, 0);
            toFight(g);
            call(g, "debugSetMatchClock", new Class<?>[] { float.class }, 0.05f);
            step(g, 10);
            check("football clock ends the match", toResult(g, 240), "screen=" + i(g, "debugScreen"));
            check("a 0-0 football match is a draw", (Boolean) invoke(g, "debugDrawn", new Class<?>[] {}), "drawn=false");
        }

        // ---------- 7. koout: two ring-outs win the match and pay once ----------
        {
            Game g = boot(7, 15);
            Profile p = g.profile;
            int coins0 = p.coins, wins0 = p.wins;
            toFight(g);
            f(g, 1).x = Maps.ALL[15].bounds.right + 70f;
            step(g, 4);
            check("koout ring-out awards round 1", i(g, "debugRoundWinsA") == 1,
                    "winsA=" + i(g, "debugRoundWinsA"));
            step(g, 200);
            toFight(g);
            f(g, 1).x = Maps.ALL[15].bounds.left - 70f;
            step(g, 400);
            check("two koout ring-outs end the match", toResult(g, 200), "screen=" + i(g, "debugScreen"));
            check("koout win counted once", p.wins == wins0 + 1, "wins " + wins0 + " -> " + p.wins);
            check("koout win paid coins", p.coins > coins0, "paid=" + (p.coins - coins0));
        }

        // ---------- 8. crown rush: holding Crown to 12s twice wins match and pays once ----------
        {
            Game g = boot(8, 16);
            Profile p = g.profile;
            int coins0 = p.coins, wins0 = p.wins;
            toFight(g);
            f(g, 1).cpu = false;
            f(g, 1).x = 1280f;
            call(g, "debugPlaceCrown", new Class<?>[] { float.class, float.class },
                    f(g, 0).x, f(g, 0).y - 6f);
            step(g, 735);
            check("crown rush 12s hold awards round 1", i(g, "debugRoundWinsA") == 1,
                    "winsA=" + i(g, "debugRoundWinsA"));
            step(g, 200);
            toFight(g);
            f(g, 1).cpu = false;
            f(g, 1).x = 1280f;
            call(g, "debugPlaceCrown", new Class<?>[] { float.class, float.class },
                    f(g, 0).x, f(g, 0).y - 6f);
            step(g, 820);
            check("two crown rush rounds end the match", toResult(g, 240), "screen=" + i(g, "debugScreen"));
            check("crown rush win counted once", p.wins == wins0 + 1, "wins " + wins0 + " -> " + p.wins);
            check("crown rush win paid coins", p.coins > coins0, "paid=" + (p.coins - coins0));
        }

        // ---------- 9. bomb tag: two rival fuse detonations win match and pay once ----------
        {
            Game g = boot(9, 20);
            Profile p = g.profile;
            int coins0 = p.coins, wins0 = p.wins;
            toFight(g);
            f(g, 1).cpu = false;
            f(g, 0).x = 800f;
            f(g, 1).x = 1350f;
            call(g, "debugSetBombTagState", new Class<?>[] { int.class, float.class }, 1, 0.10f);
            step(g, 12);
            check("bomb tag detonation awards round 1", i(g, "debugRoundWinsA") == 1,
                    "winsA=" + i(g, "debugRoundWinsA"));
            step(g, 200);
            toFight(g);
            f(g, 1).cpu = false;
            f(g, 0).x = 800f;
            f(g, 1).x = 1350f;
            call(g, "debugSetBombTagState", new Class<?>[] { int.class, float.class }, 1, 0.10f);
            step(g, 260);
            check("two bomb tag rounds end the match", toResult(g, 240), "screen=" + i(g, "debugScreen"));
            check("bomb tag win counted once", p.wins == wins0 + 1, "wins " + wins0 + " -> " + p.wins);
            check("bomb tag win paid coins", p.coins > coins0, "paid=" + (p.coins - coins0));
        }

        // ---------- 10. arms race: final Golden Fists K.O. wins match and pays once ----------
        {
            Game g = boot(10, 28);
            Profile p = g.profile;
            int coins0 = p.coins, wins0 = p.wins, arms0 = p.armsWins;
            toFight(g);
            f(g, 1).cpu = false;
            call(g, "debugSetGunGameTier", new Class<?>[] { int.class, int.class }, 0, 5);
            check("tier 5 equips golden fists",
                    f(g, 0).weapon == Weapons.FIST && f(g, 0).goldenFists,
                    "w=" + f(g, 0).weapon + " gold=" + f(g, 0).goldenFists);
            f(g, 1).kill(0);
            step(g, 120);
            check("arms race final K.O. ends the match", toResult(g, 200), "screen=" + i(g, "debugScreen"));
            check("arms race win counted once", p.wins == wins0 + 1 && p.armsWins == arms0 + 1,
                    "wins=" + p.wins + " armsWins=" + p.armsWins);
            check("arms race win paid coins", p.coins >= coins0 + 85, "paid=" + (p.coins - coins0));
        }

        System.out.println("checks=" + checks + " failures=" + fails);
    }
}
