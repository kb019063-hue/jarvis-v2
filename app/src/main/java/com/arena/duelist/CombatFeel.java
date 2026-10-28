package com.arena.duelist;

/**
 * v0.4.0 combat feel: inertial weapon rig, graded impacts, momentum and
 * readability. This class is pure Java on purpose - every field is preallocated
 * and every method is deterministic, so the entire feel system can be asserted
 * headlessly without Android graphics.
 *
 * HARD RULE: nothing here may change gameplay. Hit windows, swept-arc blade
 * contact, damage, reach, cooldowns, movement speeds and CPU decisions stay in
 * their original code paths. The rig produces a *visual* blade angle only; it
 * converges exactly to the authoritative {@code weaponAngle} during the melee
 * hit window and is allowed to lag / overshoot only outside it.
 */
public final class CombatFeel {

    // ---------------------------------------------------------------- families

    public static final int FAM_CUT = 0;       // diagonal cut (sword / energy blade)
    public static final int FAM_DRAW = 1;      // pull-through draw cut (katana)
    public static final int FAM_THRUST = 2;    // linear stab (dagger / fists)
    public static final int FAM_POLE = 3;      // shaft slide (spear / staff)
    public static final int FAM_OVERHEAD = 4;  // committed overhead (hammer)
    public static final int FAM_FLEX = 5;      // delayed head (flail / whip)
    public static final int FAM_TWIN = 6;      // crossing twin arc (dual sabers)
    public static final int FAM_RANGED = 7;    // draw / recoil (bow / gun)
    public static final int FAMILIES = 8;

    public static final String[] FAMILY_NAMES = {
            "CUT", "DRAW", "THRUST", "POLE", "OVERHEAD", "FLEX", "TWIN", "RANGED"
    };

    private static final int[] FAMILY = new int[Weapons.COUNT];

    static {
        for (int w = 0; w < Weapons.COUNT; w++) {
            FAMILY[w] = Weapons.DEFS[w].type == Weapons.MELEE ? FAM_CUT : FAM_RANGED;
        }
        // Every one of the 50 catalogue weapons resolves to exactly one family.
        // Melee weapons default to CUT; the explicit lists below cover the
        // remaining seven melee shapes. Any non-MELEE Def is RANGED.
        set(FAM_DRAW, Weapons.KATANA, Weapons.SCYTHE);
        set(FAM_THRUST, Weapons.FIST, Weapons.GAUNTLETS, Weapons.HOVER_BOOTS,
                Weapons.TITAN_GAUNTLET, Weapons.BLINK_DAGGER, Weapons.UMBRELLA);
        set(FAM_POLE, Weapons.SPEAR, Weapons.TRIDENT, Weapons.TWINBLADE);
        set(FAM_OVERHEAD, Weapons.HAMMER, Weapons.PICKAXE, Weapons.BATTLE_GUITAR,
                Weapons.BELL, Weapons.WRENCH, Weapons.CHAINSAW);
        set(FAM_FLEX, Weapons.FLAIL, Weapons.NUNCHUCKS, Weapons.WHIP, Weapons.VORTEX_BLADE);
        set(FAM_TWIN, Weapons.DUAL_SABERS, Weapons.TONFA);
        set(FAM_RANGED, rangedIds());
    }

    private static void set(int family, int... ids) {
        for (int id : ids) {
            if (id >= 0 && id < Weapons.COUNT) {
                FAMILY[id] = family;
            }
        }
    }

    private static int[] rangedIds() {
        int n = 0;
        for (int w = 0; w < Weapons.COUNT; w++) {
            if (Weapons.DEFS[w].type != Weapons.MELEE) n++;
        }
        int[] out = new int[n];
        int k = 0;
        for (int w = 0; w < Weapons.COUNT; w++) {
            if (Weapons.DEFS[w].type != Weapons.MELEE) out[k++] = w;
        }
        return out;
    }

    public static int familyOf(int weapon) {
        return (weapon < 0 || weapon >= Weapons.COUNT) ? FAM_CUT : FAMILY[weapon];
    }

