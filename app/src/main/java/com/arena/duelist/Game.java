package com.arena.duelist;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.Random;
import java.util.TimeZone;

/** Whole game: screens, match flow, combat resolution, HUD, touch controls. */
public final class Game {

    public interface Host {
        void announce(String text);

        void setBright(boolean on);

        void vibrate(int ms);

        void sfx(int id);

        // Optional on-device diagnostics hooks. Default no-ops keep every
        // headless/test host compiling without changes.
        default void startDiagnostics(String session) { }

        default void stopDiagnostics() { }

        default boolean diagnosticsRecording() { return false; }

        default String diagnosticsPath() { return ""; }

        default void exportDiagnostics() { }

        default void markDiagnostics(String event) { }

        /** Optional rate/volume-aware SFX. Falls back to the flat sample. */
        default void sfx(int id, float volume, float rate) { sfx(id); }
        /** Optional stereo-panned SFX [-1..1]. Falls back to centered rate/volume. */
        default void sfx(int id, float volume, float rate, float pan) { sfx(id, volume, rate); }
        /** Optional pitch-aware announcer; ordinary hosts can ignore pitch. */
        default void announce(String text, float pitch) { announce(text); }
        /** Optional pitch + volume [0..1] announcer; falls back to pitch-only. */
        default void announce(String text, float pitch, float volume) { announce(text, pitch); }
        /** Optional adaptive background music sync (mode, enabled, volume, combat intensity). */
        default void syncMusic(int mode, boolean enabled, float volume, float intensity) { }
        /** Optional momentary music ducking for KOs, explosions and fanfares. */
        default void duckMusic(float depth, float holdSec) { }
        /** Optional system-gesture exclusion refresh when control layout changes. */
        default void refreshGestureExclusion() { }
    }

    // screens
    private static final int S_TITLE = 0;
    private static final int S_MAPS = 1;
    private static final int S_ARSENAL = 2;
    private static final int S_SETTINGS = 3;
    private static final int S_STYLE = 4;
    private static final int S_PLAY = 5;
    private static final int S_RESULT = 6;
    private static final int S_HOW = 7;
    /** Weapon picker shown between choosing a mode and choosing an arena. */
    private static final int S_LOADOUT = 8;

    // match phases
    private static final int PH_INTRO = 0;
    private static final int PH_FIGHT = 1;
    private static final int PH_ROUND_END = 2;
    private static final int PH_MATCH_END = 3;
    private static final int PH_SURVIVAL_BREAK = 4;
    private static final int PH_BOSS_BREAK = 5;

    // modes
    private static final int M_QUICK = 0;
    private static final int M_LOCAL = 1;
    private static final int M_SURVIVAL = 2;
    private static final int M_BOSS = 3;
    private static final int M_FOOTBALL_CPU = 4;
    private static final int M_FOOTBALL_LOCAL = 5;
    static final int M_PARTY = 6;
    static final int M_KOOUT = 7;
    static final int M_CROWN = 8;
    static final int M_BOMBTAG = 9;
    static final int M_GUNGAME = 10;
    static final int GUNGAME_TIERS = 6;
    private static final float CROWN_TARGET_SECONDS = 12f;
    private static final float BOMBTAG_FUSE_START = 10.0f;
    private static final float GUNGAME_SECONDS = 95f;
    private static final int PLAYER_COLOR = 0xFF48E879;
    private static final int CPU_COLOR = 0xFFFFE52E;

    // Human jump thresholds: leave room for diagonal takeoffs without making
    // modest upward aiming gestures trigger a jump by accident.
    private static final float JUMP_STICK_PRESS = -0.52f;
    private static final float JUMP_STICK_RELEASE = -0.38f;

    // ---- one-stick deflection thresholds ----------------------------------
    // One number per intent, used by BOTH the input reader and the control
    // drawing. They used to be unrelated literals (0.12/0.32/0.35/0.40), so the
    // gold "release to cast" chevron armed at 0.35 while the release itself
    // demanded 0.40: the UI promised a skill the reader then refused.
    /** Below this the stick counts as centred: no movement, no aiming. */
    private static final float STICK_DEAD_ZONE = 0.12f;
    /** Deflection that triggers the automatic basic attack in Configuration A. */
    private static final float STICK_ATTACK_MIN = 0.32f;
    /** Deflection that arms the gold chevron and fires a released Special Skill. */
    private static final float STICK_SKILL_MIN = 0.40f;

    // Finger-friendly thresholds for the lateral double-move dodge gesture.
    // The diagonal ratio is generous so a thumb that drifts up/down while
    // dodging still triggers, but the "return to centre" half of the gesture
    // must be unambiguous: EVADE_NEUTRAL_X sits strictly inside
    // EVADE_STICK_X, and applyStick() ignores the neutral window while the
    // stick still counts as lateral. Before that, a steady 0.28..0.32 walk
    // satisfied both tests in consecutive frames and dodged on its own.
    private static final float EVADE_STICK_X = 0.28f;
    private static final float EVADE_DIAGONAL_RATIO = 0.55f;
    private static final float EVADE_NEUTRAL_X = 0.22f;
    private static final float EVADE_NEUTRAL_MAG = 0.48f;
    private static final float EVADE_FIRST_NUDGE_TIMEOUT = 0.42f;
    private static final float EVADE_SECOND_NUDGE_TIMEOUT = 0.52f;
    private static final float EVADE_FLICK_MAX_HOLD = 0.36f;
    private static final float EVADE_FLICK_GAP = 0.50f;
    /** A single swipe exceeding this unit magnitude within the first hold window
     *  counts as a fast-flick evade (no second tap required). */
    private static final float EVADE_FAST_FLICK_MAG = 0.62f;
    /**
     * Human skill presses are remembered this long when the fighter cannot act
     * yet (hitstun, mantle, respawn, or the last sliver of cooldown). Before
     * 0.3.33 a tap made while a projectile was in flight was simply discarded,
     * which read as "the skill button sometimes does nothing".
     */
    private static final float SKILL_INPUT_BUFFER = 0.45f;
    /** AUTO drops quickly under sustained load; recovery is deliberately slower. */
    private static final float[] AUTO_SCALES = { 1f, 0.82f, 0.66f, 0.55f };
    private static final int AUTO_WINDOW_FRAMES = 30;
    private static final int AUTO_FAST_WINDOWS = 8;
    /** Avoid making small-screen labels unreadably tiny when scaling down. */
    private static final float MIN_RENDER_HEIGHT = 360f;
    private static final int PARTY_COLOR_3 = 0xFF38BDF8;
    private static final int PARTY_COLOR_4 = 0xFFFF5C8A;

    /** Every action target retains at least this Android-recommended touch size. */
    private static final float MIN_TOUCH_DP = 48f;
    /** Reference sizes: these reproduce the old layout on a 360 dp-tall phone. */
    private static final float STICK_RADIUS_DP = 49.333333f;  // 74 logical units at 1.5 units/dp
    private static final float PARTY_STICK_RADIUS_DP = 38.666666f;
    private static final float ATTACK_RADIUS_DP = 28.666666f;
    private static final float SKILL_RADIUS_DP = 24f;        // old 44 dp visual raised to 48 dp
    private static final float PAUSE_SIZE_DP = 26.666666f;   // glyph stays quiet; hit area is 48+ dp
    private static final float PAUSE_HIT_PAD_DP = 9.333333f;
    /** Movement beyond this many logical units cancels an armed coin-spending tap. */
    private static final float PRESS_COST_SLOP = 26f;

    /**
     * v0.4.1 joystick placement. The player's saved offset is clamped so the
     * ring always stays reachable: at least 26 logical units of it must remain
     * inside the safe area on the left/top, the base may not cross
     * STICK_HOME_MAX_X of the screen width (the stick has to stay clear of the
     * aim lane and the pause glyph), and it may not drop below
     * STICK_HOME_MIN_Y of the height (where the thumb has no reach). The
     * defaults (92 units from the left/bottom edge) used to be the only
     * option, which is why an edge-hugging stick was unfixable.
     */
    private static final float STICK_HOME_MAX_X = 0.62f;
    private static final float STICK_HOME_MIN_Y = 0.30f;
    /**
     * Ceiling for one gesture-exclusion strip. The platform drops the *whole*
     * list when either rect is wider than 200 dp, so an unbounded strip was a
     * latent trap: the moment the joystick is placed further inboard, an
     * exclusion derived from its centre would exceed that on a phone and the
     * right-hand button column would silently lose its protection too. 220
     * logical units stays under 200 dp on a normal phone in landscape.
     */
    private static final float GESTURE_EXCLUSION_MAX = 220f;

    // Property delivery is decided by the first physical contact. Only BODY
    // may mutate a fighter's attached status; shield and weapon contacts keep
    // the reaction on the surface that actually intercepted the attack.
    private static final int PROPERTY_CONTACT_BODY = 0;
    private static final int PROPERTY_CONTACT_SHIELD = 1;
    private static final int PROPERTY_CONTACT_BLADE = 2;

    private static final String[] BOSS_NAMES = {
            "IRONCLAD", "SKY LANCER", "NIGHTFALL", "VOID WITCH", "THE OVERLORD"
    };
    private static final int[] BOSS_WEAPONS = {
            Weapons.HAMMER, Weapons.SPEAR, Weapons.DUAL_SABERS, Weapons.WAND, Weapons.ENERGY_BLADE
    };
    private static final int[] BOSS_COLORS = {
            0xFFB8C0CC, 0xFF51E5FF, 0xFFB28BFF, 0xFFD9A0FF, 0xFFFF6B8A
    };
    private static final int[] BOSS_HAIRS = {
            5, // IRONCLAD -> Crested Knight Helm
            4, // SKY LANCER -> Wide Ronin Kasa
            2, // NIGHTFALL -> Shinobi Headband
            6, // VOID WITCH -> Cyber Visor
            7  // THE OVERLORD -> Royal Champion Crown
    };
    private static final String[] HAIR_NAMES = {
            "CLASSIC", "SPIKY", "NINJA", "CAP",
            "RONIN", "KNIGHT", "VISOR", "CROWN"
    };
    static final String[] BACK_GEAR_NAMES = {
            "SCARF", "CAPE", "ANGEL", "DEMON",
            "JETPACK", "KATANA", "RAIJIN", "NONE"
    };
    private static final int[] BOSS_BACK_GEAR = {
            3, // IRONCLAD -> Demon Wings
            2, // SKY LANCER -> Angel Wings
            5, // NIGHTFALL -> Crossed Katana
            6, // VOID WITCH -> Raijin Ring
            1  // THE OVERLORD -> Royal Cape
    };
    private static final float[] BOSS_HEALTH = {130f, 150f, 170f, 195f, 225f};

    // actions
    private static final int A_NONE = 0;
    private static final int A_QUICK = 1;
    private static final int A_LOCAL = 2;
    private static final int A_SURVIVAL = 3;
    private static final int A_ARSENAL = 4;
    private static final int A_SETTINGS = 5;
    private static final int A_STYLE = 6;
    private static final int A_BACK = 7;
    private static final int A_RESUME = 8;
    private static final int A_RESTART = 9;
    private static final int A_QUIT = 10;
    private static final int A_REMATCH = 11;
    private static final int A_MENU = 12;
    private static final int A_HOW = 13;
    private static final int A_MAPS_FROM_PAUSE = 14;
    private static final int A_BOSS = 15;
    private static final int A_FOOTBALL_CPU = 16;
    private static final int A_FOOTBALL_LOCAL = 17;
    /** Confirm button in the weapon picker: the one that actually spends coins. */
    private static final int A_WEAPON_BUY = 18;
    /** "Choose arena" in the weapon picker. */
    private static final int A_LOADOUT_NEXT = 19;
    /** Side panel: back to the weapon picker from the arena grid. */
    private static final int A_TO_LOADOUT = 27;
    /** Side panel: begin the match on the selected arena. */
    private static final int A_START_MATCH = 28;
    private static final int A_SOUND = 20;
    private static final int A_VOICE = 21;
    private static final int A_GRAVITY = 22;
    private static final int A_INSTANT = 23;
    private static final int A_SHIELD = 24;
    private static final int A_DIFF = 25;
    private static final int A_RESET = 26;
    private static final int A_MAP_BASE = 100;
    private static final int A_WEAPON_BASE = 200;
    /** Explicit equip button in the weapon picker detail strip (owned, not yet starter). */
    private static final int A_WEAPON_EQUIP = 700;
    private static final int A_TOGGLE_P1_WEAPONS = 251;
    private static final int A_TOGGLE_P2_WEAPONS = 252;
    private static final int A_P1_SCROLL_UP = 253;
    private static final int A_P1_SCROLL_DOWN = 254;
    private static final int A_P2_SCROLL_UP = 255;
    private static final int A_P2_SCROLL_DOWN = 256;
    private static final int A_P1_WEAPON_RANDOM = 257;
    private static final int A_P2_WEAPON_RANDOM = 258;
    private static final int A_MAP_PREV = 259;
    private static final int A_MAP_NEXT = 260;
    private static final int A_MAP_RANDOM = 261;
    private static final int A_P1_SKIN_NEXT = 262;
    private static final int A_P2_SKIN_NEXT = 263;
    private static final int A_FIXED_STICK = 264;
    private static final int A_STYLE_P1 = 265;
    private static final int A_STYLE_P2 = 266;
    private static final int A_P1_HAIR_NEXT = 267;
    private static final int A_P2_HAIR_NEXT = 268;
    static final int A_MODIFIER_NEXT = 269;
    static final int A_CTRL_CFG_A = 270;
    static final int A_CTRL_CFG_B = 271;
    /** Cycles AUTO -> HIGH -> BALANCED -> PERFORMANCE in Settings. */
    static final int A_QUALITY = 272;
    static final int A_P1_CHARACTER_NEXT = 273;
    static final int A_P2_CHARACTER_NEXT = 274;
    static final int A_MATCH_PACE = 275;
    private static final int A_COLOR_BASE = 300;
    private static final int A_HAIR_BASE = 400;
    static final int A_BACK_GEAR_BASE = 420;
    static final int A_CHARACTER_BASE = 430;
    private static final int A_P2_WEAPON_BASE = 500;
    private static final int A_P2_WEAPON_EQUIP = 701;
    private static final int A_P2_WEAPON_BUY = 705;
    static final int A_TROPHIES_TOGGLE = 600;
    static final int A_CLAIM_DAILY = 601;
    static final int A_TROPHIES_CLOSE = 602;
    static final int A_MAP_EDITOR_TOGGLE = 610;
    static final int A_MAP_CUSTOM = 611;
    static final int A_ED_THEME = 612;
    static final int A_ED_CLEAR = 613;
    static final int A_PLAY_CUSTOM = 614;
    static final int A_CLAIM_ACH_BASE = 800;
    static final int A_ED_TOOL_BASE = 850;
    static final int A_PARTY = 640;
    static final int A_PARTY_RULE = 641;
    static final int A_PARTY_HUMANS = 642;
    static final int A_KOOUT = 643;
    static final int A_KOOUT_HUMANS = 644;
    static final int A_CROWN = 645;
    static final int A_CROWN_HUMANS = 646;
    static final int A_BOMBTAG = 647;
    static final int A_BOMBTAG_HUMANS = 648;
    static final int A_GUNGAME = 649;
    static final int A_GUNGAME_HUMANS = 702;
    static final int A_ED_SLOT = 703;
    static final int A_DAILY_BOUNTY = 704;
    static final int A_DEV_CODE_TOGGLE = 900;
    static final int A_DEV_CODE_CLOSE = 901;
    static final int A_DEV_CODE_CLEAR = 902;
    static final int A_DEV_CODE_DIGIT_BASE = 910; // 910..919 = digits 0..9
    // On-device diagnostics modal. Kept above every action range above.
    private static final int A_DIAG_OPEN = 920;
    private static final int A_DIAG_RECORD = 921;
    private static final int A_DIAG_EXPORT = 922;
    private static final int A_DIAG_MARK = 923;
    private static final int A_DIAG_CLOSE = 924;

    // v0.4.0 COMBAT FEEL modal (settings). 930..934 are free: the dev-code
    // keypad owns 900..919 and the diagnostics modal 920..924.
    private static final int A_FEEL_OPEN = 930;
    private static final int A_FEEL_CLOSE = 931;
    private static final int A_FEEL_REALISM = 932;
    private static final int A_FEEL_READ = 933;
    private static final int A_FEEL_REDUCE = 934;
    // v0.4.1 JOYSTICK PLACEMENT modal (settings), same 900+ band.
    static final int A_STICK_PLACE = 935;
    static final int A_STICK_SAVE = 936;
    static final int A_STICK_RESET = 937;
    static final int A_STICK_CLOSE = 938;
    static final int A_LAYOUT_PRESET_PHONE = 939;
    static final int A_LAYOUT_PRESET_TABLET = 940;
    static final int A_LAYOUT_PRESET_LEFT = 941;
    static final int A_LAYOUT_MIRROR = 942;
    static final int A_LAYOUT_SIZE_DOWN = 943;
    static final int A_LAYOUT_SIZE_UP = 944;
    static final int A_LAYOUT_OPACITY_DOWN = 945;
    static final int A_LAYOUT_OPACITY_UP = 946;
    static final int A_SFX_VOL_DOWN = 947;
    static final int A_SFX_VOL_UP = 948;
    static final int A_VOICE_VOL_DOWN = 949;
    static final int A_VOICE_VOL_UP = 950;
    static final int A_FEEL_FOLEY = 951;
    static final int A_MUSIC = 952;
    static final int A_MUSIC_VOL_DOWN = 953;
    static final int A_MUSIC_VOL_UP = 954;
    private static final String[] SFX_ROW_LABELS = {
            "Sound  \u00b7  20%", "Sound  \u00b7  40%", "Sound  \u00b7  60%",
            "Sound  \u00b7  80%", "Sound  \u00b7  100%"
    };
    private static final String[] MUSIC_ROW_LABELS = {
            "Music  \u00b7  20%", "Music  \u00b7  40%", "Music  \u00b7  60%",
            "Music  \u00b7  80%", "Music  \u00b7  100%"
    };
    private static final String[] VOICE_ROW_LABELS = {
            "Voice  \u00b7  20%", "Voice  \u00b7  40%", "Voice  \u00b7  60%",
            "Voice  \u00b7  80%", "Voice  \u00b7  100%"
    };
    private static final String[] DIGIT_LABELS = {
            "0", "1", "2", "3", "4", "5", "6", "7", "8", "9"
    };

    private static final String[] PARTY_RULE_LABELS = {
            "PARTY \u00b7 4P FFA", "PARTY \u00b7 2V2 TEAM", "PARTY \u00b7 3P FFA"
    };
    private static final String[] PARTY_HUMAN_LABELS = {
            "", "HUMANS \u00b7 1P+CPU", "HUMANS \u00b7 2P+CPU", "HUMANS \u00b7 3P LOCAL", "HUMANS \u00b7 4P LOCAL"
    };
    private static final String[] KOOUT_HUMAN_LABELS = {
            "", "SUMO \u00b7 1P VS CPU", "SUMO \u00b7 2P LOCAL"
    };
    private static final String[] CROWN_HUMAN_LABELS = {
            "", "CROWN \u00b7 1P VS CPU", "CROWN \u00b7 2P LOCAL"
    };
    private static final String[] BOMBTAG_HUMAN_LABELS = {
            "", "TAG \u00b7 1P VS CPU", "TAG \u00b7 2P LOCAL"
    };
    private static final String[] GUNGAME_HUMAN_LABELS = {
            "", "ARMS \u00b7 1P VS CPU", "ARMS \u00b7 2P LOCAL"
    };

    /** Static title-screen chip rows: locals used to allocate six arrays every frame. */
    private static final String[] TITLE_ROW1_TOP = { "BOMB", "CROWN", "SUMO", "PARTY" };
    private static final String[] TITLE_ROW1_BOTTOM = { "TAG", "RUSH", "KO-OUT", "ARENA" };
    private static final int[] TITLE_ROW1_ACTIONS = { A_BOMBTAG, A_CROWN, A_KOOUT, A_PARTY };
    private static final int[] TITLE_ROW1_TINTS = { 0xFFFF6B35, 0xFFFFD166, 0xFFFF3864, 0xFFC77DFF };
    private static final String[] TITLE_ROW2_TOP = { "BOSS", "FOOTBALL", "FOOTBALL", "ARMS" };
    private static final String[] TITLE_ROW2_BOTTOM = { "TOURNAMENT", "1 PLAYER", "2 PLAYERS", "RACE" };
    private static final int[] TITLE_ROW2_ACTIONS = { A_BOSS, A_FOOTBALL_CPU, A_FOOTBALL_LOCAL, A_GUNGAME };
    private static final int[] TITLE_ROW2_TINTS = { 0xFFFF9F43, 0xFF9BE86B, 0xFF51E5FF, 0xFF22D3EE };

    /** Config B is intentionally a single-player combat scheme, not a multiplayer one. */
    private static final String CONFIG_B_SCOPE_NOTE =
            "CFG B: 1P COMBAT ONLY \u00b7 2+ HUMANS / FOOTBALL USE A";

    // Short, grouped guide copy remains static so rendering it creates no
    // per-frame arrays or strings. Config B is deliberately 1P combat only.
    private static final String[] GUIDE_MOVE = {
            "DRAG the joystick to move.",
            "Tap UP to hop; hold to jump.",
            "Hold DOWN to shield, if on.",
            "Flick sideways to evade.",
            "Or double-tap a direction.",
            "Quick swipe = dodge roll."
    };
    private static final String[] GUIDE_ATTACK = {
            "ATTACK: hand or target icon.",
            "Tap/drag to aim while still.",
            "SKILL is the gold-ring icon.",
            "Skills refill; shots gain +1.",
            "Shots: LIGHT to SIEGE.",
            "Equal cancels; stronger wins.",
            "Cards show shot behavior.",
            "DOWN on a pickup swaps it.",
            "Poise breaks cause knockdown."
    };
    private static final String[] GUIDE_CONFIG = {
            "CONFIG A: hold to attack.",
            "Release gold ring for skill.",
            "CONFIG B: attack/skill buttons.",
            "B works in 1P combat only.",
            "2+ humans use Config A.",
            "Football also uses Config A."
    };
    private static final String[] GUIDE_MODES = {
            "DUEL: first to 2 wins.",
            "Double K.O.: replay the round.",
            "BOSS: win 5, heal between.",
            "FOOTBALL: first to 3 or clock.",
            "Touch ball; release for power.",
            "ARMS RACE: final tier K.O.",
            "TAG: pass the bomb in time.",
            "CROWN: hold for 12 seconds.",
            "Water/lava K.O. if enabled."
    };

    private static final int[] EDITOR_TOOL_COLORS = {
            0xFF7BE8FF, 0xFF9BA8C0, 0xFF51E5FF, 0xFFFF6E2E,
            0xFFFF4D2E, 0xFFD0D8E8, 0xFFFF5C8A, 0xFFFF2E93,
            0xFF00F5D4, 0xFFFACC15, 0xFFFF2E63, 0xFFFF9F1C
    };

    private static final String[] EDITOR_TOOL_NAMES = {
            "LEDGE", "BLOCK", "PAD", "BARREL", "LAVA", "SPIKES", "ERASE", "BUMPER", "PORTAL", "PYLON", "LASER", "SAW"
    };

    static final int MOD_STANDARD = 0;
    static final int MOD_GIANT_GEAR = 1;
    static final int MOD_TURBO = 2;
    static final int MOD_SUPER_JUMP = 3;
    static final int MOD_MYSTERY_SWAP = 4;
    static final int MOD_VAMPIRE = 5;
    static final int MOD_RADIOACTIVE = 6;
    static final int MOD_RANDOM_GRAV = 7;
    static final int MOD_MIRROR = 8;
    static final int MOD_NO_HP_BAR = 9;
    static final int MODIFIER_COUNT = 10;

    private static final String[] MODIFIER_LABELS = {
            "MOD \u00b7 STANDARD",
            "MOD \u00b7 GIANT GEAR",
            "MOD \u00b7 TURBO",
            "MOD \u00b7 SUPER JUMP",
            "MOD \u00b7 MYSTERY SWAP",
            "MOD \u00b7 VAMPIRE",
            "MOD \u00b7 RADIOACTIVE",
            "MOD \u00b7 RANDOM GRAV",
            "MOD \u00b7 MIRROR",
            "MOD \u00b7 BLIND HP"
    };
    private static final String[] MODIFIER_NAMES = {
            "Standard Rules",
            "Giant Gear",
            "Turbo Duel",
            "Super Jump",
            "Mystery Swap",
            "Vampire Drain",
            "Radioactive Fallout",
            "Random Gravity",
            "Mirror Match",
            "Blind Health"
    };
    private static final int[] MODIFIER_COLORS = {
            0xFF8A9AB8,
            0xFFFFB347,
            0xFF39ECFF,
            0xFF7AE582,
            0xFFFFD166,
            0xFFFF5D7A,
            0xFF7CFF4F,
            0xFFB388FF,
            0xFF48CAE4,
            0xFFF72585
    };

    /** Weapons ordered strictly from starter/cheapest (Fists, 0) to ultimate/most expensive (Energy Blade, 1500). */
    static final int[] WEAPON_PRICE_ORDER = {
            Weapons.FIST,           // 0
            Weapons.SWORD,          // 120
            Weapons.KATANA,         // 220
            Weapons.KUNAI,          // 260
            Weapons.SPEAR,          // 320
            Weapons.GAUNTLETS,      // 380
            Weapons.TONFA,          // 400
            Weapons.HOVER_BOOTS,    // 420
            Weapons.NUNCHUCKS,      // 440
            Weapons.BOW,            // 460
            Weapons.WRENCH,         // 480
            Weapons.CARDS,          // 500
            Weapons.DUAL_SABERS,    // 520
            Weapons.YOYO,           // 540
            Weapons.PICKAXE,        // 560
            Weapons.SHURIKEN,       // 580
            Weapons.BLINK_DAGGER,   // 620
            Weapons.POTION,         // 640
            Weapons.FLAIL,          // 660
            Weapons.PAINT_BRUSH,    // 680
            Weapons.HAMMER,         // 700
            Weapons.FLAMETHROWER,   // 720
            Weapons.CROSSBOW,       // 740
            Weapons.WAND,           // 760
            Weapons.UMBRELLA,       // 780
            Weapons.BELL,           // 800
            Weapons.CHAIN_HOOK,     // 820
            Weapons.CHAINSAW,       // 840
            Weapons.BATTLE_GUITAR,  // 860
            Weapons.BOMB,           // 880
            Weapons.LIGHT_WHEELS,   // 920
            Weapons.BOOMERANG,      // 960
            Weapons.ICE_STAFF,      // 1040
            Weapons.SCROLL,         // 1060
            Weapons.TRIDENT,        // 1080
            Weapons.PISTOL,         // 1100
            Weapons.SNIPER,         // 1160
            Weapons.TESLA_COIL,     // 1180
            Weapons.ROCKET,         // 1220
            Weapons.LASER_GUN,      // 1280
            Weapons.GRIMOIRE,       // 1320
            Weapons.VORTEX_BLADE,   // 1340
            Weapons.SCYTHE,         // 1350
            Weapons.WHIP,           // 1380
            Weapons.PORTAL_GUN,     // 1420
            Weapons.SCEPTER,        // 1460
            Weapons.METEOR_STAFF,   // 1470
            Weapons.TITAN_GAUNTLET, // 1480
            Weapons.TWINBLADE,      // 1490
            Weapons.ENERGY_BLADE    // 1500
    };

    private final Context ctx;
    private final Host host;
    private final String versionLabel;
    public final Profile profile;

    private final Particles fx = new Particles();
    /** v0.4.0: pure-Java feel state (no Android types) + its allocation-free renderer. */
    public final CombatFeel feel = new CombatFeel();
    private final FeelFx feelFx = new FeelFx();
    private boolean feelOpen;
    /**
     * Rate limiter for the high-heat footstep sparks.
     *
     * The graded sound layer used to share ONE 55 ms window across weapon
     * whooshes, hit confirms and cues. A whoosh fires the instant a swing
     * starts, so the impact of that same swing was routinely swallowed by its
     * own whoosh, and two fighters trading blows silenced each other's hit
     * confirms. Each sound class now owns its own budget, so a hit confirm can
     * never be spent on a whoosh. Audio only - nothing in the simulation reads
     * these timers.
     */
    private float feelStepT;
    /** Impact / whoosh / cue, each with an independent rate-limit window. */
    private static final int SFX_IMPACT = 0, SFX_WHOOSH = 1, SFX_CUE = 2, SFX_CLASSES = 3;
    private final float[] sfxGateT = new float[SFX_CLASSES];
    /** Per-sound simulation-time retrigger cooldowns to prevent pellet/DoT machine-gun clipping. */
    private final float[] sfxIdGateT = new float[SoundFx.COUNT];
    private int lastMusicMode = -1;
    private boolean lastMusicEnabled;
    private float lastMusicVol = -1f;
    private float lastMusicIntensity = -1f;
    /**
     * Raised by the UI thread on window focus loss and consumed by {@link #tick}
     * on the loop thread. See {@link #requestFocusPause()}.
     */
    private volatile boolean focusPausePending;
    /** Draw-only zoom used for the reward flight's world-to-screen mapping. */
    private float feelRenderZoom = 1f;
    private int lastAnnouncedCombo;
    /** Scratch closest-point result for clash effects, not used by collision. */
    private float clashFxX, clashFxY, clashFxBest;
    /** Reusable UI labels: two buffers so a caller can build a label while a helper draws another. */
    private final TextBuf uiText = new TextBuf(256);
    private final TextBuf uiText2 = new TextBuf(256);
    /** Dedicated buffer for skill-button state labels (never aliases HUD text). */
    private final TextBuf skillLabel = new TextBuf(32);
    private final TextBuf qualityLabel = new TextBuf(32);
    private final Random rnd = new Random();
    private final ArrayList<Projectile> shots = new ArrayList<Projectile>();
    /** Sorted projectile-pair contact scratch, grown only when a larger volley first appears. */
    private int[] shotClashA = new int[32];
    private int[] shotClashB = new int[32];
    private float[] shotClashT = new float[32];
    private int shotClashCount;
    private final ArrayList<Pickup> pickups = new ArrayList<Pickup>();
    /** Previous frame's DOWN input, so a pickup needs a fresh press. */
    private final boolean[] downPrev = new boolean[4];
    /** Scratch for updatePickups, so the per-frame grab check allocates nothing. */
    private final boolean[] pickupGrab = new boolean[4];
    /**
     * Live menu hitboxes for this frame. The list is a pool: every menu used to
     * allocate a Btn (and its RectF) for every button on every frame, which is
     * ten objects a frame on the title screen alone.
     */
    private final ArrayList<Btn> uiBtns = new ArrayList<Btn>();
    private int uiBtnCount;
    private final Cpu cpu = new Cpu();
    private final Cpu cpu2 = new Cpu();
    private final Cpu cpu3 = new Cpu();
    private final Football football = new Football();

    private Maps.Arena arena;
    private int arenaIndex;
    private final Fighter[] fighters = new Fighter[4];
    private int activeFighterCount = 2;
    private int partyRule = 0; // 0 = 4P FFA, 1 = 2V2 TEAM, 2 = 3P FFA
    private int partyHumans = 1; // 1..4 local human sticks in party mode
    private int kooutHumans = 1; // 1 = vs CPU, 2 = 2P local in KOOUT Sumo mode
    private int crownHumans = 1; // 1 = vs CPU, 2 = 2P local in Crown Rush mode
    private int bombTagHumans = 1; // 1 = vs CPU, 2 = 2P local in Bomb Tag mode
    private int gunGameHumans = 1; // 1 = vs CPU, 2 = 2P local in Arms Race mode
    private final int[] partyCrowns = new int[4];
    private float crownX, crownY, crownVx, crownVy;
    private int crownCarrier = -1;
    private float crownStealCd;
    private final float[] crownHold = new float[2];
    private final float[] crownRespawnT = new float[2];
    private int bombTagCarrier = 0;
    private float bombTagFuse = BOMBTAG_FUSE_START;
    private float bombTagPassCd = 0f;
    private final int[] gunGameLadder = new int[GUNGAME_TIERS];
    private final int[] gunGameTier = new int[2];
    private final float[] gunGameRespawnT = new float[2];
    private boolean dailyBountyActive;
    private boolean lastMatchWasDailyBounty;
    private DailyBountyLobbySnapshot dailyBountyLobbySnapshot;
    private boolean keepScreenAwake;
    private float randomGravTimer = 4.5f;
    private float currentGravScale = 1f;
    private float stageMotionTime = 0f;

    private volatile int screen = S_TITLE;
    private int pendingMode = M_QUICK;
    private int mode = M_QUICK;
    private int phase = PH_INTRO;
    private float phaseT;
    private int roundNumber = 1;
    private int roundWinsA;
    private int roundWinsB;
    private boolean roundDraw;
    private boolean roundTimedOut;
    private int wave = 1;
    private int bossIndex;
    private int bossesDefeated;
    private boolean paused;
    private boolean countAnnounced;
    private int lastCount = -1;
    private String resultTitle = "";
    private String resultSub = "";
    private int resultCoins;
    /** Extra coins for a win streak; the streak counter used to pay nothing. */
    private int resultStreakBonus;
    private boolean playerWon;
    private float resultDelay;
    private boolean confirmReset;
    /** Card selected in the weapon picker; the detail strip and BUY button use it. */
    private int weaponCursor;
    /** True when the arena grid was opened from the loadout, so BACK returns there. */
    private boolean mapsFromLoadout;
    /** Supreme Duelist-style lobby state: side weapon drawers, scroll offsets, and per-side choices. */
    private boolean p1WeaponsOpen;
    private boolean p2WeaponsOpen;
    private float p1WeaponScroll;
    private float p2WeaponScroll;
    private float p1MaxScroll = 360f;
    private float p2MaxScroll = 360f;
    private boolean p1RandomWeapon;
    /** -1 = ? Random weapon (default for CPU & 2P), 0..COUNT-1 = chosen weapon. */
    private int p2WeaponChoice = -1;
    private int p2WeaponCursor = Weapons.FIST;
    private boolean arenaRandom;
    private int battleModifier = MOD_STANDARD;
    private float mysterySwapTimer;
    /** Drag-scroll tracking for open lobby weapon drawers. */
    private int drawerDragPointer = -1;
    private int drawerDragSide = -1;
    private float drawerDragStartY;
    private float drawerDragStartScroll;
    private boolean drawerDragging;
    private final RectF p1ListRect = new RectF();
    private final RectF p2ListRect = new RectF();
    private final RectF p1DrawerBounds = new RectF();
    private final RectF p2DrawerBounds = new RectF();
    /** Which fighter Customize (S_STYLE) edits: 0 = 1P, 1 = 2P. */
    private int styleTarget;
    /** Per-match P1 combat telemetry & live combo state. */
    private float matchDamageDealt;
    /** Damage opponents dealt to P1; the Arms Race timeout tie-break needs both sides. */
    private float matchDamageTaken;
    /** Cosmetic only: damage taken in this round for a genuine perfect finish. */
    private float roundDamageTaken;
    private int matchHitsLanded;
    private int matchShieldsBroken;
    private int p1Combo;
    private int matchMaxCombo;
    private float p1ComboTimer;
    private boolean newRecordBanner;

    private float w = 960, h = 540;
    private float scale = 1f;
    /** Physical density converts dp to logical units as density / scale. */
    private float displayDensity = 1f;
    private float viewW = 960f;
    private float viewH = 540f;
    // The view keeps full-screen logical coordinates even when GameView asks
    // Android for a smaller Surface buffer. The legacy offscreen bitmap remains
    // as a fallback while a Surface resize is pending or unsupported.
    private float autoScale = 1f;
    private int autoTier;
    private float frameEmaMs = -1f;
    private float workEmaMs = -1f;
    private int qualityFrames;
    private int qualityFastWindows;
    private Bitmap offscreenBitmap;
    private Canvas offscreenCanvas;
    private final Paint blitPaint = new Paint();
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();
    private int offW, offH;
    /** Avoid retrying a failed Bitmap allocation on every frame. */
    private int failedOffW, failedOffH;
    private float camX, camY;
    // Let close fights fill more of the view; HUD-safe fit still wins for
    // jumps, split fighters and the upper joysticks in 3/4-human Party.
    private static final float ZOOM = 2.0f;
    /** Camera zoom, eased between ZOOM and ZOOM_MIN as the fighters separate. */
    private float zoom = ZOOM;
    // Only used at very wide separations; close combat still caps at ZOOM.
    private static final float ZOOM_MIN = 0.20f;
    private boolean cameraReady;
    private float zoomHold;
    private float shake;
    private float hitStop;
    private float time;
    private float spawnTimer;
    /** Football has a match clock and duels a round clock; see CHANGELOG 0.3.6. */
    private static final float FOOTBALL_SECONDS = 120f;
    private static final float ROUND_SECONDS = 90f;
    /**
     * A drawn round awards no point and replays, by design. Without a cap two
     * evenly matched players who both time out would replay without limit, so
     * the match itself becomes a draw after this many rounds.
     */
    private static final int MAX_ROUNDS = 6;
    private float matchClock;
    private float roundClock;
    /** A drawn match: no win, no loss, no streak change. */
    private boolean drawn;

    // controls
    private final Stick stickA = new Stick();
    private final Stick stickB = new Stick();
    private final Stick stickC = new Stick();
    private final Stick stickD = new Stick();
    private final ActionBtn atkBtnA = new ActionBtn();
    private final ActionBtn skillBtnA = new ActionBtn();
    private final ActionBtn atkBtnB = new ActionBtn();
    private final ActionBtn skillBtnB = new ActionBtn();
    private final RectF pauseRect = new RectF();
    /** Pause touch target (density-aware padding, clamped to the view). */
    private final RectF pauseHit = new RectF();
    /**
     * Armed coin-spending control. Menu buttons fire on touch-down for
     * responsiveness, which is wrong for the one control that takes coins: a
     * thumb that lands on BUY while reaching for the drawer and then slides (a
     * scroll, or a mis-tap) used to purchase permanently, because the purchase
     * is durable and there is no undo. Such an action is now armed on press and
     * only fires if the finger is still inside the same control when it lifts.
     */
    private int pressCostAction;
    private int pressCostPointer = -1;
    private int pressCostScreen = -1;
    private final RectF pressCostRect = new RectF();
    private float pressCostX, pressCostY;
    /**
     * v0.4.1 joystick placement editor. While open it owns input exclusively
     * (like the diagnostics/combat-feel modals) and drives a live preview by
     * writing straight into the profile offset, so what the player drags is
     * literally the value layoutControls() will use in the next match. Back
     * closes it without saving.
     */
    private static final int LAYOUT_STICK = 0;
    private static final int LAYOUT_ATTACK = 1;
    private static final int LAYOUT_SKILL = 2;
    private static final int LAYOUT_PAUSE = 3;
    private static final int[] LAYOUT_HIT_ORDER = {
        LAYOUT_PAUSE, LAYOUT_SKILL, LAYOUT_ATTACK, LAYOUT_STICK
    };
    private boolean stickPlaceOpen;
    private int stickPlacePointer = -1;
    private int stickPlaceSelection = LAYOUT_STICK;
    private float stickPlaceGrabX, stickPlaceGrabY;
    private final ControlLayoutState stickPlaceSaved = new ControlLayoutState();
    /** Display-cutout / rounded-corner insets in logical units; see setSafeInsets(). */
    private float safeL, safeT, safeR, safeB;
    private float tmpAimX, tmpAimY;
    private boolean devCodeOpen;
    private boolean diagOpen;
    private final char[] devCodeDigits = new char[4];
    private int devCodeLen;
    private int devCodeStatus; // 0 = prompt, 1 = unlocked, 2 = invalid code
    // Draw scratch. Every one of these used to be allocated inside a per-frame
    // draw method; see Draw.java in tools/verify for the before/after count.
    private final RectF drawRect = new RectF();
    private final Path drawPath = new Path();
    private final Fighter previewFighter = new Fighter(0, "PREVIEW", 0, 0, false);
    /** Separate animated showcase so its running/jumping state never leaks into the lobby. */
    private final Fighter characterShowcase = new Fighter(0, "SHOWCASE", 0, 0, false);
    private final Fighter previewOpponent = new Fighter(1, "PREVIEW2", 0, 0, true);
    private final Fighter previewAlly = new Fighter(2, "PREVIEW3", 0, 0, true);
    private final Fighter previewFoe2 = new Fighter(3, "PREVIEW4", 0, 0, true);

    /** Zero-allocation pooled interactive explosive arena barrel. */
    static final class Barrel {
        boolean active;
        float x, y, vx, vy;
        float hp;
        float flashT;
        float portalCd;
        final int[] normalHitSerial = new int[4];
        final int[] whipHitSerial = new int[4];
    }

    /** Zero-allocation pooled aerial boost orb (0 = +26 HP Vitality, 1 = Overcharge). */
    static final class PowerOrb {
        boolean active;
        int kind;
        float x, y, vy, t;
    }

    private final Barrel[] barrels = new Barrel[4];
    private final PowerOrb[] powerOrbs = new PowerOrb[2];
    private float orbSpawnTimer = 9.5f;
    private final float[] padPulse = new float[4];
    /** Reusable 2-float scratch for findSafeBlinkPoint() to avoid per-skill allocations. */
    private final float[] blinkScratch = new float[2];

    // Custom Map Editor & Progression UI state
    private final Maps.Arena customArena = Maps.createCustomArena();
    private boolean useCustomArena;
    private boolean mapEditorOpen;
    /** Coalesces rapid editor mutations into one durable profile commit. */
    private boolean customMapSavePending;
    private float customMapSaveDelay;
    private int editorTool;
    private final RectF editorCanvasRect = new RectF();
    private volatile boolean trophiesOpen;
    private int resultXp;
    private boolean leveledUpBanner;

    public Game(Context ctx, Host host) {
        this.ctx = ctx;
        this.host = host;
        try {
            float density = ctx.getResources().getDisplayMetrics().density;
            if (!Float.isNaN(density) && !Float.isInfinite(density) && density > 0f) {
                displayDensity = density;
            }
        } catch (RuntimeException ignored) {
            // A defective platform resource lookup must not prevent the game booting.
        }
        versionLabel = "Stick Duelist v" + AppVersion.name(ctx) + "  ·  built in Arena Agent Mode";
        for (int i = 0; i < barrels.length; i++) {
            barrels[i] = new Barrel();
        }
        for (int i = 0; i < powerOrbs.length; i++) {
            powerOrbs[i] = new PowerOrb();
        }
        profile = new Profile(ctx);
        String bootCustom = profile.getActiveCustomMap();
        if (bootCustom != null && !bootCustom.isEmpty()) {
            Maps.deserializeCustom(customArena, bootCustom);
        }
        arena = Maps.ALL[0];
        arenaIndex = 0;
        fighters[0] = new Fighter(0, "YOU", 480, 520, false);
        fighters[1] = new Fighter(1, "CPU", 920, 520, true);
        fighters[2] = new Fighter(2, "P3", 640, 520, true);
        fighters[3] = new Fighter(3, "P4", 1080, 520, true);
        fighters[0].color = profile.skinColor;
        fighters[0].hair = profile.hairStyle;
        fighters[1].hair = 0;
        fighters[2].color = PARTY_COLOR_3;
        fighters[3].color = PARTY_COLOR_4;
        for (int i = 0; i < 4; i++) {
            fighters[i].feel = feel;
            fighters[i].feelRig = feel.rigs[i];
        }
        syncFeelSettings();
        resetMatch(M_QUICK, 0, false);
    }

    public synchronized void resize(int pw, int ph) {
        if (pw <= 0 || ph <= 0) {
            return;
        }
        w = pw;
        h = ph;
        scale = h / 540f;
        viewH = 540f;
        viewW = w / scale;
        // View geometry changed: discard the old fallback and retry after any
        // prior allocation failure at the new size.
        releaseOffscreen();
        failedOffW = failedOffH = 0;
        layoutControls();
        cameraReady = false;
        updateCamera(0f);
    }

    /**
     * Pushes the whole control layout clear of a display cutout, a rounded
     * corner or a camera hole. Every offset below used to be measured from the
     * physical screen edge, which put the 3P/4P corner sticks and the pause
     * button under the notch on a landscape phone. Insets arrive in surface
     * pixels and are stored in logical units, so the layout stays identical on
     * a device with no cutout (all zero) - which is what the tests exercise.
     */
    synchronized void setSafeInsets(float leftPx, float topPx, float rightPx, float bottomPx) {
        float s = scale <= 0f ? 1f : scale;
        float l = Math.max(0f, leftPx) / s;
        float t = Math.max(0f, topPx) / s;
        float r = Math.max(0f, rightPx) / s;
        float b = Math.max(0f, bottomPx) / s;
        // Ignore sub-pixel noise and anything that would eat the play area.
        l = Math.min(l, 120f);
        t = Math.min(t, 90f);
        r = Math.min(r, 120f);
        b = Math.min(b, 90f);
        if (l == safeL && t == safeT && r == safeR && b == safeB) return;
        safeL = l;
        safeT = t;
        safeR = r;
        safeB = b;
        layoutControls();
    }

    /**
     * Horizontal strips at the left and right screen edges where the system
     * back gesture must not steal a thumb. Values are logical units from that
     * edge; {@code out} receives {left, right}. Zero when no control can reach
     * the edge.
     */
    synchronized void controlGestureExclusion(float[] out) {
        float grab = 34f;
        float mid = viewW * 0.5f;
        float left = 0f, right = 0f;
        if (stickA.baseX < mid) left = Math.max(left, stickA.baseX + stickA.radius + grab);
        else right = Math.max(right, viewW - (stickA.baseX - stickA.radius - grab));
        left = Math.max(left, stickC.baseX + stickC.radius + grab);
        right = Math.max(right, viewW - (stickB.baseX - stickB.radius - grab));
        right = Math.max(right, viewW - (stickD.baseX - stickD.radius - grab));
        if (atkBtnA.enabled) {
            if (atkBtnA.baseX < mid) left = Math.max(left, atkBtnA.baseX + atkBtnA.hitRadius);
            else right = Math.max(right, viewW - (atkBtnA.baseX - atkBtnA.hitRadius));
            if (skillBtnA.baseX < mid) left = Math.max(left, skillBtnA.baseX + skillBtnA.hitRadius);
            else right = Math.max(right, viewW - (skillBtnA.baseX - skillBtnA.hitRadius));
        }
        // Capped: a strip wider than the platform's 200 dp limit is discarded
        // along with its sibling, which would unprotect the other side too.
        float cap = Math.min(viewW * 0.5f, GESTURE_EXCLUSION_MAX);
        out[0] = Math.max(0f, Math.min(cap, left));
        out[1] = Math.max(0f, Math.min(cap, right));
    }

    /** Converts Android dp to the game's logical viewport units. */
    private float dp(float value) {
        return value * displayDensity / Math.max(0.0001f, scale);
    }

    private boolean partyCornerLayout() {
        return !stickPlaceOpen && mode == M_PARTY && partyHumans >= 3;
    }

    /** Left-handed mode never collides with P2's corner in same-device multiplayer. */
    private boolean mirroredControls() {
        return profile.controlMirrored && (stickPlaceOpen || isSinglePlayerCombat());
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(Math.max(min, max), value));
    }

    private void layoutControls() {
        float padL = safeL;
        float padR = safeR;
        float padT = safeT;
        float padB = safeB;
        float stickScale = Profile.validControlScale(profile.stickScale);
        if (partyCornerLayout()) {
            float r = dp(PARTY_STICK_RADIUS_DP) * stickScale;
            float otherR = dp(PARTY_STICK_RADIUS_DP);
            float corner = 80f;
            // P1's home honours the player's own placement at every layout.
            stickA.setBase(stickHomeX(), stickHomeY(), r);
            stickB.setBase(viewW - corner - padR, viewH - corner - padB, otherR);
            stickC.setBase(corner + padL, 146f + padT, otherR);
            stickD.setBase(viewW - corner - padR, 146f + padT, otherR);
            disableActionButtons();
        } else {
            float stickY = viewH - 92f - padB;
            float leftX = 92f + padL;
            float rightX = viewW - 92f - padR;
            stickA.setBase(stickHomeX(), stickHomeY(), dp(STICK_RADIUS_DP) * stickScale);
            stickB.setBase(rightX, stickY, dp(STICK_RADIUS_DP));
            stickC.setBase(leftX, 152f + padT, dp(40f));
            stickD.setBase(rightX, 152f + padT, dp(40f));
            if (!stickPlaceOpen && !configBActive()) {
                // Config A is the only scheme for football and local multiplayer.
                disableActionButtons();
            } else {
                // The editor always exposes both buttons, even when Config A is saved.
                float ar = dp(ATTACK_RADIUS_DP) * Profile.validControlScale(profile.attackScale);
                float sr = dp(SKILL_RADIUS_DP) * Profile.validControlScale(profile.skillScale);
                float arHit = Math.max(ar + dp(6f), dp(MIN_TOUCH_DP * 0.5f));
                float srHit = Math.max(sr + dp(6f), dp(MIN_TOUCH_DP * 0.5f));
                float ax = clamp(attackDefaultX() + profile.attackOffsetX,
                        padL + arHit, viewW - padR - arHit);
                float ay = clamp(attackDefaultY() + profile.attackOffsetY,
                        padT + arHit, viewH - padB - arHit);
                float sx = clamp(skillDefaultX() + profile.skillOffsetX,
                        padL + srHit, viewW - padR - srHit);
                float sy = clamp(skillDefaultY() + profile.skillOffsetY,
                        padT + srHit, viewH - padB - srHit);
                profile.attackOffsetX = ax - attackDefaultX();
                profile.attackOffsetY = ay - attackDefaultY();
                profile.skillOffsetX = sx - skillDefaultX();
                profile.skillOffsetY = sy - skillDefaultY();
                atkBtnA.set(ax, ay, ar, true);
                skillBtnA.set(sx, sy, sr, true);
                atkBtnA.hitRadius = arHit;
                skillBtnA.hitRadius = srHit;
                atkBtnB.set(0f, 0f, 0f, false);
                skillBtnB.set(0f, 0f, 0f, false);
            }
            // A skill button is smaller than the attack button, so normal thumb
            // jitter used to cross its drag threshold and steal the aim (or
            // suppress the hold-to-fire path). Require a deliberate pull.
            skillBtnA.dragFraction = 0.42f;
            skillBtnB.dragFraction = 0.42f;
        }

        float pauseSize = dp(PAUSE_SIZE_DP) * Profile.validControlScale(profile.pauseScale);
        float pauseHalf = pauseSize * 0.5f;
        float pauseHitHalf = Math.max(pauseHalf + dp(PAUSE_HIT_PAD_DP), dp(MIN_TOUCH_DP * 0.5f));
        float pcx = clamp(pauseDefaultX() + profile.pauseOffsetX,
                padL + pauseHitHalf, viewW - padR - pauseHitHalf);
        float pcy = clamp(pauseDefaultY() + profile.pauseOffsetY,
                padT + pauseHitHalf, viewH - padB - pauseHitHalf);
        profile.pauseOffsetX = pcx - pauseDefaultX();
        profile.pauseOffsetY = pcy - pauseDefaultY();
        pauseRect.set(pcx - pauseHalf, pcy - pauseHalf, pcx + pauseHalf, pcy + pauseHalf);

        // A small visible glyph may still have a generous, independent 48 dp target.
        float padX = Math.max(dp(PAUSE_HIT_PAD_DP), dp(MIN_TOUCH_DP * 0.5f) - pauseHalf);
        float padY = Math.max(dp(PAUSE_HIT_PAD_DP), dp(MIN_TOUCH_DP * 0.5f) - pauseHalf);
        pauseHit.set(pauseRect);
        pauseHit.inset(-padX, -padY);
        pauseHit.left = Math.max(0f, pauseHit.left);
        pauseHit.top = Math.max(0f, pauseHit.top);
        pauseHit.right = Math.min(viewW, pauseHit.right);
        pauseHit.bottom = Math.min(viewH, pauseHit.bottom);
        if (host != null) {
            host.refreshGestureExclusion();
        }
    }

    /** Default home of P1's joystick before the player's saved offset. */
    private float stickDefaultHomeX() {
        float margin = partyCornerLayout() ? 80f : 92f;
        return mirroredControls() ? viewW - margin - safeR : margin + safeL;
    }

    private float stickDefaultHomeY() {
        return viewH - (partyCornerLayout() ? 80f : 92f) - safeB;
    }

    private float attackDefaultX() {
        return mirroredControls() ? 84f + safeL : viewW - 84f - safeR;
    }

    private float attackDefaultY() {
        return viewH - 84f - safeB;
    }

    private float skillDefaultX() {
        return mirroredControls() ? 180f + safeL : viewW - 180f - safeR;
    }

    private float skillDefaultY() {
        return viewH - 60f - safeB;
    }

    private float pauseDefaultX() {
        // Party keeps Pause beside the centre HUD; other modes keep it out of the action cluster.
        return partyCornerLayout() ? viewW * 0.5f + 96f : viewW - 40f - safeR;
    }

    private float pauseDefaultY() {
        return (partyCornerLayout() ? 102f : 108f) + safeT;
    }

    /** P1's joystick home after the player's saved placement, clamped on screen. */
    private float stickHomeX() {
        float edge = 26f;
        float limitLeft = mirroredControls() ? viewW * (1f - STICK_HOME_MAX_X) : edge + safeL;
        float limitRight = mirroredControls() ? viewW - edge - safeR
                : Math.max(limitLeft, viewW * STICK_HOME_MAX_X);
        float want = stickDefaultHomeX() + profile.stickOffsetX;
        float home = clamp(want, limitLeft, limitRight);
        // Write the clamp back so resume from an edge has no invisible overshoot.
        profile.stickOffsetX = home - stickDefaultHomeX();
        return home;
    }

    private float stickHomeY() {
        float edge = 26f;
        float limitTop = Math.max(edge + safeT, viewH * STICK_HOME_MIN_Y);
        float limitBottom = Math.max(limitTop, viewH - edge - safeB);
        float want = stickDefaultHomeY() + profile.stickOffsetY;
        float home = clamp(want, limitTop, limitBottom);
        profile.stickOffsetY = home - stickDefaultHomeY();
        return home;
    }

    /** Opens the full control-layout editor with an all-settings cancel snapshot. */
    private void openStickPlacement() {
        stickPlaceOpen = true;
        stickPlacePointer = -1;
        stickPlaceSelection = LAYOUT_STICK;
        stickPlaceSaved.capture(profile);
        uiBtnCount = 0;
        layoutControls();
    }

    private void closeStickPlacement() {
        if (!stickPlaceOpen) return;
        stickPlaceOpen = false;
        stickPlacePointer = -1;
        uiBtnCount = 0;
        layoutControls();
    }

    /** Back/Cancel: every position, scale, opacity and mirror value comes back. */
    private void cancelStickPlacement() {
        if (!stickPlaceOpen) return;
        stickPlaceSaved.restore(profile);
        closeStickPlacement();
    }

    private void applyControlLayoutPreset(int preset) {
        profile.stickOffsetX = profile.stickOffsetY = 0f;
        profile.attackOffsetX = profile.attackOffsetY = 0f;
        profile.skillOffsetX = profile.skillOffsetY = 0f;
        profile.pauseOffsetX = profile.pauseOffsetY = 0f;
        profile.stickScale = profile.attackScale = profile.skillScale = profile.pauseScale = 1f;
        profile.controlOpacity = 1f;
        profile.controlMirrored = preset == A_LAYOUT_PRESET_LEFT;
        if (preset == A_LAYOUT_PRESET_TABLET) {
            profile.stickScale = 1.15f;
            profile.attackScale = 1.15f;
            profile.skillScale = 1.15f;
            profile.pauseScale = 1.10f;
            profile.controlOpacity = 0.90f;
        }
        layoutControls();
    }

    private float selectedLayoutScale() {
        switch (stickPlaceSelection) {
            case LAYOUT_ATTACK: return profile.attackScale;
            case LAYOUT_SKILL: return profile.skillScale;
            case LAYOUT_PAUSE: return profile.pauseScale;
            default: return profile.stickScale;
        }
    }

    private void adjustSelectedLayoutScale(float delta) {
        float value = Profile.validControlScale(selectedLayoutScale() + delta);
        switch (stickPlaceSelection) {
            case LAYOUT_ATTACK: profile.attackScale = value; break;
            case LAYOUT_SKILL: profile.skillScale = value; break;
            case LAYOUT_PAUSE: profile.pauseScale = value; break;
            default: profile.stickScale = value; break;
        }
        layoutControls();
    }

    private String selectedLayoutName() {
        switch (stickPlaceSelection) {
            case LAYOUT_ATTACK: return "ATTACK";
            case LAYOUT_SKILL: return "SKILL";
            case LAYOUT_PAUSE: return "PAUSE";
            default: return "JOYSTICK";
        }
    }

    private float layoutControlX(int selection) {
        switch (selection) {
            case LAYOUT_ATTACK: return atkBtnA.baseX;
            case LAYOUT_SKILL: return skillBtnA.baseX;
            case LAYOUT_PAUSE: return pauseRect.centerX();
            default: return stickA.baseX;
        }
    }

    private float layoutControlY(int selection) {
        switch (selection) {
            case LAYOUT_ATTACK: return atkBtnA.baseY;
            case LAYOUT_SKILL: return skillBtnA.baseY;
            case LAYOUT_PAUSE: return pauseRect.centerY();
            default: return stickA.baseY;
        }
    }

    private float layoutControlHitRadius(int selection) {
        switch (selection) {
            case LAYOUT_ATTACK: return atkBtnA.hitRadius;
            case LAYOUT_SKILL: return skillBtnA.hitRadius;
            case LAYOUT_PAUSE: return Math.max(pauseHit.width(), pauseHit.height()) * 0.5f;
            default: return stickA.radius + dp(12f);
        }
    }

    /** Returns true when a visible editor control owns this drag. */
    private boolean beginLayoutDrag(int id, float x, float y) {
        // Smaller controls win over the joystick's deliberately generous grab ring.
        for (int i = 0; i < LAYOUT_HIT_ORDER.length; i++) {
            int selection = LAYOUT_HIT_ORDER[i];
            float dx = x - layoutControlX(selection);
            float dy = y - layoutControlY(selection);
            float r = layoutControlHitRadius(selection);
            if (dx * dx + dy * dy <= r * r) {
                stickPlaceSelection = selection;
                stickPlacePointer = id;
                stickPlaceGrabX = x - layoutControlX(selection);
                stickPlaceGrabY = y - layoutControlY(selection);
                return true;
            }
        }
        return false;
    }

    private void moveSelectedLayoutControl(float x, float y) {
        float cx = x - stickPlaceGrabX;
        float cy = y - stickPlaceGrabY;
        switch (stickPlaceSelection) {
            case LAYOUT_ATTACK:
                profile.attackOffsetX = cx - attackDefaultX();
                profile.attackOffsetY = cy - attackDefaultY();
                break;
            case LAYOUT_SKILL:
                profile.skillOffsetX = cx - skillDefaultX();
                profile.skillOffsetY = cy - skillDefaultY();
                break;
            case LAYOUT_PAUSE:
                profile.pauseOffsetX = cx - pauseDefaultX();
                profile.pauseOffsetY = cy - pauseDefaultY();
                break;
            default:
                profile.stickOffsetX = cx - stickDefaultHomeX();
                profile.stickOffsetY = cy - stickDefaultHomeY();
                break;
        }
        layoutControls();
    }

    private void disableActionButtons() {
        atkBtnA.set(0f, 0f, 0f, false);
        skillBtnA.set(0f, 0f, 0f, false);
        atkBtnB.set(0f, 0f, 0f, false);
        skillBtnB.set(0f, 0f, 0f, false);
    }

    // ------------------------------------------------------------------ input

    public synchronized void pointerDown(int id, float sx, float sy) {
        float x = sx / scale;
        float y = sy / scale;

        if (stickPlaceOpen) {
            // Toolbar first, then the independently selectable live controls.
            if (handleMenuTap(id, x, y)) return;
            beginLayoutDrag(id, x, y);
            return;
        }

        if (screen == S_PLAY) {
            // Dismiss the contextual K.O. line without swallowing the tap or
            // interfering with combat controls.
            if (!paused && feel.calloutT > 0f) {
                feel.calloutT = 0f;
                feel.callout.clear();
            }
            if (paused) {
                handleMenuTap(id, x, y);
                return;
            }
            if (pauseHit.contains(x, y)) {
                paused = true;
                // drop last frame's menu hitboxes so an early tap cannot hit a
                // stale button from the screen we came from
                uiBtnCount = 0;
                releaseControls();
                updateScreenPolicy();
                return;
            }
            // Combat input only belongs to FIGHT, but the stick itself may be
            // grabbed in any phase. It used to be refused here, so a thumb
            // that landed during the 3-2-1 countdown never picked up the
            // stick: the player had to lift and press again when the fight
            // started. readControls() only runs during FIGHT and pointerUp()
            // only casts a skill during FIGHT, so grabbing early is inert.
            if (mode == M_PARTY && partyHumans >= 3) {
                if (stickA.grab(id, x, y)) return;
                if (stickB.grab(id, x, y)) return;
                if (activeFighterCount >= 3 && !fighters[2].cpu && stickC.grab(id, x, y)) return;
                if (activeFighterCount >= 4 && !fighters[3].cpu && stickD.grab(id, x, y)) return;
            } else if (isLocal() || (mode == M_PARTY && partyHumans == 2)) {
                if (stickA.grab(id, x, y)) {
                    return;
                }
                if (stickB.grab(id, x, y)) {
                    return;
                }
                if (atkBtnA.grab(id, x, y) || skillBtnA.grab(id, x, y)) {
                    stickA.actionBtnUsedThisHold = true;
                    return;
                }
                if (atkBtnB.grab(id, x, y) || skillBtnB.grab(id, x, y)) {
                    stickB.actionBtnUsedThisHold = true;
                    return;
                }
            } else {
                if (atkBtnA.grab(id, x, y) || skillBtnA.grab(id, x, y)) {
                    stickA.actionBtnUsedThisHold = true;
                    return;
                }
                if (profile.fixedStick) {
                    // A standing stick can be placed anywhere the player likes,
                    // so it is grabbed before the left-half gate that only
                    // exists to keep the floating stick from stealing taps.
                    if (stickA.grabFixed(id, x, y)) {
                        return;
                    }
                } else if (mirroredControls() ? x > viewW * 0.50f : x < viewW * 0.50f) {
                    // The floating stick follows the configured movement-hand side.
                    if (stickA.grabAnywhere(id, x, y)) {
                        return;
                    }
                }
            }
            return;
        }

        if (screen == S_LOADOUT) {
            if (p1WeaponsOpen && p1ListRect.contains(x, y)) {
                drawerDragPointer = id;
                drawerDragSide = 0;
                drawerDragStartY = y;
                drawerDragStartScroll = p1WeaponScroll;
                drawerDragging = false;
                return;
            }
            if (p2WeaponsOpen && p2ListRect.contains(x, y)) {
                drawerDragPointer = id;
                drawerDragSide = 1;
                drawerDragStartY = y;
                drawerDragStartScroll = p2WeaponScroll;
                drawerDragging = false;
                return;
            }
        }

        if (screen == S_MAPS && mapEditorOpen) {
            if (handleMenuTap(id, x, y)) {
                return;
            }
            if (editorCanvasRect.contains(x, y)) {
                handleEditorCanvasTap(x, y);
            }
            return;
        }

        if (screen == S_RESULT) {
            handleMenuTap(id, x, y);
            return;
        }
        handleMenuTap(id, x, y);
    }

    public synchronized void pointerMove(int id, float sx, float sy) {
        float x = sx / scale;
        float y = sy / scale;
        if (id == stickPlacePointer && stickPlacePointer != -1) {
            // Absolute: dragging back from a clamped edge resumes instantly.
            moveSelectedLayoutControl(x, y);
            return;
        }
        if (id == pressCostPointer) {
            float ddx = x - pressCostX;
            float ddy = y - pressCostY;
            if (ddx * ddx + ddy * ddy > PRESS_COST_SLOP * PRESS_COST_SLOP) {
                clearCostPress();
            }
        }
        if (screen == S_LOADOUT && id == drawerDragPointer) {
            float dy = drawerDragStartY - y;
            if (Math.abs(dy) > 7f) {
                drawerDragging = true;
            }
            if (drawerDragging) {
                if (drawerDragSide == 0) {
                    p1WeaponScroll = Math.max(0f, Math.min(p1MaxScroll, drawerDragStartScroll + dy));
                } else if (drawerDragSide == 1) {
                    p2WeaponScroll = Math.max(0f, Math.min(p2MaxScroll, drawerDragStartScroll + dy));
                }
            }
            return;
        }
        stickA.move(id, x, y);
        stickB.move(id, x, y);
        stickC.move(id, x, y);
        stickD.move(id, x, y);
        atkBtnA.move(id, x, y);
        skillBtnA.move(id, x, y);
        atkBtnB.move(id, x, y);
        skillBtnB.move(id, x, y);
    }

    public synchronized void pointerUp(int id, float sx, float sy) {
        float x = sx / scale;
        float y = sy / scale;
        if (id == stickPlacePointer) {
            stickPlacePointer = -1;
            return;
        }
        if (id == pressCostPointer) {
            finishCostPress(id, x, y);
            return;
        }
        if (id == drawerDragPointer) {
            boolean wasDrag = drawerDragging;
            drawerDragPointer = -1;
            drawerDragSide = -1;
            drawerDragging = false;
            if (!wasDrag && screen == S_LOADOUT) {
                handleMenuTap(-1, x, y);
            }
            return;
        }
        if (skillBtnA.pointer == id) {
            skillBtnA.move(id, x, y);
            if (screen == S_PLAY && !paused && phase == PH_FIGHT && !skillBtnA.firedThisHold) {
                fireDedicatedSkillBtn(fighters[0], stickA, atkBtnA, skillBtnA);
            }
            skillBtnA.release();
            return;
        }
        if (skillBtnB.pointer == id) {
            skillBtnB.move(id, x, y);
            if (screen == S_PLAY && !paused && phase == PH_FIGHT && !skillBtnB.firedThisHold
                    && activeFighterCount >= 2 && !fighters[1].cpu) {
                fireDedicatedSkillBtn(fighters[1], stickB, atkBtnB, skillBtnB);
            }
            skillBtnB.release();
            return;
        }
        if (atkBtnA.pointer == id) {
            atkBtnA.release();
            return;
        }
        if (atkBtnB.pointer == id) {
            atkBtnB.release();
            return;
        }
        if (stickA.pointer == id) {
            // ACTION_UP can carry a newer position than the last MOVE event.
            // Sample it before interpreting the release direction.
            stickA.move(id, x, y);
            // In Configuration B (atkBtnA.enabled), skills ONLY come from the dedicated Skill button!
            if (screen == S_PLAY && !paused && phase == PH_FIGHT
                    && !atkBtnA.enabled && !stickA.actionBtnUsedThisHold) {
                stickA.skillFiredThisHold = triggerHumanAbility(fighters[0], stickA);
            }
        }
        if ((isLocal() || (mode == M_PARTY && partyHumans >= 2)) && stickB.pointer == id) {
            stickB.move(id, x, y);
            if (screen == S_PLAY && !paused && phase == PH_FIGHT
                    && !atkBtnB.enabled && !stickB.actionBtnUsedThisHold) {
                stickB.skillFiredThisHold = triggerHumanAbility(fighters[1], stickB);
            }
        }
        if (mode == M_PARTY && partyHumans >= 3 && activeFighterCount >= 3 && stickC.pointer == id) {
            stickC.move(id, x, y);
            if (screen == S_PLAY && !paused && phase == PH_FIGHT) {
                stickC.skillFiredThisHold = triggerHumanAbility(fighters[2], stickC);
            }
        }
        if (mode == M_PARTY && partyHumans >= 4 && activeFighterCount >= 4 && stickD.pointer == id) {
            stickD.move(id, x, y);
            if (screen == S_PLAY && !paused && phase == PH_FIGHT) {
                stickD.skillFiredThisHold = triggerHumanAbility(fighters[3], stickD);
            }
        }
        stickA.release(id);
        stickB.release(id);
        stickC.release(id);
        stickD.release(id);
    }

    /** A cancelled gesture releases all sticks but is not a deliberate skill flick. */
    public synchronized void pointerCancel() {
        clearCostPress();
        drawerDragPointer = -1;
        drawerDragSide = -1;
        drawerDragging = false;
        // Only clear input for human-owned controls; CPU tapGap/nudge must never be wiped by a stale ACTION_CANCEL.
        if (!fighters[0].cpu) { stickA.release(); stickA.pendingFlickEvadeDir = 0; atkBtnA.release(); skillBtnA.release(); fighters[0].queuedSkillT = 0f; }
        if (activeFighterCount >= 2 && !fighters[1].cpu) { stickB.release(); stickB.pendingFlickEvadeDir = 0; atkBtnB.release(); skillBtnB.release(); fighters[1].queuedSkillT = 0f; }
        if (activeFighterCount >= 3 && !fighters[2].cpu) { stickC.release(); stickC.pendingFlickEvadeDir = 0; fighters[2].queuedSkillT = 0f; }
        if (activeFighterCount >= 4 && !fighters[3].cpu) { stickD.release(); stickD.pendingFlickEvadeDir = 0; fighters[3].queuedSkillT = 0f; }
    }

    /**
     * @param pointer the touching pointer id, or -1 for a release-driven tap
     *                (the weapon drawer taps on lift, so it is already vetted).
     */
    private boolean handleMenuTap(int pointer, float x, float y) {
        for (int i = uiBtnCount - 1; i >= 0; i--) {
            Btn b = uiBtns.get(i);
            if (b.r.contains(x, y)) {
                if (pointer >= 0 && (b.action == A_WEAPON_BUY || b.action == A_P2_WEAPON_BUY)) {
                    // Arm instead of spending: see pressCostPointer.
                    pressCostAction = b.action;
                    pressCostPointer = pointer;
                    pressCostScreen = screen;
                    pressCostRect.set(b.r);
                    pressCostX = x;
                    pressCostY = y;
                    return true;
                }
                act(b.action);
                return true;
            }
        }
        return false;
    }

    /** Drops an armed coin-spending tap without acting on it. */
    private void clearCostPress() {
        pressCostPointer = -1;
        pressCostScreen = -1;
        pressCostAction = 0;
        pressCostRect.setEmpty();
    }

    /** Releases an armed coin-spending tap, buying only if the finger is still on it. */
    private void finishCostPress(int pointer, float x, float y) {
        if (pressCostPointer != pointer) return;
        int action = pressCostAction;
        boolean stillOnControl = screen == pressCostScreen && pressCostRect.contains(x, y);
        clearCostPress();
        if (stillOnControl) {
            act(action);
        }
    }

    private void act(int action) {
        clearCostPress();
        sfx(SoundFx.CLICK);
        // No screen transition may leave active hitboxes from the old screen.
        uiBtnCount = 0;
        // "tap again to confirm" states: any other tap cancels them, which keeps
        // a stale confirmation from spending coins or wiping progress later
        boolean keepReset = confirmReset && action == A_RESET;
        if (!keepReset) {
            confirmReset = false;
        }
        if (action >= A_MAP_BASE && action < A_MAP_BASE + 100) {
            int idx = action - A_MAP_BASE;
            if (idx >= 0 && idx < Maps.ALL.length) {
                // A card picks the arena. START on the side panel begins the
                // match, so the player can still see and change the loadout.
                arenaIndex = idx;
                arenaRandom = false;
                useCustomArena = false;
            }
            return;
        }
        if (action >= A_CLAIM_ACH_BASE && action < A_CLAIM_ACH_BASE + Profile.ACH_COUNT) {
            int achIdx = action - A_CLAIM_ACH_BASE;
            int gain = profile.claimAchievement(achIdx);
            if (gain > 0) {
                sfx(SoundFx.PICKUP);
                vibrate(20);
            }
            return;
        }
        if (action >= A_ED_TOOL_BASE && action < A_ED_TOOL_BASE + EDITOR_TOOL_NAMES.length) {
            editorTool = action - A_ED_TOOL_BASE;
            return;
        }
        if (action >= A_DEV_CODE_DIGIT_BASE && action < A_DEV_CODE_DIGIT_BASE + 10) {
            int digit = action - A_DEV_CODE_DIGIT_BASE;
            if (devCodeLen < 4) {
                devCodeDigits[devCodeLen++] = (char) ('0' + digit);
                devCodeStatus = 0;
            }
            if (devCodeLen == 4) {
                boolean match = true;
                for (int i = 0; i < 4; i++) {
                    if (devCodeDigits[i] != Profile.DEV_UNLOCK_CODE.charAt(i)) {
                        match = false;
                        break;
                    }
                }
                if (match) {
                    profile.unlockAllWeapons();
                    devCodeStatus = 1;
                    sfx(SoundFx.VICTORY);
                    vibrate(30);
                } else {
                    devCodeLen = 0;
                    devCodeStatus = 2;
                    sfx(SoundFx.SHIELD);
                    vibrate(12);
                }
            }
            return;
        }
        if (action >= A_WEAPON_BASE && action < A_WEAPON_BASE + Weapons.COUNT) {
            int idx = action - A_WEAPON_BASE;
            if (idx < 0 || idx >= Weapons.COUNT) {
                return;
            }
            // A card never spends coins; BUY in the footer/strip is required to purchase.
            weaponCursor = idx;
            if (screen == S_LOADOUT && profile.unlocked(idx)) {
                p1RandomWeapon = false;
                profile.starter = idx;
                profile.saveAsync();
                sfxAt(SoundFx.RELOAD, camX + viewW * 0.5f, 0.55f, 1.08f);
            }
            return;
        }
        if (action >= A_P2_WEAPON_BASE && action < A_P2_WEAPON_BASE + Weapons.COUNT) {
            int idx = action - A_P2_WEAPON_BASE;
            if (idx < 0 || idx >= Weapons.COUNT) {
                return;
            }
            p2WeaponCursor = idx;
            if (profile.unlocked(idx)) {
                p2WeaponChoice = idx;
                sfxAt(SoundFx.RELOAD, camX + viewW * 0.5f, 0.55f, 1.14f);
            }
            return;
        }
        if (action >= A_COLOR_BASE && action < A_COLOR_BASE + 100) {
            int chosen = SKINS[action - A_COLOR_BASE];
            if (styleTarget == 1) {
                profile.p2SkinColor = chosen;
            } else {
                profile.skinColor = chosen;
                fighters[0].color = profile.skinColor;
            }
            profile.saveAsync();
            return;
        }
        if (action >= A_HAIR_BASE && action < A_HAIR_BASE + 10) {
            int hIdx = action - A_HAIR_BASE;
            if (styleTarget == 1) {
                profile.p2HairStyle = hIdx;
            } else {
                profile.hairStyle = hIdx;
                fighters[0].hair = profile.hairStyle;
            }
            profile.saveAsync();
            return;
        }
        if (action >= A_BACK_GEAR_BASE && action < A_BACK_GEAR_BASE + BACK_GEAR_NAMES.length) {
            int bgIdx = action - A_BACK_GEAR_BASE;
            if (styleTarget == 1) {
                profile.p2BackGear = bgIdx;
            } else {
                profile.backGear = bgIdx;
                fighters[0].backGear = profile.backGear;
            }
            profile.saveAsync();
            return;
        }
        if (action >= A_CHARACTER_BASE && action < A_CHARACTER_BASE + CharacterMotion.COUNT) {
            int chosen = action - A_CHARACTER_BASE;
            if (styleTarget == 1) {
                profile.p2Character = chosen;
            } else {
                profile.character = chosen;
                fighters[0].character = chosen;
            }
            profile.saveAsync();
            return;
        }

        switch (action) {
            case A_QUICK:
                openLoadout(M_QUICK);
                break;
            case A_LOCAL:
                openLoadout(M_LOCAL);
                break;
            case A_SURVIVAL:
                openLoadout(M_SURVIVAL);
                break;
            case A_BOSS:
                openLoadout(M_BOSS);
                break;
            case A_PARTY:
                openLoadout(M_PARTY);
                break;
            case A_KOOUT:
                openLoadout(M_KOOUT);
                break;
            case A_KOOUT_HUMANS:
                kooutHumans = kooutHumans == 1 ? 2 : 1;
                break;
            case A_CROWN:
                openLoadout(M_CROWN);
                break;
            case A_CROWN_HUMANS:
                crownHumans = crownHumans == 1 ? 2 : 1;
                break;
            case A_BOMBTAG:
                openLoadout(M_BOMBTAG);
                break;
            case A_BOMBTAG_HUMANS:
                bombTagHumans = bombTagHumans == 1 ? 2 : 1;
                break;
            case A_GUNGAME:
                openLoadout(M_GUNGAME);
                break;
            case A_GUNGAME_HUMANS:
                gunGameHumans = gunGameHumans == 1 ? 2 : 1;
                break;
            case A_PARTY_RULE:
                partyRule = (partyRule + 1) % PARTY_RULE_LABELS.length;
                if (partyRule == 2 && partyHumans > 3) {
                    partyHumans = 3;
                }
                break;
            case A_PARTY_HUMANS: {
                int maxH = partyRule == 2 ? 3 : 4;
                partyHumans = (partyHumans % maxH) + 1;
                break;
            }
            case A_TOGGLE_P1_WEAPONS:
                p1WeaponsOpen = !p1WeaponsOpen;
                break;
            case A_TOGGLE_P2_WEAPONS:
                p2WeaponsOpen = !p2WeaponsOpen;
                break;
            case A_P1_SCROLL_UP:
                p1WeaponScroll = Math.max(0f, p1WeaponScroll - 302f);
                break;
            case A_P1_SCROLL_DOWN:
                p1WeaponScroll = Math.min(p1MaxScroll, p1WeaponScroll + 302f);
                break;
            case A_P2_SCROLL_UP:
                p2WeaponScroll = Math.max(0f, p2WeaponScroll - 302f);
                break;
            case A_P2_SCROLL_DOWN:
                p2WeaponScroll = Math.min(p2MaxScroll, p2WeaponScroll + 302f);
                break;
            case A_MODIFIER_NEXT:
                battleModifier = (battleModifier + 1) % MODIFIER_COUNT;
                break;
            case A_P1_WEAPON_RANDOM:
                p1RandomWeapon = true;
                break;
            case A_P2_WEAPON_RANDOM:
                p2WeaponChoice = -1;
                break;
            case A_MAP_PREV:
                arenaRandom = false;
                useCustomArena = false;
                arenaIndex = (arenaIndex - 1 + Maps.ALL.length) % Maps.ALL.length;
                break;
            case A_MAP_NEXT:
                arenaRandom = false;
                useCustomArena = false;
                arenaIndex = (arenaIndex + 1) % Maps.ALL.length;
                break;
            case A_MAP_RANDOM:
                arenaRandom = !arenaRandom;
                if (arenaRandom) {
                    useCustomArena = false;
                }
                break;
            case A_MAP_CUSTOM:
                useCustomArena = !useCustomArena;
                if (useCustomArena) {
                    arenaRandom = false;
                }
                break;
            case A_MAP_EDITOR_TOGGLE:
                if (mapEditorOpen) {
                    flushCustomArenaSave();
                }
                mapEditorOpen = !mapEditorOpen;
                if (mapEditorOpen) {
                    useCustomArena = true;
                    arenaRandom = false;
                }
                break;
            case A_ED_THEME:
                Maps.applyTheme(customArena, customArena.themeIdx + 1);
                saveCustomArenaToProfile();
                break;
            case A_ED_SLOT: {
                profile.setActiveCustomMap(Maps.serializeCustom(customArena));
                profile.customMapSlot = (profile.customMapSlot + 1) % Profile.CUSTOM_SLOTS;
                profile.saveDurable();
                customMapSavePending = false;
                customMapSaveDelay = 0f;
                String slotData = profile.getActiveCustomMap();
                if (slotData != null && !slotData.isEmpty()) {
                    Maps.deserializeCustom(customArena, slotData);
                } else {
                    Maps.resetCustomArena(customArena, false);
                    Maps.applyTheme(customArena, profile.customMapSlot * 2);
                }
                useCustomArena = true;
                arenaRandom = false;
                break;
            }
            case A_ED_CLEAR:
                Maps.resetCustomArena(customArena, true);
                saveCustomArenaToProfile();
                break;
            case A_PLAY_CUSTOM:
                flushCustomArenaSave();
                mapEditorOpen = false;
                useCustomArena = true;
                arenaRandom = false;
                resetMatch(pendingMode, arenaIndex, true);
                break;
            case A_TROPHIES_TOGGLE:
                trophiesOpen = !trophiesOpen;
                break;
            case A_TROPHIES_CLOSE:
                trophiesOpen = false;
                break;
            case A_CLAIM_DAILY: {
                int gain = profile.claimDaily(currentEpochDay());
                if (gain > 0) {
                    sfx(SoundFx.PICKUP);
                    vibrate(20);
                }
                break;
            }
            case A_DAILY_BOUNTY:
                startDailyBountyMatch();
                break;
            case A_P1_SKIN_NEXT:
                profile.skinColor = nextSkinColor(profile.skinColor);
                fighters[0].color = profile.skinColor;
                profile.saveAsync();
                break;
            case A_P2_SKIN_NEXT:
                profile.p2SkinColor = nextSkinColor(profile.p2SkinColor);
                profile.saveAsync();
                break;
            case A_P1_CHARACTER_NEXT:
                profile.character = (CharacterMotion.valid(profile.character) + 1) % CharacterMotion.COUNT;
                fighters[0].character = profile.character;
                profile.saveAsync();
                break;
            case A_P2_CHARACTER_NEXT:
                profile.p2Character = (CharacterMotion.valid(profile.p2Character) + 1) % CharacterMotion.COUNT;
                profile.saveAsync();
                break;
            case A_MATCH_PACE:
                profile.matchPace = (Profile.validPace(profile.matchPace) + 1) % Profile.PACE_COUNT;
                profile.saveAsync();
                break;
            case A_P1_HAIR_NEXT:
                profile.hairStyle = (profile.hairStyle + 1) % Fighter.HAIR_COUNT;
                fighters[0].hair = profile.hairStyle;
                profile.saveAsync();
                break;
            case A_P2_HAIR_NEXT:
                profile.p2HairStyle = (profile.p2HairStyle + 1) % Fighter.HAIR_COUNT;
                profile.saveAsync();
                break;
            case A_STYLE_P1:
                styleTarget = 0;
                break;
            case A_STYLE_P2:
                styleTarget = 1;
                break;
            case A_WEAPON_BUY:
            case A_P2_WEAPON_BUY: {
                boolean forP2 = action == A_P2_WEAPON_BUY;
                int idx = Math.max(0, Math.min(Weapons.COUNT - 1,
                        forP2 ? p2WeaponCursor : weaponCursor));
                if (profile.unlocked(idx)) {
                    break;
                }
                int price = Weapons.DEFS[idx].cost;
                if (profile.coins < price) {
                    sfx(SoundFx.SHIELD);
                    break;
                }
                if (!profile.buyWithoutSave(idx)) {
                    break;
                }
                if (forP2 || (screen == S_LOADOUT && p2WeaponsOpen && !p1WeaponsOpen && p2WeaponCursor == idx)) {
                    p2WeaponChoice = idx;
                } else {
                    p1RandomWeapon = false;
                    profile.starter = idx;
                }
                profile.saveDurable(); // purchase + starter assignment in one durable commit
                sfx(SoundFx.PICKUP);
                vibrate(20);
                break;
            }
            case A_WEAPON_EQUIP: {
                int idx = Math.max(0, Math.min(Weapons.COUNT - 1, weaponCursor));
                if (profile.unlocked(idx)) {
                    p1RandomWeapon = false;
                    profile.starter = idx;
                    profile.saveAsync();
                    sfx(SoundFx.RELOAD);
                }
                break;
            }
            case A_P2_WEAPON_EQUIP: {
                int idx = Math.max(0, Math.min(Weapons.COUNT - 1, p2WeaponCursor));
                if (profile.unlocked(idx)) {
                    p2WeaponChoice = idx;
                    sfx(SoundFx.RELOAD);
                }
                break;
            }
            case A_LOADOUT_NEXT:
                mapsFromLoadout = true;
                p1WeaponsOpen = false;
                p2WeaponsOpen = false;
                screen = S_MAPS;
                break;
            case A_TO_LOADOUT:
                screen = S_LOADOUT;
                break;
            case A_START_MATCH: {
                int chosenArena = arenaRandom ? rnd.nextInt(Maps.ALL.length) : arenaIndex;
                resetMatch(pendingMode, chosenArena, true);
                break;
            }
            case A_FOOTBALL_CPU:
                resetMatch(M_FOOTBALL_CPU, 0, true);
                break;
            case A_FOOTBALL_LOCAL:
                resetMatch(M_FOOTBALL_LOCAL, 0, true);
                break;
            case A_ARSENAL:
                weaponCursor = profile.starter;
                mapsFromLoadout = false;
                screen = S_ARSENAL;
                break;
            case A_SETTINGS:
                devCodeOpen = false;
                diagOpen = false;
                screen = S_SETTINGS;
                break;
            case A_STYLE:
                screen = S_STYLE;
                break;
            case A_HOW:
                screen = S_HOW;
                break;
            case A_BACK:
                flushCustomArenaSave();
                p1WeaponsOpen = false;
                p2WeaponsOpen = false;
                mapEditorOpen = false;
                trophiesOpen = false;
                devCodeOpen = false;
                diagOpen = false;
                if (screen == S_MAPS && mapsFromLoadout) {
                    // came here from the weapon picker: go back to it rather
                    // than throwing the player out of their setup
                    screen = S_LOADOUT;
                } else {
                    screen = S_TITLE;
                }
                mapsFromLoadout = false;
                break;
            case A_RESUME:
                paused = false;
                break;
            case A_RESTART: {
                boolean restartBounty = dailyBountyActive;
                paused = false;
                resetMatch(mode, arenaIndex, true);
                // A restart within the challenge remains a bounty attempt.
                dailyBountyActive = restartBounty;
                if (restartBounty) {
                    fighters[1].name = "BOUNTY";
                }
                break;
            }
            case A_QUIT:
                lastMatchWasDailyBounty = false;
                restoreDailyBountyLobby();
                paused = false;
                screen = S_TITLE;
                flushCustomArenaSave();
                // Leaving active play is an explicit durability boundary. This
                // commit also waits for any earlier settings apply() in order.
                profile.saveDurable();
                break;
            case A_REMATCH:
                if (lastMatchWasDailyBounty) {
                    startDailyBountyMatch();
                } else {
                    restoreDailyBountyLobby();
                    resetMatch(mode, arenaRandom ? rnd.nextInt(Maps.ALL.length) : arenaIndex, true);
                }
                break;
            case A_MENU:
                restoreDailyBountyLobby();
                screen = S_TITLE;
                break;
            case A_MAPS_FROM_PAUSE:
                restoreDailyBountyLobby();
                paused = false;
                // keep the mode we are actually playing; otherwise picking an
                // arena after a pause silently restarted as Quick Fight
                pendingMode = mode;
                if (isFootball()) {
                    resetMatch(mode, 0, true);
                } else {
                    screen = S_MAPS;
                }
                break;
            case A_SOUND:
                profile.sound = !profile.sound;
                profile.saveAsync();
                if (profile.sound) {
                    sfx(SoundFx.PICKUP);
                }
                break;
            case A_VOICE:
                profile.voice = !profile.voice;
                profile.saveAsync();
                if (profile.voice) {
                    announce("Voice on");
                }
                break;
            case A_SFX_VOL_DOWN: {
                int step = audioVolumeStepIndex(profile.sfxVolume);
                if (!profile.sound || step <= 0) {
                    profile.sound = false;
                } else {
                    profile.sfxVolume = (step) * 0.20f;
                    sfx(SoundFx.PICKUP);
                }
                profile.saveAsync();
                break;
            }
            case A_SFX_VOL_UP: {
                if (!profile.sound) {
                    profile.sound = true;
                    profile.sfxVolume = 0.20f;
                } else {
                    int step = Math.min(4, audioVolumeStepIndex(profile.sfxVolume) + 1);
                    profile.sfxVolume = (step + 1) * 0.20f;
                }
                profile.saveAsync();
                sfx(SoundFx.PICKUP);
                break;
            }
            case A_VOICE_VOL_DOWN: {
                int step = audioVolumeStepIndex(profile.voiceVolume);
                if (!profile.voice || step <= 0) {
                    profile.voice = false;
                } else {
                    profile.voiceVolume = (step) * 0.20f;
                    announce("Voice " + ((step) * 20) + " percent");
                }
                profile.saveAsync();
                break;
            }
            case A_VOICE_VOL_UP: {
                if (!profile.voice) {
                    profile.voice = true;
                    profile.voiceVolume = 0.20f;
                } else {
                    int step = Math.min(4, audioVolumeStepIndex(profile.voiceVolume) + 1);
                    profile.voiceVolume = (step + 1) * 0.20f;
                }
                profile.saveAsync();
                announce("Voice " + Math.round(profile.voiceVolume * 100f) + " percent");
                break;
            }
            case A_MUSIC:
                profile.music = !profile.music;
                profile.saveAsync();
                syncMusicState(true);
                break;
            case A_MUSIC_VOL_DOWN: {
                int step = audioVolumeStepIndex(profile.musicVolume);
                if (!profile.music || step <= 0) {
                    profile.music = false;
                } else {
                    profile.musicVolume = (step) * 0.20f;
                }
                profile.saveAsync();
                syncMusicState(true);
                break;
            }
            case A_MUSIC_VOL_UP: {
                if (!profile.music) {
                    profile.music = true;
                    profile.musicVolume = 0.20f;
                } else {
                    int step = Math.min(4, audioVolumeStepIndex(profile.musicVolume) + 1);
                    profile.musicVolume = (step + 1) * 0.20f;
                }
                profile.saveAsync();
                syncMusicState(true);
                break;
            }
            case A_GRAVITY:
                profile.gravity = !profile.gravity;
                profile.saveAsync();
                break;
            case A_INSTANT:
                profile.instantKO = !profile.instantKO;
                profile.saveAsync();
                break;
            case A_SHIELD:
                profile.energyShield = !profile.energyShield;
                profile.saveAsync();
                break;
            case A_FIXED_STICK:
                profile.fixedStick = !profile.fixedStick;
                profile.saveAsync();
                break;
            case A_STICK_PLACE:
                devCodeOpen = false;
                diagOpen = false;
                feelOpen = false;
                openStickPlacement();
                break;
            case A_STICK_SAVE:
                closeStickPlacement();
                profile.saveAsync();
                sfx(SoundFx.PICKUP);
                break;
            case A_STICK_RESET:
                applyControlLayoutPreset(A_LAYOUT_PRESET_PHONE);
                break;
            case A_LAYOUT_PRESET_PHONE:
            case A_LAYOUT_PRESET_TABLET:
            case A_LAYOUT_PRESET_LEFT:
                applyControlLayoutPreset(action);
                break;
            case A_LAYOUT_MIRROR:
                profile.controlMirrored = !profile.controlMirrored;
                layoutControls();
                break;
            case A_LAYOUT_SIZE_DOWN:
                adjustSelectedLayoutScale(-0.10f);
                break;
            case A_LAYOUT_SIZE_UP:
                adjustSelectedLayoutScale(0.10f);
                break;
            case A_LAYOUT_OPACITY_DOWN:
                profile.controlOpacity = Profile.validControlOpacity(profile.controlOpacity - 0.10f);
                break;
            case A_LAYOUT_OPACITY_UP:
                profile.controlOpacity = Profile.validControlOpacity(profile.controlOpacity + 0.10f);
                break;
            case A_STICK_CLOSE:
                cancelStickPlacement();
                break;
            case A_CTRL_CFG_A:
                profile.controlConfig = Profile.CTRL_CONFIG_A;
                profile.saveAsync();
                layoutControls();
                break;
            case A_CTRL_CFG_B:
                profile.controlConfig = Profile.CTRL_CONFIG_B;
                profile.saveAsync();
                layoutControls();
                break;
            case A_QUALITY: {
                profile.quality = (profile.quality + 1) % Profile.QUALITY_COUNT;
                profile.saveAsync();
                releaseOffscreen();
                failedOffW = failedOffH = 0;
                // A manual mode fixes the target immediately; AUTO restarts at
                // full scale and re-measures rather than inheriting a stale tier.
                autoTier = 0;
                autoScale = 1f;
                frameEmaMs = -1f;
                workEmaMs = -1f;
                qualityFrames = 0;
                qualityFastWindows = 0;
                syncParticleBudget();
                host.markDiagnostics("quality_" + Profile.QUALITY_NAMES[profile.quality]);
                break;
            }
            case A_DEV_CODE_TOGGLE:
                diagOpen = false;
                devCodeOpen = !devCodeOpen;
                devCodeLen = 0;
                devCodeStatus = profile.ownedCount() == Weapons.COUNT ? 1 : 0;
                break;
            case A_DIAG_OPEN:
                devCodeOpen = false;
                feelOpen = false;
                closeStickPlacement();
                diagOpen = true;
                break;
            case A_FEEL_OPEN:
                feelOpen = true;
                diagOpen = false;
                devCodeOpen = false;
                closeStickPlacement();
                uiBtnCount = 0;
                break;
            case A_FEEL_CLOSE:
                feelOpen = false;
                uiBtnCount = 0;
                break;
            case A_FEEL_REALISM:
                profile.feelRealism = !profile.feelRealism;
                profile.saveAsync();
                syncFeelSettings();
                break;
            case A_FEEL_READ:
                profile.feelReadAttacks = !profile.feelReadAttacks;
                profile.saveAsync();
                syncFeelSettings();
                break;
            case A_FEEL_REDUCE:
                profile.feelReduceEffects = !profile.feelReduceEffects;
                profile.saveAsync();
                syncFeelSettings();
                break;
            case A_FEEL_FOLEY:
                profile.sfxFoley = !profile.sfxFoley;
                profile.saveAsync();
                break;
            case A_DIAG_CLOSE:
                diagOpen = false;
                break;
            case A_DIAG_RECORD:
                if (host.diagnosticsRecording()) {
                    host.stopDiagnostics();
                } else {
                    host.startDiagnostics(diagnosticsSession());
                }
                break;
            case A_DIAG_EXPORT:
                host.exportDiagnostics();
                break;
            case A_DIAG_MARK:
                host.markDiagnostics("user_mark");
                break;
            case A_DEV_CODE_CLOSE:
                devCodeOpen = false;
                break;
            case A_DEV_CODE_CLEAR:
                devCodeLen = 0;
                devCodeStatus = 0;
                break;
            case A_DIFF:
                profile.difficulty = (profile.difficulty + 1) % DIFF_NAMES.length;
                profile.saveAsync();
                break;
            case A_RESET:
                if (!confirmReset) {
                    confirmReset = true;
                    sfx(SoundFx.SHIELD);
                    break;
                }
                confirmReset = false;
                profile.coins = 250;
                profile.wins = 0;
                profile.losses = 0;
                profile.streak = 0;
                profile.bestStreak = 0;
                profile.bestWave = 0;
                profile.bossClears = 0;
                profile.xp = 0;
                profile.totalShieldBreaks = 0;
                profile.maxComboEver = 0;
                profile.resetRivalry();
                profile.customMapsSaved = 0;
                profile.armsWins = 0;
                profile.perfectDodges = 0;
                profile.bountyClears = 0;
                profile.achUnlocked = 0;
                profile.achClaimed = 0;
                profile.lastDailyDay = -1L;
                profile.lastBountyDay = -1L;
                profile.dailyStreak = 0;
                profile.customMapSlot = 0;
                profile.customMapData = "";
                for (int si = 0; si < Profile.CUSTOM_SLOTS; si++) {
                    profile.customMapSlots[si] = "";
                }
                Maps.resetCustomArena(customArena, false);
                useCustomArena = false;
                profile.starter = 0;
                profile.skinColor = SKINS[0];
                profile.p2SkinColor = SKINS[1];
                profile.hairStyle = 0;
                profile.p2HairStyle = 0;
                profile.backGear = 0;
                profile.p2BackGear = 0;
                profile.character = CharacterMotion.CLASSIC;
                profile.p2Character = CharacterMotion.CLASSIC;
                profile.sound = true;
                profile.music = true;
                profile.voice = true;
                profile.sfxVolume = 1f;
                profile.musicVolume = 0.60f;
                profile.voiceVolume = 1f;
                profile.sfxFoley = true;
                syncMusicState(true);
                profile.resetControlLayout();
                layoutControls();
                p1RandomWeapon = false;
                p2WeaponChoice = -1;
                for (int i = 0; i < Weapons.COUNT; i++) {
                    profile.weaponUnlocked[i] = Weapons.DEFS[i].cost == 0;
                    profile.weaponMasteryXp[i] = 0;
                }
                profile.saveDurable();
                break;
            default:
                break;
        }
        updateScreenPolicy();
    }

    /**
     * Window focus loss (notification shade, system dialog, permission sheet,
     * split-screen resize) can fire many times per session, and it often
     * arrives while the render thread holds this object's monitor for a whole
     * frame. The UI thread therefore does no work inline: this only raises a
     * flag and {@link #tick} applies the pause on the loop thread.
     *
     * It also writes no profile state on purpose. A focus change does not
     * threaten durability - the process is alive and the activity is still
     * visible - and onPause still performs the single durable commit. Before
     * this, every focus change ran a full commit() (~140 keys) on the UI
     * thread, and backgrounding ran two of them back to back.
     */
    public void requestFocusPause() {
        focusPausePending = true;
    }

    /** Focus is back: drop a pause request the loop has not consumed yet. */
    public void clearFocusPause() {
        focusPausePending = false;
    }

    /** Loop thread only: apply a pending focus-loss pause. */
    private void applyFocusPause() {
        focusPausePending = false;
        releaseControls();
        if (screen == S_PLAY) {
            paused = true;
            uiBtnCount = 0;
        }
        updateScreenPolicy();
    }

    /** System interruptions pause explicitly; resuming requires a deliberate tap. */
    public synchronized void suspend() {
        focusPausePending = false;
        flushCustomArenaSave();
        // onPause is the last reliable lifecycle boundary before process death;
        // flush routine apply() writes and all in-memory match progress here.
        // Unsaved editor changes are not a durability boundary: BACK/cancel
        // semantics still apply if Android later reclaims the process.
        cancelStickPlacement();
        profile.saveDurable();
        releaseControls();
        if (screen == S_PLAY) {
            paused = true;
            uiBtnCount = 0;
        }
        updateScreenPolicy();
    }

    /** Lock-free UI-thread check: true only when BACK should exit the Activity. */
    boolean canExitOnBack() {
        return screen == S_TITLE && !trophiesOpen;
    }

    public synchronized boolean backPressed() {
        if (screen == S_PLAY) {
            if (paused) {
                screen = S_TITLE;
                paused = false;
                restoreDailyBountyLobby();
            } else {
                paused = true;
            }
            uiBtnCount = 0;
            releaseControls();
            updateScreenPolicy();
            return true;
        }
        if (screen == S_TITLE && trophiesOpen) {
            trophiesOpen = false;
            uiBtnCount = 0;
            return true;
        }
        if (screen == S_SETTINGS && devCodeOpen) {
            devCodeOpen = false;
            uiBtnCount = 0;
            return true;
        }
        if (screen == S_SETTINGS && stickPlaceOpen) {
            // Back cancels the move: only SAVE keeps a new position.
            cancelStickPlacement();
            uiBtnCount = 0;
            return true;
        }
        if (screen == S_SETTINGS && feelOpen) {
            feelOpen = false;
            uiBtnCount = 0;
            return true;
        }
        if (screen == S_SETTINGS && diagOpen) {
            diagOpen = false;
            uiBtnCount = 0;
            return true;
        }
        if (screen != S_TITLE) {
            flushCustomArenaSave();
            restoreDailyBountyLobby();
            screen = S_TITLE;
            confirmReset = false;
            mapsFromLoadout = false;
            p1WeaponsOpen = false;
            p2WeaponsOpen = false;
            mapEditorOpen = false;
            trophiesOpen = false;
            devCodeOpen = false;
            diagOpen = false;
            feelOpen = false;
            stickPlaceOpen = false;
            stickPlacePointer = -1;
            // Back is a screen transition too: do not leave the old menu's
            // buttons tappable until the next draw rebuilds the title hitboxes.
            uiBtnCount = 0;
            releaseControls();
            updateScreenPolicy();
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------- loop

    public synchronized void tick(float dt) {
        if (dt <= 0f) {
            return;
        }
        dt = Math.min(dt, 0.05f);
        if (focusPausePending) {
            applyFocusPause();
        }
        if (customMapSavePending) {
            customMapSaveDelay -= dt;
            if (customMapSaveDelay <= 0f) {
                flushCustomArenaSave();
            }
        }
        updateScreenPolicy();
        time += dt;
        fx.update(dt);
        if (screen != S_PLAY || !paused) {
            feel.update(dt);
            for (int i = 0; i < activeFighterCount; i++) fighters[i].updateFeelEcho(dt);
        }
        for (int i = 0; i < SFX_CLASSES; i++) {
            sfxGateT[i] = Math.max(0f, sfxGateT[i] - dt);
        }
        for (int i = 0; i < SoundFx.COUNT; i++) {
            if (sfxIdGateT[i] > 0f) {
                sfxIdGateT[i] = Math.max(0f, sfxIdGateT[i] - dt);
            }
        }
        feelStepT = Math.max(0f, feelStepT - dt);
        syncMusicState(false);
        if (screen == S_PLAY && !paused) {
            feel.setHealthPct(fighters[0].health / Math.max(1f, fighters[0].maxHealth));
            stepFeel(dt);
        }
        if (shake > 0) {
            shake = Math.max(0, shake - dt * 26f);
        }

        if (screen == S_TITLE) {
            titleIdle(dt);
            return;
        }
        if (screen == S_PLAY) {
            if (paused) {
                return;
            }
            stepMatch(dt);
        }
    }

    /**
     * Per-tick cosmetic drivers: weapon-material whoosh from REAL tip speed,
     * announcer escalation, and high-heat footstep sparks. Nothing here writes
     * a gameplay field - only feel state and pooled particles.
     */
    private void stepFeel(float dt) {
        int rivalWeapon = fighters[1].weapon;
        int key = mode == M_QUICK && fighters[1].cpu
                ? profile.difficulty * Weapons.COUNT + rivalWeapon : -1;
        if (feel.rivalKey != key) {
            feel.rivalKey = key;
            feel.rivalWins = key < 0 ? 0 : profile.rivalWins(rivalWeapon, profile.difficulty);
            feel.rivalLosses = key < 0 ? 0 : profile.rivalLosses(rivalWeapon, profile.difficulty);
        }
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (f == null || f.dead || !feel.realism || f.weaponReach() <= 0f) continue;
            float rate = feel.pollWhoosh(i, f.feelRig.tipSpeed, f.weaponReach());
            if (rate > 0f) {
                sfxPitchedAt(SFX_WHOOSH, SoundFx.whooshSoundFor(f.weapon), 0.20f, rate, f.x);
            }
        }
        if (feel.heat > 62f && feelStepT <= 0f && fighters[0].onGround
                && Math.abs(fighters[0].vx) > 190f && !fighters[0].dead) {
            feelStepT = 0.13f;
            fx.sparks(fighters[0].x, fighters[0].y + Fighter.FEET - 2f,
                    0xFFFFB347, feel.reduceEffects ? 1 : 3, 95f);
            sfxFoleyAt(SoundFx.STEP, fighters[0].x, 0.24f, 1.16f);
        }
        // F4: crisp musical combo chimes at 3/6/9+; reserve TTS voice for 6+ streaks.
        if (p1Combo >= 3 && p1Combo > lastAnnouncedCombo && p1Combo % 3 == 0) {
            float chimeRate = p1Combo >= 9 ? 1.24f : (p1Combo >= 6 ? 1.12f : 1.0f);
            sfxCue(SoundFx.PICKUP, 0.42f, chimeRate);
            if (profile.voice && p1Combo >= 6) {
                String line = p1Combo >= 9 ? "Unstoppable!" : "Keep going!";
                host.announce(line, 1f + Math.min(0.25f, feel.announcerLevel * 0.25f),
                        Profile.validAudioVolume(profile.voiceVolume));
            }
        }
        lastAnnouncedCombo = p1Combo;
    }

    /** True only while responsive combat benefits from the full render cadence. */
    synchronized boolean wantsHighFrameRate() {
        return screen == S_PLAY && !paused;
    }

    /** Menus stay real-time; only an unpaused match uses the chosen pace. */
    synchronized int loopPacePercent() {
        return screen == S_PLAY && !paused
                ? Profile.PACE_PERCENT[Profile.validPace(profile.matchPace)] : 100;
    }

    /** Mirrors persisted preferences into the pure-Java feel engine. */
    private void syncFeelSettings() {
        feel.realism = profile.feelRealism;
        feel.readAttacks = profile.feelReadAttacks;
        feel.reduceEffects = profile.feelReduceEffects;
        syncParticleBudget();
    }

    private void syncParticleBudget() {
        int qualityBudget = leanFeel() ? 96 : (lowDetail() ? 192 : 384);
        fx.setBudget(feel.reduceEffects ? Math.min(96, qualityBudget) : qualityBudget);
    }

    private void updateScreenPolicy() {
        boolean shouldKeepAwake = screen == S_PLAY && !paused;
        if (shouldKeepAwake != keepScreenAwake) {
            keepScreenAwake = shouldKeepAwake;
            host.setBright(shouldKeepAwake);
        }
    }

    private void titleIdle(float dt) {
        pickups.clear();
        shots.clear();
    }

    private boolean isFootball() {
        return mode == M_FOOTBALL_CPU || mode == M_FOOTBALL_LOCAL;
    }

    private boolean isDuel() {
        return mode == M_QUICK || mode == M_LOCAL || mode == M_PARTY
                || mode == M_KOOUT || mode == M_CROWN || mode == M_BOMBTAG
                || mode == M_GUNGAME;
    }

    private Fighter nearestEnemy(Fighter me) {
        Fighter best = null;
        float bestD2 = Float.MAX_VALUE;
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter o = fighters[i];
            if (o == me || o.dead || o.team == me.team) continue;
            float dx = o.x - me.x;
            float dy = o.y - me.y;
            float d2 = dx * dx + dy * dy;
            if (d2 < bestD2) {
                bestD2 = d2;
                best = o;
            }
        }
        if (best != null) {
            return best;
        }
        return fighters[me.id == 0 ? 1 : 0];
    }

    private boolean isLocal() {
        return mode == M_LOCAL || mode == M_FOOTBALL_LOCAL
                || (mode == M_KOOUT && kooutHumans == 2)
                || (mode == M_CROWN && crownHumans == 2)
                || (mode == M_BOMBTAG && bombTagHumans == 2)
                || (mode == M_GUNGAME && gunGameHumans == 2);
    }

    /**
     * Configuration B is intentionally a 1P combat scheme. Football and every
     * same-device multiplayer mode use Config A joystick controls instead.
     */
    private boolean isSinglePlayerCombat() {
        return !isLocal() && !isFootball() && !(mode == M_PARTY && partyHumans >= 2);
    }

    private boolean configBActive() {
        return profile.controlConfig == Profile.CTRL_CONFIG_B && isSinglePlayerCombat();
    }

    /** Lobby/settings equivalent of {@link #configBActive()} for the pending mode. */
    private boolean pendingModeUsesConfigB() {
        if (profile.controlConfig != Profile.CTRL_CONFIG_B) {
            return false;
        }
        if (pendingMode == M_LOCAL || pendingMode == M_FOOTBALL_CPU
                || pendingMode == M_FOOTBALL_LOCAL) {
            return false;
        }
        if (pendingMode == M_PARTY && partyHumans >= 2) {
            return false;
        }
        if ((pendingMode == M_KOOUT && kooutHumans == 2)
                || (pendingMode == M_CROWN && crownHumans == 2)
                || (pendingMode == M_BOMBTAG && bombTagHumans == 2)
                || (pendingMode == M_GUNGAME && gunGameHumans == 2)) {
            return false;
        }
        return true;
    }

    /** True when the lobby should warn that Config B is not available. */
    private boolean pendingModeUsesJoystickOnly() {
        return pendingMode == M_LOCAL || pendingMode == M_FOOTBALL_CPU
                || pendingMode == M_FOOTBALL_LOCAL
                || (pendingMode == M_PARTY && partyHumans >= 2)
                || (pendingMode == M_KOOUT && kooutHumans == 2)
                || (pendingMode == M_CROWN && crownHumans == 2)
                || (pendingMode == M_BOMBTAG && bombTagHumans == 2)
                || (pendingMode == M_GUNGAME && gunGameHumans == 2);
    }

    /** Arms the once-per-round breaker at a genuine round/wave/match boundary. */
    private void grantRoundBursts() {
        for (int i = 0; i < activeFighterCount; i++) {
            fighters[i].grantBurst();
        }
    }

    /** Appends "M:SS" without building a String. */
    private void appendClock(TextBuf b, float secs) {
        if (isFootball() && secs <= 0f) {
            b.append('0').append(':').append('0').append('0');
            return;
        }
        int total = (int) Math.ceil(Math.max(0f, secs));
        b.append(total / 60).append(':').appendPadded2(total % 60);
    }

    /** Appends the live magazine/reload suffix without building a String. */
    private void appendAmmoLabel(TextBuf b, Fighter f) {
        if (f.ammo < 0) {
            return;
        }
        if (f.reloadT > 0f) {
            b.append("  reload");
        } else {
            b.append("  ").append(f.ammo);
        }
    }

    private int opponentColor() {
        if (isLocal() || (mode == M_PARTY && partyHumans >= 2)) {
            return localOpponentColor();
        }
        return profile.skinColor == CPU_COLOR ? 0xFFFF6B8A : CPU_COLOR;
    }

    private int localOpponentColor() {
        int c = profile.p2SkinColor;
        if (c == profile.skinColor) {
            return c == CPU_COLOR ? 0xFFFF6B8A : CPU_COLOR;
        }
        return c;
    }

    private static int nextSkinColor(int current) {
        for (int i = 0; i < SKINS.length; i++) {
            if (SKINS[i] == current) {
                return SKINS[(i + 1) % SKINS.length];
            }
        }
        return SKINS[0];
    }

    private int rndOwnedWeapon() {
        int count = 0;
        for (int i = 0; i < Weapons.COUNT; i++) {
            if (profile.unlocked(i)) {
                count++;
            }
        }
        if (count <= 0) {
            return Weapons.FIST;
        }
        int pick = rnd.nextInt(count);
        for (int i = 0; i < Weapons.COUNT; i++) {
            if (profile.unlocked(i)) {
                if (pick == 0) {
                    return i;
                }
                pick--;
            }
        }
        return profile.starter;
    }

    private int resolveP1Weapon() {
        return p1RandomWeapon ? rndOwnedWeapon() : profile.starter;
    }

    private int resolveP2Weapon() {
        if (p2WeaponChoice >= 0 && p2WeaponChoice < Weapons.COUNT) {
            return p2WeaponChoice;
        }
        return rndWeapon();
    }

    private static String skinName(int color) {
        switch (color) {
            case PLAYER_COLOR: return "GREEN";
            case CPU_COLOR: return "YELLOW";
            case 0xFFF2F2F2: return "WHITE";
            case 0xFF2A2A32: return "SLATE";
            case 0xFFFF6B8A: return "CORAL";
            case 0xFF4D9BFF: return "BLUE";
            case 0xFFD9A0FF: return "VIOLET";
            case 0xFF51E5FF: return "CYAN";
            default: return "FIGHTER";
        }
    }

    private static int hudLabelColor(int color) {
        return color == 0xFF2A2A32 ? 0xFFB8C0D0 : color;
    }

    private void startDailyBountyMatch() {
        long day = currentEpochDay();
        int bountyMap = (int) (((day * 7L + 32L) % Maps.ALL.length + Maps.ALL.length) % Maps.ALL.length);
        int bountyMod = 1 + (int) (((day * 5L + 1L) % (MODIFIER_COUNT - 1) + (MODIFIER_COUNT - 1)) % (MODIFIER_COUNT - 1));
        int bountyFoeWep = 1 + (int) (((day * 13L + 9L) % (Weapons.COUNT - 1) + (Weapons.COUNT - 1)) % (Weapons.COUNT - 1));
        restoreDailyBountyLobby();
        dailyBountyLobbySnapshot = new DailyBountyLobbySnapshot(this);
        trophiesOpen = false;
        useCustomArena = false;
        arenaRandom = false;
        battleModifier = bountyMod;
        p2WeaponChoice = bountyFoeWep;
        resetMatch(M_QUICK, bountyMap, true);
        dailyBountyActive = true;
        lastMatchWasDailyBounty = true;
        fighters[1].name = "BOUNTY";
        announce("Daily Bounty");
    }

    /** Restores normal lobby choices after a bounty is abandoned or completed. */
    private void restoreDailyBountyLobby() {
        DailyBountyLobbySnapshot snapshot = dailyBountyLobbySnapshot;
        if (snapshot != null) {
            arenaIndex = snapshot.arenaIndex;
            battleModifier = snapshot.battleModifier;
            p2WeaponChoice = snapshot.p2WeaponChoice;
            arenaRandom = snapshot.arenaRandom;
            useCustomArena = snapshot.useCustomArena;
            dailyBountyLobbySnapshot = null;
        }
        dailyBountyActive = false;
    }

    private void resetMatch(int newMode, int map, boolean startNow) {
        dailyBountyActive = false;
        lastMatchWasDailyBounty = false;
        releaseControls();
        feel.resetMatch();
        syncFeelSettings();
        for (int i = 0; i < SFX_CLASSES; i++) sfxGateT[i] = 0f;
        for (int i = 0; i < SoundFx.COUNT; i++) sfxIdGateT[i] = 0f;
        feelStepT = 0f;
        lastAnnouncedCombo = 0;
        mapsFromLoadout = false;
        p1WeaponsOpen = false;
        p2WeaponsOpen = false;
        mode = newMode;
        layoutControls();
        matchDamageDealt = 0f;
        matchDamageTaken = 0f;
        roundDamageTaken = 0f;
        matchHitsLanded = 0;
        matchShieldsBroken = 0;
        p1Combo = 0;
        matchMaxCombo = 0;
        p1ComboTimer = 0f;
        newRecordBanner = false;
        arenaIndex = Math.max(0, Math.min(Maps.ALL.length - 1, map));
        arena = isFootball() ? Maps.FOOTBALL
                : (useCustomArena && !arenaRandom ? customArena : Maps.ALL[arenaIndex]);
        stageMotionTime = 0f;
        arena.resetMotion();
        activeFighterCount = newMode == M_PARTY ? (partyRule == 2 ? 3 : 4) : 2;
        for (int i = 0; i < 4; i++) {
            partyCrowns[i] = 0;
        }
        float ax = Maps.safeSpawnX(arena, arena.spawnAx, arena.spawnAy + Fighter.FEET);
        float bx = Maps.safeSpawnX(arena, arena.spawnBx, arena.spawnBy + Fighter.FEET);
        fighters[0].reset(ax, arena.spawnAy);
        fighters[1].reset(bx, arena.spawnBy);
        fighters[0].faceDirection(1);
        fighters[1].faceDirection(-1);
        fighters[0].maxHealth = 100;
        fighters[0].health = 100;
        fighters[1].maxHealth = 100;
        fighters[1].health = 100;
        fighters[0].cpu = false;
        fighters[1].cpu = !(isLocal() || (newMode == M_PARTY && partyHumans >= 2));
        fighters[1].name = !fighters[1].cpu ? "P2" : "CPU";
        fighters[0].name = "P1";
        fighters[0].team = 0;
        fighters[1].team = 1;
        fighters[0].color = profile.skinColor;
        fighters[0].hair = profile.hairStyle;
        fighters[0].backGear = profile.backGear;
        fighters[0].character = CharacterMotion.valid(profile.character);
        fighters[1].color = opponentColor();
        fighters[1].accent = 0xFFFF4D6D;
        fighters[0].accent = 0xFF4D9BFF;
        fighters[0].giveWeapon(resolveP1Weapon());
        if (newMode == M_BOSS) {
            spawnBoss(0);
        } else {
            int p2Wep = resolveP2Weapon();
            fighters[1].giveWeapon(p2Wep);
            if (!fighters[1].cpu) {
                fighters[1].hair = profile.p2HairStyle;
                fighters[1].backGear = profile.p2BackGear;
                fighters[1].character = CharacterMotion.valid(profile.p2Character);
            } else {
                fighters[1].hair = cpuArchetypeHair(p2Wep, arenaIndex);
                fighters[1].backGear = cpuArchetypeBackGear(p2Wep, arenaIndex);
                fighters[1].character = cpuCharacter(p2Wep, arenaIndex);
                fighters[1].accent = cpuArchetypeAccent(p2Wep);
            }
        }
        if (newMode == M_PARTY) {
            setupPartyExtraFighters();
        } else {
            fighters[2].dead = true;
            fighters[3].dead = true;
        }
        if (newMode == M_SURVIVAL) {
            // same formula spawnWave() uses, so wave 1 is not the hardest wave
            float hpm = 70f + 18f;
            fighters[1].maxHealth = hpm;
            fighters[1].health = hpm;
        }
        if (isFootball()) {
            fighters[0].giveWeapon(Weapons.FIST);
            fighters[1].giveWeapon(Weapons.FIST);
            if (!isLocal()) {
                fighters[1].hair = 3; // Street/pitch cap for Football CPU
                fighters[1].accent = 0xFFFF4D6D;
            }
            fighters[0].faceDirection(1);
            fighters[1].faceDirection(-1);
            football.reset();
        }
        currentGravScale = 1f;
        randomGravTimer = 4.5f;
        if (!isFootball() && mode != M_GUNGAME && battleModifier == MOD_MIRROR) {
            if (newMode == M_BOSS) {
                fighters[0].giveWeapon(fighters[1].weapon);
            } else {
                int mirrorWep = rndWeapon();
                for (int i = 0; i < activeFighterCount; i++) {
                    fighters[i].giveWeapon(mirrorWep);
                }
            }
        }
        resetGunGameState();
        refreshP1MasteryRank();
        applyBattleModifiers();
        mysterySwapTimer = battleModifier == MOD_MIRROR ? 10.0f : 9.0f;
        cpu.reset();
        cpu2.reset();
        cpu3.reset();
        shots.clear();
        pickups.clear();
        for (int i = 0; i < 4; i++) downPrev[i] = false;
        fx.clear();
        roundWinsA = 0;
        roundWinsB = 0;
        roundDraw = false;
        roundTimedOut = false;
        drawn = false;
        matchClock = FOOTBALL_SECONDS;
        roundClock = newMode == M_GUNGAME ? GUNGAME_SECONDS : ROUND_SECONDS;
        roundNumber = 1;
        wave = 1;
        bossIndex = 0;
        bossesDefeated = 0;
        spawnTimer = 2.5f;
        orbSpawnTimer = 8.5f;
        spawnArenaProps();
        resetCrownState();
        resetBombTagState();
        phase = PH_INTRO;
        // 3.4s so the overlay really counts 3 - 2 - 1; with 2.6s the "3" was
        // never visible and the announcer started at "Two"
        phaseT = 3.4f;
        lastCount = -1;
        countAnnounced = false;
        paused = false;
        resultDelay = 0;
        hitStop = 0f;
        cameraReady = false;
        zoomHold = 0f;
        updateCamera(0f);
        layoutControls();
        grantRoundBursts();
        if (startNow) {
            screen = S_PLAY;
            announce("Ready");
        }
        updateScreenPolicy();
    }

    private int rndWeapon() {
        // The CPU used to start unarmed 45% of the time (measured 131/300
        // matches). Drops are its only way to re-arm, and it managed that in
        // just 58% of those fights - 42% ended with the opponent still holding
        // nothing, which also meant the whole weapon roster never appeared.
        // Unarmed starts are now a rarity rather than half the game.
        if (rnd.nextFloat() < 0.10f) {
            return Weapons.FIST;
        }
        return 1 + rnd.nextInt(Weapons.COUNT - 1);
    }

    private void setupPartyExtraFighters() {
        boolean teamMode = (partyRule == 1);
        float cX = Maps.safeSpawnX(arena, arena.spawnAx - 115f, arena.spawnAy + Fighter.FEET);
        float dX = Maps.safeSpawnX(arena, arena.spawnBx + 115f, arena.spawnBy + Fighter.FEET);
        if (Math.abs(cX - fighters[0].x) < 42f) {
            cX = Maps.safeSpawnX(arena, arena.spawnAx + 95f, arena.spawnAy + Fighter.FEET);
        }
        if (Math.abs(dX - fighters[1].x) < 42f) {
            dX = Maps.safeSpawnX(arena, arena.spawnBx - 95f, arena.spawnBy + Fighter.FEET);
        }
        Fighter f2 = fighters[2];
        f2.reset(cX, arena.spawnAy);
        f2.maxHealth = 100f;
        f2.health = 100f;
        f2.cpu = partyHumans < 3;
        f2.team = teamMode ? 0 : 2;
        f2.name = !f2.cpu ? "P3" : (teamMode ? "ALLY" : "CPU3");
        f2.color = PARTY_COLOR_3;
        f2.accent = teamMode ? 0xFF4D9BFF : 0xFF51E5FF;
        int w2 = !f2.cpu ? resolveP1Weapon() : rndWeapon();
        f2.giveWeapon(w2);
        f2.hair = cpuArchetypeHair(w2, arenaIndex + 2);
        f2.backGear = !f2.cpu ? profile.backGear : cpuArchetypeBackGear(w2, arenaIndex + 2);
        f2.character = !f2.cpu ? CharacterMotion.valid(profile.character) : cpuCharacter(w2, arenaIndex + 2);
        f2.faceDirection(1);

        Fighter f3 = fighters[3];
        if (activeFighterCount >= 4) {
            f3.reset(dX, arena.spawnBy);
            f3.maxHealth = 100f;
            f3.health = 100f;
            f3.cpu = partyHumans < 4;
            f3.team = teamMode ? 1 : 3;
            f3.name = !f3.cpu ? "P4" : "CPU4";
            f3.color = PARTY_COLOR_4;
            f3.accent = 0xFFFF4D6D;
            int w3 = !f3.cpu ? resolveP2Weapon() : rndWeapon();
            f3.giveWeapon(w3);
            f3.hair = cpuArchetypeHair(w3, arenaIndex + 5);
            f3.backGear = !f3.cpu ? profile.p2BackGear : cpuArchetypeBackGear(w3, arenaIndex + 5);
            f3.character = !f3.cpu ? CharacterMotion.valid(profile.p2Character) : cpuCharacter(w3, arenaIndex + 5);
            f3.faceDirection(-1);
        } else {
            f3.dead = true;
        }
    }

    private void applyBattleModifiers() {
        boolean active = !isFootball();
        float reach = active && battleModifier == MOD_GIANT_GEAR ? 1.55f : 1f;
        float speed = active && battleModifier == MOD_TURBO ? 1.38f : 1f;
        float jump = active && battleModifier == MOD_SUPER_JUMP ? 1.32f : 1f;
        float dmgIn = active && battleModifier == MOD_RADIOACTIVE ? 1.20f : 1f;
        float grav = active && battleModifier == MOD_RANDOM_GRAV ? currentGravScale : 1f;
        for (int i = 0; i < activeFighterCount; i++) {
            fighters[i].reachScale = reach;
            fighters[i].speedScale = speed;
            fighters[i].jumpScale = jump;
            fighters[i].damageScale = dmgIn;
            fighters[i].gravityScale = grav;
            fighters[i].kooutMode = (mode == M_KOOUT);
            fighters[i].hideHealthBar = active && battleModifier == MOD_NO_HP_BAR;
        }
        // IMPOSSIBLE (difficulty 4): Overlord CPU gets apex speed & damage armor.
        // Poise armor is handled separately in Fighter.damage() (decoupled).
        if (!isLocal() && profile.difficulty == 4) {
            for (int i = 1; i < activeFighterCount; i++) {
                if (fighters[i].cpu && fighters[i].team != fighters[0].team) {
                    fighters[i].speedScale *= 1.18f;
                    if (active) {
                        fighters[i].damageScale *= 0.52f;
                    }
                }
            }
        }
    }

    /** Deterministic presentation choice: never consumes the gameplay RNG. */
    private static int cpuCharacter(int weapon, int salt) {
        if (weapon == Weapons.KUNAI || weapon == Weapons.BLINK_DAGGER
                || weapon == Weapons.DUAL_SABERS) return CharacterMotion.NINJA;
        return 1 + Math.floorMod(weapon * 11 + salt * 7, CharacterMotion.COUNT - 1);
    }

    private static int cpuArchetypeHair(int weapon, int salt) {
        switch (weapon) {
            case Weapons.SWORD:
            case Weapons.KATANA:
            case Weapons.BOW:
                return 4; // Ronin Kasa
            case Weapons.KUNAI:
            case Weapons.DUAL_SABERS:
            case Weapons.BLINK_DAGGER:
                return 2; // Shinobi Headband
            case Weapons.SPEAR:
            case Weapons.HAMMER:
            case Weapons.SCYTHE:
                return 5; // Knight Helm
            case Weapons.PISTOL:
            case Weapons.ENERGY_BLADE:
                return 6; // Cyber Visor
            case Weapons.WAND:
            case Weapons.ICE_STAFF:
                return 7; // Royal Crown
            case Weapons.BOMB:
            case Weapons.BOOMERANG:
            case Weapons.CHAIN_HOOK:
                return 3; // Street Cap
            case Weapons.GAUNTLETS:
                return 1; // Swept Martial Spikes
            default:
                return (salt & 1) == 0 ? 1 : 3; // Swept Spiky or Cap
        }
    }

    private static int cpuArchetypeAccent(int weapon) {
        switch (weapon) {
            case Weapons.ENERGY_BLADE:
            case Weapons.PISTOL:
            case Weapons.BLINK_DAGGER:
            case Weapons.ICE_STAFF:
                return 0xFF39ECFF;
            case Weapons.WAND:
            case Weapons.DUAL_SABERS:
            case Weapons.SCYTHE:
                return 0xFFC77DFF;
            case Weapons.HAMMER:
            case Weapons.BOMB:
            case Weapons.GAUNTLETS:
                return 0xFFFF8C42;
            case Weapons.CHAIN_HOOK:
                return 0xFF7AE582;
            default:
                return 0xFFFF4D6D;
        }
    }

    private static int cpuArchetypeBackGear(int weapon, int salt) {
        switch (weapon) {
            case Weapons.KATANA:
            case Weapons.DUAL_SABERS:
            case Weapons.NUNCHUCKS:
                return 5; // Crossed Katana Scabbards
            case Weapons.HOVER_BOOTS:
            case Weapons.LASER_GUN:
            case Weapons.PORTAL_GUN:
            case Weapons.SNIPER:
                return 4; // Cyber Jetpack
            case Weapons.SCYTHE:
            case Weapons.FLAIL:
            case Weapons.CHAINSAW:
                return 3; // Demon Wings
            case Weapons.UMBRELLA:
            case Weapons.BOW:
                return 2; // Angel Wings
            case Weapons.TRIDENT:
            case Weapons.SCEPTER:
            case Weapons.WAND:
                return 6; // Raijin Ring
            case Weapons.TITAN_GAUNTLET:
            case Weapons.ENERGY_BLADE:
                return 1; // Royal Cape
            default:
                return (salt & 1) == 0 ? 0 : 1;
        }
    }

    private void spawnBoss(int index) {
        int idx = Math.max(0, Math.min(BOSS_NAMES.length - 1, index));
        bossIndex = idx;
        Fighter boss = fighters[1];
        float bx = Maps.safeSpawnX(arena, arena.spawnBx, arena.spawnBy + Fighter.FEET);
        boss.reset(bx, arena.spawnBy);
        grantRoundBursts();
        boss.faceDirection(bx >= fighters[0].x ? -1 : 1);
        boss.maxHealth = BOSS_HEALTH[idx] + profile.difficulty * 12f;
        boss.health = boss.maxHealth;
        boss.color = BOSS_COLORS[idx];
        boss.accent = idx == 0 ? 0xFFFF6B4A
                : (idx == 4 ? 0xFFFFCF48 : BOSS_COLORS[idx]);
        boss.hair = BOSS_HAIRS[idx];
        boss.backGear = BOSS_BACK_GEAR[idx];
        boss.character = idx == 2 ? CharacterMotion.NINJA : CharacterMotion.TRAINED;
        boss.name = BOSS_NAMES[idx];
        boss.cpu = true;
        boss.giveWeapon(BOSS_WEAPONS[idx]);
        if (battleModifier == MOD_MIRROR) {
            fighters[0].giveWeapon(boss.weapon);
            refreshP1MasteryRank();
        }
        boss.faceDirection(bx >= fighters[0].x ? -1 : 1);
        applyBattleModifiers();
        cpu.reset();
    }

    private void refreshP1MasteryRank() {
        fighters[0].masteryRank = profile.masteryRank(fighters[0].weapon);
    }

    private void spawnNextBoss() {
        spawnBoss(bossesDefeated);
        Fighter player = fighters[0];
        player.health = Math.min(player.maxHealth, player.health + 28f);
        player.shield = player.maxShield;
        player.abilityT = Math.min(player.abilityT, 0.7f);
        phase = PH_FIGHT;
        spawnTimer = 3f;
        shake = 8f;
    }

    // ------------------------------------------------------------------ match

    private void stepMatch(float dt) {
        spawnRagdolls();
        // Match clocks use the same selected simulation pace as combat, even
        // during hit-stop. NORMAL tracks elapsed time; SLOW/SLOWER deliberately
        // stretch both the action and its clocks equally in real-world seconds.
        if (phase == PH_FIGHT) {
            if (isFootball()) {
                matchClock = Math.max(0f, matchClock - dt);
            } else if (isDuel()) {
                roundClock = Math.max(0f, roundClock - dt);
            }
        }
        if (hitStop > 0) {
            hitStop -= dt;
            return;
        }

        updateRagdolls(dt);
        phaseT -= dt;

        switch (phase) {
            case PH_INTRO:
                stepIntro();
                for (int i = 0; i < activeFighterCount; i++) {
                    Fighter f = fighters[i];
                    f.update(dt, arena, isFootball() || profile.gravity,
                            !isFootball() && profile.energyShield, false);
                }
                break;
            case PH_FIGHT:
                stepFight(dt);
                break;
            case PH_ROUND_END:
                updateWorldFx(dt);
                if (phaseT <= 0) {
                    nextRound();
                }
                break;
            case PH_SURVIVAL_BREAK:
                updateWorldFx(dt);
                if (phaseT <= 0) {
                    spawnWave();
                }
                break;
            case PH_BOSS_BREAK:
                updateWorldFx(dt);
                if (phaseT <= 0) {
                    spawnNextBoss();
                }
                break;
            case PH_MATCH_END:
                updateWorldFx(dt);
                if (phaseT <= 0 && screen != S_RESULT) {
                    finishMatch();
                }
                break;
            default:
                break;
        }
        updateCamera(dt);
    }

    private void stepIntro() {
        int count = (int) Math.ceil(phaseT - 0.6f);
        if (count > 0 && count != lastCount) {
            lastCount = count;
            float countRate = count == 3 ? 0.92f : (count == 2 ? 1.00f : 1.08f);
            sfxPitchedAt(SFX_CUE, SoundFx.COUNTDOWN, 0.78f, countRate, Float.NaN);
            if (profile.voice) {
                announce(count == 3 ? "Three" : count == 2 ? "Two" : "One");
            }
        }
        if (phaseT <= 0.6f && !countAnnounced) {
            countAnnounced = true;
            phase = PH_FIGHT;
            shake = 5f;
            sfx(SoundFx.GO);
            host.duckMusic(0.32f, 0.35f);
            if (profile.voice) {
                announce("Fight!");
            }
            vibrate(30);
        }
    }

    private void stepFight(float dt) {
        if (isFootball()) {
            stepFootball(dt);
            return;
        }
        if (p1ComboTimer > 0f) {
            p1ComboTimer = Math.max(0f, p1ComboTimer - dt);
            if (p1ComboTimer <= 0f) {
                if (p1Combo >= 2) {
                    feel.onComboBreak(p1Combo);
                    sfxCue(SoundFx.CLICK, 0.30f, 0.72f);
                }
                p1Combo = 0;
            }
        }
        // Rounds are K.O.-based, so a round clock only matters when neither
        // fighter can finish the other. Without it a local duel in which both
        // players simply avoid each other never ended (measured: still running
        // after 300 s). Time-out awards the round on remaining health. The
        // clock itself is decremented in stepMatch so hit-stop cannot stall it.
        if (isDuel() && roundClock <= 0f) {
            onRoundTimeout();
            return;
        }
        spawnTimer -= dt;
        if (spawnTimer <= 0 && pickups.size() < 3 && mode != M_SURVIVAL && mode != M_GUNGAME) {
            spawnTimer = 5.5f + rnd.nextFloat() * 3f;
            spawnPickup();
        }
        if ((battleModifier == MOD_MYSTERY_SWAP || battleModifier == MOD_MIRROR)
                && mode != M_GUNGAME && phase == PH_FIGHT) {
            mysterySwapTimer -= dt;
            if (mysterySwapTimer <= 0f) {
                boolean mirror = battleModifier == MOD_MIRROR;
                mysterySwapTimer = mirror ? 10.0f : 9.0f;
                int limit = mode == M_BOSS ? 1 : activeFighterCount;
                int sharedWep = mirror
                        ? (mode == M_BOSS ? fighters[1].weapon : rndWeapon())
                        : Weapons.FIST;
                if (mirror && mode != M_BOSS && sharedWep == fighters[0].weapon) {
                    sharedWep = (sharedWep + 1) % Weapons.COUNT;
                }
                for (int i = 0; i < limit; i++) {
                    Fighter sf = fighters[i];
                    if (!sf.dead) {
                        int nw = mirror ? sharedWep : rndWeapon();
                        if (!mirror && nw == sf.weapon) {
                            nw = (nw + 1) % Weapons.COUNT;
                        }
                        sf.giveWeapon(nw);
                        if (i == 0) {
                            refreshP1MasteryRank();
                        }
                        fx.ring(sf.x, sf.y - 6f, Weapons.color(nw), 28f, 0.35f);
                        fx.floatText(sf.x, sf.y - 54f,
                                (mirror ? "MIRROR: " : "") + Weapons.name(nw), 0xFFFFD166);
                    }
                }
                sfx(SoundFx.PICKUP);
            }
        }
        stageMotionTime += dt;
        arena.stepMotion(stageMotionTime);
        if (battleModifier == MOD_RANDOM_GRAV && phase == PH_FIGHT) {
            randomGravTimer -= dt;
            if (randomGravTimer <= 0f) {
                randomGravTimer = 4.5f;
                int roll = rnd.nextInt(3);
                currentGravScale = roll == 0 ? 0.42f : (roll == 1 ? 1.52f : 1.0f);
                String gTag = roll == 0 ? "MOON GRAVITY!" : (roll == 1 ? "HEAVY GRAVITY!" : "NORMAL GRAVITY");
                for (int i = 0; i < activeFighterCount; i++) {
                    fighters[i].gravityScale = currentGravScale;
                }
                fx.floatText(fighters[0].x, fighters[0].y - 56f, gTag, 0xFFB388FF);
            }
        }

        readControls(dt);

        // CPU burst logic: AI uses breaker when trapped in combo or pressured up close
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (f.cpu && f.burstReady && f.hurtT > 0.05f && !f.dead && !f.down) {
                Fighter threat = nearestEnemy(f);
                boolean enemyClose = threat != null && !threat.dead
                        && Math.hypot(threat.x - f.x, threat.y - f.y) <= 220f;
                if (!enemyClose && f.comboHitsTaken < 2) {
                    continue;
                }
                // Higher chance when low health or high combo count
                float burstChance = 0.025f;
                if (f.comboHitsTaken >= 2) burstChance += 0.04f;
                if (f.health < f.maxHealth * 0.45f) burstChance += 0.03f;
                if (profile.difficulty >= 3) burstChance *= 1.7f;
                if (rnd.nextFloat() < burstChance) {
                    tryBurstEscape(f);
                }
            }
        }

        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (battleModifier == MOD_TURBO && f.abilityT > 0f) {
                f.abilityT = Math.max(0f, f.abilityT - dt * 0.35f);
            }
            if (battleModifier == MOD_RADIOACTIVE && !f.dead && f.health > 1f) {
                f.health = Math.max(1f, f.health - 2.5f * dt);
                if (rnd.nextFloat() < dt * 4.5f) {
                    fx.sparks(f.x, f.y - 4f, 0xFF7CFF4F, 1, 38f);
                }
            }
            if (i >= 1 && !isLocal() && f.cpu && f.team != fighters[0].team
                    && profile.difficulty == 4 && !f.dead) {
                if (f.abilityT > 0f) {
                    f.abilityT = Math.max(0f, f.abilityT - dt * 1.25f);
                }
                if (!f.shieldBroken && !f.shieldOn && f.shieldDelay <= 0f && f.shield < f.maxShield) {
                    f.shield = Math.min(f.maxShield, f.shield + 32f * dt);
                }
                if (rnd.nextFloat() < dt * 7f) {
                    fx.sparks(f.x, f.y - 8f, 0xFFFF2E63, 1, 55f);
                }
            }
            boolean wasGround = f.onGround;
            boolean wasReloading = f.reloadT > 0f;
            boolean wasShieldOn = f.shieldOn;
            f.landed = false;
            f.ledgeClimbed = false;
            float preVy = f.vy;
            f.update(dt, arena, profile.gravity, profile.energyShield);
            if (wasReloading && f.reloadT <= 0f && !f.dead) {
                sfxAt(SoundFx.RELOAD, f.x, 0.70f, 1.0f);
            }
            if (!wasShieldOn && f.shieldOn && !f.dead) {
                sfxFoleyAt(SoundFx.SHIELD, f.x, 0.28f, 1.32f);
            }
            if (f.queuedSkillT > 0f) {
                f.queuedSkillT = Math.max(0f, f.queuedSkillT - dt);
                if (f.dead || f.down) {
                    f.queuedSkillT = 0f;
                } else if (f.abilityT <= 0f && f.hurtT <= 0f
                        && f.mantleT <= 0f && f.spawnT <= 0f
                        && useAbility(f, f.queuedSkillDx, f.queuedSkillDy)) {
                    // Buffered input delivered as soon as the fighter could act.
                    f.queuedSkillT = 0f;
                    host.markDiagnostics("skill_buffered_fire");
                }
            }
            boolean padLaunched = updateJumpPads(f, wasGround);
            if (f.jumpedThisFrame && !padLaunched) {
                sfxAt(SoundFx.JUMP, f.x, wasGround ? 0.78f : 0.84f, wasGround ? 0.96f : 1.18f);
                fx.dust(f.x, f.y + Fighter.FEET, surfaceDustColor(f.groundStyle), 4, 20f);
            }
            updateStagePortals(f);
            updateStageBumpers(f);
            updateSkillPylons(f, dt);
            updateStageLasers(f);
            updateStageSaws(f);
            checkPerfectDodge(f);
            fireIfNeeded(f);
            if (f.ledgeClimbed) {
                sfxFoleyAt(SoundFx.RELOAD, f.x, 0.42f, 0.76f);
                fx.dust(f.x + f.facing * 12f, f.y + 4f, surfaceDustColor(f.groundStyle), 5, 28f);
                f.ledgeClimbed = false;
            }
            if (f.landed) {
                if (i == 0) feel.onLanding(preVy);
                int dustCount = preVy > 520f ? 9 : 5;
                float dustSpd = preVy > 520f ? 42f : 20f;
                fx.dust(f.x, f.y + Fighter.FEET, surfaceDustColor(f.groundStyle), dustCount, dustSpd);
                if (preVy > 440f) {
                    sfxFoleyAt(SoundFx.STEP, f.x, preVy > 620f ? 0.62f : 0.36f,
                            preVy > 620f ? 0.84f : 1.04f);
                }
                if (preVy > 620f) {
                    f.wobY += 2.2f;
                }
                f.landed = false;
            } else if (f.onGround && Math.abs(f.vx) > 205f
                    && ((f.vx * f.moveX) < -20f || f.impulseT > 0.04f)
                    && rnd.nextFloat() < dt * 18f) {
                fx.dust(f.x - (f.vx > 0 ? 8f : -8f), f.y + Fighter.FEET,
                        surfaceDustColor(f.groundStyle), 2, 24f);
            }
        }

        // fighter-vs-fighter soft push, blade clashes & melee hits across all active combatants
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter fi = fighters[i];
            for (int j = i + 1; j < activeFighterCount; j++) {
                Fighter fj = fighters[j];
                if (!fi.dead && !fj.dead) {
                    float dx = fj.x - fi.x;
                    float adx = Math.abs(dx);
                    if (fi.evadeT <= 0f && fj.evadeT <= 0f
                            && adx < Fighter.HALF_W * 2f && Math.abs(fj.y - fi.y) < 60f) {
                        float push = (Fighter.HALF_W * 2f - adx) * 0.5f;
                        float s = dx >= 0 ? 1f : -1f;
                        fi.x -= s * push;
                        fj.x += s * push;
                        fi.vx -= s * 40f;
                        fj.vx += s * 40f;
                    }
                    if (fi.team != fj.team) {
                        resolveBladeClash(fi, fj);
                        resolveMelee(fi, fj);
                        resolveMelee(fj, fi);
                    }
                }
            }
            checkBarrelMelee(fi);
        }
        updateShots(dt);
        updatePickups(dt);
        updateStageInteractives(dt);
        for (int i = 0; i < activeFighterCount; i++) {
            checkHazards(fighters[i], dt);
            checkBounds(fighters[i]);
        }

        Fighter a = fighters[0];
        Fighter b = fighters[1];
        if (mode == M_SURVIVAL) {
            if (a.dead && phase == PH_FIGHT) {
                endMatch(false);
            } else if (b.dead && phase == PH_FIGHT) {
                onEnemyDown();
            }
        } else if (mode == M_BOSS) {
            if (a.dead && phase == PH_FIGHT) {
                endMatch(false);
            } else if (b.dead && phase == PH_FIGHT) {
                onBossDown();
            }
        } else if (mode == M_PARTY) {
            if (phase == PH_FIGHT) {
                checkPartyRoundEnd();
            }
        } else if (mode == M_CROWN) {
            if (phase == PH_FIGHT) {
                updateCrownRush(dt);
            }
        } else if (mode == M_BOMBTAG) {
            if (phase == PH_FIGHT) {
                updateBombTag(dt);
            }
        } else if (mode == M_GUNGAME) {
            if (phase == PH_FIGHT) {
                updateGunGame(dt);
            }
        } else {
            if ((a.dead || b.dead) && phase == PH_FIGHT) {
                onRoundEnd(a.dead);
            }
        }
    }

    /** Football has ball contact, not weapon damage, ammo drops or K.O. victories. */
    private void stepFootball(float dt) {
        // Goals alone could not end a match: the ball only moves when someone
        // kicks it, so a defensive local game ran forever (measured: still
        // running after 300 s). A clock bounds the match; the score decides it.
        // Decremented in stepMatch, like the round clock.
        if (matchClock <= 0f) {
            endFootballOnTime();
            return;
        }
        applyStick(fighters[0], stickA, dt);
        Fighter b = fighters[1];
        if (isLocal()) {
            applyStick(b, stickB, dt);
        // 5-tier Football AI: predicts ball travel, defends right goal, and lobs shots left.
        } else {
            int lvl = Math.max(0, Math.min(4, profile.difficulty));
            float leadT = 0.045f * lvl;
            float predX = Math.max(60f, Math.min(Football.WIDTH - 60f,
                    football.x + football.vx * leadT));
            boolean ballBehind = football.x > b.x + 16f;
            float offset = ballBehind && lvl >= 2 ? 92f : 65f;
            float targetX = Math.min(Football.WIDTH - 32f, predX + offset);
            float dx = targetX - b.x;
            float pace = lvl == 4 ? 1.35f : (0.72f + 0.09f * lvl);
            float move = Math.max(-1f, Math.min(1f, (dx / 55f) * pace));
            boolean onScoringSide = b.x >= football.x - 14f;
            boolean near = Math.abs(football.x - b.x) < (145f + lvl * 14f) && onScoringSide;
            boolean jump = (near && football.y < b.y - 25f && b.onGround)
                    || (ballBehind && lvl >= 2 && Math.abs(football.x - b.x) < 58f
                    && football.y > b.y - 35f && b.onGround);
            float lobY = lvl >= 2 && Math.abs(fighters[0].x - b.x) < 220f ? -0.28f : -0.15f;
            b.input(move, -1f, lobY, jump, near, false);
            if (lvl == 4 && b.abilityT > 0f) {
                b.abilityT = Math.max(0f, b.abilityT - dt * 1.1f);
            }
            if (near && b.abilityT <= 0f && (lvl >= 1 || rnd.nextFloat() < 0.35f)) {
                useAbility(b, -1f, lobY - 0.04f);
            }
        }
        for (int i = 0; i < 2; i++) {
            Fighter f = fighters[i];
            f.update(dt, arena, true, false);
            if (f.jumpedThisFrame) {
                sfxAt(SoundFx.JUMP, f.x, 0.85f, 1.0f);
                fx.dust(f.x, f.y + Fighter.FEET, surfaceDustColor(f.groundStyle), 4, 20f);
            }
            // The pitch is enclosed: jumping cannot leave play or kill a player.
            if (f.y - 50f < Football.CEILING) {
                f.y = Football.CEILING + 50f;
                f.vy = Math.max(0f, f.vy);
            }
        }
        float prevBallVx = football.vx;
        float prevBallVy = football.vy;
        int scorer = football.update(dt, fighters);
        if (scorer >= 0) {
            if (scorer == 0) roundWinsA++; else roundWinsB++;
            phase = PH_ROUND_END;
            phaseT = 1.6f;
            releaseControls();
            announce("Goal!");
            sfx(SoundFx.KO);
            vibrate(45);
        } else {
            float dvx = football.vx - prevBallVx;
            float dvy = football.vy - prevBallVy;
            if (dvx * dvx + dvy * dvy > 240f * 240f) {
                sfxFoleyAt(SoundFx.STEP, football.x, 0.68f, 0.94f);
            }
        }
    }

    private void readControls(float dt) {
        Fighter a = fighters[0];
        boolean buttons = configBActive();
        readHumanFighterControls(a, stickA, buttons ? atkBtnA : null, buttons ? skillBtnA : null, dt);

        for (int i = 1; i < activeFighterCount; i++) {
            Fighter fi = fighters[i];
            if (fi.dead) continue;
            if (!fi.cpu) {
                Stick st = i == 1 ? stickB : (i == 2 ? stickC : stickD);
                ActionBtn ab = (i == 1 && buttons) ? atkBtnB : null;
                ActionBtn sb = (i == 1 && buttons) ? skillBtnB : null;
                readHumanFighterControls(fi, st, ab, sb, dt);
            } else {
                Fighter target = nearestEnemy(fi);
                Cpu brain = i == 1 ? cpu : (i == 2 ? cpu2 : cpu3);
                int lvl = mode == M_SURVIVAL
                        ? (profile.difficulty == 4 ? 4 : Math.min(3, 1 + wave / 3))
                        : (mode == M_BOSS ? Math.min(4, profile.difficulty + 1)
                        : (dailyBountyActive ? Math.max(3, profile.difficulty)
                        : (fi.team == a.team ? Math.min(3, profile.difficulty) : profile.difficulty)));
                brain.think(fi, target, arena, dt, lvl, shots, fighters, activeFighterCount);
                int cpuEvade = !isFootball() ? brain.consumeEvade() : 0;
                if (cpuEvade != 0) {
                    triggerFighterEvade(fi, cpuEvade);
                }
                float mv = brain.move();
                boolean jmp = brain.jump();
                if (mode == M_CROWN && crownCarrier < 0 && Math.abs(fi.x - crownX) > 34f
                        && Math.abs(target.x - fi.x) > 105f) {
                    float rawDir = crownX >= fi.x ? 1f : -1f;
                    float chaseDir = brain.safeObjectiveStep(fi, arena, rawDir) ? rawDir : 0f;
                    mv = chaseDir;
                    if (chaseDir != 0f && crownY < fi.y - 48f && fi.onGround
                            && Math.abs(fi.x - crownX) < 130f) {
                        jmp = true;
                    }
                }
                boolean attack = brain.attack();
                float atkSkillChance = lvl >= 4 ? 0.90f : (0.16f + 0.11f * Math.max(0, Math.min(3, lvl)));
                boolean trySkill = fi.abilityT <= 0f && !brain.shield()
                        && ((attack && brain.skillSafe(fi, arena) && rnd.nextFloat() < atkSkillChance)
                        || brain.wantsSkill(fi, target, arena, dt, lvl));
                boolean special = trySkill && useAbility(fi, brain.aimX(), brain.aimY());
                fi.input(mv, brain.aimX(), brain.aimY(), jmp,
                        attack && !special, brain.shield());
            }
        }
    }

    /**
     * Unified human control reader combining the movement/evasion stick with the
     * dedicated Attack (Hand / Target) and Special Skill buttons so players can
     * stand completely still to snipe, drag-aim 360 degrees, kite backwards while
     * firing forward, or use classic one-stick inputs with zero conflict.
     */
    private void readHumanFighterControls(Fighter f, Stick s, ActionBtn atkB, ActionBtn sklB, float dt) {
        f.setJumpInputHeld(false);
        if (atkB != null) atkB.tick(dt);
        if (sklB != null) {
            sklB.tick(dt);
            // Cooldown just finished: give the button a visible "ready" pop.
            if (sklB.lastAbilityT > 0f && f.abilityT <= 0f) {
                sklB.readyFlashT = 0.45f;
            }
            sklB.lastAbilityT = f.abilityT;
            // While the button is still held, keep the buffered press alive so
            // a long combo stun cannot make it expire before the fighter can
            // act. Releasing still leaves the normal 0.45 s grace window.
            if (sklB.active() && f.queuedSkillT > 0f && !f.dead && !f.down) {
                f.queuedSkillT = SKILL_INPUT_BUFFER;
            }
        }

        boolean buttonsOnly = atkB != null && atkB.enabled;
        boolean atkHeld = atkB != null && atkB.active();
        boolean sklHeld = sklB != null && sklB.active();
        f.allowStickWhip = !buttonsOnly || (atkHeld && atkB.dragged);
        if (!f.allowStickWhip) {
            f.whipSlashT = 0f;
            f.whipVel = 0f;
            f.whipOffset = 0f;
        }

        // Stationary hold on Special Skill button (>= 0.14s without dragging) fires right in place
        // (and if held while recharging, fires the instant abilityT reaches 0!).
        if (sklHeld && !sklB.dragged && !sklB.firedThisHold && sklB.holdAge >= 0.14f) {
            if (f.abilityT <= 0f) {
                if (fireDedicatedSkillBtn(f, s, atkB, sklB)) {
                    sklB.firedThisHold = true;
                }
            }
        }

        if (s.active()) {
            if (atkHeld || sklHeld) {
                s.actionBtnUsedThisHold = true;
            }
            applyStick(f, s, atkB, sklB, dt);
        } else {
            // Consume fast-flick evade posted by the previous pointerUp BEFORE
            // tickIdle() advances idle state (this is the branch taken the frame
            // after a flick release, when the stick is no longer active).
            if (s.pendingFlickEvadeDir != 0) {
                int dir = s.pendingFlickEvadeDir;
                s.pendingFlickEvadeDir = 0;
                if (!isFootball() && phase == PH_FIGHT) {
                    triggerFighterEvade(f, dir);
                }
            }
            s.tickIdle(dt);
            if (atkHeld) {
                resolveButtonAim(f, null, atkB, false);
                f.input(0f, tmpAimX, tmpAimY, false, true, false);
            } else if (sklHeld && sklB.dragged) {
                // Live 360-degree weapon preview while dragging the Special Skill button!
                resolveButtonAim(f, null, sklB, true);
                f.input(0f, tmpAimX, tmpAimY, false, false, false);
            } else {
                f.input(0f, f.facing, 0f, false, false, false);
            }
        }
    }

    /** Computes smart target-lock or dragged-button aim into (tmpAimX, tmpAimY) without allocating. */
    private void resolveButtonAim(Fighter f, Stick s, ActionBtn btn, boolean forSkill) {
        if (btn != null && btn.dragged) {
            float bl = (float) Math.sqrt(btn.dx * btn.dx + btn.dy * btn.dy);
            if (bl >= 0.20f) {
                tmpAimX = btn.dx / bl;
                tmpAimY = btn.dy / bl;
                return;
            }
        }
        if (s != null && s.active()) {
            float sl = (float) Math.sqrt(s.dx * s.dx + s.dy * s.dy);
            if (sl >= 0.20f) {
                // If kiting away from an enemy with a ranged/thrown weapon while pressing Attack,
                // keep the weapon trained on the enemy unless the player explicitly dragged atkBtn!
                boolean ranged = Weapons.DEFS[f.weapon].type != Weapons.MELEE;
                Fighter foe = nearestEnemy(f);
                boolean retreating = !forSkill && ranged && foe != null && !foe.dead
                        && ((foe.x - f.x) * s.dx < -15f);
                if (!retreating) {
                    tmpAimX = s.dx / sl;
                    tmpAimY = s.dy / sl;
                    return;
                }
            }
        }
        Fighter foe = nearestEnemy(f);
        if (foe != null && !foe.dead) {
            float dx = foe.x - f.x;
            float dy = (foe.y - 6f) - (f.y - 6f);
            boolean ranged = Weapons.DEFS[f.weapon].type != Weapons.MELEE;
            if (ranged || forSkill || (Math.abs(dx) <= f.weaponReach() + 95f && Math.abs(dy) < 80f)) {
                float len = (float) Math.sqrt(dx * dx + dy * dy);
                if (len > 1f) {
                    tmpAimX = dx / len;
                    tmpAimY = ranged ? Math.max(-0.82f, Math.min(0.82f, dy / len))
                            : (forSkill ? dy / len : 0f);
                    float n = (float) Math.sqrt(tmpAimX * tmpAimX + tmpAimY * tmpAimY);
                    if (n > 0.01f) {
                        tmpAimX /= n;
                        tmpAimY /= n;
                    }
                    return;
                }
            }
        }
        tmpAimX = f.facing;
        tmpAimY = 0f;
    }

    /** Fires or buffers the equipped weapon's Special Skill from the dedicated Special Skill button. */
    private boolean fireDedicatedSkillBtn(Fighter f, Stick s, ActionBtn atkB, ActionBtn sklB) {
        if (f.dead || f.down || isFootball()) {
            return false;
        }
        if (sklB != null && sklB.dragged) {
            resolveButtonAim(f, s, sklB, true);
        } else if (atkB != null && atkB.active() && atkB.dragged) {
            resolveButtonAim(f, s, atkB, true);
        } else {
            resolveButtonAim(f, s, null, true);
        }
        s.actionBtnUsedThisHold = true;
        // Burst has priority while hurt - Skill+Shield escape
        if (f.hurtT > 0.03f && f.burstReady) {
            if (tryBurstEscape(f)) {
                f.queuedSkillT = 0f;
                if (sklB != null) sklB.pressFlashT = 0.22f;
                return true;
            }
        }
        if (useAbility(f, tmpAimX, tmpAimY)) {
            f.queuedSkillT = 0f;
            if (sklB != null) sklB.pressFlashT = 0.22f;
            host.markDiagnostics("skill_fire");
            return true;
        }
        // The press was real but the fighter could not cast yet. Remember it
        // instead of throwing it away: this is the fix for a skill that
        // "sometimes does not activate" while the CPU is shooting at you.
        if (f.abilityT > SKILL_INPUT_BUFFER) {
            if (sklB != null && sklB.deniedT <= 0f) {
                sklB.deniedT = 0.55f;
                host.markDiagnostics("skill_denied_cooldown");
            }
            return false;
        }
        boolean fresh = f.queuedSkillT <= 0f;
        if (queueSkill(f, tmpAimX, tmpAimY)) {
            if (sklB != null) sklB.pressFlashT = 0.22f;
            if (fresh) {
                host.markDiagnostics("skill_buffered");
            }
            return true;
        }
        return false;
    }

    /**
     * Stores a human skill press until the fighter is able to cast. Shared by
     * Config A's stick release and Config B's dedicated button. The direction
     * is normalised here so a later retry never fails the aim-length check.
     */
    private boolean queueSkill(Fighter f, float dx, float dy) {
        if (f.dead || f.down) {
            return false;
        }
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < STICK_SKILL_MIN) {
            return false;
        }
        f.queuedSkillDx = dx / len;
        f.queuedSkillDy = dy / len;
        f.queuedSkillT = SKILL_INPUT_BUFFER;
        return true;
    }

    private void applyStick(Fighter f, Stick s, float dt) {
        applyStick(f, s, null, null, dt);
    }

    /** Supreme-Duelist-style one-stick input with quick double-move evasion, live blade-whip & downward parry. */
    private void applyStick(Fighter f, Stick s, ActionBtn atkB, ActionBtn sklB, float dt) {
        // Consume any fast-flick evade posted by the release callback last frame
        // (we defer it out of pointerUp so the fighter state always updates from
        // the step thread). The fighter is already grounded and in PH_FIGHT by
        // the time readControls() calls us, so triggerFighterEvade() is safe.
        if (s.pendingFlickEvadeDir != 0) {
            int dir = s.pendingFlickEvadeDir;
            s.pendingFlickEvadeDir = 0;
            s.tapGapT = 0f;
            s.tapDir = 0;
            s.nudgePhase = 0;
            if (!isFootball() && phase == PH_FIGHT) {
                triggerFighterEvade(f, dir);
            }
        }
        float jx = s.dx;
        float jy = s.dy;
        float mag = (float) Math.sqrt(jx * jx + jy * jy);
        float ax = mag > STICK_DEAD_ZONE ? jx / mag : f.facing;
        float ay = mag > STICK_DEAD_ZONE ? jy / mag : 0f;
        float mx = Math.abs(jx) < STICK_DEAD_ZONE ? 0f : jx;
        s.holdAge += dt;

        // Dual-path Joystick Double-Move Evasion Detector (combat modes):
        // 1) Lift-and-flick twice quickly in the same lateral direction, OR
        // 2) Keep thumb down and nudge -> relax toward center -> nudge again.
        // A small amount of diagonal input is fine; pure up/down stays jump/shield.
        //
        // Both halves of a held double-nudge are rising edges. Accepting a held
        // lateral deflection as the second nudge made an ordinary slow walk
        // dodge by itself: at 0.28..0.32 lateral the old windows overlapped, so
        // "push out" and "returned to centre" were true on consecutive frames
        // and the player rolled sideways without ever moving the thumb twice.
        if (!isFootball() && phase == PH_FIGHT) {
            boolean horizStrong = Math.abs(jx) >= EVADE_STICK_X
                    && Math.abs(jx) >= Math.abs(jy) * EVADE_DIAGONAL_RATIO;
            boolean inNeutral = !horizStrong
                    && Math.abs(jx) <= EVADE_NEUTRAL_X && mag < EVADE_NEUTRAL_MAG;
            int curDir = jx > 0f ? 1 : -1;
            if (horizStrong) {
                s.peakHorizDir = curDir;
                float hm = Math.abs(jx);
                if (hm > s.peakHorizMag) s.peakHorizMag = hm;
            }
            if (s.tapGapT > 0f) {
                s.tapGapT = Math.max(0f, s.tapGapT - dt);
                if (horizStrong && curDir == s.tapDir) {
                    s.tapGapT = 0f;
                    s.tapDir = 0;
                    s.nudgePhase = 0;
                    triggerFighterEvade(f, curDir);
                }
            }
            if (s.nudgePhase == 0) {
                if (horizStrong && !s.prevHorizStrong) {
                    s.nudgeDir = curDir;
                    s.nudgePhase = 1;
                    s.nudgeTimer = 0f;
                }
            } else if (s.nudgePhase == 1) {
                s.nudgeTimer += dt;
                if (s.nudgeTimer > EVADE_FIRST_NUDGE_TIMEOUT || Math.abs(jy) >= 0.75f) {
                    s.nudgePhase = 0;
                } else if (inNeutral) {
                    s.nudgePhase = 2;
                    s.nudgeTimer = 0f;
                }
            } else if (s.nudgePhase == 2) {
                s.nudgeTimer += dt;
                if (s.nudgeTimer > EVADE_SECOND_NUDGE_TIMEOUT || Math.abs(jy) >= 0.75f) {
                    s.nudgePhase = 0;
                } else if (horizStrong && !s.prevHorizStrong) {
                    // Second nudge must be a fresh push out of the dead zone,
                    // not the same held deflection that started phase 1.
                    if (curDir == s.nudgeDir) {
                        s.nudgePhase = 0;
                        s.tapGapT = 0f;
                        triggerFighterEvade(f, curDir);
                    } else {
                        s.nudgeDir = curDir;
                        s.nudgePhase = 1;
                        s.nudgeTimer = 0f;
                    }
                }
            }
            s.prevHorizStrong = horizStrong;
        }

        if (s.whipT > 0f) {
            s.whipT = Math.max(0f, s.whipT - dt);
        }
        if (s.downSlashT > 0f) {
            s.downSlashT = Math.max(0f, s.downSlashT - dt);
        }

        boolean jump = false;
        if (jy < JUMP_STICK_PRESS && s.jumpReady) {
            jump = true;
            s.jumpReady = false;
        }
        if (jy > JUMP_STICK_RELEASE) {
            s.jumpReady = true;
        }
        f.setJumpInputHeld(jy < JUMP_STICK_PRESS);

        boolean buttonsOnly = atkB != null && atkB.enabled;
        boolean holdsBlade = !buttonsOnly && Weapons.DEFS[f.weapon].type == Weapons.MELEE
                && !f.isFistStyle();
        if (!buttonsOnly && mag > 0.26f) {
            float ang = (float) Math.atan2(jy, jx);
            if (s.hadAngle) {
                float dAng = Math.abs(Fighter.shortestAngleDelta(s.prevAngle, ang));
                if (dAng > 0.13f) {
                    s.whipT = 0.20f;
                }
            }
            s.prevAngle = ang;
            s.hadAngle = true;
        } else {
            s.hadAngle = false;
            if (buttonsOnly) {
                s.whipT = 0f;
                s.downSlashT = 0f;
            }
        }

        // Flicking downward with a melee weapon in Config A triggers an immediate downward
        // torso slash to cut/deflect incoming bullets before transitioning to shield.
        if (holdsBlade && jy > 0.45f && s.prevJy <= 0.34f) {
            s.downSlashT = 0.17f;
            f.triggerDownwardSlash();
        }
        s.prevJy = jy;

        boolean shield;
        if (holdsBlade) {
            // Diagonal down-forward/back, sweeping the stick, or the initial
            // downward flick swings the blade across the torso/legs instead of
            // locking the weapon behind the bubble shield.
            if (s.downSlashT > 0f || s.whipT > 0f || Math.abs(jx) >= 0.32f) {
                shield = false;
                if (jy > 0.42f && Math.abs(jx) < 0.28f) {
                    // Angle a straight-down chop forward across the front torso!
                    ax = f.facing * 0.62f;
                    ay = 0.78f;
                }
            } else {
                shield = jy > 0.56f;
            }
        } else {
            shield = jy > 0.56f || (jy > 0.46f && jy > Math.abs(jx) * 0.72f);
        }

        boolean pureGuardDown = jy > 0.50f && Math.abs(jx) < 0.34f;
        if (shield || pureGuardDown) {
            s.shieldHoldT += dt;
        } else if (mag > 0.36f) {
            s.shieldHoldT = 0f;
        }
        if (mag >= STICK_SKILL_MIN && !pureGuardDown) {
            s.intentDx = jx;
            s.intentDy = jy;
            s.intentAge = 0f;
        } else {
            s.intentAge += dt;
        }
        boolean attack;
        if (buttonsOnly) {
            // Configuration B: moving the joystick NEVER attacks — attacking ONLY comes from atkB!
            attack = atkB.active();
            if (attack) {
                shield = false;
                resolveButtonAim(f, s, atkB, false);
                ax = tmpAimX;
                ay = tmpAimY;
            } else if (sklB != null && sklB.active() && sklB.dragged) {
                resolveButtonAim(f, s, sklB, true);
                ax = tmpAimX;
                ay = tmpAimY;
            } else {
                ax = Math.abs(jx) > 0.12f ? (jx >= 0f ? 1f : -1f) : f.facing;
                ay = 0f;
            }
        } else {
            // Configuration A: classic 1-stick auto-attack & release-skill
            attack = mag > STICK_ATTACK_MIN && !shield && s.downSlashT <= 0f;
        }
        f.input(mx, ax, ay, jump, attack, shield);
    }

    /**
     * Human joystick release handler:
     * 1) Protects straight-down shield/crouch releases from wasting Special Skills into the floor,
     *    while allowing sideways/upward flicks out of guard to trigger a Guard-Counter Skill.
     * 2) Stabilizes capacitive thumb-peel inward roll during the final <=90 ms of lift-off.
     * 3) Buffers human skill releases for 0.22 s across brief hitstun, ledge mantles, or >=94% charge.
     */
    private boolean triggerHumanAbility(Fighter f, Stick s) {
        float rx = s.dx;
        float ry = s.dy;
        float mag = (float) Math.sqrt(rx * rx + ry * ry);
        if (s.shieldHoldT >= 0.12f && ry > 0.48f && Math.abs(rx) < 0.36f) {
            return false;
        }
        if (mag < STICK_SKILL_MIN && s.intentAge <= 0.09f) {
            rx = s.intentDx;
            ry = s.intentDy;
            mag = (float) Math.sqrt(rx * rx + ry * ry);
        }
        if (mag < STICK_SKILL_MIN) {
            return false;
        }
        // Breaker burst has priority over normal skill when hurt - Skill+Shield escape
        if (f.hurtT > 0.03f && f.burstReady) {
            if (tryBurstEscape(f)) {
                f.queuedSkillT = 0f;
                return true;
            }
        }
        if (useAbility(f, rx, ry)) {
            f.queuedSkillT = 0f;
            host.markDiagnostics("skill_fire");
            return true;
        }
        if (f.abilityT > SKILL_INPUT_BUFFER) {
            return false;
        }
        boolean fresh = f.queuedSkillT <= 0f;
        if (queueSkill(f, rx / mag, ry / mag)) {
            if (fresh) {
                host.markDiagnostics("skill_buffered");
            }
            return true;
        }
        return false;
    }

    /** Burst breaker: once-per-round hitstun escape (Skill+Shield while hurt) */
    private boolean tryBurstEscape(Fighter defender) {
        if (defender.hurtT <= 0.03f || !defender.burstReady || defender.dead || defender.down) return false;
        Fighter attacker = nearestEnemy(defender);
        if (defender.tryBurst(attacker)) {
            for (int i = 0; i < activeFighterCount; i++) {
                Fighter foe = fighters[i];
                if (foe == defender || foe == attacker || foe.dead || foe.team == defender.team) continue;
                if (foe.iframes > 0f || foe.evadeT > 0f) continue;
                float dx = foe.x - defender.x;
                float dy = foe.y - defender.y;
                if (dx * dx + dy * dy <= 190f * 190f) {
                    float pushDir = dx >= 0f ? 1f : -1f;
                    foe.vx = pushDir * 440f;
                    foe.vy = Math.min(foe.vy, -220f);
                    foe.hurtT = Math.max(foe.hurtT, 0.38f);
                    foe.impulseT = Math.max(foe.impulseT, 0.22f);
                    foe.attacking = false;
                    foe.attackT = 0f;
                }
            }
            fx.ring(defender.x, defender.y - 8f, 0xFFFFE38A, 38f, 0.34f);
            fx.sparks(defender.x, defender.y - 8f, 0xFFFFD166, 16, 300f);
            fx.sparks(defender.x, defender.y - 8f, 0xFF8FF0FF, 10, 220f);
            fx.floatText(defender.x, defender.y - 52f, "BURST!", defender.team == 0 ? 0xFFFFE38A : 0xFF38BDF8);
            sfxAt(SoundFx.ZAP, defender.x, 0.90f, 0.88f);
            hitStop = 0.04f;
            shake = Math.max(shake, 7f);
            vibrate(18);
            return true;
        }
        return false;
    }

    /** Executes a fighter's context-sensitive Evasion Technique (Roll, Guard-Roll, or Air-Dash). */
    boolean triggerFighterEvade(Fighter f, int dir) {
        float cdScale = battleModifier == MOD_TURBO ? 0.72f : 1f;
        if (!f.triggerEvade(dir, cdScale)) {
            return false;
        }
        int col = f.evadeKind == 2 ? 0xFF38BDF8 : (f.evadeKind == 1 ? 0xFF7DE8FF : 0xFFA5F3FC);
        fx.sparks(f.x - f.evadeDir * 12f, f.y - 4f, col, 9, 195f);
        if (f.evadeKind != 2) {
            fx.dust(f.x - f.evadeDir * 10f, f.y + Fighter.FEET, surfaceDustColor(f.groundStyle), 6, 36f);
        } else {
            fx.ring(f.x, f.y - 6f, 0xFF38BDF8, 18f, 0.22f);
        }
        sfxFoleyAt(f.evadeKind == 2 ? SoundFx.THROW : SoundFx.STEP, f.x,
                0.44f, f.evadeKind == 2 ? 1.24f : 1.18f);
        // Evade text was cluttering fights; spark + ring + haptic read clearly
        // on their own, and PERFECT DODGE is still called out on a near-miss.
        if (!f.cpu) {
            vibrate(10);
        }
        return true;
    }

    /** Spawn a projectile at the start of a ranged/throw swing. */
    private void fireIfNeeded(Fighter f) {
        if (f.dead || !f.attacking || f.firedThisSwing) {
            return;
        }
        Weapons.Def d = Weapons.DEFS[f.weapon];
        if (d.type == Weapons.MELEE) {
            if (f.weapon == Weapons.PAINT_BRUSH && f.swingBoost <= 0f) {
                f.firedThisSwing = true;
                spawnShot(f, Weapons.PAINT_BRUSH, f.aimX, f.aimY, 0.42f, 0.90f);
                Projectile drop = shots.get(shots.size() - 1);
                drop.life = 0.36f;
                drop.r = 7.5f;
            }
            return;
        }
        f.firedThisSwing = true;
        spawnShot(f, f.weapon, f.aimX, f.aimY, 1f, 1f);
        sfxAt(SoundFx.fireSoundFor(f.weapon), f.x, 0.88f, SoundFx.fireRateFor(f.weapon));
        vibrate(8);

        // Empty magazines reload. They used to strip the weapon and drop the
        // fighter to bare fists for the rest of the round, which made every
        // ranged weapon a few seconds of play followed by a downgrade.
        if (f.ammo > 0) {
            f.ammo--;
            if (f.ammo == 0) {
                f.reloadT = Weapons.reloadTime(f.weapon);
                // reload state is shown in the HUD ammo slot, no mid-air label
            }
        }
    }

    /** Creates one visible projectile without consuming basic-attack ammo. */
    private void spawnShot(Fighter f, int weapon, float dirX, float dirY,
                           float damageScale, float speedScale) {
        spawnShot(f, weapon, dirX, dirY, damageScale, speedScale, false);
    }

    private void spawnShot(Fighter f, int weapon, float dirX, float dirY,
                           float damageScale, float speedScale, boolean isSkill) {
        float len = (float) Math.sqrt(dirX * dirX + dirY * dirY);
        if (len < 0.2f) {
            dirX = f.facing;
            dirY = 0f;
            len = 1f;
        }
        dirX /= len;
        dirY /= len;
        Weapons.Def d = Weapons.DEFS[weapon];
        float speed = (d.speed > 0f ? d.speed : 900f) * speedScale;
        float ox = f.handX() + dirX * 14f;
        float oy = f.handY() + dirY * 14f;
        float vx = dirX * speed;
        float vy = dirY * speed;
        if (weapon == Weapons.BOW || weapon == Weapons.KUNAI) {
            // Subtle sight-loft compensates for gravitational drop at mid range.
            vy -= 36f * Math.abs(dirX);
        } else if (weapon == Weapons.POTION) {
            vy -= 96f * Math.abs(dirX);
        } else if (weapon == Weapons.BOMB) {
            vy -= 175f * Math.abs(dirX);
        }
        Projectile p = new Projectile(weapon, f.id, ox, oy, vx, vy);
        p.damage = d.damage * damageScale;
        p.skillShot = isSkill;
        if (weapon == Weapons.GRIMOIRE) {
            p.elemKind = f.grimoireCycle % 3;
            p.color = p.elemKind == 0 ? 0xFFFF6B35
                    : (p.elemKind == 1 ? 0xFF38BDF8 : 0xFFFACC15);
            f.grimoireCycle = (f.grimoireCycle + 1) % 3;
        } else if (weapon == Weapons.POTION) {
            p.elemKind = f.potionCycle & 1;
            p.color = p.elemKind == 0 ? 0xFF4ADE80 : 0xFF38BDF8;
            f.potionCycle = (f.potionCycle + 1) & 1;
        }
        p.configureClashTraits();
        shots.add(p);
        if (weapon == Weapons.PISTOL || weapon == Weapons.CROSSBOW) {
            // Muzzle flash, gunsmoke puff, brass spark, and physical shooter recoil.
            fx.ring(ox + dirX * 4f, oy + dirY * 4f, 0xFFFFE89A, 9f, 0.12f);
            fx.sparks(ox, oy, 0xFFFFE38A, 11, 230f);
            fx.dust(ox + dirX * 6f, oy + dirY * 6f, 0x88CFD6E6, 3, 28f);
            f.vx -= dirX * 34f;
            f.wobX -= dirX * 1.3f;
        } else if (weapon == Weapons.ROCKET) {
            fx.ring(ox + dirX * 4f, oy + dirY * 4f, 0xFFFFB703, 12f, 0.16f);
            fx.dust(ox - dirX * 18f, oy - dirY * 8f, 0x99CBD5E1, 5, 42f);
            f.vx -= dirX * 52f;
        } else {
            fx.sparks(ox, oy, d.color, 8, 150f);
        }
    }

    /**
     * Release-triggered weapon skill, the control mechanic at the heart of
     * Supreme Duelist. Every weapon has a real, distinct skill and a cooldown.
     */
    private boolean useAbility(Fighter f, float dirX, float dirY) {
        if (f.dead || f.down || f.hurtT > 0f || f.mantleT > 0f || f.spawnT > 0f || f.abilityT > 0f) {
            return false;
        }
        float len = (float) Math.sqrt(dirX * dirX + dirY * dirY);
        if (len < 0.35f) {
            return false;
        }
        dirX /= len;
        dirY /= len;
        f.aimX = dirX;
        f.aimY = dirY;
        f.weaponAngle = (float) Math.atan2(dirY, dirX);
        f.facing = dirX >= 0f ? 1 : -1;
        if (isFootball()) {
            if (!football.powerKick(f, dirX, dirY)) return false;
            f.abilityT = 2.4f;
            f.skillFlashT = 0.28f;
            sfxAt(SoundFx.BLUNT, football.x, 0.92f, 0.95f);
            fx.ring(football.x, football.y, 0xFFFFD166, 32f, 0.3f);
            return true;
        }
        int w = f.weapon;
        feel.onSkillCast(f.id, w, f.x, f.y, f.cpu);
        f.abilityT = abilityCooldown(w);
        f.skillFlashT = 0.30f;
        f.skillArmorT = Math.max(f.skillArmorT, 0.14f);
        float angle = f.weaponAngle;

        switch (w) {
            case 0: // Fists: rushing power jab
                abilityDash(f, dirX, dirY, 650f, 1.65f);
                break;
            case 1: // Sword: directional dash slash
                abilityDash(f, dirX, dirY, 820f, 1.45f);
                break;
            case 2: // Spear: long lunge
                abilityDash(f, dirX, dirY, 940f, 1.35f);
                break;
            case 3: // Dual sabers: cyclone lunge + spinning all-around strike
                abilityDash(f, dirX, dirY, 520f, 1.32f);
                abilityShockwave(f, 16f, 430f, 138f);
                break;
            case 4: // Kunai: three-blade fan
                spreadShots(f, w, angle, 3, 0.17f, 0.80f, 1.08f);
                break;
            case 5: // Hammer: heavy shockwave
                abilityShockwave(f, 24f, 850f, 190f);
                break;
            case 6: // Bow: triple-arrow volley
                spreadShots(f, w, angle, 3, 0.13f, 0.80f, 1f);
                break;
            case 7: // Wand: five seeking bolts
                spreadShots(f, w, angle, 5, 0.15f, 0.65f, 1.05f);
                break;
            case 8: // Bomb: cluster throw
                spreadShots(f, w, angle, 3, 0.22f, 0.90f, 0.92f);
                break;
            case 9: // Boomerang: twin returning blades
                spreadShots(f, w, angle, 2, 0.18f, 0.85f, 1.22f);
                break;
            case 10: // Pistol: three-round spread, as in the original's Gun
                spreadShots(f, w, angle, 3, 0.12f, 0.85f, 1.05f);
                break;
            case 11: // Energy blade: dash plus a plasma wave
                abilityDash(f, dirX, dirY, 880f, 1.35f);
                spawnShot(f, w, dirX, dirY, 0.65f, 1.20f, true);
                break;
            case Weapons.KATANA: // Katana: Iai flash-cut dash with brief phase step
                f.iframes = Math.max(f.iframes, 0.14f);
                abilityDash(f, dirX, dirY, 960f, 1.48f);
                fx.sparks(f.x, f.y - 6f, 0xFFFFB3C1, 16, 260f);
                break;
            case Weapons.GAUNTLETS: // Gauntlets: rising meteor uppercut + close shockwave
                abilityDash(f, dirX, Math.min(-0.28f, dirY), 690f, 1.40f);
                abilityShockwave(f, 14f, 480f, 125f);
                break;
            case Weapons.BLINK_DAGGER: { // Blink Dagger: safe phase-step + empowered backstab
                float ox = f.x;
                float oy = f.y;
                Fighter foe = nearestEnemy(f);
                float desiredStep = 168f;
                if (!foe.dead && Math.abs(foe.y - f.y) < 72f) {
                    float gap = (foe.x - f.x) * (dirX >= 0f ? 1f : -1f);
                    if (gap > 20f && gap < 190f) {
                        desiredStep = Math.min(185f, gap + 34f);
                    }
                }
                float[] blink = blinkScratch;
                if (findSafeBlinkPoint(f, dirX, dirY, desiredStep, 0.45f, blink)) {
                    fx.ring(ox, oy - 6f, 0xFF64DFDF, 26f, 0.28f);
                    fx.sparks(ox, oy - 6f, 0xFF9EEAF9, 14, 240f);
                    f.x = blink[0];
                    f.y = blink[1];
                    if (!foe.dead) {
                        f.faceDirection(foe.x >= f.x ? 1 : -1);
                    }
                    f.vx = f.facing * 155f;
                    f.vy = Math.min(0f, dirY * 140f);
                    f.aimX = f.facing;
                    f.aimY = 0f;
                } else {
                    abilityDash(f, dirX, dirY, 720f, 1.35f);
                }
                if (!foe.dead) {
                    f.faceDirection(foe.x >= f.x ? 1 : -1);
                }
                f.iframes = Math.max(f.iframes, 0.14f);
                f.swingBoost = 1.48f;
                f.startAttack();
                break;
            }
            case Weapons.CHAIN_HOOK: // Chain Hook: high-velocity harpoon yank
                spawnShot(f, w, dirX, dirY, 1.22f, 1.24f, true);
                break;
            case Weapons.ICE_STAFF: { // Ice Staff: glacier nova + triple frost shards
                for (int fi = 0; fi < activeFighterCount; fi++) {
                    Fighter foe = fighters[fi];
                    if (foe.team != f.team && !foe.dead && Math.hypot(foe.x - f.x, foe.y - f.y) < 160f
                            && !(foe.shieldOn && foe.shield > 0f)) {
                        foe.chillT = Math.max(foe.chillT, 2.4f);
                    }
                }
                abilityShockwave(f, 12f, 400f, 155f);
                spreadShots(f, w, angle, 3, 0.16f, 0.72f, 1.08f);
                break;
            }
            case Weapons.SCYTHE: { // Reaper Scythe: sweeping harvest + soul drain
                Fighter foe = nearestEnemy(f);
                float foeHpBefore = foe.health;
                abilityShockwave(f, 19f, 580f, 165f);
                abilityDash(f, dirX, dirY, 620f, 1.28f);
                if (foe.health < foeHpBefore && !f.dead) {
                    float heal = Math.min(f.maxHealth - f.health, 7f);
                    if (heal > 0.2f) {
                        f.health += heal;
                        fx.ring(f.x, f.y - 6f, 0xFFC77DFF, 18f, 0.30f);
                    }
                }
                break;
            }
            case Weapons.HOVER_BOOTS: // Hover Boots: jet uppercut boost + thruster scorch
                abilityDash(f, dirX, Math.min(-0.42f, dirY), 760f, 1.45f);
                abilityShockwave(f, 13f, 440f, 118f);
                fx.sparks(f.x, f.y + Fighter.FEET - 4f, 0xFFFFD166, 16, 260f);
                break;
            case Weapons.SHURIKEN: // Giant Shuriken: twin cyclone stars
                spreadShots(f, w, angle, 2, 0.14f, 0.90f, 1.18f);
                break;
            case Weapons.CROSSBOW: // Sniper Crossbow: recoil twin piercer
                spreadShots(f, w, angle, 2, 0.07f, 0.88f, 1.15f);
                f.vx = -dirX * 360f;
                f.vy = Math.min(f.vy, -140f);
                f.onGround = false;
                f.impulseT = Math.max(f.impulseT, 0.18f);
                break;
            case Weapons.BATTLE_GUITAR: // Battle Guitar: amplified power-chord shockwave
                fx.ring(f.x, f.y - 4f, 0xFFFFD166, 52f, 0.36f);
                abilityShockwave(f, 20f, 620f, 162f);
                break;
            case Weapons.TRIDENT: // Poseidon Trident: tidal lunge + 3-prong hydro wave
                abilityDash(f, dirX, dirY, 840f, 1.35f);
                spreadShots(f, Weapons.ICE_STAFF, angle, 3, 0.18f, 0.55f, 1.05f);
                break;
            case Weapons.PORTAL_GUN: { // Portal Gun: dimensional rift blink + warp orb
                float ox = f.x;
                float oy = f.y;
                Fighter foe = nearestEnemy(f);
                float blinkDirX = dirX;
                float blinkDist = 195f;
                if (!foe.dead && Math.abs(foe.y - f.y) < 85f) {
                    float gap = Math.abs(foe.x - f.x);
                    if (gap < 115f) {
                        blinkDirX = f.x <= foe.x ? -1f : 1f;
                        blinkDist = 135f;
                    } else if (gap < 290f) {
                        blinkDist = Math.max(95f, gap - 105f);
                    }
                }
                float[] blink = blinkScratch;
                if (findSafeBlinkPoint(f, blinkDirX, dirY, blinkDist, 0.60f, blink)) {
                    fx.ring(ox, oy - 6f, 0xFF38BDF8, 28f, 0.32f);
                    fx.sparks(ox, oy - 6f, 0xFF7DD3FC, 14, 240f);
                    f.x = blink[0];
                    f.y = blink[1];
                    f.vx = blinkDirX * 120f;
                    f.vy = Math.min(-60f, dirY * 140f);
                    fx.ring(f.x, f.y - 6f, 0xFFFF8C42, 30f, 0.34f);
                }
                abilityShockwave(f, 13f, 360f, 112f);
                float sdx = f.facing;
                float sdy = 0.04f;
                if (!foe.dead) {
                    f.faceDirection(foe.x >= f.x ? 1 : -1);
                    float rawDx = foe.x - f.x;
                    float rawDy = (foe.y - 6f) - f.y;
                    float rl = (float) Math.hypot(rawDx, rawDy);
                    if (rl > 8f) {
                        sdx = rawDx / rl;
                        sdy = rawDy / rl;
                    } else {
                        sdx = f.facing;
                    }
                }
                spawnShot(f, w, sdx, sdy, 1.42f, 1.18f, true);
                break;
            }
            case Weapons.LASER_GUN: // Laser Gun: 3-beam piercing plasma lance burst + recoil hop
                spreadShots(f, w, angle, 3, 0.09f, 0.80f, 1.05f);
                f.vx = -dirX * 300f;
                f.vy = Math.min(f.vy, -120f);
                f.onGround = false;
                f.impulseT = Math.max(f.impulseT, 0.16f);
                break;
            case Weapons.FLAIL: // Flail: 360-degree whirlwind chain-maul rush
                abilityDash(f, dirX, dirY, 640f, 1.32f);
                abilityShockwave(f, 18f, 560f, 148f);
                break;
            case Weapons.CARDS: // Razor Cards: Royal Flush 5-card razor fan
                spreadShots(f, w, angle, 5, 0.13f, 0.72f, 1.08f);
                break;
            case Weapons.PICKAXE: // War Pickaxe: seismic quake slam
                abilityDash(f, dirX, Math.max(0.18f, dirY), 540f, 1.30f);
                abilityShockwave(f, 19f, 560f, 152f);
                fx.sparks(f.x, f.y + Fighter.FEET - 2f, 0xFF4CC9F0, 20, 290f);
                break;
            case Weapons.UMBRELLA: // Battle Parasol: updraft gust vault + wind vortex
                f.vx = dirX * 420f;
                f.vy = -590f;
                f.onGround = false;
                f.impulseT = Math.max(f.impulseT, 0.18f);
                f.swingBoost = 1.30f;
                f.startAttack();
                abilityShockwave(f, 13f, 480f, 145f);
                break;
            case Weapons.SCEPTER: { // Void Scepter: singularity gravity implosion + dark orb
                for (int fi = 0; fi < activeFighterCount; fi++) {
                    Fighter foe = fighters[fi];
                    if (foe == f || foe.team == f.team || foe.dead) continue;
                    float dx = (f.x + dirX * 95f) - foe.x;
                    float dy = (f.y - 8f) - foe.y;
                    float d = (float) Math.sqrt(dx * dx + dy * dy) + 0.01f;
                    if (d < 210f) {
                        foe.vx += (dx / d) * 340f;
                        foe.vy = Math.min(foe.vy, -150f);
                        foe.impulseT = Math.max(foe.impulseT, 0.22f);
                    }
                }
                spawnShot(f, w, dirX, dirY, 1.15f, 1.08f, true);
                break;
            }
            case Weapons.NUNCHUCKS: // Nunchucks: Dragon Flurry rapid dash-kick combo
                abilityDash(f, dirX, dirY, 660f, 1.50f);
                abilityShockwave(f, 14f, 440f, 128f);
                break;
            case Weapons.YOYO: // Yo-Yo: Around-the-World twin tethered trick blades + agile hop
                spreadShots(f, w, angle, 2, 0.18f, 0.90f, 1.14f);
                f.vx = -dirX * 240f;
                f.vy = Math.min(f.vy, -160f);
                f.onGround = false;
                f.impulseT = Math.max(f.impulseT, 0.16f);
                break;
            case Weapons.PAINT_BRUSH: // Paint Brush: surging Chromatic Wave + rainbow slash
                f.swingBoost = 1.25f;
                f.startAttack();
                spawnShot(f, w, dirX, dirY, 1.05f, 1.0f, true);
                fx.sparks(f.x + dirX * 26f, f.y - 6f, 0xFFFF2E63, 10, 220f);
                fx.sparks(f.x + dirX * 26f, f.y - 6f, 0xFFFFD166, 10, 220f);
                break;
            case Weapons.CHAINSAW: // Chainsaw: motorized Rev-Dash shield shredder
                abilityDash(f, dirX, dirY, 620f, 1.45f);
                abilityShockwave(f, 16f, 480f, 134f);
                fx.sparks(f.x + dirX * 24f, f.y - 4f, 0xFFFFB703, 18, 280f);
                break;
            case Weapons.SNIPER: // Sniper Rifle: overcharged Deadeye rail round + recoil backflip vault
                spawnShot(f, w, dirX, dirY, 1.25f, 1.12f, true);
                f.vx = -dirX * 350f;
                f.vy = -330f;
                f.onGround = false;
                f.impulseT = Math.max(f.impulseT, 0.20f);
                break;
            case Weapons.TITAN_GAUNTLET: { // Titan Gauntlet: 6-Gem Cosmic Snap Nova + projectile reflect
                f.swingBoost = 1.35f;
                f.startAttack();
                abilityShockwave(f, 18f, 580f, 156f);
                for (int fi = 0; fi < activeFighterCount; fi++) {
                    Fighter foe = fighters[fi];
                    if (foe == f || foe.team == f.team || foe.dead) continue;
                    if (Math.hypot(foe.x - f.x, foe.y - f.y) < 160f) {
                        foe.chillT = Math.max(foe.chillT, 0.9f);
                    }
                }
                reflectAbilityProjectiles(f, f.x, f.y, 165f, 680f, 1.15f, 1180f, false, 0xFF38BDF8);
                fx.ring(f.x, f.y - 6f, 0xFFA855F7, 48f, 0.40f);
                fx.sparks(f.x, f.y - 6f, 0xFF38BDF8, 16, 310f);
                break;
            }
            case Weapons.WRENCH: { // Engi Wrench: deploy hovering Auto-Turret Sentry Drone + wrench bash
                f.swingBoost = 1.25f;
                f.startAttack();
                int ownedTurrets = 0;
                int oldestIdx = -1;
                float minLife = Float.MAX_VALUE;
                for (int si = 0; si < shots.size(); si++) {
                    Projectile sp = shots.get(si);
                    if (sp.special == 13 && sp.owner == f.id && !sp.dead) {
                        ownedTurrets++;
                        if (sp.life < minLife) {
                            minLife = sp.life;
                            oldestIdx = si;
                        }
                    }
                }
                if (ownedTurrets >= 2 && oldestIdx >= 0) {
                    shots.remove(oldestIdx);
                }
                Projectile turret = new Projectile(Weapons.WRENCH, f.id,
                        f.x + dirX * 42f, f.y - 26f, 0f, 0f);
                turret.special = 13;
                turret.damage = 0f;
                turret.r = 14f;
                turret.life = 4.4f;
                turret.turretFireCd = 0.26f;
                shots.add(turret);
                fx.sparks(turret.x, turret.y, 0xFF38BDF8, 14, 210f);
                break;
            }
            case Weapons.FLAMETHROWER: // Pyro Torch: Dragon Breath 4-fireball inferno cone + propulsion hop
                spreadShots(f, w, angle, 4, 0.14f, 0.85f, 1.12f);
                f.vx -= dirX * 190f;
                f.impulseT = Math.max(f.impulseT, 0.16f);
                fx.sparks(f.x + dirX * 26f, f.y - 4f, 0xFFFFEA70, 16, 260f);
                break;
            case Weapons.LIGHT_WHEELS: // Chakram Rings: Prism Volley 3 ricocheting energy discs
                spreadShots(f, w, angle, 3, 0.20f, 0.80f, 1.08f);
                break;
            case Weapons.SCROLL: { // Ninja Scroll: Substitution Jutsu smoke-log blink + 3 talisman seals
                float ox = f.x;
                float oy = f.y;
                Fighter foe = nearestEnemy(f);
                float blinkDirX = dirX;
                float blinkDist = 145f;
                if (!foe.dead && Math.abs(foe.y - f.y) < 85f) {
                    float gap = Math.abs(foe.x - f.x);
                    if (gap < 115f) {
                        blinkDirX = f.x <= foe.x ? -1f : 1f;
                        blinkDist = 125f;
                    } else if (gap < 250f) {
                        blinkDist = Math.max(92f, gap - 95f);
                    }
                }
                float[] blink = blinkScratch;
                fx.dust(ox, oy, 0xCC94A3B8, 12, 95f);
                fx.sparks(ox, oy - 6f, 0xFFFDE047, 14, 220f);
                if (findSafeBlinkPoint(f, blinkDirX, 0f, blinkDist, 0f, blink)) {
                    f.x = blink[0];
                    f.y = blink[1];
                    f.iframes = Math.max(f.iframes, 0.16f);
                }
                float sealAngle = angle;
                if (!foe.dead && Math.hypot(foe.x - f.x, foe.y - f.y) < 340f) {
                    f.faceDirection(foe.x >= f.x ? 1 : -1);
                    sealAngle = (float) Math.atan2((foe.y - 6f) - f.y, foe.x - f.x);
                }
                spreadShots(f, w, sealAngle, 3, 0.18f, 0.90f, 1.12f);
                break;
            }
            case Weapons.GRIMOIRE: // Spell Grimoire: Tri-Cast simultaneous Fire + Frost + Volt volley
                f.grimoireCycle = 0;
                spreadShots(f, w, angle, 3, 0.16f, 0.82f, 1.08f);
                fx.ring(f.x, f.y - 8f, 0xFFFACC15, 40f, 0.34f);
                break;
            case Weapons.TWINBLADE: // Plasma Glaive: Vortex Helicopter Dash + 360° plasma shockwave
                abilityDash(f, dirX, Math.min(-0.15f, dirY), 680f, 1.38f);
                abilityShockwave(f, 16f, 470f, 142f);
                fx.sparks(f.x, f.y - 6f, 0xFFFF2E93, 18, 290f);
                break;
            case Weapons.TONFA: { // Cyber Tonfa: Aegis Counter Blitz (reflects nearby shots + dash)
                f.iframes = Math.max(f.iframes, 0.18f);
                reflectAbilityProjectiles(f, f.x, f.y, 135f, 620f, 1.15f, 1140f, false, 0xFF38BDF8);
                abilityDash(f, dirX, dirY, 760f, 1.45f);
                abilityShockwave(f, 15f, 440f, 128f);
                fx.ring(f.x, f.y - 6f, 0xFF38BDF8, 32f, 0.28f);
                break;
            }
            case Weapons.POTION: { // Alchemist Flask: Vitality Elixir (+6 HP + cleanse) & 3-flask arc
                float heal = Math.min(f.maxHealth - f.health, 6f);
                if (heal > 0.2f) {
                    f.health += heal;
                    fx.ring(f.x, f.y - 6f, 0xFF4ADE80, 22f, 0.30f);
                }
                f.clearWeaponProperties();
                spreadShots(f, w, angle, 3, 0.19f, 0.78f, 1.04f);
                break;
            }
            case Weapons.BELL: { // Thunder Bell: Resonance Temple Gong shockwave + projectile reflect
                f.swingBoost = 1.32f;
                f.startAttack();
                abilityShockwave(f, 19f, 610f, 168f);
                reflectAbilityProjectiles(f, f.x, f.y, 165f, 620f, 1.12f, 1140f, true, 0xFFFDE68A);
                fx.ring(f.x, f.y - 6f, 0xFFFDE68A, 58f, 0.42f);
                break;
            }
            case Weapons.ROCKET: // Rocket Launcher: 2-warhead barrage + tactical Rocket-Jump vault
                spreadShots(f, w, angle, 2, 0.11f, 0.80f, 1.06f);
                f.vx = -dirX * 350f;
                f.vy = Math.min(f.vy, -360f);
                f.onGround = false;
                f.impulseT = Math.max(f.impulseT, 0.22f);
                break;
            case Weapons.WHIP: { // Plasma Whip: Lasso Crack Snare (reels rivals in + supersonic crack)
                for (int fi = 0; fi < activeFighterCount; fi++) {
                    Fighter foe = fighters[fi];
                    if (foe == f || foe.team == f.team || foe.dead) continue;
                    float dx = (f.x + dirX * 56f) - foe.x;
                    float dy = (f.y - 6f) - foe.y;
                    float d = (float) Math.hypot(dx, dy) + 0.01f;
                    if (d < 195f) {
                        foe.vx += (dx / d) * 390f;
                        foe.vy = Math.min(foe.vy, -155f);
                        foe.impulseT = Math.max(foe.impulseT, 0.22f);
                    }
                }
                f.swingBoost = 1.38f;
                f.startAttack();
                abilityShockwave(f, 15f, 380f, 165f);
                break;
            }
            case Weapons.METEOR_STAFF: // Astral Staff: 3-meteor Starfall Barrage + solar flare pulse
                spreadShots(f, w, angle, 3, 0.16f, 0.80f, 1.08f);
                abilityShockwave(f, 12f, 390f, 132f);
                fx.ring(f.x, f.y - 6f, 0xFFFB923C, 42f, 0.34f);
                break;
            case Weapons.TESLA_COIL: // Tesla Cannon: 3-bolt Storm Trident + close-range static discharge
                spreadShots(f, w, angle, 3, 0.16f, 0.84f, 1.08f);
                abilityShockwave(f, 13f, 410f, 125f);
                fx.ring(f.x, f.y - 6f, 0xFF22D3EE, 40f, 0.32f);
                break;
            case Weapons.VORTEX_BLADE: { // Vortex Blade: Cyclone Vacuum Pull + Gyro Vortex Disc + dash slash
                for (int fi = 0; fi < activeFighterCount; fi++) {
                    Fighter foe = fighters[fi];
                    if (foe == f || foe.team == f.team || foe.dead) continue;
                    float dx = (f.x + dirX * 48f) - foe.x;
                    float dy = (f.y - 6f) - foe.y;
                    float d = (float) Math.hypot(dx, dy) + 0.01f;
                    if (d < 225f) {
                        foe.vx += (dx / d) * 320f;
                        foe.vy = Math.min(foe.vy, -135f);
                        foe.impulseT = Math.max(foe.impulseT, 0.20f);
                    }
                }
                spawnShot(f, w, dirX, dirY, 0.86f, 1.04f, true);
                abilityDash(f, dirX, Math.min(-0.12f, dirY), 640f, 1.34f);
                abilityShockwave(f, 15f, 450f, 138f);
                fx.ring(f.x, f.y - 6f, 0xFFC084FC, 44f, 0.34f);
                break;
            }
            default:
                return false;
        }
        if (Weapons.DEFS[w].type != Weapons.MELEE || !f.attacking) {
            f.skillCastT = 0.24f;
        }
        if (Weapons.DEFS[w].type != Weapons.MELEE) {
            if (f.reloadT > 0f) {
                f.reloadT *= 0.45f;
            } else if (f.ammo >= 0 && f.ammo < Weapons.DEFS[w].ammo) {
                f.ammo++;
            }
        }
        fx.ring(f.x, f.y - 6f, Weapons.color(w), 34f, 0.35f);
        sfxAt(SoundFx.skillSoundFor(w), f.x, 0.92f, SoundFx.fireRateFor(w) * 0.94f);
        vibrate(18);
        return true;
    }

    private boolean findSafeBlinkPoint(Fighter f, float dirX, float dirY,
                                       float maxDist, float yScale, float[] out) {
        float margin = f.kooutMode ? 48f : 16f;
        float minX = arena.bounds.left + Fighter.HALF_W + margin;
        float maxX = arena.bounds.right - Fighter.HALF_W - margin;
        float minY = arena.bounds.top + Fighter.HEAD + 10f;
        float maxY = arena.bounds.bottom - Fighter.FEET - 26f;
        for (int s = 4; s >= 1; s--) {
            float dist = maxDist * (s * 0.25f);
            float tx = Math.max(minX, Math.min(maxX, f.x + dirX * dist));
            float ty = Math.max(minY, Math.min(maxY, f.y + dirY * dist * yScale));
            boolean blocked = false;
            for (int pi = 0; pi < arena.platforms.size(); pi++) {
                RectF pr = arena.platforms.get(pi).r;
                if (pr.height() >= 38f && tx + Fighter.HALF_W > pr.left + 2f
                        && tx - Fighter.HALF_W < pr.right - 2f
                        && ty + Fighter.FEET > pr.top + 6f
                        && ty - Fighter.HEAD < pr.bottom - 4f) {
                    blocked = true;
                    break;
                }
            }
            if (blocked) continue;
            // Find the highest platform surface below tx; reject if a hazard sits above it or no floor exists.
            float nearestFloorTop = Float.MAX_VALUE;
            for (int pi = 0; pi < arena.platforms.size(); pi++) {
                RectF pr = arena.platforms.get(pi).r;
                if (tx >= pr.left + 10f && tx <= pr.right - 10f
                        && pr.top >= ty + Fighter.FEET - 22f
                        && pr.top < nearestFloorTop) {
                    nearestFloorTop = pr.top;
                }
            }
            boolean overHazard = false;
            for (int hi = 0; hi < arena.hazards.size(); hi++) {
                RectF hr = arena.hazards.get(hi).r;
                if (tx > hr.left - 22f && tx < hr.right + 22f
                        && hr.top >= ty - Fighter.HEAD - 12f
                        && hr.top <= nearestFloorTop + 8f) {
                    overHazard = true;
                    break;
                }
            }
            if (!overHazard && (nearestFloorTop < Float.MAX_VALUE || arena.hazards.isEmpty())) {
                out[0] = tx;
                out[1] = ty;
                return true;
            }
        }
        return false;
    }

    private void abilityDash(Fighter f, float dx, float dy, float speed, float boost) {
        boolean groundHoriz = f.onGround && dy >= -0.22f;
        f.vx = dx * speed;
        f.vy = dy < -0.1f ? Math.min(f.vy, dy * speed) : dy * speed;
        if (f.onGround && dy >= -0.2f) {
            f.vy -= 80f;
        }
        f.onGround = false;
        f.swingBoost = boost;
        f.startAttack();
        f.skillDashT = Math.max(0.24f, f.attackDur * 0.90f);
        f.skillGroundSafe = groundHoriz && mode != M_KOOUT;
    }

    private void spreadShots(Fighter f, int weapon, float angle, int count,
                             float spread, float damageScale, float speedScale) {
        for (int i = 0; i < count; i++) {
            float a = angle + (i - (count - 1) * 0.5f) * spread;
            spawnShot(f, weapon, (float) Math.cos(a), (float) Math.sin(a),
                    damageScale, speedScale, true);
        }
    }

    private void recordCombatHit(Fighter attacker, Fighter target, float dealt, boolean wasShielded) {
        if (attacker == null || target == null) return;
        recordImpact(attacker, target, dealt, wasShielded, attacker.weapon,
                (attacker.x + target.x) * 0.5f, (attacker.y + target.y) * 0.5f - 6f,
                target.x - attacker.x, target.y - attacker.y);
    }

    /** Derive a cosmetic contact point and direction from the actual melee ray. */
    private void recordMeleeHit(Fighter attacker, Fighter target, float dealt, boolean wasShielded,
                                float hx, float hy, float tx, float ty, float kx, float ky) {
        float dx = tx - hx, dy = ty - hy;
        float len2 = dx * dx + dy * dy;
        float ix = tx, iy = ty, best = Float.MAX_VALUE;
        int count = target.body == null ? 1 : Ragdoll.N;
        for (int i = 0; i < count; i++) {
            float x = target.body == null ? target.x : target.body.x[i];
            float y = target.body == null ? target.y - 6f : target.body.y[i];
            float t = len2 < 0.001f ? 0f : ((x - hx) * dx + (y - hy) * dy) / len2;
            t = Math.max(0f, Math.min(1f, t));
            float qx = hx + dx * t, qy = hy + dy * t;
            float ex = x - qx, ey = y - qy;
            float dist = ex * ex + ey * ey;
            if (dist < best) { best = dist; ix = (x + qx) * 0.5f; iy = (y + qy) * 0.5f; }
        }
        recordImpact(attacker, target, dealt, wasShielded, attacker.weapon, ix, iy, kx, ky);
    }

    /** Preserve the actual projectile's weapon and travel vector for cosmetic attribution. */
    private void recordProjectileHit(Fighter attacker, Fighter target, float dealt,
                                     boolean wasShielded, Projectile p, boolean radial) {
        if (attacker == null || target == null || p == null) return;
        float dx = radial ? target.x - p.x : p.vx;
        float dy = radial ? target.y - p.y : p.vy;
        recordImpact(attacker, target, dealt, wasShielded, p.weapon, p.x, p.y, dx, dy);
    }

    private void recordImpact(Fighter attacker, Fighter target, float dealt, boolean wasShielded,
                              int effectWeapon, float ix, float iy, float ddx, float ddy) {
        if (dealt <= 0f) return;
        // Damage, knockback and death have already been applied. Nothing in the
        // cosmetic layer writes a live combat field.
        float dl = (float) Math.sqrt(ddx * ddx + ddy * ddy);
        float dirX = dl > 0.01f ? ddx / dl : (attacker.facing >= 0 ? 1f : -1f);
        float dirY = dl > 0.01f ? ddy / dl : 0f;
        boolean ko = target.health <= 0f || target.justDied || target.dead;
        boolean shieldBreak = wasShielded && target.shieldBroken;
        feel.onHit(attacker.id, target.id, dealt, dirX, dirY,
                effectWeapon, wasShielded, shieldBreak, ko, ix, iy);
        if (target.feelRig != null) target.feelRig.reactionShieldBreak = shieldBreak;
        if (shieldBreak) feel.onShieldBreak(attacker.id);
        if (wasShielded && target.perfectGuardFlashT > 0.30f) feel.onParry(target.id);
        attacker.captureFeelEcho(feel.impactHold);
        target.captureFeelEcho(feel.impactHold);
        if (feel.hitTier >= 2) addSurfaceImpactMark(ix, iy, Weapons.color(effectWeapon));
        // B3: sparks fly along the hit vector; damage numbers arc off it.
        int count = feel.reduceEffects ? 1 : 2 + feel.hitTier * 2 + (feel.reactionVariant & 1);
        float sparkSpeed = 170f + feel.hitTier * 65f + ((feel.reactionVariant & 2) != 0 ? 35f : 0f)
                + Math.min(120f, (float) Math.hypot(target.vx, target.vy) * 0.12f);
        fx.sparksDirected(ix, iy, Weapons.color(effectWeapon), count, sparkSpeed, dirX, dirY);
        fx.floatNumber(target.x, target.y - 58f, Math.max(1, Math.round(dealt)),
                wasShielded ? 0xFF8FF0FF : (feel.hitTier >= 3 ? 0xFFFF5C7A
                        : (feel.hitTier >= 2 ? 0xFFFFD166 : 0xFFF2F6FF)), dirX);
        // Avoid replaying the exact same primary impact WAV twice on the same
        // frame (which caused comb-filtering & clipping). Instead, layer a
        // complementary body-punch sub-sweetener only on heavy/crit unshielded hits.
        if (!wasShielded && !shieldBreak && feel.hitTier >= 2) {
            int primarySfx = SoundFx.impactSoundFor(effectWeapon, false, false, false);
            int subLayer = primarySfx == SoundFx.HIT ? SoundFx.BLUNT : SoundFx.HIT;
            sfxPitchedAt(SFX_IMPACT, subLayer, feel.hitVolume * 0.36f, feel.hitRate * 0.92f, ix);
        }
        if (feel.pollHaptic()) {
            vibrate(feel.hapticMs);
        }
        // K.O. attribution for Crown Rush. Fighter.kill() clears this first, so
        // an environmental/self-inflicted death can never masquerade as a rival
        // K.O. Damage from a real opponent re-arms it after kill() returns.
        if (attacker != null && target != null && attacker != target
                && attacker.team != target.team) {
            target.lastHitBy = attacker.id;
            target.lastHitT = 2.0f;
            // On a lethal hit (ko), leave crownCarrier intact until updateCrownRush()
            // runs so the carrier's banked hold time is forfeited on K.O.
            if (mode == M_CROWN && !ko && !wasShielded && dealt >= 9f && crownCarrier == target.id) {
                dropCrown(target, dirX >= 0f ? 1f : -1f);
            } else if (mode == M_BOMBTAG && !wasShielded && dealt > 0f
                    && bombTagPassCd <= 0f && bombTagCarrier == attacker.id && target.id < 2) {
                passBombTag(target.id);
            }
        }
        if (target == fighters[0] && attacker.team != fighters[0].team) {
            matchDamageTaken += dealt;
            roundDamageTaken += dealt;
        }
        if (battleModifier == MOD_VAMPIRE && !wasShielded && !attacker.dead) {
            float vamp = Math.min(attacker.maxHealth - attacker.health, dealt * 0.25f);
            if (vamp > 0.05f) {
                attacker.health += vamp;
            }
        }
        if (attacker == fighters[0] && target.team != fighters[0].team) {
            matchDamageDealt += dealt;
            matchHitsLanded++;
            if (wasShielded && target.shield <= 0f) {
                matchShieldsBroken++;
            }
            p1Combo = p1ComboTimer > 0f ? p1Combo + 1 : 1;
            p1ComboTimer = 2.4f;
            if (p1Combo > matchMaxCombo) {
                matchMaxCombo = p1Combo;
            }
            if (!wasShielded && dealt >= 1f) {
                int mGain = target.health <= 0f ? 5 : 1;
                int newRank = profile.addWeaponMastery(attacker.weapon, mGain);
                if (newRank > 0) {
                    attacker.masteryRank = newRank;
                    fx.floatText(attacker.x, attacker.y - 76f,
                            Profile.masteryLabel(newRank) + " MASTERY!", 0xFFFFD166);
                    fx.ring(attacker.x, attacker.y - 8f, 0xFFFFD166, 34f, 0.36f);
                }
            }
        } else if (target == fighters[0] && !wasShielded) {
            if (p1Combo >= 2) {
                feel.onComboBreak(p1Combo);
                sfxCue(SoundFx.CLICK, 0.30f, 0.72f);
            }
            p1Combo = 0;
            p1ComboTimer = 0f;
        }
    }

    /** Place an optional heavy-hit mark only on a nearby real platform edge. */
    private void addSurfaceImpactMark(float x, float y, int color) {
        float best = 48f;
        float mx = x, my = y;
        boolean found = false;
        for (int i = 0; i < arena.platforms.size(); i++) {
            RectF r = arena.platforms.get(i).r;
            if (x >= r.left && x <= r.right) {
                float d = Math.abs(y - r.top);
                if (d < best) { best = d; mx = x; my = r.top; found = true; }
            }
            if (y >= r.top && y <= r.bottom) {
                float dl = Math.abs(x - r.left), dr = Math.abs(x - r.right);
                if (dl < best) { best = dl; mx = r.left; my = y; found = true; }
                if (dr < best) { best = dr; mx = r.right; my = y; found = true; }
            }
        }
        if (found) feel.addMark(mx, my, 8f + feel.hitTier * 4f, color);
    }

    private void reflectAbilityProjectiles(Fighter f, float cx, float cy, float radius,
                                           float minSpeed, float speedMul, float maxSpeed,
                                           boolean radialOutward, int sparkCol) {
        for (int i = 0; i < shots.size(); i++) {
            Projectile p = shots.get(i);
            if (p.dead || p.damage <= 0f || p.owner == f.id || p.special == 13 || p.special == 14) {
                continue;
            }
            Fighter shooter = p.owner >= 0 && p.owner < activeFighterCount ? fighters[p.owner] : null;
            if (shooter != null && shooter.team == f.team) {
                continue;
            }
            float dxp = p.x - cx;
            float dyp = p.y - cy;
            if (dxp * dxp + dyp * dyp >= radius * radius) {
                continue;
            }
            if (p.special == 9) {
                implodeSingularity(p, null, f.id);
                p.dead = true;
                continue;
            }
            if (p.special == 18) {
                shatterPotion(p, true, f.id);
                p.dead = true;
                continue;
            }
            if (p.special == 3 || p.special == 10) {
                p.returning = true;
                p.hitThisPass = true;
                p.vx = -p.vx * 0.55f;
                p.vy = -120f;
                fx.sparks(p.x, p.y, sparkCol, 8, 200f);
                continue;
            }
            if (p.special == 4) {
                p.damage = 0f;
                p.vx = -p.vx * 0.35f;
                p.vy = -240f;
                p.life = 0.14f;
                p.deflected = true;
                fx.sparks(p.x, p.y, sparkCol, 8, 200f);
                continue;
            }
            float curSpd = (float) Math.hypot(p.vx, p.vy);
            float spd = Math.min(maxSpeed, Math.max(minSpeed, curSpd * speedMul));
            float rvx;
            float rvy;
            if (radialOutward) {
                float dl = Math.max(1f, (float) Math.hypot(dxp, dyp));
                rvx = (dxp / dl) * spd;
                rvy = (dyp / dl) * spd;
            } else if (shooter != null && !shooter.dead) {
                float tx = shooter.x - p.x;
                float ty = (shooter.y - 6f) - p.y;
                float dl = Math.max(1f, (float) Math.hypot(tx, ty));
                rvx = (tx / dl) * spd;
                rvy = (ty / dl) * spd;
            } else if (curSpd > 1f) {
                rvx = (-p.vx / curSpd) * spd;
                rvy = (-p.vy / curSpd) * spd;
            } else {
                rvx = f.facing * spd;
                rvy = 0f;
            }
            p.owner = f.id;
            p.vx = rvx;
            p.vy = rvy;
            p.angle = (float) Math.atan2(rvy, rvx);
            p.deflected = true;
            p.life = Math.max(p.life, 0.9f);
            fx.sparks(p.x, p.y, sparkCol, 8, 200f);
        }
    }

    private void abilityShockwave(Fighter f, float damage, float knock, float radius) {
        fx.ring(f.x, f.y, Weapons.color(f.weapon), radius * 0.55f, 0.45f);
        fx.sparks(f.x, f.y, Weapons.color(f.weapon), 28, 380f);
        shake = Math.max(shake, 10f);
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter foe = fighters[i];
            if (foe == f || foe.team == f.team || foe.dead) {
                continue;
            }
            float dx = foe.x - f.x;
            float dy = foe.y - f.y;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (dist < radius && foe.iframes <= 0f) {
                float dir = dx >= 0f ? 1f : -1f;
                boolean shielded = foe.shieldOn && foe.shield > 0f;
                float dealt = foe.damage(damage, dir * knock, -260f, false);
                recordCombatHit(f, foe, dealt, shielded);
                if (dealt > 0f) {
                    if (shielded) {
                        sfx(SoundFx.SHIELD);
                        fx.sparks(foe.x, foe.y - 6f, 0xFF7DE8FF, 12, 240f);
                    } else {
                        hitStop = 0.05f;
                        applyMeleeImpactProperty(f, foe, foe.x, foe.y - 6f);
                    }
                }
            }
        }
    }

    private float abilityCooldown(int weapon) {
        switch (weapon) {
            case 0: return 2.4f;
            case 1: return 3.0f;
            case 2: return 3.4f;
            case 3: return 3.2f;
            case 4: return 3.6f;
            case 5: return 4.5f;
            case 6: return 3.8f;
            case 7: return 4.2f;
            case 8: return 5.0f;
            case 9: return 4.4f;
            case 10: return 3.6f;
            case 11: return 4.5f;
            case Weapons.KATANA: return 3.1f;
            case Weapons.GAUNTLETS: return 3.0f;
            case Weapons.BLINK_DAGGER: return 3.4f;
            case Weapons.CHAIN_HOOK: return 3.8f;
            case Weapons.ICE_STAFF: return 4.2f;
            case Weapons.SCYTHE: return 4.4f;
            case Weapons.HOVER_BOOTS: return 3.0f;
            case Weapons.SHURIKEN: return 3.4f;
            case Weapons.CROSSBOW: return 3.8f;
            case Weapons.BATTLE_GUITAR: return 4.0f;
            case Weapons.TRIDENT: return 3.8f;
            case Weapons.PORTAL_GUN: return 3.6f;
            case Weapons.LASER_GUN: return 3.4f;
            case Weapons.FLAIL: return 4.0f;
            case Weapons.CARDS: return 3.1f;
            case Weapons.PICKAXE: return 3.8f;
            case Weapons.UMBRELLA: return 3.3f;
            case Weapons.SCEPTER: return 4.2f;
            case Weapons.NUNCHUCKS: return 3.0f;
            case Weapons.YOYO: return 3.2f;
            case Weapons.PAINT_BRUSH: return 3.5f;
            case Weapons.CHAINSAW: return 3.6f;
            case Weapons.SNIPER: return 4.0f;
            case Weapons.TITAN_GAUNTLET: return 4.4f;
            case Weapons.WRENCH: return 4.2f;
            case Weapons.FLAMETHROWER: return 3.3f;
            case Weapons.LIGHT_WHEELS: return 3.4f;
            case Weapons.SCROLL: return 3.9f;
            case Weapons.GRIMOIRE: return 3.8f;
            case Weapons.TWINBLADE: return 3.6f;
            case Weapons.TONFA: return 3.1f;
            case Weapons.POTION: return 3.7f;
            case Weapons.BELL: return 3.9f;
            case Weapons.ROCKET: return 4.4f;
            case Weapons.WHIP: return 3.5f;
            case Weapons.METEOR_STAFF: return 3.8f;
            case Weapons.TESLA_COIL: return 3.6f;
            case Weapons.VORTEX_BLADE: return 3.9f;
            default: return 3.5f;
        }
    }

    private static int surfaceDustColor(int style) {
        switch (style) {
            case 1: return 0x99D8B48A; // wood sawdust
            case 2: return 0x99B6C8DF; // steel dust
            case 3: return 0xBBE2FAFF; // ice/crystal frost spray
            default: return 0x99D8D6D0; // stone dust
        }
    }

    private static float weaponMass(int weapon) {
        switch (weapon) {
            case Weapons.HAMMER: return 1.45f;
            case Weapons.SCYTHE:
            case Weapons.FLAIL:
            case Weapons.BELL: return 1.35f;
            case Weapons.PICKAXE: return 1.30f;
            case Weapons.CHAINSAW: return 1.28f;
            case Weapons.BATTLE_GUITAR: return 1.25f;
            case Weapons.TRIDENT: return 1.20f;
            case Weapons.SPEAR: return 1.15f;
            case Weapons.WRENCH:
            case Weapons.TWINBLADE:
            case Weapons.WHIP: return 1.14f;
            case Weapons.PAINT_BRUSH: return 1.08f;
            case Weapons.ENERGY_BLADE: return 1.10f;
            case Weapons.KATANA:
            case Weapons.UMBRELLA: return 0.95f;
            case Weapons.DUAL_SABERS:
            case Weapons.NUNCHUCKS:
            case Weapons.TONFA: return 0.85f;
            case Weapons.BLINK_DAGGER: return 0.80f;
            default: return 1.0f;
        }
    }

    /** Simultaneous melee swings or stick-whips collide steel-on-steel with sparks and recoil. */
    private void resolveBladeClash(Fighter a, Fighter b) {
        boolean aActive = (a.meleeActive() && !a.hitThisSwing) || a.whipSwinging();
        boolean bActive = (b.meleeActive() && !b.hitThisSwing) || b.whipSwinging();
        if (a.dead || b.dead || a.down || b.down
                || !aActive || !bActive
                || (a.hitThisSwing && b.hitThisSwing)
                || a.isFistStyle() || b.isFistStyle()
                || Weapons.DEFS[a.weapon].type != Weapons.MELEE
                || Weapons.DEFS[b.weapon].type != Weapons.MELEE) {
            return;
        }
        float d = minBladePairDistance(a, b);
        if (a.prevWeaponPoseValid && b.prevWeaponPoseValid) {
            float midD = segmentSegmentDistance(
                    (a.prevWeaponHandX + a.handX()) * 0.5f, (a.prevWeaponHandY + a.handY()) * 0.5f,
                    (a.prevWeaponTipX + a.tipX()) * 0.5f, (a.prevWeaponTipY + a.tipY()) * 0.5f,
                    (b.prevWeaponHandX + b.handX()) * 0.5f, (b.prevWeaponHandY + b.handY()) * 0.5f,
                    (b.prevWeaponTipX + b.tipX()) * 0.5f, (b.prevWeaponTipY + b.tipY()) * 0.5f);
            d = Math.min(d, midD);
        }
        if (d > 22f) {
            return;
        }
        a.hitThisSwing = true;
        b.hitThisSwing = true;
        a.whipHitCd = Math.max(a.whipHitCd, 0.25f);
        b.whipHitCd = Math.max(b.whipHitCd, 0.25f);
        float massA = weaponMass(a.weapon);
        float massB = weaponMass(b.weapon);
        float clashPush = (a.swingBoost > 0f || b.swingBoost > 0f) ? 320f : 220f;
        float dir = b.x >= a.x ? 1f : -1f;
        a.vx = -dir * (clashPush * (massB / massA));
        b.vx = dir * (clashPush * (massA / massB));
        a.skillDashT = 0f;
        b.skillDashT = 0f;
        a.skillGroundSafe = false;
        b.skillGroundSafe = false;
        a.impulseT = Math.max(a.impulseT, 0.18f);
        b.impulseT = Math.max(b.impulseT, 0.18f);
        a.wobX -= dir * 2.2f;
        b.wobX += dir * 2.2f;
        if (a.abilityT > 0f) {
            a.abilityT = Math.max(0f, a.abilityT - 0.45f);
        }
        if (b.abilityT > 0f) {
            b.abilityT = Math.max(0f, b.abilityT - 0.45f);
        }
        // Defensive Mastery: clash creates neutral breathing room - reset combo, restore shield, grant momentum
        a.recentShieldT = 0.32f;
        b.recentShieldT = 0.32f;
        a.perfectGuardFlashT = Math.max(a.perfectGuardFlashT, 0.18f);
        b.perfectGuardFlashT = Math.max(b.perfectGuardFlashT, 0.18f);
        a.comboHitsTaken = 0; a.comboResetT = 0f;
        b.comboHitsTaken = 0; b.comboResetT = 0f;
        a.hurtT = Math.max(0f, a.hurtT - 0.06f);
        b.hurtT = Math.max(0f, b.hurtT - 0.06f);
        a.shield = Math.min(a.maxShield, a.shield + 5f);
        b.shield = Math.min(b.maxShield, b.shield + 5f);
        findClashEffectPoint(a, b);
        float mx = clashFxX, my = clashFxY;
        feel.onClash(a.id, b.id, massA, massB, mx, my, dir);
        feel.onParry(a.id);
        feel.onParry(b.id);
        a.captureFeelEcho(feel.impactHold);
        b.captureFeelEcho(feel.impactHold);
        sfxAt(SoundFx.PARRY, mx, 0.95f, 1.0f);
        if (SoundFx.isSciFiWeapon(a.weapon) || SoundFx.isSciFiWeapon(b.weapon)) {
            sfxPitchedAt(SFX_CUE, SoundFx.ZAP, 0.36f, 1.22f, mx);
        }
        fx.sparks(mx, my, 0xFFFFF2A6, 18, 340f);
        fx.sparks(mx, my, 0xFF8FF0FF, 8, 220f);
        fx.ring(mx, my, 0xFFFFE38A, 22, 0.26f);
        // Material/energy reacts on the crossed weapons, never on either body.
        applyWeaponContactProperty(Weapons.impactProperty(a.weapon, 0),
                Weapons.color(a.weapon), mx, my);
        applyWeaponContactProperty(Weapons.impactProperty(b.weapon, 0),
                Weapons.color(b.weapon), mx, my);
        fx.floatText(mx, my - 28f, "CLASH!", 0xFFFFE38A);
        hitStop = 0.045f;
        shake = Math.max(shake, 6.5f);
        vibrate(14);
    }

    /** 2 = head critical, 1 = leg sweep (extra balance break), 0 = torso/arms. */
    private int classifyBodyZone(Fighter f, float x1, float y1, float x2, float y2) {
        if (f.body == null) {
            return 0;
        }
        int bestIdx = Ragdoll.CHEST;
        float bestD = Float.MAX_VALUE;
        for (int i = 0; i < Ragdoll.N; i++) {
            float d = pointSegmentDistance(f.body.x[i], f.body.y[i], x1, y1, x2, y2);
            if (d < bestD) {
                bestD = d;
                bestIdx = i;
            }
        }
        if (bestIdx == Ragdoll.HEAD && bestD <= Fighter.HEAD_RADIUS + 18f) {
            return 2;
        }
        if (bestIdx == Ragdoll.KNEE_L || bestIdx == Ragdoll.KNEE_R
                || bestIdx == Ragdoll.FOOT_L || bestIdx == Ragdoll.FOOT_R) {
            return 1;
        }
        return 0;
    }

    private void resolveMelee(Fighter a, Fighter b) {
        boolean normalSwing = a.meleeActive() && !a.hitThisSwing;
        boolean manualWhip = !normalSwing && a.whipMeleeActive();
        if (a.dead || b.dead || b.iframes > 0f || (!normalSwing && !manualWhip)) {
            return;
        }

        // Collision follows the rendered weapon, not a broad rectangle around
        // the fighter. Every simulated joint is a potential contact point, so
        // aiming above, below or away from a flopped body really matters.
        float hx = a.handX();
        float hy = a.handY();
        float tx = a.tipX();
        float ty = a.tipY();
        float contact = sweptWeaponContactDistance(a, b, hx, hy, tx, ty);
        if (a.weapon == Weapons.DUAL_SABERS || a.weapon == Weapons.TONFA
                || (a.isFistStyle() && normalSwing)) {
            contact = Math.min(contact, weaponContactDistance(
                    b, a.offHandX(), a.offHandY(), a.offTipX(), a.offTipY()));
        } else if (a.hasRearBlade()) {
            contact = Math.min(contact, weaponContactDistance(
                    b, hx, hy, a.rearTipX(), a.rearTipY()));
        }
        if (a.weapon == Weapons.HOVER_BOOTS && normalSwing) {
            float fx = a.footX();
            float fy = a.footY();
            contact = Math.min(contact, weaponContactDistance(
                    b, fx, fy, fx + a.facing * 20f, fy - 4f));
        }
        float hitRadius = (normalSwing && a.skillDashT > 0f) ? 28f : 23f;
        if (contact > hitRadius) {
            return;
        }

        if (normalSwing) {
            a.hitThisSwing = true;
            if (a.skillDashT > 0f) {
                a.vx *= 0.28f;
                a.skillDashT = 0f;
                a.skillGroundSafe = false;
            }
        } else {
            a.whipHitCd = 0.28f;
            a.whipSlashT = 0f;
        }
        Weapons.Def d = Weapons.DEFS[a.weapon];
        float boost = normalSwing ? (a.swingBoost > 0f ? a.swingBoost : 1f) : 0.72f;
        float damage = d.damage * boost;
        boolean shielded = b.shieldOn && b.shield > 0;
        boolean counterStrike = a.counterSurgeT > 0f && !shielded;
        if (counterStrike) {
            damage *= 1.25f;
            a.counterSurgeT = 0f;
        }
        int zone = !shielded && !b.down ? classifyBodyZone(b, hx, hy, tx, ty) : 0;
        if (zone == 2) {
            damage *= 1.20f;
        }
        float poiseScale = (zone == 1 ? 1.32f : 1f) * (a.weapon == Weapons.PICKAXE ? 1.22f : 1f);
        if (shielded && (a.weapon == Weapons.PICKAXE || a.weapon == Weapons.CHAINSAW)) {
            b.shield = Math.max(0.5f, b.shield - (a.weapon == Weapons.CHAINSAW ? 14f : 12f));
        }
        float attackAngle = a.currentWeaponAngle();
        float knockDir = Math.abs(b.x - a.x) > 8f ? (b.x >= a.x ? 1f : -1f)
                : (a.facing >= 0 ? 1f : -1f);
        float forwardCos = Math.max(0.36f, Math.abs((float) Math.cos(attackAngle)));
        float kx = knockDir * forwardCos * d.knock * boost;
        float ky = (float) Math.sin(attackAngle) * d.knock * 0.45f
                - 90f - d.knock * 0.12f;
        b.facing = a.x >= b.x ? 1 : -1;
        float dealt = b.damage(damage, kx, ky, false, poiseScale);
        if (a.weapon == Weapons.TRIDENT && normalSwing && a.swingBoost > 0f && !shielded && dealt > 0f) {
            b.chillT = Math.max(b.chillT, 1.45f);
        }
        recordMeleeHit(a, b, dealt, shielded, hx, hy, tx, ty, kx, ky);
        float ix = (a.x + b.x) * 0.5f;
        float iy = (a.y + b.y) * 0.5f - 4f;
        if (shielded) {
            // Perfect guard already set flash before we got here
            if (b.perfectGuardFlashT > 0.30f) {
                sfxAt(SoundFx.PARRY, ix, 0.96f, 1.06f);
                fx.sparks(ix, iy, 0xFFFFE38A, 20, 360f);
                fx.sparks(ix, iy, 0xFFFFFFFF, 10, 260f);
                fx.ring(ix, iy, 0xFFFFE38A, 32, 0.38f);
                fx.floatText(b.x, b.y - 54f, "PERFECT!", 0xFFFFE38A);
                shake = Math.max(shake, 5f);
                hitStop = 0.032f;
                vibrate(14);
                // Attacker recoil on perfect parry
                a.vx += -knockDir * 160f;
                a.hurtT = Math.max(a.hurtT, 0.08f);
                a.impulseT = Math.max(a.impulseT, 0.12f);
            } else {
                sfxAt(b.shieldBroken ? SoundFx.SHATTER : SoundFx.SHIELD, ix,
                        b.shieldBroken ? 0.96f : 0.84f, b.shieldBroken ? 0.92f : 1.0f);
                if (b.shieldBroken) {
                    sfxPitchedAt(SFX_CUE, SoundFx.ZAP, 0.48f, 1.08f, ix);
                }
                fx.sparks(ix, iy, 0xFF7DE8FF, 16, 280f);
                fx.ring(ix, iy, b.shieldBroken ? 0xFFFF5277 : 0xFF8FF0FF,
                        b.shieldBroken ? 34 : 22, 0.3f);
                if (b.shieldBroken) {
                    fx.floatText(b.x, b.y - 54f, "GUARD BREAK!", 0xFFFF5277);
                    shake = Math.max(shake, 8f);
                } else {
                    shake = Math.max(shake, 3f);
                }
            }
        } else if (dealt > 0f) {
            int hitSfx = SoundFx.impactSoundFor(a.weapon, false, false, false);
            float hitPitch = (zone == 2 ? 1.10f : 1.0f) * (counterStrike ? 0.92f : 1.0f);
            sfxAt(hitSfx, ix, zone == 2 ? 0.98f : 0.88f, hitPitch);
            if (SoundFx.isSciFiWeapon(a.weapon)) {
                sfxPitchedAt(SFX_CUE, SoundFx.LASER, 0.32f, 1.24f, ix);
            }
            fx.sparks(ix, iy, zone == 2 ? 0xFFFFF29E : 0xFFFFE38A, zone == 2 ? 22 : 16, 320f);
            fx.blood(ix, iy, b.accent, 6, kx >= 0f ? 1f : -1f);
            fx.ring(ix, iy, 0xFFFFD166, zone == 2 ? 22 : 16, 0.22f);
            shake = Math.max(shake, zone == 2 ? 7.5f : 6f);
            hitStop = zone == 2 ? 0.055f : 0.045f;
            if (zone == 2 && a.abilityT > 0f) {
                a.abilityT = Math.max(0f, a.abilityT - 0.35f);
            }
            if (counterStrike || zone == 2) {
                fx.floatText(ix, iy - 34f, counterStrike ? "COUNTER!" : "HEADSHOT!",
                        counterStrike ? 0xFF38BDF8 : 0xFFFFE38A);
            }
            applyMeleeImpactProperty(a, b, ix, iy);
            if (a.weapon == Weapons.SCYTHE && !a.dead) {
                float drain = Math.min(a.maxHealth - a.health, 3.5f);
                if (drain > 0.1f) {
                    a.health += drain;
                    fx.sparks(a.x, a.y - 8f, 0xFFC77DFF, 6, 120f);
                }
            }
        }
        if (b.health <= 0f) {
            fx.ring(b.x, b.y, 0xFFFF5D5D, 40, 0.5f);
            shake = 12f;
        }
    }

    /**
     * Minimum body distance across the blade's segment over the previous frame.
     * Sampling the interpolated segment catches quick slashes and dash attacks
     * that would otherwise tunnel between two 60 Hz collision checks.
     */
    private float sweptWeaponContactDistance(Fighter attacker, Fighter target,
                                             float hx, float hy, float tx, float ty) {
        if (!attacker.prevWeaponPoseValid) {
            return weaponContactDistance(target, hx, hy, tx, ty);
        }
        float best = Float.MAX_VALUE;
        final int samples = 6;
        for (int i = 0; i <= samples; i++) {
            float t = i / (float) samples;
            float shx = attacker.prevWeaponHandX
                    + (hx - attacker.prevWeaponHandX) * t;
            float shy = attacker.prevWeaponHandY
                    + (hy - attacker.prevWeaponHandY) * t;
            float stx = attacker.prevWeaponTipX
                    + (tx - attacker.prevWeaponTipX) * t;
            float sty = attacker.prevWeaponTipY
                    + (ty - attacker.prevWeaponTipY) * t;
            best = Math.min(best, weaponContactDistance(target, shx, shy, stx, sty));
        }
        return best;
    }

    /** Minimum distance from a fighter's body to the current weapon segment. */
    private float weaponContactDistance(Fighter f, float x1, float y1, float x2, float y2) {
        if (f.body == null) {
            return pointSegmentDistance(f.x, f.y - 6f, x1, y1, x2, y2);
        }
        float best = Float.MAX_VALUE;
        for (int i = 0; i < Ragdoll.N; i++) {
            best = Math.min(best, pointSegmentDistance(
                    f.body.x[i], f.body.y[i], x1, y1, x2, y2));
        }
        return best;
    }

    /** Swept projectile test against the active shield dome, torso, or ragdoll joints. */
    private float projectileContactT(Fighter f, Projectile p) {
        if (f.shieldOn && f.shield > 0f) {
            float cy = f.body != null
                    ? (f.body.y[Ragdoll.CHEST] + f.body.y[Ragdoll.HIPS]) * 0.5f
                    : (f.y - 6f);
            float cx = f.body != null
                    ? (f.body.x[Ragdoll.CHEST] + f.body.x[Ragdoll.HIPS]) * 0.5f
                    : f.x;
            return Projectile.segmentCircleEntry(p.prevX, p.prevY, p.x, p.y,
                    cx, cy, p.r + 47f);
        }
        if (f.body == null) {
            return Projectile.segmentCircleEntry(p.prevX, p.prevY, p.x, p.y,
                    f.x, f.y - 6f, p.r + 24f);
        }
        float first = Float.MAX_VALUE;
        for (int i = 0; i < Ragdoll.N; i++) {
            float t = Projectile.segmentCircleEntry(p.prevX, p.prevY, p.x, p.y,
                    f.body.x[i], f.body.y[i], p.r + f.body.collisionRadius(i));
            if (t >= 0f) {
                first = Math.min(first, t);
            }
        }
        return first == Float.MAX_VALUE ? -1f : first;
    }

    private float pointSegmentDistance(float px, float py,
                                       float x1, float y1, float x2, float y2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len2 = dx * dx + dy * dy;
        float t = len2 < 0.001f ? 0f
                : ((px - x1) * dx + (py - y1) * dy) / len2;
        t = Math.max(0f, Math.min(1f, t));
        float qx = x1 + dx * t;
        float qy = y1 + dy * t;
        float ox = px - qx;
        float oy = py - qy;
        return (float) Math.sqrt(ox * ox + oy * oy);
    }

    private float segmentSegmentDistance(float ax1, float ay1, float ax2, float ay2,
                                         float bx1, float by1, float bx2, float by2) {
        if (segmentsIntersect(ax1, ay1, ax2, ay2, bx1, by1, bx2, by2)) {
            return 0f;
        }
        float d1 = Math.min(pointSegmentDistance(ax1, ay1, bx1, by1, bx2, by2),
                pointSegmentDistance(ax2, ay2, bx1, by1, bx2, by2));
        float d2 = Math.min(pointSegmentDistance(bx1, by1, ax1, ay1, ax2, ay2),
                pointSegmentDistance(bx2, by2, ax1, ay1, ax2, ay2));
        return Math.min(d1, d2);
    }

    private static boolean segmentsIntersect(float ax1, float ay1, float ax2, float ay2,
                                             float bx1, float by1, float bx2, float by2) {
        float d1 = cross(bx2 - bx1, by2 - by1, ax1 - bx1, ay1 - by1);
        float d2 = cross(bx2 - bx1, by2 - by1, ax2 - bx1, ay2 - by1);
        float d3 = cross(ax2 - ax1, ay2 - ay1, bx1 - ax1, by1 - ay1);
        float d4 = cross(ax2 - ax1, ay2 - ay1, bx2 - ax1, by2 - ay1);
        return ((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f))
                && ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f));
    }

    private static float cross(float ux, float uy, float vx, float vy) {
        return ux * vy - uy * vx;
    }

    /** Nearest point between visible blade segments, used solely to place FX. */
    private void findClashEffectPoint(Fighter a, Fighter b) {
        clashFxBest = Float.MAX_VALUE;
        clashFxX = (a.tipX() + b.tipX()) * 0.5f;
        clashFxY = (a.tipY() + b.tipY()) * 0.5f;
        accumulateClashAgainst(a.handX(), a.handY(), a.tipX(), a.tipY(), b);
        if (a.weapon == Weapons.DUAL_SABERS || a.weapon == Weapons.TONFA) {
            accumulateClashAgainst(a.offHandX(), a.offHandY(), a.offTipX(), a.offTipY(), b);
        } else if (a.hasRearBlade()) {
            accumulateClashAgainst(a.handX(), a.handY(), a.rearTipX(), a.rearTipY(), b);
        }
        if (a.prevWeaponPoseValid && b.prevWeaponPoseValid) {
            accumulateClashPair((a.prevWeaponHandX + a.handX()) * 0.5f,
                    (a.prevWeaponHandY + a.handY()) * 0.5f,
                    (a.prevWeaponTipX + a.tipX()) * 0.5f,
                    (a.prevWeaponTipY + a.tipY()) * 0.5f,
                    (b.prevWeaponHandX + b.handX()) * 0.5f,
                    (b.prevWeaponHandY + b.handY()) * 0.5f,
                    (b.prevWeaponTipX + b.tipX()) * 0.5f,
                    (b.prevWeaponTipY + b.tipY()) * 0.5f);
        }
    }

    private void accumulateClashAgainst(float ax, float ay, float tx, float ty, Fighter b) {
        accumulateClashPair(ax, ay, tx, ty, b.handX(), b.handY(), b.tipX(), b.tipY());
        if (b.weapon == Weapons.DUAL_SABERS || b.weapon == Weapons.TONFA) {
            accumulateClashPair(ax, ay, tx, ty, b.offHandX(), b.offHandY(), b.offTipX(), b.offTipY());
        } else if (b.hasRearBlade()) {
            accumulateClashPair(ax, ay, tx, ty, b.handX(), b.handY(), b.rearTipX(), b.rearTipY());
        }
    }

    private void accumulateClashPair(float ax, float ay, float bx, float by,
                                     float cx, float cy, float dx, float dy) {
        float ux = bx - ax, uy = by - ay, vx = dx - cx, vy = dy - cy;
        float denom = ux * vy - uy * vx;
        if (Math.abs(denom) > 0.0001f) {
            float wx = cx - ax, wy = cy - ay;
            float t = (wx * vy - wy * vx) / denom;
            float u = (wx * uy - wy * ux) / denom;
            if (t >= 0f && t <= 1f && u >= 0f && u <= 1f) {
                clashFxBest = 0f;
                clashFxX = ax + ux * t;
                clashFxY = ay + uy * t;
                return;
            }
        }
        accumulateClashEndpoint(ax, ay, cx, cy, dx, dy);
        accumulateClashEndpoint(bx, by, cx, cy, dx, dy);
        accumulateClashEndpoint(cx, cy, ax, ay, bx, by);
        accumulateClashEndpoint(dx, dy, ax, ay, bx, by);
    }

    private void accumulateClashEndpoint(float px, float py, float ax, float ay, float bx, float by) {
        float dx = bx - ax, dy = by - ay, d2 = dx * dx + dy * dy;
        float t = d2 < 0.001f ? 0f : ((px - ax) * dx + (py - ay) * dy) / d2;
        t = Math.max(0f, Math.min(1f, t));
        float qx = ax + dx * t, qy = ay + dy * t;
        float ex = px - qx, ey = py - qy, distance = ex * ex + ey * ey;
        if (distance < clashFxBest) {
            clashFxBest = distance;
            clashFxX = (px + qx) * 0.5f;
            clashFxY = (py + qy) * 0.5f;
        }
    }

    private float minBladePairDistance(Fighter a, Fighter b) {
        float best = minSingleToFighterBlade(a.handX(), a.handY(), a.tipX(), a.tipY(), b);
        if (a.weapon == Weapons.DUAL_SABERS || a.weapon == Weapons.TONFA) {
            best = Math.min(best, minSingleToFighterBlade(
                    a.offHandX(), a.offHandY(), a.offTipX(), a.offTipY(), b));
        } else if (a.hasRearBlade()) {
            best = Math.min(best, minSingleToFighterBlade(
                    a.handX(), a.handY(), a.rearTipX(), a.rearTipY(), b));
        }
        return best;
    }

    private float minSingleToFighterBlade(float ax0, float ay0, float ax1, float ay1,
                                          Fighter b) {
        float best = segmentSegmentDistance(ax0, ay0, ax1, ay1,
                b.handX(), b.handY(), b.tipX(), b.tipY());
        if (b.weapon == Weapons.DUAL_SABERS || b.weapon == Weapons.TONFA) {
            best = Math.min(best, segmentSegmentDistance(ax0, ay0, ax1, ay1,
                    b.offHandX(), b.offHandY(), b.offTipX(), b.offTipY()));
        } else if (b.hasRearBlade()) {
            best = Math.min(best, segmentSegmentDistance(ax0, ay0, ax1, ay1,
                    b.handX(), b.handY(), b.rearTipX(), b.rearTipY()));
        }
        return best;
    }

    /** Distance from the projectile at segment time t to the visible blade pose at t. */
    private float bladeShotDistanceAt(Fighter defender, Projectile p, float t, boolean activeSwing) {
        float px = p.prevX + (p.x - p.prevX) * t;
        float py = p.prevY + (p.y - p.prevY) * t;
        float hx = defender.handX(), hy = defender.handY();
        float tx = defender.tipX(), ty = defender.tipY();
        if (defender.prevWeaponPoseValid) {
            hx = defender.prevWeaponHandX + (hx - defender.prevWeaponHandX) * t;
            hy = defender.prevWeaponHandY + (hy - defender.prevWeaponHandY) * t;
            tx = defender.prevWeaponTipX + (tx - defender.prevWeaponTipX) * t;
            ty = defender.prevWeaponTipY + (ty - defender.prevWeaponTipY) * t;
        }
        float best = pointSegmentDistance(px, py, hx, hy, tx, ty);
        if (defender.weapon == Weapons.DUAL_SABERS || defender.weapon == Weapons.TONFA) {
            best = Math.min(best, pointSegmentDistance(px, py,
                    defender.offHandX(), defender.offHandY(),
                    defender.offTipX(), defender.offTipY()));
        } else if (defender.hasRearBlade()) {
            best = Math.min(best, pointSegmentDistance(px, py,
                    hx, hy, defender.rearTipX(), defender.rearTipY()));
        }
        // During an active swing or downward torso chop, include the chest-to-tip
        // guard line so torso bullets cannot slip between shoulder and hilt.
        if (activeSwing) {
            float chestX = defender.body != null ? defender.body.x[Ragdoll.CHEST] : defender.x;
            float chestY = defender.body != null ? defender.body.y[Ragdoll.CHEST] : (defender.y - 13f);
            best = Math.min(best, pointSegmentDistance(px, py, chestX, chestY, tx, ty));
        }
        return best;
    }

    /** Returns first blade contact on the projectile segment, or -1. */
    private float deflectionContactT(Fighter foe, Projectile p) {
        if (p.dead || p.damage <= 0f || foe.dead || foe.down || p.owner == foe.id
                || p.special == 14 || foe.isFistStyle()
                || Weapons.DEFS[foe.weapon].type != Weapons.MELEE) {
            return -1f;
        }
        boolean activeSwing = foe.activeBladeParry();
        boolean canPassiveClang = p.special == 0 || p.special == 7 || p.special == 8
                || p.special == 12 || p.special == 15;
        if (!activeSwing && (foe.shieldOn || !canPassiveClang
                || foe.passiveBlockCd > 0f || (p.vx * foe.facing) >= 0f)) {
            return -1f;
        }
        float radius = p.r + (activeSwing ? 22f : 6.5f);
        if (bladeShotDistanceAt(foe, p, 0f, activeSwing) <= radius) return 0f;
        final int samples = 16;
        float previous = 0f;
        for (int i = 1; i <= samples; i++) {
            float t = i / (float) samples;
            if (bladeShotDistanceAt(foe, p, t, activeSwing) <= radius) {
                float lo = previous, hi = t;
                for (int j = 0; j < 7; j++) {
                    float mid = (lo + hi) * 0.5f;
                    if (bladeShotDistanceAt(foe, p, mid, activeSwing) <= radius) hi = mid;
                    else lo = mid;
                }
                return hi;
            }
            previous = t;
        }
        return -1f;
    }

    /**
     * Realistic melee projectile defense:
     * 1) Actively swinging OR stick-whipping (including downward torso chops!) a
     *    Sword / Dual Sabers / Energy Blade deflects shots back toward the threat;
     *    Spear / Hammer shatters them (and bats bombs back).
     * 2) Even while merely holding a melee blade toward an incoming bullet or
     *    arrow, shots that hit the physical steel blade ricochet off harmlessly.
     */
    private boolean tryDeflectShot(Fighter foe, Projectile p) {
        if (p.dead || p.damage <= 0f || foe.dead || foe.down || p.owner == foe.id) {
            return false;
        }
        // Flame streams wrap around thin melee blades — require energy shield or spacing.
        if (p.special == 14) {
            return false;
        }
        if (foe.isFistStyle() || Weapons.DEFS[foe.weapon].type != Weapons.MELEE) {
            return false;
        }
        boolean activeSwing = foe.activeBladeParry();
        float bx = (foe.handX() + foe.tipX()) * 0.5f;
        float by = (foe.handY() + foe.tipY()) * 0.5f;

        if (activeSwing) {
            feel.onParry(foe.id);
            applyProjectilePropertyContact(foe, p, PROPERTY_CONTACT_BLADE, false);
            // Gravitational singularities collapse immediately when struck by a blade.
            // The parrying fighter is excluded from this one collapse event;
            // exposed nearby fighters still receive its ordinary radial result.
            if (p.special == 9) {
                p.x = bx;
                p.y = by;
                implodeSingularity(p, null, foe.id);
                p.dead = true;
                return true;
            }
            // Glass alchemist flasks shatter on blade contact rather than bouncing back intact.
            if (p.special == 18) {
                p.x = bx;
                p.y = by;
                shatterPotion(p, true, foe.id);
                p.dead = true;
                return true;
            }
            // Tethered Yo-Yos & Boomerangs get knocked back onto their return arc without stealing string ownership!
            if (p.special == 3 || p.special == 10) {
                sfxAt(SoundFx.PARRY, bx, 0.88f, 1.15f);
                fx.sparks(bx, by, 0xFFFFE38A, 14, 260f);
                p.returning = true;
                p.hitThisPass = true;
                p.vx = -p.vx * 0.55f;
                p.vy = -120f;
                return true;
            }
            // Heavy tethered Chain Hooks get batted off course harmlessly rather than hijacked.
            if (p.special == 4) {
                sfxAt(SoundFx.PARRY, bx, 0.90f, 0.92f);
                fx.sparks(bx, by, 0xFFFFE38A, 14, 260f);
                p.damage = 0f;
                p.vx = -p.vx * 0.35f;
                p.vy = -240f;
                p.life = 0.14f;
                p.deflected = true;
                return true;
            }

            Fighter shooter = fighters[Math.max(0, Math.min(3, p.owner))];
            // Keep impact near the bullet's height clamped onto the blade span
            // so overhead/downward arcs reflect cleanly from chest height.
            float minBy = Math.min(foe.y - 22f, Math.min(foe.handY(), foe.tipY()));
            float maxBy = Math.max(foe.y + 16f, Math.max(foe.handY(), foe.tipY()));
            float iy = Math.max(minBy, Math.min(maxBy, p.y));
            p.x = bx;
            p.y = iy;
            p.prevX = bx;
            p.prevY = iy;
            // Face the incoming shot when parrying it!
            int threatDir = p.vx >= 0f ? -1 : 1;
            foe.facing = threatDir;
            float rdx = (Math.abs(foe.aimX) > 0.24f && (foe.aimX * threatDir) > 0f)
                    ? foe.aimX : threatDir;
            // A downward defensive torso chop reflects forward toward the shooter,
            // not into the floor at the defender's own feet.
            float rdy = foe.aimY > 0.30f ? 0.04f
                    : (Math.abs(foe.aimY) > 0.18f ? foe.aimY : 0f);
            if (!shooter.dead && ((shooter.x - p.x) * rdx) > 0f && Math.abs(rdy) < 0.55f) {
                float tx = shooter.x - p.x;
                float ty = (shooter.y - 6f) - p.y;
                float tLen = (float) Math.sqrt(tx * tx + ty * ty);
                if (tLen > 1f) {
                    rdx = rdx * 0.38f + (tx / tLen) * 0.62f;
                    rdy = rdy * 0.38f + (ty / tLen) * 0.62f;
                }
            }
            float len = (float) Math.sqrt(rdx * rdx + rdy * rdy);
            if (len < 0.01f) {
                rdx = foe.facing;
                rdy = 0f;
            } else {
                rdx /= len;
                rdy /= len;
            }
            sfxAt(SoundFx.PARRY, bx, 0.92f, 1.12f);
            fx.sparks(bx, iy, 0xFFFFF2A6, 16, 320f);
            fx.sparks(bx, iy, 0xFF6BF8FF, 10, 240f);
            fx.ring(bx, iy, 0xFF7BFFFF, 20, 0.25f);
            shake = Math.max(shake, 4.5f);
            hitStop = Math.max(hitStop, 0.025f);
            vibrate(10);
            if (foe.abilityT > 0f) {
                foe.abilityT = Math.max(0f, foe.abilityT - 0.65f);
            }

            if (p.special == 1 || p.special == 19) {
                p.owner = foe.id;
                p.vx = rdx * 620f;
                p.vy = Math.min(-220f, rdy * 420f - 180f);
                p.deflected = true;
            } else if (foe.weapon == Weapons.SWORD
                    || foe.weapon == Weapons.KATANA
                    || foe.weapon == Weapons.UMBRELLA
                    || foe.weapon == Weapons.DUAL_SABERS
                    || foe.weapon == Weapons.WHIP
                    || foe.weapon == Weapons.TWINBLADE
                    || foe.weapon == Weapons.VORTEX_BLADE
                    || foe.weapon == Weapons.ENERGY_BLADE) {
                float spd = Math.max(560f,
                        (float) Math.sqrt(p.vx * p.vx + p.vy * p.vy) * 0.90f);
                p.owner = foe.id;
                p.vx = rdx * spd;
                p.vy = rdy * spd;
                p.angle = (float) Math.atan2(p.vy, p.vx);
                p.damage *= 0.85f;
                p.timer = 0f;
                p.returning = false;
                p.hitCount = 0;
                p.hitThisPass = false;
                p.deflected = true;
                p.life = Math.max(p.life, 1.1f);
            } else {
                p.damage = 0f;
                p.owner = foe.id;
                p.vx = -p.vx * 0.30f;
                p.vy = -280f;
                p.life = 0.14f;
                p.deflected = true;
            }
            return true;
        }

        // Held-blade steel guard: carrying a blade toward incoming small-arms fire can
        // occasionally catch a direct hit right on the steel blade (2.15s cooldown).
        boolean canPassiveClang = p.special == 0 || p.special == 7 || p.special == 8
                || p.special == 12 || p.special == 15;
        if (!activeSwing && !foe.shieldOn && canPassiveClang
                && foe.passiveBlockCd <= 0f && (p.vx * foe.facing) < 0f) {
            applyProjectilePropertyContact(foe, p, PROPERTY_CONTACT_BLADE, false);
            foe.passiveBlockCd = 2.15f;
            float pushSign = p.vx >= 0f ? 1f : -1f;
            foe.vx += pushSign * 30f;
            foe.wobX -= pushSign * 0.85f;
            foe.limp = Math.min(0.24f, foe.limp + 0.08f);
            sfxAt(SoundFx.PARRY, bx, 0.78f, 1.24f);
            fx.sparks(bx, by, 0xFFFFE38A, 12, 260f);
            p.x = bx;
            p.y = by;
            p.prevX = bx;
            p.prevY = by;
            p.damage = 0f;
            p.owner = foe.id;
            p.vx = -p.vx * 0.32f;
            p.vy = -270f;
            p.life = 0.14f;
            p.deflected = true;
            return true;
        }
        return false;
    }

    /**
     * Resolves hostile projectile pairs on their relative swept segments before
     * the ordinary world/body pass. Events are insertion-sorted by contact time
     * so a shot can win an early clash and still hit a later wall, blade or body.
     */
    private void resolveProjectileClashes(int count, float dt) {
        shotClashCount = 0;
        for (int i = 0; i < count; i++) {
            Projectile p = shots.get(i);
            p.clashWorldT = canProjectileClash(p) ? earliestNonProjectileContactT(p) : -1f;
        }
        for (int i = 0; i < count; i++) {
            Projectile a = shots.get(i);
            if (!canProjectileClash(a)) continue;
            for (int j = i + 1; j < count; j++) {
                Projectile b = shots.get(j);
                if (!canProjectileClash(b) || !hostileProjectileTeams(a, b)
                        || !projectileBehaviorsCanClash(a, b)) {
                    continue;
                }
                float t = projectilePairContactT(a, b);
                // An exact tie belongs to the existing world/body resolver;
                // projectile pairs only pre-empt chronologically later contacts.
                if (t < 0f || t >= a.clashWorldT || t >= b.clashWorldT) {
                    continue;
                }
                insertShotClash(i, j, t);
            }
        }

        for (int e = 0; e < shotClashCount; e++) {
            Projectile a = shots.get(shotClashA[e]);
            Projectile b = shots.get(shotClashB[e]);
            if (!canProjectileClash(a) || !canProjectileClash(b)
                    || !hostileProjectileTeams(a, b)
                    || !projectileBehaviorsCanClash(a, b)) {
                continue;
            }
            float t = shotClashT[e];
            float ax = a.prevX + (a.x - a.prevX) * t;
            float ay = a.prevY + (a.y - a.prevY) * t;
            float bx = b.prevX + (b.x - b.prevX) * t;
            float by = b.prevY + (b.y - b.prevY) * t;
            float ix = (ax + bx) * 0.5f;
            float iy = (ay + by) * 0.5f;
            resolveProjectileClash(a, b, ix, iy, t, dt);
        }
    }

    private boolean canProjectileClash(Projectile p) {
        return !p.dead && p.damage > 0f && p.special != 13
                && p.clashPower > 0 && p.clashCooldown <= 0f;
    }

    private boolean hostileProjectileTeams(Projectile a, Projectile b) {
        if (a.owner == b.owner) return false;
        if (a.owner >= 0 && a.owner < activeFighterCount
                && b.owner >= 0 && b.owner < activeFighterCount) {
            return fighters[a.owner].team != fighters[b.owner].team;
        }
        return true;
    }

    private boolean projectileBehaviorsCanClash(Projectile a, Projectile b) {
        if (fireFrostOpposition(a, b)) return true;
        return a.clashBehavior != Weapons.CLASH_PHASING
                && b.clashBehavior != Weapons.CLASH_PHASING;
    }

    private boolean fireFrostOpposition(Projectile a, Projectile b) {
        return (a.clashElement == Weapons.ELEMENT_FIRE
                && b.clashElement == Weapons.ELEMENT_FROST)
                || (a.clashElement == Weapons.ELEMENT_FROST
                && b.clashElement == Weapons.ELEMENT_FIRE);
    }

    private float projectilePairContactT(Projectile a, Projectile b) {
        float x0 = a.prevX - b.prevX;
        float y0 = a.prevY - b.prevY;
        float x1 = a.x - b.x;
        float y1 = a.y - b.y;
        float radius = a.r + b.r;
        return Projectile.segmentCircleEntry(x0, y0, x1, y1, 0f, 0f, radius);
    }

    private void insertShotClash(int a, int b, float t) {
        ensureShotClashCapacity(shotClashCount + 1);
        int at = shotClashCount;
        while (at > 0) {
            int prev = at - 1;
            if (shotClashT[prev] < t
                    || (shotClashT[prev] == t && (shotClashA[prev] < a
                    || (shotClashA[prev] == a && shotClashB[prev] <= b)))) {
                break;
            }
            shotClashA[at] = shotClashA[prev];
            shotClashB[at] = shotClashB[prev];
            shotClashT[at] = shotClashT[prev];
            at--;
        }
        shotClashA[at] = a;
        shotClashB[at] = b;
        shotClashT[at] = t;
        shotClashCount++;
    }

    private void ensureShotClashCapacity(int wanted) {
        if (wanted <= shotClashA.length) return;
        int size = Math.max(wanted, shotClashA.length * 2);
        int[] nextA = new int[size];
        int[] nextB = new int[size];
        float[] nextT = new float[size];
        System.arraycopy(shotClashA, 0, nextA, 0, shotClashCount);
        System.arraycopy(shotClashB, 0, nextB, 0, shotClashCount);
        System.arraycopy(shotClashT, 0, nextT, 0, shotClashCount);
        shotClashA = nextA;
        shotClashB = nextB;
        shotClashT = nextT;
    }

    /** Existing non-projectile events bound the pair pre-pass on the same segment. */
    private float earliestNonProjectileContactT(Projectile p) {
        if (p.dead) return -1f;
        float first = Float.MAX_VALUE;
        if (p.bumperCd <= 0f) {
            for (int i = 0, n = arena.bumpers.size(); i < n; i++) {
                Maps.Bumper b = arena.bumpers.get(i);
                float t = Projectile.segmentCircleEntry(p.prevX, p.prevY, p.x, p.y,
                        b.x, b.y, b.r + p.r);
                if (t >= 0f) first = Math.min(first, t);
            }
        }
        if (p.portalCd <= 0f) {
            for (int i = 0, n = arena.portals.size(); i < n; i++) {
                Maps.PortalPair pair = arena.portals.get(i);
                float at = Projectile.segmentCircleEntry(p.prevX, p.prevY, p.x, p.y,
                        pair.ax, pair.ay, 28f);
                float bt = Projectile.segmentCircleEntry(p.prevX, p.prevY, p.x, p.y,
                        pair.bx, pair.by, 28f);
                if (at >= 0f) first = Math.min(first, at);
                if (bt >= 0f) first = Math.min(first, bt);
            }
        }
        if (!(p.returning && (p.special == 3 || p.special == 4 || p.special == 10))) {
            for (int i = 0, n = arena.platforms.size(); i < n; i++) {
                float t = Projectile.segmentRectEntry(arena.platforms.get(i).r,
                        p.prevX, p.prevY, p.x, p.y, p.r);
                if (t >= 0f) first = Math.min(first, t);
            }
        }
        if (p.damage > 0f) {
            for (int i = 0; i < barrels.length; i++) {
                Barrel barrel = barrels[i];
                if (!barrel.active) continue;
                float t = Projectile.segmentCircleEntry(p.prevX, p.prevY, p.x, p.y,
                        barrel.x, barrel.y - 22f, p.r + 25f);
                if (t >= 0f) first = Math.min(first, t);
            }
        }

        Fighter self = fighters[Math.max(0, Math.min(3, p.owner))];
        boolean baseCanHit = p.damage > 0f
                && ((p.special != 3 && p.special != 10)
                || (!p.hitThisPass && p.hitCount < 2))
                && (p.special != 8 || p.hitCount < 2);
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter candidate = fighters[i];
            if (candidate.team == self.team) continue;
            if (baseCanHit && !candidate.dead && p.owner != candidate.id
                    && !(p.special == 8 && candidate.id == p.lastHitId)
                    && !(candidate.iframes > 0f && (p.special != 1 || candidate.evadeT > 0f))) {
                float t = projectileContactT(candidate, p);
                if (t >= 0f) first = Math.min(first, t);
            }
            float deflectT = deflectionContactT(candidate, p);
            if (deflectT >= 0f) first = Math.min(first, deflectT);
        }
        return first;
    }

    private void resolveProjectileClash(Projectile a, Projectile b,
                                        float x, float y, float eventT, float dt) {
        if (fireFrostOpposition(a, b)) {
            fx.dust(x, y, 0xCCF8FAFC, 12, 72f);
            fx.sparks(x, y, 0xFFBAE6FD, 12, 180f);
            fx.ring(x, y, 0xFFF8FAFC, 24f, 0.30f);
            sfxAt(SoundFx.SHATTER, x, 0.82f, 1.05f);
            depleteClashProjectile(a, b.owner, x, y, eventT, dt, true);
            depleteClashProjectile(b, a.owner, x, y, eventT, dt, true);
            return;
        }

        int aPower = a.clashPower;
        int bPower = b.clashPower;
        fx.sparks(x, y, a.color, 8 + bPower * 2, 190f + 24f * aPower);
        fx.sparks(x, y, b.color, 8 + aPower * 2, 190f + 24f * bPower);
        fx.ring(x, y, 0xFFFFFFFF, 15f + 3f * Math.max(aPower, bPower), 0.22f);
        sfxAt(SoundFx.PARRY, x, 0.78f, 1.18f);
        shake = Math.max(shake, 1.5f + Math.max(aPower, bPower));

        if (aPower == bPower) {
            // mid-air projectile-vs-projectile clash shown with sparks + ring only
            int aOwner = a.owner;
            int bOwner = b.owner;
            depleteClashProjectile(a, bOwner, x, y, eventT, dt, false);
            depleteClashProjectile(b, aOwner, x, y, eventT, dt, false);
            return;
        }

        Projectile winner = aPower > bPower ? a : b;
        Projectile loser = winner == a ? b : a;
        int consumed = loser.clashPower;
        winner.clashPower = Math.max(0, winner.clashPower - consumed);
        winner.damage *= Math.max(0.35f, 1f - 0.15f * consumed);
        if (winner.clashBehavior == Weapons.CLASH_ABSORBING) {
            fx.ring(x, y, 0xFFB5179E, 28f, 0.28f);
        }
        depleteClashProjectile(loser, winner.owner, x, y, eventT, dt, false);
    }

    private void depleteClashProjectile(Projectile p, int counterOwner,
                                        float x, float y, float eventT, float dt,
                                        boolean suppressVolatile) {
        p.clashPower = 0;
        p.x = x;
        p.y = y;
        if (p.clashBehavior == Weapons.CLASH_RETURNING
                || p.clashBehavior == Weapons.CLASH_TETHERED) {
            p.prevX = x;
            p.prevY = y;
            p.returning = true;
            p.hitThisPass = true;
            p.damage = 0f;
            p.life = Math.max(p.life,
                    p.clashBehavior == Weapons.CLASH_TETHERED ? 1.25f : 0.80f);
            p.clashCooldown = 0.12f;
            return;
        }
        if (p.clashBehavior == Weapons.CLASH_VOLATILE && !suppressVolatile) {
            float timerAtContact = p.timer - dt + dt * eventT;
            if (timerAtContact >= volatileArmTime(p)) {
                counterDetonate(p, counterOwner);
            } else {
                p.dead = true;
                fx.dust(x, y, 0xAA94A3B8, 6, 48f);
            }
            return;
        }
        if (p.clashBehavior == Weapons.CLASH_ABSORBING) {
            implodeSingularity(p, null);
        }
        p.dead = true;
    }

    private float volatileArmTime(Projectile p) {
        if (p.weapon == Weapons.ROCKET) return 0.12f;
        if (p.weapon == Weapons.POTION) return 0.16f;
        if (p.weapon == Weapons.METEOR_STAFF) return 0.20f;
        return 0.18f;
    }

    /** Reduced hostile blast credited to the projectile that intercepted the payload. */
    private void counterDetonate(Projectile p, int counterOwner) {
        p.owner = Math.max(0, Math.min(3, counterOwner));
        p.dead = true;
        sfxAt(SoundFx.EXPLODE, p.x, 0.90f, 1.10f);
        fx.ring(p.x, p.y, p.color, 38f, 0.38f);
        fx.ring(p.x, p.y, 0xFFFFE38A, 21f, 0.28f);
        fx.sparks(p.x, p.y, p.color, 20, 330f);
        shake = Math.max(shake, 7f);
        Fighter owner = fighters[p.owner];
        float maxDamage = Math.max(4f, p.damage * 0.45f);
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (f.dead || f.iframes > 0f || f == owner || f.team == owner.team) continue;
            float dx = f.x - p.x;
            float dy = (f.y - 6f) - p.y;
            float d = (float) Math.hypot(dx, dy);
            if (d < 86f) {
                float strength = 1f - d / 86f;
                boolean shielded = f.shieldOn && f.shield > 0f;
                float dealt = f.damage(maxDamage * (0.35f + strength * 0.65f),
                        (dx >= 0f ? 1f : -1f) * (120f + 230f * strength),
                        -70f - 150f * strength, false);
                recordProjectileHit(owner, f, dealt, shielded, p, true);
                if (shielded) {
                    applyProjectilePropertyContact(f, p, PROPERTY_CONTACT_SHIELD, false);
                } else if (dealt > 0f) {
                    applyProjectilePropertyContact(f, p, PROPERTY_CONTACT_BODY, false);
                }
            }
        }
        for (int i = 0; i < barrels.length; i++) {
            Barrel b = barrels[i];
            if (b.active && Math.hypot(b.x - p.x, (b.y - 16f) - p.y) < 86f) {
                detonateBarrel(b, p.owner);
            }
        }
    }

    /**
     * Single property gate for projectile contacts. A BODY event may attach a
     * status; SHIELD and BLADE are surface-only and can never mutate body state.
     */
    private void applyProjectilePropertyContact(Fighter target, Projectile p,
                                                int contact, boolean announce) {
        if (contact == PROPERTY_CONTACT_SHIELD) {
            applyShieldImpactProperty(target, p);
        } else if (contact == PROPERTY_CONTACT_BLADE) {
            applyWeaponContactProperty(p.impactProperty, p.color, p.x, p.y);
        } else if (contact == PROPERTY_CONTACT_BODY) {
            Fighter source = fighters[Math.max(0, Math.min(3, p.owner))];
            applyProjectileBodyProperty(source, target, p, announce);
        }
    }

    /** Property-specific contact punctuation that never writes fighter state. */
    private void applyWeaponContactProperty(int property, int color, float x, float y) {
        switch (property) {
            case Weapons.IMPACT_ACID:
                fx.sparks(x, y, 0xFF7CFF4F, 6, 150f);
                fx.dust(x, y, 0xAAC4F052, 3, 32f);
                break;
            case Weapons.IMPACT_FIRE:
                fx.sparks(x, y, 0xFFFFEA70, 7, 185f);
                fx.dust(x, y, 0x995B443A, 2, 26f);
                break;
            case Weapons.IMPACT_FROST:
                fx.ring(x, y, 0xFFBAE6FD, 17f, 0.20f);
                fx.sparks(x, y, 0xFFE0F2FE, 7, 145f);
                break;
            case Weapons.IMPACT_VOLT:
                fx.ring(x, y, 0xFF22D3EE, 18f, 0.18f);
                fx.sparks(x, y, 0xFFFACC15, 8, 210f);
                break;
            case Weapons.IMPACT_VOID:
                fx.ring(x, y, 0xFFB5179E, 21f, 0.22f);
                break;
            case Weapons.IMPACT_PAINT:
                fx.sparks(x, y, color, 9, 155f);
                break;
            case Weapons.IMPACT_PLASMA:
                fx.ring(x, y, color, 16f, 0.17f);
                fx.sparks(x, y, 0xFFFFFFFF, 7, 220f);
                break;
            case Weapons.IMPACT_EXPLOSIVE:
                // A successful bat/parry does not detonate the live payload.
                fx.sparks(x, y, 0xFFFFD166, 6, 175f);
                break;
            case Weapons.IMPACT_SONIC:
                fx.ring(x, y, 0xFFFDE68A, 22f, 0.23f);
                break;
            default:
                break;
        }
    }

    /** A shield receives a contextual contact reaction, but keeps residue off the fighter. */
    private void applyShieldImpactProperty(Fighter target, Projectile p) {
        switch (p.impactProperty) {
            case Weapons.IMPACT_ACID:
                fx.sparks(p.x, p.y, 0xFF7CFF4F, 10, 175f);
                fx.dust(p.x, p.y, 0xAAC4F052, 5, 38f);
                target.shield = Math.max(0f, target.shield - 5.5f);
                target.shieldDelay = Math.max(target.shieldDelay, 2.8f);
                if (target.shield <= 0f) {
                    target.shieldOn = false;
                    target.shieldBroken = true;
                    target.stun(0.45f);
                }
                break;
            case Weapons.IMPACT_FIRE:
                fx.sparks(p.x, p.y, 0xFFFFEA70, 10, 205f);
                fx.dust(p.x, p.y, 0x995B443A, 4, 32f);
                break;
            case Weapons.IMPACT_FROST:
                fx.ring(p.x, p.y, 0xFFBAE6FD, 22f, 0.25f);
                fx.sparks(p.x, p.y, 0xFFE0F2FE, 9, 165f);
                break;
            case Weapons.IMPACT_VOLT:
                fx.ring(p.x, p.y, 0xFF22D3EE, 24f, 0.24f);
                fx.sparks(p.x, p.y, 0xFFFACC15, 11, 225f);
                break;
            case Weapons.IMPACT_VOID:
                fx.ring(p.x, p.y, 0xFFB5179E, 28f, 0.29f);
                break;
            case Weapons.IMPACT_PAINT:
                fx.sparks(p.x, p.y, p.color, 13, 180f);
                break;
            case Weapons.IMPACT_PLASMA:
                fx.sparks(p.x, p.y, 0xFFFFFFFF, 10, 235f);
                fx.ring(p.x, p.y, p.color, 20f, 0.20f);
                break;
            case Weapons.IMPACT_SONIC:
                fx.ring(p.x, p.y, 0xFFFDE68A, 27f, 0.28f);
                break;
            default:
                break;
        }
    }

    /** Apply the payload to a fighter after an unshielded direct hit. */
    private void applyProjectileBodyProperty(Fighter source, Fighter target, Projectile p,
                                             boolean announce) {
        switch (p.impactProperty) {
            case Weapons.IMPACT_ACID:
                target.applyAcid(p.skillShot ? 2.8f : 2.4f, source.id, p.x, p.y);
                fx.sparks(p.x, p.y, 0xFF7CFF4F, 14, 190f);
                fx.dust(p.x, p.y, 0xAAC4F052, 8, 52f);
                fx.ring(p.x, p.y, 0xFFB7F34A, 25f, 0.30f);
                if (announce) {
                    sfxCue(SoundFx.THROW, 0.24f, 0.68f);
                }
                break;
            case Weapons.IMPACT_FIRE:
                target.markPropertyHit(p.x, p.y);
                if (target.chillT > 0f) {
                    target.chillT = 0f;
                    target.burnT = 0f;
                    fx.dust(p.x, p.y, 0xCCF8FAFC, 10, 64f);
                    fx.ring(p.x, p.y, 0xFFF8FAFC, 24f, 0.28f);
                } else {
                    float fireDuration = p.weapon == Weapons.FLAMETHROWER ? 2.2f : 2.0f;
                    if (p.skillShot) fireDuration += 0.20f;
                    target.burnT = Math.max(target.burnT, fireDuration);
                    fx.sparks(p.x, p.y, 0xFFFFEA70, 12, 210f);
                }
                break;
            case Weapons.IMPACT_FROST:
                target.markPropertyHit(p.x, p.y);
                target.burnT = 0f;
                float frostDuration = p.weapon == Weapons.ICE_STAFF ? 2.2f
                        : (p.weapon == Weapons.POTION ? 1.9f : 1.85f);
                if (p.skillShot) frostDuration += 0.15f;
                target.chillT = Math.max(target.chillT, frostDuration);
                fx.ring(p.x, p.y, 0xFF8BE9FD, 25f, 0.30f);
                fx.sparks(p.x, p.y, 0xFFBAE6FD, 12, 185f);
                break;
            case Weapons.IMPACT_VOLT:
                target.markPropertyHit(p.x, p.y);
                target.voltFxT = Math.max(target.voltFxT, p.skillShot ? 0.46f : 0.34f);
                target.stun(p.weapon == Weapons.GRIMOIRE ? 0.28f
                        : (p.skillShot ? 0.24f : 0.16f));
                fx.ring(p.x, p.y, 0xFF22D3EE, 27f, 0.27f);
                fx.sparks(p.x, p.y, 0xFFFACC15, 14, 245f);
                break;
            case Weapons.IMPACT_VOID:
                target.markPropertyHit(p.x, p.y);
                target.voidFxT = Math.max(target.voidFxT, p.skillShot ? 1.05f : 0.78f);
                fx.ring(p.x, p.y, 0xFFB5179E, 31f, 0.32f);
                break;
            case Weapons.IMPACT_PAINT:
                target.applyPaint(p.skillShot ? 3.2f : 2.5f, p.color, p.x, p.y);
                fx.sparks(p.x, p.y, p.color, 13, 185f);
                fx.sparks(p.x, p.y, 0xFFFFFFFF, 5, 110f);
                break;
            case Weapons.IMPACT_PLASMA:
                target.markPropertyHit(p.x, p.y);
                target.plasmaFxT = Math.max(target.plasmaFxT, p.skillShot ? 0.62f : 0.45f);
                fx.sparks(p.x, p.y, 0xFFFFFFFF, 9, 240f);
                fx.ring(p.x, p.y, p.color, 22f, 0.22f);
                break;
            case Weapons.IMPACT_EXPLOSIVE:
                target.markPropertyHit(p.x, p.y);
                target.sootT = Math.max(target.sootT, 1.6f);
                break;
            case Weapons.IMPACT_SONIC:
                target.markPropertyHit(p.x, p.y);
                target.sonicFxT = Math.max(target.sonicFxT, 0.55f);
                break;
            default:
                break;
        }
    }

    /** Melee energy/materials use the same body-attached language without projectile rules. */
    private void applyMeleeImpactProperty(Fighter source, Fighter target, float hitX, float hitY) {
        int property = Weapons.impactProperty(source.weapon, 0);
        switch (property) {
            case Weapons.IMPACT_PAINT:
                target.applyPaint(2.2f, Weapons.color(source.weapon), hitX, hitY);
                fx.sparks(hitX, hitY, 0xFFFF2E63, 7, 190f);
                fx.sparks(hitX, hitY, 0xFF00F5D4, 7, 190f);
                break;
            case Weapons.IMPACT_PLASMA:
                target.markPropertyHit(hitX, hitY);
                target.plasmaFxT = Math.max(target.plasmaFxT, 0.48f);
                fx.sparks(hitX, hitY, 0xFF7DF9FF, 9, 230f);
                break;
            case Weapons.IMPACT_VOLT:
                target.markPropertyHit(hitX, hitY);
                target.voltFxT = Math.max(target.voltFxT, 0.28f);
                fx.sparks(hitX, hitY, 0xFFFACC15, 8, 200f);
                break;
            case Weapons.IMPACT_SONIC:
                target.markPropertyHit(hitX, hitY);
                target.sonicFxT = Math.max(target.sonicFxT, 0.55f);
                fx.ring(hitX, hitY, 0xFFFDE68A, 26f, 0.30f);
                break;
            default:
                break;
        }
    }

    /** Chain-lightning receives the body reaction without another stun or label. */
    private void applySecondaryVolt(Fighter target, float hitX, float hitY) {
        target.markPropertyHit(hitX, hitY);
        target.voltFxT = Math.max(target.voltFxT, 0.30f);
    }

    private void updateShots(float dt) {
        // Advance every shot before resolving any one of them. This gives the
        // pair pre-pass both complete swept segments and removes list order
        // from high-speed head-on clashes.
        int existingShotCount = shots.size();
        for (int i = existingShotCount - 1; i >= 0; i--) {
            shots.get(i).update(dt);
        }
        resolveProjectileClashes(existingShotCount, dt);

        // Only shots present at frame start participate in this update. Turret
        // bolts appended below begin moving on the next frame, as before.
        for (int i = existingShotCount - 1; i >= 0; i--) {
            Projectile p = shots.get(i);
            if (p.dead) {
                if (p.special == 13) {
                    fx.sparks(p.x, p.y, 0xFF94A3B8, 8, 140f);
                }
                shots.remove(i);
                continue;
            }

            Fighter self = fighters[Math.max(0, Math.min(3, p.owner))];
            // Look ahead while a projectile is in flight, including skill
            // shots and turret bolts; neither its velocity nor aim is changed.
            if (!p.warningDone && p.special != 13 && p.damage > 0f && !fighters[0].dead
                    && feel.onShot(self.team != fighters[0].team, p.x, p.y, p.vx, p.vy,
                            fighters[0].x, fighters[0].y - 8f)) {
                p.warningDone = true;
                sfxCue(SoundFx.CLICK, 0.10f, 1.45f);
            }
            Fighter seekTarget = nearestEnemy(self);

            if (p.special == 13) {
                p.turretFireCd -= dt;
                if (p.turretFireCd <= 0f && !seekTarget.dead) {
                    p.turretFireCd = 0.72f;
                    float dx = seekTarget.x - p.x;
                    float dy = (seekTarget.y - 8f) - p.y;
                    float len = (float) Math.sqrt(dx * dx + dy * dy) + 0.01f;
                    Projectile bolt = new Projectile(Weapons.PISTOL, p.owner, p.x, p.y,
                            (dx / len) * 980f, (dy / len) * 980f);
                    bolt.damage = 9.5f;
                    bolt.knock = 175f;
                    bolt.color = 0xFF38BDF8;
                    // Turret ammunition is deliberately LIGHT even though a
                    // hand-fired pistol round is STANDARD.
                    bolt.clashPower = bolt.clashMaxPower = 1;
                    shots.add(bolt);
                    fx.sparks(p.x, p.y, 0xFF38BDF8, 6, 150f);
                    sfx(SoundFx.THROW);
                }
                if (p.dead) {
                    fx.sparks(p.x, p.y, 0xFF94A3B8, 8, 140f);
                    shots.remove(i);
                }
                continue;
            }
            if (p.special == 2 && p.damage > 0f && !seekTarget.dead) {
                float dx = seekTarget.x - p.x;
                float dy = seekTarget.y - 6f - p.y;
                float len = (float) Math.sqrt(dx * dx + dy * dy) + 0.001f;
                float sp = p.skillShot ? 740f : 650f;
                float steer = p.skillShot ? 1480f : 1080f;
                p.vx += (dx / len) * steer * dt;
                p.vy += (dy / len) * steer * dt;
                float cur = (float) Math.sqrt(p.vx * p.vx + p.vy * p.vy);
                p.vx = p.vx / cur * sp;
                p.vy = p.vy / cur * sp;
                p.angle = (float) Math.atan2(p.vy, p.vx);
            }
            if (p.special == 17 && p.damage > 0f && !seekTarget.dead) {
                float dx = seekTarget.x - p.x;
                float dy = (seekTarget.y - 6f) - p.y;
                float len = (float) Math.sqrt(dx * dx + dy * dy) + 0.001f;
                if (len < 360f && (dx * p.vx + dy * p.vy) > 0f) {
                    float sp = (float) Math.hypot(p.vx, p.vy);
                    p.vx += (dx / len) * 260f * dt;
                    p.vy += (dy / len) * 260f * dt;
                    float cur = (float) Math.hypot(p.vx, p.vy) + 0.001f;
                    p.vx = p.vx / cur * sp;
                    p.vy = p.vy / cur * sp;
                    p.angle = (float) Math.atan2(p.vy, p.vx);
                }
            }
            if (p.special == 3 && (p.damage > 0f || p.returning)) {
                if (!p.returning && p.timer > 0.45f) {
                    p.returning = true;
                    p.hitThisPass = false; // fresh pass on the way back
                }
                if (p.returning) {
                    float dx = self.x - p.x;
                    float dy = self.y - 6f - p.y;
                    float len = (float) Math.sqrt(dx * dx + dy * dy) + 0.001f;
                    p.vx = dx / len * 900f;
                    p.vy = dy / len * 900f;
                    if (len < 30f) {
                        p.dead = true;
                    }
                }
            }
            if (p.special == 10 && (p.damage > 0f || p.returning)) {
                if (!p.returning && p.timer > 0.42f) {
                    p.returning = true;
                    p.hitThisPass = false;
                }
                if (p.returning) {
                    float hx = self.dead ? self.x : self.handX();
                    float hy = self.dead ? (self.y - 6f) : self.handY();
                    float dx = hx - p.x;
                    float dy = hy - p.y;
                    float len = (float) Math.sqrt(dx * dx + dy * dy) + 0.001f;
                    p.vx = dx / len * 980f;
                    p.vy = dy / len * 980f;
                    if (len < 28f) {
                        if (!self.dead && self.weapon == Weapons.YOYO && self.abilityT > 0f) {
                            self.abilityT = Math.max(0f, self.abilityT - 0.85f);
                        }
                        p.dead = true;
                    }
                }
            }
            // A Chain Hook depleted by a projectile clash retracts along its
            // tether instead of popping out of existence.
            if (p.special == 4 && p.returning) {
                float hx = self.dead ? self.x : self.handX();
                float hy = self.dead ? (self.y - 6f) : self.handY();
                float dx = hx - p.x;
                float dy = hy - p.y;
                float len = (float) Math.sqrt(dx * dx + dy * dy) + 0.001f;
                p.vx = dx / len * 1120f;
                p.vy = dy / len * 1120f;
                if (len < 28f) p.dead = true;
            }
            if (p.special == 9 && p.damage > 0f) {
                for (int fi = 0; fi < activeFighterCount; fi++) {
                    Fighter cand = fighters[fi];
                    if (cand.dead || cand.team == self.team || cand.id == p.owner) continue;
                    float dx = p.x - cand.x;
                    float dy = p.y - (cand.y - 6f);
                    float d = (float) Math.sqrt(dx * dx + dy * dy);
                    if (d > 8f && d < 160f) {
                        float pull = (1f - d / 160f) * 390f * dt;
                        cand.vx += (dx / d) * pull;
                        cand.vy += (dy / d) * pull * 0.45f;
                    }
                }
            }

            // Sweep the projectile path for this frame; point-only checks let
            // fast shots tunnel through thin platforms at low frame rates.
            // Returning Boomerangs & Yo-Yos home cleanly back to the owner's hand.
            float bumperT = Float.MAX_VALUE;
            Maps.Bumper projectileBumper = null;
            if (p.bumperCd <= 0f) {
                for (int bi = 0, bn = arena.bumpers.size(); bi < bn; bi++) {
                    Maps.Bumper candidate = arena.bumpers.get(bi);
                    float t = Projectile.segmentCircleEntry(p.prevX, p.prevY, p.x, p.y,
                            candidate.x, candidate.y, candidate.r + p.r);
                    if (t >= 0f && t < bumperT) {
                        bumperT = t;
                        projectileBumper = candidate;
                    }
                }
            }

            float portalT = Float.MAX_VALUE;
            float portalDestX = 0f, portalDestY = 0f;
            int portalColor = 0;
            if (p.portalCd <= 0f) {
                for (int pi = 0, pn = arena.portals.size(); pi < pn; pi++) {
                    Maps.PortalPair pair = arena.portals.get(pi);
                    float at = Projectile.segmentCircleEntry(p.prevX, p.prevY, p.x, p.y,
                            pair.ax, pair.ay, 28f);
                    if (at >= 0f && at < portalT) {
                        portalT = at;
                        portalDestX = pair.bx;
                        portalDestY = pair.by;
                        portalColor = pair.color;
                    }
                    float bt = Projectile.segmentCircleEntry(p.prevX, p.prevY, p.x, p.y,
                            pair.bx, pair.by, 28f);
                    if (bt >= 0f && bt < portalT) {
                        portalT = bt;
                        portalDestX = pair.ax;
                        portalDestY = pair.ay;
                        portalColor = pair.color;
                    }
                }
            }

            float wallT = Float.MAX_VALUE;
            RectF wallRect = null;
            if (!(p.returning && (p.special == 3 || p.special == 4 || p.special == 10))) {
                for (int k = 0; k < arena.platforms.size(); k++) {
                    RectF candR = arena.platforms.get(k).r;
                    float impactT = Projectile.segmentRectEntry(candR,
                            p.prevX, p.prevY, p.x, p.y, p.r);
                    if (impactT >= 0f && impactT < wallT) {
                        wallT = impactT;
                        wallRect = candR;
                    }
                }
            }

            Fighter foe = null;
            float hitT = -1f;
            boolean baseCanHit = p.damage > 0f
                    && ((p.special != 3 && p.special != 10) || (!p.hitThisPass && p.hitCount < 2))
                    && (p.special != 8 || p.hitCount < 2);
            if (!p.dead && baseCanHit) {
                for (int fi = 0; fi < activeFighterCount; fi++) {
                    Fighter cand = fighters[fi];
                    if (cand.dead || cand.team == self.team || p.owner == cand.id) continue;
                    if (p.special == 8 && cand.id == p.lastHitId) continue;
                    if (cand.iframes > 0f && (p.special != 1 || cand.evadeT > 0f)) continue;
                    float t = projectileContactT(cand, p);
                    if (t >= 0f && (hitT < 0f || t < hitT)) {
                        hitT = t;
                        foe = cand;
                    }
                }
            }
            Barrel projectileBarrel = null;
            float barrelT = Float.MAX_VALUE;
            if (!p.dead && p.damage > 0f) {
                for (int bi = 0; bi < barrels.length; bi++) {
                    Barrel candidate = barrels[bi];
                    if (!candidate.active) continue;
                    float t = Projectile.segmentCircleEntry(p.prevX, p.prevY, p.x, p.y,
                            candidate.x, candidate.y - 22f, p.r + 25f);
                    if (t >= 0f && t < barrelT) {
                        barrelT = t;
                        projectileBarrel = candidate;
                    }
                }
            }

            Fighter deflector = null;
            float deflectT = Float.MAX_VALUE;
            for (int fi = 0; fi < activeFighterCount; fi++) {
                Fighter candidate = fighters[fi];
                if (candidate.team == self.team) continue;
                float t = deflectionContactT(candidate, p);
                if (t >= 0f && t < deflectT) {
                    deflectT = t;
                    deflector = candidate;
                }
            }

            // Resolve one earliest contact on the ORIGINAL segment. Platform,
            // portal, bumper, barrel, body and blade scans all select by
            // time-of-impact rather than object-array/control-flow order. A
            // blade wins a tie with its defender's body, but never reaches
            // through an earlier wall.
            final int EVENT_NONE = 0, EVENT_WALL = 1, EVENT_BARREL = 2;
            final int EVENT_FIGHTER = 3, EVENT_DEFLECT = 4;
            final int EVENT_BUMPER = 5, EVENT_PORTAL = 6;
            int firstEvent = EVENT_NONE;
            float firstT = Float.MAX_VALUE;
            if (wallT != Float.MAX_VALUE) {
                firstEvent = EVENT_WALL;
                firstT = wallT;
            }
            if (portalT < firstT) {
                firstEvent = EVENT_PORTAL;
                firstT = portalT;
            }
            if (bumperT < firstT) {
                firstEvent = EVENT_BUMPER;
                firstT = bumperT;
            }
            if (barrelT < firstT) {
                firstEvent = EVENT_BARREL;
                firstT = barrelT;
            }
            if (hitT >= 0f && hitT < firstT) {
                firstEvent = EVENT_FIGHTER;
                firstT = hitT;
            }
            if (deflectT < wallT && (deflectT < firstT
                    || (firstEvent == EVENT_FIGHTER && deflectT <= firstT + 0.0001f))) {
                firstEvent = EVENT_DEFLECT;
                firstT = deflectT;
            }
            if (firstEvent == EVENT_PORTAL) {
                p.x = p.prevX = portalDestX;
                p.y = p.prevY = portalDestY;
                p.portalCd = 0.35f;
                fx.ring(portalDestX, portalDestY, portalColor, 20f, 0.24f);
                continue;
            }
            if (firstEvent == EVENT_BUMPER && projectileBumper != null) {
                p.x = p.prevX + (p.x - p.prevX) * firstT;
                p.y = p.prevY + (p.y - p.prevY) * firstT;
                float dx = p.x - projectileBumper.x;
                float dy = p.y - projectileBumper.y;
                float distance = (float) Math.sqrt(dx * dx + dy * dy);
                float nx = distance > 0.1f ? dx / distance : 0f;
                float ny = distance > 0.1f ? dy / distance : -1f;
                float speed = Math.max(660f, (float) Math.hypot(p.vx, p.vy) * 1.06f);
                p.vx = nx * speed;
                p.vy = ny * speed;
                p.angle = (float) Math.atan2(p.vy, p.vx);
                p.prevX = p.x;
                p.prevY = p.y;
                p.bumperCd = 0.18f;
                fx.ring(projectileBumper.x, projectileBumper.y,
                        projectileBumper.color, projectileBumper.r + 8f, 0.22f);
                continue;
            }
            if (firstEvent == EVENT_DEFLECT) {
                p.x = p.prevX + (p.x - p.prevX) * firstT;
                p.y = p.prevY + (p.y - p.prevY) * firstT;
                if (tryDeflectShot(deflector, p)) {
                    continue;
                }
            }
            if (foe == null) {
                foe = seekTarget;
            }
            if (firstEvent == EVENT_NONE && !p.dead && p.damage > 0f) {
                maybeGrazePlayer(p, self);
            }
            boolean hitWall = firstEvent == EVENT_WALL;
            boolean hitBarrel = firstEvent == EVENT_BARREL;
            hitT = firstEvent == EVENT_FIGHTER ? firstT : -1f;
            if (hitWall) {
                p.x = p.prevX + (p.x - p.prevX) * firstT;
                p.y = p.prevY + (p.y - p.prevY) * firstT;
            }
            if (hitWall && (p.special == 3 || p.special == 10) && !p.returning) {
                p.returning = true;
                p.hitThisPass = false;
                fx.sparks(p.x, p.y, p.color, 6, 140f);
                sfxAt(SoundFx.PARRY, p.x, 0.56f, 1.35f);
            } else if (hitWall && p.special == 15 && p.bounceCount < 3 && wallRect != null) {
                boolean topOrBottom = p.prevY <= wallRect.top + 4f || p.prevY >= wallRect.bottom - 4f;
                if (topOrBottom) {
                    p.vy = -p.vy;
                } else {
                    p.vx = -p.vx;
                }
                if (!seekTarget.dead && Math.hypot(seekTarget.x - p.x, seekTarget.y - p.y) < 380f) {
                    float spd = (float) Math.hypot(p.vx, p.vy) + 0.01f;
                    float tx = seekTarget.x - p.x;
                    float ty = (seekTarget.y - 6f) - p.y;
                    float tl = (float) Math.hypot(tx, ty) + 0.01f;
                    p.vx = p.vx * 0.72f + (tx / tl) * spd * 0.28f;
                    float blendedVy = p.vy * 0.72f + (ty / tl) * spd * 0.28f;
                    if (topOrBottom && p.prevY <= wallRect.top + 4f) {
                        p.vy = Math.min(-60f, blendedVy);
                    } else {
                        p.vy = blendedVy;
                    }
                    float nSpd = (float) Math.hypot(p.vx, p.vy) + 0.01f;
                    p.vx = (p.vx / nSpd) * spd;
                    p.vy = (p.vy / nSpd) * spd;
                }
                p.bounceCount++;
                p.x += (p.vx >= 0f ? 2.5f : -2.5f);
                p.y += (p.vy >= 0f ? 2.5f : -2.5f);
                fx.sparks(p.x, p.y, p.color, 6, 150f);
                sfxAt(SoundFx.PARRY, p.x, 0.58f, 1.40f);
            } else if (hitWall || (firstEvent == EVENT_NONE
                    && (p.x < arena.bounds.left - 200 || p.x > arena.bounds.right + 200
                    || p.y > arena.bounds.bottom + 300))) {
                if (p.special == 1) {
                    explode(p);
                } else if (p.special == 19) {
                    detonateRocket(p);
                } else if (p.special == 18) {
                    shatterPotion(p, false);
                } else if (p.special == 9) {
                    implodeSingularity(p, null);
                } else if (hitWall && (p.special == 5 || p.special == 16 || p.special == 20)) {
                    burstSpellImpact(p);
                } else {
                    int sparkCol = p.weapon == Weapons.PISTOL ? 0xFFFFE38A : p.color;
                    fx.sparks(p.x, p.y, sparkCol, p.weapon == Weapons.PISTOL ? 11 : 8, 190f);
                }
                p.dead = true;
            }

            if (hitBarrel && !p.dead && p.damage > 0f && projectileBarrel != null) {
                Barrel br = projectileBarrel;
                p.x = p.prevX + (p.x - p.prevX) * firstT;
                p.y = p.prevY + (p.y - p.prevY) * firstT;
                if (p.special == 1) {
                    explode(p);
                    p.dead = true;
                } else if (p.special == 19) {
                    detonateRocket(p);
                    detonateBarrel(br, p.owner);
                    p.dead = true;
                } else {
                    br.hp -= p.damage;
                    br.vx += (p.vx >= 0f ? 1f : -1f) * 190f;
                    br.flashT = 0.14f;
                    fx.sparks(p.x, p.y, 0xFFFFB347, 8, 190f);
                    sfxAt(SoundFx.BLUNT, p.x, 0.72f, 1.12f);
                    if (br.hp <= 0f) {
                        detonateBarrel(br, p.owner);
                    }
                    if (!(p.special == 3 && !p.returning) && p.special != 8) {
                        p.dead = true;
                    }
                }
            }

            if (!p.dead && p.damage > 0f && !foe.dead && p.owner != foe.id) {
                // A boomerang survives its hit, so it is capped to one hit per
                // pass and two per throw. Without this it re-hit every frame it
                // overlapped - six hits for a single throw.
                if (hitT >= 0f) {
                    // Place the impact at first contact on this frame's path,
                    // not beyond the fighter on a fast frame.
                    p.x = p.prevX + (p.x - p.prevX) * hitT;
                    p.y = p.prevY + (p.y - p.prevY) * hitT;
                    if (p.special == 3 || p.special == 10) {
                        p.hitCount++;
                        p.hitThisPass = true;
                    } else if (p.special == 8) {
                        p.hitCount++;
                        p.lastHitId = foe.id;
                    }
                    if (p.special == 1) {
                        explode(p);
                    } else if (p.special == 19) {
                        detonateRocket(p);
                    } else {
                        float n = 1f;
                        if (p.special == 3 || p.special == 10) {
                            n = p.returning ? 1f : 0.85f;
                        }
                        boolean shielded = foe.shieldOn && foe.shield > 0f;
                        boolean counterStrike = self.counterSurgeT > 0f && !shielded;
                        if (counterStrike) {
                            n *= 1.25f;
                            self.counterSurgeT = 0f;
                        }
                        int zone = !shielded && !foe.down
                                ? classifyBodyZone(foe, p.prevX, p.prevY, p.x, p.y) : 0;
                        if (zone == 2) {
                            n *= 1.22f;
                        }
                        float poiseScale = zone == 1 ? 1.30f : 1f;
                        foe.facing = p.vx >= 0 ? -1 : 1;
                        boolean isHook = (p.special == 4) || (p.special == 10 && p.returning);
                        float hookDist = Math.abs(self.x - foe.x);
                        boolean closeHookSlam = p.special == 4 && hookDist < 155f;
                        float hookYank = p.special == 4 ? (p.skillShot ? 560f : 440f) : 310f;
                        float knockX = closeHookSlam
                                ? ((foe.x >= self.x ? 1f : -1f) * 340f)
                                : (isHook ? ((self.x >= foe.x ? 1f : -1f) * hookYank)
                                : ((p.vx > 0 ? 1 : -1) * p.knock));
                        float knockY = closeHookSlam ? -320f
                                : (isHook ? Math.max(-360f, Math.min(-150f, (self.y - foe.y) * 1.4f - 140f))
                                : -120f);
                        float dealt = foe.damage(p.damage * n, knockX, knockY, false, poiseScale);
                        recordProjectileHit(self, foe, dealt, shielded, p, false);
                        if (shielded) {
                            if (foe.perfectGuardFlashT > 0.30f) {
                                sfxAt(SoundFx.PARRY, p.x, 0.96f, 1.06f);
                                fx.sparks(p.x, p.y, 0xFFFFE38A, 18, 340f);
                                fx.sparks(p.x, p.y, 0xFFFFFFFF, 8, 240f);
                                fx.ring(p.x, p.y, 0xFFFFE38A, 30, 0.36f);
                                fx.floatText(foe.x, foe.y - 52f, "PERFECT!", 0xFFFFE38A);
                                shake = Math.max(shake, 4.5f);
                                hitStop = 0.028f;
                                vibrate(14);
                            } else {
                                applyProjectilePropertyContact(foe, p,
                                        PROPERTY_CONTACT_SHIELD, false);
                                sfxAt(foe.shieldBroken ? SoundFx.SHATTER : SoundFx.SHIELD, p.x,
                                        foe.shieldBroken ? 0.96f : 0.84f,
                                        foe.shieldBroken ? 0.92f : 1.04f);
                                if (foe.shieldBroken) {
                                    sfxPitchedAt(SFX_CUE, SoundFx.ZAP, 0.46f, 1.08f, p.x);
                                }
                                fx.sparks(p.x, p.y, 0xFF7DE8FF, 14, 260f);
                                fx.ring(p.x, p.y, foe.shieldBroken ? 0xFFFF5277 : 0xFF8FF0FF,
                                        foe.shieldBroken ? 32 : 20, 0.28f);
                                if (foe.shieldBroken) {
                                    fx.floatText(foe.x, foe.y - 52f, "GUARD BREAK!", 0xFFFF5277);
                                    shake = Math.max(shake, 7f);
                                } else {
                                    shake = Math.max(shake, 2.2f);
                                }
                            }
                        } else if (dealt > 0f) {
                            sfxAt(SoundFx.impactSoundFor(p.weapon, false, false, false), p.x,
                                    zone == 2 ? 0.96f : 0.85f, zone == 2 ? 1.08f : 1.0f);
                            if (zone == 2 && self.abilityT > 0f) {
                                self.abilityT = Math.max(0f, self.abilityT - 0.35f);
                            }
                            fx.sparks(p.x, p.y, zone == 2 ? 0xFFFFF29E : p.color,
                                    zone == 2 ? 18 : 12, 260f);
                            if (isHook) {
                                foe.impulseT = Math.max(foe.impulseT, 0.28f);
                                if (p.special == 4) {
                                    foe.stun(p.skillShot ? 0.36f : 0.24f);
                                    if (!self.dead && self.abilityT > 0f) {
                                        self.abilityT = Math.max(0f, self.abilityT - 0.65f);
                                    }
                                }
                            } else {
                                // The projectile is only the carrier. Material and
                                // energy reactions now attach to the fighter here.
                                applyProjectilePropertyContact(foe, p,
                                        PROPERTY_CONTACT_BODY, true);
                                if (p.special == 18) {
                                    shatterPotion(p, true, foe.id);
                                }

                                if (p.special == 6) {
                                    fx.ring(foe.x, foe.y - 6f, 0xFF38BDF8, 24f, 0.28f);
                                    float pushDir = p.vx >= 0f ? 1f : -1f;
                                    float dispX = p.skillShot ? 38f : 22f;
                                    float dispY = p.skillShot ? 28f : 12f;
                                    float liftVy = p.skillShot ? -230f : -125f;
                                    float nx = Math.max(arena.bounds.left + Fighter.HALF_W + 20f,
                                            Math.min(arena.bounds.right - Fighter.HALF_W - 20f,
                                                    foe.x + pushDir * dispX));
                                    float ny = Math.max(arena.bounds.top + Fighter.HEAD + 20f,
                                            foe.y - dispY);
                                    boolean blocked = false;
                                    for (int pi = 0, pn = arena.platforms.size(); pi < pn; pi++) {
                                        RectF pr = arena.platforms.get(pi).r;
                                        if (pr.height() <= 32f) continue;
                                        if (nx + Fighter.HALF_W > pr.left && nx - Fighter.HALF_W < pr.right
                                                && ny + Fighter.FEET > pr.top + 4f
                                                && ny - Fighter.HEAD < pr.bottom - 4f) {
                                            blocked = true;
                                            break;
                                        }
                                    }
                                    if (!blocked) {
                                        foe.x = nx;
                                        foe.y = ny;
                                    }
                                    foe.vy = Math.min(foe.vy, liftVy);
                                    foe.onGround = false;
                                    fx.ring(foe.x, foe.y - 6f, 0xFFFF8C42, 26f, 0.30f);
                                } else if (p.special == 9) {
                                    implodeSingularity(p, foe);
                                } else if (p.special == 16) {
                                    fx.ring(p.x, p.y, 0xFFFDE047, 30f, 0.30f);
                                    fx.sparks(p.x, p.y, 0xFFEF4444, 14, 240f);
                                    foe.vy = Math.min(foe.vy, -190f);
                                } else if (p.special == 21) {
                                    for (int ci = 0; ci < activeFighterCount; ci++) {
                                        Fighter ch = fighters[ci];
                                        if (ch == foe || ch == self || ch.team == self.team || ch.dead) continue;
                                        if (Math.hypot(ch.x - foe.x, ch.y - foe.y) < 165f) {
                                            boolean arcShielded = ch.shieldOn && ch.shield > 0f;
                                            float arcDealt = ch.damage(7.0f,
                                                    (ch.x >= foe.x ? 1f : -1f) * 180f, -95f, false);
                                            recordProjectileHit(self, ch, arcDealt, arcShielded, p, true);
                                            if (!arcShielded && arcDealt > 0f) {
                                                applySecondaryVolt(ch, foe.x, foe.y - 6f);
                                            }
                                            fx.sparks(ch.x, ch.y - 6f, 0xFF22D3EE, 10, 190f);
                                        }
                                    }
                                }
                            }
                            if (zone == 2) {
                                fx.floatText(p.x, p.y - 26f, "HEADSHOT!", 0xFFFFE38A);
                            }
                            shake = Math.max(shake, zone == 2 ? 5.5f : 4f);
                            hitStop = zone == 2 ? 0.04f : 0.03f;
                        }
                    }
                    // Piercing and outward tethered shots resume from this
                    // first contact next tick; restoring the segment endpoint
                    // here could skip a nearer barrel/fighter on the same path.
                    if (!(p.special == 8 && p.hitCount < 2)
                            && !((p.special == 3 || p.special == 10) && !p.returning)) {
                        p.dead = true;
                    }
                }
            }

            if (p.dead) {
                shots.remove(i);
            }
        }
    }

    /** A graze is a swept near-miss, not a projectile that actually hits. */
    private void maybeGrazePlayer(Projectile p, Fighter owner) {
        Fighter player = fighters[0];
        if (p.grazeDone || owner.team == player.team || player.dead || p.special == 13) return;
        float cx = player.x, cy = player.y - 6f;
        float dx = p.x - p.prevX, dy = p.y - p.prevY;
        float len2 = dx * dx + dy * dy;
        if (len2 < 0.01f) return;
        float approach = ((cx - p.prevX) * dx + (cy - p.prevY) * dy) / len2;
        // Wait until the projectile has passed the closest approach. Otherwise
        // the next frame may be a direct hit falsely advertised as a graze.
        if (approach < 0f || approach > 1f) return;
        float centerDist = pointSegmentDistance(cx, cy, p.prevX, p.prevY, p.x, p.y);
        if (centerDist > p.r + 90f || projectileContactT(player, p) >= 0f) return;
        float clearance;
        if (player.shieldOn && player.shield > 0f) {
            clearance = centerDist - p.r - 47f;
        } else if (player.body == null) {
            clearance = centerDist - p.r - 24f;
        } else {
            clearance = Float.MAX_VALUE;
            for (int j = 0; j < Ragdoll.N; j++) {
                float d = pointSegmentDistance(player.body.x[j], player.body.y[j],
                        p.prevX, p.prevY, p.x, p.y) - p.r - player.body.collisionRadius(j);
                clearance = Math.min(clearance, d);
            }
        }
        if (clearance >= 0f && clearance <= 20f) {
            p.grazeDone = true;
            feel.onGraze(p.prevX + dx * approach, p.prevY + dy * approach);
            sfxCue(SoundFx.THROW, 0.12f, 1.38f);
        }
    }

    private void burstSpellImpact(Projectile p) {
        int col = p.special == 5 ? 0xFF8BE9FD : (p.special == 16 ? 0xFFFDE047 : 0xFFFB923C);
        float radius = p.special == 20 ? 68f : 58f;
        float maxSplash = p.special == 20 ? 9f : (p.special == 16 ? 7.5f : 5.5f);
        fx.ring(p.x, p.y, col, 24f, 0.26f);
        fx.sparks(p.x, p.y, col, 12, 210f);
        Fighter owner = fighters[Math.max(0, Math.min(3, p.owner))];
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (f.dead || f.iframes > 0f || f == owner || f.team == owner.team) continue;
            float d = (float) Math.hypot(f.x - p.x, (f.y - 6f) - p.y);
            if (d < radius) {
                float t = 1f - d / radius;
                boolean shielded = f.shieldOn && f.shield > 0f;
                float dealt = f.damage(maxSplash * t, (f.x >= p.x ? 1f : -1f) * 160f, -110f, false);
                recordProjectileHit(owner, f, dealt, shielded, p, true);
                if (shielded && p.impactProperty != Weapons.IMPACT_NONE) {
                    applyProjectilePropertyContact(f, p, PROPERTY_CONTACT_SHIELD, false);
                } else if (dealt > 0f && p.impactProperty != Weapons.IMPACT_NONE) {
                    applyProjectilePropertyContact(f, p, PROPERTY_CONTACT_BODY, false);
                }
            }
        }
    }

    private void implodeSingularity(Projectile p, Fighter directHitFoe) {
        implodeSingularity(p, directHitFoe, -1);
    }

    private void implodeSingularity(Projectile p, Fighter directHitFoe,
                                    int protectedFighterId) {
        fx.ring(p.x, p.y, 0xFFB5179E, 36f, 0.36f);
        fx.ring(p.x, p.y, 0xFF48CAE4, 18f, 0.28f);
        fx.sparks(p.x, p.y, 0xFF48CAE4, 18, 280f);
        sfxAt(SoundFx.LASER, p.x, 0.88f, 0.62f);
        shake = Math.max(shake, 7f);
        Fighter owner = fighters[Math.max(0, Math.min(3, p.owner))];
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (f.dead || f == owner || f.team == owner.team
                    || f.id == protectedFighterId) continue;
            float dx = p.x - f.x;
            float dy = p.y - (f.y - 6f);
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d < 140f) {
                float t = 1f - d / 140f;
                if (f != directHitFoe && f.iframes <= 0f) {
                    boolean shielded = f.shieldOn && f.shield > 0f;
                    float dealt = f.damage(10f * t, 0f, -80f, false);
                    recordProjectileHit(owner, f, dealt, shielded, p, true);
                    if (shielded) {
                        applyProjectilePropertyContact(f, p, PROPERTY_CONTACT_SHIELD, false);
                    } else if (dealt > 0f) {
                        applyProjectilePropertyContact(f, p, PROPERTY_CONTACT_BODY, false);
                    }
                }
                if (d > 4f) {
                    f.vx += (dx / d) * (360f * t + 110f);
                    f.vy = Math.min(f.vy, -140f - 120f * t);
                    f.impulseT = Math.max(f.impulseT, 0.24f);
                }
                fx.floatText(f.x, f.y - 52f, "VORTEX!", 0xFF48CAE4);
            }
        }
    }

    private void shatterPotion(Projectile p, boolean directHit) {
        shatterPotion(p, directHit, -1);
    }

    private void shatterPotion(Projectile p, boolean directHit, int protectedFighterId) {
        int col = p.elemKind == 0 ? 0xFF4ADE80 : 0xFF38BDF8;
        fx.ring(p.x, p.y, col, 32f, 0.32f);
        fx.sparks(p.x, p.y, col, 16, 230f);
        fx.sparks(p.x, p.y, 0xFFF8FAFC, 6, 150f);
        sfxAt(SoundFx.SHATTER, p.x, 0.90f, p.elemKind == 0 ? 1.08f : 0.94f);
        if (p.elemKind == 0) sfxPitchedAt(SFX_CUE, SoundFx.THROW, 0.24f, 0.68f, p.x);
        Fighter owner = fighters[Math.max(0, Math.min(3, p.owner))];
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (f.dead || f == owner || f.team == owner.team
                    || f.id == protectedFighterId) continue;
            if (f.iframes > 0f || f.evadeT > 0f) continue;
            float d = (float) Math.hypot(f.x - p.x, (f.y - 6f) - p.y);
            if (d < 86f) {
                boolean shielded = f.shieldOn && f.shield > 0f;
                float dealt = f.damage(10.5f * (1f - d / 96f), (f.x >= p.x ? 1f : -1f) * 205f, -135f, false);
                recordProjectileHit(owner, f, dealt, shielded, p, true);
                if (shielded) {
                    applyProjectilePropertyContact(f, p, PROPERTY_CONTACT_SHIELD, false);
                } else if (dealt > 0f) {
                    applyProjectilePropertyContact(f, p, PROPERTY_CONTACT_BODY, false);
                }
            }
        }
    }

    /**
     * A reflected explosive awards credit to the deflector, but that credit is
     * not a temporary blast-immunity bubble. Teammates keep normal friendly-fire
     * protection; the deflector can still be caught by a later nearby blast.
     */
    private boolean blastProtectedByOwnerTeam(Projectile p, Fighter owner, Fighter target) {
        if (target == owner) return !p.deflected;
        return target.team == owner.team;
    }

    private void detonateRocket(Projectile p) {
        sfxAt(SoundFx.EXPLODE, p.x, 0.96f, 1.04f);
        fx.ring(p.x, p.y, 0xFFFB7185, 30f, 0.38f);
        fx.ring(p.x, p.y, 0xFFFFB703, 52f, 0.48f);
        fx.sparks(p.x, p.y, 0xFFFFEA70, 26, 420f);
        fx.dust(p.x, p.y, 0xAA94A3B8, 8, 95f);
        shake = Math.max(shake, 11f);
        vibrate(24);
        Fighter owner = fighters[Math.max(0, Math.min(3, p.owner))];
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (f.dead || f.iframes > 0f || blastProtectedByOwnerTeam(p, owner, f)) {
                continue;
            }
            float dx = f.x - p.x;
            float dy = (f.y - 6f) - p.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d < 116f) {
                float t = 1f - d / 116f;
                float dmgScale = d < 36f ? 1.0f : (0.50f + 0.50f * t);
                boolean shielded = f.shieldOn && f.shield > 0f;
                float dealt = f.damage(p.damage * dmgScale,
                        (dx >= 0f ? 1f : -1f) * (540f * t + 140f),
                        -280f * t - 80f, false);
                recordProjectileHit(owner, f, dealt, shielded, p, true);
                if (!shielded && dealt > 0f) {
                    f.markPropertyHit(p.x, p.y);
                    f.sootT = Math.max(f.sootT, 1.6f);
                }
            }
        }
    }

    private void explode(Projectile p) {
        sfxAt(SoundFx.EXPLODE, p.x, 1.0f, 0.94f);
        fx.ring(p.x, p.y, 0xFFFFB347, 26, 0.45f);
        fx.ring(p.x, p.y, 0xFFFF7A3C, 50, 0.55f);
        fx.sparks(p.x, p.y, 0xFFFFC46B, 34, 460f);
        fx.sparks(p.x, p.y, 0xFF8A5A2A, 18, 260f);
        shake = Math.max(shake, 14f);
        vibrate(30);
        Fighter owner = fighters[Math.max(0, Math.min(3, p.owner))];
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (f.dead || f.iframes > 0f || blastProtectedByOwnerTeam(p, owner, f)) {
                continue;
            }
            float dx = f.x - p.x;
            float dy = (f.y - 6f) - p.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d < 130f) {
                float t = 1f - d / 130f;
                float dmg = d < 36f ? p.damage : (26f * t + 8f);
                boolean shielded = f.shieldOn && f.shield > 0f;
                float dealt = f.damage(dmg, (dx >= 0 ? 1 : -1) * (420f * t + 120f), -300f * t - 60f, false);
                recordProjectileHit(owner, f, dealt, shielded, p, true);
                if (!shielded && dealt > 0f) {
                    f.markPropertyHit(p.x, p.y);
                    f.sootT = Math.max(f.sootT, 1.8f);
                }
            }
        }
        // Sympathetic detonation of nearby volatile barrels!
        for (int bi = 0; bi < barrels.length; bi++) {
            Barrel br = barrels[bi];
            if (br.active && Math.hypot(br.x - p.x, (br.y - 16f) - p.y) < 135f) {
                detonateBarrel(br, p.owner);
            }
        }
    }

    private void spawnArenaProps() {
        for (int i = 0; i < barrels.length; i++) {
            barrels[i].active = false;
            for (int f = 0; f < 4; f++) {
                barrels[i].normalHitSerial[f] = 0;
                barrels[i].whipHitSerial[f] = 0;
            }
        }
        for (int i = 0; i < powerOrbs.length; i++) {
            powerOrbs[i].active = false;
        }
        for (int i = 0; i < padPulse.length; i++) {
            padPulse[i] = 0f;
        }
        for (int i = 0, n = arena.pylons.size(); i < n; i++) {
            arena.pylons.get(i).cooldown = 0f;
        }
        if (isFootball() || spawnTimer > 1e6f) {
            return;
        }
        int n = Math.min(barrels.length, arena.barrelSpawns.size());
        for (int i = 0; i < n; i++) {
            float[] sp = arena.barrelSpawns.get(i);
            Barrel b = barrels[i];
            b.active = true;
            b.x = sp[0];
            b.y = sp[1];
            b.vx = 0f;
            b.vy = 0f;
            b.hp = 9f;
            b.flashT = 0f;
            b.portalCd = 0f;
        }
    }

    private void updateStagePortals(Fighter f) {
        if (f.dead || f.down || f.portalCd > 0f || arena.portals.isEmpty()) {
            return;
        }
        for (int i = 0, n = arena.portals.size(); i < n; i++) {
            Maps.PortalPair pp = arena.portals.get(i);
            if (Math.abs(f.x - pp.ax) < 28f && Math.abs((f.y - 4f) - pp.ay) < 42f) {
                warpFighterThroughPortal(f, pp.ax, pp.ay, pp.bx, pp.by, pp.color);
                return;
            }
            if (Math.abs(f.x - pp.bx) < 28f && Math.abs((f.y - 4f) - pp.by) < 42f) {
                warpFighterThroughPortal(f, pp.bx, pp.by, pp.ax, pp.ay, pp.color);
                return;
            }
        }
    }

    private void warpFighterThroughPortal(Fighter f, float sx, float sy,
                                          float dx, float dy, int col) {
        fx.ring(sx, sy, col, 26f, 0.28f);
        fx.sparks(sx, sy, col, 12, 210f);
        f.x = dx;
        f.y = dy;
        f.onGround = false;
        f.cancelJumpCut();
        f.vy = Math.min(f.vy, -120f);
        f.portalCd = 0.65f;
        fx.ring(dx, dy, col, 30f, 0.32f);
        fx.sparks(dx, dy, 0xFFFFFFFF, 10, 190f);
        sfxAt(SoundFx.LASER, dx, 0.80f, 1.32f);
    }

    private void updateStageBumpers(Fighter f) {
        if (f.dead || f.bumperCd > 0f || arena.bumpers.isEmpty()) {
            return;
        }
        for (int i = 0, n = arena.bumpers.size(); i < n; i++) {
            Maps.Bumper bm = arena.bumpers.get(i);
            float dx = f.x - bm.x;
            float dy = (f.y - 4f) - bm.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d < bm.r + 22f) {
                float nx = d > 0.1f ? dx / d : (f.x >= arena.bounds.centerX() ? -1f : 1f);
                float ny = d > 0.1f ? dy / d : -1f;
                f.vx = nx * bm.bounce;
                f.cancelJumpCut();
                f.vy = Math.min(-260f, ny * bm.bounce - 140f);
                f.onGround = false;
                f.impulseT = Math.max(f.impulseT, 0.24f);
                f.bumperCd = 0.24f;
                fx.ring(bm.x, bm.y, bm.color, bm.r + 14f, 0.30f);
                fx.sparks(bm.x, bm.y, bm.color, 12, 230f);
                sfxAt(SoundFx.SHIELD, bm.x, 0.80f, 1.28f);
                return;
            }
        }
    }

    private void updateSkillPylons(Fighter f, float dt) {
        if (f.dead || f.down || arena.pylons.isEmpty()) {
            return;
        }
        for (int i = 0, n = arena.pylons.size(); i < n; i++) {
            Maps.SkillPylon sp = arena.pylons.get(i);
            if (sp.cooldown > 0f) {
                continue;
            }
            if (Math.abs(f.x - sp.x) <= 36f && Math.abs((f.y + Fighter.FEET) - sp.y) <= 68f) {
                if (f.abilityT > 0.05f || f.shield < f.maxShield * 0.85f) {
                    f.abilityT = 0f;
                    f.shield = Math.min(f.maxShield, f.shield + 22f);
                    f.shieldBroken = false;
                    f.skillFlashT = 0.28f;
                    sp.cooldown = 7.0f;
                    sfxAt(SoundFx.PICKUP, sp.x, 0.90f, 1.08f);
                    fx.ring(sp.x, sp.y - 26f, sp.color, 30f, 0.34f);
                    fx.sparks(sp.x, sp.y - 26f, sp.color, 14, 220f);
                    return;
                }
            }
        }
    }

    private void updateStageLasers(Fighter f) {
        if (f.dead || f.down || f.iframes > 0f || f.spawnT > 0f
                || f.laserZapCd > 0f || arena.lasers.isEmpty()) {
            return;
        }
        for (int i = 0, n = arena.lasers.size(); i < n; i++) {
            Maps.LaserGate lg = arena.lasers.get(i);
            if (lg.stateAt(arena.worldTime) != Maps.LaserGate.ACTIVE) {
                continue;
            }
            if (Math.abs(f.x - lg.x) <= Fighter.HALF_W + 7f
                    && (f.y + Fighter.FEET) >= lg.y1 + 4f
                    && (f.y - Fighter.HEAD) <= lg.y2 - 4f) {
                float push = Math.abs(f.x - lg.x) < 1f ? -f.facing : (f.x > lg.x ? 1f : -1f);
                boolean shielded = f.shieldOn && f.shield > 0f;
                f.damage(14f, push * 360f, -150f, false);
                f.laserZapCd = 0.48f;
                if (!shielded) {
                    f.burnT = Math.max(f.burnT, 0.9f);
                }
                fx.ring(lg.x, f.y - 6f, lg.color, 26f, 0.28f);
                fx.sparks(lg.x, f.y - 6f, 0xFFFFFFFF, 14, 240f);
                sfxAt(shielded ? SoundFx.SHIELD : SoundFx.ZAP, lg.x, 0.88f, 1.02f);
                return;
            }
        }
    }

    private void updateStageSaws(Fighter f) {
        if (f.dead || f.down || f.iframes > 0f || f.spawnT > 0f
                || f.sawHitCd > 0f || arena.saws.isEmpty()) {
            return;
        }
        for (int i = 0, n = arena.saws.size(); i < n; i++) {
            Maps.SawBlade sw = arena.saws.get(i);
            float sx = sw.xAt(arena.worldTime);
            float sy = sw.yAt(arena.worldTime);
            float dx = f.x - sx;
            float dy = (f.y - 6f) - sy;
            float hitR = sw.r + Fighter.HALF_W;
            if (dx * dx + dy * dy <= hitR * hitR) {
                float push = Math.abs(dx) < 1f ? -f.facing : (dx >= 0f ? 1f : -1f);
                boolean shielded = f.shieldOn && f.shield > 0f;
                f.damage(15f, push * 410f, -185f, false);
                f.sawHitCd = 0.72f;
                fx.ring(sx, sy, sw.color, sw.r + 10f, 0.26f);
                fx.sparks(sx, sy, 0xFFFFFFFF, 16, 280f);
                sfxAt(shielded ? SoundFx.SHIELD : SoundFx.SLASH, sx, 0.90f, 0.86f);
                shake = Math.max(shake, 5.5f);
                return;
            }
        }
    }

    /** Detects a narrow-margin Perfect Dodge through active melee swings, projectiles, lasers, or saws! */
    private void checkPerfectDodge(Fighter f) {
        if (f.dead || f.evadeT <= 0f || f.evadeRewarded) {
            return;
        }
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter foe = fighters[i];
            if (foe == f || foe.dead || foe.team == f.team) continue;
            if (foe.meleeActive() || foe.whipMeleeActive()) {
                float d = weaponContactDistance(f, foe.handX(), foe.handY(), foe.tipX(), foe.tipY());
                boolean inFront = (f.x - foe.x) * foe.facing >= -12f;
                if (d <= 28f || (inFront && Math.abs(foe.x - f.x) <= foe.weaponReach() + 26f
                        && Math.abs(foe.y - f.y) <= 52f)) {
                    rewardPerfectDodge(f);
                    return;
                }
            }
        }
        for (int i = 0, n = shots.size(); i < n; i++) {
            Projectile p = shots.get(i);
            if (p.dead || p.owner < 0 || p.owner == f.id) continue;
            if (p.owner < activeFighterCount && fighters[p.owner].team == f.team) continue;
            float dx = p.x - f.x;
            float dy = p.y - (f.y - 6f);
            float rad = p.r + 28f;
            if (dx * dx + dy * dy <= rad * rad) {
                rewardPerfectDodge(f);
                return;
            }
        }
        for (int i = 0, n = arena.lasers.size(); i < n; i++) {
            Maps.LaserGate lg = arena.lasers.get(i);
            if (lg.stateAt(arena.worldTime) == Maps.LaserGate.ACTIVE
                    && Math.abs(f.x - lg.x) <= Fighter.HALF_W + 10f
                    && (f.y + Fighter.FEET) >= lg.y1 + 4f
                    && (f.y - Fighter.HEAD) <= lg.y2 - 4f) {
                rewardPerfectDodge(f);
                return;
            }
        }
        for (int i = 0, n = arena.saws.size(); i < n; i++) {
            Maps.SawBlade sw = arena.saws.get(i);
            float sx = sw.xAt(arena.worldTime);
            float sy = sw.yAt(arena.worldTime);
            float dx = f.x - sx;
            float dy = (f.y - 6f) - sy;
            float rad = sw.r + Fighter.HALF_W + 6f;
            if (dx * dx + dy * dy <= rad * rad) {
                rewardPerfectDodge(f);
                return;
            }
        }
    }

    private void rewardPerfectDodge(Fighter f) {
        f.evadeRewarded = true;
        feel.onDodge(f.id, f.x, f.y);
        f.abilityT = Math.max(0f, f.abilityT - 1.15f);
        f.counterSurgeT = 0.65f;
        f.cooldown = Math.min(f.cooldown, 0.05f);
        sfx(SoundFx.SHIELD);
        fx.ring(f.x, f.y - 8f, 0xFF38BDF8, 42f, 0.30f);
        fx.sparks(f.x, f.y - 8f, 0xFFFFD166, 14, 245f);
        fx.floatText(f.x, f.y - 56f, "PERFECT DODGE!", 0xFF38BDF8);
        if (!f.cpu && f.id == 0) {
            profile.perfectDodges++;
            profile.evaluateAchievements();
            vibrate(18);
        }
    }

    private static final int[][] GUNGAME_POOLS = {
            { Weapons.KATANA, Weapons.KUNAI, Weapons.GAUNTLETS, Weapons.NUNCHUCKS, Weapons.SWORD },
            { Weapons.BOOMERANG, Weapons.YOYO, Weapons.TONFA, Weapons.CROSSBOW, Weapons.SHURIKEN },
            { Weapons.FLAMETHROWER, Weapons.ICE_STAFF, Weapons.POTION, Weapons.PAINT_BRUSH, Weapons.LIGHT_WHEELS },
            { Weapons.HAMMER, Weapons.SNIPER, Weapons.ROCKET, Weapons.FLAIL, Weapons.TESLA_COIL },
            { Weapons.ENERGY_BLADE, Weapons.SCYTHE, Weapons.TITAN_GAUNTLET, Weapons.METEOR_STAFF, Weapons.VORTEX_BLADE }
    };

    private void resetGunGameState() {
        for (int t = 0; t < GUNGAME_TIERS - 1; t++) {
            int[] pool = GUNGAME_POOLS[t];
            gunGameLadder[t] = pool[rnd.nextInt(pool.length)];
        }
        gunGameLadder[GUNGAME_TIERS - 1] = Weapons.FIST; // Tier 6: Golden Champion Fists!
        gunGameTier[0] = 0;
        gunGameTier[1] = 0;
        gunGameRespawnT[0] = 0f;
        gunGameRespawnT[1] = 0f;
        if (mode == M_GUNGAME) {
            applyGunGameTier(fighters[0], 0);
            applyGunGameTier(fighters[1], 0);
        } else {
            fighters[0].goldenFists = false;
            fighters[1].goldenFists = false;
        }
    }

    private void applyGunGameTier(Fighter f, int tier) {
        int clamped = Math.max(0, Math.min(GUNGAME_TIERS - 1, tier));
        boolean finalFists = clamped == GUNGAME_TIERS - 1;
        int wep = finalFists ? Weapons.FIST : gunGameLadder[clamped];
        f.giveWeapon(wep);
        f.goldenFists = finalFists;
        if (f == fighters[0]) {
            f.masteryRank = profile.masteryRank(wep);
        }
    }

    private void updateGunGame(float dt) {
        boolean bothDead = fighters[0].dead && fighters[1].dead;
        for (int i = 0; i < 2; i++) {
            Fighter f = fighters[i];
            if (!f.dead) {
                continue;
            }
            if (gunGameRespawnT[i] <= 0f) {
                gunGameRespawnT[i] = 1.05f;
                int rival = 1 - i;
                if (!bothDead && !fighters[rival].dead) {
                    if (gunGameTier[rival] >= GUNGAME_TIERS - 1) {
                        roundWinsA = rival == 0 ? 1 : 0;
                        roundWinsB = rival == 1 ? 1 : 0;
                        if (rival == 0 && !isLocal()) {
                            profile.armsWins++;
                            profile.evaluateAchievements();
                        }
                        fx.ring(fighters[rival].x, fighters[rival].y - 10f, 0xFFFFD166, 48f, 0.48f);
                        fx.sparks(fighters[rival].x, fighters[rival].y - 10f, 0xFFFFE38A, 28, 360f);
                        fx.floatText(fighters[rival].x, fighters[rival].y - 64f,
                                "CHAMPION! GOLDEN K.O.!", 0xFFFFD166);
                        sfx(SoundFx.KO);
                        vibrate(60);
                        endMatch(rival == 0);
                        return;
                    }
                    gunGameTier[rival]++;
                    Fighter rk = fighters[rival];
                    applyGunGameTier(rk, gunGameTier[rival]);
                    applyBattleModifiers();
                    rk.health = Math.min(rk.maxHealth, rk.health + 22f);
                    rk.abilityT = 0f;
                    rk.skillFlashT = 0.28f;
                    sfx(SoundFx.PICKUP);
                    fx.ring(rk.x, rk.y - 10f, rk.goldenFists ? 0xFFFFD166 : 0xFF38BDF8, 34f, 0.36f);
                    fx.sparks(rk.x, rk.y - 10f, 0xFFFFE38A, 16, 250f);
                    fx.floatText(rk.x, rk.y - 62f,
                            rk.goldenFists ? "FINAL TIER \u00b7 GOLDEN FISTS!"
                                    : ("TIER " + (gunGameTier[rival] + 1) + "/6 \u00b7 " + Weapons.name(rk.weapon)),
                            rk.goldenFists ? 0xFFFFD166 : 0xFF72EFDD);
                }
            } else {
                gunGameRespawnT[i] -= dt;
                if (gunGameRespawnT[i] <= 0f) {
                    gunGameRespawnT[i] = 0f;
                    int rival = 1 - i;
                    float candA = Maps.safeSpawnX(arena, arena.spawnAx, arena.spawnAy + Fighter.FEET);
                    float candB = Maps.safeSpawnX(arena, arena.spawnBx, arena.spawnBy + Fighter.FEET);
                    boolean useA = fighters[rival].dead
                            ? (i == 0)
                            : (Math.abs(candA - fighters[rival].x) >= Math.abs(candB - fighters[rival].x));
                    float sx = useA ? candA : candB;
                    float sy = useA ? arena.spawnAy : arena.spawnBy;
                    f.reset(sx, sy);
                    f.faceDirection(fighters[rival].x >= sx ? 1 : -1);
                    applyGunGameTier(f, gunGameTier[i]);
                    f.spawnT = 0.85f;
                    applyBattleModifiers();
                    fx.ring(f.x, f.y - 6f, f.color, 30f, 0.32f);
                }
            }
        }
    }

    private void resetBombTagState() {
        bombTagCarrier = (roundNumber - 1) & 1;
        bombTagFuse = BOMBTAG_FUSE_START;
        bombTagPassCd = 0f;
        crownRespawnT[0] = 0f;
        crownRespawnT[1] = 0f;
        fighters[0].bombTagHaste = (mode == M_BOMBTAG && bombTagCarrier == 0);
        fighters[1].bombTagHaste = (mode == M_BOMBTAG && bombTagCarrier == 1);
    }

    private void passBombTag(int newCarrier) {
        if (newCarrier < 0 || newCarrier > 1 || bombTagCarrier == newCarrier) {
            return;
        }
        bombTagCarrier = newCarrier;
        bombTagPassCd = 0.55f;
        bombTagFuse = Math.max(bombTagFuse, 2.2f);
        fighters[0].bombTagHaste = (newCarrier == 0);
        fighters[1].bombTagHaste = (newCarrier == 1);
        Fighter f = fighters[newCarrier];
        fx.ring(f.x, f.y - 26f, 0xFFFF6B35, 30f, 0.32f);
        fx.sparks(f.x, f.y - 26f, 0xFFFFEA70, 14, 230f);
        fx.floatText(f.x, f.y - 58f, "TAGGED!", 0xFFFF6B35);
        sfx(SoundFx.PICKUP);
        vibrate(18);
    }

    private void updateBombTag(float dt) {
        if (bombTagPassCd > 0f) {
            bombTagPassCd = Math.max(0f, bombTagPassCd - dt);
        }
        int cIdx = Math.max(0, Math.min(1, bombTagCarrier));
        fighters[0].bombTagHaste = (cIdx == 0);
        fighters[1].bombTagHaste = (cIdx == 1);
        for (int i = 0; i < 2; i++) {
            if (!fighters[i].dead) {
                fighters[i].health = fighters[i].maxHealth;
            }
        }
        Fighter carrier = fighters[cIdx];

        // Mid-round respawn with fuse still ticking: hazard-aware safe spawn
        // (mirrors Crown Rush / Arms Race) so a hazard-killed fighter (carrier
        // or runner) respawns cleanly instead of ending or deadlocking the round.
        if ((fighters[0].dead || fighters[1].dead) && bombTagFuse > 0f) {
            for (int i = 0; i < 2; i++) {
                Fighter f = fighters[i];
                if (!f.dead) continue;
                if (crownRespawnT[i] <= 0f) {
                    crownRespawnT[i] = 1.35f;
                } else {
                    crownRespawnT[i] -= dt;
                    if (crownRespawnT[i] <= 0f) {
                        crownRespawnT[i] = 0f;
                        int rival = 1 - i;
                        float sx = Maps.safeSpawnX(arena,
                                i == 0 ? arena.spawnAx : arena.spawnBx,
                                (i == 0 ? arena.spawnAy : arena.spawnBy) + Fighter.FEET);
                        float sy = i == 0 ? arena.spawnAy : arena.spawnBy;
                        boolean farSpawn = fighters[rival].dead
                                || Math.abs(sx - fighters[rival].x) >= 220f;
                        if (!farSpawn) {
                            float other = Maps.safeSpawnX(arena,
                                    i == 0 ? arena.spawnBx : arena.spawnAx,
                                    (i == 0 ? arena.spawnBy : arena.spawnAy) + Fighter.FEET);
                            if (Math.abs(other - fighters[rival].x) > Math.abs(sx - fighters[rival].x)) {
                                sx = other;
                                sy = i == 0 ? arena.spawnBy : arena.spawnAy;
                            }
                        }
                        f.reset(sx, sy);
                        f.faceDirection(rival == 0 ? -1 : 1);
                        f.giveWeapon(i == 0 ? resolveP1Weapon() : resolveP2Weapon());
                        f.spawnT = 0.75f;
                        applyBattleModifiers();
                        if (i == 0) {
                            refreshP1MasteryRank();
                        }
                        if (i == cIdx) {
                            bombTagFuse = Math.max(bombTagFuse, 1.6f);
                        }
                        fx.ring(f.x, f.y - 6f, f.color, 30f, 0.32f);
                    }
                }
            }
            return; // fuse paused while a fighter is respawning; no tag/detonation
        }

        // Close-body tag when carrier sprints into opponent
        if (bombTagPassCd <= 0f && !fighters[0].dead && !fighters[1].dead
                && Math.abs(fighters[0].x - fighters[1].x) < 38f
                && Math.abs(fighters[0].y - fighters[1].y) < 54f) {
            passBombTag(1 - cIdx);
            cIdx = bombTagCarrier;
            carrier = fighters[cIdx];
        }
        if (rnd.nextFloat() < dt * (bombTagFuse < 3.0f ? 22f : 11f)) {
            fx.sparks(carrier.x + 8f, carrier.y - Fighter.HEAD - 26f,
                    bombTagFuse < 3.0f ? 0xFFFF3864 : 0xFFFFEA70, 2, 95f);
        }
        bombTagFuse = Math.max(0f, bombTagFuse - dt);
        if (bombTagFuse <= 0f) {
            float bx = carrier.x;
            float by = carrier.y - 12f;
            fx.ring(bx, by, 0xFFFFEA70, 32f, 0.42f);
            fx.ring(bx, by, 0xFFFF3864, 64f, 0.62f);
            fx.sparks(bx, by, 0xFFFFB703, 36, 480f);
            fx.sparks(bx, by, 0xFFFF3864, 20, 320f);
            fx.floatText(bx, by - 46f, "KABOOM!", 0xFFFF5252);
            shake = 16f;
            sfx(SoundFx.KO);
            vibrate(65);
            carrier.kill(cIdx == 0 ? -420f : 420f);
            onRoundEnd(cIdx == 0);
        }
    }

    private void resetCrownState() {
        crownCarrier = -1;
        crownStealCd = 0f;
        crownHold[0] = 0f;
        crownHold[1] = 0f;
        crownRespawnT[0] = 0f;
        crownRespawnT[1] = 0f;
        crownX = arena.bounds.centerX();
        float topFloor = !arena.platforms.isEmpty() ? arena.platforms.get(0).r.top : (arena.spawnAy + Fighter.FEET);
        for (int i = 1; i < arena.platforms.size(); i++) {
            RectF r = arena.platforms.get(i).r;
            if (crownX >= r.left + 20f && crownX <= r.right - 20f && r.top < topFloor) {
                topFloor = r.top;
            }
        }
        crownY = topFloor - 52f;
        crownVx = 0f;
        crownVy = 0f;
    }

    private void dropCrown(Fighter carrier, float pushDir) {
        if (crownCarrier != carrier.id) {
            return;
        }
        crownCarrier = -1;
        crownStealCd = 0.42f;
        crownX = carrier.x;
        crownY = carrier.y - 36f;
        crownVx = pushDir * 210f;
        crownVy = -370f;
        fx.ring(crownX, crownY, 0xFFFFD166, 26f, 0.30f);
        fx.sparks(crownX, crownY, 0xFFFFE38A, 14, 240f);
        fx.floatText(carrier.x, carrier.y - 58f, "CROWN DROPPED!", 0xFFFFD166);
        sfx(SoundFx.PICKUP);
    }

    private void updateCrownRush(float dt) {
        if (crownStealCd > 0f) {
            crownStealCd = Math.max(0f, crownStealCd - dt);
        }
        // Handle non-round-ending fighter K.O.s: +2.5s bonus to rival & fast 1.35s respawn!
        for (int i = 0; i < 2; i++) {
            Fighter f = fighters[i];
            if (f.dead) {
                boolean wasCarrier = crownCarrier == i;
                if (wasCarrier) {
                    // A K.O. forfeits the carrier's banked objective time.
                    // Otherwise a player could hold for 11.9 s, die with the
                    // crown, respawn, reclaim it and win 0.1 s later.
                    crownHold[i] = 0f;
                    dropCrown(f, i == 0 ? 1f : -1f);
                }
                if (crownRespawnT[i] <= 0f) {
                    crownRespawnT[i] = 1.35f;
                    int rival = 1 - i;
                    // Only a K.O. actually caused by the rival pays the bonus.
                    // Self-inflicted hazard/pit deaths no longer farm +2.5s.
                    if (!fighters[rival].dead && f.lastHitBy == rival && f.lastHitT > 0f) {
                        crownHold[rival] = Math.min(CROWN_TARGET_SECONDS, crownHold[rival] + 2.5f);
                        fx.floatText(fighters[rival].x, fighters[rival].y - 62f, "+2.5s K.O.!", 0xFFFFD166);
                    }
                } else {
                    crownRespawnT[i] -= dt;
                    if (crownRespawnT[i] <= 0f) {
                        crownRespawnT[i] = 0f;
                        float sx = Maps.safeSpawnX(arena, i == 0 ? arena.spawnAx : arena.spawnBx,
                                (i == 0 ? arena.spawnAy : arena.spawnBy) + Fighter.FEET);
                        float sy = i == 0 ? arena.spawnAy : arena.spawnBy;
                        f.reset(sx, sy);
                        f.faceDirection(i == 0 ? 1 : -1);
                        f.giveWeapon(i == 0 ? resolveP1Weapon() : resolveP2Weapon());
                        f.spawnT = 0.75f;
                        applyBattleModifiers();
                        if (i == 0) {
                            refreshP1MasteryRank();
                        }
                        fx.ring(f.x, f.y - 6f, f.color, 30f, 0.32f);
                    }
                }
            } else if (f.down && crownCarrier == i) {
                dropCrown(f, -f.facing);
            }
        }

        if (crownCarrier >= 0 && crownCarrier < 2 && !fighters[crownCarrier].dead) {
            Fighter c = fighters[crownCarrier];
            crownX = c.x;
            crownY = c.y - Fighter.HEAD - 18f;
            crownHold[crownCarrier] = Math.min(CROWN_TARGET_SECONDS, crownHold[crownCarrier] + dt);
            if (rnd.nextFloat() < dt * 7f) {
                fx.sparks(crownX, crownY, 0xFFFFE38A, 1, 45f);
            }
        } else {
            crownCarrier = -1;
            crownVy += 980f * dt;
            crownX += crownVx * dt;
            crownY += crownVy * dt;
            crownVx *= (float) Math.exp(-2.8f * dt);
            if (crownX < arena.bounds.left + 36f) {
                crownX = arena.bounds.left + 36f;
                crownVx = Math.abs(crownVx) * 0.7f;
            } else if (crownX > arena.bounds.right - 36f) {
                crownX = arena.bounds.right - 36f;
                crownVx = -Math.abs(crownVx) * 0.7f;
            }
            for (int k = 0; k < arena.platforms.size(); k++) {
                Maps.Platform pl = arena.platforms.get(k);
                RectF r = pl.r;
                if (crownX >= r.left + 6f && crownX <= r.right - 6f
                        && crownY + 12f >= r.top && crownY + 12f <= r.top + 28f && crownVy >= 0f) {
                    crownY = r.top - 12f;
                    crownX += pl.dx;
                    crownVy = crownVy > 130f ? -crownVy * 0.42f : 0f;
                }
            }
            for (int bi = 0; bi < arena.bumpers.size(); bi++) {
                Maps.Bumper bm = arena.bumpers.get(bi);
                float dx = crownX - bm.x;
                float dy = crownY - bm.y;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d < bm.r + 14f) {
                    float nx = d > 0.1f ? dx / d : 0f;
                    float ny = d > 0.1f ? dy / d : -1f;
                    crownVx = nx * 420f;
                    crownVy = Math.min(-260f, ny * 420f);
                    fx.ring(bm.x, bm.y, bm.color, bm.r + 8f, 0.22f);
                    break;
                }
            }
            boolean inHazard = crownY > arena.bounds.bottom - 30f;
            for (int h = 0; !inHazard && h < arena.hazards.size(); h++) {
                RectF hr = arena.hazards.get(h).r;
                if (crownX >= hr.left && crownX <= hr.right && crownY + 12f >= hr.top) {
                    inHazard = true;
                }
            }
            if (inHazard) {
                crownX = arena.bounds.centerX();
                crownY = (!arena.platforms.isEmpty() ? arena.platforms.get(0).r.top : arena.spawnAy) - 70f;
                crownVx = 0f;
                crownVy = 0f;
                fx.ring(crownX, crownY, 0xFFFFD166, 30f, 0.35f);
            }
            if (crownStealCd <= 0f) {
                for (int i = 0; i < 2; i++) {
                    Fighter f = fighters[i];
                    if (!f.dead && !f.down
                            && Math.abs(f.x - crownX) < 38f && Math.abs((f.y - 8f) - crownY) < 52f) {
                        crownCarrier = i;
                        fx.ring(f.x, f.y - 24f, 0xFFFFD166, 28f, 0.32f);
                        fx.sparks(f.x, f.y - 24f, 0xFFFFF3B0, 14, 210f);
                        fx.floatText(f.x, f.y - 56f, "CROWN CLAIMED!", 0xFFFFD166);
                        sfx(SoundFx.PICKUP);
                        break;
                    }
                }
            }
        }

        // Check if either fighter reached CROWN_TARGET_SECONDS!
        for (int i = 0; i < 2; i++) {
            if (crownHold[i] >= CROWN_TARGET_SECONDS - 0.001f) {
                phase = PH_ROUND_END;
                phaseT = 2.2f;
                roundTimedOut = false;
                roundDraw = false;
                if (i == 0) {
                    roundWinsA++;
                } else {
                    roundWinsB++;
                }
                shots.clear();
                releaseControls();
                shake = 10f;
                fx.ring(fighters[i].x, fighters[i].y - 16f, 0xFFFFD166, 60f, 0.7f);
                if (profile.voice) {
                    announce("Crown round!");
                }
                sfx(SoundFx.KO);
                vibrate(60);
                return;
            }
        }
    }

    private boolean updateJumpPads(Fighter f, boolean wasGround) {
        if (f.dead || f.down || arena.pads.isEmpty()) {
            return false;
        }
        for (int i = 0; i < arena.pads.size(); i++) {
            Maps.JumpPad pad = arena.pads.get(i);
            if (Math.abs(f.x - pad.x) <= pad.w * 0.5f + 6f
                    && Math.abs((f.y + Fighter.FEET) - pad.y) <= 22f) {
                boolean jumpedOffPad = wasGround && !f.onGround && f.vy < -400f;
                boolean pressedUpOnPad = f.onGround && f.aimY < -0.52f;
                if (jumpedOffPad || pressedUpOnPad) {
                    f.launchFromJumpPad(890f);
                    if (i < padPulse.length) {
                        padPulse[i] = 0.35f;
                    }
                    sfx(SoundFx.JUMP);
                    fx.ring(pad.x, pad.y - 4f, 0xFF51E5FF, 28f, 0.32f);
                    fx.sparks(pad.x, pad.y - 4f, 0xFF9EFFFF, 10, 210f);
                    return true;
                }
            }
        }
        return false;
    }

    private void checkBarrelMelee(Fighter a) {
        boolean normalSwing = a.meleeActive();
        boolean manualWhip = !normalSwing && a.whipMeleeActive();
        if (a.dead || (!normalSwing && !manualWhip)) {
            return;
        }
        int fighterId = Math.max(0, Math.min(3, a.id));
        int serial = normalSwing ? a.swingSerial : a.whipSerial;
        float hx = a.handX(), hy = a.handY(), tx = a.tipX(), ty = a.tipY();
        for (int i = 0; i < barrels.length; i++) {
            Barrel b = barrels[i];
            int[] hitSerials = normalSwing ? b.normalHitSerial : b.whipHitSerial;
            if (!b.active || serial == 0 || hitSerials[fighterId] == serial) continue;
            float d = pointSegmentDistance(b.x, b.y - 22f, hx, hy, tx, ty);
            if (a.weapon == Weapons.DUAL_SABERS || a.weapon == Weapons.TONFA
                    || (a.isFistStyle() && normalSwing)) {
                d = Math.min(d, pointSegmentDistance(b.x, b.y - 22f,
                        a.offHandX(), a.offHandY(), a.offTipX(), a.offTipY()));
            } else if (a.hasRearBlade()) {
                d = Math.min(d, pointSegmentDistance(b.x, b.y - 22f,
                        hx, hy, a.rearTipX(), a.rearTipY()));
            }
            if (a.weapon == Weapons.HOVER_BOOTS && normalSwing) {
                float fx = a.footX();
                float fy = a.footY();
                d = Math.min(d, pointSegmentDistance(b.x, b.y - 22f,
                        fx, fy, fx + a.facing * 20f, fy - 4f));
            }
            if (d <= 26f) {
                hitSerials[fighterId] = serial;
                b.hp -= Weapons.DEFS[a.weapon].damage;
                b.vx += (b.x >= a.x ? 1f : -1f) * 240f;
                b.vy = -90f;
                b.flashT = 0.16f;
                sfxAt(SoundFx.BLUNT, b.x, 0.76f, 1.08f);
                fx.sparks(b.x, b.y - 18f, 0xFFFFB347, 10, 220f);
                if (b.hp <= 0f) {
                    detonateBarrel(b, a.id);
                }
            }
        }
    }

    void detonateBarrel(Barrel b, int attackerId) {
        if (!b.active) return;
        b.active = false;
        float bx = b.x;
        float by = b.y - 16f;
        sfxAt(SoundFx.EXPLODE, bx, 1.0f, 0.88f);
        fx.ring(bx, by, 0xFFFFD166, 30f, 0.42f);
        fx.ring(bx, by, 0xFFFF5E1A, 58f, 0.55f);
        fx.sparks(bx, by, 0xFFFFC46B, 32, 460f);
        fx.sparks(bx, by, 0xFFFF4D6D, 16, 280f);
        shake = Math.max(shake, 13f);
        vibrate(28);
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (f.dead || f.iframes > 0f) continue;
            if (mode == M_PARTY && partyRule == 1 && attackerId >= 0 && attackerId < activeFighterCount
                    && fighters[attackerId] != f && fighters[attackerId].team == f.team) {
                continue;
            }
            float dx = f.x - bx;
            float dy = (f.y - 6f) - by;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d < 140f) {
                float t = 1f - d / 140f;
                boolean shielded = f.shieldOn && f.shield > 0f;
                float dealt = f.damage(28f * t + 7f,
                        (dx >= 0f ? 1f : -1f) * (440f * t + 130f),
                        -310f * t - 70f, false);
                if (attackerId >= 0 && attackerId < activeFighterCount && fighters[attackerId] != f) {
                    recordCombatHit(fighters[attackerId], f, dealt, shielded);
                } else if (dealt > 0f) {
                    fx.floatNumber(f.x, f.y - 52f, Math.max(1, Math.round(dealt)),
                            shielded ? 0xFF8FF0FF : 0xFFFF9F1C, dx >= 0f ? 1f : -1f);
                }
            }
        }
        // Chain-react adjacent barrels!
        for (int k = 0; k < barrels.length; k++) {
            Barrel other = barrels[k];
            if (other.active && Math.hypot(other.x - bx, (other.y - 16f) - by) < 140f) {
                detonateBarrel(other, attackerId);
            }
        }
    }

    private void updateStageInteractives(float dt) {
        for (int i = 0; i < padPulse.length; i++) {
            if (padPulse[i] > 0f) {
                padPulse[i] = Math.max(0f, padPulse[i] - dt);
            }
        }
        for (int i = 0, n = arena.pylons.size(); i < n; i++) {
            Maps.SkillPylon sp = arena.pylons.get(i);
            if (sp.cooldown > 0f) {
                sp.cooldown = Math.max(0f, sp.cooldown - dt);
            }
        }
        if (isFootball() || spawnTimer > 1e6f) {
            return;
        }
        for (int i = 0; i < barrels.length; i++) {
            Barrel b = barrels[i];
            if (!b.active) continue;
            if (b.flashT > 0f) b.flashT = Math.max(0f, b.flashT - dt);
            if (b.portalCd > 0f) b.portalCd = Math.max(0f, b.portalCd - dt);
            if (b.portalCd <= 0f && !arena.portals.isEmpty()) {
                for (int pi = 0, pn = arena.portals.size(); pi < pn; pi++) {
                    Maps.PortalPair pp = arena.portals.get(pi);
                    if (Math.hypot(b.x - pp.ax, (b.y - 18f) - pp.ay) < 30f) {
                        b.x = pp.bx;
                        b.y = pp.by + 18f;
                        b.portalCd = 0.55f;
                        fx.ring(pp.bx, pp.by, pp.color, 22f, 0.26f);
                        break;
                    } else if (Math.hypot(b.x - pp.bx, (b.y - 18f) - pp.by) < 30f) {
                        b.x = pp.ax;
                        b.y = pp.ay + 18f;
                        b.portalCd = 0.55f;
                        fx.ring(pp.ax, pp.ay, pp.color, 22f, 0.26f);
                        break;
                    }
                }
            }
            b.vy += 1400f * dt;
            b.x += b.vx * dt;
            b.y += b.vy * dt;
            b.vx *= (float) Math.exp(-5.5f * dt);
            for (int k = 0; k < arena.platforms.size(); k++) {
                Maps.Platform pl = arena.platforms.get(k);
                RectF r = pl.r;
                if (b.x >= r.left + 8f && b.x <= r.right - 8f
                        && b.y >= r.top - 4f && b.y <= r.top + 32f && b.vy >= 0f) {
                    b.y = r.top;
                    b.x += pl.dx;
                    b.vy = 0f;
                    for (int ci = 0, cn = arena.conveyors.size(); ci < cn; ci++) {
                        Maps.Conveyor cv = arena.conveyors.get(ci);
                        if (b.x >= cv.x && b.x <= cv.x + cv.w && Math.abs(b.y - cv.y) <= 5f) {
                            b.x += cv.speed * dt;
                        }
                    }
                }
            }
            for (int h = 0; h < arena.hazards.size(); h++) {
                Maps.Hazard hz = arena.hazards.get(h);
                if (b.x >= hz.r.left && b.x <= hz.r.right && b.y >= hz.r.top) {
                    detonateBarrel(b, -1);
                    break;
                }
            }
            if (b.y > arena.bounds.bottom + 140f) {
                b.active = false;
            }
        }

        orbSpawnTimer -= dt;
        if (orbSpawnTimer <= 0f && !arena.platforms.isEmpty()) {
            orbSpawnTimer = 10.5f + rnd.nextFloat() * 3.5f;
            for (int i = 0; i < powerOrbs.length; i++) {
                PowerOrb orb = powerOrbs[i];
                if (!orb.active) {
                    int pIdx = arena.platforms.size() > 1
                            ? 1 + rnd.nextInt(arena.platforms.size() - 1) : 0;
                    RectF r = arena.platforms.get(pIdx).r;
                    orb.active = true;
                    orb.kind = rnd.nextBoolean() ? 0 : 1;
                    orb.x = r.left + 32f + rnd.nextFloat() * Math.max(16f, r.width() - 64f);
                    orb.y = r.top - 120f;
                    orb.vy = 0f;
                    orb.t = 0f;
                    break;
                }
            }
        }

        for (int i = 0; i < powerOrbs.length; i++) {
            PowerOrb orb = powerOrbs[i];
            if (!orb.active) continue;
            orb.t += dt;
            orb.vy = Math.min(260f, orb.vy + 520f * dt);
            orb.y += orb.vy * dt;
            for (int k = 0; k < arena.platforms.size(); k++) {
                RectF r = arena.platforms.get(k).r;
                if (orb.x >= r.left && orb.x <= r.right
                        && orb.y + 16f >= r.top && orb.y + 16f <= r.top + 30f && orb.vy >= 0f) {
                    orb.y = r.top - 16f;
                    orb.vy = 0f;
                }
            }
            for (int fi = 0; fi < activeFighterCount; fi++) {
                Fighter f = fighters[fi];
                if (f.dead) continue;
                if (Math.abs(f.x - orb.x) < 34f && Math.abs((f.y - 4f) - orb.y) < 48f) {
                    orb.active = false;
                    sfx(SoundFx.PICKUP);
                    if (orb.kind == 0) {
                        f.health = Math.min(f.maxHealth, f.health + 26f);
                        fx.ring(orb.x, orb.y, 0xFF38F29A, 24f, 0.34f);
                        fx.sparks(orb.x, orb.y, 0xFF8FFFD0, 12, 180f);
                    } else {
                        f.abilityT = 0f;
                        f.shield = f.maxShield;
                        f.shieldBroken = false;
                        fx.ring(orb.x, orb.y, 0xFFFFD166, 26f, 0.36f);
                        fx.sparks(orb.x, orb.y, 0xFFFFF3B0, 14, 210f);
                    }
                    break;
                }
            }
        }
    }

    /**
     * A drop is claimed deliberately: a human must press DOWN while standing on
     * it. Walking over one used to swap the weapon with no input at all, so a
     * bought weapon could silently become a worse one. The CPU keeps the old
     * walk-over grab so its behaviour is unchanged.
     */
    private void updatePickups(float dt) {
        // Reused rather than reallocated: this runs every frame, and 0.3.8 was
        // specifically about not handing the collector work during a fight.
        boolean[] grab = pickupGrab;
        for (int f = 0; f < activeFighterCount; f++) {
            Fighter ft = fighters[f];
            Stick st = f == 0 ? stickA : (f == 1 ? stickB : (f == 2 ? stickC : stickD));
            boolean rawDown = ft.shieldHeld || (st.active() && st.dy > 0.56f && Math.abs(st.dx) < 0.34f);
            grab[f] = ft.cpu || (rawDown && !downPrev[f]);
            downPrev[f] = rawDown;
        }
        for (int i = pickups.size() - 1; i >= 0; i--) {
            Pickup pk = pickups.get(i);
            pk.t += dt;
            pk.vy += 1500f * dt;
            pk.y += pk.vy * dt;
            for (int k = 0; k < arena.platforms.size(); k++) {
                RectF r = arena.platforms.get(k).r;
                if (pk.x > r.left && pk.x < r.right && pk.y + 12 > r.top && pk.y + 12 < r.top + 40
                        && pk.vy > 0) {
                    pk.y = r.top - 12;
                    pk.vy = 0;
                    pk.onGround = true;
                }
            }
            for (int f = 0; f < activeFighterCount; f++) {
                Fighter ft = fighters[f];
                if (ft.dead) {
                    continue;
                }
                if (grab[f] && Math.abs(ft.x - pk.x) < 38f && Math.abs(ft.y - pk.y) < 60f) {
                    int previous = ft.weapon;
                    ft.giveWeapon(pk.weapon);
                    if (f == 0) {
                        refreshP1MasteryRank();
                    }
                    sfx(SoundFx.PICKUP);
                    fx.ring(pk.x, pk.y, Weapons.color(pk.weapon), 18, 0.35f);
                    pickups.remove(i);
                    // Leave what you were carrying on the floor, so a swap is
                    // never a loss and the old weapon can be picked back up.
                    if (previous != Weapons.FIST && previous != pk.weapon) {
                        Pickup back = new Pickup();
                        back.weapon = previous;
                        back.x = pk.x;
                        back.y = pk.y - 6f;
                        back.vy = -140f;
                        pickups.add(back);
                    }
                    break;
                }
            }
        }
    }

    private void spawnPickup() {
        if (arena.platforms.isEmpty()) {
            return;
        }
        Maps.Platform pl = arena.platforms.get(rnd.nextInt(arena.platforms.size()));
        float x = pl.r.left + 40 + rnd.nextFloat() * Math.max(20, pl.r.width() - 80);
        Pickup pk = new Pickup();
        pk.weapon = rndWeapon();
        pk.x = x;
        pk.y = pl.r.top - 160;
        pickups.add(pk);
    }

    private void checkHazards(Fighter f, float dt) {
        if (f.dead || f.iframes > 0f || f.spawnT > 0f) {
            f.hazardContacted = null;
            f.hazardContactT = 0f;
            f.hazardEntryStunned = false;
            return;
        }
        boolean touchingHazard = false;
        for (int i = 0; i < arena.hazards.size(); i++) {
            Maps.Hazard hz = arena.hazards.get(i);
            RectF r = hz.r;
            float halfW = f.down ? 30f : Fighter.HALF_W;
            float top = f.down ? 16f : (f.crouch ? Fighter.CROUCH_HEAD : Fighter.HEAD);
            float bot = f.down ? 16f : Fighter.FEET;
            boolean inside = f.x + halfW > r.left && f.x - halfW < r.right
                    && f.y + bot > r.top && f.y - top < r.bottom;
            if (!inside) {
                continue;
            }
            touchingHazard = true;
            if (hz.type == Maps.HAZ_WATER) {
                f.burnT = 0f;
            }
            boolean newHazard = f.hazardContacted != hz;
            if (newHazard) {
                f.hazardContacted = hz;
                f.hazardContactT = 0f;
                f.hazardEntryStunned = false;
            }
            f.hazardContactT += dt;
            // Instant KO is meant for "fell in the lava", not "clipped the lip
            // for one frame". Requiring a brief settle keeps the mantle and
            // cliff-brake rescues working while still making the pit fatal to
            // anyone who actually ends up in it. Ring-out and bomb tag stay
            // strictly binary: those modes are about crossing a boundary.
            // 0.30 s is comfortably longer than a mantle takes to engage, so a
            // fighter hauling itself out survives; anything that actually stays
            // in the pit still dies almost immediately.
            boolean settledInPit = f.hazardContactT >= 0.30f && f.mantleT <= 0f;
            if (mode == M_KOOUT || mode == M_BOMBTAG
                    || (profile.instantKO && settledInPit)) {
                f.kill(0);
                fx.ring(f.x, f.y, mode == M_KOOUT ? 0xFFFFD166 : 0xFFFF9F43, 38, 0.5f);
                fx.blood(f.x, f.y, f.accent, 10, 0);
                if (mode == M_KOOUT) {
                    fx.floatText(f.x, f.y - 36f, "RING OUT!", 0xFFFFD166);
                }
                shake = 10f;
                return;
            }
            // Per-arena hazard identity: a stage whose whole point is the pit
            // hurts far more than a cosmetic edge strip. See Maps.Hazard.
            float dps = hz.dps(f.hazardContactT);
            // Dedicated hazard DoT respects a held shield without awarding
            // Perfect Guard parries, and never cancels ledge mantles or injects
            // per-tick combat hitstun/combo inflation.
            f.applyHazardDamage(dps * dt);
            f.flashT = 0.08f;
            // Only stun on a real soak (>= 0.12s), never a 1-frame graze, and
            // never while mantling out of a pit lip.
            if (!f.hazardEntryStunned && f.hazardContactT >= 0.12f && f.mantleT <= 0f) {
                f.hazardEntryStunned = true;
                float stun = hz.entryStun();
                if (stun > 0f) {
                    f.hurtT = Math.max(f.hurtT, stun);
                    f.attackT = 0f;
                    f.attacking = false;
                    f.whipSlashT = 0f;
                }
            }
            // Entry bite: horizontal shove only on ground entry (never airborne near a lip).
            if (newHazard) {
                float hRate = hz.type == Maps.HAZ_WATER ? 1.24f
                        : (hz.type == Maps.HAZ_SPIKES ? 0.84f : 1.0f);
                sfxAt(SoundFx.HAZARD, f.x, hz.isSevere() ? 0.84f : 0.58f, hRate);
                float kb = hz.entryKnockback();
                if (kb > 0f && f.mantleT <= 0f && f.onGround) {
                    float dir = f.x < r.centerX() ? -1f : 1f;
                    f.vx += dir * kb * 0.45f;
                    f.impulseT = Math.max(f.impulseT, 0.10f);
                }
                if (hz.isSevere()) {
                    shake = Math.max(shake, hz.type == Maps.HAZ_LAVA ? 7f : 4f);
                    fx.floatText(f.x, f.y - 46f,
                            hz.type == Maps.HAZ_WATER ? "SWEPT!" : "BURN!", 0xFFFF7A3C);
                    if (!f.cpu) vibrate(22);
                }
            } else if (sfxIdGateT[SoundFx.HAZARD] <= 0f) {
                float hRate = hz.type == Maps.HAZ_WATER ? 1.22f
                        : (hz.type == Maps.HAZ_SPIKES ? 0.86f : 0.98f);
                sfxAt(SoundFx.HAZARD, f.x, 0.42f, hRate);
            }
            f.shieldDelay = Fighter.SHIELD_REGEN_DELAY;
            if (rnd.nextFloat() < dt * 11f) {
                int hCol = hz.type == Maps.HAZ_LAVA ? 0xFFFF7A3C
                        : (hz.type == Maps.HAZ_SPIKES ? 0xFFFF5277 : 0xFF7BE8FF);
                fx.sparks(f.x, f.y + 18f, hCol, 4, hz.type == Maps.HAZ_WATER ? 155f : 135f);
                if (hz.type == Maps.HAZ_LAVA) {
                    fx.dust(f.x, f.y + 12f, 0x883A2622, 2, 34f);
                } else if (hz.type == Maps.HAZ_WATER) {
                    fx.ring(f.x, r.top + 2f, 0x889AF0FF, 12f, 0.22f);
                }
            }
            if (f.health <= 0) {
                f.health = 0;
                f.kill(0);
                shake = 8f;
                // updateCrownRush() now forfeits a dead carrier's hold time on
                // every death path, not just gradual hazard damage.
            }
        }
        if (!touchingHazard) {
            f.hazardContacted = null;
            f.hazardContactT = 0f;
            f.hazardEntryStunned = false;
        }
    }

    private void checkBounds(Fighter f) {
        if (f.dead || f.iframes > 0f || f.spawnT > 0f) {
            return;
        }
        if (mode == M_KOOUT) {
            boolean sideOut = f.x < arena.bounds.left - 48f || f.x > arena.bounds.right + 48f;
            boolean skyOut = f.y < arena.bounds.top - 115f && f.vy < -180f;
            boolean pitOut = f.y > arena.bounds.bottom + 100f;
            if (sideOut || skyOut || pitOut) {
                float bx = Math.max(arena.bounds.left + 24f, Math.min(arena.bounds.right - 24f, f.x));
                float by = Math.max(arena.bounds.top + 36f, Math.min(arena.bounds.bottom - 24f, f.y));
                fx.ring(bx, by, 0xFFFF3864, 52f, 0.55f);
                fx.ring(bx, by, 0xFFFFD166, 30f, 0.40f);
                fx.sparks(bx, by, 0xFFFFD166, 26, 420f);
                fx.floatText(bx, by - 28f, "RING OUT!", 0xFFFFD166);
                shake = Math.max(shake, 12f);
                f.kill(f.vx * 0.4f);
            }
            return;
        }
        if (f.y > arena.bounds.bottom + 140) {
            f.kill(0);
        }
    }

    private void checkPartyRoundEnd() {
        if (partyRule == 1) {
            boolean team0Alive = (!fighters[0].dead) || (activeFighterCount > 2 && !fighters[2].dead);
            boolean team1Alive = (!fighters[1].dead) || (activeFighterCount > 3 && !fighters[3].dead);
            if (!team0Alive || !team1Alive) {
                phase = PH_ROUND_END;
                phaseT = 2.2f;
                roundTimedOut = false;
                roundDraw = !team0Alive && !team1Alive;
                if (!roundDraw) {
                    if (team0Alive) roundWinsA++;
                    else roundWinsB++;
                }
                shots.clear();
                releaseControls();
                shake = 10f;
                fx.ring((fighters[0].x + fighters[1].x) * 0.5f,
                        (fighters[0].y + fighters[1].y) * 0.5f - 10f, 0xFFFFE38A, 60, 0.7f);
                if (profile.voice) {
                    announce(roundDraw ? "Double K O!" : "K O!");
                }
                sfx(SoundFx.KO);
                vibrate(60);
            }
        } else {
            int aliveCount = 0;
            int lastAlive = -1;
            for (int i = 0; i < activeFighterCount; i++) {
                if (!fighters[i].dead) {
                    aliveCount++;
                    lastAlive = i;
                }
            }
            if (aliveCount <= 1) {
                phase = PH_ROUND_END;
                phaseT = 2.2f;
                roundTimedOut = false;
                roundDraw = (lastAlive < 0);
                if (lastAlive >= 0 && lastAlive < 4) {
                    partyCrowns[lastAlive]++;
                    roundWinsA = partyCrowns[0];
                    int bestRival = 0;
                    for (int i = 1; i < activeFighterCount; i++) {
                        bestRival = Math.max(bestRival, partyCrowns[i]);
                    }
                    roundWinsB = bestRival;
                    fx.floatText(fighters[lastAlive].x, fighters[lastAlive].y - 58f,
                            fighters[lastAlive].name + " CROWN!", fighters[lastAlive].color);
                }
                shots.clear();
                releaseControls();
                shake = 10f;
                if (profile.voice) {
                    announce(roundDraw ? "Double K O!" : "K O!");
                }
                sfx(SoundFx.KO);
                vibrate(60);
            }
        }
    }

    private void onRoundEnd(boolean aDead) {
        phase = PH_ROUND_END;
        phaseT = 2.2f;
        roundTimedOut = false;
        boolean bDead = fighters[1].dead;
        if (aDead && bDead) {
            // A draw does not award a point. This also prevents a 2-2 score from
            // being sent through endMatch(false) as a contradictory "defeat".
            roundDraw = true;
        } else if (bDead) {
            roundWinsA++;
        } else {
            roundWinsB++;
        }
        shots.clear(); // no post-K.O. projectile can kill the declared winner
        releaseControls();
        shake = 10f;
        fx.ring((fighters[0].x + fighters[1].x) * 0.5f,
                (fighters[0].y + fighters[1].y) * 0.5f - 10, 0xFFFFE38A, 60, 0.7f);
        if (profile.voice) {
            announce(roundDraw ? "Double K O!" : "K O!");
        }
        sfx(SoundFx.KO);
        vibrate(60);
    }

    /** Round clock expired: the healthier fighter takes the round. */
    private void onRoundTimeout() {
        phase = PH_ROUND_END;
        phaseT = 2.2f;
        roundTimedOut = true;
        if (mode == M_PARTY && partyRule != 1) {
            int bestIdx = -1;
            float bestPct = -1f;
            boolean tie = false;
            for (int i = 0; i < activeFighterCount; i++) {
                Fighter fi = fighters[i];
                float pct = fi.dead ? -1f : (fi.health / Math.max(1f, fi.maxHealth));
                if (pct > bestPct + 0.02f) {
                    bestPct = pct;
                    bestIdx = i;
                    tie = false;
                } else if (Math.abs(pct - bestPct) <= 0.02f && pct > 0f) {
                    tie = true;
                }
            }
            roundDraw = tie || bestIdx < 0;
            if (!roundDraw) {
                partyCrowns[bestIdx]++;
                roundWinsA = partyCrowns[0];
                int bestRival = 0;
                for (int i = 1; i < activeFighterCount; i++) {
                    bestRival = Math.max(bestRival, partyCrowns[i]);
                }
                roundWinsB = bestRival;
            }
            shots.clear();
            releaseControls();
            shake = 6f;
            if (profile.voice) {
                announce(roundDraw ? "Time up, draw" : "Time up");
            }
            sfx(SoundFx.KO);
            vibrate(40);
            return;
        }
        if (mode == M_GUNGAME) {
            // Arms Race has one timed round: tier progress is the score. On an
            // equal tier, prefer the fighter who actually dealt more damage,
            // then remaining health. The previous implementation computed an
            // unused dmgA/dmgB pair and made the health term smaller than its
            // own draw threshold, so same-tier timeouts were always draws.
            int tA = gunGameTier[0], tB = gunGameTier[1];
            float hpA = fighters[0].dead ? 0f : (fighters[0].health / Math.max(1f, fighters[0].maxHealth));
            float hpB = fighters[1].dead ? 0f : (fighters[1].health / Math.max(1f, fighters[1].maxHealth));
            shots.clear();
            releaseControls();
            int verdict;
            if (tA != tB) {
                verdict = tA > tB ? 1 : -1;
            } else if (matchDamageDealt > matchDamageTaken + 0.01f) {
                verdict = 1;
            } else if (matchDamageTaken > matchDamageDealt + 0.01f) {
                verdict = -1;
            } else if (hpA > hpB + 0.001f) {
                verdict = 1;
            } else if (hpB > hpA + 0.001f) {
                verdict = -1;
            } else {
                verdict = 0;
            }
            if (verdict == 0) {
                endDraw();
            } else {
                boolean p1Won = verdict > 0;
                roundWinsA = p1Won ? 1 : 0;
                roundWinsB = p1Won ? 0 : 1;
                if (p1Won && !isLocal()) {
                    profile.armsWins++;
                    profile.evaluateAchievements();
                }
                endMatch(p1Won);
            }
            return;
        }
        float a;
        float b;
        if (mode == M_KOOUT) {
            // In Sumo KOOUT, lower accumulated knockback % takes the round on timeout.
            a = -fighters[0].kooutDamage / 100f;
            b = -fighters[1].kooutDamage / 100f;
        } else if (mode == M_CROWN) {
            // In Crown Rush, whichever fighter held the Golden Crown longer takes the round.
            a = crownHold[0] / CROWN_TARGET_SECONDS;
            b = crownHold[1] / CROWN_TARGET_SECONDS;
        } else if (mode == M_BOMBTAG) {
            // In Bomb Tag, whoever is NOT holding the bomb takes the round on timeout.
            a = bombTagCarrier == 0 ? 0f : 1f;
            b = bombTagCarrier == 1 ? 0f : 1f;
        } else if (mode == M_PARTY && partyRule == 1) {
            a = ((fighters[0].dead ? 0f : fighters[0].health)
                    + (fighters[2].dead ? 0f : fighters[2].health)) * 0.5f / 100f;
            b = ((fighters[1].dead ? 0f : fighters[1].health)
                    + (fighters[3].dead ? 0f : fighters[3].health)) * 0.5f / 100f;
        } else {
            a = fighters[0].health / Math.max(1f, fighters[0].maxHealth);
            b = fighters[1].health / Math.max(1f, fighters[1].maxHealth);
        }
        roundDraw = Math.abs(a - b) < 0.02f;
        if (!roundDraw) {
            if (a > b) {
                roundWinsA++;
            } else {
                roundWinsB++;
            }
        }
        shots.clear();
        releaseControls();
        shake = 6f;
        if (profile.voice) {
            announce(roundDraw ? "Time up, draw" : "Time up");
        }
        sfx(SoundFx.KO);
        vibrate(40);
    }

    /** Football match clock expired: the score decides, a tie is a draw. */
    private void endFootballOnTime() {
        if (roundWinsA == roundWinsB) {
            endDraw();
        } else {
            endMatch(roundWinsA > roundWinsB);
        }
    }

    /** A draw ends the match without touching wins, losses or the streak. */
    private void endDraw() {
        playerWon = false;
        drawn = true;
        phase = PH_MATCH_END;
        phaseT = 1.3f;
        resultTitle = "DRAW";
        resultCoins = 25;
        resultStreakBonus = 0;
        resultXp = 25;
        resultSub = (isFootball() ? "Goals " : "Rounds ") + roundWinsA + " - " + roundWinsB
                + "  ·  " + arena.name;
        profile.totalShieldBreaks += matchShieldsBroken;
        profile.maxComboEver = Math.max(profile.maxComboEver, matchMaxCombo);
        // One synchronous commit instead of addXp + addCoins + a redundant save.
        leveledUpBanner = profile.grantMatchRewards(resultXp, resultCoins);
        vibrate(20);
        if (profile.voice) {
            announce("Draw");
        }
    }

    /**
     * Rolls the next arena for a RANDOM ARENA match.
     *
     * Random was previously rolled once in the lobby and then pinned: every
     * round and every REMATCH replayed that one map, so "random" meant one
     * random pick repeated. Rotation belongs here, at the boundaries where a
     * new arena is actually installed, and it must never fire for a chosen
     * arena or a custom stage.
     */
    private void rollRandomArena() {
        if (!arenaRandom || isFootball()) {
            return;
        }
        int next = rnd.nextInt(Maps.ALL.length);
        // Never repeat the map that is already up: a rotation that can serve
        // the same arena twice running reads as "it did not change".
        if (Maps.ALL.length > 1 && next == arenaIndex) {
            next = (next + 1 + rnd.nextInt(Maps.ALL.length - 1)) % Maps.ALL.length;
        }
        arenaIndex = next;
    }

    private void nextRound() {
        if (isFootball()) {
            if (roundWinsA >= 3 || roundWinsB >= 3) {
                endMatch(roundWinsA > roundWinsB);
                return;
            }
            releaseControls();
            fighters[0].reset(arena.spawnAx, arena.spawnAy);
            fighters[1].reset(arena.spawnBx, arena.spawnBy);
            fighters[0].giveWeapon(Weapons.FIST);
            fighters[1].giveWeapon(Weapons.FIST);
            fighters[0].faceDirection(1);
            fighters[1].faceDirection(-1);
            football.reset();
            grantRoundBursts();
            phase = PH_INTRO;
            phaseT = 3.4f;
            lastCount = -1;
            countAnnounced = false;
            return;
        }
        if (mode == M_PARTY && partyRule != 1) {
            for (int i = 0; i < activeFighterCount; i++) {
                if (partyCrowns[i] >= 2) {
                    endMatch(i == 0);
                    return;
                }
            }
        } else if (roundWinsA >= 2 || roundWinsB >= 2) {
            endMatch(roundWinsA > roundWinsB);
            return;
        }
        if (roundNumber >= MAX_ROUNDS + (mode == M_PARTY && partyRule != 1 ? 3 : 0)) {
            // Every round was drawn: the match itself is a draw, not a loop.
            endDraw();
            return;
        }
        roundNumber++;
        roundDamageTaken = 0f;
        roundDraw = false;
        roundTimedOut = false;
        roundClock = ROUND_SECONDS;
        releaseControls();
        rollRandomArena();
        arena = (useCustomArena && customArena != null) ? customArena : Maps.ALL[arenaIndex];
        stageMotionTime = 0f;
        arena.resetMotion();
        fighters[0].reset(Maps.safeSpawnX(arena, arena.spawnAx, arena.spawnAy + Fighter.FEET),
                arena.spawnAy);
        fighters[1].reset(Maps.safeSpawnX(arena, arena.spawnBx, arena.spawnBy + Fighter.FEET),
                arena.spawnBy);
        fighters[0].faceDirection(1);
        fighters[1].faceDirection(-1);
        fighters[0].giveWeapon(resolveP1Weapon());
        fighters[1].giveWeapon(resolveP2Weapon());
        fighters[0].faceDirection(1);
        fighters[1].faceDirection(-1);
        if (mode == M_PARTY) {
            setupPartyExtraFighters();
        }
        grantRoundBursts();
        currentGravScale = 1f;
        randomGravTimer = 4.5f;
        if (battleModifier == MOD_MIRROR) {
            if (mode == M_BOSS) {
                fighters[0].giveWeapon(fighters[1].weapon);
            } else {
                int mirrorWep = rndWeapon();
                for (int i = 0; i < activeFighterCount; i++) {
                    fighters[i].giveWeapon(mirrorWep);
                }
            }
        }
        applyBattleModifiers();
        refreshP1MasteryRank();
        mysterySwapTimer = battleModifier == MOD_MIRROR ? 10.0f : 9.0f;
        p1Combo = 0;
        p1ComboTimer = 0f;
        shots.clear();
        pickups.clear();
        orbSpawnTimer = 8.5f;
        spawnArenaProps();
        resetCrownState();
        resetBombTagState();
        phase = PH_INTRO;
        phaseT = 3.4f;
        lastCount = -1;
        countAnnounced = false;
        cpu.reset();
        cpu2.reset();
        cpu3.reset();
        hitStop = 0f;
        cameraReady = false;
        zoomHold = 0f;
        updateCamera(0f);
    }

    private void onEnemyDown() {
        shots.clear();
        releaseControls();
        wave++;
        if (wave > profile.bestWave) {
            profile.bestWave = wave;
            newRecordBanner = true;
        }
        fighters[0].score = wave - 1;
        profile.addCoins(20);
        feel.onReward(fighters[1].x, fighters[1].y);
        fx.floatText(fighters[1].x, fighters[1].y - 60, "+20", 0xFFFFD166);
        phase = PH_SURVIVAL_BREAK;
        phaseT = 1.8f;
        shake = 8f;
        if (profile.voice) {
            announce("Wave " + wave);
        }
    }

    private void onBossDown() {
        shots.clear();
        pickups.clear();
        releaseControls();
        bossesDefeated++;
        profile.addCoins(25);
        feel.onReward(fighters[1].x, fighters[1].y);
        fx.floatText(fighters[1].x, fighters[1].y - 60f, "+25", 0xFFFFD166);
        shake = 10f;
        sfx(SoundFx.KO);
        vibrate(65);
        if (bossesDefeated >= BOSS_NAMES.length) {
            profile.bossClears++;
            newRecordBanner = true;
            endMatch(true);
            return;
        }
        phase = PH_BOSS_BREAK;
        phaseT = 2.0f;
        if (profile.voice) {
            announce(BOSS_NAMES[bossIndex] + " defeated");
        }
    }

    private void spawnWave() {
        Fighter p = fighters[0];
        Fighter e = fighters[1];
        // Survival used to cap the player at 100 HP while enemy HP climbed 26
        // per wave (+26% of the player's whole bar), so it became unwinnable by
        // about wave 4. Now the player grows a little and the curve is gentler.
        p.maxHealth = Math.min(140f, 100f + (wave - 1) * 6f);
        p.health = Math.min(p.maxHealth, p.health + 30f);
        p.shield = p.maxShield;
        float hpm = 70f + wave * 18f;
        e.reset(Maps.safeSpawnX(arena, arena.spawnBx, arena.spawnBy + Fighter.FEET),
                arena.spawnBy);
        grantRoundBursts();
        e.maxHealth = hpm;
        e.health = hpm;
        int waveSkin = SKINS[(wave * 3 + 1) % SKINS.length];
        if (waveSkin == p.color) {
            waveSkin = opponentColor();
        }
        e.color = wave == 1 ? opponentColor() : waveSkin;
        int w = rndWeapon();
        e.giveWeapon(w);
        e.hair = cpuArchetypeHair(w, wave);
        e.backGear = cpuArchetypeBackGear(w, wave);
        e.character = cpuCharacter(w, wave);
        e.accent = cpuArchetypeAccent(w);
        e.faceDirection(e.x >= p.x ? -1 : 1);
        e.name = "WAVE " + wave;
        e.cpu = true;
        applyBattleModifiers();
        cpu.reset();
        phase = PH_FIGHT;
        spawnTimer = 3f;
    }

    private void endMatch(boolean won) {
        playerWon = won;
        phase = PH_MATCH_END;
        phaseT = 1.3f;
        drawn = false;
        if (won) {
            resultTitle = isLocal() ? "P1 WINS" : "VICTORY";
            resultCoins = mode == M_SURVIVAL ? 40 : (mode == M_BOSS ? 100 : (mode == M_GUNGAME ? 85 : 70));
            profile.wins++;
            profile.streak++;
            profile.bestStreak = Math.max(profile.bestStreak, profile.streak);
            // The streak was incremented, saved and shown on the menu but never
            // paid for. +10 per consecutive win, capped at +50.
            resultStreakBonus = Math.min(50, Math.max(0, profile.streak - 1) * 10);
            resultCoins += resultStreakBonus;
            if (dailyBountyActive) {
                long today = currentEpochDay();
                if (profile.canPlayDailyBounty(today)) {
                    profile.lastBountyDay = today;
                    profile.bountyClears++;
                    resultCoins += 150;
                    resultTitle = "BOUNTY CLEARED!";
                }
            }
        } else {
            resultTitle = isLocal() ? "P2 WINS" : "DEFEAT";
            resultCoins = 15;
            resultStreakBonus = 0;
            profile.losses++;
            profile.streak = 0;
        }
        if (mode == M_SURVIVAL) {
            if (wave > profile.bestWave) {
                profile.bestWave = wave;
                newRecordBanner = true;
            }
            resultSub = "Reached wave " + wave + "  ·  Best wave " + profile.bestWave;
        } else if (mode == M_BOSS) {
            resultSub = "Bosses defeated " + bossesDefeated + "/" + BOSS_NAMES.length
                    + "  ·  Clears " + profile.bossClears;
        } else if (mode == M_PARTY) {
            if (partyRule == 1) {
                resultSub = "2V2 Team Rounds " + roundWinsA + " - " + roundWinsB + "  ·  " + arena.name;
            } else {
                resultSub = "P1:" + partyCrowns[0] + " P2:" + partyCrowns[1]
                        + " P3:" + partyCrowns[2]
                        + (activeFighterCount > 3 ? " P4:" + partyCrowns[3] : "")
                        + "  ·  " + arena.name;
            }
        } else if (mode == M_GUNGAME) {
            int p1Shown = Math.min(GUNGAME_TIERS, gunGameTier[0] + 1);
            int p2Shown = Math.min(GUNGAME_TIERS, gunGameTier[1] + 1);
            resultSub = "Arms Tier " + p1Shown + "/6 vs " + p2Shown + "/6  \u00b7  " + arena.name;
        } else {
            resultSub = (isFootball() ? "Goals " : "Rounds ") + roundWinsA + " - " + roundWinsB + "  ·  " + arena.name;
        }
        profile.totalShieldBreaks += matchShieldsBroken;
        profile.maxComboEver = Math.max(profile.maxComboEver, matchMaxCombo);
        resultXp = won
                ? (mode == M_BOSS ? 85 : 48 + Math.min(28, matchMaxCombo * 4))
                : (mode == M_SURVIVAL ? 16 + Math.max(0, wave - 1) * 12 : 20);
        // Rivalry records are match results, not a win for every K.O.
        if (mode == M_QUICK && fighters[1].cpu) {
            int rivalWeapon = fighters[1].weapon;
            int winsBefore = profile.rivalWins(rivalWeapon, profile.difficulty);
            int lossesBefore = profile.rivalLosses(rivalWeapon, profile.difficulty);
            profile.recordRivalResult(rivalWeapon, profile.difficulty, won);
            feel.rivalKey = profile.difficulty * Weapons.COUNT + rivalWeapon;
            feel.rivalWins = profile.rivalWins(rivalWeapon, profile.difficulty);
            feel.rivalLosses = profile.rivalLosses(rivalWeapon, profile.difficulty);
            if (won && lossesBefore >= 2 && lossesBefore > winsBefore) {
                feel.callout.clear().append("RIVAL DEFEATED \u00b7 ").append(Weapons.name(rivalWeapon));
                feel.calloutT = 1f;
            }
        }
        // Coalesce XP, coins, achievements and records into one disk commit.
        leveledUpBanner = profile.grantMatchRewards(resultXp, resultCoins);
        feel.onReward(fighters[1].x, fighters[1].y);
        sfx((won || isLocal()) ? SoundFx.VICTORY : SoundFx.DEFEAT);
        host.duckMusic(0.55f, 0.85f);
        syncMusicState(true);
        vibrate(won ? 40 : 20);
        if (profile.voice) {
            announce(isLocal() ? (won ? "Player one wins" : "Player two wins")
                    : (won ? "Victory" : "Defeat"));
        }
        if (won || isLocal()) {
            float z = Math.max(0.10f, zoom);
            fx.confetti(camX, camY, viewW / z, viewH / z);
        }
    }

    private void finishMatch() {
        restoreDailyBountyLobby();
        screen = S_RESULT;
        paused = false;
        uiBtnCount = 0;
        updateScreenPolicy();
    }

    private void updateWorldFx(float dt) {
        for (int i = 0; i < activeFighterCount; i++) {
            fighters[i].update(dt, arena, isFootball() || profile.gravity,
                    !isFootball() && profile.energyShield, false);
        }
        updateShots(dt);
        updatePickups(dt);
    }

    /**
     * Hands a dead fighter over to its jointed body. Runs before the hit-stop
     * guard so the corpse appears on the same frame as the KO, not three frames
     * of hit-stop later (which read as the loser blinking out of existence).
     */
    private void spawnRagdolls() {
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (f.justDown && !f.dead) {
                f.justDown = false;
                f.limp = 1f; // the body it already has goes fully limp
                fx.dust(f.x, f.y + Fighter.FEET, 0x77FFFFFF, 7, 30f);
                fx.ring(f.x, f.y + Fighter.FEET - 10f, 0xFFFFE38A, 24, 0.3f);
                shake = Math.max(shake, 7f);
                sfx(SoundFx.HIT);
                vibrate(25);
            }
            if (f.justDied) {
                f.justDied = false;
                f.ensureBody();
                // keep the pose it died in, don't teleport it
                f.body.reborn();
                fx.dust(f.x, f.y + Fighter.FEET, 0x66FFFFFF, 6, 26f);
                int killerId = f.lastHitT > 0f ? f.lastHitBy : -1;
                Fighter killer = killerId >= 0 && killerId < activeFighterCount && killerId != f.id
                        ? fighters[killerId] : null;
                if (killer == null) killerId = -1;
                float dirX = killer != null ? f.feelRig.reactionX : f.vx;
                float dirY = killer != null ? f.feelRig.reactionY : f.vy;
                float len = (float) Math.hypot(dirX, dirY);
                if (len < 0.01f) { dirX = f.facing; dirY = -0.35f; len = 1.06f; }
                dirX /= len;
                dirY /= len;
                int koWeapon = killer != null ? f.feelRig.reactionWeapon : f.weapon;
                float healthPct = fighters[0].health / Math.max(1f, fighters[0].maxHealth);
                boolean perfect = killerId == 0 && mode == M_QUICK && roundDamageTaken <= 0.01f
                        && healthPct >= 0.999f;
                int finishCombo = killerId == 0 ? p1Combo : 0;
                feel.onKO(f.id, killerId, f.x, f.y, dirX, dirY, koWeapon,
                        finishCombo, perfect, f.feelRig.reactionShieldBreak, healthPct);
                // The corpse is visual-only once dead. Preserve every live
                // fighter position/velocity and add a modest directional kick.
                if (killer != null) {
                    float extra = 65f + 45f * CombatFeel.massOf(koWeapon);
                    f.body.kick(dirX * extra, dirY * extra - 35f);
                }
                host.markDiagnostics(feel.rareFinish ? "feel_ko_rare" : "feel_ko_normal");
                if (feel.rareFinish) {
                    fx.sparks(f.x, f.y - 10f, 0xFFFFD166, feel.reduceEffects ? 5 : 22, 420f);
                    announce(perfect ? "Perfect finish" : "Combo finish");
                } else {
                    fx.sparks(f.x, f.y - 10f, 0xFFF2F6FF, feel.reduceEffects ? 3 : 12, 300f);
                }
            }
        }
    }

    private void updateRagdolls(float dt) {
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (f.down && f.body == null) {
                f.ensureBody();
            }
            Ragdoll body = f.body;
            if (body == null || !f.ragdolled()) {
                continue; // standing bodies are stepped by Fighter.update
            }
            body.facing = f.facing;
            body.hair = f.hair;
            body.accent = f.accent;
            body.openSideBounds = f.kooutMode;
            body.update(dt, arena, null, null, 0f, profile.gravity ? 1f : 0f);

            if (f.down) {
                // the hips are the fighter's real position while it is prone, so
                // hazards, the camera and projectiles all see the body
                f.x = body.x[Ragdoll.HIPS];
                f.y = body.y[Ragdoll.HIPS];
                boolean settled = body.quiet && f.downT > 0.85f;
                if (settled || f.downT > 1.9f || body.gone()) {
                    recoverFromRagdoll(f);
                }
            } else if (body.gone()) {
                f.body = null; // corpse has faded out
            }
        }
    }

    /** Stands a knocked-down fighter back up on whatever surface it is lying on. */
    private void recoverFromRagdoll(Fighter f) {
        if (f.dead) {
            return;
        }
        Ragdoll body = f.body;
        float hx = body != null ? body.x[Ragdoll.HIPS] : f.x;
        float hy = body != null ? body.y[Ragdoll.HIPS] : f.y;

        if (hy > arena.bounds.bottom + 60f) {
            f.down = false;
            f.kill(0); // fell out of the world while prone
            return;
        }

        float bestTop = Float.NaN;
        for (int i = 0; i < arena.platforms.size(); i++) {
            RectF r = arena.platforms.get(i).r;
            if (hx < r.left + Fighter.HALF_W || hx > r.right - Fighter.HALF_W) {
                continue;
            }
            if (r.top < hy - 40f || r.top > hy + 90f) {
                continue; // not the surface the body is lying on
            }
            if (Float.isNaN(bestTop) || r.top < bestTop) {
                bestTop = r.top;
            }
        }
        boolean grounded = !Float.isNaN(bestTop);
        float nx = Math.max(arena.bounds.left + Fighter.HALF_W,
                Math.min(arena.bounds.right - Fighter.HALF_W, hx));
        float ny = grounded ? bestTop - Fighter.FEET : hy - 10f;

        f.recoverAt(nx, ny);
        f.onGround = grounded;
        if (grounded) {
            fx.dust(nx, ny + Fighter.FEET, 0x88FFFFFF, 5, 22f);
        }
        sfx(SoundFx.JUMP);
    }

    /** Live fighters can go past the edge or below the floor before a K.O. */
    private float focusX(Fighter f) {
        float x = f.down && f.body != null ? f.body.x[Ragdoll.HIPS] : f.x;
        return Math.max(arena.bounds.left - 120f, Math.min(arena.bounds.right + 120f, x));
    }

    private float focusY(Fighter f) {
        float y = f.down && f.body != null ? f.body.y[Ragdoll.HIPS] : f.y;
        return Math.max(arena.bounds.top - 150f, Math.min(arena.bounds.bottom + 140f, y));
    }

    /** When the two constraints conflict, center instead of favoring one fighter. */
    private static float cameraClamp(float value, float low, float high) {
        if (low > high) return (low + high) * 0.5f;
        return Math.max(low, Math.min(high, value));
    }

    private void updateCamera(float dt) {
        if (isFootball()) {
            zoom = Math.min(viewW / 1560f, (viewH - 180f) / 500f);
            camX = (Football.WIDTH - viewW / zoom) * 0.5f;
            camY = Football.CEILING - 95f / zoom;
            cameraReady = true;
            return;
        }
        if (arena.platforms.isEmpty()) return;
        // Keep the last combat framing during a K.O./result. Corpses are free
        // to fall/fade without dragging the camera out of the fighting space.
        if (cameraReady && phase != PH_INTRO && phase != PH_FIGHT) return;
        float rawMinX = Float.MAX_VALUE;
        float rawMaxX = -Float.MAX_VALUE;
        float rawMinY = Float.MAX_VALUE;
        float rawMaxY = -Float.MAX_VALUE;
        int tracked = 0;
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (f.dead) continue;
            float fxX = focusX(f);
            float fxY = focusY(f);
            rawMinX = Math.min(rawMinX, fxX);
            rawMaxX = Math.max(rawMaxX, fxX);
            rawMinY = Math.min(rawMinY, fxY);
            rawMaxY = Math.max(rawMaxY, fxY);
            tracked++;
        }
        // Never let an out-of-world corpse pull the camera away from a fight.
        if (tracked == 0) return;

        float minX = rawMinX - 70f;
        float maxX = rawMaxX + 70f;
        float minY = rawMinY - Fighter.HEAD - 35f;
        float maxY = rawMaxY + Fighter.FEET + 22f;
        // In 3/4-human Party the extra joysticks occupy the upper corners.
        final float top = mode == M_PARTY && partyHumans >= 3 ? 210f : 105f;
        final float bottom = viewH - 180f;
        float fit = Math.min((viewW - 96f) / (maxX - minX), (bottom - top) / (maxY - minY));
        // Frame the fighters, not the arena rectangle. A map-based zoom floor
        // cuts people off on wide stages, at edges and while falling.
        float targetZoom = Math.max(ZOOM_MIN, Math.min(ZOOM, fit));
        if (cameraReady && dt > 0f) {
            zoomHold = Math.max(0f, zoomHold - dt);
            if (targetZoom < zoom - 0.005f) {
                zoom += (targetZoom - zoom) * (1f - (float) Math.exp(-14f * dt));
                zoomHold = 0.45f;
            } else if (targetZoom > zoom + 0.04f && zoomHold <= 0f) {
                zoom += (targetZoom - zoom) * (1f - (float) Math.exp(-2.4f * dt));
            }
        } else {
            zoom = targetZoom;
        }
        // A warp or knockback can separate fighters faster than the eased zoom
        // can respond. Guarantee that their bodies remain on screen immediately;
        // normal movement still uses the gentler HUD-safe target above.
        float hardFitX = (viewW - 48f) / (rawMaxX - rawMinX + 2f * (Fighter.HALF_W + 12f));
        float hardTop = top - 10f, hardBottom = bottom + 20f;
        float hardFitY = (hardBottom - hardTop)
                / (rawMaxY - rawMinY + Fighter.HEAD + Fighter.FEET + 16f);
        float hardFit = Math.min(hardFitX, hardFitY);
        if (zoom > hardFit) {
            zoom = Math.max(0.10f, hardFit);
            zoomHold = 0.45f;
        }

        float targetX = (minX + maxX) * 0.5f - viewW / (2f * zoom);
        float floor = arena.platforms.get(0).r.top;
        float low = maxY - bottom / zoom;
        float high = minY - top / zoom;
        float targetY = cameraClamp(floor - (bottom - 20f) / zoom, low, high);
        if (!cameraReady || dt <= 0f) {
            camX = targetX;
            camY = targetY;
        } else {
            float k = 1f - (float) Math.exp(-6f * dt);
            camX += (targetX - camX) * k;
            camY += (targetY - camY) * k;
        }

        // Keep useful edge context, but permit enough overscan to follow a live
        // fighter just beyond the wall or down a pit. Visibility wins over the
        // arena clamp; it cannot win if the viewport is mathematically too small.
        float viewWorldW = viewW / zoom;
        float viewWorldH = viewH / zoom;
        float overscan = 90f / zoom;
        float minCamX = arena.bounds.left - overscan;
        float maxCamX = arena.bounds.right + overscan - viewWorldW;
        camX = cameraClamp(camX, minCamX, maxCamX);
        float minCamY = Math.min(arena.bounds.top - 150f, high);
        float maxCamY = Math.max(arena.bounds.bottom + 250f - viewWorldH, low);
        camY = cameraClamp(camY, minCamY, maxCamY);

        float left = maxX - (viewW - 48f) / zoom;
        float right = minX - 48f / zoom;
        if (left <= right) {
            camX = cameraClamp(camX, left, right);
        } else {
            camX = cameraClamp(camX,
                    rawMaxX + Fighter.HALF_W - (viewW - 16f) / zoom,
                    rawMinX - Fighter.HALF_W - 16f / zoom);
        }
        if (low <= high) {
            camY = cameraClamp(camY, low, high);
        } else {
            camY = cameraClamp(camY,
                    rawMaxY + Fighter.FEET - hardBottom / zoom,
                    rawMinY - Fighter.HEAD - hardTop / zoom);
        }
        cameraReady = true;
    }

    // ------------------------------------------------------------------ draw

    /** One painter for the life of the game: it owns three Paints. */
    private Painter painter;

    /**
     * Feedback from successfully posted frames. A frame includes any time spent
     * waiting for the Surface as well as CPU drawing; it is not a GPU profile.
     * On a struggling device, drop one tier per 30 consistently slow frames
     * instead of making a player endure hundreds of slow frames first. Only
     * recover after eight consecutive fast windows, avoiding quality flicker.
     */
    synchronized void noteFrameTime(long spentNs) {
        noteFrameTime(spentNs, spentNs);
    }

    /**
     * Adaptive quality controller receiving both total frame wall time
     * (including Surface/VSync wait) and pure CPU simulation+draw work time.
     * Downgrades when wall time exceeds 20.5 ms; recovers when CPU work is
     * comfortably under budget (&lt; 11.5 ms) and wall time stays on pace
     * (&lt; 18.0 ms), so VSync-locked 60 Hz devices (~16.67 ms wall) can recover
     * back to full resolution after transient spikes.
     */
    synchronized void noteFrameTime(long spentNs, long workNs) {
        if (profile.quality != Profile.QUALITY_AUTO || spentNs < 0L) {
            return;
        }
        float ms = spentNs / 1_000_000f;
        float wMs = Math.max(0f, workNs / 1_000_000f);
        frameEmaMs = frameEmaMs < 0f ? ms : frameEmaMs + (ms - frameEmaMs) * 0.10f;
        workEmaMs = workEmaMs < 0f ? wMs : workEmaMs + (wMs - workEmaMs) * 0.10f;
        if (++qualityFrames < AUTO_WINDOW_FRAMES) {
            return;
        }
        qualityFrames = 0;
        if (frameEmaMs > 20.5f) {
            qualityFastWindows = 0;
            if (autoTier < AUTO_SCALES.length - 1) {
                autoTier++;
                applyAutoTier();
            }
        } else if (workEmaMs < 11.5f && frameEmaMs < 18.0f
                && autoTier > 0 && wantsHighFrameRate()) {
            // A cheap 30 Hz menu should not undo a tier learned during combat.
            if (++qualityFastWindows >= AUTO_FAST_WINDOWS) {
                qualityFastWindows = 0;
                autoTier--;
                applyAutoTier();
            }
        } else {
            qualityFastWindows = 0;
        }
    }

    private void applyAutoTier() {
        autoScale = AUTO_SCALES[autoTier];
        syncParticleBudget();
        host.markDiagnostics("quality_auto_" + Math.round(autoScale * 100f));
    }

    /** Requested tier before the small-screen readability floor is applied. */
    private float requestedRenderScale() {
        int q = profile.quality;
        if (q == Profile.QUALITY_AUTO) {
            return autoScale;
        }
        return Profile.QUALITY_SCALES[Math.max(0, Math.min(Profile.QUALITY_COUNT - 1, q))];
    }

    /** The physical buffer never falls below 360 pixels high, if possible. */
    private float effectiveRenderScale() {
        return Math.max(requestedRenderScale(), Math.min(1f, MIN_RENDER_HEIGHT / h));
    }

    /** The SurfaceView reads this when scheduling a buffer-size change. */
    synchronized float surfaceRenderScale() {
        return effectiveRenderScale();
    }

    private boolean lowDetail() {
        return requestedRenderScale() < 0.9f;
    }

    /** Keep the informative effects, but make their rasterisation cheaper. */
    private boolean leanFeel() {
        return requestedRenderScale() <= 0.6601f;
    }

    private void releaseOffscreen() {
        if (offscreenBitmap != null) {
            offscreenBitmap.recycle();
            offscreenBitmap = null;
        }
        offscreenCanvas = null;
        offW = 0;
        offH = 0;
    }

    /** Allocates (once per size change) the reduced-resolution render target. */
    private boolean ensureOffscreen(float rs) {
        int bw = Math.max(2, Math.round(w * rs));
        int bh = Math.max(2, Math.round(h * rs));
        if (offscreenBitmap == null && failedOffW == bw && failedOffH == bh) return false;
        if (offscreenBitmap == null || offW != bw || offH != bh) {
            releaseOffscreen();
            try {
                offscreenBitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                offscreenCanvas = new Canvas(offscreenBitmap);
                offW = bw;
                offH = bh;
                failedOffW = failedOffH = 0;
            } catch (Throwable ignored) {
                // A low-memory device should not repeatedly attempt the same
                // failing allocation on every frame. Draw directly instead;
                // retry for a different size or explicit settings change.
                releaseOffscreen();
                failedOffW = bw;
                failedOffH = bh;
                return false;
            }
        }
        blitPaint.setFilterBitmap(true);
        srcRect.set(0, 0, bw, bh);
        dstRect.set(0f, 0f, w, h);
        return true;
    }

    /**
     * Live SurfaceView path. Android composites a reduced Surface buffer to
     * the full view, so we can rasterise directly into it instead of also
     * software-scaling a bitmap over the entire phone screen every frame.
     * Logical coordinates and touch input always use the full view dimensions.
     * If the requested resize is still pending or an OEM ignores it, retain the
     * old offscreen path until the actual Surface is small enough.
     */
    synchronized void drawToSurface(Canvas canvas) {
        int cw = canvas.getWidth(), ch = canvas.getHeight();
        if (cw <= 0 || ch <= 0) {
            draw(canvas);
            return;
        }
        float rs = effectiveRenderScale();
        int targetW = Math.max(2, Math.round(w * rs));
        int targetH = Math.max(2, Math.round(h * rs));
        int mark = canvas.save();
        try {
            canvas.scale(cw / w, ch / h);
            if (rs < 0.999f && (cw > targetW + 1 || ch > targetH + 1)) {
                draw(canvas);
            } else {
                // Free the transition/fallback target once direct drawing is
                // possible, rather than retaining a second full-scene buffer.
                if (offscreenBitmap != null) releaseOffscreen();
                renderScene(canvas);
            }
        } finally {
            canvas.restoreToCount(mark);
        }
    }

    /**
     * General Canvas path (also used as the Surface resize fallback). It draws
     * into a reduced bitmap and scales up; virtual coordinates remain unchanged.
     */
    public synchronized void draw(Canvas canvas) {
        float rs = effectiveRenderScale();
        if (rs >= 0.999f || !ensureOffscreen(rs)) {
            renderScene(canvas);
            return;
        }
        Canvas oc = offscreenCanvas;
        int mark = oc.save();
        try {
            oc.scale(rs, rs);
            renderScene(oc);
        } finally {
            // A stray draw exception must not leave a dangling matrix on the
            // persistent offscreen canvas for every later frame.
            oc.restoreToCount(mark);
        }
        canvas.drawBitmap(offscreenBitmap, srcRect, dstRect, blitPaint);
    }

    private void renderScene(Canvas canvas) {
        if (painter == null) {
            painter = new Painter(canvas);
        } else {
            painter.beginFrame(canvas);
        }
        Painter g = painter;
        // Both drawWorld() and drawMenuBackground() issue a full-screen
        // gradient as their first primitive, so a redundant drawColor()
        // here is just full-screen overdraw (~2.6 M blended px/frame at
        // 1080p) that is completely overpainted. Removed.

        if (screen == S_PLAY || screen == S_RESULT) {
            drawWorld(g);
            if (screen == S_PLAY) {
                drawHud(g);
            }
            if (paused) {
                drawPause(g);
            }
            if (screen == S_RESULT) {
                drawResult(g);
            }
            return;
        }

        drawMenuBackground(g, screen);
        uiBtnCount = 0;
        if (screen == S_TITLE) {
            drawTitle(g);
        } else if (screen == S_MAPS) {
            drawMaps(g);
        } else if (screen == S_ARSENAL) {
            drawWeaponPicker(g, false);
        } else if (screen == S_LOADOUT) {
            drawLobby(g);
        } else if (screen == S_SETTINGS) {
            drawSettings(g);
        } else if (screen == S_STYLE) {
            drawStyle(g);
        } else if (screen == S_HOW) {
            drawHow(g);
        }
    }

    private void beginUi(Canvas c) {
        c.save();
        c.scale(scale, scale);
    }

    private void drawWorld(Painter g) {
        Canvas c = g.c;
        c.save();
        c.scale(scale, scale);

        float shx = 0, shy = 0;
        if (shake > 0.2f) {
            shx = (rnd.nextFloat() - 0.5f) * shake;
            shy = (rnd.nextFloat() - 0.5f) * shake;
        }
        // v0.4.0 B2: directional camera kick. This is draw-only - camX/camY,
        // zoom and every hitbox stay on the simulation values.
        if (feel.reduceEffects) {
            shx *= 0.25f;
            shy *= 0.25f;
        }
        // Rotating the whole software Canvas turns otherwise cheap, axis-aligned
        // sky/platform rectangles into rotated raster work on every impact.
        // Retain directional shake and zoom, but skip tilt at the lean tiers.
        float feelTilt = leanFeel() ? 0f : feel.tilt;
        float renderZoom = zoom + (feel.reduceEffects ? 0f : feel.zoomPunch);
        feelRenderZoom = renderZoom;
        shx += feel.shakeX;
        shy += feel.shakeY;
        // Draw full-viewport sky before applying feelTilt so rotated impact
        // frames never expose uncleared stale pixels in the four corners.
        g.gradient(0, 0, viewW, viewH, arena.skyTop, arena.skyBottom);

        if (Math.abs(feelTilt) > 0.02f) {
            c.save();
            c.translate(viewW * 0.5f, viewH * 0.5f);
            c.rotate(feelTilt);
            c.translate(-viewW * 0.5f, -viewH * 0.5f);
        }

        // Screen-space scenery with a small camera-driven parallax offset.
        // The previous world-scaled backdrop often ended up under the floor,
        // leaving most arenas looking like an empty gradient.
        drawBackdrop(g);

        c.save();
        c.scale(renderZoom, renderZoom);
        c.translate(-camX + shx / renderZoom, -camY + shy / renderZoom);
        drawArena(g);
        if (isFootball()) football.draw(g);
        drawStageInteractives(g);
        for (int i = 0; i < pickups.size(); i++) {
            drawPickup(g, pickups.get(i));
        }
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (f.ragdolled()) {
                if (f.body != null) {
                    f.body.draw(g);
                    f.drawRagdollWeapon(g);
                }
                continue;
            }
            g.alpha(40);
            g.oval(f.x, f.y + Fighter.FEET - 1f, 22, 6, 0xFF000000);
            g.reset();
            f.draw(g);
            if (mode == M_PARTY && !f.dead) {
                int tagCol = partyRule == 1
                        ? (f.team == 0 ? 0xFF4D9BFF : 0xFFFF5C8A) : f.color;
                float tagY = f.y - Fighter.HEAD - 26f;
                g.rrect(f.x - 18f, tagY - 11f, 36f, 14f, 7f, 0xAA0A101E);
                g.rrectStroke(f.x - 18f, tagY - 11f, 36f, 14f, 7f, 1.2f, tagCol);
                g.size(9f);
                g.textCenter(f.name, f.x, tagY - 1f, 0xFFFFFFFF);
            }
        }
        for (int i = 0; i < shots.size(); i++) {
            drawShot(g, shots.get(i));
        }
        if (mode == M_CROWN) {
            drawGoldenCrown(g);
        } else if (mode == M_BOMBTAG) {
            drawBombTagOverlay(g);
        }
        fx.draw(g);
        feelFx.drawWorld(g, feel, fighters, activeFighterCount, time);
        c.restore();
        if (Math.abs(feelTilt) > 0.02f) {
            c.restore();
        }

        if (screen == S_PLAY && !paused) {
            drawControls(g);
        }
        if (screen == S_PLAY) {
            drawIntroOverlay(g);
        }
        c.restore();
        g.reset();
    }

    /**
     * Distinct, quiet silhouettes behind the action. Draw in viewport space so
     * scenery is visible at both close and wide zoom, and scroll it slowly as
     * the camera pans. Opaque palette mixes and a bounded, sparser low-detail
     * loop keep the software Canvas work modest on slower phones.
     */
    private void drawBackdrop(Painter g) {
        boolean lean = lowDetail();
        int style = arena.scenery;
        float horizon = viewH * 0.70f;
        int far = Painter.mix(arena.skyBottom, arena.skyTop, 0.38f);
        int near = Painter.mix(arena.skyBottom, arena.deco, 0.48f);
        int light = Painter.mix(arena.skyBottom, arena.accent, 0.40f);
        float scroll = camX * 0.09f;
        float step = lean ? 320f : 220f;
        int first = (int) Math.floor((scroll - step) / step);
        int last = (int) Math.ceil((scroll + viewW + step) / step);

        if (style == Maps.SCENE_SPACE) {
            float px = viewW * 0.76f, py = viewH * 0.28f;
            g.circle(px, py, 54f, far);
            g.circle(px - 12f, py - 8f, 42f, near);
            int stars = lean ? 18 : 32;
            for (int i = 0; i < stars; i++) {
                float x = ((i * 197f + arenaIndex * 31f - scroll * 0.30f) % (viewW + 40f) + viewW + 40f) % (viewW + 40f) - 20f;
                float y = 100f + ((i * 79 + arenaIndex * 23) % 210);
                g.circle(x, y, (i % 5 == 0) ? 2f : 1f, light);
            }
            return;
        }
        if (style == Maps.SCENE_FORGE || style == Maps.SCENE_MIRAGE
                || style == Maps.SCENE_SHRINE || style == Maps.SCENE_CITY) {
            g.circle(viewW * 0.79f, viewH * 0.27f, 43f,
                    Painter.mix(arena.skyBottom, arena.accent, 0.30f));
        }
        for (int i = first; i <= last; i++) {
            float x = i * step - scroll;
            int seed = Math.abs(i * 53 + arenaIndex * 17);
            float height = 115f + seed % 80;
            Path path = drawPath;
            if (style == Maps.SCENE_CITY || style == Maps.SCENE_TECH) {
                float width = step * 0.70f;
                float y = horizon - height;
                g.rect(x, y, width, height, near);
                g.rect(x + width * 0.18f, y - 12f, width * 0.64f, 12f, far);
                if (!lean) {
                    g.rect(x + 18f, y + 30f, 7f, 16f, light);
                    g.rect(x + width - 26f, y + 54f, 7f, 16f, light);
                    if (style == Maps.SCENE_TECH) g.rect(x + 14f, horizon - 24f, width - 28f, 4f, light);
                }
            } else if (style == Maps.SCENE_FORGE || style == Maps.SCENE_ICE
                    || style == Maps.SCENE_MIRAGE) {
                path.reset();
                path.moveTo(x - 20f, horizon);
                path.lineTo(x + step * 0.45f, horizon - height);
                path.lineTo(x + step * 1.05f, horizon);
                path.close();
                g.path(path, near);
                if (!lean) {
                    g.stroke(x + step * 0.45f, horizon - height,
                            x + step * 0.61f, horizon - height * 0.60f, 3f, light);
                }
            } else if (style == Maps.SCENE_GROVE) {
                float cx = x + step * 0.46f;
                g.rect(cx - 6f, horizon - height, 12f, height, near);
                g.circle(cx, horizon - height + 10f, 43f, near);
                g.circle(cx - 27f, horizon - height + 35f, 30f, near);
                if (!lean) g.stroke(cx - 4f, horizon - 55f, cx + 4f, horizon - 55f, 2f, light);
            } else if (style == Maps.SCENE_SHRINE) {
                float cx = x + step * 0.48f, roofY = horizon - height * 0.70f;
                g.rect(cx - 48f, roofY, 9f, horizon - roofY, near);
                g.rect(cx + 39f, roofY, 9f, horizon - roofY, near);
                g.rect(cx - 62f, roofY, 124f, 10f, near);
                path.reset();
                path.moveTo(cx - 78f, roofY);
                path.lineTo(cx - 62f, roofY - 18f);
                path.lineTo(cx + 62f, roofY - 18f);
                path.lineTo(cx + 78f, roofY);
                path.close();
                g.path(path, near);
                if (!lean) g.rect(cx - 16f, roofY + 26f, 32f, 5f, light);
            } else if (style == Maps.SCENE_SKY) {
                float cx = x + step * 0.48f;
                g.oval(cx, horizon - 38f, step * 0.44f, 17f, far);
                g.rect(cx - 50f, horizon - height * 0.65f, 10f, height * 0.48f, near);
                g.rect(cx + 40f, horizon - height * 0.65f, 10f, height * 0.48f, near);
                g.rect(cx - 63f, horizon - height * 0.65f, 126f, 8f, near);
                if (!lean) g.oval(cx + 34f, horizon - height - 15f, 45f, 10f, light);
            } else { // Stadium: distant stands and floodlight masts.
                g.rect(x, horizon - height * 0.55f, step * 0.88f, height * 0.55f, near);
                g.rect(x + 8f, horizon - height * 0.55f + 20f, step * 0.72f, 4f, light);
                if (!lean) g.rect(x + 8f, horizon - height * 0.55f + 36f, step * 0.72f, 4f, light);
            }
        }
    }

    /** Conservative camera-space rejection for drawing only, never simulation. */
    private boolean worldVisible(float left, float top, float right, float bottom) {
        float z = Math.max(0.10f, zoom);
        // Padding covers shake, tilt, glows, and the brief impact zoom punch.
        float margin = 100f + 80f / z;
        return right >= camX - margin && left <= camX + viewW / z + margin
                && bottom >= camY - margin && top <= camY + viewH / z + margin;
    }

    private void drawArena(Painter g) {
        float pulse = 0.5f + 0.5f * (float) Math.sin(time * 4.2f);
        for (int i = 0; i < arena.hazards.size(); i++) {
            Maps.Hazard hz = arena.hazards.get(i);
            RectF hr = hz.r;
            if (!worldVisible(hr.left, hr.top, hr.right, hr.bottom)) continue;
            boolean nearDanger = false;
            for (int fIdx = 0; fIdx < activeFighterCount; fIdx++) {
                Fighter ft = fighters[fIdx];
                if (!ft.dead && ft.x > hr.left - 36f && ft.x < hr.right + 36f
                        && ft.y + Fighter.FEET > hr.top - 95f && ft.y - Fighter.HEAD < hr.bottom) {
                    nearDanger = true;
                    break;
                }
            }
            if (hz.type == Maps.HAZ_WATER) {
                g.rect(hr.left, hr.top - 10f, hr.width(), 10f,
                        Painter.withAlpha(0xFF5CE1FF, (int) (18 + 20 * pulse)));
                g.rect(hr.left, hr.top, hr.width(), hr.height(), 0xFF1E5A88);
                g.rect(hr.left, hr.top, hr.width(), 12f, 0xFF3D8FC4);
                int waterSteps = lowDetail() ? 8 : 16;
                for (int k = 0; k < waterSteps; k++) {
                    float wx = hr.left + (k / (float) waterSteps) * hr.width() + 18;
                    float wy = hr.top + 14 + (float) Math.sin(time * 2.2f + k) * 5f;
                    g.stroke(wx, wy, wx + 46, wy, 3, 0x77BFEBFF);
                    if (!lowDetail() && (k & 1) == 0) {
                        float rise = (time * 26f + k * 19f) % 34f;
                        int ba = Math.max(0, (int) ((1f - rise / 34f) * 120f));
                        g.circle(wx + 14f, hr.top + 8f - rise * 0.55f, 2.6f,
                                Painter.withAlpha(0xFF9AF0FF, ba));
                    }
                }
            } else if (hz.type == Maps.HAZ_LAVA) {
                g.rect(hr.left, hr.top - 16f, hr.width(), 16f,
                        Painter.withAlpha(0xFFFF6A28, (int) (24 + 28 * pulse)));
                g.rect(hr.left, hr.top, hr.width(), hr.height(), 0xFF6E1E0A);
                g.rect(hr.left, hr.top, hr.width(), 10f, 0xFFFF7A3C);
                int lavaSteps = lowDetail() ? 9 : 18;
                for (int k = 0; k < lavaSteps; k++) {
                    float wx = hr.left + (k / (float) lavaSteps) * hr.width() + 22;
                    float wy = hr.top + 12 + (float) Math.sin(time * 1.7f + k * 1.3f) * 6f;
                    g.circle(wx, wy, 7, 0x99FFA347);
                    if (!lowDetail() && k % 3 == 0) {
                        float rise = (time * 42f + k * 23f) % 46f;
                        int ea = Math.max(0, (int) ((1f - rise / 46f) * 185f));
                        g.circle(wx + (float) Math.sin(time * 3f + k) * 5f,
                                hr.top - rise, 2.4f, Painter.withAlpha(0xFFFFD166, ea));
                    }
                }
            } else {
                g.rect(hr.left, hr.top, hr.width(), hr.height(), 0x44140A20);
                int spikeCount = lowDetail() ? 10 : 20;
                int glintIdx = ((int) (time * 7f)) % spikeCount;
                for (int k = 0; k < spikeCount; k++) {
                    float wx = hr.left + 16 + k * (hr.width() / (float) spikeCount);
                    Path spike = drawPath;
                    spike.reset();
                    spike.moveTo(wx - 9, hr.top + 26);
                    spike.lineTo(wx, hr.top);
                    spike.lineTo(wx + 9, hr.top + 26);
                    spike.close();
                    g.path(spike, k == glintIdx ? 0xFFF2F6FF : 0xFFB8B8CC);
                    if (profile.instantKO) {
                        g.circle(wx, hr.top + 2f, 2.2f,
                                Painter.withAlpha(0xFFFF5D7A, (int) (90 + 90 * pulse)));
                    }
                }
            }
            if (nearDanger) {
                int warnAlpha = (int) (75 + 115 * pulse);
                g.stroke(hr.left, hr.top - 2f, hr.right, hr.top - 2f, 3.5f,
                        Painter.withAlpha(0xFFFF4D6D, warnAlpha));
            }
        }

        for (int i = 0; i < arena.platforms.size(); i++) {
            Maps.Platform p = arena.platforms.get(i);
            RectF r = p.r;
            if (!worldVisible(r.left, r.top, r.right, r.bottom)) continue;
            int top = arena.accent;
            int body = arena.ground;
            if (p.style == 1) {
                body = Painter.mix(arena.ground, 0xFF8A5A2A, 0.45f);
                top = Painter.mix(arena.accent, 0xFFD8A45A, 0.5f);
            } else if (p.style == 2) {
                body = Painter.mix(arena.ground, 0xFF6A7A8A, 0.5f);
                top = Painter.mix(arena.accent, 0xFFB8C8D8, 0.5f);
            } else if (p.style == 3) {
                body = Painter.mix(arena.ground, 0xFF4AD8E8, 0.35f);
                top = Painter.mix(arena.accent, 0xFF9AF0FF, 0.6f);
            }
            g.rrect(r.left, r.top, r.width(), r.height(), 8, body);
            g.rect(r.left, r.top, r.width(), 7f, top);
            g.rect(r.left, r.top + 7f, r.width(), 3f, Painter.withAlpha(0xFF000000, 60));
            if (p.isMoving()) {
                int glow = Painter.withAlpha(0xFF64DFDF, (int) (95 + 85 * pulse));
                g.rrect(r.left + 12f, r.bottom - 2f, r.width() - 24f, 5f, 2.5f, glow);
                g.circle(r.left + 26f, r.bottom + 3f, 4.5f, glow);
                g.circle(r.right - 26f, r.bottom + 3f, 4.5f, glow);
            }
        }

        // Motorized Conveyor Belts with scrolling hazard chevrons
        for (int i = 0; i < arena.conveyors.size(); i++) {
            Maps.Conveyor cv = arena.conveyors.get(i);
            if (!worldVisible(cv.x, cv.y - 8f, cv.x + cv.w, cv.y + 8f)) continue;
            int dir = cv.speed >= 0f ? 1 : -1;
            g.rrect(cv.x, cv.y - 4f, cv.w, 10f, 4f, 0xFF1A202E);
            g.rrectStroke(cv.x, cv.y - 4f, cv.w, 10f, 4f, 1.5f, 0xCCFFB703);
            float spacing = 26f;
            float scrollOff = ((time * Math.abs(cv.speed) * 0.45f) % spacing) * dir;
            int chevCount = Math.max(2, (int) (cv.w / spacing));
            for (int k = 0; k < chevCount; k++) {
                float cx = cv.x + 12f + ((k * spacing + scrollOff + cv.w * 4f) % Math.max(20f, cv.w - 24f));
                float cy = cv.y + 1f;
                g.stroke(cx - dir * 5f, cy - 3.2f, cx + dir * 4f, cy, 2.2f, 0xFFFFD166);
                g.stroke(cx - dir * 5f, cy + 3.2f, cx + dir * 4f, cy, 2.2f, 0xFFFFD166);
            }
        }

        // Sumo KOOUT side Blast-Zone boundary beams
        if (mode == M_KOOUT) {
            int bzAlpha = (int) (75 + 95 * pulse);
            int bzCol = Painter.withAlpha(0xFFFF3864, bzAlpha);
            g.stroke(arena.bounds.left + 3f, arena.bounds.top + 40f,
                    arena.bounds.left + 3f, arena.bounds.bottom, 4.5f, bzCol);
            g.stroke(arena.bounds.right - 3f, arena.bounds.top + 40f,
                    arena.bounds.right - 3f, arena.bounds.bottom, 4.5f, bzCol);
        }

        // Kinetic Jump Pads with animated energy chevrons
        for (int i = 0; i < arena.pads.size(); i++) {
            Maps.JumpPad pad = arena.pads.get(i);
            float hw = pad.w * 0.5f;
            if (!worldVisible(pad.x - hw, pad.y - 48f, pad.x + hw, pad.y + 8f)) continue;
            float boost = i < padPulse.length ? padPulse[i] * 2.8f : 0f;
            float lift = 3f + 4f * pulse + boost * 8f;
            g.rrect(pad.x - hw, pad.y - 5f, pad.w, 9f, 4f, 0xFF1A2538);
            g.rrect(pad.x - hw + 4f, pad.y - 4f, pad.w - 8f, 4.5f, 2.5f,
                    boost > 0.05f ? 0xFFFFFFFF : 0xFF39ECFF);
            int chevAlpha = Math.min(255, (int) (135 + 90 * pulse + boost * 120f));
            int chevCol = Painter.withAlpha(0xFF6BF8FF, chevAlpha);
            g.stroke(pad.x - 11f, pad.y - 8f - lift * 0.5f, pad.x, pad.y - 16f - lift * 0.5f, 2.6f, chevCol);
            g.stroke(pad.x, pad.y - 16f - lift * 0.5f, pad.x + 11f, pad.y - 8f - lift * 0.5f, 2.6f, chevCol);
            g.stroke(pad.x - 8f, pad.y - 16f - lift, pad.x, pad.y - 23f - lift, 2.2f,
                    Painter.withAlpha(0xFFC4FFFF, chevAlpha * 3 / 4));
            g.stroke(pad.x, pad.y - 23f - lift, pad.x + 8f, pad.y - 16f - lift, 2.2f,
                    Painter.withAlpha(0xFFC4FFFF, chevAlpha * 3 / 4));
        }

        // Wind-Tunnel Gale Zones with scrolling translucent air ribbons
        for (int i = 0; i < arena.winds.size(); i++) {
            Maps.WindZone wz = arena.winds.get(i);
            RectF wr = wz.r;
            if (!worldVisible(wr.left, wr.top, wr.right, wr.bottom)) continue;
            g.rrect(wr.left, wr.top, wr.width(), wr.height(), 10f, 0x1656E5FF);
            g.rrectStroke(wr.left, wr.top, wr.width(), wr.height(), 10f, 1.2f, 0x3372EFDD);
            float fMag = (float) Math.hypot(wz.vx, wz.vy) + 0.01f;
            float dx = wz.vx / fMag;
            float dy = wz.vy / fMag;
            for (int s = 0; s < 4; s++) {
                float frac = ((time * 1.15f + s * 0.25f) % 1f);
                float sx = wr.centerX() + (s - 1.5f) * (wr.width() * 0.19f) - dx * (wr.width() * 0.26f) + dx * frac * (wr.width() * 0.52f);
                float sy = wr.centerY() + (s - 1.5f) * (wr.height() * 0.14f) - dy * (wr.height() * 0.34f) + dy * frac * (wr.height() * 0.68f);
                g.stroke(sx - dx * 15f, sy - dy * 15f, sx + dx * 15f, sy + dy * 15f, 2.1f, 0x77A8F9FF);
            }
        }

        // Linked Twin Warp Portals with pulsing energy vortices
        for (int i = 0; i < arena.portals.size(); i++) {
            Maps.PortalPair pp = arena.portals.get(i);
            if (worldVisible(pp.ax - 30f, pp.ay - 40f, pp.ax + 30f, pp.ay + 40f))
                drawPortalNode(g, pp.ax, pp.ay, pp.color, time * 2.8f + i);
            if (worldVisible(pp.bx - 30f, pp.by - 40f, pp.bx + 30f, pp.by + 40f))
                drawPortalNode(g, pp.bx, pp.by, pp.color, -time * 2.8f - i);
        }

        // Suspended Circular Shock-Ring Bumpers
        for (int i = 0; i < arena.bumpers.size(); i++) {
            Maps.Bumper bm = arena.bumpers.get(i);
            if (!worldVisible(bm.x - bm.r - 8f, bm.y - bm.r - 8f,
                    bm.x + bm.r + 8f, bm.y + bm.r + 8f)) continue;
            float bp = 1f + 0.08f * (float) Math.sin(time * 6.5f + i * 1.4f);
            g.circle(bm.x, bm.y, (bm.r + 6f) * bp, Painter.withAlpha(bm.color, 55));
            g.circle(bm.x, bm.y, bm.r, 0xEE0F172A);
            g.line.setColor(bm.color);
            g.line.setStrokeWidth(3.4f);
            g.c.drawCircle(bm.x, bm.y, bm.r - 1.5f, g.line);
            g.reset();
            g.circle(bm.x, bm.y, bm.r * 0.48f, bm.color);
            g.circle(bm.x, bm.y, bm.r * 0.22f, 0xFFFFFFFF);
        }

        // Hyper-Charge Skill Pylons on contested stage decks
        for (int i = 0; i < arena.pylons.size(); i++) {
            Maps.SkillPylon sp = arena.pylons.get(i);
            if (!worldVisible(sp.x - 20f, sp.y - 60f, sp.x + 20f, sp.y + 8f)) continue;
            boolean ready = sp.cooldown <= 0f;
            g.rrect(sp.x - 16f, sp.y - 8f, 32f, 8f, 3f, 0xFF1E293B);
            g.rrectStroke(sp.x - 16f, sp.y - 8f, 32f, 8f, 3f, 1.4f, sp.color);
            if (ready) {
                float bob = (float) Math.sin(time * 5.2f + i) * 3.5f;
                g.rrect(sp.x - 9f, sp.y - 54f, 18f, 46f, 6f, Painter.withAlpha(sp.color, 44));
                g.circle(sp.x, sp.y - 30f + bob, 9.5f, Painter.withAlpha(sp.color, 95));
                g.circle(sp.x, sp.y - 30f + bob, 5.5f, sp.color);
                g.circle(sp.x, sp.y - 30f + bob, 2.4f, 0xFFFFFFFF);
            } else {
                float pct = 1f - Math.min(1f, sp.cooldown / 7.0f);
                g.circle(sp.x, sp.y - 24f, 6.5f, 0x551E293B);
                g.line.setColor(Painter.withAlpha(sp.color, 150));
                g.line.setStrokeWidth(2.4f);
                drawRect.set(sp.x - 8f, sp.y - 32f, sp.x + 8f, sp.y - 16f);
                g.c.drawArc(drawRect, -90f, 360f * pct, false, g.line);
                g.reset();
            }
        }

        // Cycling Plasma Laser Gates (SAFE -> CHARGING warning -> ACTIVE beam)
        for (int i = 0; i < arena.lasers.size(); i++) {
            Maps.LaserGate lg = arena.lasers.get(i);
            if (!worldVisible(lg.x - 24f, lg.y1 - 24f, lg.x + 24f, lg.y2 + 24f)) continue;
            int st = lg.stateAt(arena.worldTime);
            float prog = lg.stateProgress(arena.worldTime);
            g.rrect(lg.x - 11f, lg.y1 - 6f, 22f, 10f, 3f, 0xFF1E293B);
            g.rrect(lg.x - 11f, lg.y2 - 4f, 22f, 10f, 3f, 0xFF1E293B);
            g.rrectStroke(lg.x - 11f, lg.y1 - 6f, 22f, 10f, 3f, 1.4f, lg.color);
            g.rrectStroke(lg.x - 11f, lg.y2 - 4f, 22f, 10f, 3f, 1.4f, lg.color);
            if (st == Maps.LaserGate.SAFE) {
                g.circle(lg.x, lg.y1 - 1f, 3.0f, Painter.withAlpha(lg.color, 130));
                g.circle(lg.x, lg.y2 + 1f, 3.0f, Painter.withAlpha(lg.color, 130));
            } else if (st == Maps.LaserGate.CHARGING) {
                int blink = (((int) (time * 16f)) & 1) == 0 ? 190 : 85;
                g.stroke(lg.x, lg.y1 + 4f, lg.x, lg.y2 - 4f, 1.8f + prog * 1.4f,
                        Painter.withAlpha(lg.color, blink));
                float rCharge = 12f * (1f - prog * 0.55f);
                g.circle(lg.x, lg.y1 + 3f, rCharge, Painter.withAlpha(lg.color, 110));
                g.circle(lg.x, lg.y2 - 3f, rCharge, Painter.withAlpha(lg.color, 110));
            } else {
                float beamPulse = 1f + 0.14f * (float) Math.sin(time * 28f + i);
                g.stroke(lg.x, lg.y1 + 2f, lg.x, lg.y2 - 2f, 15f * beamPulse,
                        Painter.withAlpha(lg.color, 72));
                g.stroke(lg.x, lg.y1 + 2f, lg.x, lg.y2 - 2f, 7.2f * beamPulse, lg.color);
                g.stroke(lg.x, lg.y1 + 2f, lg.x, lg.y2 - 2f, 2.6f, 0xFFFFFFFF);
                g.circle(lg.x, lg.y1 + 2f, 8.5f * beamPulse, lg.color);
                g.circle(lg.x, lg.y2 - 2f, 8.5f * beamPulse, lg.color);
                g.circle(lg.x, lg.y1 + 2f, 3.6f, 0xFFFFFFFF);
                g.circle(lg.x, lg.y2 - 2f, 3.6f, 0xFFFFFFFF);
            }
        }

        // Patrolling Plasma Sawblades on magnetic laser rails
        for (int i = 0; i < arena.saws.size(); i++) {
            Maps.SawBlade sw = arena.saws.get(i);
            float x1 = sw.baseX - sw.ampX;
            float y1 = sw.baseY - sw.ampY;
            float x2 = sw.baseX + sw.ampX;
            float y2 = sw.baseY + sw.ampY;
            float pad = sw.r + 12f;
            if (!worldVisible(Math.min(x1, x2) - pad, Math.min(y1, y2) - pad,
                    Math.max(x1, x2) + pad, Math.max(y1, y2) + pad)) continue;
            float sx = sw.xAt(arena.worldTime);
            float sy = sw.yAt(arena.worldTime);
            g.stroke(x1, y1, x2, y2, 5.5f, 0xAA0F172A);
            g.stroke(x1, y1, x2, y2, 2.0f, Painter.withAlpha(sw.color, 135));
            g.circle(x1, y1, 5.5f, 0xFF1E293B);
            g.circle(x2, y2, 5.5f, 0xFF1E293B);
            g.circle(x1, y1, 2.5f, sw.color);
            g.circle(x2, y2, 2.5f, sw.color);
            g.circle(sx, sy, sw.r + 5f, Painter.withAlpha(sw.color, 64));
            float spin = arena.worldTime * 11.5f + i * 0.9f;
            for (int t = 0; t < 8; t++) {
                float a0 = spin + t * 0.7853982f;
                float a1 = a0 + 0.32f;
                float tx0 = sx + (float) Math.cos(a0) * (sw.r - 5f);
                float ty0 = sy + (float) Math.sin(a0) * (sw.r - 5f);
                float tx1 = sx + (float) Math.cos(a1) * (sw.r + 4.5f);
                float ty1 = sy + (float) Math.sin(a1) * (sw.r + 4.5f);
                g.stroke(tx0, ty0, tx1, ty1, 3.2f, sw.color);
            }
            g.circle(sx, sy, sw.r - 4f, 0xFF1E293B);
            g.line.setColor(0xFFFFFFFF);
            g.line.setStrokeWidth(2.2f);
            g.c.drawCircle(sx, sy, sw.r - 4.5f, g.line);
            g.circle(sx, sy, 6.2f, sw.color);
            g.circle(sx, sy, 2.8f, 0xFFFFFFFF);
        }
    }

    private void drawPortalNode(Painter g, float px, float py, int col, float phaseAngle) {
        g.oval(px, py, 19f, 29f, Painter.withAlpha(col, 48));
        g.oval(px, py, 12f, 21f, 0xCC090D18);
        g.line.setColor(col);
        g.line.setStrokeWidth(3.0f);
        g.c.drawCircle(px, py, 20f, g.line);
        float rx = (float) Math.cos(phaseAngle) * 14f;
        float ry = (float) Math.sin(phaseAngle) * 18f;
        g.circle(px + rx, py + ry, 3.4f, 0xFFFFFFFF);
        g.circle(px - rx, py - ry, 2.8f, col);
        g.reset();
    }

    private void drawStageInteractives(Painter g) {
        if (isFootball()) {
            return;
        }
        for (int i = 0; i < barrels.length; i++) {
            Barrel b = barrels[i];
            if (!b.active || !worldVisible(b.x - 18f, b.y - 42f, b.x + 18f, b.y + 6f)) continue;
            boolean flash = b.flashT > 0f;
            int bodyCol = flash ? 0xFFFFF0C2 : (b.hp <= 10f ? 0xFFE63946 : 0xFFC1292E);
            int bandCol = flash ? 0xFFFFFFFF : 0xFF2B2D42;
            int coreCol = b.hp <= 10f && (((int) (time * 16f)) & 1) == 0 ? 0xFFFFFFFF : 0xFFFFBE0B;
            g.alpha(42);
            g.oval(b.x, b.y - 1f, 16f, 4.5f, 0xFF000000);
            g.reset();
            g.rrect(b.x - 14f, b.y - 38f, 28f, 38f, 5f, bodyCol);
            g.rect(b.x - 14.5f, b.y - 31f, 29f, 4f, bandCol);
            g.rect(b.x - 14.5f, b.y - 11f, 29f, 4f, bandCol);
            g.circle(b.x, b.y - 19f, 5.5f, coreCol);
            g.rrectStroke(b.x - 14f, b.y - 38f, 28f, 38f, 5f, 1.6f, 0x66000000);
        }
        for (int i = 0; i < powerOrbs.length; i++) {
            PowerOrb orb = powerOrbs[i];
            if (!orb.active || !worldVisible(orb.x - 20f, orb.y - 24f, orb.x + 20f, orb.y + 24f)) continue;
            float bob = (float) Math.sin(orb.t * 4.6f + i) * 3.5f;
            float oy = orb.y + bob;
            int outer = orb.kind == 0 ? 0x4438F29A : 0x44FFD166;
            int main = orb.kind == 0 ? 0xFF38F29A : 0xFFFFD166;
            g.circle(orb.x, oy, 16f, outer);
            g.circle(orb.x, oy, 10.5f, main);
            g.circle(orb.x - 2.5f, oy - 2.5f, 3.8f, 0xDDFFFFFF);
            if (orb.kind == 0) {
                g.stroke(orb.x - 4.5f, oy, orb.x + 4.5f, oy, 2.4f, 0xFF0E3A26);
                g.stroke(orb.x, oy - 4.5f, orb.x, oy + 4.5f, 2.4f, 0xFF0E3A26);
            } else {
                g.stroke(orb.x + 1.5f, oy - 5f, orb.x - 2.5f, oy + 0.5f, 2.2f, 0xFF4A2E00);
                g.stroke(orb.x - 2.5f, oy + 0.5f, orb.x + 2.5f, oy + 0.5f, 2.2f, 0xFF4A2E00);
                g.stroke(orb.x + 2.5f, oy + 0.5f, orb.x - 1.5f, oy + 5f, 2.2f, 0xFF4A2E00);
            }
        }
    }

    private void drawGoldenCrown(Painter g) {
        float bob = crownCarrier >= 0 ? (float) Math.sin(time * 7.5f) * 2.2f
                : (float) Math.sin(time * 4.5f) * 3.5f;
        float cx = crownX;
        float cy = crownY + bob;
        if (crownCarrier < 0) {
            g.circle(cx, cy - 2f, 22f, 0x33FFD166);
            g.line.setColor(0xAAFFD166);
            g.line.setStrokeWidth(1.8f);
            g.c.drawCircle(cx, cy - 2f, 19f, g.line);
            g.reset();
        } else {
            g.circle(cx, cy - 2f, 17f, 0x2AFFD166);
        }
        g.rrect(cx - 12f, cy + 1f, 24f, 6.5f, 2.5f, 0xFFD97706);
        g.path(triangle(cx - 12f, cy + 2f, cx - 9f, cy - 9f, cx - 3f, cy + 2f), 0xFFFFD166);
        g.path(triangle(cx - 5f, cy + 2f, cx, cy - 12f, cx + 5f, cy + 2f), 0xFFFFEA70);
        g.path(triangle(cx + 3f, cy + 2f, cx + 9f, cy - 9f, cx + 12f, cy + 2f), 0xFFFFD166);
        g.circle(cx - 6f, cy + 4f, 1.9f, 0xFFEF4444);
        g.circle(cx, cy + 4f, 2.2f, 0xFF38BDF8);
        g.circle(cx + 6f, cy + 4f, 1.9f, 0xFF10B981);
    }

    private void drawBombTagOverlay(Painter g) {
        int cIdx = Math.max(0, Math.min(1, bombTagCarrier));
        Fighter c = fighters[cIdx];
        if (c.dead) {
            return;
        }
        boolean urgent = bombTagFuse <= 3.0f;
        float pulse = 1f + (urgent ? 0.16f : 0.08f) * (float) Math.sin(time * (urgent ? 18f : 9f));
        float bx = c.x;
        float by = c.y - Fighter.HEAD - 26f + (float) Math.sin(time * 8f) * 2.5f;
        int ringCol = urgent ? 0x55FF3864 : 0x38FF6B35;
        g.circle(bx, by, 21f * pulse, ringCol);
        g.circle(bx, by, 12.5f * pulse, urgent && (((int) (time * 16f)) & 1) == 0 ? 0xFFEF4444 : 0xFF1E293B);
        g.circle(bx - 3.5f, by - 3.5f, 3.2f, 0xFF64748B);
        g.stroke(bx + 5f, by - 9f, bx + 12f, by - 16f, 2.2f, 0xFFD97706);
        g.circle(bx + 12f, by - 16f, 3.6f, (((int) (time * 24f)) & 1) == 0 ? 0xFFFFEA70 : 0xFFFF3864);
        int tenths = Math.max(0, Math.round(bombTagFuse * 10f));
        g.size(10.5f);
        uiText2.clear().appendTenths(tenths).append('s');
        g.textCenter(uiText2, bx, by + 3.8f, 0xFFFFFFFF);
    }

    private void drawShot(Painter g, Projectile p) {
        if ((p.special == 4 || p.special == 10)
                && p.owner >= 0 && p.owner < fighters.length && !fighters[p.owner].dead) {
            Fighter src = fighters[p.owner];
            float sx = src.handX();
            float sy = src.handY();
            if (p.special == 10) {
                g.stroke(sx, sy, p.x, p.y, 2.2f, 0xCCF8FAFC);
            } else {
                g.stroke(sx, sy, p.x, p.y, 4.2f, 0xAA242C38);
                g.stroke(sx, sy, p.x, p.y, 2.0f, 0xDD9BA8BC);
            }
        }
        // World-space supersonic tracer / parry streak behind fast projectiles.
        float spd = (float) Math.sqrt(p.vx * p.vx + p.vy * p.vy);
        if (spd > 10f && (p.weapon == Weapons.PISTOL || p.weapon == Weapons.CROSSBOW
                || p.special == 12 || p.deflected || p.special == 5 || p.special == 6
                || p.special == 19 || p.special == 20)) {
            float dirX = p.vx / spd;
            float dirY = p.vy / spd;
            float tailLen = p.special == 12 ? 78f : (p.special == 19 ? 46f : (p.special == 20 ? 38f
                    : (p.special == 6 ? 34f : (p.special == 5 ? 30f : (p.deflected ? 38f : 44f)))));
            float tx = p.x - dirX * tailLen;
            float ty = p.y - dirY * tailLen;
            int glowCol = p.special == 12 ? 0x8838BDF8
                    : (p.special == 19 || p.special == 20 ? 0x77FB923C
                    : (p.special == 6 ? 0x6638BDF8
                    : (p.special == 5 ? 0x6672EFDD
                    : (p.deflected ? 0x664AF2FF
                    : (p.weapon == Weapons.CROSSBOW ? 0x66FF7B72 : 0x55FFD87A)))));
            int coreCol = p.special == 12 ? 0xFFFFFFFF
                    : (p.special == 19 || p.special == 20 ? 0xFFFFEA70
                    : (p.special == 6 ? 0xFFFFB703
                    : (p.special == 5 ? 0xDDDCFFFF : (p.deflected ? 0xDD9EFFFF : 0xCCFFF4B8))));
            g.stroke(tx, ty, p.x, p.y, 5.2f, glowCol);
            g.stroke(tx + dirX * 12f, ty + dirY * 12f, p.x, p.y, 2.2f, coreCol);
        }
        g.c.save();
        g.c.translate(p.x, p.y);
        g.c.rotate((float) Math.toDegrees(p.angle));
        if (p.skillShot && p.special != 13) {
            g.circle(0f, 0f, p.r + 3.5f, 0x38FFD166);
        }
        if (p.special == 1) {
            g.circle(0, 0, p.r, 0xFF3A3A44);
            g.circle(-3, -3, 3, 0xFF6A6A78);
            g.stroke(6, -12, 14, -20, 2, 0xFFD8A45A);
            g.circle(14, -20, 3.2f, ((int) (p.timer * 24f) % 2 == 0) ? 0xFFFFE38A : 0xFFFF6B3D);
        } else if (p.special == 4) {
            g.stroke(-8f, 0f, 9f, 0f, 3.4f, p.color);
            g.stroke(9f, 0f, 1f, -8f, 3.0f, p.color);
            g.stroke(9f, 0f, 1f, 8f, 3.0f, p.color);
            g.circle(-6f, 0f, 3.2f, 0xFFCFD8E6);
        } else if (p.special == 5) {
            g.circle(0, 0, 9f, Painter.withAlpha(p.color, 85));
            g.path(diamond(0, 0, 14), p.color);
            g.circle(2f, 0f, 3f, 0xEEFFFFFF);
        } else if (p.special == 6) {
            g.circle(0, 0, 11f, 0x5538BDF8);
            g.circle(0, 0, 7.5f, 0xFF38BDF8);
            g.circle(2f, 0f, 4.2f, 0xFFFF8C42);
            g.circle(0f, 0f, 2.2f, 0xFFFFFFFF);
        } else if (p.special == 7) {
            for (int b = 0; b < 4; b++) {
                float a = (float) (b * Math.PI * 0.5);
                float ca = (float) Math.cos(a);
                float sa = (float) Math.sin(a);
                g.path(triangle(ca * 14f, sa * 14f,
                        -sa * 4.5f, ca * 4.5f,
                        sa * 4.5f, -ca * 4.5f), p.color);
            }
            g.circle(0f, 0f, 4.5f, 0xFF1E2638);
            g.circle(0f, 0f, 2.0f, 0xFFFFFFFF);
        } else if (p.special == 8) {
            g.rrect(-24f, -4.5f, 44f, 9f, 4.5f, Painter.withAlpha(p.color, 130));
            g.rrect(-18f, -2.4f, 36f, 4.8f, 2.4f, p.color);
            g.rrect(-12f, -1.2f, 28f, 2.4f, 1.2f, 0xFFFFFFFF);
        } else if (p.special == 9) {
            g.circle(0f, 0f, 13f, 0x553A0CA3);
            g.circle(0f, 0f, 9f, p.color);
            g.circle(0f, 0f, 5f, 0xFF48CAE4);
            g.circle(0f, 0f, 2.2f, 0xFFFFFFFF);
        } else if (p.special == 10) {
            g.circle(0f, 0f, 11.5f, 0xFFE2E8F0);
            g.circle(0f, 0f, 9.0f, p.color);
            g.stroke(-8f, 0f, 8f, 0f, 2.0f, 0xFFFFFFFF);
            g.stroke(0f, -8f, 0f, 8f, 2.0f, 0xFFFFFFFF);
            g.circle(0f, 0f, 2.6f, 0xFF0F172A);
        } else if (p.special == 11) {
            g.circle(-4f, -3f, 7.5f, 0xFFFF2E63);
            g.circle(3f, -4f, 6.5f, 0xFFFFD166);
            g.circle(5f, 3f, 7.0f, 0xFF00F5D4);
            g.circle(-2f, 4f, 5.5f, 0xFFA855F7);
        } else if (p.special == 12) {
            g.rrect(-16f, -3.5f, 32f, 7f, 3.5f, 0xAA38BDF8);
            g.rrect(-12f, -2.0f, 26f, 4f, 2f, 0xFFFFFFFF);
        } else if (p.special == 13) {
            g.rrect(-11f, -8f, 22f, 14f, 5f, 0xFF334155);
            g.rrectStroke(-11f, -8f, 22f, 14f, 5f, 1.6f, 0xFF38BDF8);
            g.stroke(-14f, -10f, 14f, -10f, 2.2f, 0xFFE2E8F0);
            g.circle(0f, -1f, 4.2f, 0xFF38BDF8);
            g.circle(0f, -1f, 1.8f, 0xFFFFFFFF);
        } else if (p.special == 14) {
            g.circle(-3f, 0f, 11f, 0x99FF4500);
            g.circle(1f, 0f, 8.2f, p.color);
            g.circle(3.5f, 0f, 4.4f, 0xFFFFEA70);
        } else if (p.special == 15) {
            g.circle(0f, 0f, 11.5f, p.color);
            g.circle(0f, 0f, 7.0f, 0xFF0F172A);
            g.stroke(-8f, 0f, 8f, 0f, 2.0f, 0xFFFFFFFF);
            g.stroke(0f, -8f, 0f, 8f, 2.0f, 0xFFFFFFFF);
        } else if (p.special == 16) {
            g.rrect(-10f, -5.5f, 20f, 11f, 2.2f, p.color);
            g.rrectStroke(-10f, -5.5f, 20f, 11f, 2.2f, 1.5f, 0xFFDC2626);
            g.stroke(-5f, 0f, 5f, 0f, 1.8f, 0xFFDC2626);
        } else if (p.special == 17) {
            g.circle(0f, 0f, 11f, Painter.withAlpha(p.color, 95));
            g.path(diamond(0, 0, 14), p.color);
            g.circle(0f, 0f, 3.4f, 0xFFFFFFFF);
        } else if (p.special == 18) {
            g.circle(0f, 1.5f, 9.8f, 0xCCF8FAFC);
            g.circle(0f, 2f, 7.4f, p.color);
            g.rrect(-3.2f, -10.5f, 6.4f, 5.2f, 1.4f, 0xFFE2E8F0);
            g.circle(-2.2f, 0.5f, 2.0f, 0xFFFFFFFF);
        } else if (p.special == 19) {
            g.circle(-14f, 0f, 6.5f, 0x99FF6B35);
            g.circle(-11f, 0f, 3.8f, 0xFFFFEA70);
            g.rrect(-10f, -4.5f, 20f, 9f, 4f, 0xFF334155);
            g.path(triangle(8f, -5.2f, 18f, 0f, 8f, 5.2f), p.color);
            g.stroke(-10f, -6.5f, -5f, -3.5f, 2.0f, p.color);
            g.stroke(-10f, 6.5f, -5f, 3.5f, 2.0f, p.color);
        } else if (p.special == 20) {
            g.circle(-4f, 0f, 12.5f, 0x66FB923C);
            g.circle(0f, 0f, 8.8f, p.color);
            g.circle(2.5f, 0f, 4.4f, 0xFFFFF3B0);
        } else if (p.special == 21) {
            g.circle(0f, 0f, 11.5f, 0x5522D3EE);
            g.stroke(-14f, -3f, -4f, 3.5f, 3.0f, p.color);
            g.stroke(-4f, 3.5f, 5f, -3.5f, 3.0f, 0xFFFACC15);
            g.stroke(5f, -3.5f, 14f, 1f, 3.0f, p.color);
            g.circle(4f, 0f, 3.4f, 0xFFFFFFFF);
        } else if (p.weapon == Weapons.VORTEX_BLADE) {
            g.circle(0f, 0f, 12.5f, 0x5522D3EE);
            g.circle(0f, 0f, 9.5f, p.color);
            g.circle(0f, 0f, 5.2f, 0xFF0F172A);
            g.circle(0f, 0f, 2.4f, 0xFFFFFFFF);
        } else if (p.weapon == Weapons.CARDS) {
            g.rrect(-9f, -6f, 18f, 12f, 2f, 0xFFF8FAFC);
            g.rrect(-6.5f, -4f, 13f, 8f, 1.4f, p.color);
            g.circle(0f, 0f, 2.2f, 0xFFFFFFFF);
        } else if (p.weapon == Weapons.BOW || p.weapon == Weapons.CROSSBOW) {
            boolean heavy = p.weapon == Weapons.CROSSBOW;
            g.stroke(-20, 0, 17, 0, heavy ? 4.0f : 3.0f, heavy ? 0xFFFF9B85 : 0xFFE8D8B8);
            g.stroke(-18, 0, -24, -4, 2f, p.color);
            g.stroke(-18, 0, -24, 4, 2f, p.color);
            g.path(triangle(16, -6, heavy ? 30 : 28, 0, 16, 6), p.color);
        } else if (p.weapon == Weapons.WAND) {
            g.circle(0, 0, 8, Painter.withAlpha(p.color, 90));
            g.path(diamond(0, 0, 13), p.color);
        } else if (p.weapon == Weapons.PISTOL) {
            g.rrect(-7, -2.5f, 14, 5f, 2.5f, p.deflected ? 0xFF7BFFFF : 0xFFFFD87A);
            g.circle(5.5f, 0, 2.4f, 0xFFFFFFFF);
        } else {
            g.rrect(-12, -3, 24, 6, 3, p.color);
            g.circle(11, 0, 4, 0xFFDDDDDD);
        }
        g.c.restore();
        g.reset();
    }

    private void drawPickup(Painter g, Pickup pk) {
        float bob = (float) Math.sin(pk.t * 3f) * 4f;
        g.circle(pk.x, pk.y + bob, 22, Painter.withAlpha(Weapons.color(pk.weapon), 40));
        g.line.setColor(Painter.withAlpha(Weapons.color(pk.weapon), 150));
        g.line.setStrokeWidth(2);
        g.c.drawCircle(pk.x, pk.y + bob, 20, g.line);
        g.c.save();
        g.c.translate(pk.x - 14, pk.y + bob);
        g.circle(0, 0, 7, Weapons.color(pk.weapon));
        g.stroke(-6, 0, 12, 0, 4, Weapons.color(pk.weapon));
        g.c.restore();
        g.reset();
        g.size(11);
        g.textCenter(Weapons.name(pk.weapon), pk.x, pk.y + bob - 28, 0xCCFFFFFF);
        if (inGrabRange(fighters[0], pk)) {
            g.size(10);
            g.textCenter("DOWN TO SWAP", pk.x, pk.y + bob + 44, 0xFFFFE38A);
        }
    }

    private boolean inGrabRange(Fighter f, Pickup pk) {
        return !f.dead && Math.abs(f.x - pk.x) < 38f && Math.abs(f.y - pk.y) < 60f;
    }

    private void drawControls(Painter g) {
        g.alpha(Math.round(Profile.validControlOpacity(profile.controlOpacity) * 255f));
        drawStick(g, stickA, 0xFF4D9BFF, fighters[0]);
        if (isLocal() || (mode == M_PARTY && partyHumans >= 2)) {
            drawStick(g, stickB, 0xFFFF6B8A, fighters[1]);
        }
        if (mode == M_PARTY && partyHumans >= 3 && activeFighterCount >= 3) {
            drawStick(g, stickC, PARTY_COLOR_3, fighters[2]);
        }
        if (mode == M_PARTY && partyHumans >= 4 && activeFighterCount >= 4) {
            drawStick(g, stickD, PARTY_COLOR_4, fighters[3]);
        }
        if (atkBtnA.enabled) {
            drawActionCluster(g, atkBtnA, skillBtnA, fighters[0], 0xFF4D9BFF);
        }
        if (atkBtnB.enabled && activeFighterCount >= 2 && !fighters[1].cpu) {
            drawActionCluster(g, atkBtnB, skillBtnB, fighters[1], 0xFFFF6B8A);
        }
        drawPauseButton(g);
        g.reset();
    }

    /** Pause art scales from its actual rect; its larger hit rect is never drawn. */
    private void drawPauseButton(Painter g) {
        float w = pauseRect.width();
        float u = w / 40f;
        g.rrect(pauseRect.left, pauseRect.top, w, pauseRect.height(), 10f * u,
                0xE014273D);
        g.rrectStroke(pauseRect.left, pauseRect.top, w, pauseRect.height(),
                10f * u, 1.3f * u, 0xAA83C9EC);
        g.rrect(pauseRect.left + 13f * u, pauseRect.top + 10f * u,
                5f * u, 20f * u, 2f * u, 0xFFF2F8FF);
        g.rrect(pauseRect.left + 23f * u, pauseRect.top + 10f * u,
                5f * u, 20f * u, 2f * u, 0xFFF2F8FF);
    }

    /**
     * Renders the icon-only Attack (Hand / Target Reticle) and Special Skill
     * (Weapon-Specific Skill Emblem + 360-degree Charge Arc) buttons with zero allocations.
     */
    private void drawActionCluster(Painter g, ActionBtn atk, ActionBtn skl, Fighter f, int tint) {
        int wep = f.weapon;
        int wCol = Weapons.color(wep);

        // ---- 1. Special Skill Button (weapon-specific skill emblem + gold charge ring) ----
        if (skl.enabled) {
            float sx = skl.baseX;
            float sy = skl.baseY;
            float sr = skl.radius;
            float charge = 1f - Math.max(0f, Math.min(1f, f.abilityT / abilityCooldown(wep)));
            boolean ready = f.abilityT <= 0f && !f.dead;
            boolean sPressed = skl.active();

            if (ready) {
                float pulse = 1f + 0.08f * (float) Math.sin(time * 7.5f);
                g.circle(sx, sy, (sr + 7f) * pulse, 0x26FFD166);
            }
            g.circle(sx, sy, sr + 3f, 0x44000000);
            int coreBg = sPressed ? 0xDD1E293B : (ready ? 0xBB162036 : 0x880B1020);
            g.circle(sx, sy, sr, coreBg);
            g.circle(sx, sy, sr - 4f, Painter.withAlpha(wCol, ready ? (sPressed ? 82 : 52) : 22));

            // 360-degree Special Skill charge ring
            g.line.setColor(g.applyAlpha(0x28FFFFFF));
            g.line.setStrokeWidth(3.2f);
            g.c.drawCircle(sx, sy, sr + 2.5f, g.line);

            g.line.setColor(g.applyAlpha(ready ? 0xFFFFD166 : Painter.withAlpha(wCol, 195)));
            g.line.setStrokeWidth(ready ? 4.2f : 3.4f);
            float sRing = sr + 2.5f;
            drawRect.set(sx - sRing, sy - sRing, sx + sRing, sy + sRing);
            g.c.drawArc(drawRect, -90f, 360f * charge, false, g.line);

            // A press must always produce a visible answer. QUEUED means the
            // input was remembered across hitstun; COOLDOWN explains a refusal
            // instead of leaving the player tapping a dead button.
            if (f.queuedSkillT > 0f) {
                float qp = 0.5f + 0.5f * (float) Math.sin(time * 22f);
                g.line.setColor(g.applyAlpha(Painter.withAlpha(0xFF7DE8FF, (int) (120 + 110 * qp))));
                g.line.setStrokeWidth(3.4f);
                g.c.drawCircle(sx, sy, sr + 8f + 3f * qp, g.line);
                g.size(9f);
                skillLabel.clear().append("QUEUED");
                g.textCenter(skillLabel, sx, sy + sr + 20f, 0xFFA9F0FF);
            } else if (skl.deniedT > 0f) {
                int da = (int) (90 + 165 * Math.min(1f, skl.deniedT / 0.55f));
                g.line.setColor(g.applyAlpha(Painter.withAlpha(0xFFFF6B8A, da)));
                g.line.setStrokeWidth(4f);
                g.c.drawCircle(sx, sy, sr + 7f, g.line);
                g.size(9.5f);
                skillLabel.clear().append("COOLDOWN ")
                        .appendTenths((int) (Math.max(0f, f.abilityT) * 10f)).append('s');
                g.textCenter(skillLabel, sx, sy + sr + 20f, 0xFFFF9AAE);
            } else if (skl.readyFlashT > 0f) {
                float rp = 1f - skl.readyFlashT / 0.45f;
                g.line.setColor(g.applyAlpha(Painter.withAlpha(0xFFFFD166, (int) (220 * (1f - rp)))));
                g.line.setStrokeWidth(3f);
                g.c.drawCircle(sx, sy, sr + 4f + 26f * rp, g.line);
            }

            // Live 360-degree golden aim arrow when dragging Special Skill button
            float sMag = (float) Math.sqrt(skl.dx * skl.dx + skl.dy * skl.dy);
            if (sPressed && skl.dragged && sMag > 0.15f) {
                float ux = skl.dx / sMag;
                float uy = skl.dy / sMag;
                float a1x = sx + ux * (sr + 9f);
                float a1y = sy + uy * (sr + 9f);
                float a2x = sx + ux * (sr + 21f);
                float a2y = sy + uy * (sr + 21f);
                int vCol = ready ? 0xFFFFD166 : wCol;
                g.stroke(sx, sy, a2x, a2y, 2.5f, Painter.withAlpha(vCol, 185));
                g.stroke(a2x, a2y, a1x - uy * 6f, a1y + ux * 6f, 2.5f, vCol);
                g.stroke(a2x, a2y, a1x + uy * 6f, a1y - ux * 6f, 2.5f, vCol);
            }

            float ksx = sx + skl.dx * sr * 0.26f;
            float ksy = sy + skl.dy * sr * 0.26f;
            Weapons.drawSkillGlyph(g, wep, ksx, ksy, sr / 22.5f, ready);
        }

        // ---- 2. Primary Attack Button (Hand for Melee / Target Crosshair for Ranged & Thrown) ----
        if (atk.enabled) {
            float ax = atk.baseX;
            float ay = atk.baseY;
            float ar = atk.radius;
            boolean aPressed = atk.active();
            int maxAmmo = Weapons.DEFS[wep].ammo;

            g.circle(ax, ay, ar + 3.5f, 0x44000000);
            int atkBg = aPressed ? 0xDD1E293B : 0x990D1526;
            g.circle(ax, ay, ar, atkBg);
            g.circle(ax, ay, ar - 4.5f, Painter.withAlpha(aPressed ? wCol : tint, aPressed ? 78 : 34));

            // Rim ring: shows live magazine ammo / reload progress for guns & thrown weapons,
            // or attack cadence readiness for melee weapons!
            g.line.setColor(g.applyAlpha(0x28FFFFFF));
            g.line.setStrokeWidth(3.0f);
            g.c.drawCircle(ax, ay, ar + 2.2f, g.line);

            float rimFrac;
            int rimCol;
            if (maxAmmo > 0) {
                if (f.outOfAmmo()) {
                    float rt = Math.max(0.1f, Weapons.reloadTime(wep));
                    rimFrac = 1f - Math.max(0f, Math.min(1f, f.reloadT / rt));
                    rimCol = 0xFF7DE8FF;
                } else {
                    rimFrac = Math.max(0f, Math.min(1f, f.ammo / (float) maxAmmo));
                    rimCol = aPressed ? 0xFFFFE38A : wCol;
                }
            } else {
                float cdMax = Math.max(0.18f, Weapons.DEFS[wep].cooldown);
                rimFrac = 1f - Math.max(0f, Math.min(1f, f.cooldown / cdMax));
                rimCol = aPressed ? 0xFFFFE38A : Painter.withAlpha(wCol, 215);
            }
            g.line.setColor(g.applyAlpha(rimCol));
            g.line.setStrokeWidth(aPressed ? 4.0f : 3.2f);
            float aRing = ar + 2.2f;
            drawRect.set(ax - aRing, ay - aRing, ax + aRing, ay + aRing);
            g.c.drawArc(drawRect, -90f, 360f * rimFrac, false, g.line);

            // Live 360-degree sightline vector when dragging the Attack button to sniper-aim
            float aMag = (float) Math.sqrt(atk.dx * atk.dx + atk.dy * atk.dy);
            if (aPressed && atk.dragged && aMag > 0.15f) {
                float ux = atk.dx / aMag;
                float uy = atk.dy / aMag;
                float s1x = ax + ux * (ar + 8f);
                float s1y = ay + uy * (ar + 8f);
                float s2x = ax + ux * (ar + 22f);
                float s2y = ay + uy * (ar + 22f);
                g.stroke(s1x, s1y, s2x, s2y, 2.4f, wCol);
                g.circle(s2x, s2y, 2.8f, 0xFFFFFFFF);
            }

            float kax = ax + atk.dx * ar * 0.28f;
            float kay = ay + atk.dy * ar * 0.28f;
            Weapons.drawAttackGlyph(g, wep, kax, kay, ar / 24.5f, aPressed);
        }
    }

    private void drawStick(Painter g, Stick s, int color, Fighter f) {
        g.line.setColor(g.applyAlpha(0x44FFFFFF));
        g.line.setStrokeWidth(3);
        g.c.drawCircle(s.baseX, s.baseY, s.radius, g.line);
        g.circle(s.baseX, s.baseY, s.radius, 0x14000000);
        float kx = s.baseX + s.dx * s.radius * 0.8f;
        float ky = s.baseY + s.dy * s.radius * 0.8f;
        boolean buttonsOnly = !isFootball()
                && ((s == stickA && atkBtnA.enabled) || (s == stickB && atkBtnB.enabled));
        float charge = 1f - Math.max(0f, Math.min(1f,
                f.abilityT / abilityCooldown(f.weapon)));
        boolean ready = !buttonsOnly && f.abilityT <= 0f && !f.dead;
        float mag = (float) Math.sqrt(s.dx * s.dx + s.dy * s.dy);
        boolean guardHold = s.active() && s.shieldHoldT >= 0.12f
                && s.dy > 0.48f && Math.abs(s.dx) < 0.36f;
        boolean armed = !buttonsOnly && ready && s.active() && !guardHold
                && (mag >= STICK_SKILL_MIN || s.intentAge <= 0.09f);

        if (armed && mag > 0.08f) {
            float ux = s.dx / mag;
            float uy = s.dy / mag;
            float ax1 = s.baseX + ux * (s.radius + 13f);
            float ay1 = s.baseY + uy * (s.radius + 13f);
            float ax2 = s.baseX + ux * (s.radius + 25f);
            float ay2 = s.baseY + uy * (s.radius + 25f);
            g.stroke(s.baseX, s.baseY, ax2, ay2, 2.6f, 0xAAFFD166);
            g.stroke(ax2, ay2, ax1 - uy * 6.5f, ay1 + ux * 6.5f, 2.6f, 0xFFFFD166);
            g.stroke(ax2, ay2, ax1 + uy * 6.5f, ay1 - ux * 6.5f, 2.6f, 0xFFFFD166);
        }

        int knobColor = armed ? 0xFFFFD166 : (guardHold ? 0xFF7DE8FF : color);
        float knobScale = s.radius / Math.max(1f, dp(STICK_RADIUS_DP));
        g.circle(kx, ky, Math.max(12f, 34f * knobScale), Painter.withAlpha(knobColor, 120));
        g.circle(kx, ky, Math.max(10f, 28f * knobScale), Painter.withAlpha(knobColor, 220));
        g.line.setColor(g.applyAlpha(0x22FFFFFF));
        g.line.setStrokeWidth(2);
        g.c.drawCircle(s.baseX, s.baseY, s.radius * 0.55f, g.line);

        float ring = s.radius + 8f;
        if (buttonsOnly) {
            g.line.setColor(g.applyAlpha(guardHold ? 0xBB7DE8FF : Painter.withAlpha(color, 135)));
            g.line.setStrokeWidth(3.4f);
            g.c.drawCircle(s.baseX, s.baseY, ring, g.line);
        } else {
            g.line.setColor(g.applyAlpha(ready ? 0xFFFFD166 : Painter.withAlpha(color, 150)));
            g.line.setStrokeWidth(armed ? 5.2f : 4f);
            drawRect.set(s.baseX - ring, s.baseY - ring, s.baseX + ring, s.baseY + ring);
            g.c.drawArc(drawRect, -90f, 360f * charge, false, g.line);
        }
        if (!isFootball() && !f.dead) {
            boolean evReady = f.canEvade();
            int evCol = (f.evadeT > 0f || f.counterSurgeT > 0f) ? 0xFF38BDF8
                    : (evReady ? 0xBB7DE8FF : 0x30FFFFFF);
            float cxL = s.baseX - ring - 8f;
            float cxR = s.baseX + ring + 8f;
            float cyM = s.baseY;
            g.stroke(cxL + 4f, cyM - 5.5f, cxL, cyM, 2.0f, evCol);
            g.stroke(cxL, cyM, cxL + 4f, cyM + 5.5f, 2.0f, evCol);
            g.stroke(cxR - 4f, cyM - 5.5f, cxR, cyM, 2.0f, evCol);
            g.stroke(cxR, cyM, cxR - 4f, cyM + 5.5f, 2.0f, evCol);
        }
        g.size(10f);
        float labelY = s.baseY + s.radius + 25f;
        if (labelY > viewH - 5f) {
            labelY = s.baseY - s.radius - 12f;
        }
        if (buttonsOnly) {
            int labelCol = guardHold ? 0xFF7DE8FF : 0x88FFFFFF;
            g.textCenter(guardHold ? "GUARD \u00b7 SHIELD" : "MOVE \u00b7 EVADE",
                    s.baseX, labelY, labelCol);
        } else {
            int labelCol = guardHold ? 0xFF7DE8FF : (ready ? 0xFFFFD166 : 0x99FFFFFF);
            if (guardHold) {
                g.textCenter("GUARD \u00b7 FLICK TO COUNTER", s.baseX, labelY, labelCol);
            } else if (ready) {
                g.textCenter(isFootball() ? "RELEASE \u00b7 POWER KICK"
                        : (armed ? "RELEASE \u2192 FIRE SKILL!" : "RELEASE \u00b7 SKILL"),
                        s.baseX, labelY, labelCol);
            } else {
                uiText2.clear().append("SKILL ").append((int) (charge * 100f)).append('%');
                g.textCenter(uiText2, s.baseX, labelY, labelCol);
            }
        }
    }


    private void drawIntroOverlay(Painter g) {
        if (phase == PH_INTRO) {
            int count = (int) Math.ceil(phaseT - 0.6f);
            String s = count > 0 ? DIGIT_LABELS[Math.min(9, Math.max(0, count))] : "FIGHT!";
            if (count > 0) {
                g.line.setColor(0x66FFE38A);
                g.line.setStrokeWidth(4f);
                g.c.drawCircle(viewW / 2, viewH / 2 - 14, 66, g.line);
                g.line.setColor(0x33FFFFFF);
                g.line.setStrokeWidth(2f);
                g.c.drawCircle(viewW / 2, viewH / 2 - 14, 82, g.line);
            }
            g.size(count > 0 ? 96 : 78);
            g.textShadowCenter(s, viewW / 2, viewH / 2 + 20, count > 0 ? 0xFFFFE38A : 0xFFFF7A9A, 5);
            g.size(14);
            g.textCenter(arena.name, viewW / 2, viewH - 26, 0x99FFFFFF);
        } else if (phase == PH_ROUND_END) {
            String banner = isFootball() ? "GOAL!"
                    : (roundTimedOut ? (roundDraw ? "TIME UP · DRAW" : "TIME UP")
                    : (roundDraw ? "DOUBLE K.O." : "K.O."));
            g.size((roundDraw || roundTimedOut) ? 62 : 84);
            g.textShadowCenter(banner, viewW / 2, viewH / 2, 0xFFFF6B8A, 5);
        } else if (phase == PH_BOSS_BREAK) {
            g.size(46);
            g.textShadowCenter("BOSS DEFEATED", viewW / 2, viewH / 2 - 14,
                    0xFFFFD166, 4);
            g.size(20);
            uiText2.clear().append("NEXT: ").append(BOSS_NAMES[bossesDefeated]);
            g.textCenter(uiText2, viewW / 2, viewH / 2 + 28, 0xDDEEEEFF);
        }
    }

    private void drawHud(Painter g) {
        Canvas c = g.c;
        c.save();
        c.scale(scale, scale);
        g.rect(0f, 0f, viewW, 78f, 0xE40A1422);
        g.rect(0f, 78f, viewW, 2f, 0x445892B4);
        float barW = Math.min(260f, viewW * 0.26f);
        float sideW = mode == M_PARTY ? Math.min(220f, viewW * 0.24f) : barW;
        float centerW = Math.min(300f, viewW - 2f * (sideW + 32f));
        float centerX = (viewW - centerW) * 0.5f;
        drawHudPanel(g, 14f, 7f, sideW + 12f, 64f);
        drawHudPanel(g, viewW - 26f - sideW, 7f, sideW + 12f, 64f);
        drawHudPanel(g, centerX, 7f, centerW, 64f);
        if (isFootball()) {
            uiText.clear().append(fighters[0].name).append(" \u00b7 ").append(skinName(fighters[0].color));
            fitUiText(g, uiText, 15f, barW);
            g.text(uiText, 20f, 32f, hudLabelColor(fighters[0].color));
            fitUiText(g, "ATTACK RIGHT GOAL", 12.5f, barW);
            g.text("ATTACK RIGHT GOAL", 20f, 56f, 0xFFD4E4F4);
            g.align(Paint.Align.RIGHT);
            uiText.clear().append(fighters[1].name).append(" \u00b7 ").append(skinName(fighters[1].color));
            fitUiText(g, uiText, 15f, barW);
            g.text(uiText, viewW - 20f, 32f, hudLabelColor(fighters[1].color));
            fitUiText(g, "ATTACK LEFT GOAL", 12.5f, barW);
            g.text("ATTACK LEFT GOAL", viewW - 20f, 56f, 0xFFD4E4F4);
            g.align(Paint.Align.LEFT);
        } else if (mode == M_PARTY) {
            drawPartyHealth(g, 18f, 13f, sideW, fighters[0], false, partyCrowns[0]);
            drawPartyHealth(g, 18f, 45f, sideW, fighters[2], false, partyCrowns[2]);
            drawPartyHealth(g, viewW - 18f - sideW, 13f, sideW, fighters[1], true, partyCrowns[1]);
            if (activeFighterCount >= 4) {
                drawPartyHealth(g, viewW - 18f - sideW, 45f, sideW, fighters[3], true, partyCrowns[3]);
            }
        } else {
            drawHealth(g, 20f, 22f, barW, fighters[0], false);
            drawHealth(g, viewW - 20f - barW, 22f, barW, fighters[1], true);
        }

        uiText.clear();
        if (isFootball()) {
            uiText.append("FOOTBALL \u00b7 ");
            appendClock(uiText, matchClock);
        } else if (mode == M_SURVIVAL) {
            uiText.append("WAVE ").append(wave);
        } else if (mode == M_BOSS) {
            uiText.append("BOSS ").append(bossIndex + 1).append(" / ").append(BOSS_NAMES.length);
        } else if (mode == M_PARTY) {
            uiText.append(PARTY_RULE_LABELS[partyRule]).append(" \u00b7 R").append(roundNumber)
                    .append(" \u00b7 ");
            appendClock(uiText, roundClock);
        } else if (mode == M_KOOUT) {
            uiText.append("SUMO KOOUT \u00b7 R").append(roundNumber).append(" \u00b7 ");
            appendClock(uiText, roundClock);
        } else if (mode == M_CROWN) {
            uiText.append("CROWN RUSH \u00b7 R").append(roundNumber).append(" \u00b7 ");
            appendClock(uiText, roundClock);
        } else if (mode == M_BOMBTAG) {
            uiText.append("BOMB TAG \u00b7 R").append(roundNumber).append(" \u00b7 ");
            appendClock(uiText, roundClock);
        } else if (mode == M_GUNGAME) {
            uiText.append("ARMS RACE \u00b7 6 TIERS \u00b7 ");
            appendClock(uiText, roundClock);
        } else {
            uiText.append("ROUND ").append(roundNumber).append(" \u00b7 ");
            appendClock(uiText, roundClock);
        }
        boolean warn = (isFootball() && matchClock <= 10f) || (isDuel() && roundClock <= 10f);
        fitUiText(g, uiText, 16f, centerW - 20f);
        g.textCenter(uiText, viewW * 0.5f, 32f, warn ? 0xFFFF9696 : 0xFFF4F8FF);
        uiText.clear();
        float scoreSize = 17f;
        if (mode == M_SURVIVAL) {
            uiText.append("TAKEDOWNS ").append(wave - 1);
        } else if (mode == M_BOSS) {
            uiText.append("DEFEATED ").append(bossesDefeated);
        } else if (mode == M_PARTY && partyRule != 1) {
            scoreSize = 13f;
            uiText.append("CROWNS  ").append(partyCrowns[0]).append(" \u00b7 ")
                    .append(partyCrowns[1]).append(" \u00b7 ").append(partyCrowns[2]);
            if (activeFighterCount >= 4) {
                uiText.append(" \u00b7 ").append(partyCrowns[3]);
            }
        } else {
            uiText.append(roundWinsA).append(" - ").append(roundWinsB);
            if (isFootball()) {
                scoreSize = 14f;
                uiText.append("  \u00b7  FIRST TO 3");
            }
        }
        fitUiText(g, uiText, scoreSize, centerW - 20f);
        g.textCenter(uiText, viewW * 0.5f, 57f, 0xFFFFDF83);
        if (!isFootball() && battleModifier != MOD_STANDARD) {
            float mw = 132f;
            float mx = (viewW - mw) * 0.5f;
            float my = 84f;
            int mc = MODIFIER_COLORS[battleModifier];
            g.rrect(mx, my, mw, 22f, 11f, 0xCC0D1422);
            g.rrectStroke(mx, my, mw, 22f, 11f, 1.4f, mc);
            fitUiText(g, MODIFIER_LABELS[battleModifier], 10.5f, mw - 12f);
            g.textCenter(MODIFIER_LABELS[battleModifier], viewW * 0.5f, my + 15f, mc);
        }
        g.align(Paint.Align.LEFT);
        if (screen == S_PLAY || screen == S_RESULT) {
            feelFx.drawHud(g, feel, viewW, viewH, camX, camY, feelRenderZoom,
                    p1Combo, time, profile.coins, profile.xp, leanFeel());
        }
        c.restore();
    }

    private void drawHudPanel(Painter g, float x, float y, float w, float h) {
        g.rrect(x, y, w, h, 10f, 0xA8172A3E);
        g.rrectStroke(x, y, w, h, 10f, 1f, 0x446B9CBA);
    }

    /** Last ten seconds of a football match turn the clock red. */
    private boolean clockWarn(float secs) {
        return isFootball() && secs <= 10f;
    }

    private void drawPartyHealth(Painter g, float x, float y, float w, Fighter f,
                                 boolean right, int crowns) {
        g.rrect(x, y, w, 12f, 6f, 0xFF0A1524);
        g.rrectStroke(x, y, w, 12f, 6f, 1f, 0x664B738D);
        boolean blind = battleModifier == MOD_NO_HP_BAR;
        float pct = f.dead ? 0f : (blind ? 1f : Math.max(0f, f.health / Math.max(1f, f.maxHealth)));
        float fw = (w - 4f) * pct;
        int col = blind ? 0x88F72585
                : (pct > 0.55f ? 0xFF6BE88A : (pct > 0.25f ? 0xFFFFC46B : 0xFFFF5D5D));
        if (fw > 0.5f) {
            if (right) {
                g.rrect(x + 2f + (w - 4f - fw), y + 2f, fw, 8f, 4f, col);
            } else {
                g.rrect(x + 2f, y + 2f, fw, 8f, 4f, col);
            }
        }
        g.size(10.5f);
        uiText2.clear().append(f.name).append(" \u00b7 ").append(Weapons.name(f.weapon));
        if (blind && !f.dead) {
            uiText2.append(" \u00b7 ???");
        }
        if (partyRule != 1 && crowns > 0) {
            uiText2.append(" \u2605").append(crowns);
        }
        fitUiText(g, uiText2, 11f, w);
        if (right) {
            g.align(Paint.Align.RIGHT);
            g.text(uiText2, x + w, y + 23.5f, hudLabelColor(f.color));
            g.align(Paint.Align.LEFT);
        } else {
            g.text(uiText2, x, y + 23.5f, hudLabelColor(f.color));
        }
    }

    private void drawHealth(Painter g, float x, float y, float w, Fighter f, boolean right) {
        g.rrect(x, y, w, 16f, 8f, 0xFF0A1524);
        g.rrectStroke(x, y, w, 16f, 8f, 1f, 0x665D849E);
        if (mode == M_KOOUT) {
            int kPct = Math.round(f.kooutDamage);
            float barFrac = Math.min(1f, f.kooutDamage / 240f);
            float fw = Math.max(6f, (w - 4f) * barFrac);
            int kCol = kPct < 80 ? 0xFFFFE066 : (kPct < 160 ? 0xFFFF922B : 0xFFFF3864);
            if (right) {
                g.rrect(x + 2 + (w - 4 - fw), y + 2, fw, 12, 6, kCol);
            } else {
                g.rrect(x + 2, y + 2, fw, 12, 6, kCol);
            }
            g.size(11.5f);
            uiText2.clear().append(kPct).append("% KNOCKBACK");
            fitUiText(g, uiText2, 11.5f, w - 8f);
            g.textCenter(uiText2, x + w * 0.5f, y + 12.2f, 0xFFFFFFFF);
        } else if (mode == M_CROWN) {
            float held = crownHold[f.id == 0 ? 0 : 1];
            float cFrac = Math.min(1f, held / CROWN_TARGET_SECONDS);
            float fw = Math.max(4f, (w - 4f) * cFrac);
            int cCol = crownCarrier == f.id ? 0xFFFFEA70 : 0xFFD97706;
            if (right) {
                g.rrect(x + 2 + (w - 4 - fw), y + 2, fw, 12, 6, cCol);
            } else {
                g.rrect(x + 2, y + 2, fw, 12, 6, cCol);
            }
            int tenths = Math.round(held * 10f);
            g.size(11f);
            uiText2.clear().append("CROWN ").appendTenths(tenths).append("s / 12s");
            fitUiText(g, uiText2, 11f, w - 8f);
            g.textCenter(uiText2, x + w * 0.5f, y + 12.2f, 0xFFFFFFFF);
        } else if (mode == M_BOMBTAG) {
            boolean hasBomb = (bombTagCarrier == f.id);
            float fFrac = Math.min(1f, bombTagFuse / BOMBTAG_FUSE_START);
            float fw = hasBomb ? Math.max(8f, (w - 4f) * fFrac) : (w - 4f);
            int bCol = hasBomb ? (bombTagFuse <= 3f ? 0xFFFF3864 : 0xFFFF6B35) : 0xFF2EC4B6;
            if (right) {
                g.rrect(x + 2 + (w - 4 - fw), y + 2, fw, 12, 6, bCol);
            } else {
                g.rrect(x + 2, y + 2, fw, 12, 6, bCol);
            }
            int tenths = Math.max(0, Math.round(bombTagFuse * 10f));
            g.size(11f);
            if (hasBomb) {
                uiText2.clear().append("BOMB \u00b7 ").appendTenths(tenths).append("s FUSE!");
                fitUiText(g, uiText2, 11f, w - 8f);
                g.textCenter(uiText2, x + w * 0.5f, y + 12.2f, 0xFFFFFFFF);
            } else {
                fitUiText(g, "SAFE \u00b7 EVADE BOMB", 11f, w - 8f);
                g.textCenter("SAFE \u00b7 EVADE BOMB", x + w * 0.5f, y + 12.2f, 0xFFFFFFFF);
            }
        } else if (mode == M_GUNGAME && f.id < 2) {
            int tIdx = Math.max(0, Math.min(GUNGAME_TIERS - 1, gunGameTier[f.id]));
            float pipGap = 3f;
            float pipW = (w - 4f - pipGap * (GUNGAME_TIERS - 1)) / GUNGAME_TIERS;
            for (int p = 0; p < GUNGAME_TIERS; p++) {
                int slot = right ? (GUNGAME_TIERS - 1 - p) : p;
                float px = x + 2f + p * (pipW + pipGap);
                int pCol = slot < tIdx ? 0xFF38BDF8
                        : (slot == tIdx ? (tIdx == GUNGAME_TIERS - 1 ? 0xFFFFD166 : 0xFF6BE88A)
                        : 0x33FFFFFF);
                g.rrect(px, y + 2f, pipW, 12f, 4f, pCol);
            }
            g.size(10.5f);
            if (tIdx == GUNGAME_TIERS - 1) {
                fitUiText(g, "TIER 6/6 \u00b7 GOLDEN FISTS!", 10.5f, w - 8f);
                g.textCenter("TIER 6/6 \u00b7 GOLDEN FISTS!", x + w * 0.5f, y + 12.0f, 0xFFFFFFFF);
            } else {
                uiText2.clear().append("TIER ").append(tIdx + 1).append("/6 \u00b7 ")
                        .append(Math.round(Math.max(0f, f.health))).append(" HP");
                fitUiText(g, uiText2, 10.5f, w - 8f);
                g.textCenter(uiText2, x + w * 0.5f, y + 12.0f, 0xFFFFFFFF);
            }
        } else if (battleModifier == MOD_NO_HP_BAR && !f.dead) {
            g.rrect(x + 2, y + 2, w - 4, 12, 6, 0x88F72585);
            g.size(11f);
            fitUiText(g, "??? BLIND HP", 11f, w - 8f);
            g.textCenter("??? BLIND HP", x + w * 0.5f, y + 12f, 0xFFFFFFFF);
        } else {
            float pct = Math.max(0, f.health / f.maxHealth);
            float fw = (w - 4) * pct;
            int col = pct > 0.55f ? 0xFF6BE88A : (pct > 0.25f ? 0xFFFFC46B : 0xFFFF5D5D);
            if (right) {
                g.rrect(x + 2 + (w - 4 - fw), y + 2, fw, 12, 6, col);
            } else {
                g.rrect(x + 2, y + 2, fw, 12, 6, col);
            }
        }
        if (profile.energyShield) {
            g.rrect(x + 2f, y + 19f, w - 4f, 5f, 2.5f, 0xFF34485E);
            float sp = Math.max(0, f.shield / f.maxShield);
            float sw = (w - 4) * sp;
            int sc = 0xAA6FE8FF;
            if (right) {
                g.rrect(x + 2 + (w - 4 - sw), y + 19, sw, 5, 2.5f, sc);
            } else {
                g.rrect(x + 2, y + 19, sw, 5, 2.5f, sc);
            }
        }
        // Identity and ammo share the top line; the weapon has its own line
        // below the bars. Both remain readable with long names on square screens.
        float ammoW = f.ammo < 0 ? 0f : Math.min(65f, w * 0.46f);
        uiText2.clear().append(f.name);
        fitUiText(g, uiText2, 11f, w - (ammoW > 0f ? ammoW + 8f : 0f));
        if (right) g.align(Paint.Align.RIGHT);
        g.text(uiText2, right ? x + w : x, y - 4f, hudLabelColor(f.color));
        if (ammoW > 0f) {
            uiText2.clear();
            if (f.reloadT > 0f) uiText2.append("RELOADING");
            else uiText2.append("AMMO ").append(f.ammo);
            fitUiText(g, uiText2, 10f, ammoW);
            g.align(right ? Paint.Align.LEFT : Paint.Align.RIGHT);
            g.text(uiText2, right ? x : x + w, y - 4f, 0xFFFFD990);
        }
        uiText2.clear().append(Weapons.name(f.weapon));
        fitUiText(g, uiText2, 13.5f, w);
        g.align(right ? Paint.Align.RIGHT : Paint.Align.LEFT);
        g.text(uiText2, right ? x + w : x, y + 42f, 0xFFF0F6FF);
        g.align(Paint.Align.LEFT);
    }

    // ------------------------------------------------------------- menu draw

    private void drawMenuBackground(Painter g, int which) {
        Canvas c = g.c;
        c.save();
        c.scale(scale, scale);
        g.gradient(0, 0, viewW, viewH, 0xFF0A0E18, 0xFF1C2740);
        // soft vignette blobs
        for (int i = 0; i < 4; i++) {
            float bx = (float) (Math.sin(time * 0.25f + i * 1.7) * 0.5 + 0.5) * viewW;
            float by = (float) (Math.cos(time * 0.2f + i * 2.1) * 0.5 + 0.5) * viewH;
            g.circle(bx, by, 150 + i * 40, Painter.withAlpha(i % 2 == 0 ? 0xFF2A4A8A : 0xFF6A2A5A, 26));
        }
        for (int i = 0; i < 26; i++) {
            float px = (i * 137.5f + time * (12 + i % 7)) % (viewW + 80) - 40;
            float py = (i * 71.3f) % viewH;
            g.circle(px, py, 1.6f, 0x33FFFFFF);
        }
        c.restore();
        g.reset();
    }

    /**
     * Title screen, laid out like the original: logo plate across the top, the
     * three big mode buttons down the middle in their own colours, the extra
     * modes as a row of chips under them, and the small utilities in the
     * bottom corners. The two sparring silhouettes stay either side of the
     * buttons, where the original puts its fighters.
     */
    private void drawTitle(Painter g) {
        Canvas c = g.c;
        c.save();
        c.scale(scale, scale);
        g.reset();

        boolean wide = viewW >= 820f;

        // sparring silhouettes, behind everything
        float groundY = wide ? viewH - 108f : viewH - 96f;
        float t = time * 2.2f;
        float sideX = wide ? viewW * 0.155f : 74f;
        float sx = wide ? 1f : 0.62f;
        g.oval(sideX, groundY + 42f * sx, 40f * sx, 8f * sx, Painter.withAlpha(profile.skinColor, 45));
        g.oval(viewW - sideX, groundY + 42f * sx, 40f * sx, 8f * sx,
                Painter.withAlpha(localOpponentColor(), 45));
        silhouettes(g, sideX, groundY, 1, t, profile.skinColor, sx);
        silhouettes(g, viewW - sideX, groundY, -1, t + 1.7f, localOpponentColor(), sx);

        drawLogo(g);

        // sound toggle, top-left, like the speaker in the corner of the original
        float iconY = wide ? 22f : 16f;
        float iconS = wide ? 38f : 34f;
        menuIcon(g, 22, iconY, iconS, profile.sound ? ICON_SPEAKER_ON : ICON_SPEAKER_OFF,
                0xFFFFFFFF, A_SOUND);
        if (wide) {
            drawRankPill(g, 22f + iconS + 10f, iconY, 156f, iconS);
        }
        drawCoinPill(g, wide ? 128f : 108f, wide ? 38f : 34f);

        // ---- primary modes: the three the original puts front and centre ----
        float pw = Math.min(wide ? 430f : 360f, viewW - (wide ? 230f : 80f));
        float px = (viewW - pw) / 2f;
        float bh = wide ? 54f : 48f;
        float gap = wide ? 11f : 9f;
        float y = wide ? 156f : 114f;
        g.size(10f);
        g.textCenter("CHOOSE YOUR FIGHT", viewW * 0.5f, y - 9f, 0xFFADC7E5);
        modeBtn(g, px, y, pw, bh, "1 PLAYER", "DUEL VS CPU", A_QUICK, 0xFF3D8BFD, ICON_ONE);
        y += bh + gap;
        modeBtn(g, px, y, pw, bh, "2 PLAYERS", "LOCAL DUEL", A_LOCAL, 0xFF4CC35A, ICON_TWO);
        y += bh + gap;
        modeBtn(g, px, y, pw, bh, "SURVIVAL", "ENDLESS WAVES", A_SURVIVAL, 0xFFE8556D, ICON_SKULL);
        y += bh + gap + (wide ? 5f : 4f);

        // ---- extra modes: full names in a symmetric 4x2 grid ----
        g.size(9f);
        g.textCenter("MORE MODES", viewW * 0.5f, y - 3f, 0xFFADC7E5);
        float cg = 6f;
        float ch = wide ? 34f : 33f;
        float cw4 = (pw - cg * 3f) / 4f;
        for (int i = 0; i < 4; i++) {
            titleModeChip(g, px + i * (cw4 + cg), y, cw4, ch,
                    TITLE_ROW1_TOP[i], TITLE_ROW1_BOTTOM[i], TITLE_ROW1_ACTIONS[i], TITLE_ROW1_TINTS[i]);
        }
        for (int i = 0; i < 4; i++) {
            titleModeChip(g, px + i * (cw4 + cg), y + ch + 5f, cw4, ch,
                    TITLE_ROW2_TOP[i], TITLE_ROW2_BOTTOM[i], TITLE_ROW2_ACTIONS[i], TITLE_ROW2_TINTS[i]);
        }

        // ---- bottom corners: utilities on the left, shop on the right ----
        // The footer line sits at viewH-12, so the icon row has to clear its
        // ascender: at 540 units wide the old 58 was inside the text.
        float by = viewH - (wide ? 66f : 74f);
        float bs = wide ? 46f : 42f;
        float bx0 = wide ? 28f : 20f;
        menuIcon(g, bx0, by, bs, ICON_GEAR, 0xFFB9C2D6, A_SETTINGS);
        float charX = bx0 + bs + 8f;
        float charW = wide ? 148f : 128f;
        g.rrect(charX, by, charW, bs, 10f, 0x5538BDF8);
        g.rrectStroke(charX, by, charW, bs, 10f, 1.8f, 0xCC51E5FF);
        drawGlyph(g, ICON_PERSON, charX + 20f, by + bs * 0.5f, bs * 0.34f, 0xFFFFD166);
        g.size(wide ? 13.5f : 12f);
        g.text("CHARACTERS", charX + 37f, by + bs * 0.5f + 4.5f, 0xFFFFFFFF);
        addBtn(charX, by, charW, bs, A_STYLE);
        float helpX = charX + charW + 8f;
        menuIcon(g, helpX, by, bs, ICON_QUESTION, 0xFFB9C2D6, A_HOW);
        float trophyX = helpX + bs + 8f;
        menuIcon(g, trophyX, by, bs, ICON_TROPHY, 0xFFFFD166, A_TROPHIES_TOGGLE);
        // Explicit captions make the icon-only destinations discoverable.
        g.size(9f);
        g.textCenter("SETTINGS", bx0 + bs * 0.5f, by - 5f, 0xFFB7CBE5);
        g.textCenter("HELP", helpX + bs * 0.5f, by - 5f, 0xFFB7CBE5);
        g.textCenter("REWARDS", trophyX + bs * 0.5f, by - 5f, 0xFFB7CBE5);
        int readyBounties = profile.claimableBounties(currentEpochDay());
        if (readyBounties > 0) {
            g.circle(trophyX + bs - 5f, by + 6f, 7f, 0xFFFF2E63);
            g.size(9.5f);
            uiText.clear().append(Math.min(9, readyBounties));
            g.textCenter(uiText, trophyX + bs - 5f, by + 9.5f, 0xFFFFFFFF);
        }

        float shopW = Math.min(wide ? 220f : 186f, viewW * 0.42f);
        float shopX = viewW - (wide ? 28f : 20f) - shopW;
        g.rrect(shopX, by, shopW, bs, 10, 0x33FF9F43);
        g.rrectStroke(shopX, by, shopW, bs, 10, 2f, 0xCCFF9F43);
        Weapons.icon(g, profile.starter, shopX + 26f, by + bs / 2f, 0.62f, 0xFFFFFFFF);
        g.size(Math.min(17f, bs * 0.42f));
        g.text("ARSENAL", shopX + 48f, by + bs / 2f + 6f, 0xFFFFFFFF);
        addBtn(shopX, by, shopW, bs, A_ARSENAL);

        g.size(11);
        uiText.clear().append("Lv.").append(profile.level()).append(' ')
                .append(Profile.rankTitle(profile.level()))
                .append("  \u00b7  Duels, survival, football & map editor")
                .append("  \u00b7  CFG B: 1P ONLY");
        g.text(uiText, 30, viewH - 12, 0x99E1ECFA);
        if (trophiesOpen) {
            drawTrophiesModal(g);
        }
        c.restore();
    }

    /** Cached local-timezone offset for epoch-day computation so title draw
     *  does not touch TimeZone.getDefault() every frame (it allocates). */
    private static final int LOCAL_TZ_OFFSET_MILLIS = initLocalTzOffsetMillis();
    private static int initLocalTzOffsetMillis() {
        int off = 0;
        try {
            off = java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis());
        } catch (Throwable ignored) {
            off = 0;
        }
        return off;
    }

    private long currentEpochDay() {
        // Use local midnight rather than UTC midnight so daily rewards / streaks
        // / bounty resets roll over at the player's wall-clock midnight, not
        // 00:00 UTC (which was 4-5 PM the previous day for PST players, etc.).
        return (System.currentTimeMillis() + LOCAL_TZ_OFFSET_MILLIS) / 86_400_000L;
    }

    private void drawRankPill(Painter g, float x, float y, float w, float h) {
        int lvl = profile.level();
        float prog = profile.levelProgress();
        g.rrect(x, y, w, h, h * 0.5f, 0x4D000000);
        g.rrectStroke(x, y, w, h, h * 0.5f, 1.3f, 0x667D8BFF);
        g.size(11.5f);
        uiText2.clear().append("LV.").append(lvl).append(' ').append(Profile.rankTitle(lvl));
        g.text(uiText2, x + 13f, y + h * 0.46f, 0xFFEAF2FF);
        float bx = x + 13f;
        float bw = w - 26f;
        float by = y + h * 0.66f;
        g.rrect(bx, by, bw, 5.5f, 3f, 0x44FFFFFF);
        if (prog > 0.01f) {
            g.rrect(bx, by, Math.max(6f, bw * prog), 5.5f, 3f, 0xFF51E5FF);
        }
    }

    private void drawTrophiesModal(Painter g) {
        uiBtnCount = 0;
        g.rect(0, 0, viewW, viewH, 0xCC060912);
        float mw = Math.min(680f, viewW - 32f);
        float mh = Math.min(526f, viewH - 14f);
        float mx = (viewW - mw) * 0.5f;
        float my = (viewH - mh) * 0.5f;
        g.rrect(mx, my, mw, mh, 16f, 0xFF121A2B);
        g.rrectStroke(mx, my, mw, mh, 16f, 2f, 0x88FFD166);

        int lvl = profile.level();
        g.size(19f);
        g.textShadow("TROPHIES & DAILY", mx + 16f, my + 29f, 0xFFFFFFFF, 1.5f);
        g.size(11f);
        int xpInLvl = profile.xp % Profile.XP_PER_LEVEL;
        uiText2.clear().append("Lv.").append(lvl).append(' ').append(Profile.rankTitle(lvl))
                .append("  \u00b7  ").append(xpInLvl).append('/').append(Profile.XP_PER_LEVEL)
                .append(" XP");
        g.text(uiText2, mx + 16f, my + 44f, 0xAA9ED0FF);
        btn(g, mx + mw - 90f, my + 10f, 76f, 32f, "CLOSE", A_TROPHIES_CLOSE, 0xFF8A93A8);

        // Dual Daily Row: Daily Login Chest (left) + Daily Bounty Bout (right)
        long today = currentEpochDay();
        boolean canDaily = profile.canClaimDaily(today);
        int dailyAmt = profile.nextDailyReward(today);
        boolean canBounty = profile.canPlayDailyBounty(today);
        float dy = my + 50f;
        float halfW = (mw - 28f - 8f) * 0.5f;
        float lx = mx + 14f;
        float rx = lx + halfW + 8f;

        g.rrect(lx, dy, halfW, 45f, 10f, canDaily ? 0x33FFD166 : 0x55080D18);
        g.rrectStroke(lx, dy, halfW, 45f, 10f, 1.4f, canDaily ? 0xCCFFD166 : 0x33FFFFFF);
        int shownDay = canDaily
                ? ((profile.lastDailyDay >= 0 && today == profile.lastDailyDay + 1L)
                ? Math.min(7, profile.dailyStreak + 1) : 1)
                : Math.max(1, profile.dailyStreak);
        g.size(12f);
        uiText2.clear().append("CHEST \u00b7 DAY ").append(shownDay);
        g.text(uiText2, lx + 10f, dy + 19f, 0xFFFFE38A);
        g.size(9.6f);
        g.text(canDaily ? "Login bonus ready!" : "Claimed today \u2713",
                lx + 10f, dy + 35f, 0xAADCE6FF);
        if (canDaily) {
            uiText2.clear().append("CLAIM +").append(dailyAmt);
            btn(g, lx + halfW - 98f, dy + 7.5f, 90f, 30f,
                    uiText2, A_CLAIM_DAILY, 0xFF4CC35A);
        }

        g.rrect(rx, dy, halfW, 45f, 10f, canBounty ? 0x3338BDF8 : 0x55080D18);
        g.rrectStroke(rx, dy, halfW, 45f, 10f, 1.4f, canBounty ? 0xCC38BDF8 : 0x33FFFFFF);
        g.size(12f);
        g.text("DAILY BOUNTY", rx + 10f, dy + 19f, 0xFF7DE8FF);
        g.size(9.6f);
        g.text(canBounty ? "Curated bout +150c" : "Cleared today \u2713",
                rx + 10f, dy + 35f, 0xAADCE6FF);
        btn(g, rx + halfW - 96f, dy + 7.5f, 88f, 30f,
                canBounty ? "FIGHT +150" : "REPLAY", A_DAILY_BOUNTY,
                canBounty ? 0xFF38BDF8 : 0xFF5A6B88);

        // 12 Achievement Cards (2 cols x 6 rows)
        int achRows = (Profile.ACH_COUNT + 1) / 2;
        float gx0 = mx + 14f;
        float gy0 = my + 101f;
        float gapX = 10f;
        float gapY = 5f;
        float cw = (mw - 28f - gapX) * 0.5f;
        float ch = (mh - 109f - gapY * (achRows - 1)) / achRows;
        for (int i = 0; i < Profile.ACH_COUNT; i++) {
            int col = i % 2;
            int row = i / 2;
            float cx = gx0 + col * (cw + gapX);
            float cy = gy0 + row * (ch + gapY);
            boolean unlocked = profile.isAchievementUnlocked(i);
            boolean claimed = profile.isAchievementClaimed(i);
            int bg = claimed ? 0x33284B36 : (unlocked ? 0x33FFD166 : 0x66080D18);
            int brd = claimed ? 0x775EE89A : (unlocked ? 0xCCFFD166 : 0x2EFFFFFF);
            g.rrect(cx, cy, cw, ch, 9f, bg);
            g.rrectStroke(cx, cy, cw, ch, 9f, 1.3f, brd);

            g.size(11.4f);
            g.text(Profile.ACH_TITLES[i], cx + 10f, cy + 16.5f,
                    unlocked ? 0xFFFFFFFF : 0xAAABB8CC);
            g.size(9.4f);
            g.text(Profile.ACH_DESCS[i], cx + 10f, cy + 30.5f, 0x99DCE6FF);
            g.size(9.5f);
            if (claimed) {
                g.text("CLAIMED \u2713", cx + 10f, cy + ch - 7.5f, 0xFF5EE89A);
            } else {
                g.circle(cx + 15f, cy + ch - 11.5f, 3.8f, 0xFFFFC46B);
                uiText2.clear().append('+').append(Profile.ACH_REWARDS[i]).append(" coins");
                g.text(uiText2, cx + 22f, cy + ch - 7.5f, 0xFFFFC46B);
                if (unlocked) {
                    btn(g, cx + cw - 78f, cy + ch - 26f, 68f, 22f,
                            "CLAIM", A_CLAIM_ACH_BASE + i, 0xFF4CC35A);
                }
            }
        }
    }

    /** Bold arcade nameplate and warm accent ribbon, with the original identity. */
    private void drawLogo(Painter g) {
        float w = Math.min(340f, viewW * 0.46f);
        float x = (viewW - w) / 2f;
        float h = Math.min(48f, viewH * 0.095f);
        float y = viewH * 0.028f;
        g.rrect(x, y + 4f, w, h, 11f, 0x66000000);
        g.rrect(x, y, w, h, 11f, 0xFF17273F);
        g.rrectStroke(x, y, w, h, 11f, 1.7f, 0xAA6CCEFF);
        g.rrect(x + 8f, y + 7f, 4f, h - 14f, 2f, 0xFFFFC466);
        g.rrect(x + w - 12f, y + 7f, 4f, h - 14f, 2f, 0xFFFFC466);
        fitUiText(g, "STICK DUELIST", Math.min(27f, w * 0.098f), w - 36f);
        g.textShadowCenter("STICK DUELIST", x + w / 2f, y + h * 0.66f, 0xFFFFFFFF, 1.5f);
        float rw = w * 0.60f;
        float rh = h * 0.40f;
        float rx = (viewW - rw) / 2f;
        float ry = y + h - rh * 0.45f;
        g.rrect(rx, ry, rw, rh, rh * 0.4f, 0xFFFFA139);
        fitUiText(g, "RAGDOLL ARENA", Math.min(12f, rw * 0.068f), rw - 12f);
        g.textCenter("RAGDOLL ARENA", rx + rw / 2f, ry + rh * 0.74f, 0xFF17243A);
    }

    private void drawCoinPill(Painter g, float w, float h) {
        drawCoinPillAt(g, viewW - w - (viewW >= 820f ? 28f : 20f),
                viewW >= 820f ? 22f : 16f, w, h);
    }

    private void drawCoinPillAt(Painter g, float x, float y, float w, float h) {
        g.rrect(x, y, w, h, h / 2f, 0x4D000000);
        g.rrectStroke(x, y, w, h, h / 2f, 1.4f, 0x66FFC46B);
        g.circle(x + h * 0.52f, y + h / 2f, h * 0.30f, 0xFFFFC46B);
        g.size(Math.min(17f, h * 0.46f));
        uiText2.clear().append(profile.coins);
        g.text(uiText2, x + h * 0.95f, y + h / 2f + h * 0.17f, 0xFFFFFFFF);
    }

    /** Arcade mode card: colored identity, readable subtitle, and a clear next arrow. */
    private void modeBtn(Painter g, float x, float y, float w, float h, CharSequence label, CharSequence sub,
                         int action, int tint, int icon) {
        g.rrect(x, y + 3f, w, h, 12f, 0x66000000);
        g.rrect(x, y, w, h, 12f, 0xF41A2A43);
        g.rrectStroke(x, y, w, h, 12f, 1.6f, Painter.withAlpha(tint, 205));
        g.rrect(x + 5f, y + 5f, 4f, h - 10f, 2f, tint);
        float iconSize = h - 14f;
        g.rrect(x + 14f, y + 7f, iconSize, iconSize, 9f, Painter.withAlpha(tint, 75));
        menuIcon(g, x + 14f, y + 7f, iconSize, icon, 0xFFFFFFFF, 0);
        float tx = x + 24f + iconSize;
        fitUiText(g, label, Math.min(19f, h * 0.36f), w - (tx - x) - 36f);
        g.text(label, tx, y + h * 0.48f, 0xFFFFFFFF);
        fitUiText(g, sub, Math.min(10.5f, h * 0.22f), w - (tx - x) - 36f);
        g.text(sub, tx, y + h * 0.77f, 0xFFD0DFF0);
        float ax = x + w - 22f, ay = y + h * 0.5f;
        g.stroke(ax - 3f, ay - 5f, ax + 2f, ay, 2f, 0xFFC9D8E8);
        g.stroke(ax + 2f, ay, ax - 3f, ay + 5f, 2f, 0xFFC9D8E8);
        addBtn(x, y, w, h, action);
    }

    private void chipSurface(Painter g, float x, float y, float w, float h, int tint) {
        g.rrect(x, y + 2f, w, h, 9f, 0x55000000);
        g.rrect(x, y, w, h, 9f, 0xE3192940);
        g.rrect(x + 3f, y + 3f, 3f, h - 6f, 1.5f, tint);
        g.rrectStroke(x, y, w, h, 9f, 1.2f, Painter.withAlpha(tint, 165));
    }

    /** Two-line labels keep complete mode names readable in the compact grid. */
    private void titleModeChip(Painter g, float x, float y, float w, float h,
                               String top, String bottom, int action, int tint) {
        chipSurface(g, x, y, w, h, tint);
        fitUiText(g, top, 11.5f, w - 14f);
        g.textCenter(top, x + w * 0.5f + 1f, y + h * 0.42f, 0xFFF5F9FF);
        fitUiText(g, bottom, 11.5f, w - 14f);
        g.textCenter(bottom, x + w * 0.5f + 1f, y + h * 0.80f, 0xFFDCEBFA);
        addBtn(x, y, w, h, action);
    }

    private void chip(Painter g, float x, float y, float w, float h, CharSequence label, int action, int tint) {
        chipSurface(g, x, y, w, h, tint);
        float size = fitUiText(g, label, Math.min(14f, h * 0.42f), w - 14f);
        g.textCenter(label, x + w / 2f + 1f, y + h * 0.5f + size * 0.34f, 0xFFF5F9FF);
        addBtn(x, y, w, h, action);
    }

    // ---------------------------------------------------------------- icons
    private static final int ICON_ONE = 0;
    private static final int ICON_TWO = 1;
    private static final int ICON_SKULL = 2;
    private static final int ICON_GEAR = 3;
    private static final int ICON_PERSON = 4;
    private static final int ICON_QUESTION = 5;
    private static final int ICON_SPEAKER_ON = 6;
    private static final int ICON_SPEAKER_OFF = 7;
    private static final int ICON_CHECK = 8;
    private static final int ICON_LOCK = 9;
    private static final int ICON_TROPHY = 10;

    /** A square icon button with a rounded background and a glyph. */
    private void menuIcon(Painter g, float x, float y, float size, int glyph, int tint, int action) {
        if (action != 0) {
            g.rrect(x, y + 2f, size, size, 10f, 0x55000000);
            g.rrect(x, y, size, size, 10f, 0xDD1A2A43);
            g.rrectStroke(x, y, size, size, 10f, 1.2f, 0x668EB4D3);
        }
        drawGlyph(g, glyph, x + size / 2f, y + size / 2f, size * 0.52f, tint);
        if (action != 0) {
            addBtn(x, y, size, size, action);
        }
    }

    /** Menu glyphs. Half-size is `s`, so the glyph fits a `2s` box. */
    private void drawGlyph(Painter g, int glyph, float cx, float cy, float s, int tint) {
        int c = tint;
        switch (glyph) {
            case ICON_ONE:
                stickFigureIcon(g, cx, cy, s, c, 1);
                break;
            case ICON_TWO:
                stickFigureIcon(g, cx - s * 0.34f, cy, s * 0.78f, c, 2);
                stickFigureIcon(g, cx + s * 0.40f, cy, s * 0.78f, Painter.withAlpha(c, 190), 3);
                break;
            case ICON_SKULL:
                g.circle(cx, cy - s * 0.10f, s * 0.50f, c);
                g.rect(cx - s * 0.28f, cy + s * 0.20f, s * 0.56f, s * 0.28f, c);
                g.circle(cx - s * 0.20f, cy - s * 0.12f, s * 0.14f, 0xFF1B2A4A);
                g.circle(cx + s * 0.20f, cy - s * 0.12f, s * 0.14f, 0xFF1B2A4A);
                break;
            case ICON_TROPHY:
                g.rrect(cx - s * 0.42f, cy - s * 0.52f, s * 0.84f, s * 0.56f, s * 0.18f, c);
                g.stroke(cx - s * 0.56f, cy - s * 0.40f, cx - s * 0.36f, cy - s * 0.16f, 2.4f, c);
                g.stroke(cx + s * 0.56f, cy - s * 0.40f, cx + s * 0.36f, cy - s * 0.16f, 2.4f, c);
                g.rect(cx - s * 0.12f, cy + s * 0.02f, s * 0.24f, s * 0.32f, c);
                g.rrect(cx - s * 0.38f, cy + s * 0.32f, s * 0.76f, s * 0.18f, s * 0.08f, c);
                break;
            case ICON_GEAR:
                for (int i = 0; i < 6; i++) {
                    double a = Math.PI / 3.0 * i;
                    g.stroke(cx + (float) Math.cos(a) * s * 0.30f, cy + (float) Math.sin(a) * s * 0.30f,
                            cx + (float) Math.cos(a) * s * 0.56f, cy + (float) Math.sin(a) * s * 0.56f,
                            s * 0.24f, c);
                }
                g.circle(cx, cy, s * 0.36f, c);
                g.circle(cx, cy, s * 0.15f, 0xFF16233D);
                break;
            case ICON_PERSON:
                stickFigureIcon(g, cx, cy, s, c, 2);
                break;
            case ICON_QUESTION:
                g.size(s * 1.5f);
                g.textCenter("?", cx, cy + s * 0.53f, c);
                break;
            case ICON_SPEAKER_ON:
                g.rect(cx - s * 0.55f, cy - s * 0.20f, s * 0.26f, s * 0.40f, c);
                g.rect(cx - s * 0.34f, cy - s * 0.45f, s * 0.20f, s * 0.90f, c);
                g.stroke(cx + s * 0.10f, cy - s * 0.34f, cx + s * 0.38f, cy, s * 0.13f, c);
                g.stroke(cx + s * 0.38f, cy, cx + s * 0.10f, cy + s * 0.34f, s * 0.13f, c);
                g.stroke(cx + s * 0.42f, cy - s * 0.50f, cx + s * 0.68f, cy, s * 0.10f, Painter.withAlpha(c, 150));
                g.stroke(cx + s * 0.68f, cy, cx + s * 0.42f, cy + s * 0.50f, s * 0.10f, Painter.withAlpha(c, 150));
                break;
            case ICON_SPEAKER_OFF:
                g.rect(cx - s * 0.55f, cy - s * 0.20f, s * 0.26f, s * 0.40f, c);
                g.rect(cx - s * 0.34f, cy - s * 0.45f, s * 0.20f, s * 0.90f, c);
                g.stroke(cx + s * 0.10f, cy - s * 0.30f, cx + s * 0.55f, cy + s * 0.30f, s * 0.14f, c);
                g.stroke(cx + s * 0.55f, cy - s * 0.30f, cx + s * 0.10f, cy + s * 0.30f, s * 0.14f, c);
                break;
            case ICON_CHECK:
                g.stroke(cx - s * 0.50f, cy, cx - s * 0.10f, cy + s * 0.40f, s * 0.22f, c);
                g.stroke(cx - s * 0.10f, cy + s * 0.40f, cx + s * 0.55f, cy - s * 0.42f, s * 0.22f, c);
                break;
            case ICON_LOCK:
                g.rrect(cx - s * 0.42f, cy - s * 0.06f, s * 0.84f, s * 0.60f, s * 0.12f, c);
                // shackle: two uprights and a flat top, which is all a small
                // lock needs at 20 px
                g.stroke(cx - s * 0.24f, cy - s * 0.06f, cx - s * 0.24f, cy - s * 0.40f, s * 0.12f, c);
                g.stroke(cx + s * 0.24f, cy - s * 0.06f, cx + s * 0.24f, cy - s * 0.40f, s * 0.12f, c);
                g.stroke(cx - s * 0.27f, cy - s * 0.40f, cx + s * 0.27f, cy - s * 0.40f, s * 0.12f, c);
                break;
            default:
                break;
        }
        g.reset();
    }

    private void stickFigureIcon(Painter g, float cx, float cy, float s, int c, int variant) {
        float head = variant == 1 ? s * 0.20f : s * 0.17f;
        g.circle(cx, cy - s * 0.62f, head, c);
        g.stroke(cx, cy - s * 0.42f, cx, cy + s * 0.18f, s * 0.13f, c);
        g.stroke(cx, cy - s * 0.30f, cx - s * 0.55f, cy - s * 0.05f, s * 0.12f, c);
        g.stroke(cx, cy - s * 0.30f, cx + s * 0.55f, cy - s * 0.55f, s * 0.12f, c);
        g.stroke(cx, cy + s * 0.18f, cx - s * 0.40f, cy + s * 0.72f, s * 0.13f, c);
        g.stroke(cx, cy + s * 0.18f, cx + s * 0.40f, cy + s * 0.72f, s * 0.13f, c);
    }

    private void silhouettes(Painter g, float x, float y, int face, float t, int color) {
        silhouettes(g, x, y, face, t, color, 1f);
    }

    private void silhouettes(Painter g, float x, float y, int face, float t, int color, float s) {
        int fill = Painter.withAlpha(color, 112);
        int edge = 0x6610141D;
        g.c.save();
        g.c.translate(x, y);
        g.c.scale(s, s);
        float lean = (float) Math.sin(t) * 4f;
        g.stroke(0, -34, 0, 10, 7f, edge);
        g.stroke(0, -34, 0, 10, 4.5f, fill);
        g.circle(0, -46, 13.5f, edge);
        g.circle(0, -46, 11f, fill);
        g.stroke(0, -24, lean - 14, 0, 5.5f, edge);
        g.stroke(0, -24, lean - 14, 0, 3f, fill);
        g.stroke(0, -24, face * 22, -10, 5.5f, edge);
        g.stroke(0, -24, face * 22, -10, 3f, fill);
        g.stroke(0, 10, -16, 40, 6f, edge);
        g.stroke(0, 10, -16, 40, 3.5f, fill);
        g.stroke(0, 10, 16, 40, 6f, edge);
        g.stroke(0, 10, 16, 40, 3.5f, fill);
        g.c.restore();
        g.reset();
    }

    /** Fits both static and reusable labels without creating Strings per frame. */
    private static float fitUiText(Painter g, CharSequence label, float preferred, float maxWidth) {
        g.size(preferred);
        float width = g.measureText(label);
        float size = width > maxWidth && maxWidth > 0f ? preferred * maxWidth / width : preferred;
        // Keep the measured width within the available area, including long
        // weapon names on square screens. Callers choose their own preferred size.
        if (size != preferred) g.size(size);
        return size;
    }

    private void btn(Painter g, float x, float y, float w, float h, CharSequence label, int action, int tint) {
        g.rrect(x, y + 3f, w, h, 11f, 0x55000000);
        g.rrect(x, y, w, h, 11f, 0xE51C2C45);
        g.rrect(x + 3f, y + 3f, w - 6f, h - 6f, 8f, Painter.withAlpha(tint, 45));
        g.rrectStroke(x, y, w, h, 11f, 1.5f, Painter.withAlpha(tint, 205));
        float size = fitUiText(g, label, Math.min(19f, h * 0.42f), w - 18f);
        g.textShadowCenter(label, x + w * 0.5f, y + h * 0.5f + size * 0.34f, 0xFFFFFFFF, 1f);
        addBtn(x, y, w, h, action);
    }

    private void header(Painter g, String title) {
        header(g, title, viewW - 96f - 34f - 16f);
    }

    private void header(Painter g, String title, float maxRight) {
        float size = 34f;
        g.size(size);
        float tw = g.text.measureText(title);
        float avail = Math.max(120f, maxRight - 40f);
        if (tw > avail) {
            size = Math.max(18f, size * avail / tw);
            g.size(size);
        }
        g.textShadow(title, 40, 68, 0xFFFFFFFF, 2f);
        g.rrect(40f, 75f, 54f, 3f, 1.5f, 0xFFFFB84D);
        float bw = 96;
        btn(g, viewW - bw - 34, 30, bw, 44, "BACK", A_BACK, 0xFF8A93A8);
    }

    private void drawMaps(Painter g) {
        Canvas c = g.c;
        c.save();
        c.scale(scale, scale);
        if (mapEditorOpen) {
            drawMapEditor(g);
            c.restore();
            return;
        }
        float coinX = viewW - 34f - 96f - 12f - 128f;
        header(g, modeTitle(pendingMode), coinX - 14f);
        drawCoinPillAt(g, coinX, 32f, 128f, 40f);
        g.size(14);
        g.text("Choose an arena", 42, 99, 0x99FFFFFF);

        // Quick Custom Stage selector + Map Editor launcher in header subtitle band (y=78..110)
        boolean wide = viewW >= 900f;
        float edBtnW = 122f;
        float custBtnW = 108f;
        float edRight = viewW - 40f - (wide ? Math.min(230f, viewW * 0.24f) + 20f : 0f);
        drawLobbyChip(g, edRight - edBtnW - 8f - custBtnW, 78f, custBtnW, 30f,
                useCustomArena ? "CUSTOM \u2713" : "CUSTOM", A_MAP_CUSTOM,
                useCustomArena ? 0xFF5EE89A : 0xFF6C7A96, useCustomArena);
        drawLobbyChip(g, edRight - edBtnW, 78f, edBtnW, 30f,
                "MAP EDITOR", A_MAP_EDITOR_TOGGLE, 0xFFFF9F1C, false);

        // Right-hand column: what the player is taking into the match, and a
        // way back to change it. Without this the arena grid was a dead end
        // with no weapon context.
        float sideW = wide ? Math.min(230f, viewW * 0.24f) : 0f;
        float gridW = viewW - 80f - (wide ? sideW + 20f : 0f);

        // 10 arenas: four columns fill three rows evenly and still leave each
        // card wide enough for the name, where three columns left a lone card.
        // Narrower windows drop to three or two columns so names stay readable
        // and the cards never shrink past the size of a thumb.
        int cols = gridW >= 620f ? 9 : 6;
        float gap = viewW >= 700f ? 5f : 3.5f;
        float cw = (gridW - (cols - 1) * gap) / cols;
        float startX = 40f;
        float startY = 112f;

        // Without the sidebar the grid has to carry its own actions, otherwise
        // a narrow window has no way to start the match at all.
        float barH = wide ? 0f : 88f;
        int rows = (Maps.ALL.length + cols - 1) / cols;
        float ch = Math.min(132f, (viewH - startY - 14f - barH - (rows - 1) * gap) / rows);
        for (int i = 0; i < Maps.ALL.length; i++) {
            int col = i % cols;
            int row = i / cols;
            int inRow = Math.min(cols, Maps.ALL.length - row * cols);
            float rowX = startX + (cols - inRow) * (cw + gap) / 2f;
            float x = rowX + col * (cw + gap);
            float y = startY + row * (ch + gap);
            if (y + ch > viewH - 10) {
                break;
            }
            Maps.Arena a = Maps.ALL[i];
            boolean sel = !useCustomArena && i == arenaIndex;
            g.rrect(x, y, cw, ch, 12, 0x55000000);
            float pvH = Math.max(18f, ch - 24f);
            g.rrect(x + 6, y + 6, cw - 12, pvH, 6f, a.skyBottom);
            g.rrect(x + 6, y + 6, cw - 12, pvH * 0.52f, 6f, Painter.withAlpha(a.skyTop, 200));
            for (int k = 0; k < a.platforms.size(); k++) {
                RectF r = a.platforms.get(k).r;
                float px = x + 6 + ((r.left - a.bounds.left) / a.bounds.width()) * (cw - 12);
                float pw = Math.max(6, (r.width() / a.bounds.width()) * (cw - 12));
                float py = y + 6 + (r.top / a.bounds.height()) * pvH;
                g.rect(px, py, Math.min(pw, cw - 12 - (px - x - 6)), 3.5f, a.accent);
            }
            // Compact markers expose the new wing interactions in the picker,
            // including pads, belts and updrafts which had no thumbnail before.
            for (int pIdx = 0; pIdx < a.pads.size(); pIdx++) {
                Maps.JumpPad pad = a.pads.get(pIdx);
                float px = x + 6f + ((pad.x - a.bounds.left) / a.bounds.width()) * (cw - 12f);
                float py = y + 6f + (pad.y / a.bounds.height()) * pvH;
                g.stroke(px - 2f, py - 3f, px, py - 5f, 1.6f, 0xFF39ECFF);
                g.stroke(px, py - 5f, px + 2f, py - 3f, 1.6f, 0xFF39ECFF);
            }
            for (int cIdx = 0; cIdx < a.conveyors.size(); cIdx++) {
                Maps.Conveyor belt = a.conveyors.get(cIdx);
                float bx = x + 6f + ((belt.x - a.bounds.left) / a.bounds.width()) * (cw - 12f);
                float by = y + 6f + (belt.y / a.bounds.height()) * pvH;
                float bw = Math.max(3f, belt.w / a.bounds.width() * (cw - 12f));
                g.rect(bx, by - 2f, bw, 2f, 0xFFFFD166);
            }
            for (int wIdx = 0; wIdx < a.winds.size(); wIdx++) {
                RectF wr = a.winds.get(wIdx).r;
                float wx = x + 6f + ((wr.centerX() - a.bounds.left) / a.bounds.width()) * (cw - 12f);
                float wy1 = y + 6f + (wr.top / a.bounds.height()) * pvH;
                float wy2 = y + 6f + (wr.bottom / a.bounds.height()) * pvH;
                g.stroke(wx, wy1, wx, wy2, 1.4f, 0xFF63D8DB);
            }
            for (int pIdx = 0; pIdx < a.portals.size(); pIdx++) {
                Maps.PortalPair pp = a.portals.get(pIdx);
                float pax = x + 6 + ((pp.ax - a.bounds.left) / a.bounds.width()) * (cw - 12);
                float pay = y + 6 + (pp.ay / a.bounds.height()) * pvH;
                float pbx = x + 6 + ((pp.bx - a.bounds.left) / a.bounds.width()) * (cw - 12);
                float pby = y + 6 + (pp.by / a.bounds.height()) * pvH;
                g.circle(pax, pay, 3.0f, pp.color);
                g.circle(pbx, pby, 3.0f, pp.color);
            }
            for (int bIdx = 0; bIdx < a.bumpers.size(); bIdx++) {
                Maps.Bumper bm = a.bumpers.get(bIdx);
                float bx = x + 6 + ((bm.x - a.bounds.left) / a.bounds.width()) * (cw - 12);
                float by = y + 6 + (bm.y / a.bounds.height()) * pvH;
                g.circle(bx, by, 3.0f, bm.color);
            }
            for (int kIdx = 0; kIdx < a.pylons.size(); kIdx++) {
                Maps.SkillPylon sp = a.pylons.get(kIdx);
                float kx = x + 6 + ((sp.x - a.bounds.left) / a.bounds.width()) * (cw - 12);
                float ky = y + 6 + (sp.y / a.bounds.height()) * pvH - 3f;
                g.circle(kx, ky, 3.2f, sp.color);
            }
            for (int lIdx = 0; lIdx < a.lasers.size(); lIdx++) {
                Maps.LaserGate lg = a.lasers.get(lIdx);
                float lx = x + 6 + ((lg.x - a.bounds.left) / a.bounds.width()) * (cw - 12);
                float ly1 = y + 6 + (lg.y1 / a.bounds.height()) * pvH;
                float ly2 = y + 6 + (lg.y2 / a.bounds.height()) * pvH;
                g.stroke(lx, ly1, lx, ly2, 2.0f, lg.color);
            }
            for (int sIdx = 0; sIdx < a.saws.size(); sIdx++) {
                Maps.SawBlade sw = a.saws.get(sIdx);
                float sx = x + 6 + ((sw.baseX - a.bounds.left) / a.bounds.width()) * (cw - 12);
                float sy = y + 6 + (sw.baseY / a.bounds.height()) * pvH;
                g.circle(sx, sy, 3.2f, sw.color);
            }
            g.rrectStroke(x, y, cw, ch, 12, sel ? 3f : 1.5f,
                    sel ? 0xFFFFC46B : 0x33FFFFFF);
            float mSz = Math.min(14f, ch * 0.16f);
            g.size(mSz);
            float mw = g.text.measureText(a.name);
            if (mw > cw - 8f) {
                g.size(Math.max(8f, mSz * (cw - 8f) / mw));
            }
            g.textCenter(a.name, x + cw / 2f, y + ch - 7, 0xFFFFFFFF);
            addBtn(x, y, cw, ch, A_MAP_BASE + i);
        }

        if (wide) {
            float sx = viewW - 40f - sideW;
            float sy = startY;
            float sh = viewH - sy - 18f;
            g.rrect(sx, sy, sideW, sh, 12, 0x550B1220);
            g.rrectStroke(sx, sy, sideW, sh, 12, 1.4f, 0x33FFFFFF);
            g.size(12);
            g.text("LOADOUT", sx + 14f, sy + 26f, 0x88FFFFFF);
            int w = profile.starter;
            float iconCy = sy + 76f;
            g.circle(sx + 42f, iconCy, 30f, 0x33FFFFFF);
            if (p1RandomWeapon) {
                g.size(28f);
                g.textShadowCenter("?", sx + 42f, iconCy + 9f, 0xFFFFE38A, 2f);
            } else if (profile.unlocked(w)) {
                Weapons.icon(g, w, sx + 42f, iconCy, 1.0f, Weapons.DEFS[w].color);
            }
            g.size(17f);
            g.text(p1RandomWeapon ? "Random" : Weapons.name(w), sx + 84f, iconCy - 2f, 0xFFFFFFFF);
            g.size(11);
            g.text(p1RandomWeapon ? "Mystery weapon" : (profile.unlocked(w) ? "Equipped" : "Not owned"),
                    sx + 84f, iconCy + 16f, 0x99FFC46B);
            if (p1RandomWeapon) {
                g.size(11);
                g.text("Rolls an unlocked weapon", sx + 14f, sy + 126f, 0x88FFFFFF);
            } else {
                uiText2.clear().append("DMG ").append(Math.round(Weapons.DEFS[w].damage));
                if (Weapons.DEFS[w].reach > 0f) {
                    uiText2.append("  \u00b7  REACH ").append(Math.round(Weapons.DEFS[w].reach));
                }
                g.size(11);
                g.text(uiText2, sx + 14f, sy + 126f, 0x88FFFFFF);
            }
            float bw = sideW - 28f;
            primaryAction(g, sx + 14f, sy + sh - 100f, bw, 38f, "CHANGE WEAPON",
                    A_TO_LOADOUT, 0xFF7D8BFF);
            primaryAction(g, sx + 14f, sy + sh - 54f, bw, 38f, modeStartLabel(), A_START_MATCH,
                    0xFF4CC35A);
        } else {
            // Narrow window: the same two actions as a bottom bar, with the
            // loadout summarised in one line so the weapon is still visible.
            float barY = viewH - barH + 6f;
            g.rrect(40f, barY, viewW - 80f, 80f, 12f, 0x550B1220);
            g.rrectStroke(40f, barY, viewW - 80f, 80f, 12f, 1.4f, 0x33FFFFFF);
            int w = profile.starter;
            g.circle(40f + 30f, barY + 40f, 20f, 0x33FFFFFF);
            if (p1RandomWeapon) {
                g.size(22f);
                g.textShadowCenter("?", 40f + 30f, barY + 47f, 0xFFFFE38A, 1.6f);
            } else if (profile.unlocked(w)) {
                Weapons.icon(g, w, 40f + 30f, barY + 40f, 0.66f, Weapons.DEFS[w].color);
            }
            float nameX = 40f + 58f;
            float actionsW = Math.min(360f, (viewW - 80f) * 0.46f);
            float actionX = viewW - 40f - 14f - actionsW;
            g.size(Math.min(15f, (actionX - nameX) * 0.11f));
            g.text(p1RandomWeapon ? "Random" : Weapons.name(w), nameX, barY + 34f, 0xFFFFFFFF);
            g.size(11);
            g.text(p1RandomWeapon ? "Mystery weapon" : (profile.unlocked(w) ? "Equipped" : "Not owned"),
                    nameX, barY + 54f, 0x99FFC46B);
            float bw2 = actionsW * 0.42f;
            primaryAction(g, actionX, barY + 16f, bw2, 48f, "WEAPON", A_TO_LOADOUT, 0xFF7D8BFF);
            primaryAction(g, actionX + bw2 + 10f, barY + 16f, actionsW - bw2 - 10f, 48f,
                    modeStartLabel(), A_START_MATCH, 0xFF4CC35A);
        }
        c.restore();
    }

    /** The label of the action that starts the pending match. */
    private String modeStartLabel() {
        return pendingMode == M_LOCAL ? "START DUEL" : "START MATCH";
    }

    /**
     * The weapon picker. It is the same screen in two places: the shop reached
     * from the title, and the loadout the player passes through after choosing
     * a mode, where the same grid is the only way to buy a weapon. Every
     * weapon is listed whether it is owned or not, because a locked card with
     * a price on it is how the shop advertises itself.
     */
    private void drawWeaponPicker(Painter g, boolean preMatch) {
        Canvas c = g.c;
        c.save();
        c.scale(scale, scale);
        float coinX = viewW - 34f - 96f - 12f - 128f;
        header(g, preMatch ? modeTitle(pendingMode) : "ARSENAL", coinX - 14f);
        // left of BACK: the header already owns the top-right corner
        drawCoinPillAt(g, coinX, 32f, 128f, 40f);

        boolean wide = viewW >= 820f;
        int cols = wide ? 10 : 7;
        float m = wide ? 26f : 14f;
        float gapX = wide ? 5f : 4f;
        float cw = (viewW - m * 2f - (cols - 1) * gapX) / cols;
        float gapY = wide ? 4.5f : 3.0f;
        int rows = (Weapons.COUNT + cols - 1) / cols;
        float stripY = viewH - (wide ? 148f : 118f);
        float stripH = wide ? 116f : 94f;
        float gridTop = wide ? 102f : 86f;
        // Cards grow to fill the room between the header and the detail strip,
        // so the grid reads as one block instead of floating in empty space.
        float ch = Math.min(wide ? 132f : 108f,
                (stripY - 6f - gridTop - (rows - 1) * gapY) / rows);
        float startY = gridTop + Math.max(0f, (stripY - 6f - gridTop - (rows * ch + (rows - 1) * gapY)) / 2f);

        g.size(wide ? 13f : 11f);
        g.text(preMatch
                ? "Pick a weapon  \u00b7  tap a card, then buy or equip it below"
                : "Tap a card to inspect  \u00b7  buy locked weapons with coins", m, gridTop - 8f, 0x99FFFFFF);

        for (int slot = 0; slot < Weapons.COUNT; slot++) {
            int i = WEAPON_PRICE_ORDER[slot];
            int col = slot % cols;
            int row = slot / cols;
            float x = m + col * (cw + gapX);
            float y = startY + row * (ch + gapY);
            if (y + ch > stripY - 4f) {
                break;
            }
            Weapons.Def d = Weapons.DEFS[i];
            boolean owned = profile.unlocked(i);
            boolean equipped = profile.starter == i;
            boolean sel = weaponCursor == i;
            g.rrect(x, y, cw, ch, 11, equipped ? 0x33FFC46B : 0x55000000);
            if (sel) {
                g.rrect(x, y, cw, ch, 11, 0x1AFFFFFF);
            }
            g.rrectStroke(x, y, cw, ch, 11, sel ? 2.6f : 1.2f,
                    sel ? 0xFFFFFFFF : (equipped ? 0xFFFFC46B : 0x33FFFFFF));
            WeaponChip(g, i, x + cw / 2f, y + ch * 0.23f, owned, Math.min(cw, ch * 0.78f),
                    x + cw - 15f, y + 15f);
            int cardMastery = profile.masteryRank(i);
            if (owned && cardMastery > 0) {
                int mCol = cardMastery >= 3 ? 0xFFFFD166
                        : (cardMastery == 2 ? 0xFFE2E8F0 : 0xFFD97706);
                g.circle(x + 9f, y + 9f, 4.2f, mCol);
                if (cardMastery >= 3) {
                    g.circle(x + 9f, y + 9f, 1.8f, 0xFFFFFFFF);
                }
            }
            float nameSz = Math.min(13.0f, cw * 0.145f);
            g.size(nameSz);
            float nameW = g.text.measureText(d.name);
            if (nameW > cw - 8f) {
                g.size(Math.max(8.0f, nameSz * (cw - 8f) / nameW));
            }
            g.textCenter(d.name, x + cw / 2f, y + ch * (ch < 56f ? 0.54f : (ch < 68f ? 0.56f : 0.61f)),
                    owned ? 0xFFFFFFFF : 0x99FFFFFF);
            if (!owned) {
                // The price tag is a small coin pill, so a shopper reads it as
                // "this costs coins" the same way the balance does up top.
                float tagW = Math.min(cw - 10f, 70f);
                float tagH = ch < 58f ? 13.5f : (ch < 74f ? 15f : (ch < 84f ? 16.5f : 19f));
                float tagX = x + (cw - tagW) / 2f;
                float tagY = y + ch - tagH - 3f;
                g.rrect(tagX, tagY, tagW, tagH, tagH * 0.5f, 0x66000000);
                g.rrectStroke(tagX, tagY, tagW, tagH, tagH * 0.5f, 1.1f, 0x55FFC46B);
                g.circle(tagX + 9.0f, tagY + tagH * 0.5f, 4.2f, 0xFFFFC46B);
                g.size(Math.min(11.0f, tagW * 0.19f));
                uiText2.clear().append(d.cost);
                g.text(uiText2, tagX + 16.5f, tagY + tagH - 3.8f, 0xFFFFC46B);
            } else if (equipped) {
                g.size(Math.min(10f, cw * 0.125f));
                g.textCenter("EQUIPPED", x + cw / 2f, y + ch - 9f, 0xAAFFC46B);
            } else {
                g.size(Math.min(10f, cw * 0.125f));
                g.textCenter("OWNED", x + cw / 2f, y + ch - 9f, 0x779BE86B);
            }
            addBtn(x, y, cw, ch, A_WEAPON_BASE + i);
        }

        // ---- detail strip -------------------------------------------------
        int sel = Math.max(0, Math.min(Weapons.COUNT - 1, weaponCursor));
        Weapons.Def d = Weapons.DEFS[sel];
        boolean owned = profile.unlocked(sel);
        boolean equipped = profile.starter == sel;
        g.rrect(m, stripY, viewW - m * 2f, stripH, 12, 0x660B1220);
        g.rrectStroke(m, stripY, viewW - m * 2f, stripH, 12, 1.4f, 0x33FFFFFF);

        float iconR = stripH * 0.34f;
        float iconCx = m + 16f + iconR;
        float iconCy = stripY + stripH * 0.42f;
        g.circle(iconCx, iconCy, iconR, 0x33FFFFFF);
        WeaponChip(g, sel, iconCx, iconCy, owned, iconR * 4.4f);

        float tx = iconCx + iconR + 16f;
        float rightW = Math.min(230f, viewW * 0.30f);
        float textW = Math.max(60f, viewW - m * 2f - (tx - m) - rightW - 24f);
        float nameWidth = textW;
        if (Weapons.clashPower(sel) > 0) {
            uiText.clear().append("SHOT \u00b7 ").append(Weapons.clashLabel(sel));
            fitUiText(g, uiText, wide ? 9.5f : 8.5f, textW * 0.48f);
            float shotLabelW = g.measureText(uiText);
            g.text(uiText, tx + textW - shotLabelW, stripY + (wide ? 31f : 26f),
                    0xFF7DD3FC);
            nameWidth = Math.max(50f, textW - shotLabelW - 10f);
        }
        fitUiText(g, d.name, wide ? 20f : 17f, nameWidth);
        g.text(d.name, tx, stripY + (wide ? 32f : 27f), 0xFFFFFFFF);
        fitUiText(g, d.blurb, wide ? 12f : 10.5f, textW);
        g.text(d.blurb, tx, stripY + (wide ? 54f : 46f), 0x99FFFFFF);
        g.size(wide ? 12f : 10.5f);
        int cdTenths = Math.round(d.cooldown * 100f);
        int mRank = profile.masteryRank(sel);
        int mXp = profile.weaponMasteryXp[sel];
        uiText2.clear().append("DMG ").append(Math.round(d.damage)).append("   \u00b7   ");
        if (d.reach > 0f) {
            uiText2.append("REACH ").append(Math.round(d.reach));
        } else {
            uiText2.append("RANGE");
        }
        uiText2.append("   \u00b7   ").append(cdTenths / 100).append('.')
                .appendPadded2(cdTenths % 100).append(" s   \u00b7   ")
                .append("MASTERY: ").append(Profile.masteryLabel(mRank))
                .append(" (").append(mXp).append(" XP)");
        g.text(uiText2, tx, stripY + (wide ? 76f : 66f), mRank >= 3 ? 0xFFFFD166 : 0x88FFFFFF);
        if (!owned) {
            g.size(wide ? 13f : 11f);
            boolean afford = profile.coins >= d.cost;
            uiText2.clear().append(afford ? "Locked \u00b7 " : "Locked \u00b7 need ")
                    .append(d.cost).append(" coins");
            g.text(uiText2, tx, stripY + (wide ? 98f : 86f),
                    afford ? 0xFFFFC46B : 0xFFFF6B8A);
        } else if (equipped) {
            g.size(wide ? 13f : 11f);
            g.text("Equipped  \u00b7  starts every match", tx, stripY + (wide ? 98f : 86f), 0xFF9BE86B);
        } else {
            g.size(wide ? 13f : 11f);
            g.text("Owned", tx, stripY + (wide ? 98f : 86f), 0x889BE86B);
        }

        float btnX = viewW - m - rightW - 12f;
        float btnW = rightW;
        float btnH = wide ? 42f : 36f;
        float btnY = stripY + (stripH - (preMatch ? btnH * 2f + 8f : btnH)) / 2f;
        if (preMatch) {
            primaryAction(g, btnX, btnY, btnW, btnH, "CHOOSE ARENA", A_LOADOUT_NEXT, 0xFF4CC35A);
            btnY += btnH + 8f;
        }
        if (!owned) {
            boolean afford = profile.coins >= d.cost;
            uiText2.clear().append("BUY  ").append(d.cost);
            primaryAction(g, btnX, btnY, btnW, btnH, uiText2, A_WEAPON_BUY,
                    afford ? 0xFFFF9F43 : 0xFF5A6070);
        } else if (!equipped) {
            primaryAction(g, btnX, btnY, btnW, btnH, "EQUIP", A_WEAPON_EQUIP, 0xFF3D8BFD);
        } else {
            g.rrect(btnX, btnY, btnW, btnH, 10, 0x224CC35A);
            g.rrectStroke(btnX, btnY, btnW, btnH, 10, 1.4f, 0x884CC35A);
            menuIcon(g, btnX + 10f, btnY + btnH / 2f - 9f, 18f, ICON_CHECK, 0xFF9BE86B, 0);
            g.size(Math.min(15f, btnH * 0.40f));
            g.text("EQUIPPED", btnX + 36f, btnY + btnH / 2f + 5f, 0xFF9BE86B);
        }
        c.restore();
    }

    private static String twoDigits(int v) {
        return v < 10 ? "0" + v : String.valueOf(v);
    }

    private void primaryAction(Painter g, float x, float y, float w, float h, CharSequence label,
                               int action, int tint) {
        g.rrect(x, y, w, h, 10, tint);
        g.rrectStroke(x, y, w, h, 10, 1.8f, Painter.withAlpha(0xFFFFFFFF, 70));
        g.size(Math.min(17f, h * 0.42f));
        g.textCenter(label, x + w / 2f, y + h * 0.64f, 0xFFFFFFFF);
        addBtn(x, y, w, h, action);
    }

    private void WeaponChip(Painter g, int weapon, float cx, float cy, boolean owned, float cardW) {
        WeaponChip(g, weapon, cx, cy, owned, cardW, cx, cy);
    }

    /**
     * A weapon glyph on a card. Locked cards are drawn greyed with a padlock in
     * the card corner, so the grid shows the whole arsenal at a glance and the
     * price tag underneath is what asks for coins.
     */
    private void WeaponChip(Painter g, int weapon, float cx, float cy, boolean owned, float cardW,
                            float lockX, float lockY) {
        float s = Math.min(1.15f, cardW / 84f);
        int tint = owned ? Weapons.DEFS[weapon].color : 0xFF808A9E;
        Weapons.icon(g, weapon, cx, cy, s, tint);
        if (!owned) {
            g.circle(lockX, lockY, 10f, 0xCC1A1206);
            g.circle(lockX, lockY, 10f, 0x00000000);
            drawGlyph(g, ICON_LOCK, lockX, lockY, 7f, 0xFFFFC46B);
        }
    }

    /** Human name for the mode a match is about to start in. */
    private String modeTitle(int m) {
        switch (m) {
            case M_LOCAL: return "2 PLAYERS";
            case M_SURVIVAL: return "SURVIVAL";
            case M_BOSS: return "BOSS TOURNAMENT";
            case M_FOOTBALL_CPU: return "FOOTBALL";
            case M_FOOTBALL_LOCAL: return "FOOTBALL \u00b7 2P";
            case M_PARTY: return "PARTY ARENA";
            case M_KOOUT: return "SUMO KOOUT";
            case M_CROWN: return "CROWN RUSH";
            case M_BOMBTAG: return "BOMB TAG";
            case M_GUNGAME: return "ARMS RACE";
            default: return "1 PLAYER";
        }
    }

    /** Human-readable session descriptor stored in the diagnostics report header. */
    private String diagnosticsSession() {
        int m = (screen == S_PLAY || screen == S_RESULT) ? mode : pendingMode;
        String rule = m == M_PARTY ? PARTY_RULE_LABELS[partyRule] : "";
        String arena = arenaIndex >= 0 && arenaIndex < Maps.ALL.length
                ? Maps.ALL[arenaIndex].name : "custom";
        int mod = Math.max(0, Math.min(MODIFIER_NAMES.length - 1, battleModifier));
        return modeTitle(m) + " | " + rule + " | humans=" + partyHumans
                + " | fighters=" + activeFighterCount + " | arena=" + arena
                + " | mod=" + MODIFIER_NAMES[mod]
                + " | pace=" + Profile.PACE_LABELS[Profile.validPace(profile.matchPace)]
                + " | cfg=" + (profile.controlConfig == Profile.CTRL_CONFIG_A ? "A" : "B")
                + " | sound=" + profile.sound + " | voice=" + profile.voice;
    }

    /**
     * Supreme Duelist Stickman-style pre-match lobby:
     *  - Center: live arena preview with left/right arrows, Random/All-Maps chips, and FIGHT! button
     *  - Left: 1P character facing right + weapon slot beside 1P (expands into scrollable side drawer)
     *  - Right: CPU/2P/Boss character facing left + weapon slot beside CPU/2P (expands into scrollable side drawer)
     */
    private void drawLobby(Painter g) {
        Canvas c = g.c;
        c.save();
        c.scale(scale, scale);

        boolean wide = viewW >= 780f;

        // ---- Top bar -------------------------------------------------------
        float backW = 90f;
        float backX = viewW - 22f - backW;
        float coinW = 118f;
        float coinX = backX - 10f - coinW;
        String title = modeTitle(pendingMode);
        float tSize = wide ? 30f : 24f;
        g.size(tSize);
        float maxTitleW = Math.max(100f, coinX - 38f);
        float measuredTitle = g.text.measureText(title);
        if (measuredTitle > maxTitleW) {
            g.size(Math.max(16f, tSize * maxTitleW / measuredTitle));
        }
        g.textShadow(title, 26f, 48f, 0xFFFFFFFF, 2.2f);
        uiText.clear();
        if (pendingMode == M_SURVIVAL) {
            uiText.append("Endless waves  \u00b7  Best wave ").append(profile.bestWave);
        } else if (pendingMode == M_BOSS) {
            uiText.append("5-Boss gauntlet  \u00b7  Clears ").append(profile.bossClears);
        } else if (pendingMode == M_PARTY) {
            uiText.append(PARTY_RULE_LABELS[partyRule]).append("  \u00b7  ")
                    .append(PARTY_HUMAN_LABELS[partyHumans]).append("  \u00b7  First to 2");
        } else if (pendingMode == M_KOOUT) {
            uiText.append("Infinite HP  \u00b7  Escalating % Knockback  \u00b7  Ring-Out K.O.");
        } else if (pendingMode == M_CROWN) {
            uiText.append("Claim the Golden Crown  \u00b7  Hold 12s to win round  \u00b7  First to 2");
        } else if (pendingMode == M_BOMBTAG) {
            uiText.append("Hot-Potato 10s Fuse  \u00b7  Hit or touch rival to pass  \u00b7  First to 2");
        } else if (pendingMode == M_GUNGAME) {
            uiText.append("Climb 6 Escalating Weapon Tiers  \u00b7  Final Tier: Golden Fists!");
        } else if (pendingMode == M_LOCAL) {
            uiText.append("Split-screen duel  \u00b7  First to 2");
        } else {
            uiText.append("Duel vs CPU  \u00b7  First to 2");
        }
        if (pendingModeUsesConfigB()) {
            uiText.append("  \u00b7  1P BUTTONS");
        } else if (pendingModeUsesJoystickOnly()) {
            uiText.append("  \u00b7  JOYSTICK");
        }
        fitUiText(g, uiText, wide ? 11.5f : 10.5f, Math.max(160f, coinX - 40f));
        g.text(uiText, 27f, 65f, 0xCCDCEBFA);
        drawCoinPillAt(g, coinX, 20f, coinW, 40f);
        btn(g, backX, 19f, backW, 42f, "BACK", A_BACK, 0xFF8A93A8);

        // ---- Compute side drawer geometry ahead of background hitboxes -----
        float mapW = wide ? Math.min(300f, Math.max(216f, viewW * 0.27f)) : 192f;
        float mapX = (viewW - mapW) * 0.5f;
        float drawerMargin = wide ? 14f : 8f;
        float maxSideDrawerW = Math.max(152f, mapX - drawerMargin - 6f);
        float drawerW = wide
                ? Math.min(242f, Math.min(maxSideDrawerW, Math.max(202f, viewW * 0.23f)))
                : Math.min(162f, maxSideDrawerW);
        float drawerTop = 72f;
        float drawerBot = 524f;
        p1DrawerBounds.set(drawerMargin, drawerTop, drawerMargin + drawerW, drawerBot);
        p2DrawerBounds.set(viewW - drawerMargin - drawerW, drawerTop, viewW - drawerMargin, drawerBot);

        // ---- Center Arena Preview + Left/Right Arrows + FIGHT! -------------
        float mapH = wide ? 186f : 136f;
        float mapY = wide ? 124f : 120f;
        float centerColLeft = wide ? (mapX - 54f) : mapX;
        float centerColRight = wide ? (mapX + mapW + 54f) : (mapX + mapW);

        // Top chips above map preview: [? RND], [CUSTOM], and [MAPS]
        float chipGap = 5f;
        float chipW = (mapW - chipGap * 2f) / 3f;
        float chipY = 76f;
        drawLobbyChip(g, mapX, chipY, chipW, 38f,
                arenaRandom ? "? RND \u2713" : "? RND", A_MAP_RANDOM,
                arenaRandom ? 0xFFFFC46B : 0xFF6C7A96, arenaRandom);
        drawLobbyChip(g, mapX + chipW + chipGap, chipY, chipW, 38f,
                (useCustomArena && !arenaRandom) ? "CUSTOM \u2713" : "CUSTOM", A_MAP_CUSTOM,
                (useCustomArena && !arenaRandom) ? 0xFF5EE89A : 0xFF6C7A96,
                useCustomArena && !arenaRandom);
        drawLobbyChip(g, mapX + (chipW + chipGap) * 2f, chipY, chipW, 38f,
                "MAPS", A_LOADOUT_NEXT, 0xFF4D9BFF, false);

        int shownMap = arenaRandom ? (((int) (time * 2.4f)) % Maps.ALL.length) : arenaIndex;
        Maps.Arena previewArena = (!arenaRandom && useCustomArena)
                ? customArena : Maps.ALL[shownMap];
        drawArenaPreviewCard(g, mapX, mapY, mapW, mapH, previewArena,
                (!arenaRandom && useCustomArena) ? -1 : shownMap, arenaRandom);

        if (wide) {
            float arrY = mapY + (mapH - 64f) * 0.5f;
            drawArrowBtn(g, mapX - 50f, arrY, 44f, 64f, -1, A_MAP_PREV);
            drawArrowBtn(g, mapX + mapW + 6f, arrY, 44f, 64f, 1, A_MAP_NEXT);
        } else {
            float arrY = mapY + mapH + 8f;
            drawArrowBtn(g, mapX, arrY, 56f, 42f, -1, A_MAP_PREV);
            g.size(12f);
            if (arenaRandom) {
                g.textCenter("RND", mapX + mapW * 0.5f, arrY + 26f, 0xCCFFFFFF);
            } else if (useCustomArena) {
                g.textCenter("CUST", mapX + mapW * 0.5f, arrY + 26f, 0xCCFFFFFF);
            } else {
                uiText.clear().append(arenaIndex + 1).append(" / ").append(Maps.ALL.length);
                g.textCenter(uiText, mapX + mapW * 0.5f, arrY + 26f, 0xCCFFFFFF);
            }
            drawArrowBtn(g, mapX + mapW - 56f, arrY, 56f, 42f, 1, A_MAP_NEXT);
        }

        // Battle Modifier selector pill + prominent arcade FIGHT! CTA under map preview
        drawSkinOrDiffPill(g, mapX, 356f, mapW, 40f,
                MODIFIER_LABELS[battleModifier], MODIFIER_COLORS[battleModifier], A_MODIFIER_NEXT);

        float fightY = wide ? 410f : 412f;
        float fightH = 58f;
        drawFightCta(g, mapX, fightY, mapW, fightH,
                pendingMode == M_LOCAL ? "START DUEL" : "FIGHT!", A_START_MATCH);
        uiText.clear().append("SPEED · ")
                .append(Profile.PACE_LABELS[Profile.validPace(profile.matchPace)]);
        drawSkinOrDiffPill(g, mapX, 477f, mapW, 36f, uiText, 0xFF51E5FF, A_MATCH_PACE);

        // ---- Left Side: 1P Stickman + Left Weapon Box beside character -----
        float slotW = wide ? 92f : 68f;
        float slotH = wide ? 120f : 98f;
        float slotX = wide ? 20f : 12f;
        float slotY = wide ? 168f : 148f;

        if (!p1WeaponsOpen) {
            int p1Wep = p1RandomWeapon ? -1 : profile.starter;
            drawWeaponSlotCard(g, slotX, slotY, slotW, slotH, "1P WEAPON",
                    p1Wep, true, A_TOGGLE_P1_WEAPONS, 0xFF4D9BFF);
        }

        float p1BaseLeft = p1WeaponsOpen ? p1DrawerBounds.right + 10f : (slotX + slotW + 8f);
        float p1X = wide
                ? Math.min(centerColLeft - 38f, Math.max(p1BaseLeft + 26f, (p1BaseLeft + centerColLeft) * 0.52f))
                : 124f;
        float p1Y = wide ? 344f : 338f;
        float fScale = wide ? 1.58f : 1.18f;
        int cycleWep = WEAPON_PRICE_ORDER[((int) (time * 3.0f)) % Weapons.COUNT];

        if (!p1WeaponsOpen || wide) {
            float mainP1X = (pendingMode == M_PARTY && wide && !p1WeaponsOpen)
                    ? Math.max(p1BaseLeft + 18f, p1X - 24f) : p1X;
            if (pendingMode == M_PARTY && wide && !p1WeaponsOpen) {
                float p3X = Math.min(centerColLeft - 24f, mainP1X + 70f);
                float p3Y = p1Y - 18f;
                float s3 = fScale * 0.78f;
                drawLobbyPedestal(g, p3X, p3Y + Fighter.FEET * s3, s3, PARTY_COLOR_3,
                        partyHumans >= 3 ? "3P" : (partyRule == 1 ? "ALLY" : "CPU3"));
                Fighter af = previewAlly;
                af.color = PARTY_COLOR_3;
                af.hair = 2;
                af.character = partyHumans >= 3 ? CharacterMotion.valid(profile.character)
                        : cpuCharacter(Weapons.TRIDENT, arenaIndex + 2);
                af.updateCharacterPreview(1f / 60f);
                af.accent = partyRule == 1 ? 0xFF4D9BFF : 0xFF51E5FF;
                af.weapon = Weapons.TRIDENT;
                af.reachScale = battleModifier == MOD_GIANT_GEAR ? 1.45f : 1f;
                af.spawnT = 0f;
                af.onGround = true;
                af.anim = time + 0.7f;
                af.faceDirection(1);
                af.x = p3X;
                af.y = p3Y;
                af.stepScarf(1f / 60f);
                c.save();
                c.translate(af.x, af.y);
                c.scale(s3, s3);
                c.translate(-af.x, -af.y);
                af.draw(g);
                c.restore();
            }
            drawLobbyPedestal(g, mainP1X, p1Y + Fighter.FEET * fScale, fScale, 0xFF4D9BFF, "1P");
            Fighter pf = previewFighter;
            pf.color = profile.skinColor;
            pf.hair = profile.hairStyle;
            pf.backGear = profile.backGear;
            pf.character = CharacterMotion.valid(profile.character);
            pf.updateCharacterPreview(1f / 60f);
            pf.accent = 0xFF4D9BFF;
            pf.weapon = p1RandomWeapon ? cycleWep : profile.starter;
            pf.reachScale = battleModifier == MOD_GIANT_GEAR ? 1.45f : 1f;
            pf.spawnT = 0f;
            pf.onGround = true;
            pf.anim = time;
            pf.faceDirection(1);
            pf.x = mainP1X;
            pf.y = p1Y;
            pf.stepScarf(1f / 60f);
            c.save();
            c.translate(pf.x, pf.y);
            c.scale(fScale, fScale);
            c.translate(-pf.x, -pf.y);
            pf.draw(g);
            c.restore();
        }

        float pillW = wide ? 170f : 144f;
        float pillH = 34f;
        float p1PillX = wide ? Math.max(18f, Math.min(centerColLeft - pillW - 10f, p1X - pillW * 0.5f)) : 16f;
        if (!p1WeaponsOpen) {
            if (pendingMode == M_PARTY) {
                drawSkinOrDiffPill(g, p1PillX, 405f, pillW, pillH,
                        PARTY_RULE_LABELS[partyRule], 0xFFC77DFF, A_PARTY_RULE);
                drawDynamicPill(g, p1PillX, 444f, pillW, pillH, "1P \u00b7 ", skinName(profile.skinColor), profile.skinColor, A_P1_SKIN_NEXT);
            } else {
                drawDynamicPill(g, p1PillX, 405f, pillW, pillH, "1P \u00b7 ", skinName(profile.skinColor), profile.skinColor, A_P1_SKIN_NEXT);
                int hIdx = Math.max(0, Math.min(HAIR_NAMES.length - 1, profile.hairStyle));
                drawDynamicPill(g, p1PillX, 444f, pillW, pillH, "GEAR \u00b7 ", HAIR_NAMES[hIdx], 0xFF4D9BFF, A_P1_HAIR_NEXT);
            }
            drawDynamicPill(g, p1PillX, 483f, pillW, pillH, "CHARACTER \u00b7 ",
                    CharacterMotion.NAMES[CharacterMotion.valid(profile.character)], 0xFF51E5FF, A_P1_CHARACTER_NEXT);
        }

        // ---- Right Side: CPU / 2P / Boss Stickman + Right Weapon Box -------
        float rSlotX = viewW - slotX - slotW;
        boolean bossMode = pendingMode == M_BOSS;
        int rightWep = bossMode ? BOSS_WEAPONS[0] : p2WeaponChoice;

        boolean objectiveLocal = (pendingMode == M_KOOUT && kooutHumans == 2)
                || (pendingMode == M_CROWN && crownHumans == 2)
                || (pendingMode == M_BOMBTAG && bombTagHumans == 2)
                || (pendingMode == M_GUNGAME && gunGameHumans == 2);
        boolean p2Human = pendingMode == M_LOCAL || objectiveLocal
                || (pendingMode == M_PARTY && partyHumans >= 2);
        if (!p2WeaponsOpen) {
            drawWeaponSlotCard(g, rSlotX, slotY, slotW, slotH,
                    p2Human ? "2P WEAPON" : (bossMode ? "BOSS GEAR" : "CPU WEAPON"),
                    rightWep, false, A_TOGGLE_P2_WEAPONS,
                    p2Human ? 0xFF4CC35A : 0xFFFF6B8A);
        }

        float p2BaseRight = p2WeaponsOpen ? p2DrawerBounds.left - 10f : (rSlotX - 8f);
        float p2X = wide
                ? Math.max(centerColRight + 38f, Math.min(p2BaseRight - 26f, (centerColRight + p2BaseRight) * 0.48f))
                : (viewW - 124f);
        float p2Y = p1Y;
        int rightColor = bossMode ? BOSS_COLORS[0]
                : (p2Human ? localOpponentColor()
                : (profile.skinColor == CPU_COLOR ? 0xFFFF6B8A : CPU_COLOR));
        String rightTag = p2Human ? "2P" : (bossMode ? "IRONCLAD" : "CPU");

        if (!p2WeaponsOpen || wide) {
            float mainP2X = (pendingMode == M_PARTY && partyRule != 2 && wide && !p2WeaponsOpen)
                    ? Math.min(p2BaseRight - 18f, p2X + 24f) : p2X;
            if (pendingMode == M_PARTY && partyRule != 2 && wide && !p2WeaponsOpen) {
                float p4X = Math.max(centerColRight + 24f, mainP2X - 70f);
                float p4Y = p2Y - 18f;
                float s4 = fScale * 0.78f;
                drawLobbyPedestal(g, p4X, p4Y + Fighter.FEET * s4, s4, PARTY_COLOR_4,
                        partyHumans >= 4 ? "4P" : "CPU4");
                Fighter f4 = previewFoe2;
                f4.color = PARTY_COLOR_4;
                f4.hair = 5;
                f4.backGear = 4;
                f4.character = partyHumans >= 4 ? CharacterMotion.valid(profile.p2Character)
                        : cpuCharacter(Weapons.PORTAL_GUN, arenaIndex + 5);
                f4.updateCharacterPreview(1f / 60f);
                f4.accent = 0xFFFF4D6D;
                f4.weapon = Weapons.PORTAL_GUN;
                f4.reachScale = battleModifier == MOD_GIANT_GEAR ? 1.45f : 1f;
                f4.spawnT = 0f;
                f4.onGround = true;
                f4.anim = time + 2.1f;
                f4.faceDirection(-1);
                f4.x = p4X;
                f4.y = p4Y;
                f4.stepScarf(1f / 60f);
                c.save();
                c.translate(f4.x, f4.y);
                c.scale(s4, s4);
                c.translate(-f4.x, -f4.y);
                f4.draw(g);
                c.restore();
            }
            drawLobbyPedestal(g, mainP2X, p2Y + Fighter.FEET * fScale, fScale, 0xFFFF6B8A,
                    pendingMode == M_PARTY && partyHumans >= 2 ? "2P" : rightTag);
            Fighter of = previewOpponent;
            int shownOppWep = rightWep >= 0 ? rightWep : cycleWep;
            of.color = rightColor;
            of.hair = p2Human ? profile.p2HairStyle
                    : (bossMode ? BOSS_HAIRS[0] : cpuArchetypeHair(shownOppWep, arenaIndex));
            of.backGear = p2Human ? profile.p2BackGear
                    : (bossMode ? BOSS_BACK_GEAR[0] : cpuArchetypeBackGear(shownOppWep, arenaIndex));
            of.character = p2Human ? CharacterMotion.valid(profile.p2Character)
                    : (bossMode ? CharacterMotion.TRAINED : cpuCharacter(shownOppWep, arenaIndex));
            of.updateCharacterPreview(1f / 60f);
            of.accent = bossMode ? 0xFFFF6B4A
                    : (p2Human ? 0xFFFF4D6D : cpuArchetypeAccent(shownOppWep));
            of.weapon = shownOppWep;
            of.reachScale = battleModifier == MOD_GIANT_GEAR ? 1.45f : 1f;
            of.spawnT = 0f;
            of.onGround = true;
            of.anim = time + 1.3f;
            of.faceDirection(-1);
            of.x = mainP2X;
            of.y = p2Y;
            of.stepScarf(1f / 60f);
            c.save();
            c.translate(of.x, of.y);
            c.scale(fScale, fScale);
            c.translate(-of.x, -of.y);
            of.draw(g);
            c.restore();
        }

        float p2PillX = wide
                ? Math.min(viewW - 18f - pillW, Math.max(centerColRight + 10f, p2X - pillW * 0.5f))
                : (viewW - 16f - pillW);
        if (!p2WeaponsOpen) {
            if (pendingMode == M_LOCAL) {
                drawDynamicPill(g, p2PillX, 405f, pillW, pillH, "2P \u00b7 ", skinName(localOpponentColor()), localOpponentColor(), A_P2_SKIN_NEXT);
                int p2h = Math.max(0, Math.min(HAIR_NAMES.length - 1, profile.p2HairStyle));
                drawDynamicPill(g, p2PillX, 444f, pillW, pillH, "GEAR \u00b7 ", HAIR_NAMES[p2h], 0xFFFF6B8A, A_P2_HAIR_NEXT);
            } else if (pendingMode == M_KOOUT) {
                drawSkinOrDiffPill(g, p2PillX, 405f, pillW, pillH,
                        KOOUT_HUMAN_LABELS[kooutHumans], 0xFFFF3864, A_KOOUT_HUMANS);
                if (kooutHumans == 2) {
                    drawDynamicPill(g, p2PillX, 444f, pillW, pillH, "2P \u00b7 ", skinName(localOpponentColor()), localOpponentColor(), A_P2_SKIN_NEXT);
                } else {
                    int diffIdx = Math.max(0, Math.min(DIFF_NAMES.length - 1, profile.difficulty));
                    drawDynamicPill(g, p2PillX, 444f, pillW, pillH, "CPU \u00b7 ", DIFF_NAMES[diffIdx], DIFF_COLORS[diffIdx], A_DIFF);
                }
            } else if (pendingMode == M_CROWN) {
                drawSkinOrDiffPill(g, p2PillX, 405f, pillW, pillH,
                        CROWN_HUMAN_LABELS[crownHumans], 0xFFFFD166, A_CROWN_HUMANS);
                if (crownHumans == 2) {
                    drawDynamicPill(g, p2PillX, 444f, pillW, pillH, "2P \u00b7 ", skinName(localOpponentColor()), localOpponentColor(), A_P2_SKIN_NEXT);
                } else {
                    int diffIdx = Math.max(0, Math.min(DIFF_NAMES.length - 1, profile.difficulty));
                    drawDynamicPill(g, p2PillX, 444f, pillW, pillH, "CPU \u00b7 ", DIFF_NAMES[diffIdx], DIFF_COLORS[diffIdx], A_DIFF);
                }
            } else if (pendingMode == M_BOMBTAG) {
                drawSkinOrDiffPill(g, p2PillX, 405f, pillW, pillH,
                        BOMBTAG_HUMAN_LABELS[bombTagHumans], 0xFFFF6B35, A_BOMBTAG_HUMANS);
                if (bombTagHumans == 2) {
                    drawDynamicPill(g, p2PillX, 444f, pillW, pillH, "2P \u00b7 ", skinName(localOpponentColor()), localOpponentColor(), A_P2_SKIN_NEXT);
                } else {
                    int diffIdx = Math.max(0, Math.min(DIFF_NAMES.length - 1, profile.difficulty));
                    drawDynamicPill(g, p2PillX, 444f, pillW, pillH, "CPU \u00b7 ", DIFF_NAMES[diffIdx], DIFF_COLORS[diffIdx], A_DIFF);
                }
            } else if (pendingMode == M_GUNGAME) {
                drawSkinOrDiffPill(g, p2PillX, 405f, pillW, pillH,
                        GUNGAME_HUMAN_LABELS[gunGameHumans], 0xFF22D3EE, A_GUNGAME_HUMANS);
                if (gunGameHumans == 2) {
                    drawDynamicPill(g, p2PillX, 444f, pillW, pillH, "2P \u00b7 ", skinName(localOpponentColor()), localOpponentColor(), A_P2_SKIN_NEXT);
                } else {
                    int diffIdx = Math.max(0, Math.min(DIFF_NAMES.length - 1, profile.difficulty));
                    drawDynamicPill(g, p2PillX, 444f, pillW, pillH, "CPU \u00b7 ", DIFF_NAMES[diffIdx], DIFF_COLORS[diffIdx], A_DIFF);
                }
            } else if (pendingMode == M_PARTY) {
                drawSkinOrDiffPill(g, p2PillX, 405f, pillW, pillH,
                        PARTY_HUMAN_LABELS[partyHumans], 0xFFFFD166, A_PARTY_HUMANS);
                int diffIdx = Math.max(0, Math.min(DIFF_NAMES.length - 1, profile.difficulty));
                drawDynamicPill(g, p2PillX, 444f, pillW, pillH, "CPU \u00b7 ", DIFF_NAMES[diffIdx], DIFF_COLORS[diffIdx], A_DIFF);
            } else {
                int diffIdx = Math.max(0, Math.min(DIFF_NAMES.length - 1, profile.difficulty));
                drawDynamicPill(g, p2PillX, 405f, pillW, pillH, "CPU \u00b7 ", DIFF_NAMES[diffIdx], DIFF_COLORS[diffIdx], A_DIFF);
            }
            if (p2Human) {
                drawDynamicPill(g, p2PillX, 483f, pillW, pillH, "CHARACTER \u00b7 ",
                        CharacterMotion.NAMES[CharacterMotion.valid(profile.p2Character)], 0xFFFF6B8A, A_P2_CHARACTER_NEXT);
            }
        }

        // ---- Expanded Side Weapon Drawers (non-fullscreen, scrollable) -----
        if (p1WeaponsOpen) {
            drawWeaponDrawer(g, p1DrawerBounds.left, p1DrawerBounds.top, drawerW,
                    drawerBot - drawerTop, true);
        }
        if (p2WeaponsOpen) {
            drawWeaponDrawer(g, p2DrawerBounds.left, p2DrawerBounds.top, drawerW,
                    drawerBot - drawerTop, false);
        }

        g.size(10.5f);
        if (!p1WeaponsOpen && !p2WeaponsOpen) {
            g.textCenter("Tap either weapon box to expand the scrollable arsenal  \u00b7  use < > to pick your arena",
                    viewW * 0.5f, viewH - 12f, 0xAACADBF0);
        }
        c.restore();
    }

    private void addLobbyBtn(float x, float y, float w, float h, int action) {
        if (p1WeaponsOpen && rectsOverlap(x, y, w, h, p1DrawerBounds)) {
            return;
        }
        if (p2WeaponsOpen && rectsOverlap(x, y, w, h, p2DrawerBounds)) {
            return;
        }
        addBtn(x, y, w, h, action);
    }

    private static boolean rectsOverlap(float x, float y, float w, float h, RectF r) {
        return x < r.right + 1f && x + w > r.left - 1f && y < r.bottom + 1f && y + h > r.top - 1f;
    }

    private void drawLobbyChip(Painter g, float x, float y, float w, float h, CharSequence label,
                               int action, int tint, boolean active) {
        g.rrect(x, y, w, h, 9f, active ? Painter.withAlpha(tint, 85) : 0x550B1220);
        g.rrectStroke(x, y, w, h, 9f, active ? 2.2f : 1.4f,
                active ? tint : Painter.withAlpha(tint, 150));
        float sz = Math.min(12.5f, h * 0.34f);
        g.size(sz);
        float tw = g.measureText(label);
        if (tw > w - 12f) {
            g.size(Math.max(8.5f, sz * (w - 12f) / tw));
        }
        g.textCenter(label, x + w * 0.5f, y + h * 0.62f, active ? 0xFFFFE8A6 : 0xFFE6EEFF);
        addLobbyBtn(x, y, w, h, action);
    }

    private void drawArrowBtn(Painter g, float x, float y, float w, float h, int dir, int action) {
        g.rrect(x, y, w, h, 11f, 0x88121B2E);
        g.rrectStroke(x, y, w, h, 11f, 2f, 0xAA7DA4E0);
        float cx = x + w * 0.5f;
        float cy = y + h * 0.5f;
        float arm = Math.min(w, h) * 0.24f;
        g.stroke(cx + dir * arm * 0.6f, cy, cx - dir * arm * 0.5f, cy - arm, 3.4f, 0xFFFFFFFF);
        g.stroke(cx + dir * arm * 0.6f, cy, cx - dir * arm * 0.5f, cy + arm, 3.4f, 0xFFFFFFFF);
        addLobbyBtn(x, y, w, h, action);
    }

    private void drawFightCta(Painter g, float x, float y, float w, float h, CharSequence label, int action) {
        g.rrect(x, y + 3f, w, h, 14f, 0x66000000);
        g.rrect(x, y, w, h, 14f, 0xFF3CC85A);
        g.rrect(x + 4f, y + 3f, w - 8f, h * 0.42f, 10f, 0x28FFFFFF);
        g.rrectStroke(x, y, w, h, 14f, 2.4f, 0xFF9BFFAE);
        g.size(Math.min(25f, h * 0.46f));
        g.textShadowCenter(label, x + w * 0.5f, y + h * 0.65f, 0xFFFFFFFF, 2.2f);
        addLobbyBtn(x, y, w, h, action);
    }

    private void drawLobbyPedestal(Painter g, float cx, float footY, float fScale, int tint, CharSequence tag) {
        float rx = 38f * fScale;
        float ry = 8.5f * fScale;
        g.oval(cx, footY + 3f, rx * 1.25f, ry * 1.35f, Painter.withAlpha(tint, 28));
        g.oval(cx, footY + 2f, rx, ry, Painter.withAlpha(tint, 72));
        g.line.setColor(Painter.withAlpha(tint, 175));
        g.line.setStrokeWidth(2f);
        drawRect.set(cx - rx, footY + 2f - ry, cx + rx, footY + 2f + ry);
        g.c.drawOval(drawRect, g.line);
        g.reset();
        float tagY = footY - (Fighter.FEET + Fighter.HEAD + 24f) * fScale;
        g.rrect(cx - 32f, tagY - 15f, 64f, 20f, 10f, 0xAA0C1322);
        g.rrectStroke(cx - 32f, tagY - 15f, 64f, 20f, 10f, 1.3f, Painter.withAlpha(tint, 190));
        g.size(11.5f);
        g.textCenter(tag, cx, tagY - 1f, 0xFFFFFFFF);
    }

    /** Builds a prefixed lobby pill label in the reusable buffer. */
    private void drawDynamicPill(Painter g, float x, float y, float w, float h,
                                 String prefix, String value, int swatchColor, int action) {
        if (action == A_P1_CHARACTER_NEXT || action == A_P2_CHARACTER_NEXT) {
            // Two lines avoid shrinking the character name into tiny text on
            // compact screens while keeping the same full-size touch target.
            drawPillSurface(g, x, y, w, h, swatchColor);
            float center = x + 24f + (w - 44f) * 0.5f;
            fitUiText(g, "CHARACTER", 8.7f, w - 44f);
            g.textCenter("CHARACTER", center, y + h * 0.39f, 0xFFBBD3E9);
            fitUiText(g, value, 12f, w - 44f);
            g.textCenter(value, center, y + h * 0.78f, 0xFFFFFFFF);
            drawPillArrow(g, x, y, w, h);
            addLobbyBtn(x, y, w, h, action);
            return;
        }
        uiText2.clear().append(prefix).append(value);
        drawSkinOrDiffPill(g, x, y, w, h, uiText2, swatchColor, action);
    }

    private void drawPillSurface(Painter g, float x, float y, float w, float h, int col) {
        g.rrect(x, y + 2f, w, h, h * 0.5f, 0x55000000);
        g.rrect(x, y, w, h, h * 0.5f, 0xE5192A40);
        g.rrectStroke(x, y, w, h, h * 0.5f, 1.2f, Painter.withAlpha(col, 175));
        g.circle(x + 14f, y + h * 0.5f, 6f, col);
    }

    private void drawPillArrow(Painter g, float x, float y, float w, float h) {
        float ax = x + w - 12f, ay = y + h * 0.5f;
        g.stroke(ax - 2f, ay - 4f, ax + 2f, ay, 1.6f, 0xFFD5E4F2);
        g.stroke(ax + 2f, ay, ax - 2f, ay + 4f, 1.6f, 0xFFD5E4F2);
    }

    private void drawSkinOrDiffPill(Painter g, float x, float y, float w, float h,
                                    CharSequence label, int col, int action) {
        drawPillSurface(g, x, y, w, h, col);
        float maxW = Math.max(10f, w - 44f);
        float sz = fitUiText(g, label, 12f, maxW);
        g.textCenter(label, x + 24f + maxW * 0.5f, y + h * 0.5f + sz * 0.34f, 0xFFF3F7FF);
        drawPillArrow(g, x, y, w, h);
        addLobbyBtn(x, y, w, h, action);
    }

    private void drawArenaPreviewCard(Painter g, float x, float y, float w, float h,
                                      Maps.Arena a, int idx, boolean isRandom) {
        g.rrect(x, y + 4f, w, h, 14f, 0x66000000);
        g.rrect(x, y, w, h, 14f, 0xFF0E1524);
        float pad = 7f;
        float pvX = x + pad;
        float pvY = y + pad;
        float pvW = w - pad * 2f;
        float pvH = h - pad * 2f - 34f;
        g.gradient(pvX, pvY, pvW, pvH, a.skyTop, a.skyBottom);

        float bw = Math.max(1f, a.bounds.width());
        float bh = Math.max(1f, a.bounds.height());

        // Hazards in proportional stage coordinates
        for (int i = 0; i < a.hazards.size(); i++) {
            Maps.Hazard hz = a.hazards.get(i);
            RectF hr = hz.r;
            float hx = pvX + Math.max(0f, (hr.left - a.bounds.left) / bw) * pvW;
            float hw = Math.min(pvX + pvW - hx, (hr.width() / bw) * pvW);
            float hy = pvY + Math.max(0f, (hr.top - a.bounds.top) / bh) * pvH;
            float hh = Math.max(5f, Math.min(pvY + pvH - hy, (hr.height() / bh) * pvH));
            if (hw <= 1f) {
                continue;
            }
            int hCol = hz.type == Maps.HAZ_LAVA ? 0xFFFF6E2E
                    : (hz.type == Maps.HAZ_WATER ? 0xFF3498DB : 0xFFC8D0E0);
            g.rect(hx, hy, hw, hh, hCol);
        }

        // Platforms in proportional stage coordinates
        for (int i = 0; i < a.platforms.size(); i++) {
            RectF r = a.platforms.get(i).r;
            float px = pvX + Math.max(0f, (r.left - a.bounds.left) / bw) * pvW;
            float pw = Math.min(pvX + pvW - px, Math.max(8f, (r.width() / bw) * pvW));
            float py = pvY + Math.max(0f, (r.top - a.bounds.top) / bh) * pvH;
            float ph = Math.max(4f, Math.min(12f, (r.height() / bh) * pvH));
            if (py < pvY + pvH - 2f && pw > 2f) {
                g.rect(px, py, pw, Math.min(ph, pvY + pvH - py), a.ground);
                g.rect(px, py, pw, 2.5f, a.accent);
            }
        }

        // Jump pad preview markers
        for (int i = 0; i < a.pads.size(); i++) {
            Maps.JumpPad jp = a.pads.get(i);
            float jx = pvX + ((jp.x - jp.w * 0.5f - a.bounds.left) / bw) * pvW;
            float jw = Math.max(5f, (jp.w / bw) * pvW);
            float jy = pvY + Math.max(0f, (jp.y - a.bounds.top) / bh) * pvH - 2f;
            g.rect(jx, jy, jw, 3f, 0xFF51E5FF);
        }
        for (int i = 0; i < a.conveyors.size(); i++) {
            Maps.Conveyor belt = a.conveyors.get(i);
            float bx = pvX + ((belt.x - a.bounds.left) / bw) * pvW;
            float by = pvY + ((belt.y - a.bounds.top) / bh) * pvH;
            float beltW = Math.max(4f, (belt.w / bw) * pvW);
            g.rect(bx, by - 2f, beltW, 3f, 0xFFFFD166);
        }
        for (int i = 0; i < a.winds.size(); i++) {
            RectF wr = a.winds.get(i).r;
            float wx = pvX + ((wr.left - a.bounds.left) / bw) * pvW;
            float wy = pvY + ((wr.top - a.bounds.top) / bh) * pvH;
            float ww = Math.max(8f, (wr.width() / bw) * pvW);
            float wh = Math.max(8f, (wr.height() / bh) * pvH);
            g.rrect(wx, wy, ww, wh, 3f, 0x3372EFDD);
        }
        for (int i = 0; i < a.portals.size(); i++) {
            Maps.PortalPair pp = a.portals.get(i);
            float pax = pvX + ((pp.ax - a.bounds.left) / bw) * pvW;
            float pay = pvY + ((pp.ay - a.bounds.top) / bh) * pvH;
            float pbx = pvX + ((pp.bx - a.bounds.left) / bw) * pvW;
            float pby = pvY + ((pp.by - a.bounds.top) / bh) * pvH;
            g.circle(pax, pay, 3.6f, pp.color);
            g.circle(pbx, pby, 3.6f, pp.color);
        }
        for (int i = 0; i < a.bumpers.size(); i++) {
            Maps.Bumper bm = a.bumpers.get(i);
            float bmx = pvX + ((bm.x - a.bounds.left) / bw) * pvW;
            float bmy = pvY + ((bm.y - a.bounds.top) / bh) * pvH;
            g.circle(bmx, bmy, 3.6f, bm.color);
            g.circle(bmx, bmy, 1.5f, 0xFFFFFFFF);
        }
        for (int i = 0; i < a.pylons.size(); i++) {
            Maps.SkillPylon sp = a.pylons.get(i);
            float spx = pvX + ((sp.x - a.bounds.left) / bw) * pvW;
            float spy = pvY + ((sp.y - a.bounds.top) / bh) * pvH - 4f;
            g.circle(spx, spy, 3.8f, sp.color);
            g.circle(spx, spy, 1.6f, 0xFFFFFFFF);
        }
        for (int i = 0; i < a.lasers.size(); i++) {
            Maps.LaserGate lg = a.lasers.get(i);
            float lx = pvX + ((lg.x - a.bounds.left) / bw) * pvW;
            float ly1 = pvY + ((lg.y1 - a.bounds.top) / bh) * pvH;
            float ly2 = pvY + ((lg.y2 - a.bounds.top) / bh) * pvH;
            g.stroke(lx, ly1, lx, ly2, 2.2f, lg.color);
        }
        for (int i = 0; i < a.saws.size(); i++) {
            Maps.SawBlade sw = a.saws.get(i);
            float sx1 = pvX + ((sw.baseX - sw.ampX - a.bounds.left) / bw) * pvW;
            float sy1 = pvY + ((sw.baseY - sw.ampY - a.bounds.top) / bh) * pvH;
            float sx2 = pvX + ((sw.baseX + sw.ampX - a.bounds.left) / bw) * pvW;
            float sy2 = pvY + ((sw.baseY + sw.ampY - a.bounds.top) / bh) * pvH;
            float smx = pvX + ((sw.xAt(time) - a.bounds.left) / bw) * pvW;
            float smy = pvY + ((sw.yAt(time) - a.bounds.top) / bh) * pvH;
            g.stroke(sx1, sy1, sx2, sy2, 1.3f, 0x8894A3B8);
            g.circle(smx, smy, 4.2f, sw.color);
            g.circle(smx, smy, 1.8f, 0xFFFFFFFF);
        }

        // Spawn markers so player sees stage spacing at a glance
        float sAx = pvX + ((a.spawnAx - a.bounds.left) / bw) * pvW;
        float sAy = pvY + ((a.spawnAy - a.bounds.top) / bh) * pvH;
        float sBx = pvX + ((a.spawnBx - a.bounds.left) / bw) * pvW;
        float sBy = pvY + ((a.spawnBy - a.bounds.top) / bh) * pvH;
        g.circle(Math.max(pvX + 8f, Math.min(pvX + pvW - 8f, sAx)),
                Math.max(pvY + 8f, Math.min(pvY + pvH - 6f, sAy)), 4f, 0xFF4D9BFF);
        g.circle(Math.max(pvX + 8f, Math.min(pvX + pvW - 8f, sBx)),
                Math.max(pvY + 8f, Math.min(pvY + pvH - 6f, sBy)), 4f, 0xFFFF6B8A);

        if (isRandom) {
            g.circle(pvX + pvW * 0.5f, pvY + pvH * 0.5f, 22f, 0xBB101828);
            g.line.setColor(0xFFFFC46B);
            g.line.setStrokeWidth(2.2f);
            g.c.drawCircle(pvX + pvW * 0.5f, pvY + pvH * 0.5f, 22f, g.line);
            g.reset();
            g.size(24f);
            g.textCenter("?", pvX + pvW * 0.5f, pvY + pvH * 0.5f + 8f, 0xFFFFE38A);
        }

        // Bottom info banner inside map card
        String mapLabel = isRandom ? "RANDOM ARENA" : a.name;
        String hazTag = arenaHazardTag(a);
        g.size(Math.min(15.5f, w * 0.068f));
        g.textCenter(mapLabel, x + w * 0.5f, y + h - 19f, 0xFFFFFFFF);
        g.size(10f);
        uiText2.clear();
        if (isRandom) {
            uiText2.append("Mystery stage");
        } else if (idx < 0) {
            uiText2.append("CUSTOM ").append(Maps.THEME_NAMES[a.themeIdx]);
        } else {
            uiText2.append(idx + 1).append('/').append(Maps.ALL.length);
        }
        uiText2.append("  \u00b7  ").append(hazTag);
        g.textCenter(uiText2, x + w * 0.5f, y + h - 6f, 0x99FFC46B);

        g.rrectStroke(x, y, w, h, 14f, 2.2f,
                isRandom ? 0xFFFFC46B : (idx < 0 ? 0xFF5EE89A : 0x888AB4F8));
    }

    private void drawMapEditor(Painter g) {
        uiBtnCount = 0;
        g.size(viewW >= 720f ? 22f : 16f);
        g.textShadow("MAP EDITOR", 22f, 38f, 0xFFFFFFFF, 1.8f);
        if (viewW >= 830f) {
            g.size(11f);
            g.text("Tap stage canvas to place or erase", 174f, 36f, 0x99DCE6FF);
        }

        // Top toolbar buttons (right-aligned, fits 540..3840 wide cleanly)
        float ty = 14f;
        float th = 36f;
        float playW = 68f;
        float doneW = 62f;
        float clrW = 64f;
        float thmW = 92f;
        float slotW = 70f;
        float gap = 5f;
        float rx = viewW - 18f;
        btn(g, rx - playW, ty, playW, th, "PLAY!", A_PLAY_CUSTOM, 0xFF4CC35A);
        rx -= playW + gap;
        btn(g, rx - doneW, ty, doneW, th, "DONE", A_MAP_EDITOR_TOGGLE, 0xFF4D9BFF);
        rx -= doneW + gap;
        btn(g, rx - clrW, ty, clrW, th, "CLEAR", A_ED_CLEAR, 0xFFE86A58);
        rx -= clrW + gap;
        btn(g, rx - thmW, ty, thmW, th,
                Maps.THEME_NAMES[customArena.themeIdx], A_ED_THEME, 0xFFFFC46B);
        rx -= thmW + gap;
        uiText2.clear().append("SLOT ").append(profile.customMapSlot + 1);
        btn(g, rx - slotW, ty, slotW, th, uiText2, A_ED_SLOT, 0xFF38BDF8);

        // Interactive Stage Canvas (2200 x 1000 world mapped proportionally)
        boolean twoRowTools = viewW < 920f;
        float cx = 24f;
        float cy = 58f;
        float cw = viewW - 48f;
        float ch = twoRowTools ? 386f : 408f;
        editorCanvasRect.set(cx, cy, cx + cw, cy + ch);
        g.gradient(cx, cy, cw, ch, customArena.skyTop, customArena.skyBottom);

        float bw = customArena.bounds.width();
        float bh = customArena.bounds.height();
        // Subtle 200-unit blueprint grid
        for (float wx = 200f; wx < bw; wx += 200f) {
            float gx = cx + (wx / bw) * cw;
            g.stroke(gx, cy, gx, cy + ch, 1f, 0x1AFFFFFF);
        }
        for (float wy = 200f; wy < bh; wy += 200f) {
            float gy = cy + (wy / bh) * ch;
            g.stroke(cx, gy, cx + cw, gy, 1f, 0x1AFFFFFF);
        }

        // Hazards
        for (int i = 0; i < customArena.hazards.size(); i++) {
            Maps.Hazard hz = customArena.hazards.get(i);
            float hx = cx + (hz.r.left / bw) * cw;
            float hy = cy + (hz.r.top / bh) * ch;
            float hw = (hz.r.width() / bw) * cw;
            float hh = Math.max(5f, (hz.r.height() / bh) * ch);
            int hCol = hz.type == Maps.HAZ_LAVA ? 0xEEFF5E1A : 0xEEC8D2E6;
            g.rect(hx, hy, hw, hh, hCol);
        }
        // Platforms
        for (int i = 0; i < customArena.platforms.size(); i++) {
            Maps.Platform p = customArena.platforms.get(i);
            float px = cx + (p.r.left / bw) * cw;
            float py = cy + (p.r.top / bh) * ch;
            float pw = (p.r.width() / bw) * cw;
            float ph = Math.max(5f, (p.r.height() / bh) * ch);
            g.rrect(px, py, pw, ph, 4f, customArena.ground);
            g.rect(px, py, pw, 3f, p.r.height() < 40f ? 0xFF7BE8FF : customArena.accent);
        }
        // Jump Pads
        for (int i = 0; i < customArena.pads.size(); i++) {
            Maps.JumpPad jp = customArena.pads.get(i);
            float jx = cx + ((jp.x - jp.w * 0.5f) / bw) * cw;
            float jy = cy + (jp.y / bh) * ch - 4f;
            float jw = Math.max(10f, (jp.w / bw) * cw);
            g.rrect(jx, jy, jw, 6f, 3f, 0xFF51E5FF);
        }
        // Explosive Barrels
        for (int i = 0; i < customArena.barrelSpawns.size(); i++) {
            float[] bs = customArena.barrelSpawns.get(i);
            float bx = cx + (bs[0] / bw) * cw;
            float by = cy + (bs[1] / bh) * ch - 10f;
            g.rrect(bx - 6f, by - 8f, 12f, 16f, 3f, 0xFFFF5E1A);
            g.rect(bx - 6f, by - 2f, 12f, 3f, 0xFFFFD166);
        }
        // Shock Bumpers
        for (int i = 0; i < customArena.bumpers.size(); i++) {
            Maps.Bumper bm = customArena.bumpers.get(i);
            float bmx = cx + (bm.x / bw) * cw;
            float bmy = cy + (bm.y / bh) * ch;
            g.circle(bmx, bmy, 9.5f, 0xDD0F172A);
            g.circle(bmx, bmy, 7.2f, bm.color);
            g.circle(bmx, bmy, 2.8f, 0xFFFFFFFF);
        }
        // Linked Portals
        for (int i = 0; i < customArena.portals.size(); i++) {
            Maps.PortalPair pp = customArena.portals.size() > i ? customArena.portals.get(i) : null;
            if (pp == null) continue;
            float pax = cx + (pp.ax / bw) * cw;
            float pay = cy + (pp.ay / bh) * ch;
            float pbx = cx + (pp.bx / bw) * cw;
            float pby = cy + (pp.by / bh) * ch;
            g.stroke(pax, pay, pbx, pby, 1.4f, 0x5572EFDD);
            g.oval(pax, pay, 6.5f, 10f, pp.color);
            g.oval(pbx, pby, 6.5f, 10f, pp.color);
        }
        // Skill Pylons
        for (int i = 0; i < customArena.pylons.size(); i++) {
            Maps.SkillPylon sp = customArena.pylons.get(i);
            float spx = cx + (sp.x / bw) * cw;
            float spy = cy + (sp.y / bh) * ch;
            g.rrect(spx - 6f, spy - 3f, 12f, 4f, 1.5f, 0xFF1E293B);
            g.circle(spx, spy - 10f, 5.5f, sp.color);
            g.circle(spx, spy - 10f, 2.2f, 0xFFFFFFFF);
        }
        // Plasma Laser Gates
        for (int i = 0; i < customArena.lasers.size(); i++) {
            Maps.LaserGate lg = customArena.lasers.get(i);
            float lx = cx + (lg.x / bw) * cw;
            float ly1 = cy + (lg.y1 / bh) * ch;
            float ly2 = cy + (lg.y2 / bh) * ch;
            g.stroke(lx, ly1, lx, ly2, 3.2f, Painter.withAlpha(lg.color, 95));
            g.stroke(lx, ly1, lx, ly2, 1.5f, 0xFFFFFFFF);
            g.circle(lx, ly1, 3.2f, lg.color);
            g.circle(lx, ly2, 3.2f, lg.color);
        }
        // Patrolling Plasma Sawblades
        for (int i = 0; i < customArena.saws.size(); i++) {
            Maps.SawBlade sw = customArena.saws.get(i);
            float sx1 = cx + ((sw.baseX - sw.ampX) / bw) * cw;
            float sy1 = cy + ((sw.baseY - sw.ampY) / bh) * ch;
            float sx2 = cx + ((sw.baseX + sw.ampX) / bw) * cw;
            float sy2 = cy + ((sw.baseY + sw.ampY) / bh) * ch;
            float smx = cx + (sw.xAt(time) / bw) * cw;
            float smy = cy + (sw.yAt(time) / bh) * ch;
            g.stroke(sx1, sy1, sx2, sy2, 2.2f, Painter.withAlpha(sw.color, 130));
            g.circle(smx, smy, 7.0f, sw.color);
            g.circle(smx, smy, 2.8f, 0xFFFFFFFF);
        }
        // P1 & P2 spawn pins
        float sAx = cx + (customArena.spawnAx / bw) * cw;
        float sAy = cy + (customArena.spawnAy / bh) * ch;
        float sBx = cx + (customArena.spawnBx / bw) * cw;
        float sBy = cy + (customArena.spawnBy / bh) * ch;
        g.circle(sAx, sAy, 6.5f, 0xFF4D9BFF);
        g.size(9.5f);
        g.textCenter("1P", sAx, sAy - 9f, 0xFF8AB4F8);
        g.circle(sBx, sBy, 6.5f, 0xFFFF5C8A);
        g.textCenter("2P", sBx, sBy - 9f, 0xFFFF8AA8);

        g.rrectStroke(cx, cy, cw, ch, 12f, 2f, 0x888AB4F8);

        // Bottom 11-brush palette (0..9 preserve exact existing indices; 10 = LASER)
        int nTools = EDITOR_TOOL_NAMES.length;
        int toolColsPerRow = twoRowTools ? 6 : nTools;
        float bgap = twoRowTools ? 5f : 4f;
        float btnW = (cw - bgap * (toolColsPerRow - 1)) / toolColsPerRow;
        float btnH = twoRowTools ? 41f : 48f;
        float by = twoRowTools ? 450f : 476f;
        for (int i = 0; i < nTools; i++) {
            boolean active = editorTool == i;
            int col = i % toolColsPerRow;
            int row = i / toolColsPerRow;
            float bx = cx + col * (btnW + bgap);
            float tyRow = by + row * (btnH + 3f);
            drawLobbyChip(g, bx, tyRow, btnW, btnH, EDITOR_TOOL_NAMES[i],
                    A_ED_TOOL_BASE + i, EDITOR_TOOL_COLORS[i], active);
        }
    }

    private void handleEditorCanvasTap(float sx, float sy) {
        if (editorCanvasRect.width() <= 1f || editorCanvasRect.height() <= 1f) {
            return;
        }
        float u = (sx - editorCanvasRect.left) / editorCanvasRect.width();
        float v = (sy - editorCanvasRect.top) / editorCanvasRect.height();
        float wx = Math.round((u * customArena.bounds.width()) / 20f) * 20f;
        float wy = Math.round((v * customArena.bounds.height()) / 20f) * 20f;
        wx = Math.max(80f, Math.min(2120f, wx));
        wy = Math.max(160f, Math.min(920f, wy));

        boolean changed = false;
        switch (editorTool) {
            case 0: // LEDGE (one-way overhead platform, h = 26f < 40f)
                if (customArena.platforms.size() < Maps.CUSTOM_MAX_PLATFORMS) {
                    float w = 320f;
                    float x0 = Math.max(60f, Math.min(2140f - w, wx - w * 0.5f));
                    customArena.platforms.add(new Maps.Platform(x0, wy, w, 26f, 2));
                    changed = true;
                }
                break;
            case 1: // BLOCK (solid pillar/box, h = 110f >= 40f)
                if (customArena.platforms.size() < Maps.CUSTOM_MAX_PLATFORMS) {
                    float w = 180f;
                    float h = 110f;
                    float x0 = Math.max(60f, Math.min(2140f - w, wx - w * 0.5f));
                    float y0 = Math.max(140f, Math.min(820f - h, wy - h * 0.5f));
                    customArena.platforms.add(new Maps.Platform(x0, y0, w, h, 0));
                    changed = true;
                }
                break;
            case 2: // JUMP PAD
                if (customArena.pads.size() < Maps.CUSTOM_MAX_PADS) {
                    customArena.pads.add(new Maps.JumpPad(wx, wy, 100f));
                    changed = true;
                }
                break;
            case 3: // FUSION BARREL
                if (customArena.barrelSpawns.size() < Maps.CUSTOM_MAX_BARRELS) {
                    customArena.barrelSpawns.add(new float[]{wx, wy});
                    changed = true;
                }
                break;
            case 4: // LAVA POOL
                if (customArena.hazards.size() < Maps.CUSTOM_MAX_HAZARDS) {
                    float w = 260f;
                    float x0 = Math.max(40f, Math.min(2160f - w, wx - w * 0.5f));
                    float h = Math.max(24f, Math.min(990f - wy, 64f));
                    customArena.hazards.add(new Maps.Hazard(x0, wy, w, h, Maps.HAZ_LAVA));
                    changed = true;
                }
                break;
            case 5: // SPIKES
                if (customArena.hazards.size() < Maps.CUSTOM_MAX_HAZARDS) {
                    float w = 200f;
                    float x0 = Math.max(60f, Math.min(2140f - w, wx - w * 0.5f));
                    customArena.hazards.add(new Maps.Hazard(x0, wy - 20f, w, 28f, Maps.HAZ_SPIKES));
                    changed = true;
                }
                break;
            case 6: // ERASE nearest custom element (keeps base floor index 0 intact)
                changed = eraseNearestCustomElement(wx, wy);
                break;
            case 7: // SHOCK BUMPER
                if (customArena.bumpers.size() < Maps.CUSTOM_MAX_BUMPERS) {
                    float yClamped = Math.max(200f, Math.min(780f, wy));
                    customArena.bumpers.add(new Maps.Bumper(wx, yClamped, 28f, 650f, 0xFFFF2E93));
                    changed = true;
                }
                break;
            case 8: // MIRRORED WARP PORTAL PAIR
                if (customArena.portals.size() < Maps.CUSTOM_MAX_PORTALS) {
                    float yClamped = Math.max(220f, Math.min(780f, wy));
                    float mx = Math.max(120f, Math.min(2080f, customArena.bounds.width() - wx));
                    if (Math.abs(mx - wx) < 180f) {
                        mx = wx < 1100f ? wx + 520f : wx - 520f;
                    }
                    int pCol = customArena.portals.size() == 0 ? 0xFF00F5D4
                            : (customArena.portals.size() == 1 ? 0xFFFF4DA6 : 0xFFFFD166);
                    customArena.portals.add(new Maps.PortalPair(wx, yClamped, mx, yClamped, pCol));
                    changed = true;
                }
                break;
            case 9: // SKILL PYLON
                if (customArena.pylons.size() < Maps.CUSTOM_MAX_PYLONS) {
                    float yClamped = Math.max(180f, Math.min(820f, wy));
                    int kCol = customArena.pylons.size() % 2 == 0 ? 0xFFFACC15 : 0xFF38BDF8;
                    customArena.pylons.add(new Maps.SkillPylon(wx, yClamped, kCol));
                    changed = true;
                }
                break;
            case 10: // PLASMA LASER GATE
                if (customArena.lasers.size() < Maps.CUSTOM_MAX_LASERS) {
                    float yTop = Math.max(160f, Math.min(680f, wy - 110f));
                    float yBot = Math.min(820f, yTop + 210f);
                    float ph = (customArena.lasers.size() % 2) * 2.5f;
                    int lCol = customArena.lasers.size() % 2 == 0 ? 0xFFFF2E63 : 0xFF22D3EE;
                    customArena.lasers.add(new Maps.LaserGate(wx, yTop, yBot, ph, lCol));
                    changed = true;
                }
                break;
            case 11: // PATROLLING PLASMA SAWBLADE
                if (customArena.saws.size() < Maps.CUSTOM_MAX_SAWS) {
                    float yRail = Math.max(190f, Math.min(805f, wy));
                    float bCx = Math.max(330f, Math.min(1870f, wx));
                    int sCol = customArena.saws.size() % 2 == 0 ? 0xFFFF9F1C : 0xFF38BDF8;
                    customArena.saws.add(new Maps.SawBlade(bCx, yRail, 170f, 0f,
                            1.35f, (customArena.saws.size() % 2) * 1.57f, 24f, sCol));
                    changed = true;
                }
                break;
        }
        if (changed) {
            sfx(SoundFx.CLICK);
            saveCustomArenaToProfile();
        }
    }

    private boolean eraseNearestCustomElement(float wx, float wy) {
        float bestD2 = 160f * 160f;
        int kind = 0; // 1=plat, 2=pad, 3=barrel, 4=hazard
        int bestIdx = -1;
        for (int i = 1; i < customArena.platforms.size(); i++) {
            RectF r = customArena.platforms.get(i).r;
            float dx = r.centerX() - wx;
            float dy = r.centerY() - wy;
            float d2 = dx * dx + dy * dy;
            if (d2 < bestD2) {
                bestD2 = d2;
                kind = 1;
                bestIdx = i;
            }
        }
        for (int i = 0; i < customArena.pads.size(); i++) {
            Maps.JumpPad jp = customArena.pads.get(i);
            float dx = jp.x - wx;
            float dy = jp.y - wy;
            float d2 = dx * dx + dy * dy;
            if (d2 < bestD2) {
                bestD2 = d2;
                kind = 2;
                bestIdx = i;
            }
        }
        for (int i = 0; i < customArena.barrelSpawns.size(); i++) {
            float[] bs = customArena.barrelSpawns.get(i);
            float dx = bs[0] - wx;
            float dy = bs[1] - wy;
            float d2 = dx * dx + dy * dy;
            if (d2 < bestD2) {
                bestD2 = d2;
                kind = 3;
                bestIdx = i;
            }
        }
        for (int i = 0; i < customArena.hazards.size(); i++) {
            RectF r = customArena.hazards.get(i).r;
            float dx = r.centerX() - wx;
            float dy = r.centerY() - wy;
            float d2 = dx * dx + dy * dy;
            if (d2 < bestD2) {
                bestD2 = d2;
                kind = 4;
                bestIdx = i;
            }
        }
        for (int i = 0; i < customArena.bumpers.size(); i++) {
            Maps.Bumper bm = customArena.bumpers.get(i);
            float dx = bm.x - wx;
            float dy = bm.y - wy;
            float d2 = dx * dx + dy * dy;
            if (d2 < bestD2) {
                bestD2 = d2;
                kind = 5;
                bestIdx = i;
            }
        }
        for (int i = 0; i < customArena.portals.size(); i++) {
            Maps.PortalPair pp = customArena.portals.get(i);
            float d2 = Math.min((pp.ax - wx) * (pp.ax - wx) + (pp.ay - wy) * (pp.ay - wy),
                    (pp.bx - wx) * (pp.bx - wx) + (pp.by - wy) * (pp.by - wy));
            if (d2 < bestD2) {
                bestD2 = d2;
                kind = 6;
                bestIdx = i;
            }
        }
        for (int i = 0; i < customArena.pylons.size(); i++) {
            Maps.SkillPylon sp = customArena.pylons.get(i);
            float d2 = (sp.x - wx) * (sp.x - wx) + (sp.y - wy) * (sp.y - wy);
            if (d2 < bestD2) {
                bestD2 = d2;
                kind = 7;
                bestIdx = i;
            }
        }
        for (int i = 0; i < customArena.lasers.size(); i++) {
            Maps.LaserGate lg = customArena.lasers.get(i);
            float midY = (lg.y1 + lg.y2) * 0.5f;
            float d2 = (lg.x - wx) * (lg.x - wx) + (midY - wy) * (midY - wy);
            if (d2 < bestD2) {
                bestD2 = d2;
                kind = 8;
                bestIdx = i;
            }
        }
        for (int i = 0; i < customArena.saws.size(); i++) {
            Maps.SawBlade sw = customArena.saws.get(i);
            float d2 = (sw.baseX - wx) * (sw.baseX - wx) + (sw.baseY - wy) * (sw.baseY - wy);
            if (d2 < bestD2) {
                bestD2 = d2;
                kind = 9;
                bestIdx = i;
            }
        }
        if (kind == 1) {
            customArena.platforms.remove(bestIdx);
            return true;
        } else if (kind == 2) {
            customArena.pads.remove(bestIdx);
            return true;
        } else if (kind == 3) {
            customArena.barrelSpawns.remove(bestIdx);
            return true;
        } else if (kind == 4) {
            customArena.hazards.remove(bestIdx);
            return true;
        } else if (kind == 5) {
            customArena.bumpers.remove(bestIdx);
            return true;
        } else if (kind == 6) {
            customArena.portals.remove(bestIdx);
            return true;
        } else if (kind == 7) {
            customArena.pylons.remove(bestIdx);
            return true;
        } else if (kind == 8) {
            customArena.lasers.remove(bestIdx);
            return true;
        } else if (kind == 9) {
            customArena.saws.remove(bestIdx);
            return true;
        }
        return false;
    }

    private void saveCustomArenaToProfile() {
        useCustomArena = true;
        arenaRandom = false;
        profile.setActiveCustomMap(Maps.serializeCustom(customArena));
        // This field backs the one-time Architect achievement. Counting every
        // brush tap as another "saved map" made the statistic meaningless.
        profile.customMapsSaved = Math.max(1, profile.customMapsSaved);
        profile.evaluateAchievements();
        customMapSavePending = true;
        customMapSaveDelay = 1.25f;
    }

    private void flushCustomArenaSave() {
        if (!customMapSavePending) {
            return;
        }
        profile.saveAsync();
        customMapSavePending = false;
        customMapSaveDelay = 0f;
    }

    private static String arenaHazardTag(Maps.Arena a) {
        boolean lava = false, water = false, spikes = false;
        for (int i = 0; i < a.hazards.size(); i++) {
            int t = a.hazards.get(i).type;
            if (t == Maps.HAZ_LAVA) lava = true;
            else if (t == Maps.HAZ_WATER) water = true;
            else spikes = true;
        }
        if (!a.saws.isEmpty() && !a.lasers.isEmpty()) return "SAWS + LASERS";
        if (!a.saws.isEmpty() && !a.portals.isEmpty()) return "SAWS + PORTALS";
        if (!a.saws.isEmpty()) return "PLASMA SAWS";
        if (!a.lasers.isEmpty() && !a.pylons.isEmpty()) return "LASERS + PYLONS";
        if (!a.lasers.isEmpty() && !a.portals.isEmpty()) return "LASERS + PORTALS";
        if (!a.lasers.isEmpty()) return "PLASMA LASERS";
        if (!a.pylons.isEmpty() && !a.portals.isEmpty()) return "PYLONS + PORTALS";
        if (!a.pylons.isEmpty() && !a.bumpers.isEmpty()) return "PYLONS + BUMPERS";
        if (!a.pylons.isEmpty() && lava && spikes) return "LAVA + SPIKES + PYLONS";
        if (!a.pylons.isEmpty() && lava) return "LAVA + PYLONS";
        if (!a.pylons.isEmpty() && water) return "WATER + PYLONS";
        if (!a.pylons.isEmpty() && spikes) return "SPIKES + PYLONS";
        if (!a.pylons.isEmpty()) return "SKILL PYLONS";
        if (!a.portals.isEmpty() && !a.bumpers.isEmpty()) return "PORTALS + BUMPERS";
        if (!a.bumpers.isEmpty()) return "SHOCK BUMPERS";
        if (!a.portals.isEmpty() && !a.winds.isEmpty()) return "PORTALS + GALE";
        if (!a.portals.isEmpty()) return "WARP PORTALS";
        if (!a.winds.isEmpty()) return "WIND TUNNEL";
        boolean pads = !a.pads.isEmpty();
        if (lava && spikes) return pads ? "LAVA + SPIKES + PADS" : "LAVA + SPIKES";
        if (lava) return pads ? "LAVA HAZARD + PADS" : "LAVA HAZARD";
        if (water) return pads ? "WATER HAZARD + PADS" : "WATER HAZARD";
        if (spikes) return pads ? "SPIKE TRAP + PADS" : "SPIKE TRAP";
        if (!a.conveyors.isEmpty()) return pads ? "BELTS + PADS" : "CONVEYOR BELTS";
        if (pads) return "JUMP PADS";
        for (int i = 0; i < a.platforms.size(); i++) {
            if (a.platforms.get(i).isMoving()) return "MOVING LEDGES";
        }
        return a.platforms.size() > 3 ? "MULTI-LEDGE" : "PURE DUEL";
    }

    private void drawWeaponSlotCard(Painter g, float x, float y, float w, float h,
                                    CharSequence headerText, int weapon, boolean leftSide,
                                    int action, int accent) {
        g.rrect(x, y + 3f, w, h, 13f, 0x55000000);
        g.rrect(x, y, w, h, 13f, 0xCC11192B);
        g.rrectStroke(x, y, w, h, 13f, 2f, accent);

        g.size(Math.min(9.5f, w * 0.11f));
        g.textCenter(headerText, x + w * 0.5f, y + 16f, 0xAADCE6FF);

        float cy = y + h * 0.47f;
        g.circle(x + w * 0.5f, cy, Math.min(w, h) * 0.26f, 0x26FFFFFF);
        if (weapon < 0) {
            g.size(Math.min(28f, w * 0.34f));
            g.textShadowCenter("?", x + w * 0.5f, cy + 9f, 0xFFFFE38A, 2f);
        } else {
            Weapons.icon(g, weapon, x + w * 0.5f, cy, Math.min(0.95f, w / 92f),
                    Weapons.DEFS[weapon].color);
        }

        String wName = weapon < 0 ? "Random" : Weapons.name(weapon);
        float ns = Math.min(12f, w * 0.14f);
        g.size(ns);
        float nw = g.text.measureText(wName);
        if (nw > w - 10f) {
            g.size(Math.max(8f, ns * (w - 10f) / nw));
        }
        g.textCenter(wName, x + w * 0.5f, y + h - 24f, 0xFFFFFFFF);

        g.rrect(x + 6f, y + h - 19f, w - 12f, 14f, 7f, Painter.withAlpha(accent, 65));
        g.size(8.5f);
        g.textCenter(leftSide ? "WEAPONS \u25b8" : "\u25c2 WEAPONS",
                x + w * 0.5f, y + h - 9f, 0xFFFFE8A6);
        addLobbyBtn(x, y, w, h, action);
    }

    /**
     * Compact, non-fullscreen scrollable weapon drawer on the outer edge of the
     * lobby. Lists ? Random followed by all 12 weapons in ascending coin cost,
     * with Energy Blade (1500 coins) at the bottom.
     */
    private void drawWeaponDrawer(Painter g, float dx, float dy, float dw, float dh, boolean leftSide) {
        Canvas c = g.c;
        int accent = leftSide ? 0xFF4D9BFF : (pendingMode == M_LOCAL ? 0xFF4CC35A : 0xFFFF6B8A);
        boolean bossLocked = !leftSide && pendingMode == M_BOSS;

        g.rrect(dx, dy + 4f, dw, dh, 14f, 0x88000000);
        g.rrect(dx, dy, dw, dh, 14f, 0xF2101828);

        float headerH = 40f;
        float footerH = 84f;
        float listTop = dy + headerH;
        float listBot = dy + dh - footerH;
        float listH = listBot - listTop;

        if (leftSide) {
            p1ListRect.set(dx + 4f, listTop, dx + dw - 4f, listBot);
        } else {
            p2ListRect.set(dx + 4f, listTop, dx + dw - 4f, listBot);
        }

        int totalRows = Weapons.COUNT + 1; // Row 0 = ? Random, Rows 1..50 = WEAPON_PRICE_ORDER
        float rowH = 28f;
        float rowGap = 2f;
        float contentH = totalRows * (rowH + rowGap) + 4f;
        float maxScroll = Math.max(0f, contentH - listH);
        if (leftSide) {
            p1MaxScroll = maxScroll;
            p1WeaponScroll = Math.max(0f, Math.min(maxScroll, p1WeaponScroll));
        } else {
            p2MaxScroll = maxScroll;
            p2WeaponScroll = Math.max(0f, Math.min(maxScroll, p2WeaponScroll));
        }
        float scroll = leftSide ? p1WeaponScroll : p2WeaponScroll;

        // ---- Scrollable weapon rows ----------------------------------------
        c.save();
        c.clipRect(dx + 3f, listTop, dx + dw - 3f, listBot);
        float rowX = dx + 7f;
        float rowW = dw - 20f;
        for (int r = 0; r < totalRows; r++) {
            float ry = listTop + 4f + r * (rowH + rowGap) - scroll;
            if (ry + rowH < listTop + 1f || ry > listBot - 1f) {
                continue;
            }
            if (r == 0) {
                boolean activeRnd = leftSide ? p1RandomWeapon : (!bossLocked && p2WeaponChoice < 0);
                g.rrect(rowX, ry, rowW, rowH, 8f, activeRnd ? 0x33FFC46B : 0x66080D18);
                g.rrectStroke(rowX, ry, rowW, rowH, 8f, activeRnd ? 2.1f : 1.1f,
                        activeRnd ? 0xFFFFC46B : 0x33FFFFFF);
                g.circle(rowX + 20f, ry + rowH * 0.5f, 11f, 0x33FFC46B);
                g.size(15.5f);
                g.textCenter("?", rowX + 20f, ry + rowH * 0.5f + 5.4f, 0xFFFFE38A);
                g.size(11.2f);
                g.text("Random", rowX + 39f, ry + 14.2f, 0xFFFFFFFF);
                g.size(8.4f);
                g.text(bossLocked ? "Boss gauntlet fixed" : (activeRnd ? "EQUIPPED \u00b7 MYSTERY" : "Mystery weapon"),
                        rowX + 39f, ry + 26.2f, activeRnd ? 0xFFFFD166 : 0x88DCE6FF);
            } else {
                int wId = WEAPON_PRICE_ORDER[r - 1];
                Weapons.Def d = Weapons.DEFS[wId];
                boolean owned = profile.unlocked(wId);
                boolean equipped = leftSide ? (!p1RandomWeapon && profile.starter == wId)
                        : (!bossLocked && p2WeaponChoice == wId);
                boolean selected = (leftSide ? weaponCursor : p2WeaponCursor) == wId;
                boolean isLast = (r == totalRows - 1);

                g.rrect(rowX, ry, rowW, rowH, 8f,
                        equipped ? 0x334CC35A : (selected ? 0x264D9BFF : 0x66080D18));
                g.rrectStroke(rowX, ry, rowW, rowH, 8f,
                        (selected || equipped) ? 2.1f : 1.1f,
                        equipped ? 0xFF7BE88A : (selected ? 0xFFFFFFFF : (isLast ? 0x887DF9FF : 0x2EFFFFFF)));

                g.circle(rowX + 20f, ry + rowH * 0.5f, 11f, 0x22FFFFFF);
                WeaponChip(g, wId, rowX + 20f, ry + rowH * 0.5f, owned, 46f,
                        rowX + 29f, ry + 10f);

                float tx = rowX + 39f;
                float maxNameW = rowW - 47f;
                g.size(11.0f);
                float nw = g.text.measureText(d.name);
                if (nw > maxNameW) {
                    g.size(Math.max(8.5f, 11.0f * maxNameW / nw));
                }
                g.text(d.name, tx, ry + 14.2f, owned ? 0xFFFFFFFF : 0xBBBBC8DC);

                g.size(8.4f);
                if (!owned) {
                    g.circle(tx + 4.0f, ry + 23.0f, 3.2f, 0xFFFFC46B);
                    uiText2.clear().append(d.cost).append(isLast ? " \u00b7 ULTIMATE" : " coins");
                    g.text(uiText2, tx + 11.0f, ry + 26.2f, 0xFFFFC46B);
                } else if (equipped) {
                    g.text("EQUIPPED", tx, ry + 26.2f, 0xFF9BE86B);
                } else {
                    int mRank = profile.masteryRank(wId);
                    uiText2.clear().append(d.cost == 0 ? "STARTER" : "OWNED");
                    if (mRank > 0) {
                        uiText2.append(" \u00b7 ").append(Profile.masteryLabel(mRank));
                    } else if (isLast) {
                        uiText2.append(" \u00b7 ULTIMATE");
                    }
                    g.text(uiText2, tx, ry + 26.2f, mRank >= 3 ? 0xFFFFD166 : 0x889BE86B);
                }
            }

            float visTop = Math.max(listTop + 2f, ry);
            float visBot = Math.min(listBot - 2f, ry + rowH);
            if (!bossLocked && visBot - visTop >= 26f) {
                int rowAction = r == 0
                        ? (leftSide ? A_P1_WEAPON_RANDOM : A_P2_WEAPON_RANDOM)
                        : ((leftSide ? A_WEAPON_BASE : A_P2_WEAPON_BASE) + WEAPON_PRICE_ORDER[r - 1]);
                addBtn(rowX, visTop, rowW, visBot - visTop, rowAction);
            }
        }
        c.restore();

        // Scrollbar track & thumb on inner edge of the list
        if (maxScroll > 1f) {
            float sbX = dx + dw - 9f;
            g.rrect(sbX, listTop + 4f, 4f, listH - 8f, 2f, 0x33FFFFFF);
            float thumbH = Math.max(24f, (listH - 8f) * (listH / contentH));
            float thumbY = listTop + 4f + (scroll / maxScroll) * ((listH - 8f) - thumbH);
            g.rrect(sbX, thumbY, 4f, thumbH, 2f, accent);
        }

        // ---- Opaque header & footer masks (keeps software & hardware clips crisp)
        g.rrect(dx, dy, dw, headerH, 14f, 0xFF141E33);
        g.rect(dx, dy + headerH - 12f, dw, 12f, 0xFF141E33);
        g.stroke(dx + 6f, listTop, dx + dw - 6f, listTop, 1.2f, 0x33FFFFFF);

        g.size(12.2f);
        String drawerTitle = dw < 185f
                ? (leftSide ? "1P GEAR" : (bossLocked ? "BOSS" : (pendingMode == M_LOCAL ? "2P GEAR" : "CPU")))
                : (leftSide ? "1P ARSENAL" : (bossLocked ? "BOSS ARSENAL" : (pendingMode == M_LOCAL ? "2P ARSENAL" : "CPU ARSENAL")));
        g.text(drawerTitle, dx + 10f, dy + 25f, 0xFFFFFFFF);

        // Header scroll-up ▲ and close × buttons (36x36 each, non-overlapping)
        float upX = dx + dw - 79f;
        float closeX = dx + dw - 39f;
        g.rrect(upX, dy + 2f, 36f, 36f, 8f, scroll > 1f ? 0x444D9BFF : 0x22FFFFFF);
        g.rrectStroke(upX, dy + 2f, 36f, 36f, 8f, 1.3f, 0x66FFFFFF);
        g.size(12.5f);
        g.textCenter("\u25b2", upX + 18f, dy + 24.5f, scroll > 1f ? 0xFFFFFFFF : 0x66FFFFFF);
        addBtn(upX, dy + 2f, 36f, 36f, leftSide ? A_P1_SCROLL_UP : A_P2_SCROLL_UP);

        g.rrect(closeX, dy + 2f, 36f, 36f, 8f, 0x44FF6B8A);
        g.rrectStroke(closeX, dy + 2f, 36f, 36f, 8f, 1.3f, 0xAAFF6B8A);
        g.size(15.5f);
        g.textCenter("\u00d7", closeX + 18f, dy + 25.5f, 0xFFFFFFFF);
        addBtn(closeX, dy + 2f, 36f, 36f, leftSide ? A_TOGGLE_P1_WEAPONS : A_TOGGLE_P2_WEAPONS);

        // Footer cover & BUY / EQUIP / scroll-down ▼ controls
        g.rrect(dx, listBot, dw, footerH, 14f, 0xFF141E33);
        g.rect(dx, listBot, dw, 14f, 0xFF141E33);
        g.stroke(dx + 6f, listBot, dx + dw - 6f, listBot, 1.2f, 0x33FFFFFF);

        int curW = Math.max(0, Math.min(Weapons.COUNT - 1, leftSide ? weaponCursor : p2WeaponCursor));
        Weapons.Def cd = Weapons.DEFS[curW];
        boolean curOwned = profile.unlocked(curW);
        boolean curEquipped = leftSide ? (!p1RandomWeapon && profile.starter == curW)
                : (!bossLocked && p2WeaponChoice == curW);

        g.size(10.2f);
        uiText2.clear().append(cd.name).append("  \u00b7  DMG ").append(Math.round(cd.damage));
        if (cd.reach > 0f) {
            uiText2.append("  \u00b7  RCH ").append(Math.round(cd.reach));
        } else {
            uiText2.append("  \u00b7  RANGED");
        }
        float sw = g.measureText(uiText2);
        if (sw > dw - 18f) {
            g.size(Math.max(8.4f, 10.2f * (dw - 18f) / sw));
        }
        g.text(uiText2, dx + 10f, listBot + 17f, 0xCCDCE6FF);

        float actY = listBot + 24f;
        float actW = dw - 52f;
        float actH = 38f;
        if (bossLocked) {
            g.rrect(dx + 7f, actY, actW, actH, 9f, 0x22FF9F43);
            g.rrectStroke(dx + 7f, actY, actW, actH, 9f, 1.2f, 0x77FF9F43);
            g.size(dw < 185f ? 8.5f : 11f);
            g.textCenter(dw < 185f ? "BOSS GEAR" : "BOSSES WIELD SIGNATURE GEAR",
                    dx + 7f + actW * 0.5f, actY + 23f, 0xFFFFC46B);
        } else if (!curOwned) {
            boolean afford = profile.coins >= cd.cost;
            uiText2.clear().append("BUY  ").append(cd.cost);
            primaryAction(g, dx + 7f, actY, actW, actH, uiText2,
                    leftSide ? A_WEAPON_BUY : A_P2_WEAPON_BUY,
                    afford ? 0xFFFF9F43 : 0xFF5A6070);
        } else if (!curEquipped) {
            primaryAction(g, dx + 7f, actY, actW, actH, "EQUIP",
                    leftSide ? A_WEAPON_EQUIP : A_P2_WEAPON_EQUIP, 0xFF3D8BFD);
        } else {
            g.rrect(dx + 7f, actY, actW, actH, 9f, 0x224CC35A);
            g.rrectStroke(dx + 7f, actY, actW, actH, 9f, 1.3f, 0x884CC35A);
            g.size(dw < 185f ? 10.5f : 12.2f);
            g.textCenter("\u2713 EQUIPPED", dx + 7f + actW * 0.5f, actY + 23.5f, 0xFF9BE86B);
        }

        float dnX = dx + dw - 41f;
        boolean canDown = scroll < maxScroll - 1f;
        g.rrect(dnX, actY, 36f, actH, 9f, canDown ? 0x444D9BFF : 0x22FFFFFF);
        g.rrectStroke(dnX, actY, 36f, actH, 9f, 1.3f, 0x66FFFFFF);
        g.size(12.5f);
        g.textCenter("\u25bc", dnX + 18f, actY + 24f, canDown ? 0xFFFFFFFF : 0x66FFFFFF);
        addBtn(dnX, actY, 36f, actH, leftSide ? A_P1_SCROLL_DOWN : A_P2_SCROLL_DOWN);

        g.size(9f);
        g.textCenter("Drag list or tap \u25b2\u25bc to scroll", dx + dw * 0.5f, dy + dh - 8f, 0x77DCE6FF);
        g.rrectStroke(dx, dy, dw, dh, 14f, 2f, accent);
    }

    private static final int[] SKINS = {
            PLAYER_COLOR, CPU_COLOR, 0xFFF2F2F2, 0xFF2A2A32,
            0xFFFF6B8A, 0xFF4D9BFF, 0xFFD9A0FF, 0xFF51E5FF,
    };

    private static final String[] DIFF_NAMES = {
            "EASY", "NORMAL", "HARD", "INSANE", "IMPOSSIBLE"
    };
    private static final int[] DIFF_COLORS = {
            0xFF5EE89A, 0xFF7D8BFF, 0xFFFFB04A, 0xFFFF6B8A, 0xFFFF2E63
    };
    private static final int[] QUALITY_COLORS = {
            0xFF38BDF8, 0xFF4ADE80, 0xFFFBBF24, 0xFFFF6B8A
    };

    private void drawStyle(Painter g) {
        Canvas c = g.c;
        c.save();
        c.scale(scale, scale);
        header(g, "CHARACTERS & STYLE");

        boolean compact = viewW < 880f;
        float previewLaneW = compact ? 148f : 260f;
        float availW = Math.max(260f, viewW - 44f - previewLaneW - 18f);

        btn(g, 174f, 76f, 64f, 36f, "1P", A_STYLE_P1, styleTarget == 0 ? 0xFF4D9BFF : 0xFF6A748A);
        btn(g, 246f, 76f, 64f, 36f, "2P", A_STYLE_P2, styleTarget == 1 ? 0xFFFF6B8A : 0xFF6A748A);

        int activeSkin = styleTarget == 1 ? profile.p2SkinColor : profile.skinColor;
        int activeHair = styleTarget == 1 ? profile.p2HairStyle : profile.hairStyle;
        int activeBackGear = styleTarget == 1 ? profile.p2BackGear : profile.backGear;
        int activeCharacter = CharacterMotion.valid(styleTarget == 1 ? profile.p2Character : profile.character);

        float gap = 6f;
        float charW = (availW - gap * 3f) / 4f;
        float charH = compact ? 32f : 38f;
        float charTop = 132f;
        float charY = charTop + 10f;
        g.size(14f);
        g.text("CHOOSE A CHARACTER", 44f, charTop, 0xFFB7E5FF);
        for (int i = 0; i < CharacterMotion.COUNT; i++) {
            chip(g, 44f + i * (charW + gap), charY, charW, charH,
                    CharacterMotion.NAMES[i], A_CHARACTER_BASE + i,
                    activeCharacter == i ? 0xFF51E5FF : 0xFF7B8CA8);
        }
        g.size(11f);
        g.text("TAP A NAME  ·  SAME STATS", 44f, charY + charH + 13f, 0xBBDCE6FF);

        float colorTop = charY + charH + 33f;
        float swatchY = colorTop + 31f;
        g.size(14f);
        g.text("BODY COLOR", 44f, colorTop, 0xCCFFFFFF);
        int swatchPerRow = availW >= 430f ? 8 : 4;
        float swStep = Math.min(62f, availW / swatchPerRow);
        float swR = compact ? 18f : 20f;
        for (int i = 0; i < SKINS.length; i++) {
            float x = 62f + (i % swatchPerRow) * swStep;
            float y = swatchY + (i / swatchPerRow) * 48f;
            g.circle(x, y, swR, SKINS[i]);
            g.line.setColor(activeSkin == SKINS[i] ? 0xFFFFC46B : 0x33FFFFFF);
            g.line.setStrokeWidth(activeSkin == SKINS[i] ? 3.5f : 1.8f);
            g.c.drawCircle(x, y, swR + 3.5f, g.line);
            addBtn(x - 21f, y - 21f, 42f, 42f, A_COLOR_BASE + i);
            g.reset();
        }
        int swatchRows = (SKINS.length + swatchPerRow - 1) / swatchPerRow;

        float hairTop = swatchY + swatchRows * 48f;
        g.size(14f);
        g.text("HEADGEAR", 44f, hairTop, 0xCCFFFFFF);
        int hairPerRow = 5;
        float btnW = (availW - gap * (hairPerRow - 1)) / hairPerRow;
        float btnH = compact ? 32f : 38f;
        float stepY = btnH + gap;
        float firstY = hairTop + 10f;
        for (int i = 0; i < HAIR_NAMES.length; i++) {
            float x = 44f + (i % hairPerRow) * (btnW + gap);
            float y = firstY + (i / hairPerRow) * stepY;
            chip(g, x, y, btnW, btnH, HAIR_NAMES[i], A_HAIR_BASE + i,
                    activeHair == i ? 0xFFFFC46B : 0xFF8A93A8);
        }

        int hairRows = (HAIR_NAMES.length + hairPerRow - 1) / hairPerRow;
        float bgTop = firstY + hairRows * stepY + 14f;
        g.size(14f);
        g.text("WINGS & BACK GEAR", 44f, bgTop, 0xFFFFD166);
        int bgPerRow = 4;
        float bgW = (availW - gap * (bgPerRow - 1)) / bgPerRow;
        float bgH = compact ? 32f : 38f;
        float bgStepY = bgH + gap;
        float bgFirstY = bgTop + 10f;
        for (int i = 0; i < BACK_GEAR_NAMES.length; i++) {
            float x = 44f + (i % bgPerRow) * (bgW + gap);
            float y = bgFirstY + (i / bgPerRow) * bgStepY;
            chip(g, x, y, bgW, bgH, BACK_GEAR_NAMES[i], A_BACK_GEAR_BASE + i,
                    activeBackGear == i ? 0xFFFFD166 : 0xFF7B8CA8);
        }

        // Loop through idle, running and jumping so differences are visible
        // before a match. This separate fighter never touches the simulation.
        Fighter p = characterShowcase;
        p.color = activeSkin;
        p.hair = activeHair;
        p.backGear = activeBackGear;
        p.character = activeCharacter;
        p.accent = styleTarget == 1 ? 0xFFFF4D6D : 0xFF4D9BFF;
        p.weapon = styleTarget == 1 && p2WeaponChoice >= 0 ? p2WeaponChoice : profile.starter;
        p.spawnT = 0;
        p.anim = time;
        p.faceDirection(compact ? -1 : (styleTarget == 1 ? -1 : 1));
        p.x = compact ? viewW - 72f : Math.min(viewW - 135f, Math.max(660f, viewW - previewLaneW * 0.52f));
        float baseY = compact ? 344f : 318f;
        float demoT = time % 6.4f;
        boolean demoRun = demoT >= 1.3f && demoT < 3.8f;
        boolean demoJump = demoT >= 3.8f && demoT < 5.1f;
        float jumpU = demoJump ? (demoT - 3.8f) / 1.3f : 0f;
        p.vx = demoRun ? (p.facing * 230f) : (demoJump ? p.facing * 120f : 0f);
        p.vy = demoJump ? (jumpU - 0.5f) * 900f : 0f;
        p.walkPhase = time * 8f;
        p.onGround = !demoJump;
        p.landSquashT = demoT >= 5.1f && demoT < 5.3f ? 0.20f - (demoT - 5.1f) : 0f;
        p.y = baseY - (demoJump ? (float) Math.sin(jumpU * Math.PI) * 18f : 0f);
        p.updateCharacterPreview(1f / 60f);
        p.stepScarf(1f / 60f);
        float pScale = compact ? 1.55f : 2.05f;
        drawLobbyPedestal(g, p.x, baseY + Fighter.FEET * pScale, pScale * 0.85f,
                p.accent, styleTarget == 1 ? "2P" : "1P");
        g.c.save();
        g.c.translate(p.x, p.y);
        c.scale(pScale, pScale);
        g.c.translate(-p.x, -p.y);
        p.draw(g);
        g.c.restore();
        g.size(11.5f);
        uiText2.clear().append(styleTarget == 1 ? "2P \u00b7 " : "1P \u00b7 ")
                .append(CharacterMotion.NAMES[activeCharacter]);
        g.textCenter(uiText2, p.x, compact ? 436f : 426f, 0xDDFFFFFF);
        g.size(10.5f);
        g.textCenter(demoRun ? "RUN" : (demoJump ? "JUMP" : "STANCE"),
                p.x, compact ? 452f : 444f, 0xCCB7E5FF);
        c.restore();
    }

    private void drawSettings(Painter g) {
        Canvas c = g.c;
        c.save();
        c.scale(scale, scale);
        boolean wideCfg = viewW >= 800f;
        header(g, "SETTINGS", wideCfg ? viewW - 146f : 212f);

        // Compact rows retain their existing touch targets at every aspect ratio.
        g.size(10.5f);
        g.text("RULES & AUDIO", 44f, 96f, 0xFFADC7E5);
        if (!wideCfg) {
            String scope = "B: 1P COMBAT ONLY  ·  2+ HUMANS / FOOTBALL USE A";
            fitUiText(g, scope, 10f, viewW - 224f);
            g.text(scope, 205f, 96f, 0xFFB6CDE4);
        }
        float y = 100f;
        float rowH = 41f;
        float x = 44f;
        float wRow = wideCfg ? Math.min(485f, viewW * 0.54f) : Math.min(560f, viewW - 88f);
        toggleRow(g, x, y, wRow, rowH, "Gravity", profile.gravity, A_GRAVITY);
        toggleRow(g, x, y + rowH, wRow, rowH, "Instant KO on hazards", profile.instantKO, A_INSTANT);
        toggleRow(g, x, y + rowH * 2f, wRow, rowH, "Energy shield", profile.energyShield, A_SHIELD);
        // v0.4.1: the fixed-stick switch has a companion control on its own
        // row, so the standby position is chosen by the player instead of being
        // hard-coded ~92 units from the corner (which is where a thumb that
        // rests further in cannot comfortably reach, and where a case or
        // gesture bar can sit on top of the ring).
        float placeW = Math.min(150f, Math.max(118f, wRow * 0.30f));
        float fixedRowW = wRow - placeW - 8f;
        toggleRow(g, x, y + rowH * 3f, fixedRowW, rowH, "Fixed 1P joystick",
                profile.fixedStick, A_FIXED_STICK);
        btn(g, x + fixedRowW + 8f, y + rowH * 3f, placeW, rowH - 5f,
                "EDIT CONTROLS", A_STICK_PLACE, 0xFF4D9BFF);
        float volBtnW = (placeW - 6f) * 0.5f;
        float volX0 = x + fixedRowW + 8f;
        float volX1 = volX0 + volBtnW + 6f;
        String sfxRowLabel = profile.sound
                ? SFX_ROW_LABELS[audioVolumeStepIndex(profile.sfxVolume)]
                : "Sound  \u00b7  OFF";
        toggleRow(g, x, y + rowH * 4f, fixedRowW, rowH, sfxRowLabel, profile.sound, A_SOUND);
        btn(g, volX0, y + rowH * 4f, volBtnW, rowH - 5f, "VOL -", A_SFX_VOL_DOWN,
                profile.sound ? 0xFF3B5372 : 0xFF283447);
        btn(g, volX1, y + rowH * 4f, volBtnW, rowH - 5f, "VOL +", A_SFX_VOL_UP,
                (profile.sound && audioVolumeStepIndex(profile.sfxVolume) >= 4)
                        ? 0xFF283447 : 0xFF287CD0);
        String musicRowLabel = profile.music
                ? MUSIC_ROW_LABELS[audioVolumeStepIndex(profile.musicVolume)]
                : "Music  \u00b7  OFF";
        toggleRow(g, x, y + rowH * 5f, fixedRowW, rowH, musicRowLabel, profile.music, A_MUSIC);
        btn(g, volX0, y + rowH * 5f, volBtnW, rowH - 5f, "VOL -", A_MUSIC_VOL_DOWN,
                profile.music ? 0xFF3B5372 : 0xFF283447);
        btn(g, volX1, y + rowH * 5f, volBtnW, rowH - 5f, "VOL +", A_MUSIC_VOL_UP,
                (profile.music && audioVolumeStepIndex(profile.musicVolume) >= 4)
                        ? 0xFF283447 : 0xFF287CD0);
        String voiceRowLabel = profile.voice
                ? VOICE_ROW_LABELS[audioVolumeStepIndex(profile.voiceVolume)]
                : "Voice  \u00b7  OFF";
        toggleRow(g, x, y + rowH * 6f, fixedRowW, rowH, voiceRowLabel, profile.voice, A_VOICE);
        btn(g, volX0, y + rowH * 6f, volBtnW, rowH - 5f, "VOL -", A_VOICE_VOL_DOWN,
                profile.voice ? 0xFF3B5372 : 0xFF283447);
        btn(g, volX1, y + rowH * 6f, volBtnW, rowH - 5f, "VOL +", A_VOICE_VOL_UP,
                (profile.voice && audioVolumeStepIndex(profile.voiceVolume) >= 4)
                        ? 0xFF283447 : 0xFF287CD0);

        // Labelled buttons sat at fixed offsets (x+180, x+250) and ran off the
        // right edge on a narrow window. Below 420 units of row width the label
        // goes above the button instead of beside it.
        boolean stacked = wRow < 420f;
        float y2 = y + rowH * 7f + 5f;
        g.size(15);
        g.text("CPU DIFFICULTY", x + 16, y2 + 26, 0xCCFFFFFF);
        float diffY = stacked ? y2 + 36 : y2 + 2;
        float diffX = stacked ? x + 16 : x + 180;
        float diffW = stacked ? Math.min(190f, wRow - 32f) : 190f;
        int diffIdx = Math.max(0, Math.min(DIFF_NAMES.length - 1, profile.difficulty));
        btn(g, diffX, diffY, diffW, 40, DIFF_NAMES[diffIdx], A_DIFF, DIFF_COLORS[diffIdx]);

        float y3 = y2 + (stacked ? 84 : 48);
        // Compact windows use the left side of this row for GRAPHICS;
        // the reset button itself remains explicitly labelled and confirmed.
        if (wideCfg || stacked) {
            g.size(12);
            g.text(confirmReset ? "Tap again to wipe everything" : "Wipes coins, unlocks and records",
                    x + 16, y3 + (stacked ? 14 : 27), confirmReset ? 0xFFFF6B8A : 0x88FFFFFF);
        }
        float resetY = stacked ? y3 + 24 : y3 + 4;
        float resetX = stacked ? x + 16 : x + 250;
        float resetW = stacked ? Math.min(190f, wRow - 32f) : 190f;
        btn(g, resetX, resetY, resetW, 40, confirmReset ? "TAP AGAIN!" : "RESET PROGRESS",
                A_RESET, 0xFFFF6B8A);

        boolean cfgA = profile.controlConfig == Profile.CTRL_CONFIG_A;
        // Hoisted so the graphics-quality control below can use the free band
        // under the right-hand panel at every wide window size.
        float rx = x + wRow + 18f;
        float rw = wideCfg ? Math.min(500f, viewW - rx - 30f) : 0f;
        float devY = y + 232f + 14f;
        if (wideCfg) {
            g.rrect(rx, y, rw, 232f, 14f, 0x33000000);
            g.size(14.0f);
            g.text("CONTROL CONFIGURATION", rx + 14f, y + 26f, 0xFFE2E8F0);

            // Option A: Attack & Special Skills on Joystick
            float cardAY = y + 40f;
            float cardH = 84f;
            g.rrect(rx + 10f, cardAY, rw - 20f, cardH, 11f, cfgA ? 0x444D9BFF : 0x260F172A);
            g.line.setColor(cfgA ? 0xFF4D9BFF : 0x33FFFFFF);
            g.line.setStrokeWidth(cfgA ? 2.8f : 1.4f);
            drawRect.set(rx + 10f, cardAY, rx + rw - 10f, cardAY + cardH);
            g.c.drawRoundRect(drawRect, 11f, 11f, g.line);
            g.size(13.5f);
            g.text("CONFIG A \u00b7 JOYSTICK", rx + 20f, cardAY + 25f, cfgA ? 0xFFFFE38A : 0xDDE2E8F0);
            if (cfgA && rw >= 290f) {
                g.size(11.0f);
                g.textCenter("ACTIVE", rx + rw - 42f, cardAY + 24f, 0xFF4ADE80);
            }
            String cfgASummary = "All modes \u00b7 attack with the joystick";
            fitUiText(g, cfgASummary, 11.5f, rw - 40f);
            g.text(cfgASummary, rx + 20f, cardAY + 48f, 0xFFE1EBF7);
            String cfgADetail = "Hold to attack \u00b7 release gold ring for skill";
            fitUiText(g, cfgADetail, 11f, rw - 40f);
            g.text(cfgADetail, rx + 20f, cardAY + 68f, 0xFFB8CBE1);
            addBtn(rx + 10f, cardAY, rw - 20f, cardH, A_CTRL_CFG_A);

            // Option B: Attack & Special Skills ONLY on Dedicated Buttons (Default)
            float cardBY = cardAY + cardH + 12f;
            g.rrect(rx + 10f, cardBY, rw - 20f, cardH, 11f, !cfgA ? 0x444ADE80 : 0x260F172A);
            g.line.setColor(!cfgA ? 0xFF4ADE80 : 0x33FFFFFF);
            g.line.setStrokeWidth(!cfgA ? 2.8f : 1.4f);
            drawRect.set(rx + 10f, cardBY, rx + rw - 10f, cardBY + cardH);
            g.c.drawRoundRect(drawRect, 11f, 11f, g.line);
            g.size(13.5f);
            g.text("CONFIG B \u00b7 BUTTONS", rx + 20f, cardBY + 25f, !cfgA ? 0xFFFFE38A : 0xDDE2E8F0);
            if (!cfgA && rw >= 290f) {
                g.size(11.0f);
                g.textCenter("ACTIVE", rx + rw - 42f, cardBY + 24f, 0xFF4ADE80);
            }
            String cfgBSummary = "1P combat \u00b7 separate attack & skill buttons";
            fitUiText(g, cfgBSummary, 11.5f, rw - 40f);
            g.text(cfgBSummary, rx + 20f, cardBY + 48f, 0xFFE1EBF7);
            String cfgBDetail = "2+ humans and Football use Config A";
            fitUiText(g, cfgBDetail, 11f, rw - 40f);
            g.text(cfgBDetail, rx + 20f, cardBY + 68f, 0xFFB8CBE1);
            addBtn(rx + 10f, cardBY, rw - 20f, cardH, A_CTRL_CFG_B);

            // Developer Unlock Code row right below Control Configuration
            boolean allOwned = profile.ownedCount() == Weapons.COUNT;
            g.rrect(rx, devY, rw, 58f, 12f, 0x33000000);
            g.size(13.0f);
            g.text("DEV ACCESS", rx + 14f, devY + 24f, 0xFFFFD166);
            g.size(10.5f);
            uiText2.clear().append(profile.ownedCount()).append('/').append(Weapons.COUNT)
                    .append(" weapons unlocked");
            g.text(uiText2, rx + 14f, devY + 43f, allOwned ? 0xFF4ADE80 : 0x99CBD5E1);
            float codeBw = Math.min(138f, rw * 0.42f);
            btn(g, rx + rw - codeBw - 12f, devY + 10f, codeBw, 38f,
                    allOwned ? "ALL UNLOCKED" : "ENTER CODE",
                    A_DEV_CODE_TOGGLE, allOwned ? 0xFF2EA043 : 0xFFD97706);
        } else {
            // Compact square/split-screen header pills left of BACK (x = viewW - 130)
            float bxB = viewW - 138f - 84f;
            float bxA = bxB - 6f - 84f;
            btn(g, bxA, 32f, 84f, 40f, "CFG A", A_CTRL_CFG_A, cfgA ? 0xFF4D9BFF : 0xFF525E75);
            btn(g, bxB, 32f, 84f, 40f, "CFG B", A_CTRL_CFG_B, !cfgA ? 0xFF2EA043 : 0xFF525E75);
            float codeX = diffX + diffW + 8f;
            float codeW = Math.min(82f, viewW - codeX - 24f);
            if (codeW >= 54f) {
                btn(g, codeX, diffY, codeW, 40f, "CODE", A_DEV_CODE_TOGGLE, 0xFFD97706);
            }
        }

        if (wideCfg) {
            g.size(10f);
            g.text(CONFIG_B_SCOPE_NOTE, x, viewH - 47, 0x88CBD5E1);
            g.size(11);
            uiText.clear().append("Wins ").append(profile.wins)
                    .append("  \u00b7  Losses ").append(profile.losses)
                    .append("  \u00b7  Best streak ").append(profile.bestStreak)
                    .append("  \u00b7  Best wave ").append(profile.bestWave)
                    .append("  \u00b7  Boss clears ").append(profile.bossClears);
            g.text(uiText, x, viewH - 30, 0x88FFFFFF);
            g.text(versionLabel, x, viewH - 13, 0x66FFFFFF);
        } else {
            // Footer buttons take most of this row in a square window. Keep
            // the important control-scope note below them instead of drawing
            // stats underneath tappable buttons.
            g.size(9f);
            g.text(CONFIG_B_SCOPE_NOTE, x, viewH - 8f, 0x99CBD5E1);
        }

        // Bottom-right entry point for the on-device soak recorder. Placed to
        // the right of the footer text so LayoutAudit still sees clean hitboxes.
        float diagW = Math.min(168f, Math.max(120f, viewW - 240f));
        float diagX = Math.max(8f, viewW - diagW - 24f);
        btn(g, diagX, viewH - 52f, diagW, 28f,
                "DIAGNOSTICS", A_DIAG_OPEN, 0xFF334155);

        // v0.4.0 COMBAT FEEL entry point. Only added when the slot is truly
        // free so LayoutAudit never sees overlapping hitboxes at any aspect.
        float feelW = Math.min(150f, Math.max(112f, viewW - 280f));
        float feelX = diagX - feelW - 8f;
        float feelBtnY = viewH - 52f;
        boolean feelSlot = feelX > 8f && slotFree(feelX, feelBtnY, feelW, 28f);
        if (!feelSlot) {
            feelX = diagX;
            feelBtnY = viewH - 86f;
            feelSlot = slotFree(feelX, feelBtnY, feelW, 28f);
        }
        if (feelSlot) {
            btn(g, feelX, feelBtnY, feelW, 28f, "COMBAT FEEL", A_FEEL_OPEN, 0xFF7C3AED);
        }

        // Graphics quality (0.3.33). Rather than hard-code one position, try a
        // few free slots so the control survives every landscape/square window
        // the activity can be handed without overlapping another hitbox.
        int qi = Math.max(0, Math.min(Profile.QUALITY_COUNT - 1, profile.quality));
        float qx = 0f, qy = 0f, qw = 0f, qh = 0f;
        boolean qFound = false;
        for (int s = 0; s < 4 && !qFound; s++) {
            if (s == 0) {
                if (wideCfg) {
                    qx = rx + rw - 162f; qy = devY + 70f; qw = 150f; qh = 34f;
                } else if (!stacked) {
                    qx = x; qy = resetY; qw = 150f; qh = 40f;
                } else {
                    continue;
                }
            } else if (s == 1) {
                qx = diffX + diffW + 8f; qy = diffY; qw = 140f; qh = 40f;
            } else if (s == 2) {
                qx = resetX + resetW + 8f; qy = resetY; qw = 140f; qh = 40f;
            } else {
                // Last resort: the thin band between the last toggle and the
                // CPU-difficulty label. Kept clear of the footer copy.
                qx = x; qy = y2 - 4f; qw = 150f; qh = 28f;
            }
            if (qw < 100f || qx + qw > viewW - 8f || qy + qh > viewH - 8f) continue;
            if (!slotFree(qx, qy, qw, qh)) continue;
            qFound = true;
        }
        if (qFound) {
            g.rrect(qx - 6f, qy - 6f, qw + 12f, qh + 12f, 9f, 0x33000000);
            // The label explains itself so every slot needs no separate caption.
            qualityLabel.clear().append("GRAPHICS: ").append(Profile.QUALITY_NAMES[qi]);
            btn(g, qx, qy, qw, qh, qualityLabel, A_QUALITY, QUALITY_COLORS[qi]);
        }

        if (devCodeOpen) {
            drawDevCodeModal(g);
        }
        if (diagOpen) {
            drawDiagModal(g);
        }
        if (feelOpen) {
            drawFeelModal(g);
        }
        if (stickPlaceOpen) {
            drawStickPlacement(g);
        }
        c.restore();
    }

    /**
     * Full P1 control-layout editor. Every visible control uses the real match
     * renderer, density, scale and opacity, so the preview is the next match's
     * layout. Dragging writes independent offsets; BACK restores the snapshot.
     */
    private void drawStickPlacement(Painter g) {
        uiBtnCount = 0; // modal owns input exclusively while open
        g.rect(0f, 0f, viewW, viewH, 0xFF0B0F17);

        if (stickPlaceSelection == LAYOUT_STICK) {
            float edge = 26f;
            float areaL = mirroredControls() ? viewW * (1f - STICK_HOME_MAX_X) : edge + safeL;
            float areaT = Math.max(edge + safeT, viewH * STICK_HOME_MIN_Y);
            float areaR = mirroredControls() ? viewW - edge - safeR
                    : Math.max(areaL, viewW * STICK_HOME_MAX_X);
            float areaB = Math.max(areaT, viewH - edge - safeB);
            g.rrectStroke(areaL, areaT, areaR - areaL, areaB - areaT, 18f, 1.4f, 0x33A5C8FF);
            g.size(9.5f);
            g.text("JOYSTICK AREA", areaL + 10f, areaT + 16f, 0x55A5C8FF);
        }

        g.size(22f);
        g.textShadow("CONTROL LAYOUT", 24f, 42f, 0xFFFFFFFF, 1.6f);
        fitUiText(g, "Tap a control, drag to move, then resize it. SAVE keeps all changes; BACK cancels.",
                11f, viewW - 48f);
        g.text("Tap a control, drag to move, then resize it. SAVE keeps all changes; BACK cancels.",
                24f, 62f, 0xFFB8CBE1);

        // Real match renderers and real opacity: the preview is not a mock-up.
        g.alpha(Math.round(Profile.validControlOpacity(profile.controlOpacity) * 255f));
        drawStick(g, stickA, 0xFF4D9BFF, fighters[0]);
        drawActionCluster(g, atkBtnA, skillBtnA, fighters[0], 0xFF4D9BFF);
        drawPauseButton(g);
        g.reset();

        float selectedX = layoutControlX(stickPlaceSelection);
        float selectedY = layoutControlY(stickPlaceSelection);
        if (stickPlaceSelection == LAYOUT_PAUSE) {
            g.rrectStroke(pauseRect.left - 6f, pauseRect.top - 6f,
                    pauseRect.width() + 12f, pauseRect.height() + 12f,
                    12f, 2.2f, 0xFFFFD166);
        } else {
            float visualR = stickPlaceSelection == LAYOUT_ATTACK ? atkBtnA.radius
                    : (stickPlaceSelection == LAYOUT_SKILL ? skillBtnA.radius : stickA.radius);
            g.line.setColor(0xFFFFD166);
            g.line.setStrokeWidth(2.2f);
            g.c.drawCircle(selectedX, selectedY, visualR + 7f, g.line);
        }

        g.size(12f);
        uiText.clear().append("SELECTED: ").append(selectedLayoutName())
                .append("   SIZE ").append(Math.round(selectedLayoutScale() * 100f)).append('%')
                .append("   OPACITY ").append(Math.round(profile.controlOpacity * 100f)).append('%');
        fitUiText(g, uiText, 12f, viewW - 48f);
        g.text(uiText, 24f, 211f, 0xFFFFD166);
        g.size(10f);
        uiText2.clear().append("CENTRE ").append(Math.round(selectedX)).append(", ")
                .append(Math.round(selectedY)).append("   \u00b7   48 dp minimum action targets");
        fitUiText(g, uiText2, 10f, viewW - 48f);
        g.text(uiText2, 24f, 229f, 0xFF9FD0FF);

        // Compact three-row toolbar leaves the right-side Pause preview exposed.
        float tx = 24f;
        float tw = Math.min(560f, viewW - 140f);
        float gap = 6f;
        float bw = (tw - gap * 3f) * 0.25f;
        float bh = 32f;
        float y1 = 78f, y2 = 116f, y3 = 154f;
        g.rrect(tx - 6f, y1 - 5f, tw + 12f, y3 + bh - y1 + 10f, 10f, 0xCC111C2D);
        btn(g, tx, y1, bw, bh, "PHONE", A_LAYOUT_PRESET_PHONE, 0xFF4D9BFF);
        btn(g, tx + (bw + gap), y1, bw, bh, "TABLET", A_LAYOUT_PRESET_TABLET, 0xFF7C3AED);
        btn(g, tx + (bw + gap) * 2f, y1, bw, bh, "LEFT HAND", A_LAYOUT_PRESET_LEFT, 0xFF0E7490);
        btn(g, tx + (bw + gap) * 3f, y1, bw, bh,
                profile.controlMirrored ? "MIRROR: ON" : "MIRROR: OFF", A_LAYOUT_MIRROR,
                profile.controlMirrored ? 0xFF2EA043 : 0xFF525E75);

        btn(g, tx, y2, bw, bh, "SIZE -", A_LAYOUT_SIZE_DOWN, 0xFF525E75);
        btn(g, tx + (bw + gap), y2, bw, bh, "SIZE +", A_LAYOUT_SIZE_UP, 0xFF4D9BFF);
        btn(g, tx + (bw + gap) * 2f, y2, bw, bh, "OPACITY -", A_LAYOUT_OPACITY_DOWN, 0xFF525E75);
        btn(g, tx + (bw + gap) * 3f, y2, bw, bh, "OPACITY +", A_LAYOUT_OPACITY_UP, 0xFF4D9BFF);

        btn(g, tx, y3, bw, bh, "RESET", A_STICK_RESET, 0xFF8A93A8);
        btn(g, tx + (bw + gap), y3, bw, bh,
                profile.fixedStick ? "FIXED: ON" : "FIXED: OFF", A_FIXED_STICK,
                profile.fixedStick ? 0xFF2EA043 : 0xFF525E75);
        btn(g, tx + (bw + gap) * 2f, y3, bw, bh, "SAVE", A_STICK_SAVE, 0xFF2EA043);
        btn(g, tx + (bw + gap) * 3f, y3, bw, bh, "BACK", A_STICK_CLOSE, 0xFF8A93A8);
    }

    /**
     * E3: readability / accessibility controls for the combat-feel layer.
     * Owns input exclusively while open, exactly like the diagnostics modal.
     * Every toggle is cosmetic: no damage, HP, cooldown, speed or AI value.
     */
    private void drawFeelModal(Painter g) {
        uiBtnCount = 0; // modal owns input exclusively while open
        g.rect(0f, 0f, viewW, viewH, 0xCC060913);
        float mw = Math.min(440f, viewW - 36f);
        float mh = 344f;
        float mx = (viewW - mw) * 0.5f;
        float my = (viewH - mh) * 0.5f;
        g.rrect(mx, my, mw, mh, 16f, 0xF5111827);
        g.rrectStroke(mx, my, mw, mh, 16f, 2.0f, 0x66A78BFA);

        g.size(16f);
        g.textCenter("COMBAT FEEL & FOLEY", mx + mw * 0.5f, my + 30f, 0xFFC4B5FD);
        g.size(10.5f);
        g.textCenter("Visual & foley switches - never change damage, speed or difficulty.",
                mx + mw * 0.5f, my + 50f, 0xAACBD5E1);

        float rowX = mx + 20f;
        float rowW = mw - 40f;
        float rowY = my + 66f;
        float rowH = 42f;
        toggleRow(g, rowX, rowY, rowW, rowH, "REALISM  \u00b7  weight & inertia",
                profile.feelRealism, A_FEEL_REALISM);
        toggleRow(g, rowX, rowY + rowH + 6f, rowW, rowH, "READ ENEMY ATTACKS  \u00b7  tells",
                profile.feelReadAttacks, A_FEEL_READ);
        toggleRow(g, rowX, rowY + (rowH + 6f) * 2f, rowW, rowH,
                "REDUCE EFFECTS  \u00b7  less shake & flash",
                profile.feelReduceEffects, A_FEEL_REDUCE);
        toggleRow(g, rowX, rowY + (rowH + 6f) * 3f, rowW, rowH,
                "FOLEY & WHOOSH  \u00b7  swings & steps",
                profile.sfxFoley, A_FEEL_FOLEY);
        btn(g, mx + (mw - 160f) * 0.5f, my + mh - 54f, 160f, 38f,
                "CLOSE", A_FEEL_CLOSE, 0xFF334155);
        g.size(9.5f);
        g.textCenter("These switches do not change match speed or hit windows.",
                mx + mw * 0.5f, my + mh - 12f, 0x88CBD5E1);
    }

    /** Zero-allocation-friendly modal controlling the on-device soak recorder. */
    private void drawDiagModal(Painter g) {
        uiBtnCount = 0; // modal owns input exclusively while open
        g.rect(0f, 0f, viewW, viewH, 0xCC060913);

        float mw = Math.min(440f, viewW - 36f);
        float mh = 318f;
        float mx = (viewW - mw) * 0.5f;
        float my = (viewH - mh) * 0.5f;
        g.rrect(mx, my, mw, mh, 16f, 0xF5111827);
        g.rrectStroke(mx, my, mw, mh, 16f, 2.0f, 0x664ADE80);

        g.size(16f);
        g.textCenter("DEVICE DIAGNOSTICS", mx + mw * 0.5f, my + 30f, 0xFF4ADE80);
        g.size(10.5f);
        g.textCenter("Record any session, then SAVE REPORT and send the .jsonl to main.",
                mx + mw * 0.5f, my + 50f, 0xAACBD5E1);

        boolean rec = host.diagnosticsRecording();
        String path = host.diagnosticsPath();
        g.size(11f);
        g.text(rec ? "RECORDING" : "NOT RECORDING", mx + 20f, my + 76f,
                rec ? 0xFF4ADE80 : 0xFF8A93A8);
        g.size(9.5f);
        if (path == null || path.isEmpty()) {
            g.text("File: Android/data/<pkg>/files/diagnostics/", mx + 20f, my + 92f, 0x88CBD5E1);
        } else {
            uiText2.clear().append("File: ").append(path);
            g.text(uiText2, mx + 20f, my + 92f, 0x88CBD5E1);
        }

        float bw = (mw - 56f) * 0.5f;
        float bh = 40f;
        float row1 = my + 108f;
        float row2 = row1 + bh + 12f;
        btn(g, mx + 20f, row1, bw, bh, rec ? "STOP RECORDING" : "RECORD",
                A_DIAG_RECORD, rec ? 0xFFFF6B8A : 0xFF2EA043);
        btn(g, mx + 28f + bw, row1, bw, bh, "SAVE REPORT", A_DIAG_EXPORT, 0xFF4D9BFF);
        btn(g, mx + 20f, row2, bw, bh, "MARK LAG", A_DIAG_MARK, 0xFFD97706);
        btn(g, mx + 28f + bw, row2, bw, bh, "CLOSE", A_DIAG_CLOSE, 0xFF334155);

        g.size(9.5f);
        g.textCenter("Android 9: file manager -> Android/data/com.arena.duelist.debug/files/diagnostics/",
                mx + mw * 0.5f, my + mh - 46f, 0x88CBD5E1);
        g.textCenter("SAVE REPORT stops recording and opens the system file picker.",
                mx + mw * 0.5f, my + mh - 30f, 0x88CBD5E1);
        g.textCenter("Then commit the .jsonl to main and tell the agent the path.",
                mx + mw * 0.5f, my + mh - 14f, 0x88CBD5E1);
    }

    /** Zero-allocation in-game numeric keypad modal for entering the 4-digit developer unlock code. */
    private void drawDevCodeModal(Painter g) {
        uiBtnCount = 0; // modal owns input exclusively while open
        g.rect(0f, 0f, viewW, viewH, 0xCC060913);

        float mw = Math.min(368f, viewW - 40f);
        float mh = 368f;
        float mx = (viewW - mw) * 0.5f;
        float my = (viewH - mh) * 0.5f;
        g.rrect(mx, my, mw, mh, 16f, 0xF5111827);
        g.rrectStroke(mx, my, mw, mh, 16f, 2.0f, 0x66FFD166);

        g.size(16f);
        g.textCenter("DEVELOPER UNLOCK CODE", mx + mw * 0.5f, my + 30f, 0xFFFFD166);

        // 4-slot code boxes
        float boxW = 46f, boxH = 44f, boxGap = 10f;
        float boxesW = boxW * 4f + boxGap * 3f;
        float bx0 = mx + (mw - boxesW) * 0.5f;
        float by0 = my + 46f;
        for (int i = 0; i < 4; i++) {
            float bx = bx0 + i * (boxW + boxGap);
            boolean filled = i < devCodeLen || devCodeStatus == 1;
            int strokeCol = devCodeStatus == 1 ? 0xFF4ADE80
                    : (devCodeStatus == 2 ? 0xFFFF6B8A : (filled ? 0xFFFFD166 : 0x44FFFFFF));
            g.rrect(bx, by0, boxW, boxH, 9f, 0xAA0B1020);
            g.rrectStroke(bx, by0, boxW, boxH, 9f, 2.0f, strokeCol);
            if (devCodeStatus == 1) {
                g.size(21f);
                g.textCenter(DIGIT_LABELS[Profile.DEV_UNLOCK_CODE.charAt(i) - '0'],
                        bx + boxW * 0.5f, by0 + 30f, 0xFF4ADE80);
            } else if (i < devCodeLen) {
                g.size(21f);
                g.textCenter(DIGIT_LABELS[devCodeDigits[i] - '0'],
                        bx + boxW * 0.5f, by0 + 30f, 0xFFFFFFFF);
            }
        }

        g.size(11.5f);
        if (devCodeStatus == 1) {
            g.textCenter("ALL 50 WEAPONS UNLOCKED!", mx + mw * 0.5f, by0 + boxH + 20f, 0xFF4ADE80);
        } else if (devCodeStatus == 2) {
            g.textCenter("INVALID CODE \u00b7 TRY AGAIN", mx + mw * 0.5f, by0 + boxH + 20f, 0xFFFF6B8A);
        } else {
            g.textCenter("Enter 4-digit dev code to unlock all 50 weapons",
                    mx + mw * 0.5f, by0 + boxH + 20f, 0xAACBD5E1);
        }

        // 3x4 keypad grid (1..9, CLR / 0 / CLOSE)
        float padGap = 8f;
        float keyW = (mw - 44f - padGap * 2f) / 3f;
        float keyH = 44f;
        float gx0 = mx + 22f;
        float gy0 = by0 + boxH + 34f;
        for (int idx = 0; idx < 9; idx++) {
            int d = idx + 1;
            int col = idx % 3;
            int row = idx / 3;
            float kx = gx0 + col * (keyW + padGap);
            float ky = gy0 + row * (keyH + padGap);
            btn(g, kx, ky, keyW, keyH, DIGIT_LABELS[d], A_DEV_CODE_DIGIT_BASE + d, 0xFF334155);
        }
        float row4Y = gy0 + 3f * (keyH + padGap);
        btn(g, gx0, row4Y, keyW, keyH, "CLR", A_DEV_CODE_CLEAR, 0xFF64748B);
        btn(g, gx0 + keyW + padGap, row4Y, keyW, keyH, DIGIT_LABELS[0],
                A_DEV_CODE_DIGIT_BASE, 0xFF334155);
        btn(g, gx0 + 2f * (keyW + padGap), row4Y, keyW, keyH, "CLOSE",
                A_DEV_CODE_CLOSE, devCodeStatus == 1 ? 0xFF2EA043 : 0xFF8A93A8);
    }

    private void toggleRow(Painter g, float x, float y, float w, float h, CharSequence label,
                           boolean on, int action) {
        g.rrect(x, y, w, h - 5f, 9f, 0xD5162439);
        g.rrectStroke(x, y, w, h - 5f, 9f, 1f, 0x345B7E9F);
        fitUiText(g, label, 16f, w - 110f);
        g.text(label, x + 16f, y + h * 0.5f + 2f, 0xFFF0F6FF);
        float sw = 66f, sh = 30f;
        float sx = x + w - sw - 16f;
        float sy = y + (h - 5f - sh) * 0.5f;
        g.rrect(sx, sy, sw, sh, sh * 0.5f, on ? 0xFF287CD0 : 0xFF435268);
        g.size(9.5f);
        g.textCenter(on ? "ON" : "OFF", on ? sx + 18f : sx + sw - 19f,
                sy + 18.5f, 0xFFFFFFFF);
        g.circle(sx + (on ? sw - sh / 2f : sh / 2f), sy + sh / 2f, sh / 2f - 3f, 0xFFFFFFFF);
        addBtn(x, y, w, h, action);
    }

    /** A scannable, touch-free guide; each panel fits even the square layout. */
    private void drawHow(Painter g) {
        Canvas c = g.c;
        c.save();
        c.scale(scale, scale);
        header(g, "HOW TO PLAY");

        float margin = Math.max(40f, (viewW - 1040f) * 0.5f);
        float gap = 14f;
        float cardW = (viewW - 2f * margin - gap) * 0.5f;
        float right = margin + cardW + gap;
        drawGuideCard(g, margin, 96f, cardW, 146f, "01  MOVE & DEFEND", 0xFF51E5FF, GUIDE_MOVE);
        drawGuideCard(g, right, 96f, cardW, 146f, "02  CONTROL CONFIGS", 0xFFB594FF, GUIDE_CONFIG);
        drawGuideCard(g, margin, 252f, cardW, 190f, "03  ATTACK & SKILL", 0xFFFFB858, GUIDE_ATTACK);
        drawGuideCard(g, right, 252f, cardW, 190f, "04  MODES & ARENAS", 0xFF7DE993, GUIDE_MODES);

        g.rrect(margin, 454f, viewW - 2f * margin, 56f, 10f, 0xCC3A2B20);
        g.rrectStroke(margin, 454f, viewW - 2f * margin, 56f, 10f, 1.2f, 0xAAE9AC56);
        g.size(11.5f);
        g.text("PERFECT EVADE", margin + 14f, 476f, 0xFFFFD166);
        String tip = "Dodge a hit, then counter for +25% surge. Evades pass through saws and lasers.";
        fitUiText(g, tip, 12.5f, viewW - 2f * margin - 28f);
        g.text(tip, margin + 14f, 496f, 0xFFF2E7D5);
        c.restore();
    }

    private void drawGuideCard(Painter g, float x, float y, float w, float h,
                               String heading, int accent, String[] lines) {
        g.rrect(x, y + 3f, w, h, 12f, 0x55000000);
        g.rrect(x, y, w, h, 12f, 0xE817273D);
        g.rrectStroke(x, y, w, h, 12f, 1f, 0x554D7898);
        g.rrect(x + 13f, y + 14f, 4f, 16f, 2f, accent);
        fitUiText(g, heading, 13f, w - 38f);
        g.text(heading, x + 25f, y + 27f, accent);
        float lineGap = lines.length > 7 ? 16f : 17.5f;
        for (int i = 0; i < lines.length; i++) {
            fitUiText(g, lines[i], 12.5f, w - 28f);
            g.text(lines[i], x + 14f, y + 48f + i * lineGap, 0xFFE5EEF9);
        }
    }

    private void drawPause(Painter g) {
        Canvas c = g.c;
        c.save();
        c.scale(scale, scale);
        g.rect(0, 0, viewW, viewH, 0xCC06080F);
        uiBtnCount = 0;
        float pw = 340;
        float px = (viewW - pw) / 2;
        float py = 62;
        g.rrect(px, py, pw, 416, 18, 0xFF141C2C);
        g.rrectStroke(px, py, pw, 416, 18, 2, 0x33FFFFFF);
        g.size(26);
        g.textCenter("PAUSED", viewW / 2, py + 52, 0xFFFFFFFF);
        float bx = px + 30;
        float bw = pw - 60;
        btn(g, bx, py + 82, bw, 48, "RESUME", A_RESUME, 0xFF9BE86B);
        uiText.clear().append("SPEED: ").append(Profile.PACE_LABELS[Profile.validPace(profile.matchPace)]).append("  >");
        btn(g, bx, py + 138, bw, 48, uiText, A_MATCH_PACE, 0xFF38BDF8);
        btn(g, bx, py + 194, bw, 48, "RESTART", A_RESTART, 0xFF4D9BFF);
        btn(g, bx, py + 250, bw, 48, isFootball() ? "RESET PITCH" : "CHANGE ARENA", A_MAPS_FROM_PAUSE, 0xFF7D8BFF);
        btn(g, bx, py + 306, bw, 48, "QUIT TO MENU", A_QUIT, 0xFFFF6B8A);
        c.restore();
    }

    private void drawResult(Painter g) {
        Canvas c = g.c;
        c.save();
        c.scale(scale, scale);
        g.rect(0, 0, viewW, viewH, 0xB306080F);
        uiBtnCount = 0;
        float pw = Math.min(460f, viewW - 40f);
        float ph = 324f;
        float px = (viewW - pw) / 2f;
        float py = (viewH - ph) / 2f;
        g.rrect(px, py, pw, ph, 20, 0xFF141C2C);
        g.rrectStroke(px, py, pw, ph, 20, 2.5f, playerWon ? 0xFFFFC46B : 0xFF8A93A8);

        g.size(44);
        g.textShadowCenter(resultTitle, viewW / 2, py + 66, playerWon ? 0xFFFFD166 : 0xFFB8C0D0, 3);
        g.size(14.5f);
        g.textCenter(resultSub, viewW / 2, py + 100, 0xCCFFFFFF);

        if (!isFootball()) {
            uiText.clear().append("DMG ").append(Math.round(matchDamageDealt))
                    .append("  \u00b7  HITS ").append(matchHitsLanded)
                    .append("  \u00b7  MAX COMBO ").append(matchMaxCombo);
            if (matchShieldsBroken > 0) {
                uiText.append("  \u00b7  BREAKS ").append(matchShieldsBroken);
            }
            g.size(12f);
            float sw = g.measureText(uiText);
            if (sw > pw - 40f) {
                g.size(Math.max(9.5f, 12f * (pw - 40f) / sw));
            }
            g.textCenter(uiText, viewW / 2f, py + 128f, 0xAA9ED0FF);
        }

        g.size(20);
        uiText.clear().append('+').append(resultCoins).append(" coins");
        if (resultStreakBonus > 0) {
            uiText.append("  \u00b7  streak +").append(resultStreakBonus);
        }
        g.textCenter(uiText, viewW / 2, py + 162, 0xFFFFC46B);
        g.size(12);
        uiText.clear().append("Total: ").append(profile.coins);
        if (newRecordBanner) {
            uiText.append("  \u00b7  NEW RECORD!");
        }
        g.textCenter(uiText, viewW / 2, py + 183, newRecordBanner ? 0xFF9BE86B : 0x88FFFFFF);

        // Player Rank & XP progress bar
        int lvl = profile.level();
        uiText.clear().append("Lv.").append(lvl).append(' ').append(Profile.rankTitle(lvl))
                .append("  \u00b7  +").append(resultXp).append(" XP");
        if (leveledUpBanner) {
            uiText.append("  \u00b7  LEVEL UP!");
        }
        g.size(11.5f);
        g.textCenter(uiText, viewW / 2f, py + 206f,
                leveledUpBanner ? 0xFF5EE89A : 0xCC9ED0FF);
        float barW = pw - 96f;
        float barX = px + 48f;
        float barY = py + 215f;
        g.rrect(barX, barY, barW, 7f, 3.5f, 0x33FFFFFF);
        float prog = profile.levelProgress();
        if (prog > 0.01f) {
            g.rrect(barX, barY, Math.max(7f, barW * prog), 7f, 3.5f, 0xFF51E5FF);
        }

        float bw = (pw - 80) / 2;
        btn(g, px + 26, py + ph - 78, bw, 52, "REMATCH", A_REMATCH, 0xFF9BE86B);
        btn(g, px + 46 + bw, py + ph - 78, bw, 52, "MENU", A_MENU, 0xFF4D9BFF);
        c.restore();
    }

    /** True when a candidate rect does not collide with a hitbox already drawn. */
    private boolean slotFree(float x, float y, float w, float h) {
        float r = x + w, b = y + h;
        for (int i = 0; i < uiBtnCount; i++) {
            RectF o = uiBtns.get(i).r;
            if (x < o.right - 1f && o.left < r - 1f && y < o.bottom - 1f && o.top < b - 1f) {
                return false;
            }
        }
        return true;
    }

    private void addBtn(float x, float y, float w, float h, int action) {
        Btn b;
        if (uiBtnCount < uiBtns.size()) {
            b = uiBtns.get(uiBtnCount);
        } else {
            b = new Btn();
            uiBtns.add(b);
        }
        b.r.set(x, y, x + w, y + h);
        b.action = action;
        uiBtnCount++;
    }

    /**
     * Test hook: the centre of the button carrying {@code action} on the screen
     * that was last drawn, or null when this screen has no such button.
     *
     * Tests used to hard-code pixel positions, which turned every menu change
     * into a test failure that proved nothing. Tapping the real hitbox centre
     * still exercises the production path.
     */
    float[] debugBtnCenter(int action) {
        for (int i = uiBtnCount - 1; i >= 0; i--) {
            Btn b = uiBtns.get(i);
            if (b.action == action) {
                return new float[] { b.r.centerX(), b.r.centerY() };
            }
        }
        return null;
    }

    /** Test hook: select a weapon card without hunting for its hitbox. */
    void debugSelectWeapon(int i) {
        weaponCursor = Math.max(0, Math.min(Weapons.COUNT - 1, i));
    }

    /** Test hook: the weapon card the picker currently has selected. */
    int debugWeaponCursor() {
        return weaponCursor;
    }

    boolean debugP1WeaponsOpen() {
        return p1WeaponsOpen;
    }

    boolean debugP2WeaponsOpen() {
        return p2WeaponsOpen;
    }

    float debugP1WeaponScroll() {
        return p1WeaponScroll;
    }

    float debugP1DrawerWidth() {
        return p1DrawerBounds.width();
    }

    int debugArenaIndex() {
        return arenaIndex;
    }

    /** Starts a match with RANDOM ARENA armed, exactly as the lobby START does. */
    void debugStartRandomMatch(int modeIdx) {
        arenaRandom = true;
        useCustomArena = false;
        int chosen = rnd.nextInt(Maps.ALL.length);
        resetMatch(modeIdx, chosen, true);
    }

    boolean debugArenaRandom() {
        return arenaRandom;
    }

    int debugRoundNumber() {
        return roundNumber;
    }

    /** Ends the current round without simulating it, so rotation can be inspected. */
    void debugForceRoundWin(int winner) {
        if (phase == PH_FIGHT || phase == PH_INTRO) {
            roundWinsA = winner == 0 ? roundWinsA + 1 : roundWinsA;
            roundWinsB = winner == 1 ? roundWinsB + 1 : roundWinsB;
            nextRound();
        }
    }

    /** Replays the lobby REMATCH action without touching the profile/menus. */
    void debugRematch() {
        restoreDailyBountyLobby();
        if (arenaRandom) {
            int chosen = rnd.nextInt(Maps.ALL.length);
            resetMatch(mode, chosen, true);
        } else {
            resetMatch(mode, arenaIndex, true);
        }
    }

    int debugCrownCarrier() {
        return crownCarrier;
    }

    float debugCrownHold(int idx) {
        return crownHold[idx == 0 ? 0 : 1];
    }

    float debugCrownX() {
        return crownX;
    }

    float debugCrownY() {
        return crownY;
    }

    void debugPlaceCrown(float x, float y) {
        crownCarrier = -1;
        crownStealCd = 0f;
        crownX = x;
        crownY = y;
        crownVx = 0f;
        crownVy = 0f;
    }

    int debugP2WeaponChoice() {
        return p2WeaponChoice;
    }

    float debugMatchDamageDealt() {
        return matchDamageDealt;
    }

    float debugMatchDamageTaken() {
        return matchDamageTaken;
    }

    int debugMatchHitsLanded() {
        return matchHitsLanded;
    }

    int debugMatchMaxCombo() {
        return matchMaxCombo;
    }

    int debugP1Combo() {
        return p1Combo;
    }

    float debugStickABaseX() {
        return stickA.baseX;
    }

    float debugStickABaseY() {
        return stickA.baseY;
    }

    float debugAtkBtnX(int idx) {
        return idx == 0 ? atkBtnA.baseX : atkBtnB.baseX;
    }

    float debugAtkBtnY(int idx) {
        return idx == 0 ? atkBtnA.baseY : atkBtnB.baseY;
    }

    float debugSkillBtnX(int idx) {
        return idx == 0 ? skillBtnA.baseX : skillBtnB.baseX;
    }

    float debugSkillBtnY(int idx) {
        return idx == 0 ? skillBtnA.baseY : skillBtnB.baseY;
    }

    boolean debugActionBtnsEnabled(int idx) {
        return idx == 0 ? atkBtnA.enabled : atkBtnB.enabled;
    }

    /** Test hook: the internal render scale currently in effect (1 = native). */
    float debugRenderScale() {
        return effectiveRenderScale();
    }

    boolean debugConfigBActive() {
        return configBActive();
    }

    boolean debugBurstReady(int idx) {
        return idx >= 0 && idx < fighters.length && fighters[idx].burstReady;
    }

    int debugLastHitBy(int idx) {
        return idx >= 0 && idx < fighters.length ? fighters[idx].lastHitBy : -2;
    }

    void debugSetLastHitBy(int idx, int by, float seconds) {
        if (idx >= 0 && idx < fighters.length) {
            fighters[idx].lastHitBy = by;
            fighters[idx].lastHitT = seconds;
        }
    }

    boolean debugIsDevCodeOpen() {
        return devCodeOpen;
    }

    boolean debugIsDiagOpen() {
        return diagOpen;
    }

    /** Test hook: is the joystick placement editor open? */
    boolean debugStickPlaceOpen() {
        return stickPlaceOpen;
    }

    /** Test hook: default (unplaced) P1 joystick home for the current layout. */
    float debugStickDefaultHomeX() {
        return stickDefaultHomeX();
    }

    float debugStickDefaultHomeY() {
        return stickDefaultHomeY();
    }

    /** Drops every held pointer and every queued gameplay action. */
    private void releaseControls() {
        clearCostPress();
        stickPlacePointer = -1;
        drawerDragPointer = -1;
        drawerDragSide = -1;
        drawerDragging = false;
        stickA.release();
        stickA.pendingFlickEvadeDir = 0;
        stickB.release();
        stickB.pendingFlickEvadeDir = 0;
        stickC.release();
        stickC.pendingFlickEvadeDir = 0;
        stickD.release();
        stickD.pendingFlickEvadeDir = 0;
        atkBtnA.release();
        skillBtnA.release();
        atkBtnB.release();
        skillBtnB.release();
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            f.moveX = 0f;
            f.clearQueuedJump();
            f.attackQueued = false;
            f.shieldHeld = false;
            f.queuedSkillT = 0f;
        }
    }

    /**
     * Opens the Supreme Duelist-style matchup lobby for a mode.
     */
    private void openLoadout(int m) {
        pendingMode = m;
        if (m == M_KOOUT && !useCustomArena && !arenaRandom) {
            arenaIndex = 15; // Sumo Shrine showcase stage
        } else if (m == M_CROWN && !useCustomArena && !arenaRandom) {
            arenaIndex = 16; // Warp Citadel showcase stage
        } else if (m == M_BOMBTAG && !useCustomArena && !arenaRandom) {
            arenaIndex = 20; // Gravity Core showcase stage
        } else if (m == M_GUNGAME && !useCustomArena && !arenaRandom) {
            arenaIndex = 28; // Laser Vault showcase stage
        }
        weaponCursor = profile.starter;
        p2WeaponCursor = p2WeaponChoice >= 0 ? p2WeaponChoice : Weapons.FIST;
        p1WeaponsOpen = false;
        p2WeaponsOpen = false;
        p1WeaponScroll = 0f;
        p2WeaponScroll = 0f;
        mapsFromLoadout = false;
        screen = S_LOADOUT;
    }

    // Audio-only pitch micro-variation state; never touches authoritative Game.rnd.
    private int sfxJitterState = 0x5A17E3D1;

    private float nextAudioPitchJitter(float span) {
        int s = sfxJitterState;
        s ^= (s << 13);
        s ^= (s >>> 17);
        s ^= (s << 5);
        sfxJitterState = s == 0 ? 0x5A17E3D1 : s;
        float u = ((s >>> 8) & 0xFFFF) / 65535f;
        return 1f + (u * 2f - 1f) * span;
    }

    private static int audioVolumeStepIndex(float vol) {
        int idx = Math.round(Profile.validAudioVolume(vol) * 5f) - 1;
        return Math.max(0, Math.min(4, idx));
    }

    private float worldPan(float worldX) {
        if (screen != S_PLAY || Float.isNaN(worldX)) {
            return 0f;
        }
        float centerWorldX;
        float halfVis;
        if (cameraReady && viewW > 1f) {
            float visW = viewW / Math.max(0.25f, zoom);
            centerWorldX = camX + visW * 0.5f;
            halfVis = Math.max(240f, visW * 0.52f);
        } else if (isFootball()) {
            centerWorldX = Football.WIDTH * 0.5f;
            halfVis = Football.WIDTH * 0.48f;
        } else {
            centerWorldX = arena.bounds.centerX();
            halfVis = Math.max(260f, arena.bounds.width() * 0.45f);
        }
        float p = (worldX - centerWorldX) / halfVis;
        return Math.max(-0.82f, Math.min(0.82f, p));
    }

    private void announce(String text) {
        if (profile.voice) {
            float v = Profile.validAudioVolume(profile.voiceVolume);
            if (v >= 0.999f) {
                host.announce(text);
            } else {
                host.announce(text, 1f, v);
            }
        }
    }

    private void vibrate(int ms) {
        int adjusted = feel.reduceEffects ? ms / 3 : ms;
        if (adjusted > 0) host.vibrate(adjusted);
    }

    private void syncMusicState(boolean force) {
        int mMode;
        float intensity = 0.35f;
        if (screen == S_PLAY && !paused) {
            if (phase == PH_MATCH_END) {
                mMode = MusicEngine.MODE_RESULT;
            } else {
                mMode = MusicEngine.MODE_COMBAT;
                float heatNorm = Math.max(0f, Math.min(1f, feel.heat / 100f));
                float hpClutch = (fighters[0] != null && fighters[0].maxHealth > 0f)
                        ? Math.max(0f, 1f - fighters[0].health / (fighters[0].maxHealth * 0.45f))
                        : 0f;
                float modeBoost = mode == M_BOSS ? 0.25f
                        : (mode == M_SURVIVAL ? Math.min(0.25f, (wave - 1) * 0.05f) : 0f);
                intensity = Math.max(0.28f, Math.min(1f,
                        0.30f + heatNorm * 0.50f + hpClutch * 0.22f + modeBoost));
            }
        } else if (screen == S_RESULT) {
            mMode = MusicEngine.MODE_RESULT;
        } else {
            mMode = MusicEngine.MODE_MENU;
        }
        boolean enabled = profile.music;
        float vol = Profile.validAudioVolume(profile.musicVolume);
        if (force || mMode != lastMusicMode || enabled != lastMusicEnabled
                || Math.abs(vol - lastMusicVol) > 0.01f
                || Math.abs(intensity - lastMusicIntensity) > 0.05f) {
            lastMusicMode = mMode;
            lastMusicEnabled = enabled;
            lastMusicVol = vol;
            lastMusicIntensity = intensity;
            host.syncMusic(mMode, enabled, vol, intensity);
        }
    }

    private static float sfxRetriggerMinGap(int id) {
        switch (id) {
            case SoundFx.HAZARD:
                return 0.24f;
            case SoundFx.STEP:
            case SoundFx.THROW:
            case SoundFx.PLASMA_WHOOSH:
                return 0.065f;
            case SoundFx.EXPLODE:
            case SoundFx.KO:
            case SoundFx.ZAP:
            case SoundFx.FLAME:
                return 0.048f;
            default:
                return 0.028f;
        }
    }

    private void sfx(int id) {
        if (profile.sound) {
            float v = Profile.validAudioVolume(profile.sfxVolume);
            if (id == SoundFx.KO || id == SoundFx.EXPLODE) {
                host.duckMusic(0.45f, 0.55f);
            }
            if (v >= 0.999f) {
                host.sfx(id);
            } else {
                host.sfx(id, v, 1f, 0f);
            }
        }
    }

    private void sfxAt(int id, float worldX, float baseVol, float baseRate) {
        if (!profile.sound) {
            return;
        }
        if (id >= 0 && id < SoundFx.COUNT) {
            if (sfxIdGateT[id] > 0f) {
                return;
            }
            sfxIdGateT[id] = sfxRetriggerMinGap(id);
        }
        if (id == SoundFx.KO || id == SoundFx.EXPLODE) {
            host.duckMusic(0.42f, 0.45f);
        }
        float v = Math.max(0f, Math.min(1f,
                baseVol * Profile.validAudioVolume(profile.sfxVolume)));
        float r = baseRate * nextAudioPitchJitter(0.036f);
        host.sfx(id, v, r, worldPan(worldX));
    }

    private void sfxFoleyAt(int id, float worldX, float baseVol, float baseRate) {
        if (profile.sound && profile.sfxFoley) {
            sfxAt(id, worldX, baseVol, baseRate);
        }
    }

    /**
     * Graded, material-derived sound with a per-class rate limit.
     *
     * The three classes are triggered by unrelated events: a swing whoosh
     * (whooshes already have their own 0.42 s per-fighter cooldown in
     * CombatFeel.pollWhoosh), a hit confirm (which can arrive on the same
     * frame as the whoosh that caused it) and a one-off cue. Sharing one
     * window meant the whoosh always won that frame and the hit confirm was
     * dropped.
     */
    private void sfxPitched(int cls, int id, float volume, float rate) {
        sfxPitchedAt(cls, id, volume, rate, Float.NaN);
    }

    private void sfxPitchedAt(int cls, int id, float volume, float rate, float worldX) {
        if (!profile.sound || sfxGateT[cls] > 0f) {
            return;
        }
        if (cls == SFX_WHOOSH && !profile.sfxFoley) {
            return;
        }
        sfxGateT[cls] = cls == SFX_IMPACT ? 0.045f : 0.055f;
        float v = Math.max(0f, Math.min(1f,
                volume * Profile.validAudioVolume(profile.sfxVolume)));
        if (Float.isNaN(worldX)) {
            host.sfx(id, v, rate);
        } else {
            host.sfx(id, v, rate, worldPan(worldX));
        }
    }

    /** Hit confirm; its own window keeps trades between two fighters audible. */
    private void sfxImpact(int id, float volume, float rate) {
        sfxPitched(SFX_IMPACT, id, volume, rate);
    }

    /** Weapon whoosh from real tip speed; already cooldown-limited per fighter. */
    private void sfxWhoosh(int id, float volume, float rate) {
        sfxPitched(SFX_WHOOSH, id, volume, rate);
    }

    /** One-off cue: combo break, threat warning, graze, UI confirm. */
    private void sfxCue(int id, float volume, float rate) {
        sfxPitched(SFX_CUE, id, volume, rate);
    }

    // ------------------------------------------------------------ test hooks

    void debugStartMatch(int m, int map) {
        useCustomArena = false;
        arenaRandom = false;
        pendingMode = m;
        resetMatch(m, map, true);
    }

    void debugStartCustomMatch(int m) {
        useCustomArena = true;
        arenaRandom = false;
        pendingMode = m;
        resetMatch(m, 0, true);
    }

    Maps.Arena debugCustomArena() {
        return customArena;
    }

    Maps.Arena debugActiveArena() {
        return arena;
    }

    boolean debugIsMapEditorOpen() {
        return mapEditorOpen;
    }

    Fighter[] debugFighters() {
        return fighters;
    }

    int debugActiveFighterCount() {
        return activeFighterCount;
    }

    void debugConfigureParty(int rule, int humans) {
        partyRule = Math.max(0, Math.min(2, rule));
        int maxH = partyRule == 2 ? 3 : 4;
        partyHumans = Math.max(1, Math.min(maxH, humans));
    }

    void debugConfigureKoout(int humans) {
        kooutHumans = humans >= 2 ? 2 : 1;
    }

    /** Sets the local-player count for the four objective modes before debugStartMatch. */
    void debugConfigureObjectiveHumans(int objectiveMode, int humans) {
        int h = humans >= 2 ? 2 : 1;
        switch (objectiveMode) {
            case M_KOOUT: kooutHumans = h; break;
            case M_CROWN: crownHumans = h; break;
            case M_BOMBTAG: bombTagHumans = h; break;
            case M_GUNGAME: gunGameHumans = h; break;
            default: break;
        }
    }

    int debugKooutHumans() {
        return kooutHumans;
    }

    int debugPartyCrown(int idx) {
        return idx >= 0 && idx < 4 ? partyCrowns[idx] : 0;
    }

    boolean debugIsTrophiesOpen() {
        return trophiesOpen;
    }

    int debugUiBtnCount() {
        return uiBtnCount;
    }

    RectF debugUiBtnPixelRect(int i) {
        RectF r = uiBtns.get(i).r;
        return new RectF(r.left * scale, r.top * scale, r.right * scale, r.bottom * scale);
    }

    Fighter debugFighter(int i) {
        return fighters[i];
    }

    int debugScreen() {
        return screen;
    }

    int debugPhase() {
        return phase;
    }

    void debugStartFight() {
        phase = PH_FIGHT;
        phaseT = 30f;
        countAnnounced = true;
    }

    boolean debugDown(int i) {
        return fighters[i].down;
    }

    float debugPoise(int i) {
        return fighters[i].poise;
    }

    /** Fighters whose physics body is in charge (knocked down or dead). */
    int debugRagdollCount() {
        int n = 0;
        for (int i = 0; i < 2; i++) {
            if (fighters[i].ragdolled()) {
                n++;
            }
        }
        return n;
    }

    float debugLimp(int i) {
        return fighters[i].limp;
    }

    float debugPoseError(int i) {
        return fighters[i].poseError();
    }

    boolean debugUseAbility(int i, float dx, float dy) {
        return useAbility(fighters[i], dx, dy);
    }

    void debugSeed(long seed) {
        rnd.setSeed(seed);
        cpu.seed(seed);
        cpu2.seed(seed + 17L);
        cpu3.seed(seed + 37L);
    }

    void debugSetMatchClock(float seconds) { matchClock = seconds; }

    void debugSetRoundClock(float seconds) { roundClock = seconds; }

    float debugMatchClock() { return matchClock; }

    boolean debugDrawn() { return drawn; }

    float[] debugCamera() { return new float[] { camX, camY, zoom }; }

    void debugStepRagdolls(float dt) { updateRagdolls(dt); }

    Football debugFootball() { return football; }

    boolean debugPaused() { return paused; }

    void debugAddShot(Projectile shot) { shots.add(shot); }

    void debugUpdateShots(float dt) { updateShots(dt); }

    void debugSetArena(Maps.Arena value) { arena = value; }

    int debugShotCount() {
        return shots.size();
    }

    Projectile debugShot(int index) {
        return shots.get(index);
    }

    int debugBattleModifier() {
        return battleModifier;
    }

    void debugSetBattleModifier(int mod) {
        battleModifier = Math.max(0, Math.min(MODIFIER_COUNT - 1, mod));
        applyBattleModifiers();
    }

    /** Places a resting weapon drop, exactly as a real one would sit on a floor. */
    void debugAddPickup(int weapon, float x, float y) {
        Pickup pk = new Pickup();
        pk.weapon = weapon;
        pk.x = x;
        pk.y = y;
        pk.onGround = true;
        pickups.add(pk);
    }

    int debugPickupCount() {
        return pickups.size();
    }

    int debugPickupWeapon(int index) {
        return pickups.get(index).weapon;
    }

    void debugSetRoundWins(int a, int b) {
        roundWinsA = a;
        roundWinsB = b;
    }

    int debugRoundWinsA() {
        return roundWinsA;
    }

    int debugRoundWinsB() {
        return roundWinsB;
    }

    int debugWave() {
        return wave;
    }

    int debugBossesDefeated() {
        return bossesDefeated;
    }

    int debugBossIndex() {
        return bossIndex;
    }

    void debugSuppressPickups() {
        spawnTimer = Float.MAX_VALUE;
        orbSpawnTimer = Float.MAX_VALUE;
        for (int i = 0; i < barrels.length; i++) {
            barrels[i].active = false;
        }
        for (int i = 0; i < powerOrbs.length; i++) {
            powerOrbs[i].active = false;
        }
    }

    int debugActiveBarrels() {
        int c = 0;
        for (int i = 0; i < barrels.length; i++) {
            if (barrels[i].active) c++;
        }
        return c;
    }

    void debugSpawnBarrel(int index, float x, float y, float hp) {
        Barrel b = barrels[Math.max(0, Math.min(barrels.length - 1, index))];
        b.active = true;
        b.x = x;
        b.y = y;
        b.vx = b.vy = 0f;
        b.hp = hp;
        b.flashT = b.portalCd = 0f;
        for (int f = 0; f < 4; f++) {
            b.normalHitSerial[f] = 0;
            b.whipHitSerial[f] = 0;
        }
    }

    float debugBarrelHealth(int index) {
        return barrels[Math.max(0, Math.min(barrels.length - 1, index))].hp;
    }

    void debugCheckBarrelMelee(Fighter fighter) {
        checkBarrelMelee(fighter);
    }

    void debugUpdateStageInteractives(float dt) {
        updateStageInteractives(dt);
    }

    void debugSpawnPowerOrb(int kind, float x, float y) {
        PowerOrb orb = powerOrbs[0];
        orb.active = true;
        orb.kind = kind;
        orb.x = x;
        orb.y = y;
        orb.vy = 0f;
        orb.t = 0f;
        // Immediate heal fallback so headless probe sees HP restore even if next tick is not PH_FIGHT
        for (int i = 0; i < activeFighterCount; i++) {
            Fighter f = fighters[i];
            if (f.dead) continue;
            if (Math.abs(f.x - orb.x) < 34f && Math.abs((f.y - 4f) - orb.y) < 48f) {
                if (orb.kind == 0) {
                    f.health = Math.min(f.maxHealth, f.health + 26f);
                } else {
                    f.abilityT = 0f;
                    f.shield = f.maxShield;
                    f.shieldBroken = false;
                }
                orb.active = false;
                break;
            }
        }
    }

    void debugConfigureBombTag(int humans) {
        bombTagHumans = humans == 2 ? 2 : 1;
    }

    int debugBombTagCarrier() {
        return bombTagCarrier;
    }

    float debugBombTagFuse() {
        return bombTagFuse;
    }

    void debugSetBombTagState(int carrier, float fuse) {
        bombTagCarrier = Math.max(0, Math.min(1, carrier));
        bombTagFuse = Math.max(0f, fuse);
        bombTagPassCd = 0f;
        fighters[0].bombTagHaste = (mode == M_BOMBTAG && bombTagCarrier == 0);
        fighters[1].bombTagHaste = (mode == M_BOMBTAG && bombTagCarrier == 1);
    }

    int debugGunGameTier(int idx) {
        return idx >= 0 && idx < 2 ? gunGameTier[idx] : 0;
    }

    void debugSetGunGameTier(int idx, int tier) {
        if (idx >= 0 && idx < 2) {
            gunGameTier[idx] = Math.max(0, Math.min(GUNGAME_TIERS - 1, tier));
            if (mode == M_GUNGAME) {
                applyGunGameTier(fighters[idx], gunGameTier[idx]);
                applyBattleModifiers();
            }
        }
    }

    // --------------------------------------------------------------- helpers

    /** Reused by the projectile drawing; callers draw it immediately. */
    private Path triangle(float x1, float y1, float x2, float y2, float x3, float y3) {
        Path p = drawPath;
        p.reset();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        p.lineTo(x3, y3);
        p.close();
        return p;
    }

    private Path diamond(float x, float y, float r) {
        Path p = drawPath;
        p.reset();
        p.moveTo(x, y - r);
        p.lineTo(x + r, y);
        p.lineTo(x, y + r);
        p.lineTo(x - r, y);
        p.close();
        return p;
    }

    // ------------------------------------------------------------- inner types

    private static final class DailyBountyLobbySnapshot {
        final int arenaIndex;
        final int battleModifier;
        final int p2WeaponChoice;
        final boolean arenaRandom;
        final boolean useCustomArena;

        DailyBountyLobbySnapshot(Game game) {
            arenaIndex = game.arenaIndex;
            battleModifier = game.battleModifier;
            p2WeaponChoice = game.p2WeaponChoice;
            arenaRandom = game.arenaRandom;
            useCustomArena = game.useCustomArena;
        }
    }

    private static final class Btn {
        final RectF r = new RectF();
        int action;
    }

    /** All editor-owned settings, captured so BACK is a genuine cancel. */
    private static final class ControlLayoutState {
        float stickX, stickY, attackX, attackY, skillX, skillY, pauseX, pauseY;
        float stickScale, attackScale, skillScale, pauseScale, opacity;
        boolean mirrored;

        void capture(Profile p) {
            stickX = p.stickOffsetX; stickY = p.stickOffsetY;
            attackX = p.attackOffsetX; attackY = p.attackOffsetY;
            skillX = p.skillOffsetX; skillY = p.skillOffsetY;
            pauseX = p.pauseOffsetX; pauseY = p.pauseOffsetY;
            stickScale = p.stickScale; attackScale = p.attackScale;
            skillScale = p.skillScale; pauseScale = p.pauseScale;
            opacity = p.controlOpacity; mirrored = p.controlMirrored;
        }

        void restore(Profile p) {
            p.stickOffsetX = stickX; p.stickOffsetY = stickY;
            p.attackOffsetX = attackX; p.attackOffsetY = attackY;
            p.skillOffsetX = skillX; p.skillOffsetY = skillY;
            p.pauseOffsetX = pauseX; p.pauseOffsetY = pauseY;
            p.stickScale = stickScale; p.attackScale = attackScale;
            p.skillScale = skillScale; p.pauseScale = pauseScale;
            p.controlOpacity = opacity; p.controlMirrored = mirrored;
        }
    }

    private static final class Pickup {
        int weapon;
        float x, y, vy;
        float t;
        boolean onGround;
    }


    private static final class Stick {
        float baseX, baseY, radius = 84f;
        /** Resting position, restored when the floating stick is released. */
        float homeX, homeY;
        int pointer = -1;
        float dx, dy;
        float prevJy;
        float prevAngle;
        boolean hadAngle;
        float whipT;
        float downSlashT;
        float shieldHoldT;
        float intentDx, intentDy;
        float intentAge = 1f;
        float startX, startY;
        boolean jumpReady = true;
        // Quick double-move evasion state (held double-nudge & lift double-flick)
        float holdAge;
        boolean skillFiredThisHold;
        boolean actionBtnUsedThisHold;
        int peakHorizDir;
        float peakHorizMag;
        int tapDir;
        float tapGapT;
        int nudgeDir;
        int nudgePhase;
        float nudgeTimer;
        boolean prevHorizStrong;
        /** Set to +1/-1 by release() when a fast single-flick evade fires;
         *  consumed at the top of applyStick() on the next frame. */
        int pendingFlickEvadeDir;

        void setBase(float x, float y, float r) {
            homeX = x;
            homeY = y;
            baseX = x;
            baseY = y;
            radius = r;
        }

        boolean grab(int id, float px, float py) {
            if (pointer != -1) {
                return false;
            }
            float ddx = px - baseX;
            float ddy = py - baseY;
            if (ddx * ddx + ddy * ddy < (radius + 34) * (radius + 34)) {
                pointer = id;
                startX = px;
                startY = py;
                move(id, px, py);
                return true;
            }
            return false;
        }

        /** Fixed-base 1P stick: keeps baseX/baseY anchored at homeX/homeY. */
        boolean grabFixed(int id, float px, float py) {
            if (pointer != -1) {
                return false;
            }
            baseX = homeX;
            baseY = homeY;
            float ddx = px - baseX;
            float ddy = py - baseY;
            if (ddx * ddx + ddy * ddy < (radius + 64f) * (radius + 64f)) {
                pointer = id;
                startX = px;
                startY = py;
                move(id, px, py);
                return true;
            }
            return false;
        }

        /**
         * Single-player stick: the whole left half of the screen is the stick,
         * and it floats to wherever the thumb lands. It used to keep its base at
         * the drawn position, so touching anywhere far from it produced instant
         * full-speed movement in that direction.
         */
        boolean grabAnywhere(int id, float px, float py) {
            if (pointer != -1) {
                return false;
            }
            pointer = id;
            startX = px;
            startY = py;
            baseX = px;
            baseY = py;
            move(id, px, py);
            return true;
        }

        void move(int id, float px, float py) {
            if (pointer != id) {
                return;
            }
            float ddx = px - baseX;
            float ddy = py - baseY;
            float len = (float) Math.sqrt(ddx * ddx + ddy * ddy);
            if (len < 0.001f) {
                dx = 0;
                dy = 0;
                return;
            }
            float max = radius;
            float clamped = Math.min(len, max);
            dx = (ddx / len) * (clamped / max);
            dy = (ddy / len) * (clamped / max);
        }

        void release(int id) {
            if (pointer == id) {
                // Fast single-flick evade: a short, decisive lateral swipe with
                // the thumb — held too short to walk and too quick for a skill —
                // triggers evade immediately on release. Without this path the
                // only ways to evade were a double-tap or a nudge-relax-nudge,
                // which are easy to fumble on a touchscreen.
                boolean fastFlick = !skillFiredThisHold && holdAge > 0f
                        && holdAge <= EVADE_FLICK_MAX_HOLD
                        && peakHorizDir != 0
                        && peakHorizMag >= EVADE_FAST_FLICK_MAG;
                if (fastFlick) {
                    // Fire the evade *now* from the release callback. The
                    // pendingFlickEvadeDir flag is consumed by applyStick()
                    // during the next readControls() frame so we don't mutate
                    // Fighter state from the input thread before the step.
                    pendingFlickEvadeDir = peakHorizDir;
                }
                if (!skillFiredThisHold && holdAge > 0f
                        && holdAge <= EVADE_FLICK_MAX_HOLD && peakHorizDir != 0) {
                    tapDir = peakHorizDir;
                    tapGapT = EVADE_FLICK_GAP;
                }
                pointer = -1;
                dx = 0;
                dy = 0;
                prevJy = 0f;
                hadAngle = false;
                whipT = 0f;
                downSlashT = 0f;
                shieldHoldT = 0f;
                intentDx = 0f;
                intentDy = 0f;
                intentAge = 1f;
                jumpReady = true;
                holdAge = 0f;
                skillFiredThisHold = false;
                actionBtnUsedThisHold = false;
                peakHorizDir = 0;
                peakHorizMag = 0f;
                nudgePhase = 0;
                nudgeTimer = 0f;
                prevHorizStrong = false;
                // Do NOT clear pendingFlickEvadeDir here: it was set above and
                // must survive the dx/dy reset so applyStick() sees it next frame.
                baseX = homeX;
                baseY = homeY;
            }
        }

        void tickIdle(float dt) {
            if (pendingFlickEvadeDir != 0 && pointer == -1) {
                // If applyStick hasn't consumed it by now (e.g. round ended),
                // let it expire so it doesn't fire an evade into a fresh round.
                pendingFlickEvadeDir = 0;
            }
            if (tapGapT > 0f) {
                tapGapT = Math.max(0f, tapGapT - dt);
                if (tapGapT <= 0f) {
                    tapDir = 0;
                }
            }
        }

        boolean active() {
            return pointer != -1;
        }

        /** Global/cancel release: discard all gesture-combo state as well as held input. */
        void release() {
            pointer = -1;
            dx = 0f;
            dy = 0f;
            prevJy = 0f;
            hadAngle = false;
            whipT = 0f;
            downSlashT = 0f;
            shieldHoldT = 0f;
            intentDx = 0f;
            intentDy = 0f;
            intentAge = 1f;
            jumpReady = true;
            holdAge = 0f;
            skillFiredThisHold = false;
            actionBtnUsedThisHold = false;
            peakHorizDir = 0;
            peakHorizMag = 0f;
            tapDir = 0;
            tapGapT = 0f;
            nudgeDir = 0;
            nudgePhase = 0;
            nudgeTimer = 0f;
            prevHorizStrong = false;
            pendingFlickEvadeDir = 0;
            baseX = homeX;
            baseY = homeY;
        }
    }

    private static final class ActionBtn {
        int pointer = -1;
        float baseX, baseY, radius;
        /** Separate from the visual radius so small buttons retain a 48 dp target. */
        float hitRadius;
        float dx, dy;
        float holdAge;
        float pressFlashT;
        boolean enabled;
        boolean dragged;
        boolean firedThisHold;
        /** Fraction of the button travel that counts as an intentional aim drag. */
        float dragFraction = 0.24f;
        /** Short red pulse when the skill was refused because of cooldown. */
        float deniedT;
        /** Short gold pulse when the cooldown finished. */
        float readyFlashT;
        float lastAbilityT;

        void set(float x, float y, float r, boolean on) {
            baseX = x;
            baseY = y;
            radius = r;
            hitRadius = r + 9f;
            enabled = on;
            if (!on) {
                release();
            }
        }

        boolean grab(int id, float px, float py) {
            if (!enabled) {
                return false;
            }
            float ddx = px - baseX;
            float ddy = py - baseY;
            float grabR = Math.max(hitRadius, radius + 9f);
            if (ddx * ddx + ddy * ddy <= grabR * grabR) {
                // A replacement finger often lands before the previous one
                // leaves during rapid taps. Newest DOWN takes ownership; the
                // older finger's later UP is then ignored instead of dropping
                // the still-present replacement into an unresponsive state.
                pointer = id;
                dx = 0f;
                dy = 0f;
                holdAge = 0f;
                pressFlashT = 0.16f;
                dragged = false;
                firedThisHold = false;
                return true;
            }
            return false;
        }

        void move(int id, float px, float py) {
            if (pointer != id) {
                return;
            }
            float ddx = px - baseX;
            float ddy = py - baseY;
            float len = (float) Math.sqrt(ddx * ddx + ddy * ddy);
            if (len < 0.001f) {
                dx = 0f;
                dy = 0f;
                return;
            }
            float max = Math.max(24f, radius * 1.15f);
            float clamped = Math.min(len, max);
            dx = (ddx / len) * (clamped / max);
            dy = (ddy / len) * (clamped / max);
            if (clamped / max >= dragFraction) {
                dragged = true;
            }
        }

        void tick(float dt) {
            if (pointer != -1) {
                holdAge += dt;
            }
            if (pressFlashT > 0f) {
                pressFlashT = Math.max(0f, pressFlashT - dt);
            }
            if (deniedT > 0f) {
                deniedT = Math.max(0f, deniedT - dt);
            }
            if (readyFlashT > 0f) {
                readyFlashT = Math.max(0f, readyFlashT - dt);
            }
        }

        boolean active() {
            return enabled && pointer != -1;
        }

        void release() {
            pointer = -1;
            dx = 0f;
            dy = 0f;
            holdAge = 0f;
            dragged = false;
            firedThisHold = false;
            // deniedT / readyFlashT intentionally survive: the flash is drawn
            // after the finger has already left the button.
        }
    }
}
