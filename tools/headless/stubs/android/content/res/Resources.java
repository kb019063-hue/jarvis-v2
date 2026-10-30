package android.content.res;

/** Minimal packaged-resource lookup used by SoundFx in headless probes. */
public class Resources {
    public int getIdentifier(String name, String type, String packageName) {
        if (name == null || type == null || !"raw".equals(type)) {
            return 0;
        }
        return (name.hashCode() & 0x7FFFFFFF) + 1;
    }
}
