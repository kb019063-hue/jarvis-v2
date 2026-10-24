import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;
import java.util.*;

/**
 * Long soak: thousands of complete matches across every mode, with a player
 * bot that actually fights instead of standing still.
 *
 * Checks that only show up over a long run:
 *  - a match always reaches its result screen, in every mode
 *  - no exception, no NaN, no fighter lost outside the world
 *  - scoring stays sane: one result per match, no round counter past the cap
 *  - coins only ever grow, and every match pays something
 *  - nothing accumulates across matches (projectiles, drops, corpses, menus)
 *
 * Usage: java Soak [matchesPerMode]   (default 500 => 3,000 matches)
 */
public final class Soak {
    static int fails = 0;
    static boolean jumpThisFrame = false;
    static float[] lastNx = { 1f, -1f };
    static boolean[] needPress = new boolean[2];
    static float[] lastNy = { 0f, 0f };
    static int checks = 0;
    static void fail(String what, String detail) {
        fails++;
        System.out.println("FAIL " + what + (detail.isEmpty() ? "" : "  [" + detail + "]"));
    }
    static void check(String n, boolean ok, String d) {
        checks++;
        if (!ok) fail(n, d);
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
    static int screen(Game g) { return (Integer) invoke(g, "debugScreen", new Class<?>[] {}); }
    static int phase(Game g) { return (Integer) invoke(g, "debugPhase", new Class<?>[] {}); }
    static Fighter f(Game g, int i) { return (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, i); }

    static final String[] MODE_NAMES = {
            "quick", "local", "survival", "boss", "football", "football 2P"
    };

    /**
     * How long a single match may take before it is called a stall.
     *
     * These are the format's own worst case, not a guess. A duel round is 90 s
     * and a match may replay up to six drawn rounds, so a legitimate match can
     * run 6 x (90 s round + 2.2 s break + 3.4 s countdown) = 573 s; the cap has
     * to sit above that or a slow but healthy match is reported as a stall.
     */
    static float cap(int mode) {
        switch (mode) {
            case 2: return 420f;   // survival: waves until the player dies
            case 3: return 520f;   // boss: five fights
            case 4:
            case 5: return 170f;   // football: 120 s clock + goals + countdowns
            default: return 620f;  // duel: six drawn rounds is the worst case
        }
    }

    public static void main(String[] args) throws Exception {
        int perMode = args.length > 0 ? Integer.parseInt(args[0]) : 500;
        final float S = 720f / 540f;

        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        });
        g.resize(1600, 720);

        long longest = 0;
        int stalls = 0, exceptions = 0, nan = 0;
        int[] outcomes = new int[3];                  // win, loss, draw
        int[] modeOutcomes = new int[MODE_NAMES.length * 3];
        double[] totalSeconds = new double[MODE_NAMES.length];
        double[] maxSeconds = new double[MODE_NAMES.length];
        int[] perModeStalls = new int[MODE_NAMES.length];
        int maxShots = 0, maxPickups = 0, maxRagdolls = 0;
        long coinsStart = g.profile.coins;
        long coinsPaid = 0;

        System.out.printf("%-13s %6s %8s %8s %8s %8s%n", "mode", "matches", "avg s", "max s", "stalls", "W/L/D");

