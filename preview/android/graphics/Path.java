package android.graphics;

public class Path {
    final java.awt.geom.Path2D.Float p = new java.awt.geom.Path2D.Float();

    public enum FillType { WINDING, EVEN_ODD }

    public enum Direction { CW }

    public void setFillType(FillType t) {
        p.setWindingRule(t == FillType.EVEN_ODD ? java.awt.geom.Path2D.WIND_EVEN_ODD : java.awt.geom.Path2D.WIND_NON_ZERO);
    }

    public void addCircle(float x, float y, float r, Direction d) {
        p.append(new java.awt.geom.Ellipse2D.Float(x - r, y - r, 2 * r, 2 * r), false);
    }

    public void reset() { p.reset(); }

    public void moveTo(float x, float y) { p.moveTo(x, y); }

    public void lineTo(float x, float y) { p.lineTo(x, y); }

    public void quadTo(float a, float b, float x, float y) { p.quadTo(a, b, x, y); }

    public void close() { p.closePath(); }
}
