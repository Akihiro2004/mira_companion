package mira.pet;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import mira.engine.Mascot;

/** What she touches answers her: the button gives way under her finger, the page lies in folds in her hands, the letters jump into the field. Only pictures, for a moment. */
final class Touch {
    private Touch() {}

    /** Lies under her, over everything else. */
    abstract static class Under extends Moment {
        private final Mascot m; boolean over; Under(double x, double y, Rectangle a, Mascot m) { super(x, y, a, 30); this.m = m; }
        void ends() { leaves = true; fade = 0; }
        void sinks() { try { Pointer her = Native.getComponentPointer(m.getWindow().asComponent()); if (her != null) Reach.Win.U.I.SetWindowPos(win.handle(), her, 0, 0, 0, 0, 0x0213); } catch (Throwable t) { } }
    }

    // ------------------------------------------------------------------ a button

    /** The button under her finger, or null: too large, or not to be seen. Its picture is taken without her, so before she gets there is as good as later. */
    static Squash squash(Rectangle r, Mascot m) {
        if (r == null || m == null || r.width > 460 || r.height > 130 || r.width < 8 || r.height < 8) return null;
        BufferedImage i = Hands.patch(new Rectangle(r.x - 4, r.y - 4, r.width + 8, r.height + 8)); return i == null ? null : new Squash(i, r, m);
    }
    static final class Squash extends Under {
        private final BufferedImage i; private final Color round; private double p; private volatile double goal;
        private Squash(BufferedImage i, Rectangle r, Mascot m) { super(r.getCenterX(), r.getCenterY(), new Rectangle(r), m); this.i = i; round = edge(i); }
        /** The colour round the button, or null when it is not one colour. */
        static Color edge(BufferedImage i) {
            int w = i.getWidth(), h = i.getHeight(), n = 0; long[] sum = new long[3]; int[] lo = {255, 255, 255}, hi = new int[3];
            for (int x = 0; x < w; x++) for (int y = 0; y < h; y += x == 0 || x == w - 1 ? 1 : h - 1) { int c = i.getRGB(x, y); for (int k = 0; k < 3; k++) { int v = c >> 16 - 8 * k & 255; sum[k] += v; lo[k] = Math.min(lo[k], v); hi[k] = Math.max(hi[k], v); } n++; }
            for (int k = 0; k < 3; k++) if (hi[k] - lo[k] > 26) return null; return new Color((int) (sum[0] / n), (int) (sum[1] / n), (int) (sum[2] / n));
        }
        void down() { goal = 1; if (age == 0 && !over) { over = true; Toys.add(this); } }
        void up() { goal = 0; }
        double half() { return Math.max(i.getWidth(), i.getHeight()) / 2.0 / s + 2; }
        void fly(double dt) { age += dt; p += (goal - p) * Math.min(1, dt * (goal > 0 ? 26 : 17)); if (goal == 0 && p < .05 || age > 4) ends(); }
        double[] look() { return new double[]{Math.round(p * 60)}; }
        void shape(Graphics2D g) {
            double w = i.getWidth() / s, h = i.getHeight() / s; AffineTransform t = g.getTransform();
            if (round != null) { g.setColor(round); g.fill(new java.awt.geom.Rectangle2D.Double(-w / 2, -h / 2, w, h)); double by = Math.min(.1, 7 / w); g.translate(0, h * .07 * p); g.scale(1 - by * p, 1 - .17 * p); }
            g.drawImage(i, new AffineTransform(1 / s, 0, 0, 1 / s, -w / 2, -h / 2), null); g.setColor(new Color(20, 24, 60, (int) (34 * p))); double q = 4 / s; g.fill(new java.awt.geom.RoundRectangle2D.Double(-w / 2 + q, -h / 2 + q, w - 2 * q, h - 2 * q, 8, 8)); g.setTransform(t);
        }
    }

    // ------------------------------------------------------------------ the page

