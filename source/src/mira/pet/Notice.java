package mira.pet;

import mira.engine.Mascot;
import java.awt.Point;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Something happens while she is busy with something else: fireworks, a new toy, a cookie. She looks up at it first; then it is what it means to her against what she does right now:
 * either she goes on with that (and thinks about it again a little later), or she drops it. One rule for everything, so any two things can meet.
 */
final class Notice {
    private Notice() {}
    /** How much it draws her, and how hard it is to stop with something: 0 to 1. NOT_NOW: nothing gets through to her. */
    static final double FIREWORKS = .62, TOY = .85, FOOD = .6, NOT_NOW = 9;
    /** For the tests: instead of chance (-1 to 1). */
    static volatile Double mockRoll = null;

    private static final class Thought { double roll; long at, until, glance; int again; }
    private static final Map<Mascot, Map<Object, Thought>> thoughts = new WeakHashMap<Mascot, Map<Object, Thought>>();
    private static final Map<String, double[]> known = new java.util.HashMap<String, double[]>();              // how often she has seen that lately, and when

    static double hold(Mascot m) {
        String b = Brain.behaviorName(m);
        if (b.isEmpty() || Brain.left(m) || m.isDragging() || Petting.isOn(m) || Brain.quiet() || Games.on() || Roles.of(m) != null || Hide.in(m) || Brain.contact(b) || mira.engine.Extras.isBusy(m) || Brain.protectedBehavior(b)) return NOT_NOW;
        if (b.equals("Play")) { Acts.Part p = Acts.of(m); return p == null ? 0 : p.holds(); }
        if (b.equals("Snack")) return .55; if (b.equals("Want")) return .8; if (b.equals("Dance")) return .4; if (b.equals("Doze")) return .35;
        return Brain.interruptible(m) ? 0 : .2;
    }

    /** Asked again and again as long as it is there. True: she comes, whatever she is doing. {@code id}: this very thing. */
    static boolean drops(Mascot m, String kind, Object id, double pull) {
        double hold = hold(m); if (hold == 0) return true; if (hold >= 1) return false;
        long now = System.currentTimeMillis(); Thought t;
        synchronized (thoughts) {
            Map<Object, Thought> l = thoughts.get(m); if (l == null) thoughts.put(m, l = new WeakHashMap<Object, Thought>());
            t = l.get(id);
            if (t == null) { l.put(id, t = new Thought()); t.roll = Brain.rnd.nextDouble() * 2 - 1; t.glance = now + 250 + Brain.rnd.nextInt(500); t.until = t.glance + 1300; }
        }
        if (t.glance > 0 && now >= t.glance) { t.glance = 0; Eyes.glance(m, 900 + Brain.rnd.nextInt(700)); Toys.tell("looks up at " + kind); }
        if (now < t.until) return false;
        Double k = mockRoll; double wish = interest(m, kind, pull) + (k == null ? t.roll : k) * .25 + .06 * t.again;
        if (wish > hold) { Toys.tell("drops it for " + kind); return true; }
        if (t.again++ == 0) Toys.tell("goes on in spite of " + kind);
        t.until = now + 3500 + Brain.rnd.nextInt(3500); if (Brain.rnd.nextInt(3) > 0) { t.glance = now + 1200 + Brain.rnd.nextInt(2000); t.until = Math.max(t.until, t.glance + 1000); }
        return false;
    }
    /** What it means to her now: less when she has just seen it, more when she is bored or in a good mood. */
    static double interest(Mascot m, String kind, double pull) {
        Brain.Life l = Brain.life(m); double seen; synchronized (known) { double[] k = known.get(kind); seen = k == null ? 0 : k[0] * Math.exp(-(System.currentTimeMillis() - k[1]) / 420000); }
        return pull * (1 - .5 * Math.min(1, seen / 5)) + .2 * l.boredom / 100 + (l.mood - 55) / 100 * .25;
    }
    /** She has had it. */
    static void had(String kind) { long now = System.currentTimeMillis(); synchronized (known) { double[] k = known.get(kind); if (k == null) known.put(kind, new double[]{1, now}); else { k[0] = k[0] * Math.exp(-(now - k[1]) / 420000) + 1; k[1] = now; } } }

    // ------------------------------------------------------------ fireworks

    /** Several times a second while there are some. */
    static void fireworks(Object show) {
        for (Mascot m : Brain.mascots()) {
            if (Acts.plays(m) && Acts.of(m) instanceof Watch || !drops(m, "fireworks", show, FIREWORKS)) continue;
            if (Math.abs(m.getAnchor().y - Cookie.floor(m)) > 3) {                                                  // on a window she watches from there; from a wall she comes down
                if (!Brain.onFloor(m)) Brain.letGo(m); else if (!Brain.behaviorName(m).startsWith("Sit")) Brain.act(m, "SitDown"); else Eyes.glance(m, 700);
                continue;
            }
            Acts.Part was = Acts.plays(m) ? Acts.of(m) : null;
            if (Acts.start(m, "Play", new Watch(m, was instanceof Playing ? ((Playing) was).t : null))) { Toys.tell("watches"); had("fireworks"); Mood.feel(m, "fireworks"); }
        }
    }

    /** She stands or sits there, follows the rockets, and is happy about the big ones. */
    static final class Watch extends Mover {
        static final int LOOKS = 0, JUMPS = 1, ARMS = 2, CLAPS = 3, LOVES = 4;
        final Toys.Toy back; boolean sits; int does = LOOKS, seen = Fireworks.bursts; long rest;
        Watch(Mascot m, Toys.Toy back) { this.back = back; sits = Brain.life(m).mood < 42 || Brain.rnd.nextInt(3) == 0; }
        @Override double holds() { return up() ? NOT_NOW : .92; }
        @Override boolean act(Mascot m) {
            if (up()) { eyes = false; hopLook(true); return true; }
            int f = steps(); vx = 0; Point p = Fireworks.spot;
            if (does == LOVES) { eyes = false; show(Acts.HEART, Math.min(53, f)); return f < 54 || ends(m); }
            if (does == CLAPS) { eyes = false; show(Acts.CHEER, Math.min(47, f)); if (f >= 48) look(); return true; }
            if (!Fireworks.on()) { if (now - rest < 500) { show(sits ? Acts.LOOK_UP : Acts.STAND); eyes = !sits; return true; } does = LOVES; next(); return true; }
            if (p != null && does == LOOKS && Math.abs(p.x - x) > 60 * s) m.setLookRight(p.x > x);
            rest = now; boolean burst = Fireworks.bursts != seen; seen = Fireworks.bursts;
            if (does == ARMS) { eyes = true; show(Acts.RAISE, Math.min(5, f)); if (f > 22) look(); return true; }
            if (does == JUMPS) { if (f > 30) look(); else if (f % 15 == 0) { hop(20); hopLook(true); return true; } }
            if (burst && !sits && does == LOOKS && f > 14 && Brain.rnd.nextInt(100) < 45) { does = new int[]{JUMPS, ARMS, ARMS, CLAPS}[Brain.rnd.nextInt(4)]; next(); }
            show(sits ? Acts.LOOK_UP : Acts.STAND); eyes = !sits; return true;
        }
        private void look() { does = LOOKS; next(); }
        private boolean ends(Mascot m) { again(); return false; }
        /** What she had before: she goes back to it. */
        private void again() { if (back != null) synchronized (Toys.all) { long t = System.currentTimeMillis(); if (Toys.all.contains(back) && !back.leaves) { back.enough = 0; back.touched = Math.max(back.touched, t - 20000); } } }
        @Override void dropped(Mascot m) { again(); }
    }
}
