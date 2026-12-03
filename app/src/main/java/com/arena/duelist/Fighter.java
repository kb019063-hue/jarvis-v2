package com.arena.duelist;

import android.graphics.Path;
import android.graphics.RectF;

/** A stick fighter: arcade movement, melee/ranged attacks, shield, ragdoll death. */
public final class Fighter {

    public static final float HALF_W = 16f;
    /** Poise breaks and the fighter ragdolls. Fists need 4 hits, a hammer 1. */
    public static final float POISE_MAX = 46f;
    private static final float POISE_REGEN = 14f;
    private static final float POISE_HOLD = 1.1f;
    /** How fast a hit reaction wears off (per second). */
    private static final float LIMP_RECOVER = 2.2f;
    /**
     * Downward acceleration used when the "Gravity" house rule is off. It is
     * about a quarter of normal gravity: floaty, but jumps still land.
     */
    private static final float ZERO_G_GRAVITY = 450f;
    /** Ordinary jump arc: a brisk launch with enough height for the tallest arena tier. */
    private static final float JUMP_LAUNCH_SPEED = 728f;
    private static final float JUMP_CUT_SPEED = 400f;
    private static final float JUMP_RISE_GRAVITY = 1500f;
    private static final float JUMP_FALL_GRAVITY = 2200f;
    private static final float JUMP_BUFFER_TIME = 0.12f;
    private static final float JUMP_CUT_WINDOW = 0.22f;
    private static final float COYOTE_TIME = 0.12f;
    /** Deceleration (px/s^2) applied to knockback and dash impulses. */
    private static final float IMPULSE_BRAKE = 1200f;
    public static final float FEET = 30f;
    public static final float HEAD = 30f; // collision/AI clearance, not the drawn head radius
    public static final float CROUCH_HEAD = 18f;
    public static final float HEAD_RADIUS = 8.5f;
    public static final float HEIGHT = 64f;
    public static final int HAIR_COUNT = 8;

    public final int id;
    public String name;
    public boolean cpu;

    public float x, y, vx, vy;
    public boolean onGround;
    public int facing = 1;

    public float health = 100f;
    public float maxHealth = 100f;
    public float shield = 100f;
    public float maxShield = 100f;

    /**
     * Shield points lost per point of blocked damage. At 1.8 a sword broke a
     * full shield in four hits and a bomb in two, which made the one defensive
     * option in the game a two-second novelty. At 1.0 the shield eats six sword
     * hits or three bombs: it is something you can hold a lane with.
     */
    public static final float SHIELD_PER_DAMAGE = 1.0f;
    /** Points per second regained once the shield has been left alone. */
    public static final float SHIELD_REGEN = 22f;
    /** Seconds without a blocked hit before the shield starts coming back. */
    public static final float SHIELD_REGEN_DELAY = 2.5f;
    /**
     * After a break the shield must climb back to this fraction of its maximum
     * before it can be raised again. Without the floor the player could re-raise
     * a one-point shield the instant it came back, and it would shatter on the
     * next hit instead of reading as a real recovery window.
     */
    public static final float SHIELD_RESTORE = 0.35f;
    /** Counts down after every blocked hit; the shield only recharges at zero. */
    float shieldDelay;
    /** Brief flare timer when the raised energy shield absorbs an impact. */
    public float shieldHitT;
    /** Cooldown between passive held-blade bullet deflections. */
    public float passiveBlockCd;
    /** True from a guard break until the shield has recharged enough to raise. */
    public boolean shieldBroken;
    /** Athletic ledge-climb (mantle) state when catching a platform lip. */
    private static final float MANTLE_DUR = 0.24f;
    public float mantleT;
    private float mantleCooldown;
    private float mantleStartX, mantleStartY;
    private float mantleEdgeX, mantleEdgeY;
    private float mantleTargetX, mantleTargetY;
    private Maps.Platform mantlePlatform;
    public boolean ledgeClimbed;
    public int groundStyle;
    /** Incoming damage multiplier (1.0 normal; < 1.0 for IMPOSSIBLE apex armor). */
    public float damageScale = 1f;
    /** Gravity multiplier (1.0 normal; modulated by MOD_RANDOM_GRAV). */
    public float gravityScale = 1f;
    /** Team index: distinct in FFA (0..3), paired in 2v2 (0 vs 1). */
    public int team;
    /** Sumo KOOUT mode: infinite HP, escalating knockback %, ring-out-only eliminations. */
    public boolean kooutMode;
    public float kooutDamage;
    /** Blind HP modifier (MOD_NO_HP_BAR): conceals overhead health gauge. */
    public boolean hideHealthBar;

    public int weapon = Weapons.FIST;
    public int ammo = -1;
    public float cooldown;
    public float attackT;
    public float attackDur = 0.3f;
    public boolean attacking;
    public boolean firedThisSwing;
    public boolean hitThisSwing;
    /**
     * 0..1 how far the bowstring is drawn back.
     *
     * Held deep while the arrow is loaded, snaps to 0 on release, and then
     * spends a moment oscillating back to rest as the limbs unload. This is
     * display state only: no damage, reach, hit window or fire frame reads it.
     */
    public float bowDraw;
    /** Seconds since the string was released, for the limb-return spring. */
    public float bowReleaseT = 99f;
    /**
     * Seconds since this weapon last fired.
     *
     * Drives mechanical recoil only: the pistol's slide blowing back and the
     * crossbow's string springing forward. No hit test, spawn frame or timing
     * value reads it; it is armed from the same `firedThisSwing` flag the game
     * already sets when it spawns the projectile.
     */
    public float shotT = 99f;
    /**
     * Flail head lag, radians. The head is on a chain, so it trails whatever the
     * haft is doing: it streams out behind a swing and overshoots at the end of
     * one. Pure display state, driven by the drawn weapon angle and nothing else.
     */
    /**
     * Yoyo string length, 0..1 of full extension, and the disc's spin angle.
     *
     * The disc sleeps at the end of a short string while the weapon is idle, is
     * flung out to full reach on a swing, and runs a full loop around the hand
     * when the special fires. Purely display state.
     */
    public float yoyoOut;
    public float yoyoSpin;
    /** 1 while the disc is running its around-the-world loop. */
    public float yoyoLoopT = 99f;
    public float flailLag;
    private float flailLagVel;
    private float flailPrevAngle;
    private boolean flailAngleValid;
    /** How far the nock travels from brace to full draw, in hand-local px. */
    public static final float BOW_STRING_TRAVEL = 15f;
    /** Monotonic attack identities let props distinguish overlapping fighters' swings. */
    public int swingSerial;
    public int whipSerial;
    public float swingBoost;

    public float aimX = 1f, aimY = 0f;
    /** World-space weapon direction, shared by drawing and hit detection. */
    public float weaponAngle;
    /** Off-hand saber angle when dual-wielding Dual Sabers. */
    public float offHandWeaponAngle;
    /** Live rotational stick-whip state: lets players swing/parry anytime. */
    public float whipOffset;
    public float whipVel;
    public float bladeAngVel;
    public float whipSlashT;
    public float whipHitCd;
    public boolean allowStickWhip = true;
    private float prevBaseAim;
    private boolean hasPrevBaseAim;
    private float prevRenderedAngle;
    private int punchHand;
    /** 5-sample preallocated ring buffer for zero-allocation blade slash ribbons. */
    private static final int TRAIL_CAP = 5;
    private final float[] trailHandX = new float[TRAIL_CAP];
    private final float[] trailHandY = new float[TRAIL_CAP];
    private final float[] trailTipX = new float[TRAIL_CAP];
    private final float[] trailTipY = new float[TRAIL_CAP];
    private int trailCount;
    /** Previous rendered weapon segment, used to sweep fast melee swings. */
    float prevWeaponHandX, prevWeaponHandY, prevWeaponTipX, prevWeaponTipY;
    boolean prevWeaponPoseValid;
    /** Remaining seconds before the release-triggered weapon skill is ready. */
    public float abilityT;
    /** Active melee release-skill dash window (enables immediate blade hitbox & hit-stop brake). */
    public float skillDashT;
    /** True when a horizontal ground dash should brake at unguarded outer cliff lips. */
    public boolean skillGroundSafe;
    /** Brief visual burst ring & afterimage timer when casting a Special Skill. */
    public float skillFlashT;
    /** Dedicated cast/recoil stance timer for ranged, thrown, and shockwave Special Skills. */
    public float skillCastT;
    /** Brief poise/flinch resistance during Special Skill startup. */
    public float skillArmorT;
    /** Input buffer so human skill releases during hitstun/mantle/near-ready can still fire. */
    public float queuedSkillT;
    public float queuedSkillDx;
    public float queuedSkillDy;
    /** Alternating brew index for Alchemist Flask (0 = Blaze Acid, 1 = Cryo Frost). */
    public int potionCycle;
    public float moveX;
    public boolean jumpQueued, attackQueued, shieldHeld, crouch;
    public boolean shieldOn;

    // Drawing scratch: a frame redrew a blade, hair and up to two arcs, and each
    // of those allocated a fresh Path/RectF/Paint. At 60 Hz that was ~840
    // objects a second of pure garbage. These are reused instead.
    /**
     * v0.4.0 visual feel rig. Purely cosmetic: the authoritative combat angle,
     * swept-arc hit test and every gameplay number live in their original
     * fields. The rig only supplies a spring-driven angle for DRAWING.
     */
    public CombatFeel feel;
    public CombatFeel.Rig feelRig;
    /** Visual-only joint copies so the kinetic chain can never move a hitbox. */
    private final float[] visX = new float[Ragdoll.N];
    private final float[] visY = new float[Ragdoll.N];
    /** Short cosmetic impact echo; never used for collision or simulation. */
    private final float[] feelEchoX = new float[Ragdoll.N];
    private final float[] feelEchoY = new float[Ragdoll.N];
    private float feelEchoT, feelEchoDuration;

    private final Path scratchPath = new Path();
    private final RectF scratchRect = new RectF();
    private final android.graphics.Paint scratchArc = new android.graphics.Paint(
            android.graphics.Paint.ANTI_ALIAS_FLAG);

    public float hurtT;
    public float flashT;
    public float spawnT = 1f;
    public float anim;
    public float walkPhase;
    public float landSquashT;
    /** Frost-slow timer applied by Ice Staff hits and Blizzard Nova. */
    public float chillT;
    /** Thermal burn DoT timer applied by Pyro Torch and Fire Grimoire bolts. */
    public float burnT;
    /** Caustic residue: non-lethal corrosion plus slower poise recovery. */
    public float acidT;
    public float acidStrength;
    public int acidSource = -1;
    /** Body-attached property reactions; cosmetic except where noted above. */
    public float paintT;
    public int paintColor = 0xFF00F5D4;
    public float voltFxT;
    public float voidFxT;
    public float plasmaFxT;
    public float sootT;
    public float sonicFxT;
    /** Joint nearest the latest material/energy impact, used only to anchor FX. */
    public int propertyHitJoint = Ragdoll.CHEST;
    /** Cooldown after bouncing off an arena shock bumper. */
    public float bumperCd;
    /** Cooldown after getting zapped by a stage Plasma Laser Gate so beams never multi-hit every frame. */
    public float laserZapCd;
    /** Cooldown after brushing a stage Plasma Sawblade so spinning teeth never multi-hit every frame. */
    public float sawHitCd;
    /** Evasion Techniques (Ground Roll, Guard-Cancel Vault, Aerial Air-Dash) & Perfect Dodge Counter. */
    public static final float EVADE_COOLDOWN = 1.25f;
    public static final float EVADE_DUR = 0.24f;
    public float evadeT;
    public float evadeCd;
    public int evadeDir = 1;
    public int evadeKind; // 0 = Phantom Roll, 1 = Guard-Cancel Roll, 2 = Aerial Air-Dash
    public boolean evadeGroundSafe;
    public boolean airEvadeUsed;
    public boolean evadeRewarded;
    public float counterSurgeT;
    public float recentShieldT;
    /** Last hazard touched, so entry effects fire once per contact not per frame. */
    public Object hazardContacted;
    /** Seconds this fighter has been continuously touching its current hazard. */
    public float hazardContactT;
    /** True once the 0.12 s soak entry-stun has fired for the current hazard contact. */
    public boolean hazardEntryStunned;
    /** Defensive Mastery: Perfect Guard -- raising shield within 0.14s of hit negates damage & refunds */
    public static final float JUST_GUARD_WINDOW = 0.14f;
    public float justGuardT;
    public float perfectGuardFlashT;
    private boolean prevShieldOn;
    /** Breaker System: once-per-round Burst that escapes hitstun */
    public boolean burstReady = true;
    public float burstT;
    /** Explicitly granted at match/round/wave start; never refreshed by a respawn. */
    public void grantBurst() {
        burstReady = true;
        burstT = 0f;
    }
    /** Last opposing fighter to land damage; -1 means environmental/self-inflicted. */
    public int lastHitBy = -1;
    public float lastHitT;
    /** Breaker System: diminishing returns on rapid consecutive hits */
    public static final float COMBO_WINDOW = 0.9f;
    public int comboHitsTaken;
    public float comboResetT;
    private static final int GHOST_CAP = 3;
    private final float[] ghostX = new float[GHOST_CAP];
    private final float[] ghostY = new float[GHOST_CAP];
    private final float[] ghostAlpha = new float[GHOST_CAP];
    private float ghostSampleCd;
    /** Bomb Tag hot-potato carrier haste (+18% sprint speed). */
    public boolean bombTagHaste;
    /** Arms Race final-tier Golden Champion Fists (+14% speed + blazing golden knuckle aura). */
    public boolean goldenFists;
    /** Prestige weapon mastery rank (0..3; rank 3 adds a cosmetic gold-star mastery glint). */
    public int masteryRank;
    /** Spell Grimoire elemental cast cycle (0 = Fire, 1 = Frost, 2 = Volt). */
    public int grimoireCycle;
    /** Match modifier multipliers (1.0 under Standard rules). */
    public float reachScale = 1f;
    public float speedScale = 1f;
    public float jumpScale = 1f;
    private static final int SCARF_NODES = 5;
    private final float[] scarfX = new float[SCARF_NODES];
    private final float[] scarfY = new float[SCARF_NODES];
    private final float[] scarfPx = new float[SCARF_NODES];
    private final float[] scarfPy = new float[SCARF_NODES];
    private boolean scarfInit;

    public boolean dead;
    /** True while the physics body, not the arcade pose, is in charge. */
    public boolean ragdolled() {
        return dead || down;
    }

    /**
     * Create the simulated body on demand. A standing fighter grows one on its
     * first update, but a hit can land before that tick - without this the
     * fighter would be flagged down with no body to flop and never recover.
     */
    void ensureBody() {
        if (body == null) {
            body = new Ragdoll(this);
        }
    }

    /** Max distance between a joint and the pose it is meant to hold (px). */
    float poseError() {
        if (body == null) {
            return -1f;
        }
        float worst = 0f;
        for (int i = 0; i < Ragdoll.N; i++) {
            worst = Math.max(worst, Math.abs(body.x[i] - poseX[i]) + Math.abs(body.y[i] - poseY[i]));
        }
        return worst;
    }

    public float deadT;
    /**
     * The jointed body. It exists for the whole life of the fighter: while
     * standing, muscle pulls it onto the animated pose; when limp, hit or dead,
     * physics takes over. This is what makes every hit flop instead of only KOs.
     */
    public Ragdoll body;
    /** 0..1 floppiness, spiked by hits and decaying back to 0. */
    public float limp;
    /** Knocked down but alive: a ragdoll drives the body until it recovers. */
    public boolean down;
    public float downT;
    /** Set for one frame when a hit should knock this fighter down. */
    public boolean justDown;
    /** Short grace period after standing up so the fighter is not re-launched. */
    public float iframes;
    /**
     * Remaining seconds in which an external velocity (knockback or a
     * release-skill dash) outranks the walk controller's braking.
     */
    public float impulseT;
    /**
     * Remaining seconds of an in-progress magazine reload. While this is above
     * zero the equipped ranged weapon cannot fire, but it is never taken away.
     */
    public float reloadT;
    /** Poise: accumulates with hits; at POISE_MAX the fighter goes down. */
    public float poise;
    public float poiseT;
    /** One-shot: set by kill(), consumed by Game to spawn the ragdoll. */
    public boolean justDied;
    /** Head lag on hits: a small spring that makes the neck look jointed. */
    public float wobX, wobY;
    private final float[] poseX = new float[Ragdoll.N];
    private final float[] poseY = new float[Ragdoll.N];
    private float wobVx, wobVy;

    public int color = 0xFF48E879;
    public int accent = 0xFFFF4D6D;
    public int hair;
    /** Cosmetic character identity; independent of the existing wardrobe and gameplay. */
    public int character = CharacterMotion.CLASSIC;
    private final CharacterMotion.Rig characterRig = new CharacterMotion.Rig();
    /** Back-gear / wings style: 0 Scarf, 1 Cape, 2 Angel, 3 Demon, 4 Jetpack, 5 Katana, 6 Raijin, 7 None. */
    public int backGear;

    /** Advance a menu showcase without advancing the gameplay simulation. */
    void updateCharacterPreview(float dt) {
        characterRig.update(this, dt);
    }
    /** Cooldown after stepping through a stage portal pair so fighters never ping-pong infinitely. */
    public float portalCd;

    public float score;

    private float prevBottom, prevTop;
    private float coyote;
    private float jumpBufferT;
    private float jumpCutT;
    private boolean jumpInputTracked;
    private boolean jumpInputHeld;
    /** Set only for the simulation step in which a queued/ buffered jump launches. */
    public boolean jumpedThisFrame;

    public Fighter(int id, String name, float x, float y, boolean cpu) {
        this.id = id;
        this.team = id;
        this.name = name;
        this.x = x;
        this.y = y;
        this.cpu = cpu;
        this.accent = id == 0 ? 0xFF4D9BFF : (id == 2 ? 0xFF51E5FF : 0xFFFF4D6D);
    }

    public boolean alive() {
        return !dead;
    }

    public float handX() {
        return body != null ? body.x[Ragdoll.HAND_R]
                : x + (float) Math.cos(weaponAngle) * 20f;
    }

    public float handY() {
        return body != null ? body.y[Ragdoll.HAND_R]
                : y - 6f + (float) Math.sin(weaponAngle) * 20f;
    }

    public void giveWeapon(int w) {
        weapon = w;
        ammo = Weapons.DEFS[w].ammo;
        cooldown = 0.15f;
        abilityT = Math.max(abilityT, 0.35f);
        reloadT = 0f;
    }

    /** True when a ranged weapon's magazine is empty and cannot fire yet. */
    public boolean outOfAmmo() {
        return Weapons.DEFS[weapon].type != Weapons.MELEE && ammo == 0;
    }

    public float weaponReach() {
        if (Weapons.DEFS[weapon].type != Weapons.MELEE) {
            return 0f;
        }
        // The fist's reach is already mostly represented by the animated arm;
        // using its catalogue reach as an extra blade length made invisible hits.
        float base = weapon == Weapons.FIST ? 6f
                : (weapon == Weapons.GAUNTLETS ? 12f
                : (weapon == Weapons.TITAN_GAUNTLET ? 16f
                : (weapon == Weapons.HOVER_BOOTS ? 22f : Weapons.DEFS[weapon].reach)));
        return base * reachScale;
    }

    /** Weapon follows the forearm when an impact has pushed the body off-pose. */
    public float currentWeaponAngle() {
        if (body == null || (!dead && !down && limp < 0.25f)) {
            return weaponAngle;
        }
        float dx = body.x[Ragdoll.HAND_R] - body.x[Ragdoll.ELBOW_R];
        float dy = body.y[Ragdoll.HAND_R] - body.y[Ragdoll.ELBOW_R];
        if (dx * dx + dy * dy < 4f) {
            return weaponAngle;
        }
        return (float) Math.atan2(dy, dx);
    }

    /** Keep one frame of the drawn blade so combat can test its swept arc. */
    private void captureWeaponPose() {
        prevWeaponPoseValid = body != null;
        if (!prevWeaponPoseValid) {
            return;
        }
        prevWeaponHandX = body.x[Ragdoll.HAND_R];
        prevWeaponHandY = body.y[Ragdoll.HAND_R];
        float angle = currentWeaponAngle();
        prevWeaponTipX = prevWeaponHandX + (float) Math.cos(angle) * weaponReach();
        prevWeaponTipY = prevWeaponHandY + (float) Math.sin(angle) * weaponReach();
    }

    /**
     * v0.4.0 DRAW-ONLY blade angle. Combat never calls this: meleeActive(),
     * sweptWeaponContactDistance(), blade clashes and projectile spawns all
     * keep using currentWeaponAngle(). Inside the authoritative hit window the
     * rig is forced back to that exact angle, so the drawn blade always sweeps
     * the same world region that the hit test uses.
     */
    /**
     * Advances the cosmetic weapon-mechanism state one frame: the bow's draw,
     * the pistol's slide and the crossbow's string.
     *
     * Everything here is display state. The frame a shot leaves on, its speed,
     * its damage and its hitbox are decided elsewhere and never read these
     * values; the only input is the same `firedThisSwing` flag the game sets
     * when it spawns the projectile.
     */
    private void updateWeaponVisual(float dt) {
        updateFlailHead(dt);
        updateYoyo(dt);
        if (bowReleaseT < 90f) {
            bowReleaseT += dt;
        }
        if (shotT < 90f) {
            shotT += dt;
        }
        // A ranged weapon fires on the first frame of its swing, so that is
        // where every mechanism cycle starts. `firedThisSwing` stays true for
        // the rest of the swing, so the 0.25 s guard stops the cycle restarting
        // on every later frame.
        if (attacking && firedThisSwing && shotT > 0.25f) {
            shotT = 0f;
            if (weapon == Weapons.BOW) {
                bowReleaseT = 0f;
            }
        }
        if (weapon != Weapons.BOW) {
            bowDraw = 0f;
            return;
        }
        // The bow loads during the recovery window instead of the wind-up: the
        // archer re-nocks and hauls the string back after each shot and it sits
        // at full draw -- visibly loaded -- until the next arrow is loosed.
        float target;
        if (outOfAmmo()) {
            target = 0f;                       // empty quiver: string at rest
        } else {
            float cdMax = Math.max(0.18f, Weapons.DEFS[weapon].cooldown);
            float sinceShot = Math.max(0f, Math.min(1f, cooldown / cdMax));
            target = 1f - smoothstep(0.06f, 0.62f, sinceShot);
        }
        // Pulling is deliberate, releasing is a snap.
        float rate = target > bowDraw ? 8.5f : 40f;
        bowDraw += (target - bowDraw) * Math.min(1f, dt * rate);
        if (bowDraw < 0.004f) {
            bowDraw = 0f;
        }
    }

    /**
     * Advances the yoyo: how far the disc is out on its string, how fast it is
     * spinning, and the around-the-world loop the special skill runs.
     *
     * A yoyo is the one weapon whose whole identity is a repeating physical
     * cycle, so it gets one: the disc sleeps at the end of a slack string while
     * idle, is thrown to full reach on a swing, and on the skill it runs a full
     * loop around the hand, string staying taut the whole way round.
     */
    private void updateYoyo(float dt) {
        if (weapon != Weapons.YOYO) {
            yoyoOut = 0f;
            yoyoSpin = 0f;
            yoyoLoopT = 99f;
            return;
        }
        // The cast stance holds its pose for 0.24 s, which is the honest signal
        // that the special has been fired -- unlike abilityT, which is just the
        // cooldown and is already non-zero the moment the weapon is picked up.
        if (skillCastT > 0.2f && yoyoLoopT > 90f) {
            yoyoLoopT = 0f;
        }
        if (yoyoLoopT < 90f) {
            yoyoLoopT += dt;
            if (yoyoLoopT > 0.62f) {
                yoyoLoopT = 99f;
            }
        }
        // The disc stays out for the whole around-the-world loop; otherwise it
        // only reaches full extension while the weapon is actually swinging.
        float target = (attacking || yoyoLoopT < 90f) ? 1f : 0.16f;
        // Throwing out is fast, reeling back in is slower: a yoyo falls faster
        // than it climbs the string.
        float rate = target > yoyoOut ? 14f : 6.5f;
        yoyoOut += (target - yoyoOut) * Math.min(1f, dt * rate);
        yoyoOut = Math.max(0f, Math.min(1f, yoyoOut));

        // Spin rate is the real tell: a sleeping yoyo barely turns, a thrown one
        // blurs. Around the world is fastest.
        float spinRate = 26f + 150f * yoyoOut + (yoyoLoopT > 90f ? 0f : 260f);
        yoyoSpin += dt * spinRate;
        if (yoyoSpin > 6.2831855f) {
            yoyoSpin -= 6.2831855f;
        }
    }

    /**
     * Simulates the flail head hanging off the end of its chain.
     *
     * A chained weight has no choice but to lag: it swings out behind the haft
     * as the haft comes round and keeps going after the haft stops. That lag is
     * the entire visual identity of a flail, so it is simulated as a damped
     * spring chasing the negative of the haft's own angular velocity, plus a
     * gravity bias so a flail at rest hangs instead of sticking straight out.
     */
    private void updateFlailHead(float dt) {
        float a = visualAngle();
        if (!flailAngleValid || weapon != Weapons.FLAIL) {
            flailPrevAngle = a;
            flailAngleValid = true;
            flailLagVel = 0f;
            flailLag = 0f;
            return;
        }
        float omega = dt > 0.0001f ? wrapAngle(a - flailPrevAngle) / dt : 0f;
        flailPrevAngle = a;
        // Where the head wants to be: dragged behind the haft's rotation, and
        // pulled down by gravity when the haft is still.
        float target = -Math.max(-30f, Math.min(30f, omega)) * 0.075f;
        // gravity: at rest the head hangs below the horizontal, but not so far
        // that it dangles through the floor of the platform the fighter is on
        target += 0.30f;
        target = Math.max(-1.25f, Math.min(1.25f, target));
        // Damped spring. Stiff enough to follow a fast swing, soft enough to
        // overshoot when the swing stops dead.
        flailLagVel += (target - flailLag) * 120f * dt;
        flailLagVel *= (float) Math.exp(-5.5f * dt);
        flailLag += flailLagVel * dt;
        flailLag = Math.max(-1.45f, Math.min(1.45f, flailLag));
    }

    /** Shortest signed difference between two angles, so a wrap is not a spin. */
    private static float wrapAngle(float d) {
        while (d > (float) Math.PI) d -= (float) (Math.PI * 2f);
        while (d < -(float) Math.PI) d += (float) (Math.PI * 2f);
        return d;
    }

    /**
     * Cosmetic limb flex: 0..1 is the bend of a loaded bow. Negative values are
     * the limbs whipping forward past rest right after the string is loosed, so
     * the shot has a visible release rather than the bow simply going slack.
     */
    public float bowLimbFlex() {
        if (bowReleaseT > 0.4f) {
            return bowDraw;
        }
        float t = Math.max(0f, bowReleaseT);
        // The string is gone the instant the arrow is: the draw collapses, and
        // what is left is the limbs whipping forward past brace and ringing
        // back to rest. Negative means "unloaded past the braced shape".
        float slack = bowDraw * (float) Math.exp(-t * 26f);
        float ring = -(float) Math.exp(-t * 9f) * (float) Math.sin(t * 42f) * 0.62f;
        return slack + ring;
    }

    /**
     * How much a spell implement is still flaring from its last cast, 1 -> 0.
     *
     * Read straight off the skill-flash timer the game already keeps, so a cast
     * makes the crystal in the fighter's hand burst and throw a shock ring
     * instead of the special going off with the weapon sitting inert. There is
     * no state of its own and nothing outside drawing reads it.
     */
    public float castFlare() {
        if (skillFlashT <= 0f) {
            return 0f;
        }
        return Math.min(1f, skillFlashT / 0.30f);
    }

    /**
     * Cosmetic recoil, 1 at the instant of the shot easing back to 0. Blowback
     * is violent and brief and the return to battery is slower, which is what
     * makes a slide read as slamming back rather than sliding gently.
     */
    public float weaponKick() {
        if (shotT > 0.30f) {
            return 0f;
        }
        float t = Math.max(0f, shotT);
        float blowback = (float) Math.exp(-t * 26f);
        float battery = 0.30f * (float) Math.exp(-t * 11f);
        return Math.min(1f, blowback + battery);
    }

    /**
     * Crossbow string span: 1 when a bolt is nocked and the string is drawn
     * back, 0 when the string is sitting forward at rest.
     *
     * The string springs forward on the shot and is hauled back again as the
     * magazine refills, so the mechanism shows the reload instead of the
     * crossbow waiting to fire with no visible change at all.
     */
    public float crossbowSpan() {
        float fired = 1f - smoothstep(0f, 0.16f, shotT);
        if (outOfAmmo()) {
            float rt = Math.max(0.1f, Weapons.reloadTime(weapon));
            float p = 1f - Math.max(0f, Math.min(1f, reloadT / rt));
            // The archer re-cocks late in the reload, not on its first frame.
            return smoothstep(0.2f, 0.9f, p);
        }
        return 1f - fired * 0.75f;
    }

    public float visualAngle() {
        if (feel == null || feelRig == null || !feel.realism || dead || down
                || visualContactActive()) {
            return currentWeaponAngle();
        }
        return feelRig.visualAngle;
    }

    /** Attacks and active parries must render the exact collision segment. */
    private boolean visualContactActive() {
        return meleeActive() || activeBladeParry();
    }

    public float visualTipX() {
        float angle = visualAngle(), bend = bladeBend();
        return handX() + (float) Math.cos(angle) * weaponReach()
                - (float) Math.sin(angle) * bend;
    }

    public float visualTipY() {
        float angle = visualAngle(), bend = bladeBend();
        return handY() + (float) Math.sin(angle) * weaponReach()
                + (float) Math.cos(angle) * bend;
    }

    private float bladeBend() {
        if (feel == null || feelRig == null || !feel.realism || visualContactActive()
                || !CombatFeel.isBlade(weapon) || isFistStyle() || dead || down) return 0f;
        return feelRig.flex * Math.min(8f, weaponReach() * 0.18f);
    }

    /** Snapshot used only for a translucent impact echo, not a hitbox. */
    public void captureFeelEcho(float seconds) {
        if (body == null || seconds <= 0f) return;
        System.arraycopy(body.x, 0, feelEchoX, 0, Ragdoll.N);
        System.arraycopy(body.y, 0, feelEchoY, 0, Ragdoll.N);
        feelEchoDuration = feelEchoT = seconds;
    }

    public void updateFeelEcho(float dt) {
        feelEchoT = Math.max(0f, feelEchoT - dt);
    }

    /**
     * Advances the cosmetic spring rig. impactHold briefly holds the spring
     * and a translucent echo, not the authoritative fighter pose: simulation
     * clocks, timers and hit windows remain untouched.
     */
    private void updateFeel(float dt, Maps.Arena arena) {
        if (feel == null || feelRig == null) return;
        float progress = attacking && attackDur > 0f ? 1f - attackT / attackDur : 1f;
        boolean held = feel.impactHold > 0f;
        feelRig.update(held ? 0f : dt, weapon, currentWeaponAngle(), attacking, progress,
                visualContactActive(), onGround, shieldOn, vx, dead, feel.realism);
        // G11: arena platforms are axis-aligned rectangles (no slope geometry).
        // Capture the actual supporting top/ledge for the DRAW-ONLY feet.
        feelRig.hasSupport = false;
        if (feel.realism && onGround && attacking && arena != null) {
            float feet = y + FEET;
            float best = 8f;
            for (int i = 0; i < arena.platforms.size(); i++) {
                RectF r = arena.platforms.get(i).r;
                float dy = Math.abs(r.top - feet);
                if (x + HALF_W > r.left && x - HALF_W < r.right && dy < best) {
                    best = dy;
                    feelRig.hasSupport = true;
                    feelRig.supportLeft = r.left;
                    feelRig.supportRight = r.right;
                    feelRig.supportTop = r.top;
                }
            }
        }
        // G12: a very fast swing compresses the air at the tip.
        if (feel.realism && !dead && Weapons.DEFS[weapon].type == Weapons.MELEE
                && feelRig.tipSpeed > 8.5f) {
            float a = Math.min(1f, (feelRig.tipSpeed - 8.5f) / 14f);
            float va = visualAngle();
            feel.streakA = Math.max(feel.streakA, a);
            feel.streakX = handX() + (float) Math.cos(va) * weaponReach();
            feel.streakY = handY() + (float) Math.sin(va) * weaponReach();
            feel.streakDx = -(float) Math.sin(va);
            feel.streakDy = (float) Math.cos(va);
        }
    }