    /** Physical character derived only from data that already exists in Def. */
    public static float massOf(int weapon) {
        if (weapon < 0 || weapon >= Weapons.COUNT) return 1f;
        Weapons.Def d = Weapons.DEFS[weapon];
        float dmg = Math.max(8f, Math.min(30f, d.damage));
        float cadence = Math.max(0.30f, Math.min(1.05f, d.cooldown));
        float len = Math.max(36f, Math.min(92f, d.reach));
        return 0.45f + 0.030f * (dmg - 8f) + 0.55f * (cadence - 0.30f)
                + 0.010f * (len - 36f);
    }

    /** True for weapons whose sound should be a metallic ring rather than a thud. */
    public static boolean isBlade(int weapon) {
        int f = familyOf(weapon);
        if (weapon == Weapons.FIST || weapon == Weapons.GAUNTLETS
                || weapon == Weapons.HOVER_BOOTS || weapon == Weapons.TITAN_GAUNTLET
                || weapon == Weapons.UMBRELLA) return false;
        return f == FAM_CUT || f == FAM_DRAW || f == FAM_THRUST || f == FAM_TWIN;
    }

    // ---------------------------------------------------------------- settings

    public boolean realism = true;
    public boolean readAttacks = true;
    public boolean reduceEffects = false;

    // ---------------------------------------------------------------- rig

    /** Per-fighter visual weapon state. No allocation after construction. */
    public static final class Rig {
        public float visualAngle;
        public float angVel;
        public float springOffset;
        public float arcOffset;
        public float flex;
        public float flexVel;
        public float bite;          // blade decelerates on a landed hit
        public float whiff;         // extra overshoot when it cut air
        public float guard;         // 0..1 idle -> guard stance blend
        public float fatigue;       // 0..1, cosmetic only
        public float plant;         // 0..1 foot plant during a committed swing
        public float hip, torso, shoulder, elbow, wrist; // kinetic chain lags
        public float tipSpeed;
        /** Draw-only reaction; the simulated ragdoll and hitboxes never see it. */
        public float reactionT, reactionStrength, reactionX, reactionY;
        public int reactionWeapon;
        public boolean reactionShieldBreak;
        public int reactionVariant, lastReactionVariant = -1;
        /** Flat platform top / ledge limits; populated only when grounded. */
        public boolean hasSupport;
        public float supportLeft, supportRight, supportTop;
        public int family;
        public int variant;
        public int lastVariant = -1;
        public int swingSerial;
        public boolean wasAttacking;
        public boolean wasGrounded = true;
        private float prevCombat;
        private boolean primed;

        public void reset() {
            visualAngle = angVel = springOffset = arcOffset = 0f;
            flex = flexVel = bite = whiff = plant = fatigue = guard = 0f;
            hip = torso = shoulder = elbow = wrist = 0f;
            tipSpeed = reactionT = reactionStrength = reactionX = reactionY = 0f;
            hasSupport = false;
            reactionWeapon = Weapons.FIST;
            reactionShieldBreak = false;
            reactionVariant = 0;
            lastReactionVariant = -1;
            supportLeft = supportRight = supportTop = 0f;
            variant = 0;
            lastVariant = -1;
            swingSerial = 0;
            wasAttacking = false;
            wasGrounded = true;
            primed = false;
        }

        /** Deterministic "never repeat" selector. */
        public int nextVariant(int pool) {
            if (pool <= 1) return 0;
            int v = (swingSerial * 7 + variant * 3 + family + 1) % pool;
            if (v == lastVariant) v = (v + 1) % pool;
            lastVariant = v;
            variant = v;
            return v;
        }

        public void onSwingStart(int weapon) {
            swingSerial++;
            family = familyOf(weapon);
            nextVariant(4);
            fatigue = Math.min(1f, fatigue + 0.12f);
            plant = family == FAM_OVERHEAD || family == FAM_POLE ? 1f : 0.72f;
            wasAttacking = true;
        }

        public void onHit(float weight, float dirX) {
            bite = Math.min(1f, 0.45f + weight * 0.18f);
            flexVel += (dirX >= 0f ? 1f : -1f) * (1.6f + weight * 0.7f);
            angVel *= 0.35f;                 // steel bites and stops
        }

        public void onWhiff() {
            whiff = 1f;
            // No collision arrests the motion: carry it through the cut.
            angVel = clampAbs(angVel * 1.25f, 9f);
        }

