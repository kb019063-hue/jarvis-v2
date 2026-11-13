import android.content.Context;
import android.graphics.Canvas;
import com.arena.duelist.*;
import java.lang.reflect.*;
import raster.RasterDump;

/**
 * Renders every arena in-match to a PNG so the map design can actually be
 * looked at. MapAudit proves geometry is reachable and within budget; it cannot
 * tell you an arena reads as a plain box with two ledges.
 *
 * Usage: java MapShots <outDir> [arenaIndex ...]
 */
public final class MapShots {
    static void call(Object o, String n, Class<?>[] t, Object... a) {
        try {
            Method m = o.getClass().getDeclaredMethod(n, t);
            m.setAccessible(true);
            m.invoke(o, a);
        } catch (InvocationTargetException e) { throw new RuntimeException(e.getCause()); }
        catch (Exception e) { throw new RuntimeException(e); }
    }

    static Object invoke(Object o, String n, Class<?>[] t, Object... a) {
        try {
            Method m = o.getClass().getDeclaredMethod(n, t);
            m.setAccessible(true);
            return m.invoke(o, a);
        } catch (InvocationTargetException e) { throw new RuntimeException(e.getCause()); }
        catch (Exception e) { throw new RuntimeException(e); }
    }

    public static void main(String[] args) throws Exception {
        String dir = args.length > 0 ? args[0] : "/tmp/mapshots";
        new java.io.File(dir).mkdirs();
        Canvas.WIDTH = 1600; Canvas.HEIGHT = 720;

        java.util.List<Integer> which = new java.util.ArrayList<Integer>();
        for (int i = 1; i < args.length; i++) which.add(Integer.parseInt(args[i]));
        if (which.isEmpty()) for (int i = 0; i < Maps.ALL.length; i++) which.add(i);

        for (int idx : which) {
            Game g = new Game(new Context(), new Game.Host() {
                public void announce(String t) { } public void setBright(boolean on) { }
                public void vibrate(int ms) { } public void sfx(int id) { }
            });
            g.resize(1600, 720);
            call(g, "debugSeed", new Class<?>[] { long.class }, 7L);
            call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 1, idx);
            call(g, "debugStartFight", new Class<?>[] {});
            call(g, "debugSuppressPickups", new Class<?>[] {});

            // Two fighters apart in the middle of the floor so the camera frames
            // the real play space instead of hugging one spawn.
            Maps.Arena a = Maps.ALL[idx];
            Fighter p1 = (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, 0);
            Fighter p2 = (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, 1);
            float mid = a.spawnAx + (a.spawnBx - a.spawnAx) * 0.5f;
            p1.reset(mid - 130f, a.spawnAy);
            p2.reset(mid + 130f, a.spawnAy);
            p1.spawnT = p2.spawnT = 0f;

            // Let hazards/lasers/saws animate into a visibly active phase.
            for (int i = 0; i < 40; i++) { g.tick(1f / 60f); }

            String path = dir + "/map-" + String.format("%02d", idx) + ".txt";
            RasterDump dump = new RasterDump(path, Canvas.WIDTH, Canvas.HEIGHT);
            Canvas.SINK = dump;
            Method d = Game.class.getMethod("draw", Canvas.class);
            d.invoke(g, new Canvas());
            dump.close();
            Canvas.SINK = null;
            System.out.println("wrote " + path + "  " + a.name);
        }
    }
}
