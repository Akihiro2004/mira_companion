package mira.pet;

import mira.engine.Mascot;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.List;

/** She moves by herself, step by step (40 ms each): runs with a run-up and a stop, hops, falls. Lengths in her units times s. */
abstract class Mover extends Acts.Part {
    static final double PULL = 2.3;                                       // how fast a hop comes down again, units a step a step
    double x, y, vx, vy, s, feet, floor; Rectangle a; boolean set, hopping; long now, since; int hopped, hops;

    /** What she does now. False: done. */
    abstract boolean act(Mascot m);

    @Override final boolean step(Mascot m, long time) {
        now = time; ticks++; Point p = m.getAnchor(); s = Toys.size(); a = Cookie.area(m); floor = a.y + a.height;
        if (!set || Math.abs(p.x - x) > 3 || Math.abs(p.y - y) > 3) { if (!set) since = now; x = p.x; y = p.y; set = true; }
        boolean more;
        synchronized (Toys.all) {
            if (y < floor - .5 || vy < 0) {
                vy += PULL * s; y += vy; x += vx; hopped++;
                if (y >= floor) { y = floor; vy = 0; hopping = false; vx *= .5; }
                if (!hopping) show(Acts.FALL); more = !hopping && y < floor || act(m);
            } else { y = floor; more = act(m); }
            x = Math.max(a.x + 34 * s, Math.min(a.x + a.width - 34 * s, x)); Acts.at(m, x, y);
        }
        return more;
    }
    boolean up() { return y < floor - .5 || vy < 0; }
    void hop(double high) { if (up()) return; vy = -Math.sqrt(2 * PULL * high) * s; hopping = true; hopped = 0; hops = (int) Math.ceil(2 * Math.sqrt(2 * high / PULL)); }
    /** Arms up on the way; happy: flaps with them. */
    void hopLook(boolean happy) { double p = Math.min(1, hopped / (double) Math.max(1, hops)); show(Acts.HOP, happy ? 10 + (int) (p * 4.9) : (int) (p * 9.9)); }
    /** Runs there, at most so many units a step; slows down before. True: she stands there. */
    boolean to(Mascot m, double tx, double most) { return to(m, tx, most, false); }
    boolean to(Mascot m, double tx, double most, boolean carries) {
        tx = Math.max(a.x + 34 * s, Math.min(a.x + a.width - 34 * s, tx)); double d = tx - x, up = (carries ? .5 : 1.5) * s;
        if (Math.abs(d) < 1.6 * s && Math.abs(vx) < 2.4 * s) { vx = 0; x = tx; feet = 0; show(carries ? Acts.HOLD : Acts.STAND); return true; }
        double want = Math.signum(d) * Math.min(most * s, Math.sqrt(2 * up * Math.abs(d)) * .92); vx += Math.max(-up * 1.35, Math.min(up * 1.35, want - vx)); if (Math.abs(vx) > Math.abs(d) && vx * d > 0) vx = d;
        x += vx; if (!carries) goes(m, vx); else { feet += Math.abs(vx) / s / Acts.WALKS; if (Math.abs(vx) > .3 * s) m.setLookRight(vx > 0); show(Acts.CARRY, (int) feet % Acts.WALK_N); }
        return false;
    }
    void face(Mascot m, double tx) { vx = 0; if (Math.abs(tx - x) > 6 * s) m.setLookRight(tx > x); }
    void next() { since = now; from = ticks; }
    /** Counted, not read from the clock: none of them may be left out. */
    int steps() { return ticks - from; }
    private int ticks, from;
    /** Where the mouse is, if it is on her screen. */
    Point mouse() { Point c = Brain.cursorNow(); return c != null && a.x <= c.x && c.x < a.x + a.width && a.y <= c.y && c.y < a.y + a.height + 90 * s ? c : null; }
}

/** What she does with a toy. */
abstract class Playing extends Mover {
    final Toys.Toy t; long until; int count; boolean comes, alone;
    int phase = 0; static final int FREE = 0, PICKS = 1, HAS = 2, THROWS = 3, PUTS = 4, FELL = 5, CHEERS = 6;
    Playing(Toys.Toy t, long now) { this.t = t; alone = !fresh(t, now); until = now + 22000 + Brain.rnd.nextInt(12000); }

