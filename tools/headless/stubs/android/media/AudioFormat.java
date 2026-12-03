package android.media;

public class AudioFormat {
    public static final int ENCODING_PCM_16BIT = 2;
    public static final int CHANNEL_OUT_MONO = 4;
    public static final int CHANNEL_OUT_STEREO = 12;

    public static class Builder {
        private int encoding;
        private int sampleRate;
        private int channelMask;

        public Builder setEncoding(int encoding) { this.encoding = encoding; return this; }
        public Builder setSampleRate(int sampleRate) { this.sampleRate = sampleRate; return this; }
        public Builder setChannelMask(int channelMask) { this.channelMask = channelMask; return this; }
        public AudioFormat build() { return new AudioFormat(); }
    }
}
