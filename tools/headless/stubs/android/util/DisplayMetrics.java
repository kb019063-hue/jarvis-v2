package android.util;

/**
 * Density used by the density-independent touch-control layout.
 *
 * xhdpi (2.0) is deliberately the harness default: it is the density the
 * Robolectric suites pin through @Config(qualifiers = "xhdpi"), so the offline
 * probes exercise the same control sizes the JVM tests and real phones see.
 * Running this at mdpi is what masked four SmokeTest failures for days -- the
 * stick shrank 25%, literal pixel gestures fell outside its hit area, and the
 * whip/double-nudge evade paths never engaged.
 */
public class DisplayMetrics {
    public float density = 2f;
}