    static final long KEEN = 40000;
    static boolean fresh(Toys.Toy t, long now) { return now - t.touched < KEEN; }
    @Override double holds() { return up() ? Notice.NOT_NOW : user() ? .55 : .3; }
    boolean user() { return now - t.touched < 15000; }
    /** The user has just left it alone, and she has played enough on her own. */
    boolean enough() { return !fresh(t, now) && now > until; }

    /** On the thread of the toys, without their lock: who would like to play? */
    static void think(List<Toys.Toy> l, long now) {
        for (Toys.Toy t : l) { Mascot b = t.by; if (b != null && !Acts.plays(b)) { Acts.Part p = Acts.of(b); if (p != null) { Acts.end(b, p); p.dropped(b); } synchronized (Toys.all) { if (t.by == b) falls(t, b); } } }
        if (Focus.on() || Cinema.on() || Games.on()) return;
        for (Mascot m : Brain.mascots()) {
            Acts.Part does = Acts.plays(m) ? Acts.of(m) : null; double hold = Notice.hold(m); if (hold >= 1) continue;
            Rectangle a = Cookie.area(m); Toys.Toy best = null;
            for (Toys.Toy t : l) if (!t.ghost && !t.leaves && t.by == null && t.a.intersects(a) && wants(t, now, m) && (best == null || t.touched > best.touched)) best = t;
            if (does instanceof Playing) { Playing p = (Playing) does; if (best == null || best == p.t || best.touched < p.t.touched + 700 || now - best.touched > 6000 || p.up()) continue; }                // a new toy is the better one
            if (best == null || hold > 0 && (now - best.touched > KEEN - 4000 || !Notice.drops(m, best instanceof Food ? "snack" : "toy", best, Notice.TOY))) continue;
            if (m.getAnchor().y < a.y + a.height - 2 && !Brain.onFloor(m)) { Brain.letGo(m); continue; }                  // down from the wall first
            best.next = now + 100000 + Brain.rnd.nextInt(160000); Playing p = best instanceof Food ? new WithFood((Food) best, now) : best instanceof Ball ? new WithBall((Ball) best, now) : best instanceof Balloon ? new WithBalloon((Balloon) best, now) : best instanceof Plane ? new WithPlane((Plane) best, now) : best instanceof Star ? new WithStar((Star) best, now) : new WithBubbles((Bottle) best, now);
            if (Acts.start(m, "Play", p)) { Toys.tell("plays " + best.getClass().getSimpleName() + (p.alone ? " alone" : "")); if (!(best instanceof Food)) { if (p.alone || !Wish.got(m, Toys.name(best))) Mood.feel(m, p.alone ? "own toy" : "toy"); if (!p.alone) Diary.count("toy"); } }
        }
    }
    private static boolean wants(Toys.Toy t, long now, Mascot m) {
        if (now - t.born < 700) return false; if (t instanceof Food) return Food.wants((Food) t, m, now);
        if (t instanceof Star) return t.held;
        if (t instanceof Bottle) return t.held || now - t.touched < 7000 || now - t.born < 7000;
        if (t.next == 0) t.next = now + 100000; 
        return t.held || now - t.touched < KEEN - 4000 && now > t.enough || now > t.next - (long) (1500 * Brain.life(m).boredom) && Cfg.on("ToysAlone") && !Brain.busy();                       // now and then she remembers it
    }
    static void falls(Toys.Toy t, Mascot m) { Point p = m.getAnchor(); Toys.free(t, p.x, p.y - 66 * t.s, 0, 0); if (t instanceof Plane) ((Plane) t).flies = false; }
    @Override void dropped(Mascot m) { synchronized (Toys.all) { if (t.by == m) falls(t, m); if (t instanceof Star) ((Star) t).by2 = null; t.enough = System.currentTimeMillis() + 2500; if (t.hers) t.leaves = true; } }
    boolean over(Mascot m) { t.enough = now + 30000; if (t.hers) t.leaves = true; Toys.tell("enough"); return false; }

    @Override boolean act(Mascot m) {
        if (t.leaves || !Toys.all.contains(t)) { if (up()) { hopLook(true); return true; } return false; }
        if (phase == FELL) { vx = 0; show(Acts.TRIP, Math.min(29, steps())); if (steps() >= 30) { phase = FREE; next(); } return true; }
        if (phase == CHEERS) { vx = 0; show(Acts.CHEER, Math.min(47, steps())); if (steps() >= 48) { phase = FREE; next(); } return true; }
        if (phase == PICKS) return picks(m);
        if (t.held && phase != FREE) { phase = FREE; next(); }
        return plays(m);
    }
    abstract boolean plays(Mascot m);

