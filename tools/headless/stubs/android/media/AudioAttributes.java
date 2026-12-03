package android.media;

public class AudioAttributes {

    public static final int USAGE_GAME = 14;
    public static final int CONTENT_TYPE_MUSIC = 2;
    public static final int CONTENT_TYPE_SONIFICATION = 4;

    public static class Builder {
        private int usage;
        private int contentType;

        public Builder setUsage(int usage) { this.usage = usage; return this; }
        public Builder setContentType(int type) { this.contentType = type; return this; }
        public AudioAttributes build() { return new AudioAttributes(); }
    }
}
