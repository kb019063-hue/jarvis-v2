package com.arena.duelist;

import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Optional on-device soak recorder.
 *
 * FrameHealth already computes a 5-second frame/GC/battery/thermal snapshot.
 * This class adds a file sink for those snapshots plus lifecycle/audio/touch
 * events, so a human can run a real-phone soak without ADB and then send the
 * resulting .jsonl file for analysis. Writing happens on a dedicated daemon
 * thread; the render loop only offers preformatted lines to a queue.
 */
public final class Diagnostics implements FrameHealth.ReportSink {

    private static final String TAG = "StickDuelist/Diagnostics";
    private static final Diagnostics INSTANCE = new Diagnostics();
    // Fallbacks for headless runs where BuildConfig is not generated. Keep in
    // sync with app/build.gradle.
    private static final String FALLBACK_VERSION_NAME = "0.3.33";
    private static final int FALLBACK_VERSION_CODE = 37;
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    public static Diagnostics get() {
        return INSTANCE;
    }

    private final LinkedBlockingQueue<String> queue = new LinkedBlockingQueue<String>();
    private volatile boolean recording;
    private volatile boolean running;
    private WriterThread writerThread;
    private File currentFile;
    private String currentPath = "";
    private long startMonoNs;
    private Context appContext;

    private Diagnostics() {
    }

    /** Remember an application context so export works even before start(). */
    public synchronized void attach(Context ctx) {
        if (ctx != null && appContext == null) {
            appContext = ctx.getApplicationContext();
        }
    }

    public boolean isRecording() {
        return recording;
    }

    public synchronized File currentFile() {
        return currentFile;
    }

    public synchronized String currentPath() {
        return currentPath;
    }

    public synchronized String currentFileName() {
        return currentFile == null ? "stick-duelist-soak.jsonl" : currentFile.getName();
    }

    /** Shortened path for the in-game status line. */
    public synchronized String shortPath() {
        if (currentPath.isEmpty()) {
            return "";
        }
        int keep = 46;
        return currentPath.length() <= keep
                ? currentPath
                : "..." + currentPath.substring(currentPath.length() - keep);
    }

    /**
     * Begin a new report. On API 28 (Android 9) the file lives under
     * Android/data/&lt;package&gt;/files/diagnostics/, which a normal file
     * manager can browse. No storage permission is required.
     */
    public synchronized boolean start(Context ctx, String session) {
        stop();
        if (ctx == null) {
            Log.w(TAG, "Cannot start diagnostics without a context");
            return false;
        }
        appContext = ctx.getApplicationContext();
        File base = ctx.getExternalFilesDir(null);
        if (base == null) {
            base = ctx.getFilesDir();
        }
        if (base == null) {
            base = ctx.getCacheDir();
        }
        File dir = new File(base, "diagnostics");
        if (!dir.exists() && !dir.mkdirs()) {
            Log.w(TAG, "Could not create diagnostics directory " + dir.getAbsolutePath());
            return false;
        }
        currentFile = new File(dir, "stick-duelist-soak-" + fileStamp() + ".jsonl");
        currentPath = currentFile.getAbsolutePath();
        startMonoNs = System.nanoTime();
        queue.clear();
        running = true;
        recording = true;
        writerThread = new WriterThread();
        writerThread.start();
        offer(metaLine(ctx, session));
        offer(eventLine(0L, "recording_started"));
        Log.i(TAG, "Recording diagnostics to " + currentPath);
        return true;
    }

