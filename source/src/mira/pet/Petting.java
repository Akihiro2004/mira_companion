package mira.pet;

import mira.engine.Main;
import mira.engine.Mascot;
import mira.engine.Extras;
import mira.engine.config.Configuration;
import mira.engine.image.ImagePair;
import mira.engine.image.ImagePairs;
import mira.engine.image.MascotImage;
import java.awt.Point;
import java.awt.Rectangle;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * A hand on the head. The engine itself knows only a small spot on top of the head, in the plain standing, walking, sitting and lying poses,
 * and picks the mascot up when anything else is pressed. Here the whole head counts, in every picture (heads.tsv);
 * only pulling the pointer away from the mascot picks it up. The body works as always.
 */
public final class Petting {
    private static final Logger log = Logger.getLogger(Petting.class.getName());
    /**
     * It is picked up when the pointer is LEAVE outside its picture for AWAY_STEPS steps of the engine (40 ms each) in a row, or PULL for two.
     * Stroking goes past its sides too, but comes back. Steps, not time: when the computer hangs for a moment, nobody has pulled.
     * But the two are not one right after the other, as they are when the engine makes up for a late one: PULL_MS apart.
     */
    static final int LEAVE = 28, PULL = 80, AWAY_STEPS = 9, PULL_MS = 60;
    /** It enjoys it a little longer than the last stroke, and so waits for the next one. */
    static final int LINGER_MS = 900;
    /** The turtle is much smaller than its picture: it is picked up when the pointer has left its shell by so much, sooner than the big ones. */

    private static final class Head { Rectangle at, body; char pose; }
    private static final class Hand { final java.util.ArrayDeque<double[]> way = new java.util.ArrayDeque<double[]>(); int turns; double side, flick; boolean down = true; Point from; Rectangle place, shell; long until, since, caught; int away, far, lost; String blush; double at, push, speed, lean, press, turn; Point last; int still, step; }

    private static Map<String, Head> heads = null;                                          // "Mira/shime1" -> where the head is
    private static final Map<MascotImage, String> names = new WeakHashMap<MascotImage, String>();
    private static final Map<Mascot, Hand> hands = Collections.synchronizedMap(new WeakHashMap<Mascot, Hand>());

    /** Test hook: whether a mouse button is really down. */
    public static volatile Boolean mockButton = null;

    private Petting() {}

    /** The button is down on its head. */
    public static boolean isDown(Mascot m) { Hand h = hands.get(m); return h != null && h.down; }

    /** It is being petted, or was until a moment ago. */
    public static boolean isOn(Mascot m) { Hand h = hands.get(m); return h != null && (h.down || System.currentTimeMillis() <= h.until); }

    /** hold() must be asked about it. */
    public static boolean touched(Mascot m) { return hands.containsKey(m); }

    // ------------------------------------------------------------ where the head is

