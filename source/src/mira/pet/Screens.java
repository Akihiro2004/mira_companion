package mira.pet;

import mira.engine.Main;
import mira.engine.Mascot;
import mira.engine.environment.Area;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * On which screen they stay (setting "StayOn"): "any" as before, "main", or "x,y,width,height" of one of the others.
 * When that one is not there they are on the main screen until it is back.
 */
public final class Screens {
    private static final Logger log = Logger.getLogger(Screens.class.getName());
    private Screens() {}

    static final class One {
        final Rectangle whole, work; final boolean main;
        One(Rectangle whole, Rectangle work, boolean main) { this.whole = whole; this.work = work; this.main = main; }
        String key() { return main ? "main" : whole.x + "," + whole.y + "," + whole.width + "," + whole.height; }
    }

    /** Test hook. */
    static volatile List<One> mock = null;
    public static volatile Area mockAll = null;
    private static volatile One home = null;
    private static volatile String asked = "any";
    private static volatile long looked = 0;

    static List<One> all() {
        if (mock != null) return mock;
        List<One> l = new ArrayList<One>();
        try {
            GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
            GraphicsDevice first = ge.getDefaultScreenDevice();
            for (GraphicsDevice d : ge.getScreenDevices()) {
                GraphicsConfiguration c = d.getDefaultConfiguration();
                Rectangle b = c.getBounds();
                Insets i = Toolkit.getDefaultToolkit().getScreenInsets(c);
                One o = new One(b, new Rectangle(b.x + i.left, b.y + i.top, b.width - i.left - i.right, b.height - i.top - i.bottom), d.equals(first));
                if (o.main) l.add(0, o); else l.add(o);
            }
        } catch (Throwable t) { log.log(Level.FINE, "screens", t); }
        return l;
    }

    /** The one with this key: at the same place, else the one that covers most of where it was, else the main one. */
    static One find(String key, List<One> all) {
        One main = null;
        for (One o : all) if (o.main) main = o;
        if (main == null && !all.isEmpty()) main = all.get(0);
        if ("main".equals(key)) return main;
        try {
            String[] n = key.split(",");
            Rectangle r = new Rectangle(Integer.parseInt(n[0].trim()), Integer.parseInt(n[1].trim()), Integer.parseInt(n[2].trim()), Integer.parseInt(n[3].trim()));
            One best = null; double most = 0.5;
            for (One o : all) {
                if (o.main) continue;
                if (o.whole.getLocation().equals(r.getLocation())) return o;
                Rectangle i = o.whole.intersection(r); double v = i.isEmpty() ? 0 : (double) i.width * i.height / Math.min((double) r.width * r.height, (double) o.whole.width * o.whole.height);
                if (v > most) { most = v; best = o; }
            }
            if (best != null) return best;
        } catch (RuntimeException e) { }
        return main;
    }

    /** The screen they were told to stay on, or null: any. */
    /** The whole screen this point is on, or null. */
    static Rectangle of(java.awt.Point p) { for (One o : all()) { Rectangle r = o.whole; if (p.x >= r.x && p.x < r.x + r.width && p.y >= r.y && p.y <= r.y + r.height) return r; } return null; }
    static One home() {
        long now = System.currentTimeMillis();
        String key = Cfg.get("StayOn");
        if (key == null || key.isEmpty()) key = "any";
        if (!key.equals(asked) || now - looked > 1500 || now < looked) {
            looked = now; asked = key;
            home = "any".equals(key) ? null : find(key, all());
        }
        return home;
    }
    /** Read by the engine all the time. */
    public static boolean fixed() { return home() != null; }
    /** The middle of it, or null. */
    public static Point middle() { One o = home(); return o == null ? null : new Point((int) o.work.getCenterX(), (int) o.work.getCenterY()); }

    /** The place without the taskbar that is theirs. */
    static Rectangle work(Rectangle real) { One o = home(); return o == null ? real : o.work; }
    static Rectangle whole() { One o = home(); return o == null ? null : o.whole; }

    /** A window that is mostly on another screen is none of their business. */
    public static boolean elsewhere(Area window) {
        One o = home();
        if (o == null || !window.isVisible()) return false;
        int x = (window.getLeft() + window.getRight()) / 2;
        return x < o.whole.x || x > o.whole.x + o.whole.width || window.getTop() < o.whole.y || window.getTop() > o.whole.y + o.whole.height;
    }

    /** Who has got off that screen (carried or thrown there, or the setting was changed) comes back. {@code floor}: where they stand. */
    static void gather(Area floor) {
        if (home() == null) return;
        for (Mascot m : Brain.mascots()) {
            Point p = m.getAnchor();
            if (p == null || p.y < -3000 || m.isDragging() || mira.engine.Extras.isBusy(m)) continue;          // -4000: only just made, it is not there yet
            boolean side = p.x < floor.getLeft() - 8 || p.x > floor.getRight() + 8, deep = p.y > floor.getBottom() + 80;
            if (!side && !deep) continue;
            if (!deep && m.getEnvironment().getActiveIE().getTopBorder().isOn(p)) continue;                                     // on a window that reaches over the edge
            int in = 60 + Brain.rnd.nextInt(Math.max(1, Math.min(420, floor.getWidth() / 2 - 60)));                             // not all of them at the same place
            int x = Math.max(floor.getLeft() + in, Math.min(floor.getRight() - in, p.x)), y = Math.max(floor.getTop() + 130, Math.min(floor.getBottom() - 200, p.y));
            m.setAnchor(new Point(x, y));
            try { m.setBehavior(Main.getInstance().getConfiguration(m.getImageSet()).buildBehavior("Fall")); } catch (Throwable t) { log.log(Level.FINE, "come back", t); }
        }
    }

    /** For the settings: {what is shown, what is kept}. */
    static String[][] choices() {
        List<String> shown = new ArrayList<String>(), kept = new ArrayList<String>();
        List<One> all = all();
        shown.add("Any screen"); kept.add("any");
        shown.add("Main screen"); kept.add("main");
        Rectangle m = all.isEmpty() ? new Rectangle() : all.get(0).whole;
        int n = 2;
        for (One o : all) if (!o.main) {
            Rectangle r = o.whole;
            String side = r.x >= m.x + m.width ? "right" : r.x + r.width <= m.x ? "left" : r.y + r.height <= m.y ? "above" : r.y >= m.y + m.height ? "below" : "";
            shown.add("Screen" + " " + n++ + " (" + (side.isEmpty() ? "" : side + ", ") + r.width + " x " + r.height + ")"); kept.add(o.key());
        }
        String now = Cfg.get("StayOn");
        if (!kept.contains(now) && now != null && !now.isEmpty()) {
            One o = find(now, all);
            if (o != null && !o.main) kept.set(kept.indexOf(o.key()), now);                 // the same one, a little different now
            else { shown.add("Another screen (not connected)"); kept.add(now); }
        }
        return new String[][]{shown.toArray(new String[0]), kept.toArray(new String[0])};
    }

    /** Her size on a new PC: as large on a big screen as on a small one. More than 2.5 would no longer be sharp. */
    static String fits() { try { Rectangle b = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration().getBounds(); return fits(Math.min(b.width, b.height)); } catch (Throwable t) { return "1.5"; } }
    static String fits(int high) { return "" + Math.round(Math.max(1.2, Math.min(2.5, high * 1.5 / 1080)) * 10) / 10.0; }

    /** How much bigger than her pictures she is drawn. */
    public static double scaling() { try { return Double.parseDouble(mira.engine.Main.getInstance().getProperties().getProperty("Scaling", "1.0")); } catch (Exception e) { return 1; } }
}
