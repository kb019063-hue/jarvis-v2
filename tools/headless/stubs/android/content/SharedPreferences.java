package android.content;

/** The subset of SharedPreferences the game uses. */
public interface SharedPreferences {

    int getInt(String key, int defValue);

    boolean getBoolean(String key, boolean defValue);

    String getString(String key, String defValue);

    float getFloat(String key, float defValue);

    long getLong(String key, long defValue);

    Editor edit();

    interface Editor {
        Editor putInt(String key, int value);
        Editor putBoolean(String key, boolean value);
        Editor putString(String key, String value);
        Editor putFloat(String key, float value);
        Editor putLong(String key, long value);
        Editor remove(String key);
        Editor clear();
        boolean commit();
        void apply();
    }
}
