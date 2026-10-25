package android.os;

public class Vibrator {
    public boolean hasVibrator() { return false; }
    public void vibrate(long ms) { }
    public void vibrate(VibrationEffect effect) { }
    public void cancel() { }
}
