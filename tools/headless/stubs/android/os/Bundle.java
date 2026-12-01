package android.os;

public class Bundle {
    private float lastFloat = 1f;
    public void putString(String key, String value) { }
    public String getString(String key) { return null; }
    public void putInt(String key, int value) { }
    public int getInt(String key) { return 0; }
    public void putFloat(String key, float value) { lastFloat = value; }
    public float getFloat(String key) { return lastFloat; }
}
