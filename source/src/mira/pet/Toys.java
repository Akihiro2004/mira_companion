package mira.pet;

import mira.engine.Mascot;
import mira.engine.NativeFactory;
import mira.engine.image.MascotImage;
import mira.engine.image.TranslucentWindow;
import mira.engine.win.SmoothWindow;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Toys: a ball, a balloon, a paper plane, a star on a string and soap bubbles. Each is a small window of its own with its own physics; the mouse takes and throws them, she plays with them (Playing.java).
 * All lengths are in her units (she is about 110 high) times the size she is drawn in, so they fit her on every screen. Lock for everything here: all. Never call the engine while holding it.
 */
public final class Toys {
    private Toys() {}
    private static final Logger log = Logger.getLogger(Toys.class.getName());
    static final int BALL = 0, BALLOON = 1, PLANE = 2, STAR = 3, BUBBLES = 4;
    static final String[] NAMES = {"Ball", "Balloon", "Paper plane", "Star on a string", "Soap bubbles"};
    /** The colours of her pictures: outline, dress, ribbon, hair. */
    static final Color INK = new Color(0x2E2042), NAVY = new Color(0x2A2F55), WINE = new Color(0xA8324E), ROSE = new Color(0xF7A8BE), ICE = new Color(0xB9DBF7), PEARL = new Color(0xFBF5FB), HONEY = new Color(0xFFD97A), LILAC = new Color(0xDCD3F0);
    static final double LINE = .95;

    static final List<Toy> all = new ArrayList<Toy>();
    private static Thread thread;
    /** For the tests. */
    static volatile java.util.function.Consumer<String> told = null;
    static volatile boolean quiet = false;
    static void tell(String s) { log.fine(s); java.util.function.Consumer<String> c = told; if (c != null) c.accept(s); }
    static String name(Toy t) { return t instanceof Ball ? NAMES[BALL] : t instanceof Balloon ? NAMES[BALLOON] : t instanceof Plane ? NAMES[PLANE] : t.getClass().getSimpleName(); }
    static double size() { return Screens.scaling(); }

    // ------------------------------------------------------------------ one toy

    abstract static class Toy {
        double x, y, vx, vy, angle, spin, fade = 1;
        final double s = size();
        /** ghost: only to be seen, the mouse goes through it. */
        boolean ghost, held, leaves;
        /** In whose hands it is; hidden: until when its own window is not to be seen (she is drawn a moment later than she is). */
        Mascot by, was; long taken, freed, comes; double sx, sy, ex, ey;                    // comes: how long it takes into her hands, from s to e
        long touched = System.currentTimeMillis(), born = touched, rested; boolean hers;
        /** When she thinks of it by herself, and until when she has had enough. */
        long next, enough, let;
        Rectangle a;                                                     // the screen it is on, without the taskbar
        double gx, gy;                                                    // where the hand holds it
        final ArrayDeque<double[]> way = new ArrayDeque<double[]>();      // the last places of the hand: how it is thrown
        TranslucentWindow w; SmoothWindow win; BufferedImage img; int[] px; double[] drawn; int left, top; double atX, atY; boolean seen;

        double floor() { return a.y + a.height; }
        /** Half its size in units: the window is twice as large. */
        abstract double half();
        /** The middle of what is drawn. */
        double mx() { return x; } double my() { return y; }
        /** Draws it round 0,0 in her units. */
        abstract void shape(Graphics2D g);
        abstract void fly(double dt);
        /** What a new picture depends on, except the place. */
        double[] look() { return new double[]{Math.round(angle * 60)}; }
        /** Lies still: nothing to do until somebody touches it. */
        boolean still() { return rested > 0 && !held && fade == 1; }
        void grabbed() { }
        void dropped() { }
        void first() { }
        void inHands(Graphics2D g, boolean right) { shape(g); }
        /** What of it is behind her, and how much more room it needs than she does. */
        void behind(Graphics2D g, boolean right) { } double room() { return 0; } int state() { return 0; }
        void place(Graphics2D g) { shape(g); }
        /** Where the mouse can take hold of it. */
        void moved(Point c, double dt) { x = c.x - gx; y = c.y - gy; }
        void sound(int what, double loud) { if (System.currentTimeMillis() - touched < 15000) Sounds.play(what, loud); }
    }

    static List<Toy> list() { synchronized (all) { return new ArrayList<Toy>(all); } }
    static boolean any() { synchronized (all) { for (Toy t : all) if (!t.ghost && !t.leaves && !(t instanceof Cup)) return true; return false; } }
    static Toy of(Mascot m) { synchronized (all) { for (Toy t : all) if (t.by == m) return t; return null; } }

