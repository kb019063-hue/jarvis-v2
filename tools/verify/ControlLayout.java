import android.content.Context;
import android.graphics.RectF;
import com.arena.duelist.Game;
import com.arena.duelist.Profile;

/** Full control-layout editor and density-independent touch-target regression probe. */
public final class ControlLayout {
    static int checks, fails;

    static void check(String name, boolean ok, String detail) {
        checks++;
        if (!ok) fails++;
        System.out.println((ok ? "PASS " : "FAIL ") + name + "  [" + detail + "]");
    }

    static float radius(Game g, String control) {
        return (Float) StickPlacement.field(StickPlacement.field(g, control), "radius");
    }

    static float hitRadius(Game g, String control) {
        return (Float) StickPlacement.field(StickPlacement.field(g, control), "hitRadius");
    }

    static RectF rect(Game g, String name) {
        return (RectF) StickPlacement.field(g, name);
    }

    static float unitsToDp(Game g, float units) {
        float density = (Float) StickPlacement.field(g, "displayDensity");
        return units * StickPlacement.scaleOf(g) / density;
    }

    static void drag(Game g, int pointer, float fromX, float fromY, float toX, float toY) {
        float s = StickPlacement.scaleOf(g);
        g.pointerDown(pointer, fromX * s, fromY * s);
        g.pointerMove(pointer, toX * s, toY * s);
        g.pointerUp(pointer, toX * s, toY * s);
    }


    static float baseX(Game g) {
        return (Float) StickPlacement.invoke(g, "debugStickABaseX", new Class<?>[] {});
    }

    static float baseY(Game g) {
        return (Float) StickPlacement.invoke(g, "debugStickABaseY", new Class<?>[] {});
    }

    static float attackX(Game g) {
        return (Float) StickPlacement.invoke(g, "debugAtkBtnX", new Class<?>[] { int.class }, 0);
    }

    static float attackY(Game g) {
        return (Float) StickPlacement.invoke(g, "debugAtkBtnY", new Class<?>[] { int.class }, 0);
    }

    static float skillX(Game g) {
        return (Float) StickPlacement.invoke(g, "debugSkillBtnX", new Class<?>[] { int.class }, 0);
    }

    static float skillY(Game g) {
        return (Float) StickPlacement.invoke(g, "debugSkillBtnY", new Class<?>[] { int.class }, 0);
    }

    static boolean editorOpen(Game g) {
        return (Boolean) StickPlacement.invoke(g, "debugStickPlaceOpen", new Class<?>[] {});
    }

