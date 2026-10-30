package android.content;

import java.util.HashMap;
import java.util.Map;

/** In-memory SharedPreferences: same values, no disk. */
public final class MemoryPrefs implements SharedPreferences {

    /** Diagnostic counters: let headless probes assert save coalescing. */
    public static int COMMIT_COUNT;
    /** Incremented by every apply(), including the one inside commit(). */
    public static int APPLY_COUNT;

    private final Map<String, Object> values = new HashMap<String, Object>();

    public int getInt(String key, int defValue) {
        Object v = values.get(key);
        return v instanceof Integer ? (Integer) v : defValue;
    }

    public boolean getBoolean(String key, boolean defValue) {
        Object v = values.get(key);
        return v instanceof Boolean ? (Boolean) v : defValue;
    }

    public String getString(String key, String defValue) {
        Object v = values.get(key);
        return v instanceof String ? (String) v : defValue;
    }

    public float getFloat(String key, float defValue) {
        Object v = values.get(key);
        return v instanceof Float ? (Float) v : defValue;
    }

    public long getLong(String key, long defValue) {
        Object v = values.get(key);
        return v instanceof Long ? (Long) v : defValue;
    }

    public Editor edit() {
        return new Edit(values);
    }

    private static final class Edit implements Editor {
        private final Map<String, Object> target;
        private final Map<String, Object> pending = new HashMap<String, Object>();

        Edit(Map<String, Object> target) {
            this.target = target;
        }

        public Editor putInt(String key, int value) { pending.put(key, value); return this; }
        public Editor putBoolean(String key, boolean value) { pending.put(key, value); return this; }
        public Editor putString(String key, String value) { pending.put(key, value); return this; }
        public Editor putFloat(String key, float value) { pending.put(key, value); return this; }
        public Editor putLong(String key, long value) { pending.put(key, value); return this; }
        public Editor remove(String key) { pending.put(key, null); return this; }
        public Editor clear() { target.clear(); return this; }

        public boolean commit() {
            COMMIT_COUNT++;
            apply();
            return true;
        }

        public void apply() {
            APPLY_COUNT++;
            for (Map.Entry<String, Object> e : pending.entrySet()) {
                if (e.getValue() == null) {
                    target.remove(e.getKey());
                } else {
                    target.put(e.getKey(), e.getValue());
                }
            }
            pending.clear();
        }
    }
}