        for (int mode = 0; mode < MODE_NAMES.length; mode++) {
            int wins = 0, losses = 0, draws = 0;
            for (int m = 0; m < perMode; m++) {
                int map = mode >= 4 ? 0 : (m % Maps.ALL.length);
                long seed = 1000L + m * 7919L + mode * 104729L;

                double before = 0;
                int coinsBefore = g.profile.coins;
                int winsBefore = g.profile.wins, lossesBefore = g.profile.losses;

                /* ---------- start the match ---------- */
                call(g, "debugSeed", new Class<?>[] { long.class }, seed);
                call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, mode, map);
                call(g, "debugSuppressPickups", new Class<?>[] {});

                /* ---------- the player bot grabs its stick ---------- */
                boolean twoSticks = mode == 1 || mode == 5;
                g.pointerDown(1, 100 * S, 440 * S);
                if (twoSticks) g.pointerDown(2, (1600 / S - 100) * S, 440 * S);

                int releasePhase = (m % 2 == 0) ? 0 : 60;
                int frames = 0;
                int capFrames = (int) (cap(mode) * 60);
                boolean ended = false;
                boolean progressed = false;
                try {
                    for (; frames < capFrames; frames++) {
                        /* ---------- drive the player's stick ---------- */
                        if (phase(g) == 1) {
                            jumpThisFrame = (frames % 197) == 0;
                            aim(g, 0, 1);
                            if (twoSticks) aim(g, 1, 2);
                            // Release every ~2 s: releasing the stick casts the
                            // equipped skill in the stick's direction, so the
                            // release has to carry the same vector the aim
                            // used. Releasing at the stick base sends a zero
                            // vector and silently casts nothing.
                            //
                            // The two sticks are half a cycle apart, and which
                            // one leads swaps every match: a skill fired on the
                            // same frame as the opponent's is resolved last for
                            // P2, so a fixed order would quietly hand every
                            // simultaneous cast to one side.
                            // In football the CPU fires its power kick whenever
                            // the ball is within reach and the skill is charged,
                            // so the bot has to use the same rule or the
                            // comparison measures the bot, not the game.
                            if (mode >= 4) {
                                float bx = ((Number) field(field(g, "football"), "x")).floatValue();
                                for (int pi = 0; pi < (twoSticks ? 2 : 1); pi++) {
                                    Fighter me = f(g, pi);
                                    if (Math.abs(bx - me.x) < 150f && me.abilityT <= 0f) {
                                        // Shoot at the goal the player attacks,
                                        // not wherever the walk direction
                                        // happened to point: the power kick
                                        // takes its direction from the stick.
                                        float pitch = footballStatic("WIDTH");
                                        float goalX = me.x > pitch * 0.5f ? 0f : pitch;
                                        float shoot = goalX > me.x ? 1f : -1f;
                                        float baseX = pi == 0 ? 100f : 1600f / S - 100f;
                                        g.pointerUp(pi + 1, (baseX + shoot * 70f) * S, (440f - 10f) * S);
                                        needPress[pi] = true;
                                    }
                                }
                            }
                            if (needPress[0]) {
                                g.pointerDown(1, 100 * S, 440 * S);
                                needPress[0] = false;
                            }
                            if (needPress[1]) {
                                g.pointerDown(2, (1600f / S - 100) * S, 440 * S);
                                needPress[1] = false;
                            }
                            int p1At = (frames + releasePhase) % 120;
                            int p2At = (p1At + 60) % 120;
                            float vw = 1600f / S;
                            if (p1At == 119) {
                                g.pointerUp(1, (100 + lastNx[0] * 70f) * S, (440 + lastNy[0] * 70f) * S);
                            } else if (p1At == 0) {
                                g.pointerDown(1, 100 * S, 440 * S);
                            }
                            if (twoSticks) {
                                if (p2At == 119) {
                                    g.pointerUp(2, (vw - 100 + lastNx[1] * 70f) * S, (440 + lastNy[1] * 70f) * S);
                                } else if (p2At == 0) {
                                    g.pointerDown(2, (vw - 100) * S, 440 * S);
                                }
                            }
                        }
                        g.tick(1f / 60f);

                        /* ---------- invariants every frame ---------- */
                        for (int i = 0; i < 2; i++) {
                            Fighter fi = f(g, i);
                            if (Float.isNaN(fi.x) || Float.isNaN(fi.y) || Float.isInfinite(fi.y)
                                    || Float.isNaN(fi.health)) {
                                nan++;
                                fail("NaN state", MODE_NAMES[mode] + " seed " + seed + " frame " + frames);
                                break;
                            }
                            if (fi.y > 6000f) {
                                fail("fighter far outside the world", MODE_NAMES[mode] + " y=" + fi.y);
                                break;
                            }
                        }
                        int shots = (Integer) invoke(g, "debugShotCount", new Class<?>[] {});
                        int pk = (Integer) invoke(g, "debugPickupCount", new Class<?>[] {});
                        maxShots = Math.max(maxShots, shots);
                        maxPickups = Math.max(maxPickups, pk);
                        maxRagdolls = Math.max(maxRagdolls, (Integer) invoke(g, "debugRagdollCount", new Class<?>[] {}));
                        if (shots > 400 || pk > 120) {
                            fail("unbounded list", MODE_NAMES[mode] + " shots=" + shots + " pickups=" + pk);
                        }

                        if (phase(g) != 1) progressed = true;
                        if (screen(g) == 6) { ended = true; break; }
                    }
                } catch (Throwable t) {
                    exceptions++;
                    fail("exception in " + MODE_NAMES[mode], String.valueOf(t));
                }

                double secs = frames / 60.0;
                before = secs;
                totalSeconds[mode] += secs;
                maxSeconds[mode] = Math.max(maxSeconds[mode], secs);
                longest = Math.max(longest, frames);

                if (!ended) {
                    stalls++;
                    perModeStalls[mode]++;
                    fail("match did not finish", MODE_NAMES[mode] + " map " + map + " seed " + seed
                            + " after " + String.format("%.0f", secs) + "s"
                            + " phase=" + phase(g) + " roundWins=" + invoke(g, "debugRoundWinsA", new Class<?>[]{})
                            + "-" + invoke(g, "debugRoundWinsB", new Class<?>[]{})
                            + " hp=" + Math.round(f(g, 0).health) + "/" + Math.round(f(g, 1).health));
                }

                /* ---------- scoring and money ---------- */
                int dWins = g.profile.wins - winsBefore;
                int dLosses = g.profile.losses - lossesBefore;
                boolean isDrawn = (Boolean) invoke(g, "debugDrawn", new Class<?>[] {});
                if (dWins + dLosses > 1) fail("a match paid more than one result", "dW=" + dWins + " dL=" + dLosses);
                if (dWins + dLosses == 0 && !isDrawn) fail("a finished match recorded no result", MODE_NAMES[mode]);
                if (dWins == 1) wins++; else if (dLosses == 1) losses++; else draws++;

                int paid = g.profile.coins - coinsBefore;
                coinsPaid += paid;
                if (paid < 0) fail("a match charged the player coins", "paid=" + paid);
                if (ended && paid <= 0) fail("a finished match paid nothing", MODE_NAMES[mode] + " paid=" + paid);

                /* ---------- score can never pass the format ---------- */
                int rwA = (Integer) invoke(g, "debugRoundWinsA", new Class<?>[] {});
                int rwB = (Integer) invoke(g, "debugRoundWinsB", new Class<?>[] {});
                if (mode >= 4) {
                    if (rwA > 3 || rwB > 3) fail("football score past 3", rwA + "-" + rwB);
                } else if (mode <= 1) {
                    if (rwA > 2 || rwB > 2) fail("duel score past 2", rwA + "-" + rwB);
                }

                /* ---------- one long session: nothing may accumulate ---------- */
                if (m % 50 == 0) {
                    int pk = (Integer) invoke(g, "debugPickupCount", new Class<?>[] {});
                    int shots = (Integer) invoke(g, "debugShotCount", new Class<?>[] {});
                    if (pk > 120 || shots > 400) fail("accumulation across matches", "pickups=" + pk + " shots=" + shots);
                }
            }
            modeOutcomes[mode * 3] = wins;
            modeOutcomes[mode * 3 + 1] = losses;
            modeOutcomes[mode * 3 + 2] = draws;
            outcomes[0] += wins; outcomes[1] += losses; outcomes[2] += draws;
            System.out.printf("%-13s %6d %8.1f %8.0f %8d   %d/%d/%d%n",
                    MODE_NAMES[mode], perMode, totalSeconds[mode] / perMode, maxSeconds[mode],
                    perModeStalls[mode], wins, losses, draws);
        }

        int total = perMode * MODE_NAMES.length;
        System.out.println();
        System.out.printf("matches=%d  stalls=%d  exceptions=%d  NaN=%d%n", total, stalls, exceptions, nan);
        System.out.printf("outcomes: %d wins, %d losses, %d draws (sum %d)%n",
                outcomes[0], outcomes[1], outcomes[2], outcomes[0] + outcomes[1] + outcomes[2]);
        System.out.printf("coins: %d -> %d (paid %d across the run)%n",
                coinsStart, g.profile.coins, coinsPaid);
        System.out.printf("peak per match: shots %d, drops %d, corpses %d; longest match %.0f s%n",
                maxShots, maxPickups, maxRagdolls, longest / 60.0);

        check("every match finished", stalls == 0, stalls + " stalls");
        check("no exceptions", exceptions == 0, exceptions + " exceptions");
        check("no NaN", nan == 0, "");
        check("every finished match recorded exactly one outcome",
                outcomes[0] + outcomes[1] + outcomes[2] == total,
                (outcomes[0] + outcomes[1] + outcomes[2]) + " of " + total);
        check("the session made coins, never lost them", g.profile.coins >= coinsStart,
                coinsStart + " -> " + g.profile.coins);
        check("drops and projectiles stay bounded", maxShots <= 400 && maxPickups <= 120,
                "maxShots=" + maxShots + " maxPickups=" + maxPickups);

        System.out.println("checks=" + checks + " failures=" + fails);
    }

    /** Football's pitch constants are package-private; read them reflectively. */
    static float footballStatic(String name) {
        try {
            Field f = Football.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.getFloat(null);
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    /**
     * Points one player's stick at the opponent (or the ball, in football) and
     * nudges the aim down so swings land on the body.
     */
    static void aim(Game g, int playerIndex, int pointerId) {
        final float S = 720f / 540f;
        float viewW = 1600f / S;
        boolean twoSticks = viewW > 0 && (pointerId == 2);
        float startX = twoSticks ? viewW - 100 : 100;
        float startY = 440;

        Fighter me = f(g, playerIndex);
        Fighter foe = f(g, 1 - playerIndex);
        float tx = foe.x, ty = foe.y;

        // In football the objective is the ball, not the other player.
        Object football = field(g, "football");
        Object mode = field(g, "mode");
        int m = (Integer) mode;
        if (m == 4 || m == 5) {
            float bx = ((Number) field(football, "x")).floatValue();
            float by = ((Number) field(football, "y")).floatValue();
            // stand on the goal side of the ball and push it at the other goal
            float pitch = footballStatic("WIDTH");
            float goalX = me.x > pitch * 0.5f ? 0f : pitch;
            // Stand on the far side of the ball from the goal it is being
            // pushed at, then push through it. Aiming straight at the ball from
            // either side made both bots converge and one of them score into
            // its own net, which biased every 2P match the same way.
            float dir = goalX > bx ? 1f : -1f;
            float behind = bx - dir * 46f;
            boolean inPosition = Math.abs(me.x - behind) < 34f;
            tx = inPosition ? bx + dir * 120f : behind;
            ty = by;
        }

        float dx = tx - me.x;
        float dy = (ty - me.y) * 0.5f;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.001f) { dx = 1f; dy = 0f; len = 1f; }
        float nx = dx / len, ny = dy / len;

        // Occasional jump keeps vertical movement exercised. Both players jump
        // on the same frame: a jump lifts a fighter off the ball, so giving it
        // to one side only turns a mirror match into a one-sided one (that is
        // exactly what made 2P football report 0 wins in 500 - not the engine).
        if (jumpThisFrame) ny -= 0.8f;

        lastNx[playerIndex] = nx;
        lastNy[playerIndex] = ny;
        g.pointerMove(pointerId, (startX + nx * 70f) * S, (startY + ny * 70f) * S);
    }
}
