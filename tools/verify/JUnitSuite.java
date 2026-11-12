import java.io.File;
import java.lang.reflect.*;

/**
 * Executes every @Test method in the Robolectric/JUnit suites
 * (including MatchPaceTest, FootballRegressionTest and SmokeTest) against the
 * headless stubs so offline builds run all unit assertions, not just javac.
 */
public final class JUnitSuite {
    private static final String[] SUITES = {
            "com.arena.duelist.UiPolishTest",
            "com.arena.duelist.CharacterMotionTest",
            "com.arena.duelist.MatchPaceTest",
            "com.arena.duelist.FootballRegressionTest",
            "com.arena.duelist.PlayabilityTest",
            "com.arena.duelist.SmokeTest",
    };

    private static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) {
                for (File k : kids) deleteTree(k);
            }
        }
        f.delete();
    }

    /**
     * Mirrors the density Robolectric would give the suite from its
     * @Config(qualifiers=...), so the offline run sizes the touch controls the
     * same way the JVM tests and real phones do. Without this the harness runs
     * at its own density and can report a suite green that CI fails.
     */
    private static void applyQualifiers(Class<?> cls) {
        float density = 1f; // mdpi: Robolectric's own default when no qualifiers are set
        try {
            Class<? extends java.lang.annotation.Annotation> cfg =
                    (Class<? extends java.lang.annotation.Annotation>) Class.forName("org.robolectric.annotation.Config");
            Object ann = cls.getAnnotation(cfg);
            if (ann != null) {
                String[] q = (String[]) cfg.getMethod("qualifiers").invoke(ann);
                for (String token : q) {
                    if (token == null) continue;
                    String t = token.trim().toLowerCase(java.util.Locale.ROOT);
                    if (t.equals("ldpi")) density = 0.75f;
                    else if (t.equals("mdpi")) density = 1f;
                    else if (t.equals("hdpi")) density = 1.5f;
                    else if (t.equals("xhdpi")) density = 2f;
                    else if (t.equals("xxhdpi")) density = 3f;
                    else if (t.equals("xxxhdpi")) density = 4f;
                }
            }
        } catch (Exception ignored) {
            // A suite that cannot be inspected keeps the xhdpi default.
        }
        android.content.res.Resources.DENSITY = density;
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        Class<? extends java.lang.annotation.Annotation> testAnn =
                (Class<? extends java.lang.annotation.Annotation>) Class.forName("org.junit.Test");
        Class<? extends java.lang.annotation.Annotation> beforeAnn =
                (Class<? extends java.lang.annotation.Annotation>) Class.forName("org.junit.Before");
        boolean hadBuildDir = new File("build").exists();
        int checks = 0, fails = 0;
        try {
            for (String cn : SUITES) {
                Class<?> cls = Class.forName(cn);
                applyQualifiers(cls);
                for (Method m : cls.getDeclaredMethods()) {
                    if (!m.isAnnotationPresent(testAnn)) continue;
                    checks++;
                    new android.content.Context().getSharedPreferences("duelist", 0).edit().clear().apply();
                    m.setAccessible(true);
                    Object inst = cls.getDeclaredConstructor().newInstance();
                    try {
                        // Match real JUnit: every @Before method runs before each @Test.
                        for (Method b : cls.getDeclaredMethods()) {
                            if (!b.isAnnotationPresent(beforeAnn)) continue;
                            b.setAccessible(true);
                            b.invoke(inst);
                        }
                        m.invoke(inst);
                    } catch (InvocationTargetException e) {
                        fails++;
                        System.out.println("FAIL " + cn + "." + m.getName() + "  [" + e.getCause() + "]");
                    }
                }
            }
        } finally {
            if (!hadBuildDir) {
                deleteTree(new File("build"));
            }
        }
        System.out.println("checks=" + checks + " failures=" + fails);
    }
}
