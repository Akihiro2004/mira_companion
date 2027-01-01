package mira.engine;

import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * activity level, click-through,
 * remembered positions and a --choose start-up flag. Ported in spirit from the
 * web-mascot "activity level" presets (CommentOut64/web-mascot, GPL-3.0).
 */
public final class Extras {
    private static final Logger log = Logger.getLogger(Extras.class.getName());
    private static volatile boolean clickThroughCache = false;
    private static volatile String levelCache = "normal";
    private static volatile boolean collisionCache = true;
    private static final Map<String, Deque<Point>> startupAnchors = new HashMap<String, Deque<Point>>();
    private static volatile boolean startupPhase = true;

    private static final Set<String> IDLE = new HashSet<String>(Arrays.asList(
        "SitDown", "SitWhileDanglingLegs", "LieDown", "SitAndFaceMouse", "StandUp",
        "WalkLeftAlongFloorAndSit", "WalkRightAlongFloorAndSit", "WalkLeftAndSit", "WalkRightAndSit",
        "WalkLeftAlongIEAndSit", "WalkRightAlongIEAndSit", "SitOnTheLeftEdgeOfIE", "SitOnTheRightEdgeOfIE",
        "HoldOntoWall", "HoldOntoCeiling", "HoldOntoIEWall"));
    private static final Set<String> SIT_FAMILY = new HashSet<String>(Arrays.asList(
        "SitDown", "SitWhileDanglingLegs", "LieDown", "SitAndFaceMouse",
        "WalkLeftAlongFloorAndSit", "WalkRightAlongFloorAndSit", "WalkLeftAndSit", "WalkRightAndSit",
        "WalkLeftAlongIEAndSit", "WalkRightAlongIEAndSit"));

    private Extras() {}

    private static java.util.Properties props() { return Main.getInstance().getProperties(); }

    public static void reload() {
        String l = props().getProperty("ActivityLevel", "normal").trim().toLowerCase();
        if (!l.equals("calm") && !l.equals("active")) l = "normal";
        levelCache = l;
        clickThroughCache = Boolean.parseBoolean(props().getProperty("ClickThrough", "false"));
        collisionCache = Boolean.parseBoolean(props().getProperty("ThrowCollision", "true"));
        try { scalingCache = Double.parseDouble(props().getProperty("Scaling", "1.0")); } catch (Exception e) { scalingCache = 1.0; }
    }

    private static volatile double scalingCache = 1.0;
    public static double scaling() { return scalingCache; }
    /** Stands in for a window the mascots should ignore. */
    public static final mira.engine.environment.Area NO_WINDOW = new mira.engine.environment.Area();
    static { NO_WINDOW.setVisible(false); }

    /** True when a mascot on this window's upper edge would be (mostly) above the screen, where nobody can see it. */
    public static boolean topOutOfSight(mira.engine.environment.Area window, java.util.Collection<mira.engine.environment.Area> screens) {
        if (window == null || !window.isVisible()) return false;
        int need = (int) Math.round(90 * scalingCache);         // a mascot is about 120 px tall
        for (mira.engine.environment.Area s : screens) {
            boolean across = window.getLeft() < s.getRight() && window.getRight() > s.getLeft();
            if (across && s.getTop() + need <= window.getTop() && window.getTop() <= s.getBottom()) return false;
        }
        return true;
    }

    public static String level() { return levelCache; }
    /** For the moment in which she clicks something herself. */
    public static volatile boolean passing = false;
    public static boolean isClickThrough() { return clickThroughCache || passing; }

    public static double weight(String name, int frequency, String previousName) {
        if (frequency <= 0 || name == null) return Math.max(0, frequency);
        double w = name.equals("SitAndFaceMouse") ? 8 : frequency;
        String l = levelCache;
        boolean idle = IDLE.contains(name) || name.endsWith("Blush");
        if (idle) {
            if (l.equals("calm")) w *= 1.6; else if (l.equals("active")) w *= 0.5;
        }
        if (previousName != null) {
            double repeat = l.equals("calm") ? 0.6 : (l.equals("active") ? 0.35 : 0.4);
            if (name.equals(previousName)) w *= repeat;
            else if (SIT_FAMILY.contains(previousName) && SIT_FAMILY.contains(name)) w *= (1 + repeat) / 2.0;
        }
        return w;
    }

