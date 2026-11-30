import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * Draw allocation probe.
 *
 * Renders real frames headlessly and counts Path / RectF / Paint objects the
 * draw path creates, using counters compiled into the stub graphics classes.
 * Before 0.3.8 every frame allocated a blade path, hair path, arc RectF and
 * arc paint per fighter, a Painter plus its three Paints, a Btn and RectF per
 * menu button, and a Path per background hill or spike. On a phone that is
 * garbage on every frame and GC pauses in the middle of a fight.
 *
 * Reported per scenario, as objects created per drawn frame.
 */
public final class Draw {
    static int checks = 0, fails = 0;
    static void check(String n, boolean ok, String d) {
        checks++; if (!ok) fails++;
        System.out.println((ok ? "PASS " : "FAIL ") + n + (d.isEmpty() ? "" : "  [" + d + "]"));
    }
    static void call(Object o,String n,Class<?>[] t,Object... a){
        try{Method m=o.getClass().getDeclaredMethod(n,t);m.setAccessible(true);m.invoke(o,a);}catch(Exception e){throw new RuntimeException(e);} }
    static Object invoke(Object o,String n,Class<?>[] t,Object... a){
        try{Method m=o.getClass().getDeclaredMethod(n,t);m.setAccessible(true);return m.invoke(o,a);}catch(Exception e){throw new RuntimeException(e);} }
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

    static Game g;
    static Method draw;
    static Object canvas;
    static int[] marks = new int[4];

    static void mark() {
        marks[0] = android.graphics.Path.ALLOCATED;
        marks[1] = android.graphics.RectF.ALLOCATED;
        marks[2] = android.graphics.Paint.ALLOCATED;
        marks[3] = android.graphics.LinearGradient.ALLOCATED;
    }

    /** Runs `frames` of tick+draw and prints what that cost. */
    static void measure(String label, int frames, boolean simulate) throws Exception {
        for (int i = 0; i < 240; i++) {            // warm up before counting
            if (simulate) g.tick(1f / 60f);
            draw.invoke(g, canvas);
        }
        mark();
        long t0 = System.nanoTime();
        for (int i = 0; i < frames; i++) {
            if (simulate) g.tick(1f / 60f);
            draw.invoke(g, canvas);
        }
        long ms = (System.nanoTime() - t0) / 1000000L;
        double paths = (android.graphics.Path.ALLOCATED - marks[0]) / (double) frames;
        double rects = (android.graphics.RectF.ALLOCATED - marks[1]) / (double) frames;
        double paints = (android.graphics.Paint.ALLOCATED - marks[2]) / (double) frames;
        double grads = (android.graphics.LinearGradient.ALLOCATED - marks[3]) / (double) frames;
        lastPerFrame = paths + rects + paints + grads;
        System.out.printf("%-26s Path %5.2f  RectF %5.2f  Paint %5.2f  Grad %5.2f -> %6.2f objects/frame  (%.3f ms/frame)%n",
                label, paths, rects, paints, grads, lastPerFrame, (double) ms / frames);
    }

    static double lastPerFrame;

    /** Draws, then taps the live hitbox carrying `action`. */
    @SuppressWarnings("unchecked")
    static void tapButton(Game g, Object canvas, int action, Method draw) throws Exception {
        float k = 720f / 540f;
        draw.invoke(g, canvas);
        java.util.ArrayList<Object> btns = (java.util.ArrayList<Object>) field(g, "uiBtns");
        int n = (Integer) field(g, "uiBtnCount");
        for (int i = 0; i < n; i++) {
            Object b = btns.get(i);
            if ((Integer) field(b, "action") == action) {
                android.graphics.RectF r = (android.graphics.RectF) field(b, "r");
                g.pointerDown(9, r.centerX() * k, r.centerY() * k);
                g.pointerUp(9, r.centerX() * k, r.centerY() * k);
                g.tick(1f / 60f);
                draw.invoke(g, canvas);
                return;
            }
        }
        System.out.println("  no button " + action);
    }