        public void onClash(float massRatio, float away) {
            bite = 1f;
            float impulse = Math.max(0.4f, Math.min(1.8f, massRatio));
            flexVel += away * 2.4f * impulse;
            angVel = clampAbs(angVel * -0.55f + away * impulse, 9f);
        }

        /**
         * Advances the visual rig. {@code combatAngle} is the authoritative
         * gameplay angle; {@code progress} is 0..1 through the attack;
         * {@code active} is the melee hit window.
         */
        public void update(float dt, int weapon, float combatAngle, boolean attacking,
                           float progress, boolean active, boolean onGround,
                           boolean shieldOn, float vx, boolean dead, boolean realismOn) {
            family = familyOf(weapon);
            if (!primed) {
                visualAngle = combatAngle;
                prevCombat = combatAngle;
                guard = shieldOn ? 1f : 0f;
                primed = true;
            }
            if (dead || active || !realismOn) visualAngle = combatAngle;
            if (dead) return;
            float dtClamped = Math.max(0f, Math.min(0.05f, dt));
            if (dtClamped <= 0f) return;

            float mass = massOf(weapon);
            float famStiff = stiffness(family);
            float stiff = realismOn ? famStiff / mass : 90f;
            float damp = realismOn ? damping(family) * (0.85f + 0.25f / mass) : 18f;

            // Angular distance the authoritative blade moved this frame.
            float drive = angleDelta(prevCombat, combatAngle);
            prevCombat = combatAngle;
            tipSpeed = dtClamped > 0f ? Math.abs(drive) / dtClamped : 0f;

            // springOffset is blade angle relative to the moving combat target.
            // As the target moves, a heavy blade initially stays behind; a
            // damped spring then pulls it towards the hand. Unlike injecting
            // drive into acceleration, this gives heavy blades *more* lag.
            springOffset -= drive;
            angVel += (-springOffset * stiff - angVel * damp) * dtClamped;
            springOffset += angVel * dtClamped;
            springOffset = clampAbs(springOffset, 0.32f);
            angVel = clampAbs(angVel, 9f);
            if (active) {
                // Collision is authoritative: no accumulated positional lag
                // may reappear as a discontinuity after the active window.
                springOffset = 0f;
                angVel *= 0.85f;
            }

            // Family-specific anticipation / follow-through arc (visual only).
            float arc = 0f;
            if (attacking) {
                float wind = 1f - smooth(0.02f, 0.30f, progress);
                float strike = smooth(0.16f, 0.52f, progress);
                float recover = 1f - smooth(0.58f, 1f, progress);
                // Four small deterministic motion variants; the active hit
                // segment remains exact regardless of variant.
                float amp = arcAmplitude(family) * (0.6f + 0.4f * mass)
                        * (0.92f + variant * 0.045f);
                arc = (-wind * 0.55f + strike * recover * 0.75f) * amp;
                if (family == FAM_FLEX) arc *= 0.6f + 0.4f * Math.sin(progress * 20f);
                if (family == FAM_TWIN) arc *= 0.8f + 0.2f * Math.cos(progress * 26f);
                if (family == FAM_THRUST || family == FAM_POLE) arc *= 0.35f;
            }
            arc += whiff * 0.20f * Math.signum(angVel == 0f ? 1f : angVel);
            arc -= bite * 0.16f * Math.signum(angVel == 0f ? 1f : angVel);
            arcOffset = arc;

            // Blade flex spring.
            flexVel += (-flex * 150f - flexVel * 15f) * dtClamped;
            flex += flexVel * dtClamped;
            flex = clampAbs(flex, 0.30f);

            // Kinetic chain: each link lags the one before it.
            float target = attacking ? (arc + springOffset)
                    : guardAngle(family) * (0.35f + guard * 0.65f);
            hip = lag(hip, target * 0.18f, dtClamped, 22f);
            torso = lag(torso, hip * 1.35f, dtClamped, 17f);
            shoulder = lag(shoulder, torso * 1.25f, dtClamped, 13f);
            elbow = lag(elbow, shoulder * 1.20f, dtClamped, 10f);
            wrist = lag(wrist, elbow * 1.15f, dtClamped, 7f);

            guard = lag(guard, shieldOn ? 1f : 0f, dtClamped, 9f);
            plant = lag(plant, onGround && attacking ? 1f : 0f, dtClamped, 11f);
            fatigue = Math.max(0f, fatigue - dtClamped * 0.11f);
            bite = Math.max(0f, bite - dtClamped * 4.2f);
            whiff = Math.max(0f, whiff - dtClamped * 3.4f);
            reactionT = Math.max(0f, reactionT - dtClamped);
            wasGrounded = onGround;

            // EXACT alignment inside the hit window: visual == combat.
            float align = active ? 1f : 0f;
            if (attacking && !active) {
                align = smooth(0.16f, 0.32f, progress) * (1f - smooth(0.68f, 0.84f, progress));
            }
            float dev = (springOffset + arcOffset) * (1f - align);
            if (!realismOn) dev = 0f;
            visualAngle = (active || !realismOn) ? combatAngle
                    : combatAngle + clampAbs(dev + wrist * 0.35f * (1f - align), 0.32f);
        }

