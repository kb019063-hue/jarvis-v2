package android.content;

import android.net.Uri;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.OutputStream;

/** Stub resolver: SAF Uris are treated as plain file paths for headless tests. */
public class ContentResolver {

    public OutputStream openOutputStream(Uri uri, String mode) throws FileNotFoundException {
        if (uri == null) {
            throw new FileNotFoundException("null uri");
        }
        File f = new File(uri.getPath());
        File parent = f.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        boolean append = mode != null && mode.contains("a");
        return new FileOutputStream(f, append);
    }

    public OutputStream openOutputStream(Uri uri) throws FileNotFoundException {
        return openOutputStream(uri, "w");
    }
}
