package com.arena.duelist;

import android.content.Context;
import android.content.SharedPreferences;

/** Player profile: coins, unlocks, settings, records. Stored in SharedPreferences. */
public final class Profile {

    private final SharedPreferences sp;

    public int coins;
    public int wins;
    public int losses;
    public int streak;
    public int bestStreak;
    public int bestWave;
    public int bossClears;
    public int skinColor;
    public int hairStyle;
    public int backGear;
    public int character;
    public int p2SkinColor;
    public int p2HairStyle;
    public int p2BackGear;
    public int p2Character;
    public int starter;
    public boolean gravity = true;
    public boolean instantKO = true;
    public boolean energyShield = true;
    public static final int CTRL_CONFIG_A = 0; // Config A: Attack & Special Skills on Joystick
    public static final int CTRL_CONFIG_B = 1; // Config B: Attack & Special Skills on Buttons Only (1P combat only)
    /** Ordinal bounds for persisted enum-like preferences. */
    public static final int DIFFICULTY_COUNT = 5;
    public static final int HAIR_STYLE_COUNT = Fighter.HAIR_COUNT;
    /**
     * Graphics quality. AUTO uses posted loop durations to walk the render
     * scale down under load; the other three are fixed so
     * a player can trade sharpness for smoothness (or vice versa) by choice.
     */
    public static final int QUALITY_AUTO = 0;
    public static final int QUALITY_HIGH = 1;
    public static final int QUALITY_BALANCED = 2;
    public static final int QUALITY_PERFORMANCE = 3;
    public static final int QUALITY_COUNT = 4;
    public static final String[] QUALITY_NAMES = {
            "AUTO", "HIGH", "BALANCED", "PERFORMANCE"
    };
    /** Fixed internal render scale for the non-AUTO modes. */
    public static final float[] QUALITY_SCALES = { 1f, 1f, 0.82f, 0.55f };

    /** Match pacing is global to the simulation, not a fighter/CPU stat. */
    public static final int PACE_NORMAL = 0;
    public static final int PACE_SLOW = 1;
    public static final int PACE_SLOWER = 2;
    public static final int PACE_DEFAULT = PACE_SLOW;
    public static final int PACE_COUNT = 3;
    public static final int[] PACE_PERCENT = { 100, 80, 65 };
    public static final String[] PACE_LABELS = { "NORMAL 100%", "SLOW 80%", "SLOWER 65%" };
    public static int validPace(int value) {
        return value >= 0 && value < PACE_COUNT ? value : PACE_DEFAULT;
    }

    public static final String DEV_UNLOCK_CODE = "7777";

    public boolean fixedStick = false;
    /**
     * v0.4.1 player-placed joystick home for player 1, stored as an offset in
     * logical units from the layout's own default position (see
     * Game.layoutControls). A delta rather than an absolute point, because the
     * default already knows about the mode's own layout and the display
     * cutout; the first layout pass clamps the result back inside the reachable
     * box, so a value saved on one device/aspect never strands the stick
     * off-screen on another. The default (0,0) is the historical position, so
     * existing players see no change until they move it.
     */
    public static final float STICK_OFFSET_LIMIT = 2000f;
    public float stickOffsetX = 0f;
    public float stickOffsetY = 0f;

    /**
     * Independent offsets for the Config B action cluster and pause button.
     * Like the joystick offset, each point is relative to the layout's
     * default home, so a layout remains usable after a resize or cutout change.
     */
    public float attackOffsetX = 0f;
    public float attackOffsetY = 0f;
    public float skillOffsetX = 0f;
    public float skillOffsetY = 0f;
    public float pauseOffsetX = 0f;
    public float pauseOffsetY = 0f;

    /** Per-control visual scale. Hit targets independently retain a 48 dp floor. */
    public static final float CONTROL_SCALE_MIN = 0.70f;
    public static final float CONTROL_SCALE_MAX = 1.60f;
    public static final float CONTROL_OPACITY_MIN = 0.25f;
    public float stickScale = 1f;
    public float attackScale = 1f;
    public float skillScale = 1f;
    public float pauseScale = 1f;
    public float controlOpacity = 1f;
    /** Swaps the movement and action sides in one-player modes. */
    public boolean controlMirrored = false;

