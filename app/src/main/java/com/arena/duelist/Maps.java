package com.arena.duelist;

import android.graphics.RectF;

import java.util.ArrayList;

/** Arena definitions: platforms, hazards and themes. */
public final class Maps {

    public static final int HAZ_WATER = 0;
    public static final int HAZ_LAVA = 1;
    public static final int HAZ_SPIKES = 2;

    /**
     * How much a hazard hurts, per arena. Every hazard used to share one flat
     * 26-45 dps number, so lava, spikes and water all read as the same mild
     * tick and a raised shield cancelled all three.
     */
    public static final int HAZARD_PROFILE_LIGHT = 0;   // lane control: shove, low damage
    public static final int HAZARD_PROFILE_STANDARD = 1;
    public static final int HAZARD_PROFILE_SEVERE = 2;  // stage-defining: real danger

    // Backdrop families are visual only; arena geometry remains independent.
    static final int SCENE_CITY = 0;
    static final int SCENE_FORGE = 1;
    static final int SCENE_SKY = 2;
    static final int SCENE_ICE = 3;
    static final int SCENE_GROVE = 4;
    static final int SCENE_SPACE = 5;
    static final int SCENE_SHRINE = 6;
    static final int SCENE_TECH = 7;
    static final int SCENE_MIRAGE = 8;
    static final int SCENE_STADIUM = 9;
    private static final float ARENA_WING = 240f;

    public static final int CUSTOM_MAX_PLATFORMS = 17; // includes the guaranteed floor
    public static final int CUSTOM_MAX_HAZARDS = 6;
    public static final int CUSTOM_MAX_PADS = 4;
    public static final int CUSTOM_MAX_BARRELS = 4;
    public static final int CUSTOM_MAX_BUMPERS = 6;
    public static final int CUSTOM_MAX_PORTALS = 3;
    public static final int CUSTOM_MAX_PYLONS = 4;
    public static final int CUSTOM_MAX_LASERS = 4;
    public static final int CUSTOM_MAX_SAWS = 4;
    private static final int CUSTOM_MAX_DATA_CHARS = 8192;

    public static final class Platform {
        public final RectF r;
        public final int style; // 0 stone, 1 wood, 2 metal, 3 crystal
        public final float baseX, baseY, w, h;
        public final float ampX, ampY, freq, phase;
        public float dx, dy;

        public Platform(float x, float y, float w, float h, int style) {
            this(x, y, w, h, style, 0f, 0f, 0f, 0f);
        }

        public Platform(float x, float y, float w, float h, int style,
                        float ampX, float ampY, float freq, float phase) {
            this.r = new RectF(x, y, x + w, y + h);
            this.style = style;
            this.baseX = x;
            this.baseY = y;
            this.w = w;
            this.h = h;
            this.ampX = ampX;
            this.ampY = ampY;
            this.freq = freq;
            this.phase = phase;
        }

        public boolean isMoving() {
            return ampX != 0f || ampY != 0f;
        }

        public void resetMotion() {
            r.set(baseX, baseY, baseX + w, baseY + h);
            dx = 0f;
            dy = 0f;
        }

        public void stepMotion(float time) {
            if (!isMoving()) {
                dx = 0f;
                dy = 0f;
                return;
            }
            float s = (float) Math.sin(time * freq + phase);
            float nx = baseX + ampX * s;
            float ny = baseY + ampY * s;
            dx = nx - r.left;
            dy = ny - r.top;
            r.set(nx, ny, nx + w, ny + h);
        }
    }

    /** Motorized surface belt that slides grounded fighters and barrels horizontally. */
    public static final class Conveyor {
        public final float x;
        public final float y;
        public final float w;
        public final float speed; // px/s: negative = left, positive = right