    /** The user has it in the hand: she comes a little closer, looks, and hops for it when it is right over her. */
    void watch(Mascot m) {
        double d = Math.abs(t.x - x) / s, h = (floor - t.y) / s; if (up()) { hopLook(false); return; }
        if (comes ? d > 95 : d > 190) { comes = true; to(m, t.x + (x > t.x ? 85 : -85) * s, d > 420 ? 8 : 5); return; }
        comes = false; face(m, t.x);
        if (d < 70 && h > 95 && h < 200) { int k = steps() % 34; if (k < 6) show(Acts.RAISE, k); else if (k == 6) { hop(26); hopLook(false); } else show(Acts.RAISE, 5); return; }
        next(); show(Acts.STAND);
    }
    /** Caught out of the air: into her hands before the chest. */
    void chest(Mascot m) { Toys.take(t, m, x + (m.isLookRight() ? 6.1 : -6.1) * s, y - 63.5 * s, 125); }
    /** Bends down for it: it lies a hand's breadth before her. */
    boolean reach(Mascot m) { double side = t.x > x ? 1 : -1; if (!to(m, t.x - side * 6.1 * s, 9)) return false; m.setLookRight(side > 0); phase = PICKS; next(); return true; }
    boolean picks(Mascot m) {
        int f = steps(); vx = 0;
        if (f < 3 && (t.held || t.by != null || Math.abs(t.x - x) > 32 * s || (floor - t.y) / s > 34)) { phase = FREE; next(); return true; }
        if (f >= 3 && t.by != m) { if (t.held || t.by != null) { phase = FREE; next(); return true; } Toys.take(t, m, x + Math.max(-9 * s, Math.min(9 * s, t.x - x)), t.y, 80); Toys.tell("picks"); }
        show(Acts.PICK, Math.min(19, f)); if (f >= 20) { phase = HAS; next(); } return true;
    }
    /** Puts it down again, and that is it. */
    boolean puts(Mascot m) { int f = 19 - steps(); vx = 0; show(Acts.PICK, Math.max(0, f)); if (f < 3 && t.by == m) Toys.free(t, x + (m.isLookRight() ? 6.1 : -6.1) * s, floor - low() * s, 0, 0); return f > 0 || over(m); }
    double low() { return 12.5; }
}

final class WithBall extends Playing {
    final Ball b; boolean heads, hers; long blind; int solo = 2 + Brain.rnd.nextInt(3), wait; double[] plan;
    WithBall(Ball b, long now) { super(b, now); this.b = b; }

