import android.content.Context;
import android.graphics.Canvas;
import com.arena.duelist.*;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.lang.reflect.*;
import java.util.ArrayList;
import raster.RasterDump;

/**
 * Deterministic regression suite for gameplay, physics, AI, rendering and UI
 * state defects discovered during the 0.3.12 deep audit.
 */
public final class BugRegressions {
    static int checks = 0, fails = 0;

    static void check(String name, boolean ok, String detail) {
        checks++;
        if (!ok) {
            fails++;
            System.out.println("FAIL " + name + "  [" + detail + "]");
        }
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

    static Object field(Object o, String n) {
        try {
            Field f = o.getClass().getDeclaredField(n);
            f.setAccessible(true);
            return f.get(o);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static void setField(Object o, String n, Object v) {
        try {
            Field f = o.getClass().getDeclaredField(n);
            f.setAccessible(true);
            f.set(o, v);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static Game boot(int w, int h) {
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) {}
            public void setBright(boolean on) {}
            public void vibrate(int ms) {}
            public void sfx(int id) {}
        });
        g.resize(w, h);
        return g;
    }

    public static void main(String[] args) throws Exception {
        testOneWayRagdollJump();
        testSurvivalAndBossHaveNoRoundTimeout();
        testSpawnAndTransitionFacing();
        testCpuFlankHazardEscape();
        testGhostBlinkAlpha();
        testIframeInvulnerabilityAndDamageReturn();
        testHomingBoltAngleTracksVelocity();
        testFootballCrossbarInsideGoalBounce();
        testOpponentSkinContrastAndBackHygiene();
        testMidAirRagdollRecovery();
        System.out.println("checks=" + checks + " failures=" + fails);
    }

    /** 1. Jumping up through thin one-way ledges must never eject ragdoll joints sideways. */
    static void testOneWayRagdollJump() {
        Maps.Arena sky = Maps.ALL[3]; // Sky Temple: thin ledge (900..1360, top=460, h=22)
        Fighter f = new Fighter(0, "P1", 1100f, 610f, false);
        f.reset(1100f, 610f);
        f.spawnT = 0f;
        for (int i = 0; i < 10; i++) {
            f.input(0f, 1f, 0f, false, false, false);
            f.update(1f / 60f, sky, true, true);
        }
        f.input(0f, 1f, -1f, true, false, false);
        f.update(1f / 60f, sky, true, true);
        float maxJointOffset = 0f;
        for (int i = 0; i < 60; i++) {
            f.input(0f, 1f, 0f, false, false, false);
            f.update(1f / 60f, sky, true, true);
            for (int j = 0; j < Ragdoll.N; j++) {
                maxJointOffset = Math.max(maxJointOffset, Math.abs(f.body.x[j] - f.x));
            }
        }
        check("jumping through one-way ledge does not teleport ragdoll horizontally",
                maxJointOffset < 42f, "maxJointOffset=" + maxJointOffset);
    }

    /** 2. Survival and Boss Tournament must never expire on the 90s duel roundClock. */
    static void testSurvivalAndBossHaveNoRoundTimeout() {
        Game bossGame = boot(1600, 720);
        invoke(bossGame, "debugStartMatch", new Class<?>[]{int.class, int.class}, 3, 0);
        invoke(bossGame, "debugStartFight", new Class<?>[]{});
        Fighter bp = (Fighter) invoke(bossGame, "debugFighter", new Class<?>[]{int.class}, 0);
        Fighter bb = (Fighter) invoke(bossGame, "debugFighter", new Class<?>[]{int.class}, 1);
        bb.cpu = false;
        for (int i = 0; i < 60 * 100; i++) {
            bp.health = bp.maxHealth;
            bb.health = bb.maxHealth;
            bossGame.tick(1f / 60f);
        }
        int bossPhase = (Integer) invoke(bossGame, "debugPhase", new Class<?>[]{});
        int defeated = (Integer) invoke(bossGame, "debugBossesDefeated", new Class<?>[]{});
        check("boss fight stays in PH_FIGHT past 90s without replacing IRONCLAD",
                bossPhase == 1 && "IRONCLAD".equals(bb.name) && defeated == 0,
                "phase=" + bossPhase + " boss=" + bb.name + " defeated=" + defeated);

        Game survGame = boot(1600, 720);
        invoke(survGame, "debugStartMatch", new Class<?>[]{int.class, int.class}, 2, 0);
        invoke(survGame, "debugStartFight", new Class<?>[]{});
        Fighter sp = (Fighter) invoke(survGame, "debugFighter", new Class<?>[]{int.class}, 0);
        Fighter se = (Fighter) invoke(survGame, "debugFighter", new Class<?>[]{int.class}, 1);
        se.cpu = false;
        for (int i = 0; i < 60 * 100; i++) {
            sp.health = sp.maxHealth;
            se.health = se.maxHealth;
            survGame.tick(1f / 60f);
        }
        int survPhase = (Integer) invoke(survGame, "debugPhase", new Class<?>[]{});
        int survScreen = (Integer) invoke(survGame, "debugScreen", new Class<?>[]{});
        check("survival fight stays active past 90s without round timeout",
                survScreen == 5 && survPhase == 1,
                "screen=" + survScreen + " phase=" + survPhase);
    }

    /** 3. Right-side fighter spawns and resets facing left (-1) across all modes. */
    static void testSpawnAndTransitionFacing() {
        int[] modes = {0, 1, 2, 3, 4, 5};
        for (int m : modes) {
            Game g = boot(1600, 720);
            invoke(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, m, 0);
            Fighter a = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 0);
            Fighter b = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 1);
            check("mode " + m + " spawns P1 facing right and opponent facing left",
                    a.facing == 1 && a.aimX > 0f && b.facing == -1 && b.aimX < 0f,
                    "a.facing=" + a.facing + " b.facing=" + b.facing + " b.aimX=" + b.aimX);
        }
    }

