import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * Touch controls: the joystick gesture machine, the deflection thresholds that
 * decide when a held stick counts as a skill, the pause hit target, the
 * safe-area layout and the input queue that feeds all of it.
 *
 * <p>The regression this probe exists for: the held-thumb double-nudge once
 * accepted a *steady* lateral deflection as both halves of the gesture. A
 * player walking slowly at 0.28..0.32 deflection dodged sideways without ever
 * moving their thumb twice, which spent the evade cooldown and threw them
 * across the arena.
 */
public final class ControlsAudit {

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

    static Fighter f(Game g, int i) {
        return (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, i);
    }

    static boolean paused(Game g) {
        return (Boolean) invoke(g, "debugPaused", new Class<?>[] {});
    }

    /** Surface scale for a 1600x720 landscape view: one logical unit = this many px. */
    static final float S = 720f / 540f;
    /** Config A single-player stick lives at this logical position. */
    static final float BX = 92f, BY = 448f;

    static Game boot(int cfg) {
        Game.Host host = new Game.Host() {
            public void announce(String text) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        };
        Game g = new Game(new Context(), host);
        g.resize(1600, 720);
        g.profile.controlConfig = cfg;
        call(g, "debugSeed", new Class<?>[] { long.class }, 99L);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
        call(g, "debugSuppressPickups", new Class<?>[] {});
        call(g, "debugStartFight", new Class<?>[] {});
        // The rival must not decide these tests for us.
        f(g, 1).cpu = false;
        f(g, 0).health = 100000f;
        f(g, 1).health = 100000f;
        for (int i = 0; i < 90; i++) g.tick(1f / 60f);
        f(g, 0).spawnT = 0f;
        f(g, 0).hurtT = 0f;
        f(g, 0).evadeCd = 0f;
        return g;
    }

    /** Holds the stick at (BX + 74*frac, BY + 74*dy) for `frames` and reports any dodge. */
    static boolean holdAndWatch(Game g, float frac, float dy, int frames) {
        Fighter p = f(g, 0);
        boolean dodged = false;
        g.pointerDown(1, BX * S, BY * S);
        for (int i = 0; i < frames; i++) {
            g.pointerMove(1, (BX + 74f * frac) * S, (BY + 74f * dy) * S);
            g.tick(1f / 60f);
            if (p.evadeT > 0f) dodged = true;
        }
        g.pointerUp(1, (BX + 74f * frac) * S, (BY + 74f * dy) * S);
        g.tick(1f / 60f);
        return dodged || p.evadeCd > 0f;
    }

    /** Held double-nudge: out, back to centre, out again. */
    static boolean heldDoubleNudge(Game g, float dir) {
        Fighter p = f(g, 0);
        g.pointerDown(2, BX * S, BY * S);
        for (int i = 0; i < 4; i++) {
            g.pointerMove(2, (BX + 74f * 0.75f * dir) * S, BY * S);
            g.tick(1f / 60f);
        }
        boolean firstOnly = p.evadeT > 0f;
        for (int i = 0; i < 2; i++) {
            g.pointerMove(2, BX * S, BY * S);
            g.tick(1f / 60f);
        }
        for (int i = 0; i < 3; i++) {
            g.pointerMove(2, (BX + 74f * 0.75f * dir) * S, BY * S);
            g.tick(1f / 60f);
        }
        boolean secondNudgeDodged = p.evadeT > 0f && !firstOnly;
        g.pointerCancel();
        return secondNudgeDodged;
    }

