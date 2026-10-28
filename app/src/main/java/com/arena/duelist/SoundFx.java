package com.arena.duelist;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Random;

/**
 * Tiny synthesizer: generates WAV blips at first launch and plays them through
 * SoundPool. Keeps the APK asset-free while still sounding like something.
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
                File f = new File(ctx.getCacheDir(), "sfx" + i + ".wav");
                if (!f.exists() || f.length() < 44) {
                    writeWav(f, build(i));
                }
                ids[i] = created.load(f.getAbsolutePath(), 1);
                if (ids[i] <= 0) {
                    Diagnostics.get().mark("sfx_rejected_" + i);
                    Log.w("StickDuelist", "SoundPool rejected SFX sample " + i);
                }
            }
        } catch (IOException | RuntimeException e) {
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

    private static void writeWav(File f, short[] samples) throws IOException {
        int dataLen = samples.length * 2;
        byte[] header = new byte[44];
        header[0] = 'R';
        header[1] = 'I';
        header[2] = 'F';
        header[3] = 'F';
        putInt(header, 4, 36 + dataLen);
        header[8] = 'W';
        header[9] = 'A';
        header[10] = 'V';
        header[11] = 'E';
        header[12] = 'f';
        header[13] = 'm';
        header[14] = 't';
        header[15] = ' ';
        putInt(header, 16, 16);
        putShort(header, 20, 1);
        putShort(header, 22, 1);
        putInt(header, 24, RATE);
        putInt(header, 28, RATE * 2);
        putShort(header, 32, 2);
        putShort(header, 34, 16);
        header[36] = 'd';
        header[37] = 'a';
        header[38] = 't';
        header[39] = 'a';
        putInt(header, 40, dataLen);

        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(header);
            byte[] data = new byte[dataLen];
            for (int i = 0; i < samples.length; i++) {
                data[i * 2] = (byte) (samples[i] & 0xFF);
                data[i * 2 + 1] = (byte) ((samples[i] >> 8) & 0xFF);
            }
            out.write(data);
            out.getFD().sync();
        } finally {
            out.close();
        }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
    }

    private static void putInt(byte[] b, int off, int v) {
        b[off] = (byte) (v & 0xFF);
        b[off + 1] = (byte) ((v >> 8) & 0xFF);
        b[off + 2] = (byte) ((v >> 16) & 0xFF);
        b[off + 3] = (byte) ((v >> 24) & 0xFF);
    }

    private static void putShort(byte[] b, int off, int v) {
        b[off] = (byte) (v & 0xFF);
        b[off + 1] = (byte) ((v >> 8) & 0xFF);
    }

    private SoundFx() {
    }
}
