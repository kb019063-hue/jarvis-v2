package android.graphics;

public class Typeface {

    public static final int NORMAL = 0;
    public static final int BOLD = 1;
    public static final int ITALIC = 2;

    public static final Typeface DEFAULT = new Typeface(NORMAL);
    public static final Typeface DEFAULT_BOLD = new Typeface(BOLD);

    private final int style;

    private Typeface(int style) {
        this.style = style;
    }

    public static Typeface create(Typeface family, int style) {
        return new Typeface(style);
    }

    public static Typeface create(String family, int style) {
        return new Typeface(style);
    }

    public int getStyle() { return style; }
    public boolean isBold() { return (style & BOLD) != 0; }
}
