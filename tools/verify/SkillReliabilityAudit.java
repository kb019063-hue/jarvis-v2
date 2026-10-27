import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;
import java.util.ArrayList;

/**
 * Regression probe for the "special skill button sometimes does not activate"
 * report from a real HUAWEI ANE-LX1 soak (v0.3.32).
 *
 * The old code refused a skill press whenever the fighter was in hitstun, on a
 * ledge, respawning or still cooling down, and only buffered a 0.22 s window
 * that itself required hurtT <= 0. Under constant CPU projectile pressure a
 * quick tap was silently discarded. v0.3.33 buffers any human press for 0.45 s
 * and retries it every frame, with visible QUEUED / COOLDOWN feedback.
 */
public final class SkillReliabilityAudit {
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

    static float fl(Object o, String n) {
        return ((Number) field(o, n)).floatValue();
    }

    static boolean bo(Object o, String n) {
        return (Boolean) field(o, n);
    }

    static final class Host implements Game.Host {
        final ArrayList<String> marks = new ArrayList<String>();
        public void announce(String text) { }
        public void setBright(boolean on) { }
        public void vibrate(int ms) { }
        public void sfx(int id) { }
        @Override public void markDiagnostics(String event) { marks.add(event); }
        boolean saw(String s) { return marks.contains(s); }
    }

    static Fighter f(Game g, int n) {
        return (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, n);
    }

    static Game boot(int cfg, Host host) {
        Game g = new Game(new Context(), host);
        g.resize(1600, 720);
        g.profile.controlConfig = cfg;
        call(g, "debugSeed", new Class<?>[] { long.class }, 23L);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
        call(g, "debugSuppressPickups", new Class<?>[] {});
        call(g, "debugStartFight", new Class<?>[] {});
        call(g, "layoutControls", new Class<?>[] {});
        return g;
    }

    /**
     * Clears every gate so only the state under test can block the cast.
     * burstReady is disabled on purpose: Skill+Shield while hurt is the
     * once-per-round Burst Escape and legitimately takes priority over a normal
     * skill. This probe is about the ordinary skill button.
     */
    static void ready(Fighter p) {
        p.dead = false;
        p.down = false;
        p.spawnT = 0f;
        p.hurtT = 0f;
        p.mantleT = 0f;
        p.abilityT = 0f;
        p.queuedSkillT = 0f;
        p.burstReady = false;
    }

    static float[] skillCenter(Game g) {
        Object b = field(g, "skillBtnA");
        float s = fl(g, "scale");
        return new float[] { fl(b, "baseX") * s, fl(b, "baseY") * s };
    }

    /** A quick tap: down then up on the dedicated Config B skill button. */
    static void tapSkill(Game g) {
        float[] c = skillCenter(g);
        g.pointerDown(9, c[0], c[1]);
        g.pointerUp(9, c[0], c[1]);
    }

    static void holdSkillDown(Game g) {
        float[] c = skillCenter(g);
        g.pointerDown(9, c[0], c[1]);
    }

    static void holdSkillUp(Game g) {
        float[] c = skillCenter(g);
        g.pointerUp(9, c[0], c[1]);
    }

    static void tick(Game g, int frames) {
        for (int i = 0; i < frames; i++) {
            g.tick(1f / 60f);
        }
    }

