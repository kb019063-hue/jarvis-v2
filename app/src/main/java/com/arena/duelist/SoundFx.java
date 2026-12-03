package com.arena.duelist;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.util.Log;

import java.util.Random;

/**
 * Multi-layered 44.1 kHz SoundPool engine combining heavy cinematic physical
 * foley (sub-bass body hits, forged-steel modal blade rings, anvil crunches,
 * ballistic cracks, roaring detonations) with neon sci-fi FM synthesis (plasma
 * chirps, energy barriers, high-voltage arcs, shimmer triads) and arena-wide
 * stereo panning.
 *
 * All 16 compact WAVs are packaged in res/raw so first launch performs zero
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
    public static final int COUNT = 16;

    static final int SAMPLE_RATE = 44100;

    private static final String[] RAW_NAMES = {
            "sfx_hit", "sfx_ko", "sfx_jump", "sfx_throw",
            "sfx_pickup", "sfx_click", "sfx_shield",
            "sfx_slash", "sfx_blunt", "sfx_parry", "sfx_gunshot",
            "sfx_laser", "sfx_explode", "sfx_zap", "sfx_shatter", "sfx_step"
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
                    .setMaxStreams(14).setAudioAttributes(attrs).build();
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
     * Plays a sample with clamped pitch rate [0.5..2.0] and arena stereo pan
     * [-1.0..1.0], keeping cross-ear presence so headphones never hard-mute one
     * side.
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
            pool.play(ids[id], left, right, 1, 0, r);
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
            case Weapons.CROSSBOW:
            case Weapons.CHAIN_HOOK:
            case Weapons.ROCKET:
                return GUNSHOT;
            case Weapons.LASER_GUN:
            case Weapons.PORTAL_GUN:
            case Weapons.SCEPTER:
            case Weapons.WAND:
            case Weapons.GRIMOIRE:
            case Weapons.METEOR_STAFF:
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
                return 0.78f;
            case Weapons.ROCKET:
                return 0.68f;
            case Weapons.BOMB:
            case Weapons.FLAMETHROWER:
                return 0.74f;
            case Weapons.PISTOL:
                return 1.06f;
            case Weapons.CROSSBOW:
            case Weapons.BOW:
                return 1.18f;
            case Weapons.LASER_GUN:
                return 1.12f;
            case Weapons.PORTAL_GUN:
            case Weapons.SCEPTER:
                return 0.84f;
            case Weapons.KUNAI:
            case Weapons.CARDS:
                return 1.28f;
            default:
                return 1.0f;
        }
    }

    /** Special-skill activation cue matched to the weapon's physical or sci-fi identity. */
    public static int skillSoundFor(int weapon) {
        switch (weapon) {
            case Weapons.TESLA_COIL:
                return ZAP;
            case Weapons.ENERGY_BLADE:
            case Weapons.TWINBLADE:
            case Weapons.LASER_GUN:
            case Weapons.PORTAL_GUN:
            case Weapons.SCEPTER:
            case Weapons.WAND:
            case Weapons.GRIMOIRE:
            case Weapons.METEOR_STAFF:
            case Weapons.HOVER_BOOTS:
            case Weapons.BLINK_DAGGER:
            case Weapons.TONFA:
            case Weapons.TITAN_GAUNTLET:
                return LASER;
            case Weapons.PISTOL:
            case Weapons.SNIPER:
            case Weapons.CROSSBOW:
            case Weapons.ROCKET:
            case Weapons.CHAIN_HOOK:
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

    /** Swing whoosh sample: sci-fi hum-whoosh for plasma blades, air-cut for steel/blunt. */
    public static int whooshSoundFor(int weapon) {
        if (weapon == Weapons.ENERGY_BLADE || weapon == Weapons.TWINBLADE
                || weapon == Weapons.DUAL_SABERS || weapon == Weapons.WHIP) {
            return LASER;
        }
        return THROW;
    }

    // ------------------------------------------------------------ DSP synthesis

    /** Warm soft-clipper + signed 16-bit PCM conversion. */
    private static short pcm16(double sample) {
        double shaped = Math.tanh(sample * 1.12) * 0.96;
        double clamped = Math.max(-1.0, Math.min(1.0, shaped));
        return (short) Math.round(clamped * 32767.0);
    }

    /** Smooth anti-click attack and end fade-out window. */
    private static double edgeFade(int i, int n, double attackSec, double releaseSec) {
        double attSamples = Math.max(8.0, SAMPLE_RATE * attackSec);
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
            default:
                return buildClick();
        }
    }

    /** 0: Heavy cinematic martial body strike (sub-punch + snap transient + mid crunch). */
    private static short[] buildHit() {
        int n = (int) (SAMPLE_RATE * 0.19f);
        short[] out = new short[n];
        Random r = new Random(101);
        double subPhase = 0, snapPhase = 0;
        double bp = 0, lp = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double subFreq = 42.0 + 125.0 * Math.exp(-t * 36.0);
            subPhase += 2.0 * Math.PI * subFreq / SAMPLE_RATE;
            double sub = Math.sin(subPhase) * Math.exp(-t * 15.5) * 0.92;

            snapPhase += 2.0 * Math.PI * (340.0 + 980.0 * Math.exp(-t * 95.0)) / SAMPLE_RATE;
            double snap = Math.sin(snapPhase) * Math.exp(-t * 58.0) * 0.46;

            double white = r.nextDouble() * 2.0 - 1.0;
            lp += (white - lp) * 0.28;
            bp += (lp - bp) * 0.08;
            double crunch = (lp - bp) * Math.exp(-t * 28.0) * 0.78;

            out[i] = pcm16((sub + snap + crunch) * edgeFade(i, n, 0.0012, 0.018));
        }
        return out;
    }

    /** 1: Cinematic finisher sub-drop, blast transient and dark power-fifth resonance. */
    private static short[] buildKo() {
        int n = (int) (SAMPLE_RATE * 0.68f);
        short[] out = new short[n];
        Random r = new Random(202);
        double subPhase = 0, punchPhase = 0, ring1 = 0, ring2 = 0;
        double lpFast = 0, lpSlow = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double subFreq = 29.0 + 104.0 * Math.exp(-t * 8.5);
            subPhase += 2.0 * Math.PI * subFreq / SAMPLE_RATE;
            double sub = Math.sin(subPhase) * Math.exp(-t * 3.4) * 1.05;

            punchPhase += 2.0 * Math.PI * (90.0 + 420.0 * Math.exp(-t * 48.0)) / SAMPLE_RATE;
            double punch = Math.sin(punchPhase) * Math.exp(-t * 22.0) * 0.55;

            double white = r.nextDouble() * 2.0 - 1.0;
            double cutoff = 0.035 + 0.34 * Math.exp(-t * 9.0);
            lpFast += (white - lpFast) * cutoff;
            lpSlow += (lpFast - lpSlow) * 0.03;
            double roar = (lpFast * 0.65 + (lpFast - lpSlow) * 0.45) * Math.exp(-t * 4.6) * 0.72;

            ring1 += 2.0 * Math.PI * 196.0 / SAMPLE_RATE;
            ring2 += 2.0 * Math.PI * 293.66 / SAMPLE_RATE;
            double tail = (Math.sin(ring1) * 0.16 + Math.sin(ring2) * 0.11) * Math.exp(-t * 4.2);

            out[i] = pcm16((sub + punch + roar + tail) * edgeFade(i, n, 0.0015, 0.055));
        }
        return out;
    }

    /** 2: Grounded launch push-off + smooth upward cloth/air whoosh (no 8-bit buzz). */
    private static short[] buildJump() {
        int n = (int) (SAMPLE_RATE * 0.15f);
        short[] out = new short[n];
        Random r = new Random(303);
        double pushPhase = 0, liftPhase = 0;
        double ic1eq = 0, ic2eq = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double u = i / (double) n;
            pushPhase += 2.0 * Math.PI * (62.0 + 68.0 * Math.exp(-t * 45.0)) / SAMPLE_RATE;
            double push = Math.sin(pushPhase) * Math.exp(-t * 36.0) * 0.38;

            // 2-pole SVF bandpass sweeping 340 Hz -> 1420 Hz for breathy air launch
            double fc = 340.0 + 1080.0 * Math.pow(u, 0.78);
            double g = Math.tan(Math.PI * Math.min(0.42, fc / SAMPLE_RATE));
            double k = 0.75; // Q ~ 1.33
            double a1 = 1.0 / (1.0 + g * (g + k));
            double a2 = g * a1;
            double a3 = g * a2;
            double v0 = r.nextDouble() * 2.0 - 1.0;
            double v3 = v0 - ic2eq;
            double v1 = a1 * ic1eq + a2 * v3;
            double v2 = ic2eq + a2 * ic1eq + a3 * v3;
            ic1eq = 2.0 * v1 - ic1eq;
            ic2eq = 2.0 * v2 - ic2eq;
            double airEnv = Math.sin(Math.PI * Math.pow(u, 0.68)) * Math.exp(-u * 1.15);
            double air = v1 * airEnv * 0.62;

            liftPhase += 2.0 * Math.PI * (240.0 + 340.0 * u) / SAMPLE_RATE;
            double lift = Math.sin(liftPhase) * airEnv * 0.22;

            out[i] = pcm16((push + air + lift) * edgeFade(i, n, 0.0025, 0.018));
        }
        return out;
    }

    /** 3: Physical aerodynamic whip/blade air-cut whoosh. */
    private static short[] buildThrow() {
        int n = (int) (SAMPLE_RATE * 0.16f);
        short[] out = new short[n];
        Random r = new Random(404);
        double ic1eq = 0, ic2eq = 0, whistlePhase = 0;
        for (int i = 0; i < n; i++) {
            double u = i / (double) n;
            double arc = Math.sin(Math.PI * Math.pow(u, 0.62));
            double fc = 440.0 + 2050.0 * arc;
            double g = Math.tan(Math.PI * Math.min(0.44, fc / SAMPLE_RATE));
            double k = 0.55;
            double a1 = 1.0 / (1.0 + g * (g + k));
            double a2 = g * a1;
            double a3 = g * a2;
            double v0 = r.nextDouble() * 2.0 - 1.0;
            double v3 = v0 - ic2eq;
            double v1 = a1 * ic1eq + a2 * v3;
            double v2 = ic2eq + a2 * ic1eq + a3 * v3;
            ic1eq = 2.0 * v1 - ic1eq;
            ic2eq = 2.0 * v2 - ic2eq;

            whistlePhase += 2.0 * Math.PI * (680.0 + 920.0 * arc) / SAMPLE_RATE;
            double whistle = Math.sin(whistlePhase) * 0.14;
            double env = arc * Math.exp(-u * 1.1);
            out[i] = pcm16((v1 * 0.78 + whistle) * env * edgeFade(i, n, 0.003, 0.020));
        }
        return out;
    }

    /** 4: Neon sci-fi arpeggiated shimmer triad (phase-continuous, zero mid-pop). */
    private static short[] buildPickup() {
        int n = (int) (SAMPLE_RATE * 0.30f);
        short[] out = new short[n];
        double p1 = 0, p2 = 0, p3 = 0, pBell = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            // Smooth 3-stage neon chord stack: D5 (587.33), A5 (880), D6 (1174.66)
            p1 += 2.0 * Math.PI * 587.33 / SAMPLE_RATE;
            p2 += 2.0 * Math.PI * 880.00 / SAMPLE_RATE;
            p3 += 2.0 * Math.PI * 1174.66 / SAMPLE_RATE;
            pBell += 2.0 * Math.PI * 2349.32 / SAMPLE_RATE;

            double g1 = Math.exp(-t * 9.5);
            double g2 = t < 0.045 ? 0.0 : (1.0 - Math.exp(-(t - 0.045) * 140.0)) * Math.exp(-(t - 0.045) * 8.5);
            double g3 = t < 0.095 ? 0.0 : (1.0 - Math.exp(-(t - 0.095) * 140.0)) * Math.exp(-(t - 0.095) * 6.5);

            double v1 = (Math.sin(p1) + 0.28 * Math.sin(p1 * 2.003)) * g1 * 0.34;
            double v2 = (Math.sin(p2) + 0.25 * Math.sin(p2 * 1.998)) * g2 * 0.34;
            double v3 = (Math.sin(p3) + 0.22 * Math.sin(pBell)) * g3 * 0.38;

            out[i] = pcm16((v1 + v2 + v3) * edgeFade(i, n, 0.002, 0.028));
        }
        return out;
    }

    /** 5: Crisp modern sci-fi UI micro-switch (fast damped tick + warm tactile body). */
    private static short[] buildClick() {
        int n = (int) (SAMPLE_RATE * 0.046f);
        short[] out = new short[n];
        double pHi = 0, pLo = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            pHi += 2.0 * Math.PI * (820.0 + 1850.0 * Math.exp(-t * 190.0)) / SAMPLE_RATE;
            pLo += 2.0 * Math.PI * 215.0 / SAMPLE_RATE;
            double tick = Math.sin(pHi) * Math.exp(-t * 115.0) * 0.42;
            double body = Math.sin(pLo) * Math.exp(-t * 95.0) * 0.26;
            out[i] = pcm16((tick + body) * edgeFade(i, n, 0.0008, 0.008));
        }
        return out;
    }

    /** 6: Neon energy-barrier deflection (FM force-field shimmer + tight impact thump). */
    private static short[] buildShield() {
        int n = (int) (SAMPLE_RATE * 0.22f);
        short[] out = new short[n];
        double carrier = 0, mod = 0, sub = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double cf = 310.0 + 390.0 * Math.exp(-t * 14.0);
            mod += 2.0 * Math.PI * (cf * 1.52) / SAMPLE_RATE;
            double modIdx = 2.4 * Math.exp(-t * 11.0);
            carrier += 2.0 * Math.PI * cf / SAMPLE_RATE;
            double field = Math.sin(carrier + Math.sin(mod) * modIdx) * Math.exp(-t * 9.5) * 0.56;
            double shimmer = Math.sin(carrier * 2.98) * Math.exp(-t * 16.0) * 0.20;
            sub += 2.0 * Math.PI * (68.0 + 85.0 * Math.exp(-t * 38.0)) / SAMPLE_RATE;
            double thud = Math.sin(sub) * Math.exp(-t * 24.0) * 0.42;
            out[i] = pcm16((field + shimmer + thud) * edgeFade(i, n, 0.0012, 0.022));
        }
        return out;
    }

    /** 7: Forged steel blade cut (sharp edge bite + 5 inharmonic steel partials + meaty cut). */
    private static short[] buildSlash() {
        int n = (int) (SAMPLE_RATE * 0.23f);
        short[] out = new short[n];
        Random r = new Random(707);
        final double[] freqs = {1185.0, 1924.0, 3160.0, 4510.0, 6190.0};
        final double[] decays = {16.0, 21.0, 27.0, 35.0, 44.0};
        final double[] amps = {0.22, 0.19, 0.15, 0.11, 0.07};
        double[] phases = new double[freqs.length];
        double bodyPhase = 0, hp = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double steel = 0;
            for (int m = 0; m < freqs.length; m++) {
                double glide = 1.0 + 0.06 * Math.exp(-t * 55.0);
                phases[m] += 2.0 * Math.PI * freqs[m] * glide / SAMPLE_RATE;
                steel += Math.sin(phases[m]) * Math.exp(-t * decays[m]) * amps[m];
            }
            double white = r.nextDouble() * 2.0 - 1.0;
            hp += (white - hp) * 0.18;
            double slice = (white - hp) * Math.exp(-t * 34.0) * 0.62;

            bodyPhase += 2.0 * Math.PI * (58.0 + 125.0 * Math.exp(-t * 42.0)) / SAMPLE_RATE;
            double meat = Math.sin(bodyPhase) * Math.exp(-t * 21.0) * 0.58;

            out[i] = pcm16((steel + slice + meat) * edgeFade(i, n, 0.001, 0.022));
        }
        return out;
    }

    /** 8: Heavy anvil / bone-crushing blunt slam (deep seismic sub + iron clunk + grit). */
    private static short[] buildBlunt() {
        int n = (int) (SAMPLE_RATE * 0.27f);
        short[] out = new short[n];
        Random r = new Random(808);
        double subPhase = 0, m1 = 0, m2 = 0, m3 = 0, lp = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            subPhase += 2.0 * Math.PI * (34.0 + 86.0 * Math.exp(-t * 28.0)) / SAMPLE_RATE;
            double sub = Math.sin(subPhase) * Math.exp(-t * 11.5) * 1.02;

            m1 += 2.0 * Math.PI * 338.0 / SAMPLE_RATE;
            m2 += 2.0 * Math.PI * 562.0 / SAMPLE_RATE;
            m3 += 2.0 * Math.PI * 912.0 / SAMPLE_RATE;
            double iron = (Math.sin(m1) * 0.26 + Math.sin(m2) * 0.18 + Math.sin(m3) * 0.11)
                    * Math.exp(-t * 26.0);

            double white = r.nextDouble() * 2.0 - 1.0;
            lp += (white - lp) * 0.19;
            double grit = lp * Math.exp(-t * 22.0) * 0.65;

            out[i] = pcm16((sub + iron + grit) * edgeFade(i, n, 0.0012, 0.026));
        }
        return out;
    }

    /** 9: Cinematic steel sword clash & Perfect Parry clang with twin-blade beating. */
    private static short[] buildParry() {
        int n = (int) (SAMPLE_RATE * 0.34f);
        short[] out = new short[n];
        Random r = new Random(909);
        final double[] freqs = {1540.0, 1553.0, 2485.0, 3960.0, 5440.0, 7120.0};
        final double[] decays = {8.5, 9.0, 11.5, 15.0, 21.0, 28.0};
        final double[] amps = {0.21, 0.18, 0.20, 0.15, 0.11, 0.07};
        double[] phases = new double[freqs.length];
        double hp = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double ring = 0;
            for (int m = 0; m < freqs.length; m++) {
                double ping = 1.0 + 0.025 * Math.exp(-t * 90.0);
                phases[m] += 2.0 * Math.PI * freqs[m] * ping / SAMPLE_RATE;
                ring += Math.sin(phases[m]) * Math.exp(-t * decays[m]) * amps[m];
            }
            double white = r.nextDouble() * 2.0 - 1.0;
            hp += (white - hp) * 0.32;
            double spark = (white - hp) * Math.exp(-t * 75.0) * 0.68;

            out[i] = pcm16((ring + spark) * edgeFade(i, n, 0.0008, 0.032));
        }
        return out;
    }

    /** 10: Ballistic firearm crack (supersonic muzzle snap + chamber punch + room tail). */
    private static short[] buildGunshot() {
        int n = (int) (SAMPLE_RATE * 0.24f);
        short[] out = new short[n];
        Random r = new Random(1010);
        double chamberPhase = 0, crackPhase = 0, lp = 0, bp = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            crackPhase += 2.0 * Math.PI * (900.0 + 2800.0 * Math.exp(-t * 180.0)) / SAMPLE_RATE;
            double crack = Math.sin(crackPhase) * Math.exp(-t * 110.0) * 0.58;

            chamberPhase += 2.0 * Math.PI * (54.0 + 175.0 * Math.exp(-t * 46.0)) / SAMPLE_RATE;
            double punch = Math.sin(chamberPhase) * Math.exp(-t * 20.0) * 0.88;

            double white = r.nextDouble() * 2.0 - 1.0;
            double alpha = 0.08 + 0.52 * Math.exp(-t * 28.0);
            lp += (white - lp) * alpha;
            bp += (lp - bp) * 0.05;
            double blast = (lp - bp * 0.6) * Math.exp(-t * 18.5) * 0.86;

            out[i] = pcm16((crack + punch + blast) * edgeFade(i, n, 0.0007, 0.024));
        }
        return out;
    }

    /** 11: Neon synth sci-fi plasma / laser / railgun FM chirp + sub-harmonic pulse. */
    private static short[] buildLaser() {
        int n = (int) (SAMPLE_RATE * 0.20f);
        short[] out = new short[n];
        Random r = new Random(1111);
        double cPhase = 0, mPhase = 0, subPhase = 0, hp = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double freq = 195.0 + 2850.0 * Math.exp(-t * 28.0);
            mPhase += 2.0 * Math.PI * (freq * 2.41) / SAMPLE_RATE;
            double fm = Math.sin(mPhase) * (1.85 * Math.exp(-t * 18.0));
            cPhase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double beam = Math.sin(cPhase + fm) * Math.exp(-t * 13.5) * 0.66;

            subPhase += 2.0 * Math.PI * (82.0 + 260.0 * Math.exp(-t * 24.0)) / SAMPLE_RATE;
            double sub = Math.sin(subPhase) * Math.exp(-t * 16.0) * 0.42;

            double white = r.nextDouble() * 2.0 - 1.0;
            hp += (white - hp) * 0.45;
            double sizzle = (white - hp) * Math.exp(-t * 32.0) * 0.22;

            out[i] = pcm16((beam + sub + sizzle) * edgeFade(i, n, 0.0009, 0.020));
        }
        return out;
    }

    /** 12: Heavy cinematic fireball detonation (blast snap + deep sub + roaring turbulence). */
    private static short[] buildExplode() {
        int n = (int) (SAMPLE_RATE * 0.54f);
        short[] out = new short[n];
        Random r = new Random(1212);
        double subPhase = 0, snapPhase = 0, lp1 = 0, lp2 = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            subPhase += 2.0 * Math.PI * (26.0 + 78.0 * Math.exp(-t * 11.0)) / SAMPLE_RATE;
            double sub = Math.sin(subPhase) * Math.exp(-t * 4.8) * 0.98;

            snapPhase += 2.0 * Math.PI * (120.0 + 620.0 * Math.exp(-t * 75.0)) / SAMPLE_RATE;
            double snap = Math.sin(snapPhase) * Math.exp(-t * 38.0) * 0.52;

            double white = r.nextDouble() * 2.0 - 1.0;
            double c1 = 0.03 + 0.42 * Math.exp(-t * 10.5);
            lp1 += (white - lp1) * c1;
            lp2 += (lp1 - lp2) * 0.045;
            double crackle = (r.nextDouble() > 0.985 ? (r.nextDouble() * 2.0 - 1.0) * 0.45 : 0.0)
                    * Math.exp(-t * 6.5);
            double roar = (lp1 * 0.72 + lp2 * 0.45 + crackle) * Math.exp(-t * 5.2) * 0.85;

            out[i] = pcm16((sub + snap + roar) * edgeFade(i, n, 0.001, 0.045));
        }
        return out;
    }

    /** 13: High-voltage sci-fi Tesla / plasma arc discharge. */
    private static short[] buildZap() {
        int n = (int) (SAMPLE_RATE * 0.24f);
        short[] out = new short[n];
        Random r = new Random(1313);
        double cPhase = 0, mPhase = 0, hp = 0;
        double arcGate = 1.0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            if (i % 190 == 0) {
                arcGate = 0.45 + 0.55 * r.nextDouble();
            }
            double cf = 760.0 + 420.0 * Math.sin(t * 95.0);
            mPhase += 2.0 * Math.PI * 2190.0 / SAMPLE_RATE;
            cPhase += 2.0 * Math.PI * cf / SAMPLE_RATE;
            double buzz = Math.sin(cPhase + Math.sin(mPhase) * 2.9) * arcGate * Math.exp(-t * 11.5) * 0.52;

            double white = r.nextDouble() * 2.0 - 1.0;
            hp += (white - hp) * 0.55;
            double snap = (white - hp) * (arcGate > 0.78 ? 0.65 : 0.22) * Math.exp(-t * 13.0);

            out[i] = pcm16((buzz + snap) * edgeFade(i, n, 0.001, 0.022));
        }
        return out;
    }

    /** 14: Crystalline glass / cryo / energy-shield shatter with staggered shard rings. */
    private static short[] buildShatter() {
        int n = (int) (SAMPLE_RATE * 0.28f);
        short[] out = new short[n];
        Random r = new Random(1414);
        final double[] onset = {0.0, 0.008, 0.019, 0.031, 0.046, 0.062, 0.079};
        final double[] sFreq = {2780.0, 3640.0, 4820.0, 5910.0, 3290.0, 6640.0, 4270.0};
        double[] phases = new double[onset.length];
        double crackPhase = 0, hp = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            crackPhase += 2.0 * Math.PI * (75.0 + 185.0 * Math.exp(-t * 50.0)) / SAMPLE_RATE;
            double crack = Math.sin(crackPhase) * Math.exp(-t * 28.0) * 0.48;

            double shards = 0;
            for (int k = 0; k < onset.length; k++) {
                if (t >= onset[k]) {
                    double dt = t - onset[k];
                    phases[k] += 2.0 * Math.PI * sFreq[k] / SAMPLE_RATE;
                    shards += Math.sin(phases[k]) * Math.exp(-dt * 34.0) * 0.16;
                }
            }
            double white = r.nextDouble() * 2.0 - 1.0;
            hp += (white - hp) * 0.48;
            double burst = (white - hp) * Math.exp(-t * 36.0) * 0.56;

            out[i] = pcm16((crack + shards + burst) * edgeFade(i, n, 0.0008, 0.026));
        }
        return out;
    }

    /** 15: Grounded boot thud / hard landing / football kick impact. */
    private static short[] buildStep() {
        int n = (int) (SAMPLE_RATE * 0.085f);
        short[] out = new short[n];
        Random r = new Random(1515);
        double phase = 0, lp = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            phase += 2.0 * Math.PI * (46.0 + 108.0 * Math.exp(-t * 62.0)) / SAMPLE_RATE;
            double thud = Math.sin(phase) * Math.exp(-t * 38.0) * 0.68;

            double white = r.nextDouble() * 2.0 - 1.0;
            lp += (white - lp) * 0.16;
            double scuff = lp * Math.exp(-t * 52.0) * 0.34;

            out[i] = pcm16((thud + scuff) * edgeFade(i, n, 0.0012, 0.012));
        }
        return out;
    }

    private SoundFx() {
    }
}