    /** A new one drops from above, beside the mouse if that is on the same screen. */
    static Toy give(int kind, Mascot m) {
        if (Focus.on()) return null;
        Toy t = kind == BALL ? new Ball() : kind == BALLOON ? new Balloon() : kind == PLANE ? new Plane() : kind == STAR ? new Star() : new Bottle();
        Rectangle a = Cookie.area(m); Point c = Brain.cursorNow(); boolean here = c != null && a.contains(c);
        t.a = a; t.x = here ? c.x : m != null ? m.getAnchor().x + (m.getAnchor().x < a.getCenterX() ? 1 : -1) * 120 * t.s : a.getCenterX(); t.y = here ? Math.min(c.y, t.floor() - 90 * t.s) : a.y + a.height * .45;
        t.x = Math.max(a.x + 40 * t.s, Math.min(a.x + a.width - 40 * t.s, t.x));
        t.vy = -160 * t.s; t.vx = (Brain.rnd.nextDouble() - .5) * 90 * t.s; t.first();
        synchronized (all) { for (Toy o : all) if (o.getClass() == t.getClass() && !o.ghost) { o.leaves = true; } all.add(t); run(); }
        tell("gives " + NAMES[kind]); return t;
    }
    /** She has fetched one herself, and puts it away afterwards. */
    static void hers(Mascot m) {
        Toy t = Brain.rnd.nextInt(3) > 0 ? new Ball() : new Balloon(); Point p = m.getAnchor(); t.a = Cookie.area(m); t.hers = true; t.x = Math.max(t.a.x + 40 * t.s, Math.min(t.a.x + t.a.width - 40 * t.s, p.x + (m.isLookRight() ? 70 : -70) * t.s)); t.y = p.y - 60 * t.s; t.vy = -260 * t.s;
        t.first(); t.next = t.born; t.touched = t.born - Playing.KEEN; synchronized (all) { all.add(t); run(); } tell("fetches " + t.getClass().getSimpleName());
    }
    static void add(Toy t) { synchronized (all) { if (t.a == null) t.a = Cookie.area(null); all.add(t); run(); } }
    /** All of them go, softly. */
    public static void away() { synchronized (all) { for (Toy t : all) { t.leaves = true; t.held = false; } run(); all.notifyAll(); } }

    // ------------------------------------------------------------------ the clock

    private static void run() { if (thread == null || !thread.isAlive()) { thread = new Thread(Toys::loop, "Mira-Toys"); thread.setDaemon(true); thread.setPriority(Thread.NORM_PRIORITY + 1); thread.start(); } else all.notifyAll(); }

    private static void loop() {
        double last = Smooth.now(); long thought = 0; int quick = 0, frames = 0; boolean slow = false;
        while (true) {
            double before = Smooth.now(); SmoothWindow.waitForScreen(); double now = Smooth.now();
            if (now - before < 1.5) { if (++quick > 10) try { Thread.sleep(8); } catch (InterruptedException e) { return; } } else quick = 0;
            now = Smooth.now(); if (now - last < (slow ? 12.5 : 5.5)) continue;                 // like her: up to 120 to 165 pictures a second, 60 on battery or when the computer is busy
            if (frames++ % 120 == 0) slow = Smooth.battery() || Perf.cpuBusy();
            double dt = Math.min(.05, (now - last) / 1000); last = now; boolean busy = false; List<Toy> gone = new ArrayList<Toy>(), show;
            try {
                Point c = Brain.cursorNow(); boolean down = button(), off = Focus.on();
                synchronized (all) {
                    if (all.isEmpty()) { thread = null; return; }
                    for (Toy t : new ArrayList<Toy>(all)) {
                        if (off) t.leaves = true;
                        if (t.leaves) { t.fade -= dt * 5; if (t.fade <= 0) { all.remove(t); gone.add(t); t.by = null; continue; } }
                        if (t.held && c != null) hand(t, c, down, dt);
                        else if (t.by != null) { double k = Acts.ease((System.currentTimeMillis() - t.taken - 30) / Math.max(1.0, t.comes - 30)); t.x = t.sx + (t.ex - t.sx) * k; t.y = t.sy + (t.ey - t.sy) * k; }
                        else if (t.freed <= System.currentTimeMillis()) { int n = Math.max(1, (int) Math.ceil(dt / .006)); for (int i = 0; i < n; i++) t.fly(dt / n); }
                        busy |= !t.still();
                    }
                    show = new ArrayList<Toy>(all);
                }
                for (Toy t : gone) close(t);
                for (Toy t : show) show(t);
                long ms = System.currentTimeMillis();
                if (ms - thought > 150) { thought = ms; Playing.think(show, ms); }
                if (!busy) synchronized (all) { boolean s = true; for (Toy t : all) s &= t.still(); if (s) all.wait(150); last = Smooth.now() - 8; }
            } catch (InterruptedException e) { return; }
            catch (Throwable t) { log.log(Level.WARNING, "toys", t); try { Thread.sleep(200); } catch (InterruptedException e) { return; } }
        }
    }
    static boolean button() { Boolean b = Petting.mockButton; return b != null ? b : Menus.button(false); }

