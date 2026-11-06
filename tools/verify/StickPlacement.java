import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;
import java.util.ArrayList;

/**
 * Player-placed joystick (v0.4.1).
 *
 * <p>The one-player joystick used to have exactly two homes, both hard-coded:
 * a floating stick that jumped to the thumb, or a "fixed" stick nailed ~92
 * logical units from the bottom-left corner. On a phone with a case, a gesture
 * bar or simply a thumb that rests further in, that corner home is the one
 * place the player cannot comfortably reach - and there was no way to move it.
 *
 * <p>This probe covers the whole path: the settings row, the placement editor,
 * the clamp box, SAVE/BACK, persistence of the offset, the layout of every mode
 * and the input path that has to keep working once the ring has moved (a fixed
 * stick is no longer confined to the left half of the screen).
 */
public final class StickPlacement {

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

    static void setField(Object o, String n, Object v) {
        try {
            Class<?> c = o.getClass();
            while (c != null) {
                try {
                    Field f = c.getDeclaredField(n);
                    f.setAccessible(true);
                    f.set(o, v);
                    return;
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

    static float baseX(Game g) {
        return (Float) invoke(g, "debugStickABaseX", new Class<?>[] {});
    }

    static float baseY(Game g) {
        return (Float) invoke(g, "debugStickABaseY", new Class<?>[] {});
    }

    static boolean placeOpen(Game g) {
        return (Boolean) invoke(g, "debugStickPlaceOpen", new Class<?>[] {});
    }

    static float defX(Game g) {
        return (Float) invoke(g, "debugStickDefaultHomeX", new Class<?>[] {});
    }

    static float defY(Game g) {
        return (Float) invoke(g, "debugStickDefaultHomeY", new Class<?>[] {});
    }

    /** Action ids the probe needs; they are package-private constants in Game. */
    static final int A_SETTINGS = 5;
    static final int A_STICK_PLACE = 935;
    static final int A_STICK_SAVE = 936;
    static final int A_STICK_RESET = 937;
    static final int A_STICK_CLOSE = 938;

    /** Surface scale for a 1600x720 view: one logical unit = this many px. */
    static final float S = 720f / 540f;

    /** The view's own scale, so the probe works at any window size. */
    static float scaleOf(Game g) {
        return (Float) field(g, "scale");
    }

    static float logW(Game g) {
        return (Float) field(g, "viewW");
    }

    static float logH(Game g) {
        return (Float) field(g, "viewH");
    }
    static final float LOGW = 1200f, LOGH = 540f;

    static Game boot() {
        Game.Host host = new Game.Host() {
            public void announce(String text) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        };
        Game g = new Game(new Context(), host);
        g.resize(1600, 720);
        call(g, "debugSeed", new Class<?>[] { long.class }, 99L);
        return g;
    }

    static void draw(Game g) {
        try {
            Method d = Game.class.getMethod("draw", android.graphics.Canvas.class);
            d.invoke(g, new android.graphics.Canvas());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static float[] buttonCenter(Game g, int action) {
        draw(g);
        @SuppressWarnings("unchecked")
        ArrayList<Object> btns = (ArrayList<Object>) field(g, "uiBtns");
        int n = (Integer) field(g, "uiBtnCount");
        for (int i = 0; i < n; i++) {
            Object b = btns.get(i);
            if ((Integer) field(b, "action") == action) {
                android.graphics.RectF r = (android.graphics.RectF) field(b, "r");
                return new float[] { r.left, r.top, r.right, r.bottom };
            }
        }
        return null;
    }

    static boolean tapButton(Game g, int action) {
        float[] r = buttonCenter(g, action);
        if (r == null) return false;
        float cx = (r[0] + r[2]) * 0.5f, cy = (r[1] + r[3]) * 0.5f;
        float sc = scaleOf(g);
        g.pointerDown(1, cx * sc, cy * sc);
        g.pointerUp(1, cx * sc, cy * sc);
        g.tick(1f / 60f);
        return true;
    }

    /** Drags the placement ring so its centre lands on (toX,toY) in logical units. */
    static void dragRingTo(Game g, int pointer, float toX, float toY) {
        float sc = scaleOf(g);
        float fromX = baseX(g), fromY = baseY(g);
        g.pointerDown(pointer, fromX * sc, fromY * sc);
        g.pointerMove(pointer, toX * sc, toY * sc);
        g.tick(1f / 60f);
    }

    static String pt(float x, float y) {
        return Math.round(x) + "," + Math.round(y);
    }

    public static void main(String[] args) {
        // ---------------------------------------------------------------- 1
        Game g = boot();
        check("an untouched profile keeps the historical 92,448 corner home",
                Math.abs(baseX(g) - 92f) < 0.01f && Math.abs(baseY(g) - 448f) < 0.01f,
                "home=" + pt(baseX(g), baseY(g)));
        check("untouched profile stores a zero offset",
                g.profile.stickOffsetX == 0f && g.profile.stickOffsetY == 0f,
                "dx=" + g.profile.stickOffsetX + " dy=" + g.profile.stickOffsetY);

        // The default home must keep the full stick column excluded from the
        // system back gesture, exactly as before this feature.
        float[] exDefault = new float[2];
        call(g, "controlGestureExclusion", new Class<?>[] { float[].class }, exDefault);
        check("the default layout still excludes the whole stick column",
                Math.abs(exDefault[0] - 200f) < 0.5f && exDefault[1] > 0f,
                "left=" + Math.round(exDefault[0]) + " right=" + Math.round(exDefault[1]));

        // ---------------------------------------------------------------- 2
        // Title -> SETTINGS: the fixed-stick switch now has a companion control.
        tapButton(g, A_SETTINGS);
        float[] placeRow = buttonCenter(g, A_STICK_PLACE);
        check("Settings offers MOVE STICK next to the fixed-stick switch",
                placeRow != null, "no A_STICK_PLACE hitbox");
        if (placeRow != null) {
            boolean onScreen = placeRow[0] >= -0.5f && placeRow[1] >= -0.5f
                    && placeRow[2] <= LOGW + 0.5f && placeRow[3] <= LOGH + 0.5f;
            check("MOVE STICK sits fully inside the window at 1600x720",
                    onScreen, "rect=" + pt(placeRow[0], placeRow[1]) + ".." + pt(placeRow[2], placeRow[3]));
            check("MOVE STICK does not overlap the fixed-stick switch beside it",
                    placeRow[2] - placeRow[0] >= 90f, "w=" + Math.round(placeRow[2] - placeRow[0]));
        }

        // ---------------------------------------------------------------- 3
        tapButton(g, A_STICK_PLACE);
        check("MOVE STICK opens the placement editor", placeOpen(g), "open=false");
        check("editor previews the real control at the default home",
                Math.abs(baseX(g) - 92f) < 0.01f && Math.abs(baseY(g) - 448f) < 0.01f,
                "home=" + pt(baseX(g), baseY(g)));

        // ---------------------------------------------------------------- 4
        dragRingTo(g, 1, 162f, 408f);
        g.pointerUp(1, 162f * scaleOf(g), 408f * scaleOf(g));
        check("dragging moves the ring one-for-one with the finger",
                Math.abs(baseX(g) - 162f) < 0.6f && Math.abs(baseY(g) - 408f) < 0.6f,
                "home=" + pt(baseX(g), baseY(g)));
        check("the drag is stored as an offset from the default home",
                Math.abs(g.profile.stickOffsetX - 70f) < 0.6f
                        && Math.abs(g.profile.stickOffsetY + 40f) < 0.6f,
                "dx=" + g.profile.stickOffsetX + " dy=" + g.profile.stickOffsetY);

        // ---------------------------------------------------------------- 5
        // The clamp box: the ring may never leave the reachable area.
        dragRingTo(g, 2, 1190f, 60f);
        g.pointerUp(2, 1190f * scaleOf(g), 60f * scaleOf(g));
        boolean rightClamp = baseX(g) <= LOGW * 0.62f + 0.5f && baseX(g) <= 744f + 0.5f;
        boolean topClamp = baseY(g) >= LOGH * 0.30f - 0.5f;
        check("a drag past the right limit stops at the placement box", rightClamp,
                "x=" + Math.round(baseX(g)));
        check("a drag above the placement box stops at its top edge", topClamp,
                "y=" + Math.round(baseY(g)));

        // Dragging back from a clamped edge must resume immediately instead of
        // first unwinding the unclamped distance.
        dragRingTo(g, 3, 200f, 400f);
        g.pointerUp(3, 200f * scaleOf(g), 400f * scaleOf(g));
        check("dragging back from a clamped edge resumes under the finger",
                Math.abs(baseX(g) - 200f) < 0.6f && Math.abs(baseY(g) - 400f) < 0.6f,
                "home=" + pt(baseX(g), baseY(g)));

        // ---------------------------------------------------------------- 6
        tapButton(g, A_STICK_RESET);
        check("RESET returns the ring to the layout default",
                Math.abs(baseX(g) - 92f) < 0.6f && Math.abs(baseY(g) - 448f) < 0.6f
                        && g.profile.stickOffsetX == 0f && g.profile.stickOffsetY == 0f,
                "home=" + pt(baseX(g), baseY(g)));

        dragRingTo(g, 4, 152f, 428f);
        g.pointerUp(4, 152f * scaleOf(g), 428f * scaleOf(g));
        tapButton(g, A_STICK_CLOSE);
        check("BACK closes the editor and cancels the move",
                !placeOpen(g) && Math.abs(g.profile.stickOffsetX) < 0.01f
                        && Math.abs(g.profile.stickOffsetY) < 0.01f,
                "open=" + placeOpen(g) + " dx=" + g.profile.stickOffsetX);

        // ---------------------------------------------------------------- 7
        tapButton(g, A_STICK_PLACE);
        dragRingTo(g, 5, 162f, 408f);
        g.pointerUp(5, 162f * scaleOf(g), 408f * scaleOf(g));
        tapButton(g, A_STICK_SAVE);
        check("SAVE keeps the new position and closes the editor",
                !placeOpen(g) && Math.abs(g.profile.stickOffsetX - 70f) < 0.6f
                        && Math.abs(g.profile.stickOffsetY + 40f) < 0.6f,
                "open=" + placeOpen(g) + " dx=" + g.profile.stickOffsetX
                        + " dy=" + g.profile.stickOffsetY);

        // ---------------------------------------------------------------- 8
        // A saved placement must survive a new match and a different aspect.
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
        call(g, "debugSuppressPickups", new Class<?>[] {});
        call(g, "debugStartFight", new Class<?>[] {});
        f(g, 0).cpu = false;
        f(g, 1).cpu = false;
        f(g, 0).health = 100000f;
        f(g, 1).health = 100000f;
        for (int i = 0; i < 90; i++) g.tick(1f / 60f);
        f(g, 0).spawnT = 0f;
        f(g, 0).hurtT = 0f;
        check("a new match puts the joystick at the saved position",
                Math.abs(baseX(g) - 162f) < 0.6f && Math.abs(baseY(g) - 408f) < 0.6f,
                "home=" + pt(baseX(g), baseY(g)));

        // The moved ring still has to accept input.
        float hpX = f(g, 0).x;
        float sc2 = scaleOf(g);
        g.pointerDown(7, baseX(g) * sc2, baseY(g) * sc2);
        g.pointerMove(7, (baseX(g) + 60f) * sc2, baseY(g) * sc2);
        for (int i = 0; i < 12; i++) g.tick(1f / 60f);
        g.pointerUp(7, (baseX(g) + 60f) * sc2, baseY(g) * sc2);
        check("a thumb on the moved ring still drives the fighter",
                f(g, 0).x > hpX + 1f, "dx=" + Math.round(f(g, 0).x - hpX));

        float scaleBefore = scaleOf(g);
        g.resize(2400, 1080);
        check("a resize re-derives the placement instead of pinning old pixels",
                Math.abs(baseX(g) - 162f) < 0.6f && Math.abs(baseY(g) - 408f) < 0.6f
                        && Math.abs(logH(g) - 540f) < 0.5f
                        && Math.abs(scaleOf(g) - scaleBefore) > 0.1f,
                "home=" + pt(baseX(g), baseY(g)) + " view=" + pt(logW(g), logH(g))
                        + " scale=" + scaleOf(g));

        // ---------------------------------------------------------------- 9
        // A standing stick placed right of centre used to be un-grabbable: the
        // 1P input path only looked for it on the left half of the screen.
        g.resize(1600, 720);
        g.profile.fixedStick = true;
        g.profile.stickOffsetX = 652f;   // -> 744 = 0.62 * 1200, the far limit
        g.profile.stickOffsetY = -286f;  // -> 162
        call(g, "resize", new Class<?>[] { int.class, int.class }, 1600, 720);
        boolean placedRight = baseX(g) > logW(g) * 0.5f;
        check("a fixed stick can be placed right of the screen centre",
                placedRight, "x=" + Math.round(baseX(g)));
        if (placedRight) {
            float px = f(g, 0).x;
            float sc3 = scaleOf(g);
            g.pointerDown(8, baseX(g) * sc3, baseY(g) * sc3);
            g.pointerMove(8, (baseX(g) + 50f) * sc3, baseY(g) * sc3);
            for (int i = 0; i < 12; i++) g.tick(1f / 60f);
            g.pointerUp(8, (baseX(g) + 50f) * sc3, baseY(g) * sc3);
            check("and it is still grabbable there (no left-half gate)",
                    f(g, 0).x > px + 1f, "dx=" + Math.round(f(g, 0).x - px));

            // The stick's other gestures must survive the move too: a hard
            // upward push from the placed anchor still jumps.
            f(g, 0).spawnT = 0f;
            f(g, 0).hurtT = 0f;
            f(g, 0).onGround = true;
            for (int i = 0; i < 6; i++) g.tick(1f / 60f);
            boolean jumped = false;
            g.pointerDown(11, baseX(g) * sc3, baseY(g) * sc3);
            for (int i = 0; i < 14; i++) {
                g.pointerMove(11, baseX(g) * sc3, (baseY(g) - 74f) * sc3);
                g.tick(1f / 60f);
                if (!f(g, 0).onGround || f(g, 0).vy < -40f) jumped = true;
            }
            g.pointerUp(11, baseX(g) * sc3, (baseY(g) - 74f) * sc3);
            check("a push up from the placed anchor still jumps", jumped,
                    "onGround=" + f(g, 0).onGround + " vy=" + Math.round(f(g, 0).vy));

            // A ring this far inboard must not inflate the gesture-exclusion
            // strips: Android discards *both* rects once either exceeds 200 dp,
            // which would unprotect the right-hand button column as well.
            float[] exPlaced = new float[2];
            call(g, "controlGestureExclusion", new Class<?>[] { float[].class }, exPlaced);
            check("a placed ring cannot inflate the gesture-exclusion strips",
                    exPlaced[0] <= 220.5f && exPlaced[1] <= 220.5f && exPlaced[1] > 40f,
                    "left=" + Math.round(exPlaced[0]) + " right=" + Math.round(exPlaced[1]));
        }

        // ---------------------------------------------------------------- 10
        // Corrupt/absurd saved offsets can never strand the ring off screen.
        g.profile.stickOffsetX = -5000f;
        g.profile.stickOffsetY = 5000f;
        call(g, "resize", new Class<?>[] { int.class, int.class }, 1600, 720);
        check("an absurd saved offset is clamped into the placement box",
                baseX(g) >= 26f - 0.5f && baseX(g) <= 744f + 0.5f
                        && baseY(g) <= 540f - 26f + 0.5f && baseY(g) >= (540f - 92f) - 0.5f,
                "home=" + pt(baseX(g), baseY(g)));
        check("the clamp is written back, so the stored offset matches the screen",
                Math.abs((92f + g.profile.stickOffsetX) - baseX(g)) < 0.6f,
                "dx=" + g.profile.stickOffsetX + " baseX=" + baseX(g));
        check("a NaN offset is rejected before it can poison the layout",
                Profile.validStickOffset(Float.NaN) == 0f
                        && Profile.validStickOffset(Float.POSITIVE_INFINITY) == 0f,
                "NaN->" + Profile.validStickOffset(Float.NaN));

        // ---------------------------------------------------------------- 11
        // Party 3P/4P has its own corner homes (80 units, radius 58); the
        // player's placement has to apply there too.
        g.profile.stickOffsetX = 70f;
        g.profile.stickOffsetY = -40f;
        setField(g, "mode", 6);   // Game.M_PARTY
        setField(g, "partyHumans", 3);
        call(g, "layoutControls", new Class<?>[] {});
        check("the 3P party layout honours the same placement",
                Math.abs(baseX(g) - 150f) < 0.6f && Math.abs(baseY(g) - 420f) < 0.6f,
                "home=" + pt(baseX(g), baseY(g)));
        check("the 3P party default is still its own 80,460 corner",
                Math.abs(defX(g) - 80f) < 0.01f && Math.abs(defY(g) - 460f) < 0.01f,
                "default=" + pt(defX(g), defY(g)));

        // ---------------------------------------------------------------- 12
        // The editor itself must fit the smallest window the activity accepts.
        Game small = boot();
        small.resize(800, 600);          // 600x450 logical: square-ish
        tapButton(small, A_SETTINGS);
        tapButton(small, A_STICK_PLACE);
        check("the editor opens on a small window too", placeOpen(small), "open=false");
        int[] acts = { A_STICK_PLACE, A_STICK_SAVE, A_STICK_RESET, A_STICK_CLOSE };
        boolean onScreen = true, overlapping = false;
        float[][] rects = new float[acts.length][];
        for (int i = 0; i < acts.length; i++) rects[i] = buttonCenter(small, acts[i]);
        float sw = logW(small), sh = logH(small);
        for (int i = 0; i < acts.length; i++) {
            if (rects[i] == null) continue;
            if (rects[i][0] < -0.5f || rects[i][1] < -0.5f
                    || rects[i][2] > sw + 0.5f || rects[i][3] > sh + 0.5f) onScreen = false;
            for (int j = i + 1; j < acts.length; j++) {
                if (rects[j] == null) continue;
                if (rects[i][0] < rects[j][2] - 1f && rects[j][0] < rects[i][2] - 1f
                        && rects[i][1] < rects[j][3] - 1f && rects[j][1] < rects[i][3] - 1f) {
                    overlapping = true;
                }
            }
        }
        check("every editor control stays on screen at 800x600", onScreen, "offscreen");
        check("editor controls never overlap at 800x600", !overlapping, "overlap");

        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) System.exit(1);
    }
}