    /** Where she can meet it: {x, seconds, 1 at the chest / 0 on the floor}. Follows its way with the same rules by which it flies. */
    double[] meet() {
        double[] q = {b.x, b.y, b.vx, b.vy}, low = null; double can = 11.0 * 25;
        for (double T = .02; T < 3.2; T += .02) {
            Ball.go(q, .02, b.a, b.s); double h = (floor - q[1]) / s, need = Math.abs(q[0] - x) / s; if (need > can * Math.max(0, T - .08) + 9) continue;
            if (h > 56 && h < 78) return new double[]{q[0], T, 1};
            if (low == null && h < 26 && T > .1) low = new double[]{q[0], T, 0}; if (low != null && T > low[1] + .9) break;
        }
        return low != null ? low : new double[]{q[0], 3, 0};
    }
    @Override boolean plays(Mascot m) {
        if (phase == HAS) return has(m); if (phase == THROWS) return throwing(m); if (phase == PUTS) return puts(m);
        if (b.held) { hers = false; heads = Brain.rnd.nextInt(100) < 30; watch(m); return true; }
        double dx = (b.x - x) / s, h = (floor - b.y) / s, dy = (floor - y) / s; boolean open = now > blind && b.freed <= now;
        // on her head
        if (open && heads && b.vy > 120 * s && Math.abs(dx) < 24 && h - dy > 112 && h - dy < 140) {
            Point c = user() ? mouse() : null; b.vy = -(470 + 90 * Brain.rnd.nextDouble()) * s; b.vx = (x - b.x) * 1.6 + (c == null ? 0 : Math.max(-110 * s, Math.min(110 * s, (c.x - b.x) * .35))); b.squash = .2; b.sound(Sounds.BOING, .4); hop(9); hopLook(false); heads = Brain.rnd.nextInt(100) < 55; blind = now + 250; rally(m); Toys.tell("header"); return true;
        }
        if (up()) { hopLook(false); return true; }
        // caught, or too hard
        if (open && !heads && Math.abs(dx) < 19 && h > 40 && h < 104) {
            double hard = Math.hypot(b.vx - vx * 25, b.vy) / s;
            if (hard > 1350) { b.vx *= -.35; b.vy = -430 * s; b.squash = .28; blind = now + 1300; b.sound(Sounds.BOING, 1); Toys.all.add(new Spark(b.x, b.y, a, 6)); m.setLookRight(dx > 0); phase = FELL; b.rally = 0; next(); Toys.tell("bonk"); return true; }
            m.setLookRight(Math.abs(b.vx) > 60 * s ? b.vx < 0 : dx > 0); chest(m); b.sound(Sounds.TAP, .6); vx = 0; phase = HAS; wait = 14 + Brain.rnd.nextInt(10); next(); show(Acts.HOLD); if (!hers || user()) rally(m); hers = false; Toys.tell("catches"); return true;
        }
        if (enough() && b.rested > 0) return over(m);
        if (hers && now < blind + 700 && user()) { face(m, b.x); show(Acts.RAISE, 5); return true; }                      // her own throw to the user: she waits what happens
        plan = meet(); boolean chest = plan[2] > 0;
        if (!chest && h < 34 && Math.abs(dx) < 26) {                                                               // at her feet
            boolean slow = Math.abs(b.vx) < 150 * s && Math.abs(b.vy) < 120 * s; if (b.rested > 0) { b.rally = 0; }
            if (!slow || open && !enough() && Brain.rnd.nextInt(100) < (alone ? 6 : 2)) {
                if (Math.abs(dx) < 17 && open) { double way = Math.abs(vx) > s ? Math.signum(vx) : dx > 0 ? 1 : -1; if (x < a.x + 150 * s) way = 1; if (x > a.x + a.width - 150 * s) way = -1; b.rested = 0; b.vx = way * (330 + 210 * Brain.rnd.nextDouble()) * s; b.vy = -(300 + 200 * Brain.rnd.nextDouble()) * s; b.squash = .15; blind = now + 450; heads = Brain.rnd.nextInt(3) == 0; b.sound(Sounds.TAP, .8); m.setLookRight(way > 0); Toys.tell("kick"); }
                else to(m, b.x, 10); return true;
            }
            reach(m); return true;
        }
        double run = plan[1] > 1.6 ? 6 : 11; if (to(m, plan[0] - (chest ? 0 : Math.signum(plan[0] - x) * 6 * s), run)) { face(m, b.x); if (chest) { if (heads) show(Acts.STAND); else show(Acts.HOLD); } }
        return true;
    }
    private void rally(Mascot m) { if (alone && !user()) return; b.rally++; if (b.rally >= 2) Toys.all.add(new Word("" + b.rally, x, y - 142 * s, a, .8)); if (b.rally > Cfg.i("BestBall")) { Cfg.set("BestBall", "" + b.rally); if (b.rally >= 5) Brain.later(0, Cfg::store); } if (b.rally % 10 == 0) { Toys.all.add(new Spark(x, y - 125 * s, a, 8)); b.sound(Sounds.DING, .7); } }
    private boolean has(Mascot m) {
        Point c = user() ? mouse() : null; int f = steps();
        if (enough() || !user() && solo <= 0) { phase = PUTS; next(); return true; }
        if (f < wait) { if (c != null) face(m, c.x); show(Acts.HOLD); return true; }
        if (c != null && Math.abs(c.x - x) > 330 * s && f < wait + 90) { to(m, c.x, 2.7, true); return true; }                                     // brings it nearer
        if (Math.abs(vx) > .2 * s) { vx = 0; show(Acts.HOLD); }
        phase = THROWS; next(); double side = m.isLookRight() ? 1 : -1; if (c != null) { face(m, c.x); side = m.isLookRight() ? 1 : -1; }
        double fx = x + side * 6.1 * s, fy = y - 72 * s, G = Ball.G * s, high, tx, ty;
        if (c != null) { high = Math.max(70 * s, Math.min(fy - a.y - 30 * s, Math.max(fy - c.y, 0) + 46 * s)); tx = c.x; ty = Math.min(fy, c.y); }                               // over the mouse and down onto it
        else { solo--; high = (95 + 70 * Brain.rnd.nextDouble()) * s; tx = x + (Brain.rnd.nextDouble() - .5) * 70 * s; ty = fy; hers = false; heads = Brain.rnd.nextInt(3) == 0; }
        double up = Math.sqrt(2 * G * high), T = up / G + Math.sqrt(2 * Math.max(4 * s, ty - (fy - high)) / G), across = Math.max(-620 * s, Math.min(620 * s, (tx - fx) / T));
        hers = c != null; if (hers) heads = false; b.rested = 0; Toys.free(b, fx, fy, across, -up); b.spin = across / (Ball.R * s) * .4; blind = now + 520; b.sound(Sounds.WHOOSH, .35); show(Acts.RAISE, 3); Toys.tell("tosses"); return true;
    }
    private boolean throwing(Mascot m) { int f = steps(); show(Acts.RAISE, Math.min(5, 3 + f)); if (f > 7) { phase = FREE; next(); } return true; }
}

