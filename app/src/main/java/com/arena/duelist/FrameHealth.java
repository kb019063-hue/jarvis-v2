package com.arena.duelist;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * On-device frame telemetry.
 *
 * The headless harness can prove logic and Canvas call sequences, but it cannot
 * measure ART/GC, GPU raster cost, battery or thermal state. GameView feeds one
 * sample per rendered frame into this ring buffer; every five seconds the loop
 * logs p50/p95/p99 loop work time, simulation/input, Surface lock, Canvas draw
 * and Surface post phase averages/maxima, budget overruns (named `dropped` in
 * the existing schema), GC deltas and the platform battery/thermal snapshot.
 * This is still loop wall time, not a display-present or GPU profiler. No object
 * is allocated on the per-frame path.
 *
 * This is deliberately platform-API-light: battery, thermal and GC values are
 * read reflectively so the class also compiles against the headless stubs.
 */
public final class FrameHealth {

    /** Optional sink for the 5-second snapshot (e.g. the on-device recorder). */
    public interface ReportSink {
        void onReport(String snapshot);
    }

    private static final String TAG = "StickDuelist/FrameHealth";
    private static final int SAMPLE_CAP = 4096;
    private static final long REPORT_INTERVAL_NS = 5_000_000_000L;

    private final long[] samples = new long[SAMPLE_CAP];
    private final long[] scratch = new long[SAMPLE_CAP];
    private int count;
    private int next;
    private long droppedFrames;
    private long totalNs;
    private long simulationNs;
    private long surfaceLockNs;
    private long drawNs;
    private long surfacePostNs;
    private long maxSimulationNs;
    private long maxSurfaceLockNs;
    private long maxDrawNs;
    private long maxSurfacePostNs;
    private long lastReportNs;
    private long lastGcCount = -1L;
    private long lastGcTime = -1L;

    public FrameHealth() {
        lastReportNs = System.nanoTime();
    }

    /** Compatibility overload used by existing probes. */
    public void onFrame(long spentNs, long targetNs) {
        onFrame(spentNs, targetNs, spentNs, 0L, 0L, 0L);
    }

    /**
     * Called once per rendered frame. All phase arguments are wall time and the
     * hot path remains allocation-free. The residual between total and phases
     * is reported as scheduler/loop overhead rather than hidden in rendering.
     */
    public void onFrame(long spentNs, long targetNs, long simulation,
                        long surfaceLock, long drawing, long surfacePost) {
        spentNs = Math.max(0L, spentNs);
        simulation = Math.max(0L, simulation);
        surfaceLock = Math.max(0L, surfaceLock);
        drawing = Math.max(0L, drawing);
        surfacePost = Math.max(0L, surfacePost);
        samples[next] = spentNs;
        next = (next + 1) % SAMPLE_CAP;
        if (count < SAMPLE_CAP) {
            count++;
        }
        if (spentNs > targetNs) {
            droppedFrames++;
        }
        totalNs += spentNs;
        simulationNs += simulation;
        surfaceLockNs += surfaceLock;
        drawNs += drawing;
        surfacePostNs += surfacePost;
        maxSimulationNs = Math.max(maxSimulationNs, simulation);
        maxSurfaceLockNs = Math.max(maxSurfaceLockNs, surfaceLock);
        maxDrawNs = Math.max(maxDrawNs, drawing);
        maxSurfacePostNs = Math.max(maxSurfacePostNs, surfacePost);
    }

    /** Cheap on the hot path: only builds a report when the window elapsed. */
    public void maybeReport(Context ctx) {
        maybeReport(ctx, null);
    }

    /** Same as maybeReport, but also hands the snapshot to an optional file sink. */
    public void maybeReport(Context ctx, ReportSink sink) {
        long now = System.nanoTime();
        if (now - lastReportNs < REPORT_INTERVAL_NS || count == 0) {
            return;
        }
        lastReportNs = now;
        String report = snapshot(ctx);
        Log.i(TAG, report);
        if (sink != null) {
            try {
                sink.onReport(report);
            } catch (RuntimeException ignored) {
                // A broken sink must never take down the render loop.
            }
        }
        count = 0;
        next = 0;
        droppedFrames = 0L;
        totalNs = simulationNs = surfaceLockNs = drawNs = surfacePostNs = 0L;
        maxSimulationNs = maxSurfaceLockNs = maxDrawNs = maxSurfacePostNs = 0L;
    }

