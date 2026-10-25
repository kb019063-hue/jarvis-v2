package android.content;

import java.util.HashMap;
import java.util.Map;

/**
 * A Context backed by an in-memory preferences map. Nothing here touches a
 * device: headless probes get real persistence within one JVM run, which is
 * what the Profile tests need.
 */
public class Context {

    public static final int MODE_PRIVATE = 0;
    public static final String VIBRATOR_SERVICE = "vibrator";
    public static final String AUDIO_SERVICE = "audio";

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

    /** A real temp directory: SoundFx writes its generated wav files here. */
    public java.io.File getCacheDir() {
        java.io.File dir = new java.io.File(System.getProperty("java.io.tmpdir"), "duelist-cache");
        dir.mkdirs();
        return dir;
    }

    public Object getSystemService(String name) {
        return null;
    }

    public void runOnUiThread(Runnable r) {
        r.run();
    }
}
