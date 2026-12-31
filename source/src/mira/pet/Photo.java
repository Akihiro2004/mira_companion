package mira.pet;

import mira.engine.Mascot;
import mira.engine.NativeFactory;
import mira.engine.image.TranslucentWindow;
import mira.engine.win.SmoothWindow;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/**
 * A photo: they stand together, everybody gets into a pose, and it is kept as a picture without a background (photos/*.png). Nothing of the screen is in it: it is put together from the
 * big pictures of the poses (ui/photo, tools_src/draw2/put_rps.py), 4 times the size of what is on the screen.
 */
final class Photo {
    private Photo() {}
    private static final Logger log = Logger.getLogger(Photo.class.getName());
    private static final int POSES = 3, IN = 7, BIG = 4, EDGE = 28;
    static final long STEP = 40;
    static volatile File folder = pictures();
    private static File pictures() {
        try { return new File(com.sun.jna.platform.win32.Shell32Util.getKnownFolderPath(com.sun.jna.platform.win32.KnownFolders.FOLDERID_Pictures), "Mira"); }
        catch (Throwable t) { return new File(System.getProperty("user.home"), "Mira"); }
    }
    /** Test hooks: which poses (0..2, one after the other), no cards, what happened. */
    static volatile int[] mock = null;
    static volatile boolean noCards = false;
    static volatile Consumer<String> told = null;
    static volatile File last = null;
    private static volatile Toast card = null;
    private static void tell(String s) { log.fine(s); Consumer<String> c = told; if (c != null) c.accept(s); }

    private static final class Model extends Roles.Part {
        final int pose; volatile long t0 = 0; volatile boolean out;
        Model(int x, boolean right, int pose) { super(x); this.right = right; this.pose = pose; }
        @Override public int picture(long now) {
            if (t0 == 0) return 0;
            int k = (int) ((now - t0) / STEP);
            if (out) return k < IN - 1 ? 1 + pose * IN + IN - 2 - k : 0;
            return 1 + pose * IN + Math.min(IN - 1, k);
        }
        void go(boolean out) { t0 = System.currentTimeMillis(); this.out = out; }
    }

    static boolean take(final Mascot near) {
        final Mascot first = Brain.first("Mira");
        if (first == null || Brain.left(first)) return false;
        final List<Mascot> all = java.util.Collections.singletonList(first);
        return Roles.possible() && Roles.start("Photo", () -> {
            double s = Screens.scaling();
            int mid = Roles.middle(all, (int) (130 * s));
            final Map<Mascot, Model> cast = new LinkedHashMap<Mascot, Model>();
            cast.put(first, new Model(mid, false, mock != null ? mock[0] : Brain.rnd.nextInt(POSES)));
            Toast was = card; card = null; if (was != null) was.shut();
            tell("goes");
            Brain.sayCategory(first, "photo.start", true);
            Roles.gather(cast, 20000);
            Finder f = new Finder(all.get(0), mid, s, 75);
            try {
                f.show(0);
                Roles.pause(500);
                for (Model m : cast.values()) { m.go(false); Roles.pause(90); }
                Roles.pause(1300);
                for (long t0 = System.currentTimeMillis(); System.currentTimeMillis() - t0 < 320; ) { f.show(1 - (System.currentTimeMillis() - t0) / 320.0); Thread.sleep(16); }
            } finally { f.close(); }
            BufferedImage im = compose(cast, s);
            File out = file();
            ImageIO.write(im, "png", out);
            last = out; Diary.count("photo"); for (Mascot o : cast.keySet()) Mood.feel(o, "photo");
            tell("taken " + im.getWidth() + "x" + im.getHeight());
            if (!noCards) done(im, out, first);
            Brain.sayCategory(first, "photo.done", true);
            Roles.pause(1300);
            for (Model m : cast.values()) m.go(true);
            Roles.pause(IN * STEP + 60);
        });
    }

