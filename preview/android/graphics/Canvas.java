package android.graphics;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/** Mini-odpowiednik android.graphics.Canvas na Java2D: podglad rysuje PRAWDZIWY Renderer. */
public class Canvas {
    private final Graphics2D g;

    public Canvas(Graphics2D g) {
        this.g = g;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    private void put(Shape s, Paint p) {
        if (p.shader != null) g.setPaint(p.shader.paint);
        else g.setColor(new Color(p.color, true));
        if (p.style == Paint.Style.STROKE) {
            g.setStroke(new BasicStroke(p.width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
            g.draw(s);
        } else {
            g.fill(s);
        }
    }

    public void drawColor(int c) {
        g.setColor(new Color(c, true));
        g.fillRect(0, 0, 800, 480);
    }

    public void drawRect(float l, float t, float r, float b, Paint p) {
        put(new Rectangle2D.Float(l, t, r - l, b - t), p);
    }

    public void drawRoundRect(RectF r, float x, float y, Paint p) {
        put(new RoundRectangle2D.Float(r.left, r.top, r.right - r.left, r.bottom - r.top, 2 * x, 2 * y), p);
    }

    private final java.util.ArrayDeque<java.awt.geom.AffineTransform> stack = new java.util.ArrayDeque<>();

    public int save() {
        stack.push(g.getTransform());
        return stack.size();
    }

    public void restore() { g.setTransform(stack.pop()); }

    public void translate(float x, float y) { g.translate(x, y); }

    public void scale(float x, float y) { g.scale(x, y); }

    public void drawBitmap(Bitmap b, Rect src, RectF r, Paint p) {
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform();
        t.translate(r.left, r.top);
        t.scale((r.right - r.left) / b.image.getWidth(), (r.bottom - r.top) / b.image.getHeight());
        g.drawImage(b.image, t, null);
    }

    public void drawPath(Path q, Paint p) { put(q.p, p); }

    public void drawCircle(float x, float y, float r, Paint p) {
        put(new Ellipse2D.Float(x - r, y - r, 2 * r, 2 * r), p);
    }

    public void drawLine(float a, float b, float c, float d, Paint p) {
        g.setColor(new Color(p.color, true));
        g.setStroke(new BasicStroke(p.width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g.draw(new Line2D.Float(a, b, c, d));
    }

    public void drawArc(RectF r, float s, float w, boolean center, Paint p) {
        put(new Arc2D.Float(r.left, r.top, r.right - r.left, r.bottom - r.top, -s, -w, Arc2D.OPEN), p);
    }

    public void drawText(String s, float x, float y, Paint p) {
        g.setFont(p.face.font.deriveFont(p.size));
        g.setColor(new Color(p.color, true));
        double w = g.getFont().getStringBounds(s, g.getFontRenderContext()).getWidth();
        double dx = p.align == Paint.Align.LEFT ? 0 : p.align == Paint.Align.RIGHT ? w : w / 2;
        g.drawString(s, (float) (x - dx), y);
    }
}