        private static float stiffness(int f) {
            switch (f) {
                case FAM_OVERHEAD: return 46f;
                case FAM_FLEX: return 58f;
                case FAM_POLE: return 70f;
                case FAM_THRUST: return 96f;
                case FAM_DRAW: return 84f;
                case FAM_TWIN: return 92f;
                case FAM_RANGED: return 110f;
                default: return 78f;
            }
        }

        private static float damping(int f) {
            switch (f) {
                case FAM_OVERHEAD: return 8.5f;
                case FAM_FLEX: return 9.5f;
                case FAM_POLE: return 11f;
                default: return 12.5f;
            }
        }

        private static float arcAmplitude(int f) {
            switch (f) {
                case FAM_OVERHEAD: return 0.42f;
                case FAM_FLEX: return 0.34f;
                case FAM_POLE: return 0.16f;
                case FAM_THRUST: return 0.12f;
                case FAM_TWIN: return 0.30f;
                case FAM_DRAW: return 0.27f;
                case FAM_RANGED: return 0.10f;
                default: return 0.24f;
            }
        }

        private static float guardAngle(int f) {
            switch (f) {
                case FAM_POLE: return -0.16f;
                case FAM_OVERHEAD: return -0.24f;
                case FAM_THRUST: return 0.10f;
                case FAM_DRAW: return -0.12f;
                default: return -0.05f;
            }
        }

        private static float lag(float cur, float target, float dt, float rate) {
            return cur + (target - cur) * (1f - (float) Math.exp(-rate * dt));
        }

        private static float smooth(float a, float b, float v) {
            float t = Math.max(0f, Math.min(1f, (v - a) / (b - a)));
            return t * t * (3f - 2f * t);
        }

        private static float angleDelta(float from, float to) {
            float d = to - from;
            while (d > Math.PI) d -= (float) (2.0 * Math.PI);
            while (d < -Math.PI) d += (float) (2.0 * Math.PI);
            return d;
        }

        private static float clampAbs(float v, float m) {
            return v > m ? m : (v < -m ? -m : v);
        }
    }

    public final Rig[] rigs = new Rig[4];

    // ---------------------------------------------------------------- impact

    public static final float[] HIT_STOP = { 0.025f, 0.055f, 0.090f, 0.120f };
    public int hitTier;
    public float impactHold;      // visual-only graded impact hold
    public float flash;
    public float shakeX, shakeY;
    public float tilt;
    public float zoomPunch;
    public int reactionVariant;
    public float sparkX, sparkY, sparkDirX, sparkDirY, sparkPower;

    // ---------------------------------------------------------------- K.O.

    public float koFreeze;
    public float koFlash;
    public float koRingT, koRingX, koRingY, koDirX, koDirY, koLaunch;
    public float calloutT;
    public float rewardT, rewardX, rewardY;
    public boolean rareFinish;
    public int koFlourish;        // 0 ring, 1 smoke, 2 decal, 3 scorch
    public int koCount;
    public final TextBuf callout = new TextBuf(64);

    // ---------------------------------------------------------------- momentum

    public float heat;            // 0..100, P1 only
    public float heatPulse;
    public int comboPeak;
    public float comboBreak;
    public float announcerLevel;
    public float lastStand;       // 0..1, P1 low-health vignette
    public float grazeX, grazeY, grazeT;
    public int rivalKey = -1;
    public int rivalWins, rivalLosses;
    public boolean comebackLine;