final class WithBalloon extends Playing {
    /** Until it comes down again. */
    static final int NONE = 0, HOPS = 1, SWAYS = 2, BOPS = 3, SPINS = 4, WISHES = 5, CHEEKS = 6;
    final Balloon b; int was, waits = NONE, last = NONE;
    WithBalloon(Balloon b, long now) { super(b, now); this.b = b; until = now + 60000; }
    @Override boolean act(Mascot m) { eyes = false; return super.act(m); }
    @Override boolean plays(Mascot m) {
        eyes = !up() && b.vy > -250 * s && (floor - b.y) / s > 80;
        if (b.held) { was = 0; waits = NONE; watch(m); return true; }
        double low = (floor - b.y) / s - Balloon.RY, dx = (b.x - x) / s, me = (floor - y) / s;
        if (was >= 8 && b.hits == 0) { was = 0; phase = CHEERS; next(); return true; } was = b.hits;
        boolean stop = enough(); if (stop && b.hits == 0 && low < 3) return over(m);
        if (!stop && up() && Math.abs(dx) < 34 && low - me < 106 && low - me > 40 && b.vy > -60 * s) hit(m, Brain.rnd.nextInt(5) < 2 ? 520 : 330);
        if (up()) { hopLook(waits == HOPS); return true; }
        if (stop) { waits = NONE; face(m, b.x); show(Acts.STAND); return true; }
        if (low < 62) {                                                                              // lies on the floor or is too low for the hands: up with it
            if (Math.abs(dx) < 34 && Math.abs(dx) > 9) { m.setLookRight(dx > 0); vx = 0; int f = steps(); show(Acts.SWING, Math.min(11, f)); if (f == 4) hit(m, 400); if (f > 11) next(); return true; }
            next(); to(m, b.x - Math.signum(dx == 0 ? 1 : dx) * 22 * s, 9); return true;
        }
        double T = Math.max(0, (low - 104) / 67), tx = b.x + b.vx * Math.min(.55, T); boolean there = Math.abs(tx - x) < (waits != NONE ? 26 : 11) * s;
        if (Math.abs(dx) < 26 && low < 122 && b.vy > 20 * s) { waits = NONE; vx *= .4; hop(17); hopLook(false); return true; }
        if (!there) { waits = NONE; next(); to(m, tx, T < .9 ? 10 : T < 2 ? 6 : 3); return true; }
        vx = 0; if (T < .55) { waits = NONE; face(m, b.x); show(Acts.RAISE, Math.min(5, (int) ((.55 - T) * 11))); return true; }
        if (waits == NONE) { if (T < .9) { face(m, b.x); show(Acts.STAND); return true; } face(m, b.x); choose(T); next(); Toys.tell("waits " + waits + " " + (int) (T * 100)); }
        waits(steps(), T); return true;
    }
    /** Something that fits into the time it still needs, and not the same twice. */
    private void choose(double T) {
        int[] l = T > 2.05 ? new int[]{SPINS, BOPS, SWAYS, HOPS} : T > 1.5 ? new int[]{BOPS, SWAYS, HOPS, CHEEKS, WISHES} : new int[]{HOPS, WISHES, CHEEKS};
        do waits = l[Brain.rnd.nextInt(l.length)]; while (waits == last); last = waits;
    }
    private void waits(int f, double T) {
        switch (waits) {
            case HOPS: show(Acts.HOLD); if (f % 9 == 3 && T > .8) { hop(7); hopLook(true); } break;                       // small jumps for joy
            case SWAYS: if (f < 8) show(Acts.SWAY_IN, f); else show(Acts.SWAY, (f - 8) % 24); break;
            case BOPS: eyes = false; if (f < 12) show(Acts.BOP_IN, f); else show(Acts.BOP, (f - 12) % 24); break;
            case SPINS: eyes = false; if (f < 6) show(Acts.BOP_IN, f * 2); else show(Acts.SPIN, Math.min(47, (f - 6) * 5 / 4)); break;
            case CHEEKS: show(Acts.SHUT); break;
            default: show(Acts.HOLD);                                                                                   // hands before her chest: come down!
        }
    }
    private void hit(Mascot m, double up) {
        waits = NONE; double to = (Brain.rnd.nextDouble() - .5) * 110; if (b.x < a.x + 160 * s) to = 70; if (b.x > a.x + a.width - 160 * s) to = -70;
        b.tap(to * s - b.vx * .6, -(up + 45 * Brain.rnd.nextDouble()) * s);
    }
}

