package android.graphics;

public class Shader {
    public enum TileMode { CLAMP }

    public java.awt.Paint paint;

    static float[] stops(int n, float[] p) {
        if (p != null) return p;
        float[] r = new float[n];
        for (int i = 0; i < n; i++) r[i] = i / (n - 1f);
        return r;
    }

    static java.awt.Color[] colors(int[] c) {
        java.awt.Color[] r = new java.awt.Color[c.length];
        for (int i = 0; i < c.length; i++) r[i] = new java.awt.Color(c[i], true);
        return r;
    }
}
