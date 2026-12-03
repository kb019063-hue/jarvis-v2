package com.arena.duelist;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.util.Log;

import java.util.Random;

/**
 * Multi-layered 44.1 kHz SoundPool engine combining heavy cinematic physical
 * foley (saturated sub-bass body impacts, noise-excited forged steel modal
 * blades, realistic ballistic cracks, Karplus-Strong bowstrings, arena early
 * reflections) with modern neon sci-fi synthesis (Doppler plasma hum-whooshes,
 * railgun pulses, crystalline shatters, fighting-game stingers) and arena-wide
 * stereo panning.
 *
 * All 25 compact WAVs are packaged in res/raw so first launch performs zero
 * synthesis, cache writes, or fsync on the UI thread. The deterministic DSP
 * builders remain package-private test fixtures and are the single source from
 * which the checked-in WAV assets are generated.
 */
public final class SoundFx {

    // Core IDs 0..6 preserve exact historical indices for probes and tests.
    public static final int HIT = 0;
    public static final int KO = 1;
    public static final int JUMP = 2;
    public static final int THROW = 3;
    public static final int PICKUP = 4;
    public static final int CLICK = 5;
    public static final int SHIELD = 6;

    // Specialized weapon, elemental, defence and foley families (7..15).
    public static final int SLASH = 7;
    public static final int BLUNT = 8;
    public static final int PARRY = 9;
    public static final int GUNSHOT = 10;
    public static final int LASER = 11;
    public static final int EXPLODE = 12;
    public static final int ZAP = 13;
    public static final int SHATTER = 14;
    public static final int STEP = 15;

    // Expanded weapon, hazard, mechanical and fighting-game stingers (16..24).
    public static final int PLASMA_WHOOSH = 16;
    public static final int BOW = 17;
    public static final int FLAME = 18;
    public static final int HAZARD = 19;
    public static final int RELOAD = 20;
    public static final int COUNTDOWN = 21;
    public static final int GO = 22;
    public static final int VICTORY = 23;
    public static final int DEFEAT = 24;
    public static final int COUNT = 25;

    static final int SAMPLE_RATE = 44100;

    private static final String[] RAW_NAMES = {
            "sfx_hit", "sfx_ko", "sfx_jump", "sfx_throw",
            "sfx_pickup", "sfx_click", "sfx_shield",
            "sfx_slash", "sfx_blunt", "sfx_parry", "sfx_gunshot",
            "sfx_laser", "sfx_explode", "sfx_zap", "sfx_shatter", "sfx_step",
            "sfx_plasma_whoosh", "sfx_bow", "sfx_flame", "sfx_hazard",
            "sfx_reload", "sfx_countdown", "sfx_go", "sfx_victory", "sfx_defeat"
    };

    /**
     * Stream priority per sound ID so high-drama combat impacts, parries, KOs
     * and stingers never get stolen by low-priority footsteps or whooshes.
     */
    private static final int[] PRIORITIES = {
            4, // HIT
            5, // KO
            3, // JUMP
            2, // THROW
            3, // PICKUP
            3, // CLICK
            4, // SHIELD
            4, // SLASH
            4, // BLUNT
            5, // PARRY
            4, // GUNSHOT
            4, // LASER
            5, // EXPLODE
            4, // ZAP
            5, // SHATTER
            1, // STEP
            2, // PLASMA_WHOOSH
            4, // BOW
            4, // FLAME
            3, // HAZARD
            3, // RELOAD
            5, // COUNTDOWN
            5, // GO
            5, // VICTORY
            5  // DEFEAT
    };

    private static SoundPool pool;
    private static final int[] ids = new int[COUNT];
    private static final boolean[] loaded = new boolean[COUNT];
    private static boolean enabled = true;

    public static String rawName(int id) {
        return (id >= 0 && id < COUNT) ? RAW_NAMES[id] : "";
    }

