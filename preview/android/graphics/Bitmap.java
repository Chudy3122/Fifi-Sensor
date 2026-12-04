package android.graphics;

public class Bitmap {
    final java.awt.image.BufferedImage image;

    public Bitmap(java.awt.image.BufferedImage i) { image = i; }

    public int getWidth() { return image.getWidth(); }

    public int getHeight() { return image.getHeight(); }
}