    /** Rejects NaN/Infinity (which would poison every later layout) and absurd values. */
    public static float validStickOffset(float v) {
        if (Float.isNaN(v) || Float.isInfinite(v)) return 0f;
        return Math.max(-STICK_OFFSET_LIMIT, Math.min(STICK_OFFSET_LIMIT, v));
    }

    public static float validControlScale(float v) {
        if (Float.isNaN(v) || Float.isInfinite(v)) return 1f;
        return Math.max(CONTROL_SCALE_MIN, Math.min(CONTROL_SCALE_MAX, v));
    }

    public static float validControlOpacity(float v) {
        if (Float.isNaN(v) || Float.isInfinite(v)) return 1f;
        return Math.max(CONTROL_OPACITY_MIN, Math.min(1f, v));
    }

    public static final float AUDIO_VOLUME_MIN = 0.20f;

    public static float validAudioVolume(float v) {
        if (Float.isNaN(v) || Float.isInfinite(v)) return 1f;
        return Math.max(AUDIO_VOLUME_MIN, Math.min(1f, v));
    }

    public int controlConfig = CTRL_CONFIG_B;
    public int quality = QUALITY_AUTO;
    public int matchPace = PACE_DEFAULT;

    /**
     * v0.4.0 combat feel. All three are cosmetic/readability only - none of
     * them can change damage, HP, cooldowns, hit windows or CPU decisions.
     */
    public boolean feelRealism = true;       // G: spring / two-bone / kinetic chain
    public boolean feelReadAttacks = true;   // E1/E2: CPU tells + incoming tracers
    public boolean feelReduceEffects = false;// E3: scale shake / flash / particles
    /** D4: independent records keyed by CPU weapon and difficulty. Loaded lazily. */
    private static final int RIVAL_COUNT = DIFFICULTY_COUNT * Weapons.COUNT;
    /**
     * Preference keys are built once. Every commit writes all 50 weapon flags,
     * all 50 mastery values and up to 100 rival keys, and saveAsync() runs on
     * the render thread (for example on each Survival/Boss coin award), so
     * "wm" + i used to allocate ~400 Strings per save for no reason.
     */
    private static final String[] KEY_WEAPON = new String[Weapons.COUNT];
    private static final String[] KEY_MASTERY = new String[Weapons.COUNT];
    private static final String[] KEY_RIVAL_WINS = new String[RIVAL_COUNT];
    private static final String[] KEY_RIVAL_LOSSES = new String[RIVAL_COUNT];
    static {
        for (int i = 0; i < Weapons.COUNT; i++) {
            KEY_WEAPON[i] = "w" + i;
            KEY_MASTERY[i] = "wm" + i;
        }
        for (int i = 0; i < RIVAL_COUNT; i++) {
            KEY_RIVAL_WINS[i] = "rival_w_" + i;
            KEY_RIVAL_LOSSES[i] = "rival_l_" + i;
        }
    }
    private final int[] rivalWins = new int[RIVAL_COUNT];
    private final int[] rivalLosses = new int[RIVAL_COUNT];
    private final boolean[] rivalLoaded = new boolean[RIVAL_COUNT];
    private final boolean[] rivalDirty = new boolean[RIVAL_COUNT];
    private boolean clearRivalsOnSave;
    public boolean sound = true;
    public boolean music = true;
    public boolean voice = true;
    public float sfxVolume = 1f;
    public float musicVolume = 0.60f;
    public float voiceVolume = 1f;
    public boolean sfxFoley = true;
    public int difficulty = 1; // 0 easy, 1 normal, 2 hard, 3 insane, 4 impossible
    public final boolean[] weaponUnlocked = new boolean[Weapons.COUNT];

