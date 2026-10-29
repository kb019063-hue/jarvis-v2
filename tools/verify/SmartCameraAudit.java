import com.arena.duelist.*;
import java.lang.reflect.Field;

/** Exercises real camera maths without running AI or forcing a phone recording. */
public final class SmartCameraAudit {
    static int checks, fails;
    static void check(String name, boolean ok, String details) {
        checks++;
        if (!ok) fails++;
        System.out.println((ok ? "PASS " : "FAIL ") + name
                + (details.isEmpty() ? "" : "  [" + details + "]"));
    }
    static Object invoke(Object g, String name, Class<?>[] types, Object... args) {
        return QualityAudit.invoke(g, name, types, args);
    }
    static void call(Object g, String name, Class<?>[] types, Object... args) {
        QualityAudit.call(g, name, types, args);
    }
    static Game match(int width, int map) {
        Game g = QualityAudit.boot(width, 720);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 1, map);
        call(g, "debugStartFight", new Class<?>[] {});
        return g;
    }
    static Fighter fighter(Game g, int i) {
        return (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, i);
    }
    static void camera(Game g, float dt) {
        call(g, "updateCamera", new Class<?>[] { float.class }, dt);
    }
    static float[] view(Game g) {
        return (float[]) invoke(g, "debugCamera", new Class<?>[] {});
    }
    static boolean visible(Fighter f, float[] c, float vw, float margin, float top, float bottom) {
        float left = (f.x - Fighter.HALF_W - c[0]) * c[2];
        float right = (f.x + Fighter.HALF_W - c[0]) * c[2];
        float head = (f.y - Fighter.HEAD - c[1]) * c[2];
        float feet = (f.y + Fighter.FEET - c[1]) * c[2];
        return left >= margin && right <= vw - margin && head >= top && feet <= bottom;
    }
    static void put(Fighter f, float x, float y) { f.reset(x, y); f.spawnT = 0f; }

    public static void main(String[] args) {
        {
            Game g = match(1600, 0);
            float floor = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
            put(fighter(g, 0), 950, floor); put(fighter(g, 1), 1150, floor);
            camera(g, 0f);
            float[] close = view(g);
            check("close combat zooms in while keeping both fighters readable",
                    close[2] >= 1.85f && close[2] <= 2.0f
                            && visible(fighter(g, 0), close, 1200f, 8f, 90f, 390f)
                            && visible(fighter(g, 1), close, 1200f, 8f, 90f, 390f),
                    "zoom=" + close[2]);
            // Compare view centres in world space: camY is the top edge and
            // can move up while zooming out even though the view follows down.
            float before = close[1] + 270f / close[2];
            fighter(g, 0).y = Maps.ALL[0].bounds.bottom + 70f;
            for (int i = 0; i < 30; i++) camera(g, 1f / 60f);
            float[] fallen = view(g);
            float after = fallen[1] + 270f / fallen[2];
            check("camera follows a living fighter below the floor",
                    after > before + 60f, "oldCenterY=" + before + " newCenterY=" + after);
            check("falling fighter and opponent remain in the unobscured view",
                    visible(fighter(g, 0), fallen, 1200f, 8f, 90f, 390f)
                    && visible(fighter(g, 1), fallen, 1200f, 8f, 90f, 390f),
                    "zoom=" + fallen[2]);
        }
        {
            // A previously wide fight must noticeably zoom in when fighters
            // regroup, not just start close when the camera is reset.
            Game g = match(1600, 0);
            Maps.Arena a = Maps.ALL[0];
            float floor = a.platforms.get(0).r.top - Fighter.FEET;
            Fighter p = fighter(g, 0), q = fighter(g, 1);
            put(p, 250f, floor); put(q, 1950f, floor);
            camera(g, 0f);
            float spread = view(g)[2], previous = spread, maxStep = 0f;
            put(p, 1060f, floor); put(q, 1140f, floor);
            boolean clear = true;
            for (int i = 0; i < 150; i++) {
                camera(g, 1f / 60f);
                float[] c = view(g);
                maxStep = Math.max(maxStep, Math.abs(c[2] - previous));
                previous = c[2];
                clear &= visible(p, c, 1200f, 8f, 90f, 390f)
                        && visible(q, c, 1200f, 8f, 90f, 390f);
            }
            check("regrouping smoothly zooms in after a wide fight",
                    previous > 1.80f && previous > spread + 0.5f && maxStep < 0.065f && clear,
                    "wide=" + spread + " close=" + previous + " maxStep=" + maxStep);
        }
        int closeFails = 0, edgeFails = 0, splitFails = 0, jumpFails = 0;
        String firstEdge = "", firstSplit = "", firstJump = "";
        for (int w : new int[] { 960, 1280, 1600, 2160 }) {
            float vw = w * 540f / 720f;
            for (int m = 0; m < Maps.ALL.length; m++) {
                Maps.Arena a = Maps.ALL[m];
                Game g = match(w, m);
                Fighter p = fighter(g, 0), q = fighter(g, 1);
                float floor = a.platforms.get(0).r.top - Fighter.FEET;
                float center = a.bounds.centerX();
                put(p, center - 50f, floor); put(q, center + 50f, floor);
                camera(g, 0f);
                float[] close = view(g);
                if (close[2] < 1.80f || close[2] > 2.0f
                        || !visible(p, close, vw, 8f, 90f, 390f)
                        || !visible(q, close, vw, 8f, 90f, 390f)) closeFails++;
                for (int side : new int[] { -1, 1 }) {
                    float edge = side < 0 ? a.bounds.left : a.bounds.right;
                    put(p, edge + side * 25f, floor + 70f);
                    put(q, edge - side * 180f, floor);
                    camera(g, 0f);
                    float[] c = view(g);
                    if (!visible(p, c, vw, 8f, 90f, 390f)
                            || !visible(q, c, vw, 8f, 90f, 390f)) {
                        edgeFails++;
                        if (firstEdge.isEmpty()) firstEdge = a.name + " width=" + w + " side=" + side;
                    }
                }
                put(p, a.bounds.left + 36f, floor);
                put(q, a.bounds.right - 36f, floor);
                camera(g, 0f);
                float[] wide = view(g);
                if (!visible(p, wide, vw, 8f, 90f, 390f)
                        || !visible(q, wide, vw, 8f, 90f, 390f)) {
                    splitFails++;
                    if (firstSplit.isEmpty()) firstSplit = a.name + " width=" + w + " zoom=" + wide[2];
                }
                float mid = a.bounds.centerX();
                put(p, mid - 100f, floor - 310f); put(q, mid + 100f, floor);
                camera(g, 0f);
                float[] jump = view(g);
                if (!visible(p, jump, vw, 8f, 90f, 390f)
                        || !visible(q, jump, vw, 8f, 90f, 390f)) {
                    jumpFails++;
                    if (firstJump.isEmpty()) firstJump = a.name + " width=" + w;
                }
            }
        }
        check("close fighters zoom in across 36 arenas and four view shapes", closeFails == 0,
                "failures=" + closeFails);
        check("fighters beyond both arena edges remain visible", edgeFails == 0,
                "failures=" + edgeFails + " " + firstEdge);
        check("separated fighters fit across 36 arenas and four view shapes", splitFails == 0,
                "failures=" + splitFails + " " + firstSplit);
        check("high and grounded fighters remain visible", jumpFails == 0,
                "failures=" + jumpFails + " " + firstJump);
        {
            Game g = match(1600, 0);
            Maps.Arena a = Maps.ALL[0];
            float floor = a.platforms.get(0).r.top - Fighter.FEET;
            Fighter p = fighter(g, 0), q = fighter(g, 1);
            put(p, 950, floor); put(q, 1150, floor);
            camera(g, 0f);
            float close = view(g)[2];
            p.x = a.bounds.left + 40f; q.x = a.bounds.right - 40f;
            camera(g, 1f / 60f);
            float spread = view(g)[2];
            check("sudden separation zooms out before losing a fighter",
                    spread < close && visible(p, view(g), 1200f, 8f, 70f, 430f)
                            && visible(q, view(g), 1200f, 8f, 70f, 430f),
                    "before=" + close + " after=" + spread);
            p.x = 950f; q.x = 1150f;
            camera(g, 1f / 60f);
            float held = view(g)[2];
            for (int i = 0; i < 120; i++) camera(g, 1f / 60f);
            float recovered = view(g)[2];
            check("zoom holds briefly then recovers gently", held <= spread + 0.002f && recovered > held + 0.10f,
                    "out=" + spread + " held=" + held + " recovered=" + recovered);
        }
        {
            Game g = QualityAudit.boot(1600, 720);
            call(g, "debugConfigureParty", new Class<?>[] { int.class, int.class }, 0, 4);
            call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 6, 0);
            call(g, "debugStartFight", new Class<?>[] {});
            Maps.Arena a = Maps.ALL[0];
            float floor = a.platforms.get(0).r.top - Fighter.FEET;
            for (int i = 0; i < 4; i++) put(fighter(g, i), a.bounds.left + 80f + i * (a.bounds.width() - 160f) / 3f, floor - (i % 2) * 170f);
            camera(g, 0f);
            boolean all = true;
            for (int i = 0; i < 4; i++) all &= visible(fighter(g, i), view(g), 1200f, 8f, 195f, 390f);
            check("four live Party fighters clear the upper joysticks", all, "zoom=" + view(g)[2]);
        }
        {
            // A real fall beside Lava Core: ticks run collisions, hazards and
            // the actual updateCamera call, rather than merely posing a body.
            Game g = match(1600, 2);
            Maps.Arena a = Maps.ALL[2];
            Fighter p = fighter(g, 0), q = fighter(g, 1);
            float floor = a.platforms.get(0).r.top;
            put(p, a.platforms.get(0).r.left - 50f, floor - 70f);
            put(q, a.platforms.get(0).r.left + 160f, floor - Fighter.FEET);
            q.cpu = false; p.onGround = false; p.vy = 0f;
            g.profile.instantKO = false;
            p.health = p.maxHealth = 5000f;
            camera(g, 0f);
            int sampled = 0, clipped = 0;
            float startY = p.y;
            for (int i = 0; i < 100 && !p.dead; i++) {
                g.tick(1f / 60f);
                if (p.dead) break;
                sampled++;
                if (!visible(p, view(g), 1200f, 4f, 80f, 400f)) clipped++;
            }
            check("a real fall stays visible until the fighter is defeated",
                    sampled > 12 && p.y > startY + 100f && clipped == 0,
                    "frames=" + sampled + " clipped=" + clipped + " y=" + p.y);
        }
        {
            Game g = match(1600, 0);
            float floor = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
            Fighter p = fighter(g, 0), q = fighter(g, 1);
            put(p, 800f, floor); put(q, 1000f, floor);
            camera(g, 0f);
            float[] prev = view(g);
            float maxPan = 0f, maxZoom = 0f;
            for (int i = 0; i < 120; i++) {
                p.x += 2f; q.x += 2f;
                camera(g, 1f / 60f);
                float[] next = view(g);
                maxPan = Math.max(maxPan, Math.abs((next[0] - prev[0]) * next[2]));
                maxZoom = Math.max(maxZoom, Math.abs(next[2] - prev[2]));
                prev = next;
            }
            check("normal tracking is smooth rather than snapping or pumping",
                    maxPan < 10f && maxZoom < 0.02f,
                    "max screen pan/tick=" + maxPan + " max zoom/tick=" + maxZoom);
        }
        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails != 0) System.exit(1);
    }
}