    // ---------------------------------------------------------------- readability

    private static final int WARNS = 6;
    /** Rotating cursor: a full table must not keep overwriting its last slot. */
    private int warnCursor;
    public final float[] warnX = new float[WARNS];
    public final float[] warnY = new float[WARNS];
    public final float[] warnDx = new float[WARNS];
    public final float[] warnDy = new float[WARNS];
    public final float[] warnT = new float[WARNS];
    public int warnCount;

    private static final int TELLS = 4;
    public final float[] tellX = new float[TELLS];
    public final float[] tellY = new float[TELLS];
    public final float[] tellA = new float[TELLS];
    public final int[] tellFamily = new int[TELLS];

    // ---------------------------------------------------------------- surface marks

    private static final int MARKS = 10;
    public final float[] markX = new float[MARKS];
    public final float[] markY = new float[MARKS];
    public final float[] markT = new float[MARKS];
    public final float[] markSize = new float[MARKS];
    public final int[] markCol = new int[MARKS];
    private int markCursor;

    // ---------------------------------------------------------------- tip streak

    public float streakA, streakX, streakY, streakDx, streakDy;

    /** B4/G14: material + weight derived sound and haptics. */
    public float hitVolume, hitRate;
    public int hapticMs;
    /** One whoosh cooldown per fighter, so a fast combo does not machine-gun. */
    public final float[] whooshCd = new float[4];
    private float hapticCd;

    private int seed = 17;

    public CombatFeel() {
        for (int i = 0; i < rigs.length; i++) rigs[i] = new Rig();
    }

    /** Deterministic pseudo-random in [0,1); no Random allocation or global state. */
    public float noise() {
        seed = seed * 1103515245 + 12345;
        return ((seed >>> 8) & 0xFFFFFF) / (float) 0x1000000;
    }

    /** Exposed for the headless determinism probe; never written by game code. */
    public int seed() { return seed; }

    public int pick(int pool) {
        return pool <= 1 ? 0 : (int) (noise() * pool) % pool;
    }

    public void resetMatch() {
        for (Rig r : rigs) r.reset();
        heat = heatPulse = comboBreak = 0f;
        comboPeak = 0;
        announcerLevel = lastStand = grazeT = 0f;
        impactHold = flash = tilt = zoomPunch = 0f;
        shakeX = shakeY = 0f;
        hitVolume = hitRate = 0f;
        hapticMs = 0;
        hapticCd = streakA = 0f;
        for (int i = 0; i < whooshCd.length; i++) whooshCd[i] = 0f;
        koFreeze = koFlash = koRingT = rewardT = calloutT = 0f;
        callout.clear();
        rareFinish = false;
        koCount = 0;
        comebackLine = false;
        rivalKey = -1;
        rivalWins = rivalLosses = 0;
        lastReaction = -1;
        markCursor = 0;
        warnCount = 0;
        warnCursor = 0;
        for (int i = 0; i < WARNS; i++) warnT[i] = 0f;
        for (int i = 0; i < TELLS; i++) tellA[i] = 0f;
        for (int i = 0; i < MARKS; i++) markT[i] = 0f;
        seed = 17;
    }

    /** Called when a CPU begins a swing: an informational wind-up tell. */
    public void onSwingStart(int idx, int weapon, float x, float y, boolean cpu) {
        if (idx >= 0 && idx < rigs.length) rigs[idx].onSwingStart(weapon);
        onSkillCast(idx, weapon, x, y, cpu);
    }

    /** Existing instant skills flash at cast time; no gameplay delay is added. */
    public void onSkillCast(int idx, int weapon, float x, float y, boolean cpu) {
        if (!cpu || !readAttacks || idx < 0 || idx >= TELLS) return;
        tellX[idx] = x;
        tellY[idx] = y;
        tellA[idx] = 1f;
        tellFamily[idx] = familyOf(weapon);
    }

