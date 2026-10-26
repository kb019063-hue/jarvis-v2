package com.arena.duelist;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.util.Locale;

public final class MainActivity extends Activity {

    private static volatile MainActivity instance;

    private FrameLayout root;
    private GameView view;
    private static volatile TextToSpeech tts;
    private static volatile boolean ttsReady;
    private static volatile int ttsGeneration;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        instance = this;

        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(0xFF0B0F17);
            getWindow().setNavigationBarColor(0xFF0B0F17);
        }

        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B0F17);
        view = new GameView(this);
        root.addView(view, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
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
            Log.w("StickDuelist", "Could not initialize TTS", e);
        }
    }

    private static void configureTts(int generation, TextToSpeech engine, int status) {
        if (generation != ttsGeneration || engine != tts || instance == null) {
            return;
        }
        if (status != TextToSpeech.SUCCESS) {
            ttsReady = false;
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
                Log.w("StickDuelist", "No supported TTS language is installed");
                return;
            }
            if (engine.setSpeechRate(1.05f) != TextToSpeech.SUCCESS) {
                Log.w("StickDuelist", "TTS engine rejected the preferred speech rate");
            }
            ttsReady = true;
        } catch (RuntimeException e) {
            ttsReady = false;
            Log.w("StickDuelist", "Could not configure TTS", e);
        }
    }

    static void speak(String text) {
        TextToSpeech engine = tts;
        if (!ttsReady || engine == null) {
            return;
        }
        try {
            int result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "duelist");
            if (result != TextToSpeech.SUCCESS) {
                Log.w("StickDuelist", "TTS rejected an announcement (status " + result + ")");
            }
        } catch (RuntimeException e) {
            Log.w("StickDuelist", "Could not speak announcement", e);
        }
    }

    static void buzz(View v, int ms) {
        if (v == null || ms <= 0) {
            return;
        }
        try {
            Vibrator vibrator = (Vibrator) v.getContext()
                    .getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator == null || !vibrator.hasVibrator()) {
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

    @Override
    public void onBackPressed() {
        if (view != null && view.game().backPressed()) {
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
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
        hideSystemBars();
        if (view != null) {
            view.resumeLoop();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemBars();
        } else if (view != null) {
            view.game().suspend();
        }
    }

    @Override
    protected void onDestroy() {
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
            instance = null;
        }
    }
}