    /** Draws once and returns the live centre of an action's hitbox, or null. */
    static float[] buttonCenter(Game g, int action) {
        try {
            Method draw = Game.class.getMethod("draw", android.graphics.Canvas.class);
            draw.invoke(g, new android.graphics.Canvas());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        @SuppressWarnings("unchecked")
        java.util.ArrayList<Object> btns = (java.util.ArrayList<Object>) field(g, "uiBtns");
        int n = (Integer) field(g, "uiBtnCount");
        for (int i = 0; i < n; i++) {
            Object b = btns.get(i);
            if ((Integer) field(b, "action") == action) {
                android.graphics.RectF r = (android.graphics.RectF) field(b, "r");
                return new float[] { r.centerX(), r.centerY() };
            }
        }
        return null;
    }

    /** A full press/release tap on an action's live hitbox. */
    static boolean tapButton(Game g, int action) {
        float[] p = buttonCenter(g, action);
        if (p == null) return false;
        g.pointerDown(1, p[0] * S, p[1] * S);
        g.pointerUp(1, p[0] * S, p[1] * S);
        g.tick(1f / 60f);
        return true;
    }

    /** Title screen -> ARSENAL with a locked, affordable weapon selected. */
    static Game bootArsenal() {
        Game.Host host = new Game.Host() {
            public void announce(String text) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        };
        Game g = new Game(new Context(), host);
        g.resize(1600, 720);
        g.profile.coins = 5000;
        for (int i = 0; i < 6; i++) { g.backPressed(); g.tick(1f / 60f); }
        tapButton(g, 4);                                   // ARSENAL
        int target = -1;
        for (int i = 0; i < Weapons.COUNT; i++) {
            if (Weapons.DEFS[i].cost > 0 && !g.profile.unlocked(i)) { target = i; break; }
        }
        tapButton(g, 200 + target);                        // select the locked card
        return g;
    }

    static final int A_BUY = 18;

    static int cursorWeapon(Game g) {
        return (Integer) invoke(g, "debugWeaponCursor", new Class<?>[] {});
    }

    public static void main(String[] args) throws Exception {

        // ---- 1. a steady deflection is movement, never a dodge -------------
        float[] steady = { 0.20f, 0.26f, 0.30f, 0.34f, 0.45f, 0.60f, 0.85f };
        boolean anySpurious = false;
        String spuriousAt = "";
        for (int cfg : new int[] { Profile.CTRL_CONFIG_A, Profile.CTRL_CONFIG_B }) {
            for (float frac : steady) {
                Game g = boot(cfg);
                if (holdAndWatch(g, frac, 0f, 90)) {
                    anySpurious = true;
                    spuriousAt += "cfg" + (cfg == 0 ? "A" : "B") + "@" + frac + " ";
                }
            }
        }
        check("a steady lateral walk never dodges", !anySpurious, spuriousAt);

        // ---- 2. a walk with vertical drift is still only a walk ------------
        boolean driftDodged = false;
        String driftAt = "";
        for (float dy : new float[] { -0.10f, 0.10f, -0.25f, 0.25f }) {
            Game g = boot(Profile.CTRL_CONFIG_A);
            if (holdAndWatch(g, 0.30f, dy, 60)) {
                driftDodged = true;
                driftAt += "dy=" + dy + " ";
            }
        }
        check("a slow walk with vertical drift never dodges", !driftDodged, driftAt);

        // ---- 3. the real gesture still works, in both configurations -------
        boolean nudgeA = heldDoubleNudge(boot(Profile.CTRL_CONFIG_A), 1f);
        boolean nudgeB = heldDoubleNudge(boot(Profile.CTRL_CONFIG_B), 1f);
        check("held double-nudge still dodges (Config A and B)", nudgeA && nudgeB,
                "A=" + nudgeA + " B=" + nudgeB);

        // ---- 4. …in either direction, and after a long first hold ----------
        boolean leftNudge = heldDoubleNudge(boot(Profile.CTRL_CONFIG_A), -1f);
        check("held double-nudge dodges to the left", leftNudge, "left=" + leftNudge);

        boolean slowFirstHold;
        {
            Game g = boot(Profile.CTRL_CONFIG_A);
            Fighter p = f(g, 0);
            g.pointerDown(3, BX * S, BY * S);
            for (int i = 0; i < 14; i++) {           // 0.23 s first nudge
                g.pointerMove(3, (BX + 74f * 0.8f) * S, BY * S);
                g.tick(1f / 60f);
            }
            for (int i = 0; i < 3; i++) {
                g.pointerMove(3, BX * S, BY * S);
                g.tick(1f / 60f);
            }
            for (int i = 0; i < 3; i++) {
                g.pointerMove(3, (BX + 74f * 0.8f) * S, BY * S);
                g.tick(1f / 60f);
            }
            slowFirstHold = p.evadeT > 0f;
            g.pointerCancel();
        }
        check("a deliberate (0.23 s) first nudge still dodges", slowFirstHold,
                "dodged=" + slowFirstHold);

        // ---- 5. the released-skill threshold matches what the stick shows --
        boolean[] below = new boolean[2];
        float[] belowAt = { 0.30f, 0.38f };
        for (int i = 0; i < belowAt.length; i++) {
            Game g = boot(Profile.CTRL_CONFIG_A);
            Fighter p = f(g, 0);
            p.giveWeapon(Weapons.HAMMER);
            p.abilityT = 0f;
            g.pointerDown(1, BX * S, BY * S);
            for (int k = 0; k < 8; k++) {
                g.pointerMove(1, (BX + 74f * belowAt[i]) * S, BY * S);
                g.tick(1f / 60f);
            }
            g.pointerUp(1, (BX + 74f * belowAt[i]) * S, BY * S);
            g.tick(1f / 60f);
            below[i] = p.abilityT > 0.01f || p.queuedSkillT > 0f;
        }
        check("a release inside the dead zone never spends the skill",
                !below[0] && !below[1], "0.30=" + below[0] + " 0.38=" + below[1]);

        boolean aboveFired;
        {
            Game g = boot(Profile.CTRL_CONFIG_A);
            Fighter p = f(g, 0);
            p.giveWeapon(Weapons.HAMMER);
            p.abilityT = 0f;
            g.pointerDown(1, BX * S, BY * S);
            for (int k = 0; k < 8; k++) {
                g.pointerMove(1, (BX + 74f * 0.60f) * S, BY * S);
                g.tick(1f / 60f);
            }
            g.pointerUp(1, (BX + 74f * 0.60f) * S, BY * S);
            g.tick(1f / 60f);
            aboveFired = p.abilityT > 0.01f;
        }
        check("a release past the threshold fires the skill", aboveFired,
                "fired=" + aboveFired);

        // ---- 6. Config B never casts or attacks from the stick -------------
        {
            Game g = boot(Profile.CTRL_CONFIG_B);
            Fighter p = f(g, 0);
            p.giveWeapon(Weapons.HAMMER);
            p.abilityT = 0f;
            p.cooldown = 0f;
            g.pointerDown(1, BX * S, BY * S);
            boolean attacked = false;
            for (int i = 0; i < 40; i++) {
                g.pointerMove(1, (BX + 74f * 0.30f) * S, BY * S);
                g.tick(1f / 60f);
                if (p.attackQueued || p.cooldown > 0.01f) attacked = true;
            }
            g.pointerUp(1, (BX + 74f * 0.30f) * S, BY * S);
            g.tick(1f / 60f);
            check("Config B: the stick never attacks and never casts",
                    !attacked && p.abilityT <= 0.01f && p.queuedSkillT <= 0f,
                    "attacked=" + attacked + " abilityT=" + p.abilityT);
        }

        // ---- 7. pause is easy to hit, and only where it is drawn -----------
        {
            Game g = boot(Profile.CTRL_CONFIG_A);
            // 12 logical units outside the drawn glyph must still pause.
            g.pointerDown(9, (1200f - 68f) * S, 108f * S);
            g.pointerUp(9, (1200f - 68f) * S, 108f * S);
            g.tick(1f / 60f);
            boolean paddedHit = paused(g);
            Game h = boot(Profile.CTRL_CONFIG_A);
            // …but the middle of the screen must not.
            h.pointerDown(9, 600f * S, 300f * S);
            h.pointerUp(9, 600f * S, 300f * S);
            h.tick(1f / 60f);
            check("pause has a padded touch target and no stray hit area",
                    paddedHit && !paused(h), "padded=" + paddedHit + " stray=" + paused(h));
        }

        // ---- 8. safe-area insets move controls *and* their hitboxes --------
        {
            Game g = boot(Profile.CTRL_CONFIG_B);
            call(g, "setSafeInsets", new Class<?>[] { float.class, float.class, float.class, float.class },
                    80f, 0f, 80f, 0f);            // 80 px == 60 logical units at this scale
            float baseX = (Float) invoke(g, "debugStickABaseX", new Class<?>[] {});
            float atkX = (Float) invoke(g, "debugAtkBtnX", new Class<?>[] { int.class }, 0);
            check("cutout insets push the sticks and buttons inward",
                    Math.abs(baseX - (92f + 60f)) < 0.5f
                            && Math.abs(atkX - (1200f - 84f - 60f)) < 0.5f,
                    "stick=" + baseX + " atk=" + atkX);

            // The pause glyph moved with them: the old spot must no longer pause.
            g.pointerDown(9, (1200f - 40f) * S, 108f * S);
            g.pointerUp(9, (1200f - 40f) * S, 108f * S);
            g.tick(1f / 60f);
            boolean oldSpot = paused(g);
            Game h = boot(Profile.CTRL_CONFIG_B);
            call(h, "setSafeInsets", new Class<?>[] { float.class, float.class, float.class, float.class },
                    80f, 0f, 80f, 0f);
            h.pointerDown(9, (1200f - 40f - 60f) * S, 108f * S);
            h.pointerUp(9, (1200f - 40f - 60f) * S, 108f * S);
            h.tick(1f / 60f);
            check("the pause hitbox follows the safe-area layout",
                    !oldSpot && paused(h), "oldSpot=" + oldSpot + " newSpot=" + paused(h));
        }

        // ---- 9. the system gesture exclusion covers both stick columns -----
        {
            Game g = boot(Profile.CTRL_CONFIG_A);
            float[] out = new float[2];
            call(g, "controlGestureExclusion", new Class<?>[] { float[].class }, (Object) out);
            float stickA = (Float) invoke(g, "debugStickABaseX", new Class<?>[] {});
            check("gesture exclusion covers the left and right stick columns",
                    out[0] > stickA && out[1] > 0f && out[0] < 600f && out[1] < 600f,
                    "left=" + out[0] + " right=" + out[1]);
        }

        // ---- 10. the input queue coalesces drags instead of dropping them --
        {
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

            boolean allAccepted = true;
            for (int i = 0; i < 200; i++) {
                allAccepted &= (Boolean) offer.invoke(q, 1 /* MOVE */, 3, (float) i, 5f);
            }
            int queued = (Integer) field(q, "size");
            boolean moveOnlyNoWake = !(Boolean) invoke(q, "hasPendingPress", new Class<?>[] {});
            offer.invoke(q, 2 /* UP */, 3, 199f, 5f);
            boolean pressWakes = (Boolean) invoke(q, "hasPendingPress", new Class<?>[] {});
            poll.invoke(q, sample);
            float lastX = (Float) field(sample, "x");
            poll.invoke(q, sample);
            int secondKind = (Integer) field(sample, "kind");
            int drained = (Integer) field(q, "size");
            check("200 drag samples coalesce and the release still arrives",
                    allAccepted && queued == 1 && lastX == 199f && secondKind == 2 && drained == 0,
                    "accepted=" + allAccepted + " queued=" + queued + " x=" + lastX
                            + " second=" + secondKind + " left=" + drained);
            check("only a press or release wakes an idle render loop",
                    moveOnlyNoWake && pressWakes,
                    "move=" + moveOnlyNoWake + " press=" + pressWakes);

            // The exact Android-event ordering behind an overlapping button
            // handoff: second DOWN, first UP, then the replacement's MOVE/UP.
            // None of these transitions may be coalesced or reordered.
            int[] kinds = { 0, 0, 2, 1, 2 };
            int[] pointers = { 20, 21, 20, 21, 21 };
            for (int i = 0; i < kinds.length; i++) {
                offer.invoke(q, kinds[i], pointers[i], 100f + i, 200f);
            }
            boolean ordered = true;
            for (int i = 0; i < kinds.length; i++) {
                ordered &= (Boolean) poll.invoke(q, sample);
                ordered &= (Integer) field(sample, "kind") == kinds[i]
                        && (Integer) field(sample, "pointer") == pointers[i];
            }
            ordered &= (Integer) field(q, "size") == 0;
            check("queued overlapping-finger transitions retain DOWN/UP order",
                    ordered, "left=" + field(q, "size"));
        }

        // ---- 11. BUY needs a deliberate tap, never a slide across it --------
        {
            Game g = bootArsenal();
            int cost = Weapons.DEFS[cursorWeapon(g)].cost;
            int before = g.profile.coins;
            float[] buy = buttonCenter(g, A_BUY);
            check("the Arsenal offers BUY for a locked weapon", buy != null, "no BUY hitbox");
            if (buy != null) {
                g.pointerDown(1, buy[0] * S, buy[1] * S);
                g.pointerUp(1, buy[0] * S, buy[1] * S);
                g.tick(1f / 60f);
                check("a real tap on BUY still buys exactly once",
                        g.profile.coins == before - cost && g.profile.unlocked(cursorWeapon(g)),
                        "spent=" + (before - g.profile.coins) + " cost=" + cost);
            }

            Game slide = bootArsenal();
            int target = cursorWeapon(slide);
            int coins = slide.profile.coins;
            float[] p = buttonCenter(slide, A_BUY);
            if (p != null) {
                slide.pointerDown(1, p[0] * S, p[1] * S);
                slide.pointerMove(1, (p[0] - 70f) * S, (p[1] - 40f) * S);
                slide.pointerUp(1, (p[0] - 70f) * S, (p[1] - 40f) * S);
                slide.tick(1f / 60f);
            }
            check("sliding off BUY never spends coins",
                    p != null && slide.profile.coins == coins && !slide.profile.unlocked(target),
                    "spent=" + (coins - slide.profile.coins));
        }

        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) System.exit(1);
    }
}