    /** A hostile projectile that will reach {@code px,py} soon gets a tracer. */
    public boolean onShot(boolean hostile, float x, float y, float vx, float vy,
                          float px, float py) {
        if (!hostile || !readAttacks) return false;
        float dx = px - x, dy = py - y;
        float speed2 = vx * vx + vy * vy;
        if (speed2 < 1f) return false;
        float t = (dx * vx + dy * vy) / speed2;
        if (t <= 0f || t > 0.36f) return false;
        // Time-to-closest-approach alone is not enough: a shot going past
        // hundreds of pixels away is not a threat and must not trigger a tell.
        float missX = dx - vx * t, missY = dy - vy * t;
        if (missX * missX + missY * missY > 64f * 64f) return false;
        int i = warnCursor;
        warnCursor = (warnCursor + 1) % WARNS;
        warnCount = Math.min(WARNS, warnCount + 1);
        warnX[i] = x;
        warnY[i] = y;
        warnDx[i] = vx;
        warnDy[i] = vy;
        warnT[i] = 1f;
        return true;
    }

    /** Graded impact. {@code dealt} is already the final damage value. */
    public void onHit(int attackerIdx, int victimIdx, float dealt, float dirX, float dirY,
                      int weapon, boolean shielded, boolean ko, float x, float y) {
        onHit(attackerIdx, victimIdx, dealt, dirX, dirY, weapon, shielded, false, ko, x, y);
    }

    public void onHit(int attackerIdx, int victimIdx, float dealt, float dirX, float dirY,
                      int weapon, boolean shielded, boolean shieldBreak, boolean ko, float x, float y) {
        float weight = Math.max(0f, Math.min(3f, dealt / 9f));
        hitTier = weight >= 2.4f ? 3 : weight >= 1.5f ? 2 : weight >= 0.8f ? 1 : 0;
        if (ko || shieldBreak) hitTier = 3;
        float scale = reduceEffects ? 0.45f : 1f;
        impactHold = Math.max(impactHold, HIT_STOP[hitTier] * scale);
        flash = Math.max(flash, (0.12f + hitTier * 0.10f) * scale);
        shakeX = dirX * (2.2f + hitTier * 2.2f) * scale;
        shakeY = dirY * (1.4f + hitTier * 1.5f) * scale;
        tilt = clampAbs((dirX * (0.6f + hitTier * 0.55f)) * scale, 2.2f);
        zoomPunch = Math.max(zoomPunch, (0.008f + hitTier * 0.010f) * scale);
        sparkX = x;
        sparkY = y;
        sparkDirX = dirX;
        sparkDirY = dirY;
        sparkPower = 1f + hitTier * 0.8f;
        reactionVariant = nextReaction();

        // Material: blades ring high and fast, blunt weapons thud low. Rate is
        // also nudged by real tip speed so two swings never sound identical.
        boolean blade = isBlade(weapon);
        Rig ar = attackerIdx >= 0 && attackerIdx < rigs.length ? rigs[attackerIdx] : null;
        float tip = ar != null ? ar.tipSpeed : 0f;
        hitRate = (blade ? 1.16f : 0.82f) + hitTier * 0.045f
                + Math.min(0.16f, tip * 0.012f);
        hitVolume = Math.min(1f, (0.42f + hitTier * 0.17f) * (reduceEffects ? 0.7f : 1f));
        hapticMs = reduceEffects ? 0 : (hitTier >= 3 ? 28 : hitTier == 2 ? 14 : 6);

        Rig r = ar;
        if (r != null) r.onHit(weight, dirX);
        Rig v = victimIdx >= 0 && victimIdx < rigs.length ? rigs[victimIdx] : null;
        if (v != null) {
            v.flexVel += dirX * 2.2f;
            int variant = reactionVariant;
            if (variant == v.lastReactionVariant) variant = (variant + 1) % 4;
            v.reactionVariant = v.lastReactionVariant = variant;
            v.reactionX = dirX;
            v.reactionY = dirY;
            v.reactionWeapon = weapon;
            v.reactionStrength = 0.5f + hitTier * 0.35f;
            v.reactionT = 0.24f;
        }
        streakA = Math.max(streakA, 0.3f + hitTier * 0.18f);
        streakX = x;
        streakY = y;
        streakDx = -dirX;
        streakDy = -dirY;

        if (attackerIdx == 0 && !ko) {
            heat = Math.min(100f, heat + 5f + weight * 3f);
            heatPulse = 1f;
            announcerLevel = Math.min(1f, announcerLevel + 0.16f);
        } else if (victimIdx == 0) {
            heat = Math.max(0f, heat - 14f);
        }
    }