    /**
     * G1/G3/G6/G8/G13: phase-lagged kinetic chain as VISUAL joint copies.
     * body.x/body.y are the simulation joints and are never written here, so
     * no hitbox, scarf anchor or ragdoll constraint can move.
     */
    private float[] visualJointsX(float[] src) {
        System.arraycopy(src, 0, visX, 0, Ragdoll.N);
        if (feel == null || feelRig == null || !feel.realism || dead || down) {
            return visX;
        }
        CombatFeel.Rig r = feelRig;
        float heatLean = id == 0 ? Math.max(0f, feel.heat - 50f) * 0.024f : 0f;
        float mass = CombatFeel.massOf(weapon);
        // Equal-and-opposite body recoil, scaled down in the air. This is
        // applied to the drawn torso, never to the fighter's velocity.
        float recoil = attacking ? -(r.springOffset + r.arcOffset) * mass * 3.5f : 0f;
        float authority = onGround ? 1f : 0.65f;
        float lean = (r.hip * 5f + r.torso * 4f + heatLean + recoil) * facing * authority;
        float reaction = r.reactionT / 0.24f * r.reactionStrength;
        float variation = (r.reactionVariant & 1) == 0 ? 1f : -1f;
        visX[Ragdoll.HIPS] += lean * 0.45f + r.reactionX * reaction;
        visX[Ragdoll.CHEST] += lean + r.reactionX * reaction * 2f;
        visX[Ragdoll.HEAD] += lean * 1.15f + r.reactionX * reaction * (3f + variation);
        visX[Ragdoll.ELBOW_R] += r.shoulder * 3.2f * facing + variation * reaction;
        visX[Ragdoll.ELBOW_L] -= r.torso * 2.4f * facing;
        // Hands are always the physical hands: active blade/parry segments,
        // off-hand hits and sampled trail therefore share the rendered origin.
        if (!visualContactActive()) {
            float step = r.plant * (1.4f + mass * 0.8f) * facing;
            visX[Ragdoll.FOOT_L] -= step;
            visX[Ragdoll.FOOT_R] += step;
            if (r.hasSupport && r.plant > 0f) {
                visX[Ragdoll.FOOT_L] = Math.max(r.supportLeft + 1f,
                        Math.min(r.supportRight - 1f, visX[Ragdoll.FOOT_L]));
                visX[Ragdoll.FOOT_R] = Math.max(r.supportLeft + 1f,
                        Math.min(r.supportRight - 1f, visX[Ragdoll.FOOT_R]));
            }
        }
        return visX;
    }

    private float[] visualJointsY(float[] src) {
        System.arraycopy(src, 0, visY, 0, Ragdoll.N);
        if (feel == null || feelRig == null || !feel.realism || dead || down) {
            return visY;
        }
        CombatFeel.Rig r = feelRig;
        float exertion = r.fatigue + (id == 0 ? feel.lastStand * 0.65f : 0f);
        float breath = (float) Math.sin(anim * 3.6f) * exertion * 1.1f;
        float droop = r.fatigue * 3.2f + breath;
        float reaction = r.reactionT / 0.24f * r.reactionStrength;
        float variant = (r.reactionVariant & 2) == 0 ? 1f : -1f;
        visY[Ragdoll.HEAD] += droop + r.reactionY * reaction * 3f + variant * reaction;
        visY[Ragdoll.CHEST] += droop * 0.6f + r.guard * 0.8f + r.reactionY * reaction;
        visY[Ragdoll.ELBOW_R] += r.shoulder * 2.2f + r.elbow * 1.5f;
        visY[Ragdoll.ELBOW_L] -= r.guard * 2f;
        if (attacking && landSquashT > 0f) {
            float compress = Math.min(1.5f, landSquashT * 7f);
            visY[Ragdoll.KNEE_L] += compress;
            visY[Ragdoll.KNEE_R] += compress;
            visY[Ragdoll.CHEST] += compress * 0.5f;
        }
        if (!visualContactActive() && r.hasSupport) {
            // Ground feet on the flat platform, not above the ledge.
            float plant = Math.min(1f, r.plant);
            visY[Ragdoll.FOOT_L] += (r.supportTop - 1f - visY[Ragdoll.FOOT_L]) * plant;
            visY[Ragdoll.FOOT_R] += (r.supportTop - 1f - visY[Ragdoll.FOOT_R]) * plant;
        }
        if (limp < 0.25f) {
            solveVisualElbow(Ragdoll.ELBOW_L, Ragdoll.HAND_L, -r.torso);
            solveVisualElbow(Ragdoll.ELBOW_R, Ragdoll.HAND_R, r.shoulder);
        }
        return visY;
    }

    /** Two-bone draw-only IK; the physical hand remains at the contact origin. */
    private void solveVisualElbow(int elbow, int hand, float lead) {
        float sx = visX[Ragdoll.CHEST], sy = visY[Ragdoll.CHEST];
        float dx = visX[hand] - sx, dy = visY[hand] - sy;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        if (dist < 0.5f) return;
        float half = Math.min(11.2f, dist * 0.5f);
        float bend = (float) Math.sqrt(Math.max(0f, 11.2f * 11.2f - half * half)) * 0.68f;
        float nx = -dy / dist, ny = dx / dist;
        if (ny < 0f) { nx = -nx; ny = -ny; }
        visX[elbow] = sx + dx * 0.5f + nx * bend + lead * 2.2f * facing;
        visY[elbow] = sy + dy * 0.5f + ny * bend + lead * 1.2f;
    }

    /** Track the human jump gesture separately from its one-shot jump press. */
    public void setJumpInputHeld(boolean held) {
        jumpInputTracked = true;
        jumpInputHeld = held;
    }

    /** Queue input for this frame (called by human controls or CPU). */
    public void input(float mx, float ax, float ay, boolean jump, boolean atk, boolean shield) {
        this.moveX = mx;
        this.aimX = ax;
        this.aimY = ay;
        this.shieldHeld = shield;
        if (jump) {
            this.jumpQueued = true;
        }
        if (atk) {
            this.attackQueued = true;
        }
    }

    public void jump() {
        if (onGround || coyote > 0f) {
            // 728 px/s against 1500 px/s^2 measures about 171 px of full-jump
            // height at 60 Hz; stronger falling gravity makes landings less floaty.
            vy = -JUMP_LAUNCH_SPEED * jumpScale;
            onGround = false;
            crouch = false;
            coyote = 0f;
            jumpBufferT = 0f;
            jumpCutT = jumpInputTracked ? JUMP_CUT_WINDOW : 0f;
            jumpedThisFrame = true;
        }
    }

    /** Launch from an arena jump pad without allowing a short-hop release to cancel the boost. */
    public void launchFromJumpPad(float launchSpeed) {
        vy = -Math.abs(launchSpeed) * jumpScale;
        onGround = false;
        jumpBufferT = 0f;
        jumpCutT = 0f;
    }

    /** External knockback/launches supersede the player's jump-height control. */
    public void cancelJumpCut() {
        jumpCutT = 0f;
    }

    /** Cancel a buffered jump when controls are globally released (pause, menu or round end). */
    public void clearQueuedJump() {
        jumpQueued = false;
        jumpBufferT = 0f;
    }

    /** Orient the fighter horizontally (+1 right, -1 left) with matching aim/pose. */
    public void faceDirection(int dir) {
        facing = dir < 0 ? -1 : 1;
        aimX = facing;
        aimY = 0f;
        weaponAngle = facing >= 0 ? 0f : (float) Math.PI;
    }

    public float damage(float amount, float kx, float ky, boolean ignoreShield) {
        return damage(amount, kx, ky, ignoreShield, 1f);
    }

    public float damage(float amount, float kx, float ky, boolean ignoreShield, float poiseScale) {
        if (dead || iframes > 0f) {
            return 0f;
        }
        float dmg = amount * damageScale;
        if (damageScale < 1f) {
            // Decouple poise from damage armor: IMPOSSIBLE CPU still falls over,
            // it just needs ~1.6x hits rather than ~2.8x (see BUG-HUNT 1.2).
            poiseScale *= 0.60f + 0.40f * damageScale;
        }
        // A downed fighter is already on the floor and cannot block, so a
        // knockdown must not be an automatic kill: halve the damage taken while
        // the body is still recovering.
        if (down) {
            dmg *= 0.5f;
        }
        if (!ignoreShield && shieldOn && shield > 0) {
            boolean isPerfect = justGuardT > 0.002f;
            if (isPerfect) {
                // Perfect Guard still costs shield so 6-hit probe stays stable, but grants counter window
                shield -= dmg * SHIELD_PER_DAMAGE;
                dmg *= 0.06f;
                shieldDelay = SHIELD_REGEN_DELAY;
                shieldHitT = 0.22f;
                if (shield <= 0) {
                    shield = 0;
                    shieldOn = false;
                    shieldBroken = true;
                    stun(0.45f);
                    perfectGuardFlashT = 0.22f;
                    justGuardT = 0f;
                    return dmg;
                }
                perfectGuardFlashT = 0.32f;
                justGuardT = 0f;
                if (abilityT > 0.28f) abilityT = Math.max(0f, abilityT - 0.70f);
                else abilityT = 0f;
                hurtT = 0f;
                counterSurgeT = 0.60f;
                recentShieldT = 0.40f;
                poise = Math.max(0f, poise - 9f);
                comboHitsTaken = 0;
                comboResetT = 0f;
                vx += kx * 0.06f;
                vy += Math.max(0f, ky * 0.04f);
                impulseT = Math.max(impulseT, 0.09f);
                if (body != null) body.kick(kx * 0.20f, ky * 0.10f);
                // still take tiny chip like normal block, but grant perfect benefits
                if (kooutMode) {
                    kooutDamage = Math.min(999f, kooutDamage + dmg * 1.4f);
                } else {
                    health -= dmg;
                    if (!kooutMode && health <= 0f) { health = 0f; kill(kx * 0.4f); }
                }
                // nudge attacker will be handled in Game's perfect visual (push back)
                return dmg;
            }
            shield -= dmg * SHIELD_PER_DAMAGE;
            dmg *= 0.06f;
            shieldDelay = SHIELD_REGEN_DELAY;
            shieldHitT = 0.24f;
            if (shield <= 0) {
                shield = 0;
                shieldOn = false;
                shieldBroken = true;
                // A guard break staggers, but it is no longer a death sentence:
                // at 0.7 s the shield broke and you ate the follow-up for free.
                stun(0.45f);
            } else {
                // Shield held firm: keep shieldOn active (no hurtT lockout!) and
                // brace against knockback so rapid gunfire cannot bypass the shield.
                if (kooutMode) {
                    kooutDamage = Math.min(999f, kooutDamage + dmg * 1.4f);
                } else {
                    health -= dmg;
                }
                jumpBufferT = 0f;
                jumpCutT = 0f;
                vx += kx * 0.22f;
                vy += Math.max(0f, ky * 0.10f);
                wobX -= kx * 0.003f;
                impulseT = Math.max(impulseT, 0.10f);
                limp = Math.min(0.16f, limp + 0.06f);
                if (body != null) {
                    body.kick(kx * 0.25f, 0f);
                }
                if (!kooutMode && health <= 0f) {
                    health = 0f;
                    kill(kx * 0.4f);
                }
                return dmg;
            }
        }
        mantleT = 0f;
        mantlePlatform = null;
        // Start after 2 hits so 4x jab still breaks poise (probe) and bomb cluster isn't over-nerfed.
        float dmgForPoise = dmg;
        if (!down && comboResetT > 0.001f && comboHitsTaken >= 2) {
            float dmgScaleCombo = Math.max(0.60f, 1f - (comboHitsTaken - 1) * 0.07f);
            dmg *= dmgScaleCombo;
        }
        comboHitsTaken = Math.min(8, comboHitsTaken + 1);
        comboResetT = COMBO_WINDOW;
        boolean armored = skillArmorT > 0f && !kooutMode;
        if (armored) {
            kx *= 0.55f;
            ky *= 0.55f;
            poiseScale *= 0.50f;
        }
        if (kooutMode) {
            float pct = kooutDamage + dmg * 0.6f;
            float kbScale = Math.min(4.4f, 1.0f + pct * 0.0115f
                    + (pct > 120f ? (pct - 120f) * 0.0055f : 0f));
            kx *= kbScale;
            ky = ky * (ky < 0f ? Math.min(2.6f, 0.85f + kbScale * 0.42f) : kbScale)
                    - Math.min(210f, 38f * (kbScale - 1f));
            kooutDamage = Math.min(999f, kooutDamage + dmg * 1.35f);
            health = maxHealth;
        } else {
            health -= dmg;
        }
        jumpBufferT = 0f;
        jumpCutT = 0f;
        vx += kx;
        vy += ky;
        // the head lags behind the body on impact, opposite to the knockback
        wobX -= kx * 0.010f;
        wobY -= ky * 0.010f;
        // max, not assignment: a guard break stuns for longer and this line used
        // to flatten that back to the ordinary hit-stun of 0.22 s, so the
        // intended punisher for a shattered shield never actually happened.
        hurtT = Math.max(hurtT, armored ? 0.10f : 0.22f);
        // Let the knockback carry for a moment instead of being cancelled by
        // the movement controller on the very next frame.
        impulseT = Math.max(impulseT, 0.20f);
        flashT = 0.16f;

        // every hit knocks the body out of its pose for a moment
        limp = Math.min(1f, limp + 0.55f + dmg * 0.02f);
        if (body != null) {
            body.kick(kx * 1.2f, ky * 1.2f);
        }

        // Poise: heavy weapons put you on the floor at once, light ones after a
        // couple of clean hits. Already-down fighters just take the damage.
        // Use pre-scaling damage for poise so 4x jab still breaks (probe stability).
        if (!down) {
            poise += dmgForPoise * (1f + Math.abs(kx) / 500f) * poiseScale;
            poiseT = POISE_HOLD;
            if (poise >= POISE_MAX) {
                poise = 0f;
                knockDown(kx, ky);
            }
        }

        if (!kooutMode && health <= 0f) {
            health = 0f;
            kill(kx * 0.6f);
        }
        return dmg;
    }

    /** Go limp: the live body is handed to the ragdoll, then recovers by itself. */
    public void knockDown(float kx, float ky) {
        if (dead || down) {
            return;
        }
        down = true;
        downT = 0f;
        justDown = true;
        limp = 1f;
        attacking = false;
        attackQueued = false;
        jumpQueued = false;
        jumpBufferT = 0f;
        jumpCutT = 0f;
        swingBoost = 0f;
        skillDashT = 0f;
        skillGroundSafe = false;
        skillArmorT = 0f;
        queuedSkillT = 0f;
        shieldOn = false;
        shieldHeld = false;
        moveX = 0f;
        vx = kx * 0.35f;
        vy = Math.min(ky, -120f);
        ensureBody(); // a fighter hit before its first tick still needs a body
    }

    /** Stand back up at a spot chosen by the caller. */
    public void recoverAt(float nx, float ny) {
        down = false;
        downT = 0f;
        x = nx;
        y = ny;
        vx = 0f;
        vy = 0f;
        onGround = true;
        health = Math.max(1f, health);
        hurtT = 0.12f;
        iframes = 0.6f;
        poise = 0f;
        poiseT = 0f;
        attacking = false;
        attackQueued = false;
        jumpQueued = false;
        jumpBufferT = 0f;
        jumpCutT = 0f;
        limp = 0f;
        poseNow();
        if (body != null) {
            body.teleport(poseX, poseY);
        }
    }

    public void stun(float t) {
        hurtT = Math.max(hurtT, t);
    }

    /** Anchor a material reaction to the body part nearest the actual impact. */
    public void markPropertyHit(float hitX, float hitY) {
        if (body == null) {
            propertyHitJoint = Ragdoll.CHEST;
            return;
        }
        int bestJoint = Ragdoll.CHEST;
        float best = Float.MAX_VALUE;
        for (int i = 0; i < Ragdoll.N; i++) {
            float dx = body.x[i] - hitX;
            float dy = body.y[i] - hitY;
            float d2 = dx * dx + dy * dy;
            if (d2 < best) {
                best = d2;
                bestJoint = i;
            }
        }
        propertyHitJoint = bestJoint;
    }

    public void applyAcid(float duration, int sourceId, float hitX, float hitY) {
        markPropertyHit(hitX, hitY);
        acidStrength = acidT > 0f ? Math.min(1.75f, acidStrength + 0.35f) : 1f;
        acidT = Math.max(acidT, duration);
        acidSource = sourceId;
    }

    public void applyPaint(float duration, int tint, float hitX, float hitY) {
        markPropertyHit(hitX, hitY);
        paintT = Math.max(paintT, duration);
        paintColor = tint;
    }

    /** Vitality Elixir and round reset remove both gameplay and attached residue. */
    public void clearWeaponProperties() {
        chillT = 0f;
        burnT = 0f;
        acidT = 0f;
        acidStrength = 0f;
        acidSource = -1;
        paintT = 0f;
        voltFxT = 0f;
        voidFxT = 0f;
        plasmaFxT = 0f;
        sootT = 0f;
        sonicFxT = 0f;
    }

    /** Breaker burst: once-per-round escape from hitstun. */
    public boolean tryBurst(Fighter attacker) {
        if (!burstReady || hurtT <= 0.03f || dead || down) return false;
        burstReady = false;
        burstT = 0.42f;
        iframes = 0.50f;
        hurtT = 0f;
        flashT = 0f;
        limp = Math.min(limp, 0.20f);
        poise = Math.max(0f, poise - 10f);
        comboHitsTaken = 0;
        comboResetT = 0f;
        perfectGuardFlashT = 0.26f;
        float dir = (attacker != null && !attacker.dead && Math.abs(x - attacker.x) >= 4f)
                ? (x < attacker.x ? -1f : 1f)
                : (facing >= 0 ? -1f : 1f);
        vx = dir * 310f;
        vy = -95f;
        impulseT = 0.36f;
        if (attacker != null && !attacker.dead && !attacker.down
                && attacker.iframes <= 0f && attacker.spawnT <= 0f) {
            float dx = attacker.x - x;
            float dy = attacker.y - y;
            if (dx * dx + dy * dy <= 190f * 190f) {
                float pushDir = dx >= 0f ? 1f : -1f;
                attacker.vx += pushDir * 200f;
                attacker.vy -= 45f;
                attacker.hurtT = Math.max(attacker.hurtT, 0.20f);
                attacker.stun(0.20f);
                attacker.impulseT = Math.max(attacker.impulseT, 0.18f);
                attacker.flashT = 0.12f;
            }
        }
        return true;
    }

    public void kill(float kx) {
        if (dead) {
            return;
        }
        dead = true;
        // A fresh death has no rival attribution. Game.recordCombatHit() sets
        // it again when this kill came from an opponent's damage, which happens
        // after Fighter.damage() returns.
        lastHitBy = -1;
        lastHitT = 0f;
        health = 0f;
        jumpQueued = false;
        jumpBufferT = 0f;
        jumpCutT = 0f;
        attacking = false;
        skillDashT = 0f;
        skillArmorT = 0f;
        skillGroundSafe = false;
        queuedSkillT = 0f;
        evadeT = 0f;
        evadeGroundSafe = false;
        counterSurgeT = 0f;
        down = false; // no recovery once dead; the body is now a corpse
        limp = 1f;
        vy = -280f;
        vx = kx + facing * -90f;
        justDied = true;
        ensureBody();
    }

    public void startAttack() {
        Weapons.Def d = Weapons.DEFS[weapon];
        attacking = true;
        swingSerial++;
        if (swingSerial == 0) swingSerial = 1;
        if (feel != null) {
            feel.onSwingStart(id, weapon, x, y, cpu);
        }
        firedThisSwing = false;
        punchHand = 1 - punchHand;
        // A swing must be readable. The old 0.18 s floor made the fastest
        // weapons land their hit window three frames after the input, which is
        // why close combat felt instant and unreactable.
        float cadenceScale = (chillT > 0f ? 1.34f : 1f) / Math.max(0.5f, speedScale);
        attackDur = Math.max(0.26f, d.cooldown * 0.75f * cadenceScale);
        attackT = attackDur;
        cooldown = d.cooldown * cadenceScale;
        hitThisSwing = false;
        if (swingBoost > 0f) {
            impulseT = Math.max(impulseT, attackDur);
        }

        // A small, weapon-weighted step makes close combat feel committed instead
        // of like a stationary arm animation. Release skills set swingBoost first
        // and supply their own (larger) dash, so they are not double-accelerated.
        if (d.type == Weapons.MELEE && swingBoost <= 0f) {
            float aimLen = (float) Math.sqrt(aimX * aimX + aimY * aimY);
            float dirX = aimLen < 0.2f ? facing : aimX / aimLen;
            float lunge = (weapon == Weapons.SPEAR || weapon == Weapons.TRIDENT) ? 92f
                    : (weapon == Weapons.HOVER_BOOTS ? 98f
                    : (weapon == Weapons.KATANA ? 82f
                    : (weapon == Weapons.SWORD || weapon == Weapons.ENERGY_BLADE
                            || weapon == Weapons.SCYTHE || weapon == Weapons.BATTLE_GUITAR ? 72f
                    : (weapon == Weapons.FIST || weapon == Weapons.GAUNTLETS
                            || weapon == Weapons.BLINK_DAGGER ? 62f
                    : (weapon == Weapons.HAMMER ? 28f : 46f)))));
            if (Math.abs(moveX) < 0.08f) {
                lunge *= 0.35f;
            }
            vx += dirX * lunge;
        }
    }

    public boolean isFistStyle() {
        return weapon == Weapons.FIST || weapon == Weapons.GAUNTLETS
                || weapon == Weapons.HOVER_BOOTS || weapon == Weapons.TITAN_GAUNTLET;
    }

    public boolean meleeActive() {
        if (!attacking || Weapons.DEFS[weapon].type != Weapons.MELEE) {
            return false;
        }
        if (swingBoost > 0f) {
            // Release-skill swings activate from the start of the dash so fast
            // lunges never phase harmlessly through close/mid-range targets.
            return attackT < attackDur * 0.95f && attackT > attackDur * 0.08f;
        }
        return attackT < attackDur * 0.70f && attackT > attackDur * 0.30f;
    }

    /** True while the player is physically whipping a melee weapon with the stick. */
    public boolean whipSwinging() {
        return allowStickWhip && !dead && !down && !shieldOn
                && Weapons.DEFS[weapon].type == Weapons.MELEE && !isFistStyle()
                && (whipSlashT > 0f || Math.abs(bladeAngVel) >= 4.5f);
    }

    /**
     * Continuous environmental hazard damage (lava/water/spikes). Respects a
     * held energy shield for chip mitigation without awarding Perfect Guard
     * parries, and never cancels ledge mantles, injects per-tick combat hitstun,
     * or inflates combo/poise counters.
     */
    public float applyHazardDamage(float dmg) {
        if (dead || spawnT > 0f || iframes > 0f || dmg <= 0f) {
            return 0f;
        }
        if (down) {
            dmg *= 0.5f;
        }
        if (shieldOn && shield > 0f) {
            shield -= dmg * SHIELD_PER_DAMAGE;
            float chip = dmg * 0.06f;
            shieldDelay = SHIELD_REGEN_DELAY;
            shieldHitT = Math.max(shieldHitT, 0.14f);
            if (shield <= 0f) {
                shield = 0f;
                shieldOn = false;
                shieldBroken = true;
                stun(0.45f);
            } else if (kooutMode) {
                kooutDamage = Math.min(999f, kooutDamage + chip * 1.4f);
            } else {
                health -= chip;
                if (health <= 0f) {
                    health = 0f;
                    kill(0f);
                }
            }
            return chip;
        }
        if (kooutMode) {
            kooutDamage = Math.min(999f, kooutDamage + dmg * 1.4f);
        } else {
            health -= dmg;
            if (health <= 0f) {
                health = 0f;
                kill(0f);
            }
        }
        return dmg;
    }

    /** True when either an attack swing or a live stick-whip can parry/deflect shots. */
    public boolean activeBladeParry() {
        if (dead || down || shieldOn || hurtT > 0f || spawnT > 0f
                || mantleT > 0f || evadeT > 0f
                || Weapons.DEFS[weapon].type != Weapons.MELEE || isFistStyle()) {
            return false;
        }
        return (attacking && attackT > attackDur * 0.10f && attackT < attackDur * 0.92f)
                || whipSwinging();
    }

    /** Fast manual stick-whip can connect kinetic strikes even between auto-swings. */
    public boolean whipMeleeActive() {
        return allowStickWhip && !attacking && whipHitCd <= 0f && whipSlashT > 0.03f
                && Math.abs(bladeAngVel) >= 7.8f
                && Weapons.DEFS[weapon].type == Weapons.MELEE && !isFistStyle()
                && !shieldOn;
    }

    /** Sweeps the held melee weapon decisively downward across the torso/legs. */
    public void triggerDownwardSlash() {
        if (dead || down || hurtT > 0f || spawnT > 0f || mantleT > 0f || evadeT > 0f
                || Weapons.DEFS[weapon].type != Weapons.MELEE || isFistStyle()) {
            return;
        }
        float dir = facing >= 0 ? 1f : -1f;
        whipVel = dir * 16.5f;
        if (whipSlashT <= 0f) {
            whipSerial++;
            if (whipSerial == 0) whipSerial = 1;
        }
        whipSlashT = Math.max(whipSlashT, 0.20f);
    }

    /** True when this fighter can execute a joystick double-move Evasion Technique right now. */
    public boolean canEvade() {
        return !dead && !down && spawnT <= 0f && hurtT <= 0f && mantleT <= 0f
                && evadeCd <= 0f && evadeT <= 0f && (onGround || !airEvadeUsed);
    }

    /**
     * Launches one of three context-sensitive Evasion Techniques:
     * 0 = Grounded Phantom Sidestep, 1 = Guard-Cancel Vault Roll, 2 = Aerial Air-Dash.
     */
    public boolean triggerEvade(int dir, float cdScale) {
        if (!canEvade()) {
            return false;
        }
        int d = dir >= 0 ? 1 : -1;
        float haste = (bombTagHaste ? 1.10f : (goldenFists ? 1.12f : 1f))
                * (chillT > 0f ? 0.78f : 1f) * speedScale;
        evadeDir = d;
        evadeRewarded = false;
        if (!onGround) {
            evadeKind = 2; // Aerial Phantom Air-Dash (1 per jump/airtime)
            airEvadeUsed = true;
            evadeGroundSafe = false;
            evadeT = 0.21f;
            vx = d * 645f * haste;
            vy = Math.min(vy * 0.22f, -80f);
            iframes = Math.max(iframes, 0.20f);
        } else if (shieldOn || shieldHeld || recentShieldT > 0f) {
            evadeKind = 1; // Guard-Cancel Vault Roll out of shield/crouch
            evadeGroundSafe = !kooutMode;
            evadeT = 0.23f;
            vx = d * 655f * haste;
            vy = -95f;
            iframes = Math.max(iframes, 0.21f);
        } else {
            evadeKind = 0; // Grounded Phantom Sidestep / Combat Roll
            evadeGroundSafe = !kooutMode;
            evadeT = EVADE_DUR;
            vx = d * 695f * haste;
            iframes = Math.max(iframes, 0.21f);
        }
        evadeCd = EVADE_COOLDOWN * Math.max(0.45f, cdScale);
        shieldOn = false;
        shieldHeld = false;
        recentShieldT = 0f;
        crouch = false;
        impulseT = Math.max(impulseT, evadeT + 0.04f);
        facing = d;
        // Seed initial afterimage silhouette at departure spot
        for (int i = GHOST_CAP - 1; i > 0; i--) {
            ghostX[i] = ghostX[i - 1];
            ghostY[i] = ghostY[i - 1];
            ghostAlpha[i] = ghostAlpha[i - 1];
        }
        ghostX[0] = x;
        ghostY[0] = y;
        ghostAlpha[0] = 0.88f;
        ghostSampleCd = 0.045f;
        return true;
    }

    public float offHandX() {
        return body != null ? body.x[Ragdoll.HAND_L] : poseX[Ragdoll.HAND_L];
    }

    public float offHandY() {
        return body != null ? body.y[Ragdoll.HAND_L] : poseY[Ragdoll.HAND_L];
    }

    public float footX() {
        return body != null ? body.x[Ragdoll.FOOT_R] : poseX[Ragdoll.FOOT_R];
    }

    public float footY() {
        return body != null ? body.y[Ragdoll.FOOT_R] : poseY[Ragdoll.FOOT_R];
    }

    public float offTipX() {
        float reach = (weapon == Weapons.DUAL_SABERS || weapon == Weapons.TONFA) ? 46f * reachScale
                : (isFistStyle() ? weaponReach() : 0f);
        float ang = isFistStyle() ? currentWeaponAngle() : offHandWeaponAngle;
        return offHandX() + (float) Math.cos(ang) * reach;
    }

    public float offTipY() {
        float reach = (weapon == Weapons.DUAL_SABERS || weapon == Weapons.TONFA) ? 46f * reachScale
                : (isFistStyle() ? weaponReach() : 0f);
        float ang = isFistStyle() ? currentWeaponAngle() : offHandWeaponAngle;
        return offHandY() + (float) Math.sin(ang) * reach;
    }

    /** True for double-ended twin-emitter staves that also strike & parry behind the grip. */
    public boolean hasRearBlade() {
        return weapon == Weapons.TWINBLADE;
    }

    public float rearTipX() {
        float reach = weapon == Weapons.TWINBLADE ? 46f * reachScale : 0f;
        return handX() - (float) Math.cos(currentWeaponAngle()) * reach;
    }

    public float rearTipY() {
        float reach = weapon == Weapons.TWINBLADE ? 46f * reachScale : 0f;
        return handY() - (float) Math.sin(currentWeaponAngle()) * reach;
    }

    static float shortestAngleDelta(float from, float to) {
        float d = (to - from) % ((float) Math.PI * 2f);
        if (d > (float) Math.PI) {
            d -= (float) Math.PI * 2f;
        } else if (d < -(float) Math.PI) {
            d += (float) Math.PI * 2f;
        }
        return d;
    }

    /** Current physical weapon tip, used by the melee contact test. */
    public float tipX() {
        return handX() + (float) Math.cos(currentWeaponAngle()) * weaponReach();
    }

    public float tipY() {
        return handY() + (float) Math.sin(currentWeaponAngle()) * weaponReach();
    }

    public void update(float dt, Maps.Arena arena, boolean gravityOn, boolean shieldAllowed) {
        update(dt, arena, gravityOn, shieldAllowed, true);
    }