final class WithPlane extends Playing {
    final Plane p; long blind; double way;
    WithPlane(Plane p, long now) { super(p, now); this.p = p; }
    @Override double low() { return 6; }
    @Override boolean plays(Mascot m) {
        if (phase == PUTS) return puts(m);
        if (phase == HAS) {
            Point c = user() ? mouse() : null; int f = steps(); if (f < 14) { show(Acts.HOLD); return true; }
            if (enough()) { phase = PUTS; next(); return true; }
            if (f == 14) way = c != null && Math.abs(c.x - x) > 130 * s ? Math.signum(c.x - x) : x < a.getCenterX() ? 1 : -1;
            double wall = way > 0 ? a.x + a.width - x : x - a.x; if (wall < 420 * s && f < 70 && a.width > 1000 * s) { to(m, x - way * 60 * s, 2.7, true); return true; }                                      // room to fly first
            m.setLookRight(way > 0); vx = 0; phase = THROWS; next(); double v = (400 + 90 * Brain.rnd.nextDouble()) * s, u = .32 + .25 * Brain.rnd.nextDouble(); if (c != null) u = Math.max(.2, Math.min(.85, Math.atan2(y - 80 * s - c.y, Math.max(120 * s, Math.abs(c.x - x))) * .8));
            Toys.free(p, x + way * 8 * s, y - 78 * s, way * v * Math.cos(u), -v * Math.sin(u)); p.way = (int) way; p.turn = way; p.launch(p.vx, p.vy); blind = now + 1400; count++; show(Acts.RAISE, 3); Toys.tell("throws"); return true;
        }
        if (phase == THROWS) { int f = steps(); show(Acts.RAISE, Math.min(5, 3 + f)); if (f > 9) { phase = FREE; next(); } return true; }
        if (p.held) { watch(m); return true; }
        double dx = (p.x - x) / s, h = (floor - p.y) / s, me = (floor - y) / s;
        if (now > blind && p.flies && Math.abs(dx) < 20 && h - me > 48 && h - me < 100) { m.setLookRight(p.way < 0); chest(m); p.flies = false; phase = HAS; hopping = false; next(); p.sound(Sounds.TAP, .5); Toys.tell("catches"); if (user()) Toys.all.add(new Spark(p.x, p.y, a, 6)); show(Acts.HOLD); return true; }
        if (up()) { hopLook(false); return true; }
        if (p.flies) {
            if (now > blind && Math.abs(dx) < 52 && h > 84 && h < 150 && dx * p.way < 0) { m.setLookRight(dx > 0); vx = 0; hop(Math.min(46, h - 72)); hopLook(false); return true; }                                    // comes just over her
            double d = Math.abs(dx); if (comes ? d > 40 : d > 150) { comes = true; to(m, p.x + p.way * 60 * s, d > 330 ? 11 : 7); } else { comes = false; face(m, p.x); show(h < 170 ? Acts.RAISE : Acts.STAND, h < 170 ? 5 : -1); } return true;
        }
        if (enough() || alone && count > 2) return over(m);
        if (h < 14) reach(m); else { face(m, p.x); show(Acts.STAND); } return true;
    }
}

