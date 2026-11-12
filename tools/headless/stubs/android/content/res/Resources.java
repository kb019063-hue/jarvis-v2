package android.content.res;

/** Minimal packaged-resource lookup used by SoundFx in headless probes. */
public class Resources {

    /**
     * Density the harness runs at. Standalone probes get the xhdpi phone
     * profile they were written against; JUnitSuite overrides this per suite
     * from each @Config(qualifiers=...) (defaulting to Robolectric's mdpi) so
     * the offline run cannot report green where the JVM tests fail.
     */
    public static volatile float DENSITY = 2f; // xhdpi, the standalone probe profile

    private final android.util.DisplayMetrics metrics = new android.util.DisplayMetrics();

    public android.util.DisplayMetrics getDisplayMetrics() {
        metrics.density = DENSITY;
        return metrics;
    }

    public int getIdentifier(String name, String type, String packageName) {
        if (name == null || type == null || !"raw".equals(type)) {
            return 0;
        }
        return (name.hashCode() & 0x7FFFFFFF) + 1;
    }
}
