package android.graphics;

/** Enough Bitmap for GameView and the Robolectric tests to compile. */
public class Bitmap {

    public enum Config { ARGB_8888, RGB_565 }

    public enum CompressFormat { PNG, JPEG }

    /** Test-only failure injection for the live bitmap fallback. */
    public static int CREATE_ATTEMPTS;
    public static boolean FAIL_CREATION;
    private final int width;
    private final int height;

    private Bitmap(int w, int h) {
        this.width = w;
        this.height = h;
    }

    public static Bitmap createBitmap(int w, int h, Config config) {
        CREATE_ATTEMPTS++;
        if (FAIL_CREATION) throw new OutOfMemoryError("injected bitmap failure");
        return new Bitmap(w, h);
    }

    private static final byte[] TINY_PNG = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4,
            (byte) 0x89, 0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41,
            0x54, 0x78, (byte) 0x9C, 0x63, 0x00, 0x01, 0x00, 0x00,
            0x05, 0x00, 0x01, 0x0D, 0x0A, 0x2D, (byte) 0xB4, 0x00,
            0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, (byte) 0xAE,
            0x42, 0x60, (byte) 0x82
    };

    public int getWidth() { return width; }
    public int getHeight() { return height; }
    /** No pixels are rasterised in the stub; native Robolectric checks pixels separately. */
    public int getPixel(int x, int y) { return 0; }
    public boolean compress(CompressFormat format, int quality, java.io.OutputStream out) {
        if (out == null) return false;
        try {
            out.write(TINY_PNG);
            return true;
        } catch (java.io.IOException e) {
            return false;
        }
    }
    public void recycle() { }
}
