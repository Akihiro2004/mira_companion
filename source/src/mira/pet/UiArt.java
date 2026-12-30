package mira.pet;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.JComponent;

/** Pictures for the windows, from ./ui. Missing files simply draw nothing. */
public final class UiArt {
    private static final Map<String, BufferedImage> cache = new HashMap<String, BufferedImage>();
    private UiArt() {}

    public static synchronized BufferedImage get(String name) {
        if (cache.containsKey(name)) return cache.get(name);
        BufferedImage im = null;
        try { File f = new File("./ui/" + name + ".png"); if (f.isFile()) im = ImageIO.read(f); } catch (Throwable t) { }
        cache.put(name, im);
        return im;
    }

    static void quality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }
}