    /** Remember a broken streak long enough to draw its break animation. */
    public void onComboBreak(int combo) {
        if (combo >= 2) {
            comboPeak = combo;
            comboBreak = 0.45f;
        }
    }

    public void onWhiff(int idx) {
        if (idx >= 0 && idx < rigs.length) rigs[idx].onWhiff();
    }

    public void onClash(int a, int b, float massA, float massB, float x, float y,
                        float normalX) {
        float ratio = massB / Math.max(0.2f, massA);
        float dir = normalX >= 0f ? 1f : -1f;
        if (a >= 0 && a < rigs.length) rigs[a].onClash(ratio, -dir);
        if (b >= 0 && b < rigs.length) rigs[b].onClash(1f / Math.max(0.2f, ratio), dir);
        impactHold = Math.max(impactHold, HIT_STOP[2] * (reduceEffects ? 0.45f : 1f));
        sparkX = x;
        sparkY = y;
        sparkDirX = 0f;
        sparkDirY = -1f;
        sparkPower = 2.4f;
        reactionVariant = nextReaction();
    }

    /** F2: a shot that missed by a whisker. Purely cosmetic, no heat swing. */
    public void onGraze(float x, float y) {
        grazeX = x;
        grazeY = y;
        grazeT = 0.32f;
    }

    /** G14: returns a whoosh rate for a fast swing, or -1 when still cooling. */
    public float pollWhoosh(int idx, float tipSpeed, float reach) {
        if (idx < 0 || idx >= whooshCd.length || whooshCd[idx] > 0f || tipSpeed < 9f) {
            return -1f;
        }
        whooshCd[idx] = 0.42f;
        return Math.max(0.72f, Math.min(1.55f, 0.72f + tipSpeed * reach * 0.00028f));
    }

    /** True once per graded impact; prevents stacked vibration on multi-hits. */
    public boolean pollHaptic() {
        if (hapticCd > 0f || hapticMs <= 0) return false;
        hapticCd = 0.09f;
        return true;
    }

    /** Small draw-only camera dip on a hard player landing. */
    public void onLanding(float impactSpeed) {
        float dip = Math.max(0f, Math.min(2.5f, (impactSpeed - 250f) / 260f));
        if (reduceEffects) dip *= 0.25f;
        shakeY = Math.max(shakeY, dip);
    }

    public void onDodge(int idx, float x, float y) {
        if (idx == 0) {
            heat = Math.min(100f, heat + 8f);
            heatPulse = 1f;
        }
        grazeX = x;
        grazeY = y;
        grazeT = 0.32f;
    }

    public void onParry(int idx) {
        if (idx == 0) heat = Math.min(100f, heat + 7f);
        impactHold = Math.max(impactHold, HIT_STOP[2] * (reduceEffects ? 0.45f : 1f));
    }

    public void onShieldBreak(int idx) {
        if (idx == 0) heat = Math.min(100f, heat + 10f);
        hitTier = 3;
    }

    /** Short, physics-driven K.O. reaction - no slow motion, no cutscene. */
    public void onKO(int victimIdx, int killerIdx, float x, float y, float dirX, float dirY,
                     int weapon, int combo, boolean perfect, float healthPct) {
        onKO(victimIdx, killerIdx, x, y, dirX, dirY, weapon, combo, perfect, false, healthPct);
    }

    public void onKO(int victimIdx, int killerIdx, float x, float y, float dirX, float dirY,
                     int weapon, int combo, boolean perfect, boolean shieldBreak, float healthPct) {
        koCount++;
        float scale = reduceEffects ? 0.5f : 1f;
        koFreeze = 0.12f * scale;
        impactHold = Math.max(impactHold, koFreeze);
        calloutT = 1f;
        koFlash = 0.9f * scale;
        koRingT = 1f;
        koRingX = x;
        koRingY = y;
        koDirX = dirX;
        koDirY = dirY;
        koLaunch = 1f + 0.25f * massOf(weapon) + (combo >= 4 ? 0.25f : 0f);
        // A K.O. alone does not always award coins. Game.onReward() starts
        // the flight only after coins / XP have actually been credited.
        rareFinish = killerIdx >= 0 && (combo >= 5 || perfect);
        koFlourish = flourishFor(weapon);
        comebackLine = killerIdx == 0 && healthPct <= 0.25f;
        if (killerIdx < 0) callout.clear().append("RING OUT");
        else buildCallout(weapon, combo, perfect, shieldBreak);

        if (killerIdx == 0) {
            heat = Math.min(100f, heat + 22f);
        } else if (victimIdx == 0) {
            heat = Math.max(0f, heat - 25f);
        }
    }