    // Progression: XP/Level, Achievements, Daily Reward Chest, Custom Map Slots, Evasion & Bounty
    public static final int XP_PER_LEVEL = 120;
    public static final int MASTERY_BRONZE = 15;
    public static final int MASTERY_SILVER = 45;
    public static final int MASTERY_GOLD = 100;
    public static final int CUSTOM_SLOTS = 3;
    public static final int ACH_COUNT = 12;
    public static final String[] ACH_TITLES = {
        "First Blood", "Hot Streak", "Guard Breaker", "Combo Artist",
        "Wave Survivor", "Boss Slayer", "Arms Collector", "Architect",
        "Arms Champion", "Weapon Master", "Phantom Dancer", "Bounty Hunter"
    };
    public static final String[] ACH_DESCS = {
        "Win 1 match", "3-win streak", "Break 3 shields", "5-hit combo",
        "Reach Wave 5", "Clear Boss Tour", "Own 8 weapons", "Save Custom Map",
        "Win Arms Race", "Gold Mastery x1", "5 Perfect Dodges", "Clear Daily Bout"
    };
    public static final int[] ACH_REWARDS = {
        80, 120, 140, 150, 160, 250, 200, 100, 180, 220, 200, 180
    };

    public int xp;
    public int totalShieldBreaks;
    public int maxComboEver;
    public int customMapsSaved;
    public int armsWins;
    public int perfectDodges;
    public int bountyClears;
    public final int[] weaponMasteryXp = new int[Weapons.COUNT];
    public int achUnlocked;
    public int achClaimed;
    public long lastDailyDay = -1L;
    public long lastBountyDay = -1L;
    public int dailyStreak;
    public int customMapSlot;
    public String customMapData = "";
    public final String[] customMapSlots = { "", "", "" };