    /** Scales Stay durations (idle hold time) by activity level. */
    public static int scaleStay(int duration) {
        if (duration <= 0 || duration == Integer.MAX_VALUE) return duration;
        String l = levelCache;
        double f = l.equals("calm") ? 1.5 : (l.equals("active") ? 0.5 : 1.0);
        return Math.max(1, (int) Math.round(duration * f));
    }

    /** Called by the settings window after it saved engine keys (no "Mira." prefix). */
    public static void engineSettingsChanged(boolean imagesChanged) {
        reload();
        try { mira.engine.sound.Sounds.setMuted(!Boolean.parseBoolean(props().getProperty("Sounds", "true"))); } catch (Throwable t) { }
        if (!Boolean.parseBoolean(props().getProperty("RememberPositions", "true"))) { props().remove("SavedPositions"); mira.pet.Cfg.store(); }
        if (imagesChanged) Main.getInstance().reloadMascots();
    }

    // ---------- remembered positions ----------

    @SuppressWarnings("unchecked")
    private static List<Mascot> snapshot(Manager manager) {
        try {
            Field f = Manager.class.getDeclaredField("mascots");
            f.setAccessible(true);
            List<Mascot> list = (List<Mascot>) f.get(manager);
            return mira.pet.Brain.copy(list);
        } catch (Exception e) {
            log.log(Level.WARNING, "Cannot read mascot list", e);
            return new ArrayList<Mascot>();
        }
    }

