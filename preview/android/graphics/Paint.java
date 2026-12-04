package android.graphics;

public class Paint {
    public static final int ANTI_ALIAS_FLAG = 1, FILTER_BITMAP_FLAG = 2;

    public enum Style { FILL, STROKE }

    public enum Align { LEFT, CENTER, RIGHT }

    public int color;
    public float width = 1, size = 12;
    public Style style = Style.FILL;
    public Align align = Align.LEFT;
    public Typeface face;
    public Shader shader;

    public Paint(int flags) { }

    public void setStyle(Style s) { style = s; }

    public void setColor(int c) { color = c; }

    public void setStrokeWidth(float w) { width = w; }

    public void setTextSize(float s) { size = s; }

    public float measureText(String s) {
        if (face == null) return 0;
        return (float) face.font.deriveFont(size).getStringBounds(s,
                new java.awt.font.FontRenderContext(null, true, true)).getWidth();
    }

    public void setTextAlign(Align a) { align = a; }

    public Shader setShader(Shader s) { return shader = s; }

    public Typeface setTypeface(Typeface t) { return face = t; }
}