    public Profile(Context ctx) {
        sp = ctx.getSharedPreferences("duelist", Context.MODE_PRIVATE);
        coins = sp.getInt("coins", 250);
        wins = sp.getInt("wins", 0);
        losses = sp.getInt("losses", 0);
        bestStreak = sp.getInt("streak", 0);
        streak = sp.getInt("curstreak", 0);
        bestWave = sp.getInt("bestwave", 0);
        bossClears = sp.getInt("bossclears", 0);
        skinColor = sp.getInt("skin", 0xFF48E879);
        hairStyle = Math.max(0, Math.min(HAIR_STYLE_COUNT - 1, sp.getInt("hair", 2)));
        backGear = Math.max(0, Math.min(7, sp.getInt("backgear", 0)));
        character = CharacterMotion.valid(sp.getInt("character", CharacterMotion.CLASSIC));
        p2SkinColor = sp.getInt("p2skin", 0xFFFFE52E);
        p2HairStyle = Math.max(0, Math.min(HAIR_STYLE_COUNT - 1, sp.getInt("p2hair", 1)));
        p2BackGear = Math.max(0, Math.min(7, sp.getInt("p2backgear", 0)));
        p2Character = CharacterMotion.valid(sp.getInt("p2character", CharacterMotion.CLASSIC));
        starter = sp.getInt("starter", 0);
        gravity = sp.getBoolean("gravity", true);
        instantKO = sp.getBoolean("instantko", true);
        energyShield = sp.getBoolean("shield", true);
        fixedStick = sp.getBoolean("fixedstick", false);
        stickOffsetX = validStickOffset(sp.getFloat("stick_dx", 0f));
        stickOffsetY = validStickOffset(sp.getFloat("stick_dy", 0f));
        attackOffsetX = validStickOffset(sp.getFloat("attack_dx", 0f));
        attackOffsetY = validStickOffset(sp.getFloat("attack_dy", 0f));
        skillOffsetX = validStickOffset(sp.getFloat("skill_dx", 0f));
        skillOffsetY = validStickOffset(sp.getFloat("skill_dy", 0f));
        pauseOffsetX = validStickOffset(sp.getFloat("pause_dx", 0f));
        pauseOffsetY = validStickOffset(sp.getFloat("pause_dy", 0f));
        stickScale = validControlScale(sp.getFloat("stick_scale", 1f));
        attackScale = validControlScale(sp.getFloat("attack_scale", 1f));
        skillScale = validControlScale(sp.getFloat("skill_scale", 1f));
        pauseScale = validControlScale(sp.getFloat("pause_scale", 1f));
        controlOpacity = validControlOpacity(sp.getFloat("control_opacity", 1f));
        controlMirrored = sp.getBoolean("control_mirrored", false);
        controlConfig = Math.max(0, Math.min(1, sp.getInt("ctrl_cfg", CTRL_CONFIG_B)));
        quality = Math.max(0, Math.min(QUALITY_COUNT - 1, sp.getInt("quality", QUALITY_AUTO)));
        matchPace = validPace(sp.getInt("match_pace", PACE_DEFAULT));
        feelRealism = sp.getBoolean("feel_realism", true);
        feelReadAttacks = sp.getBoolean("feel_read", true);
        feelReduceEffects = sp.getBoolean("feel_reduce", false);
        sound = sp.getBoolean("sound", true);
        music = sp.getBoolean("music", true);
        voice = sp.getBoolean("voice", true);
        sfxVolume = validAudioVolume(sp.getFloat("sfx_vol", 1f));
        musicVolume = validAudioVolume(sp.getFloat("music_vol", 0.60f));
        voiceVolume = validAudioVolume(sp.getFloat("voice_vol", 1f));
        sfxFoley = sp.getBoolean("sfx_foley", true);
        difficulty = Math.max(0, Math.min(DIFFICULTY_COUNT - 1, sp.getInt("difficulty", 1)));
        xp = sp.getInt("xp", 0);
        totalShieldBreaks = sp.getInt("shieldbreaks", 0);
        maxComboEver = sp.getInt("maxcombo", 0);
        // Architect is a milestone, not a brush-mutation counter. Older builds
        // could store dozens here after editing one map; normalize on load.
        customMapsSaved = sp.getInt("customsaved", 0) > 0 ? 1 : 0;
        armsWins = sp.getInt("armswins", 0);
        perfectDodges = sp.getInt("perfectdodges", 0);
        bountyClears = sp.getInt("bountyclears", 0);
        achUnlocked = sp.getInt("achunlocked", 0);
        achClaimed = sp.getInt("achclaimed", 0);
        lastDailyDay = sp.getLong("lastdaily", -1L);
        lastBountyDay = sp.getLong("lastbounty", -1L);
        dailyStreak = sp.getInt("dailystreak", 0);
        customMapSlot = Math.max(0, Math.min(CUSTOM_SLOTS - 1, sp.getInt("custom_slot", 0)));
        customMapSlots[0] = sp.getString("custom_map", "");
        customMapSlots[1] = sp.getString("custom_map_1", "");
        customMapSlots[2] = sp.getString("custom_map_2", "");
        customMapData = customMapSlots[0];
        for (int i = 0; i < Weapons.COUNT; i++) {
            weaponUnlocked[i] = sp.getBoolean(KEY_WEAPON[i], Weapons.DEFS[i].cost == 0);
            weaponMasteryXp[i] = Math.max(0, sp.getInt(KEY_MASTERY[i], 0));
        }
        if (starter < 0 || starter >= Weapons.COUNT || !weaponUnlocked[starter]) {
            starter = 0;
        }
        evaluateAchievements();
    }

    public boolean unlocked(int weapon) {
        return weapon >= 0 && weapon < Weapons.COUNT && weaponUnlocked[weapon];
    }

    public void resetControlLayout() {
        stickOffsetX = stickOffsetY = 0f;
        attackOffsetX = attackOffsetY = 0f;
        skillOffsetX = skillOffsetY = 0f;
        pauseOffsetX = pauseOffsetY = 0f;
        stickScale = attackScale = skillScale = pauseScale = 1f;
        controlOpacity = 1f;
        controlMirrored = false;
    }

    public boolean buy(int weapon) {
        return buyInternal(weapon, true);
    }