    static void startMatch(Game g, int mode) {
        StickPlacement.call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, mode, 0);
    }

    static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.02f;
    }

    public static void main(String[] args) {
        Game g = StickPlacement.boot();

        float stickDp = unitsToDp(g, radius(g, "stickA"));
        float skillDiameterDp = unitsToDp(g, radius(g, "skillBtnA") * 2f);
        float pauseHitDp = unitsToDp(g, rect(g, "pauseHit").width());
        check("default joystick radius is density-independent", near(stickDp, 49.333333f),
                "radiusDp=" + stickDp);
        check("default Skill visual is at least 48 dp", skillDiameterDp >= 47.99f,
                "diameterDp=" + skillDiameterDp);
        check("default Pause hit target is at least 48 dp", pauseHitDp >= 47.99f,
                "widthDp=" + pauseHitDp);

        g.resize(2400, 1080);
        check("joystick keeps the same physical size after a density/scale change",
                near(unitsToDp(g, radius(g, "stickA")), stickDp),
                "before=" + stickDp + " after=" + unitsToDp(g, radius(g, "stickA")));
        g.resize(1600, 720);

        g.profile.skillScale = Profile.CONTROL_SCALE_MIN;
        g.profile.pauseScale = Profile.CONTROL_SCALE_MIN;
        g.resize(1600, 720);
        check("a shrunken Skill retains a 48 dp invisible hit target",
                unitsToDp(g, hitRadius(g, "skillBtnA") * 2f) >= 47.99f,
                "diameterDp=" + unitsToDp(g, hitRadius(g, "skillBtnA") * 2f));
        check("a shrunken Pause retains 48 dp width and height",
                unitsToDp(g, rect(g, "pauseHit").width()) >= 47.99f
                        && unitsToDp(g, rect(g, "pauseHit").height()) >= 47.99f,
                "w=" + unitsToDp(g, rect(g, "pauseHit").width())
                        + " h=" + unitsToDp(g, rect(g, "pauseHit").height()));

        // Start the editor with the ordinary defaults, independently of the size probe above.
        g.profile.skillScale = 1f;
        g.profile.pauseScale = 1f;
        StickPlacement.tapButton(g, 5);       // SETTINGS
        StickPlacement.tapButton(g, 935);     // EDIT CONTROLS
        check("full editor opens", editorOpen(g), "open=" + editorOpen(g));

        float ax = attackX(g), ay = attackY(g);
        drag(g, 20, ax, ay, ax - 55f, ay - 45f);
        check("Attack drags independently of every other control",
                near(g.profile.attackOffsetX, -55f) && near(g.profile.attackOffsetY, -45f)
                        && g.profile.skillOffsetX == 0f && g.profile.stickOffsetX == 0f,
                "attackDx=" + g.profile.attackOffsetX + " stickDx=" + g.profile.stickOffsetX);
        StickPlacement.tapButton(g, 943);     // SIZE -
        check("Size changes only the selected Attack button",
                near(g.profile.attackScale, 0.9f) && g.profile.skillScale == 1f
                        && g.profile.stickScale == 1f,
                "attack=" + g.profile.attackScale + " skill=" + g.profile.skillScale);

        float sx = skillX(g), sy = skillY(g);
        drag(g, 21, sx, sy, sx - 80f, sy - 70f);
        check("Skill has its own saved position",
                near(g.profile.skillOffsetX, -80f) && near(g.profile.skillOffsetY, -70f)
                        && near(g.profile.attackOffsetX, -55f),
                "skillDx=" + g.profile.skillOffsetX + " attackDx=" + g.profile.attackOffsetX);

        RectF pause = rect(g, "pauseRect");
        float px = pause.centerX(), py = pause.centerY();
        float clampedPauseOffsetX = g.profile.pauseOffsetX;
        drag(g, 22, px, py, px, py + 82f);
        check("Pause moves independently", near(g.profile.pauseOffsetY, 82f)
                        && near(g.profile.pauseOffsetX, clampedPauseOffsetX)
                        && near(g.profile.skillOffsetX, -80f),
                "pauseDx=" + g.profile.pauseOffsetX + " pauseDy=" + g.profile.pauseOffsetY
                        + " skillDx=" + g.profile.skillOffsetX);
        StickPlacement.tapButton(g, 944);     // SIZE +
        check("Pause has its own visual scale", near(g.profile.pauseScale, 1.1f)
                        && near(g.profile.attackScale, 0.9f) && g.profile.skillScale == 1f,
                "pause=" + g.profile.pauseScale);
        StickPlacement.tapButton(g, 945);
        StickPlacement.tapButton(g, 945);
        check("Opacity adjusts globally without moving controls",
                near(g.profile.controlOpacity, 0.8f) && near(g.profile.pauseOffsetY, 82f),
                "opacity=" + g.profile.controlOpacity);

        StickPlacement.tapButton(g, 940);     // TABLET
        check("Tablet preset applies larger calmer controls",
                near(g.profile.stickScale, 1.15f) && near(g.profile.attackScale, 1.15f)
                        && near(g.profile.skillScale, 1.15f) && near(g.profile.controlOpacity, 0.90f)
                        && g.profile.attackOffsetX == 0f && g.profile.pauseOffsetY == 0f,
                "scale=" + g.profile.stickScale + " opacity=" + g.profile.controlOpacity);
        StickPlacement.tapButton(g, 942);     // MIRROR
        check("Mirror swaps movement and action sides",
                g.profile.controlMirrored && baseX(g) > StickPlacement.logW(g) * 0.5f
                        && attackX(g) < StickPlacement.logW(g) * 0.5f,
                "stickX=" + baseX(g) + " attackX=" + attackX(g));

        StickPlacement.tapButton(g, 938);     // BACK
        check("BACK restores every layout setting, not only joystick position",
                !editorOpen(g) && !g.profile.controlMirrored
                        && g.profile.stickOffsetX == 0f && g.profile.attackOffsetX == 0f
                        && g.profile.skillOffsetX == 0f && g.profile.pauseOffsetY == 0f
                        && g.profile.stickScale == 1f && g.profile.attackScale == 1f
                        && g.profile.skillScale == 1f && g.profile.pauseScale == 1f
                        && g.profile.controlOpacity == 1f,
                "mirrored=" + g.profile.controlMirrored + " opacity=" + g.profile.controlOpacity);

        StickPlacement.tapButton(g, 935);
        StickPlacement.tapButton(g, 941);     // LEFT HAND
        StickPlacement.tapButton(g, 936);     // SAVE
        Profile persisted = new Profile(new Context());
        check("SAVE persists the left-handed preset", persisted.controlMirrored
                        && persisted.stickScale == 1f && persisted.controlOpacity == 1f,
                "mirrored=" + persisted.controlMirrored);

        StickPlacement.tapButton(g, 935);
        StickPlacement.tapButton(g, 940);     // unsaved TABLET edit
        g.suspend();
        Profile afterSuspend = new Profile(new Context());
        check("backgrounding never persists an unsaved editor preview",
                !editorOpen(g) && afterSuspend.controlMirrored && afterSuspend.stickScale == 1f
                        && afterSuspend.controlOpacity == 1f,
                "scale=" + afterSuspend.stickScale + " mirrored=" + afterSuspend.controlMirrored);

        startMatch(g, 0);
        check("saved mirroring applies to a real one-player match",
                baseX(g) > StickPlacement.logW(g) * 0.5f
                        && attackX(g) < StickPlacement.logW(g) * 0.5f,
                "stickX=" + baseX(g) + " attackX=" + attackX(g));
        g.profile.fixedStick = false;
        float floatX = StickPlacement.logW(g) * 0.75f;
        float sc = StickPlacement.scaleOf(g);
        g.pointerDown(30, floatX * sc, 300f * sc);
        check("the floating joystick follows the mirrored movement-hand side",
                near(baseX(g), floatX) && near(baseY(g), 300f),
                "base=" + baseX(g) + "," + baseY(g));
        g.pointerUp(30, floatX * sc, 300f * sc);

        startMatch(g, 1);
        check("local multiplayer keeps P1 and P2 in their separate corners",
                baseX(g) < StickPlacement.logW(g) * 0.5f,
                "P1x=" + baseX(g));

        // Every toolbar action must fit and remain individually tappable on a small window.
        Game small = StickPlacement.boot();
        small.resize(800, 600);
        StickPlacement.tapButton(small, 5);
        StickPlacement.tapButton(small, 935);
        int[] actions = { 939, 940, 941, 942, 943, 944, 945, 946, 937, 264, 936, 938 };
        float[][] rects = new float[actions.length][];
        boolean present = true, onScreen = true, overlap = false;
        for (int i = 0; i < actions.length; i++) {
            rects[i] = StickPlacement.buttonCenter(small, actions[i]);
            if (rects[i] == null) {
                present = false;
                continue;
            }
            float[] r = rects[i];
            if (r[0] < 0f || r[1] < 0f || r[2] > StickPlacement.logW(small)
                    || r[3] > StickPlacement.logH(small)) onScreen = false;
            for (int j = 0; j < i; j++) {
                if (rects[j] == null) continue;
                float[] q = rects[j];
                if (r[0] < q[2] - 0.5f && q[0] < r[2] - 0.5f
                        && r[1] < q[3] - 0.5f && q[1] < r[3] - 0.5f) overlap = true;
            }
        }
        check("small-window editor exposes all layout actions", present, "actions=" + actions.length);
        check("small-window editor actions stay on screen", onScreen, "800x600");
        check("small-window editor hitboxes never overlap", !overlap, "overlap=" + overlap);

        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) System.exit(1);
    }
}