    /** The big pictures, each where she stands, those behind first; only as large as what is in it, with a small edge. */
    static BufferedImage compose(Map<Mascot, Model> cast, double s) throws Exception {
        List<Map.Entry<Mascot, Model>> l = new ArrayList<Map.Entry<Mascot, Model>>(cast.entrySet());
        int mid = 0; for (Map.Entry<Mascot, Model> e : l) mid += e.getKey().getAnchor().x; mid /= l.size();
        int W = 2400, H = 900, floor = H - 40;
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        for (Map.Entry<Mascot, Model> e : l) {
            String who = e.getKey().getImageSet();
            BufferedImage p = ImageIO.read(new File("ui/photo/" + who + "_" + (char) ('a' + e.getValue().pose) + ".png"));
            int x = W / 2 + (int) Math.round((e.getKey().getAnchor().x - mid) / s * BIG), w = p.getWidth(), y = floor - p.getHeight();          // the feet are at the bottom, in the middle
            if (e.getValue().right) g.drawImage(p, x + w / 2, y, -w, p.getHeight(), null); else g.drawImage(p, x - w / 2, y, null);
        }
        g.dispose();
        int x0 = W, y0 = H, x1 = 0, y1 = 0; int[] px = im.getRGB(0, 0, W, H, null, 0, W);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) if ((px[y * W + x] >>> 24) > 8) { x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y); }
        BufferedImage o = new BufferedImage(x1 - x0 + 1 + 2 * EDGE, y1 - y0 + 1 + 2 * EDGE, BufferedImage.TYPE_INT_ARGB);
        g = o.createGraphics(); g.drawImage(im, EDGE - x0, EDGE - y0, null); g.dispose();
        return o;
    }
    /** The big picture of a pose (0..2) with what they wear now, and a little room above for a hat. */
    static BufferedImage pose(String who, int k) {
        try {
            char c = (char) ('a' + k % POSES); BufferedImage p = ImageIO.read(new File("ui/photo/" + who + "_" + c + ".png")), o = new BufferedImage(p.getWidth(), p.getHeight() + 40, BufferedImage.TYPE_INT_ARGB); Graphics2D g = o.createGraphics(); g.drawImage(p, 0, 40, null);
            g.dispose(); return o;
        } catch (Exception e) { log.log(Level.WARNING, "pose", e); return new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB); }
    }
    static File file() {
        folder.mkdirs();
        String n = new java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new java.util.Date());
        File f = new File(folder, n + ".png");
        for (int i = 2; f.exists(); i++) f = new File(folder, n + "_" + i + ".png");
        return f;
    }

    // ------------------------------------------------------------ afterwards

    private static void done(BufferedImage im, final File f, Mascot m) { done(im, f, m, "Photo taken", "The background is clear"); }
    static void done(BufferedImage im, final File f, Mascot m, String title, String text) { done(im, f, m, title, text + ". " + DRAG, 130, 20000); }
    static final String DRAG = "Drag the picture into any chat";
    /** {@code high}: at most so many pixels of the picture are shown. */
    static Toast done(BufferedImage im, final File f, Mascot m, String title, String text, int high, long stays) {
        double k = Math.min(230.0 / im.getWidth(), (double) high / im.getHeight()); int w = (int) (im.getWidth() * k), h = (int) (im.getHeight() * k);
        BufferedImage half = im;
        while (half.getWidth() > w * 2) { BufferedImage o = new BufferedImage(half.getWidth() / 2, half.getHeight() / 2, BufferedImage.TYPE_INT_ARGB); Graphics2D g = o.createGraphics(); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.drawImage(half, 0, 0, o.getWidth(), o.getHeight(), null); g.dispose(); half = o; }
        BufferedImage s = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); Graphics2D g = s.createGraphics(); UiArt.quality(g); g.drawImage(half, 0, 0, w, h, null); g.dispose();
        final Toast[] t = new Toast[1];
        t[0] = Toast.card(title, text, null, new String[]{"Copy", "Open folder", "OK"}, s, b -> {
            t[0].shut();
            if (b == 0) copy(f); else if (b == 1) open(f);
        });
        card = t[0]; t[0].file = f;
        t[0].shutIn(stays);
        return t[0];
    }
    /** As a file: programs that take pictures keep the transparent background that way. */
    static void copy(final File f) {
        try {
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new Toast.Carried(f), null);
        } catch (Throwable t) { log.log(Level.WARNING, "copy", t); }
    }
    static void folder() {
        folder.mkdirs();
        try {
            if (Desktop.WIN) new ProcessBuilder("explorer.exe", folder.getAbsolutePath()).start();
            else java.awt.Desktop.getDesktop().open(folder);
        } catch (Exception e) { log.log(Level.WARNING, "open", e); }
    }
    private static void open(File f) {
        try {
            if (Desktop.WIN) new ProcessBuilder("explorer.exe", "/select," + f.getAbsolutePath()).start();
            else java.awt.Desktop.getDesktop().open(f.getParentFile());
        } catch (Exception e) { log.log(Level.WARNING, "open", e); }
    }

    // ------------------------------------------------------------ what one sees of the camera: four corners round them, and the flash

    /** For the film of the tests: where it is and how bright; null: none. */
    static volatile Rectangle seen = null; static volatile double flash = 0;
    private static final class Finder {
        final Rectangle r; TranslucentWindow w; SmoothWindow s;
        Finder(Mascot m, int mid, double k, int half) {
            int up = (int) (175 * k), hw = (int) (half * k);
            r = new Rectangle(mid - hw, m.getAnchor().y - up, 2 * hw, up);
            try { w = NativeFactory.getInstance().newTransparentWindow(); s = SmoothWindow.of(w); if (s != null) { s.ghost(); w.setAlwaysOnTop(true); } } catch (Throwable t) { log.log(Level.FINE, "finder", t); }
        }
        void show(double f) {
            seen = r; flash = f;
            if (s == null) return;
            BufferedImage i = new BufferedImage(r.width, r.height, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D g = i.createGraphics(); paint(g, r.width, r.height, f); g.dispose();
            int[] px = ((DataBufferInt) i.getRaster().getDataBuffer()).getData();
            s.present(px, r.width, r.height, r.x, r.y, 255);
            if (!w.asComponent().isVisible()) { w.asComponent().setBounds(r); w.asComponent().setVisible(true); s.present(px, r.width, r.height, r.x, r.y, 255); }
        }
        void close() { seen = null; if (s != null) s.close(); if (w != null) try { w.dispose(); } catch (Throwable t) { log.log(Level.FINE, "close", t); } }
    }
    static void paint(Graphics2D g, int w, int h, double flash) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        if (flash > 0) { g.setColor(new Color(255, 255, 255, (int) (225 * Math.min(1, flash)))); g.fillRoundRect(4, 4, w - 8, h - 8, 14, 14); }
        int c = Math.max(12, h / 8), e = 5;
        java.awt.geom.Path2D p = new java.awt.geom.Path2D.Double();
        for (int k = 0; k < 4; k++) { double x = k % 2 == 0 ? e : w - e, y = k < 2 ? e : h - e, dx = k % 2 == 0 ? c : -c, dy = k < 2 ? c : -c; p.moveTo(x + dx, y); p.lineTo(x, y); p.lineTo(x, y + dy); }
        g.setColor(new Color(40, 30, 54, 150)); g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(p);
        g.setColor(Color.WHITE); g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(p);
    }

}
