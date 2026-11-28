package com.arena.duelist;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.util.Log;

/**
 * Small SoundPool wrapper. The seven compact WAVs are packaged in res/raw so
 * first launch performs no synthesis, cache writes, or fsync on the UI thread.
 * The checked-in assets are generated offline by tools/audio/generate_sfx.py.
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

    private SoundFx() {
    }
}