    /** Game purchase flow equips immediately and persists both changes together. */
    boolean buyWithoutSave(int weapon) {
        return buyInternal(weapon, false);
    }

    private boolean buyInternal(int weapon, boolean persist) {
        if (weapon < 0 || weapon >= Weapons.COUNT || weaponUnlocked[weapon]) {
            return false;
        }
        int cost = Weapons.DEFS[weapon].cost;
        if (coins < cost) {
            return false;
        }
        coins -= cost;
        weaponUnlocked[weapon] = true;
        evaluateAchievements();
        if (persist) {
            saveDurable();
        }
        return true;
    }

    public int level() {
        return 1 + Math.max(0, xp) / XP_PER_LEVEL;
    }

    public float levelProgress() {
        return (Math.max(0, xp) % XP_PER_LEVEL) / (float) XP_PER_LEVEL;
    }

    public static String rankTitle(int lvl) {
        if (lvl >= 30) return "SUPREME";
        if (lvl >= 22) return "LEGEND";
        if (lvl >= 15) return "MASTER";
        if (lvl >= 10) return "VANGUARD";
        if (lvl >= 6) return "RONIN";
        if (lvl >= 3) return "BRAWLER";
        return "ROOKIE";
    }

    /** Adds XP and returns true when the player leveled up. */
    public boolean addXp(int delta) {
        if (delta <= 0) return false;
        int before = level();
        xp += delta;
        evaluateAchievements();
        saveDurable();
        return level() > before;
    }

    /** Unlocks any newly satisfied achievements; returns bitmask of newly unlocked ones. */
    public int evaluateAchievements() {
        int prev = achUnlocked;
        if (wins >= 1) achUnlocked |= (1 << 0);
        if (bestStreak >= 3) achUnlocked |= (1 << 1);
        if (totalShieldBreaks >= 3) achUnlocked |= (1 << 2);
        if (maxComboEver >= 5) achUnlocked |= (1 << 3);
        if (bestWave >= 5) achUnlocked |= (1 << 4);
        if (bossClears >= 1) achUnlocked |= (1 << 5);
        if (ownedCount() >= 8) achUnlocked |= (1 << 6);
        if (customMapsSaved >= 1) achUnlocked |= (1 << 7);
        if (armsWins >= 1) achUnlocked |= (1 << 8);
        if (goldMasteryCount() >= 1) achUnlocked |= (1 << 9);
        if (perfectDodges >= 5) achUnlocked |= (1 << 10);
        if (bountyClears >= 1) achUnlocked |= (1 << 11);
        return achUnlocked & ~prev;
    }

    public String getActiveCustomMap() {
        int s = Math.max(0, Math.min(CUSTOM_SLOTS - 1, customMapSlot));
        if (s == 0) {
            return customMapData == null ? "" : customMapData;
        }
        return customMapSlots[s] == null ? "" : customMapSlots[s];
    }

    public void setActiveCustomMap(String data) {
        String clean = data == null ? "" : data;
        int s = Math.max(0, Math.min(CUSTOM_SLOTS - 1, customMapSlot));
        customMapSlots[s] = clean;
        if (s == 0) {
            customMapData = clean;
        }
    }

    public boolean canPlayDailyBounty(long epochDay) {
        return epochDay > lastBountyDay;
    }

    /** Returns weapon mastery tier: 0 = unranked, 1 = Bronze, 2 = Silver, 3 = Gold. */
    public int masteryRank(int weapon) {
        if (weapon < 0 || weapon >= Weapons.COUNT) return 0;
        int v = weaponMasteryXp[weapon];
        if (v >= MASTERY_GOLD) return 3;
        if (v >= MASTERY_SILVER) return 2;
        if (v >= MASTERY_BRONZE) return 1;
        return 0;
    }

    public static String masteryLabel(int rank) {
        if (rank >= 3) return "GOLD \u2605";
        if (rank == 2) return "SILVER";
        if (rank == 1) return "BRONZE";
        return "NOVICE";
    }

