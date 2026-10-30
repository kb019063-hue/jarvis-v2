package com.arena.duelist;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.util.Log;

import java.util.Random;

/**
 * Small SoundPool wrapper. The seven compact WAVs are packaged in res/raw so
 * first launch performs no synthesis, cache writes, or fsync on the UI thread.
 * The deterministic synthesis functions remain package-private test fixtures
 * and are also the source from which the checked-in assets were generated.
 */
public final class SoundFx {

    public static final int HIT = 0;
    public static final int KO = 1;
    public static final int JUMP = 2;
    public static final int THROW = 3;
    public static final int PICKUP = 4;
    public static final int CLICK = 5;
    public static final int SHIELD = 6;
    public static final int COUNT = 7;

    private static final String[] RAW_NAMES = {
            "sfx_hit", "sfx_ko", "sfx_jump", "sfx_throw",
            "sfx_pickup", "sfx_click", "sfx_shield"
    };

    private static SoundPool pool;
    private static final int[] ids = new int[COUNT];
    private static final boolean[] loaded = new boolean[COUNT];
    private static boolean enabled = true;

    public static synchronized void init(Context ctx) {
        release();
        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            final SoundPool created = new SoundPool.Builder()
                    .setMaxStreams(8).setAudioAttributes(attrs).build();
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
        play(id, 1f);
    }

    public static synchronized void play(int id, float volume) {
        play(id, volume, 1f);
    }

    /**
     * v0.4.0: SoundPool playback rate is the only per-hit sound variation we
     * need - no new audio assets. Rate is clamped to the documented 0.5..2.0
     * range so a heavy blow can never produce an invalid stream.
     */
    public static synchronized void play(int id, float volume, float rate) {
        if (!enabled || pool == null || id < 0 || id >= COUNT
                || !loaded[id] || ids[id] <= 0) {
            return;
        }
        try {
            float r = Float.isNaN(rate) ? 1f : Math.max(0.5f, Math.min(2f, rate));
            float v = Float.isNaN(volume) ? 0f : Math.max(0f, Math.min(1f, volume));
            pool.play(ids[id], v, v, 1, 0, r);
        } catch (RuntimeException e) {
            Diagnostics.get().mark("sfx_play_failed_" + id);
            Log.w("StickDuelist", "Could not play SFX sample " + id, e);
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

    // ---------------------------------------------------------------- synthesis

    private static final int RATE = 22050;

    /** Convert a normalized floating-point sample to signed 16-bit PCM. */
    private static short pcm16(double sample) {
        double clamped = Math.max(-1.0, Math.min(1.0, sample));
        return (short) Math.round(clamped * 32767.0);
    }

    // Package-private so the audio format can be covered by a unit test.
    static short[] build(int id) {
        switch (id) {
            case HIT:
                return noiseBurst(0.16f, 900f, 0.9f, true);
            case KO:
                return boom();
            case JUMP:
                return sweep(0.13f, 240f, 620f, 0.35f);
            case THROW:
                return noiseBurst(0.14f, 2400f, 0.45f, false);
            case PICKUP:
                return chime();
            case SHIELD:
                return sweep(0.2f, 900f, 420f, 0.3f);
            default:
                return sweep(0.05f, 1200f, 1200f, 0.25f);
        }
    }

    private static short[] sweep(float seconds, float f0, float f1, float amp) {
        int n = (int) (RATE * seconds);
        short[] out = new short[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            float t = i / (float) n;
            double f = f0 + (f1 - f0) * t;
            phase += 2 * Math.PI * f / RATE;
            double env = Math.pow(1 - t, 1.7);
            double s = Math.signum(Math.sin(phase)) * 0.55 + Math.sin(phase) * 0.45;
            out[i] = pcm16(s * env * amp);
        }
        return out;
    }

    private static short[] noiseBurst(float seconds, float toneMix, float amp, boolean thump) {
        int n = (int) (RATE * seconds);
        short[] out = new short[n];
        Random r = new Random(7);
        float lp = 0;
        float alpha = Math.max(0.15f, Math.min(0.85f, toneMix / 3200f));
        double phase = 0;
        for (int i = 0; i < n; i++) {
            float t = i / (float) n;
            float noise = r.nextFloat() * 2 - 1;
            lp += (noise - lp) * alpha;
            double env = Math.exp(-t * 5.2);
            phase += 2 * Math.PI * (150 - 60 * t) / RATE;
            double body = thump ? Math.sin(phase) * 0.8 : 0;
            double s = lp * 0.85 + body;
            s = s * env * amp;
            out[i] = pcm16(s);
        }
        return out;
    }

    private static short[] boom() {
        int n = (int) (RATE * 0.6f);
        short[] out = new short[n];
        Random r = new Random(11);
        double phase = 0;
        float lp = 0;
        for (int i = 0; i < n; i++) {
            float t = i / (float) n;
            double env = Math.exp(-t * 3.2);
            phase += 2 * Math.PI * (110 - 70 * t) / RATE;
            lp += ((r.nextFloat() * 2 - 1) - lp) * 0.12f;
            double s = Math.sin(phase) * 0.8 + lp * 0.5;
            out[i] = pcm16(s * env);
        }
        return out;
    }

    private static short[] chime() {
        int n = (int) (RATE * 0.22f);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            float t = i / (float) n;
            double f = t < 0.5 ? 880 : 1320;
            double env = Math.exp(-t * 4.5);
            double s = Math.sin(2 * Math.PI * f * i / RATE) * env * 0.35;
            out[i] = pcm16(s);
        }
        return out;
    }

    private SoundFx() {
    }
}
