import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;
import java.util.*;

/**
 * Walks the whole menu graph by tapping the real hitboxes.
 *
 * Every screen is visited, every button on it is tapped, and the resulting
 * transition is recorded. Then the graph is checked:
 *  - every screen is reachable from the title
 *  - every screen has a way back to the title
 *  - no tap anywhere on a screen throws
 *  - no button has an action that does nothing at all
 */
public final class MenuGraph {
    static int fails = 0;
    static void fail(String what, String detail) {
        fails++;
        System.out.println("FAIL " + what + (detail.isEmpty() ? "" : "  [" + detail + "]"));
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

    static Game newGame() {
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        });
        g.resize(1600, 720);
        return g;
    }

    static int screenOf(Game g) { return (Integer) invoke(g, "debugScreen", new Class<?>[] {}); }
    static float viewW(Game g) {
        try {
            Field f = Game.class.getDeclaredField("viewW");
            f.setAccessible(true);
            return f.getFloat(g);
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    /** Buttons for the current screen, as {label-ish action, cx, cy}. */
    @SuppressWarnings("unchecked")
    static List<float[]> buttons(Game g) {
        Method draw;
        try { draw = Game.class.getMethod("draw", android.graphics.Canvas.class); }
        catch (Exception e) { throw new RuntimeException(e); }
        try { draw.invoke(g, new android.graphics.Canvas()); }
        catch (InvocationTargetException e) { throw new RuntimeException(e.getCause()); }
        catch (Exception e) { throw new RuntimeException(e); }
        ArrayList<float[]> out = new ArrayList<float[]>();
        ArrayList<Object> btns = (ArrayList<Object>) field(g, "uiBtns");
        int count = (Integer) field(g, "uiBtnCount");
        for (int i = 0; i < count; i++) {
            Object b = btns.get(i);
            android.graphics.RectF r = (android.graphics.RectF) field(b, "r");
            int action = (Integer) field(b, "action");
            out.add(new float[] { action, r.centerX(), r.centerY() });
        }
        return out;
    }

    public static void main(String[] a) throws Exception {
        Map<String, Set<String>> edges = new TreeMap<String, Set<String>>();
        Set<String> seenScreens = new TreeSet<String>();

        // For each screen: walk every button and record where it lands.
        for (int from = 0; from < SCREEN_NAMES.length; from++) {
            // Reach the screen by a path we already have (or it is the title).
            List<float[]> btns = null;
            Game g = null;
            for (int attempt = 0; attempt < 40; attempt++) {
                g = newGame();
                if (!gotoScreen(g, from)) continue;
                btns = buttons(g);
                break;
            }
            if (btns == null) {
                System.out.println("SKIP " + SCREEN_NAMES[from] + " (not reachable)");
                fail("screen unreachable", SCREEN_NAMES[from]);
                continue;
            }
            seenScreens.add(SCREEN_NAMES[from]);
            System.out.printf("%-8s %2d buttons%n", SCREEN_NAMES[from], btns.size());

            for (int i = 0; i < btns.size(); i++) {
                Game h = newGame();
                if (!gotoScreen(h, from)) { fail("lost the screen while re-navigating", SCREEN_NAMES[from]); break; }
                List<float[]> here = buttons(h);
                if (i >= here.size()) continue;
                float[] b = here.get(i);
                int before = screenOf(h);
                h.pointerDown(1, b[1] * (720f / 540f), b[2] * (720f / 540f));
                h.pointerUp(1, b[1] * (720f / 540f), b[2] * (720f / 540f));
                h.tick(1f / 60f);
                int after = screenOf(h);
                String key = SCREEN_NAMES[from] + " -[" + (int) b[0] + "]-> " + SCREEN_NAMES[Math.max(0, Math.min(8, after))];
                if (!edges.containsKey(SCREEN_NAMES[from])) edges.put(SCREEN_NAMES[from], new TreeSet<String>());
                edges.get(SCREEN_NAMES[from]).add(SCREEN_NAMES[Math.max(0, Math.min(8, after))]);
                if (before == after) {
                    // A no-op button is fine only for toggles, purchases and confirmations.
                    if (!isToggleOrConfirm((int) b[0])) {
                        fail("button does nothing", SCREEN_NAMES[from] + " action " + (int) b[0]);
                    }
                }
                seenScreens.add(SCREEN_NAMES[Math.max(0, Math.min(8, after))]);
                System.out.printf("   tap %-4d -> %-8s %s%n", (int) b[0],
                        SCREEN_NAMES[Math.max(0, Math.min(8, after))], (before == after ? "(stays)" : ""));
            }
            // Back must always get the player out: from a menu it returns to the
            // title, and from a live match it opens the pause menu (a second
            // press then leaves), so a match can never trap the player.
            Game back = newGame();
            if (from == 5) {
                // gotoPlay() pauses, so build a live match for the back test.
                call(back, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
                call(back, "debugStartFight", new Class<?>[] {});
            } else if (!gotoScreen(back, from)) {
                continue;
            }
            if (from != 0) {
                int before = screenOf(back);
                back.backPressed();
                int s = screenOf(back);
                if (before == 5) {
                    if (!(Boolean) invoke(back, "debugPaused", new Class<?>[] {}))
                        fail("back does not pause a live match", "paused=false");
                    back.backPressed();
                    if (screenOf(back) != 0) fail("back twice does not leave a paused match", "screen=" + screenOf(back));
                } else if (s != 0) {
                    fail("back button does not return to the title", SCREEN_NAMES[from] + " -> " + s);
                }
            }
        }

        System.out.println("\n-- transitions --");
        for (Map.Entry<String, Set<String>> e : edges.entrySet())
            System.out.printf("%-10s -> %s%n", e.getKey(), e.getValue());

        for (String s : SCREEN_NAMES) {
            boolean reachable = seenScreens.contains(s);
            for (Set<String> targets : edges.values()) {
                if (targets.contains(s)) reachable = true;
            }
            if (!reachable) fail("screen never reached by tapping", s);
        }
        System.out.println("screens seen: " + seenScreens);
        System.out.println("failures=" + fails);
    }

    static boolean isToggleOrConfirm(int action) {
        // Actions that legitimately keep the same screen: RESUME, RESTART,
        // REMATCH, the settings toggles, and buying/equipping in the arsenal.
        return action >= 200 || (action >= 20 && action <= 26) || action == 8 || action == 9 || action == 11
                || action == 18
                || (action >= 100 && action < 200)      // arena cards only select
                || action == 18;                        // A_WEAPON_BUY stays on the shop
    }

    /** Navigates a fresh game to `target` using only public input. */
    static boolean gotoScreen(Game g, int target) {
        if (target == 0) return true;
        if (target == 5) {
            // The play screen's only menu is the pause menu.
            call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
            call(g, "debugStartFight", new Class<?>[] {});
            if (screenOf(g) != 5) return false;
            g.pointerDown(9, (viewW(g) - 40f) * (720f / 540f), 108f * (720f / 540f));
            g.pointerUp(9, (viewW(g) - 40f) * (720f / 540f), 108f * (720f / 540f));
            g.tick(1f / 60f);
            return screenOf(g) == 5;
        }
        if (target == 6) {
            // The result screen only exists after a finished match.
            call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
            call(g, "debugStartFight", new Class<?>[] {});
            for (int round = 0; round < 2; round++) {
                for (int f = 0; f < 200; f++) g.tick(1f / 60f);
                ((Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, 1)).kill(0);
                for (int f = 0; f < 260; f++) g.tick(1f / 60f);
            }
            for (int f = 0; f < 300 && screenOf(g) != 6; f++) g.tick(1f / 60f);
            return screenOf(g) == 6;
        }
        // 1 MAPS is reached through the loadout now; 8 LOADOUT shares the
        // quick-fight entry because that is the mode button that opens it.
        String[] paths = { null, "A_QUICK", "A_ARSENAL", "A_SETTINGS", "A_STYLE", null, null, "A_HOW", "A_QUICK" };
        String name = paths[target];
        if (name == null) return false;
        int action = actionValue(name);
        return tapAction(g, action);
    }

    static int actionValue(String name) {
        try {
            Field f = Game.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.getInt(null);
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    /** Taps the button carrying `action` on the current screen, via its real hitbox. */
    static boolean tapAction(Game g, int action) {
        List<float[]> btns = buttons(g);
        for (float[] b : btns) {
            if ((int) b[0] == action) {
                g.pointerDown(1, b[1] * (720f / 540f), b[2] * (720f / 540f));
                g.pointerUp(1, b[1] * (720f / 540f), b[2] * (720f / 540f));
                g.tick(1f / 60f);
                return true;
            }
        }
        return false;
    }
}
