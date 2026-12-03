import android.content.Context;
import android.graphics.Canvas;
import android.media.SoundPool;
import android.speech.tts.TextToSpeech;
import android.view.MotionEvent;
import android.view.View;
import com.arena.duelist.*;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.lang.reflect.*;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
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
        testDailyBountyLobbyRestoration();
        testCustomArenaRoundTripAndValidation();
        testSpawnIsNeverInsideAHazard();
        testFocusLossPausesOnTheLoopThreadWithoutSaving();
        testImpactSoundIsNotSwallowedByItsOwnWhoosh();
        testEvadeDoubleMoveGestures();
        testCancelledEvadeComboReset();
        testTeslaArcShieldBreakBookkeeping();
        testKeepAwakeAndFramePacing();
        testActivityKeepAwakeHost();
        testSoundPoolWaitsForAsyncLoad();
        testTouchDoesNotWaitForGameMonitor();
        testTtsLanguageInitialization();
        testCustomArenaPersistsAcrossRounds();
        testPainterControlOpacityPreservation();
        testDualDrawerIndependentSelectionAndBuy();
        testDailyBountyRematchAndQuitRestoration();
        testFootballFourPlayerKickSafety();
        testMovingPlatformMantleTracking();
        testInputQueueBoundaryCoalescing();
        testSpawnSafeClearOfLaserAndSaw();
        testWavAssetParityAndHeadroom();
        testStereoArenaPanning();
        testGranularAudioSettingsAndFoleyGate();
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

    /** 11. A Daily Bounty must not overwrite the player's normal lobby choices. */
    static void testDailyBountyLobbyRestoration() {
        Game abandoned = boot(1600, 720);
        setField(abandoned, "arenaIndex", 3);
        setField(abandoned, "useCustomArena", true);
        setField(abandoned, "arenaRandom", false);
        setField(abandoned, "battleModifier", 0);
        setField(abandoned, "p2WeaponChoice", 0);
        invoke(abandoned, "startDailyBountyMatch", new Class<?>[]{});
        boolean startedAsBounty = (Boolean) field(abandoned, "dailyBountyActive")
                && (Integer) field(abandoned, "battleModifier") != 0
                && (Integer) field(abandoned, "p2WeaponChoice") != 0;
        check("Daily Bounty applies its challenge modifier/loadout without changing saved lobby yet",
                startedAsBounty, "active=" + field(abandoned, "dailyBountyActive"));
        invoke(abandoned, "act", new Class<?>[]{int.class}, 9); // A_RESTART
        boolean restartStayedBounty = (Boolean) field(abandoned, "dailyBountyActive")
                && "BOUNTY".equals(((Fighter) invoke(abandoned, "debugFighter",
                        new Class<?>[]{int.class}, 1)).name);
        invoke(abandoned, "act", new Class<?>[]{int.class}, 10); // A_QUIT
        boolean restoredAfterQuit = !(Boolean) field(abandoned, "dailyBountyActive")
                && (Integer) field(abandoned, "arenaIndex") == 3
                && (Integer) field(abandoned, "battleModifier") == 0
                && (Integer) field(abandoned, "p2WeaponChoice") == 0
                && (Boolean) field(abandoned, "useCustomArena")
                && !(Boolean) field(abandoned, "arenaRandom");
        check("bounty restart stays in challenge and quitting restores lobby selections",
                restartStayedBounty && restoredAfterQuit,
                "restart=" + restartStayedBounty + " arena=" + field(abandoned, "arenaIndex")
                        + " mod=" + field(abandoned, "battleModifier"));

        Game completed = boot(1600, 720);
        setField(completed, "arenaIndex", 2);
        setField(completed, "arenaRandom", true);
        setField(completed, "battleModifier", 0);
        setField(completed, "p2WeaponChoice", -1);
        invoke(completed, "startDailyBountyMatch", new Class<?>[]{});
        invoke(completed, "finishMatch", new Class<?>[]{});
        check("completing a Daily Bounty restores random arena and default weapon/modifier",
                !(Boolean) field(completed, "dailyBountyActive")
                        && (Integer) field(completed, "arenaIndex") == 2
                        && (Boolean) field(completed, "arenaRandom")
                        && (Integer) field(completed, "battleModifier") == 0
                        && (Integer) field(completed, "p2WeaponChoice") == -1,
                "arena=" + field(completed, "arenaIndex") + " random=" + field(completed, "arenaRandom"));
    }

    /** 12. The editor's maximum platform count survives storage; corrupt geometry is discarded. */
    static void testCustomArenaRoundTripAndValidation() {
        StringBuilder records = new StringBuilder("T,2");
        for (int i = 0; i < Maps.CUSTOM_MAX_PLATFORMS - 1; i++) {
            records.append(";P,").append(250 + i * 90).append(",350,100,22,").append(i % 4);
        }
        Maps.Arena before = Maps.createCustomArena();
        Maps.deserializeCustom(before, records.toString());
        String saved = Maps.serializeCustom(before);
        Maps.Arena after = Maps.createCustomArena();
        Maps.deserializeCustom(after, saved);
        check("custom arena round-trip retains the editor's maximum 17 platforms",
                before.platforms.size() == Maps.CUSTOM_MAX_PLATFORMS
                        && after.platforms.size() == Maps.CUSTOM_MAX_PLATFORMS,
                "before=" + before.platforms.size() + " after=" + after.platforms.size());

        Maps.Arena corrupt = Maps.createCustomArena();
        Maps.deserializeCustom(corrupt,
                "T,0;P,NaN,300,100,22,0;P,2100,300,200,22,0;P,100,300,-40,22,0;"
                        + "P,300,300,80,22,9;H,300,700,100,60,9;G,Infinity,100,600,0,1;"
                        + "M,1100,500,400,650,1;S,1200,400,Infinity,0,100,0,18,1");
        check("custom map parser rejects non-finite, out-of-bounds, and invalid-style geometry",
                corrupt.platforms.size() == 1 && corrupt.hazards.isEmpty()
                        && corrupt.bumpers.isEmpty() && corrupt.lasers.isEmpty() && corrupt.saws.isEmpty(),
                "platforms=" + corrupt.platforms.size() + " hazards=" + corrupt.hazards.size()
                        + " bumpers=" + corrupt.bumpers.size());
    }

    /**
     * 12b. A custom map may paint lava or spikes over a spawn point. Hazards
     * ignore spawn invulnerability, so Crown Rush / Arms Race would respawn the
     * player into an endless instant-death loop. safeSpawnX must step the spawn
     * clear of any hazard, and must leave already-clear spawns untouched.
     */
    static void testSpawnIsNeverInsideAHazard() {
        Maps.Arena clear = Maps.createCustomArena();
        float feet = clear.spawnAy + Fighter.FEET;
        float untouched = Maps.safeSpawnX(clear, clear.spawnAx, feet);
        boolean clearIsClear = true;
        for (int i = 0; i < clear.hazards.size(); i++) {
            android.graphics.RectF r = clear.hazards.get(i).r;
            if (untouched + Fighter.HALF_W > r.left && untouched - Fighter.HALF_W < r.right
                    && feet > r.top && feet - Fighter.FEET - Fighter.HEAD < r.bottom) {
                clearIsClear = false;
            }
        }
        check("a hazard-free spawn point is left where the arena put it",
                Math.abs(untouched - clear.spawnAx) < 1f && clearIsClear,
                "x=" + untouched + " spawnA=" + clear.spawnAx);

        Maps.Arena blocked = Maps.createCustomArena();
        blocked.hazards.add(new Maps.Hazard(blocked.spawnAx - 400f, blocked.spawnAy - 40f,
                800f, 120f, Maps.HAZ_LAVA));
        float moved = Maps.safeSpawnX(blocked, blocked.spawnAx, blocked.spawnAy + Fighter.FEET);
        boolean stillInside = false;
        for (int i = 0; i < blocked.hazards.size(); i++) {
            android.graphics.RectF r = blocked.hazards.get(i).r;
            float gy = blocked.spawnAy + Fighter.FEET;
            if (moved + Fighter.HALF_W > r.left && moved - Fighter.HALF_W < r.right
                    && gy > r.top && gy - Fighter.FEET - Fighter.HEAD < r.bottom) {
                stillInside = true;
            }
        }
        check("a spawn point buried in lava is moved clear of it",
                !stillInside && Math.abs(moved - blocked.spawnAx) > 1f,
                "x=" + moved + " spawnA=" + blocked.spawnAx);
    }

    /**
     * 12b. Window focus loss must not do work on the UI thread. The old
     * handler called Game.suspend(), which takes the monitor the render thread
     * holds for a whole frame and runs a full durable profile commit. Now it
     * only raises a flag; the loop applies the pause and no profile write
     * happens at all (onPause still does the single durable commit).
     */
    static void testFocusLossPausesOnTheLoopThreadWithoutSaving() {
        final boolean[] awake = {false};
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { awake[0] = on; }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        });
        g.resize(1600, 720);
        invoke(g, "debugSeed", new Class<?>[]{long.class}, 4242L);
        invoke(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, 0, 0);
        invoke(g, "debugStartFight", new Class<?>[]{});
        Fighter cpu = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 1);
        // The CPU idles for about a second before its first decision, so the
        // live control phase has to outlast the reaction delay.
        float startX = cpu.x;
        for (int i = 0; i < 100; i++) g.tick(1f / 60f);
        boolean cpuMovesWhileLive = Math.abs(cpu.x - startX) > 0.5f;

        int commits = android.content.MemoryPrefs.COMMIT_COUNT;
        int applies = android.content.MemoryPrefs.APPLY_COUNT;
        boolean liveBeforeFlag = awake[0]
                && !(Boolean) invoke(g, "debugPaused", new Class<?>[]{});
        // Exactly what MainActivity.onWindowFocusChanged(false) does now.
        g.requestFocusPause();
        boolean stillLiveUntilTheLoopTicks =
                !(Boolean) invoke(g, "debugPaused", new Class<?>[]{});
        boolean noProfileWrite = android.content.MemoryPrefs.COMMIT_COUNT == commits
                && android.content.MemoryPrefs.APPLY_COUNT == applies;

        g.tick(1f / 60f);
        boolean pausedNow = (Boolean) invoke(g, "debugPaused", new Class<?>[]{});
        boolean keepAwakeDropped = !awake[0];
        float frozenX = cpu.x;
        for (int i = 0; i < 6; i++) g.tick(1f / 60f);
        boolean simFrozen = Math.abs(cpu.x - frozenX) < 0.001f;

        // A pause that is cleared before the loop next ticks must not fire.
        Game g2 = boot(1600, 720);
        invoke(g2, "debugStartMatch", new Class<?>[]{int.class, int.class}, 0, 0);
        invoke(g2, "debugStartFight", new Class<?>[]{});
        g2.requestFocusPause();
        g2.clearFocusPause();
        g2.tick(1f / 60f);
        boolean clearedPauseIgnored = !(Boolean) invoke(g2, "debugPaused", new Class<?>[]{});

        check("focus loss defers the pause to the loop thread and writes no profile",
                liveBeforeFlag && cpuMovesWhileLive && stillLiveUntilTheLoopTicks
                        && pausedNow && keepAwakeDropped && simFrozen && clearedPauseIgnored,
                "live=" + liveBeforeFlag + " moved=" + cpuMovesWhileLive
                        + " deferred=" + stillLiveUntilTheLoopTicks
                        + " paused=" + pausedNow + " awakeDropped=" + keepAwakeDropped
                        + " frozen=" + simFrozen + " cleared=" + clearedPauseIgnored);
        check("focus loss performs zero preference writes on the UI thread", noProfileWrite,
                "commits+" + (android.content.MemoryPrefs.COMMIT_COUNT - commits)
                        + " applies+" + (android.content.MemoryPrefs.APPLY_COUNT - applies));
    }

    /**
     * 12c. A swing whoosh fires the instant the swing starts, so the impact of
     * that same swing arrived within the shared 55 ms window and was dropped.
     * Each sound class now has its own window.
     */
    static void testImpactSoundIsNotSwallowedByItsOwnWhoosh() {
        final int[] played = {0};
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
            public void sfx(int id, float volume, float rate) { played[0]++; }
        });
        g.resize(1600, 720);
        g.profile.sound = true;
        invoke(g, "sfxWhoosh", new Class<?>[]{int.class, float.class, float.class},
                SoundFx.THROW, 0.15f, 1.0f);
        int afterWhoosh = played[0];
        invoke(g, "sfxImpact", new Class<?>[]{int.class, float.class, float.class},
                SoundFx.HIT, 0.4f, 1.0f);
        boolean impactSurvives = afterWhoosh == 1 && played[0] == 2;
        // The class window still coalesces genuine spam inside one frame.
        invoke(g, "sfxImpact", new Class<?>[]{int.class, float.class, float.class},
                SoundFx.HIT, 0.4f, 1.0f);
        boolean sameClassRateLimited = played[0] == 2;
        // ...and reopens once the window elapses.
        for (int i = 0; i < 4; i++) g.tick(1f / 60f);
        invoke(g, "sfxImpact", new Class<?>[]{int.class, float.class, float.class},
                SoundFx.HIT, 0.4f, 1.0f);
        boolean windowReopens = played[0] == 3;
        // A cue is independent of both.
        invoke(g, "sfxCue", new Class<?>[]{int.class, float.class, float.class},
                SoundFx.CLICK, 0.3f, 0.72f);
        boolean cueIndependent = played[0] == 4;
        check("an impact is audible in the same frame as its own whoosh, with per-class rate limits",
                impactSurvives && sameClassRateLimited && windowReopens && cueIndependent,
                "whoosh+impact=" + impactSurvives + " limited=" + sameClassRateLimited
                        + " reopen=" + windowReopens + " cue=" + cueIndependent);
    }

    /** 13. Practical-size double flicks and held nudges both produce a lateral evade. */
    static void testEvadeDoubleMoveGestures() {
        final float scale = 720f / 540f;
        Game flick = boot(1600, 720);
        invoke(flick, "debugStartMatch", new Class<?>[]{int.class, int.class}, 0, 0);
        invoke(flick, "debugStartFight", new Class<?>[]{});
        Fighter flickFighter = (Fighter) invoke(flick, "debugFighter", new Class<?>[]{int.class}, 0);
        flickFighter.spawnT = 0f;
        flick.pointerDown(1, 160 * scale, 440 * scale);
        flick.pointerMove(1, 136 * scale, 440 * scale); // 24 px, less than half a stick radius
        for (int i = 0; i < 12; i++) flick.tick(1f / 60f); // 0.20 s first flick
        flick.pointerUp(1, 136 * scale, 440 * scale);
        for (int i = 0; i < 6; i++) flick.tick(1f / 60f);
        flick.pointerDown(2, 160 * scale, 440 * scale);
        flick.pointerMove(2, 136 * scale, 440 * scale);
        flick.tick(1f / 60f);
        boolean flickEvaded = flickFighter.evadeT > 0f && flickFighter.evadeDir == -1;

        Game nudge = boot(1600, 720);
        invoke(nudge, "debugStartMatch", new Class<?>[]{int.class, int.class}, 0, 0);
        invoke(nudge, "debugStartFight", new Class<?>[]{});
        Fighter nudgeFighter = (Fighter) invoke(nudge, "debugFighter", new Class<?>[]{int.class}, 0);
        nudgeFighter.spawnT = 0f;
        nudge.pointerDown(3, 160 * scale, 440 * scale);
        nudge.pointerMove(3, 136 * scale, 440 * scale);
        for (int i = 0; i < 4; i++) nudge.tick(1f / 60f);
        nudge.pointerMove(3, 160 * scale, 440 * scale);
        nudge.tick(1f / 60f);
        for (int i = 0; i < 6; i++) nudge.tick(1f / 60f);
        nudge.pointerMove(3, 136 * scale, 440 * scale);
        nudge.tick(1f / 60f);
        boolean nudgeEvaded = nudgeFighter.evadeT > 0f && nudgeFighter.evadeDir == -1;
        check("small, realistic left double-flick and held-thumb double-nudge both evade",
                flickEvaded && nudgeEvaded,
                "flick=" + flickFighter.evadeT + " nudge=" + nudgeFighter.evadeT);
        flick.pointerCancel();
        nudge.pointerCancel();
    }

    /** 14. OS-cancelled input must discard a half-complete evade double-flick. */
    static void testCancelledEvadeComboReset() {
        final float scale = 720f / 540f;
        Game g = boot(1600, 720);
        invoke(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, 0, 0);
        invoke(g, "debugStartFight", new Class<?>[]{});
        Fighter p = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 0);
        p.spawnT = 0f;
        g.pointerDown(1, 100 * scale, 440 * scale);
        g.pointerMove(1, 160 * scale, 440 * scale);
        g.tick(1f / 60f);
        g.pointerMove(1, 100 * scale, 440 * scale);
        g.tick(1f / 60f);
        g.pointerCancel();
        g.pointerDown(2, 100 * scale, 440 * scale);
        g.tick(1f / 60f);
        g.pointerMove(2, 160 * scale, 440 * scale);
        g.tick(1f / 60f);
        check("a cancelled first evade flick cannot combine with a fresh gesture",
                p.evadeT <= 0f, "evadeT=" + p.evadeT);
        g.pointerCancel();
    }

    /** 15. Tesla Arc's second target is recorded as shield-breaking before damage mutates the shield. */
    @SuppressWarnings("unchecked")
    static void testTeslaArcShieldBreakBookkeeping() {
        Game g = boot(1600, 720);
        invoke(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, 6, 0); // Party Brawl
        invoke(g, "debugStartFight", new Class<?>[]{});
        Maps.Arena testArena = Maps.createCustomArena();
        Maps.resetCustomArena(testArena, true);
        invoke(g, "debugSetArena", new Class<?>[]{Maps.Arena.class}, testArena);
        Fighter owner = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 0);
        Fighter direct = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 1);
        Fighter chained = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 2);
        Fighter distant = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 3);
        Fighter[] players = {owner, direct, chained, distant};
        for (int i = 0; i < players.length; i++) {
            Fighter f = players[i];
            f.dead = false;
            f.down = false;
            f.iframes = 0f;
            f.spawnT = 0f;
            f.health = f.maxHealth = 100;
            f.team = i;
            f.shieldOn = false;
            f.shield = 0f;
            f.x = 300f + 300f * i;
            f.y = 500f;
        }
        owner.x = 300f;
        direct.x = 600f;
        chained.x = 700f;
        distant.x = 1400f;
        chained.shieldOn = true;
        chained.shield = 0.01f;
        owner.giveWeapon(Weapons.TESLA_COIL);
        Projectile shot = new Projectile(Weapons.TESLA_COIL, owner.id, direct.x, direct.y - 6f, 0f, 0f);
        shot.vx = 0f;
        shot.vy = 0f;
        shot.life = 2f;
        ArrayList<Projectile> shots = (ArrayList<Projectile>) field(g, "shots");
        shots.add(shot);
        invoke(g, "updateShots", new Class<?>[]{float.class}, 1f / 60f);
        check("Tesla Arc chain that breaks a shield increments the match shield-break count",
                chained.shieldBroken && (Integer) field(g, "matchShieldsBroken") == 1,
                "shieldBroken=" + chained.shieldBroken + " count=" + field(g, "matchShieldsBroken"));
    }

    /** 16. Match activity drives keep-awake and active/idle render pacing. */
    static void testKeepAwakeAndFramePacing() {
        final boolean[] awake = {false};
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String text) { }
            public void setBright(boolean on) { awake[0] = on; }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        });
        g.resize(1600, 720);
        invoke(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, 0, 0);
        boolean activePolicy = awake[0]
                && (Boolean) invoke(g, "wantsHighFrameRate", new Class<?>[]{});
        g.suspend();
        boolean idlePolicy = !awake[0]
                && !(Boolean) invoke(g, "wantsHighFrameRate", new Class<?>[]{});
        Method interval;
        long activeNs;
        long idleNs;
        try {
            interval = GameView.class.getDeclaredMethod("targetFrameIntervalNs", boolean.class);
            interval.setAccessible(true);
            activeNs = (Long) interval.invoke(null, true);
            idleNs = (Long) interval.invoke(null, false);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        check("active play keeps the display awake and uses 60 Hz; idle screens throttle to 30 Hz",
                activePolicy && idlePolicy && activeNs == 16_666_666L && idleNs == 33_333_333L,
                "active=" + activePolicy + " idle=" + idlePolicy
                        + " intervalsNs=" + activeNs + "/" + idleNs);
    }

    /** 17. The Activity maps game-thread policy changes to its view and window safely. */
    static void testActivityKeepAwakeHost() {
        MainActivity owner = new MainActivity();
        setField(owner, "instance", owner);
        GameView first = new GameView(owner);
        setField(owner, "view", first);
        invoke(owner, "keepBright", new Class<?>[]{View.class, boolean.class}, first, true);
        int keepFlag = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        boolean active = first.isKeepScreenOn() && (owner.getWindow().getFlags() & keepFlag) != 0;
        invoke(owner, "keepBright", new Class<?>[]{View.class, boolean.class}, first, false);
        boolean cleared = !first.isKeepScreenOn() && (owner.getWindow().getFlags() & keepFlag) == 0;

        GameView replacement = new GameView(owner);
        setField(owner, "view", replacement);
        invoke(owner, "keepBright", new Class<?>[]{View.class, boolean.class}, first, true);
        boolean staleViewIgnored = !first.isKeepScreenOn()
                && (owner.getWindow().getFlags() & keepFlag) == 0;
        setField(owner, "instance", null);
        check("Activity applies keep-awake to the current game view/window and clears stale requests",
                active && cleared && staleViewIgnored,
                "active=" + active + " cleared=" + cleared + " stale=" + staleViewIgnored);
    }

    /** 18. SoundPool samples remain silent until their asynchronous load succeeds. */
    static void testSoundPoolWaitsForAsyncLoad() {
        SoundFx.release();
        SoundFx.setEnabled(true);
        Context.CACHE_DIR_CALL_COUNT = 0;
        SoundFx.init(new Context());
        SoundPool first = SoundPool.lastCreated();
        SoundFx.play(SoundFx.HIT);
        boolean blockedUntilLoaded = first != null && first.playCount == 0;
        first.simulateLoadComplete(1, 0);
        SoundFx.play(SoundFx.HIT);
        boolean successfulSamplePlayed = first.playCount == 1 && first.lastPlayedId == 1;
        first.simulateLoadComplete(2, -1);
        SoundFx.play(SoundFx.KO);
        boolean failedSampleStayedSilent = first.playCount == 1;
        SoundFx.setEnabled(false);
        first.simulateLoadComplete(5, 0);
        SoundFx.play(SoundFx.PICKUP);
        boolean disabledSampleStayedSilent = first.playCount == 1;
        SoundFx.setEnabled(true);

        SoundFx.init(new Context());
        SoundPool replacement = SoundPool.lastCreated();
        first.simulateLoadComplete(3, 0); // stale completion from the released pool
        SoundFx.play(SoundFx.HIT);
        boolean stalePoolIgnored = replacement != first && replacement.playCount == 0;
        replacement.simulateLoadComplete(1, 0);
        SoundFx.play(SoundFx.HIT);
        boolean replacementSamplePlayed = replacement.playCount == 1;
        SoundFx.release();
        SoundFx.play(SoundFx.HIT);
        check("packaged SFX startup performs no cache synthesis or file I/O",
                Context.CACHE_DIR_CALL_COUNT == 0,
                "cacheDirCalls=" + Context.CACHE_DIR_CALL_COUNT);
        check("SoundPool gates play on successful current-pool loads and enabled state",
                blockedUntilLoaded && successfulSamplePlayed && failedSampleStayedSilent
                        && disabledSampleStayedSilent && stalePoolIgnored && replacementSamplePlayed
                        && replacement.playCount == 1,
                "beforeLoad=" + blockedUntilLoaded + " loaded=" + successfulSamplePlayed
                        + " failed=" + failedSampleStayedSilent + " disabled=" + disabledSampleStayedSilent
                        + " stale=" + stalePoolIgnored + " replacement=" + replacement.playCount);
    }

    /** 19. UI pointer callbacks enqueue without waiting for simulation/render ownership. */
    static void testTouchDoesNotWaitForGameMonitor() throws Exception {
        final GameView view = new GameView(new Context());
        final Game lockedGame = view.game();
        final CountDownLatch monitorHeld = new CountDownLatch(1);
        Thread holder = new Thread(new Runnable() {
            @Override public void run() {
                synchronized (lockedGame) {
                    monitorHeld.countDown();
                    try {
                        Thread.sleep(240L);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        }, "game-monitor-test");
        holder.start();
        boolean ready = monitorHeld.await(1L, TimeUnit.SECONDS);
        long start = System.nanoTime();
        view.onTouchEvent(new MotionEvent(MotionEvent.ACTION_DOWN,
                new int[]{7}, new float[]{120f}, new float[]{220f}));
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        holder.join(1000L);
        check("UI touch queue never waits behind Game's render/simulation monitor",
                ready && elapsedMs < 100L,
                "ready=" + ready + " elapsedMs=" + elapsedMs);
    }

    /** 20. Voice readiness requires a successful language, with a device-locale fallback. */
    static void testTtsLanguageInitialization() {
        MainActivity fallbackActivity = new MainActivity();
        setField(fallbackActivity, "instance", fallbackActivity);
        TextToSpeech.nextInitStatus = TextToSpeech.SUCCESS;
        TextToSpeech.nextPrimaryLanguageStatus = TextToSpeech.LANG_MISSING_DATA;
        TextToSpeech.nextFallbackLanguageStatus = TextToSpeech.LANG_COUNTRY_AVAILABLE;
        TextToSpeech.nextSpeechRateStatus = TextToSpeech.SUCCESS;
        invoke(fallbackActivity, "initTts", new Class<?>[]{});
        boolean fallbackReady = (Boolean) field(fallbackActivity, "ttsReady")
                && field(fallbackActivity, "tts") == TextToSpeech.lastCreated;

        MainActivity unsupportedActivity = new MainActivity();
        setField(unsupportedActivity, "instance", unsupportedActivity);
        TextToSpeech.nextInitStatus = TextToSpeech.SUCCESS;
        TextToSpeech.nextPrimaryLanguageStatus = TextToSpeech.LANG_NOT_SUPPORTED;
        TextToSpeech.nextFallbackLanguageStatus = TextToSpeech.LANG_MISSING_DATA;
        invoke(unsupportedActivity, "initTts", new Class<?>[]{});
        boolean unsupportedStaysNotReady = !(Boolean) field(unsupportedActivity, "ttsReady");

        MainActivity failedActivity = new MainActivity();
        setField(failedActivity, "instance", failedActivity);
        TextToSpeech.nextInitStatus = TextToSpeech.ERROR;
        invoke(failedActivity, "initTts", new Class<?>[]{});
        boolean initFailureStaysNotReady = !(Boolean) field(failedActivity, "ttsReady");
        invoke(failedActivity, "onDestroy", new Class<?>[]{});

        TextToSpeech.nextInitStatus = TextToSpeech.ERROR;
        TextToSpeech.nextPrimaryLanguageStatus = TextToSpeech.ERROR;
        TextToSpeech.nextFallbackLanguageStatus = TextToSpeech.ERROR;
        TextToSpeech.nextSpeechRateStatus = TextToSpeech.ERROR;
        check("TTS falls back to a supported device language and rejects unsupported/init-failed states",
                fallbackReady && unsupportedStaysNotReady && initFailureStaysNotReady,
                "fallback=" + fallbackReady + " unsupported=" + unsupportedStaysNotReady
                        + " initFailure=" + initFailureStaysNotReady);
    }

    /** 21. Custom Arena must remain active across round 2+ transitions. */
    static void testCustomArenaPersistsAcrossRounds() {
        Game g = boot(1600, 720);
        Maps.Arena custom = (Maps.Arena) field(g, "customArena");
        setField(g, "useCustomArena", true);
        setField(g, "arenaRandom", false);
        invoke(g, "resetMatch", new Class<?>[]{int.class, int.class, boolean.class}, 0, 2, true);
        boolean round1Custom = field(g, "arena") == custom;
        setField(g, "roundWinsA", 1);
        invoke(g, "nextRound", new Class<?>[]{});
        boolean round2Custom = field(g, "arena") == custom;
        check("custom arena persists across round transitions instead of reverting to stock map",
                round1Custom && round2Custom,
                "round1=" + round1Custom + " round2=" + round2Custom);
    }

    /** 22. Painter alpha must survive weapon/skill glyph rendering for HUD opacity. */
    static void testPainterControlOpacityPreservation() {
        Painter p = new Painter(new Canvas());
        p.alpha(120);
        Weapons.drawSkillGlyph(p, Weapons.TITAN_GAUNTLET, 100f, 100f, 1f, true);
        int afterSkill = p.currentAlpha();
        Weapons.drawAttackGlyph(p, Weapons.PISTOL, 100f, 100f, 1f, true);
        int afterAtk = p.currentAlpha();
        Weapons.icon(p, Weapons.DUAL_SABERS, 100f, 100f, 1f, 0xFF38BDF8);
        int afterIcon = p.currentAlpha();
        int scaled = (p.applyAlpha(0xFFFFD166) >>> 24) & 0xFF;
        check("weapon/skill glyph helpers preserve caller Painter alpha and scale stroke alpha",
                afterSkill == 120 && afterAtk == 120 && afterIcon == 120 && scaled == 120,
                "skill=" + afterSkill + " atk=" + afterAtk + " icon=" + afterIcon + " scaled=" + scaled);
    }

    /** 23. Dual lobby drawers keep P1/P2 cursors and purchases independent. */
    static void testDualDrawerIndependentSelectionAndBuy() {
        Game g = boot(1600, 720);
        Profile prof = (Profile) field(g, "profile");
        prof.coins = 5000;
        prof.starter = Weapons.FIST;
        setField(g, "screen", 8); // S_LOADOUT
        setField(g, "p1WeaponsOpen", true);
        setField(g, "p2WeaponsOpen", true);
        setField(g, "weaponCursor", Weapons.FIST);
        invoke(g, "act", new Class<?>[]{int.class}, 500 + Weapons.SWORD); // A_P2_WEAPON_BASE + SWORD
        int p1CursorAfterP2Select = (Integer) field(g, "weaponCursor");
        int p2CursorAfterP2Select = (Integer) field(g, "p2WeaponCursor");
        invoke(g, "act", new Class<?>[]{int.class}, 705); // A_P2_WEAPON_BUY
        int p1StarterAfterP2Buy = prof.starter;
        int p2ChoiceAfterP2Buy = (Integer) field(g, "p2WeaponChoice");
        check("P2 drawer selection and purchase never clobber P1 cursor or starter weapon",
                p1CursorAfterP2Select == Weapons.FIST
                        && p2CursorAfterP2Select == Weapons.SWORD
                        && prof.unlocked(Weapons.SWORD)
                        && p1StarterAfterP2Buy == Weapons.FIST
                        && p2ChoiceAfterP2Buy == Weapons.SWORD,
                "p1Cur=" + p1CursorAfterP2Select + " p2Cur=" + p2CursorAfterP2Select
                        + " p1Starter=" + p1StarterAfterP2Buy + " p2Choice=" + p2ChoiceAfterP2Buy);
    }

    /** 24. Daily Bounty rematch re-enters the bounty while preserving original lobby for Quit. */
    static void testDailyBountyRematchAndQuitRestoration() {
        Game g = boot(1600, 720);
        setField(g, "arenaIndex", 4);
        setField(g, "useCustomArena", true);
        invoke(g, "startDailyBountyMatch", new Class<?>[]{});
        setField(g, "playerWon", false);
        invoke(g, "finishMatch", new Class<?>[]{});
        boolean lobbyRestoredAtResult = !(Boolean) field(g, "dailyBountyActive")
                && (Integer) field(g, "arenaIndex") == 4;
        invoke(g, "act", new Class<?>[]{int.class}, 11); // A_REMATCH
        boolean bountyRestarted = (Boolean) field(g, "dailyBountyActive");
        invoke(g, "act", new Class<?>[]{int.class}, 10); // A_QUIT
        boolean lobbyRestoredAfterQuit = !(Boolean) field(g, "dailyBountyActive")
                && (Integer) field(g, "arenaIndex") == 4
                && (Boolean) field(g, "useCustomArena");
        check("Daily Bounty rematch re-runs bounty and subsequent quit still restores original lobby",
                lobbyRestoredAtResult && bountyRestarted && lobbyRestoredAfterQuit,
                "atResult=" + lobbyRestoredAtResult + " rematch=" + bountyRestarted
                        + " afterQuit=" + lobbyRestoredAfterQuit);
    }

    /** 25. Football kick timers safely handle fighter indices 2 and 3. */
    static void testFootballFourPlayerKickSafety() {
        Football fb = new Football();
        invoke(fb, "reset", new Class<?>[]{});
        float bx = (Float) field(fb, "x");
        float by = (Float) field(fb, "y");
        Fighter[] four = new Fighter[4];
        for (int i = 0; i < 4; i++) {
            four[i] = new Fighter(i, "P" + (i + 1), bx, by - 10f, false);
            four[i].reset(bx, by - 10f);
            four[i].spawnT = 0f;
            four[i].vx = 260f;
        }
        boolean safe = true;
        try {
            invoke(fb, "update", new Class<?>[]{float.class, Fighter[].class}, 1f / 60f, four);
        } catch (RuntimeException ex) {
            safe = false;
        }
        check("Football ball collision handles 4 fighters without bounds failure", safe, "");
    }

    /** 26. Mantling onto a moving platform tracks the platform's horizontal delta. */
    static void testMovingPlatformMantleTracking() {
        Maps.Arena stage = Maps.createCustomArena();
        Maps.Platform mover = new Maps.Platform(600f, 500f, 220f, 22f, 0,
                120f, 0f, 2.0f, 0f);
        stage.platforms.add(mover);
        Fighter f = new Fighter(0, "P1", 590f, 505f, false);
        f.reset(590f, 505f);
        f.spawnT = 0f;
        f.onGround = false;
        f.vy = 120f;
        f.facing = 1;
        f.input(1f, 1f, 0f, false, false, false);
        f.update(1f / 60f, stage, true, true);
        boolean grabbed = f.mantleT > 0f;
        float startX = f.x;
        stage.stepMotion(0.5f); // shifts mover right
        f.input(1f, 1f, 0f, false, false, false);
        f.update(1f / 60f, stage, true, true);
        float movedDelta = mover.r.left - 600f;
        check("mantling fighter rides horizontal motion of moving platform",
                grabbed && movedDelta > 10f && (f.x - startX) > movedDelta * 0.8f,
                "grabbed=" + grabbed + " platDx=" + movedDelta + " fighterDx=" + (f.x - startX));
    }

    /** 27. InputQueue coalescing never overwrites a MOVE sample across an UP/DOWN boundary. */
    static void testInputQueueBoundaryCoalescing() throws Exception {
        GameView view = new GameView(new Context());
        Object q = field(view, "inputQueue");
        Class<?> sampleCls = Class.forName("com.arena.duelist.GameView$InputSample");
        Constructor<?> ctor = sampleCls.getDeclaredConstructor();
        ctor.setAccessible(true);
        Object sample = ctor.newInstance();
        Method offer = q.getClass().getDeclaredMethod("offer",
                int.class, int.class, float.class, float.class);
        Method poll = q.getClass().getDeclaredMethod("poll", sampleCls);
        offer.setAccessible(true);
        poll.setAccessible(true);

        offer.invoke(q, 1 /* MOVE */, 0, 10f, 20f);
        offer.invoke(q, 2 /* UP */,   0, 10f, 20f);
        offer.invoke(q, 0 /* DOWN */, 0, 50f, 20f);
        offer.invoke(q, 1 /* MOVE */, 0, 60f, 20f);
        offer.invoke(q, 1 /* MOVE */, 0, 75f, 20f); // coalesces with 60f, NOT 10f!

        poll.invoke(q, sample);
        float firstMoveX = (Float) field(sample, "x");
        poll.invoke(q, sample);
        int upKind = (Integer) field(sample, "kind");
        poll.invoke(q, sample);
        int downKind = (Integer) field(sample, "kind");
        poll.invoke(q, sample);
        float secondMoveX = (Float) field(sample, "x");
        int remaining = (Integer) field(q, "size");
        check("InputQueue coalesces within a gesture without corrupting pre-release MOVE across DOWN",
                firstMoveX == 10f && upKind == 2 && downKind == 0
                        && secondMoveX == 75f && remaining == 0,
                "first=" + firstMoveX + " up=" + upKind + " down=" + downKind
                        + " second=" + secondMoveX + " rem=" + remaining);
    }

    /** 28. safeSpawnX steps clear of active LaserGate and SawBlade hazards placed over spawn. */
    static void testSpawnSafeClearOfLaserAndSaw() {
        Maps.Arena stage = Maps.createCustomArena();
        stage.lasers.add(new Maps.LaserGate(stage.spawnAx, stage.spawnAy - 80f,
                stage.spawnAy + 80f, 0f, 0xFFFF2E63));
        stage.saws.add(new Maps.SawBlade(stage.spawnBx, stage.spawnBy,
                0f, 0f, 1f, 0f, 26f, 0xFFFF9F1C));
        float movedA = Maps.safeSpawnX(stage, stage.spawnAx, stage.spawnAy + Fighter.FEET);
        float movedB = Maps.safeSpawnX(stage, stage.spawnBx, stage.spawnBy + Fighter.FEET);
        check("safeSpawnX steps clear of lasers and sawblades placed on spawn points",
                Math.abs(movedA - stage.spawnAx) > Fighter.HALF_W
                        && Math.abs(movedB - stage.spawnBx) > Fighter.HALF_W,
                "spawnAx=" + stage.spawnAx + "->" + movedA
                        + " spawnBx=" + stage.spawnBx + "->" + movedB);
    }

    /** 29. All 25 packaged res/raw WAVs match 44.1 kHz SoundFx synthesis byte-for-byte. */
    static void testWavAssetParityAndHeadroom() throws Exception {
        Method buildWav = SoundFx.class.getDeclaredMethod("buildWav", int.class);
        buildWav.setAccessible(true);
        boolean allMatch = SoundFx.COUNT == 25;
        String detail = "count=" + SoundFx.COUNT;
        for (int i = 0; i < SoundFx.COUNT; i++) {
            byte[] expected = (byte[]) buildWav.invoke(null, i);
            File asset = new File("app/src/main/res/raw/" + SoundFx.rawName(i) + ".wav");
            if (!asset.isFile()) {
                allMatch = false;
                detail = "missing " + asset.getPath();
                break;
            }
            byte[] actual = java.nio.file.Files.readAllBytes(asset.toPath());
            int sr = (actual[24] & 0xFF) | ((actual[25] & 0xFF) << 8)
                    | ((actual[26] & 0xFF) << 16) | ((actual[27] & 0xFF) << 24);
            if (sr != 44100 || !java.util.Arrays.equals(expected, actual)) {
                allMatch = false;
                detail = SoundFx.rawName(i) + " sr=" + sr + " expLen=" + expected.length
                        + " actLen=" + actual.length;
                break;
            }
        }
        check("all 25 packaged res/raw WAVs are 44.1 kHz and match SoundFx.buildWav byte-for-byte",
                allMatch, detail);

        // Verify MusicEngine produces clean stereo output across modes with headroom
        Method renderTest = MusicEngine.class.getDeclaredMethod(
                "renderTestFrames", short[].class, int.class, float.class);
        renderTest.setAccessible(true);
        short[] stereo = new short[2048 * 2];
        boolean musicOk = true;
        for (int m = MusicEngine.MODE_MENU; m <= MusicEngine.MODE_RESULT; m++) {
            renderTest.invoke(null, stereo, m, 0.85f);
            int peak = 0;
            long diffLR = 0;
            for (int s = 0; s < stereo.length; s += 2) {
                int l = Math.abs((int) stereo[s]);
                int r = Math.abs((int) stereo[s + 1]);
                if (l > peak) peak = l;
                if (r > peak) peak = r;
                diffLR += Math.abs(stereo[s] - stereo[s + 1]);
            }
            if (peak < 150 || peak >= 32700 || diffLR == 0) {
                musicOk = false;
                detail = "mode=" + m + " peak=" + peak + " diffLR=" + diffLR;
                break;
            }
        }
        check("MusicEngine renders clean stereo synthwave across menu, combat and result modes",
                musicOk, detail);
    }

    /** 30. Stereo panning steers left/right across the arena while preserving cross-ear presence. */
    static void testStereoArenaPanning() {
        SoundFx.init(new Context());
        SoundFx.setEnabled(true);
        SoundPool pool = SoundPool.lastCreated();
        pool.simulateLoadComplete(1, 0);
        SoundFx.play(SoundFx.HIT, 1f, 1f, -0.8f);
        boolean panLeftOk = pool.lastLeft > 0.99f && pool.lastRight > 0.2f && pool.lastRight < 0.5f;
        SoundFx.play(SoundFx.HIT, 1f, 1f, 0.8f);
        boolean panRightOk = pool.lastRight > 0.99f && pool.lastLeft > 0.2f && pool.lastLeft < 0.5f;
        SoundFx.release();

        final float[] lastPan = {0f};
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
            public void sfx(int id, float volume, float rate, float pan) { lastPan[0] = pan; }
        });
        g.resize(1600, 720);
        invoke(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, 0, 0);
        invoke(g, "debugStartFight", new Class<?>[]{});
        g.tick(1f / 60f);
        Fighter p1 = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 0);
        Fighter p2 = (Fighter) invoke(g, "debugFighter", new Class<?>[]{int.class}, 1);
        invoke(g, "sfxAt", new Class<?>[]{int.class, float.class, float.class, float.class},
                SoundFx.SLASH, p1.x - 180f, 0.9f, 1.0f);
        float leftFighterPan = lastPan[0];
        invoke(g, "sfxAt", new Class<?>[]{int.class, float.class, float.class, float.class},
                SoundFx.LASER, p2.x + 180f, 0.9f, 1.0f);
        float rightFighterPan = lastPan[0];
        check("stereo panning steers left/right in both SoundFx and live arena coordinates",
                panLeftOk && panRightOk && leftFighterPan < -0.1f && rightFighterPan > 0.1f,
                "poolL=" + panLeftOk + " poolR=" + panRightOk
                        + " arenaL=" + leftFighterPan + " arenaR=" + rightFighterPan);
    }

    /** 31. Granular Settings volume steps, mute/unmute transitions, and foley toggle work cleanly. */
    static void testGranularAudioSettingsAndFoleyGate() {
        final float[] lastVol = {-1f};
        final float[] lastVoiceVol = {-1f};
        final int[] count = {0};
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { lastVoiceVol[0] = 1f; }
            public void announce(String t, float pitch, float volume) { lastVoiceVol[0] = volume; }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { count[0]++; lastVol[0] = 1f; }
            public void sfx(int id, float volume, float rate, float pan) {
                count[0]++;
                lastVol[0] = volume;
            }
        });
        g.resize(1600, 720);
        // Step SFX volume down from 100% -> 80% -> 60%
        invoke(g, "act", new Class<?>[]{int.class}, 947 /* A_SFX_VOL_DOWN */);
        invoke(g, "act", new Class<?>[]{int.class}, 947 /* A_SFX_VOL_DOWN */);
        boolean sfxVol60 = g.profile.sound && Math.abs(g.profile.sfxVolume - 0.60f) < 0.01f
                && Math.abs(lastVol[0] - 0.60f) < 0.01f;
        // Step down 3 more times (60 -> 40 -> 20 -> OFF)
        invoke(g, "act", new Class<?>[]{int.class}, 947);
        invoke(g, "act", new Class<?>[]{int.class}, 947);
        invoke(g, "act", new Class<?>[]{int.class}, 947);
        boolean mutedAtBottom = !g.profile.sound;
        // Step up from OFF -> unmutes at 20%
        invoke(g, "act", new Class<?>[]{int.class}, 948 /* A_SFX_VOL_UP */);
        boolean unmutedAt20 = g.profile.sound && Math.abs(g.profile.sfxVolume - 0.20f) < 0.01f;

        // Step Voice down from 100% -> 80%
        invoke(g, "act", new Class<?>[]{int.class}, 949 /* A_VOICE_VOL_DOWN */);
        boolean voiceVol80 = g.profile.voice && Math.abs(g.profile.voiceVolume - 0.80f) < 0.01f
                && Math.abs(lastVoiceVol[0] - 0.80f) < 0.01f;

        // Step Music up from default 60% -> 80%, then toggle OFF
        invoke(g, "act", new Class<?>[]{int.class}, 954 /* A_MUSIC_VOL_UP */);
        boolean musicVol80 = g.profile.music && Math.abs(g.profile.musicVolume - 0.80f) < 0.01f;
        invoke(g, "act", new Class<?>[]{int.class}, 952 /* A_MUSIC */);
        boolean musicOff = !g.profile.music;

        // Foley gate suppresses whoosh/step foley when disabled while preserving combat impacts
        g.profile.sfxVolume = 1f;
        invoke(g, "act", new Class<?>[]{int.class}, 951 /* A_FEEL_FOLEY */);
        int before = count[0];
        invoke(g, "sfxWhoosh", new Class<?>[]{int.class, float.class, float.class},
                SoundFx.THROW, 0.2f, 1.0f);
        invoke(g, "sfxFoleyAt", new Class<?>[]{int.class, float.class, float.class, float.class},
                SoundFx.STEP, 500f, 0.5f, 1.0f);
        int afterFoley = count[0];
        invoke(g, "sfxImpact", new Class<?>[]{int.class, float.class, float.class},
                SoundFx.SLASH, 0.5f, 1.0f);
        int afterImpact = count[0];
        check("Settings granular SFX/Music/Voice volume steps and Foley toggle gate audio accurately",
                sfxVol60 && mutedAtBottom && unmutedAt20 && voiceVol80 && musicVol80 && musicOff
                        && !g.profile.sfxFoley && afterFoley == before && afterImpact == before + 1,
                "sfx60=" + sfxVol60 + " muted=" + mutedAtBottom + " unmuted20=" + unmutedAt20
                        + " voice80=" + voiceVol80 + " music80=" + musicVol80 + " musicOff=" + musicOff
                        + " foley=" + (afterFoley - before)
                        + " impact=" + (afterImpact - before));
    }
}