    public int goldMasteryCount() {
        int c = 0;
        for (int i = 0; i < Weapons.COUNT; i++) {
            if (weaponMasteryXp[i] >= MASTERY_GOLD) {
                c++;
            }
        }
        return c;
    }

    /** Adds mastery XP to a weapon and returns the new mastery rank (1..3) if promoted, else 0. */
    public int addWeaponMastery(int weapon, int delta) {
        if (weapon < 0 || weapon >= Weapons.COUNT || delta <= 0) return 0;
        int prevRank = masteryRank(weapon);
        weaponMasteryXp[weapon] = Math.min(9999, weaponMasteryXp[weapon] + delta);
        int nextRank = masteryRank(weapon);
        if (nextRank > prevRank) {
            evaluateAchievements();
            return nextRank;
        }
        return 0;
    }

    public boolean isAchievementUnlocked(int idx) {
        return idx >= 0 && idx < ACH_COUNT && (achUnlocked & (1 << idx)) != 0;
    }

    public boolean isAchievementClaimed(int idx) {
        return idx >= 0 && idx < ACH_COUNT && (achClaimed & (1 << idx)) != 0;
    }

    /** Claims an unlocked achievement bounty once, crediting coins and saving. */
    public int claimAchievement(int idx) {
        if (!isAchievementUnlocked(idx) || isAchievementClaimed(idx)) {
            return 0;
        }
        achClaimed |= (1 << idx);
        int reward = ACH_REWARDS[idx];
        coins += reward;
        saveDurable();
        return reward;
    }

    public boolean canClaimDaily(long epochDay) {
        return epochDay > lastDailyDay;
    }

    public int nextDailyReward(long epochDay) {
        int nextStreak = (lastDailyDay >= 0 && epochDay == lastDailyDay + 1L)
                ? Math.min(7, dailyStreak + 1) : 1;
        return 80 + nextStreak * 25;
    }

    public int claimDaily(long epochDay) {
        if (!canClaimDaily(epochDay)) {
            return 0;
        }
        dailyStreak = (lastDailyDay >= 0 && epochDay == lastDailyDay + 1L)
                ? Math.min(7, dailyStreak + 1) : 1;
        lastDailyDay = epochDay;
        int reward = 80 + dailyStreak * 25;
        coins += reward;
        saveDurable();
        return reward;
    }

    public int claimableBounties(long epochDay) {
        int count = canClaimDaily(epochDay) ? 1 : 0;
        for (int i = 0; i < ACH_COUNT; i++) {
            if (isAchievementUnlocked(i) && !isAchievementClaimed(i)) {
                count++;
            }
        }
        return count;
    }

    public int ownedCount() {
        int n = 0;
        for (int i = 0; i < Weapons.COUNT; i++) {
            if (weaponUnlocked[i]) {
                n++;
            }
        }
        return n;
    }

    /** Unlocks all 50 weapons permanently for developer testing without spending coins. */
    public void unlockAllWeapons() {
        for (int i = 0; i < Weapons.COUNT; i++) {
            weaponUnlocked[i] = true;
        }
        evaluateAchievements();
        saveDurable();
    }

    private int rivalIndex(int weapon, int difficulty) {
        if (weapon < 0 || weapon >= Weapons.COUNT || difficulty < 0 || difficulty >= DIFFICULTY_COUNT) {
            return -1;
        }
        return difficulty * Weapons.COUNT + weapon;
    }

    private void loadRival(int key) {
        if (rivalLoaded[key]) return;
        rivalLoaded[key] = true;
        if (!clearRivalsOnSave) {
            rivalWins[key] = Math.max(0, sp.getInt(KEY_RIVAL_WINS[key], 0));
            rivalLosses[key] = Math.max(0, sp.getInt(KEY_RIVAL_LOSSES[key], 0));
        }
    }

    public int rivalWins(int weapon, int difficulty) {
        int k = rivalIndex(weapon, difficulty);
        if (k < 0) return 0;
        loadRival(k);
        return rivalWins[k];
    }