    /** Flush, write a final event and close the report. Safe to call twice. */
    public synchronized void stop() {
        if (!recording) {
            return;
        }
        offer(eventLine(elapsedMs(), "recording_stopped"));
        running = false;
        recording = false;
        WriterThread t = writerThread;
        if (t != null) {
            t.interrupt();
            try {
                t.join(2000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        writerThread = null;
        Log.i(TAG, "Diagnostics report closed: " + currentPath);
    }

    public void close() {
        stop();
    }

    /** FrameHealth.ReportSink: receives one 5-second snapshot line. */
    @Override
    public synchronized void onReport(String snapshot) {
        if (!recording || snapshot == null) {
            return;
        }
        offer(reportLine(snapshot, elapsedMs()));
    }

    /** Append a timestamped event (pause, cancel, audio failure, user mark...). */
    public synchronized void mark(String event) {
        if (!recording || event == null) {
            return;
        }
        offer(eventLine(elapsedMs(), event));
    }

    /** Copy the finished report to a SAF Uri (e.g. Downloads or Drive). */
    public boolean copyTo(Uri uri) {
        File src;
        Context ctx;
        synchronized (this) {
            src = currentFile;
            ctx = appContext;
        }
        if (src == null || !src.exists() || uri == null || ctx == null) {
            return false;
        }
        OutputStream out = null;
        try {
            out = ctx.getContentResolver().openOutputStream(uri, "w");
            if (out == null) {
                return false;
            }
            boolean ok = copyInto(src, out);
            if (ok) {
                Log.i(TAG, "Diagnostics report exported via SAF");
            }
            return ok;
        } catch (IOException e) {
            Log.w(TAG, "Could not export diagnostics report", e);
            return false;
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not export diagnostics report", e);
            return false;
        } finally {
            closeQuietly(out);
        }
    }

    /**
     * Plain file-to-file copy. Used by Robolectric tests (which cannot resolve a
     * file:// Uri through ContentResolver) and available as a no-SAF fallback.
     */
    public boolean copyToFile(File dest) {
        File src;
        synchronized (this) {
            src = currentFile;
        }
        if (src == null || !src.exists() || dest == null) {
            return false;
        }
        OutputStream out = null;
        try {
            File parent = dest.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            out = new FileOutputStream(dest, false);
            boolean ok = copyInto(src, out);
            if (ok) {
                Log.i(TAG, "Diagnostics report exported to file");
            }
            return ok;
        } catch (IOException e) {
            Log.w(TAG, "Could not export diagnostics report to file", e);
            return false;
        } finally {
            closeQuietly(out);
        }
    }

    private static boolean copyInto(File src, OutputStream out) throws IOException {
        InputStream in = null;
        try {
            in = new FileInputStream(src);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            out.flush();
            return true;
        } finally {
            closeQuietly(in);
        }
    }

    private synchronized void offer(String line) {
        if (line != null) {
            queue.offer(line);
        }
    }

    private long elapsedMs() {
        return (System.nanoTime() - startMonoNs) / 1_000_000L;
    }

    private final class WriterThread extends Thread {
        WriterThread() {
            super("duelist-diagnostics");
            setDaemon(true);
        }

        @Override
        public void run() {
            final File target = currentFile;
            BufferedWriter w = null;
            try {
                w = new BufferedWriter(new OutputStreamWriter(
                        new FileOutputStream(target, false), "UTF-8"));
                while (running || !queue.isEmpty()) {
                    String line;
                    try {
                        line = queue.poll(200L, TimeUnit.MILLISECONDS);
                    } catch (InterruptedException e) {
                        continue;
                    }
                    if (line == null) {
                        continue;
                    }
                    w.write(line);
                    w.write('\n');
                    w.flush();
                }
            } catch (IOException e) {
                Log.w(TAG, "Diagnostics writer failed", e);
            } finally {
                if (w != null) {
                    try {
                        w.close();
                    } catch (IOException ignored) {
                        // Nothing useful to do on a device with no storage.
                    }
                }
            }
        }
    }

    private String metaLine(Context ctx, String session) {
        StringBuilder b = new StringBuilder(512);
        b.append("{\"type\":\"meta\",\"schema\":1,\"buildTag\":\"diag1\"")
                .append(",\"startedAt\":\"");
        appendJsonString(b, utcNow());
        b.append("\",\"package\":\"");
        appendJsonString(b, ctx.getPackageName());
        b.append("\",\"versionName\":\"");
        appendJsonString(b, buildVersionName(ctx));
        b.append("\",\"versionCode\":").append(buildVersionCode(ctx));
        b.append(",\"manufacturer\":\"");
        appendJsonString(b, Build.MANUFACTURER);
        b.append("\",\"model\":\"");
        appendJsonString(b, Build.MODEL);
        b.append("\",\"display\":\"");
        appendJsonString(b, Build.DISPLAY);
        b.append("\",\"release\":\"");
        appendJsonString(b, Build.VERSION.RELEASE);
        b.append("\",\"api\":").append(Build.VERSION.SDK_INT);
        b.append(",\"refreshHz\":").append(refreshHz(ctx));
        b.append(",\"session\":\"");
        appendJsonString(b, session == null ? "" : session);
        b.append("\",\"file\":\"");
        appendJsonString(b, currentFileName());
        b.append("\"}");
        return b.toString();
    }

    private static String reportLine(String snapshot, long t) {
        StringBuilder b = new StringBuilder(256);
        b.append("{\"type\":\"report\",\"t\":").append(t);
        String[] parts = snapshot.split(" ");
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            int eq = part.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = part.substring(0, eq);
            String val = part.substring(eq + 1);
            if (val.endsWith("ms")) {
                val = val.substring(0, val.length() - 2);
            } else if (val.endsWith("%")) {
                val = val.substring(0, val.length() - 1);
            }
            b.append(",\"").append(key).append("\":");
            if (numeric(val)) {
                b.append(val);
            } else {
                b.append('"');
                appendJsonString(b, val);
                b.append('"');
            }
        }
        b.append('}');
        return b.toString();
    }

    private static String eventLine(long t, String name) {
        StringBuilder b = new StringBuilder(96);
        b.append("{\"type\":\"event\",\"t\":").append(t).append(",\"name\":\"");
        appendJsonString(b, name);
        b.append("\"}");
        return b.toString();
    }

    private static void appendJsonString(StringBuilder b, String s) {
        if (s == null) {
            return;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        b.append("\\u00").append(HEX[(c >> 4) & 0xF]).append(HEX[c & 0xF]);
                    } else {
                        b.append(c);
                    }
            }
        }
    }