    /** Triggered after a real reward has been applied to the profile. */
    public void onReward(float x, float y) {
        rewardX = x;
        rewardY = y;
        rewardT = 1f;
    }

    private void buildCallout(int weapon, int combo, boolean perfect, boolean shieldBreak) {
        callout.clear();
        if (perfect) {
            callout.append("PERFECT \u00b7 ");
        } else if (shieldBreak) {
            callout.append("SHIELD BREAK \u00b7 ");
        } else if (combo >= 4) {
            callout.append(combo).append("-HIT \u00b7 ");
        } else if (comebackLine) {
            callout.append("COMEBACK \u00b7 ");
        }
        callout.append(Weapons.DEFS[Math.max(0, Math.min(Weapons.COUNT - 1, weapon))].name);
    }

    private static int flourishFor(int weapon) {
        int f = familyOf(weapon);
        if (f == FAM_RANGED) return 1;                       // smoke ring
        if (f == FAM_OVERHEAD || f == FAM_FLEX) return 2;   // ground decal
        if (weapon == Weapons.ENERGY_BLADE || weapon == Weapons.VORTEX_BLADE) return 3;
        return 0;                                           // generic ring
    }

    private int lastReaction = -1;

    private int nextReaction() {
        int pool = 4;
        int v = (int) (noise() * pool) % pool;
        if (v == lastReaction) v = (v + 1) % pool;
        lastReaction = v;
        return v;
    }

    public void addMark(float x, float y, float size, int color) {
        int i = markCursor;
        markCursor = (markCursor + 1) % MARKS;
        markX[i] = x;
        markY[i] = y;
        markSize[i] = size;
        markCol[i] = color;
        markT[i] = 1f;
    }

    public void setHealthPct(float pct) {
        lastStand = pct < 0.25f ? (0.25f - pct) / 0.25f : 0f;
    }

    /** Decays all timers. Called once per tick with the real dt. */
    public void update(float dt) {
        float d = Math.max(0f, Math.min(0.05f, dt));
        impactHold = Math.max(0f, impactHold - d);
        flash = Math.max(0f, flash - d * 4.5f);
        tilt *= (float) Math.exp(-9f * d);
        zoomPunch = Math.max(0f, zoomPunch - d * 0.10f);
        shakeX *= (float) Math.exp(-11f * d);
        shakeY *= (float) Math.exp(-11f * d);
        koFreeze = Math.max(0f, koFreeze - d);
        koFlash = Math.max(0f, koFlash - d * 2.6f);
        koRingT = Math.max(0f, koRingT - d * 1.5f);
        calloutT = Math.max(0f, calloutT - d * 0.75f);
        rewardT = Math.max(0f, rewardT - d * 1.9f);
        grazeT = Math.max(0f, grazeT - d * 2.4f);
        heatPulse = Math.max(0f, heatPulse - d * 2.2f);
        comboBreak = Math.max(0f, comboBreak - d);
        streakA = Math.max(0f, streakA - d * 2.6f);
        announcerLevel = Math.max(0f, announcerLevel - d * 0.10f);
        heat = Math.max(0f, heat - d * 3.2f);
        hapticCd = Math.max(0f, hapticCd - d);
        for (int i = 0; i < whooshCd.length; i++) {
            whooshCd[i] = Math.max(0f, whooshCd[i] - d);
        }
        for (int i = 0; i < WARN_COUNT(); i++) warnT[i] = Math.max(0f, warnT[i] - d * 2.8f);
        for (int i = 0; i < TELLS; i++) tellA[i] = Math.max(0f, tellA[i] - d * 6f);
        for (int i = 0; i < MARKS; i++) markT[i] = Math.max(0f, markT[i] - d * 0.5f);
    }

    private int WARN_COUNT() { return WARNS; }

    private static float clampAbs(float v, float m) {
        return v > m ? m : (v < -m ? -m : v);
    }
}