    private static boolean onSomeScreen(Point p) {
        try {
            for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
                Rectangle r = d.getDefaultConfiguration().getBounds();
                r = new Rectangle(r.x, r.y, r.width, r.height + 2);
                if (r.contains(p)) return true;
            }
        } catch (Exception e) { }
        return false;
    }

    public static void loadStartupAnchors() {
        startupAnchors.clear();
        if (!Boolean.parseBoolean(props().getProperty("RememberPositions", "true"))) return;
        String saved = props().getProperty("SavedPositions", "");
        for (String entry : saved.split("\\|")) {
            int at = entry.lastIndexOf('@');
            if (at <= 0) continue;
            try {
                String set = entry.substring(0, at);
                String[] xy = entry.substring(at + 1).split(",");
                Point p = new Point(Integer.parseInt(xy[0].trim()), Integer.parseInt(xy[1].trim()));
                if (!onSomeScreen(p)) continue;
                Deque<Point> q = startupAnchors.get(set);
                if (q == null) { q = new ArrayDeque<Point>(); startupAnchors.put(set, q); }
                q.add(p);
            } catch (Exception e) { }
        }
    }

    /** Returns a remembered anchor for a mascot created during start-up, or null. */
    public static Point takeStartupAnchor(String imageSet) {
        if (!startupPhase) return null;
        Deque<Point> q = startupAnchors.get(imageSet);
        return q == null ? null : q.poll();
    }

    public static void startupFinished(final Manager manager) {
        startupPhase = false;
        startupAnchors.clear();
        Thread t = new Thread(() -> {
            while (true) {
                try { Thread.sleep(20000); } catch (InterruptedException e) { return; }
                savePositions(manager);
            }
        }, "Extras-positions");
        t.setDaemon(true);
        t.start();
    }

    private static final Object SAVE_LOCK = new Object();
    private static final Object COLLISION_LOCK = new Object();

    public static void savePositions(Manager manager) {
      synchronized (SAVE_LOCK) {
        try {
            if (manager == null || !Boolean.parseBoolean(props().getProperty("RememberPositions", "true"))) return;
            List<Mascot> list = snapshot(manager);
            if (list.isEmpty()) return;
            StringBuilder sb = new StringBuilder();
            for (Mascot m : list) {
                Point a = m.getAnchor();
                if (a == null || !onSomeScreen(a)) continue;
                if (sb.length() > 0) sb.append('|');
                sb.append(m.getImageSet()).append('@').append(a.x).append(',').append(a.y);
            }
            if (sb.length() == 0) return;
            String value = sb.toString();
            if (value.equals(props().getProperty("SavedPositions"))) return;
            props().setProperty("SavedPositions", value);
            mira.pet.Cfg.store();
        } catch (Exception e) {
            log.log(Level.WARNING, "Failed to save positions", e);
        }
      }
    }

    // ---------- throw collision ----------
    private static final Map<Mascot, Integer> throwGen = new java.util.WeakHashMap<Mascot, Integer>();
    private static final Map<Mascot, double[]> pendingVelocity = new java.util.WeakHashMap<Mascot, double[]>();

    public static void markUserThrow(Mascot m) {
        synchronized (COLLISION_LOCK) { if (collisionCache) throwGen.put(m, 0); }
        mira.pet.Brain.onRelease(m);
    }

    public static int takeThrowGeneration(Mascot m) {
      synchronized (COLLISION_LOCK) {
        Integer g = throwGen.remove(m);
        return g == null ? -1 : g;
      }
    }

    public static double[] takePendingVelocity(Mascot m) {
      synchronized (COLLISION_LOCK) {
        double[] v = pendingVelocity.remove(m);
        if (v == null) return null;
        if (System.currentTimeMillis() - (long) v[2] > 500) return null;
        return v;
      }
    }

    /** Its next fall begins with this speed. */
    public static void flies(Mascot m, double vx, double vy) { synchronized (COLLISION_LOCK) { pendingVelocity.put(m, new double[]{vx, vy, System.currentTimeMillis()}); } }
    /** Startled: a little hop into the air. */
    public static boolean hop(Mascot m, double vx, double vy) {
        try {
            mira.engine.config.Configuration c = Main.getInstance().getConfiguration(m.getImageSet());
            flies(m, vx, vy);
            m.setCursorPosition(null);
            m.setBehavior(c.buildBehavior(c.getSchema().getString("Thrown")));
            return true;
        } catch (Throwable t) { log.log(Level.FINE, "hop", t); return false; }
        finally { synchronized (COLLISION_LOCK) { pendingVelocity.remove(m); } }
    }

    // ---------- what she can do now ----------
    private static final Map<Mascot, Long> busyUntil = new java.util.WeakHashMap<Mascot, Long>();

    public static void markBusy(Mascot m, long ms) {
        synchronized (busyUntil) { busyUntil.put(m, System.currentTimeMillis() + ms); }
    }

    public static boolean isBusy(Mascot m) {
        synchronized (busyUntil) {
            Long t = busyUntil.get(m);
            return t != null && t > System.currentTimeMillis();
        }
    }

    /** Behavior weight with partner awareness. */
    public static double weight(String name, int frequency, String previousName, Mascot m) {
        double w = weight(name, frequency, previousName);
        if (w <= 0 || m == null || name == null) return w;
        return w * mira.pet.Brain.weightFactor(name, m);
    }

    private static String conditionReason(String name, String c) {
        if (name.contains("ThrowIE")) return "Needs an open window above her on the " + (name.endsWith("Left") ? "right" : "left");
        if (name.equals("JumpFromBottomOfIE")) return "She has to stand at the bottom of the screen, right below a window";
        if (c.contains("floor.isOn")) return "She has to stand on the floor or on a window";
        if (c.contains("bottomBorder")) return "She has to stand at the bottom of the screen";
        if (c.contains("rightBorder") || c.contains("leftBorder") || c.contains("wall")) return "She has to climb the side of the screen first";
        if (c.contains("topBorder") || c.contains("ceiling")) return "She has to climb up to the top first";
        if (c.contains("activeIE")) return "Needs a window in the right place";
        return "Not possible from here";
    }

    /** Reason a menu entry cannot work right now, or null. Fails open (null) on any error. */
    public static String menuBlockReason(Mascot m, mira.engine.config.Configuration conf, String name) {
        try {
            String fc = conf.failedCondition(name, m);
            if (fc != null) return conditionReason(name, fc);
            if (name.contains("ThrowIE") && !Boolean.parseBoolean(props().getProperty("Throwing", "true"))) return "Throwing windows is off in the settings";
        } catch (Throwable t) {
            return null;
        }
        return null;
    }

}
