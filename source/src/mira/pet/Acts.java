package mira.pet;

import mira.engine.Mascot;
import java.awt.Point;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Whatever moves her step by step instead of a list of actions: focus mode (behaviour "Quiet"), toys and games (behaviour "Play"). The pictures: action/Act.java. */
public final class Acts {
    private Acts() {}
    private static final Logger log = Logger.getLogger(Acts.class.getName());
    /** The clips, in the order in which they stand in actions.xml ("Clips"), and how many steps one round takes. */
    static final int STAND = 0, WALK = 1, RUN = 2, DASH = 3, SIT = 4, LOOK_UP = 5, LIE = 6, ASLEEP = 7, PICK = 8, HOLD = 9, CARRY = 10, RAISE = 11, HOP = 12, SWING = 13, PALM = 14, SHUT = 15, CHEER = 16, TEASE = 17, TRIP = 18, HUG = 19, HEART = 20, WINK = 21, FALL = 22, PULL = 23, BITE = 24, CHEW = 25, SWAY_IN = 26, SWAY = 27, BOP_IN = 28, BOP = 29, SPIN = 30, YAWN = 31;
    /** How far one step of these clips carries her when the feet do not slide. */
    static final double WALKS = 2, RUNS = 6, DASHES = 8;
    static final int WALK_N = 28, RUN_N = 20, DASH_N = 16;

    public abstract static class Part {
        /** What she shows; frame -1: the clip runs by itself. */
        public int clip = STAND, frame = -1;
        /** She looks up at something while she does it. */
        volatile boolean eyes;
        private double feet = 0;
        /** Every 40 ms, with the lock of the engine. False: she is done. */
        abstract boolean step(Mascot m, long now);
        /** How hard it is to stop with it (Notice). */
        double holds() { return Notice.NOT_NOW; }
        /** What may be drawn of her; null: all. Asked for every picture. */
        Hide.View view(long now) { return null; }
        /** It ended before it was done: she was picked up, or has something else to do. */
        void dropped(Mascot m) {}
        final void show(int c) { clip = c; frame = -1; }
        final void show(int c, int f) { clip = c; frame = f; }
        /** One step sideways with the feet in time: walks, runs or dashes, as fast as it has to be. */
        final void goes(Mascot m, double by) {
            double s = Screens.scaling(), v = Math.abs(by) / s; if (Math.abs(by) < .01) { show(STAND); return; }
            boolean walk = v < 3.4, run = v < 7; int n = walk ? WALK_N : run ? RUN_N : DASH_N;
            if (clip != (walk ? WALK : run ? RUN : DASH)) feet = 0;
            feet += v / (walk ? WALKS : run ? RUNS : DASHES); m.setLookRight(by > 0); show(walk ? WALK : run ? RUN : DASH, (int) feet % n);
        }
    }

    private static final Map<Mascot, Part> parts = Collections.synchronizedMap(new WeakHashMap<Mascot, Part>());
    static Part of(Mascot m) { return parts.get(m); }
    static boolean plays(Mascot m) { return Brain.behaviorName(m).equals("Play"); }

    /** She does this from now on. False: not now. */
    static boolean start(Mascot m, String behavior, Part p) {
        Part was = parts.put(m, p);
        if (Brain.behaviorName(m).equals(behavior) && was != null) { if (was != p) was.dropped(m); return true; }
        if (Brain.actNow(m, behavior)) { if (was != null && was != p) was.dropped(m); return true; }
        if (was != null) parts.put(m, was); else parts.remove(m);
        return false;
    }
    static void end(Mascot m, Part p) { synchronized (parts) { if (parts.get(m) == p) parts.remove(m); } }

    public static Part step(Mascot m) {
        Part p = parts.get(m); if (p == null) return null;
        try { if (p.step(m, System.currentTimeMillis())) return p; } catch (Throwable t) { log.log(Level.WARNING, "act", t); }
        end(m, p); return null;
    }
    /** Another behaviour has begun: what she did is over. Every second, and by whoever wants to know. */
    static void tick() {
        for (Mascot m : Brain.mascots()) { Part p = parts.get(m); String b = Brain.behaviorName(m); if (p != null && !b.equals("Play") && !b.equals("Quiet") && !b.isEmpty()) { end(m, p); p.dropped(m); } }
    }
    static Hide.View view(Mascot m) {
        if (parts.isEmpty()) return null; Part p = parts.get(m); if (p == null) return null;
        String b = Brain.behaviorName(m); return b.equals("Play") || b.equals("Quiet") ? p.view(System.currentTimeMillis()) : null;
    }
    static boolean eyes(Mascot m) { if (parts.isEmpty()) return false; Part p = parts.get(m); return p != null && p.eyes && plays(m); }
    static double ease(double t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }
    static Point at(Mascot m, double x, double y) { Point p = new Point((int) Math.round(x), (int) Math.round(y)); m.setAnchor(p); return p; }
}
