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
    private static final long MAX_ELAPSED_NS = 100_000_000L;
    // Seven fixed steps can consume the 100 ms elapsed cap plus one prior fraction.
    private static final int MAX_STEPS = 7;

    private final Object loopGuard = new Object();
    private volatile GameThread thread;
    private final Game game;
    private final FrameHealth frameHealth;
    private volatile boolean running;
    private volatile boolean foreground;
    // UI-thread-only view dimensions and most recently requested Surface size.
    // A fixed buffer size is not the same thing as the touch/view dimensions.
    private int viewportW, viewportH;
    private int requestedBufferW, requestedBufferH;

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
        updateSurfaceSize();
        synchronized (loopGuard) {
            if (!foreground || running || !holder.getSurface().isValid()) return;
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
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (game == null) return; // defensive if a platform lays out during construction
        updateViewport(width, height);
        updateSurfaceSize();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        Diagnostics.get().mark("surface_changed_" + width + "x" + height);
        // width/height here describe the buffer, not necessarily the view. A
        // downscaled buffer must never shrink hitboxes or touch coordinates.
        int vw = getWidth(), vh = getHeight();
        updateViewport(vw > 0 && vh > 0 ? vw : width, vw > 0 && vh > 0 ? vh : height);
        updateSurfaceSize();
    }

    private void updateViewport(int width, int height) {
        if (width <= 0 || height <= 0 || (viewportW == width && viewportH == height)) return;
        viewportW = width;
        viewportH = height;
        game.resize(width, height);
    }

    /** Called only on the view/UI thread; setFixedSize itself requests layout. */
    private void updateSurfaceSize() {
        int vw = getWidth(), vh = getHeight();
        if (game == null || vw <= 0 || vh <= 0) return;
        float scale = game.surfaceRenderScale();
        int bw = scale >= 0.999f ? -1 : Math.max(2, Math.round(vw * scale));
        int bh = scale >= 0.999f ? -1 : Math.max(2, Math.round(vh * scale));
        if (bw == requestedBufferW && bh == requestedBufferH) return;
        requestedBufferW = bw;
        requestedBufferH = bh;
        try {
            if (bw < 0) getHolder().setSizeFromLayout();
            else getHolder().setFixedSize(bw, bh);
        } catch (RuntimeException e) {
            // Some OEM Surface implementations may reject a fixed buffer. The
            // renderer detects its actual size and keeps the bitmap fallback.
            Diagnostics.get().mark("surface_resize_failed");
            Log.w("StickDuelist", "Could not resize Surface; using bitmap fallback", e);
        }
    }

    private final Runnable surfaceSizeUpdate = new Runnable() {
        @Override public void run() { updateSurfaceSize(); }
    };

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        Diagnostics.get().mark("surface_destroyed");
        stopLoop();
        requestedBufferW = requestedBufferH = 0;
    }

    public void stopLoop() {
        GameThread t;
        synchronized (loopGuard) {
            running = false;
            t = thread;
            removeCallbacks(retryStart);
            if (t != null) {
                t.quit();
                t.interrupt();
            }
        }
        // Do not hold the guard while joining: a delayed Surface callback must
        // be able to observe the stopped owner and schedule a safe retry.
        if (t != null) {
            try {
                t.join(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            synchronized (loopGuard) {
                if (thread == t && !t.isAlive()) thread = null;
            }
            if (t.isAlive()) Log.w("StickDuelist", "Waiting for previous surface loop to terminate");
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

    /**
     * Wall-time budget for fixed 60 Hz simulation ticks. Percent scales the
     * entire match equally; each tick still receives the original 1/60 second,
     * so physics and hit windows keep their existing per-tick behavior. Integer
     * credits prevent fractional drift and never grant future elapsed time.
     */
    static final class StepClock {
        private static final long TICK_CREDITS = 100_000_000_000L; // ns * 100
        private long lastNs;
        private long credits;

        StepClock(long nowNs) { lastNs = nowNs; }

        int advance(long nowNs, int percent) {
            long elapsed = nowNs - lastNs;
            // Do not grant the same time twice if a source ever goes backwards.
            if (elapsed <= 0L) return 0;
            lastNs = nowNs;
            elapsed = Math.min(elapsed, MAX_ELAPSED_NS);
            int safePercent = Math.max(0, Math.min(100, percent));
            credits += elapsed * 60L * safePercent;
            int steps = (int) Math.min(MAX_STEPS, credits / TICK_CREDITS);
            credits -= steps * TICK_CREDITS;
            if (steps == MAX_STEPS && credits >= TICK_CREDITS) credits %= TICK_CREDITS;
            return steps;
        }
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
            StepClock clock = new StepClock(System.nanoTime());
            float lastScheduledScale = -1f;
            while (alive && running && thread == this) {
                long now = System.nanoTime();
                int steps = clock.advance(now, game.loopPacePercent());
                for (int i = 0; i < steps && alive && running && thread == this; i++) {
                    game.tick(FIXED_DT);
                }

                if (!alive || !running || thread != this) break;
                Canvas c = null;
                boolean drawn = false, posted = false;
                try {
                    c = holder.lockCanvas();
                    if (c != null) {
                        synchronized (holder) {
                            if (alive && running && thread == this) {
                                game.drawToSurface(c);
                                drawn = true;
                            }
                        }
                    }
                } catch (IllegalArgumentException | IllegalStateException e) {
                    Log.w("StickDuelist", "Surface unavailable during rendering", e);
                } finally {
                    if (c != null) {
                        try {
                            holder.unlockCanvasAndPost(c);
                            posted = true;
                        } catch (IllegalArgumentException | IllegalStateException e) {
                            Log.w("StickDuelist", "Surface unavailable during posting", e);
                        }
                    }
                }

                long spentNs = System.nanoTime() - now;
                long targetNs = targetFrameIntervalNs(game.wantsHighFrameRate());
                if (drawn && posted) {
                    frameHealth.onFrame(spentNs, targetNs);
                    game.noteFrameTime(spentNs);
                    frameHealth.maybeReport(getContext(), Diagnostics.get());
                }
                // SurfaceHolder.setFixedSize must run on the UI thread. Read
                // the latest scale there too, so queued requests cannot apply
                // an obsolete tier after a settings change or resize.
                float scale = game.surfaceRenderScale();
                if (scale != lastScheduledScale && post(surfaceSizeUpdate)) {
                    lastScheduledScale = scale;
                }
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