    public static void main(String[] args) {
        // 1. A tap made while a projectile has the player in hitstun must be
        // remembered and delivered as soon as hitstun ends.
        {
            Host h = new Host();
            Game g = boot(Profile.CTRL_CONFIG_B, h);
            Fighter p = f(g, 0);
            ready(p);
            p.hurtT = 0.30f;
            tapSkill(g);
            check("hitstun tap is buffered, not discarded", p.queuedSkillT > 0.2f,
                    "queuedSkillT=" + p.queuedSkillT);
            check("hitstun tap does not silently consume the cooldown", p.abilityT <= 0f,
                    "abilityT=" + p.abilityT);
            check("hitstun tap emits a buffered event", h.saw("skill_buffered"),
                    h.marks.toString());
            tick(g, 24);
            check("buffered skill fires when hitstun clears", p.abilityT > 0f,
                    "abilityT=" + p.abilityT);
            check("buffered fire clears the queue", p.queuedSkillT <= 0f,
                    "queuedSkillT=" + p.queuedSkillT);
            check("buffered fire is recorded", h.saw("skill_buffered_fire"),
                    h.marks.toString());
        }

        // 2. A tap during the final part of the cooldown should land the
        // instant the ability is ready, rather than being thrown away.
        {
            Host h = new Host();
            Game g = boot(Profile.CTRL_CONFIG_B, h);
            Fighter p = f(g, 0);
            ready(p);
            p.abilityT = 0.20f;
            tapSkill(g);
            check("cooldown-tail tap is buffered", p.queuedSkillT > 0.2f,
                    "queuedSkillT=" + p.queuedSkillT);
            tick(g, 16);
            check("cooldown-tail buffer fires at readiness", p.abilityT > 1f,
                    "abilityT=" + p.abilityT);
        }

        // 3. A tap with most of the cooldown left must NOT create a ghost cast
        // half a second later. Instead it explains itself on the button.
        {
            Host h = new Host();
            Game g = boot(Profile.CTRL_CONFIG_B, h);
            Fighter p = f(g, 0);
            ready(p);
            p.abilityT = 2.0f;
            tapSkill(g);
            Object btn = field(g, "skillBtnA");
            check("long-cooldown tap is not queued", p.queuedSkillT <= 0f,
                    "queuedSkillT=" + p.queuedSkillT);
            check("long-cooldown tap shows a refusal pulse", fl(btn, "deniedT") > 0f,
                    "deniedT=" + fl(btn, "deniedT"));
            check("long-cooldown refusal is recorded", h.saw("skill_denied_cooldown"),
                    h.marks.toString());
            tick(g, 30);
            check("no ghost skill after the buffer window", p.abilityT <= 1.55f,
                    "abilityT=" + p.abilityT);
        }

        // 4. Dead / knocked-down fighters cannot bank a skill for respawn.
        {
            Host h = new Host();
            Game g = boot(Profile.CTRL_CONFIG_B, h);
            Fighter p = f(g, 0);
            ready(p);
            p.dead = true;
            tapSkill(g);
            check("dead fighter cannot queue a skill", p.queuedSkillT <= 0f,
                    "queuedSkillT=" + p.queuedSkillT);
            p.dead = false;
            p.down = true;
            p.hurtT = 0.3f;
            tapSkill(g);
            check("knocked-down fighter cannot queue a skill", p.queuedSkillT <= 0f,
                    "queuedSkillT=" + p.queuedSkillT);
        }

        // 5. ACTION_CANCEL still drops a pending buffered skill (no surprise
        // cast after the OS stole the gesture).
        {
            Host h = new Host();
            Game g = boot(Profile.CTRL_CONFIG_B, h);
            Fighter p = f(g, 0);
            ready(p);
            p.hurtT = 0.35f;
            tapSkill(g);
            check("cancel test starts with a live buffer", p.queuedSkillT > 0f,
                    "queuedSkillT=" + p.queuedSkillT);
            g.pointerCancel();
            check("pointerCancel clears the buffered skill", p.queuedSkillT <= 0f,
                    "queuedSkillT=" + p.queuedSkillT);
            tick(g, 30);
            check("no cast after cancellation", p.abilityT <= 0f,
                    "abilityT=" + p.abilityT);
        }

        // 6. Config A's stick release uses the same buffer.
        {
            Host h = new Host();
            Game g = boot(Profile.CTRL_CONFIG_A, h);
            Fighter p = f(g, 0);
            ready(p);
            p.hurtT = 0.30f;
            float s = fl(g, "scale");
            g.pointerDown(4, 100f * s, 400f * s);
            g.pointerMove(4, 190f * s, 400f * s);
            g.pointerUp(4, 190f * s, 400f * s);
            check("Config A stick release is buffered while hurt", p.queuedSkillT > 0.2f,
                    "queuedSkillT=" + p.queuedSkillT);
            tick(g, 24);
            check("Config A buffered skill fires", p.abilityT > 0f,
                    "abilityT=" + p.abilityT);
        }

        // 7. Small thumb jitter must not count as an aim drag on the smaller
        // skill button (0.42 threshold instead of the attack button's 0.24).
        {
            Host h = new Host();
            Game g = boot(Profile.CTRL_CONFIG_B, h);
            Fighter p = f(g, 0);
            ready(p);
            Object btn = field(g, "skillBtnA");
            check("skill button uses the deliberate drag threshold",
                    fl(btn, "dragFraction") >= 0.40f,
                    "dragFraction=" + fl(btn, "dragFraction"));
            float[] c = skillCenter(g);
            float s = fl(g, "scale");
            g.pointerDown(9, c[0], c[1]);
            g.pointerMove(9, c[0] + 8f * s, c[1] + 2f * s);
            check("small jitter does not hijack the skill aim", !bo(btn, "dragged"),
                    "dragged=" + bo(btn, "dragged"));
            holdSkillUp(g);
            check("jittery tap still fires the skill", p.abilityT > 0f,
                    "abilityT=" + p.abilityT);
        }

        // 8. Buffered aim direction is normalised and survives until the cast.
        {
            Host h = new Host();
            Game g = boot(Profile.CTRL_CONFIG_B, h);
            Fighter p = f(g, 0);
            ready(p);
            p.hurtT = 0.25f;
            tapSkill(g);
            float qx = p.queuedSkillDx, qy = p.queuedSkillDy;
            float len = (float) Math.sqrt(qx * qx + qy * qy);
            check("buffered aim is a unit vector", Math.abs(len - 1f) < 0.01f,
                    "len=" + len);
            tick(g, 20);
            check("cast uses the buffered direction",
                    Math.abs(p.aimX - qx) < 0.01f && Math.abs(p.aimY - qy) < 0.01f,
                    "aim=" + p.aimX + "," + p.aimY + " queued=" + qx + "," + qy);
        }

        // 9. Holding the button through a long stun keeps the request alive.
        {
            Host h = new Host();
            Game g = boot(Profile.CTRL_CONFIG_B, h);
            Fighter p = f(g, 0);
            ready(p);
            p.hurtT = 0.9f;
            holdSkillDown(g);
            tick(g, 40); // 0.67 s: longer than the 0.45 s grace window
            check("held skill survives past the grace window", p.queuedSkillT > 0f,
                    "queuedSkillT=" + p.queuedSkillT + " hurtT=" + p.hurtT);
            tick(g, 20);
            check("held skill fires once stun ends", p.abilityT > 0f,
                    "abilityT=" + p.abilityT);
            float after = p.abilityT;
            holdSkillUp(g);
            check("release after a buffered fire does not double-cast",
                    p.abilityT >= after - 0.001f,
                    "abilityT=" + p.abilityT + " before=" + after);
        }

        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) {
            System.exit(1);
        }
    }
}
