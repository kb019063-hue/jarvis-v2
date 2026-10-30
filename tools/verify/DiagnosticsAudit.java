import android.content.Context;
import android.net.Uri;
import com.arena.duelist.Diagnostics;
import com.arena.duelist.FrameHealth;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.concurrent.BlockingQueue;

/** Proves the on-device recorder writes parseable JSONL and exports a copy. */
public final class DiagnosticsAudit {

    static int checks;
    static int fails;

    static void check(String name, boolean ok, String detail) {
        checks++;
        if (!ok) {
            fails++;
        }
        System.out.println((ok ? "PASS " : "FAIL ") + name
                + (detail.isEmpty() ? "" : "  [" + detail + "]"));
    }

    static String readAll(File f) throws IOException {
        InputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            in.close();
        }
    }

    static void forceReportWindow(FrameHealth h) throws Exception {
        Field f = FrameHealth.class.getDeclaredField("lastReportNs");
        f.setAccessible(true);
        f.setLong(h, System.nanoTime() - 6_000_000_000L);
    }

    public static void main(String[] args) throws Exception {
        File dir = new File(System.getProperty("java.io.tmpdir"),
                "duelist-diag-audit-" + System.nanoTime());
        System.setProperty("duelist.external.dir", dir.getAbsolutePath());
        System.setProperty("duelist.test.version", "9.8.7");
        System.setProperty("duelist.test.versionCode", "109876");
        Context ctx = new Context() {
            @Override public String getPackageName() { return "com.arena.duelist.debug"; }
        };
        Diagnostics d = Diagnostics.get();
        d.attach(ctx);

        check("start creates a report", d.start(ctx, "AUDIT 4P FFA"), "");
        check("recording flag is on", d.isRecording(), "");
        check("path points at diagnostics dir", d.currentPath().contains("diagnostics"),
                d.currentPath());
        Field queueField = Diagnostics.class.getDeclaredField("queue");
        queueField.setAccessible(true);
        BlockingQueue<?> queue = (BlockingQueue<?>) queueField.get(d);
        int queueCapacity = queue.size() + queue.remainingCapacity();
        check("pending record queue is bounded", queueCapacity == 256,
                "capacity=" + queueCapacity);

        // Direct snapshot parsing.
        d.onReport("frames=300 p50=8.2ms p95=17.9ms p99=31.4ms dropped=12 "
                + "gcCountDelta=2 gcTimeDelta=6 battery=78% thermal=0 api=29");
        d.mark("action_cancel");
        d.mark("tts_init_failed");

        // Real FrameHealth -> ReportSink path.
        FrameHealth h = new FrameHealth();
        long target = 1_000_000_000L / 60L;
        for (int i = 0; i < 60; i++) {
            h.onFrame(9_000_000L, target);
        }
        forceReportWindow(h);
        h.maybeReport(ctx, d);

        File src = d.currentFile();
        check("currentFile is non-null", src != null, "");
        d.stop();
        check("recording flag is off after stop", !d.isRecording(), "");
        check("report file exists", src != null && src.exists(),
                src == null ? "null" : src.getAbsolutePath());

        String text = readAll(src);
        check("meta line present", text.contains("\"type\":\"meta\""), "");
        check("real installed version and debug package are recorded",
                text.contains("\"package\":\"com.arena.duelist.debug\"")
                        && text.contains("\"versionName\":\"9.8.7\"")
                        && text.contains("\"versionCode\":109876"), "");
        check("session recorded", text.contains("\"session\":\"AUDIT 4P FFA\""), "");
        check("device api recorded", text.contains("\"api\":29"), "");
        check("report line has p95", text.contains("\"p95\":17.9"), "");
        check("report line has dropped", text.contains("\"dropped\":12"), "");
        check("report line from FrameHealth sink", text.contains("\"frames\":60"), "");
        check("action_cancel event recorded", text.contains("\"name\":\"action_cancel\""), "");
        check("tts event recorded", text.contains("\"name\":\"tts_init_failed\""), "");
        check("stop event recorded", text.contains("\"name\":\"recording_stopped\""), "");
        check("ms and % suffixes stripped", !text.contains("17.9ms") && !text.contains("78%"), "");

        File exported = new File(dir, "exported-report.jsonl");
        boolean copied = d.copyTo(Uri.fromFile(exported));
        check("copyTo exports a file", copied && exported.exists(), "");
        check("exported bytes match source", copied && readAll(exported).equals(text), "");

        // A quick stop/start used to reuse the second-resolution filename and
        // silently truncate the report that the user had just recorded.
        check("second session starts", d.start(ctx, "RAPID RESTART"), "");
        File second = d.currentFile();
        d.mark("second_session_marker");
        d.stop();
        check("rapid restart keeps distinct complete reports",
                second != null && !second.equals(src) && second.exists()
                        && readAll(src).equals(text)
                        && readAll(second).contains("second_session_marker"),
                second == null ? "null" : second.getName());

        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) {
            System.exit(1);
        }
    }
}
