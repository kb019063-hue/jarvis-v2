package com.arena.duelist;

import android.content.Context;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.util.Log;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

/**
 * Game surface. Owns the world + render loop. Input is forwarded as simple
 * pointer events; the Game logic decides what they mean per screen.
 */
public final class GameView extends SurfaceView implements SurfaceHolder.Callback {

    private static final long ACTIVE_FRAME_NS = 1_000_000_000L / 60L;
    private static final long IDLE_FRAME_NS = 1_000_000_000L / 30L;
    private static final float FIXED_DT = 1f / 60f;
    private static final float MAX_ELAPSED = 0.10f;
    // Seven fixed steps can consume the 100 ms elapsed cap plus one prior fraction.
    private static final int MAX_STEPS = 7;

    private GameThread thread;
    private final Game game;
    private final FrameHealth frameHealth;
    private volatile boolean running;
    private boolean foreground;

    public GameView(Context context) {
        super(context);
        setFocusable(true);
        getHolder().addCallback(this);
        frameHealth = new FrameHealth();
        game = new Game(context, new Game.Host() {
            @Override
            public void announce(String text) {
                MainActivity.speak(text);
            }

            @Override
            public void announce(String text, float pitch) {
                MainActivity.speak(text, pitch);
            }

            @Override
            public void setBright(boolean on) {
                MainActivity.keepBright(GameView.this, on);
            }

            @Override
            public void vibrate(int ms) {
                MainActivity.buzz(GameView.this, ms);
            }

            @Override
            public void sfx(int id) {
                MainActivity.playSfx(id);
            }

            @Override
            public void sfx(int id, float volume, float rate) {
                MainActivity.playSfx(id, volume, rate);
            }

            @Override
            public void startDiagnostics(String session) {
                MainActivity.startDiagnostics(session);
            }

            @Override
            public void stopDiagnostics() {
                MainActivity.stopDiagnostics();
            }

            @Override
            public boolean diagnosticsRecording() {
                return MainActivity.diagnosticsRecording();
            }

            @Override
            public String diagnosticsPath() {
                return MainActivity.diagnosticsPath();
            }

            @Override
            public void exportDiagnostics() {
                MainActivity.exportDiagnostics();
            }

            @Override
            public void markDiagnostics(String event) {
                MainActivity.markDiagnostics(event);
            }
        });
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        Diagnostics.get().mark("surface_created");
        if (!foreground || running || !holder.getSurface().isValid()) {
            return;
        }
        if (thread != null && thread.isAlive()) {
            // A slow surface unlock must finish before another loop can own it.
            removeCallbacks(retryStart);
            postDelayed(retryStart, 32);
            return;
        }
        running = true;
        thread = new GameThread(getHolder());
        thread.start();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        Diagnostics.get().mark("surface_changed_" + width + "x" + height);
        game.resize(width, height);
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        Diagnostics.get().mark("surface_destroyed");
        stopLoop();
    }

    public void stopLoop() {
        running = false;
        GameThread t = thread;
        removeCallbacks(retryStart);
        if (t != null) {
            t.quit();
            t.interrupt();
            try {
                t.join(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (!t.isAlive()) {
                thread = null;
            } else {
                Log.w("StickDuelist", "Waiting for previous surface loop to terminate");
            }
        }
    }

    private final Runnable retryStart = new Runnable() {
        @Override public void run() { reacquire(); }
    };

    public void pauseLoop() {
        Diagnostics.get().mark("app_pause");
        foreground = false;
        game.suspend();
        stopLoop();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int i = e.getActionIndex();
                game.pointerDown(e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                int n = e.getPointerCount();
                for (int i = 0; i < n; i++) {
                    game.pointerMove(e.getPointerId(i), e.getX(i), e.getY(i));
                }
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int i = e.getActionIndex();
                game.pointerUp(e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            }
            case MotionEvent.ACTION_CANCEL: {
                Diagnostics.get().mark("action_cancel");
                game.pointerCancel();
                break;
            }
            default:
                break;
        }
        return true;
    }

    /** Fixed-ish timestep render/draw loop. */
    static long targetFrameIntervalNs(boolean activeMatch) {
        return activeMatch ? ACTIVE_FRAME_NS : IDLE_FRAME_NS;
    }

    private final class GameThread extends Thread {

        private final SurfaceHolder holder;
        private volatile boolean alive = true;

        GameThread(SurfaceHolder holder) {
            super("duelist-loop");
            this.holder = holder;
        }

        void quit() {
            alive = false;
        }

        @Override
        public void run() {
            long last = System.nanoTime();
            float accumulator = 0f;
            while (alive && running) {
                long now = System.nanoTime();
                float elapsed = (now - last) / 1_000_000_000f;
                last = now;
                accumulator += Math.min(elapsed, MAX_ELAPSED);
                int steps = 0;
                while (alive && running && accumulator >= FIXED_DT && steps < MAX_STEPS) {
                    game.tick(FIXED_DT);
                    accumulator -= FIXED_DT;
                    steps++;
                }
                if (steps == MAX_STEPS && accumulator >= FIXED_DT) {
                    // Drop only whole overdue ticks after sustained overload; retain
                    // the fractional remainder so one hitch does not reset phase.
                    accumulator %= FIXED_DT;
                }

                if (!alive || !running) break;
                Canvas c = null;
                try {
                    c = holder.lockCanvas();
                    if (c != null) {
                        synchronized (holder) {
                            if (alive && running) game.draw(c);
                        }
                    }
                } catch (IllegalArgumentException | IllegalStateException e) {
                    Log.w("StickDuelist", "Surface unavailable during rendering", e);
                } finally {
                    if (c != null) {
                        try {
                            holder.unlockCanvasAndPost(c);
                        } catch (IllegalArgumentException | IllegalStateException e) {
                            Log.w("StickDuelist", "Surface unavailable during posting", e);
                        }
                    }
                }

                long spentNs = System.nanoTime() - now;
                long targetNs = targetFrameIntervalNs(game.wantsHighFrameRate());
                frameHealth.onFrame(spentNs, targetNs);
                // AUTO quality uses real work time (not the sleep/schedule
                // budget) to decide whether to lower the internal resolution.
                game.noteFrameTime(spentNs);
                frameHealth.maybeReport(getContext(), Diagnostics.get());
                long sleepNs = targetNs - spentNs;
                if (sleepNs > 0L) {
                    try {
                        Thread.sleep(sleepNs / 1_000_000L, (int) (sleepNs % 1_000_000L));
                    } catch (InterruptedException ie) {
                        return;
                    }
                } else {
                    // The frame is already over budget. Spinning straight back
                    // into lockCanvas() pegs a core and starves the UI thread,
                    // which needs the Game lock for pointer events.
                    Thread.yield();
                }
            }
        }
    }

    /** Convenience accessor used by MainActivity for back-press handling. */
    public Game game() {
        return game;
    }

    public void resumeLoop() {
        foreground = true;
        Diagnostics.get().mark("app_resume");
        reacquire();
    }

    /** Called on resume: restart the loop if the surface is still alive. */
    public void reacquire() {
        if (!foreground) {
            return;
        }
        if (!running && getHolder().getSurface().isValid()) {
            surfaceCreated(getHolder());
        }
    }
}
