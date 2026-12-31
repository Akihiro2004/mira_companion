package mira.pet;

import mira.engine.Mascot;
import mira.engine.image.MascotImage;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * She looks up while she goes on with whatever she does: two small eyes that are laid over the picture that is shown anyway, so there is no second set of pictures.
 * Where they belong in which picture: ui/look.tsv (_work/look.py). When she sits, the pictures in which she looks up are there already.
 */
final class Eyes {
    private Eyes() {}
    private static final Logger log = Logger.getLogger(Eyes.class.getName());
    private static final Map<Mascot, long[]> glances = Collections.synchronizedMap(new WeakHashMap<Mascot, long[]>());
    private static volatile Map<String, float[]> places;
    private static final BufferedImage[] cut = new BufferedImage[4]; private static double cutFor = 0;

    /** For so many milliseconds; only those count in which her eyes can be seen (she closes them when she chews), and after six seconds it is over anyway. */
    static void glance(Mascot m, long ms) { glances.put(m, new long[]{ms, 0, System.currentTimeMillis() + ms + 5000}); Smooth.refresh(); }
    static void seen(Mascot m) { if (glances.isEmpty()) return; long[] t = glances.get(m); if (t == null) return; long now = System.currentTimeMillis(); if (now - t[1] < 120) t[0] -= now - t[1]; t[1] = now; }
    static boolean up(Mascot m) {
        if (!glances.isEmpty()) { long[] t = glances.get(m); if (t != null) { if (t[0] > 0 && System.currentTimeMillis() < t[2]) return true; glances.remove(m); } }
        return Acts.eyes(m);
    }
    static float[] in(String picture) {
        Map<String, float[]> l = places;
        if (l == null) {
            l = new HashMap<String, float[]>();
            try { for (String s : java.nio.file.Files.readAllLines(new File("./ui/look.tsv").toPath())) { String[] c = s.split("\t"); if (c.length == 5) l.put(c[0], new float[]{Float.parseFloat(c[1]), Float.parseFloat(c[2]), Float.parseFloat(c[3]), Float.parseFloat(c[4])}); } } catch (Exception e) { log.log(Level.WARNING, "eyes", e); }
            places = l;
        }
        return l.get(picture.substring(picture.indexOf('/') + 1));
    }
    /** Onto the picture of her whose corner is at x, y of the canvas. */
    static void draw(MascotImage i, boolean right, int[] canvas, int w, int h, double x, double y) {
        float[] p = in(i.name); if (p == null) return;
        double s = Toys.size(), side = right ? -1 : 1; BufferedImage e = cut((int) p[0], right, s); if (e == null) return;
        Graphics2D g = Toys.pen(Toys.over(canvas, w, h)); AffineTransform t = AffineTransform.getTranslateInstance(x + i.getCenter().x + side * p[1] * s, y + i.getCenter().y + p[2] * s);
        t.rotate(Math.toRadians(p[3] * side)); t.translate(-e.getWidth() / 2.0, -e.getHeight() / 2.0); g.drawImage(e, t, null); g.dispose();
    }
    private static synchronized BufferedImage cut(int which, boolean right, double s) {
        if (cutFor != s) { java.util.Arrays.fill(cut, null); cutFor = s; }
        int k = which * 2 + (right ? 1 : 0); if (cut[k] != null) return cut[k];
        try {
            BufferedImage a = javax.imageio.ImageIO.read(new File("./ui/look_" + which + ".png")); int w = (int) Math.round(a.getWidth() * s / 2), h = (int) Math.round(a.getHeight() * s / 2); BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE); Graphics2D g = Toys.pen(o);
            if (right) g.drawImage(a, w, 0, 0, h, 0, 0, a.getWidth(), a.getHeight(), null); else g.drawImage(a, 0, 0, w, h, null); g.dispose(); return cut[k] = o;
        } catch (Exception e) { log.log(Level.FINE, "eyes", e); return null; }
    }
}