    /** The piece of the page that she has in her fists: drawn together there, in folds towards where it is pulled from. It goes where her hands go; at the rim it is the page itself. */
    static final class Grip extends Under {
        static final int WIDE = 84, HIGH = 62;                                                   // units to each side of the middle between the fists
        private volatile double tx, ty; private volatile boolean holds = true; private double k; private final BufferedImage i;
        /** f: where the fists are, from the middle between them: x, y, x, y. */
        Grip(BufferedImage page, double x, double y, double[] f, boolean up, Rectangle a, Mascot m) { super(x, y, a, m); tx = x; ty = y; i = bunch(page, f, up, s); }
        void at(double x, double y) { tx = x; ty = y; }
        void opens() { holds = false; }
        double half() { return WIDE + 2; }
        void fly(double dt) { age += dt; x += (tx - x) * Math.min(1, dt * 24); y += (ty - y) * Math.min(1, dt * 24); k += ((holds ? 1 : 0) - k) * Math.min(1, dt * (holds ? 24 : 18)); if (!holds && k < .04 || age > 6) ends(); }
        double[] look() { return new double[]{Math.round(k * 30)}; }
        void shape(Graphics2D g) { g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, (float) Math.max(0, Math.min(1, k)))); g.drawImage(i, new AffineTransform(1 / s, 0, 0, 1 / s, -i.getWidth() / 2.0 / s, -i.getHeight() / 2.0 / s), null); }
        static BufferedImage bunch(BufferedImage in, double[] f, boolean up, double s) {
            int w = in.getWidth(), h = in.getHeight(); BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); double way = up ? 1 : -1;
            for (int py = 0; py < h; py++) for (int px = 0; px < w; px++) {
                double x = (px - w / 2.0) / s, y = (py - h / 2.0) / s, sx = 0, sy = 0, light = 0, seen = 0;
                for (int n = 0; n < 4; n += 2) {
                    double dx = x - f[n], dy = y - f[n + 1], along = dy * way, r = Math.hypot(dx / 34, dy / (along > 0 ? 54 : 24)); if (r >= 1) continue; double near = (1 - r) * (1 - r), turn = Math.atan2(dx, along + 6);
                    sx += dx * 1.5 * near; sy += dy * 1.5 * near; seen = Math.max(seen, Math.min(1, (1 - r) * 3.2));
                    light += Math.sin(turn * 6.5 + n * .8 + .6 * Math.sin(r * 5)) * Math.min(1, r * 4) * (1 - r) * 62 - 26 * near;                        // the folds run together in the fist
                }
                if (seen <= 0) continue; int c = in.getRGB((int) Math.max(0, Math.min(w - 1, px + sx * s)), (int) Math.max(0, Math.min(h - 1, py + sy * s))), q = 0;
                for (int b = 16; b >= 0; b -= 8) { double v = c >> b & 255; v += light > 0 ? Math.min(light, 255 - v) : light * (.35 + .65 * v / 255) * (b == 0 ? .8 : 1); q |= (int) Math.max(0, Math.min(255, v)) << b; } o.setRGB(px, py, (int) (255 * seen) << 24 | q);
            }
            return o;
        }
    }

    // ------------------------------------------------------------------ letters

    /** They jump out of her small computer into the field. */
    static final class Letters extends Moment {
        static final double FLIGHT = .22; private static final Font FONT = new Font("Segoe UI", Font.BOLD, 13);
        private final double fx, fy; private final List<Object[]> l = new ArrayList<Object[]>(); volatile boolean over;
        Letters(double fx, double fy, double tx, double ty, Rectangle a) { super((fx + tx) / 2, (fy + ty) / 2, a, 60); this.fx = fx; this.fy = fy; }
        void hop(String c, double tx, double ty) { if (!c.trim().isEmpty()) synchronized (l) { l.add(new Object[]{c, age, tx, ty}); } }
        double half() { return 190; }
        void fly(double dt) { age += dt; synchronized (l) { l.removeIf(o -> age - (Double) o[1] > FLIGHT); if (over && l.isEmpty() || age > life) { leaves = true; fade = 0; } } }
        double[] look() { synchronized (l) { return new double[]{l.isEmpty() ? -1 : age * 200}; } }
        void shape(Graphics2D g) {
            List<Object[]> n; synchronized (l) { n = new ArrayList<Object[]>(l); }
            for (Object[] o : n) {
                double q = Math.max(0, Math.min(1, (age - (Double) o[1]) / FLIGHT)), tx = Math.max(-175, Math.min(175, ((Double) o[2] - x) / s)), ty = ((Double) o[3] - y) / s, ax = (fx - x) / s, ay = (fy - y) / s, k = .6 + .75 * Math.sin(Math.PI * Math.min(1, q * 1.1)), v = Math.min(1, Math.min(q * 6, (1 - q) * 5));
                GlyphVector w = FONT.createGlyphVector(g.getFontRenderContext(), (String) o[0]); AffineTransform t = new AffineTransform(); t.translate(ax + (tx - ax) * q, ay + (ty - ay) * q - 26 * Math.sin(Math.PI * q)); t.scale(k, k); t.translate(-w.getLogicalBounds().getWidth() / 2, 4.5); java.awt.Shape c = t.createTransformedShape(w.getOutline());
                g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(255, 255, 255, (int) (235 * v))); g.draw(c); g.setColor(new Color(0xC2, 0x3A, 0x5A, (int) (255 * v))); g.fill(c);
            }
        }
    }
}