    /** Test/debug hook: returns the current window summary without clearing it. */
    public String snapshot(Context ctx) {
        if (count == 0) {
            return "frames=0";
        }
        System.arraycopy(samples, 0, scratch, 0, count);
        Arrays.sort(scratch, 0, count);
        long p50 = percentile(0.50);
        long p95 = percentile(0.95);
        long p99 = percentile(0.99);

        long gcCount = readGcStat("art.gc.gc-count");
        long gcTime = readGcStat("art.gc.gc-time");
        long dGc = gcCount >= 0L && lastGcCount >= 0L ? gcCount - lastGcCount : -1L;
        long dGcTime = gcTime >= 0L && lastGcTime >= 0L ? gcTime - lastGcTime : -1L;
        if (gcCount >= 0L) {
            lastGcCount = gcCount;
        }
        if (gcTime >= 0L) {
            lastGcTime = gcTime;
        }

        long phaseTotal = simulationNs + surfaceLockNs + drawNs + surfacePostNs;
        long otherNs = Math.max(0L, totalNs - phaseTotal);
        StringBuilder b = new StringBuilder(384);
        b.append("frames=").append(count)
                .append(" p50=").append(p50 / 1_000_000.0).append("ms")
                .append(" p95=").append(p95 / 1_000_000.0).append("ms")
                .append(" p99=").append(p99 / 1_000_000.0).append("ms")
                .append(" simAvg=").append(simulationNs / (count * 1_000_000.0)).append("ms")
                .append(" lockAvg=").append(surfaceLockNs / (count * 1_000_000.0)).append("ms")
                .append(" drawAvg=").append(drawNs / (count * 1_000_000.0)).append("ms")
                .append(" postAvg=").append(surfacePostNs / (count * 1_000_000.0)).append("ms")
                .append(" otherAvg=").append(otherNs / (count * 1_000_000.0)).append("ms")
                .append(" simMax=").append(maxSimulationNs / 1_000_000.0).append("ms")
                .append(" lockMax=").append(maxSurfaceLockNs / 1_000_000.0).append("ms")
                .append(" drawMax=").append(maxDrawNs / 1_000_000.0).append("ms")
                .append(" postMax=").append(maxSurfacePostNs / 1_000_000.0).append("ms")
                .append(" dropped=").append(droppedFrames)
                .append(" gcCountDelta=").append(dGc)
                .append(" gcTimeDelta=").append(dGcTime)
                .append(" battery=").append(readBatteryPercent(ctx))
                .append("% thermal=").append(readThermalStatus(ctx))
                .append(" api=").append(Build.VERSION.SDK_INT);
        return b.toString();
    }

    public int sampleCount() {
        return count;
    }

    public long droppedFrames() {
        return droppedFrames;
    }

    public long p50() { return percentileValue(0.50); }
    public long p95() { return percentileValue(0.95); }
    public long p99() { return percentileValue(0.99); }

    private long percentileValue(double q) {
        if (count == 0) {
            return -1L;
        }
        System.arraycopy(samples, 0, scratch, 0, count);
        Arrays.sort(scratch, 0, count);
        return percentile(q);
    }

    private long percentile(double q) {
        // Nearest-rank upper definition: ceil(q * N) gives the smallest index
        // whose rank is >= q * N. floor(q * count) was a lower-nearest-rank
        // estimate that systematically underestimated tail latencies at small
        // sample counts (e.g. at 300 frames, p99 used the 297th sample = 3rd
        // fastest, not the slowest).
        int idx = (int) Math.ceil(q * count) - 1;
        if (idx < 0) {
            idx = 0;
        }
        if (idx >= count) {
            idx = count - 1;
        }
        return scratch[idx];
    }

    private static long readGcStat(String key) {
        try {
            Class<?> dbg = Class.forName("android.os.Debug");
            Method m = dbg.getMethod("getRuntimeStat", String.class);
            Object v = m.invoke(null, key);
            if (v instanceof Number) {
                return ((Number) v).longValue();
            }
            if (v != null) {
                return Long.parseLong(v.toString());
            }
        } catch (Throwable ignored) {
            // Not available on this runtime; report -1 rather than crashing.
        }
        return -1L;
    }

    private static int readBatteryPercent(Context ctx) {
        if (ctx == null) {
            return -1;
        }
        try {
            Object manager = ctx.getSystemService(Context.BATTERY_SERVICE);
            if (manager == null) {
                return -1;
            }
            Class<?> cls = Class.forName("android.os.BatteryManager");
            Field prop = cls.getField("BATTERY_PROPERTY_CAPACITY");
            Method get = cls.getMethod("getIntProperty", int.class);
            Object v = get.invoke(manager, prop.getInt(null));
            return v instanceof Number ? ((Number) v).intValue() : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static int readThermalStatus(Context ctx) {
        if (ctx == null || Build.VERSION.SDK_INT < 29) {
            return -2;
        }
        try {
            Object manager = ctx.getSystemService(Context.POWER_SERVICE);
            if (manager == null) {
                return -1;
            }
            Method get = manager.getClass().getMethod("getCurrentThermalStatus");
            Object v = get.invoke(manager);
            return v instanceof Number ? ((Number) v).intValue() : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }
}
