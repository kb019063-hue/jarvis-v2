package com.arena.duelist;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Build;
import android.view.DisplayCutout;
import android.view.MotionEvent;
import android.util.Log;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowInsets;

import java.util.Arrays;
import java.util.Collections;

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

    private static final int INPUT_DOWN = 0;
    private static final int INPUT_MOVE = 1;
    private static final int INPUT_UP = 2;
    private static final int INPUT_CANCEL = 3;
    private static final int INPUT_CAPACITY = 128;

    private final Object loopGuard = new Object();
    private final InputQueue inputQueue = new InputQueue();
    private final InputSample inputSample = new InputSample();
    private volatile GameThread thread;
    private final Game game;
    private final FrameHealth frameHealth;
    private volatile boolean running;
    private volatile boolean foreground;
    private volatile boolean hardwareCanvasDisabled;
    // UI-thread-only view dimensions and most recently requested Surface size.
    // A fixed buffer size is not the same thing as the touch/view dimensions.
    private int viewportW, viewportH;
    private int requestedBufferW, requestedBufferH;
    /** Scratch {left, right} logical insets for the system-gesture exclusion. */
    private final float[] gestureInset = new float[2];
    /** Last exclusion widths actually applied, so surface churn allocates nothing. */
    private int appliedExclusionLeft = -1, appliedExclusionRight = -1;
    private final java.util.concurrent.atomic.AtomicInteger pendingVibrateMs =
            new java.util.concurrent.atomic.AtomicInteger();

    /**
     * UI input has its own tiny critical section and is consumed by the game
     * thread. Pointer callbacks therefore never queue behind a long draw while
     * Game's monitor is held. Overflow collapses to CANCEL so no control can be
     * left stuck; no per-event objects are allocated.
     */
    private static final class InputQueue {
        private final int[] kind = new int[INPUT_CAPACITY];
        private final int[] pointer = new int[INPUT_CAPACITY];
        private final float[] x = new float[INPUT_CAPACITY];
        private final float[] y = new float[INPUT_CAPACITY];
        private int head;
        private int size;
        private boolean backPending;

        synchronized boolean offer(int eventKind, int pointerId, float px, float py) {
            // Coalesce drags. A finger reports up to two MOVE events per frame,
            // and a hitch of a few hundred milliseconds used to fill all 128
            // slots and collapse the whole queue to CANCEL - every stick and
            // button released at once, in the middle of a fight. Only the
            // newest position per pointer can matter, so overwrite it. DOWN,
            // UP and CANCEL always take their own slot, so a release can never
            // be lost to coalescing.
            if (eventKind == INPUT_MOVE && size > 0) {
                for (int i = size - 1; i >= 0; i--) {
                    int idx = (head + i) % INPUT_CAPACITY;
                    if (pointer[idx] == pointerId) {
                        if (kind[idx] == INPUT_MOVE) {
                            x[idx] = px;
                            y[idx] = py;
                            return true;
                        }
                        // Never coalesce across a DOWN/UP/CANCEL boundary for this pointer.
                        break;
                    }
                }
            }
            if (size == INPUT_CAPACITY) {
                if (eventKind == INPUT_MOVE) {
                    return true;
                }
                head = 0;
                size = 1;
                kind[0] = INPUT_CANCEL;
                pointer[0] = -1;
                x[0] = y[0] = 0f;
                notifyAll();
                return eventKind == INPUT_CANCEL;
            }
            int tail = (head + size) % INPUT_CAPACITY;
            kind[tail] = eventKind;
            pointer[tail] = pointerId;
            x[tail] = px;
            y[tail] = py;
            size++;
            // Only wake a sleeping idle loop on press/release/cancel, never on
            // high-frequency MOVE drags (which otherwise defeat the 30 Hz menu cap).
            if (eventKind != INPUT_MOVE) {
                notifyAll();
            }
            return true;
        }

        synchronized void cancel() {
            head = 0;
            size = 1;
            kind[0] = INPUT_CANCEL;
            pointer[0] = -1;
            x[0] = y[0] = 0f;
            notifyAll();
        }

        synchronized void requestBack() {
            backPending = true;
            notifyAll();
        }

        synchronized boolean consumeBack() {
            if (!backPending) return false;
            backPending = false;
            return true;
        }

        /**
         * True when a press, release, cancel, or back action is waiting. Those
         * change what the next frame shows, so the render loop stops sleeping
         * for them; a MOVE-only backlog does not, which keeps an idle menu at
         * its 30 Hz budget instead of redrawing for every drag sample.
         */
        synchronized boolean hasPendingPress() {
            if (backPending) return true;
            int idx = head;
            for (int i = 0; i < size; i++) {
                if (kind[idx] != INPUT_MOVE) return true;
                idx = (idx + 1) % INPUT_CAPACITY;
            }
            return false;
        }

        synchronized boolean poll(InputSample out) {
            if (size == 0) return false;
            out.kind = kind[head];
            out.pointer = pointer[head];
            out.x = x[head];
            out.y = y[head];
            head = (head + 1) % INPUT_CAPACITY;
            size--;
            return true;
        }
    }

    private static final class InputSample {
        int kind;
        int pointer;
        float x;
        float y;
    }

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
            public void announce(String text, float pitch, float volume) {
                MainActivity.speak(text, pitch, volume);
            }

            @Override
            public void setBright(boolean on) {
                MainActivity.keepBright(GameView.this, on);
            }

            @Override
            public void vibrate(int ms) {
                if (ms <= 0) return;
                if (running && thread != null) {
                    int prev;
                    do {
                        prev = pendingVibrateMs.get();
                        if (ms <= prev) return;
                    } while (!pendingVibrateMs.compareAndSet(prev, ms));
                } else {
                    MainActivity.buzz(GameView.this, ms);
                }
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
            public void sfx(int id, float volume, float rate, float pan) {
                MainActivity.playSfx(id, volume, rate, pan);
            }

            @Override
            public void syncMusic(int mode, boolean enabled, float volume, float intensity) {
                MainActivity.syncMusic(mode, enabled, volume, intensity);
            }

            @Override
            public void duckMusic(float depth, float holdSec) {
                MainActivity.duckMusic(depth, holdSec);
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

            @Override
            public void refreshGestureExclusion() {
                post(gestureExclusionUpdate);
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
        // Insets can still be zero during the first traversal; re-read them
        // from the message queue once the layout has settled.
        post(safeInsetUpdate);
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
        if (width <= 0 || height <= 0) return;
        if (viewportW != width || viewportH != height) {
            viewportW = width;
            viewportH = height;
            game.resize(width, height);
        }
        updateSafeInsets();
    }

    /**
     * Feed display-cutout and system-gesture geometry to the game. The app runs
     * edge to edge (LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES), so without this
     * the 3P/4P corner sticks and the pause glyph sat underneath a landscape
     * notch, and a thumb resting near either edge could be claimed by the
     * system back gesture instead of the stick.
     */
    private void updateSafeInsets() {
        if (game == null) return;
        int l = 0, t = 0, r = 0, b = 0;
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                WindowInsets insets = getRootWindowInsets();
                DisplayCutout cutout = insets == null ? null : insets.getDisplayCutout();
                if (cutout != null) {
                    l = cutout.getSafeInsetLeft();
                    t = cutout.getSafeInsetTop();
                    r = cutout.getSafeInsetRight();
                    b = cutout.getSafeInsetBottom();
                }
            } catch (RuntimeException e) {
                // Some OEM builds throw from getRootWindowInsets() while the
                // window is being re-created. Edge-to-edge geometry is a
                // cosmetic constraint, never a reason to crash a match.
                Diagnostics.get().mark("insets_failed");
                Log.w("StickDuelist", "Could not read display cutout insets", e);
            }
        }
        game.setSafeInsets(l, t, r, b);
        applyGestureExclusion();
    }

    /** Keeps the system back gesture out of the two on-screen stick columns. */
    private void applyGestureExclusion() {
        if (Build.VERSION.SDK_INT < 29) return;
        int w = viewportW, h = viewportH;
        if (w <= 0 || h <= 0) return;
        game.controlGestureExclusion(gestureInset);
        float unitsToPx = h / 540f;
        int left = Math.min(w / 2, Math.round(gestureInset[0] * unitsToPx));
        int right = Math.min(w / 2, Math.round(gestureInset[1] * unitsToPx));
        if (left == appliedExclusionLeft && right == appliedExclusionRight) return;
        try {
            appliedExclusionLeft = left;
            appliedExclusionRight = right;
            if (left <= 0 && right <= 0) {
                setSystemGestureExclusionRects(Collections.<Rect>emptyList());
            } else {
                setSystemGestureExclusionRects(Arrays.asList(
                        new Rect(0, 0, left, h),
                        new Rect(w - right, 0, w, h)));
            }
        } catch (RuntimeException e) {
            Diagnostics.get().mark("gesture_exclusion_failed");
            Log.w("StickDuelist", "Could not set gesture exclusion rects", e);
        }
    }

    /** Re-reads insets once the first layout pass has produced them. */
    private final Runnable safeInsetUpdate = new Runnable() {
        @Override public void run() { updateSafeInsets(); }
    };

    /** Refreshes gesture exclusion strips when control layout changes in-game. */
    private final Runnable gestureExclusionUpdate = new Runnable() {
        @Override public void run() { applyGestureExclusion(); }
    };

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
        inputQueue.cancel();
        // Stop the render thread BEFORE suspending. suspend() flushes the
        // profile durably and takes the same monitor the loop holds for a
        // whole frame, so calling it first made onPause wait behind the frame
        // it was interrupting (and let one more tick run). With the loop down,
        // the durable commit is uncontended and cannot race a tick.
        stopLoop();
        game.suspend();
    }

    /**
     * Window focus loss. Runs on the UI thread, so it must not take the game
     * monitor or touch disk: {@link Game#requestFocusPause()} only raises a
     * flag that the next tick consumes. The loop keeps drawing the pause
     * overlay exactly as it did before.
     */
    public void onFocusLost() {
        inputQueue.cancel();
        game.requestFocusPause();
    }

    private void queueInput(int kind, int pointerId, float x, float y) {
        if (!inputQueue.offer(kind, pointerId, x, y)) {
            Diagnostics.get().mark("input_queue_overflow");
        }
    }

    /**
     * Sleeps out the rest of the frame, but wakes immediately for a press or a
     * release. Sleeping a full 33 ms idle frame before reading a tap added a
     * whole frame of input latency to every menu, and the same wait existed in
     * combat. The queue monitor doubles as the wake-up channel, so a press that
     * arrives between the check and the wait cannot be missed.
     */
    private boolean idleWait(long sleepNs) {
        if (sleepNs <= 0L) return true;
        long deadlineNs = System.nanoTime() + sleepNs;
        synchronized (inputQueue) {
            while (running && !inputQueue.hasPendingPress()) {
                long remNs = deadlineNs - System.nanoTime();
                if (remNs <= 0L) {
                    break;
                }
                long ms = remNs / 1_000_000L;
                int nsPart = (int) (remNs % 1_000_000L);
                try {
                    inputQueue.wait(ms, nsPart);
                } catch (InterruptedException ie) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Non-blocking back-button handler for MainActivity.onBackPressed().
     * Avoids taking Game's monitor on the UI thread while duelist-loop is
     * drawing: returns false immediately when the title screen should exit,
     * otherwise queues the back action onto the loop thread.
     */
    public boolean requestBack() {
        if (game.canExitOnBack()) {
            return false;
        }
        if (running && thread != null) {
            inputQueue.requestBack();
            return true;
        }
        return game.backPressed();
    }

    /** Runs only on duelist-loop, making simulation input single-thread-owned. */
    private void drainInput() {
        if (inputQueue.consumeBack()) {
            game.backPressed();
        }
        while (inputQueue.poll(inputSample)) {
            switch (inputSample.kind) {
                case INPUT_DOWN:
                    game.pointerDown(inputSample.pointer, inputSample.x, inputSample.y);
                    break;
                case INPUT_MOVE:
                    game.pointerMove(inputSample.pointer, inputSample.x, inputSample.y);
                    break;
                case INPUT_UP:
                    game.pointerUp(inputSample.pointer, inputSample.x, inputSample.y);
                    break;
                default:
                    game.pointerCancel();
                    break;
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int i = e.getActionIndex();
                queueInput(INPUT_DOWN, e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                int n = e.getPointerCount();
                for (int i = 0; i < n; i++) {
                    queueInput(INPUT_MOVE, e.getPointerId(i), e.getX(i), e.getY(i));
                }
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int i = e.getActionIndex();
                queueInput(INPUT_UP, e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            }
            case MotionEvent.ACTION_CANCEL: {
                Diagnostics.get().mark("action_cancel");
                inputQueue.cancel();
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

    private Canvas lockBestCanvas(SurfaceHolder holder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !hardwareCanvasDisabled) {
            try {
                return holder.lockHardwareCanvas();
            } catch (UnsupportedOperationException e) {
                hardwareCanvasDisabled = true;
                Diagnostics.get().mark("hw_canvas_unsupported");
                Log.w("StickDuelist", "Hardware canvas unsupported; falling back to software", e);
            }
        }
        return holder.lockCanvas();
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
                long frameStartNs = System.nanoTime();
                long simulationStartNs = frameStartNs;
                drainInput();
                int steps = clock.advance(frameStartNs, game.loopPacePercent());
                boolean activeMatch = game.wantsHighFrameRate();
                for (int i = 0; i < steps && alive && running && thread == this; i++) {
                    game.tick(FIXED_DT);
                }
                int vibMs = pendingVibrateMs.getAndSet(0);
                if (vibMs > 0) {
                    MainActivity.buzz(GameView.this, vibMs);
                }
                long simulationNs = System.nanoTime() - simulationStartNs;

                if (!alive || !running || thread != this) break;
                Canvas c = null;
                boolean drawn = false, posted = false;
                long surfaceLockNs = 0L, drawNs = 0L, surfacePostNs = 0L;
                long surfaceLockStartNs = System.nanoTime();
                try {
                    c = lockBestCanvas(holder);
                    surfaceLockNs = System.nanoTime() - surfaceLockStartNs;
                    if (c != null) {
                        long drawStartNs = System.nanoTime();
                        synchronized (holder) {
                            if (alive && running && thread == this) {
                                game.drawToSurface(c);
                                drawn = true;
                            }
                        }
                        drawNs = System.nanoTime() - drawStartNs;
                    }
                } catch (IllegalArgumentException | IllegalStateException e) {
                    surfaceLockNs = System.nanoTime() - surfaceLockStartNs;
                    Log.w("StickDuelist", "Surface unavailable during rendering", e);
                } finally {
                    if (c != null) {
                        long postStartNs = System.nanoTime();
                        try {
                            holder.unlockCanvasAndPost(c);
                            posted = true;
                        } catch (IllegalArgumentException | IllegalStateException e) {
                            Log.w("StickDuelist", "Surface unavailable during posting", e);
                        } finally {
                            surfacePostNs = System.nanoTime() - postStartNs;
                        }
                    }
                }

                long targetNs = targetFrameIntervalNs(activeMatch);
                if (drawn && posted) {
                    long qualityStartNs = System.nanoTime();
                    game.noteFrameTime(qualityStartNs - frameStartNs, simulationNs + drawNs);
                    simulationNs += System.nanoTime() - qualityStartNs;
                }
                long spentNs = System.nanoTime() - frameStartNs;
                if (drawn && posted) {
                    frameHealth.onFrame(spentNs, targetNs, simulationNs,
                            surfaceLockNs, drawNs, surfacePostNs);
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
                    if (!idleWait(sleepNs)) return;
                } else {
                    // The frame is already over budget. Yield so lifecycle and
                    // Surface callbacks still get CPU even on a saturated core.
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

    /** Focus regained: drop any focus-loss pause the loop has not applied. */
    public void onFocusGained() {
        game.clearFocusPause();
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