    /** Updates the fighter, optionally freezing all player/CPU actions. */
    public void update(float dt, Maps.Arena arena, boolean gravityOn, boolean shieldAllowed,
                       boolean inputAllowed) {
        captureWeaponPose();
        jumpedThisFrame = false;
        anim += dt;
        updateWeaponVisual(dt);
        if (spawnT > 0) {
            spawnT -= dt;
        }
        if (flashT > 0) {
            flashT -= dt;
        }
        if (cooldown > 0) {
            cooldown -= dt;
        }
        if (abilityT > 0f) {
            abilityT = Math.max(0f, abilityT - dt);
        }
        if (skillDashT > 0f) {
            skillDashT = Math.max(0f, skillDashT - dt);
            if (skillDashT <= 0f) {
                skillGroundSafe = false;
            }
        }
        if (skillFlashT > 0f) {
            skillFlashT = Math.max(0f, skillFlashT - dt);
        }
        if (skillCastT > 0f) {
            skillCastT = Math.max(0f, skillCastT - dt);
        }
        if (skillArmorT > 0f) {
            skillArmorT = Math.max(0f, skillArmorT - dt);
        }
        if (outOfAmmo()) {
            if (reloadT <= 0f) {
                reloadT = Weapons.reloadTime(weapon);
            }
            reloadT = Math.max(0f, reloadT - dt);
            if (reloadT == 0f) {
                ammo = Weapons.DEFS[weapon].ammo;
            }
        }
        if (hurtT > 0) {
            hurtT -= dt;
        }
        if (shieldHitT > 0f) {
            shieldHitT = Math.max(0f, shieldHitT - dt);
        }
        if (justGuardT > 0f) {
            justGuardT = Math.max(0f, justGuardT - dt);
        }
        if (perfectGuardFlashT > 0f) {
            perfectGuardFlashT = Math.max(0f, perfectGuardFlashT - dt);
        }
        if (comboResetT > 0f) {
            comboResetT = Math.max(0f, comboResetT - dt);
            if (comboResetT <= 0f) {
                comboHitsTaken = 0;
            }
        }
        if (burstT > 0f) {
            burstT = Math.max(0f, burstT - dt);
        }
        if (lastHitT > 0f) {
            lastHitT = Math.max(0f, lastHitT - dt);
            if (lastHitT == 0f) {
                lastHitBy = -1;
            }
        }
        if (passiveBlockCd > 0f) {
            passiveBlockCd = Math.max(0f, passiveBlockCd - dt);
        }
        if (mantleCooldown > 0f) {
            mantleCooldown = Math.max(0f, mantleCooldown - dt);
        }
        if (whipSlashT > 0f) {
            whipSlashT = Math.max(0f, whipSlashT - dt);
        }
        if (whipHitCd > 0f) {
            whipHitCd = Math.max(0f, whipHitCd - dt);
        }
        if (landSquashT > 0f) {
            landSquashT = Math.max(0f, landSquashT - dt);
        }
        if (chillT > 0f) {
            chillT = Math.max(0f, chillT - dt);
            burnT = 0f;
        }
        if (burnT > 0f) {
            burnT = Math.max(0f, burnT - dt);
            if (!dead && !kooutMode && health > 1f) {
                health = Math.max(1f, health - 3.5f * dt * damageScale);
            }
        }
        if (acidT > 0f) {
            acidT = Math.max(0f, acidT - dt);
            if (!dead && !kooutMode && health > 1f) {
                health = Math.max(1f, health - 2.1f * acidStrength * dt * damageScale);
            }
            if (acidT <= 0f) {
                acidStrength = 0f;
                acidSource = -1;
            }
        }
        if (paintT > 0f) paintT = Math.max(0f, paintT - dt);
        if (voltFxT > 0f) voltFxT = Math.max(0f, voltFxT - dt);
        if (voidFxT > 0f) voidFxT = Math.max(0f, voidFxT - dt);
        if (plasmaFxT > 0f) plasmaFxT = Math.max(0f, plasmaFxT - dt);
        if (sootT > 0f) sootT = Math.max(0f, sootT - dt);
        if (sonicFxT > 0f) sonicFxT = Math.max(0f, sonicFxT - dt);
        if (portalCd > 0f) {
            portalCd = Math.max(0f, portalCd - dt);
        }
        if (bumperCd > 0f) {
            bumperCd = Math.max(0f, bumperCd - dt);
        }
        if (laserZapCd > 0f) {
            laserZapCd = Math.max(0f, laserZapCd - dt);
        }
        if (sawHitCd > 0f) {
            sawHitCd = Math.max(0f, sawHitCd - dt);
        }
        if (evadeCd > 0f) {
            evadeCd = Math.max(0f, evadeCd - dt);
        }
        if (shieldOn || shieldHeld) {
            recentShieldT = 0.28f;
        } else if (recentShieldT > 0f) {
            recentShieldT = Math.max(0f, recentShieldT - dt);
        }
        if (counterSurgeT > 0f) {
            counterSurgeT = Math.max(0f, counterSurgeT - dt);
        }
        if (evadeT > 0f) {
            evadeT = Math.max(0f, evadeT - dt);
            ghostSampleCd -= dt;
            if (ghostSampleCd <= 0f) {
                for (int gi = GHOST_CAP - 1; gi > 0; gi--) {
                    ghostX[gi] = ghostX[gi - 1];
                    ghostY[gi] = ghostY[gi - 1];
                    ghostAlpha[gi] = ghostAlpha[gi - 1];
                }
                ghostX[0] = x;
                ghostY[0] = y;
                ghostAlpha[0] = 0.80f;
                ghostSampleCd = 0.045f;
            }
            if (evadeT <= 0f) {
                evadeGroundSafe = false;
            }
        }
        for (int gi = 0; gi < GHOST_CAP; gi++) {
            if (ghostAlpha[gi] > 0f) {
                ghostAlpha[gi] = Math.max(0f, ghostAlpha[gi] - dt * 3.8f);
            }
        }
        if (iframes > 0f) {
            iframes -= dt;
        }
        if (impulseT > 0f) {
            impulseT = Math.max(0f, impulseT - dt);
        }
        if (limp > 0f) {
            limp = Math.max(0f, limp - LIMP_RECOVER * dt);
        }
        if (!down && poise > 0f) {
            if (poiseT > 0f) {
                poiseT -= dt;
            } else {
                float corrosionRecovery = acidT > 0f ? 0.80f : 1f;
                poise = Math.max(0f, poise - POISE_REGEN * corrosionRecovery * dt);
            }
        }
        if (down) {
            // the ragdoll drives the body; Game steps it and calls recoverAt()
            downT += dt;
            attackQueued = false;
            jumpQueued = false;
            jumpBufferT = 0f;
            jumpCutT = 0f;
            attacking = false;
            shieldOn = false;
            stepScarf(dt);
            return;
        }

        if (dead) {
            // the corpse is simulated by Ragdoll now; keep the fighter frozen so
            // the camera does not chase an invisible rigid body into a pit
            deadT += dt;
            return;
        }

        wobVx += (-wobX * 150f - wobVx * 13f) * dt;
        wobVy += (-wobY * 150f - wobVy * 13f) * dt;
        wobX += wobVx * dt;
        wobY += wobVy * dt;

        // Live stick-driven weapon whip: rotating or flicking the joystick
        // physically swings blades and polearms even when not attacking or near AI.
        float aimLenNow = (float) Math.sqrt(aimX * aimX + aimY * aimY);
        float rawAim = aimLenNow < 0.2f
                ? (facing >= 0 ? 0f : (float) Math.PI)
                : (float) Math.atan2(aimY, aimX);
        if (hasPrevBaseAim && inputAllowed && allowStickWhip && dt > 0.0001f) {
            float dAim = shortestAngleDelta(prevBaseAim, rawAim);
            if (Math.abs(dAim) > 0.025f && Weapons.DEFS[weapon].type == Weapons.MELEE
                    && !isFistStyle()) {
                float inertia = (weapon == Weapons.HAMMER || weapon == Weapons.SCYTHE) ? 1.32f
                        : (weapon == Weapons.SPEAR ? 0.92f : 1.10f);
                whipVel = Math.max(-28f, Math.min(28f,
                        whipVel + (dAim / Math.max(dt, 0.008f)) * 0.42f * inertia));
                if (Math.abs(dAim) > 0.14f || Math.abs(whipVel) > 5.0f) {
                    if (whipSlashT <= 0f) {
                        whipSerial++;
                        if (whipSerial == 0) whipSerial = 1;
                    }
                    whipSlashT = Math.max(whipSlashT, 0.18f);
                }
            }
        }
        prevBaseAim = rawAim;
        hasPrevBaseAim = true;

        float whipStiff = (weapon == Weapons.HAMMER || weapon == Weapons.SCYTHE) ? 115f
                : (weapon == Weapons.SPEAR ? 185f : 155f);
        float whipDamp = (weapon == Weapons.HAMMER || weapon == Weapons.SCYTHE) ? 11.5f : 15.5f;
        whipVel += (-whipOffset * whipStiff - whipVel * whipDamp) * dt;
        whipOffset = Math.max(-1.15f, Math.min(1.15f, whipOffset + whipVel * dt));
        if (attacking || shieldOn || !inputAllowed) {
            whipOffset *= 0.65f;
        }

        if (!inputAllowed) {
            // Countdowns and round-end sequences simulate gravity and bodies, but
            // never accept queued actions or carry movement over from combat.
            attackQueued = false;
            jumpQueued = false;
            jumpBufferT = 0f;
            jumpCutT = 0f;
            jumpInputHeld = false;
            shieldHeld = false;
            moveX = 0f;
            attacking = false;
            firedThisSwing = false;
            crouch = false;
        }
        boolean canAct = inputAllowed && hurtT <= 0f && spawnT <= 0f && mantleT <= 0f;
        // Being hit slows you down but must not freeze you completely: the old
        // rule blocked movement for the whole 0.22s recoil, so a fast weapon
        // could chain hits and keep a player from ever walking away.
        boolean canMove = inputAllowed && spawnT <= 0f;
        attackQueued = attackQueued && canAct && cooldown <= 0f && !attacking
                && !outOfAmmo();
        if (attackQueued) {
            attackQueued = false;
            startAttack();
        }
        if (attacking) {
            // Allow immediately cancelling the recovery tail of an attack into
            // the energy shield so reactive gun/melee defense feels responsive.
            if (shieldAllowed && shieldHeld && canAct && shield > 0 && !shieldBroken
                    && attackT < attackDur * 0.58f) {
                attacking = false;
                swingBoost = 0f;
            }
        }
        if (attacking) {
            attackT -= dt;
            if (attackT <= 0) {
                // G5: a cut that met nothing keeps travelling; a connected one
                // already had its blade decelerated by feel.onHit().
                if (Weapons.DEFS[weapon].type == Weapons.MELEE && !hitThisSwing && feel != null) {
                    feel.onWhiff(id);
                }
                attacking = false;
                swingBoost = 0f;
                if (Weapons.DEFS[weapon].type == Weapons.MELEE) {
                    // fists never run dry, other melee weapons do
                    if (weapon != Weapons.FIST && ammo > 0) {
                        ammo--;
                        if (ammo <= 0) {
                            weapon = Weapons.FIST;
                            ammo = -1;
                        }
                    }
                }
            }
        }

        // DEF blocks with any weapon. This used to be melee-only, so the shield
        // silently did nothing while you were holding a gun, bow or wand.
        // A spent or chipped shield comes back on its own once it has been left
        // alone for a moment. Without this a shield broken in the first exchange
        // was gone for the whole round, so the defensive option only existed for
        // the first five seconds of a ninety-second round.
        shieldDelay = Math.max(0f, shieldDelay - dt);
        if (!dead && shield < maxShield && shieldDelay <= 0f) {
            shield = Math.min(maxShield, shield + SHIELD_REGEN * dt);
        }
        if (shieldBroken && shield >= maxShield * SHIELD_RESTORE) {
            shieldBroken = false;
        }
        boolean wasShieldOn = shieldOn;
        shieldOn = shieldAllowed && shieldHeld && canAct && evadeT <= 0f && shield > 0 && !shieldBroken;
        if (!wasShieldOn && shieldOn) {
            justGuardT = JUST_GUARD_WINDOW;
        }
        prevShieldOn = shieldOn;
        // House rule from the original: with the energy shield switched off, DEF
        // makes the fighter bend down (crouch) instead.
        crouch = !shieldAllowed && shieldHeld && canAct && evadeT <= 0f && onGround;

        // Athletic ledge vault: when a fighter catches an outer platform lip
        // while descending, smoothly haul up onto the platform instead of
        // falling into void/hazards.
        if (mantleT > 0f) {
            if (mantlePlatform != null && (mantlePlatform.dx != 0f || mantlePlatform.dy != 0f)) {
                mantleStartX += mantlePlatform.dx;
                mantleStartY += mantlePlatform.dy;
                mantleEdgeX += mantlePlatform.dx;
                mantleEdgeY += mantlePlatform.dy;
                mantleTargetX += mantlePlatform.dx;
                mantleTargetY += mantlePlatform.dy;
            }
            mantleT = Math.max(0f, mantleT - dt);
            float u = 1f - (mantleT / MANTLE_DUR);
            float s = u * u * (3f - 2f * u);
            x = mantleStartX + (mantleTargetX - mantleStartX) * s;
            y = mantleStartY + (mantleTargetY - mantleStartY) * s;
            vx = 0f;
            vy = 0f;
            prevBottom = y + FEET;
            prevTop = y - headExtent();
            if (mantleT <= 0f) {
                x = mantleTargetX;
                y = mantleTargetY;
                mantlePlatform = null;
                onGround = true;
                airEvadeUsed = false;
                coyote = COYOTE_TIME;
                mantleCooldown = 0.28f;
                landed = true;
                landSquashT = 0.12f;
            } else {
                onGround = false;
            }
            updateBody(dt, arena, gravityOn);
            characterRig.update(this, dt);
            stepScarf(dt);
            return;
        }

        // Horizontal movement
        float target = canMove ? moveX : 0f;
        if (hurtT > 0f) {
            target *= 0.45f;
        }
        if (crouch && onGround) {
            target *= 0.25f;
        }
        if (shieldOn) {
            target *= 0.35f;
        }
        if (attacking) {
            target *= 0.45f;
        }
        // Trimming the top speed and the ground acceleration takes the
        // twitchiness out of close combat without touching the jump: platform
        // reach depends on the jump impulse, not on walking speed.
        boolean icyFloor = onGround && arena != null && "Frozen Lake".equals(arena.name);
        float accel = onGround ? (icyFloor ? 1150f : 2700f) : 1600f;
        float chillMult = chillT > 0f ? 0.68f : 1f;
        float hasteMult = bombTagHaste ? 1.10f : (goldenFists ? 1.14f : 1f);
        float maxSpeed = 320f * weaponSpeedScale() * speedScale * chillMult * hasteMult;
        float desired = target * maxSpeed;
        // A hit's knockback (and a release-skill dash) sets vx directly. Braking
        // those at the walk acceleration erased a 250 px/s hit in about 11 px,
        // which made every light weapon feel weightless. While an impulse is
        // active - and for anything faster than a walk - the controller bleeds
        // the external velocity slowly instead of stamping it out.
        boolean impulse = impulseT > 0f || Math.abs(vx) > maxSpeed;
        float rate = impulse ? (icyFloor ? 620f : IMPULSE_BRAKE) : accel;
        if (vx < desired) {
            vx = Math.min(desired, vx + rate * dt);
        } else if (vx > desired) {
            vx = Math.max(desired, vx - rate * dt);
        }
        if (Math.abs(moveX) > 0.25f && Math.abs(vx) > 20f) {
            facing = moveX > 0 ? 1 : -1;
        }
        if (attacking && (Weapons.DEFS[weapon].type != Weapons.MELEE || Math.abs(moveX) <= 0.25f)
                && Math.abs(aimX) > 0.10f) {
            facing = aimX >= 0 ? 1 : -1;
        }

        if (jumpQueued) {
            jumpQueued = false;
            if (canAct) {
                jumpBufferT = JUMP_BUFFER_TIME;
            }
        }
        if (jumpBufferT > 0f) {
            if (canAct && (onGround || coyote > 0f)) {
                jump();
            } else {
                jumpBufferT = Math.max(0f, jumpBufferT - dt);
            }
        }
        if (jumpCutT > 0f) {
            if (vy >= 0f) {
                jumpCutT = 0f;
            } else if (jumpInputTracked && !jumpInputHeld) {
                // Release-up early for a deliberate short hop; holding through
                // this window keeps the full-height route jump.
                vy = Math.max(vy, -JUMP_CUT_SPEED * jumpScale);
                jumpCutT = 0f;
            } else {
                jumpCutT = Math.max(0f, jumpCutT - dt);
            }
        }

        // Gravity (toggleable "space" rule)
        if (gravityOn) {
            float gravity = (vy > 0f ? JUMP_FALL_GRAVITY : JUMP_RISE_GRAVITY) * gravityScale;
            vy += gravity * dt;
            if (weapon == Weapons.UMBRELLA && !onGround && !crouch && !down && !dead && vy > 215f) {
                vy = 215f;
            } else if (vy > 1350f) {
                vy = 1350f;
            }
        } else {
            // Gravity OFF is low-gravity drift, not true zero-G. The one-stick
            // control scheme has no vertical thrust: with no downward force at
            // all, a single jump coasted upward forever, carried the fighter out
            // of the arena and made the match impossible to finish. This keeps
            // floaty, slow falls while guaranteeing that jumps come back down
            // and that the 170 px arena ledges stay reachable.
            vy = vy * 0.95f + ZERO_G_GRAVITY * dt;
            vx *= 0.995f;
        }
        // Aerodynamic stage wind tunnels / updrafts: strong lift while rising, smooth glide after apex
        if (arena != null && !arena.winds.isEmpty() && !dead && !down && spawnT <= 0f) {
            for (int wi = 0, wn = arena.winds.size(); wi < wn; wi++) {
                Maps.WindZone wz = arena.winds.get(wi);
                if (x >= wz.r.left && x <= wz.r.right
                        && y + FEET >= wz.r.top && y - HEAD <= wz.r.bottom) {
                    if (!onGround && !crouch) {
                        float lift = (wz.vy < 0f && vy >= -40f) ? (wz.vy * 0.52f) : wz.vy;
                        vy = Math.max(-460f, vy + lift * dt);
                    }
                    vx += wz.vx * (onGround ? 0.35f : 1.0f) * dt;
                }
            }
        }

        prevBottom = y + FEET;
        prevTop = y - headExtent();
        if (((skillDashT > 0f && skillGroundSafe) || (evadeT > 0f && evadeGroundSafe))
                && !kooutMode && Math.abs(vx) > 220f) {
            float lookX = x + (vx > 0f ? 38f : -38f);
            if (!hasSafeSurfaceAhead(arena, lookX, y + FEET)) {
                vx *= 0.18f;
                skillDashT = 0f;
                skillGroundSafe = false;
                evadeT = 0f;
                evadeGroundSafe = false;
            }
        }
        x += vx * dt;
        y += vy * dt;

        boolean wasGround = onGround;
        float preCollideVy = vy;
        onGround = false;
        collide(arena, dt, wasGround);
        if (onGround) {
            airEvadeUsed = false;
        }
        if (!gravityOn && y - headExtent() < arena.bounds.top) {
            // Safety net for low-G: nothing may leave the world through the sky.
            y = arena.bounds.top + headExtent();
            if (vy < 0f) {
                vy = 0f;
            }
        }
        if (onGround) {
            coyote = COYOTE_TIME;
            walkPhase += Math.abs(vx) * dt * 0.035f;
        } else {
            coyote -= dt;
            if (vy > 60) {
                walkPhase += dt * 2f;
            }
        }
        if (onGround && !wasGround) {
            landed = true; // Game turns this into a dust puff
            landSquashT = Math.min(0.20f, 0.08f + Math.max(0f, preCollideVy) / 5200f);
        }

        if (!kooutMode) {
            if (x < arena.bounds.left + HALF_W) {
                x = arena.bounds.left + HALF_W;
                vx = Math.max(0, vx);
            }
            if (x > arena.bounds.right - HALF_W) {
                x = arena.bounds.right - HALF_W;
                vx = Math.min(0, vx);
            }
        }

        updateBody(dt, arena, gravityOn);

        float curAng = currentWeaponAngle();
        if (dt > 0.0001f) {
            bladeAngVel = shortestAngleDelta(prevRenderedAngle, curAng) / Math.max(dt, 0.006f);
        }
        prevRenderedAngle = curAng;
        updateFeel(dt, arena);
        characterRig.update(this, dt);
        updateSlashTrail();
        stepScarf(dt);
    }

