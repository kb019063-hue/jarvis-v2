package com.arena.duelist;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.File;
import java.util.Locale;

public final class MainActivity extends Activity {

    private static volatile MainActivity instance;

    private FrameLayout root;
    private GameView view;
    private static volatile TextToSpeech tts;
    private static volatile boolean ttsReady;
    private static volatile int ttsGeneration;
    private static final Object TTS_QUEUE_LOCK = new Object();
    private static String pendingTtsText;
    private static float pendingTtsPitch = 1f;
    private static float pendingTtsVolume = 1f;
    private static boolean ttsWorkerStarted;
    private static volatile Vibrator cachedVibrator;
    private static volatile boolean vibratorChecked;
    private static final int REQ_EXPORT_DIAGNOSTICS = 1001;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        instance = this;
        Diagnostics.get().attach(getApplicationContext());

        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(0xFF0B0F17);
            getWindow().setNavigationBarColor(0xFF0B0F17);
        }

        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B0F17);
        view = new GameView(this);
        root.addView(view, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        hideSystemBars();

        initAudio();
        initTts();
    }

    private void hideSystemBars() {
        View decor = getWindow().getDecorView();
        decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
    }

    private void initAudio() {
        SoundFx.init(this);
        MusicEngine.start();
    }

    private void initTts() {
        TextToSpeech previous = tts;
        ttsReady = false;
        tts = null;
        if (previous != null) {
            try {
                previous.shutdown();
            } catch (RuntimeException e) {
                Log.w("StickDuelist", "Could not shut down previous TTS engine", e);
            }
        }

        final int generation = ++ttsGeneration;
        final Object initLock = new Object();
        final TextToSpeech[] engineRef = new TextToSpeech[1];
        final int[] earlyStatus = {Integer.MIN_VALUE};
        try {
            TextToSpeech created = new TextToSpeech(getApplicationContext(),
                    new TextToSpeech.OnInitListener() {
                        @Override
                        public void onInit(int status) {
                            synchronized (initLock) {
                                if (engineRef[0] == null) {
                                    earlyStatus[0] = status;
                                } else {
                                    configureTts(generation, engineRef[0], status);
                                }
                            }
                        }
                    });
            synchronized (initLock) {
                engineRef[0] = created;
                tts = created;
                if (earlyStatus[0] != Integer.MIN_VALUE) {
                    configureTts(generation, created, earlyStatus[0]);
                }
            }
        } catch (RuntimeException e) {
            ttsReady = false;
            Diagnostics.get().mark("tts_create_failed");
            Log.w("StickDuelist", "Could not initialize TTS", e);
        }
    }

    private static void configureTts(int generation, TextToSpeech engine, int status) {
        if (generation != ttsGeneration || engine != tts || instance == null) {
            return;
        }
        if (status != TextToSpeech.SUCCESS) {
            ttsReady = false;
            Diagnostics.get().mark("tts_init_failed");
            Log.w("StickDuelist", "TTS initialization failed with status " + status);
            return;
        }
        try {
            int languageStatus = engine.setLanguage(Locale.US);
            if (languageStatus < TextToSpeech.LANG_AVAILABLE) {
                Log.w("StickDuelist", "US English voice unavailable; trying device locale");
                languageStatus = engine.setLanguage(Locale.getDefault());
            }
            if (languageStatus < TextToSpeech.LANG_AVAILABLE) {
                ttsReady = false;
                Diagnostics.get().mark("tts_language_unavailable");
                Log.w("StickDuelist", "No supported TTS language is installed");
                return;
            }
            if (engine.setSpeechRate(1.05f) != TextToSpeech.SUCCESS) {
                Log.w("StickDuelist", "TTS engine rejected the preferred speech rate");
            }
            ttsReady = true;
        } catch (RuntimeException e) {
            ttsReady = false;
            Diagnostics.get().mark("tts_configure_failed");
            Log.w("StickDuelist", "Could not configure TTS", e);
        }
    }

    static void speak(String text) {
        speak(text, 1f, 1f);
    }

    static void speak(String text, float pitch) {
        speak(text, pitch, 1f);
    }

    static void speak(String text, float pitch, float volume) {
        if (!ttsReady || tts == null || text == null || text.isEmpty()) {
            return;
        }
        float safePitch = Float.isNaN(pitch) ? 1f : Math.max(0.75f, Math.min(1.3f, pitch));
        float safeVol = Float.isNaN(volume) ? 1f : Math.max(0f, Math.min(1f, volume));
        if (safeVol <= 0.001f) {
            return;
        }
        synchronized (TTS_QUEUE_LOCK) {
            // Single-slot coalescing queue: keeps only the latest match callout
            // and runs Android TTS Binder IPC off duelist-loop so combat never hitches.
            pendingTtsText = text;
            pendingTtsPitch = safePitch;
            pendingTtsVolume = safeVol;
            if (!ttsWorkerStarted) {
                ttsWorkerStarted = true;
                Thread t = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        ttsDispatchLoop();
                    }
                }, "duelist-tts");
                t.setDaemon(true);
                t.start();
            }
            TTS_QUEUE_LOCK.notifyAll();
        }
    }

    private static void ttsDispatchLoop() {
        while (true) {
            String text;
            float pitch;
            float vol;
            synchronized (TTS_QUEUE_LOCK) {
                while (pendingTtsText == null) {
                    try {
                        TTS_QUEUE_LOCK.wait();
                    } catch (InterruptedException ie) {
                        return;
                    }
                }
                text = pendingTtsText;
                pitch = pendingTtsPitch;
                vol = pendingTtsVolume;
                pendingTtsText = null;
            }
            TextToSpeech engine = tts;
            if (!ttsReady || engine == null) {
                continue;
            }
            try {
                engine.setPitch(pitch);
                Bundle params = null;
                if (vol < 0.999f) {
                    params = new Bundle();
                    params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, vol);
                }
                int result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "duelist");
                if (result != TextToSpeech.SUCCESS) {
                    Diagnostics.get().mark("tts_speak_rejected");
                    Log.w("StickDuelist", "TTS rejected an announcement (status " + result + ")");
                }
            } catch (RuntimeException e) {
                Diagnostics.get().mark("tts_speak_failed");
                Log.w("StickDuelist", "Could not speak announcement", e);
            }
        }
    }

    // ------------------------------------------------------------------ diagnostics

    static void startDiagnostics(final String session) {
        final MainActivity a = instance;
        if (a == null) {
            return;
        }
        a.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Diagnostics diagnostics = Diagnostics.get();
                if (diagnostics.start(a.getApplicationContext(), session)) {
                    diagnostics.mark("recording_ui_started");
                    toast("Diagnostics recording started");
                } else {
                    toast("Could not start diagnostics recording");
                }
            }
        });
    }

    static void stopDiagnostics() {
        final MainActivity a = instance;
        if (a == null) {
            Diagnostics.get().stop();
            return;
        }
        a.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Diagnostics.get().stop();
                toast("Diagnostics recording stopped");
            }
        });
    }

    static boolean diagnosticsRecording() {
        return Diagnostics.get().isRecording();
    }

    static String diagnosticsPath() {
        return Diagnostics.get().shortPath();
    }

    static void markDiagnostics(String event) {
        Diagnostics.get().mark(event);
    }

    static void exportDiagnostics() {
        final MainActivity a = instance;
        if (a == null) {
            return;
        }
        a.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                // Flush and close first so the SAF copy sees every line.
                Diagnostics.get().stop();
                a.launchDiagnosticsExport();
            }
        });
    }

    private void launchDiagnosticsExport() {
        File report = Diagnostics.get().currentFile();
        if (report == null || !report.exists()) {
            toast("No diagnostics report yet - tap RECORD first");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, report.getName());
        try {
            startActivityForResult(intent, REQ_EXPORT_DIAGNOSTICS);
            toast("Choose Downloads (or Drive) to save the report");
        } catch (RuntimeException e) {
            Log.w("StickDuelist", "No file picker could save the diagnostics report", e);
            toast("No file picker - use the Android/data path instead");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_EXPORT_DIAGNOSTICS || resultCode != -1 || data == null) {
            return;
        }
        final Uri uri = data.getData();
        if (uri == null) {
            return;
        }
        Thread exportThread = new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = Diagnostics.get().copyTo(uri);
                toast(ok ? "Report saved: " + Diagnostics.get().currentFileName()
                        : "Could not save report");
            }
        }, "duelist-diag-export");
        exportThread.setDaemon(true);
        exportThread.start();
    }

    private static void toast(final String message) {
        final MainActivity a = instance;
        if (a == null) {
            return;
        }
        a.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    Toast.makeText(a, message, Toast.LENGTH_SHORT).show();
                } catch (RuntimeException ignored) {
                    // A missing UI service must never break game flow.
                }
            }
        });
    }

    // ------------------------------------------------------------------ /diagnostics

    static void buzz(View v, int ms) {
        if (v == null || ms <= 0) {
            return;
        }
        try {
            Vibrator vibrator = cachedVibrator;
            if (!vibratorChecked) {
                Vibrator resolved = (Vibrator) v.getContext().getApplicationContext()
                        .getSystemService(Context.VIBRATOR_SERVICE);
                cachedVibrator = (resolved != null && resolved.hasVibrator()) ? resolved : null;
                vibratorChecked = true;
                vibrator = cachedVibrator;
            }
            if (vibrator == null) {
                return;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(VibrationEffect.createOneShot(
                        ms, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                // Minimum supported SDK is 24; this deprecated overload is the
                // compatible duration-based API for Android 7.x.
                vibrator.vibrate(ms);
            }
        } catch (RuntimeException e) {
            Log.w("StickDuelist", "Could not vibrate device", e);
        }
    }

    static void keepBright(final View v, final boolean on) {
        if (v == null) {
            return;
        }
        final MainActivity owner = instance;
        Runnable update = new Runnable() {
            @Override
            public void run() {
                if (owner != null && (instance != owner || owner.view != v)) {
                    return;
                }
                try {
                    v.setKeepScreenOn(on);
                } catch (RuntimeException e) {
                    Log.w("StickDuelist", "Could not update view keep-awake state", e);
                }
                if (owner != null) {
                    try {
                        if (on) {
                            owner.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                        } else {
                            owner.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                        }
                    } catch (RuntimeException e) {
                        Log.w("StickDuelist", "Could not update window keep-awake state", e);
                    }
                }
            }
        };
        if (owner != null) {
            owner.runOnUiThread(update);
        } else {
            v.post(update);
        }
    }

    static void playSfx(int id) {
        SoundFx.play(id);
    }

    static void playSfx(int id, float volume, float rate) {
        SoundFx.play(id, volume, rate);
    }

    static void playSfx(int id, float volume, float rate, float pan) {
        SoundFx.play(id, volume, rate, pan);
    }

    static void syncMusic(int mode, boolean enabled, float volume, float intensity) {
        MusicEngine.setState(mode, enabled, volume, intensity);
    }

    static void duckMusic(float depth, float holdSec) {
        MusicEngine.duck(depth, holdSec);
    }

    @Override
    public void onBackPressed() {
        if (view != null && view.requestBack()) {
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        Diagnostics.get().mark("activity_pause");
        super.onPause();
        SoundFx.pauseAll();
        MusicEngine.pause();
        if (view != null) {
            view.pauseLoop();
            keepBright(view, false);
        }
        TextToSpeech engine = tts;
        if (engine != null) {
            try {
                engine.stop();
            } catch (RuntimeException e) {
                Log.w("StickDuelist", "Could not stop TTS on pause", e);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Diagnostics.get().mark("activity_resume");
        hideSystemBars();
        SoundFx.resumeAll();
        MusicEngine.resume();
        if (view != null) {
            view.resumeLoop();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        Diagnostics.get().mark(hasFocus ? "window_focus_gained" : "window_focus_lost");
        if (hasFocus) {
            hideSystemBars();
            if (view != null) {
                view.onFocusGained();
            }
        } else if (view != null) {
            // Never call game().suspend() here: this callback is not a
            // durability boundary, it can fire many times per session (shade,
            // dialogs, split-screen resize) and it runs on the UI thread while
            // the render thread may hold the game monitor for a whole frame.
            // onPause still does the single durable commit.
            view.onFocusLost();
        }
    }

    @Override
    protected void onDestroy() {
        Diagnostics.get().close();
        super.onDestroy();
        if (instance == this) {
            keepBright(view, false);
            ttsGeneration++;
            TextToSpeech engine = tts;
            ttsReady = false;
            tts = null;
            if (engine != null) {
                try {
                    engine.shutdown();
                } catch (RuntimeException e) {
                    Log.w("StickDuelist", "Could not shut down TTS engine", e);
                }
            }
            SoundFx.release();
            MusicEngine.release();
            instance = null;
        }
    }
}
