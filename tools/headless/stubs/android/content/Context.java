package android.content;

import java.util.HashMap;
import java.util.Map;

/**
 * A Context backed by an in-memory preferences map. Nothing here touches a
 * device: headless probes get real persistence within one JVM run, which is
 * what the Profile tests need.
 */
public class Context {

    /** Headless diagnostic: packaged SoundFx startup must not touch cache files. */
    public static int CACHE_DIR_CALL_COUNT;

    public static final int MODE_PRIVATE = 0;
    public static final String VIBRATOR_SERVICE = "vibrator";
    public static final String AUDIO_SERVICE = "audio";
    public static final String WINDOW_SERVICE = "window";
    public static final String BATTERY_SERVICE = "batterymanager";
    public static final String POWER_SERVICE = "power";

    private static final Map<String, MemoryPrefs> STORE = new HashMap<String, MemoryPrefs>();

    public Context getApplicationContext() {
        return this;
    }

    public SharedPreferences getSharedPreferences(String name, int mode) {
        MemoryPrefs prefs = STORE.get(name);
        if (prefs == null) {
            prefs = new MemoryPrefs();
            STORE.put(name, prefs);
        }
        return prefs;
    }

    public android.content.res.Resources getResources() {
        return new android.content.res.Resources();
    }

    public java.io.File getCacheDir() {
        CACHE_DIR_CALL_COUNT++;
        java.io.File dir = new java.io.File(System.getProperty("java.io.tmpdir"), "duelist-cache");
        dir.mkdirs();
        return dir;
    }

    /** App-specific external files dir; overridable so probes get a fresh temp dir. */
    public java.io.File getExternalFilesDir(String type) {
        String override = System.getProperty("duelist.external.dir");
        java.io.File dir = override != null
                ? new java.io.File(override)
                : new java.io.File(System.getProperty("java.io.tmpdir"), "duelist-external");
        dir.mkdirs();
        return dir;
    }

    public java.io.File getFilesDir() {
        java.io.File dir = new java.io.File(System.getProperty("java.io.tmpdir"), "duelist-files");
        dir.mkdirs();
        return dir;
    }

    public String getPackageName() {
        return "com.arena.duelist";
    }

    public android.content.pm.PackageManager getPackageManager() {
        return new android.content.pm.PackageManager();
    }

    public ContentResolver getContentResolver() {
        return new ContentResolver();
    }

    public Object getSystemService(String name) {
        return null;
    }

    public void runOnUiThread(Runnable r) {
        r.run();
    }
}
