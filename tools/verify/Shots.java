import android.content.Context;
import android.graphics.Canvas;
import com.arena.duelist.*;
import java.lang.reflect.*;
import raster.RasterDump;

/**
 * Renders menu screens to a PNG so the layout can actually be looked at.
 *
 * The probes prove hitboxes are on screen; they cannot tell you a button looks
 * wrong. This drives the real Game.draw through a display-list sink and lets
 * tools/verify/render_menu.py rasterise it with Pillow.
 *
 * Usage: java Shots <outDir> [width height]
 */
public final class Shots {
    static Method draw;

    static void call(Object o, String n, Class<?>[] t, Object... a) {
        try {
            Method m = o.getClass().getDeclaredMethod(n, t);
            m.setAccessible(true);
            m.invoke(o, a);
        } catch (InvocationTargetException e) {
            throw new RuntimeException(e.getCause());
        } catch (Exception e) {
            throw new RuntimeException(e);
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

    static Game game(int pw, int ph) {
        Canvas.WIDTH = pw;
        Canvas.HEIGHT = ph;
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        });
        g.resize(pw, ph);
        return g;
    }

    /** Draws the current screen into `file` + ".txt" for the renderer. */
    static void shot(Game g, String dir, String name) {
        String path = dir + "/" + name + ".txt";
        try {
            RasterDump dump = new RasterDump(path, Canvas.WIDTH, Canvas.HEIGHT);
            Canvas.SINK = dump;
            Method d = Game.class.getMethod("draw", Canvas.class);
            d.invoke(g, new Canvas());
            dump.close();
            Canvas.SINK = null;
        } catch (InvocationTargetException e) {
            throw new RuntimeException(e.getCause());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        System.out.println("wrote " + path);
    }

    static void tap(Game g, int action) {
        // hitboxes are built by the draw pass, so draw once before reading them
        g.draw(new Canvas());
        float[] p = (float[]) invoke(g, "debugBtnCenter", new Class<?>[] { int.class }, action);
        if (p == null) {
            System.out.println("  no button for action " + action);
            return;
        }
        float k = Canvas.HEIGHT / 540f;
        g.pointerDown(9, p[0] * k, p[1] * k);
        g.pointerUp(9, p[0] * k, p[1] * k);
        g.tick(1f / 60f);
        g.draw(new Canvas());
    }

    static int action(String name) {
        try {
            Field f = Game.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.getInt(null);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static void main(String[] args) {
        String dir = args.length > 0 ? args[0] : "/tmp/shots";
        int pw = args.length > 2 ? Integer.parseInt(args[1]) : 1600;
        int ph = args.length > 2 ? Integer.parseInt(args[2]) : 720;
        new java.io.File(dir).mkdirs();

        Game g = game(pw, ph);
        shot(g, dir, "title");

        // weapon picker, reached the way a player reaches it
        tap(g, action("A_QUICK"));
        shot(g, dir, "loadout");

        // select a locked weapon: the BUY button appears
        int locked = 1;                     // Sword, 120 coins: affordable at 250
        tap(g, action("A_WEAPON_BASE") + locked);
        shot(g, dir, "loadout-locked");

        // buy it and look again
        tap(g, action("A_WEAPON_BUY"));
        shot(g, dir, "loadout-bought");

        // an unaffordable card must say so instead of spending nothing silently
        tap(g, action("A_WEAPON_BASE") + 5);   // Hammer, 700
        shot(g, dir, "loadout-cannot-afford");
        tap(g, action("A_WEAPON_BASE") + 1);   // back to the bought sword

        // on to the arena grid
        tap(g, action("A_LOADOUT_NEXT"));
        shot(g, dir, "maps");

        // a wide window shows the loadout side panel; START begins the match
        Game w = game(pw, ph);
        tap(w, action("A_QUICK"));
        tap(w, action("A_LOADOUT_NEXT"));
        tap(w, action("A_MAP_BASE") + 3);
        shot(w, dir, "maps-selected");

        // a live match, to prove the renderer handles the world too
        Game live = game(pw, ph);
        call(live, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 3);
        call(live, "debugStartFight", new Class<?>[] {});
        for (int i = 0; i < 90; i++) live.tick(1f / 60f);
        shot(live, dir, "match");

        Game h = game(pw, ph);
        tap(h, action("A_SETTINGS"));
        shot(h, dir, "settings");
        Game i = game(pw, ph);
        tap(i, action("A_STYLE"));
        shot(i, dir, "style");
        Game j = game(pw, ph);
        tap(j, action("A_ARSENAL"));
        shot(j, dir, "shop");
        System.out.println("done");
    }
}
