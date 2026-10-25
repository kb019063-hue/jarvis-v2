package org.junit;

import java.util.Arrays;

/**
 * Stand-in for org.junit.Assert that enforces real JUnit assertion semantics
 * during offline JUnitSuite runs as well as compile-time checks.
 */
public class Assert {

    public static void assertEquals(long expected, long actual) {
        assertEquals(null, expected, actual);
    }

    public static void assertEquals(String message, long expected, long actual) {
        if (expected != actual) {
            fail((message != null ? message + " " : "") + "expected:<" + expected + "> but was:<" + actual + ">");
        }
    }

    public static void assertEquals(double expected, double actual, double delta) {
        assertEquals(null, expected, actual, delta);
    }

    public static void assertEquals(String message, double expected, double actual, double delta) {
        if (Double.compare(expected, actual) == 0) {
            return;
        }
        if (!(Math.abs(expected - actual) <= delta)) {
            fail((message != null ? message + " " : "") + "expected:<" + expected + "> but was:<" + actual + ">");
        }
    }

    public static void assertEquals(Object expected, Object actual) {
        assertEquals(null, expected, actual);
    }

    public static void assertEquals(String message, Object expected, Object actual) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            fail((message != null ? message + " " : "") + "expected:<" + expected + "> but was:<" + actual + ">");
        }
    }

    public static void assertTrue(boolean condition) {
        assertTrue(null, condition);
    }

    public static void assertTrue(String message, boolean condition) {
        if (!condition) {
            fail(message != null ? message : "expected true");
        }
    }

    public static void assertFalse(boolean condition) {
        assertFalse(null, condition);
    }

    public static void assertFalse(String message, boolean condition) {
        if (condition) {
            fail(message != null ? message : "expected false");
        }
    }

    public static void assertNull(Object object) {
        assertNull(null, object);
    }

    public static void assertNull(String message, Object object) {
        if (object != null) {
            fail((message != null ? message + " " : "") + "expected null, was:<" + object + ">");
        }
    }

    public static void assertNotNull(Object object) {
        assertNotNull(null, object);
    }

    public static void assertNotNull(String message, Object object) {
        if (object == null) {
            fail(message != null ? message : "expected non-null");
        }
    }

    public static void assertArrayEquals(float[] expected, float[] actual, float delta) {
        assertArrayEquals(null, expected, actual, delta);
    }

    public static void assertArrayEquals(String message, float[] expected, float[] actual, float delta) {
        if (expected == actual) return;
        if (expected == null || actual == null || expected.length != actual.length) {
            fail((message != null ? message + " " : "") + "array lengths differed");
        }
        for (int i = 0; i < expected.length; i++) {
            assertEquals((message != null ? message + " " : "") + "at [" + i + "]", expected[i], actual[i], delta);
        }
    }

    public static void assertArrayEquals(int[] expected, int[] actual) {
        assertArrayEquals(null, expected, actual);
    }

    public static void assertArrayEquals(String message, int[] expected, int[] actual) {
        if (!Arrays.equals(expected, actual)) {
            fail((message != null ? message + " " : "") + "arrays differed: "
                    + Arrays.toString(expected) + " vs " + Arrays.toString(actual));
        }
    }

    public static void fail(String message) {
        throw new AssertionError(message == null ? "" : message);
    }
}
