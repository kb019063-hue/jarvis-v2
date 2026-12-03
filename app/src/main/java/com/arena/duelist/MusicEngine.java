package com.arena.duelist;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.util.Log;

/**
 * Lightweight procedural stereo synthwave / cyber-arena background music engine
 * running on a single low-priority daemon thread via Android AudioTrack.
 *
 * Harmonically locked to D minor (124 BPM, 8-bar evolving phrase) so every
 * arena stinger (countdown, fight gong, pickup chime, victory/defeat fanfare)
 * sits cleanly in key. Crossfades smoothly between chill lobby groove,
 * intensity-reactive combat beat, and post-match cool-down with automatic
 * SFX ducking on KOs, explosions, and fanfares.
 *
 * Zero heap allocations occur inside the streaming loop, and the worker parks
 * on a monitor (0% CPU) whenever paused or muted.
 */
public final class MusicEngine {

    public static final int MODE_MENU = 0;
    public static final int MODE_COMBAT = 1;
    public static final int MODE_RESULT = 2;

    static final int SAMPLE_RATE = 22050;
    private static final int CHUNK_FRAMES = 1024;
    private static final double BPM = 124.0;
    private static final double STEP_SAMPLES = SAMPLE_RATE * (60.0 / BPM) * 0.25; // 16th note

    // 8-bar D-minor cyber-arena progression: Dm9 | Dm9 | Bbmaj7 | Bbmaj7 | Gm9 | Gm9 | C9 | A7
    private static final double[] BASS_HZ = {
            73.42, 73.42, 58.27, 58.27, 49.00, 49.00, 65.41, 55.00
    };
    private static final double[][] PAD_CHORDS = {
            {146.83, 174.61, 220.00, 329.63}, // Dm9
            {146.83, 174.61, 220.00, 261.63}, // Dm7
            {116.54, 146.83, 174.61, 220.00}, // Bbmaj7
            {116.54, 146.83, 174.61, 261.63}, // Bbadd9
            {98.00,  116.54, 146.83, 220.00}, // Gm9
            {98.00,  116.54, 146.83, 174.61}, // Gm7
            {130.81, 164.81, 196.00, 293.66}, // C9
            {110.00, 138.59, 164.81, 196.00}  // A7
    };
    // 16-step D-minor pentatonic/Dorian cyber arp offsets (frequencies in Hz, 0 = rest)
    private static final double[][] ARP_PATTERNS = {
            {293.66, 0, 349.23, 440.00, 523.25, 0, 440.00, 349.23,
             293.66, 440.00, 587.33, 0, 523.25, 440.00, 392.00, 349.23},
            {233.08, 0, 293.66, 349.23, 440.00, 0, 349.23, 293.66,
             233.08, 349.23, 466.16, 0, 440.00, 349.23, 329.63, 293.66},
            {196.00, 0, 233.08, 293.66, 392.00, 0, 349.23, 293.66,
             261.63, 329.63, 392.00, 0, 440.00, 392.00, 329.63, 293.66},
            {220.00, 0, 277.18, 329.63, 440.00, 0, 392.00, 329.63,
             293.66, 329.63, 440.00, 523.25, 587.33, 523.25, 440.00, 392.00}
    };

    private static final Object LOCK = new Object();
    private static Thread worker;
    private static volatile boolean running;
    private static volatile boolean paused = true;
    private static volatile boolean enabled = true;
    private static volatile float targetVolume = 0.60f;
    private static volatile int targetMode = MODE_MENU;
    private static volatile float targetIntensity = 0.35f;
    private static volatile float duckDepth;
    private static volatile float duckHoldSec;

    /** Starts the streaming daemon thread if not already running. */
    public static void start() {
        synchronized (LOCK) {
            if (running) {
                paused = false;
                LOCK.notifyAll();
                return;
            }
            running = true;
            paused = false;
            worker = new Thread(new Runnable() {
                @Override
                public void run() {
                    streamLoop();
                }
            }, "duelist-bgm");
            worker.setDaemon(true);
            worker.setPriority(Thread.MIN_PRIORITY + 2);
            worker.start();
        }
    }