    static void grab(Toy t, Point c) {
        synchronized (all) {
            if (t instanceof Cup) { ((Cup) t).clicked = true; return; }
            if (t.held || t.leaves || c == null || System.currentTimeMillis() - t.let < 250) return;
            for (Toy o : all) if (o.held) return;                                                  // one hand
            t.by = null; t.held = true; t.hers = false; t.rested = 0; t.touched = System.currentTimeMillis(); t.gx = c.x - t.x; t.gy = c.y - t.y; t.way.clear(); t.vx = t.vy = 0; t.grabbed(); all.notifyAll();
        }
        tell("held " + t.getClass().getSimpleName());
    }
    /** The button went down on her: on the snack she holds? Then the mouse has it now, as much as is left. */
    public static boolean snatch(Mascot m) {
        Point c = Brain.cursorNow(); mira.engine.image.MascotImage i = m.getImage(); if (c == null || i == null) return false;
        synchronized (all) {
            Toy t = of(m); long now = System.currentTimeMillis(); if (!(t instanceof Food) || now - t.taken < t.comes) return false; Food f = (Food) t; if (f.bites >= f.of()) return false;
            double[] p = hands(i.name.substring(i.name.lastIndexOf('/') + 1)); if (p == null) return false; Point at = m.getAnchor();
            double x = at.x + (m.isLookRight() ? -1 : 1) * p[0] * t.s, y = at.y + (p[1] + 2 - f.lift - f.rest()) * t.s; if (Math.hypot(c.x - x, c.y - y) > 19 * t.s) return false;
            t.x = x; t.y = y; grab(t, c); if (!t.held) return false; f.stolen = now;
        }
        Mood.feel(m, "stolen"); tell("stolen"); return true;
    }
    private static void hand(Toy t, Point c, boolean down, double dt) {
        long now = System.currentTimeMillis(); t.touched = now; Rectangle r = Screens.of(c);
        if (r != null && !r.intersects(t.a)) { for (Screens.One o : Screens.all()) if (o.whole.equals(r) && Screens.home() == null) t.a = o.work; }     // carried to another screen
        t.way.addLast(new double[]{Smooth.now(), c.x, c.y}); while (t.way.size() > 2 && t.way.peekLast()[0] - t.way.peekFirst()[0] > 90) t.way.pollFirst();
        t.moved(c, dt);
        if (t instanceof Star ? !((Star) t).clicked(down) : down) return;
        double[] p = t.way.peekFirst(), q = t.way.peekLast(); double d = Math.max(.012, (q[0] - p[0]) / 1000), most = 1900 * t.s; t.vx = (q[1] - p[1]) / d; t.vy = (q[2] - p[2]) / d; double v = Math.hypot(t.vx, t.vy); if (v > most) { t.vx *= most / v; t.vy *= most / v; }
        t.held = false; t.touched = t.let = now; t.dropped(); tell("let go " + t.getClass().getSimpleName());
    }

    // ------------------------------------------------------------------ the picture

