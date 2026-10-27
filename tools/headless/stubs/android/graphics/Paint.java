package android.graphics;

/** Paint stores the state the renderer needs; nothing here draws by itself. */
public class Paint {

    public static final int ANTI_ALIAS_FLAG = 1;

    /** Construction counter, so probes can prove a draw path allocates nothing. */
    public static int ALLOCATED;

    public enum Style { FILL, STROKE, FILL_AND_STROKE }
    public enum Cap { BUTT, ROUND, SQUARE }
    public enum Align { LEFT, CENTER, RIGHT }

    private int color = 0xFF000000;
    private int alpha = 255;
    private float strokeWidth;
    private float textSize = 12f;
    private Style style = Style.FILL;
    private Cap cap = Cap.BUTT;
    private Align align = Align.LEFT;
    private Shader shader;
    private Typeface typeface;
    private boolean antiAlias;
    private boolean bold;

    public Paint() {
        ALLOCATED++;
    }

    public Paint(int flags) {
        this();
        antiAlias = (flags & ANTI_ALIAS_FLAG) != 0;
    }

    public void reset() {
        color = 0xFF000000;
        alpha = 255;
        strokeWidth = 0f;
        textSize = 12f;
        style = Style.FILL;
        cap = Cap.BUTT;
        align = Align.LEFT;
        shader = null;
        typeface = null;
        antiAlias = false;
        bold = false;
    }

    public void setAntiAlias(boolean on) { antiAlias = on; }
    public boolean isAntiAlias() { return antiAlias; }
    public void setFilterBitmap(boolean on) { }
    public boolean isFilterBitmap() { return false; }
    public void setDither(boolean on) { }
    public void setColor(int c) {
        color = c;
        alpha = (c >>> 24) & 0xFF;
    }
    public int getColor() { return color; }
    public void setAlpha(int a) {
        alpha = a & 0xFF;
        color = (alpha << 24) | (color & 0x00FFFFFF);
    }
    public int getAlpha() { return alpha; }
    public void setStyle(Style s) { style = s; }
    public Style getStyle() { return style; }
    public void setStrokeWidth(float w) { strokeWidth = w; }
    public float getStrokeWidth() { return strokeWidth; }
    public void setStrokeCap(Cap c) { cap = c; }
    public Cap getStrokeCap() { return cap; }
    public void setTextSize(float s) { textSize = s; }
    public float getTextSize() { return textSize; }
    public float measureText(String text) {
        if (text == null || text.isEmpty()) {
            return 0f;
        }
        return text.length() * textSize * (bold ? 0.62f : 0.56f);
    }

    public float measureText(char[] text, int index, int count) {
        if (text == null || count <= 0 || index < 0 || index + count > text.length) {
            return 0f;
        }
        return count * textSize * (bold ? 0.62f : 0.56f);
    }

    public float measureText(CharSequence text, int start, int end) {
        if (text == null || end <= start) {
            return 0f;
        }
        return (end - start) * textSize * (bold ? 0.62f : 0.56f);
    }
    public void setTextAlign(Align a) { align = a; }
    public Align getTextAlign() { return align; }
    public void setShader(Shader s) { shader = s; }
    public Shader getShader() { return shader; }
    public void setTypeface(Typeface t) { typeface = t; if (t != null) bold = t.isBold(); }
    public Typeface getTypeface() { return typeface; }
    public void setFakeBoldText(boolean on) { bold = on; }

    /**
     * The colour the renderer should use: the paint colour with the paint's
     * alpha applied, the way Canvas composites in the real framework.
     */
    public int effectiveColor() {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    public boolean isStroke() { return style == Style.STROKE; }
    public boolean isBold() { return bold; }
}