    public static void pause() {
        synchronized (LOCK) {
            paused = true;
            LOCK.notifyAll();
        }
    }

    public static void resume() {
        synchronized (LOCK) {
            paused = false;
            LOCK.notifyAll();
        }
    }

    public static void release() {
        Thread toJoin;
        synchronized (LOCK) {
            running = false;
            paused = true;
            toJoin = worker;
            worker = null;
            LOCK.notifyAll();
        }
        if (toJoin != null) {
            try {
                toJoin.join(450L);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public static void setState(int mode, boolean musicEnabled, float volume, float intensity) {
        int m = mode < MODE_MENU ? MODE_MENU : Math.min(MODE_RESULT, mode);
        float v = Float.isNaN(volume) ? 0f : Math.max(0f, Math.min(1f, volume));
        float in = Float.isNaN(intensity) ? 0.35f : Math.max(0f, Math.min(1f, intensity));
        boolean wake = false;
        synchronized (LOCK) {
            boolean wasAudible = enabled && targetVolume > 0.001f;
            boolean nowAudible = musicEnabled && v > 0.001f;
            targetMode = m;
            enabled = musicEnabled;
            targetVolume = v;
            targetIntensity = in;
            if (!wasAudible && nowAudible) {
                wake = true;
            }
            if (wake) {
                LOCK.notifyAll();
            }
        }
    }

    /** Temporarily ducks background music so KOs, explosions and fanfares pop cleanly. */
    public static void duck(float depth, float holdSec) {
        if (Float.isNaN(depth) || Float.isNaN(holdSec)) return;
        float d = Math.max(0f, Math.min(0.75f, depth));
        float h = Math.max(0.05f, Math.min(1.5f, holdSec));
        if (d > duckDepth) duckDepth = d;
        if (h > duckHoldSec) duckHoldSec = h;
    }

    private static void streamLoop() {
        AudioTrack track = null;
        try {
            int minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            int bufBytes = Math.max(minBuf * 2, CHUNK_FRAMES * 4 * 3);
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            AudioFormat fmt = new AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build();
            track = new AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(fmt)
                    .setBufferSizeInBytes(bufBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            if (track.getState() != AudioTrack.STATE_INITIALIZED) {
                Log.w("StickDuelist", "MusicEngine AudioTrack failed to initialize");
                track.release();
                return;
            }

            Synth synth = new Synth();
            short[] pcm = new short[CHUNK_FRAMES * 2];
            boolean playing = false;

            while (running) {
                boolean shouldPlay;
                int mode;
                float vol;
                float intensity;
                synchronized (LOCK) {
                    shouldPlay = running && !paused && enabled && targetVolume > 0.001f;
                    if (!shouldPlay && synth.masterGain < 0.0008) {
                        if (playing) {
                            track.pause();
                            track.flush();
                            playing = false;
                        }
                        try {
                            LOCK.wait(250L);
                        } catch (InterruptedException ie) {
                            break;
                        }
                        continue;
                    }
                    mode = targetMode;
                    vol = shouldPlay ? targetVolume : 0f;
                    intensity = targetIntensity;
                }

                if (!playing) {
                    track.play();
                    playing = true;
                }
                synth.render(pcm, CHUNK_FRAMES, mode, vol, intensity);
                int written = track.write(pcm, 0, pcm.length);
                if (written < 0) {
                    Log.w("StickDuelist", "MusicEngine AudioTrack write error: " + written);
                    break;
                }
            }
        } catch (RuntimeException e) {
            Log.w("StickDuelist", "MusicEngine stopped unexpectedly", e);
        } finally {
            if (track != null) {
                try {
                    track.stop();
                } catch (RuntimeException ignored) {
                }
                try {
                    track.release();
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    /** Deterministic package-private test hook for verifying DSP output without AudioTrack. */
    static void renderTestFrames(short[] stereoOut, int mode, float intensity) {
        Synth s = new Synth();
        s.masterGain = 0.8;
        s.combatMix = mode == MODE_COMBAT ? 1.0 : 0.0;
        s.menuMix = mode == MODE_MENU ? 1.0 : 0.0;
        s.render(stereoOut, stereoOut.length / 2, mode, 0.8f, intensity);
    }

    /** Stateful, zero-allocation stereo cyber-arena synthwave renderer. */
    private static final class Synth {
        double sampleCursor;
        int lastStep = -1;

        // Smooth crossfade & mix slews
        double masterGain;
        double combatMix;
        double menuMix = 1.0;
        double smoothIntensity = 0.35;
        double duckGain = 1.0;

        // Percussion envelopes & phases
        double kickEnv, kickPhase;
        double snareEnv, snareBodyPhase;
        double hatEnv, hatDecay = 0.9965;
        double sidechain = 1.0;

        // Bass synth state
        double bassPhase1, bassPhase2;
        double bassEnv;
        double bassFreq = 73.42;
        double bassLp1, bassLp2;

        // Stereo warm pad state (4 voices x 2 detuned saws)
        final double[] padP1 = new double[4];
        final double[] padP2 = new double[4];
        double padLpL, padLpR;
        double lfoPhase;

        // Plucky cyber arp state
        double arpPhase1, arpPhase2;
        double arpFreq = 293.66;
        double arpEnv;
        double arpLp;
        double arpPan = 0.3;

        // Fast stereo ping-pong delay (0.18s & 0.24s) for lush width
        private static final int DELAY_L = 3989;
        private static final int DELAY_R = 5297;
        final double[] dl = new double[DELAY_L];
        final double[] dr = new double[DELAY_R];
        int diL, diR;

        // Fast deterministic PRNG (zero allocation)
        int rng = 0x5EED1234;

        private double nextNoise() {
            rng ^= (rng << 13);
            rng ^= (rng >>> 17);
            rng ^= (rng << 5);
            return (rng & 0xFFFF) * (1.0 / 32768.0) - 1.0;
        }

        void render(short[] out, int frames, int mode, float vol, float intensity) {
            double targetMaster = vol * 0.36; // clean headroom under punchy SFX
            double targetCombat = mode == MODE_COMBAT ? 1.0 : 0.0;
            double targetMenu = mode == MODE_MENU ? 1.0 : 0.0;

            for (int i = 0; i < frames; i++) {
                // Smooth parameter slews (zero zipper noise / zero clicks)
                masterGain += (targetMaster - masterGain) * 0.0018;
                combatMix += (targetCombat - combatMix) * 0.00055;
                menuMix += (targetMenu - menuMix) * 0.00055;
                smoothIntensity += (intensity - smoothIntensity) * 0.00035;

                // Automatic combat ducking
                float dh = duckHoldSec;
                if (dh > 0f) {
                    double targetDuck = 1.0 - duckDepth;
                    duckGain += (targetDuck - duckGain) * 0.015;
                    dh -= (float) (1.0 / SAMPLE_RATE);
                    if (dh <= 0f) {
                        duckHoldSec = 0f;
                        duckDepth = 0f;
                    } else {
                        duckHoldSec = dh;
                    }
                } else {
                    duckGain += (1.0 - duckGain) * 0.00065;
                }

                // 16th-note step sequencer (8 bars = 128 steps)
                int stepTotal = (int) (sampleCursor / STEP_SAMPLES);
                sampleCursor += 1.0;
                int bar = (stepTotal >> 4) & 7;
                int step = stepTotal & 15;

                if (stepTotal != lastStep) {
                    lastStep = stepTotal;
                    triggerStep(bar, step);
                }

                // 1. Punchy synthwave Kick drum
                double kick = 0.0;
                if (kickEnv > 0.0005) {
                    double kf = 42.0 + 130.0 * kickEnv * kickEnv * kickEnv;
                    kickPhase += 2.0 * Math.PI * kf / SAMPLE_RATE;
                    kick = Math.tanh(Math.sin(kickPhase) * 1.45) * kickEnv;
                    kickEnv *= 0.9974;
                }

                // 2. Snappy gated Snare / Clap
                double snare = 0.0;
                if (snareEnv > 0.0005) {
                    snareBodyPhase += 2.0 * Math.PI * (185.0 + 95.0 * snareEnv) / SAMPLE_RATE;
                    double n = nextNoise();
                    snare = (Math.sin(snareBodyPhase) * 0.42 + n * 0.68) * snareEnv;
                    snareEnv *= 0.9964;
                }

                // 3. Crisp Hi-Hat
                double hat = 0.0;
                if (hatEnv > 0.0005) {
                    double n = nextNoise();
                    hat = n * hatEnv * 0.28;
                    hatEnv *= hatDecay;
                }

                // Sidechain pump recovery
                sidechain += (1.0 - sidechain) * 0.0014;

                // 4. Driving resonant Moog-style Sawtooth Bass
                bassPhase1 = (bassPhase1 + bassFreq / SAMPLE_RATE) % 1.0;
                bassPhase2 = (bassPhase2 + (bassFreq * 1.004) / SAMPLE_RATE) % 1.0;
                double bRaw = ((bassPhase1 * 2.0 - 1.0) + (bassPhase2 * 2.0 - 1.0)) * 0.5;
                double bCut = Math.min(0.42, 0.035 + 0.16 * bassEnv
                        + 0.11 * combatMix * smoothIntensity);
                bassLp1 += (bRaw - bassLp1) * bCut;
                bassLp2 += (bassLp1 - bassLp2) * bCut;
                double bass = Math.tanh(bassLp2 * 1.6) * (0.28 + 0.72 * bassEnv) * sidechain;
                bassEnv *= 0.9982;

                // 5. Lush stereo analog Pad (4-voice detuned saw through slow LFO filter)
                lfoPhase += 2.0 * Math.PI * 0.14 / SAMPLE_RATE;
                double lfo = 0.5 + 0.5 * Math.sin(lfoPhase);
                double[] chord = PAD_CHORDS[bar];
                double pL = 0.0, pR = 0.0;
                for (int v = 0; v < 4; v++) {
                    double f = chord[v];
                    padP1[v] = (padP1[v] + (f * 0.9972) / SAMPLE_RATE) % 1.0;
                    padP2[v] = (padP2[v] + (f * 1.0028) / SAMPLE_RATE) % 1.0;
                    double s1 = padP1[v] * 2.0 - 1.0;
                    double s2 = padP2[v] * 2.0 - 1.0;
                    pL += (s1 * 0.65 + s2 * 0.35) * 0.22;
                    pR += (s2 * 0.65 + s1 * 0.35) * 0.22;
                }
                double pCut = 0.038 + 0.065 * lfo + 0.04 * combatMix * smoothIntensity;
                padLpL += (pL - padLpL) * pCut;
                padLpR += (pR - padLpR) * pCut;
                double padGain = (0.36 + 0.24 * menuMix) * (0.68 + 0.32 * sidechain);

                // 6. Plucky Cyber-Arena Arpeggio with stereo ping-pong delay
                double arp = 0.0;
                if (arpEnv > 0.0008) {
                    arpPhase1 = (arpPhase1 + arpFreq / SAMPLE_RATE) % 1.0;
                    arpPhase2 = (arpPhase2 + (arpFreq * 1.0035) / SAMPLE_RATE) % 1.0;
                    double aRaw = ((arpPhase1 * 2.0 - 1.0) + (arpPhase2 * 2.0 - 1.0)) * 0.45;
                    double aCut = 0.06 + 0.26 * arpEnv;
                    arpLp += (aRaw - arpLp) * aCut;
                    arp = arpLp * arpEnv;
                    arpEnv *= 0.9985;
                }
                double arpDryL = arp * (0.5 - arpPan * 0.35);
                double arpDryR = arp * (0.5 + arpPan * 0.35);
                double echoL = dl[diL];
                double echoR = dr[diR];
                dl[diL] = arpDryL + echoR * 0.32;
                dr[diR] = arpDryR + echoL * 0.32;
                if (++diL >= DELAY_L) diL = 0;
                if (++diR >= DELAY_R) diR = 0;

                double arpGain = 0.20 * menuMix + (0.14 + 0.28 * smoothIntensity) * combatMix;
                double drumGain = 0.24 * menuMix + (0.72 + 0.22 * smoothIntensity) * combatMix;
                double bassGain = 0.38 * menuMix + (0.68 + 0.16 * smoothIntensity) * combatMix;

                double mixL = padLpL * padGain
                        + bass * bassGain
                        + (kick * 0.72 + snare * 0.48 + hat * 0.32) * drumGain
                        + (arpDryL + echoL * 0.48) * arpGain;
                double mixR = padLpR * padGain
                        + bass * bassGain
                        + (kick * 0.72 + snare * 0.50 + hat * 0.38) * drumGain
                        + (arpDryR + echoR * 0.48) * arpGain;

                double g = masterGain * duckGain;
                double outL = Math.tanh(mixL * 1.15) * g;
                double outR = Math.tanh(mixR * 1.15) * g;

                out[i * 2] = (short) Math.round(Math.max(-0.98, Math.min(0.98, outL)) * 32767.0);
                out[i * 2 + 1] = (short) Math.round(Math.max(-0.98, Math.min(0.98, outR)) * 32767.0);
            }
        }

        private void triggerStep(int bar, int step) {
            boolean combat = combatMix > 0.35;
            boolean highHeat = smoothIntensity > 0.58;

            // Kick: steady four-on-the-floor in combat + syncopated push on bar 3/7; gentle pulse in menu
            boolean kickHit = (step == 0 || step == 8)
                    || (combat && (step == 4 || step == 12))
                    || (combat && highHeat && (bar == 3 || bar == 7) && step == 14);
            if (kickHit) {
                kickEnv = (step == 0 || step == 8) ? 1.0 : 0.88;
                kickPhase = 0.0;
                sidechain = Math.min(sidechain, combat ? 0.32 : 0.62);
            }

            // Snare: crisp backbeat on 4 & 12 in combat + fill on bar 7 step 15
            boolean snareHit = combat && (step == 4 || step == 12
                    || (highHeat && bar == 7 && (step == 14 || step == 15)));
            if (snareHit) {
                snareEnv = (step == 4 || step == 12) ? 0.85 : 0.55;
                snareBodyPhase = 0.0;
            }

            // Hi-Hat: 8ths in calm combat, driving 16ths when heated
            boolean hatHit = combat && ((step & 1) == 0 || (highHeat && (step & 1) == 1));
            if (hatHit) {
                boolean open = (step == 2 || step == 10) && highHeat;
                hatEnv = open ? 0.72 : ((step & 3) == 2 ? 0.52 : 0.32);
                hatDecay = open ? 0.9986 : 0.9945;
            }

            // Bassline: driving 16th-note pulse with octave jumps in combat, warm half-bar pulse in menu
            double root = BASS_HZ[bar];
            if (combat) {
                boolean octJump = (step == 3 || step == 7 || step == 11 || (highHeat && step == 15));
                bassFreq = octJump ? root * 2.0 : root;
                bassEnv = (step % 4 == 0) ? 1.0 : 0.72;
            } else if (step == 0 || step == 8) {
                bassFreq = root;
                bassEnv = 0.65;
            }

            // Cyber-arena arpeggio
            double note = ARP_PATTERNS[bar >> 1][step];
            if (note > 0.0) {
                boolean menuNote = (step == 0 || step == 4 || step == 10 || step == 14);
                if (combat || menuNote) {
                    arpFreq = (highHeat && bar >= 4 && (step == 10 || step == 14))
                            ? note * 2.0 : note;
                    arpEnv = combat ? (0.62 + 0.35 * smoothIntensity) : 0.45;
                    arpPan = ((step & 1) == 0) ? -0.65 : 0.65;
                }
            }
        }
    }

    private MusicEngine() {
    }
}