    /** 4. CPU hazardEscape steers toward center stage on wall-abutting flank hazards. */
    static void testCpuFlankHazardEscape() throws Exception {
        Cpu cpu = new Cpu();
        Method esc = Cpu.class.getDeclaredMethod("hazardEscape", Fighter.class, Maps.Arena.class);
        esc.setAccessible(true);
        for (int m = 0; m < Maps.ALL.length; m++) {
            Maps.Arena arena = Maps.ALL[m];
            for (int i = 0; i < arena.hazards.size(); i++) {
                Maps.Hazard h = arena.hazards.get(i);
                boolean leftWall = h.r.left - arena.bounds.left <= 48f;
                boolean rightWall = arena.bounds.right - h.r.right <= 48f;
                if (!leftWall && !rightWall) continue;
                Fighter me = new Fighter(1, "CPU", h.r.left + 12f, h.r.top - Fighter.FEET, true);
                float dirNearLeft = (Float) esc.invoke(cpu, me, arena);
                me.x = h.r.right - 12f;
                float dirNearRight = (Float) esc.invoke(cpu, me, arena);
                if (leftWall && !rightWall) {
                    check(arena.name + " left-flank hazard always escapes right",
                            dirNearLeft > 0f && dirNearRight > 0f,
                            "nearLeft=" + dirNearLeft + " nearRight=" + dirNearRight);
                } else if (rightWall && !leftWall) {
                    check(arena.name + " right-flank hazard always escapes left",
                            dirNearLeft < 0f && dirNearRight < 0f,
                            "nearLeft=" + dirNearLeft + " nearRight=" + dirNearRight);
                }
            }
        }
    }

    /** 5. Spawn/iframe blink frames actually render skeleton strokes with reduced alpha. */
    static void testGhostBlinkAlpha() throws Exception {
        File tmp = File.createTempFile("ghost", ".txt");
        tmp.deleteOnExit();
        RasterDump dump = new RasterDump(tmp.getAbsolutePath(), 800, 600);
        Canvas.SINK = dump;
        try {
            Painter painter = new Painter(new Canvas());
            Fighter f = new Fighter(0, "P1", 400f, 400f, false);
            f.iframes = 0.22f; // (int)(0.22 * 20) == 4 (even -> ghost = true)
            f.spawnT = 0f;
            f.draw(painter);
        } finally {
            dump.close();
            Canvas.SINK = null;
        }
        int minLineAlpha = 255;
        BufferedReader br = new BufferedReader(new FileReader(tmp));
        String line;
        while ((line = br.readLine()) != null) {
            if (line.startsWith("LINE ")) {
                String[] parts = line.split(" ");
                long argb = Long.parseLong(parts[7], 16);
                int a = (int) ((argb >>> 24) & 0xFF);
                if (a > 0 && a < minLineAlpha) minLineAlpha = a;
            }
        }
        br.close();
        tmp.delete();
        check("iframe ghost blink renders translucent skeleton strokes (alpha ~120)",
                minLineAlpha >= 115 && minLineAlpha <= 125, "minLineAlpha=" + minLineAlpha);
    }