final class WithStar extends Playing {
    final Star p; long free; int wins; boolean has;
    WithStar(Star p, long now) { super(p, now); this.p = p; }
    @Override boolean plays(Mascot m) {
        double dx = (p.x - x) / s, h = (floor - p.y) / s, me = (floor - y) / s;
        if (has) {
            if (p.caught < now || !p.held) { has = false; p.by2 = null; free = now + 900; if (wins % 5 == 0) { phase = CHEERS; next(); return true; } }
            else { p.px = x + (m.isLookRight() ? 25 : -25) * s; p.py = y - 95 * s; if (up()) hopLook(false); else { x += Math.sin(now / 60.0) * .8 * s; show(Acts.HOP, steps() / 2 % 10); } return true; }
        }
        if (up()) {
            hopLook(false); if (p.held && now > free && Math.abs(dx) < 27 && Math.abs(h - me - 96) < 26) { has = true; wins++; p.by2 = m; p.caught = now + 900 + Brain.rnd.nextInt(500); p.px = p.x; p.py = p.y; p.sound(Sounds.POP, .6); Toys.all.add(new Spark(p.x, p.y, a, 6)); Toys.all.add(new Word("" + wins, p.x, p.y - 26 * s, a, .9)); Toys.tell("star " + wins); next(); }
            return true;
        }
        if (!p.held) { if (steps() < 60) { face(m, p.x); show(Acts.STAND); return true; } if (Math.abs(dx) > 50) { to(m, p.x - Math.signum(dx) * 40 * s, 2); return true; } if (steps() < 330) { vx = 0; show(Acts.SIT); return true; } return over(m); }
        double d = Math.abs(dx); if (comes ? d > 12 : d > 30) { comes = true; next(); to(m, p.x + p.vx * .16, d > 160 ? 11 : d > 60 ? 8 : 5); return true; } comes = false; vx = 0;
        if (h > 178) { if (d > 8) face(m, p.x); int k = steps() % 46; if (k < 6) show(Acts.RAISE, k); else if (k == 20) { hop(22); hopLook(false); } else show(Acts.RAISE, 5); return true; }                                    // too high: she stretches for it
        if (h < 82) { m.setLookRight(dx > 0); int f = steps() % 22; show(Acts.SWING, Math.min(11, f)); if (f == 4) { int e = Star.N - 1; p.cord.ox[e] -= (dx > 0 ? 1 : -1) * 3.2 * s; p.cord.oy[e] += 1.6 * s; p.sound(Sounds.TAP, .4); Toys.tell("swats"); } return true; }
        if (now < free) { show(Acts.STAND); return true; }
        int f = steps(); if (f < 6) { show(Acts.RAISE, f); return true; } hop(Math.max(10, Math.min(74, h - 92))); hopLook(false); next(); return true;
    }
}

final class WithBubbles extends Playing {
    Bubble aim; long last;
    WithBubbles(Bottle b, long now) { super(b, now); last = now; }
    @Override boolean plays(Mascot m) {
        double me = (floor - y) / s; Bubble best = null; double least = 1e9; boolean some = false;
        for (Toys.Toy o : new java.util.ArrayList<Toys.Toy>(Toys.all)) if (o instanceof Bubble && !o.leaves) {
            some = true; Bubble q = (Bubble) o; double h = (floor - q.y) / s, d = Math.abs(q.x - x) / s;
            if (up() && d < 30 + q.r && Math.abs(h - me - 95) < 22 + q.r || !up() && phase == FREE && d < 12 + q.r && Math.abs(h - 112) < 8 + q.r) { q.pop(false); count++; Toys.tell("pops " + count); if (user()) t.sound(Sounds.POP, .5); continue; }
            double k = d + Math.abs(h - 130) * .5 + (q == aim ? -40 : 0); if (h < 185 && h > 30 && q.age > .5 && k < least) { least = k; best = q; }
        }
        if (some || t.held) last = now; aim = best; if (up()) { hopLook(count % 3 == 2); return true; }
        if (count >= 9) { count = 0; phase = CHEERS; next(); return true; }
        if (best == null) { if (now - last > 4000) return over(m); if (t.held && Math.abs(t.x - x) > 200 * s) { to(m, t.x + (x > t.x ? 110 : -110) * s, 6); return true; } vx = 0; face(m, t.x); show(Acts.STAND); return true; }
        double dx = best.x + best.vx * .25 - x, h = (floor - best.y) / s; if (Math.abs(dx) > 13 * s) { to(m, best.x + best.vx * .25, Math.abs(dx) > 120 * s ? 9 : 6); return true; }
        vx = 0; hop(Math.max(8, Math.min(78, h - 92))); hopLook(false); return true;
    }
}
