package mira.pet;

import mira.engine.Main;
import mira.engine.Mascot;
import mira.engine.action.ActionBase;
import mira.engine.animation.Animation;
import mira.engine.animation.Pose;
import mira.engine.config.Configuration;
import mira.engine.config.Entry;
import mira.engine.hotspot.Hotspot;
import mira.engine.script.Variable;
import java.awt.Point;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Which list of pictures a motion shows, decided anew at every step.
 * On top of a window she cannot sit as she does on the floor (the pictures end in a straight line there, which the taskbar hides): up there her legs hang down instead.
 */
public final class Frames {
    private static final Logger log = Logger.getLogger(Frames.class.getName());
    private Frames() {}


    // ------------------------------------------------------------ which list

    /** Motions whose pictures end in a straight cut at the floor, and what is shown instead high up. */
    private static final Map<String, String> HIGH = new HashMap<String, String>();
    static {
        for (String s : new String[]{"Sit", "SitAndLookUp", "SitAndLookAtMouse", "Sprawl", "HurledSprawlAction"}) HIGH.put(s, "sit");
        for (String s : new String[]{"SitBlush", "SprawlActionBlush", "HurledSprawlActionBlush"}) HIGH.put(s, "pat");
        for (String s : new String[]{"Bouncing", "DivideBounce", "HurledBounce"}) HIGH.put(s, "land");
        HIGH.put("Creep", "walk");
    }

    /** Is what it stands on not the floor? */
    static boolean high(Mascot m) {
        Point p = m.getAnchor();
        return p != null && p.y < m.getEnvironment().getWorkArea().getBottom() - 3;
    }

    /** She sits up there and is being petted: she just stays like this. */
    static boolean petted(Mascot m, String behavior) {
        return high(m) && (behavior.equals("SitDownBlush") || behavior.equals("SprawlBlush") || behavior.equals("HurledSprawlBlush"));
    }

    private static final Map<String, Boolean> walking = new ConcurrentHashMap<String, Boolean>();
    private static final Pattern WALK = Pattern.compile("/(walk|run|dash)_\\d"), CUT = Pattern.compile("[/_](18|shime18|19|shime19)[_.]");

    private static boolean walking(String name, List<Animation> own) {
        Pose first = own.get(0).getPoseAt(0);
        if (first == null) return false;
        String key = name + first.getImageName();
        Boolean b = walking.get(key);
        if (b == null) {
            b = false;
            for (Animation a : own) for (Pose p : poses(a)) if (WALK.matcher(p.getImageName()).find()) b = true;
            walking.put(key, b);
        }
        return b;
    }

    /** The list of pictures the motion {@code name} shows now ({@code own}: the ones it came with). null: its own. Called several times in every step. */
    public static String which(Mascot m, String name, List<Animation> own) {
        if (m == null || name == null || own.isEmpty()) return null;
        try {
            String h = HIGH.get(name);
            return h != null && high(m) ? h : null;
        } catch (Throwable t) { return null; }
    }

    /** Makes the list {@link #which} has named, or null when there is none for this character. */
    public static List<Animation> build(Mascot m, String which, String name) {
        try {
            Configuration c = Main.getInstance().getConfiguration(m.getImageSet()); String h = which;
            if (h.equals("sit")) return of(c, "SitAndDangleLegs");
            if (h.equals("walk")) return of(c, "Walk");
            if (h.equals("pat")) {
                List<Animation> own = of(c, "PatHigh");
                if (own != null) return own;
                List<Animation> l = of(c, "SitWithLegsDown");
                if (l == null) return null;
                Pose best = null;
                for (Animation a : l) for (Pose p : poses(a)) if (best == null || p.getImageName().endsWith("w.png")) best = p;
                return one(Collections.singletonList(lasting(best, 250)));
            }
            List<Animation> l = of(c, "Bouncing");                                          // only the end of it: she stands and pulls herself together
            if (l == null) return null;
            List<Pose> rest = new ArrayList<Pose>();
            int steps = 0;
            for (Pose p : poses(l.get(0))) { if (CUT.matcher(p.getImageName()).find()) { rest.clear(); steps = 0; } else { rest.add(p); steps += p.getDuration(); } }
            if (rest.isEmpty()) return null;
            if (steps < 10) rest.set(0, lasting(rest.get(0), rest.get(0).getDuration() + 10 - steps));
            return one(rest);
        } catch (Throwable t) { log.log(Level.WARNING, "pictures of " + name, t); return null; }
    }

    private static Pose lasting(Pose p, int steps) { return new Pose(p.getImageName(), null, 0, 0, steps, null); }
    private static List<Animation> one(List<Pose> l) throws Exception { return Collections.singletonList(new Animation(Variable.parse("true"), l.toArray(new Pose[0]), new Hotspot[0])); }

    static List<Pose> poses(Animation a) {
        List<Pose> l = new ArrayList<Pose>();
        for (int t = 0, n = a.getDuration(); t < n; ) { Pose p = a.getPoseAt(t); if (p == null || p.getDuration() <= 0) break; l.add(p); t += p.getDuration(); }
        return l;
    }

    private static List<Animation> of(Configuration c, String action) {
        try { List<Animation> l = ActionBase.ownAnimations(c.buildAction(action, new HashMap<String, String>())); return l == null || l.isEmpty() ? null : l; }
        catch (Exception e) { return null; }                                                // this character cannot do that
    }
}