    public int rivalLosses(int weapon, int difficulty) {
        int k = rivalIndex(weapon, difficulty);
        if (k < 0) return 0;
        loadRival(k);
        return rivalLosses[k];
    }

    /** Coalesced with the next normal profile save; draws never commit. */
    public void recordRivalResult(int weapon, int difficulty, boolean won) {
        int k = rivalIndex(weapon, difficulty);
        if (k < 0) return;
        loadRival(k);
        if (won) rivalWins[k] = rivalWins[k] == Integer.MAX_VALUE ? Integer.MAX_VALUE : rivalWins[k] + 1;
        else rivalLosses[k] = rivalLosses[k] == Integer.MAX_VALUE ? Integer.MAX_VALUE : rivalLosses[k] + 1;
        rivalDirty[k] = true;
    }

    /** RESET PROGRESS also wipes every opponent's record. */
    public void resetRivalry() {
        clearRivalsOnSave = true;
        for (int i = 0; i < RIVAL_COUNT; i++) {
            rivalWins[i] = rivalLosses[i] = 0;
            rivalLoaded[i] = true;
            rivalDirty[i] = false;
        }
    }

    /**
     * Persists a user-visible transaction before returning. Use only at
     * durability boundaries (purchases, rewards, reset, match completion and
     * lifecycle suspension); routine settings use {@link #saveAsync()} so the
     * render thread never waits for flash storage.
     */
    public void saveDurable() {
        writeProfile(true);
    }

    /**
     * Updates SharedPreferences memory immediately and schedules disk I/O.
     * Android serializes apply() with later commits, so a subsequent durable
     * boundary still flushes earlier cosmetic/settings changes in order.
     */
    public void saveAsync() {
        writeProfile(false);
    }

    /** Kept as the durable API used by headless tools and compatibility tests. */
    public void save() {
        saveDurable();
    }

