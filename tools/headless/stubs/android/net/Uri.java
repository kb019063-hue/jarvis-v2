package android.net;

import java.io.File;

/** Minimal Uri stub. The real Uri is abstract; production code never constructs one. */
public class Uri {

    private final String value;

    public Uri(String value) {
        this.value = value;
    }

    public static Uri fromFile(File file) {
        return new Uri(file.getAbsolutePath());
    }

    public String getPath() {
        return value;
    }

    @Override
    public String toString() {
        return value;
    }
}
