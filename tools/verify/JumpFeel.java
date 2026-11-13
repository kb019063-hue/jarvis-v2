import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * Jump feel regression probe: human stick thresholds, variable jump height,
 * landing buffers, edge grace, jump-pad preservation and takeoff feedback.
 */
public final class JumpFeel {
    private static int checks;
    private static int failures;
    private static final float STEP = 1f / 60f;
    private static final float SCALE = 720f / 540f;

    private static final class Host implements Game.Host {
        int jumpSounds;
        public void announce(String text) { }
        public void setBright(boolean on) { }
        public void vibrate(int ms) { }
        public void sfx(int id) {
            if (id == SoundFx.JUMP) jumpSounds++;
        }
    }

    private static final class Session {
        final Game game;
        final Fighter player;
        final Host host;
        Session(Game game, Fighter player, Host host) {
            this.game = game;
            this.player = player;
            this.host = host;
        }
    }

    private static final class Arc {
        final float height;
        final float airtime;
        final int jumpSounds;
        Arc(float height, float airtime, int jumpSounds) {
            this.height = height;
            this.airtime = airtime;
            this.jumpSounds = jumpSounds;
        }
    }

    private static void check(String name, boolean ok, String detail) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL " + name + (detail.isEmpty() ? "" : "  [" + detail + "]"));
        }
    }

    private static void call(Object target, String name, Class<?>[] types, Object... args) {
        try {
            Method m = target.getClass().getDeclaredMethod(name, types);
            m.setAccessible(true);
            m.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw new RuntimeException(e.getCause());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static Object invoke(Object target, String name, Class<?>[] types, Object... args) {
        try {
            Method m = target.getClass().getDeclaredMethod(name, types);
            m.setAccessible(true);
            return m.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw new RuntimeException(e.getCause());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static Session start() {
        final Host host = new Host();
        Game game = new Game(new Context(), host);
        game.resize(1600, 720);
        call(game, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
        call(game, "debugSuppressPickups", new Class<?>[] {});
        call(game, "debugStartFight", new Class<?>[] {});
        game.profile.controlConfig = Profile.CTRL_CONFIG_B;
        game.profile.gravity = true;
        game.profile.sound = true;

        Fighter player = (Fighter) invoke(game, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter foe = (Fighter) invoke(game, "debugFighter", new Class<?>[] { int.class }, 1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        // Jump straight up from a lane with real headroom. Standing under a deck
        // (the shape pass put one 140 px over x=600) makes a full-height jump
        // clip the ledge and land early, which reads as a hang-time regression
        // when nothing about the jump changed.
        float laneX = clearLaneX();
        player.reset(laneX, floorY);
        player.spawnT = 0f;
        foe.cpu = false;
        foe.reset(1700f, floorY);
        foe.spawnT = 0f;
        return new Session(game, player, host);
    }

    /**
     * Nearest x to the arena centre with at least 220 px of clear air above the
     * floor, so a full-height jump cannot clip an overhead deck.
     */
    private static float clearLaneX() {
        Maps.Arena arena = Maps.ALL[0];
        float floorTop = arena.platforms.get(0).r.top;
        float best = arena.platforms.get(0).r.centerX();
        float bestDist = Float.MAX_VALUE;
        for (float x = arena.platforms.get(0).r.left + 60f;
                x <= arena.platforms.get(0).r.right - 60f; x += 10f) {
            float headroom = Float.MAX_VALUE;
            for (Maps.Platform p : arena.platforms) {
                if (p.r.top >= floorTop) continue;
                if (x < p.r.left - 40f || x > p.r.right + 40f) continue;
                headroom = Math.min(headroom, floorTop - p.r.top);
            }
            if (headroom < 220f) continue;
            float d = Math.abs(x - 800f);
            if (d < bestDist) {
                bestDist = d;
                best = x;
            }
        }
        return best;
    }

    private static void pressStick(Game game, int id, float dx, float dy) {
        float x = 100f, y = 440f;
        game.pointerDown(id, x * SCALE, y * SCALE);
        game.pointerMove(id, (x + dx) * SCALE, (y + dy) * SCALE);
    }

    private static void releaseStick(Game game, int id, float dx, float dy) {
        float x = 100f, y = 440f;
        game.pointerUp(id, (x + dx) * SCALE, (y + dy) * SCALE);
    }

    private static Arc traceHumanJump(int heldFrames) {
        Session session = start();
        float startY = session.player.y;
        pressStick(session.game, 10, 0f, -84f);
        float height = 0f;
        int frames = 0;
        for (int i = 0; i < heldFrames; i++) {
            session.game.tick(STEP);
            frames++;
            height = Math.max(height, startY - session.player.y);
        }
        releaseStick(session.game, 10, 0f, -84f);
        while (frames < 120 && !session.player.onGround) {
            session.game.tick(STEP);
            frames++;
            height = Math.max(height, startY - session.player.y);
        }
        return new Arc(height, frames * STEP, session.host.jumpSounds);
    }

    private static void checkStickInput() {
        Session modest = start();
        // 50 physical px at this 1600x720 surface is 37.5 game px, or 0.51
        // of the 74 px stick radius: still an upward aiming nudge, not a jump.
        pressStick(modest.game, 11, 0f, -37.5f);
        modest.game.tick(STEP);
        check("small upward aiming deflection does not jump", modest.player.onGround,
                "vy=" + modest.player.vy);
        releaseStick(modest.game, 11, 0f, -37.5f);

        Session diagonal = start();
        // A 45-degree thumb push reaches 0.707 vertical deflection at 84 px,
        // so diagonal-up movement should jump without needing a near-perfect edge flick.
        pressStick(diagonal.game, 12, 60f, -60f);
        diagonal.game.tick(STEP);
        check("diagonal up-forward stick motion triggers a jump",
                !diagonal.player.onGround && diagonal.player.vy < -600f,
                "ground=" + diagonal.player.onGround + " vy=" + diagonal.player.vy);
        check("a normal takeoff gives immediate audio feedback", diagonal.host.jumpSounds == 1,
                "jump sounds=" + diagonal.host.jumpSounds);
        releaseStick(diagonal.game, 12, 60f, -60f);
    }

    private static void checkHeldInputDoesNotAutoRepeat() {
        Session session = start();
        pressStick(session.game, 13, 0f, -84f);
        boolean landed = false;
        for (int i = 0; i < 90 && !landed; i++) {
            session.game.tick(STEP);
            landed = i > 8 && session.player.onGround;
        }
        for (int i = 0; i < 6; i++) {
            session.game.tick(STEP);
        }
        check("holding up through landing does not auto-repeat the jump",
                landed && session.player.onGround,
                "landed=" + landed + " ground=" + session.player.onGround);
        releaseStick(session.game, 13, 0f, -84f);
    }

    private static void checkBufferAndCoyote() {
        Maps.Arena arena = Maps.ALL[0];
        float floorY = arena.platforms.get(0).r.top - Fighter.FEET;

        Fighter buffered = new Fighter(0, "BUFFER", 600f, floorY - 5f, false);
        buffered.reset(600f, floorY - 5f);
        buffered.spawnT = 0f;
        buffered.onGround = false;
        buffered.vy = 200f;
        buffered.setJumpInputHeld(true);
        buffered.input(0f, 0f, -1f, true, false, false);
        buffered.update(STEP, arena, true, true);
        buffered.setJumpInputHeld(false);
        boolean launched = false;
        for (int i = 0; i < 5 && !launched; i++) {
            buffered.input(0f, 1f, 0f, false, false, false);
            buffered.update(STEP, arena, true, true);
            launched = buffered.jumpedThisFrame;
        }
        check("jump press just before landing is buffered through touchdown", launched,
                "ground=" + buffered.onGround + " vy=" + buffered.vy);
        check("a released buffered press becomes a short hop", buffered.vy < -300f,
                "vy=" + buffered.vy);

        Fighter expired = new Fighter(0, "EXPIRED", 600f, floorY - 70f, false);
        expired.reset(600f, floorY - 70f);
        expired.spawnT = 0f;
        expired.onGround = false;
        expired.setJumpInputHeld(true);
        expired.input(0f, 0f, -1f, true, false, false);
        expired.update(STEP, arena, true, true);
        expired.setJumpInputHeld(false);
        boolean expiredLaunched = expired.jumpedThisFrame;
        boolean landed = expired.onGround;
        for (int i = 0; i < 60 && !landed; i++) {
            expired.input(0f, 1f, 0f, false, false, false);
            expired.update(STEP, arena, true, true);
            expiredLaunched |= expired.jumpedThisFrame;
            landed = expired.onGround;
        }
        check("landing buffer expires rather than causing a late surprise jump",
                landed && !expiredLaunched, "landed=" + landed + " jumped=" + expiredLaunched);

        Maps.Platform ledge = arena.platforms.get(2);
        Fighter coyote = new Fighter(0, "COYOTE", ledge.r.centerX(), ledge.r.top - Fighter.FEET, false);
        coyote.reset(ledge.r.centerX(), ledge.r.top - Fighter.FEET);
        coyote.spawnT = 0f;
        coyote.update(STEP, arena, true, true); // seed the grounded grace timer
        coyote.x = ledge.r.right + Fighter.HALF_W + 4f;
        coyote.onGround = false;
        coyote.update(STEP, arena, true, true); // one step beyond the ledge
        coyote.input(0f, 1f, 0f, true, false, false);
        coyote.update(STEP, arena, true, true);
        check("jump remains available briefly after leaving a ledge",
                !coyote.onGround && coyote.vy < -600f, "ground=" + coyote.onGround + " vy=" + coyote.vy);
    }

    private static void checkPadBoost() {
        Fighter pad = new Fighter(0, "PAD", 600f, 700f, false);
        pad.reset(600f, 700f);
        pad.spawnT = 0f;
        pad.onGround = false;
        pad.setJumpInputHeld(true);
        pad.launchFromJumpPad(890f);
        pad.setJumpInputHeld(false);
        pad.update(STEP, Maps.ALL[0], true, true);
        check("releasing up cannot cancel a jump-pad boost", pad.vy < -800f,
                "pad vy=" + pad.vy);
    }

    public static void main(String[] args) {
        checkStickInput();
        Arc tap = traceHumanJump(1);
        Arc hold = traceHumanJump(16);
        check("quick up tap produces a deliberate short hop",
                tap.height >= 35f && tap.height < 90f, "height=" + tap.height + "px");
        check("brief hold preserves full-height arena jump",
                hold.height >= 155f && hold.height <= 180f, "height=" + hold.height + "px");
        check("tap and hold have clearly different apex heights",
                hold.height - tap.height >= 75f,
                "tap=" + tap.height + "px hold=" + hold.height + "px");
        check("full jump returns promptly instead of hanging in the air",
                hold.airtime >= 0.78f && hold.airtime <= 0.95f, "airtime=" + hold.airtime + "s");
        check("each player jump plays exactly one takeoff cue",
                tap.jumpSounds == 1 && hold.jumpSounds == 1,
                "tap=" + tap.jumpSounds + " hold=" + hold.jumpSounds);
        checkHeldInputDoesNotAutoRepeat();
        checkBufferAndCoyote();
        checkPadBoost();
        System.out.println("jump tap=" + Math.round(tap.height) + "px / " + tap.airtime
                + "s, held=" + Math.round(hold.height) + "px / " + hold.airtime
                + "s, checks=" + checks + " failures=" + failures);
        if (failures != 0) System.exit(1);
    }
}
