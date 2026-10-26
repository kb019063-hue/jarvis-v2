package com.arena.duelist;

/**
 * Reusable character buffer for UI labels.
 *
 * Canvas.drawText accepts a CharSequence; on Android a non-String sequence is
 * copied into a thread-local char[] by TemporaryBuffer, so rendering one of
 * these does not allocate a String or StringBuilder per frame. Game owns two
 * instances and clears them between labels, which keeps the HUD, title screen
 * and menus off the GC's hot path.
 */
public final class TextBuf implements CharSequence {

    private char[] buf;
    private int len;

    public TextBuf(int capacity) {
        buf = new char[Math.max(16, capacity)];
    }

    public TextBuf clear() {
        len = 0;
        return this;
    }

    public int length() {
        return len;
    }

    public char charAt(int index) {
        if (index < 0 || index >= len) {
            throw new IndexOutOfBoundsException("index=" + index + " len=" + len);
        }
        return buf[index];
    }

    public CharSequence subSequence(int start, int end) {
        return new String(buf, start, end - start);
    }

    @Override
    public String toString() {
        return new String(buf, 0, len);
    }

    /** Exposed only for Paint.measureText(char[], int, int). */
    public char[] array() {
        return buf;
    }

    private void ensure(int extra) {
        if (len + extra <= buf.length) {
            return;
        }
        int needed = Math.max(buf.length * 2, len + extra);
        char[] grown = new char[needed];
        System.arraycopy(buf, 0, grown, 0, len);
        buf = grown;
    }

    public TextBuf append(String s) {
        if (s == null) {
            return this;
        }
        int n = s.length();
        ensure(n);
        s.getChars(0, n, buf, len);
        len += n;
        return this;
    }

    public TextBuf append(char c) {
        ensure(1);
        buf[len++] = c;
        return this;
    }

    public TextBuf append(int v) {
        return appendLong(v);
    }

    public TextBuf append(long v) {
        return appendLong(v);
    }

    private TextBuf appendLong(long v) {
        if (v == Long.MIN_VALUE) {
            return append("-9223372036854775808");
        }
        if (v < 0L) {
            append('-');
            v = -v;
        }
        long tmp = v;
        int digits = 1;
        while (tmp >= 10L) {
            tmp /= 10L;
            digits++;
        }
        ensure(digits);
        int end = len + digits;
        for (int i = end - 1; i >= len; i--) {
            buf[i] = (char) ('0' + (int) (v % 10L));
            v /= 10L;
        }
        len = end;
        return this;
    }

    /** Two-digit zero-padded value, e.g. the seconds field of a match clock. */
    public TextBuf appendPadded2(int v) {
        int n = Math.max(0, Math.min(99, v));
        return append((char) ('0' + n / 10)).append((char) ('0' + n % 10));
    }

    /** Renders a value already scaled to tenths, e.g. 123 -> "12.3". */
    public TextBuf appendTenths(int tenths) {
        int t = Math.max(0, tenths);
        return append(t / 10).append('.').append(t % 10);
    }
}
