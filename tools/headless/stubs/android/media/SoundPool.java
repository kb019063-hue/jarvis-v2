package android.media;

/** Never plays: every call succeeds and does nothing. */
public class SoundPool {

    public static class Builder {
        private int maxStreams;

        public Builder setMaxStreams(int streams) { maxStreams = streams; return this; }
        public Builder setAudioAttributes(AudioAttributes attrs) { return this; }
        public SoundPool build() { return new SoundPool(); }
    }

    public int load(Object context, int resId, int priority) { return 0; }

    /** Loading from a file path, the overload the generated wavs use. */
    public int load(String path, int priority) { return 0; }
    public int play(int soundId, float left, float right, int priority, int loop, float rate) { return 0; }
    public void stop(int streamId) { }
    public void release() { }
}
