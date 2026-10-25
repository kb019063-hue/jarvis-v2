import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;
import java.util.ArrayList;

/**
 * Checks that every menu fits on screen at every plausible aspect ratio.
 *
 * The menus are laid out in a 540-unit-tall virtual space, so a narrow phone
 * has far less horizontal room than the 1600x720 tablet the coding environment
 * renders. A button placed at a fixed x can end up half off the screen or on
 * top of its neighbour, and nothing about that is visible in a 16:9 screenshot.
 */
public final class LayoutAudit {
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

    static final String[] SCREEN_NAMES = { "TITLE", "MAPS", "ARSENAL", "SETTINGS", "STYLE", "PLAY", "RESULT", "HOW", "LOADOUT" };

    static Game newGame(int pw, int ph) {
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        });
        g.resize(pw, ph);
        return g;
    }

    static void draw(Game g) {
        try {
            Method m = Game.class.getMethod("draw", android.graphics.Canvas.class);
            m.invoke(g, new android.graphics.Canvas());
        } catch (InvocationTargetException e) { throw new RuntimeException(e.getCause()); }
        catch (Exception e) { throw new RuntimeException(e); }
    }

    @SuppressWarnings("unchecked")
    static ArrayList<float[]> buttons(Game g) {
        draw(g);
        ArrayList<float[]> out = new ArrayList<float[]>();
        ArrayList<Object> btns = (ArrayList<Object>) field(g, "uiBtns");
        int count = (Integer) field(g, "uiBtnCount");
        for (int i = 0; i < count; i++) {
            Object b = btns.get(i);
            android.graphics.RectF r = (android.graphics.RectF) field(b, "r");
            int action = (Integer) field(b, "action");
            out.add(new float[] { action, r.left, r.top, r.right, r.bottom });
        }
        return out;
    }

    static int action(String name) {
        try {
            Field f = Game.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.getInt(null);
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    static void tap(Game g, float[] b, float invScale) {
        float cx = (b[1] + b[3]) * 0.5f * invScale;
        float cy = (b[2] + b[4]) * 0.5f * invScale;
        g.pointerDown(1, cx, cy);
        g.pointerUp(1, cx, cy);
        g.tick(1f / 60f);
    }

    /**
     * Walks to a screen the same way a player would. Screens behind the weapon
     * picker need two taps now: the mode button opens the picker, and CHOOSE
     * ARENA carries on to the grid.
     */
    static void goTo(Game g, int screen, float invScale) {
        if (screen == 0) return;
        String[][] paths = {
                null,                                        // TITLE
                { "A_QUICK", "A_LOADOUT_NEXT" },             // MAPS (via the picker)
                { "A_ARSENAL" },                             // ARSENAL
                { "A_SETTINGS" },                            // SETTINGS
                { "A_STYLE" },                               // STYLE
                null,                                        // PLAY: a live match
                null,                                        // RESULT
                { "A_HOW" },                                 // HOW
                { "A_QUICK" }                                // LOADOUT
        };
        String[] path = paths[screen];
        if (path == null) {
            call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
            call(g, "debugStartFight", new Class<?>[] {});
            return;
        }
        for (String actionName : path) {
            int want = action(actionName);
            boolean tapped = false;
            for (float[] b : buttons(g)) {
                if ((int) b[0] == want) { tap(g, b, invScale); tapped = true; break; }
            }
            if (!tapped) return;
        }
    }

    public static void main(String[] args) {
        // The activity is locked to sensorLandscape, so the surface is never
        // taller than it is wide: Android letterboxes rather than handing a
        // portrait surface to a landscape activity. These are the shapes it can
        // actually receive, from a small phone to a square split-screen window.
        int[][] sizes = {
                { 800, 480 },    // small 5:3 phone
                { 1024, 600 },   // 16:9 netbook window
                { 1280, 720 },   // 16:9 landscape
                { 1600, 720 },   // the reference
                { 1920, 1200 },  // 16:10 tablet
                { 2400, 1080 },  // 20:9 landscape
                { 2560, 1600 },  // tablet
                { 3840, 2160 },  // 4K
                { 1024, 1024 },  // square split-screen window
                { 720, 720 },    // the smallest square we can be handed
        };

        for (int[] s : sizes) {
            int pw = s[0], ph = s[1];
            float scale = ph / 540f;
            float viewW = pw / scale, viewH = 540f;
            float inv = scale;

            for (int screen = 0; screen < SCREEN_NAMES.length; screen++) {
                if (screen == 5 || screen == 6) continue;      // covered by the pause menu below
                Game g = newGame(pw, ph);
                goTo(g, screen, inv);
                ArrayList<float[]> btns = buttons(g);
                if (btns.isEmpty()) {
                    check(SCREEN_NAMES[screen] + " has buttons at " + pw + "x" + ph, false, "0 buttons");
                    continue;
                }
                // Every hitbox must be fully on screen.
                for (float[] b : btns) {
                    boolean on = b[1] >= -0.5f && b[2] >= -0.5f && b[3] <= viewW + 0.5f && b[4] <= viewH + 0.5f;
                    if (!on) {
                        check(SCREEN_NAMES[screen] + " button on screen at " + pw + "x" + ph, false,
                                "action " + (int) b[0] + " rect [" + Math.round(b[1]) + "," + Math.round(b[2])
                                        + " .. " + Math.round(b[3]) + "," + Math.round(b[4]) + "] view "
                                        + Math.round(viewW) + "x" + Math.round(viewH));
                    }
                }
                // No two hitboxes may overlap: overlapping buttons swallow taps.
                for (int i2 = 0; i2 < btns.size(); i2++) {
                    for (int j = i2 + 1; j < btns.size(); j++) {
                        float[] a = btns.get(i2), b = btns.get(j);
                        boolean overlap = a[1] < b[3] - 1f && b[1] < a[3] - 1f && a[2] < b[4] - 1f && b[2] < a[4] - 1f;
                        if (overlap) {
                            check(SCREEN_NAMES[screen] + " no overlapping buttons at " + pw + "x" + ph, false,
                                    "actions " + (int) a[0] + " and " + (int) b[0]);
                        }
                    }
                }
                checks++;
            }

            // The arena grid must always offer a way to start the match: on a
            // wide window that lives in the loadout sidebar, on a narrow one in
            // a bottom bar. Without both, the grid is a dead end.
            {
                Game gm = newGame(pw, ph);
                goTo(gm, 1, inv);
                boolean toPicker = false, start = false;
                for (float[] b : buttons(gm)) {
                    if ((int) b[0] == 27) toPicker = true;
                    if ((int) b[0] == 28) start = true;
                }
                check("arena grid can change weapon at " + pw + "x" + ph, toPicker, "no A_TO_LOADOUT");
                check("arena grid can start at " + pw + "x" + ph, start, "no A_START_MATCH");
            }

            // Lobby with both weapon drawers expanded & scrolled: zero overlaps, all on-screen, FIGHT! live.
            {
                Game gl = newGame(pw, ph);
                goTo(gl, 8, inv);
                for (int actId : new int[] { 251, 254, 252 }) {
                    for (float[] b : buttons(gl)) {
                        if ((int) b[0] == actId) {
                            gl.pointerDown(1, ((b[1] + b[3]) * 0.5f) * inv, ((b[2] + b[4]) * 0.5f) * inv);
                            gl.pointerUp(1, ((b[1] + b[3]) * 0.5f) * inv, ((b[2] + b[4]) * 0.5f) * inv);
                            gl.tick(1f / 60f);
                            break;
                        }
                    }
                }
                ArrayList<float[]> lb = buttons(gl);
                boolean hasStart = false;
                for (int i2 = 0; i2 < lb.size(); i2++) {
                    float[] a = lb.get(i2);
                    if ((int) a[0] == 28) hasStart = true;
                    boolean on = a[1] >= -0.5f && a[2] >= -0.5f && a[3] <= viewW + 0.5f && a[4] <= viewH + 0.5f;
                    if (!on) {
                        check("expanded lobby button on screen at " + pw + "x" + ph, false,
                                "action " + (int) a[0]);
                    }
                    for (int j = i2 + 1; j < lb.size(); j++) {
                        float[] b = lb.get(j);
                        boolean overlap = a[1] < b[3] - 1f && b[1] < a[3] - 1f && a[2] < b[4] - 1f && b[2] < a[4] - 1f;
                        if (overlap) {
                            check("expanded lobby no overlapping buttons at " + pw + "x" + ph, false,
                                    "actions " + (int) a[0] + " and " + (int) b[0]);
                        }
                    }
                }
                check("expanded lobby keeps FIGHT live at " + pw + "x" + ph, hasStart, "no A_START_MATCH");
            }

            // The pause menu is drawn over a live match.
            Game g = newGame(pw, ph);
            call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
            call(g, "debugStartFight", new Class<?>[] {});
            g.pointerDown(1, (viewW - 40) * inv, 108 * inv);
            g.pointerUp(1, (viewW - 40) * inv, 108 * inv);
            g.tick(1f / 60f);
            boolean paused = (Boolean) invoke(g, "debugPaused", new Class<?>[] {});
            check("pause opens at " + pw + "x" + ph, paused, "paused=false");
            ArrayList<float[]> pb = buttons(g);
            check("pause menu has buttons at " + pw + "x" + ph, pb.size() >= 3, "buttons=" + pb.size());
            for (float[] b : pb) {
                boolean on = b[1] >= -0.5f && b[2] >= -0.5f && b[3] <= viewW + 0.5f && b[4] <= viewH + 0.5f;
                if (!on) {
                    check("pause button on screen at " + pw + "x" + ph, false,
                            "action " + (int) b[0] + " rect [" + Math.round(b[1]) + "," + Math.round(b[2])
                                    + " .. " + Math.round(b[3]) + "," + Math.round(b[4]) + "]");
                }
            }
        }
        System.out.println("checks=" + checks + " failures=" + fails);
    }
}
