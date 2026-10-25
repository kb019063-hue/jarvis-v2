package android.graphics;

/** Only the two endpoint colours matter to the text renderer. */
public class LinearGradient extends Shader {

    public static int ALLOCATED;

    public final float x0;
    public final float y0;
    public final float x1;
    public final float y1;
    public final int startColor;
    public final int endColor;

    public LinearGradient(float x0, float y0, float x1, float y1, int color0, int color1, TileMode mode) {
        ALLOCATED++;
        this.x0 = x0;
        this.y0 = y0;
        this.x1 = x1;
        this.y1 = y1;
        this.startColor = color0;
        this.endColor = color1;
        this.tileMode = mode;
    }
}
