package android.graphics;

/** Enough Bitmap for GameView and the Robolectric tests to compile. */
public class Bitmap {

    public enum Config { ARGB_8888, RGB_565 }

    public enum CompressFormat { PNG, JPEG }

    private final int width;
    private final int height;

    private Bitmap(int w, int h) {
        this.width = w;
        this.height = h;
    }

    public static Bitmap createBitmap(int w, int h, Config config) {
        return new Bitmap(w, h);
    }

    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public boolean compress(CompressFormat format, int quality, java.io.OutputStream out) { return false; }
    public void recycle() { }
}