    private static synchronized Map<String, Head> heads() {
        if (heads != null) return heads;
        Map<String, Head> all = new HashMap<String, Head>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Petting.class.getResourceAsStream("/heads.tsv"), StandardCharsets.UTF_8))) {
            for (String l; (l = r.readLine()) != null; ) {
                String[] p = l.split("\t");
                if (l.startsWith("#") || p.length < 4) continue;
                String[] n = p[2].split(",");
                Head h = new Head();
                h.at = new Rectangle(Integer.parseInt(n[0]), Integer.parseInt(n[1]), Integer.parseInt(n[2]) - Integer.parseInt(n[0]), Integer.parseInt(n[3]) - Integer.parseInt(n[1]));
                h.pose = p[3].charAt(0);
                if (p.length > 4) { n = p[4].split(","); h.body = new Rectangle(Integer.parseInt(n[0]), Integer.parseInt(n[1]), Integer.parseInt(n[2]) - Integer.parseInt(n[0]), Integer.parseInt(n[3]) - Integer.parseInt(n[1])); }
                for (String s : p[1].split(" ")) all.put(p[0] + "/" + s, h);
            }
        } catch (Throwable t) { log.log(Level.WARNING, "heads", t); }
        return heads = all;
    }

    /** "Mira/shime1" for the picture it shows now. */
    private static String picture(Mascot m) { return name(m.getImage()); }
    static String name(MascotImage i) {
        if (i == null) return "";
        synchronized (names) {
            String n = names.get(i);
            if (n != null) return n;
            try {
                Field f = ImagePairs.class.getDeclaredField("imagePairs");
                f.setAccessible(true);
                for (Map.Entry<?, ?> e : ((Map<?, ?>) f.get(null)).entrySet()) {
                    String k = (String) e.getKey();                                         // "/Mira/shime1.png", with a second name behind it when there is an own picture for the other side
                    int end = k.toLowerCase(java.util.Locale.ROOT).indexOf(".png");
                    if (end < 1) continue;
                    ImagePair p = (ImagePair) e.getValue();
                    for (boolean right : new boolean[]{false, true}) { MascotImage one = p.loaded(right); if (one != null) names.put(one, k.substring(1, end)); }      // the one looked for is in memory: she shows it
                }
            } catch (Throwable t) { log.log(Level.WARNING, "pictures", t); }
            n = names.get(i);
            if (n == null) names.put(i, n = "");
            return n;
        }
    }

    /** The head in the picture as it is drawn now, or null (in the air, in a cloud, an unknown character). */
    private static Rectangle area(Mascot m, Head h) { return h == null ? null : place(m, h.at); }
    private static Rectangle place(Mascot m, Rectangle at) {
        MascotImage i = m.getImage();
        if (at == null || i == null) return null;
        double s = 1;
        try { s = Double.parseDouble(Main.getInstance().getProperties().getProperty("Scaling", "1.0")); } catch (Exception e) { }
        Rectangle r = new Rectangle((int) (at.x * s), (int) (at.y * s), (int) (at.width * s), (int) (at.height * s)).intersection(new Rectangle(i.getSize()));
        if (m.isLookRight()) r.x = i.getSize().width - r.x - r.width;                       // the same picture, mirrored
        return r;
    }

    private static Head head(Mascot m) { return heads().get(picture(m)); }

    /** For the shape of the pointer: a hand over the head. p: in the picture. */
    public static boolean onHead(Mascot m, Point p) {
        try { Rectangle r = area(m, head(m)); return r != null && r.contains(p); } catch (Throwable t) { return false; }
    }


    // ------------------------------------------------------------ the hand

    /** The left button went down at p (in the picture). True when that was the head: nothing is picked up. Called with the engine's lock. */
    public static boolean press(Mascot m, Point p) {
        try {
            Hand old = hands.remove(m);
            Head h = head(m);
            Rectangle r = area(m, h);
            if (r == null) return false;
            if (old != null && System.currentTimeMillis() <= old.until) r.grow(12, 12);     // the next stroke need not be that exact
            if (!r.contains(p)) return false;
            String b = Brain.behaviorName(m), blush = null;
            if (!Brain.contact(b) && !Extras.isBusy(m) && h.pose != 'K') {
                boolean floor = Brain.onFloor(m), ie = b.contains("IE");
                if (h.pose == 'W' && m.getEnvironment().getWall().isOn(m.getAnchor())) blush = ie ? "HoldOntoIEWall" : "HoldOntoWall";
                else if (h.pose == 'C' && m.getEnvironment().getCeiling().isOn(m.getAnchor())) blush = ie ? null : "HoldOntoCeiling";
                else if (!floor) return false;                                              // in the air: caught
                else blush = h.pose == 'T' ? "SitDownBlush" : h.pose == 'L' ? "SprawlBlush" : h.pose == 'H' ? "HurledSprawlBlush" : "StandBlush";
            }
            Configuration c = Main.getInstance().getConfiguration(m.getImageSet());
            if (blush != null && !c.getBehaviorNames().contains(blush)) blush = null;
            if (blush != null && !blush.equals(b)) m.setBehavior(c.buildBehavior(blush));
            Hand now = new Hand();
            now.from = Brain.cursorNow();
            now.place = m.getBounds();
            now.blush = blush;
            now.until = System.currentTimeMillis() + LINGER_MS;
            hands.put(m, now);
            Hearts.start();
            return true;
        } catch (Throwable t) { log.log(Level.WARNING, "petting", t); return false; }
    }

    /** The left button went up. */
    public static void release(Mascot m) {
        Hand h = hands.get(m);
        if (h != null && h.down) {
            h.down = false; h.until = System.currentTimeMillis() + LINGER_MS;
        }
    }

    /**
     * Every step of the engine (25 per second), with its lock. {@code finished}: what it does now is over; {@code draggable}: it may be picked up now
     * (not while changing its shape). True: the engine must not choose the next thing yet.
     */
    public static boolean hold(Mascot m, boolean finished, boolean draggable) {
        Hand h = hands.get(m);
        if (h == null) return false;
        try {
            long now = System.currentTimeMillis();
            if (h.blush != null && !h.blush.equals(Brain.behaviorName(m))) {                // something else has begun (a menu, a hug): the hand only stays
                h.blush = null;
                if (!h.down) { hands.remove(m); return false; }
            }
            if (h.down) {
                h.until = now + LINGER_MS;
                if (mockButton != null ? mockButton : Menus.mockDown != null || Menus.anyButtonDown()) h.lost = 0;
                else if (++h.lost > 5) h.down = false;                                      // Windows did not tell that the button went up
                if (draggable && h.lost == 0 && (pulled(m, h))) {
                    hands.remove(m);
                    Configuration c = Main.getInstance().getConfiguration(m.getImageSet());
                    m.setBehavior(c.buildBehavior(c.getSchema().getString("Dragged")));
                    m.setDragging(true);
                    return true;
                }
            } else if (now > h.until) { hands.remove(m); return false; }
            if (h.blush == null || !finished || h.blush.startsWith("HoldOnto")) return false;
            if (!Brain.onFloor(m)) { hands.remove(m); return false; }
            if (picture(m).contains("pat") || picture(m).endsWith("hurt2") || Frames.petted(m, h.blush)) return true;    // it goes on like this
            if (!h.down) { hands.remove(m); return false; }
            m.setBehavior(Main.getInstance().getConfiguration(m.getImageSet()).buildBehavior(h.blush));
            return true;
        } catch (Throwable t) { hands.remove(m); log.log(Level.WARNING, "petting", t); return false; }
    }

    // ------------------------------------------------------------ what the head does

    /**
     * Every step while it is stroked: which picture (3 * lean + press; the leans 0..8 from left to right, 4: straight; press 0..2).
     * The head follows the hand a little late, gives way when the hand moves, and pushes against it by itself when it does not.
     */
    public static int lean(Mascot m) {
        Hand h = hands.get(m);
        if (h == null) return 12;
        try {
            Rectangle r = area(m, head(m));
            Point c = Brain.cursorNow();
            h.step++;
            double to = 0, down = 0;
            if (h.down && r != null && c != null) {
                double v = h.last == null ? 0 : h.last.distance(c);
                h.last = c;
                h.speed += (Math.min(1, v / 14) - h.speed) * 0.25;
                h.still = v < 1.5 ? h.still + 1 : 0;
                to = Math.max(-1, Math.min(1, (c.x - m.getBounds().x - r.getCenterX()) / Math.max(20, r.width * 0.3)));
                if (h.still > 12) to = to * 0.45 + 0.55 * Math.sin((h.step + h.from.x % 7) * 0.21);          // the hand rests: it nuzzles
                down = h.still > 12 ? 0.75 + 0.75 * Math.sin(h.step * 0.42) : 0.6 + 1.4 * h.speed;
            } else h.speed *= 0.85;
            h.push += (to - h.lean) * 0.30 - h.push * 0.45;                                 // a soft spring
            h.lean += h.push;
            h.press += (down - h.press) * 0.35;
            int l = (int) Math.round(Math.max(-1, Math.min(1, h.lean)) * 4), p = (int) Math.round(Math.max(0, Math.min(2, h.press)));
            return 3 * (4 + (m.isLookRight() ? -l : l)) + p;
        } catch (Throwable t) { log.log(Level.FINE, "lean", t); return 12; }
    }

    /** Who has a hand on the head just now. */
    static java.util.List<Mascot> stroked() { java.util.List<Mascot> l = new java.util.ArrayList<Mascot>(); synchronized (hands) { for (Map.Entry<Mascot, Hand> e : hands.entrySet()) if (e.getValue().down) l.add(e.getKey()); } return l; }
    /** How much it is stroked, 0..1; -1: no hand. */
    static double strokes(Mascot m) { Hand h = hands.get(m); return h == null || !h.down ? -1 : h.speed; }
    /** The middle of the upper edge of the head on the screen. */
    static Point top(Mascot m) {
        try { Rectangle r = area(m, head(m)), b = m.getBounds(); return r == null ? null : new Point(b.x + (int) r.getCenterX(), b.y + Math.max(r.y, b.height / 8)); } catch (Throwable t) { return null; }
    }

    /** The pointer itself went away from the mascot (not: the mascot moved on below it, or somebody took it away for a hug). */
    private static boolean pulled(Mascot m, Hand h) {
        Point c = Brain.cursorNow();
        if (c == null || h.from == null) return false;
        Rectangle now0 = m.getBounds(), then = h.place;
        double off = Math.min(h.from.distance(c), Math.min(outside(now0, c), outside(then, c)));
        h.away = off > LEAVE ? h.away + 1 : 0;
        h.far = off > PULL ? h.far + 1 : 0;
        long now = System.nanoTime() / 1000000;
        if (h.far == 1) h.since = now;
        return h.away >= AWAY_STEPS || h.far >= 2 && now - h.since >= PULL_MS;
    }

    private static double outside(Rectangle r, Point p) {
        return Math.hypot(Math.max(0, Math.max(r.x - p.x, p.x - r.x - r.width)), Math.max(0, Math.max(r.y - p.y, p.y - r.y - r.height)));
    }
}
