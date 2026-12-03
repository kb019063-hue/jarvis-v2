package android.media;

/** Deterministic SoundPool stub: probes manually complete asynchronous loads. */
public class SoundPool {

    public interface OnLoadCompleteListener {
        void onLoadComplete(SoundPool soundPool, int sampleId, int status);
    }

    private static SoundPool lastCreated;
    private OnLoadCompleteListener listener;
    private int nextSampleId = 1;
    public int playCount;
    public int lastPlayedId;
    public float lastRate, lastLeft, lastRight;

    public SoundPool() {
        lastCreated = this;
    }

    public static SoundPool lastCreated() {
        return lastCreated;
    }

    public void setOnLoadCompleteListener(OnLoadCompleteListener listener) {
        this.listener = listener;
    }

    /** Headless-only hook for delivering Android's asynchronous completion callback. */
    public void simulateLoadComplete(int sampleId, int status) {
        OnLoadCompleteListener current = listener;
        if (current != null) {
            current.onLoadComplete(this, sampleId, status);
        }
    }

    public static class Builder {
        private int maxStreams;

        public Builder setMaxStreams(int streams) { maxStreams = streams; return this; }
        public Builder setAudioAttributes(AudioAttributes attrs) { return this; }
        public SoundPool build() { return new SoundPool(); }
    }

    public int load(Object context, int resId, int priority) { return nextSampleId++; }

    /** Loading from a file path, the overload the generated wavs use. */
    public int load(String path, int priority) { return nextSampleId++; }
    public int play(int soundId, float left, float right, int priority, int loop, float rate) {
        playCount++;
        lastPlayedId = soundId;
        lastRate = rate;
        lastLeft = left;
        lastRight = right;
        return playCount;
    }
    public void stop(int streamId) { }
    public void autoPause() { }
    public void autoResume() { }
    public void release() { }
}
