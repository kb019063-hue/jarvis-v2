package android.os;

public class Build {

    public static final String MANUFACTURER = "Headless";
    public static final String MODEL = "Headless Stub";
    public static final String DISPLAY = "headless-userdebug";

    public static class VERSION {
        /** The API level CI builds against and the stubs model. */
        public static final int SDK_INT = 29;
        public static final String RELEASE = "10";
    }

    public static class VERSION_CODES {
        public static final int LOLLIPOP = 21;
        public static final int O = 26;
        public static final int P = 28;
    }
}