    private static void show(Toy t) {
        long now = System.currentTimeMillis(); double[] k; boolean see, anew; int size, left, top; double fx, fy;
        synchronized (all) {
            see = !(t.by != null && now - t.taken >= t.comes) && !(t.by == null && t.freed > now) && !Cinema.covers(new Rectangle((int) t.mx(), (int) t.my() - 2, 1, 1));
            size = (int) Math.ceil(2 * t.half() * t.s) + 4; double lx = t.mx() - size / 2.0, ly = t.my() - size / 2.0; left = (int) Math.floor(lx); top = (int) Math.floor(ly); double step = Math.abs(lx - t.atX) + Math.abs(ly - t.atY); t.atX = lx; t.atY = ly;
            // between two dots it is only drawn when it is slow enough to see that: a picture drawn anew costs far more than one that is moved
            if (step > .9) { left = (int) Math.round(lx); top = (int) Math.round(ly); fx = fy = 0; } else { double n = t.ghost ? 3 : 8; fx = Math.floor((lx - left) * n) / n; fy = Math.floor((ly - top) * n) / n; }
            double[] l = t.look(); k = Arrays.copyOf(l, l.length + 3); k[l.length] = fx; k[l.length + 1] = fy; k[l.length + 2] = Math.round(t.fade * 40);
            if (!see) { if (t.seen) { t.seen = false; t.drawn = null; if (t.win != null) t.win.present(null, size, size, -9000, -9000, 0); } return; }
            if (t.seen && left == t.left && top == t.top && Arrays.equals(k, t.drawn)) return;
            if (t.w == null) make(t, size);
            if (anew = !Arrays.equals(k, t.drawn)) {
                Arrays.fill(t.px, 0); Graphics2D g = pen(t.img); g.translate(fx + size / 2.0, fy + size / 2.0); g.scale(t.s, t.s);
                if (t.fade < 1) { double f = .6 + .4 * Math.max(0, t.fade); g.scale(f, f); }
                t.place(g); g.dispose();
            }
            t.drawn = k; t.left = left; t.top = top;
        }
        int alpha = (int) (255 * Math.max(0, Math.min(1, t.fade)));
        t.win.present(anew ? t.px : null, size, size, left, top, alpha);
        if (!t.seen) { t.seen = true; java.awt.Component c = t.w.asComponent(); if (!c.isVisible()) { c.setBounds(left, top, size, size); c.setVisible(true); } t.win.present(t.px, size, size, left, top, alpha); if (t instanceof Touch.Under) ((Touch.Under) t).sinks(); }
    }
    static Graphics2D pen(BufferedImage i) { Graphics2D g = i.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC); g.setStroke(new BasicStroke((float) LINE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); return g; }
    private static void make(final Toy t, int size) {
        t.w = NativeFactory.getInstance().newTransparentWindow(); t.win = SmoothWindow.of(t.w); if (t.ghost) t.win.ghost(); t.w.setAlwaysOnTop(true);
        t.img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB_PRE); t.px = ((DataBufferInt) t.img.getRaster().getDataBuffer()).getData();
        if (t.ghost) return;
        java.awt.Component c = t.w.asComponent(); c.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        c.addMouseListener(new java.awt.event.MouseAdapter() { @Override public void mousePressed(java.awt.event.MouseEvent e) {
            if (javax.swing.SwingUtilities.isLeftMouseButton(e)) grab(t, Brain.cursorNow());
            else if (javax.swing.SwingUtilities.isRightMouseButton(e)) { Point p = e.getLocationOnScreen(); javax.swing.JDialog d = Menus.trayForm(null, new String[]{t instanceof Food ? Ui.SNACKS_AWAY : CLEAR}, new Runnable[]{t instanceof Food ? Food::away : (Runnable) Toys::away}); d.setLocation(p.x - d.getWidth() / 2, p.y - d.getHeight() - 6); d.setVisible(true); }
        } });
    }
    static final String CLEAR = "Put the toys away";
    private static void close(Toy t) { if (t.win != null) t.win.close(); if (t.w != null) try { t.w.dispose(); } catch (Throwable e) { log.log(Level.FINE, "close", e); } }

    // ------------------------------------------------------------------ in her hands

    private static Map<String, double[]> places;
    private static final Map<String, BufferedImage> hands = new HashMap<String, BufferedImage>();
    private static double handsFor = 0;
    /** Where her hands are in this picture (units from her feet, looking left), or null. (_work/hold.py) */
    static synchronized double[] hands(String picture) {
        if (places == null) { places = new HashMap<String, double[]>(); try { for (String l : java.nio.file.Files.readAllLines(new File("./ui/hold.tsv").toPath())) { String[] c = l.split("\t"); if (c.length > 2) places.put(c[0], new double[]{Double.parseDouble(c[1]), Double.parseDouble(c[2])}); } } catch (Exception e) { log.log(Level.WARNING, "hands", e); } }
        return places.get(picture);
    }
    /** What she has in her hands belongs into this picture of her: 0 nothing. */
    static int carries(Mascot m) { if (all.isEmpty()) return 0; synchronized (all) { long now = System.currentTimeMillis(); for (Toy t : all) if (t.by == m && now - t.taken >= t.comes || t.was == m && t.freed > now) return System.identityHashCode(t) + t.state() | 1; return 0; } }
    static int room(Mascot m) { synchronized (all) { for (Toy t : all) if (t.by == m) return (int) Math.ceil(t.room() * t.s); return 0; } }
    /** Draws it into her picture, whose corner is at x, y of the canvas; her fingers come on top. */
    static void dress(Mascot m, MascotImage i, boolean right, int[] canvas, int w, int h, double x, double y) {
        String n = i.name.substring(i.name.lastIndexOf('/') + 1); if (!n.startsWith("hold")) return; double[] p, q = null;
        if (n.length() == 8 && Character.isDigit(n.charAt(5))) { int k = Integer.parseInt(n.substring(5)) * Acts.WALK_N / 1000; q = hands(String.format("hold_w_%02d", (k + 1) % Acts.WALK_N)); n = String.format("hold_w_%02d", k); }       // half way between two steps
        p = hands(n); if (p == null) return; if (q != null) p = new double[]{(p[0] + q[0]) / 2, (p[1] + q[1]) / 2};
        synchronized (all) {
            Toy t = null; long now = System.currentTimeMillis(); for (Toy o : all) if (o.by == m && now - o.taken >= o.comes || o.was == m && o.freed > now) t = o; if (t == null) return;
            BufferedImage b = over(canvas, w, h);
            Graphics2D g = pen(b); double s = t.s, fx = x + i.getCenter().x, fy = y + i.getCenter().y;
            AffineTransform was = g.getTransform(); g.translate(fx + (right ? -1 : 1) * p[0] * s, fy + (p[1] + (p[1] < -30 ? 2.5 : -.6)) * s); g.scale(s, s); t.inHands(g, right); if (t.room() > 0) { g.setComposite(AlphaComposite.DstOver); t.behind(g, right); g.setComposite(AlphaComposite.SrcOver); } g.setTransform(was);
            BufferedImage f = fingers(n, right, s); if (f != null) g.drawImage(f, AffineTransform.getTranslateInstance(fx + (right ? -50 : -40) * s, fy - 94 * s), null);
            g.dispose();
        }
    }
    /** The canvas as a picture that can be drawn on. */
    static BufferedImage over(int[] canvas, int w, int h) { return new BufferedImage(new java.awt.image.DirectColorModel(java.awt.color.ColorSpace.getInstance(java.awt.color.ColorSpace.CS_sRGB), 32, 0xFF0000, 0xFF00, 0xFF, 0xFF000000, true, java.awt.image.DataBuffer.TYPE_INT), java.awt.image.Raster.createPackedRaster(new DataBufferInt(canvas, w * h), w, h, w, new int[]{0xFF0000, 0xFF00, 0xFF, 0xFF000000}, null), true, null); }
    private static BufferedImage fingers(String n, boolean right, double s) {
        if (handsFor != s) { hands.clear(); handsFor = s; }
        String k = n + right; BufferedImage o = hands.get(k); if (o != null) return o;
        try {
            BufferedImage a = javax.imageio.ImageIO.read(new File("./ui/hands/" + n + ".png")); int w = (int) Math.round(a.getWidth() * s / 2), h = (int) Math.round(a.getHeight() * s / 2); o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE); Graphics2D g = pen(o);
            if (right) g.drawImage(a, w, 0, 0, h, 0, 0, a.getWidth(), a.getHeight(), null); else g.drawImage(a, 0, 0, w, h, null); g.dispose(); hands.put(k, o); return o;
        } catch (Exception e) { return null; }
    }
    /** She has it now: it lies there (picked up), or comes to her chest, which is at x, y. */
    static void take(Toy t, Mascot m) { take(t, m, t.x, t.y, 50); }
    static void take(Toy t, Mascot m, double x, double y, long ms) { t.by = m; t.was = null; t.taken = System.currentTimeMillis(); t.comes = ms; t.sx = t.x; t.sy = t.y; t.ex = x; t.ey = y; t.vx = t.vy = t.spin = 0; t.rested = 0; }
    /** It leaves her hands with this speed; she is drawn a moment later than she is, so it waits for her. */
    static void free(Toy t, double x, double y, double vx, double vy) { t.was = t.by; t.by = null; t.x = x; t.y = y; t.vx = vx; t.vy = vy; t.rested = 0; t.freed = System.currentTimeMillis() + 46; all.notifyAll(); }
}