    public static void main(String[] a) throws Exception {
        g = new Game(new Context(), new Game.Host() {
            public void announce(String t) {} public void setBright(boolean on) {}
            public void vibrate(int ms) {} public void sfx(int id) {} });
        g.resize(1600, 720);
        Class<?> canvasCls = Class.forName("android.graphics.Canvas");
        canvas = canvasCls.getDeclaredConstructor().newInstance();
        draw = g.getClass().getDeclaredMethod("draw", canvasCls);
        draw.setAccessible(true);

        measure("title screen", 2000, false);

        call(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, 1, 2);
        call(g, "debugStartFight", new Class<?>[] {});
        measure("local duel, Dojo Night", 3000, true);
        double duelAlloc = lastPerFrame;

        int spikeMap = -1;
        for (int i = 0; i < Maps.ALL.length; i++) {
            for (Object hz : Maps.ALL[i].hazards) {
                if (((Maps.Hazard) hz).type == Maps.HAZ_SPIKES) { spikeMap = i; break; }
            }
            if (spikeMap >= 0) break;
        }
        if (spikeMap >= 0) {
            call(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, 1, spikeMap);
            call(g, "debugStartFight", new Class<?>[] {});
            measure("duel, spike arena", 2000, true);
        }

        // Menu hitboxes are pooled now: prove a tap still lands after many draws.
        Game menu = new Game(new Context(), new Game.Host() {
            public void announce(String t) {} public void setBright(boolean on) {}
            public void vibrate(int ms) {} public void sfx(int id) {} });
        menu.resize(1600, 720);
        Method mdraw = menu.getClass().getDeclaredMethod("draw", canvasCls);
        mdraw.setAccessible(true);
        // its own canvas: the shared one belongs to the match game
        Object menuCanvas = canvasCls.getDeclaredConstructor().newInstance();
        for (int i = 0; i < 40; i++) mdraw.invoke(menu, menuCanvas);
        // A real path through the new Supreme Duelist lobby: QUICK -> expand P1
        // weapon drawer -> buy the sword -> ALL MAPS -> select an arena -> START.
        tapButton(menu, menuCanvas, 1, mdraw);           // A_QUICK
        int afterTap = (Integer) invoke(menu, "debugScreen", new Class<?>[] {});
        tapButton(menu, menuCanvas, 251, mdraw);         // A_TOGGLE_P1_WEAPONS
        tapButton(menu, menuCanvas, 201, mdraw);         // the sword card
        tapButton(menu, menuCanvas, 18, mdraw);          // A_WEAPON_BUY
        tapButton(menu, menuCanvas, 19, mdraw);          // A_LOADOUT_NEXT (ALL MAPS)
        int afterNext = (Integer) invoke(menu, "debugScreen", new Class<?>[] {});
        tapButton(menu, menuCanvas, 100, mdraw);         // first arena card (selects)
        tapButton(menu, menuCanvas, 28, mdraw);          // A_START_MATCH
        int afterArena = (Integer) invoke(menu, "debugScreen", new Class<?>[] {});
        check("menu buttons live after 40 pooled draws",
                afterTap == 8 && afterNext == 1 && afterArena == 5,
                "screens " + afterTap + " / " + afterNext + " / " + afterArena);

        // Also benchmark the Supreme Duelist lobby with both drawers expanded: 0 allocations/frame.
        g.backPressed();                                 // pause match
        tapButton(g, canvas, 10, draw);                  // A_QUIT -> S_TITLE
        tapButton(g, canvas, 1, draw);                   // A_QUICK -> S_LOADOUT
        tapButton(g, canvas, 251, draw);                 // A_TOGGLE_P1_WEAPONS
        tapButton(g, canvas, 252, draw);                 // A_TOGGLE_P2_WEAPONS
        int lobbyScreen = (Integer) invoke(g, "debugScreen", new Class<?>[] {});
        check("lobby benchmark actually reaches S_LOADOUT", lobbyScreen == 8,
                "screen=" + lobbyScreen);
        measure("lobby, both drawers open", 1000, false);
        double lobbyAlloc = lastPerFrame;

        check("the match draw path allocates nothing", duelAlloc == 0 && lobbyAlloc == 0,
                String.format("duel=%.2f lobby=%.2f objects/frame", duelAlloc, lobbyAlloc));
        System.out.println("checks=" + checks + " failures=" + fails);
    }
}
