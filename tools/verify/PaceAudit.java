import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.view.Surface;
import android.view.SurfaceHolder;
import com.arena.duelist.*;
import raster.RasterDump;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Random;
import java.util.concurrent.CountDownLatch;

/** End-to-end discovery, pacing, fixed-step budget and actual JVM loop checks. */
public final class PaceAudit {
    private static int checks, failures;
    private static final Class<?>[] NONE = new Class<?>[0];
    private static final Game.Host HOST = new Game.Host() {
        public void announce(String s) { }
        public void setBright(boolean b) { }
        public void vibrate(int ms) { }
        public void sfx(int id) { }
    };

    static void check(String name, boolean ok, String detail) {
        checks++;
        if (!ok) failures++;
        System.out.println((ok ? "PASS " : "FAIL ") + name
                + (detail.isEmpty() ? "" : "  [" + detail + "]"));
    }

    static Object invoke(Object o, String name, Class<?>[] types, Object... args) {
        try {
            Method m = o.getClass().getDeclaredMethod(name, types);
            m.setAccessible(true);
            return m.invoke(o, args);
        } catch (InvocationTargetException e) { throw new RuntimeException(e.getCause()); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    static Object field(Object o, String name) {
        try {
            Field f = o.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    static int constant(String name) {
        try {
            Field f = Game.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.getInt(null);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    static Game game(int w, int h) {
        Game g = new Game(new Context(), HOST);
        g.resize(w, h);
        g.profile.sound = false;
        g.profile.voice = false;
        return g;
    }
    static float[] button(Game g, int action) {
        for (float[] b : LayoutAudit.buttons(g)) if ((int) b[0] == action) return b;
        return null;
    }
    static boolean tap(Game g, int action, float scale) {
        float[] b = button(g, action);
        if (b == null) return false;
        LayoutAudit.tap(g, b, scale);
        return true;
    }
    static String capturedText(Game g, int w, int h) throws Exception {
        File tmp = File.createTempFile("duelist-ui-", ".txt");
        RasterDump dump = new RasterDump(tmp.getAbsolutePath(), w, h);
        try {
            Canvas.SINK = dump;
            g.draw(new Canvas());
        } finally {
            Canvas.SINK = null;
            dump.close();
        }
        StringBuilder out = new StringBuilder();
        BufferedReader r = new BufferedReader(new FileReader(tmp));
        try { String line; while ((line = r.readLine()) != null) out.append(line).append('\n'); }
        finally { r.close(); tmp.delete(); }
        return out.toString();
    }

    static void selectionAndUi() throws Exception {
        Context ctx = new Context();
        SharedPreferences p = ctx.getSharedPreferences("duelist", Context.MODE_PRIVATE);
        p.edit().clear().commit();
        Profile fresh = new Profile(ctx);
        check("new and upgraded profiles default to slow 80%", fresh.matchPace == Profile.PACE_SLOW, "");
        fresh.coins = 1234;
        fresh.character = CharacterMotion.NINJA;
        fresh.matchPace = Profile.PACE_SLOWER;
        fresh.save();
        Profile restored = new Profile(ctx);
        check("pace persists with existing coins and character", restored.matchPace == Profile.PACE_SLOWER
                && restored.coins == 1234 && restored.character == CharacterMotion.NINJA, "");
        p.edit().putInt("match_pace", -42).commit();
        check("invalid pace safely falls back to 80%", new Profile(ctx).matchPace == Profile.PACE_SLOW, "");
        p.edit().clear().commit();

        boolean title = true, wardrobe = true, cycle = true, localP2 = true;
        int[][] sizes = {{2280,1080},{1600,720},{1280,720},{800,480},{720,720}};
        int aStyle = constant("A_STYLE"), aQuick = constant("A_QUICK"), aLocal = constant("A_LOCAL");
        int aPace = constant("A_MATCH_PACE"), aP1 = constant("A_P1_CHARACTER_NEXT");
        int aP2 = constant("A_P2_CHARACTER_NEXT"), aGear = constant("A_P1_HAIR_NEXT");
        for (int[] size : sizes) {
            p.edit().clear().commit();
            Game g = game(size[0], size[1]);
            float scale = size[1] / 540f;
            float[] entry = button(g, aStyle);
            String titleText = capturedText(g, size[0], size[1]);
            title &= entry != null && entry[3] - entry[1] >= 127f && titleText.contains("CHARACTERS");
            wardrobe &= tap(g, aStyle, scale);
            String styleText = capturedText(g, size[0], size[1]);
            float[] choices = button(g, constant("A_CHARACTER_BASE"));
            wardrobe &= styleText.contains("CHOOSE A CHARACTER")
                    && styleText.contains("TAP A NAME") && choices != null && choices[2] < 160f;
            wardrobe &= tap(g, constant("A_CHARACTER_BASE") + CharacterMotion.NINJA, scale)
                    && g.profile.character == CharacterMotion.NINJA;
            g.backPressed();
            cycle &= tap(g, aQuick, scale) && button(g, aGear) != null && button(g, aPace) != null;
            String lobbyText = capturedText(g, size[0], size[1]);
            cycle &= lobbyText.contains("SPEED") && lobbyText.contains("80%") && lobbyText.contains("CHAR");
            int skin = g.profile.skinColor, hair = g.profile.hairStyle, back = g.profile.backGear;
            cycle &= tap(g, aP1, scale) && g.profile.character == CharacterMotion.CLASSIC;
            cycle &= g.profile.skinColor == skin && g.profile.hairStyle == hair && g.profile.backGear == back;
            cycle &= tap(g, aPace, scale) && g.profile.matchPace == Profile.PACE_SLOWER;
            cycle &= tap(g, aPace, scale) && g.profile.matchPace == Profile.PACE_NORMAL;
            cycle &= tap(g, aPace, scale) && g.profile.matchPace == Profile.PACE_SLOW;
            cycle &= new Profile(ctx).matchPace == Profile.PACE_SLOW;
            g.backPressed();
            localP2 &= tap(g, aLocal, scale) && button(g, aP2) != null;
            localP2 &= tap(g, aP2, scale) && tap(g, aP2, scale)
                    && g.profile.p2Character == CharacterMotion.TRAINED;
            localP2 &= tap(g, constant("A_START_MATCH"), scale)
                    && ((Fighter)invoke(g, "debugFighter", new Class<?>[]{int.class}, 1)).character == CharacterMotion.TRAINED;
        }
        check("large labelled CHARACTERS entry is visible on title", title, "five screen sizes including 2280x1080");
        check("character choices are the first row and tappable", wardrobe, "five screen sizes");
        check("1P lobby exposes character and pace without losing gear", cycle, "five screen sizes");
        check("2P lobby cycles and applies the saved 2P character", localP2, "five screen sizes");

        boolean objectiveP2 = true;
        String[][] modes = {{"A_PARTY","A_PARTY_HUMANS"}, {"A_KOOUT","A_KOOUT_HUMANS"},
                {"A_CROWN","A_CROWN_HUMANS"}, {"A_BOMBTAG","A_BOMBTAG_HUMANS"},
                {"A_GUNGAME","A_GUNGAME_HUMANS"}};
        for (String[] mode : modes) {
            p.edit().clear().commit();
            Game g = game(1600,720);
            float scale=720f/540f;
            objectiveP2 &= tap(g,constant(mode[0]),scale);
            objectiveP2 &= button(g,aP2)==null; // CPU initially
            objectiveP2 &= tap(g,constant(mode[1]),scale) && button(g,aP2)!=null;
            objectiveP2 &= tap(g,aP2,scale) && tap(g,aP2,scale) && tap(g,aP2,scale);
            objectiveP2 &= tap(g,constant("A_START_MATCH"),scale);
            Fighter f=(Fighter)invoke(g,"debugFighter",new Class<?>[]{int.class},1);
            objectiveP2 &= f.character==CharacterMotion.NINJA && !f.cpu;
        }
        check("2P objective and Party lobbies expose and apply player 2's character", objectiveP2, "five modes");

        p.edit().clear().commit();
        Game party=game(1600,720);
        float sc=720f/540f;
        boolean shared = tap(party,constant("A_PARTY"),sc)
                && tap(party,constant("A_PARTY_HUMANS"),sc)
                && tap(party,constant("A_PARTY_HUMANS"),sc)
                && tap(party,constant("A_PARTY_HUMANS"),sc)
                && tap(party,aP1,sc) && tap(party,aP1,sc)
                && tap(party,aP2,sc) && tap(party,aP2,sc) && tap(party,aP2,sc)
                && tap(party,constant("A_START_MATCH"),sc);
        Fighter f3=(Fighter)invoke(party,"debugFighter",new Class<?>[]{int.class},2);
        Fighter f4=(Fighter)invoke(party,"debugFighter",new Class<?>[]{int.class},3);
        shared &= f3.character==CharacterMotion.TRAINED && f4.character==CharacterMotion.NINJA
                && !f3.cpu && !f4.cpu;
        check("4-player Party preserves P3/P4 shared character ownership",shared,"");

        p.edit().clear().commit();
        Game party2=game(1600,720);
        party2.profile.skinColor=0xFF11AA22;
        party2.profile.p2SkinColor=0xFF2288CC;
        party2.profile.p2HairStyle=4;
        party2.profile.p2BackGear=2;
        boolean p2Style = tap(party2,constant("A_PARTY"),sc)
                && tap(party2,constant("A_PARTY_HUMANS"),sc);
        button(party2,aP2); // redraws the actual lobby preview
        Fighter preview=(Fighter)field(party2,"previewOpponent");
        p2Style &= preview.color==party2.profile.p2SkinColor && preview.hair==4 && preview.backGear==2;
        p2Style &= tap(party2,constant("A_START_MATCH"),sc);
        Fighter inGame=(Fighter)invoke(party2,"debugFighter",new Class<?>[]{int.class},1);
        p2Style &= inGame.color==party2.profile.p2SkinColor && inGame.hair==4 && inGame.backGear==2;
        check("human Party P2 preview and match retain the independent color, headgear and back gear",p2Style,"");

        p.edit().clear().commit();
        Game football=game(1600,720);
        boolean footballSelection = tap(football,aStyle,sc)
                && tap(football,constant("A_STYLE_P2"),sc)
                && tap(football,constant("A_CHARACTER_BASE")+CharacterMotion.NINJA,sc);
        football.backPressed();
        footballSelection &= tap(football,constant("A_FOOTBALL_LOCAL"),sc)
                && ((Fighter)invoke(football,"debugFighter",new Class<?>[]{int.class},1)).character==CharacterMotion.NINJA;
        check("football applies the character saved in the title screen",footballSelection,"");

        boolean allModes = true, noChange = true;
        for (int mode = 0; mode <= 10; mode++) {
            p.edit().clear().commit();
            Game g = game(1600,720);
            invoke(g, "debugStartMatch", new Class<?>[]{int.class,int.class}, mode, 0);
            g.suspend();
            int diff = g.profile.difficulty, mod = (Integer)invoke(g, "debugBattleModifier", NONE);
            float speedA = ((Fighter)invoke(g, "debugFighter", new Class<?>[]{int.class}, 0)).speedScale;
            float speedB = ((Fighter)invoke(g, "debugFighter", new Class<?>[]{int.class}, 1)).speedScale;
            allModes &= tap(g, aPace, 720f/540f)
                    && (Boolean)invoke(g, "debugPaused", NONE)
                    && g.profile.matchPace == Profile.PACE_SLOWER
                    && ((Integer)invoke(g, "loopPacePercent", NONE)) == 100;
            allModes &= tap(g, constant("A_RESUME"), 720f/540f)
                    && !(Boolean)invoke(g, "debugPaused", NONE)
                    && ((Integer)invoke(g, "loopPacePercent", NONE)) == 65;
            noChange &= g.profile.difficulty == diff && ((Integer)invoke(g, "debugBattleModifier", NONE)) == mod
                    && ((Fighter)invoke(g, "debugFighter", new Class<?>[]{int.class}, 0)).speedScale == speedA
                    && ((Fighter)invoke(g, "debugFighter", new Class<?>[]{int.class}, 1)).speedScale == speedB;
        }
        check("pause menu can change speed in all 11 modes, including football", allModes, "");
        check("changing pace does not alter fighter stats, CPU difficulty or MOD", noChange, "");
        p.edit().clear().commit();
    }

    static Object clock(long now) throws Exception {
        Class<?> c = Class.forName("com.arena.duelist.GameView$StepClock");
        Constructor<?> constructor = c.getDeclaredConstructor(long.class);
        constructor.setAccessible(true);
        return constructor.newInstance(now);
    }
    static int advance(Object c, long now, int percent) {
        return (Integer)invoke(c, "advance", new Class<?>[]{long.class,int.class}, now, percent);
    }
    static void deterministicClock() throws Exception {
        boolean ratios = true, noFast = true, bounded = true;
        for (int hz : new int[]{10,15,24,30,60,90,120,144,240}) {
            for (int pct : new int[]{65,80,100}) {
                Object c = clock(0L);
                int ticks = 0;
                for (int i=1; i<=hz*10; i++) {
                    long now = i * 1_000_000_000L / hz;
                    int n = advance(c,now,pct);
                    ticks += n;
                    bounded &= n >= 0 && n <= 7;
                    noFast &= ticks * 100_000_000_000L <= now * 60L * pct;
                }
                ratios &= ticks == 10 * 60 * pct / 100;
            }
        }
        Object c = clock(0L);
        int first = advance(c, 100_000_000L, 100);
        int back = advance(c, 50_000_000L, 100);
        int repeated = advance(c, 100_000_000L, 100);
        int hitch = advance(c, 1_100_000_000L, 100);
        check("65%, 80% and 100% pacing is exact at 10–240 render Hz", ratios, "10 simulated real seconds");
        check("tick budget never advances ahead of supplied wall time", noFast && bounded, "");
        check("clock regressions cannot double-count time and hitches are capped",
                first == 6 && back == 0 && repeated == 0 && hitch == 6,
                "first="+first+" backwards="+back+" repeated="+repeated+" hitch="+hitch);

        Random rnd = new Random(42);
        for (int pct : new int[]{65,80,100}) {
            c = clock(0L); long now=0L; int ticks=0;
            for (int i=0; i<3000; i++) {
                now += 2_000_000L + rnd.nextInt(60_000_000);
                ticks += advance(c, now, pct);
                noFast &= ticks * 100_000_000_000L <= now * 60L * pct;
            }
        }
        check("jittered render cadence cannot speed the simulation up", noFast, "9,000 jitter intervals");
    }

    /** A test Surface makes surfaceCreated eligible; the view's own holder is a null renderer. */
    static final class ValidHolder implements SurfaceHolder {
        private final Surface s = new Surface() { @Override public boolean isValid() { return true; } };
        public Surface getSurface() { return s; }
        public Canvas lockCanvas() { return null; }
        public void unlockCanvasAndPost(Canvas c) { }
        public void addCallback(SurfaceHolder.Callback c) { }
        public void setFixedSize(int w, int h) { }
        public void setSizeFromLayout() { }
        public int getSurfaceWidth() { return 1600; }
        public int getSurfaceHeight() { return 720; }
    }
    static void realLoop() throws Exception {
        new Context().getSharedPreferences("duelist", Context.MODE_PRIVATE).edit().clear().commit();
        GameView view = new GameView(new Context());
        view.layout(0,0,1600,720);
        Game g = view.game();
        invoke(g, "debugSeed", new Class<?>[]{long.class}, 31L);
        invoke(g, "debugStartMatch", new Class<?>[]{int.class,int.class}, 1, 0);
        invoke(g, "debugStartFight", NONE);
        ((Fighter)invoke(g,"debugFighter",new Class<?>[]{int.class},1)).cpu = false;
        view.resumeLoop(); // fake built-in Surface is invalid
        ValidHolder holder = new ValidHolder();
        view.surfaceCreated(holder);
        Thread.sleep(150);
        boolean ratios = true;
        StringBuilder detail = new StringBuilder();
        try {
            for (int pace : new int[]{Profile.PACE_NORMAL, Profile.PACE_SLOW, Profile.PACE_SLOWER}) {
                long start; float before;
                synchronized (g) {
                    g.profile.matchPace = pace;
                    invoke(g, "debugSetRoundClock", new Class<?>[]{float.class}, 90f);
                    before = ((Number)field(g,"roundClock")).floatValue();
                    start = System.nanoTime();
                }
                Thread.sleep(1300);
                long end; float after;
                synchronized (g) {
                    after = ((Number)field(g,"roundClock")).floatValue();
                    end = System.nanoTime();
                }
                double wall = (end-start) / 1e9;
                double ratio = (before-after) / wall;
                double target = Profile.PACE_PERCENT[pace] / 100.0;
                ratios &= Math.abs(ratio-target) < 0.09;
                if (detail.length()>0) detail.append(", ");
                detail.append(Profile.PACE_PERCENT[pace]).append("%=").append(String.format("%.3f", ratio));
            }
        } finally { view.pauseLoop(); }
        check("real GameView thread follows selected wall-time pace", ratios, detail.toString());

        // Concurrent/repeated callbacks must not own more than one loop.
        GameView racing = new GameView(new Context());
        racing.layout(0,0,1600,720);
        Game game = racing.game();
        invoke(game, "debugStartMatch", new Class<?>[]{int.class,int.class}, 1, 0);
        invoke(game, "debugStartFight", NONE);
        game.profile.matchPace = Profile.PACE_NORMAL;
        racing.resumeLoop();
        CountDownLatch start = new CountDownLatch(1);
        Thread[] starters = new Thread[24];
        for (int i=0; i<starters.length; i++) {
            starters[i] = new Thread(new Runnable() {
                public void run() {
                    try { start.await(); racing.surfaceCreated(holder); }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                }
            });
            starters[i].start();
        }
        start.countDown();
        for (Thread t : starters) t.join();
        Thread.sleep(100);
        long t0; float before;
        synchronized (game) { before=((Number)field(game,"roundClock")).floatValue(); t0=System.nanoTime(); }
        Thread.sleep(1200);
        long t1; float after;
        synchronized (game) { after=((Number)field(game,"roundClock")).floatValue(); t1=System.nanoTime(); }
        double ratio = (before-after) / ((t1-t0)/1e9);
        racing.pauseLoop();
        check("concurrent surface callbacks cannot double the simulation rate", ratio > 0.85 && ratio < 1.12,
                "observed ratio="+String.format("%.3f",ratio));
    }

    public static void main(String[] args) throws Exception {
        selectionAndUi();
        deterministicClock();
        realLoop();
        System.out.println("checks=" + checks + " failures=" + failures);
        if (failures > 0) System.exit(1);
    }
}
