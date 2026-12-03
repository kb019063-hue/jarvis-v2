package android.media;

public class AudioTrack {
    public static final int MODE_STREAM = 1;
    public static final int STATE_INITIALIZED = 1;
    public static final int WRITE_BLOCKING = 0;

    private int state = STATE_INITIALIZED;

    public static int getMinBufferSize(int sampleRateInHz, int channelConfig, int audioFormat) {
        return 4096;
    }

    public static class Builder {
        public Builder setAudioAttributes(AudioAttributes attrs) { return this; }
        public Builder setAudioFormat(AudioFormat format) { return this; }
        public Builder setBufferSizeInBytes(int bytes) { return this; }
        public Builder setTransferMode(int mode) { return this; }
        public AudioTrack build() { return new AudioTrack(); }
    }

    public int getState() { return state; }
    public void play() { }
    public void pause() { }
    public void flush() { }
    public void stop() { }
    public void release() { state = 0; }
    public int write(short[] audioData, int offsetInShorts, int sizeInShorts) { return sizeInShorts; }
}