    private static boolean numeric(String s) {
        if (s.isEmpty()) {
            return false;
        }
        int i = s.charAt(0) == '-' ? 1 : 0;
        if (i == s.length()) {
            return false;
        }
        boolean dot = false;
        for (; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '.' && !dot) {
                dot = true;
            } else if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private static String buildVersionName(Context ctx) {
        try {
            Class<?> bc = Class.forName(packageName(ctx) + ".BuildConfig");
            Object v = bc.getField("VERSION_NAME").get(null);
            return v != null ? v.toString() : FALLBACK_VERSION_NAME;
        } catch (Throwable t) {
            return FALLBACK_VERSION_NAME;
        }
    }

    private static int buildVersionCode(Context ctx) {
        try {
            Class<?> bc = Class.forName(packageName(ctx) + ".BuildConfig");
            Object v = bc.getField("VERSION_CODE").get(null);
            return v instanceof Number ? ((Number) v).intValue() : FALLBACK_VERSION_CODE;
        } catch (Throwable t) {
            return FALLBACK_VERSION_CODE;
        }
    }

    private static String packageName(Context ctx) {
        try {
            return ctx == null ? "com.arena.duelist" : ctx.getPackageName();
        } catch (RuntimeException e) {
            return "com.arena.duelist";
        }
    }

    private static float refreshHz(Context ctx) {
        if (ctx == null) {
            return -1f;
        }
        try {
            Object wm = ctx.getSystemService("window");
            if (wm == null) {
                return -1f;
            }
            Method getDefault = wm.getClass().getMethod("getDefaultDisplay");
            Object display = getDefault.invoke(wm);
            Method getRate = display.getClass().getMethod("getRefreshRate");
            Object v = getRate.invoke(display);
            return v instanceof Number ? ((Number) v).floatValue() : -1f;
        } catch (Throwable t) {
            return -1f;
        }
    }

    private static String utcNow() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date());
    }

    private static String fileStamp() {
        SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date());
    }

    private static void closeQuietly(java.io.Closeable c) {
        if (c == null) {
            return;
        }
        try {
            c.close();
        } catch (IOException ignored) {
            // Ignore.
        }
    }
}