    /** 6. Iframes ignore melee/projectile hits cleanly; damage() returns exact HP lost. */
    static void testIframeInvulnerabilityAndDamageReturn() {
        Game g = boot(1600, 720);
        invoke(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, 1, 0);
        invoke(g, "debugStartFight", new Class<?>[]{});
        Fighter a = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 0);
        Fighter b = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 1);
        a.spawnT = b.spawnT = 0f;
        b.iframes = 0.5f;
        float dealtIframe = b.damage(25f, 300f, -100f, false);
        check("damage during iframes returns 0 and leaves HP untouched",
                dealtIframe == 0f && b.health == 100f, "dealt=" + dealtIframe + " hp=" + b.health);

        b.iframes = 0f;
        b.shieldOn = true;
        b.shield = 100f;
        float dealtShield = b.damage(20f, 200f, -80f, false);
        check("shielded damage absorbs 94% and does not set hurtT lockout",
                Math.abs(dealtShield - 1.2f) < 0.01f && Math.abs(b.health - 98.8f) < 0.01f
                        && b.hurtT == 0f && b.shieldOn,
                "dealt=" + dealtShield + " hp=" + b.health + " hurtT=" + b.hurtT);

        b.shieldOn = false;
        b.knockDown(100f, -120f);
        float hpBeforeDown = b.health;
        float dealtDown = b.damage(20f, 100f, -80f, false);
        check("downed damage returns exact 50% damage",
                Math.abs(dealtDown - 10f) < 0.01f && Math.abs((hpBeforeDown - b.health) - 10f) < 0.01f,
                "dealt=" + dealtDown);
    }

    /** 7. Homing wand projectiles rotate their visual angle as velocity curves. */
    @SuppressWarnings("unchecked")
    static void testHomingBoltAngleTracksVelocity() {
        Game g = boot(1600, 720);
        invoke(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, 1, 3);
        invoke(g, "debugStartFight", new Class<?>[]{});
        Fighter a = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 0);
        Fighter b = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 1);
        a.spawnT = b.spawnT = 0f;
        a.x = 500f; a.y = 550f;
        b.x = 550f; b.y = 260f;
        a.giveWeapon(Weapons.WAND);
        a.cooldown = 0f;
        a.input(0f, 1f, 0f, false, true, false);
        for (int i = 0; i < 18; i++) g.tick(1f / 60f);
        ArrayList<Projectile> shots = (ArrayList<Projectile>) field(g, "shots");
        boolean aligned = false;
        for (int i = 0; i < shots.size(); i++) {
            Projectile p = shots.get(i);
            if (p.special == 2) {
                float velAngle = (float) Math.atan2(p.vy, p.vx);
                aligned = Math.abs(p.vy) > 80f && Math.abs(p.angle - velAngle) < 0.02f;
            }
        }
        check("homing wand bolt angle tracks curved velocity vector", aligned, "shots=" + shots.size());
    }

    /** 8. Ball inside goal mouth hitting underside of crossbar bounces down, not out to x=RADIUS. */
    static void testFootballCrossbarInsideGoalBounce() {
        Game g = boot(1600, 720);
        invoke(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, 5, 0);
        invoke(g, "debugStartFight", new Class<?>[]{});
        Football ball = (Football) invoke(g, "debugFootball", new Class<?>[]{});
        Fighter p1 = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 0);
        Fighter p2 = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 1);
        p1.x = 700f; p2.x = 900f;
        Fighter[] players = new Fighter[]{p1, p2};
        setField(ball, "x", 4f);
        setField(ball, "y", 492.5f);
        setField(ball, "vx", -320f);
        setField(ball, "vy", -180f);
        int scorer = -1;
        float maxX = -999f;
        for (int i = 0; i < 30 && scorer < 0; i++) {
            scorer = (Integer) invoke(ball, "update", new Class<?>[]{float.class, Fighter[].class},
                    1f / 60f, players);
            maxX = Math.max(maxX, (Float) field(ball, "x"));
        }
        check("bar-down shot inside goal mouth bounces downward into goal instead of teleporting out",
                scorer == 1 && maxX < 10f, "scorer=" + scorer + " maxX=" + maxX);
    }

    /** 9. Yellow P1 skin avoids identical yellow CPU/P2; backPressed clears transient flags. */
    static void testOpponentSkinContrastAndBackHygiene() throws Exception {
        Game g = boot(1600, 720);
        g.profile.skinColor = 0xFFFFE52E;
        invoke(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, 0, 0);
        Fighter a = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 0);
        Fighter b = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 1);
        check("yellow P1 skin gives opponent a contrasting color",
                a.color == 0xFFFFE52E && b.color != 0xFFFFE52E,
                "a=" + Integer.toHexString(a.color) + " b=" + Integer.toHexString(b.color));

        Game nav = boot(1600, 720);
        setField(nav, "screen", 3);
        setField(nav, "confirmReset", true);
        setField(nav, "mapsFromLoadout", true);
        nav.backPressed();
        boolean cr = (Boolean) field(nav, "confirmReset");
        boolean ml = (Boolean) field(nav, "mapsFromLoadout");
        check("backPressed clears confirmReset and mapsFromLoadout",
                !cr && !ml, "confirmReset=" + cr + " mapsFromLoadout=" + ml);
    }

    /** 10. Recovering from knockdown high in mid-air does not mark fighter onGround. */
    static void testMidAirRagdollRecovery() {
        Game g = boot(1600, 720);
        invoke(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, 1, 0);
        invoke(g, "debugStartFight", new Class<?>[]{});
        Fighter f = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 0);
        f.spawnT = 0f;
        f.x = 700f;
        f.y = 180f;
        f.onGround = false;
        f.knockDown(0f, -50f);
        f.body.x[Ragdoll.HIPS] = 700f;
        f.body.y[Ragdoll.HIPS] = 180f;
        invoke(g, "recoverFromRagdoll", new Class<?>[]{Fighter.class}, f);
        check("mid-air ragdoll recovery leaves onGround false",
                !f.down && !f.onGround, "down=" + f.down + " onGround=" + f.onGround);
    }
}