    private void writeProfile(boolean durable) {
        SharedPreferences.Editor e = sp.edit();
        for (int i = 0; i < RIVAL_COUNT; i++) {
            if (clearRivalsOnSave) {
                e.remove(KEY_RIVAL_WINS[i]);
                e.remove(KEY_RIVAL_LOSSES[i]);
            }
            if (rivalDirty[i]) {
                e.putInt(KEY_RIVAL_WINS[i], rivalWins[i]);
                e.putInt(KEY_RIVAL_LOSSES[i], rivalLosses[i]);
            }
        }
        e.putInt("coins", coins);
        e.putInt("wins", wins);
        e.putInt("losses", losses);
        e.putInt("streak", bestStreak);
        e.putInt("curstreak", streak);
        e.putInt("bestwave", bestWave);
        e.putInt("bossclears", bossClears);
        e.putInt("skin", skinColor);
        e.putInt("hair", hairStyle);
        e.putInt("backgear", backGear);
        e.putInt("character", CharacterMotion.valid(character));
        e.putInt("p2skin", p2SkinColor);
        e.putInt("p2hair", p2HairStyle);
        e.putInt("p2backgear", p2BackGear);
        e.putInt("p2character", CharacterMotion.valid(p2Character));
        e.putInt("starter", starter);
        e.putBoolean("gravity", gravity);
        e.putBoolean("instantko", instantKO);
        e.putBoolean("shield", energyShield);
        e.putBoolean("fixedstick", fixedStick);
        e.putFloat("stick_dx", validStickOffset(stickOffsetX));
        e.putFloat("stick_dy", validStickOffset(stickOffsetY));
        e.putFloat("attack_dx", validStickOffset(attackOffsetX));
        e.putFloat("attack_dy", validStickOffset(attackOffsetY));
        e.putFloat("skill_dx", validStickOffset(skillOffsetX));
        e.putFloat("skill_dy", validStickOffset(skillOffsetY));
        e.putFloat("pause_dx", validStickOffset(pauseOffsetX));
        e.putFloat("pause_dy", validStickOffset(pauseOffsetY));
        e.putFloat("stick_scale", validControlScale(stickScale));
        e.putFloat("attack_scale", validControlScale(attackScale));
        e.putFloat("skill_scale", validControlScale(skillScale));
        e.putFloat("pause_scale", validControlScale(pauseScale));
        e.putFloat("control_opacity", validControlOpacity(controlOpacity));
        e.putBoolean("control_mirrored", controlMirrored);
        e.putInt("ctrl_cfg", controlConfig);
        e.putInt("quality", quality);
        e.putInt("match_pace", validPace(matchPace));
        e.putBoolean("feel_realism", feelRealism);
        e.putBoolean("feel_read", feelReadAttacks);
        e.putBoolean("feel_reduce", feelReduceEffects);
        e.putBoolean("sound", sound);
        e.putBoolean("music", music);
        e.putBoolean("voice", voice);
        e.putFloat("sfx_vol", validAudioVolume(sfxVolume));
        e.putFloat("music_vol", validAudioVolume(musicVolume));
        e.putFloat("voice_vol", validAudioVolume(voiceVolume));
        e.putBoolean("sfx_foley", sfxFoley);
        e.putInt("difficulty", difficulty);
        e.putInt("xp", xp);
        e.putInt("shieldbreaks", totalShieldBreaks);
        e.putInt("maxcombo", maxComboEver);
        e.putInt("customsaved", customMapsSaved);
        e.putInt("armswins", armsWins);
        e.putInt("perfectdodges", perfectDodges);
        e.putInt("bountyclears", bountyClears);
        e.putInt("achunlocked", achUnlocked);
        e.putInt("achclaimed", achClaimed);
        e.putLong("lastdaily", lastDailyDay);
        e.putLong("lastbounty", lastBountyDay);
        e.putInt("dailystreak", dailyStreak);
        e.putInt("custom_slot", customMapSlot);
        String slot0 = customMapData == null ? "" : customMapData;
        customMapSlots[0] = slot0;
        e.putString("custom_map", slot0);
        e.putString("custom_map_1", customMapSlots[1] == null ? "" : customMapSlots[1]);
        e.putString("custom_map_2", customMapSlots[2] == null ? "" : customMapSlots[2]);
        for (int i = 0; i < Weapons.COUNT; i++) {
            e.putBoolean(KEY_WEAPON[i], weaponUnlocked[i]);
            e.putInt(KEY_MASTERY[i], weaponMasteryXp[i]);
        }
        boolean accepted;
        if (durable) {
            long startedNs = System.nanoTime();
            accepted = e.commit();
            Diagnostics diag = Diagnostics.get();
            if (diag.isRecording()) {
                long elapsedMs = Math.min(9999L,
                        Math.max(0L, (System.nanoTime() - startedNs) / 1_000_000L));
                diag.mark("profile_commit_ms_" + elapsedMs);
            }
            if (!accepted) diag.mark("profile_commit_failed");
        } else {
            e.apply();
            accepted = true;
        }
        if (accepted) {
            clearRivalsOnSave = false;
            for (int i = 0; i < RIVAL_COUNT; i++) rivalDirty[i] = false;
        }
    }

    /** Adds coins through the asynchronous routine-save policy. */
    public void addCoins(int n) {
        coins += n;
        if (coins < 0) {
            coins = 0;
        }
        saveAsync();
    }

    /**
     * Applies a finished match's XP and coin reward in one synchronous write.
     * Returns true when the XP award crossed a level boundary.
     *
     * endMatch()/endDraw() used to call addXp(), addCoins() and save(), which
     * wrote the whole profile three times on the render thread. All three
     * methods call commit(), so a result screen could block three times on
     * flash storage. This keeps the durable-write guarantee with one commit.
     */
    public boolean grantMatchRewards(int xpDelta, int coinDelta) {
        int before = level();
        if (xpDelta > 0) {
            xp += xpDelta;
        }
        coins += coinDelta;
        if (coins < 0) {
            coins = 0;
        }
        evaluateAchievements();
        saveDurable();
        return level() > before;
    }
}
