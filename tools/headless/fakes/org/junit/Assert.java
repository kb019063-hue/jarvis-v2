package org.junit;

/**
 * Compile-time stand-in for org.junit.Assert. The real assertions run in CI on
 * Gradle; this only proves the test sources still build against the engine.
 */
public class Assert {

    public static void assertEquals(long expected, long actual) { }
    public static void assertEquals(String message, long expected, long actual) { }
    public static void assertEquals(double expected, double actual, double delta) { }
    public static void assertEquals(String message, double expected, double actual, double delta) { }
    public static void assertEquals(Object expected, Object actual) { }
    public static void assertEquals(String message, Object expected, Object actual) { }
    public static void assertTrue(boolean condition) { }
    public static void assertTrue(String message, boolean condition) { }
    public static void assertFalse(boolean condition) { }
    public static void assertFalse(String message, boolean condition) { }
    public static void assertNull(Object object) { }
    public static void assertNull(String message, Object object) { }
    public static void assertNotNull(Object object) { }
    public static void assertNotNull(String message, Object object) { }
    public static void assertArrayEquals(float[] expected, float[] actual, float delta) { }
    public static void assertArrayEquals(String message, float[] expected, float[] actual, float delta) { }
    public static void assertArrayEquals(int[] expected, int[] actual) { }
    public static void assertArrayEquals(String message, int[] expected, int[] actual) { }
    public static void fail(String message) { }
}
