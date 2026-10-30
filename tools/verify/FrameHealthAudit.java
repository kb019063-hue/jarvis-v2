import android.content.Context;
import com.arena.duelist.*;

/** Verifies the on-device frame telemetry ring buffer and report path. */
public final class FrameHealthAudit {
    static int checks, fails;

    static void check(String name, boolean ok, String detail) {
        checks++;
        if (!ok) fails++;
        System.out.println((ok ? "PASS " : "FAIL ") + name
                + (detail.isEmpty() ? "" : "  [" + detail + "]"));
    }

    public static void main(String[] args) {
        FrameHealth h = new FrameHealth();
        long target = 1_000_000_000L / 60L;
        for (int i = 0; i < 90; i++) h.onFrame(8_000_000L, target);
        for (int i = 0; i < 10; i++) h.onFrame(20_000_000L, target);

        check("frame ring buffer keeps every sample", h.sampleCount() == 100,
                "count=" + h.sampleCount());
        check("dropped frames counted against the 60 Hz budget", h.droppedFrames() == 10,
                "dropped=" + h.droppedFrames());
        check("p50 frame time is 8 ms", h.p50() == 8_000_000L, "p50=" + h.p50());
        check("p95 frame time is 20 ms", h.p95() == 20_000_000L, "p95=" + h.p95());
        check("p99 frame time is 20 ms", h.p99() == 20_000_000L, "p99=" + h.p99());

        String report = h.snapshot(new Context());
        check("snapshot includes percentile and platform fields",
                report.contains("p50=") && report.contains("p95=")
                        && report.contains("simAvg=") && report.contains("lockAvg=")
                        && report.contains("drawAvg=") && report.contains("postAvg=")
                        && report.contains("dropped=") && report.contains("battery=")
                        && report.contains("thermal="),
                report);

        // The hot-path report call is a cheap no-op before the 5 s window.
        h.maybeReport(new Context());
        check("maybeReport does not clear samples before its window",
                h.sampleCount() == 100, "count=" + h.sampleCount());

        FrameHealth negative = new FrameHealth();
        negative.onFrame(-5L, target);
        check("negative frame durations clamp to zero",
                negative.p50() == 0L, "p50=" + negative.p50());

        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) System.exit(1);
    }
}