    public static synchronized void init(Context ctx) {
        release();
        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            final SoundPool created = new SoundPool.Builder()
                    .setMaxStreams(20).setAudioAttributes(attrs).build();
            pool = created;
            created.setOnLoadCompleteListener(new SoundPool.OnLoadCompleteListener() {
                @Override
                public void onLoadComplete(SoundPool source, int sampleId, int status) {
                    synchronized (SoundFx.class) {
                        if (source != pool) {
                            return;
                        }
                        for (int i = 0; i < COUNT; i++) {
                            if (ids[i] == sampleId) {
                                loaded[i] = status == 0;
                                if (status != 0) {
                                    Diagnostics.get().mark("sfx_load_failed_" + i);
                                    Log.w("StickDuelist", "SFX sample " + i
                                            + " failed to load (" + status + ")");
                                }
                                return;
                            }
                        }
                    }
                }
            });
            for (int i = 0; i < COUNT; i++) {
                int resourceId = ctx.getResources().getIdentifier(
                        RAW_NAMES[i], "raw", ctx.getPackageName());
                if (resourceId == 0) {
                    Diagnostics.get().mark("sfx_resource_missing_" + i);
                    Log.w("StickDuelist", "Missing packaged SFX sample " + RAW_NAMES[i]);
                    continue;
                }
                ids[i] = created.load(ctx, resourceId, 1);
                if (ids[i] <= 0) {
                    Diagnostics.get().mark("sfx_rejected_" + i);
                    Log.w("StickDuelist", "SoundPool rejected SFX sample " + i);
                }
            }
        } catch (RuntimeException e) {
            Diagnostics.get().mark("sfx_init_failed");
            Log.w("StickDuelist", "Could not initialize sound effects", e);
            release();
        }
    }

    public static synchronized void setEnabled(boolean on) {
        enabled = on;
    }

    public static void play(int id) {
        play(id, 1f, 1f, 0f);
    }

    public static synchronized void play(int id, float volume) {
        play(id, volume, 1f, 0f);
    }

    public static synchronized void play(int id, float volume, float rate) {
        play(id, volume, rate, 0f);
    }

    /**
     * Plays a sample with clamped pitch rate [0.5..2.0], priority-based stream
     * allocation, and arena stereo pan [-1.0..1.0] keeping cross-ear presence
     * so headphones never hard-mute one side.
     */
    public static synchronized void play(int id, float volume, float rate, float pan) {
        if (!enabled || pool == null || id < 0 || id >= COUNT
                || !loaded[id] || ids[id] <= 0) {
            return;
        }
        try {
            float r = Float.isNaN(rate) ? 1f : Math.max(0.5f, Math.min(2f, rate));
            float v = Float.isNaN(volume) ? 0f : Math.max(0f, Math.min(1f, volume));
            float p = Float.isNaN(pan) ? 0f : Math.max(-1f, Math.min(1f, pan));
            float left = Math.max(0f, Math.min(1f, v * (p <= 0f ? 1f : 1f - 0.70f * p)));
            float right = Math.max(0f, Math.min(1f, v * (p >= 0f ? 1f : 1f + 0.70f * p)));
            pool.play(ids[id], left, right, PRIORITIES[id], 0, r);
        } catch (RuntimeException e) {
            Diagnostics.get().mark("sfx_play_failed_" + id);
            Log.w("StickDuelist", "Could not play SFX sample " + id, e);
        }
    }

    public static synchronized void pauseAll() {
        SoundPool p = pool;
        if (p != null) {
            try {
                p.autoPause();
            } catch (RuntimeException e) {
                Log.w("StickDuelist", "Could not pause SoundPool", e);
            }
        }
    }

    public static synchronized void resumeAll() {
        SoundPool p = pool;
        if (p != null) {
            try {
                p.autoResume();
            } catch (RuntimeException e) {
                Log.w("StickDuelist", "Could not resume SoundPool", e);
            }
        }
    }

    public static synchronized void release() {
        SoundPool old = pool;
        pool = null;
        for (int i = 0; i < COUNT; i++) {
            ids[i] = 0;
            loaded[i] = false;
        }
        if (old != null) {
            try {
                old.setOnLoadCompleteListener(null);
                old.release();
            } catch (RuntimeException e) {
                Log.w("StickDuelist", "Could not release SoundPool", e);
            }
        }
    }

    // --------------------------------------------------------- weapon routing

    /** True for neon/plasma/cyber/arcane weapons with sci-fi synth character. */
    public static boolean isSciFiWeapon(int weapon) {
        switch (weapon) {
            case Weapons.ENERGY_BLADE:
            case Weapons.DUAL_SABERS:
            case Weapons.WAND:
            case Weapons.BLINK_DAGGER:
            case Weapons.ICE_STAFF:
            case Weapons.HOVER_BOOTS:
            case Weapons.PORTAL_GUN:
            case Weapons.LASER_GUN:
            case Weapons.SCEPTER:
            case Weapons.TITAN_GAUNTLET:
            case Weapons.LIGHT_WHEELS:
            case Weapons.GRIMOIRE:
            case Weapons.TWINBLADE:
            case Weapons.TONFA:
            case Weapons.WHIP:
            case Weapons.METEOR_STAFF:
            case Weapons.TESLA_COIL:
            case Weapons.VORTEX_BLADE:
                return true;
            default:
                return false;
        }
    }

    /** Primary ranged/throw launch sample for a catalogue weapon. */
    public static int fireSoundFor(int weapon) {
        switch (weapon) {
            case Weapons.PISTOL:
            case Weapons.SNIPER:
                return GUNSHOT;
            case Weapons.BOW:
            case Weapons.CROSSBOW:
            case Weapons.CHAIN_HOOK:
                return BOW;
            case Weapons.FLAMETHROWER:
            case Weapons.ROCKET:
            case Weapons.METEOR_STAFF:
                return FLAME;
            case Weapons.LASER_GUN:
            case Weapons.PORTAL_GUN:
            case Weapons.SCEPTER:
            case Weapons.WAND:
            case Weapons.GRIMOIRE:
            case Weapons.ICE_STAFF:
            case Weapons.ENERGY_BLADE:
            case Weapons.TWINBLADE:
                return LASER;
            case Weapons.TESLA_COIL:
                return ZAP;
            case Weapons.KUNAI:
            case Weapons.SHURIKEN:
            case Weapons.CARDS:
            case Weapons.LIGHT_WHEELS:
            case Weapons.VORTEX_BLADE:
                return SLASH;
            default:
                return THROW;
        }
    }

    /** Natural pitch rate for a ranged/throw launch based on weapon weight. */
    public static float fireRateFor(int weapon) {
        switch (weapon) {
            case Weapons.SNIPER:
                return 0.76f;
            case Weapons.ROCKET:
                return 0.72f;
            case Weapons.BOMB:
            case Weapons.FLAMETHROWER:
                return 0.88f;
            case Weapons.METEOR_STAFF:
                return 0.78f;
            case Weapons.PISTOL:
                return 1.06f;
            case Weapons.CROSSBOW:
                return 1.12f;
            case Weapons.BOW:
                return 0.96f;
            case Weapons.CHAIN_HOOK:
                return 0.82f;
            case Weapons.LASER_GUN:
                return 1.10f;
            case Weapons.PORTAL_GUN:
            case Weapons.SCEPTER:
                return 0.84f;
            case Weapons.KUNAI:
            case Weapons.CARDS:
                return 1.24f;
            default:
                return 1.0f;
        }
    }

    /** Special-skill activation cue matched to the weapon's physical or sci-fi identity. */
    public static int skillSoundFor(int weapon) {
        switch (weapon) {
            case Weapons.TESLA_COIL:
                return ZAP;
            case Weapons.FLAMETHROWER:
            case Weapons.METEOR_STAFF:
            case Weapons.ROCKET:
                return FLAME;
            case Weapons.BOW:
            case Weapons.CROSSBOW:
            case Weapons.CHAIN_HOOK:
                return BOW;
            case Weapons.ENERGY_BLADE:
            case Weapons.TWINBLADE:
            case Weapons.DUAL_SABERS:
            case Weapons.VORTEX_BLADE:
                return PLASMA_WHOOSH;
            case Weapons.LASER_GUN:
            case Weapons.PORTAL_GUN:
            case Weapons.SCEPTER:
            case Weapons.WAND:
            case Weapons.GRIMOIRE:
            case Weapons.HOVER_BOOTS:
            case Weapons.BLINK_DAGGER:
            case Weapons.TONFA:
            case Weapons.TITAN_GAUNTLET:
                return LASER;
            case Weapons.PISTOL:
            case Weapons.SNIPER:
                return GUNSHOT;
            case Weapons.HAMMER:
            case Weapons.GAUNTLETS:
            case Weapons.FLAIL:
            case Weapons.PICKAXE:
            case Weapons.BELL:
            case Weapons.BATTLE_GUITAR:
            case Weapons.WRENCH:
            case Weapons.CHAINSAW:
                return BLUNT;
            case Weapons.ICE_STAFF:
            case Weapons.POTION:
                return SHATTER;
            default:
                return CombatFeel.isBlade(weapon) ? SLASH : THROW;
        }
    }

    /** Graded impact sample for melee, projectile, parry, shield or guard-break contact. */
    public static int impactSoundFor(int weapon, boolean shielded,
                                     boolean shieldBreak, boolean parry) {
        if (parry) return PARRY;
        if (shieldBreak) return SHATTER;
        if (shielded) return SHIELD;
        switch (weapon) {
            case Weapons.TESLA_COIL:
                return ZAP;
            case Weapons.FLAMETHROWER:
                return FLAME;
            case Weapons.LASER_GUN:
            case Weapons.PORTAL_GUN:
            case Weapons.SCEPTER:
            case Weapons.WAND:
            case Weapons.GRIMOIRE:
                return LASER;
            case Weapons.ICE_STAFF:
            case Weapons.POTION:
                return SHATTER;
            case Weapons.BOMB:
            case Weapons.ROCKET:
            case Weapons.METEOR_STAFF:
                return EXPLODE;
            case Weapons.SWORD:
            case Weapons.SPEAR:
            case Weapons.DUAL_SABERS:
            case Weapons.KUNAI:
            case Weapons.ENERGY_BLADE:
            case Weapons.KATANA:
            case Weapons.BLINK_DAGGER:
            case Weapons.SCYTHE:
            case Weapons.SHURIKEN:
            case Weapons.TRIDENT:
            case Weapons.CARDS:
            case Weapons.LIGHT_WHEELS:
            case Weapons.TWINBLADE:
            case Weapons.WHIP:
            case Weapons.VORTEX_BLADE:
                return SLASH;
            case Weapons.HAMMER:
            case Weapons.GAUNTLETS:
            case Weapons.FLAIL:
            case Weapons.PICKAXE:
            case Weapons.NUNCHUCKS:
            case Weapons.CHAINSAW:
            case Weapons.TITAN_GAUNTLET:
            case Weapons.WRENCH:
            case Weapons.TONFA:
            case Weapons.BELL:
            case Weapons.BATTLE_GUITAR:
            case Weapons.HOVER_BOOTS:
                return BLUNT;
            default:
                return HIT;
        }
    }

    /** Swing whoosh sample: magnetic plasma hum-whoosh for neon blades, air-cut for physical. */
    public static int whooshSoundFor(int weapon) {
        switch (weapon) {
            case Weapons.ENERGY_BLADE:
            case Weapons.TWINBLADE:
            case Weapons.DUAL_SABERS:
            case Weapons.WHIP:
            case Weapons.VORTEX_BLADE:
            case Weapons.LIGHT_WHEELS:
                return PLASMA_WHOOSH;
            default:
                return THROW;
        }
    }

    // ------------------------------------------------------------ DSP primitives

    /** Unconditionally stable 2-pole Cytomic TPT state-variable filter. */
    private static final class Svf {
        double ic1eq;
        double ic2eq;
        double lp;
        double bp;
        double hp;

        void step(double v0, double freqHz, double q) {
            double fc = Math.max(20.0, Math.min(SAMPLE_RATE * 0.44, freqHz));
            double g = Math.tan(Math.PI * fc / SAMPLE_RATE);
            double k = 1.0 / Math.max(0.35, q);
            double a1 = 1.0 / (1.0 + g * (g + k));
            double a2 = g * a1;
            double a3 = g * a2;
            double v3 = v0 - ic2eq;
            double v1 = a1 * ic1eq + a2 * v3;
            double v2 = ic2eq + a2 * ic1eq + a3 * v3;
            ic1eq = 2.0 * v1 - ic1eq;
            ic2eq = 2.0 * v2 - ic2eq;
            lp = v2;
            bp = v1;
            hp = v0 - k * v1 - v2;
        }
    }

    /** Paul Kellet economy pink noise filter for natural air, fire and debris texture. */
    private static final class PinkNoise {
        private final Random r;
        private double b0, b1, b2;

        PinkNoise(long seed) {
            this.r = new Random(seed);
        }

        double nextWhite() {
            return r.nextDouble() * 2.0 - 1.0;
        }

        double nextPink() {
            double w = nextWhite();
            b0 = 0.99765 * b0 + w * 0.0990460;
            b1 = 0.96300 * b1 + w * 0.2965164;
            b2 = 0.57000 * b2 + w * 1.0526913;
            return (b0 + b1 + b2 + w * 0.1848) * 0.22;
        }
    }

    /** Asymmetric warm saturation adding even/odd harmonics so bass hits cut on phone speakers. */
    private static double warmSat(double x, double drive) {
        double d = x * drive;
        // Subtle asymmetry produces 2nd harmonic warmth alongside 3rd harmonic punch.
        return Math.tanh(d + 0.14 * d * d) - Math.tanh(0.0);
    }

    /** Smooth anti-click cosine attack and tail release envelope. */
    private static double edgeFade(int i, int n, double attackSec, double releaseSec) {
        double attSamples = Math.max(6.0, SAMPLE_RATE * attackSec);
        double relSamples = Math.max(24.0, SAMPLE_RATE * releaseSec);
        double g = 1.0;
        if (i < attSamples) {
            g *= 0.5 - 0.5 * Math.cos(Math.PI * (i / attSamples));
        }
        int rem = n - 1 - i;
        if (rem < relSamples) {
            g *= 0.5 - 0.5 * Math.cos(Math.PI * (rem / relSamples));
        }
        return g;
    }

    /**
     * Prime-spaced damped early reflections giving impacts, clashes, gunshots
     * and explosions realistic fighting-arena depth instead of dry beep tones.
     */
    private static void addArenaRoom(double[] buf, double wet, double hfDamp) {
        final int[] taps = {317, 577, 947, 1381, 1933};
        final double[] gains = {0.42, -0.33, 0.26, -0.20, 0.14};
        double[] src = new double[buf.length];
        System.arraycopy(buf, 0, src, 0, buf.length);
        double lp = 0.0;
        for (int i = 0; i < buf.length; i++) {
            double refl = 0.0;
            for (int t = 0; t < taps.length; t++) {
                int idx = i - taps[t];
                if (idx >= 0) {
                    refl += src[idx] * gains[t];
                }
            }
            lp += (refl - lp) * hfDamp;
            buf[i] += lp * wet;
        }
    }

    /**
     * DC-blocks, applies click-free edge fades, soft-limits peaks and normalizes
     * to a consistent headroom ceiling (never hard-clips, always starts/ends at 0).
     */
    private static short[] finalizePcm(double[] buf, double targetPeak,
                                       double attackSec, double releaseSec) {
        int n = buf.length;
        // 1-pole high-pass DC blocker (~22 Hz) eliminates asymmetric saturation offset.
        double prevIn = 0.0, prevOut = 0.0;
        double peak = 1e-6;
        for (int i = 0; i < n; i++) {
            double x = buf[i];
            double y = x - prevIn + 0.9968 * prevOut;
            prevIn = x;
            prevOut = y;
            double shaped = Math.tanh(y * 1.08);
            double env = edgeFade(i, n, attackSec, releaseSec);
            buf[i] = shaped * env;
            double a = Math.abs(buf[i]);
            if (a > peak) peak = a;
        }
        double scale = Math.min(1.65, targetPeak / peak);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            double v = Math.max(-0.985, Math.min(0.985, buf[i] * scale));
            out[i] = (short) Math.round(v * 32767.0);
        }
        if (n > 0) {
            out[0] = 0;
            out[n - 1] = 0;
        }
        return out;
    }

    /** Builds a complete RIFF/WAVE 16-bit mono 44.1 kHz byte image for a sound ID. */
    static byte[] buildWav(int id) {
        short[] pcm = build(id);
        int dataBytes = pcm.length * 2;
        byte[] wav = new byte[44 + dataBytes];
        writeAscii(wav, 0, "RIFF");
        writeLe32(wav, 4, 36 + dataBytes);
        writeAscii(wav, 8, "WAVE");
        writeAscii(wav, 12, "fmt ");
        writeLe32(wav, 16, 16);
        writeLe16(wav, 20, 1); // PCM
        writeLe16(wav, 22, 1); // mono
        writeLe32(wav, 24, SAMPLE_RATE);
        writeLe32(wav, 28, SAMPLE_RATE * 2);
        writeLe16(wav, 32, 2);
        writeLe16(wav, 34, 16);
        writeAscii(wav, 36, "data");
        writeLe32(wav, 40, dataBytes);
        int p = 44;
        for (int i = 0; i < pcm.length; i++) {
            short s = pcm[i];
            wav[p++] = (byte) (s & 0xFF);
            wav[p++] = (byte) ((s >>> 8) & 0xFF);
        }
        return wav;
    }

    private static void writeAscii(byte[] b, int off, String s) {
        for (int i = 0; i < s.length(); i++) {
            b[off + i] = (byte) s.charAt(i);
        }
    }

    private static void writeLe16(byte[] b, int off, int v) {
        b[off] = (byte) (v & 0xFF);
        b[off + 1] = (byte) ((v >>> 8) & 0xFF);
    }

    private static void writeLe32(byte[] b, int off, int v) {
        b[off] = (byte) (v & 0xFF);
        b[off + 1] = (byte) ((v >>> 8) & 0xFF);
        b[off + 2] = (byte) ((v >>> 16) & 0xFF);
        b[off + 3] = (byte) ((v >>> 24) & 0xFF);
    }

    // Package-private so the audio format and asset parity can be covered by tests.
    static short[] build(int id) {
        switch (id) {
            case HIT:
                return buildHit();
            case KO:
                return buildKo();
            case JUMP:
                return buildJump();
            case THROW:
                return buildThrow();
            case PICKUP:
                return buildPickup();
            case CLICK:
                return buildClick();
            case SHIELD:
                return buildShield();
            case SLASH:
                return buildSlash();
            case BLUNT:
                return buildBlunt();
            case PARRY:
                return buildParry();
            case GUNSHOT:
                return buildGunshot();
            case LASER:
                return buildLaser();
            case EXPLODE:
                return buildExplode();
            case ZAP:
                return buildZap();
            case SHATTER:
                return buildShatter();
            case STEP:
                return buildStep();
            case PLASMA_WHOOSH:
                return buildPlasmaWhoosh();
            case BOW:
                return buildBow();
            case FLAME:
                return buildFlame();
            case HAZARD:
                return buildHazard();
            case RELOAD:
                return buildReload();
            case COUNTDOWN:
                return buildCountdown();
            case GO:
                return buildGo();
            case VICTORY:
                return buildVictory();
            case DEFEAT:
                return buildDefeat();
            default:
                return buildClick();
        }
    }

    /** 0: Heavy cinematic martial body strike (saturated punch + leather snap + room slap). */
    private static short[] buildHit() {
        int n = (int) (SAMPLE_RATE * 0.21f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(101);
        Svf crunchF = new Svf();
        Svf snapF = new Svf();
        double subP = 0, chestP = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double fSub = 48.0 + 135.0 * Math.exp(-t * 44.0);
            subP += 2.0 * Math.PI * fSub / SAMPLE_RATE;
            chestP += 2.0 * Math.PI * (fSub * 2.02) / SAMPLE_RATE;
            double body = warmSat(Math.sin(subP) * 0.85 + Math.sin(chestP) * 0.34, 1.55)
                    * Math.exp(-t * 16.5) * 0.88;

            double pink = noise.nextPink();
            crunchF.step(pink, 580.0 + 950.0 * Math.exp(-t * 48.0), 1.35);
            double crunch = crunchF.bp * Math.exp(-t * 25.0) * 1.15;

            snapF.step(noise.nextWhite(), 2400.0, 0.9);
            double slap = snapF.bp * Math.exp(-t * 135.0) * 0.95;

            buf[i] = body + crunch + slap;
        }
        addArenaRoom(buf, 0.24, 0.38);
        return finalizePcm(buf, 0.88, 0.0007, 0.022);
    }

    /** 1: Seismic KO finisher (sub-drop + shockwave + warm filtered dark power brass). */
    private static short[] buildKo() {
        int n = (int) (SAMPLE_RATE * 0.72f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(202);
        Svf roarF = new Svf();
        Svf brassF = new Svf();
        double subP = 0, s1 = 0, s2 = 0, s3 = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double fSub = 31.0 + 115.0 * Math.exp(-t * 12.0);
            subP += 2.0 * Math.PI * fSub / SAMPLE_RATE;
            double sub = warmSat(Math.sin(subP) + 0.28 * Math.sin(subP * 2.0), 1.45)
                    * Math.exp(-t * 3.4) * 0.96;

            // Shockwave crack + rolling blast roar
            roarF.step(noise.nextPink(), 160.0 + 2800.0 * Math.exp(-t * 12.0), 0.85);
            double crack = noise.nextWhite() * Math.exp(-t * 115.0) * 0.65;
            double roar = roarF.lp * Math.exp(-t * 4.5) * 1.10;

            // Warm filtered low-brass D2 + A2 + D3 detuned sawtooth swell (zero raw Casio sines)
            s1 = (s1 + 73.42 / SAMPLE_RATE) % 1.0;
            s2 = (s2 + 73.95 / SAMPLE_RATE) % 1.0;
            s3 = (s3 + 110.0 / SAMPLE_RATE) % 1.0;
            double rawSaw = ((s1 * 2.0 - 1.0) + (s2 * 2.0 - 1.0) + 0.7 * (s3 * 2.0 - 1.0)) * 0.35;
            brassF.step(rawSaw, 240.0 + 780.0 * Math.exp(-t * 4.2), 1.1);
            double brassEnv = (1.0 - Math.exp(-t * 45.0)) * Math.exp(-t * 3.8);
            double brass = brassF.lp * brassEnv * 0.42;

            buf[i] = sub + crack + roar + brass;
        }
        addArenaRoom(buf, 0.34, 0.30);
        return finalizePcm(buf, 0.90, 0.0010, 0.065);
    }

    /** 2: Athletic ground push-off + clean cloth/air launch burst (zero 8-bit chirp). */
    private static short[] buildJump() {
        int n = (int) (SAMPLE_RATE * 0.145f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(303);
        Svf airF = new Svf();
        Svf lowAirF = new Svf();
        double pushP = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double u = i / (double) n;
            pushP += 2.0 * Math.PI * (52.0 + 68.0 * Math.exp(-t * 52.0)) / SAMPLE_RATE;
            double push = warmSat(Math.sin(pushP), 1.3) * Math.exp(-t * 42.0) * 0.52;

            double pk = noise.nextPink();
            double arc = Math.sin(Math.PI * Math.pow(u, 0.65));
            airF.step(pk, 480.0 + 1450.0 * Math.pow(u, 0.72), 1.15);
            lowAirF.step(pk, 220.0 + 360.0 * u, 0.9);
            double air = (airF.bp * 0.95 + lowAirF.bp * 0.65) * arc * Math.exp(-u * 1.25);

            buf[i] = push + air;
        }
        return finalizePcm(buf, 0.72, 0.0020, 0.020);
    }

    /** 3: Physical aerodynamic weapon whoosh (dual-band pink-noise shear, zero sine whistle). */
    private static short[] buildThrow() {
        int n = (int) (SAMPLE_RATE * 0.17f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(404);
        Svf bodyF = new Svf();
        Svf edgeF = new Svf();
        for (int i = 0; i < n; i++) {
            double u = i / (double) n;
            double arc = Math.sin(Math.PI * Math.pow(u, 0.58));
            double pk = noise.nextPink();
            bodyF.step(pk, 240.0 + 640.0 * arc, 1.05);
            edgeF.step(noise.nextWhite(), 950.0 + 2350.0 * arc * arc, 1.45);
            double env = arc * Math.exp(-u * 1.05);
            buf[i] = (bodyF.bp * 0.95 + edgeF.bp * 0.52) * env;
        }
        return finalizePcm(buf, 0.74, 0.0030, 0.024);
    }

    /** 4: Sleek holographic neon pickup chord shimmer (warm detuned Rhodes/bell triad). */
    private static short[] buildPickup() {
        int n = (int) (SAMPLE_RATE * 0.34f);
        double[] buf = new double[n];
        final double[] notes = {587.33, 739.99, 880.00, 1174.66}; // D5, F#5, A5, D6
        final double[] onsets = {0.0, 0.032, 0.064, 0.102};
        double[] pa = new double[notes.length];
        double[] pb = new double[notes.length];
        double[] pm = new double[notes.length];
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double sum = 0.0;
            for (int k = 0; k < notes.length; k++) {
                if (t < onsets[k]) continue;
                double dt = t - onsets[k];
                double f = notes[k];
                pa[k] += 2.0 * Math.PI * (f * 0.9982) / SAMPLE_RATE;
                pb[k] += 2.0 * Math.PI * (f * 1.0018) / SAMPLE_RATE;
                pm[k] += 2.0 * Math.PI * (f * 3.0) / SAMPLE_RATE;
                double env = (1.0 - Math.exp(-dt * 260.0)) * Math.exp(-dt * (8.2 - k * 0.65));
                double bell = Math.sin(pm[k]) * Math.exp(-dt * 26.0) * 0.28;
                double tone = (Math.sin(pa[k]) + Math.sin(pb[k])) * 0.5 + bell;
                sum += tone * env * (0.28 + k * 0.03);
            }
            buf[i] = sum;
        }
        addArenaRoom(buf, 0.22, 0.52);
        return finalizePcm(buf, 0.76, 0.0012, 0.034);
    }

    /** 5: Crisp tactile modern UI micro-click (short woody/glassy switch, zero sonar ping). */
    private static short[] buildClick() {
        int n = (int) (SAMPLE_RATE * 0.036f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(505);
        Svf tickF = new Svf();
        double pBody = 0, pHi = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            pBody += 2.0 * Math.PI * (240.0 + 180.0 * Math.exp(-t * 240.0)) / SAMPLE_RATE;
            pHi += 2.0 * Math.PI * 1680.0 / SAMPLE_RATE;
            tickF.step(noise.nextWhite(), 3100.0, 1.4);
            double body = Math.sin(pBody) * Math.exp(-t * 145.0) * 0.48;
            double click = (Math.sin(pHi) * 0.34 + tickF.bp * 0.85) * Math.exp(-t * 240.0);
            buf[i] = body + click;
        }
        return finalizePcm(buf, 0.68, 0.0004, 0.006);
    }

    /** 6: Kinetic neon energy-barrier deflection (tight absorption thump + hexagonal ring). */
    private static short[] buildShield() {
        int n = (int) (SAMPLE_RATE * 0.23f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(606);
        Svf fieldF = new Svf();
        double subP = 0, c1 = 0, c2 = 0, mod = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            subP += 2.0 * Math.PI * (64.0 + 110.0 * Math.exp(-t * 48.0)) / SAMPLE_RATE;
            double thud = warmSat(Math.sin(subP), 1.4) * Math.exp(-t * 24.0) * 0.68;

            double f = 420.0 + 210.0 * Math.exp(-t * 26.0);
            mod += 2.0 * Math.PI * (f * 2.0) / SAMPLE_RATE;
            c1 += 2.0 * Math.PI * f / SAMPLE_RATE;
            c2 += 2.0 * Math.PI * (f * 1.498) / SAMPLE_RATE;
            double hex = (Math.sin(c1 + Math.sin(mod) * 0.9 * Math.exp(-t * 22.0)) * 0.55
                    + Math.sin(c2) * 0.32) * Math.exp(-t * 13.5);

            fieldF.step(noise.nextWhite(), 2200.0 + 1800.0 * Math.exp(-t * 30.0), 1.8);
            double spark = fieldF.bp * Math.exp(-t * 36.0) * 0.65;

            buf[i] = thud + hex * 0.58 + spark;
        }
        addArenaRoom(buf, 0.22, 0.45);
        return finalizePcm(buf, 0.82, 0.0008, 0.024);
    }

    /** 7: Razor-sharp forged steel slice (velocity air swipe + steel shear + meaty cut). */
    private static short[] buildSlash() {
        int n = (int) (SAMPLE_RATE * 0.25f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(707);
        Svf swipeF = new Svf();
        Svf biteF = new Svf();
        final double[] modes = {980.0, 1645.0, 2610.0, 3890.0, 5340.0, 6920.0};
        final double[] decays = {15.0, 18.0, 23.0, 29.0, 36.0, 46.0};
        final double[] amps = {0.16, 0.19, 0.17, 0.13, 0.09, 0.06};
        double[] ph = new double[modes.length];
        double cutP = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double pk = noise.nextPink();
            // Fast razor air-tear sweeping down through mid-highs
            swipeF.step(pk, 900.0 + 4200.0 * Math.exp(-t * 26.0), 1.6);
            double airTear = swipeF.bp * Math.exp(-t * 20.0) * 1.15;

            // Sharp blade-edge metallic transient
            biteF.step(noise.nextWhite(), 4400.0, 1.3);
            double edgeBite = biteF.hp * Math.exp(-t * 68.0) * 0.72;

            // Forged steel resonant shear with subtle pitch bend
            double steel = 0.0;
            double glide = 1.0 + 0.045 * Math.exp(-t * 65.0);
            for (int m = 0; m < modes.length; m++) {
                ph[m] += 2.0 * Math.PI * modes[m] * glide / SAMPLE_RATE;
                steel += Math.sin(ph[m]) * Math.exp(-t * decays[m]) * amps[m];
            }

            // Meaty contact thump right behind the edge
            cutP += 2.0 * Math.PI * (56.0 + 135.0 * Math.exp(-t * 48.0)) / SAMPLE_RATE;
            double meat = warmSat(Math.sin(cutP), 1.45) * Math.exp(-t * 22.0) * 0.62;

            buf[i] = airTear + edgeBite + steel * 0.78 + meat;
        }
        addArenaRoom(buf, 0.24, 0.42);
        return finalizePcm(buf, 0.86, 0.0006, 0.025);
    }

    /** 8: Bone-crushing heavy hammer/iron slam (seismic sub + iron crunch + stone grit). */
    private static short[] buildBlunt() {
        int n = (int) (SAMPLE_RATE * 0.29f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(808);
        Svf crunchF = new Svf();
        Svf gritF = new Svf();
        double subP = 0, m1 = 0, m2 = 0, m3 = 0, m4 = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double fSub = 36.0 + 98.0 * Math.exp(-t * 32.0);
            subP += 2.0 * Math.PI * fSub / SAMPLE_RATE;
            double sub = warmSat(Math.sin(subP) + 0.35 * Math.sin(subP * 2.0), 1.65)
                    * Math.exp(-t * 11.0) * 0.98;

            // Dense low-mid crunch (not hollow sine bucket)
            crunchF.step(noise.nextPink(), 260.0 + 740.0 * Math.exp(-t * 34.0), 1.1);
            double crunch = crunchF.bp * Math.exp(-t * 18.0) * 1.15;

            // Short damped forged-iron weight
            m1 += 2.0 * Math.PI * 286.0 / SAMPLE_RATE;
            m2 += 2.0 * Math.PI * 468.0 / SAMPLE_RATE;
            m3 += 2.0 * Math.PI * 742.0 / SAMPLE_RATE;
            m4 += 2.0 * Math.PI * 1190.0 / SAMPLE_RATE;
            double iron = (Math.sin(m1) * 0.22 + Math.sin(m2) * 0.16
                    + Math.sin(m3) * 0.11 + Math.sin(m4) * 0.07) * Math.exp(-t * 34.0);

            gritF.step(noise.nextWhite(), 1400.0, 0.9);
            double grit = gritF.bp * Math.exp(-t * 48.0) * 0.62;

            buf[i] = sub + crunch + iron + grit;
        }
        addArenaRoom(buf, 0.28, 0.34);
        return finalizePcm(buf, 0.88, 0.0008, 0.028);
    }

    /** 9: Iconic forged-steel sword clash & Perfect Parry (beating steel body + bright spark). */
    private static short[] buildParry() {
        int n = (int) (SAMPLE_RATE * 0.38f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(909);
        Svf sparkF = new Svf();
        // Rich forged-steel modal bank with twin-blade beating pairs + solid lower body
        final double[] modes = {860.0, 1408.0, 1419.0, 2285.0, 2301.0, 3560.0, 5140.0, 6820.0};
        final double[] decays = {10.5, 7.6, 8.1, 10.2, 10.8, 14.5, 20.0, 28.0};
        final double[] amps = {0.20, 0.21, 0.19, 0.18, 0.15, 0.13, 0.09, 0.06};
        double[] ph = new double[modes.length];
        double lockP = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double ring = 0.0;
            double ping = 1.0 + 0.028 * Math.exp(-t * 110.0);
            for (int m = 0; m < modes.length; m++) {
                ph[m] += 2.0 * Math.PI * modes[m] * ping / SAMPLE_RATE;
                ring += Math.sin(ph[m]) * Math.exp(-t * decays[m]) * amps[m];
            }
            // Instantaneous steel-on-steel spark transient
            sparkF.step(noise.nextWhite(), 4600.0, 1.1);
            double spark = sparkF.hp * Math.exp(-t * 95.0) * 0.92;

            // Dramatic hilt lock-up weight so parry feels powerful, not tinny
            lockP += 2.0 * Math.PI * (96.0 + 180.0 * Math.exp(-t * 70.0)) / SAMPLE_RATE;
            double weight = warmSat(Math.sin(lockP), 1.35) * Math.exp(-t * 32.0) * 0.42;

            buf[i] = ring + spark + weight;
        }
        addArenaRoom(buf, 0.30, 0.46);
        return finalizePcm(buf, 0.88, 0.0005, 0.038);
    }

    /** 10: Realistic punchy ballistic gunshot (broadband crack + chest punch + arena slapback). */
    private static short[] buildGunshot() {
        int n = (int) (SAMPLE_RATE * 0.28f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(1010);
        Svf blastF = new Svf();
        Svf crackF = new Svf();
        double punchP = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            // Instantaneous broadband supersonic crack (ZERO sine whistle!)
            double w = noise.nextWhite();
            crackF.step(w, 2600.0 + 3400.0 * Math.exp(-t * 180.0), 0.85);
            double crack = (w * 0.55 + crackF.hp * 0.85) * Math.exp(-t * 130.0) * 1.15;

            // Tight saturated chamber chest punch
            punchP += 2.0 * Math.PI * (62.0 + 145.0 * Math.exp(-t * 62.0)) / SAMPLE_RATE;
            double punch = warmSat(Math.sin(punchP) + 0.3 * Math.sin(punchP * 2.0), 1.65)
                    * Math.exp(-t * 25.0) * 0.86;

            // Propellant mid-low blast decaying into room tail
            blastF.step(noise.nextPink(), 320.0 + 2600.0 * Math.exp(-t * 24.0), 0.75);
            double blast = blastF.lp * Math.exp(-t * 17.5) * 1.05;

            buf[i] = crack + punch + blast;
        }
        addArenaRoom(buf, 0.36, 0.36);
        return finalizePcm(buf, 0.88, 0.0004, 0.032);
    }

    /** 11: Modern sci-fi railgun / plasma pulse (tight discharge snap + detuned pulse + kick). */
    private static short[] buildLaser() {
        int n = (int) (SAMPLE_RATE * 0.21f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(1111);
        Svf pulseF = new Svf();
        Svf sizzleF = new Svf();
        double s1 = 0, s2 = 0, modP = 0, kickP = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            // Fast tight plasma drop (high energy, not cartoon toy ray-gun)
            double f = 148.0 + 1120.0 * Math.exp(-t * 42.0);
            s1 = (s1 + f / SAMPLE_RATE) % 1.0;
            s2 = (s2 + (f * 1.012) / SAMPLE_RATE) % 1.0;
            modP += 2.0 * Math.PI * (f * 3.0) / SAMPLE_RATE;
            double raw = ((s1 * 2.0 - 1.0) + (s2 * 2.0 - 1.0)) * 0.45
                    + Math.sin(modP) * 0.32 * Math.exp(-t * 26.0);
            pulseF.step(raw, 420.0 + 3600.0 * Math.exp(-t * 24.0), 1.85);
            double beam = warmSat(pulseF.lp, 1.35) * Math.exp(-t * 14.5) * 0.78;

            kickP += 2.0 * Math.PI * (58.0 + 185.0 * Math.exp(-t * 55.0)) / SAMPLE_RATE;
            double kick = warmSat(Math.sin(kickP), 1.4) * Math.exp(-t * 22.0) * 0.62;

            sizzleF.step(noise.nextWhite(), 4800.0, 1.2);
            double sizzle = sizzleF.hp * Math.exp(-t * 42.0) * 0.55;

            buf[i] = beam + kick + sizzle;
        }
        addArenaRoom(buf, 0.22, 0.48);
        return finalizePcm(buf, 0.84, 0.0006, 0.022);
    }

    /** 12: Massive cinematic fireball detonation (crack + deep sub + roaring fire + debris). */
    private static short[] buildExplode() {
        int n = (int) (SAMPLE_RATE * 0.62f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(1212);
        Random r = new Random(12129);
        Svf fireF = new Svf();
        Svf debrisF = new Svf();
        double subP = 0;
        double debrisEnv = 0.0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double fSub = 27.0 + 88.0 * Math.exp(-t * 14.0);
            subP += 2.0 * Math.PI * fSub / SAMPLE_RATE;
            double sub = warmSat(Math.sin(subP) + 0.32 * Math.sin(subP * 2.0), 1.55)
                    * Math.exp(-t * 4.4) * 0.98;

            // Sharp blast shockwave front
            double shock = noise.nextWhite() * Math.exp(-t * 90.0) * 0.78;

            // Sweeping low-pass roaring fireball turbulence
            fireF.step(noise.nextPink(), 110.0 + 2400.0 * Math.exp(-t * 8.5), 0.85);
            double roar = fireF.lp * Math.exp(-t * 4.8) * 1.25;

            // Natural bandpass-filtered fiery debris bursts (never 1-sample clicks!)
            if (i % 180 == 0 && t > 0.025 && t < 0.42 && r.nextDouble() > 0.74) {
                debrisEnv = Math.min(1.0, debrisEnv + 0.45 + 0.55 * r.nextDouble());
            }
            debrisEnv *= 0.988;
            debrisF.step(noise.nextWhite(), 1250.0 + 900.0 * Math.exp(-t * 5.0), 1.4);
            double debris = debrisF.bp * debrisEnv * Math.exp(-t * 4.0) * 0.42;

            buf[i] = sub + shock + roar + debris;
        }
        addArenaRoom(buf, 0.36, 0.28);
        return finalizePcm(buf, 0.90, 0.0007, 0.055);
    }

    /** 13: Crisp high-voltage Tesla / plasma arc discharge (micro-arc crackle + hum). */
    private static short[] buildZap() {
        int n = (int) (SAMPLE_RATE * 0.26f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(1313);
        Random r = new Random(13139);
        Svf arcF = new Svf();
        Svf snapF = new Svf();
        double humP = 0, modP = 0;
        double sparkEnv = 1.0;
        double arcFreq = 2600.0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            if (i % 130 == 0 && r.nextDouble() > 0.42) {
                sparkEnv = 0.55 + 0.45 * r.nextDouble();
                arcFreq = 1800.0 + r.nextDouble() * 3200.0;
            }
            sparkEnv *= 0.992;

            // 120 Hz + 240 Hz resonant transformer arc buzz (grounded, not mosquito vibrato)
            humP += 2.0 * Math.PI * 120.0 / SAMPLE_RATE;
            modP += 2.0 * Math.PI * 360.0 / SAMPLE_RATE;
            double hum = warmSat(Math.sin(humP) * 0.5 + Math.sin(modP) * 0.35, 1.8)
                    * (0.35 + 0.65 * sparkEnv) * Math.exp(-t * 10.5) * 0.48;

            arcF.step(noise.nextWhite(), arcFreq, 2.2);
            snapF.step(noise.nextWhite(), 5400.0, 1.1);
            double crackle = (arcF.bp * 1.10 + snapF.hp * 0.62)
                    * sparkEnv * Math.exp(-t * 11.5);

            buf[i] = hum + crackle;
        }
        addArenaRoom(buf, 0.22, 0.52);
        return finalizePcm(buf, 0.84, 0.0006, 0.024);
    }

    /** 14: Authentic crystalline glass / ice / energy-shield shatter (14 staggered micro-shards). */
    private static short[] buildShatter() {
        int n = (int) (SAMPLE_RATE * 0.34f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(1414);
        Random r = new Random(14149);
        Svf burstF = new Svf();

        final int shardCount = 14;
        final double[] onsets = new double[shardCount];
        final double[] freqs = new double[shardCount];
        final double[] decays = new double[shardCount];
        final double[] amps = new double[shardCount];
        final double[] ph = new double[shardCount];
        for (int k = 0; k < shardCount; k++) {
            onsets[k] = k == 0 ? 0.0 : (0.004 + k * 0.011 + r.nextDouble() * 0.009);
            freqs[k] = 2200.0 + r.nextDouble() * 5400.0;
            decays[k] = 28.0 + r.nextDouble() * 34.0;
            amps[k] = 0.09 + r.nextDouble() * 0.11;
        }

        double crackP = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            // Initial fracture crunch
            crackP += 2.0 * Math.PI * (78.0 + 210.0 * Math.exp(-t * 58.0)) / SAMPLE_RATE;
            double crack = warmSat(Math.sin(crackP), 1.45) * Math.exp(-t * 30.0) * 0.52;

            burstF.step(noise.nextWhite(), 3800.0 + 2600.0 * Math.exp(-t * 32.0), 1.0);
            double burst = burstF.hp * Math.exp(-t * 34.0) * 0.78;

            // Staggered glass/crystal shard pings with slight downward thermal/spin detune
            double shards = 0.0;
            for (int k = 0; k < shardCount; k++) {
                if (t >= onsets[k]) {
                    double dt = t - onsets[k];
                    double f = freqs[k] * (1.0 - 0.02 * Math.min(1.0, dt * 8.0));
                    ph[k] += 2.0 * Math.PI * f / SAMPLE_RATE;
                    double env = (1.0 - Math.exp(-dt * 600.0)) * Math.exp(-dt * decays[k]);
                    shards += (Math.sin(ph[k]) + 0.35 * Math.sin(ph[k] * 2.71)) * env * amps[k];
                }
            }

            buf[i] = crack + burst + shards;
        }
        addArenaRoom(buf, 0.28, 0.56);
        return finalizePcm(buf, 0.85, 0.0005, 0.032);
    }

    /** 15: Grounded boot plant / hard landing thud + subtle arena grit scuff. */
    private static short[] buildStep() {
        int n = (int) (SAMPLE_RATE * 0.095f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(1515);
        Svf gritF = new Svf();
        double thudP = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            thudP += 2.0 * Math.PI * (52.0 + 115.0 * Math.exp(-t * 68.0)) / SAMPLE_RATE;
            double thud = warmSat(Math.sin(thudP) + 0.3 * Math.sin(thudP * 2.0), 1.45)
                    * Math.exp(-t * 36.0) * 0.78;

            gritF.step(noise.nextPink(), 620.0 + 980.0 * Math.exp(-t * 45.0), 1.1);
            double scuff = gritF.bp * Math.exp(-t * 44.0) * 0.68;

            buf[i] = thud + scuff;
        }
        return finalizePcm(buf, 0.76, 0.0010, 0.014);
    }

    /** 16: Authentic neon/energy-blade Doppler magnetic hum-whoosh (replaces pew-pew on swings). */
    private static short[] buildPlasmaWhoosh() {
        int n = (int) (SAMPLE_RATE * 0.22f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(1616);
        Svf humF = new Svf();
        Svf airF = new Svf();
        double s1 = 0, s2 = 0, subP = 0;
        for (int i = 0; i < n; i++) {
            double u = i / (double) n;
            double arc = Math.sin(Math.PI * Math.pow(u, 0.64));
            // Classic Doppler pitch swell on detuned warm pulse/saw hum
            double f = 112.0 + 54.0 * arc;
            s1 = (s1 + f / SAMPLE_RATE) % 1.0;
            s2 = (s2 + (f * 1.009) / SAMPLE_RATE) % 1.0;
            subP += 2.0 * Math.PI * (f * 0.5) / SAMPLE_RATE;
            double raw = ((s1 * 2.0 - 1.0) + (s2 * 2.0 - 1.0)) * 0.42 + Math.sin(subP) * 0.28;
            humF.step(raw, 280.0 + 1350.0 * arc * arc, 2.1);

            airF.step(noise.nextPink(), 620.0 + 1850.0 * arc, 1.3);
            double env = arc * Math.exp(-u * 0.85);
            buf[i] = (warmSat(humF.lp, 1.35) * 0.78 + airF.bp * 0.42) * env;
        }
        return finalizePcm(buf, 0.76, 0.0040, 0.028);
    }

    /** 17: Taut bowstring / crossbow twang (Karplus-Strong plucked string + arrow air zip). */
    private static short[] buildBow() {
        int n = (int) (SAMPLE_RATE * 0.19f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(1717);
        Svf zipF = new Svf();

        // Karplus-Strong plucked string tuned to ~168 Hz
        int delayLen = (int) (SAMPLE_RATE / 168.0);
        double[] ring = new double[delayLen];
        for (int k = 0; k < delayLen; k++) {
            ring[k] = noise.nextPink() * 1.2;
        }
        int idx = 0;
        double riserP = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double cur = ring[idx];
            double next = ring[(idx + 1) % delayLen];
            double filtered = 0.985 * 0.5 * (cur + next);
            ring[idx] = filtered;
            idx = (idx + 1) % delayLen;

            // Wooden riser thump
            riserP += 2.0 * Math.PI * (110.0 + 95.0 * Math.exp(-t * 65.0)) / SAMPLE_RATE;
            double wood = Math.sin(riserP) * Math.exp(-t * 42.0) * 0.44;

            // Arrow fletching air zip
            zipF.step(noise.nextWhite(), 2200.0 + 2600.0 * Math.exp(-t * 36.0), 1.8);
            double zip = zipF.bp * Math.exp(-t * 30.0) * 0.72;

            buf[i] = cur * Math.exp(-t * 8.5) * 0.92 + wood + zip;
        }
        addArenaRoom(buf, 0.18, 0.42);
        return finalizePcm(buf, 0.80, 0.0008, 0.022);
    }

    /** 18: Roaring pyro ignition & torch blast (surging flame boom + turbulent fire). */
    private static short[] buildFlame() {
        int n = (int) (SAMPLE_RATE * 0.30f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(1818);
        Random r = new Random(18189);
        Svf roarF = new Svf();
        Svf hissF = new Svf();
        double boomP = 0;
        double popEnv = 0.0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double u = i / (double) n;
            double surge = (1.0 - Math.exp(-t * 42.0)) * Math.exp(-t * 5.8);

            boomP += 2.0 * Math.PI * (64.0 + 72.0 * Math.exp(-t * 18.0)) / SAMPLE_RATE;
            double boom = warmSat(Math.sin(boomP), 1.4) * Math.exp(-t * 14.0) * 0.56;

            double pk = noise.nextPink();
            roarF.step(pk, 220.0 + 980.0 * surge, 0.95);
            hissF.step(noise.nextWhite(), 1800.0 + 2200.0 * (1.0 - u), 1.1);

            if (i % 210 == 0 && r.nextDouble() > 0.72) {
                popEnv = Math.min(1.0, popEnv + 0.5 + 0.5 * r.nextDouble());
            }
            popEnv *= 0.985;

            buf[i] = boom + roarF.bp * surge * 1.25 + hissF.bp * (0.28 + 0.45 * popEnv) * surge;
        }
        addArenaRoom(buf, 0.22, 0.34);
        return finalizePcm(buf, 0.82, 0.0020, 0.035);
    }

    /** 19: Searing lava / acid / spike hazard burn sizzle & crunch. */
    private static short[] buildHazard() {
        int n = (int) (SAMPLE_RATE * 0.24f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(1919);
        Svf sizzleF = new Svf();
        Svf searF = new Svf();
        double lowP = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            lowP += 2.0 * Math.PI * (82.0 + 78.0 * Math.exp(-t * 26.0)) / SAMPLE_RATE;
            double boil = warmSat(Math.sin(lowP) + 0.35 * Math.sin(lowP * 2.0), 1.6)
                    * Math.exp(-t * 14.0) * 0.62;

            sizzleF.step(noise.nextPink(), 2100.0 + 1700.0 * Math.exp(-t * 14.0), 1.2);
            searF.step(noise.nextPink(), 680.0 + 480.0 * Math.sin(t * 70.0), 1.5);
            double env = (1.0 - Math.exp(-t * 140.0)) * Math.exp(-t * 10.5);

            buf[i] = boil + (sizzleF.bp * 0.68 + searF.bp * 0.96) * env;
        }
        return finalizePcm(buf, 0.80, 0.0010, 0.026);
    }

    /** 20: Crisp tactical mechanical magazine lock / bolt rack double-click. */
    private static short[] buildReload() {
        int n = (int) (SAMPLE_RATE * 0.16f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(2020);
        Svf f1 = new Svf();
        Svf f2 = new Svf();
        double p1 = 0, p2 = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double s = 0.0;
            // First mechanical seat "clack" at t=0
            p1 += 2.0 * Math.PI * 1180.0 / SAMPLE_RATE;
            f1.step(noise.nextWhite(), 2400.0, 2.2);
            s += (Math.sin(p1) * 0.35 + f1.bp * 0.85) * Math.exp(-t * 130.0);

            // Second crisp steel bolt "CHK!" at t=0.068s
            if (t >= 0.068) {
                double dt = t - 0.068;
                p2 += 2.0 * Math.PI * 2380.0 / SAMPLE_RATE;
                f2.step(noise.nextWhite(), 4100.0, 2.4);
                s += (Math.sin(p2) * 0.38 + f2.bp * 1.05) * Math.exp(-dt * 115.0);
            }
            buf[i] = s;
        }
        return finalizePcm(buf, 0.76, 0.0005, 0.015);
    }

    /** 21: Fighting-game countdown pulse ("3... 2... 1..."). */
    private static short[] buildCountdown() {
        int n = (int) (SAMPLE_RATE * 0.18f);
        double[] buf = new double[n];
        Svf synthF = new Svf();
        double s1 = 0, s2 = 0, s3 = 0, subP = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            // Tight punchy D4 (293.66) + A4 (440) power pulse
            s1 = (s1 + 293.66 / SAMPLE_RATE) % 1.0;
            s2 = (s2 + 295.10 / SAMPLE_RATE) % 1.0;
            s3 = (s3 + 440.00 / SAMPLE_RATE) % 1.0;
            double raw = ((s1 * 2.0 - 1.0) + (s2 * 2.0 - 1.0) + 0.65 * (s3 * 2.0 - 1.0)) * 0.36;
            synthF.step(raw, 650.0 + 2600.0 * Math.exp(-t * 26.0), 1.5);
            subP += 2.0 * Math.PI * (73.42 + 90.0 * Math.exp(-t * 55.0)) / SAMPLE_RATE;
            double kick = Math.sin(subP) * Math.exp(-t * 32.0) * 0.45;
            buf[i] = synthF.lp * Math.exp(-t * 14.0) * 0.90 + kick;
        }
        addArenaRoom(buf, 0.24, 0.48);
        return finalizePcm(buf, 0.80, 0.0008, 0.022);
    }

    /** 22: Driving arena fight-start horn/gong sting ("FIGHT!"). */
    private static short[] buildGo() {
        int n = (int) (SAMPLE_RATE * 0.40f);
        double[] buf = new double[n];
        PinkNoise noise = new PinkNoise(2222);
        Svf hornF = new Svf();
        final double[] notes = {293.66, 440.00, 587.33, 880.00}; // D4 A4 D5 A5 power chord
        double[] s = new double[notes.length];
        double subP = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double raw = 0.0;
            for (int k = 0; k < notes.length; k++) {
                s[k] = (s[k] + notes[k] / SAMPLE_RATE) % 1.0;
                raw += (s[k] * 2.0 - 1.0) * (0.30 - k * 0.03);
            }
            hornF.step(raw, 800.0 + 3800.0 * Math.exp(-t * 10.0), 1.35);
            double chord = warmSat(hornF.lp, 1.35) * Math.exp(-t * 5.8) * 0.82;

            subP += 2.0 * Math.PI * (54.0 + 130.0 * Math.exp(-t * 35.0)) / SAMPLE_RATE;
            double punch = warmSat(Math.sin(subP), 1.5) * Math.exp(-t * 14.0) * 0.72;
            double crash = noise.nextWhite() * Math.exp(-t * 45.0) * 0.36;

            buf[i] = chord + punch + crash;
        }
        addArenaRoom(buf, 0.34, 0.46);
        return finalizePcm(buf, 0.86, 0.0008, 0.042);
    }

    /** 23: Triumphant cyber-arena rising victory fanfare (stacked Dmaj9 brass/synth swell). */
    private static short[] buildVictory() {
        int n = (int) (SAMPLE_RATE * 0.72f);
        double[] buf = new double[n];
        Svf padF = new Svf();
        final double[] notes = {293.66, 440.00, 587.33, 739.99, 880.00, 1174.66};
        final double[] onsets = {0.0, 0.0, 0.06, 0.13, 0.20, 0.27};
        double[] sa = new double[notes.length];
        double[] sb = new double[notes.length];
        double subP = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double raw = 0.0;
            for (int k = 0; k < notes.length; k++) {
                if (t < onsets[k]) continue;
                double dt = t - onsets[k];
                sa[k] = (sa[k] + (notes[k] * 0.9975) / SAMPLE_RATE) % 1.0;
                sb[k] = (sb[k] + (notes[k] * 1.0025) / SAMPLE_RATE) % 1.0;
                double env = (1.0 - Math.exp(-dt * 95.0)) * Math.exp(-dt * 2.8);
                raw += ((sa[k] * 2.0 - 1.0) + (sb[k] * 2.0 - 1.0)) * 0.14 * env;
            }
            padF.step(raw, 700.0 + 3200.0 * (1.0 - Math.exp(-t * 8.0)) * Math.exp(-t * 1.4), 1.15);
            subP += 2.0 * Math.PI * (73.42 + 60.0 * Math.exp(-t * 25.0)) / SAMPLE_RATE;
            double sub = warmSat(Math.sin(subP), 1.3) * Math.exp(-t * 4.5) * 0.48;
            buf[i] = padF.lp * 0.95 + sub;
        }
        addArenaRoom(buf, 0.34, 0.44);
        return finalizePcm(buf, 0.84, 0.0012, 0.075);
    }

    /** 24: Heavy dramatic dark minor defeat drop (descending D-minor brass/sub cadence). */
    private static short[] buildDefeat() {
        int n = (int) (SAMPLE_RATE * 0.62f);
        double[] buf = new double[n];
        Svf padF = new Svf();
        // Descending minor motif: D4 -> C4 -> Bb3 -> A3 over low D2 drone
        final double[] stepFreqs = {293.66, 261.63, 233.08, 220.00};
        final double[] stepTimes = {0.0, 0.12, 0.24, 0.36};
        double sLead = 0, sDet = 0, sBass = 0, subP = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double f = stepFreqs[0];
            double localDt = t;
            for (int k = stepTimes.length - 1; k >= 0; k--) {
                if (t >= stepTimes[k]) {
                    f = stepFreqs[k];
                    localDt = t - stepTimes[k];
                    break;
                }
            }
            sLead = (sLead + f / SAMPLE_RATE) % 1.0;
            sDet = (sDet + (f * 1.006) / SAMPLE_RATE) % 1.0;
            sBass = (sBass + 73.42 / SAMPLE_RATE) % 1.0;
            double noteEnv = (1.0 - Math.exp(-localDt * 120.0)) * Math.exp(-localDt * 4.2);
            double raw = ((sLead * 2.0 - 1.0) + (sDet * 2.0 - 1.0)) * 0.28 * noteEnv
                    + (sBass * 2.0 - 1.0) * 0.32 * Math.exp(-t * 2.8);
            padF.step(raw, 340.0 + 1150.0 * Math.exp(-t * 2.8), 1.25);

            subP += 2.0 * Math.PI * (52.0 + 48.0 * Math.exp(-t * 16.0)) / SAMPLE_RATE;
            double sub = warmSat(Math.sin(subP), 1.4) * Math.exp(-t * 4.0) * 0.56;
            buf[i] = padF.lp * 0.92 + sub;
        }
        addArenaRoom(buf, 0.32, 0.34);
        return finalizePcm(buf, 0.82, 0.0012, 0.070);
    }

    private SoundFx() {
    }
}