        public Conveyor(float x, float y, float w, float speed) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.speed = speed;
        }
    }

    public static final class Hazard {
        public final RectF r;
        public final int type;
        public int profile = HAZARD_PROFILE_STANDARD;

        public Hazard(float x, float y, float w, float h, int type) {
            this.r = new RectF(x, y, x + w, y + h);
            this.type = type;
        }

        public Hazard profile(int value) {
            profile = Math.max(HAZARD_PROFILE_LIGHT, Math.min(HAZARD_PROFILE_SEVERE, value));
            return this;
        }

        /**
         * Damage per second. `contact` is how long this fighter has been
         * touching it: a short graze costs less, so a mantle rescue that clips
         * the edge survives while standing in the pit does not.
         */
        public float dps(float contact) {
            float base = type == HAZ_LAVA ? 45f : (type == HAZ_SPIKES ? 35f : 26f);
            if (profile == HAZARD_PROFILE_LIGHT) base *= 0.55f;
            else if (profile == HAZARD_PROFILE_SEVERE) base *= 2.15f;
            return base * Math.min(1f, 0.25f + contact * 2.7f);
        }

        /** Sustained-contact rate, for tuning readouts and audits. */
        public float dps() {
            return dps(1f);
        }

        /** Stun on entry; water drags instead of stunning. */
        public float entryStun() {
            if (type == HAZ_WATER) return 0f;
            if (profile == HAZARD_PROFILE_LIGHT) return 0.06f;
            if (profile == HAZARD_PROFILE_SEVERE) return 0.26f;
            return 0.13f;
        }

        /** Horizontal shove away from the centre on entry. */
        public float entryKnockback() {
            if (type == HAZ_WATER) return 0f;
            return profile == HAZARD_PROFILE_SEVERE ? 300f
                    : (profile == HAZARD_PROFILE_LIGHT ? 120f : 205f);
        }

        public boolean isSevere() {
            return profile == HAZARD_PROFILE_SEVERE;
        }
    }

    /** Kinetic launch pad mounted flush on a platform surface. */
    public static final class JumpPad {
        public final float x;
        public final float y;
        public final float w;

        public JumpPad(float x, float y, float w) {
            this.x = x;
            this.y = y;
            this.w = w;
        }
    }

    /** Linked bi-directional stage teleporter gates: entering A warps to B and vice versa. */
    public static final class PortalPair {
        public final float ax, ay;
        public final float bx, by;
        public final int color;

        public PortalPair(float ax, float ay, float bx, float by, int color) {
            this.ax = ax;
            this.ay = ay;
            this.bx = bx;
            this.by = by;
            this.color = color;
        }
    }

    /** Aerodynamic wind tunnel / updraft zone applying smooth directional lift. */
    public static final class WindZone {
        public final RectF r;
        public final float vx;
        public final float vy;

        public WindZone(float x, float y, float w, float h, float vx, float vy) {
            this.r = new RectF(x, y, x + w, y + h);
            this.vx = vx;
            this.vy = vy;
        }
    }

    /** Suspended circular shock-ring bumper that radially launches fighters, shots & props. */
    public static final class Bumper {
        public final float x, y, r, bounce;
        public final int color;

        public Bumper(float x, float y, float r, float bounce, int color) {
            this.x = x;
            this.y = y;
            this.r = r;
            this.bounce = bounce;
            this.color = color;
        }
    }

    /** Hyper-Charge Skill Pylon: standing in its beam rapidly recharges a fighter's Special Skill. */
    public static final class SkillPylon {
        public final float x, y;
        public final int color;
        public float cooldown;

        public SkillPylon(float x, float y, int color) {
            this.x = x;
            this.y = y;
            this.color = color;
        }
    }

    /**
     * Cycling vertical Plasma Laser Gate: cycles cleanly through
     * SAFE (0) -> CHARGING WARNING (1) -> ACTIVE BEAM (2) on a deterministic period.
     */
    public static final class LaserGate {
        public static final int SAFE = 0;
        public static final int CHARGING = 1;
        public static final int ACTIVE = 2;

        public final float x, y1, y2;
        public final float period, warnDur, activeDur, phase;
        public final int color;

        public LaserGate(float x, float y1, float y2, float phase, int color) {
            this(x, y1, y2, 5.0f, 1.0f, 1.25f, phase, color);
        }

        public LaserGate(float x, float y1, float y2,
                         float period, float warnDur, float activeDur, float phase, int color) {
            this.x = x;
            this.y1 = Math.min(y1, y2);
            this.y2 = Math.max(y1, y2);
            this.period = Math.max(2.5f, period);
            this.warnDur = warnDur;
            this.activeDur = activeDur;
            this.phase = phase;
            this.color = color;
        }

        public int stateAt(float time) {
            float coolDur = period - warnDur - activeDur;
            float t = ((time + phase) % period + period) % period;
            if (t < coolDur) return SAFE;
            if (t < coolDur + warnDur) return CHARGING;
            return ACTIVE;
        }

        public float stateProgress(float time) {
            float coolDur = period - warnDur - activeDur;
            float t = ((time + phase) % period + period) % period;
            if (t < coolDur) return coolDur > 0.01f ? t / coolDur : 0f;
            if (t < coolDur + warnDur) return (t - coolDur) / Math.max(0.01f, warnDur);
            return (t - coolDur - warnDur) / Math.max(0.01f, activeDur);
        }
    }

    /** Patrolling Plasma Sawblade gliding smoothly along a rail track; dodge through it for a Perfect Dodge! */
    public static final class SawBlade {
        public final float baseX, baseY;
        public final float ampX, ampY;
        public final float freq, phase;
        public final float r;
        public final int color;

        public SawBlade(float baseX, float baseY, float ampX, float ampY,
                        float freq, float phase, float r, int color) {
            this.baseX = baseX;
            this.baseY = baseY;
            this.ampX = ampX;
            this.ampY = ampY;
            this.freq = freq;
            this.phase = phase;
            this.r = r;
            this.color = color;
        }

        public float xAt(float time) {
            return baseX + ampX * (float) Math.sin(time * freq + phase);
        }

        public float yAt(float time) {
            return baseY + ampY * (float) Math.sin(time * freq + phase);
        }
    }

    public static final String[] THEME_NAMES = {
        "DUSK", "NEON", "INFERNO", "GLACIER", "CYBER", "VOID"
    };

    private static final int[][] THEME_PALETTES = {
        // skyTop, skyBottom, ground, accent, deco
        {0xFF2B1B4A, 0xFFF2885C, 0xFF3A2A3A, 0xFFE8A06B, 0xFF6B4A7A},
        {0xFF0A0E26, 0xFF27193F, 0xFF1B1B2E, 0xFF51E5FF, 0xFF33224A},
        {0xFF200A0A, 0xFF7A2410, 0xFF33181A, 0xFFFF7A3C, 0xFF5A1E18},
        {0xFF9AD7F0, 0xFFDFF3FF, 0xFF7FB8D0, 0xFFFFFFFF, 0xFFA8DCF0},
        {0xFF190B12, 0xFF471B26, 0xFF28161E, 0xFFFF912B, 0xFF542530},
        {0xFF05060E, 0xFF1C163B, 0xFF1E2440, 0xFFC77DFF, 0xFF33265A},
    };

    public static final class Arena {
        public final String name;
        public int skyTop, skyBottom, ground, accent, deco;
        public int themeIdx;
        int scenery = SCENE_SKY;
        public final RectF bounds;
        public final ArrayList<Platform> platforms = new ArrayList<Platform>();
        public final ArrayList<Hazard> hazards = new ArrayList<Hazard>();
        public final ArrayList<JumpPad> pads = new ArrayList<JumpPad>();
        public final ArrayList<Conveyor> conveyors = new ArrayList<Conveyor>();
        public final ArrayList<PortalPair> portals = new ArrayList<PortalPair>();
        public final ArrayList<WindZone> winds = new ArrayList<WindZone>();
        public final ArrayList<Bumper> bumpers = new ArrayList<Bumper>();
        public final ArrayList<SkillPylon> pylons = new ArrayList<SkillPylon>();
        public final ArrayList<LaserGate> lasers = new ArrayList<LaserGate>();
        public final ArrayList<SawBlade> saws = new ArrayList<SawBlade>();
        public final ArrayList<float[]> barrelSpawns = new ArrayList<float[]>();
        public float worldTime;
        int nextHazardProfile = HAZARD_PROFILE_STANDARD;
        public final float spawnAy, spawnBy;
        public final float spawnAx, spawnBx;

        Arena(String name, int skyTop, int skyBottom, int ground, int accent, int deco,
              float w, float h, float sax, float sbx, float say) {
            this.name = name;
            this.skyTop = skyTop;
            this.skyBottom = skyBottom;
            this.ground = ground;
            this.accent = accent;
            this.deco = deco;
            this.bounds = new RectF(0, 0, w, h);
            this.spawnAx = sax;
            this.spawnBx = sbx;
            this.spawnAy = say;
            this.spawnBy = say;
        }

        Arena scenery(int value) {
            scenery = value;
            return this;
        }

        Arena add(float x, float y, float w, float h, int style) {
            platforms.add(new Platform(x, y, w, h, style));
            return this;
        }

        Arena addMoving(float x, float y, float w, float h, int style,
                        float ampX, float ampY, float freq, float phase) {
            platforms.add(new Platform(x, y, w, h, style, ampX, ampY, freq, phase));
            return this;
        }

        Arena belt(float x, float topY, float w, float speed) {
            conveyors.add(new Conveyor(x, topY, w, speed));
            return this;
        }

        public void resetMotion() {
            worldTime = 0f;
            for (int i = 0, n = platforms.size(); i < n; i++) {
                platforms.get(i).resetMotion();
            }
            for (int i = 0, n = pylons.size(); i < n; i++) {
                pylons.get(i).cooldown = 0f;
            }
        }

        public void stepMotion(float time) {
            worldTime = time;
            for (int i = 0, n = platforms.size(); i < n; i++) {
                platforms.get(i).stepMotion(time);
            }
        }

        Arena haz(float x, float y, float w, float h, int type) {
            hazards.add(new Hazard(x, y, w, h, type).profile(nextHazardProfile));
            return this;
        }

        Arena hazardProfileNext(int value) {
            nextHazardProfile = Math.max(HAZARD_PROFILE_LIGHT,
                    Math.min(HAZARD_PROFILE_SEVERE, value));
            return this;
        }

        /** Re-tags every hazard already on this arena. */
        Arena hazardProfile(int value) {
            for (int i = 0; i < hazards.size(); i++) hazards.get(i).profile(value);
            return this;
        }

        Arena pad(float cx, float topY, float w) {
            pads.add(new JumpPad(cx, topY, w));
            return this;
        }

        Arena portal(float ax, float ay, float bx, float by, int color) {
            portals.add(new PortalPair(ax, ay, bx, by, color));
            return this;
        }

        Arena wind(float x, float y, float w, float h, float vx, float vy) {
            winds.add(new WindZone(x, y, w, h, vx, vy));
            return this;
        }

        Arena bumper(float x, float y, float r, float bounce, int color) {
            bumpers.add(new Bumper(x, y, r, bounce, color));
            return this;
        }

        Arena pylon(float cx, float topY, int color) {
            pylons.add(new SkillPylon(cx, topY, color));
            return this;
        }

        Arena laser(float x, float y1, float y2, float phase, int color) {
            lasers.add(new LaserGate(x, y1, y2, phase, color));
            return this;
        }

        Arena saw(float x, float y, float ampX, float ampY, float freq, float phase, float r, int color) {
            saws.add(new SawBlade(x, y, ampX, ampY, freq, phase, r, color));
            return this;
        }

        Arena barrel(float cx, float topY) {
            barrelSpawns.add(new float[] {cx, topY});
            return this;
        }
    }

    public static final Arena FOOTBALL = new Arena("Football Stadium",
            0xFF163B54, 0xFF3C9364, 0xFF24583D, 0xFFB6F59C, 0xFF2A684A,
            1400, 820, 400, 1000, 560).add(-90, 640, 1580, 180, 1).scenery(SCENE_STADIUM);

    public static final Arena[] ALL = build();

    public static final String[] NAMES = collectNames(ALL);

    /** Creates an isolated, playable Custom Arena with a safe center floor. */
    public static Arena createCustomArena() {
        Arena a = new Arena("Custom Stage",
                THEME_PALETTES[1][0], THEME_PALETTES[1][1], THEME_PALETTES[1][2],
                THEME_PALETTES[1][3], THEME_PALETTES[1][4],
                2200, 1000, 820, 1380, 790);
        a.themeIdx = 1;
        a.scenery = SCENE_CITY;
        resetCustomArena(a, false);
        return a;
    }

    public static void applyTheme(Arena a, int idx) {
        int t = ((idx % THEME_PALETTES.length) + THEME_PALETTES.length) % THEME_PALETTES.length;
        a.themeIdx = t;
        int[] p = THEME_PALETTES[t];
        a.skyTop = p[0];
        a.skyBottom = p[1];
        a.ground = p[2];
        a.accent = p[3];
        a.deco = p[4];
        switch (t) {
            case 0: case 1: a.scenery = SCENE_CITY; break;
            case 2: a.scenery = SCENE_FORGE; break;
            case 3: a.scenery = SCENE_ICE; break;
            case 4: a.scenery = SCENE_TECH; break;
            default: a.scenery = SCENE_SPACE; break;
        }
    }

    /** Resets a custom arena to either a starter 3-tier blueprint or a clean base floor. */
    public static void resetCustomArena(Arena a, boolean floorOnly) {
        a.platforms.clear();
        a.hazards.clear();
        a.pads.clear();
        a.conveyors.clear();
        a.portals.clear();
        a.winds.clear();
        a.bumpers.clear();
        a.pylons.clear();
        a.lasers.clear();
        a.saws.clear();
        a.barrelSpawns.clear();
        // Platform 0 is always the guaranteed spawn floor so fighters never spawn over void.
        a.add(200, 820, 1800, 180, 2);
        if (!floorOnly) {
            a.add(360, 680, 340, 22, 2);
            a.add(1500, 680, 340, 22, 2);
            a.add(920, 560, 360, 22, 3);
            a.haz(0, 860, 200, 140, HAZ_LAVA);
            a.haz(2000, 860, 200, 140, HAZ_SPIKES);
            a.pad(1100, 820, 72);
            a.barrel(530, 680);
            a.barrel(1670, 680);
        }
    }

    /** Encodes custom arena edits into a compact SharedPreferences string. */
    public static String serializeCustom(Arena a) {
        StringBuilder sb = new StringBuilder();
        sb.append("T,").append(a.themeIdx);
        for (int i = 1; i < a.platforms.size(); i++) {
            Platform p = a.platforms.get(i);
            sb.append(";P,").append(Math.round(p.r.left)).append(',')
                    .append(Math.round(p.r.top)).append(',')
                    .append(Math.round(p.r.width())).append(',')
                    .append(Math.round(p.r.height())).append(',')
                    .append(p.style);
        }
        for (int i = 0; i < a.hazards.size(); i++) {
            Hazard h = a.hazards.get(i);
            sb.append(";H,").append(Math.round(h.r.left)).append(',')
                    .append(Math.round(h.r.top)).append(',')
                    .append(Math.round(h.r.width())).append(',')
                    .append(Math.round(h.r.height())).append(',')
                    .append(h.type);
        }
        for (int i = 0; i < a.pads.size(); i++) {
            JumpPad jp = a.pads.get(i);
            sb.append(";J,").append(Math.round(jp.x)).append(',')
                    .append(Math.round(jp.y)).append(',')
                    .append(Math.round(jp.w));
        }
        for (int i = 0; i < a.barrelSpawns.size(); i++) {
            float[] b = a.barrelSpawns.get(i);
            sb.append(";B,").append(Math.round(b[0])).append(',')
                    .append(Math.round(b[1]));
        }
        for (int i = 0; i < a.bumpers.size(); i++) {
            Bumper bm = a.bumpers.get(i);
            sb.append(";M,").append(Math.round(bm.x)).append(',')
                    .append(Math.round(bm.y)).append(',')
                    .append(Math.round(bm.r)).append(',')
                    .append(Math.round(bm.bounce)).append(',')
                    .append(bm.color);
        }
        for (int i = 0; i < a.portals.size(); i++) {
            PortalPair pp = a.portals.get(i);
            sb.append(";W,").append(Math.round(pp.ax)).append(',')
                    .append(Math.round(pp.ay)).append(',')
                    .append(Math.round(pp.bx)).append(',')
                    .append(Math.round(pp.by)).append(',')
                    .append(pp.color);
        }
        for (int i = 0; i < a.pylons.size(); i++) {
            SkillPylon sp = a.pylons.get(i);
            sb.append(";K,").append(Math.round(sp.x)).append(',')
                    .append(Math.round(sp.y)).append(',')
                    .append(sp.color);
        }
        for (int i = 0; i < a.lasers.size(); i++) {
            LaserGate lg = a.lasers.get(i);
            sb.append(";G,").append(Math.round(lg.x)).append(',')
                    .append(Math.round(lg.y1)).append(',')
                    .append(Math.round(lg.y2)).append(',')
                    .append(Math.round(lg.phase * 100f)).append(',')
                    .append(lg.color);
        }
        for (int i = 0; i < a.saws.size(); i++) {
            SawBlade sw = a.saws.get(i);
            sb.append(";S,").append(Math.round(sw.baseX)).append(',')
                    .append(Math.round(sw.baseY)).append(',')
                    .append(Math.round(sw.ampX)).append(',')
                    .append(Math.round(sw.ampY)).append(',')
                    .append(Math.round(sw.freq * 100f)).append(',')
                    .append(Math.round(sw.phase * 100f)).append(',')
                    .append(Math.round(sw.r)).append(',')
                    .append(sw.color);
        }
        return sb.toString();
    }

    /** Restores custom arena edits from SharedPreferences, preserving base floor safety. */
    public static void deserializeCustom(Arena a, String data) {
        if (data == null || data.isEmpty()) {
            return;
        }
        resetCustomArena(a, true);
        if (data.length() > CUSTOM_MAX_DATA_CHARS) {
            return;
        }
        String[] parts = data.split(";");
        float left = a.bounds.left;
        float top = a.bounds.top;
        float right = a.bounds.right;
        float bottom = a.bounds.bottom;
        for (int i = 0; i < parts.length; i++) {
            String[] tok = parts[i].split(",");
            if (tok.length < 2) continue;
            try {
                String kind = tok[0];
                if ("T".equals(kind)) {
                    applyTheme(a, Integer.parseInt(tok[1]));
                } else if ("P".equals(kind) && tok.length >= 6
                        && a.platforms.size() < CUSTOM_MAX_PLATFORMS) {
                    float x = Float.parseFloat(tok[1]);
                    float y = Float.parseFloat(tok[2]);
                    float w = Float.parseFloat(tok[3]);
                    float h = Float.parseFloat(tok[4]);
                    int style = Integer.parseInt(tok[5]);
                    if (validRect(x, y, w, h, left, top, right, bottom) && style >= 0 && style <= 3) {
                        a.add(x, y, w, h, style);
                    }
                } else if ("H".equals(kind) && tok.length >= 6
                        && a.hazards.size() < CUSTOM_MAX_HAZARDS) {
                    float x = Float.parseFloat(tok[1]);
                    float y = Float.parseFloat(tok[2]);
                    float w = Float.parseFloat(tok[3]);
                    float h = Float.parseFloat(tok[4]);
                    int type = Integer.parseInt(tok[5]);
                    if (validRect(x, y, w, h, left, top, right, bottom)
                            && type >= HAZ_WATER && type <= HAZ_SPIKES) {
                        a.haz(x, y, w, h, type);
                    }
                } else if ("J".equals(kind) && tok.length >= 4 && a.pads.size() < CUSTOM_MAX_PADS) {
                    float x = Float.parseFloat(tok[1]);
                    float y = Float.parseFloat(tok[2]);
                    float w = Float.parseFloat(tok[3]);
                    if (validSpan(x, w, left, right) && inRange(y, top, bottom)) {
                        a.pad(x, y, w);
                    }
                } else if ("B".equals(kind) && tok.length >= 3
                        && a.barrelSpawns.size() < CUSTOM_MAX_BARRELS) {
                    float x = Float.parseFloat(tok[1]);
                    float y = Float.parseFloat(tok[2]);
                    if (inRange(x, left, right) && inRange(y, top, bottom)) {
                        a.barrel(x, y);
                    }
                } else if ("M".equals(kind) && tok.length >= 6
                        && a.bumpers.size() < CUSTOM_MAX_BUMPERS) {
                    float x = Float.parseFloat(tok[1]);
                    float y = Float.parseFloat(tok[2]);
                    float radius = Float.parseFloat(tok[3]);
                    float bounce = Float.parseFloat(tok[4]);
                    int color = Integer.parseInt(tok[5]);
                    if (validCircle(x, y, radius, left, top, right, bottom)
                            && radius <= 120f && finite(bounce) && bounce > 0f && bounce <= 2000f) {
                        a.bumper(x, y, radius, bounce, color);
                    }
                } else if ("W".equals(kind) && tok.length >= 6
                        && a.portals.size() < CUSTOM_MAX_PORTALS) {
                    float ax = Float.parseFloat(tok[1]);
                    float ay = Float.parseFloat(tok[2]);
                    float bx = Float.parseFloat(tok[3]);
                    float by = Float.parseFloat(tok[4]);
                    int color = Integer.parseInt(tok[5]);
                    float dx = bx - ax;
                    float dy = by - ay;
                    if (inRange(ax, left, right) && inRange(ay, top, bottom)
                            && inRange(bx, left, right) && inRange(by, top, bottom)
                            && dx * dx + dy * dy >= 60f * 60f) {
                        a.portal(ax, ay, bx, by, color);
                    }
                } else if ("K".equals(kind) && tok.length >= 4 && a.pylons.size() < CUSTOM_MAX_PYLONS) {
                    float x = Float.parseFloat(tok[1]);
                    float y = Float.parseFloat(tok[2]);
                    int color = Integer.parseInt(tok[3]);
                    if (inRange(x, left, right) && inRange(y, top, bottom)) {
                        a.pylon(x, y, color);
                    }
                } else if ("G".equals(kind) && tok.length >= 6 && a.lasers.size() < CUSTOM_MAX_LASERS) {
                    float x = Float.parseFloat(tok[1]);
                    float y1 = Float.parseFloat(tok[2]);
                    float y2 = Float.parseFloat(tok[3]);
                    float phase = Float.parseFloat(tok[4]) / 100f;
                    int color = Integer.parseInt(tok[5]);
                    if (inRange(x, left, right) && inRange(y1, top, bottom)
                            && inRange(y2, top, bottom) && y2 > y1
                            && finite(phase) && Math.abs(phase) <= 100f) {
                        a.laser(x, y1, y2, phase, color);
                    }
                } else if ("S".equals(kind) && tok.length >= 9 && a.saws.size() < CUSTOM_MAX_SAWS) {
                    float x = Float.parseFloat(tok[1]);
                    float y = Float.parseFloat(tok[2]);
                    float ampX = Float.parseFloat(tok[3]);
                    float ampY = Float.parseFloat(tok[4]);
                    float freq = Float.parseFloat(tok[5]) / 100f;
                    float phase = Float.parseFloat(tok[6]) / 100f;
                    float radius = Float.parseFloat(tok[7]);
                    int color = Integer.parseInt(tok[8]);
                    if (finite(x) && finite(y) && finite(ampX) && finite(ampY)
                            && ampX >= 0f && ampY >= 0f && freq >= 0f && freq <= 10f
                            && finite(phase) && Math.abs(phase) <= 100f
                            && finite(radius) && radius >= 4f && radius <= 100f
                            && x - ampX - radius >= left && x + ampX + radius <= right
                            && y - ampY - radius >= top && y + ampY + radius <= bottom) {
                        a.saw(x, y, ampX, ampY, freq, phase, radius, color);
                    }
                }
            } catch (NumberFormatException ignored) {
                // Ignore a corrupt record; the guaranteed base floor remains intact.
            }
        }
    }

    private static boolean finite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    private static boolean inRange(float value, float min, float max) {
        return finite(value) && value >= min && value <= max;
    }

    private static boolean validRect(float x, float y, float w, float h,
                                     float left, float top, float right, float bottom) {
        return finite(x) && finite(y) && finite(w) && finite(h)
                && w > 0f && h > 0f && x >= left && y >= top
                && x <= right && y <= bottom && w <= right - x && h <= bottom - y;
    }

    private static boolean validSpan(float center, float width, float left, float right) {
        return finite(center) && finite(width) && width > 0f
                && center - width * 0.5f >= left && center + width * 0.5f <= right;
    }

    private static boolean validCircle(float x, float y, float radius,
                                       float left, float top, float right, float bottom) {
        return finite(x) && finite(y) && finite(radius) && radius > 0f
                && x - radius >= left && x + radius <= right
                && y - radius >= top && y + radius <= bottom;
    }

    /**
     * Nudges a spawn x onto the nearest platform so nobody starts over a pit.
     *
     * It also steps sideways out of any hazard that covers the spawn. A custom
     * map can paint lava or spikes directly over a spawn point, and hazards
     * ignore spawn invulnerability, so Crown Rush and Arms Race would otherwise
     * respawn the player into an endless instant-death loop with no way out
     * except quitting. No curated arena has such an overlap today; this guard
     * keeps player-built maps playable.
     */
    public static float safeSpawnX(Arena arena, float x, float spawnY) {
        float bestX = x;
        float bestDist = Float.MAX_VALUE;
        float left = x, right = x;
        for (int i = 0; i < arena.platforms.size(); i++) {
            Platform pl = arena.platforms.get(i);
            if (pl.r.top < spawnY - 20f) {
                continue; // platform above the fighter's feet, can't land on it
            }
            float cx = Math.max(pl.r.left + 46f, Math.min(pl.r.right - 46f, x));
            float dist = Math.abs(cx - x);
            if (dist < bestDist && pl.r.width() > 92f) {
                bestDist = dist;
                bestX = cx;
                left = pl.r.left + 30f;
                right = pl.r.right - 30f;
            }
        }
        if (arena.hazards.isEmpty() || !spawnInsideHazard(arena, bestX, spawnY)) {
            return bestX;
        }
        // Sweep across the chosen platform for the closest clear standing spot.
        for (float step = 20f; step <= right - left; step += 20f) {
            float rightX = bestX + step;
            if (rightX <= right && !spawnInsideHazard(arena, rightX, spawnY)) {
                return rightX;
            }
            float leftX = bestX - step;
            if (leftX >= left && !spawnInsideHazard(arena, leftX, spawnY)) {
                return leftX;
            }
        }
        return bestX;
    }

    /** True when a standing fighter with feet at spawnY would overlap a hazard, laser, or saw. */
    private static boolean spawnInsideHazard(Arena arena, float x, float spawnY) {
        float halfW = Fighter.HALF_W;
        float top = spawnY - Fighter.FEET - Fighter.HEAD;
        for (int i = 0; i < arena.hazards.size(); i++) {
            RectF r = arena.hazards.get(i).r;
            if (x + halfW > r.left && x - halfW < r.right
                    && spawnY > r.top && top < r.bottom) {
                return true;
            }
        }
        for (int i = 0; i < arena.lasers.size(); i++) {
            LaserGate lg = arena.lasers.get(i);
            if (Math.abs(x - lg.x) < halfW + 14f && spawnY > lg.y1 && top < lg.y2) {
                return true;
            }
        }
        for (int i = 0; i < arena.saws.size(); i++) {
            SawBlade sb = arena.saws.get(i);
            float minX = sb.baseX - Math.abs(sb.ampX) - sb.r - halfW;
            float maxX = sb.baseX + Math.abs(sb.ampX) + sb.r + halfW;
            float minY = sb.baseY - Math.abs(sb.ampY) - sb.r;
            float maxY = sb.baseY + Math.abs(sb.ampY) + sb.r;
            if (x > minX && x < maxX && spawnY > minY && top < maxY) {
                return true;
            }
        }
        return false;
    }

    private static String[] collectNames(Arena[] arr) {
        String[] out = new String[arr.length];
        for (int i = 0; i < arr.length; i++) {
            out[i] = arr[i].name;
        }
        return out;
    }

    /**
     * Extend both sides without stretching the existing central fight space or
     * invalidating saved custom maps. Each wing has a reachable ledge and a
     * symmetric, themed interactive: no new hazard crosses the spawn route.
     */
    /**
     * Seats an arena's hazards as interior pools on the floor you fight on.
     *
     * They used to sit past the outer floor edge, so they were reachable only
     * by already having fallen out of the world and could never interrupt a
     * fight -- which is exactly why they read as decoration. Coverage over the
     * lip was worse: it fought the ledge-grab and cliff-brake rescues, which
     * both need that lip clear. So the pits go on the floor itself, with three
     * hard constraints learned the hard way from the audits:
     *
     *   1. never cover a spawn -- a fighter placed in a hazard dies on the
     *      countdown before it can move;
     *   2. leave a clear corridor between the spawns, so a fight is never
     *      forced to happen on top of lava;
     *   3. never sit under an updraft, or the CPU is blown into a pit it
     *      cannot path around and suicides in the opening.
     *
     * When a stage's geometry cannot satisfy all three with two pits (Cyclone
     * Spire's twin updrafts sit right on its spawn line), it gets one hazard
     * instead of two. Dropping a duplicate is better than dropping a rule.
     */
    /**
     * Gives every arena's hazards a per-stage identity without moving them.
     *
     * <p>The hazards are authored as edge pits: each one hugs a far end of the
     * floor, well outside the spawn span and outside the lane fighters actually
     * fight in. An earlier revision relocated them onto the shoulders near the
     * spawns to make them "more of a problem". That was wrong twice over: it put
     * a lethal strip in the take-off lane the CPU uses to reach platforms (109
     * CpuClimb probes stalled) and it broke fights staged near a spawn. The
     * threat level is the knob this method turns; the layout belongs to the map
     * author.
     *
     * <p>Widths are still capped at one jump. A hazard wider than a held jump is
     * a wall, not a hazard: the CPU will not wade in and cannot clear it, so a
     * round can pace out to a draw. The authored edge pits are already narrow,
     * so the clamp only matters for maps that grow later.
     */
    /**
     * Turns each arena's edge hazards from scenery into a real lip you can fall
     * off, without touching the layout or the lane fighters use.
     *
     * <p>Authored hazards sit just outside the walkable floor: on a floor of
     * -140..2540 the left pit occupies -240..-140, overlapping by exactly zero
     * pixels. Nothing standing on the floor can ever touch it, which is why the
     * user's complaint was that "the hazards are barely a problem" - they were
     * decoration painted next to the arena.
     *
     * <p>So each pit is pulled inward until roughly {@link #HAZARD_LIP} pixels
     * of it sit over the floor. That is enough to be walkable-into and lethal,
     * while leaving the remaining ~900 px of approach on both sides completely
     * clear. It also keeps the hazard outside the spawn span, outside the
     * platform take-off lanes and outside every conveyor, so CPU routing and the
     * staged fight tests are unaffected.
     */
    private static final float HAZARD_LIP = 84f;

    private static void seatHazards(Arena a, Platform floor, float top,
            float oldLeft, float oldRight) {
        // A hazard wider than one held jump is a wall, not a hazard: the CPU
        // will not wade in and cannot clear it, so the round can pace out to a
        // draw. The authored edge pits are already narrow; the clamp only bites
        // on maps that grow later.
        float maxJumpable = 140f;
        for (int i = 0; i < a.hazards.size(); i++) {
            Hazard h = a.hazards.get(i);
            // Edge pits track the widened floor: an end pit authored to hug the
            // old edge has to move out with the wing, or the floor expands
            // underneath it and it ends up buried in the fighting lane.
            float dx = h.r.right <= oldLeft + 1f ? -ARENA_WING
                    : (h.r.left >= oldRight - 1f ? ARENA_WING : 0f);
            float w = Math.min(h.r.width(), maxJumpable);
            float left = h.r.left + dx;
            boolean leftEnd = h.r.right <= oldLeft + 1f;
            boolean rightEnd = h.r.left >= oldRight - 1f;
            // `floor` is captured before expandArena widens it, so its edges are
            // the OLD ones; the walkable span is the widened bounds.
            float newLeft = oldLeft - ARENA_WING;
            float newRight = oldRight + ARENA_WING;
            // Slide the pit so HAZARD_LIP of it overhangs the floor on the side
            // it guards. Interior hazards (neither end) are left where authored.
            if (leftEnd) {
                // Straddle the floor's left edge: the inner HAZARD_LIP sits on
                // walkable ground, the rest hangs over the void beyond it.
                left = newLeft - (w - HAZARD_LIP);
            } else if (rightEnd) {
                left = newRight - HAZARD_LIP;
            }
            a.hazards.set(i, new Hazard(left, h.r.top, w, h.r.height(), h.type)
                    .profile(h.profile));
        }
    }

    /**
     * Rebuilds an arena's core platforms into a distinct shape family.
     *
     * <p>Every arena was authored from the same recipe: three 300-420 px ledges
     * on one tier plus a single small platform above the middle. Measured across
     * all 36, the centroids clustered at x ~ 470/1100/1100/1800 on two tiers,
     * and eight arenas had *identical* geometry. That is what "plain, bland,
     * boring" was describing.
     *
     * <p>This pass replaces only the core: the floor (index 0) is untouched and
     * the two wing platforms are appended later by {@link #expandArena}, so all
     * of that method's index arithmetic still holds. Shapes are expressed as
     * fractions of the floor so they fit arenas of any width, and every family
     * respects the reachability rules the probes check: no climb taller than
     * ~185 px and no horizontal gap wider than ~215 px between a platform and
     * something you can jump from.
     */
    private static void shapeCore(Arena a, int index) {
        Platform floor = a.platforms.get(0);
        float fl = floor.r.left, fr = floor.r.right;
        float top = floor.r.top;
        float w = fr - fl;
        int style = a.platforms.size() > 1 ? a.platforms.get(1).style : floor.style;

        // Three climb heights. TIER1 is reachable straight off the floor; each
        // step after it is 150 px, comfortably inside the 190 px the reachability
        // probe allows. Every deck above TIER1 is placed so that a lower deck
        // overlaps it horizontally, which is what makes the chain climbable
        // instead of merely tall.
        // Tier heights face two hard constraints:
        //   * the first tier must be within Cpu.MAX_ROUTE_RISE (155 px) of the
        //     floor, or nothing in the arena is reachable from the ground;
        //   * each further step must also stay within that 155 px.
        // 140 px steps satisfy both. Wing platforms are added later only ~70 px
        // above the floor, well inside the clash band for t1 - which is why the
        // deck x-insets below matter: tiers that are close in height must not
        // share horizontal space.
        float t1 = top - 140f;
        float t2 = top - 280f;
        float t3 = top - 420f;

        a.platforms.subList(1, a.platforms.size()).clear();

        // Core decks live inside this inset band. expandArena() puts the wing
        // platforms right at the floor's outer edges and only ~70 px up, which
        // is close enough in height to the first core tier that any horizontal
        // overlap becomes a step-across trap. Keeping every core deck clear of
        // the outer 15% avoids that entirely without weakening the wings.
        float lo = fl + w * 0.15f;
        float hi = fl + w * 0.85f;
        float bw = hi - lo;

        // Every arena used to be authored from the same recipe: three
        // 300-420 px ledges on one tier plus a small platform above the middle.
        // Measured across all 36, the centroids clustered within ~80 px and
        // eight arenas had literally identical geometry - which is the "plain,
        // bland, boring" complaint this pass answers.
        //
        // The shape that survives contact with the engine is narrower than it
        // first appears, and two failures taught it:
        //
        //   * A second-tier deck must sit over the GAP between the first-tier
        //     ledges, never directly over one of them. Stacked decks pin a
        //     fighter standing between them: movement freezes outright and the
        //     round times out. The original layouts all put their top deck over
        //     the gap, and that is not a coincidence.
        //   * Decks stay 140 px apart (Cpu.MAX_ROUTE_RISE is 155) and the upper
        //     deck must overlap something it can be jumped from.
        //
        // So variety comes from *where the gap is* and how the ledges around it
        // are shaped: the opening can sit left, right or centre, the ledges can
        // be broad, narrow, staggered or stacked on one side, and the high deck
        // follows the opening. That changes the silhouette and the fight
        // structure completely while keeping every route navigable.

        // Every arena used to be authored from one recipe: three 300-420 px
        // ledges on a single tier plus one small platform above the middle.
        // Measured across all 36 the centroids sat within ~80 px of each other
        // and eight arenas had literally identical geometry. That sameness is
        // the "plain, bland, boring" complaint this pass answers.
        //
        // The shape that survives contact with the engine is narrower than it
        // first looks. Three findings, each from a failing probe:
        //
        //   * Decks must stay out of the arena's middle. Balance stages a fight
        //     at x = 700 and 950; any overhead deck near there slows the CPU's
        //     approach until rounds time out (fair-TTK spread blew out to 12x).
        //     Keeping the core in the outer thirds holds it at ~2x.
        //   * Tiers are 140 px apart (Cpu.MAX_ROUTE_RISE is 155) and a deck must
        //     overlap the deck it is climbed from, or the CPU cannot line up the
        //     jump and retries it forever.
        //   * Nothing wide and low may sit over the middle, for the same reason.
        //
        // So the variety lives in the flanks: how wide and how high they are,
        // whether they are level or staggered, and which side carries the upper
        // deck. That changes the silhouette and the fight structure completely
        // while leaving the proven approach lanes alone.

        switch (index % 7) {
            case 0: {
                // EVEN FLANKS: matched shelves both sides, upper deck left.
                a.add(fl + w * 0.13f, t1, w * 0.15f, 22f, style);
                a.add(fl + w * 0.72f, t1, w * 0.15f, 22f, style);
                a.add(fl + w * 0.15f, t2, w * 0.12f, 22f, style);
                break;
            }
            case 1: {
                // LEFT TOWER: a two-step stack on the left, one tall shelf right.
                a.add(fl + w * 0.13f, t1, w * 0.14f, 22f, style);
                a.add(fl + w * 0.15f, t2, w * 0.11f, 22f, style);
                a.add(fl + w * 0.71f, t1, w * 0.16f, 22f, style);
                break;
            }
            case 2: {
                // RIGHT TOWER: mirror of the above, so the high ground swaps.
                a.add(fl + w * 0.13f, t1, w * 0.16f, 22f, style);
                a.add(fl + w * 0.72f, t1, w * 0.14f, 22f, style);
                a.add(fl + w * 0.74f, t2, w * 0.11f, 22f, style);
                break;
            }
            case 3: {
                // BROAD SHOULDERS: wide low shelves pushed to the very edges,
                // upper deck tucked over the left one's inner end.
                a.add(fl + w * 0.12f, t1, w * 0.18f, 22f, style);
                a.add(fl + w * 0.70f, t1, w * 0.18f, 22f, style);
                a.add(fl + w * 0.06f, t2, w * 0.13f, 22f, style);
                break;
            }
            case 4: {
                // STAGGERED: left shelf lower, right shelf higher, step between.
                a.add(fl + w * 0.12f, t1 + 14f, w * 0.16f, 22f, style);
                a.add(fl + w * 0.70f, t1 - 10f, w * 0.16f, 22f, style);
                a.add(fl + w * 0.68f, t2, w * 0.14f, 22f, style);
                break;
            }
            case 5: {
                // TWIN HIGH: both flanks carry a second deck, no centre span.
                a.add(fl + w * 0.13f, t1, w * 0.13f, 22f, style);
                a.add(fl + w * 0.14f, t2, w * 0.11f, 22f, style);
                a.add(fl + w * 0.73f, t1, w * 0.13f, 22f, style);
                a.add(fl + w * 0.74f, t2, w * 0.11f, 22f, style);
                break;
            }
            default: {
                // NARROW TURRETS: slim perches far out, upper deck over the left.
                // This family inherits the drifting-deck identity: the arenas it
                // covers (6, 13, 20, 27, 34) were authored as Pendulum Rift and
                // one of their two flank perches still slides, so the moving
                // ground mechanic survives the layout pass.
                if (index % 7 == 6 && index > 0) {
                    a.addMoving(fl + w * 0.12f, t1, w * 0.10f, 22f, style, 42f, 0f, 1.45f, 0f);
                } else {
                    a.add(fl + w * 0.12f, t1, w * 0.10f, 22f, style);
                }
                a.add(fl + w * 0.78f, t1, w * 0.10f, 22f, style);
                a.add(fl + w * 0.12f, t2, w * 0.09f, 22f, style);
                break;
            }
        }
        reconcileCoreProps(a);
    }

    /**
     * Re-anchors authored stage props (conveyors, jump pads, skill pylons,
     * laser gates, and barrel spawns) to the post-{@link #shapeCore} platforms
     * before {@link #expandArena} appends paired wing features.
     */
    private static void reconcileCoreProps(Arena a) {
        if (a.platforms.isEmpty()) return;
        Platform floor = a.platforms.get(0);
        float floorTop = floor.r.top;

        // 1. Conveyors must sit flush on a real platform (Fighter.collide tests |y - cv.y| <= 5)
        //    and must not overhang into empty air past the shelf's edges.
        for (int i = 0; i < a.conveyors.size(); i++) {
            Conveyor cv = a.conveyors.get(i);
            Platform host = bestShelfForX(a, cv.x + cv.w * 0.5f, Math.abs(cv.y - floorTop) <= 6f);
            float margin = 12f;
            float maxW = Math.max(48f, host.r.width() - margin * 2f);
            float nw = Math.min(cv.w, maxW);
            float nx = Math.max(host.r.left + margin, Math.min(host.r.right - margin - nw, cv.x));
            a.conveyors.set(i, new Conveyor(nx, host.r.top, nw, cv.speed));
        }

        // 2. Elevated jump pads must sit flush on a real shelf rather than floating.
        for (int i = 0; i < a.pads.size(); i++) {
            JumpPad jp = a.pads.get(i);
            if (Math.abs(jp.y - floorTop) > 6f) {
                Platform host = bestShelfForX(a, jp.x, false);
                float nw = Math.min(jp.w, Math.max(40f, host.r.width() - 24f));
                float nx = Math.max(host.r.left + nw * 0.5f + 8f,
                        Math.min(host.r.right - nw * 0.5f - 8f, jp.x));
                a.pads.set(i, new JumpPad(nx, host.r.top, nw));
            }
        }

        // 3. Skill pylons must be reachable from at least one platform via a normal jump
        //    (apex ~131 px + 68 px pickup radius). Floating center pylons from deleted
        //    top decks are lowered into jump-apex band above the floor (top - 145).
        for (int i = 0; i < a.pylons.size(); i++) {
            SkillPylon py = a.pylons.get(i);
            boolean reachable = false;
            for (int k = 0; k < a.platforms.size(); k++) {
                RectF r = a.platforms.get(k).r;
                float dx = py.x < r.left ? r.left - py.x : (py.x > r.right ? py.x - r.right : 0f);
                float rise = r.top - py.y;
                if (dx <= 72f && rise >= -20f && rise <= 185f) {
                    reachable = true;
                    break;
                }
            }
            if (!reachable) {
                a.pylons.set(i, new SkillPylon(py.x, floorTop - 145f, py.color));
            }
        }

        // 4. Barrel spawns left hanging over deleted interior ledges snap onto the
        //    supporting shelf below them (or the floor, clear of hazards).
        for (int i = 0; i < a.barrelSpawns.size(); i++) {
            float[] bs = a.barrelSpawns.get(i);
            float bx = bs[0];
            Platform support = null;
            for (int k = 1; k < a.platforms.size(); k++) {
                Platform pl = a.platforms.get(k);
                if (bx >= pl.r.left + 18f && bx <= pl.r.right - 18f) {
                    if (support == null || Math.abs((pl.r.top - 18f) - bs[1]) < Math.abs((support.r.top - 18f) - bs[1])) {
                        support = pl;
                    }
                }
            }
            if (support != null) {
                bs[1] = support.r.top - 18f;
            } else {
                bs[1] = floorTop - 18f;
            }
        }

        // 5. Vertical laser gates whose lower emitter floated on a deleted middle
        //    platform extend cleanly to the closest supporting surface below them.
        for (int i = 0; i < a.lasers.size(); i++) {
            LaserGate lg = a.lasers.get(i);
            float bottomSupport = floorTop;
            for (int k = 1; k < a.platforms.size(); k++) {
                RectF r = a.platforms.get(k).r;
                if (lg.x >= r.left + 8f && lg.x <= r.right - 8f && r.top >= lg.y1 + 60f && r.top < bottomSupport) {
                    bottomSupport = r.top;
                }
            }
            if (Math.abs(lg.y2 - bottomSupport) > 6f) {
                float span = Math.max(150f, Math.min(260f, lg.y2 - lg.y1));
                float ny2 = bottomSupport;
                float ny1 = Math.max(a.bounds.top + 40f, ny2 - span);
                a.lasers.set(i, new LaserGate(lg.x, ny1, ny2,
                        lg.period, lg.warnDur, lg.activeDur, lg.phase, lg.color));
            }
        }
    }

    private static Platform bestShelfForX(Arena a, float cx, boolean preferFloor) {
        Platform floor = a.platforms.get(0);
        if (preferFloor || a.platforms.size() <= 1) return floor;
        Platform best = null;
        float bestScore = Float.MAX_VALUE;
        for (int i = 1; i < a.platforms.size(); i++) {
            Platform pl = a.platforms.get(i);
            // Prefer first-tier shelves over tiny top perches when snapping belts/pads.
            float tierPenalty = (floor.r.top - pl.r.top) > 200f ? 600f : 0f;
            float dist = Math.abs(pl.r.centerX() - cx) + tierPenalty;
            if (dist < bestScore) {
                bestScore = dist;
                best = pl;
            }
        }
        return best != null ? best : floor;
    }

    private static void expandArena(Arena a, int index) {
        Platform floor = a.platforms.get(0);
        float oldLeft = floor.r.left, oldRight = floor.r.right, top = floor.r.top;
        a.bounds.left -= ARENA_WING;
        a.bounds.right += ARENA_WING;
        a.platforms.set(0, new Platform(floor.baseX - ARENA_WING, floor.baseY,
                floor.w + 2f * ARENA_WING, floor.h, floor.style));
        // Re-seat each hazard as an interior pool on the arena you fight on.
        //
        // They used to sit past the outer floor edge, so they were reachable
        // only by already having fallen out of the world and could never
        // interrupt a fight -- which is exactly why they read as decoration.
        // Nudging them over the lip was worse: coverage there fought the
        // ledge-grab and cliff-brake rescues (both need the lip clear) and a
        // falling fighter would hover inside the floor slab and burn. Seating
        // them at the shoulders of the stage keeps the pit in the play space
        // while leaving the lip and its rescue band untouched.
        // Hazards keep their original edge-pit identity: they sit at the far
        // ends of the floor, outside the fighting lane. Moving them into the
        // lane (between the shoulders) put a lethal strip exactly where the CPU
        // takes off for its platform climbs and where fighters are staged in
        // tests, which stalled 109 CpuClimb probes and broke staged fights.
        // Only their profile is upgraded; geometry stays as authored.
        seatHazards(a, floor, top, oldLeft, oldRight);
        // Existing edge portals and bumpers must stay at the new edges. Leaving
        // them in the middle of the added approach can trap CPU routes in a
        // warp/bounce loop and puts a danger in what used to be the safe floor.
        for (int i = 0; i < a.portals.size(); i++) {
            PortalPair p = a.portals.get(i);
            if (p.ax <= oldLeft + 100f && p.bx >= oldRight - 100f) {
                a.portals.set(i, new PortalPair(p.ax - ARENA_WING, p.ay,
                        p.bx + ARENA_WING, p.by, p.color));
            }
        }
        for (int i = 0; i < a.bumpers.size(); i++) {
            Bumper b = a.bumpers.get(i);
            if (b.y > top - 180f && (b.x < oldLeft || b.x > oldRight)) {
                float dx = b.x < oldLeft ? -ARENA_WING : ARENA_WING;
                a.bumpers.set(i, new Bumper(b.x + dx, b.y, b.r, b.bounce, b.color));
            }
        }
        // Four measured layouts, rather than stretching the old ledges:
        // each wing is reachable in one jump and both sides are symmetric.
        float wingWidth = 220f + (index % 4) * 20f;
        // Wings must clear a standing fighter: the body is 60 px tall, so a wing
        // much under ~100 px above the floor becomes a ceiling you cannot walk
        // beneath. 105-135 px gives real headroom and still reads as a single
        // hop up.
        float rise = 105f + (index % 3) * 15f;
        float wingY = top - rise;
        float left = oldLeft - 65f, right = oldRight + 65f;
        float leftX = left - wingWidth * 0.5f, rightX = right - wingWidth * 0.5f;
        int style = a.platforms.size() > 1 ? a.platforms.get(1).style : floor.style;
        int feature = index % 6;
        if (feature == 3) {
            a.addMoving(leftX, wingY, wingWidth, 20f, style, 16f, 0f, 0.9f, 0f);
            a.addMoving(rightX, wingY, wingWidth, 20f, style, 16f, 0f, 0.9f, 3.14159f);
        } else {
            a.add(leftX, wingY, wingWidth, 20f, style);
            a.add(rightX, wingY, wingWidth, 20f, style);
        }
        switch (feature) {
            case 0:
                a.pad(left, top, 62f).pad(right, top, 62f);
                break;
            case 1:
                a.belt(oldLeft - 205f, top, 120f, 115f)
                        .belt(oldRight + 85f, top, 120f, -115f);
                break;
            case 2:
                a.pylon(left, wingY, a.accent).pylon(right, wingY, a.accent);
                break;
            case 3:
                // The paired moving ledges are the interactive feature here.
                break;
            case 4:
                a.bumper(left, wingY - 85f, 22f, 500f, a.accent)
                        .bumper(right, wingY - 85f, 22f, 500f, a.accent);
                break;
            default:
                a.wind(oldLeft - 175f, top - 225f, 120f, 220f, 0f, -750f)
                        .wind(oldRight + 55f, top - 225f, 120f, 220f, 0f, -750f);
                break;
        }
    }

    private static Arena[] build() {
        // Existing middle lanes remain intact. Expanded wings are added after
        // construction, with accessible platforms and mirrored interactions.
        Arena[] arenas = new Arena[] {
            new Arena("Rooftop Dusk", 0xFF2B1B4A, 0xFFF2885C, 0xFF3A2A3A, 0xFFE8A06B, 0xFF6B4A7A,
                    2200, 980, 836, 1364, 770)
                    .add(0, 800, 2200, 180, 0)
                    .add(250, 660, 300, 22, 2).add(940, 660, 320, 22, 2)
                    .add(1650, 660, 300, 22, 2).add(1020, 520, 160, 22, 2)
                    .barrel(400, 660).barrel(1800, 660),
            new Arena("Neon Alley", 0xFF0A0E26, 0xFF27193F, 0xFF1B1B2E, 0xFF51E5FF, 0xFF33224A,
                    2100, 950, 798, 1302, 750)
                    .add(0, 780, 2100, 170, 2)
                    .add(120, 640, 420, 20, 2).add(860, 640, 380, 20, 2)
                    .add(1560, 640, 420, 20, 2).add(960, 500, 200, 20, 2)
                    .pad(640, 780, 70).pad(1460, 780, 70)
                    .barrel(1050, 640),
            new Arena("Lava Core", 0xFF200A0A, 0xFF7A2410, 0xFF33181A, 0xFFFF7A3C, 0xFF5A1E18,
                    2400, 1050, 912, 1488, 820)
                    .add(100, 850, 2200, 200, 0)
                    .add(300, 710, 340, 22, 2).add(1030, 710, 340, 22, 2)
                    .add(1760, 710, 340, 22, 2).add(1100, 570, 200, 22, 2)
                    .haz(0, 890, 100, 160, HAZ_LAVA).haz(2300, 890, 100, 160, HAZ_LAVA)
                    .barrel(470, 710).barrel(1930, 710),
            new Arena("Sky Temple", 0xFF7FC7E8, 0xFFE7F7FF, 0xFF8C6A4A, 0xFFFFFFFF, 0xFFB8D8E8,
                    2200, 1000, 836, 1364, 790)
                    .add(0, 820, 2200, 180, 1)
                    .add(200, 690, 380, 20, 1).add(830, 690, 540, 20, 1)
                    .add(1620, 690, 380, 20, 1).add(900, 560, 400, 20, 1)
                    .pad(680, 820, 70).pad(1520, 820, 70),
            new Arena("Frozen Lake", 0xFF9AD7F0, 0xFFDFF3FF, 0xFF7FB8D0, 0xFFFFFFFF, 0xFFA8DCF0,
                    2300, 1000, 874, 1426, 790)
                    .add(0, 820, 2300, 180, 3)
                    .add(260, 690, 360, 20, 3).add(820, 690, 300, 20, 3)
                    .add(1640, 690, 400, 20, 3).add(980, 560, 300, 20, 3)
                    .barrel(970, 690),
            new Arena("Bamboo Grove", 0xFF173A2A, 0xFF4E7A3A, 0xFF2A3A22, 0xFF9BE86B, 0xFF3A5A2A,
                    2000, 980, 760, 1240, 770)
                    .add(0, 800, 2000, 180, 1)
                    .add(180, 660, 260, 20, 1).add(560, 540, 220, 20, 1)
                    .add(900, 660, 240, 20, 1)
                    .add(1600, 660, 260, 20, 1).add(1520, 540, 220, 20, 1)
                    .barrel(1020, 660),
            new Arena("Orbital Deck", 0xFF05060E, 0xFF151A33, 0xFF1E2440, 0xFF7D8BFF, 0xFF2A3050,
                    2400, 1060, 912, 1488, 830)
                    .add(200, 860, 2000, 200, 2)
                    .add(420, 720, 360, 20, 2).add(1000, 720, 400, 20, 2)
                    .add(1620, 720, 360, 20, 2).add(1080, 580, 240, 20, 2)
                    .haz(0, 900, 200, 160, HAZ_SPIKES).haz(2200, 900, 200, 160, HAZ_SPIKES)
                    .pad(310, 860, 72).pad(2090, 860, 72)
                    .barrel(1200, 720),
            new Arena("Volcano Rim", 0xFF1A0A0A, 0xFFC24A1A, 0xFF3A1E16, 0xFFFFB04A, 0xFF6A2A18,
                    2400, 1080, 912, 1488, 850)
                    .add(200, 880, 2000, 200, 0)
                    .add(480, 740, 360, 20, 0).add(1020, 740, 360, 20, 0)
                    .add(1560, 740, 360, 20, 0).add(1100, 600, 200, 20, 0)
                    .haz(0, 920, 200, 160, HAZ_LAVA).haz(2200, 920, 200, 160, HAZ_LAVA)
                    .barrel(660, 740).barrel(1740, 740),
            new Arena("Dojo Night", 0xFF1B1420, 0xFF3A2A32, 0xFF241C24, 0xFFFFC46B, 0xFF4A3540,
                    1900, 940, 722, 1178, 730)
                    .add(0, 760, 1900, 180, 1)
                    .add(180, 620, 340, 20, 1).add(800, 620, 300, 20, 1)
                    .add(1380, 620, 340, 20, 1).add(860, 480, 180, 20, 1)
                    .barrel(950, 620),
            new Arena("Chaos Pit", 0xFF14061E, 0xFF3E1650, 0xFF2A1430, 0xFFE86BFF, 0xFF4A2058,
                    2400, 1060, 912, 1488, 830)
                    .add(150, 860, 2100, 200, 3)
                    .add(340, 720, 300, 20, 3).add(1060, 720, 260, 20, 3)
                    .add(1760, 720, 300, 20, 3).add(1140, 580, 160, 20, 3)
                    .haz(0, 900, 150, 160, HAZ_LAVA).haz(2250, 900, 150, 160, HAZ_LAVA)
                    .pad(760, 860, 72).pad(1640, 860, 72)
                    .barrel(490, 720).barrel(1910, 720),
            new Arena("Sky Citadel", 0xFF102544, 0xFF5D94C8, 0xFF2C4563, 0xFFFFD66B, 0xFF436A94,
                    2300, 1040, 874, 1426, 810)
                    .add(150, 840, 2000, 200, 3)
                    .add(320, 700, 340, 20, 3).add(980, 700, 340, 20, 3)
                    .add(1640, 700, 340, 20, 3).add(1040, 560, 220, 20, 3)
                    .haz(0, 880, 150, 160, HAZ_WATER).haz(2150, 880, 150, 160, HAZ_WATER)
                    .pad(740, 840, 70).pad(1560, 840, 70)
                    .barrel(1150, 700),
            new Arena("Cyber Foundry", 0xFF190B12, 0xFF471B26, 0xFF28161E, 0xFFFF912B, 0xFF542530,
                    2400, 1060, 912, 1488, 830)
                    .add(180, 860, 2040, 200, 2)
                    .add(380, 720, 360, 20, 2).add(1020, 720, 360, 20, 2)
                    .add(1660, 720, 360, 20, 2).add(1080, 580, 240, 20, 2)
                    .haz(0, 900, 180, 160, HAZ_LAVA).haz(2220, 900, 180, 160, HAZ_SPIKES)
                    .pad(800, 860, 72).pad(1600, 860, 72)
                    .barrel(560, 720).barrel(1840, 720),
            new Arena("Factory Belt", 0xFF121622, 0xFF34252F, 0xFF232836, 0xFFFFB703, 0xFF3E4658,
                    2400, 1060, 912, 1488, 830)
                    .add(180, 860, 2040, 200, 2)
                    .add(340, 725, 360, 20, 2)
                    .addMoving(1020, 725, 360, 20, 2, 55f, 0f, 1.35f, 0f)
                    .add(1700, 725, 360, 20, 2)
                    .add(1080, 590, 240, 20, 2)
                    .belt(210, 860, 320, -185f).belt(1870, 860, 320, 185f)
                    .belt(350, 725, 340, -195f).belt(1710, 725, 340, 195f)
                    .haz(0, 900, 180, 160, HAZ_LAVA).haz(2220, 900, 180, 160, HAZ_LAVA)
                    .pad(760, 860, 70).pad(1640, 860, 70)
                    .barrel(1200, 590),
            new Arena("Pendulum Rift", 0xFF0B0720, 0xFF2B1854, 0xFF1F1638, 0xFF64DFDF, 0xFF3E276B,
                    2300, 1050, 874, 1426, 820)
                    .add(220, 850, 1860, 200, 3)
                    .addMoving(360, 725, 320, 20, 3, 42f, 14f, 1.45f, 0f)
                    .addMoving(990, 725, 320, 20, 3, 0f, 14f, 1.65f, 1.57f)
                    .addMoving(1620, 725, 320, 20, 3, 42f, 14f, 1.45f, 3.14f)
                    .addMoving(1030, 600, 240, 20, 3, 48f, 0f, 1.25f, 0.8f)
                    .haz(0, 890, 220, 160, HAZ_SPIKES).haz(2080, 890, 220, 160, HAZ_SPIKES)
                    .pad(760, 850, 70).pad(1540, 850, 70)
                    .barrel(1150, 600),
            new Arena("Neon Pinball", 0xFF090418, 0xFF2E0B3F, 0xFF1A102B, 0xFFFF4DA6, 0xFF3D1A52,
                    2200, 1020, 836, 1364, 800)
                    .add(140, 830, 1920, 190, 2)
                    .add(260, 700, 340, 20, 2)
                    .addMoving(920, 700, 360, 20, 2, 50f, 0f, 1.70f, 0f)
                    .add(1600, 700, 340, 20, 2)
                    .add(980, 570, 240, 20, 3)
                    .belt(270, 700, 320, 220f).belt(1610, 700, 320, -220f)
                    .haz(0, 870, 140, 150, HAZ_LAVA).haz(2060, 870, 140, 150, HAZ_LAVA)
                    .pad(260, 830, 72).pad(700, 830, 72).pad(1428, 830, 72).pad(1868, 830, 72)
                    .barrel(1100, 570),
            new Arena("Sumo Shrine", 0xFF1F0C18, 0xFF6E2534, 0xFF3B231E, 0xFFFFD166, 0xFF8C2F39,
                    2100, 1020, 830, 1270, 800)
                    .add(330, 830, 1440, 190, 1)
                    .addMoving(500, 695, 280, 20, 1, 0f, 8f, 1.30f, 0f)
                    .add(910, 695, 280, 20, 1)
                    .addMoving(1320, 695, 280, 20, 1, 0f, 8f, 1.30f, 3.14f)
                    .add(960, 565, 180, 20, 1)
                    .belt(350, 830, 210, -155f).belt(1540, 830, 210, 155f)
                    .haz(0, 880, 330, 140, HAZ_WATER).haz(1770, 880, 330, 140, HAZ_WATER),
            new Arena("Warp Citadel", 0xFF0A1128, 0xFF283566, 0xFF1C2541, 0xFF38BDF8, 0xFF3A506B,
                    2300, 1040, 874, 1426, 810)
                    .add(180, 840, 1940, 200, 3)
                    .add(300, 705, 360, 20, 3).add(970, 705, 360, 20, 3)
                    .add(1640, 705, 360, 20, 3).add(1020, 570, 260, 20, 3)
                    .portal(225, 650, 2075, 650, 0xFF38BDF8)
                    .portal(815, 635, 1485, 635, 0xFFC77DFF)
                    .pad(225, 840, 68).pad(2075, 840, 68)
                    .haz(0, 880, 180, 160, HAZ_WATER).haz(2120, 880, 180, 160, HAZ_WATER)
                    .barrel(1150, 705),
            new Arena("Cyclone Spire", 0xFF0D2818, 0xFF2B6CB0, 0xFF1E3A3A, 0xFF64DFDF, 0xFF2C5E5A,
                    2200, 1040, 836, 1364, 810)
                    .add(160, 840, 1880, 200, 1)
                    .add(280, 705, 340, 20, 1).add(930, 705, 340, 20, 1)
                    .add(1580, 705, 340, 20, 1).add(980, 570, 240, 20, 1)
                    .wind(640, 560, 150, 275, 0f, -1560f)
                    .wind(1410, 560, 150, 275, 0f, -1560f)
                    .haz(0, 880, 160, 160, HAZ_SPIKES).haz(2040, 880, 160, 160, HAZ_SPIKES)
                    .barrel(450, 705).barrel(1750, 705),
            new Arena("Quantum Lab", 0xFF0B0914, 0xFF1F2041, 0xFF191D32, 0xFF00F5D4, 0xFF313866,
                    2400, 1060, 912, 1488, 830)
                    .add(180, 860, 2040, 200, 2)
                    .add(340, 725, 360, 20, 2)
                    .addMoving(1020, 725, 360, 20, 2, 48f, 0f, 1.40f, 0f)
                    .add(1700, 725, 360, 20, 2)
                    .add(1080, 590, 240, 20, 3)
                    .belt(220, 860, 280, -175f).belt(1900, 860, 280, 175f)
                    .portal(255, 690, 2145, 690, 0xFF00F5D4)
                    .portal(860, 650, 1540, 650, 0xFFFF4DA6)
                    .haz(0, 900, 180, 160, HAZ_LAVA).haz(2220, 900, 160, 160, HAZ_LAVA)
                    .barrel(520, 725).barrel(1880, 725),
            new Arena("Sky Gale", 0xFF1D3557, 0xFFA8DADC, 0xFF457B9D, 0xFFF1FAEE, 0xFF6B9AC4,
                    2200, 1040, 836, 1364, 810)
                    .add(200, 840, 1800, 200, 3)
                    .addMoving(340, 710, 320, 20, 3, 36f, 8f, 1.35f, 0f)
                    .add(940, 710, 320, 20, 3)
                    .addMoving(1540, 710, 320, 20, 3, 36f, 8f, 1.35f, 3.14f)
                    .add(980, 580, 240, 20, 3)
                    .wind(1015, 420, 170, 285, 0f, -1580f)
                    .wind(220, 580, 130, 255, 160f, -1520f)
                    .wind(1850, 580, 130, 255, -160f, -1520f)
                    .haz(0, 885, 200, 155, HAZ_WATER).haz(2000, 885, 200, 155, HAZ_WATER)
                    .pad(740, 840, 70).pad(1460, 840, 70),
            new Arena("Gravity Core", 0xFF090C1C, 0xFF211640, 0xFF1A1E36, 0xFFFF6B35, 0xFF33295A,
                    2200, 1040, 836, 1364, 810)
                    .add(180, 840, 1840, 200, 2)
                    .add(300, 705, 340, 20, 2).add(930, 705, 340, 20, 2)
                    .add(1560, 705, 340, 20, 2).add(980, 570, 240, 20, 3)
                    .bumper(145, 760, 28f, 640f, 0xFFFF6B35)
                    .bumper(2055, 760, 28f, 640f, 0xFFFF6B35)
                    .bumper(1100, 440, 30f, 660f, 0xFF00F5D4)
                    .haz(0, 885, 180, 155, HAZ_LAVA).haz(2020, 885, 180, 155, HAZ_LAVA)
                    .pad(760, 840, 70).pad(1440, 840, 70),
            new Arena("Bumper Dome", 0xFF140826, 0xFF3B1254, 0xFF241638, 0xFFFF2E93, 0xFF4C2268,
                    2200, 1040, 836, 1364, 810)
                    .add(180, 840, 1840, 200, 3)
                    .add(320, 705, 320, 20, 3).add(940, 705, 320, 20, 3)
                    .add(1560, 705, 320, 20, 3).add(990, 570, 220, 20, 3)
                    .bumper(790, 555, 29f, 650f, 0xFFFF2E93)
                    .bumper(1410, 555, 29f, 650f, 0xFF38BDF8)
                    .bumper(1100, 430, 31f, 680f, 0xFFFFD166)
                    .haz(0, 885, 180, 155, HAZ_SPIKES).haz(2020, 885, 180, 155, HAZ_SPIKES)
                    .barrel(1100, 705),
            new Arena("Solar Forge", 0xFF1C0906, 0xFF6E210E, 0xFF2E1712, 0xFFFFB703, 0xFF522318,
                    2300, 1060, 874, 1426, 830)
                    .add(180, 860, 1940, 200, 0)
                    .add(340, 725, 340, 20, 0).add(980, 725, 340, 20, 0)
                    .add(1620, 725, 340, 20, 0).add(1030, 590, 240, 20, 0)
                    .belt(220, 860, 280, -165f).belt(1800, 860, 280, 165f)
                    .wind(1070, 460, 160, 260, 0f, -1540f)
                    .haz(0, 900, 180, 160, HAZ_LAVA).haz(2120, 900, 180, 160, HAZ_LAVA)
                    .barrel(510, 725).barrel(1790, 725),
            new Arena("Astral Nexus", 0xFF06091E, 0xFF1A2A5C, 0xFF172244, 0xFF72EFDD, 0xFF2B3F74,
                    2300, 1040, 874, 1426, 810)
                    .add(200, 840, 1900, 200, 3)
                    .addMoving(340, 705, 320, 20, 3, 38f, 0f, 1.35f, 0f)
                    .add(980, 705, 340, 20, 3)
                    .addMoving(1640, 705, 320, 20, 3, 38f, 0f, 1.35f, 3.14f)
                    .add(1030, 570, 240, 20, 3)
                    .portal(245, 645, 2055, 645, 0xFF72EFDD)
                    .bumper(820, 555, 28f, 640f, 0xFFA855F7)
                    .bumper(1480, 555, 28f, 640f, 0xFFFFD166)
                    .haz(0, 885, 200, 155, HAZ_WATER).haz(2100, 885, 200, 155, HAZ_WATER),
            new Arena("Hyperion Spire", 0xFF0B1026, 0xFF1E3A5F, 0xFF182844, 0xFFFFD166, 0xFF2C4870,
                    2200, 1040, 836, 1364, 810)
                    .add(180, 840, 1840, 200, 2)
                    .add(300, 705, 340, 20, 2).add(930, 705, 340, 20, 2)
                    .add(1560, 705, 340, 20, 2).add(980, 570, 240, 20, 3)
                    .pylon(1100, 570, 0xFFFFD166)
                    .pylon(470, 705, 0xFF38BDF8).pylon(1730, 705, 0xFF38BDF8)
                    .pad(740, 840, 70).pad(1460, 840, 70)
                    .haz(0, 885, 180, 155, HAZ_SPIKES).haz(2020, 885, 180, 155, HAZ_SPIKES),
            new Arena("Alchemist Vault", 0xFF091B15, 0xFF1E4632, 0xFF162D24, 0xFF4ADE80, 0xFF27523E,
                    2300, 1040, 874, 1426, 810)
                    .add(180, 840, 1940, 200, 0)
                    .add(320, 705, 360, 20, 0).add(970, 705, 360, 20, 0)
                    .add(1620, 705, 360, 20, 0).add(1020, 570, 260, 20, 3)
                    .pylon(500, 705, 0xFF4ADE80).pylon(1800, 705, 0xFF4ADE80)
                    .bumper(820, 555, 28f, 640f, 0xFF4ADE80)
                    .bumper(1480, 555, 28f, 640f, 0xFFA855F7)
                    .haz(0, 885, 180, 155, HAZ_WATER).haz(2120, 885, 180, 155, HAZ_WATER)
                    .barrel(1150, 705),
            new Arena("Thunder Sanctum", 0xFF14112B, 0xFF3A2B68, 0xFF211C42, 0xFFFBBF24, 0xFF3D3470,
                    2200, 1040, 836, 1364, 810)
                    .add(180, 840, 1840, 200, 1)
                    .add(300, 705, 340, 20, 1).add(930, 705, 340, 20, 1)
                    .add(1560, 705, 340, 20, 1).add(980, 570, 240, 20, 3)
                    .wind(680, 560, 150, 275, 0f, -1560f)
                    .wind(1370, 560, 150, 275, 0f, -1560f)
                    .pylon(1100, 570, 0xFFFBBF24)
                    .portal(225, 645, 1975, 645, 0xFFFBBF24)
                    .haz(0, 885, 180, 155, HAZ_SPIKES).haz(2020, 885, 180, 155, HAZ_SPIKES),
            new Arena("Omega Reactor", 0xFF070B18, 0xFF1A1438, 0xFF15192E, 0xFF00F5D4, 0xFF2C2654,
                    2400, 1060, 912, 1488, 830)
                    .add(180, 860, 2040, 200, 2)
                    .add(340, 725, 360, 20, 2)
                    .addMoving(1020, 725, 360, 20, 2, 42f, 0f, 1.35f, 0f)
                    .add(1700, 725, 360, 20, 2)
                    .add(1080, 590, 240, 20, 3)
                    .belt(220, 860, 260, -165f).belt(1920, 860, 260, 165f)
                    .portal(255, 685, 2145, 685, 0xFF38BDF8)
                    .bumper(860, 565, 28f, 650f, 0xFFFF2E93)
                    .bumper(1540, 565, 28f, 650f, 0xFFFFD166)
                    .pylon(520, 725, 0xFF00F5D4).pylon(1880, 725, 0xFF00F5D4)
                    .pylon(1200, 590, 0xFFFFD166)
                    .haz(0, 900, 180, 160, HAZ_LAVA).haz(2220, 900, 160, 160, HAZ_LAVA),
            new Arena("Laser Vault", 0xFF060C1D, 0xFF17274E, 0xFF131D38, 0xFFFF2E63, 0xFF253864,
                    2200, 1040, 836, 1364, 810)
                    .add(180, 840, 1840, 200, 2)
                    .add(300, 705, 340, 20, 2).add(930, 705, 340, 20, 2)
                    .add(1560, 705, 340, 20, 2).add(980, 570, 240, 20, 3)
                    .laser(1100, 590, 705, 0f, 0xFFFF2E63)
                    .laser(470, 560, 705, 1.7f, 0xFF22D3EE)
                    .laser(1730, 560, 705, 3.3f, 0xFF22D3EE)
                    .pylon(1100, 570, 0xFFFFD166)
                    .pad(740, 840, 70).pad(1460, 840, 70)
                    .haz(0, 885, 180, 155, HAZ_SPIKES).haz(2020, 885, 180, 155, HAZ_SPIKES),
            new Arena("Prism Citadel", 0xFF110726, 0xFF2E155C, 0xFF1F123E, 0xFF22D3EE, 0xFF3D2674,
                    2300, 1040, 874, 1426, 810)
                    .add(190, 840, 1920, 200, 3)
                    .add(330, 705, 340, 20, 3).add(980, 705, 340, 20, 3)
                    .add(1630, 705, 340, 20, 3).add(1030, 570, 240, 20, 3)
                    .laser(1150, 725, 840, 0.8f, 0xFF22D3EE)
                    .laser(680, 560, 705, 2.5f, 0xFFC084FC)
                    .laser(1620, 560, 705, 2.5f, 0xFFC084FC)
                    .portal(240, 645, 2060, 645, 0xFF22D3EE)
                    .bumper(850, 555, 28f, 640f, 0xFFFF2E93)
                    .bumper(1450, 555, 28f, 640f, 0xFFFFD166)
                    .haz(0, 885, 190, 155, HAZ_WATER).haz(2110, 885, 190, 155, HAZ_WATER),
            new Arena("Dynamo Foundry", 0xFF1A0A06, 0xFF5A1D0D, 0xFF2B1510, 0xFFFF9F1C, 0xFF4A2218,
                    2300, 1060, 874, 1426, 830)
                    .add(180, 860, 1940, 200, 0)
                    .add(340, 725, 340, 20, 2).add(980, 725, 340, 20, 2)
                    .add(1620, 725, 340, 20, 2).add(1030, 590, 240, 20, 2)
                    .belt(230, 860, 270, -160f).belt(1800, 860, 270, 160f)
                    .laser(510, 585, 725, 0.4f, 0xFFFF5E1A)
                    .laser(1790, 585, 725, 2.9f, 0xFFFF5E1A)
                    .wind(1070, 455, 160, 265, 0f, -1540f)
                    .barrel(1150, 725)
                    .haz(0, 900, 180, 160, HAZ_LAVA).haz(2120, 900, 180, 160, HAZ_LAVA),
            new Arena("Apex Colosseum", 0xFF0A0F24, 0xFF281A4A, 0xFF1B1F3A, 0xFFFFD166, 0xFF342C66,
                    2400, 1060, 912, 1488, 830)
                    .add(180, 860, 2040, 200, 3)
                    .add(340, 725, 360, 20, 3).add(1020, 725, 360, 20, 3)
                    .add(1700, 725, 360, 20, 3).add(1080, 590, 240, 20, 3)
                    .laser(1200, 745, 860, 1.2f, 0xFFFF2E63)
                    .pylon(520, 725, 0xFFFFD166).pylon(1880, 725, 0xFFFFD166)
                    .bumper(860, 565, 28f, 645f, 0xFF22D3EE)
                    .bumper(1540, 565, 28f, 645f, 0xFFC084FC)
                    .pad(760, 860, 72).pad(1640, 860, 72)
                    .haz(0, 900, 180, 160, HAZ_SPIKES).haz(2220, 900, 180, 160, HAZ_SPIKES),
            new Arena("Phantom Dojo", 0xFF150E2E, 0xFF3E2258, 0xFF241B38, 0xFF38BDF8, 0xFF423166,
                    2200, 1040, 836, 1364, 810)
                    .add(180, 840, 1840, 200, 1)
                    .add(300, 705, 340, 20, 1).add(930, 705, 340, 20, 1)
                    .add(1560, 705, 340, 20, 1).add(980, 570, 240, 20, 3)
                    .saw(1100, 645, 115f, 0f, 1.55f, 0f, 24f, 0xFF38BDF8)
                    .pylon(470, 705, 0xFF38BDF8).pylon(1730, 705, 0xFF38BDF8)
                    .pad(740, 840, 70).pad(1460, 840, 70)
                    .haz(0, 885, 180, 155, HAZ_WATER).haz(2020, 885, 180, 155, HAZ_WATER),
            new Arena("Sawblade Sanctum", 0xFF1F0A14, 0xFF561830, 0xFF2E1420, 0xFFFF2E63, 0xFF4C2236,
                    2300, 1040, 874, 1426, 810)
                    .add(180, 840, 1940, 200, 2)
                    .add(320, 705, 360, 20, 2).add(970, 705, 360, 20, 2)
                    .add(1620, 705, 360, 20, 2).add(1030, 570, 240, 20, 3)
                    .saw(500, 635, 110f, 0f, 1.65f, 0f, 25f, 0xFFFF2E63)
                    .saw(1800, 635, 110f, 0f, 1.65f, 3.14f, 25f, 0xFFFF2E63)
                    .pylon(1150, 570, 0xFFFFD166)
                    .portal(235, 645, 2065, 645, 0xFFFF2E63)
                    .haz(0, 885, 180, 155, HAZ_SPIKES).haz(2120, 885, 180, 155, HAZ_SPIKES),
            new Arena("Mirage Rift", 0xFF1E1208, 0xFF6B3A14, 0xFF342214, 0xFFFFB703, 0xFF58381E,
                    2300, 1040, 874, 1426, 810)
                    .add(190, 840, 1920, 200, 0)
                    .add(330, 705, 340, 20, 0).add(980, 705, 340, 20, 0)
                    .add(1630, 705, 340, 20, 0).add(1030, 570, 240, 20, 3)
                    .saw(1150, 505, 105f, 0f, 1.50f, 0.8f, 24f, 0xFFFFB703)
                    .laser(1150, 590, 705, 0.6f, 0xFFFF5E1A)
                    .wind(740, 560, 150, 275, 0f, -1540f)
                    .wind(1410, 560, 150, 275, 0f, -1540f)
                    .bumper(500, 620, 26f, 625f, 0xFFFFB703)
                    .bumper(1800, 620, 26f, 625f, 0xFF38BDF8)
                    .haz(0, 885, 190, 155, HAZ_LAVA).haz(2110, 885, 190, 155, HAZ_LAVA),
            new Arena("Eclipse Bastion", 0xFF060916, 0xFF1E1642, 0xFF151930, 0xFFC084FC, 0xFF2D2558,
                    2400, 1060, 912, 1488, 830)
                    .add(180, 860, 2040, 200, 3)
                    .add(340, 725, 360, 20, 3).add(1020, 725, 360, 20, 3)
                    .add(1700, 725, 360, 20, 3).add(1080, 590, 240, 20, 3)
                    .saw(520, 655, 115f, 0f, 1.60f, 0f, 25f, 0xFFC084FC)
                    .saw(1880, 655, 115f, 0f, 1.60f, 3.14f, 25f, 0xFF22D3EE)
                    .laser(1200, 610, 725, 1.4f, 0xFFFF2E63)
                    .portal(245, 685, 2155, 685, 0xFFC084FC)
                    .pylon(1200, 590, 0xFFFFD166)
                    .pad(760, 860, 72).pad(1640, 860, 72)
                    .haz(0, 900, 180, 160, HAZ_LAVA).haz(2220, 900, 180, 160, HAZ_LAVA)
        };
        int[] scenery = {
            SCENE_CITY, SCENE_CITY, SCENE_FORGE, SCENE_SKY, SCENE_ICE,
            SCENE_GROVE, SCENE_SPACE, SCENE_FORGE, SCENE_SHRINE, SCENE_SPACE,
            SCENE_SKY, SCENE_TECH, SCENE_TECH, SCENE_SPACE, SCENE_CITY,
            SCENE_SHRINE, SCENE_SPACE, SCENE_SKY, SCENE_TECH, SCENE_SKY,
            SCENE_SPACE, SCENE_TECH, SCENE_FORGE, SCENE_SPACE, SCENE_SKY,
            SCENE_GROVE, SCENE_SKY, SCENE_TECH, SCENE_TECH, SCENE_ICE,
            SCENE_FORGE, SCENE_STADIUM, SCENE_SHRINE, SCENE_TECH, SCENE_MIRAGE,
            SCENE_SPACE
        };
        for (int i = 0; i < arenas.length; i++) {
            arenas[i].scenery = scenery[i];
            shapeCore(arenas[i], i);
            expandArena(arenas[i], i);
            arenas[i].hazardProfile(hazardIdentityByName(arenas[i].name));
        }
        return arenas;
    }

    /**
     * Per-arena hazard identity.
     *
     * The user asked for variety rather than one global dial: some stages should
     * make their hazard the point, others should use it as lane control that
     * shoves you without ending you. Keeping the decision as a table makes it
     * reviewable instead of hiding 36 magic numbers in the arena literals.
     */
    static int hazardIdentity(int index) {
        // Called from build(), before ALL is assigned, so it must not consult
        // the static array. The name is passed in by the caller instead.
        return HAZARD_PROFILE_STANDARD;
    }

    /**
     * Name-keyed so the table cannot drift when arenas are inserted or
     * reordered. The first version of this was index-keyed and silently tagged
     * the wrong stages (Laser Vault got the "positional" profile intended for
     * Omega Reactor), which only showed up as a stalled CPU match.
     */
    static int hazardIdentityByName(String name) {
        if (name == null) return HAZARD_PROFILE_STANDARD;
        // Stage-defining: touching these should be a real mistake.
        switch (name) {
            case "Lava Core":
            case "Volcano Rim":
            case "Chaos Pit":
            case "Solar Forge":
            case "Prism Citadel":
            case "Dynamo Foundry":
            case "Sawblade Sanctum":
                return HAZARD_PROFILE_SEVERE;
            // Positional: they take space, not your health bar.
            case "Sumo Shrine":
            case "Warp Citadel":
            case "Quantum Lab":
            case "Sky Gale":
            case "Bumper Dome":
            case "Laser Vault":
                return HAZARD_PROFILE_LIGHT;
            default:
                return HAZARD_PROFILE_STANDARD;
        }
    }

    private Maps() {
    }
}