    /**
     * Zero-allocation Verlet secondary motion for flowing ninja headbands,
     * knight plumes, royal scarves, and martial-arts belt sashes.
     */
    public void stepScarf(float dt) {
        if (dt <= 0f) {
            return;
        }
        float cdt = Math.min(dt, 0.04f);
        if (body == null) {
            poseNow();
        }
        float[] jx = body != null ? body.x : poseX;
        float[] jy = body != null ? body.y : poseY;
        boolean headRibbon = (hair == 2 || hair == 5 || hair == 7);
        int sign = facing >= 0 ? 1 : -1;
        float ax = headRibbon
                ? jx[Ragdoll.HEAD] - sign * 6.4f
                : jx[Ragdoll.HIPS] - sign * 3.4f;
        float ay = headRibbon
                ? jy[Ragdoll.HEAD] - (hair == 5 ? 9.2f : (hair == 7 ? 1.5f : 2.8f))
                : jy[Ragdoll.HIPS] + 1.4f;
        float segLen = headRibbon ? 5.6f : 4.2f;

        if (!scarfInit
                || Math.abs(ax - scarfX[0]) > 90f
                || Math.abs(ay - scarfY[0]) > 90f) {
            for (int k = 0; k < SCARF_NODES; k++) {
                scarfX[k] = ax - sign * k * segLen * 0.9f;
                scarfY[k] = ay + k * 1.4f;
                scarfPx[k] = scarfX[k];
                scarfPy[k] = scarfY[k];
            }
            scarfInit = true;
            return;
        }

        scarfX[0] = ax;
        scarfY[0] = ay;
        scarfPx[0] = ax;
        scarfPy[0] = ay;

        float phaseSeed = anim * 9.2f + id * 1.8f;
        float windX = -vx * 0.45f - sign * (headRibbon ? 34f : 18f);
        float windY = (headRibbon ? 26f : 52f) - vy * 0.25f;
        for (int k = 1; k < SCARF_NODES; k++) {
            float vxNode = (scarfX[k] - scarfPx[k]) * 0.84f;
            float vyNode = (scarfY[k] - scarfPy[k]) * 0.84f;
            scarfPx[k] = scarfX[k];
            scarfPy[k] = scarfY[k];
            float flutter = (float) Math.sin(phaseSeed - k * 1.15f) * (headRibbon ? 28f : 16f);
            scarfX[k] += vxNode + (windX + flutter * 0.35f) * cdt;
            scarfY[k] += vyNode + (windY + flutter) * cdt;
        }

        for (int pass = 0; pass < 2; pass++) {
            scarfX[0] = ax;
            scarfY[0] = ay;
            for (int k = 1; k < SCARF_NODES; k++) {
                float dx = scarfX[k] - scarfX[k - 1];
                float dy = scarfY[k] - scarfY[k - 1];
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d > 0.001f) {
                    float scale = segLen / d;
                    scarfX[k] = scarfX[k - 1] + dx * scale;
                    scarfY[k] = scarfY[k - 1] + dy * scale;
                }
            }
        }
    }

    private void updateSlashTrail() {
        boolean showTrail = !dead && !down && !shieldOn
                && Weapons.DEFS[weapon].type == Weapons.MELEE && !isFistStyle()
                && ((attacking && attackT > attackDur * 0.16f && attackT < attackDur * 0.86f)
                || whipSwinging());
        if (!showTrail) {
            if (trailCount > 0) {
                trailCount--;
            }
            return;
        }
        int n = Math.min(trailCount, TRAIL_CAP - 1);
        for (int i = n; i > 0; i--) {
            trailHandX[i] = trailHandX[i - 1];
            trailHandY[i] = trailHandY[i - 1];
            trailTipX[i] = trailTipX[i - 1];
            trailTipY[i] = trailTipY[i - 1];
        }
        trailHandX[0] = handX();
        trailHandY[0] = handY();
        // G10: the ribbon traces the inertial tip, not the authoritative arc.
        trailTipX[0] = visualTipX();
        trailTipY[0] = visualTipY();
        trailCount = Math.min(TRAIL_CAP, trailCount + 1);
    }

    /** Steps the active ragdoll for a standing fighter: physics + pose muscle. */
    private void updateBody(float dt, Maps.Arena arena, boolean gravityOn) {
        if (body == null) {
            body = new Ragdoll(this);
        }
        body.facing = facing;
        body.hair = hair;
        body.accent = accent;
        body.openSideBounds = kooutMode;
        poseNow();
        // muscle: 1 when composed, near 0 when freshly smashed. Squaring makes
        // light hits flinch and heavy ones genuinely flop.
        float muscle = (1f - limp) * (1f - limp);
        body.update(dt, arena, poseX, poseY, muscle, gravityOn ? 0.4f : 0f);
    }

    /**
     * Fills poseX/poseY with the world-space skeleton the arcade animation wants
     * this frame - the same geometry drawLocal() renders, so the body and the
     * old pose line up when muscle is at full strength.
     */
    private void poseNow() {
        float landDip = landSquashT > 0f
                ? (float) Math.sin((landSquashT / 0.20f) * Math.PI) * 0.14f : 0f;
        float evadeArc = evadeT > 0f
                ? (float) Math.sin((1f - evadeT / EVADE_DUR) * Math.PI) : 0f;
        float squash = ((crouch && onGround && !dead) ? 0.72f : 1f) - landDip - evadeArc * 0.18f;
        float stride = Math.min(1f, Math.abs(vx) / 240f);
        float breath = (!dead && !down)
                ? (float) Math.sin(anim * 2.7f + walkPhase * 0.35f) : 0f;
        float bob = onGround && !dead
                ? Math.abs((float) Math.sin(walkPhase * 2f)) * 2.5f * stride
                - breath * 1.1f * (1f - stride)
                : 0f;
        float sign = facing >= 0 ? 1f : -1f;
        float neckY = -20f - bob * 0.7f + evadeArc * 3.5f;
        float hipY = 6f - bob * 0.3f + evadeArc * 4.0f;
        float shoulderY = neckY + 7f;
        float armLen = 24f;

        float lean = Math.max(-1f, Math.min(1f, vx / 320f)) * 4.8f
                + sign * (1f - stride) * 1.0f + evadeDir * evadeArc * 7.5f;
        float shoulderX = lean + (float) Math.sin(walkPhase) * 1.4f * stride;
        float aimLength = (float) Math.sqrt(aimX * aimX + aimY * aimY);
        float baseAngle = aimLength < 0.2f
                ? (facing >= 0 ? 0f : (float) Math.PI)
                : (float) Math.atan2(aimY, aimX);
        weaponAngle = baseAngle;

        float handXr;
        float handYr;
        float handXl;
        float handYl;
        float attackLean = 0f;
        float strikeAmt = 0f;
        float windupAmt = 0f;
        if (shieldOn) {
            handXr = shoulderX + (float) Math.cos(baseAngle) * 14f;
            handYr = shoulderY + 4f + (float) Math.sin(baseAngle) * 11f;
        } else if (attacking) {
            float progress = 1f - Math.max(0f, Math.min(1f, attackT / attackDur));
            float windup = 1f - smoothstep(0f, 0.24f, progress);
            float strike = smoothstep(0.18f, 0.50f, progress);
            float follow = 1f - smoothstep(0.58f, 1f, progress);
            windupAmt = windup;
            strikeAmt = strike * follow;
            float offset;

            if (Weapons.DEFS[weapon].type != Weapons.MELEE) {
                // Ranged attacks show realistic bow-draw / recoil / throw motion.
                offset = weapon == Weapons.BOW ? 0f : (-sign * 0.14f * windup);
                armLen += weapon == Weapons.BOW ? -1f
                        : (-4f * windup + 3f * strike * follow);
            } else {
                switch (weapon) {
                    case Weapons.FIST:
                    case Weapons.GAUNTLETS:
                    case Weapons.HOVER_BOOTS:
                    case Weapons.TITAN_GAUNTLET:
                        offset = sign * (-0.10f * windup + 0.10f * strike * follow);
                        if (punchHand == 0 || weapon == Weapons.TITAN_GAUNTLET) {
                            armLen += -5f * windup + 13f * strike * follow;
                        } else {
                            armLen = 14f;
                        }
                        attackLean = sign * (0.35f * strike * follow - 0.14f * windup);
                        break;
                    case Weapons.SPEAR:
                    case Weapons.TRIDENT:
                    case Weapons.WHIP:
                        offset = sign * (-0.06f * windup + 0.06f * strike * follow);
                        armLen += -11f * windup + 16f * strike * follow;
                        attackLean = sign * (0.72f * strike * follow - 0.24f * windup);
                        break;
                    case Weapons.DUAL_SABERS:
                    case Weapons.NUNCHUCKS:
                    case Weapons.TONFA:
                        offset = sign * (-0.68f * windup + 1.46f * strike * follow);
                        armLen += 4f * strike * follow;
                        attackLean = sign * 0.38f * strike * follow;
                        break;
                    case Weapons.HAMMER:
                    case Weapons.SCYTHE:
                    case Weapons.BATTLE_GUITAR:
                    case Weapons.FLAIL:
                    case Weapons.PICKAXE:
                    case Weapons.PAINT_BRUSH:
                    case Weapons.BELL:
                        offset = sign * (-1.08f * windup + 1.48f * strike * follow);
                        armLen += -5f * windup + 3f * strike * follow;
                        attackLean = sign * (0.55f * strike * follow - 0.20f * windup);
                        break;
                    case Weapons.CHAINSAW:
                        offset = sign * (-0.32f * windup + 0.48f * strike * follow);
                        armLen += -3f * windup + 9f * strike * follow;
                        attackLean = sign * 0.45f * strike * follow;
                        break;
                    case Weapons.KATANA:
                    case Weapons.ENERGY_BLADE:
                        offset = sign * (-0.92f * windup + 1.38f * strike * follow);
                        armLen += -3f * windup + 4f * strike * follow;
                        attackLean = sign * 0.42f * strike * follow;
                        break;
                    case Weapons.BLINK_DAGGER:
                        offset = sign * (-0.42f * windup + 0.85f * strike * follow);
                        armLen += -4f * windup + 9f * strike * follow;
                        attackLean = sign * 0.38f * strike * follow;
                        break;
                    default: // Sword and other melee weapons: wind up, slash, recover
                        offset = sign * (-0.82f * windup + 1.28f * strike * follow);
                        armLen += -3f * windup + 4f * strike * follow;
                        attackLean = sign * 0.36f * strike * follow;
                        break;
                }
            }

            shoulderX += attackLean;
            weaponAngle = baseAngle + offset;
            handXr = shoulderX + armLen * (float) Math.cos(weaponAngle);
            handYr = shoulderY + armLen * (float) Math.sin(weaponAngle);
        } else {
            // Free-aim / stick-whip stance: weapon responds directly to stick
            // rotation and downward sweeps even when not attacking or near AI.
            float carrySway = (Weapons.DEFS[weapon].type == Weapons.MELEE && !isFistStyle())
                    ? (float) Math.sin(anim * 2.8f + walkPhase * 0.5f) * 0.042f : (breath * 0.02f * sign);
            weaponAngle = baseAngle + whipOffset + carrySway;
            float whipReach = Math.min(5f, Math.abs(whipVel) * 0.22f);
            float holdDist = (weapon == Weapons.SPEAR || weapon == Weapons.SCYTHE
                    || weapon == Weapons.ICE_STAFF || weapon == Weapons.SCEPTER
                    || weapon == Weapons.METEOR_STAFF || weapon == Weapons.VORTEX_BLADE) ? 13f
                    : (weapon == Weapons.HAMMER || weapon == Weapons.PICKAXE || weapon == Weapons.BELL ? 14f
                    : (weapon == Weapons.PISTOL || weapon == Weapons.CHAIN_HOOK
                            || weapon == Weapons.LASER_GUN || weapon == Weapons.PORTAL_GUN
                            || weapon == Weapons.ROCKET || weapon == Weapons.TESLA_COIL ? 19f
                    : (weapon == Weapons.BOW ? 19.5f : (armLen * 0.76f + whipReach))));
            if (skillCastT > 0f) {
                float u = skillCastT / 0.24f;
                holdDist += 4.5f * u;
                attackLean += sign * 3.0f * u;
            }
            float holdDrop = (weapon == Weapons.PISTOL || weapon == Weapons.BOW
                    || weapon == Weapons.CHAIN_HOOK || weapon == Weapons.LASER_GUN
                    || weapon == Weapons.PORTAL_GUN || weapon == Weapons.ROCKET
                    || weapon == Weapons.TESLA_COIL) ? 3.5f
                    : (whipSlashT > 0f || skillCastT > 0f ? 4f : 7.5f - breath * 0.55f);
            handXr = shoulderX + holdDist * (float) Math.cos(weaponAngle);
            handYr = shoulderY + holdDrop + holdDist * (float) Math.sin(weaponAngle);
        }

        float gazeX = Math.max(-1f, Math.min(1f, aimX)) * 1.1f;
        float gazeY = Math.max(-1f, Math.min(1f, aimY)) * 0.9f;
        float nkX = wobX + lean * 1.25f + attackLean * 0.35f + gazeX;
        float nkY = neckY + wobY + gazeY;
        pose(Ragdoll.HIPS, 0f, hipY, squash);
        pose(Ragdoll.CHEST, shoulderX, shoulderY, squash);
        pose(Ragdoll.HEAD, nkX, nkY - HEAD_RADIUS + 4f, squash);

        float armSwing = (float) Math.sin(walkPhase + (float) Math.PI) * 6.5f * stride;
        float armBob = (float) Math.cos(walkPhase + (float) Math.PI) * 1.6f * stride
                - breath * 0.6f * (1f - stride);
        if (mantleT > 0f) {
            // Plant hands on the platform lip and tuck knees up during the climb.
            float u = 1f - (mantleT / MANTLE_DUR);
            float grip = 1f - smoothstep(0.55f, 1f, u);
            float edgeLx = (mantleEdgeX - x) * grip + (shoulderX + facing * 10f) * (1f - grip);
            float edgeLy = (mantleEdgeY - y) * grip + (shoulderY + 10f) * (1f - grip);
            arm(Ragdoll.ELBOW_L, Ragdoll.HAND_L,
                    shoulderX, shoulderY, edgeLx - facing * 3f, edgeLy, 1f);
            arm(Ragdoll.ELBOW_R, Ragdoll.HAND_R,
                    shoulderX, shoulderY, edgeLx + facing * 3f, edgeLy, 1f);
            float tuck = (float) Math.sin(u * Math.PI) * 10f;
            pose(Ragdoll.KNEE_L, facing * 7f, hipY + 8f - tuck * 0.45f, 1f);
            pose(Ragdoll.FOOT_L, -facing * 3f, FEET - tuck, 1f);
            pose(Ragdoll.KNEE_R, facing * 9f, hipY + 6f - tuck * 0.55f, 1f);
            pose(Ragdoll.FOOT_R, facing * 2f, FEET - tuck * 0.85f, 1f);
            return;
        }

        // Weapon-specific off-hand (HAND_L) grip & stance interaction.
        float wx = (float) Math.cos(weaponAngle);
        float wy = (float) Math.sin(weaponAngle);
        if (shieldOn) {
            // Braced two-arm guard behind the projected Aegis barrier.
            handXl = shoulderX + wx * 12f;
            handYl = shoulderY + 2f + wy * 9f;
            offHandWeaponAngle = weaponAngle - sign * 0.5f;
        } else {
            switch (weapon) {
                case Weapons.SPEAR:
                case Weapons.SCYTHE:
                case Weapons.TRIDENT:
                case Weapons.TWINBLADE:
                case Weapons.VORTEX_BLADE:
                    // Forward grip hand guides the mid-shaft while HAND_R anchors the butt.
                    handXl = handXr + wx * 12.5f;
                    handYl = handYr + wy * 12.5f;
                    break;
                case Weapons.HAMMER:
                case Weapons.BATTLE_GUITAR:
                case Weapons.FLAIL:
                case Weapons.PICKAXE:
                case Weapons.UMBRELLA:
                case Weapons.PAINT_BRUSH:
                case Weapons.CHAINSAW:
                case Weapons.WRENCH:
                case Weapons.BELL:
                    // Two-handed heavy haft / parasol / guitar / chainsaw / pipe-wrench / bell grip.
                    handXl = handXr + wx * 9.5f;
                    handYl = handYr + wy * 9.5f;
                    break;
                case Weapons.SWORD:
                case Weapons.KATANA:
                case Weapons.ENERGY_BLADE:
                    // Two-handed longsword/katana/saber pommel grip driving slashes & parries.
                    handXl = handXr - wx * 7.5f;
                    handYl = handYr - wy * 7.5f + 1.5f;
                    break;
                case Weapons.ICE_STAFF:
                case Weapons.SCEPTER:
                case Weapons.METEOR_STAFF:
                    // Two-handed arcane staff grip bracing the lower crystal shaft.
                    handXl = handXr - wx * 8.5f;
                    handYl = handYr - wy * 8.5f + 1.8f;
                    break;
                case Weapons.DUAL_SABERS:
                case Weapons.TONFA: {
                    // True dual-wielding: off-hand saber/tonfa slashes in a twin/crossing arc.
                    float offSwing = attacking
                            ? sign * (0.68f * windupAmt - 1.42f * strikeAmt)
                            : (-sign * 0.52f - whipOffset * 0.85f);
                    offHandWeaponAngle = baseAngle + offSwing;
                    float lReach = attacking ? 21f : 16.5f;
                    handXl = shoulderX + (float) Math.cos(offHandWeaponAngle) * lReach;
                    handYl = shoulderY + 5f + (float) Math.sin(offHandWeaponAngle) * lReach;
                    break;
                }
                case Weapons.BOW: {
                    // HAND_R holds the riser out front; HAND_L is the drawing
                    // hand, and it rides the string nock exactly. At brace the
                    // hand sits on the grip; while the bow loads it hauls back;
                    // when the arrow leaves the string snaps out from under it.
                    // The artwork reads the same value, so hand and string
                    // never drift apart.
                    float flex = bowLimbFlex();
                    float back = 3f + BOW_STRING_TRAVEL * flex;
                    handXl = handXr - wx * back;
                    handYl = handYr - wy * back + 1f;
                    break;
                }
                case Weapons.PISTOL:
                case Weapons.CHAIN_HOOK:
                case Weapons.PORTAL_GUN:
                case Weapons.LASER_GUN:
                    // Two-handed tactical Weaver support grip underneath the frame/launcher.
                    handXl = handXr - wx * 3.2f;
                    handYl = handYr + 2.8f;
                    break;
                case Weapons.CROSSBOW:
                case Weapons.SNIPER:
                case Weapons.FLAMETHROWER:
                case Weapons.ROCKET:
                    // Fore-stock support hand bracing the rifle/crossbow/torch/RPG tube.
                    handXl = handXr + wx * 7.5f;
                    handYl = handYr + wy * 7.5f + 1.6f;
                    break;
                case Weapons.FIST:
                case Weapons.GAUNTLETS:
                case Weapons.HOVER_BOOTS:
                case Weapons.TITAN_GAUNTLET:
                    // Martial-arts guard + alternating left jab / right cross.
                    if (attacking && punchHand == 1) {
                        float jabLen = 19f - 5f * windupAmt + 13f * strikeAmt;
                        offHandWeaponAngle = weaponAngle;
                        handXl = shoulderX + wx * jabLen;
                        handYl = shoulderY + wy * jabLen;
                    } else {
                        handXl = shoulderX + sign * 11f + armSwing * 0.35f;
                        handYl = shoulderY + 4f + armBob * 0.5f;
                    }
                    break;
                case Weapons.BLINK_DAGGER:
                    // Shinobi reverse-balance counter-pose.
                    handXl = shoulderX - sign * 9.5f + armSwing * 0.65f;
                    handYl = shoulderY + 6.5f + armBob * 0.8f;
                    break;
                default:
                    // Balanced martial counter-arm for Kunai / Wand / Bomb / Boomerang.
                    handXl = shoulderX - sign * 8.5f + armSwing * 0.7f;
                    handYl = shoulderY + 9.5f + armBob;
                    break;
            }
        }
        // Keep HAND_L within natural anatomical shoulder reach (allowing full jab extension).
        float maxLDist = (attacking && punchHand == 1 && isFistStyle()) ? 32f : 23f;
        float ldx = handXl - shoulderX;
        float ldy = handYl - shoulderY;
        float lDist = (float) Math.sqrt(ldx * ldx + ldy * ldy);
        if (lDist > maxLDist) {
            float k = maxLDist / lDist;
            handXl = shoulderX + ldx * k;
            handYl = shoulderY + ldy * k;
        }

        arm(Ragdoll.ELBOW_L, Ragdoll.HAND_L, shoulderX, shoulderY, handXl, handYl, squash);
        arm(Ragdoll.ELBOW_R, Ragdoll.HAND_R, shoulderX, shoulderY, handXr, handYr, squash);

        float bendDir = Math.abs(vx) > 35f ? (vx >= 0f ? 1f : -1f) : sign;
        legPose(Ragdoll.KNEE_L, Ragdoll.FOOT_L, 1, stride, sign, bendDir, hipY, squash);
        legPose(Ragdoll.KNEE_R, Ragdoll.FOOT_R, -1, stride, sign, bendDir, hipY, squash);
    }

    private static float smoothstep(float a, float b, float value) {
        float t = Math.max(0f, Math.min(1f, (value - a) / (b - a)));
        return t * t * (3f - 2f * t);
    }

    private void pose(int i, float lx, float ly, float squash) {
        poseX[i] = x + lx;
        // Squash around the feet so crouching never makes the soles float.
        poseY[i] = y + FEET + (ly - FEET) * squash;
    }

    private void arm(int elbow, int hand, float sx, float sy, float hx, float hy, float squash) {
        // 2-bone elbow IK: bends naturally downward/back instead of telescoping flat.
        float dx = hx - sx;
        float dy = hy - sy;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        float ex;
        float ey;
        if (dist < 0.5f) {
            ex = sx - facing * 5f;
            ey = sy + 7f;
        } else {
            float half = Math.min(11.2f, dist * 0.5f);
            float bend = (float) Math.sqrt(Math.max(0f, 11.2f * 11.2f - half * half)) * 0.68f;
            // Perpendicular that points downward (ny >= 0) so elbows never hyperextend upward.
            float nx = -dy / dist;
            float ny = dx / dist;
            if (ny < 0f) {
                nx = -nx;
                ny = -ny;
            }
            ex = sx + dx * 0.5f + nx * bend;
            ey = sy + dy * 0.5f + ny * bend;
        }
        pose(hand, hx, hy, squash);
        pose(elbow, ex, ey, squash);
    }

    private void legPose(int knee, int foot, int side, float stride, float sign,
                         float bendDir, float hipY, float squash) {
        float footX;
        float footY;
        if (!onGround && !dead) {
            // Athletic airborne jump tuck on ascent, poised split on descent.
            boolean rising = vy < -60f;
            if (side > 0) {
                footX = sign * (rising ? 9.2f : 8.2f);
                footY = FEET - (rising ? 9.0f : 3.5f);
            } else {
                footX = -sign * (rising ? 8.6f : 7.4f);
                footY = FEET - (rising ? 2.8f : 1.4f);
            }
        } else {
            // Asymmetric martial-arts fighting stance at rest, blending into an
            // elliptical sprint gait where the forward-swinging foot lifts clear.
            float stanceX = side > 0 ? sign * 7.8f : -sign * 7.2f;
            float phase = walkPhase + (side > 0 ? 0f : (float) Math.PI);
            float runX = (float) Math.sin(phase) * 15.0f * stride;
            float lift = Math.max(0f, (float) Math.cos(phase)) * 6.5f * stride;
            footX = stanceX * (1f - stride * 0.65f) + runX;
            footY = FEET - lift;
        }

        // Exact 2-bone forward knee IK matching Ragdoll's thigh (14.4) + shin (11.6)
        // rest lengths so standing pose error stays tiny while knees flex naturally.
        final float l1 = 14.4f;
        final float l2 = 11.6f;
        float dx = footX;
        float dy = footY - hipY;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d > 25.6f) {
            float k = 25.6f / d;
            dx *= k;
            dy *= k;
            footX = dx;
            footY = hipY + dy;
            d = 25.6f;
        } else if (d < 4.0f) {
            d = 4.0f;
        }
        float a = (l1 * l1 - l2 * l2 + d * d) / (2f * d);
        float h = (float) Math.sqrt(Math.max(0f, l1 * l1 - a * a));
        float mx = dx * (a / d);
        float my = hipY + dy * (a / d);
        float nx = bendDir >= 0f ? (dy / d) : (-dy / d);
        float ny = bendDir >= 0f ? (-dx / d) : (dx / d);
        float kneeX = mx + nx * h;
        float kneeY = my + ny * h;
        pose(knee, kneeX, kneeY, squash);
        pose(foot, footX, footY, squash);
    }

    /** Set for one frame when the fighter touches down; consumed by Game. */
    public boolean landed;

    private float headExtent() {
        return crouch ? CROUCH_HEAD : HEAD;
    }

    private float weaponSpeedScale() {
        switch (weapon) {
            case Weapons.FIST:
            case Weapons.KUNAI:
            case Weapons.DUAL_SABERS:
            case Weapons.KATANA:
            case Weapons.BLINK_DAGGER:
            case Weapons.TONFA:
                return 1.04f;
            case Weapons.GAUNTLETS:
                return 1.02f;
            case Weapons.ROCKET:
                return 0.95f;
            case Weapons.HAMMER:
            case Weapons.BOMB:
            case Weapons.SCYTHE:
                return 0.93f;
            default:
                return 1.0f;
        }
    }

    private void collide(Maps.Arena arena, float dt, boolean wasGround) {
        float bottom = y + FEET;
        float head = headExtent();
        float top = y - head;
        float left = x - HALF_W;
        float right = x + HALF_W;

        // Pass 1: standard landings on platform tops (carrying riders on moving ledges).
        for (int i = 0; i < arena.platforms.size(); i++) {
            Maps.Platform pl = arena.platforms.get(i);
            RectF r = pl.r;
            boolean overlapX = right > r.left + 2 && left < r.right - 2;
            float snapDown = wasGround && pl.dy > 0f ? pl.dy + 2.5f : 0f;
            if (overlapX && vy >= 0 && prevBottom <= r.top + 8 + Math.max(0f, -pl.dy)
                    && bottom >= r.top - snapDown) {
                y = r.top - FEET;
                x += pl.dx;
                vy = 0;
                onGround = true;
                groundStyle = pl.style;
                prevBottom = y + FEET;
                bottom = y + FEET;
                top = y - head;
                left = x - HALF_W;
                right = x + HALF_W;
            }
        }

        // Motorized conveyor belts slide grounded fighters along the belt lane.
        if (onGround && !arena.conveyors.isEmpty()) {
            for (int i = 0, n = arena.conveyors.size(); i < n; i++) {
                Maps.Conveyor cv = arena.conveyors.get(i);
                if (right > cv.x + 2f && left < cv.x + cv.w - 2f
                        && Math.abs(bottom - cv.y) <= 5f) {
                    x += cv.speed * dt;
                    left = x - HALF_W;
                    right = x + HALF_W;
                    break; // one belt at a time — overlapping belts must not double-add
                }
            }
        }

        // Pass 2: if still airborne, check whether hands/shins catch a platform
        // lip so jumping into or brushing an edge climbs onto it instead of
        // falling or bouncing into hazards.
        if (!onGround && tryGrabLedge(arena)) {
            return;
        }

        // Pass 3: solid ceilings and deep side walls on non-one-way geometry.
        for (int i = 0; i < arena.platforms.size(); i++) {
            RectF r = arena.platforms.get(i).r;
            boolean oneWay = r.height() <= 32f;
            if (oneWay) {
                continue;
            }
            boolean overlapX = right > r.left + 2 && left < r.right - 2;
            if (overlapX && vy < 0 && prevTop >= r.bottom - 8 && top <= r.bottom) {
                y = r.bottom + head;
                vy = 40;
                top = y - head;
                bottom = y + FEET;
                continue;
            }
            boolean overlapY = bottom > r.top + 6 && top < r.bottom - 6;
            if (overlapY) {
                if (x < r.centerX() && right > r.left && left < r.right) {
                    x = r.left - HALF_W;
                    vx = Math.min(0, vx) - 30;
                } else if (x >= r.centerX() && left < r.right && right > r.left) {
                    x = r.right + HALF_W;
                    vx = Math.max(0, vx) + 30;
                }
            }
        }
    }

    private boolean tryGrabLedge(Maps.Arena arena) {
        // Only catch an outer platform lip while descending (vy >= 0), never
        // while rising upward toward an overhead platform or passing up through
        // the middle of a one-way ledge (which used to feel like a teleport).
        // Hazard burn must not lock out the rescue. Every hazard tick routes
        // through damage(), which applies ordinary 0.22 s hit-stun, and this
        // gate used to read that as "too hurt to grab" -- so touching a pit
        // while falling past a lip meant no mantle at all, which is precisely
        // when the player needs it. A fighter burning in a hazard is allowed
        // to pull itself out; real combat hit-stun still blocks it.
        boolean onlyHazardBurn = hazardContactT > 0f && hurtT <= 0.28f;
        if (dead || down || mantleT > 0f || mantleCooldown > 0f
                || (hurtT > 0.08f && !onlyHazardBurn) || shieldHeld
                || vy < 0f || vy >= 980f) {
            return false;
        }
        for (int i = 0; i < arena.platforms.size(); i++) {
            Maps.Platform pl = arena.platforms.get(i);
            RectF r = pl.r;
            if (r.width() < 48f) {
                continue;
            }
            // Lip must sit between upper chest (y - 10) and shins (y + FEET - 4)
            // so the hands genuinely meet the ledge without warping 70+ px upward.
            if (r.top < y - 10f || r.top > y + FEET - 4f) {
                continue;
            }
            if (x < r.left && (x + HALF_W + 10f) >= r.left) {
                boolean wantsClimb = moveX > 0.08f || aimY < -0.25f
                        || (x + HALF_W + 5f) >= r.left;
                if (wantsClimb) {
                    float tx = Math.min(r.right - HALF_W, r.left + HALF_W + 6f);
                    float ty = r.top - FEET;
                    if (hasHeadroom(arena, tx, ty, pl)) {
                        startMantle(pl, r.left, r.top, tx, ty, 1);
                        groundStyle = pl.style;
                        return true;
                    }
                }
            } else if (x > r.right && (x - HALF_W - 10f) <= r.right) {
                boolean wantsClimb = moveX < -0.08f || aimY < -0.25f
                        || (x - HALF_W - 5f) <= r.right;
                if (wantsClimb) {
                    float tx = Math.max(r.left + HALF_W, r.right - HALF_W - 6f);
                    float ty = r.top - FEET;
                    if (hasHeadroom(arena, tx, ty, pl)) {
                        startMantle(pl, r.right, r.top, tx, ty, -1);
                        groundStyle = pl.style;
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean hasHeadroom(Maps.Arena arena, float tx, float ty, Maps.Platform target) {
        if (ty - HEAD < arena.bounds.top) {
            return false;
        }
        for (int i = 0; i < arena.platforms.size(); i++) {
            Maps.Platform other = arena.platforms.get(i);
            if (other == target || other.r.height() <= 32f) {
                continue;
            }
            RectF r = other.r;
            if (tx + HALF_W - 2f > r.left && tx - HALF_W + 2f < r.right
                    && ty + FEET - 2f > r.top && ty - HEAD + 2f < r.bottom) {
                return false;
            }
        }
        return true;
    }

    private void startMantle(Maps.Platform pl, float edgeX, float edgeY, float targetX, float targetY, int dir) {
        mantleT = MANTLE_DUR;
        mantlePlatform = pl;
        mantleStartX = x;
        mantleStartY = y;
        mantleEdgeX = edgeX;
        mantleEdgeY = edgeY;
        mantleTargetX = targetX;
        mantleTargetY = targetY;
        facing = dir >= 0 ? 1 : -1;
        vx = 0f;
        vy = 0f;
        ledgeClimbed = true;
    }

    public void reset(float nx, float ny) {
        x = nx;
        y = ny;
        vx = 0;
        vy = 0;
        health = maxHealth;
        shield = maxShield;
        shieldDelay = 0f;
        shieldHitT = 0f;
        passiveBlockCd = 0f;
        shieldBroken = false;
        mantleT = 0f;
        mantlePlatform = null;
        mantleCooldown = 0f;
        ledgeClimbed = false;
        groundStyle = 0;
        gravityScale = 1f;
        kooutMode = false;
        kooutDamage = 0f;
        hideHealthBar = false;
        dead = false;
        deadT = 0;
        body = null;
        limp = 0f;
        justDied = false;
        down = false;
        downT = 0f;
        justDown = false;
        iframes = 0f;
        poise = 0f;
        poiseT = 0f;
        wobX = 0;
        wobY = 0;
        wobVx = 0;
        wobVy = 0;
        attacking = false;
        attackT = 0;
        cooldown = 0;
        abilityT = 0f;
        skillDashT = 0f;
        skillGroundSafe = false;
        skillFlashT = 0f;
        skillCastT = 0f;
        skillArmorT = 0f;
        queuedSkillT = 0f;
        potionCycle = 0;
        clearWeaponProperties();
        propertyHitJoint = Ragdoll.CHEST;
        bombTagHaste = false;
        goldenFists = false;
        grimoireCycle = 0;
        weaponAngle = facing >= 0 ? 0f : (float) Math.PI;
        offHandWeaponAngle = weaponAngle - (facing >= 0 ? 0.5f : -0.5f);
        whipOffset = 0f;
        whipVel = 0f;
        bladeAngVel = 0f;
        whipSlashT = 0f;
        whipHitCd = 0f;
        allowStickWhip = true;
        hasPrevBaseAim = false;
        prevRenderedAngle = weaponAngle;
        trailCount = 0;
        feelEchoT = feelEchoDuration = 0f;
        if (feelRig != null) feelRig.reset();
        characterRig.reset();
        prevWeaponPoseValid = false;
        hurtT = 0;
        impulseT = 0f;
        reloadT = 0f;
        spawnT = 0.9f;
        flashT = 0;
        onGround = true;
        weapon = Weapons.FIST;
        ammo = -1;
        crouch = false;
        shieldOn = false;
        hitThisSwing = false;
        firedThisSwing = false;
        bowDraw = 0f;
        bowReleaseT = 99f;
        shotT = 99f;
        flailLag = 0f;
        flailLagVel = 0f;
        flailAngleValid = false;
        yoyoOut = 0f;
        yoyoSpin = 0f;
        hazardContacted = null;
        hazardContactT = 0f;
        hazardEntryStunned = false;
        yoyoLoopT = 99f;
        moveX = 0f;
        aimX = facing >= 0 ? 1f : -1f;
        aimY = 0f;
        jumpQueued = false;
        jumpBufferT = 0f;
        jumpCutT = 0f;
        jumpInputTracked = false;
        jumpInputHeld = false;
        jumpedThisFrame = false;
        attackQueued = false;
        shieldHeld = false;
        landed = false;
        landSquashT = 0f;
        portalCd = 0f;
        bumperCd = 0f;
        laserZapCd = 0f;
        sawHitCd = 0f;
        evadeT = 0f;
        evadeCd = 0f;
        evadeGroundSafe = false;
        airEvadeUsed = false;
        evadeRewarded = false;
        counterSurgeT = 0f;
        for (int gi = 0; gi < GHOST_CAP; gi++) {
            ghostAlpha[gi] = 0f;
        }
        scarfInit = false;
        coyote = 0f;
        walkPhase = 0f;
        swingBoost = 0f;
        prevBottom = y + FEET;
        prevTop = y - headExtent();
        // burstReady is deliberately preserved: mid-round respawns must not
        // refresh the once-per-round breaker. Game.grantRoundBursts() is the
        // only place that arms it for a new round/wave/match.
        burstT = 0f;
        lastHitBy = -1;
        lastHitT = 0f;
        justGuardT = 0f;
        perfectGuardFlashT = 0f;
        recentShieldT = 0f;
        prevShieldOn = false;
        comboHitsTaken = 0;
        comboResetT = 0f;
    }

    // ---------------------------------------------------------------- drawing

    public void draw(Painter g) {
        if (body == null) {
            // menus (e.g. the Customize preview) draw a fighter that never ticks,
            // so it has no simulated body to draw from
            drawLocal(g);
            return;
        }
        drawBody(g);
    }

    /** Draw the shared clean stickman model from either live or pose joints. */
    private void drawBody(Painter g) {
        drawImpactEcho(g);
        drawEvadeAfterimages(g);
        int bodyColor = propertyBodyColor(flashT > 0f ? 0xFFFFFFFF : color);
        boolean ghost = (spawnT > 0f && ((int) (spawnT * 20f) % 2 == 0))
                || (iframes > 0f && evadeT <= 0f && ((int) (iframes * 20f) % 2 == 0));
        int outline = outlineColor(bodyColor);
        float op = ghost ? (120f / 255f) : 1f;
        if (ghost) {
            g.alpha(120);
        }
        float[] jx = visualJointsX(body.x);
        float[] jy = visualJointsY(body.y);
        characterRig.apply(this, body.x, body.y, jx, jy, visualContactActive());
        drawSkeletonBase(g, jx, jy, bodyColor, outline);
        g.reset();
        drawSlashTrail(g, op);
        drawOffHandWeapon(g, jx[Ragdoll.HAND_L], jy[Ragdoll.HAND_L], op);
        drawWeapon(g, jx[Ragdoll.HAND_R], jy[Ragdoll.HAND_R],
                jx[Ragdoll.HAND_L], jy[Ragdoll.HAND_L], op);
        if (ghost) {
            g.alpha(120);
        }
        drawForegroundGrip(g, jx, jy, bodyColor, outline);
        drawPropertyEffects(g, jx, jy);
        if (counterSurgeT > 0f) {
            int surgeA = Math.min(220, (int) (counterSurgeT * 340f));
            g.circle(jx[Ragdoll.HAND_R], jy[Ragdoll.HAND_R], 8.2f,
                    Painter.withAlpha(0xFF38BDF8, surgeA / 2));
            g.circle(jx[Ragdoll.HAND_L], jy[Ragdoll.HAND_L], 7.0f,
                    Painter.withAlpha(0xFFFFD166, surgeA / 2));
        }
        if (shieldOn && shield > 0f) {
            drawShield(g, (jx[Ragdoll.CHEST] + jx[Ragdoll.HIPS]) * 0.5f,
                    (jy[Ragdoll.CHEST] + jy[Ragdoll.HIPS]) * 0.5f);
        }
        if (perfectGuardFlashT > 0f) {
            float u = perfectGuardFlashT / 0.32f;
            int pgA = (int)(u * 175f);
            float rad = 19f + (1f - Math.max(0f, u)) * 16f;
            float cx2 = (jx[Ragdoll.CHEST] + jx[Ragdoll.HIPS]) * 0.5f;
            float cy2 = (jy[Ragdoll.CHEST] + jy[Ragdoll.HIPS]) * 0.5f;
            g.circle(cx2, cy2, rad, Painter.withAlpha(0xFFFFE38A, pgA));
            g.circle(cx2, cy2, rad * 0.62f, Painter.withAlpha(0xFFFFFFFF, (int)(u * 110f)));
        }
        if (burstT > 0f) {
            float bu = burstT / 0.42f;
            int ba = (int)(bu * 150f);
            float cx2 = (jx[Ragdoll.CHEST] + jx[Ragdoll.HIPS]) * 0.5f;
            float cy2 = (jy[Ragdoll.CHEST] + jy[Ragdoll.HIPS]) * 0.5f - 6f;
            g.circle(cx2, cy2, 23f + (1f - bu) * 18f, Painter.withAlpha(0xFF8FF0FF, ba));
        }
        // Burst ready indicator: small cyan pip above health bar when available
        if (burstReady && !dead && !down && spawnT <= 0f) {
            float hx = jx[Ragdoll.HEAD];
            float hy = jy[Ragdoll.HEAD] - 38f;
            g.circle(hx, hy, 4.2f, 0xFF00E5FF);
            g.circle(hx, hy, 2.0f, 0xFFFFFFFF);
        }
        g.reset();
        drawHealthBar(g, jx[Ragdoll.HEAD], jy[Ragdoll.HEAD]);
    }

    /** Graded impact punctuation without freezing clocks, input or hit windows. */
    private void drawImpactEcho(Painter g) {
        if (feelEchoT <= 0f || feelEchoDuration <= 0f || feel == null || feel.reduceEffects) return;
        int a = (int) (80f * feelEchoT / feelEchoDuration);
        int c = Painter.withAlpha(color, a);
        g.circle(feelEchoX[Ragdoll.HEAD], feelEchoY[Ragdoll.HEAD], HEAD_RADIUS, c);
        g.stroke(feelEchoX[Ragdoll.HEAD], feelEchoY[Ragdoll.HEAD],
                feelEchoX[Ragdoll.CHEST], feelEchoY[Ragdoll.CHEST], 4f, c);
        g.stroke(feelEchoX[Ragdoll.CHEST], feelEchoY[Ragdoll.CHEST],
                feelEchoX[Ragdoll.HIPS], feelEchoY[Ragdoll.HIPS], 4f, c);
        g.stroke(feelEchoX[Ragdoll.CHEST], feelEchoY[Ragdoll.CHEST],
                feelEchoX[Ragdoll.HAND_R], feelEchoY[Ragdoll.HAND_R], 3f, c);
        g.stroke(feelEchoX[Ragdoll.HIPS], feelEchoY[Ragdoll.HIPS],
                feelEchoX[Ragdoll.FOOT_L], feelEchoY[Ragdoll.FOOT_L], 3f, c);
        g.stroke(feelEchoX[Ragdoll.HIPS], feelEchoY[Ragdoll.HIPS],
                feelEchoX[Ragdoll.FOOT_R], feelEchoY[Ragdoll.FOOT_R], 3f, c);
    }

    /** Renders up to 3 zero-allocation translucent phantom afterimages behind an evading stickman. */
    private void drawEvadeAfterimages(Painter g) {
        int baseTint = counterSurgeT > 0f ? 0xFFFFD166 : 0xFF38BDF8;
        int ghostCol = Painter.mix(color, baseTint, 0.62f);
        for (int i = GHOST_CAP - 1; i >= 0; i--) {
            float a = ghostAlpha[i];
            if (a <= 0.04f) continue;
            int alpha = Math.min(135, (int) (a * 145f));
            int col = Painter.withAlpha(ghostCol, alpha);
            float gx = ghostX[i];
            float gy = ghostY[i];
            float dir = evadeDir;
            g.circle(gx + dir * 6f, gy - 25f, 8.8f, col);
            g.stroke(gx + dir * 4f, gy - 17f, gx - dir * 2f, gy + 6f, 4.8f, col);
            g.stroke(gx + dir * 3f, gy - 12f, gx - dir * 13f, gy - 4f, 3.4f, col);
            g.stroke(gx + dir * 3f, gy - 12f, gx + dir * 15f, gy - 6f, 3.4f, col);
            g.stroke(gx - dir * 2f, gy + 6f, gx - dir * 14f, gy + 26f, 3.8f, col);
            g.stroke(gx - dir * 2f, gy + 6f, gx + dir * 12f, gy + 24f, 3.8f, col);
        }
        if (evadeT > 0f && ghostAlpha[0] > 0.04f) {
            int alpha = feel != null && feel.reduceEffects ? 40 : 100;
            g.stroke(ghostX[0] - evadeDir * 12f, ghostY[0] + 5f,
                    x - evadeDir * 8f, y + 5f, 1.6f,
                    Painter.withAlpha(baseTint, alpha));
        }
    }

    /** Same joint renderer for the customize preview; no separate cartoon pose. */
    private void drawLocal(Painter g) {
        poseNow();
        int bodyColor = propertyBodyColor(flashT > 0f ? 0xFFFFFFFF : color);
        boolean ghost = (spawnT > 0f && ((int) (spawnT * 20f) % 2 == 0))
                || (iframes > 0f && ((int) (iframes * 20f) % 2 == 0));
        int outline = outlineColor(bodyColor);
        float op = ghost ? (120f / 255f) : 1f;
        if (ghost) {
            g.alpha(120);
        }
        float[] jx = visualJointsX(poseX);
        float[] jy = visualJointsY(poseY);
        characterRig.apply(this, poseX, poseY, jx, jy, visualContactActive());
        drawSkeletonBase(g, jx, jy, bodyColor, outline);
        g.reset();
        drawSlashTrail(g, op);
        drawOffHandWeapon(g, jx[Ragdoll.HAND_L], jy[Ragdoll.HAND_L], op);
        drawWeapon(g, jx[Ragdoll.HAND_R], jy[Ragdoll.HAND_R],
                jx[Ragdoll.HAND_L], jy[Ragdoll.HAND_L], op);
        if (ghost) {
            g.alpha(120);
        }
        drawForegroundGrip(g, jx, jy, bodyColor, outline);
        drawPropertyEffects(g, jx, jy);
        if (shieldOn && shield > 0f) {
            drawShield(g, (jx[Ragdoll.CHEST] + jx[Ragdoll.HIPS]) * 0.5f,
                    (jy[Ragdoll.CHEST] + jy[Ragdoll.HIPS]) * 0.5f);
        }
        if (perfectGuardFlashT > 0f) {
            float u = perfectGuardFlashT / 0.32f;
            int pgA = (int)(u * 175f);
            float rad = 19f + (1f - Math.max(0f, u)) * 16f;
            float cx2 = (jx[Ragdoll.CHEST] + jx[Ragdoll.HIPS]) * 0.5f;
            float cy2 = (jy[Ragdoll.CHEST] + jy[Ragdoll.HIPS]) * 0.5f;
            g.circle(cx2, cy2, rad, Painter.withAlpha(0xFFFFE38A, pgA));
            g.circle(cx2, cy2, rad * 0.62f, Painter.withAlpha(0xFFFFFFFF, (int)(u * 110f)));
        }
        g.reset();
        drawHealthBar(g, jx[Ragdoll.HEAD], jy[Ragdoll.HEAD]);
    }

    private void drawSkeletonBase(Painter g, float[] jx, float[] jy, int bodyColor, int outline) {
        if (!scarfInit) {
            stepScarf(1f / 60f);
        }
        drawBackGear(g, jx, jy, outline);

        // Athletic legs + directional martial-arts boots.
        bone(g, jx[Ragdoll.HIPS], jy[Ragdoll.HIPS],
                jx[Ragdoll.KNEE_L], jy[Ragdoll.KNEE_L], 3.4f, bodyColor, outline);
        bone(g, jx[Ragdoll.KNEE_L], jy[Ragdoll.KNEE_L],
                jx[Ragdoll.FOOT_L], jy[Ragdoll.FOOT_L], 2.9f, bodyColor, outline);
        bone(g, jx[Ragdoll.HIPS], jy[Ragdoll.HIPS],
                jx[Ragdoll.KNEE_R], jy[Ragdoll.KNEE_R], 3.4f, bodyColor, outline);
        bone(g, jx[Ragdoll.KNEE_R], jy[Ragdoll.KNEE_R],
                jx[Ragdoll.FOOT_R], jy[Ragdoll.FOOT_R], 2.9f, bodyColor, outline);

        int sign = facing >= 0 ? 1 : -1;
        float flx = jx[Ragdoll.FOOT_L];
        float fly = jy[Ragdoll.FOOT_L];
        float frx = jx[Ragdoll.FOOT_R];
        float fry = jy[Ragdoll.FOOT_R];
        bone(g, flx - sign * 1.4f, fly, flx + sign * 4.4f, fly, 2.7f, bodyColor, outline);
        bone(g, frx - sign * 1.4f, fry, frx + sign * 4.4f, fry, 2.7f, bodyColor, outline);
        if (weapon == Weapons.HOVER_BOOTS) {
            int bootCol = Weapons.DEFS[Weapons.HOVER_BOOTS].color;
            g.rrect(flx - 4.5f, fly - 5.5f, 10.5f, 7.5f, 2.4f, outline);
            g.rrect(flx - 3.5f, fly - 4.5f, 8.5f, 5.5f, 2.0f, bootCol);
            g.rrect(frx - 4.5f, fry - 5.5f, 10.5f, 7.5f, 2.4f, outline);
            g.rrect(frx - 3.5f, fry - 4.5f, 8.5f, 5.5f, 2.0f, bootCol);
            if (!onGround || attacking) {
                g.circle(flx, fly + 4.5f, 3.2f, 0xCC51E5FF);
                g.circle(frx, fry + 4.5f, 3.2f, 0xCCFFD166);
            }
        }

        // Tapered V-torso, subtle shoulder breadth, and accented martial-arts belt.
        float cx = jx[Ragdoll.CHEST];
        float cy = jy[Ragdoll.CHEST];
        float hipX = jx[Ragdoll.HIPS];
        float hipY = jy[Ragdoll.HIPS];
        float midX = (cx + hipX) * 0.5f;
        float midY = (cy + hipY) * 0.5f;
        if (skillFlashT > 0f && !dead && !down) {
            float u = 1f - Math.min(1f, skillFlashT / 0.30f);
            float rad = 18f + u * 24f;
            int sc = Painter.withAlpha(Weapons.color(weapon), (int) ((1f - u) * 185f));
            g.line.setColor(sc);
            g.line.setStrokeWidth(3.2f);
            g.c.drawCircle(midX, midY, rad, g.line);
        } else if (abilityT <= 0f && !dead && !down && body != null && spawnT <= 0f) {
            float pulse = 3.8f + (float) Math.sin(anim * 7.5f) * 1.1f;
            g.circle(jx[Ragdoll.HAND_R], jy[Ragdoll.HAND_R], pulse + 2.4f,
                    Painter.withAlpha(Weapons.color(weapon), 75));
            g.circle(jx[Ragdoll.HAND_R], jy[Ragdoll.HAND_R], 1.9f, 0xCCFFD166);
        }
        bone(g, jx[Ragdoll.HEAD], jy[Ragdoll.HEAD], cx, cy, 3.2f, bodyColor, outline);
        bone(g, cx, cy, midX, midY, 4.3f, bodyColor, outline);
        bone(g, midX, midY, hipX, hipY, 3.4f, bodyColor, outline);
        bone(g, cx - 2.4f, cy + 0.5f, cx + 2.4f, cy + 0.5f, 3.2f, bodyColor, outline);
        g.stroke(hipX - 4.0f, hipY - 0.5f, hipX + 4.0f, hipY - 0.5f, 4.2f, outline);
        g.stroke(hipX - 3.6f, hipY - 0.5f, hipX + 3.6f, hipY - 0.5f, 2.4f, accent);

        // Off-arm sits behind the weapon shaft; lead arm wraps over in drawForegroundGrip().
        bone(g, cx, cy,
                jx[Ragdoll.ELBOW_L], jy[Ragdoll.ELBOW_L], 2.9f, bodyColor, outline);
        bone(g, jx[Ragdoll.ELBOW_L], jy[Ragdoll.ELBOW_L],
                jx[Ragdoll.HAND_L], jy[Ragdoll.HAND_L], 2.7f, bodyColor, outline);

        // A few lightweight costume details make the characters recognizable
        // while keeping all eight independently selectable headgear styles.
        int archetype = CharacterMotion.valid(character);
        if (archetype == CharacterMotion.EVERYDAY) {
            g.stroke(cx - 2.1f, cy + 3.2f, cx + 2.1f, cy + 3.2f, 1.5f,
                    Painter.mix(bodyColor, 0xFFFFFFFF, 0.45f));
        } else if (archetype == CharacterMotion.TRAINED) {
            g.stroke(cx - sign * 3.1f, cy + 2f, midX + sign * 2.4f, midY + 1f,
                    2.1f, Painter.mix(accent, 0xFFFFFFFF, 0.3f));
            g.circle(cx - sign * 2.1f, cy + 1f, 2.3f, accent);
        } else if (archetype == CharacterMotion.NINJA) {
            g.stroke(cx - sign * 3.5f, cy + 1.4f, hipX + sign * 2.4f, hipY - 1f,
                    3.1f, 0xFF283246);
            g.stroke(cx - sign * 3.5f, cy + 1.4f, hipX + sign * 2.4f, hipY - 1f,
                    1.2f, accent);
        }

        boolean fierce = attacking || whipSwinging() || shieldOn;
        drawCharacterHeadAndGear(g, scratchPath,
                jx[Ragdoll.HEAD], jy[Ragdoll.HEAD],
                sign, aimX, aimY,
                bodyColor, outline, accent, hair,
                dead || down, hurtT > 0.02f, fierce, 1f,
                feel != null && feel.realism && !attacking && !shieldOn && hurtT <= 0f
                        && ((anim + id * 0.91f) % 4.7f) < 0.09f);
        if (archetype == CharacterMotion.NINJA) {
            float nx = jx[Ragdoll.HEAD], ny = jy[Ragdoll.HEAD];
            // Lower-face mask: eyes, headgear and K.O. expression remain visible.
            g.stroke(nx - 5.8f, ny + 4.6f, nx + 5.8f, ny + 4.6f, 4.2f, 0xFF283246);
            g.stroke(nx - 3.5f, ny + 4.3f, nx + 3.5f, ny + 4.3f, 1.0f, accent);
        }
    }

    private void drawBackGear(Painter g, float[] jx, float[] jy, int outline) {
        int sign = facing >= 0 ? 1 : -1;
        float cx = jx[Ragdoll.CHEST];
        float cy = jy[Ragdoll.CHEST];
        float hx = jx[Ragdoll.HIPS];
        float hy = jy[Ragdoll.HIPS];
        switch (backGear) {
            case 1: { // Royal Cape (Verlet-driven billowing mantle + gold clasp)
                Path cape = scratchPath;
                cape.reset();
                float sx0 = cx - sign * 3.5f;
                float sy0 = cy - 1.5f;
                float ex = scarfInit ? scarfX[SCARF_NODES - 1] - sign * 6f : (hx - sign * 18f);
                float ey = scarfInit ? Math.max(hy + 12f, scarfY[SCARF_NODES - 1] + 8f) : (hy + 18f);
                float mx = scarfInit ? scarfX[2] - sign * 3f : (hx - sign * 10f);
                float my = scarfInit ? Math.max(cy + 8f, scarfY[2] + 4f) : (hy + 6f);
                cape.moveTo(sx0, sy0);
                cape.lineTo(mx, my);
                cape.lineTo(ex, ey);
                cape.lineTo(ex + sign * 11f, ey + 2.5f);
                cape.lineTo(hx + sign * 2f, hy + 2f);
                cape.close();
                g.path(cape, outline);
                g.stroke(sx0, sy0, ex, ey, 4.4f, accent);
                g.stroke(sx0 + sign * 2f, sy0 + 1f, ex + sign * 8f, ey + 1.5f, 5.2f,
                        Painter.mix(accent, 0xFF1E1B4B, 0.25f));
                g.circle(sx0 + sign * 1.5f, sy0 + 0.5f, 2.6f, 0xFFFFD166);
                break;
            }
            case 2: { // Angel Wings (articulated feathered wings that beat faster airborne)
                float flap = (float) Math.sin(anim * (onGround ? 4.2f : 11.5f)) * (onGround ? 3.5f : 8.5f);
                for (int side = -1; side <= 1; side += 2) {
                    float dir = side == -1 ? -sign : sign * 0.55f;
                    float wx = cx + dir * 20f;
                    float wy = cy - 11f - flap;
                    g.stroke(cx, cy - 1f, wx, wy, 5.2f, outline);
                    g.stroke(cx, cy - 1f, wx, wy, 3.4f, 0xFFF8FAFC);
                    g.stroke(wx * 0.45f + cx * 0.55f, (wy + cy) * 0.5f,
                            wx - dir * 3f, wy + 11f, 3.0f, 0xFFE0F2FE);
                    g.stroke(cx, cy + 2f, wx - dir * 6f, wy + 17f, 2.6f, 0xFFBAE6FD);
                }
                break;
            }
            case 3: { // Demon Wings (clawed obsidian/crimson bat wings)
                float flap = (float) Math.sin(anim * (onGround ? 3.8f : 10.5f)) * (onGround ? 3.0f : 7.5f);
                int memCol = Painter.mix(accent, 0xFF991B1B, 0.55f);
                for (int side = -1; side <= 1; side += 2) {
                    float dir = side == -1 ? -sign : sign * 0.50f;
                    float ax = cx + dir * 13f;
                    float ay = cy - 14f - flap;
                    float tx = cx + dir * 23f;
                    float ty = cy - 4f - flap * 0.6f;
                    Path wing = scratchPath;
                    wing.reset();
                    wing.moveTo(cx, cy);
                    wing.lineTo(ax, ay);
                    wing.lineTo(tx, ty);
                    wing.lineTo(cx + dir * 11f, cy + 9f);
                    wing.close();
                    g.path(wing, memCol);
                    g.stroke(cx, cy, ax, ay, 2.8f, outline);
                    g.stroke(ax, ay, tx, ty, 2.4f, outline);
                    g.circle(ax, ay, 2.0f, 0xFFFF6B35);
                }
                break;
            }
            case 4: { // Cyber Jetpack (twin thruster pods + plasma exhaust when airborne/dashing)
                float px = cx - sign * 6.5f;
                float py = cy - 3f;
                g.rrect(px - 4.5f, py, 9f, 15f, 2.8f, outline);
                g.rrect(px - 3.3f, py + 1.2f, 6.6f, 12.6f, 2.0f, 0xFF64748B);
                g.rect(px - 2.2f, py + 3.5f, 4.4f, 3.2f, 0xFF38BDF8);
                if (!onGround || attacking || Math.abs(vx) > 190f) {
                    float jetLen = 8f + ((int) (anim * 24f) % 3) * 3.5f;
                    g.stroke(px - 1.5f, py + 15f, px - sign * 2.5f, py + 15f + jetLen, 4.2f, 0xAA38BDF8);
                    g.stroke(px - 1.5f, py + 15f, px - sign * 1.5f, py + 15f + jetLen * 0.65f, 2.2f, 0xFFFFFFFF);
                }
                break;
            }
            case 5: { // Crossed Ronin Katana Scabbards
                g.stroke(cx - 11f, cy - 12f, hx + 9f, hy + 9f, 4.2f, outline);
                g.stroke(cx - 11f, cy - 12f, hx + 9f, hy + 9f, 2.4f, 0xFF334155);
                g.stroke(cx + 11f, cy - 12f, hx - 9f, hy + 9f, 4.2f, outline);
                g.stroke(cx + 11f, cy - 12f, hx - 9f, hy + 9f, 2.4f, 0xFF334155);
                g.circle(cx - 9f, cy - 10f, 2.5f, 0xFFFFD166);
                g.circle(cx + 9f, cy - 10f, 2.5f, 0xFFFFD166);
                break;
            }
            case 6: { // Raijin Thunder Ring (5 orbiting lightning drums behind shoulders)
                float r = 17.5f;
                float rcY = cy - 4f;
                for (int d = 0; d < 5; d++) {
                    float a = (float) (-Math.PI * 0.92 + d * (Math.PI * 0.46) + Math.sin(anim * 2.4f) * 0.08);
                    float dx = cx + (float) Math.cos(a) * r;
                    float dy = rcY + (float) Math.sin(a) * r;
                    g.circle(dx, dy, 4.1f, outline);
                    g.circle(dx, dy, 2.9f, 0xFFFFD166);
                    g.circle(dx, dy, 1.3f, 0xFF38BDF8);
                }
                break;
            }
            case 7: // Minimalist (only head ribbon if headgear has one)
                if (hair == 2 || hair == 5 || hair == 7) {
                    drawScarf(g, outline, jx, jy);
                }
                break;
            default: // 0: Classic Verlet Scarf
                drawScarf(g, outline, jx, jy);
                break;
        }
    }

    private void drawScarf(Painter g, int outline, float[] jx, float[] jy) {
        if (!scarfInit) return;
        boolean headRibbon = (hair == 2 || hair == 5 || hair == 7);
        int nodes = headRibbon ? SCARF_NODES : 4;
        int anchor = headRibbon ? Ragdoll.HEAD : Ragdoll.CHEST;
        float ax = jx[anchor] - (body == null ? poseX[anchor] : body.x[anchor]);
        float ay = jy[anchor] - (body == null ? poseY[anchor] : body.y[anchor]);
        int ribbonCol = hair == 7 ? Painter.mix(accent, 0xFFFFD166, 0.35f) : accent;
        int tipCol = Painter.mix(ribbonCol, 0xFFFFFFFF, 0.28f);
        for (int k = 0; k < nodes - 1; k++) {
            float w = (headRibbon ? 3.2f : 2.5f) - k * 0.42f;
            float a0 = 1f - k / (float) (nodes - 1);
            float a1 = 1f - (k + 1f) / (nodes - 1);
            float x0 = scarfX[k] + ax * a0, y0 = scarfY[k] + ay * a0;
            float x1 = scarfX[k + 1] + ax * a1, y1 = scarfY[k + 1] + ay * a1;
            g.stroke(x0, y0, x1, y1, w + 1.8f, outline);
            g.stroke(x0, y0, x1, y1, w, k == nodes - 2 ? tipCol : ribbonCol);
        }
        if (hair == 2) {
            // Keep both headband tails attached to the drawn (not physical) head.
            for (int k = 0; k < 3; k++) {
                float a0 = 1f - k / (float) (nodes - 1);
                float a1 = 1f - (k + 1f) / (nodes - 1);
                float ox0 = scarfX[k] + ax * a0;
                float oy0 = scarfY[k] + ay * a0 - k * 1.4f;
                float ox1 = scarfX[k + 1] + ax * a1;
                float oy1 = scarfY[k + 1] + ay * a1 - (k + 1) * 1.6f;
                g.stroke(ox0, oy0, ox1, oy1, 2.2f - k * 0.3f, ribbonCol);
            }
        }
    }

    /** Full-body tint belongs to the material on the target, not to the projectile sprite. */
    private int propertyBodyColor(int base) {
        if (flashT > 0f) return base;
        int result = base;
        if (sootT > 0f) {
            result = Painter.mix(result, 0xFF20242B, Math.min(0.34f, sootT * 0.22f));
        }
        if (paintT > 0f) {
            result = Painter.mix(result, paintColor, Math.min(0.38f, paintT * 0.20f));
        }
        if (acidT > 0f) {
            float pulse = 0.34f + 0.08f * (float) Math.sin(anim * 11f);
            result = Painter.mix(result, acidT < 0.55f ? 0xFF647A24 : 0xFF7CFF4F,
                    Math.min(0.58f, pulse + acidStrength * 0.08f));
        }
        if (chillT > 0f) {
            result = Painter.mix(result, 0xFF8BE9FD, Math.min(0.58f, chillT * 0.30f));
        } else if (burnT > 0f) {
            result = Painter.mix(result, 0xFFFF6B35, Math.min(0.50f, burnT * 0.30f));
        }
        if (plasmaFxT > 0f) {
            result = Painter.mix(result, 0xFF7DF9FF, Math.min(0.25f, plasmaFxT * 0.42f));
        }
        return result;
    }

    /**
     * Zero-allocation, body-attached reactions. They follow standing and ragdoll
     * joints without ever modifying authoritative skeleton or collision data.
     */
    private void drawPropertyEffects(Painter g, float[] jx, float[] jy) {
        int hit = Math.max(0, Math.min(Ragdoll.N - 1, propertyHitJoint));
        float hx = jx[hit], hy = jy[hit];
        boolean reduced = feel != null && feel.reduceEffects;

        if (acidT > 0f) {
            int count = reduced ? 2 : 5;
            for (int i = 0; i < count; i++) {
                int joint = (hit + i * 3) % Ragdoll.N;
                float phase = (anim * (1.35f + i * 0.07f) + i * 0.21f) % 1f;
                float ox = (float) Math.sin(anim * 7.5f + i * 2.4f) * (3f + i);
                float drop = 3f + phase * (10f + i * 1.4f);
                int acid = i % 2 == 0 ? 0xFF7CFF4F : 0xFFD7FF64;
                g.circle(jx[joint] + ox, jy[joint] + phase * 3f,
                        2.2f + acidStrength * 0.45f, acid);
                g.stroke(jx[joint] + ox, jy[joint] + 1f,
                        jx[joint] + ox * 0.65f, jy[joint] + drop,
                        1.3f + acidStrength * 0.35f, Painter.withAlpha(acid, 185));
                g.circle(jx[joint] + ox * 0.65f, jy[joint] + drop,
                        1.4f + (1f - phase), 0xCC58751A);
            }
            // Pale caustic vapour and dark erosion pits sell corrosion rather
            // than reusing orange thermal flames.
            for (int i = 0; i < (reduced ? 1 : 3); i++) {
                float phase = (anim * 0.85f + i * 0.33f) % 1f;
                float sx = hx + (float) Math.sin(anim * 4f + i * 2f) * 8f;
                float sy = hy - 5f - phase * 20f;
                g.circle(sx, sy, 3.8f + phase * 2.2f,
                        Painter.withAlpha(0xFFD9F99D, (int) (110f * (1f - phase))));
            }
            g.circle(hx - 3f, hy + 1f, 2.2f, 0xAA243B13);
            g.circle(hx + 4f, hy - 2f, 1.6f, 0xAA365314);
        }

        if (burnT > 0f) {
            int count = reduced ? 2 : 4;
            for (int i = 0; i < count; i++) {
                int joint = i == 0 ? hit : (i == 1 ? Ragdoll.CHEST
                        : (i == 2 ? Ragdoll.HAND_R : Ragdoll.HIPS));
                float phase = (anim * 3.8f + i * 0.27f) % 1f;
                float fx = jx[joint] + (float) Math.sin(anim * 9f + i * 2.1f) * 4f;
                float fy = jy[joint] - phase * 18f;
                g.circle(fx, fy, 3.6f * (1f - phase * 0.45f), 0xDDFF5722);
                g.circle(fx, fy + 2f, 1.8f * (1f - phase * 0.35f), 0xFFFFEA70);
            }
            if (!reduced) {
                float smoke = (anim * 0.72f) % 1f;
                g.circle(jx[Ragdoll.CHEST] + (float) Math.sin(anim * 3f) * 6f,
                        jy[Ragdoll.CHEST] - 12f - smoke * 18f, 4f + smoke * 2f,
                        Painter.withAlpha(0xFF475569, (int) (90f * (1f - smoke))));
            }
        }

        if (chillT > 0f) {
            int crystals = reduced ? 2 : 4;
            for (int i = 0; i < crystals; i++) {
                int joint = i == 0 ? hit : (i == 1 ? Ragdoll.CHEST
                        : (i == 2 ? Ragdoll.HAND_L : Ragdoll.KNEE_R));
                float len = 4.5f + i;
                int ice = i % 2 == 0 ? 0xFFBAE6FD : 0xFFFFFFFF;
                g.stroke(jx[joint] - len, jy[joint], jx[joint] + len, jy[joint], 1.3f, ice);
                g.stroke(jx[joint], jy[joint] - len, jx[joint], jy[joint] + len, 1.3f, ice);
                g.stroke(jx[joint] - len * 0.65f, jy[joint] - len * 0.65f,
                        jx[joint] + len * 0.65f, jy[joint] + len * 0.65f, 1.0f, 0xCC7DD3FC);
            }
            float mist = (anim * 0.55f) % 1f;
            g.circle(jx[Ragdoll.HEAD] + facing * (8f + mist * 9f),
                    jy[Ragdoll.HEAD] + 2f - mist * 4f, 3f + mist * 2f,
                    Painter.withAlpha(0xFFE0F2FE, (int) (95f * (1f - mist))));
        }

        if (paintT > 0f) {
            int blobs = reduced ? 2 : 5;
            for (int i = 0; i < blobs; i++) {
                int joint = (hit + i * 2) % Ragdoll.N;
                float wobble = (float) Math.sin(anim * 4.8f + i * 1.7f);
                float px = jx[joint] + wobble * (2f + i);
                float py = jy[joint] + i * 0.8f;
                g.circle(px, py, 2.4f + (i % 3), Painter.withAlpha(paintColor, 220));
                if (i < 3) {
                    float drip = 4f + ((anim * 9f + i * 3f) % 7f);
                    g.stroke(px, py + 1f, px + wobble, py + drip,
                            1.2f, Painter.withAlpha(paintColor, 165));
                }
            }
        }

        if (voltFxT > 0f) {
            int arcs = reduced ? 1 : 3;
            for (int i = 0; i < arcs; i++) {
                int target = i == 0 ? Ragdoll.HAND_R : (i == 1 ? Ragdoll.FOOT_L : Ragdoll.HEAD);
                float mx = (hx + jx[target]) * 0.5f
                        + (float) Math.sin(anim * 34f + i * 2.4f) * 5f;
                float my = (hy + jy[target]) * 0.5f
                        + (float) Math.cos(anim * 29f + i) * 4f;
                g.stroke(hx, hy, mx, my, 2.0f, 0xFFFFFFFF);
                g.stroke(mx, my, jx[target], jy[target], 1.6f, 0xFF22D3EE);
            }
        }

        if (voidFxT > 0f) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(anim * 12f);
            g.circle(hx, hy, 11f + pulse * 6f, Painter.withAlpha(0xFF3B0764, 70));
            int motes = reduced ? 2 : 4;
            for (int i = 0; i < motes; i++) {
                float a = anim * (3.2f + i * 0.15f) + i * 1.57f;
                float radius = 13f - ((anim * 7f + i * 2f) % 8f);
                g.circle(hx + (float) Math.cos(a) * radius,
                        hy + (float) Math.sin(a) * radius, 2.0f,
                        i % 2 == 0 ? 0xFFB5179E : 0xFF48CAE4);
            }
        }

        if (plasmaFxT > 0f) {
            float fade = Math.min(1f, plasmaFxT / 0.45f);
            float dx = facing * (8f + 5f * fade);
            g.stroke(hx - dx, hy + 5f, hx + dx, hy - 5f,
                    4.4f, Painter.withAlpha(0xFF22D3EE, (int) (80f * fade)));
            g.stroke(hx - dx, hy + 5f, hx + dx, hy - 5f,
                    1.7f, Painter.withAlpha(0xFFFFFFFF, (int) (230f * fade)));
        }

        if (sootT > 0f && !reduced) {
            for (int i = 0; i < 3; i++) {
                float phase = (anim * 0.62f + i * 0.31f) % 1f;
                g.circle(jx[Ragdoll.CHEST] + (float) Math.sin(anim * 3f + i) * 8f,
                        jy[Ragdoll.CHEST] - 8f - phase * 22f, 3.5f + phase * 2.5f,
                        Painter.withAlpha(0xFF334155, (int) (85f * (1f - phase))));
            }
        }

        if (sonicFxT > 0f) {
            float u = 1f - Math.min(1f, sonicFxT / 0.55f);
            g.line.setColor(Painter.withAlpha(0xFFFDE68A, (int) ((1f - u) * 150f)));
            g.line.setStrokeWidth(1.8f);
            g.c.drawCircle(hx, hy, 8f + u * 24f, g.line);
        }
    }

    private void drawForegroundGrip(Painter g, float[] jx, float[] jy, int bodyColor, int outline) {
        bone(g, jx[Ragdoll.CHEST], jy[Ragdoll.CHEST],
                jx[Ragdoll.ELBOW_R], jy[Ragdoll.ELBOW_R], 2.8f, bodyColor, outline);
        bone(g, jx[Ragdoll.ELBOW_R], jy[Ragdoll.ELBOW_R],
                jx[Ragdoll.HAND_R], jy[Ragdoll.HAND_R], 2.7f, bodyColor, outline);
        if (weapon == Weapons.GAUNTLETS) {
            int rawC = abilityT <= 0f ? Weapons.DEFS[Weapons.GAUNTLETS].color
                    : Painter.mix(Weapons.DEFS[Weapons.GAUNTLETS].color, 0xFF4A4A55, 0.55f);
            float gs = reachScale;
            drawGauntletFist(g, jx[Ragdoll.ELBOW_L], jy[Ragdoll.ELBOW_L],
                    jx[Ragdoll.HAND_L], jy[Ragdoll.HAND_L], rawC, outline, gs);
            drawGauntletFist(g, jx[Ragdoll.ELBOW_R], jy[Ragdoll.ELBOW_R],
                    jx[Ragdoll.HAND_R], jy[Ragdoll.HAND_R], rawC, outline, gs);
        } else if (weapon == Weapons.TITAN_GAUNTLET) {
            g.circle(jx[Ragdoll.HAND_L], jy[Ragdoll.HAND_L], 4.6f, outline);
            g.circle(jx[Ragdoll.HAND_L], jy[Ragdoll.HAND_L], 3.4f, bodyColor);
            float ang = (float) Math.atan2(
                    jy[Ragdoll.HAND_R] - jy[Ragdoll.ELBOW_R],
                    jx[Ragdoll.HAND_R] - jx[Ragdoll.ELBOW_R]);
            g.c.save();
            g.c.translate(jx[Ragdoll.HAND_R], jy[Ragdoll.HAND_R]);
            g.c.rotate((float) Math.toDegrees(ang));
            if (reachScale != 1f) {
                g.c.scale(reachScale, reachScale);
            }
            g.rrect(-7f, -6.2f, 17f, 12.4f, 3.8f, outline);
            g.rrect(-5.8f, -5.0f, 14.6f, 10.0f, 3.0f, 0xFFFFD166);
            g.rrect(-4.2f, -3.6f, 6.5f, 7.2f, 2.0f, 0xFFB45309);
            g.circle(3.5f, -2.6f, 1.5f, 0xFFEF4444);
            g.circle(5.8f, 0f, 1.5f, 0xFF3B82F6);
            g.circle(3.5f, 2.6f, 1.5f, 0xFFA855F7);
            g.circle(0.5f, 0f, 1.7f, 0xFF10B981);
            g.c.restore();
            g.reset();
        } else {
            float fistR = weapon == Weapons.FIST ? 4.4f * reachScale : 3.4f;
            int fCol = (goldenFists && weapon == Weapons.FIST) ? 0xFFFFD166 : bodyColor;
            if (goldenFists && weapon == Weapons.FIST) {
                float pulse = 1.6f + (float) Math.sin(anim * 9f) * 0.9f;
                g.circle(jx[Ragdoll.HAND_L], jy[Ragdoll.HAND_L], fistR + 4.2f + pulse, 0x55FFD166);
                g.circle(jx[Ragdoll.HAND_R], jy[Ragdoll.HAND_R], fistR + 4.2f + pulse, 0x55FFD166);
            }
            g.circle(jx[Ragdoll.HAND_L], jy[Ragdoll.HAND_L], fistR + 1.2f, outline);
            g.circle(jx[Ragdoll.HAND_L], jy[Ragdoll.HAND_L], fistR, fCol);
            g.circle(jx[Ragdoll.HAND_R], jy[Ragdoll.HAND_R], fistR + 1.2f, outline);
            g.circle(jx[Ragdoll.HAND_R], jy[Ragdoll.HAND_R], fistR, fCol);
        }
    }

    private void drawGauntletFist(Painter g, float ex, float ey, float hx, float hy,
                                  int glowCol, int outline, float scale) {
        float ang = (float) Math.atan2(hy - ey, hx - ex);
        g.c.save();
        g.c.translate(hx, hy);
        g.c.rotate((float) Math.toDegrees(ang));
        if (scale != 1f) {
            g.c.scale(scale, scale);
        }
        g.rrect(-6.5f, -5.5f, 15.5f, 11f, 3.2f, outline);
        g.rrect(-5.5f, -4.4f, 13.5f, 8.8f, 2.5f, 0xFF4A5262);
        g.rrect(1.5f, -4.8f, 7.2f, 9.6f, 2.4f, glowCol);
        g.stroke(6.5f, -3.2f, 6.5f, 3.2f, 1.4f, 0xCCFFFFFF);
        g.c.restore();
        g.reset();
    }

    /** Zero-allocation motion-blur slash ribbon drawn behind swung/whipped blades. */
    private void drawSlashTrail(Painter g, float opacity) {
        if (trailCount < 2 || isFistStyle()
                || Weapons.DEFS[weapon].type != Weapons.MELEE) {
            return;
        }
        int baseCol = Weapons.DEFS[weapon].color;
        int outerCol = Painter.mix(baseCol, 0xFFFFFFFF, 0.38f);
        float speedFactor = Math.min(1f, Math.max(0.35f, Math.abs(bladeAngVel) / 14f));
        float heatBoost = feel != null && id == 0 ? 1f + Math.min(0.35f, feel.heat / 280f) : 1f;
        if (feel != null && feel.reduceEffects) heatBoost *= 0.55f;
        for (int i = 0; i < trailCount - 1; i++) {
            float fade = (1f - (i / (float) trailCount)) * speedFactor * opacity;
            int a = (int) (105f * fade * heatBoost);
            if (a <= 4) {
                continue;
            }
            Path p = scratchPath;
            p.reset();
            float midX0 = trailHandX[i] + (trailTipX[i] - trailHandX[i]) * 0.35f;
            float midY0 = trailHandY[i] + (trailTipY[i] - trailHandY[i]) * 0.35f;
            float midX1 = trailHandX[i + 1] + (trailTipX[i + 1] - trailHandX[i + 1]) * 0.42f;
            float midY1 = trailHandY[i + 1] + (trailTipY[i + 1] - trailHandY[i + 1]) * 0.42f;
            p.moveTo(midX0, midY0);
            p.lineTo(trailTipX[i], trailTipY[i]);
            p.lineTo(trailTipX[i + 1], trailTipY[i + 1]);
            p.lineTo(midX1, midY1);
            p.close();
            g.path(p, Painter.withAlpha(outerCol, a));
            g.stroke(trailTipX[i], trailTipY[i], trailTipX[i + 1], trailTipY[i + 1],
                    2.6f * heatBoost, Painter.withAlpha(0xFFFFFFFF, Math.min(210, (int) (155f * fade))));
        }
        g.reset();
    }

    private void bone(Painter g, float x1, float y1, float x2, float y2, float width,
                      int bodyColor, int outline) {
        g.stroke(x1, y1, x2, y2, width + 2f, outline);
        g.stroke(x1, y1, x2, y2, width, bodyColor);
    }

    private void drawShield(Painter g, float cx, float cy) {
        float pct = Math.max(0f, Math.min(1f, shield / maxShield));
        float flare = shieldHitT > 0f ? Math.min(1f, shieldHitT / 0.24f) : 0f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(anim * (pct <= 0.25f ? 16f : 7f));
        int baseCol = pct > 0.42f ? 0xFF39ECFF
                : (pct > 0.20f ? 0xFFFFC857 : 0xFFFF5277);
        int rimCol = flare > 0.05f ? Painter.mix(baseCol, 0xFFFFFFFF, flare * 0.7f) : baseCol;

        // 1. Translucent force-field dome fill + bright inner core so the shield
        //    is immediately unmistakable against both dark and bright arenas.
        int fillAlpha = (int) (46f + 22f * pct + 72f * flare + 10f * pulse);
        g.circle(cx, cy, 47f, Painter.withAlpha(baseCol, Math.min(165, fillAlpha)));
        g.circle(cx, cy, 34f, Painter.withAlpha(0xFFE6FFFF, (int) (18f + 44f * flare)));

        // 2. Soft outer plasma bloom + crisp high-contrast primary rim.
        g.line.setColor(Painter.withAlpha(rimCol, (int) (78f + 75f * flare + 18f * pulse)));
        g.line.setStrokeWidth(12f);
        g.c.drawCircle(cx, cy, 47f, g.line);

        g.line.setColor(Painter.withAlpha(0xFF0A1624, 150));
        g.line.setStrokeWidth(5.6f);
        g.c.drawCircle(cx, cy, 47f, g.line);

        g.line.setColor(Painter.withAlpha(rimCol, (int) (210f + 40f * flare)));
        g.line.setStrokeWidth(3.4f);
        g.c.drawCircle(cx, cy, 47f, g.line);

        // 3. Directional reinforced front aegis barrier oriented toward aim/facing.
        float dirAngle = (Math.abs(aimX) > 0.18f || Math.abs(aimY) > 0.85f)
                ? (float) Math.atan2(aimY * 0.35f, Math.abs(aimX) < 0.15f ? facing : aimX)
                : (facing >= 0 ? 0f : (float) Math.PI);
        float halfSpan = 1.08f; // ~124 degree reinforced front guard arc
        int segs = 8;
        int frontCol = Painter.withAlpha(0xFFEBFFFF, (int) (220f + 35f * flare));
        int innerArcCol = Painter.withAlpha(rimCol, 165);
        float prevAx = 0f, prevAy = 0f, prevIx = 0f, prevIy = 0f;
        for (int k = 0; k <= segs; k++) {
            float a = dirAngle - halfSpan + (2f * halfSpan * k) / segs;
            float cos = (float) Math.cos(a);
            float sin = (float) Math.sin(a);
            float ax = cx + cos * 50f;
            float ay = cy + sin * 50f;
            float ix = cx + cos * 41f;
            float iy = cy + sin * 41f;
            if (k > 0) {
                g.stroke(prevAx, prevAy, ax, ay, 5.5f + flare * 2.5f, frontCol);
                g.stroke(prevIx, prevIy, ix, iy, 2.2f, innerArcCol);
            }
            prevAx = ax;
            prevAy = ay;
            prevIx = ix;
            prevIy = iy;
        }

        // 4. Orbiting energy hex-nodes around the perimeter.
        int nodeCol = Painter.withAlpha(0xFFFFFFFF, 205);
        for (int n = 0; n < 6; n++) {
            float na = anim * 2.1f + n * ((float) Math.PI / 3f);
            float nx = cx + (float) Math.cos(na) * 47f;
            float ny = cy + (float) Math.sin(na) * 47f;
            g.circle(nx, ny, 2.7f + flare * 1.3f, nodeCol);
        }
    }

    private void drawHealthBar(Painter g, float hx, float hy) {
        float gearLift = (hair == 1 || hair == 4 || hair == 5 || hair == 7) ? 7f : 2f;
        if (!dead && kooutMode && kooutDamage >= 1f) {
            float w = 44f;
            float barY = hy - HEAD_RADIUS - 8f - gearLift;
            float pct = Math.min(1f, kooutDamage / 240f);
            int kCol = kooutDamage < 80f ? 0xFFFFE066
                    : (kooutDamage < 160f ? 0xFFFF922B : 0xFFFF3864);
            g.rrect(hx - w / 2f, barY, w, 5f, 2.5f, 0x88000000);
            g.rrect(hx - w / 2f, barY, Math.max(4f, w * pct), 5f, 2.5f, kCol);
        } else if (!dead && !hideHealthBar && health < maxHealth) {
            float w = 44f;
            float barY = hy - HEAD_RADIUS - 8f - gearLift;
            g.rrect(hx - w / 2f, barY, w, 5f, 2.5f, 0x88000000);
            g.rrect(hx - w / 2f, barY, w * (health / maxHealth), 5f, 2.5f,
                    health > 50f ? 0xFF7BFF9E
                            : (health > 25f ? 0xFFFFD166 : 0xFFFF5D5D));
        }
        boolean hasHpBar = (kooutMode && kooutDamage >= 1f)
                || (!kooutMode && !hideHealthBar && health < maxHealth);
        if (!dead && (shieldOn || shieldBroken || (shield < maxShield && shieldDelay > 0f))) {
            float w = 40f;
            float sBarY = hy - HEAD_RADIUS - (hasHpBar ? 15f : 8f) - gearLift;
            float pct = Math.max(0f, Math.min(1f, shield / maxShield));
            g.rrect(hx - w / 2f, sBarY, w, 4f, 2f, 0xAA08101A);
            int sCol = shieldBroken ? 0xFFFF5277
                    : (pct > 0.42f ? 0xFF39ECFF : (pct > 0.20f ? 0xFFFFC857 : 0xFFFF5277));
            if (pct > 0.01f) {
                g.rrect(hx - w / 2f, sBarY, w * pct, 4f, 2f, sCol);
            }
        }
    }

    private int outlineColor(int bodyColor) {
        return luminance(bodyColor) > 0.42f ? 0xFF11141B : 0xFFE8EBF2;
    }

    private static float luminance(int c) {
        float r = ((c >> 16) & 0xFF) / 255f;
        float gg = ((c >> 8) & 0xFF) / 255f;
        float b = (c & 0xFF) / 255f;
        return 0.299f * r + 0.587f * gg + 0.114f * b;
    }

    public static void drawCharacterHeadAndGear(
            Painter g, Path scratch,
            float hx, float hy, int facing, float aimX, float aimY,
            int bodyColor, int outline, int accent, int hair,
            boolean ko, boolean hurt, boolean fierce, float alpha) {
        drawCharacterHeadAndGear(g, scratch, hx, hy, facing, aimX, aimY,
                bodyColor, outline, accent, hair, ko, hurt, fierce, alpha, false);
    }

    private static void drawCharacterHeadAndGear(
            Painter g, Path scratch,
            float hx, float hy, int facing, float aimX, float aimY,
            int bodyColor, int outline, int accent, int hair,
            boolean ko, boolean hurt, boolean fierce, float alpha, boolean blink) {
        int sign = facing >= 0 ? 1 : -1;
        float r = HEAD_RADIUS;
        int rimHi = fadeColor(0x40FFFFFF, alpha);
        int eyeInk = luminance(bodyColor) > 0.36f
                ? fadeColor(0xFF10141C, alpha) : fadeColor(0xFFF3F6FF, alpha);
        int eyeSpark = fadeColor(0xFFFFFFFF, alpha);
        int acc = fadeColor(accent, alpha);
        int accHi = fadeColor(Painter.mix(accent, 0xFFFFFFFF, 0.36f), alpha);
        int darkEdge = fadeColor(0xFF11141B, alpha);

        // 1. Head sphere + subtle 2.5D top-front specular highlight.
        g.circle(hx, hy, r + 1.6f, outline);
        g.circle(hx, hy, r, bodyColor);
        g.circle(hx + sign * 2.1f, hy - 2.6f, r * 0.46f, rimHi);

        // 2. Expressive face: gaze-tracking battle eyes, hurt wince, KO X-eyes, or cyber visor.
        float gx = Math.max(-1f, Math.min(1f, aimX)) * 1.1f;
        float gy = Math.max(-1f, Math.min(1f, aimY)) * 0.9f;
        float exLead = hx + sign * 4.2f + gx * 0.7f;
        float exRear = hx + sign * 0.8f + gx * 0.7f;
        float ey = hy - 0.5f + gy;
        if (hair == 6) {
            // Sleek wrap-around futuristic cyber visor across the eyes.
            float vxL = Math.min(hx - sign * 3.0f, hx + sign * 8.2f);
            g.rrect(vxL - 1.5f, hy - 3.2f, 11.8f, 4.8f, 2.2f, darkEdge);
            g.rrect(vxL - 0.6f, hy - 2.4f, 10.2f, 3.2f, 1.5f, acc);
            g.stroke(vxL + 0.8f, hy - 1.3f, vxL + 8.4f, hy - 1.3f, 1.2f, eyeSpark);
            // Side tech ear-fin
            g.circle(hx - sign * 3.2f, hy - 0.8f, 2.2f, darkEdge);
            g.circle(hx - sign * 3.2f, hy - 0.8f, 1.3f, accHi);
        } else if (ko) {
            g.stroke(exRear - 1.4f, ey - 1.4f, exRear + 1.4f, ey + 1.4f, 1.5f, eyeInk);
            g.stroke(exRear - 1.4f, ey + 1.4f, exRear + 1.4f, ey - 1.4f, 1.5f, eyeInk);
            g.stroke(exLead - 1.4f, ey - 1.4f, exLead + 1.4f, ey + 1.4f, 1.5f, eyeInk);
            g.stroke(exLead - 1.4f, ey + 1.4f, exLead + 1.4f, ey - 1.4f, 1.5f, eyeInk);
        } else if (hurt) {
            g.stroke(exRear - sign * 1.4f, ey - 1.3f, exRear + sign * 1.2f, ey, 1.5f, eyeInk);
            g.stroke(exRear - sign * 1.4f, ey + 1.3f, exRear + sign * 1.2f, ey, 1.5f, eyeInk);
            g.stroke(exLead + sign * 1.4f, ey - 1.3f, exLead - sign * 1.2f, ey, 1.5f, eyeInk);
            g.stroke(exLead + sign * 1.4f, ey + 1.3f, exLead - sign * 1.2f, ey, 1.5f, eyeInk);
        } else if (blink) {
            g.stroke(exRear - 1.1f, ey, exRear + 1.1f, ey, 1.2f, eyeInk);
            g.stroke(exLead - 1.1f, ey, exLead + 1.1f, ey, 1.2f, eyeInk);
        } else {
            g.circle(exRear, ey, 1.35f, eyeInk);
            g.circle(exLead, ey, 1.45f, eyeInk);
            g.circle(exLead + sign * 0.35f, ey - 0.35f, 0.55f, eyeSpark);
            if (fierce) {
                g.stroke(exRear - sign * 1.5f, ey - 2.6f, exLead + sign * 1.2f, ey - 1.8f,
                        1.5f, eyeInk);
            }
        }

        // 3. Eight distinct fighter headgear / hair silhouettes.
        switch (hair) {
            case 0:
                // Classic martial artist: clean crown (paired with belt sash).
                break;
            case 1: {
                // Bold swept anime spikes oriented dynamically with facing.
                Path p = scratch;
                p.reset();
                p.moveTo(hx - sign * 8.6f, hy - 3.0f);
                p.lineTo(hx - sign * 11.2f, hy - r - 2.2f);
                p.lineTo(hx - sign * 5.2f, hy - r - 0.8f);
                p.lineTo(hx - sign * 6.5f, hy - r - 7.8f);
                p.lineTo(hx - sign * 0.8f, hy - r - 2.4f);
                p.lineTo(hx + sign * 1.8f, hy - r - 8.6f);
                p.lineTo(hx + sign * 4.4f, hy - r - 2.2f);
                p.lineTo(hx + sign * 8.8f, hy - r - 5.6f);
                p.lineTo(hx + sign * 7.8f, hy - 3.6f);
                p.close();
                g.path(p, acc);
                g.stroke(hx - sign * 5.8f, hy - r - 6.4f, hx - sign * 1.6f, hy - r - 2.2f,
                        1.5f, accHi);
                g.stroke(hx + sign * 1.5f, hy - r - 7.4f, hx + sign * 3.8f, hy - r - 2.6f,
                        1.5f, accHi);
                break;
            }
            case 2: {
                // Shinobi headband + polished metal forehead plate.
                g.stroke(hx - 8.4f, hy - 4.4f, hx + 8.4f, hy - 4.4f, 4.6f, darkEdge);
                g.stroke(hx - 8.0f, hy - 4.4f, hx + 8.0f, hy - 4.4f, 3.0f, acc);
                float plateX = hx + sign * 1.2f;
                g.rrect(plateX - 2.2f, hy - 6.2f, 6.2f, 3.5f, 1.0f,
                        fadeColor(0xFFDCE4F2, alpha));
                g.circle(plateX + 0.9f, hy - 4.4f, 0.8f, darkEdge);
                break;
            }
            case 3: {
                // Street-brawler cap dome + forward curved visor bill.
                Path cap = scratch;
                cap.reset();
                cap.moveTo(hx - 8.8f, hy - 3.2f);
                cap.lineTo(hx - 7.4f, hy - r - 2.6f);
                cap.lineTo(hx + 7.4f, hy - r - 2.6f);
                cap.lineTo(hx + 8.8f, hy - 3.2f);
                cap.close();
                g.path(cap, acc);
                g.stroke(hx - sign * 8.4f, hy - 3.2f, hx + sign * 13.5f, hy - 2.6f,
                        3.4f, darkEdge);
                g.stroke(hx - sign * 7.8f, hy - 3.4f, hx + sign * 12.8f, hy - 2.8f,
                        2.1f, accHi);
                g.circle(hx, hy - r - 2.8f, 1.4f, accHi);
                break;
            }
            case 4: {
                // Wide-brimmed Samurai / Ronin Kasa bamboo hat.
                Path hat = scratch;
                hat.reset();
                hat.moveTo(hx - 15.2f, hy - 2.8f);
                hat.lineTo(hx, hy - r - 6.8f);
                hat.lineTo(hx + 15.2f, hy - 2.8f);
                hat.close();
                g.path(hat, fadeColor(0xFFD8B878, alpha));
                g.stroke(hx - 15.2f, hy - 2.8f, hx + 15.2f, hy - 2.8f, 2.6f, darkEdge);
                g.stroke(hx - 6.8f, hy - 6.4f, hx + 6.8f, hy - 6.4f, 2.2f, acc);
                g.stroke(hx, hy - r - 6.8f, hx - 9.0f, hy - 3.2f, 1.2f,
                        fadeColor(0xFFF3DFA8, alpha));
                break;
            }
            case 5: {
                // Crested Gladiator / Knight steel helm with cheek guard.
                int steel = fadeColor(0xFF9BA8BC, alpha);
                int steelHi = fadeColor(0xFFDCE5F2, alpha);
                Path crest = scratch;
                crest.reset();
                crest.moveTo(hx - sign * 6.5f, hy - r + 0.5f);
                crest.lineTo(hx - sign * 4.5f, hy - r - 6.5f);
                crest.lineTo(hx + sign * 5.5f, hy - r - 5.2f);
                crest.lineTo(hx + sign * 7.2f, hy - r + 0.5f);
                crest.close();
                g.path(crest, acc);
                g.rrect(hx - 9.2f, hy - r - 1.2f, 18.4f, 6.2f, 2.8f, darkEdge);
                g.rrect(hx - 8.2f, hy - r - 0.4f, 16.4f, 4.6f, 2.2f, steel);
                g.stroke(hx - 5.5f, hy - r + 0.8f, hx + 5.5f, hy - r + 0.8f, 1.4f, steelHi);
                // Cheek plate on rear side
                g.stroke(hx - sign * 5.2f, hy - 3.2f, hx - sign * 3.8f, hy + 4.4f,
                        3.4f, steel);
                break;
            }
            case 6:
                // Cyber Visor lens already drawn over the eye band; add sleek crown trim.
                g.stroke(hx - sign * 6.5f, hy - r + 1.0f, hx + sign * 4.5f, hy - r + 0.6f,
                        2.4f, acc);
                break;
            case 7:
            default: {
                // Royal 3-spire Champion Crown in gold + glowing center jewel.
                int gold = fadeColor(0xFFFFCF48, alpha);
                int goldEdge = fadeColor(0xFF8A5A10, alpha);
                Path crown = scratch;
                crown.reset();
                crown.moveTo(hx - 7.8f, hy - 4.4f);
                crown.lineTo(hx - 8.6f, hy - r - 5.2f);
                crown.lineTo(hx - 3.6f, hy - r - 1.2f);
                crown.lineTo(hx, hy - r - 7.4f);
                crown.lineTo(hx + 3.6f, hy - r - 1.2f);
                crown.lineTo(hx + 8.6f, hy - r - 5.2f);
                crown.lineTo(hx + 7.8f, hy - 4.4f);
                crown.close();
                g.path(crown, gold);
                g.stroke(hx - 7.8f, hy - 4.6f, hx + 7.8f, hy - 4.6f, 2.4f, goldEdge);
                g.circle(hx, hy - 6.8f, 1.8f, acc);
                g.circle(hx, hy - r - 7.4f, 1.3f, eyeSpark);
                break;
            }
        }
    }

    /** Draws the held weapon while the jointed body is down or dead. */
    public void drawRagdollWeapon(Painter g) {
        if (body != null) {
            drawOffHandWeapon(g, body.x[Ragdoll.HAND_L], body.y[Ragdoll.HAND_L], body.fade);
            drawWeapon(g, body.x[Ragdoll.HAND_R], body.y[Ragdoll.HAND_R],
                    body.x[Ragdoll.HAND_L], body.y[Ragdoll.HAND_L], body.fade);
        }
    }

    private void drawOffHandWeapon(Painter g, float lx, float ly, float opacity) {
        if ((weapon != Weapons.DUAL_SABERS && weapon != Weapons.TONFA) || opacity <= 0f) {
            return;
        }
        Weapons.Def d = Weapons.DEFS[weapon];
        int rawColor = abilityT <= 0f ? d.color : Painter.mix(d.color, 0xFF4A4A55, 0.55f);
        int c = fadeColor(Painter.mix(rawColor, 0xFFFFFFFF, 0.18f), opacity);
        g.c.save();
        g.c.translate(lx, ly);
        g.c.rotate((float) Math.toDegrees(offHandWeaponAngle));
        if (reachScale != 1f) {
            g.c.scale(reachScale, reachScale);
        }
        if (weapon == Weapons.TONFA) {
            g.stroke(0f, 0f, 0f, -6.5f, 3.6f, fadeColor(0xFF1E293B, opacity));
            g.rrect(-10f, -9f, 44f, 4.8f, 2.2f, fadeColor(0xFF334155, opacity));
            g.stroke(-8f, -6.6f, 32f, -6.6f, 2.2f, c);
        } else {
            g.rrect(-8f, -2f, 10f, 4f, 2f, fadeColor(0xFF76552D, opacity));
            g.rrect(0f, -4.5f, 2.2f, 9f, 1f, fadeColor(0xFFB38A4A, opacity));
            drawBlade(g, 2f, 44f, 2.6f, c);
        }
        g.c.restore();
        g.reset();
    }

    /**
     * Draws only the held weapon at the current weaponAngle, with no body.
     *
     * This exists for tools/verify/Gallery, which needs to see the art that
     * ships in a match. It is a thin forwarder so the probe never has to
     * reimplement (and therefore mis-represent) the artwork.
     */
    public void drawWeaponProbe(Painter g) {
        // The bow's off-hand rides the string, so the probe uses the same pull
        // the pose rig would give for the current draw instead of a fixed gap.
        float offX = weapon == Weapons.BOW
                ? -(3f + BOW_STRING_TRAVEL * bowLimbFlex())
                : -12f;
        drawWeapon(g, 0f, 0f, offX, 0f, 1f);
    }

    /** Draws just the weapon at a world position, for posed inspection. */
    public void drawWeaponAt(Painter g, float wx, float wy) {
        float offX = weapon == Weapons.BOW
                ? -(3f + BOW_STRING_TRAVEL * bowLimbFlex())
                : -12f;
        drawWeapon(g, wx, wy, wx + offX, wy + 1f, 1f);
    }

    /** Probe variant with an explicit off-hand position, for the bow draw. */
    public void drawWeaponProbeWithPull(Painter g, float offX, float offY) {
        // offX/offY are the drawing hand relative to the bow hand
        drawWeapon(g, 0f, 0f, offX, offY, 1f);
    }

    private void drawWeapon(Painter g, float hx, float hy, float lx, float ly, float opacity) {
        opacity = Math.max(0f, Math.min(1f, opacity));
        if (opacity <= 0f || isFistStyle()) {
            return;
        }
        int w = weapon;
        Weapons.Def d = Weapons.DEFS[w];
        int rawColor = abilityT <= 0f ? d.color : Painter.mix(d.color, 0xFF4A4A55, 0.55f);
        int c = fadeColor(rawColor, opacity);
        float wAng = visualAngle();
        g.c.save();
        g.c.translate(hx, hy);
        // The hilt stays at the physical hand. Flexible blade geometry bends
        // separately in drawBlade(), never during an active contact window.
        float rot = (float) Math.toDegrees(wAng);
        g.c.rotate(rot);
        if (reachScale != 1f && w != Weapons.BOW) {
            g.c.scale(reachScale, reachScale);
        }
        switch (w) {
            case Weapons.SWORD:
                // Two-handed longsword hilt (-12..+2) with pommel & crossguard.
                g.rrect(-12f, -2f, 14f, 4f, 2f, fadeColor(0xFF76552D, opacity));
                g.circle(-12.5f, 0f, 2.6f, fadeColor(0xFFB38A4A, opacity));
                g.rrect(0f, -5.5f, 2.8f, 11f, 1f, fadeColor(0xFFB38A4A, opacity));
                drawBlade(g, 2.5f, d.reach - 2.5f, 3.3f, c);
                g.stroke(4f, 0f, d.reach - 6f, 0f, 1f, fadeColor(0x88FFFFFF, opacity));
                break;
            case Weapons.SPEAR:
                // Balanced polearm shaft extending behind HAND_R with butt-cap & fore-grip wrap.
                g.stroke(-20f, 0f, d.reach - 10f, 0f, 3.2f, fadeColor(0xFF8A6B3A, opacity));
                g.rrect(-23f, -2.2f, 5f, 4.4f, 1.5f, fadeColor(0xFF9EA8B8, opacity));
                g.rrect(8f, -2.3f, 9f, 4.6f, 1.5f, fadeColor(0xFF5A4024, opacity));
                drawBlade(g, d.reach - 14f, 14f, 4.6f, c);
                break;
            case Weapons.DUAL_SABERS:
                // Primary saber in HAND_R (off-hand saber is drawn separately in HAND_L).
                g.rrect(-8f, -2f, 10f, 4f, 2f, fadeColor(0xFF76552D, opacity));
                g.rrect(0f, -4.5f, 2.2f, 9f, 1f, fadeColor(0xFFB38A4A, opacity));
                drawBlade(g, 2.5f, 46f, 2.7f, c);
                break;
            case Weapons.KUNAI:
                // Leaf-shaped throwing knife with a big ring pommel you actually
                // see at combat resolution, so a new player can tell "throwable."
                g.line.setColor(fadeColor(0xFF9EA8B8, opacity));
                g.line.setStrokeWidth(1.6f);
                g.c.drawCircle(-10f, 0f, 3.8f, g.line);
                g.rrect(-8f, -2.3f, 9f, 4.6f, 1.6f, fadeColor(0xFF4A3220, opacity));
                // cloth wrap on grip
                g.rrect(-6.5f, -2.6f, 5f, 5.2f, 1f, fadeColor(0xFF2B2233, opacity));
                g.stroke(-5.5f, -2f, -2f, 2f, 1f, fadeColor(0xFFD84B6B, opacity));
                drawBlade(g, 0f, 26f, 4.4f, c);
                g.stroke(2f, -2.2f, 22f, -1f, 0.9f, fadeColor(0xAAFFFFFF, opacity));
                break;
            case Weapons.HAMMER:
                // Two-handed warhammer haft with rear counterweight pommel.
                g.stroke(-15f, 0f, d.reach - 8f, 0f, 4.2f, fadeColor(0xFF8A6B3A, opacity));
                g.circle(-16f, 0f, 2.8f, fadeColor(0xFF68707E, opacity));
                g.rrect(5f, -2.5f, 8f, 5f, 1.5f, fadeColor(0xFF5A4024, opacity));
                g.rrect(d.reach - 15f, -10f, 17f, 20f, 3f,
                        fadeColor(Painter.mix(rawColor, 0xFF000000, 0.22f), opacity));
                g.rrect(d.reach - 13f, -8f, 12f, 16f, 2f, c);
                break;
            case Weapons.BOW: {
                // A bow has one job visually: you must be able to see how much
                // it is drawn. Riser in HAND_R, string in HAND_L, and the nock
                // rides the drawing hand, so pulling the hand back visibly
                // bends the limbs and drags the string with it. The arrow's
                // tail stays on the nock and its head always points along the
                // true aim vector, so it points where the shot will actually go.
                //
                // Cosmetic only: neither bowDraw nor bowLimbFlex feeds reach,
                // damage, the hit window, or the frame the arrow leaves on.
                float dx = lx - hx;
                float dy = ly - hy;
                float cos = (float) Math.cos(-wAng);
                float sin = (float) Math.sin(-wAng);
                // Drawing hand in weapon-local space (-x is behind the grip).
                float handPull = Math.max(-30f, Math.min(-2f, dx * cos - dy * sin));
                float handPullY = Math.max(-10f, Math.min(10f, dx * sin + dy * cos));

                float flex = bowLimbFlex();
                // Nock sits exactly where the drawing hand is; that is the whole
                // point of a drawn bow, and it is what makes the pull legible.
                float nockX = handPull;
                float nockY = handPullY * 0.6f;
                // Limbs bend back and splay as the draw deepens; past rest they
                // whip forward, which is the release.
                float bend = 4.6f * flex;
                float tipX = -5.5f - bend * 1.6f;
                float tipY = 20.5f + 2.2f * flex;
                float hookX = tipX + 3.2f + 1.8f * flex;

                int limbCol = fadeColor(Painter.mix(c, 0xFF3A2A1C, 0.2f), opacity);
                int limbLit = fadeColor(Painter.mix(c, 0xFFFFF0C8, 0.35f), opacity);
                int limbDark = fadeColor(Painter.mix(c, 0xFF20160E, 0.45f), opacity);

                // ---- limbs: straight from the riser, then a recurve hook at
                // the tip. Two-tone so the wood has a lit belly and a shadowed
                // back and does not read as a flat green blob.
                for (int side = 0; side < 2; side++) {
                    float sy2 = side == 0 ? 1f : -1f;
                    g.stroke(2.2f, 1.6f * sy2, 0.9f, 8.5f * sy2, 3.4f, limbCol);
                    g.stroke(0.9f, 8.5f * sy2, 0.1f, 15.5f * sy2, 3.0f, limbCol);
                    g.stroke(0.1f, 15.5f * sy2, tipX, tipY * sy2 - 1.6f * sy2,
                            2.5f, limbCol);
                    // recurve hook past the string groove
                    g.stroke(tipX, tipY * sy2 - 1.6f * sy2, hookX, tipY * sy2,
                            2.2f, limbCol);
                    // lit belly along the archer's side of the limb
                    g.stroke(3.0f, 2.4f * sy2, 1.7f, 8.5f * sy2, 1.1f, limbLit);
                    g.stroke(1.7f, 8.5f * sy2, 0.9f, 15.5f * sy2, 0.9f, limbLit);
                    // shadowed back edge
                    g.stroke(2.2f, 1.0f * sy2, 0.9f, 8.5f * sy2, 1.0f, limbDark);
                    g.circle(hookX, tipY * sy2, 1.6f, limbLit);
                }

                // ---- riser: wrapped grip, arrow shelf, and a sight window so
                // the arrow can sit on the shelf instead of through the wood.
                g.rrect(-3.0f, -4.6f, 7.8f, 9.2f, 2.6f, fadeColor(0xFF6B4A28, opacity));
                g.rrect(-3.0f, -4.6f, 2.2f, 9.2f, 1.2f, fadeColor(0xFF4A3218, opacity));
                g.rrect(-3.0f, -1.2f, 7.8f, 2.4f, 1.0f, fadeColor(0xFF8B6F3A, opacity));
                for (int w2 = 0; w2 < 3; w2++) {
                    g.stroke(-0.6f + w2 * 1.5f, -3.4f, -0.6f + w2 * 1.5f, 3.4f,
                            0.8f, fadeColor(0xFF3E2C18, opacity));
                }
                // upper/lower limb pockets
                g.rrect(-1.4f, 3.4f, 4.2f, 2.0f, 0.8f, fadeColor(0xFF9EA8B8, opacity));
                g.rrect(-1.4f, -5.4f, 4.2f, 2.0f, 0.8f, fadeColor(0xFF9EA8B8, opacity));
                // arrow shelf
                g.rrect(2.0f, 1.0f, 4.6f, 1.6f, 0.6f, fadeColor(0xFFC8B98A, opacity));

                // ---- string: two chords from the tip grooves to the nock. The
                // angle of these chords is the draw: flat-ish when braced, a
                // deep V when loaded.
                int strCol = fadeColor(0xFFE8EEF7, opacity);
                g.stroke(hookX, tipY, nockX, nockY, 1.6f, strCol);
                g.stroke(hookX, -tipY, nockX, nockY, 1.6f, strCol);
                // serving at the nock, brighter where the arrow is pinched
                g.circle(nockX, nockY, 1.7f, fadeColor(0xFFB9C6D8, opacity));

                // ---- loaded arrow: present whenever a shot is available, i.e.
                // always except during the reload and for the one frame the
                // last arrow is in flight.
                // Gone the frame the arrow is in the air, and back again once
                // the archer starts drawing the next one.
                if (!outOfAmmo() && !(attacking && firedThisSwing)) {
                    float aimA = (float) Math.atan2(aimY, aimX) - wAng;
                    float adx = (float) Math.cos(aimA);
                    float ady = (float) Math.sin(aimA);
                    float tailX = nockX + 1f;
                    float tailY = nockY;
                    float headX = tailX + 32f;
                    float headY = tailY + ady * 32f;
                    g.stroke(tailX, tailY, headX, headY, 2.2f,
                            fadeColor(0xFFE8D8B8, opacity));
                    // fletching swept back from the nock
                    float bx = tailX + 2.5f;
                    g.stroke(bx, tailY, bx - 6.5f, tailY - 3.6f, 1.8f,
                            fadeColor(0xFFD84B6B, opacity));
                    g.stroke(bx, tailY, bx - 6.5f, tailY + 3.6f, 1.8f,
                            fadeColor(0xFFD84B6B, opacity));
                    g.stroke(bx - 4f, tailY, bx - 8.5f, tailY - 2.2f, 1.4f,
                            fadeColor(0xFF9C3140, opacity));
                    // broadhead, rotated with the shaft
                    float nx = -ady;
                    float ny = adx;
                    Path tipPath = scratchPath;
                    tipPath.reset();
                    tipPath.moveTo(headX + adx * 7f, headY + ady * 7f);
                    tipPath.lineTo(headX - nx * 3.6f, headY - ny * 3.6f);
                    tipPath.lineTo(headX + adx * 1.5f, headY + ady * 1.5f);
                    tipPath.lineTo(headX + nx * 3.6f, headY + ny * 3.6f);
                    tipPath.close();
                    g.path(tipPath, fadeColor(Painter.mix(c, 0xFFFFFFFF, 0.45f), opacity));
                    // At full draw the head catches a highlight: a loaded bow
                    // should look loaded even in a still frame.
                    if (bowDraw > 0.85f) {
                        float gl = Math.min(1f, (bowDraw - 0.85f) / 0.15f);
                        g.circle(headX + adx * 3f, headY + ady * 3f,
                                1.2f + 1.6f * gl, fadeColor(0xCCFFFFFF, opacity));
                    }
                }

                // ---- strain: the whole bow trembles when held at full draw
                if (bowDraw > 0.9f) {
                    float k2 = Math.min(1f, (bowDraw - 0.9f) / 0.1f);
                    float shake = (float) Math.sin(anim * 52f) * 0.8f * k2;
                    g.stroke(hookX, tipY + shake, nockX, nockY + shake, 1.1f,
                            fadeColor(0x88FFFFFF, opacity));
                    g.stroke(hookX, -tipY + shake, nockX, nockY + shake, 1.1f,
                            fadeColor(0x88FFFFFF, opacity));
                }
                break;
            }
            case Weapons.WAND: {
                // Mage wand: tapered shaft, flared collar, faceted crystal. The
                // crystal flares and throws a shock ring when the special goes
                // off, so casting has a visible source instead of the wand
                // sitting inert while the spell leaves.
                float flare = castFlare();
                g.stroke(-9f, 0f, 22f, 0f, 2.6f, fadeColor(0xFF3C2A1E, opacity));
                g.stroke(-9f, 0f, 22f, 0f, 1.0f, fadeColor(0xFF6B4A2C, opacity));
                g.rrect(-4f, -2.4f, 7f, 4.8f, 1.4f, fadeColor(0xFF9C7A4A, opacity));
                // flared collar the crystal sits in
                Path collar = scratchPath;
                collar.reset();
                collar.moveTo(20f, -4.6f);
                collar.lineTo(24.4f, -3.0f);
                collar.lineTo(24.4f, 3.0f);
                collar.lineTo(20f, 4.6f);
                collar.close();
                g.path(collar, fadeColor(0xFFB08A5A, opacity));
                // faceted crystal: a diamond, lit on one face
                float cp = 0.9f + 0.22f * (float) Math.sin(anim * 7f) + 0.9f * flare;
                float shardX = 29f;
                Path shard = scratchPath;
                shard.reset();
                shard.moveTo(shardX + 6.4f * cp, 0f);
                shard.lineTo(shardX, -4.6f * cp);
                shard.lineTo(shardX - 5.2f * cp, 0f);
                shard.lineTo(shardX, 4.6f * cp);
                shard.close();
                g.path(shard, fadeColor(Painter.mix(rawColor, 0xFFFFFFFF, 0.25f + 0.5f * flare), opacity));
                g.stroke(shardX - 4.4f * cp, 0f, shardX + 5.2f * cp, 0f, 0.8f,
                        fadeColor(0xCCFFFFFF, opacity));
                g.circle(shardX, 0f, (5.4f + 4.5f * flare) * cp * 0.7f,
                        fadeColor(0x66FFFFFF, opacity * (0.35f + 0.65f * flare)));
                // shock ring thrown off by a cast
                if (flare > 0.02f) {
                    float rr = 11f + (1f - flare) * 26f;
                    g.line.setColor(fadeColor(Painter.mix(rawColor, 0xFFFFFFFF, 0.6f),
                            opacity * flare * 0.8f));
                    g.line.setStrokeWidth(1.4f + 1.6f * flare);
                    g.c.drawCircle(shardX, 0f, rr, g.line);
                }
                // orbiting sparkles, more numerous while the cast is flaring
                int sparks = 3 + (int) Math.round(flare * 5f);
                for (int si = 0; si < sparks; si++) {
                    float sa = anim * (4f + 6f * flare) + si * 2.094f;
                    float sr = 11f + (si % 2 == 0 ? 1.4f : 0f) * (float) Math.sin(anim * 9f + si);
                    g.circle(shardX + (float) Math.cos(sa) * sr,
                            (float) Math.sin(sa) * sr,
                            1.3f + 1.0f * flare, fadeColor(0xFFFFFFFF, opacity));
                }
                break;
            }
            case Weapons.BOMB:
                // Classic cartoon round-bomb: big black iron sphere, thick fuse,
                // visible spark and a skull/band highlight so the explosive
                // nature reads instantly (previously 6.5px radius was too small).
                g.circle(3f, 0f, 8.5f, fadeColor(0xFF1E1F26, opacity));
                g.circle(0.5f, -2.5f, 2.6f, fadeColor(0x55FFFFFF, opacity));
                g.rrect(-3f, -3f, 6f, 3f, 1f, fadeColor(c, opacity));
                g.rrect(7f, -7f, 4f, 5f, 1.6f, fadeColor(0xFF8B6F3A, opacity));
                g.stroke(9f, -7f, 14f, -12f, 1.9f, fadeColor(0xFFB08540, opacity));
                float fuseFlick = 1.5f + 0.8f * (float) Math.sin(anim * 24f);
                g.circle(14.5f, -12.5f, fuseFlick, fadeColor(0xFFFFC233, opacity));
                g.circle(14.5f, -12.5f, fuseFlick * 0.55f, fadeColor(0xFFFF5C3A, opacity));
                break;
            case Weapons.BOOMERANG:
                // Classic bent-wing boomerang: two swept airfoil arms meeting
                // at an elbow, thick enough to read at distance (previously
                // two thin chevron strokes looked more like a > sign).
                Path boom = scratchPath;
                boom.reset();
                boom.moveTo(-10f, 4f);
                boom.quadTo(-2f, 2f, 8f, -8f);
                boom.lineTo(11f, -5f);
                boom.quadTo(0f, 5f, -7f, 8f);
                boom.close();
                g.path(boom, c);
                g.stroke(-8f, 5f, 6f, -5f, 1.2f, fadeColor(0xAAFFFFFF, opacity));
                g.circle(6f, -4f, 1.5f, fadeColor(0xFFFFFFFF, opacity));
                break;
            case Weapons.PISTOL: {
                // Keep grip pointing down and sights on top even when aiming left!
                // A pistol is the one ranged weapon whose whole mechanism is
                // visible from the side, so it gets one: the slide is a separate
                // part that blows back on the shot, the barrel hood shows through
                // the gap it opens, a spent casing is flung out of the ejection
                // port and the hammer falls. Watching it cycle is most of what
                // makes it read as a gun rather than a grey block.
                if (Math.cos(wAng) < 0.0) {
                    g.c.scale(1f, -1f);
                }
                float kick = weaponKick();
                // Slide travel is short and violent: fully back on the shot
                // frame, eased forward into battery afterwards.
                float slideX = -4.6f * kick;
                int steel = fadeColor(0xFF565C6B, opacity);
                int steelLit = fadeColor(0xFF868E9E, opacity);
                int steelDark = fadeColor(0xFF3A404C, opacity);
                int black = fadeColor(0xFF1E222B, opacity);

                // ---- raked grip + backstrap (static): the rake is what stops
                // the frame reading as a plain rectangle
                g.c.save();
                g.c.translate(-0.6f, 1.2f);
                g.c.rotate(-9f);
                g.rrect(-3.4f, 0f, 7.4f, 10.4f, 2.2f, fadeColor(0xFF2B3038, opacity));
                g.rrect(-3.4f, 7.4f, 7.4f, 2.4f, 0.8f, fadeColor(c, opacity));
                // checkering on the front strap
                for (int ci = 0; ci < 3; ci++) {
                    g.stroke(-2.6f + ci * 1.7f, 2.6f, -2.6f + ci * 1.7f, 6.4f,
                            0.7f, fadeColor(0xFF454B57, opacity));
                }
                g.c.restore();
                // beavertail where the hand meets the frame
                g.rrect(-6.4f, 0.2f, 4.4f, 2.6f, 1.1f, fadeColor(0xFF2B3038, opacity));

                // ---- frame: dust cover + accessory rail (static). It stops
                // short of the muzzle so the barrel, not the frame, is what
                // sticks out past the slide when the slide is back.
                g.rrect(-5f, -1.4f, 19f, 2.8f, 1.1f, fadeColor(0xFF33383F, opacity));
                g.rrect(4f, 0.8f, 9f, 1.4f, 0.5f, fadeColor(0xFF262A32, opacity));

                // ---- barrel and muzzle: these do NOT move. The slide cycles
                // around them, which is exactly what a locked-breech pistol
                // looks like from the side.
                g.rrect(11f, -4.6f, 10.5f, 3.4f, 1.2f, fadeColor(0xFF9AA2B2, opacity));
                g.rrect(20.4f, -4.9f, 2.2f, 4.0f, 0.9f, fadeColor(0xFF7C8494, opacity));
                g.circle(21.1f, -2.9f, 1.25f, black);

                // ---- trigger + guard (static)
                g.rrect(-1f, 3.2f, 6f, 2.2f, 0.9f, steelDark);
                g.stroke(1.4f, 2.0f, 1.8f, 4.4f, 1.3f, fadeColor(0xFF20242C, opacity));

                // ---- hammer: cocked when ready, fallen on the shot
                float hammerA = 1f - kick;
                g.stroke(-4.2f, -1.2f, -4.2f - 2.4f * hammerA, -1.2f - 2.4f * hammerA,
                        1.9f, fadeColor(0xFF31363F, opacity));

                // ---- slide (moving): wraps the barrel, so it is drawn over it.
                // At rest its nose is flush with the muzzle; the shot uncovers
                // the barrel, which is what makes the travel readable.
                g.rrect(-5.6f + slideX, -6.4f, 28f, 7.2f, 1.8f, steel);
                g.stroke(-5f + slideX, -6.4f, 21.4f + slideX, -6.4f, 1.0f, steelLit);
                // cocking serrations at the rear
                for (int sIdx = 0; sIdx < 4; sIdx++) {
                    float sx2 = -5f + slideX + sIdx * 1.4f;
                    g.stroke(sx2, -4.8f, sx2, -1.2f, 0.9f, fadeColor(0xFF3E434E, opacity));
                }
                // ejection port: opens as the slide travels back
                g.rrect(0.8f + slideX, -5.2f, 7f, 2.1f, 0.6f, fadeColor(0xFF12151A, opacity));
                // slide nose with the muzzle crown set into it
                g.rrect(20.2f + slideX, -5.9f, 2.4f, 6.2f, 0.8f, fadeColor(0xFF454B57, opacity));
                g.circle(21.6f + slideX, -2.9f, 1.2f, black);
                // sights: a front post and a rear notch, both riding the slide
                g.rrect(19.6f + slideX, -8.4f, 1.7f, 2.2f, 0.4f, fadeColor(0xFFDDE4F0, opacity));
                g.rrect(-3.6f + slideX, -8.4f, 3.4f, 2.2f, 0.4f, fadeColor(0xFFDDE4F0, opacity));
                g.rrect(-2.8f + slideX, -8.6f, 1.6f, 1.2f, 0.3f, fadeColor(0xFF0E1116, opacity));

                // ---- spent casing, flung from the port and tumbling away
                if (shotT < 0.26f) {
                    float cu = Math.max(0f, shotT) / 0.26f;
                    float cxp = 4f + slideX + cu * 8f;
                    float cyp = -7.5f - cu * 8f + 24f * cu * cu;
                    int brass = fadeColor(0xFFE0B040, opacity * (1f - cu * 0.7f));
                    g.c.save();
                    g.c.translate(cxp, cyp);
                    g.c.rotate(-cu * 430f);
                    g.rrect(-1.6f, -0.9f, 3.2f, 1.8f, 0.5f, brass);
                    g.c.restore();
                }
                break;
            }
            case Weapons.ENERGY_BLADE:
                // Two-handed emitter hilt + high-energy plasma core.
                g.rrect(-12f, -2.8f, 14f, 5.6f, 2f, fadeColor(0xFF384650, opacity));
                g.rrect(0f, -5f, 2.6f, 10f, 1f, fadeColor(0xFF8AA2B4, opacity));
                drawBlade(g, 2.5f, d.reach - 2.5f, 4.2f, c);
                g.stroke(3.5f, 0f, d.reach - 1f, 0f, 1.5f, fadeColor(0xFFE8FFFF, opacity));
                break;
            case Weapons.KATANA: {
                // Curved single-edged uchigatana with wrapped tsuka, circular tsuba, and gleaming hamon.
                g.rrect(-13.5f, -1.9f, 14.5f, 3.8f, 1.6f, fadeColor(0xFF2B2233, opacity));
                g.stroke(-11f, -1.5f, -3f, 1.5f, 1.1f, fadeColor(0xFFD84B6B, opacity));
                g.rrect(0f, -4.8f, 2.4f, 9.6f, 1.2f, fadeColor(0xFFD4AF37, opacity));
                Path kb = scratchPath;
                kb.reset();
                kb.moveTo(2.2f, -1.8f);
                kb.quadTo(d.reach * 0.55f, -4.6f, d.reach, -1.6f);
                kb.lineTo(d.reach - 5.5f, 1.6f);
                kb.quadTo(d.reach * 0.52f, 0.4f, 2.2f, 1.6f);
                kb.close();
                g.path(kb, c);
                g.stroke(4f, -1.4f, d.reach - 3f, -1.5f, 1.1f, fadeColor(0xCCFFFFFF, opacity));
                break;
            }
            case Weapons.BLINK_DAGGER: {
                // Phase-crystal assassin dagger with twin cross-fangs & glowing cyan edge.
                g.circle(-9.5f, 0f, 2.5f, c);
                g.rrect(-8f, -2f, 9.5f, 4f, 1.5f, fadeColor(0xFF283446, opacity));
                g.stroke(0.5f, -5.5f, 3.2f, 0f, 2.0f, fadeColor(0xFF9EEAF9, opacity));
                g.stroke(0.5f, 5.5f, 3.2f, 0f, 2.0f, fadeColor(0xFF9EEAF9, opacity));
                drawBlade(g, 1.5f, d.reach - 8f, 4.4f, c);
                g.stroke(4f, 0f, d.reach - 9f, 0f, 1.3f, fadeColor(0xEEFFFFFF, opacity));
                break;
            }
            case Weapons.CHAIN_HOOK: {
                // Winch launcher with a three-fluke grapple claw on the muzzle.
                // The claw is the point of the weapon: it hangs open while the
                // hook is ready, clamps shut the instant it is fired, opens again
                // as a fresh hook is loaded, and the winch drum spins while the
                // chain is reeled back in. Before this it was two static prongs,
                // so the tether -- the reason to pick it -- was invisible.
                if (Math.cos(wAng) < 0.0) {
                    g.c.scale(1f, -1f);
                }
                // 1 = clamped shut, 0 = flukes wide open. Shut on the shot,
                // opening again as the launcher reloads.
                float close = 1f - smoothstep(0f, 0.10f, shotT);
                if (outOfAmmo()) {
                    float rt = Math.max(0.1f, Weapons.reloadTime(weapon));
                    close = 1f - smoothstep(0.45f, 0.95f,
                            1f - Math.max(0f, Math.min(1f, reloadT / rt)));
                }
                int steel = fadeColor(0xFF8894A6, opacity);
                int steelDark = fadeColor(0xFF3B4552, opacity);
                int gunBody = fadeColor(0xFF495464, opacity);

                // ---- launcher body: grip, receiver, winch housing
                g.rrect(-5f, 0.6f, 6.4f, 8.0f, 1.8f, fadeColor(0xFF2A313C, opacity));
                g.rrect(-6f, -5.6f, 21f, 7.4f, 2.4f, gunBody);
                g.stroke(-5.4f, -5.4f, 14.4f, -5.4f, 0.9f, fadeColor(0xFF66748A, opacity));
                // muzzle collar
                g.rrect(13.4f, -3.6f, 3.4f, 7.2f, 1.2f, steelDark);
                // trigger + guard
                g.stroke(-2.4f, 1.6f, -2.8f, 4.4f, 1.2f, fadeColor(0xFF20242C, opacity));
                g.rrect(-3.6f, 4.0f, 4.6f, 1.2f, 0.5f, steelDark);

                // ---- winch drum, spinning while the chain is reeled in
                float spin = outOfAmmo() ? anim * 320f : anim * 22f;
                g.c.save();
                g.c.translate(2.2f, -1.8f);
                g.c.rotate(spin);
                g.circle(0f, 0f, 3.4f, fadeColor(0xFF232C37, opacity));
                for (int sp = 0; sp < 3; sp++) {
                    float sa = sp * 2.094f;
                    g.stroke(0f, 0f, (float) Math.cos(sa) * 2.9f,
                            (float) Math.sin(sa) * 2.9f, 1.1f, steel);
                }
                g.c.restore();
                g.circle(2.2f, -1.8f, 1.0f, steel);

                // ---- the claw. Each fluke is a talon: it sweeps out and
                // forward, then hooks back toward the launcher. That backward
                // turn is what makes it a grapple rather than a trident, and it
                // is why the open/closed states read at all.
                float clawX = 16.4f;
                float open = 1f - close;
                for (int fk = -1; fk <= 1; fk++) {
                    float sgn = fk;
                    // Direction of the fluke: fk=0 straight ahead, +-1 splayed.
                    float px2 = clawX, py2 = sgn * 1.0f;
                    float outY = sgn * (2.4f + 4.6f * open);
                    float outX = clawX + 4.4f - 1.4f * close;
                    float hookX = clawX + 6.4f - 2.0f * close;
                    float hookY = outY + sgn * (2.6f + 2.4f * open) * (sgn == 0f ? 0.4f : 1f);
                    // shank, then the barb curling back
                    g.stroke(px2, py2, outX, outY, 2.2f, steel);
                    g.stroke(outX, outY, hookX, hookY, 2.0f, steel);
                    g.stroke(hookX, hookY, hookX - 2.6f, hookY + sgn * 2.2f, 1.7f, steel);
                    // dark inner edge so the talon has a visible thickness
                    g.stroke(outX, outY - sgn * 0.6f, hookX - 0.5f, hookY - sgn * 0.9f,
                            0.8f, fadeColor(0xFF4B5563, opacity));
                }
                // pivot pin the flukes hinge on
                g.circle(clawX - 0.4f, 0f, 1.5f, fadeColor(0xFF2A3441, opacity));

                // chain spilling out of the drum while a hook is away
                if (outOfAmmo()) {
                    g.stroke(clawX + 7.4f, 0f, clawX + 15f, 1.8f, 1.3f,
                            fadeColor(0xFFB8C2D1, opacity));
                    g.circle(clawX + 16.2f, 2.0f, 1.6f, steel);
                }
                break;
            }
            case Weapons.ICE_STAFF: {
                // Two-handed glacier staff. The suspension ring around the shard
                // closes and the shard ices over when the staff is cast, so the
                // frost caster visibly does something at the moment it casts.
                float flare = castFlare();
                g.stroke(-18f, 0f, 30f, 0f, 3.2f, fadeColor(0xFF425B76, opacity));
                g.stroke(-18f, -0.9f, 28f, -0.9f, 0.9f, fadeColor(0xFF7397B8, opacity));
                g.rrect(-6f, -2.3f, 10f, 4.6f, 1.5f, fadeColor(0xFF8AB6D6, opacity));
                // claws holding the shard
                g.stroke(27f, 0f, 32f, -7.5f, 2.0f, fadeColor(0xFFB8F2E6, opacity));
                g.stroke(27f, 0f, 32f, 7.5f, 2.0f, fadeColor(0xFFB8F2E6, opacity));
                // the shard itself, growing and brightening on a cast
                float cs = 1f + 0.55f * flare;
                Path gem = scratchPath;
                gem.reset();
                gem.moveTo(38f + 5.6f * cs, 0f);
                gem.lineTo(34f + 1.5f * cs, -5.4f * cs);
                gem.lineTo(31f - 1f * cs, 0f);
                gem.lineTo(34f + 1.5f * cs, 5.4f * cs);
                gem.close();
                g.path(gem, c);
                g.stroke(30f, 0f, 38f + 5.0f * cs, 0f, 0.9f, fadeColor(0xCCFFFFFF, opacity));
                g.circle(35.5f + 1.5f * cs, 0f, 1.6f + 1.6f * flare,
                        fadeColor(0xEEFFFFFF, opacity));
                // frozen suspension ring, closing in as the frost builds
                float rr = 15f - 5.5f * flare;
                g.line.setColor(fadeColor(0xFFB8F2E6, opacity * (0.55f + 0.45f * flare)));
                g.line.setStrokeWidth(1.2f + 1.4f * flare);
                scratchRect.set(34.6f - rr, -rr, 34.6f + rr, rr);
                g.c.drawOval(scratchRect, g.line);
                // cold vapour falling away
                if (flare > 0.02f) {
                    for (int mi = 0; mi < 4; mi++) {
                        float mu = ((anim * 0.9f + mi * 0.26f) % 1f);
                        g.circle(34f + (mi - 1.5f) * 3.4f,
                                6f + mu * 13f,
                                (1.9f - 1.1f * mu) * flare,
                                fadeColor(0x99DCF7FF, opacity * flare * (1f - mu)));
                    }
                }
                break;
            }
            case Weapons.SCYTHE: {
                // Reaper polearm: dark shaft and a broad crescent blade whose
                // tips both taper to points. The blade sweeps forward and up off
                // the shaft top, because a stub on the end of a pole does not
                // read as a scythe in the middle of a fight.
                if (Math.cos(wAng) < 0.0) {
                    g.c.scale(1f, -1f);
                }
                g.stroke(-24f, 0f, d.reach - 20f, 0f, 3.6f, fadeColor(0xFF3A2D4C, opacity));
                g.rrect(2f, -2.5f, 8.5f, 5f, 1.5f, fadeColor(0xFF6E578A, opacity));
                g.circle(-24.5f, 0f, 2.6f, fadeColor(0xFF9D84B7, opacity));
                float bx = d.reach - 20f;
                Path crescent = scratchPath;
                crescent.reset();
                crescent.moveTo(bx - 2f, 2f);
                crescent.lineTo(bx + 5f, -13f);
                crescent.lineTo(bx + 14f, -20f);
                crescent.lineTo(bx + 21f, -19f);
                crescent.lineTo(bx + 13f, -13.5f);
                crescent.lineTo(bx + 7f, -6f);
                crescent.lineTo(bx + 3f, 3f);
                crescent.close();
                g.path(crescent, c);
                g.circle(bx + 19f, -18.4f, 1.6f, fadeColor(0xCCFFFFFF, opacity));
                g.stroke(bx + 5f, -12f, bx + 12f, -17.5f, 1.4f, fadeColor(0xAAFFFFFF, opacity));
                break;
            }
            case Weapons.SHURIKEN: {
                // Held 4-blade giant ninja star ready to hurl
                g.stroke(-12f, 0f, 12f, 0f, 3.8f, c);
                g.stroke(0f, -12f, 0f, 12f, 3.8f, c);
                g.stroke(-8f, -8f, 8f, 8f, 2.4f, fadeColor(0xFFDFF9FF, opacity));
                g.stroke(-8f, 8f, 8f, -8f, 2.4f, fadeColor(0xFFDFF9FF, opacity));
                g.circle(0f, 0f, 3.2f, fadeColor(0xFF1E293B, opacity));
                break;
            }
            case Weapons.CROSSBOW: {
                // A crossbow spends most of its life being cocked, so the string
                // is the moving part: drawn back with a bolt on the rail when
                // ready, sprung forward on the shot, hauled back by the winch as
                // the magazine refills. The prod is a real recurve -- it bows
                // forward at the middle and its tips sweep back -- so it reads as
                // a bow mounted across the stock rather than a funnel.
                if (Math.cos(wAng) < 0.0) {
                    g.c.scale(1f, -1f);
                }
                float span = crossbowSpan();
                int wood = fadeColor(0xFF5A402A, opacity);
                int woodLit = fadeColor(0xFF7B5C3C, opacity);
                int steel = fadeColor(0xFFC9CFDA, opacity);
                int steelDim = fadeColor(0xFF8B93A1, opacity);

                // ---- stock: butt, wrist, rail, fore-end
                g.rrect(-13f, -2.6f, 9.5f, 5.2f, 2f, wood);
                g.rrect(-14.6f, -3.4f, 2.8f, 6.8f, 1.2f, fadeColor(0xFF3A281A, opacity));
                g.rrect(-3.5f, -2.0f, 21f, 4.0f, 1.5f, wood);
                g.stroke(-3.5f, -2.0f, 16f, -2.0f, 0.9f, woodLit);
                // bolt channel down the rail
                g.rrect(0f, -0.65f, 16.5f, 1.3f, 0.6f, fadeColor(0xFF2A1C10, opacity));
                // trigger + guard
                g.stroke(-2.2f, 2.0f, -2.6f, 4.8f, 1.3f, fadeColor(0xFF20242C, opacity));
                g.rrect(-3.3f, 4.4f, 5f, 1.3f, 0.6f, fadeColor(0xFF3A404C, opacity));

                // ---- prod: a recurve bow lying across the stock. The middle
                // bows forward, the tips sweep back, and the whole thing flexes
                // flatter as the string is hauled back.
                // One continuous limb through the mount, drawn as a shallow
                // parabola: forward-most at the middle, sweeping back to the
                // tips. Segmenting a curve keeps the silhouette a bow instead of
                // a funnel, and the taper is what makes it read as a prod.
                float bulge = 13.6f - 1.2f * span;      // forward-most point
                float tipY2 = 14.4f + 1.2f * span;      // tip spread opens on draw
                float tipX = 4.6f + 1.8f * span;        // tips sweep well back of it
                float bend = bulge - tipX;
                final int LIMB_SEGS = 9;
                float prevX = bulge, prevY = -tipY2;
                for (int seg2 = 1; seg2 <= LIMB_SEGS; seg2++) {
                    float u = -1f + 2f * seg2 / LIMB_SEGS;   // -1 (top) .. +1
                    float qx2 = bulge - bend * u * u;
                    float qy2 = tipY2 * u;
                    float w2 = 3.0f - 1.1f * Math.abs(u);
                    g.stroke(prevX, prevY, qx2, qy2, w2, c);
                    prevX = qx2;
                    prevY = qy2;
                }
                // lit edge down the belly of the prod (the archer's side)
                for (int seg3 = 1; seg3 <= LIMB_SEGS; seg3++) {
                    float u = -1f + 2f * seg3 / LIMB_SEGS;
                    float uPrev = -1f + 2f * (seg3 - 1) / LIMB_SEGS;
                    g.stroke(bulge - bend * uPrev * uPrev + 0.8f, tipY2 * uPrev,
                            bulge - bend * u * u + 0.8f, tipY2 * u,
                            1.0f, fadeColor(0xFFFFE6A8, opacity));
                }
                // slim steel lugs where the string is tied off
                g.circle(bulge - bend, -tipY2, 1.4f, steelDim);
                g.circle(bulge - bend, tipY2, 1.4f, steelDim);

                // ---- string: always spans the current nock, so how loaded the
                // weapon is is legible in a single frame
                float nockX = 12.5f - 15.5f * span;
                g.stroke(tipX, -tipY2, nockX, 0f, 1.3f, fadeColor(0xFFEDEDED, opacity));
                g.stroke(tipX, tipY2, nockX, 0f, 1.3f, fadeColor(0xFFEDEDED, opacity));

                // ---- loaded bolt, tail on the string, head over the fore-end
                if (!outOfAmmo() && span > 0.5f) {
                    float tail = nockX + 0.8f;
                    g.stroke(tail, 0f, 20.5f, 0f, 1.9f, fadeColor(0xFFE8D8B8, opacity));
                    // fletching right behind the nock
                    g.stroke(tail + 2.2f, 0f, tail + 0.2f, -2.4f, 1.4f,
                            fadeColor(0xFF4B7FCC, opacity));
                    g.stroke(tail + 2.2f, 0f, tail + 0.2f, 2.4f, 1.4f,
                            fadeColor(0xFF4B7FCC, opacity));
                    // tapered steel head, not a block
                    Path head = scratchPath;
                    head.reset();
                    head.moveTo(24.6f, 0f);
                    head.lineTo(20.4f, -2.7f);
                    head.lineTo(21.2f, 0f);
                    head.lineTo(20.4f, 2.7f);
                    head.close();
                    g.path(head, steel);
                }

                // ---- winch: ratchets round as the string is hauled back
                g.c.save();
                g.c.translate(-5.5f, 0f);
                g.c.rotate(span * 300f);
                g.stroke(-2.4f, 0f, 2.4f, 0f, 1.5f, steelDim);
                g.stroke(0f, -2.4f, 0f, 2.4f, 1.5f, steelDim);
                g.c.restore();
                g.circle(-5.5f, 0f, 1.8f, fadeColor(0xFF3A404C, opacity));
                g.circle(-5.5f, 0f, 0.85f, steel);
                break;
            }
            case Weapons.BATTLE_GUITAR: {
                if (Math.cos(wAng) < 0.0) {
                    g.c.scale(1f, -1f);
                }
                // Flying-V electric rock guitar held neck-forward like an axe
                Path vBody = scratchPath;
                vBody.reset();
                vBody.moveTo(14f, 0f);
                vBody.lineTo(-4f, -11f);
                vBody.lineTo(2f, 0f);
                vBody.lineTo(-4f, 11f);
                vBody.close();
                g.path(vBody, c);
                g.stroke(8f, 0f, d.reach - 4f, 0f, 3.4f, fadeColor(0xFF282032, opacity));
                g.rrect(d.reach - 6f, -3.2f, 8f, 6.4f, 1.8f, c);
                g.circle(7f, 0f, 2.6f, fadeColor(0xFFFFFFFF, opacity));
                break;
            }
            case Weapons.TRIDENT: {
                float shaftEnd = d.reach - 15f;
                g.stroke(-20f, 0f, shaftEnd, 0f, 3.4f, fadeColor(0xFF1B4D6B, opacity));
                g.rrect(6f, -2.4f, 8f, 4.8f, 1.5f, fadeColor(0xFFFFD166, opacity));
                g.stroke(shaftEnd, -7.5f, shaftEnd, 7.5f, 3.0f, c);
                drawBlade(g, shaftEnd, 14f, 2.2f, c);
                g.stroke(shaftEnd, -7.5f, shaftEnd + 12f, -6.5f, 2.5f, c);
                g.stroke(shaftEnd, 7.5f, shaftEnd + 12f, 6.5f, 2.5f, c);
                break;
            }
            case Weapons.PORTAL_GUN: {
                if (Math.cos(wAng) < 0.0) {
                    g.c.scale(1f, -1f);
                }
                g.rrect(-8f, -4.5f, 20f, 8.5f, 4f, fadeColor(0xFFF1F5F9, opacity));
                g.rrect(-4f, 3f, 5.5f, 7.5f, 1.8f, fadeColor(0xFF334155, opacity));
                g.circle(13.5f, -0.5f, 4.2f, fadeColor(0xFF38BDF8, opacity));
                g.circle(13.5f, -0.5f, 2.1f, c);
                break;
            }
            case Weapons.LASER_GUN: {
                if (Math.cos(wAng) < 0.0) {
                    g.c.scale(1f, -1f);
                }
                g.rrect(-8f, -4.8f, 22f, 8.2f, 2.6f, fadeColor(0xFF283044, opacity));
                g.rrect(-4f, 2.5f, 5.5f, 7.5f, 1.8f, fadeColor(0xFF1A202C, opacity));
                g.rect(-1f, -2.6f, 14f, 2.6f, c);
                g.rect(12f, -2.0f, 6f, 1.8f, fadeColor(0xFFFFFFFF, opacity));
                break;
            }
            case Weapons.FLAIL: {
                // Spiked chain mace. The head hangs off the chain at the angle
                // the spring simulation has settled on, so it trails behind the
                // haft through a swing, overshoots when the swing stops, and
                // drops under gravity when the fighter stands still. The links
                // are strung along the same arc, which is what makes the chain
                // look like it is carrying the weight.
                float haftEnd = 19f;
                // Short enough that the head stays in the fight: at half the
                // weapon's reach it swung through the floor on every downward
                // slash, which read as a bug rather than as weight.
                float chainLen = d.reach * 0.34f;
                float lag = flailLag;
                // Chain leaves the haft along the head's direction, dropping as
                // it goes: a straight line of links reads as a rod.
                float dirX = (float) Math.cos(lag * 0.85f);
                float dirY = (float) Math.sin(lag * 0.85f);
                float ballX = haftEnd + dirX * chainLen;
                float ballY = dirY * chainLen + 2.5f * (1f - Math.abs(lag));
                // Haft: wrapped grip, steel collar, slight taper to the tip
                g.stroke(-9f, 0f, haftEnd, 0f, 4.0f, fadeColor(0xFF4A382B, opacity));
                g.stroke(-9f, -0.9f, haftEnd - 3f, -0.9f, 1.1f, fadeColor(0xFF6E5540, opacity));
                g.rrect(-10f, -2.4f, 4.4f, 4.8f, 1.6f, fadeColor(0xFF2F2118, opacity));
                for (int wk = 0; wk < 4; wk++) {
                    g.stroke(6f + wk * 3f, -1.9f, 6f + wk * 3f, 1.9f, 1.0f,
                            fadeColor(0xFF2F2118, opacity));
                }
                g.rrect(haftEnd - 4.4f, -3.2f, 5.2f, 6.4f, 1.8f, fadeColor(0xFF94A3B8, opacity));

                // Chain: links along the arc, each one rotated across the
                // tangent so the chain reads as links rather than a dashed line
                final int LINKS = 5;
                for (int k = 1; k <= LINKS; k++) {
                    float t = k / (float) (LINKS + 0.4f);
                    float linkX = haftEnd + (ballX - haftEnd) * t;
                    float linkY = (ballY) * t;
                    float sag2 = 1.6f * (float) Math.sin(t * Math.PI);
                    g.c.save();
                    g.c.translate(linkX, linkY + sag2);
                    // alternate links lie across the chain so it reads as links
                    g.c.rotate((float) Math.toDegrees(lag * 0.85f)
                            + (k % 2 == 0 ? 90f : 0f));
                    g.line.setColor(fadeColor(0xFFB8C2D1, opacity));
                    g.line.setStrokeWidth(1.7f);
                    g.c.drawOval(-2.4f, -1.4f, 2.4f, 1.4f, g.line);
                    g.c.restore();
                }

                // Head: iron ball, then spikes drawn after it so they always
                // read even when the head is over the fighter's silhouette
                g.c.save();
                g.c.translate(ballX, ballY);
                g.c.rotate((float) Math.toDegrees(lag));
                g.circle(0f, 0f, 9.6f, fadeColor(0xFF0B111C, opacity));
                g.circle(0f, 0f, 8.4f, c);
                g.circle(-2.6f, -2.6f, 2.6f, fadeColor(0x66FFFFFF, opacity));
                int spike = fadeColor(0xFFE2E8F0, opacity);
                int spikeDark = fadeColor(0xFF8792A4, opacity);
                for (int k = 0; k < 8; k++) {
                    float sp = k * 0.785f + 0.39f;
                    float c1 = (float) Math.cos(sp);
                    float s1 = (float) Math.sin(sp);
                    g.stroke(7.4f * c1, 7.4f * s1, 13.4f * c1, 13.4f * s1, 3.0f, spike);
                    // shadowed base so the spike is a cone, not a stick
                    g.stroke(7.0f * c1, 7.0f * s1, 8.6f * c1, 8.6f * s1, 3.6f, spikeDark);
                }
                g.c.restore();
                break;
            }
            case Weapons.CARDS: {
                // A fanned hand of razor cards held at the corner: three cards
                // splayed open with red pips, a white rim, and a glint on the
                // cutting edge. A single small card just looked like a tile.
                for (int k = 0; k < 3; k++) {
                    g.c.save();
                    g.c.rotate(-16f + k * 15f);
                    g.rrect(2f, -13f, 13f, 26f, 2f, fadeColor(0xFF0B1020, opacity));
                    g.rrect(3f, -12f, 11f, 24f, 1.6f,
                            fadeColor(k == 2 ? 0xFFF8FAFC : 0xFFDCE4F0, opacity));
                    g.rrect(4.4f, -10.4f, 8.2f, 20.8f, 1.2f,
                            k == 2 ? c : fadeColor(Painter.mix(rawColor, 0xFFFFFFFF, 0.4f), opacity));
                    g.circle(8.5f, 0f, 2.4f, fadeColor(0xFFE63946, opacity));
                    g.circle(8.5f, 0f, 1.1f, fadeColor(0xFFFFFFFF, opacity));
                    g.c.restore();
                }
                g.stroke(6f, -11f, 13f, -6f, 1.2f, fadeColor(0xCCFFFFFF, opacity));
                break;
            }
            case Weapons.PICKAXE: {
                // War pick: haft, steel collar, and one long curved spike whose
                // point bites well past the collar, plus a short flat adze on
                // the back. The long sweep is what says "pick"; a short wedge
                // head reads as a hatchet.
                float headX = d.reach - 16f;
                g.stroke(-12f, 0f, headX + 3f, 0f, 3.8f, fadeColor(0xFF6B4F35, opacity));
                g.rrect(-12f, -2.6f, 5f, 5.2f, 1.8f, fadeColor(0xFF4A3421, opacity));
                g.rrect(headX - 1f, -5.2f, 6.4f, 10.4f, 2.2f, fadeColor(0xFF64748B, opacity));
                Path beak = scratchPath;
                beak.reset();
                beak.moveTo(headX + 4f, -5f);
                beak.lineTo(headX + 12f, -9.5f);
                beak.lineTo(headX + 24f, -14f);
                beak.lineTo(headX + 26f, -9.5f);
                beak.lineTo(headX + 15f, -5f);
                beak.lineTo(headX + 8f, 1.5f);
                beak.close();
                g.path(beak, c);
                g.stroke(headX + 11f, -9f, headX + 22f, -12.6f, 1.4f,
                        fadeColor(0xDDFFFFFF, opacity));
                Path adze = scratchPath;
                adze.reset();
                adze.moveTo(headX - 1f, -5f);
                adze.lineTo(headX - 10f, -7.4f);
                adze.lineTo(headX - 12f, -3.4f);
                adze.lineTo(headX - 4f, -1f);
                adze.close();
                g.path(adze, fadeColor(0xFF94A3B8, opacity));
                g.stroke(headX - 1f, -4.8f, headX + 6f, -4.8f, 1.3f,
                        fadeColor(0xFFE2E8F0, opacity));
                break;
            }
            case Weapons.UMBRELLA: {
                // Battle parasol: hooked handle, shaft ending just inside the
                // canopy, and an open ribbed fan. The shaft stops inside the
                // canopy, because a pole poking out the far side reads as an
                // arrow rather than a parasol.
                float hub = d.reach - 10f;
                g.stroke(-8f, 0f, hub, 0f, 2.6f, fadeColor(0xFF475569, opacity));
                g.stroke(-8f, 0f, -11f, 4.4f, 2.6f, fadeColor(0xFFFFD166, opacity));
                g.stroke(-11f, 4.4f, -14f, 2.6f, 2.6f, fadeColor(0xFFFFD166, opacity));
                Path canopy = scratchPath;
                canopy.reset();
                canopy.moveTo(hub, 0f);
                canopy.lineTo(hub - 9f, -16f);
                canopy.lineTo(hub - 16f, -7f);
                canopy.lineTo(hub - 24f, -12f);
                canopy.lineTo(hub - 28f, 0f);
                canopy.lineTo(hub - 24f, 12f);
                canopy.lineTo(hub - 16f, 7f);
                canopy.lineTo(hub - 9f, 16f);
                canopy.close();
                g.path(canopy, c);
                int rib = fadeColor(0xCCFFFFFF, opacity);
                g.stroke(hub - 9f, -16f, hub - 2f, 0f, 1.2f, rib);
                g.stroke(hub - 24f, -12f, hub - 2f, 0f, 1.2f, rib);
                g.stroke(hub - 28f, 0f, hub - 2f, 0f, 1.2f, rib);
                g.stroke(hub - 24f, 12f, hub - 2f, 0f, 1.2f, rib);
                g.stroke(hub - 9f, 16f, hub - 2f, 0f, 1.2f, rib);
                g.circle(hub, 0f, 2.6f, fadeColor(0xFFFFD166, opacity));
                break;
            }
            case Weapons.SCEPTER: {
                // Void scepter: banded haft under a gold cup, two short caging
                // arms, and a black orb crossed by a tilted accretion ring. On a
                // cast the orb swells, its halo blooms and the ring is flung
                // outward, so the void weapon has a visible event.
                float flare = castFlare();
                float orbX = d.reach * 0.62f;
                g.stroke(-14f, 0f, orbX - 8f, 0f, 3.4f, fadeColor(0xFF2D1B4E, opacity));
                g.stroke(-14f, -0.9f, orbX - 9f, -0.9f, 0.9f, fadeColor(0xFF5B3B8C, opacity));
                g.rrect(-6f, -3f, 10f, 6f, 1.4f, fadeColor(0xFF9D4EDD, opacity));
                g.rrect(orbX - 14f, -2.8f, 5f, 5.6f, 1.4f, fadeColor(0xFFFFD700, opacity));
                Path cup = scratchPath;
                cup.reset();
                cup.moveTo(orbX - 6f, -6f);
                cup.lineTo(orbX + 6f, -6f);
                cup.lineTo(orbX + 3.6f, 4.4f);
                cup.lineTo(orbX - 3.6f, 4.4f);
                cup.close();
                g.path(cup, fadeColor(0xFFFFD700, opacity));
                g.stroke(orbX - 6f, -5f, orbX - 7.4f, -15.4f, 2.2f,
                        fadeColor(0xFFFFD700, opacity));
                g.stroke(orbX + 6f, -5f, orbX + 7.4f, -15.4f, 2.2f,
                        fadeColor(0xFFFFD700, opacity));
                // halo blooms; the orb itself swells slightly
                float orbR = 8.6f + 1.6f * flare;
                g.circle(orbX, -2.4f, orbR + 4f + 7f * flare,
                        fadeColor(Painter.mix(0xFFB5179E, 0xFFFFFFFF, 0.3f),
                                opacity * (0.25f + 0.55f * flare)));
                g.circle(orbX, -2.4f, orbR, fadeColor(0xFF0E0616, opacity));
                g.circle(orbX, -2.4f, orbR - 1.4f, fadeColor(0xFF1A0B24, opacity));
                g.line.setColor(fadeColor(0x99FFFFFF, opacity));
                g.line.setStrokeWidth(1.2f);
                g.c.drawCircle(orbX, -2.4f, orbR - 0.6f, g.line);
                g.circle(orbX - 3f, -5.6f, 2.0f + 0.8f * flare,
                        fadeColor(0x99FFFFFF, opacity));
                // accretion ring: flung outward by the cast
                float ringRX = 11f + 7f * flare;
                float ringRY = 3f - 1.2f * flare;
                g.line.setColor(fadeColor(Painter.mix(c, 0xFFFFFFFF, 0.35f * flare),
                        opacity));
                g.line.setStrokeWidth(2.4f + 1.4f * flare);
                scratchRect.set(orbX - ringRX, -2.4f - ringRY, orbX + ringRX, -2.4f + ringRY);
                g.c.drawOval(scratchRect, g.line);
                g.circle(orbX + ringRX - 1.6f, -3.4f, 1.5f + 1.2f * flare, c);
                break;
            }
            case Weapons.NUNCHUCKS: {
                // Two octagonal batons linked by a short chain (3 visible
                // links) that spins during attacks, so the tethered nature of
                // the nunchaku reads even at rest (previously a single solid
                // stroke hid the fact that they're two sticks on a cord).
                float swingSpin = attacking ? (float) Math.sin(anim * 28f) * 11f : 0f;
                g.stroke(-4f, 0f, 14f, 0f, 4.4f, fadeColor(0xFF7C4D2B, opacity));
                g.rrect(-4f, -3f, 18f, 6f, 2f, c);
                // chain links between the two batons
                for (int li = 0; li < 3; li++) {
                    float cx = 16f + li * 4f;
                    float cy = (float) Math.sin(anim * 16f + li) * 1.2f;
                    g.circle(cx, cy, 1.4f, fadeColor(0xFFCBD5E1, opacity));
                }
                g.stroke(28f, swingSpin * 0.3f, d.reach - 2f, swingSpin, 4.4f, fadeColor(0xFF7C4D2B, opacity));
                g.rrect(28f, swingSpin * 0.3f - 3f, d.reach - 30f, 6f, 2f, c);
                break;
            }
            case Weapons.YOYO: {
                // Tethered trick toy. The string is a real slack curve from the
                // hand to the axle, the disc sleeps at the end of it when idle
                // and is thrown to full reach on a swing, and the special runs
                // it all the way round the hand with the string taut. The disc
                // also spins, and the spin blurs the rim decal -- a yoyo that
                // does not spin reads as a coin on a string.
                float out = yoyoOut;
                // Yo-Yo is a thrown weapon and carries no melee reach, so its
                // string length is its own number rather than d.reach.
                final float YOYO_LENGTH = 30f;
                float discDist = 10f + YOYO_LENGTH * out;
                float ang = -0.20f;              // hangs slightly below the hand
                float dx2, dy2;
                boolean looping = yoyoLoopT < 90f;
                if (looping) {
                    // One clean loop around the hand, string taut throughout.
                    float u = Math.max(0f, Math.min(1f, yoyoLoopT / 0.62f));
                    float orbit = (float) (Math.PI * 2f * u);
                    // The loop is tighter than the throw: the trick is the disc
                    // going round the hand, not a 30 px orbit that leaves the
                    // fighter's silhouette entirely.
                    float r = YOYO_LENGTH * (0.34f + 0.20f * (float) Math.sin(u * Math.PI));
                    dx2 = (float) Math.cos(orbit) * r;
                    dy2 = (float) Math.sin(orbit) * r;
                } else {
                    // Hanging, sagging outward as it is thrown
                    dx2 = (float) Math.cos(ang) * discDist;
                    dy2 = (float) Math.sin(ang) * discDist;
                    // a thrown yoyo briefly overshoots then comes back into line
                    dy2 += (1f - out) * 2.2f;
                }

                // ---- string: a slack curve from the hand to the axle, which
                // straightens out as the disc is thrown
                float slack = (1f - out) * 3.2f;
                int str = fadeColor(0xFFDCE5F0, opacity);
                float px = 0f, py = 0f;
                for (int k = 1; k <= 6; k++) {
                    float t = k / 6f;
                    float qx = dx2 * t;
                    float qy = dy2 * t + slack * (float) Math.sin(t * Math.PI)
                            * (looping ? 0.15f : 1f);
                    g.stroke(px, py, qx, qy, 1.2f, str);
                    px = qx;
                    py = qy;
                }

                // ---- disc: rim, sidewall, face, axle
                float rx = dx2, ry = dy2;
                g.circle(rx, ry, 9.0f, fadeColor(0xFF0B111C, opacity));
                g.circle(rx, ry, 8.2f, c);
                // rim highlight on the throwing edge
                g.circle(rx, ry, 6.4f, fadeColor(Painter.mix(c, 0xFFFFFFFF, 0.35f), opacity));
                g.circle(rx, ry, 5.0f, fadeColor(0xFFFFFAF0, opacity));
                // spinning face decal: two blades, rotating
                g.c.save();
                g.c.translate(rx, ry);
                g.c.rotate((float) Math.toDegrees(yoyoSpin));
                for (int bl = 0; bl < 2; bl++) {
                    g.c.save();
                    g.c.rotate(bl * 180f);
                    Path blade = scratchPath;
                    blade.reset();
                    blade.moveTo(0f, -0.9f);
                    blade.lineTo(4.4f, -3.4f);
                    blade.lineTo(4.4f, 3.4f);
                    blade.lineTo(0f, 0.9f);
                    blade.close();
                    g.path(blade, fadeColor(0xFF1E293B, opacity));
                    g.c.restore();
                }
                g.c.restore();
                // spin blur once it is really turning
                if (out > 0.35f || looping) {
                    int blurA = Math.min(120, (int) (90f * out + (looping ? 60f : 0f)));
                    g.line.setColor((fadeColor(0xFF1E293B, opacity) & 0x00FFFFFF) | (blurA << 24));
                    g.line.setStrokeWidth(1.0f);
                    g.c.drawCircle(rx, ry, 3.6f, g.line);
                }
                // axle
                g.circle(rx, ry, 1.9f, fadeColor(0xFF1E293B, opacity));
                g.circle(rx, ry - 0.5f, 0.9f, fadeColor(0xFF94A3B8, opacity));
                break;
            }
            case Weapons.PAINT_BRUSH: {
                float ferrule = d.reach - 15f;
                g.stroke(-14f, 0f, ferrule, 0f, 3.8f, fadeColor(0xFF8B5E34, opacity));
                g.rrect(ferrule - 2f, -3.5f, 6f, 7f, 1.2f, fadeColor(0xFFCBD5E1, opacity));
                Path tipB = scratchPath;
                tipB.reset();
                tipB.moveTo(ferrule + 3f, -5.5f);
                tipB.lineTo(d.reach + 2f, -1.5f);
                tipB.lineTo(d.reach + 3f, 2.5f);
                tipB.lineTo(ferrule + 3f, 5.5f);
                tipB.close();
                g.path(tipB, c);
                g.circle(d.reach - 1f, -2.5f, 2.4f, fadeColor(0xFFFF2E63, opacity));
                g.circle(d.reach + 1f, 2.0f, 2.1f, fadeColor(0xFFFFD166, opacity));
                break;
            }
            case Weapons.CHAINSAW: {
                if (Math.cos(wAng) < 0.0) {
                    g.c.scale(1f, -1f);
                }
                g.rrect(-10f, -6f, 16f, 11f, 2.8f, c);
                g.rrect(-6f, -3.5f, 8f, 6f, 1.6f, fadeColor(0xFF1E293B, opacity));
                g.rrect(5f, -4.2f, d.reach - 6f, 8.4f, 4.0f, fadeColor(0xFFCBD5E1, opacity));
                float toothShift = ((int) (anim * 30f) & 1) == 0 ? 0f : 4f;
                for (float tx = 8f + toothShift; tx < d.reach - 4f; tx += 8f) {
                    g.rect(tx, -6.2f, 3.4f, 2.2f, fadeColor(0xFFFFFFFF, opacity));
                    g.rect(tx, 4.0f, 3.4f, 2.2f, fadeColor(0xFFFFFFFF, opacity));
                }
                break;
            }
            case Weapons.SNIPER: {
                // Anti-materiel rifle. The mechanism is the bolt: it rides back
                // with the shot, the spent case kicks clear, and it is worked
                // forward again into battery. The long thin barrel and the big
                // scope are what separate it from the pistol at a glance.
                if (Math.cos(wAng) < 0.0) {
                    g.c.scale(1f, -1f);
                }
                if (!dead && !down && !shieldOn) {
                    // The laser designator only lights while the rifle is up.
                    g.stroke(34f, -1.2f, 210f, -1.2f, 1.3f, fadeColor(0x55FF3864, opacity));
                    g.stroke(34f, -1.2f, 44f, -1.2f, 2.2f, fadeColor(0x99FF3864, opacity));
                }
                float kick = weaponKick();
                float boltX = -2.6f * kick;
                int steel = fadeColor(0xFF8B95A6, opacity);
                int steelLit = fadeColor(0xFFC3CBD8, opacity);
                int steelDark = fadeColor(0xFF4B5563, opacity);

                // ---- stock + receiver, dark and chunky
                g.rrect(-16f, -3.6f, 12f, 7.0f, 2.0f, fadeColor(0xFF2F3A46, opacity));
                g.rrect(-17.5f, -4.4f, 3f, 8.6f, 1.2f, fadeColor(0xFF1B232C, opacity));
                // cheek riser
                g.rrect(-11f, -5.4f, 8f, 2.2f, 0.9f, fadeColor(0xFF1B232C, opacity));
                // pistol grip + trigger guard
                g.rrect(-6.4f, 2.4f, 5.0f, 7.6f, 1.6f, fadeColor(0xFF1E293B, opacity));
                g.rrect(-3.4f, 1.8f, 4.6f, 1.4f, 0.6f, steelDark);
                // magazine well
                g.rrect(1.5f, 2.2f, 4.4f, 4.2f, 1.1f, fadeColor(0xFF25303C, opacity));

                // ---- barrel: long, thin, free-floating, with a muzzle brake
                g.stroke(6f, -1.1f, 34f, -1.1f, 2.2f, steelDark);
                g.stroke(6f, -1.6f, 34f, -1.6f, 0.8f, steel);
                g.rrect(33f, -3.0f, 5.2f, 3.8f, 1.2f, fadeColor(0xFF2A3441, opacity));
                for (int mk = 0; mk < 2; mk++) {
                    g.stroke(34.4f + mk * 1.9f, -2.6f, 34.4f + mk * 1.9f, 0.4f,
                            0.8f, fadeColor(0xFF475569, opacity));
                }
                // fore-end and bipod stub
                g.rrect(9f, 0.4f, 11f, 2.2f, 0.8f, fadeColor(0xFF232C37, opacity));
                g.stroke(14f, 2.2f, 17f, 6.2f, 1.2f, fadeColor(0xFF3A4552, opacity));
                g.stroke(14f, 2.2f, 11f, 6.2f, 1.2f, fadeColor(0xFF3A4552, opacity));

                // ---- scope: mounts first so the tube sits on them, then the
                // tube, its two bells and the objective lens
                g.rrect(-3.4f, -5.8f, 3.0f, 2.6f, 0.8f, steelDark);
                g.rrect(8.6f, -5.8f, 3.0f, 2.6f, 0.8f, steelDark);
                g.rrect(-6f, -8.4f, 21f, 3.4f, 1.6f, fadeColor(0xFF1B232C, opacity));
                g.stroke(-5.4f, -8.2f, 14.4f, -8.2f, 0.8f, fadeColor(0xFF3A4552, opacity));
                g.rrect(-7.4f, -9.2f, 5.0f, 5.0f, 1.5f, fadeColor(0xFF111820, opacity));
                g.rrect(13.4f, -9.2f, 5.2f, 5.0f, 1.5f, fadeColor(0xFF111820, opacity));
                g.circle(17.2f, -6.7f, 1.7f, fadeColor(0x55FF3864, opacity));
                g.circle(17.2f, -6.7f, 0.8f, fadeColor(0xFFE8EEF7, opacity));
                // elevation turret
                g.rrect(1.6f, -10.6f, 3.2f, 2.4f, 0.8f, fadeColor(0xFF2A3441, opacity));

                // ---- bolt handle, riding back with the shot
                g.stroke(1.5f + boltX, -2.4f, 4.4f + boltX, -5.0f, 1.6f, steelLit);
                g.circle(4.7f + boltX, -5.2f, 1.3f, steelLit);
                g.rrect(-1.2f + boltX, -2.8f, 5.6f, 3.0f, 1.0f, steel);
                // ejection port: only open while the bolt is back
                if (kick > 0.35f) {
                    g.rrect(-0.8f + boltX, -2.2f, 3.6f, 1.6f, 0.5f,
                            fadeColor(0xFF0B0F14, opacity));
                }
                // ---- spent case, thrown clear and tumbling
                if (shotT < 0.30f) {
                    float cu = Math.max(0f, shotT) / 0.30f;
                    int brass = fadeColor(0xFFE0B040, opacity * (1f - cu * 0.65f));
                    g.c.save();
                    g.c.translate(2f + boltX + cu * 9f, -5f - cu * 7f + 22f * cu * cu);
                    g.c.rotate(-cu * 380f);
                    g.rrect(-2.2f, -1.1f, 4.4f, 2.2f, 0.6f, brass);
                    g.c.restore();
                }
                break;
            }
            case Weapons.WRENCH: {
                // Engineer's adjustable wrench: red rubber grip, ribbed steel
                // shaft, and a C-shaped jaw head with a real opening. It has to
                // look like a tool, because it deploys the auto-turret.
                if (Math.cos(wAng) < 0.0) {
                    g.c.scale(1f, -1f);
                }
                float headX = d.reach - 14f;
                g.rrect(-15f, -3.4f, 16f, 6.8f, 2.8f, fadeColor(0xFFDC2626, opacity));
                for (int k = 0; k < 3; k++) {
                    g.stroke(-13f + k * 4f, -2.8f, -11.4f + k * 4f, 2.8f, 1.1f,
                            fadeColor(0x77000000, opacity));
                }
                g.rrect(-2f, -3.6f, headX + 2f, 7.2f, 2f, fadeColor(0xFFCBD5E1, opacity));
                for (int k = 0; k < 3; k++) {
                    g.stroke(k * 3.4f, -3f, k * 3.4f, 3f, 1f, fadeColor(0xFF8C99AB, opacity));
                }
                g.rrect(headX - 1f, -11f, 5.4f, 22f, 1.8f, fadeColor(0xFFCBD5E1, opacity));
                g.rrect(headX + 1.6f, -11f, 11f, 4.6f, 1.8f, fadeColor(0xFFCBD5E1, opacity));
                g.rrect(headX + 1.6f, 6.4f, 11f, 4.6f, 1.8f, fadeColor(0xFFCBD5E1, opacity));
                g.rrect(headX + 0.4f, -10.2f, 2f, 3.4f, 0.6f, fadeColor(0xFFF1F5F9, opacity));
                g.rrect(headX + 0.4f, 6.8f, 2f, 3.4f, 0.6f, fadeColor(0xFFF1F5F9, opacity));
                g.circle(4f, 2f, 1.4f, fadeColor(0xFFFBBF24, opacity));
                break;
            }
            case Weapons.FLAMETHROWER: {
                if (Math.cos(wAng) < 0.0) {
                    g.c.scale(1f, -1f);
                }
                g.rrect(-15f, -5.5f, 12f, 11f, 3.2f, fadeColor(0xFFDC2626, opacity));
                g.rrect(-12f, -3.2f, 6f, 6.4f, 1.8f, fadeColor(0xFFFCA5A5, opacity));
                g.rrect(-3f, -3.2f, 22f, 6.0f, 2.0f, fadeColor(0xFF475569, opacity));
                g.rrect(18f, -4.4f, 6f, 8.4f, 2.0f, fadeColor(0xFF1E293B, opacity));
                if (!dead && !down && !outOfAmmo()) {
                    float flk = 4.2f + (float) Math.sin(anim * 22f) * 1.1f;
                    g.circle(26.5f, -0.2f, flk, c);
                    g.circle(27.5f, -0.2f, flk * 0.52f, fadeColor(0xFFFFEA70, opacity));
                }
                break;
            }
            case Weapons.LIGHT_WHEELS: {
                // Chakram held by the rim: two flat rings with four blade fins,
                // light spokes between the rims and a hollow hub, so it reads as
                // a throwing ring rather than a shield.
                float spinA = anim * 6f;
                for (int k = 0; k < 4; k++) {
                    float a = spinA + k * 1.5708f;
                    float c1 = (float) Math.cos(a);
                    float s1 = (float) Math.sin(a);
                    Path fin = scratchPath;
                    fin.reset();
                    fin.moveTo(11.5f * c1, 11.5f * s1);
                    fin.lineTo(13f * c1 - 5f * s1, 13f * s1 + 5f * c1);
                    fin.lineTo(17.5f * c1, 17.5f * s1);
                    fin.lineTo(13f * c1 + 5f * s1, 13f * s1 - 5f * c1);
                    fin.close();
                    g.path(fin, c);
                }
                g.line.setColor(fadeColor(0xFF0F172A, opacity));
                g.line.setStrokeWidth(6.5f);
                g.c.drawCircle(0f, 0f, 12f, g.line);
                g.line.setColor(c);
                g.line.setStrokeWidth(4.2f);
                g.c.drawCircle(0f, 0f, 12f, g.line);
                g.line.setColor(fadeColor(0xCCFFFFFF, opacity));
                g.line.setStrokeWidth(1.2f);
                g.c.drawCircle(0f, 0f, 12f, g.line);
                for (int k = 0; k < 4; k++) {
                    float a = spinA + k * 1.5708f + 0.785f;
                    g.stroke(4f * (float) Math.cos(a), 4f * (float) Math.sin(a),
                            10.5f * (float) Math.cos(a), 10.5f * (float) Math.sin(a),
                            1.6f, fadeColor(0x99FFFFFF, opacity));
                }
                g.circle(0f, 0f, 3.4f, fadeColor(0xFF0F172A, opacity));
                g.circle(0f, 0f, 1.8f, c);
                break;
            }
            case Weapons.SCROLL: {
                g.rrect(3f, -8.5f, 15f, 17f, 2.6f, c);
                g.rrect(1f, -10f, 3.5f, 20f, 1.6f, fadeColor(0xFFDC2626, opacity));
                g.rrect(16.5f, -10f, 3.5f, 20f, 1.6f, fadeColor(0xFFDC2626, opacity));
                g.stroke(6.5f, -3f, 14.5f, -3f, 1.7f, fadeColor(0xFF1E293B, opacity));
                g.stroke(6.5f, 2.5f, 13.5f, 2.5f, 1.7f, fadeColor(0xFFDC2626, opacity));
                break;
            }
            case Weapons.GRIMOIRE: {
                float bob = (float) Math.sin(anim * 6.5f) * 2.4f;
                int gemCol = grimoireCycle == 0 ? 0xFFFF6B35
                        : (grimoireCycle == 1 ? 0xFF38BDF8 : 0xFFFACC15);
                g.rrect(8f, -10.5f + bob, 15f, 21f, 2.6f, fadeColor(0xFF4C1D95, opacity));
                g.rrectStroke(8f, -10.5f + bob, 15f, 21f, 2.6f, 1.6f, fadeColor(0xFFFACC15, opacity));
                g.circle(15.5f, bob, 4.2f, fadeColor(gemCol, opacity));
                g.circle(15.5f, bob, 1.9f, fadeColor(0xFFFFFFFF, opacity));
                break;
            }
            case Weapons.TWINBLADE: {
                // Double-ended plasma glaive: ribbed central grip, two emitters,
                // and a long blade at each end. Both flare out of their emitter
                // so it reads as two blades on one shaft.
                float rear = d.reach * 0.62f;
                g.rrect(-9f, -3.2f, 18f, 6.4f, 2.6f, fadeColor(0xFF334155, opacity));
                for (int k = 0; k < 3; k++) {
                    g.stroke(-6f + k * 5f, -3f, -6f + k * 5f, 3f, 1.2f,
                            fadeColor(0xFF0F172A, opacity));
                }
                g.circle(-9f, 0f, 3.8f, fadeColor(0xFFE2E8F0, opacity));
                g.circle(9f, 0f, 3.8f, fadeColor(0xFFE2E8F0, opacity));
                g.stroke(9f, 0f, d.reach + 4f, 0f, 7.4f, fadeColor(0x55FF2E93, opacity));
                drawBlade(g, 9f, d.reach - 4f, 4f, c);
                g.stroke(11f, 0f, d.reach, 0f, 1.4f, fadeColor(0xCCFFFFFF, opacity));
                g.stroke(-9f, 0f, -rear - 4f, 0f, 7.4f, fadeColor(0x55FF2E93, opacity));
                drawBlade(g, -9f, -rear + 4f, 4f, c);
                g.stroke(-11f, 0f, -rear, 0f, 1.4f, fadeColor(0xCCFFFFFF, opacity));
                break;
            }
            case Weapons.TONFA: {
                // Tonfa: a steel nightstick with the 90-degree side handle near
                // the butt. That side handle is the whole point of the weapon,
                // so it is drawn at full length rather than as a nub.
                g.rrect(-14f, -3.2f, d.reach + 6f, 6.4f, 2.8f,
                        fadeColor(0xFF334155, opacity));
                g.rrect(-13f, -1.8f, d.reach + 4f, 3.6f, 1.6f, c);
                g.rrect(-8f, 2.6f, 4.6f, 13f, 2.2f, fadeColor(0xFF1E293B, opacity));
                g.rrect(-7.4f, 3.4f, 3.4f, 11.4f, 1.6f, c);
                g.circle(d.reach - 4f, 0f, 2.8f, fadeColor(0xFFE2E8F0, opacity));
                g.circle(-14.6f, 0f, 2.4f, fadeColor(0xFF64748B, opacity));
                break;
            }
            case Weapons.POTION: {
                // Alchemist flask held up: round-bottomed glass, corked neck,
                // brew sloshing with a bubble, and drips falling off it, so the
                // throwing flask is unmistakable in the hand.
                int brewCol = potionCycle == 0 ? c : fadeColor(0xFF38BDF8, opacity);
                g.circle(6f, 2f, 11f, fadeColor(0xB3EAF4FF, opacity));
                g.circle(6f, 2.5f, 9.2f, brewCol);
                g.circle(6f, 2.5f, 6.2f,
                        fadeColor(Painter.mix(rawColor, 0xFFFFFFFF, 0.22f), opacity));
                g.rrect(3f, -11f, 6f, 8f, 1.6f, fadeColor(0xCCEAF4FF, opacity));
                g.rrect(1.6f, -14f, 8.8f, 3.4f, 1.4f, fadeColor(0xFFB45309, opacity));
                g.stroke(1.4f, -2f, 3f, -7f, 1.4f, fadeColor(0x99FFFFFF, opacity));
                g.circle(9.4f, 4.6f, 2.2f, fadeColor(0x99FFFFFF, opacity));
                g.circle(1.6f, -0.4f, 1.4f, fadeColor(0x66FFFFFF, opacity));
                g.circle(6f, 16f, 1.8f, brewCol);
                g.circle(11.5f, 12.5f, 1.2f, brewCol);
                break;
            }
            case Weapons.BELL: {
                // Temple bell on its haft: crown loop, a body that flares from a
                // narrow shoulder to a wide mouth, a dark rim bar, and the
                // clapper swinging below the rim. The flare plus the clapper is
                // what makes a bell; a rounded box reads as a lantern.
                float headX = d.reach - 30f;
                g.stroke(-12f, 0f, headX + 2f, 0f, 4.4f, fadeColor(0xFF78350F, opacity));
                g.rrect(-12f, -2.4f, 6f, 4.8f, 1.8f, fadeColor(0xFF4A2A0C, opacity));
                Path bell = scratchPath;
                bell.reset();
                bell.moveTo(headX + 8f, -9f);
                bell.lineTo(headX + 20f, -9f);
                bell.lineTo(headX + 24f, -2f);
                bell.lineTo(headX + 30f, 8f);
                bell.lineTo(headX - 2f, 8f);
                bell.lineTo(headX + 4f, -2f);
                bell.close();
                g.path(bell, c);
                g.rrect(headX - 2f, 7.4f, 32f, 4.2f, 1.8f, fadeColor(0xFF9A5B10, opacity));
                g.rrect(headX - 2f, 7.4f, 32f, 1.6f, 0.8f, fadeColor(0xFFFBBF24, opacity));
                g.stroke(headX + 9f, -7f, headX + 6f, 6.4f, 1.4f,
                        fadeColor(0x99FFFFFF, opacity));
                g.circle(headX + 14f, -10.5f, 2.8f, fadeColor(0xFFFDE68A, opacity));
                g.stroke(headX + 14f, 11f, headX + 14f, 14f, 1.6f,
                        fadeColor(0xFFB45309, opacity));
                g.circle(headX + 14f, 16f, 3.4f, fadeColor(0xFFFDE68A, opacity));
                g.circle(headX + 14f, 16f, 1.5f, fadeColor(0xFFFFFFFF, opacity));
                break;
            }
            case Weapons.ROCKET: {
                if (Math.cos(wAng) < 0.0) {
                    g.c.scale(1f, -1f);
                }
                g.rrect(-16f, -5.2f, 36f, 9.6f, 2.8f, fadeColor(0xFF334155, opacity));
                g.rrect(-18f, -6.4f, 5f, 12f, 2f, fadeColor(0xFF475569, opacity));
                g.rrect(-4f, 4.2f, 5.2f, 6.8f, 1.6f, fadeColor(0xFF1E293B, opacity));
                if (!outOfAmmo()) {
                    g.rrect(18f, -4.0f, 9f, 7.2f, 3.5f, c);
                    g.circle(26f, -0.4f, 2.2f, fadeColor(0xFFFFEA70, opacity));
                }
                break;
            }
            case Weapons.WHIP: {
                // Energy lash: handle, then a smooth arc that tapers to a bright
                // tip, whipping further when attacking. Drawn as a curve because
                // a zigzag reads as lightning rather than a flexible whip.
                g.rrect(-10f, -2.8f, 12f, 5.6f, 2.4f, fadeColor(0xFF334155, opacity));
                g.rrect(-9f, -1.6f, 10f, 3.2f, 1.4f, fadeColor(0xFF6B7A90, opacity));
                float amp = attacking ? 12f : 7f;
                float px = 2f;
                float py = 0f;
                for (int k = 1; k <= 8; k++) {
                    float t = k / 8f;
                    float qx = 2f + (d.reach - 2f) * t;
                    float qy = amp * (float) Math.sin(t * 2.4f) - amp * 0.55f * t;
                    g.stroke(px, py, qx, qy, 3.8f - 2.9f * t, c);
                    g.stroke(px, py, qx, qy, 1.5f - 1.1f * t, fadeColor(0xCCFFFFFF, opacity));
                    px = qx;
                    py = qy;
                }
                g.circle(px, py, 2.6f, fadeColor(0xFFFFE9A8, opacity));
                break;
            }
            case Weapons.METEOR_STAFF: {
                // Sun-tipped solar staff: dark ironwood haft with a crowned sun
                // disc + trailing embers so it reads as a fire/meteor caster.
                g.stroke(-16f, 0f, 30f, 0f, 4.2f, fadeColor(0xFF4A2A16, opacity));
                g.rrect(-4f, -3f, 8f, 6f, 1.4f, fadeColor(0xFFB45309, opacity));
                // sun rays
                for (int si = 0; si < 8; si++) {
                    float ra = si * 0.785f + anim * 0.6f;
                    g.stroke(34f + (float) Math.cos(ra) * 9f,
                            (float) Math.sin(ra) * 9f,
                            34f + (float) Math.cos(ra) * 13f,
                            (float) Math.sin(ra) * 13f,
                            1.6f, fadeColor(0xFFFACC15, opacity));
                }
                g.circle(34f, 0f, 8.8f, fadeColor(0x55FB923C, opacity));
                g.line.setColor(fadeColor(0xFFF97316, opacity));
                g.line.setStrokeWidth(2.0f);
                g.c.drawCircle(34f, 0f, 7.6f, g.line);
                g.circle(34f, 0f, 4.4f, c);
                g.circle(34f, 0f, 2.0f, fadeColor(0xFFFFFFFF, opacity));
                // trailing embers
                for (int ei = 0; ei < 3; ei++) {
                    float ea = anim * 2.2f + ei * 2.1f;
                    g.circle(34f - 6f - ei * 7f,
                            (float) Math.sin(ea) * 2.4f,
                            1.3f + (ei == 1 ? 0.6f : 0f),
                            fadeColor(ei == 0 ? 0xFFFBBF24 : 0xFFFB923C, opacity));
                }
                break;
            }
            case Weapons.TESLA_COIL: {
                if (Math.cos(wAng) < 0.0) {
                    g.c.scale(1f, -1f);
                }
                g.rrect(-6f, 1f, 7f, 8f, 1.8f, fadeColor(0xFF1E293B, opacity));
                g.rrect(-8f, -5.5f, 22f, 9f, 2.5f, fadeColor(0xFF334155, opacity));
                g.stroke(-2f, -6.8f, -2f, 5.2f, 2.2f, fadeColor(0xFFFACC15, opacity));
                g.stroke(5f, -6.8f, 5f, 5.2f, 2.2f, fadeColor(0xFFFACC15, opacity));
                g.stroke(14f, -3.5f, 24f, -3.5f, 2.4f, c);
                g.stroke(14f, 1.5f, 24f, 1.5f, 2.4f, c);
                float sparkY = (float) Math.sin(anim * 18f) * 2.2f;
                g.circle(25f, -1f, 4.5f, fadeColor(0x5522D3EE, opacity));
                g.circle(25f, -1f + sparkY * 0.3f, 2.5f, fadeColor(0xFFFFFFFF, opacity));
                break;
            }
            case Weapons.VORTEX_BLADE: {
                g.stroke(-14f, 0f, 16f, 0f, 4.4f, fadeColor(0xFF334155, opacity));
                drawBlade(g, 14f, d.reach - 14f, 3.6f, c);
                g.stroke(16f, 0f, d.reach - 8f, 0f, 1.3f, fadeColor(0xCCFFFFFF, opacity));
                float ringX = 22f;
                g.line.setColor(fadeColor(0xFF22D3EE, opacity));
                g.line.setStrokeWidth(2.0f);
                g.c.drawCircle(ringX, 0f, 8.2f, g.line);
                g.circle(ringX, 0f, 3.2f, fadeColor(0xFFFFFFFF, opacity));
                break;
            }
            default:
                g.circle(0f, 0f, 4f, fadeColor(color, opacity));
                break;
        }
        if (masteryRank >= 3 && d.reach > 0f) {
            float glint = 1.6f + (float) Math.sin(anim * 10f) * 0.7f;
            g.circle(d.reach * 0.78f, 0f, glint + 1.8f, fadeColor(0x66FFD166, opacity));
            g.circle(d.reach * 0.78f, 0f, glint, fadeColor(0xFFFFFFFF, opacity));
        }
        g.c.restore();
        g.reset();
    }

    private static boolean hasSafeSurfaceAhead(Maps.Arena arena, float lookX, float feetY) {
        if (arena == null) {
            return true;
        }
        if (lookX < arena.bounds.left + 22f || lookX > arena.bounds.right - 22f) {
            return false;
        }
        for (int i = 0, n = arena.platforms.size(); i < n; i++) {
            RectF r = arena.platforms.get(i).r;
            if (lookX >= r.left + 6f && lookX <= r.right - 6f
                    && r.top >= feetY - 18f && r.top <= feetY + 185f) {
                return true;
            }
        }
        return false;
    }

    private static int fadeColor(int color, float opacity) {
        int originalAlpha = (color >>> 24) & 0xFF;
        return Painter.withAlpha(color, (int) (originalAlpha * opacity));
    }

    private void drawBlade(Painter g, float start, float length, float halfWidth, int color) {
        float end = start + length;
        float shoulder = length >= 0f
                ? Math.max(start, end - Math.min(8f, length * 0.22f))
                : Math.min(start, end + Math.min(8f, -length * 0.22f));
        Path blade = scratchPath;
        blade.reset();
        float bend = length >= 0f ? bladeBend() : -bladeBend();
        blade.moveTo(start, -halfWidth * 0.55f);
        blade.lineTo(shoulder, -halfWidth + bend * 0.70f);
        blade.lineTo(end, bend);
        blade.lineTo(shoulder, halfWidth + bend * 0.70f);
        blade.lineTo(start, halfWidth * 0.55f);
        blade.close();
        g.path(blade, color);
    }

    private android.graphics.Paint arcPaint(int c, float w) {
        scratchArc.setStyle(android.graphics.Paint.Style.STROKE);
        scratchArc.setStrokeWidth(w);
        scratchArc.setColor(c);
        scratchArc.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        return scratchArc;
    }
}
