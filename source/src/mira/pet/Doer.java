package mira.pet;

import mira.engine.Mascot;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Instead of a mouse pointer: she jumps to what is to be clicked and presses it, pulls the page to scroll, carries what is dragged and rides the windows she moves.
 * The methods are called by the thread that works (Agent) and come back when the moment is there; each step of hers is made on the thread of the engine.
 * Without her (picked up, hidden) everything goes on at once.
 */
final class Doer extends Acts.Part {
    /** One thing she does, step by step; n counts from 0. True: done. */
    private interface Bit { boolean tick(int n); }
    private final Mascot m; private double x, y, s = Screens.scaling(); private boolean known, hangs, perched, over; private int n, feet; private long since;
    private volatile Bit bit; private volatile boolean gone = true; volatile boolean thinks, hears; private volatile long stays;
    private final Object bell = new Object();

    Doer(Mascot m) { this.m = m; }
    /** She has time for it now. Tries for a moment: she may be on a wall, or in the middle of something. */
    void here() { here(true); }
    /** Only to talk: what she eats or plays with is not taken from her. */
    void listens() { if (!Games.on()) here(false); }
    private void here(boolean must) {
        if (!gone || m == null || over) return; if (Games.on()) Games.stop();
        if (!must && Toys.of(m) != null) return; for (int i = 0; i < (must ? 12 : 1) && gone && !over; i++) { known = false; gone = false; if (Acts.start(m, "Play", this)) return; gone = true; if (i > 2) Brain.letGo(m); Hands.rest(100); }
    }
    @Override void dropped(Mascot m) { gone = true; ring(); }
    private void ring() { synchronized (bell) { bell.notifyAll(); } }

    @Override boolean step(Mascot m, long now) {
        Point p = m.getAnchor(); if (!known || Math.abs(p.x - x) > 3 || Math.abs(p.y - y) > 3) { x = p.x; y = p.y; known = true; since = now; }
        s = Screens.scaling(); Bit b = bit; boolean more = true;
        if (b != null) { eyes = false; since = now; if (b.tick(n++)) { if (bit == b) bit = null; ring(); } } else more = idles(now);
        Acts.at(m, x, y); if (!more) { gone = true; ring(); } return more;
    }
    /** Between two things. She stays where she is until all is done, and then hops down. False: all is done and she stands on the floor. */
    private boolean idles(long now) {
        double f = floor(); if (!thinks) mulls = now; boolean deep = thinks && now - mulls > 1200;      // a short thought needs no pose of its own
        if (y < f - 1) { if (perched && (!over || now - since < 500)) { if (hangs) show(Poses.HANG); else if (clip == Poses.TAP && now - since < 600) show(Poses.TAP, 7); else show(deep ? Poses.THINK : Acts.STAND); return true; } perched = hangs = false; vy += Mover.PULL * s; y = Math.min(f, y + vy); show(Acts.HOP, Math.min(9, 5 + ++feet / 2)); if (y >= f) { vy = 0; feet = 0; since = now; } return true; }
        y = f; perched = hangs = false; vy = 0; if (over && now > stays) return false; show(deep ? Poses.THINK : hears ? Poses.LISTEN : Acts.STAND); return true;
    }
    private long mulls = System.currentTimeMillis(); private double vy;
    private double floor() { Rectangle a = Cookie.area(m); return a.y + a.height; }

    /** Waits until she has done that. */
    private void does(Bit b) {
        if (gone) here(); if (gone) return; synchronized (bell) { n = 0; bit = b; long end = System.currentTimeMillis() + 25000; while (bit == b && !gone && !over) { long left = end - System.currentTimeMillis(); if (left <= 0) break; try { bell.wait(left); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; } } if (bit == b) bit = null; }
    }

    // ------------------------------------------------------------------ to where it is

    /** Where she stands so that her finger is on this place; z: 1 when she has to hang on it from below because there is no room above. */
    private double[] seat(Point p) {
        Rectangle a = screen(p); double side = p.x < a.x + 70 * s ? 1 : p.x > a.x + a.width - 70 * s ? -1 : x > p.x ? 1 : -1;
        if (p.y - 120 * s >= a.y) return new double[]{p.x + side * 17 * s, p.y + 4 * s, 0}; return new double[]{Math.max(a.x + 30 * s, Math.min(a.x + a.width - 30 * s, p.x)), p.y + 112 * s, 1};
    }
    private static Rectangle screen(Point p) { for (Rectangle r : Hands.screens()) if (r.contains(p)) return r; return Hands.screens().get(0); }
    /** At her own pace, as in light mode: what is far away she runs to along the floor, and then it is one jump. */
    private void goes(final double[] to, final double look) {
        if (gone) here(); if (gone) return; final double f = floor(), side = Math.signum(to[0] - x), far = Math.abs(to[0] - x); boolean low = Math.abs(to[1] - f) < 2;
        if (Math.hypot(far, to[1] - y) < 5 * s) { does(i -> { face(look); return true; }); return; }
        if (screen(new Point((int) to[0], (int) to[1] - 2)).contains((int) x, (int) y - 2) && far > (low ? 0 : 320 * s)) {
            if (y < f - 2) leaps(x + side * Math.min(far, 150 * s), f, false); runs(low ? to[0] : to[0] - side * 130 * s);
        }
        if (Math.hypot(to[0] - x, to[1] - y) > 3) leaps(to[0], to[1], to[2] > 0); does(i -> { face(look); if (low) show(Acts.STAND); return true; });
    }
    private void runs(final double to) {
        final double top = (Math.abs(to - x) > 400 * s ? Acts.DASHES : Acts.RUNS) * s;
        if (!gone) does(i -> { double d = to - x, by = Math.signum(d) * Math.min(Math.abs(d), Math.min(top, Math.max(2 * s, Math.abs(d) * .34))); x += by; y = floor(); goes(m, by); return Math.abs(to - x) < .5; });
    }
    /** As long in the air as her weight wants it (Playing.PULL), and never faster sideways than she can jump. */
    private void leaps(final double tx, final double ty, final boolean hang) {
        if (gone) return; final double x0 = x, y0 = y, g = Playing.PULL * s, c = 26 * s; final int steps = (int) Math.ceil(Math.min(48, Math.max(Math.sqrt(2 * c / g) + Math.sqrt(2 * (Math.abs(ty - y0) + c) / g), Math.abs(tx - x0) / (13 * s)))); final double high = g * steps * steps / 8;
        does(i -> { double q = (i + 1.0) / steps; x = x0 + (tx - x0) * q; y = y0 + (ty - y0) * q - 4 * high * q * (1 - q); face(tx); hangs = hang; vy = 0; feet = 0; show(Acts.HOP, hang ? Math.min(5, (int) (q * 8)) : (int) Math.min(9, q * 9.9)); if (i + 1 < steps) return false; x = tx; y = ty; perched = true; return true; });
    }
    private void face(double to) { if (Math.abs(to - x) > 4 * s) m.setLookRight(to > x); }

    // ------------------------------------------------------------------ what she does there

    /** Presses it, so many times. */
    void press(final Point p, Rectangle r, int times, Runnable click) {
        final Touch.Squash b = gone ? null : Touch.squash(r, m); goes(seat(p), p.x);
        for (int i = 0; i < times; i++) {
            final boolean first = i == 0; final double at = y; does(k -> { if (b != null && (hangs || !first || k >= 11)) b.down(); if (hangs) { show(Poses.HANG, 0); y = at + (k == 1 ? 7 : 3) * s; return k >= 2; } show(Poses.TAP, !first ? 4 + k : k < 9 ? k / 3 : k < 11 ? 4 : 5); return k >= (first ? 13 : 1); });             // her finger is on it from the fifth picture on
            click.run(); if (b != null) b.up(); else if (i == 0) spark(p); if (!gone) does(k -> { if (hangs) y = at; else show(Poses.TAP, Math.min(7, 5 + k)); return hangs || k >= (times > 1 ? 0 : 3); });
        }
    }
    /** Her hands are busy until the work is done: more gets the number of the part that is next and says whether there is more; each part is this many letters of the text. */
    void taps(Point p, Rectangle r, String text, int each, java.util.function.IntPredicate more) {
        Rectangle a = screen(p), q = r != null && r.contains(p) ? r : new Rectangle(p.x, (int) (p.y - 14 * s), 1, (int) (28 * s)); boolean tall = q.height > 90 * s; double f = tall ? q.y + q.height - 6 * s : q.y + 3 * s; if (!tall && f - 104 * s < a.y) f = q.y + q.height + 106 * s;
        goes(new double[]{Math.max(a.x + 60 * s, Math.min(a.x + a.width - 60 * s, tall ? q.x + q.width - 70 * s : Math.min(Math.max(p.x + 90 * s, q.x + 60 * s), Math.max(p.x, q.x + q.width) + 60 * s))), Math.min(f, a.y + a.height), 0}, p.x);
        Touch.Letters l = null; double ty = tall ? p.y : q.getCenterY(), x0 = tall || q.width < 20 ? p.x : q.x + 10 * s, wide = Math.max(0, q.x + q.width - 14 * s - x0);
        n = 0; if (!gone) { bit = i -> { show(Poses.TYPE, i % 12); return false; }; double fx = x + (m.isLookRight() ? 22 : -22) * s; Toys.add(l = new Touch.Letters(fx, y - 30 * s, Math.max(fx - 150 * s, Math.min(fx + 150 * s, x0)), ty, a)); }       // with her own small computer, above what she writes and never in front of it
        try { for (int i = -3; i < 0 || more.test(i); i++) { int c = (i + 3) * each; if (l != null && c < text.length()) l.hop(new String(Character.toChars(text.codePointAt(c))), x0 + Math.min(wide, c * 7.4 * s * .8), ty); Hands.rest(Hands.mock != null ? 40 : 70); } } finally { bit = null; if (l != null) l.over = true; }
    }
    /** Where her fists are when she pulls: high, at her shoulders, on the ground. Units from her feet, looking left. */
    private static final double[][] FISTS = {{-18, 107, 13, 103}, {-18, 59, 14, 57}, {-5, 4, 11, 4}};
    /** Takes hold of the page with both hands and pulls it, up or down, as far as her hands go; lets go and takes it again. A notch of the wheel is about as far as that. */
    void scroll(Rectangle r, Point p, final boolean up, final int notches, final Runnable notch) {
        final Rectangle a = screen(p != null ? p : new Point((int) r.getCenterX(), (int) r.getCenterY())); double f = Math.max(a.y + 128 * s, Math.min(Math.min(r.y + r.height - 2, a.y + a.height), (p != null ? p.y : r.getCenterY()) + 62 * s));
        goes(new double[]{Math.max(a.x + 40 * s, Math.min(a.x + a.width - 40 * s, p != null ? p.x : r.x + r.width * .7)), f, 0}, a.x); final double at = y; final int[] done = {0}; final int pulls = Math.min(7, notches);
        for (int n = 0; n < pulls && !gone; n++) {
            final int k = n; does(i -> { heaves(at, up ? n(i, k) : 1 - n(i, k), i); return i >= (k == 0 ? 3 : 5); }); if (gone) break;                        // reaches for it
            bit = i -> { heaves(at, up ? 0 : 1, i); return false; }; double[] h = fists(at, up ? 0 : 1); final int w = (int) (2 * Touch.Grip.WIDE * s), t = (int) (2 * Touch.Grip.HIGH * s);
            BufferedImage page = Hands.patch(new Rectangle((int) Math.round(h[0] - w / 2.0), (int) Math.round(h[1] - t / 2.0), w, t)); final Touch.Grip g = page == null ? null : new Touch.Grip(page, h[0], h[1], new double[]{h[2], h[3], h[4], h[5]}, up, a, m); if (g != null) Toys.add(g);
            does(i -> {
                double q = Math.max(0, Math.min(1, (i - 1) / 6.0)), e = Acts.ease(q); heaves(at, up ? e : 1 - e, i); if (g != null) { double[] o = fists(at, up ? e : 1 - e); g.at(o[0], o[1]); }
                while (done[0] < (i > 0 ? Math.round(notches * (k + Math.min(1, q * 1.5 + .2)) / pulls) : 0)) { done[0]++; notch.run(); } return i >= 8;
            });
            if (g != null) g.opens();
        }
        if (!gone) does(i -> { y = at; return true; });
        for (; done[0] < notches; done[0]++) { notch.run(); Hands.rest(30); }
    }
    /** Her empty hands on the way back to where she takes it: 1 far, 0 there. */
    private static double n(int i, int k) { return k == 0 ? 0 : 1 - Acts.ease(Math.min(1, (i + 1) / 5.0)); }
    private static int fist(double high) { double h = 5 + 100 * high; return h > 82 ? 0 : h > 31 ? 1 : 2; }
    /** Her hands at this height, 0 on the ground to 1 above her head: the nearest of her poses, and her whole body does a little of the rest. */
    private void heaves(double at, double high, int i) { int c = fist(high); perched = true; y = at - (5 + 100 * high - FISTS[c][1]) * .3 * s; show(Poses.PULL, c == 0 ? i / 2 % 4 : c == 1 ? 4 : 6 + i / 2 % 5); }
    /** The middle between her fists on the screen, and each fist from there in units. */
    private double[] fists(double at, double high) { double[] w = FISTS[fist(high)]; int side = m.isLookRight() ? -1 : 1; double mx = (w[0] + w[2]) / 2, my = (w[1] + w[3]) / 2, y = at - (5 + 100 * high - w[1]) * .3 * s; return new double[]{x + side * mx * s, y - my * s, side * (w[0] - mx), my - w[1], side * (w[2] - mx), my - w[3]}; }
    /** Takes it from here to there; move gets every place on the way. Sideways she walks behind it and pushes, else she goes ahead and heaves it after her. */
    void carry(final Point from, final Point to, Rectangle r, Runnable grab, final Consumer<Point> move) {
        final boolean push = Math.abs(to.x - from.x) > 1.6 * Math.abs(to.y - from.y); final int way = to.x >= from.x ? 1 : -1, face = push ? way : -way; final double ox = -face * (push ? 29.5 : 4) * s, oy = (push ? 63 : 66) * s;
        goes(new double[]{from.x + ox, from.y + oy, 0}, from.x + face * 400 * s); does(k -> { m.setLookRight(face > 0); show(push ? Poses.PUSH : Poses.LUG, 0); return k >= 3; }); grab.run();
        final double d = from.distance(to); final int steps = (int) Math.max(14, Math.min(260, d / (Acts.RUNS * s))); final int[] at = {0}; final double[] feet = {0}; final Rectangle a = screen(to);
        if (!gone) does(i -> {
            at[0] = i + 1; Point p = on(from, to, (i + 1.0) / steps); move.accept(p); double was = x; x = Math.max(a.x + 20 * s, Math.min(a.x + a.width - 20 * s, p.x + ox)); y = Math.min(p.y + oy, a.y + a.height); perched = true; feet[0] += Math.min(3.4, Math.abs(x - was) / (4 * s));
            if (push) show(Poses.PUSH, (int) feet[0] % 28); else show(Poses.LUG, i % 14); return i + 1 >= steps;
        });
        while (at[0] < steps) { move.accept(on(from, to, ++at[0] / (double) steps)); Hands.rest(12); }
    }
    private static Point on(Point a, Point b, double q) { double e = Acts.ease(q); return new Point((int) Math.round(a.x + (b.x - a.x) * e), (int) Math.round(a.y + (b.y - a.y) * e)); }
    /** On the floor, a clap, and there it is. */
    void conjures(Runnable go) { clap = 0; does(i -> { if (y < floor() - 1) { perched = false; idles(0); return false; } feet = 0; show(Acts.PALM, Math.min(23, clap * 2)); return clap++ > 11; }); if (!gone) spark(new Point((int) x + (m.isLookRight() ? 1 : -1) * (int) (30 * s), (int) (y - 78 * s))); go.run(); }
    private int clap;
    /** Goes there and shows it to the user. */
    void shows(final Point p, Rectangle r) {
        final Rectangle a = screen(p); double far = (40 + (r == null || r.width > 400 * s ? 26 : Math.max(r.width, r.height) / 2.0 / s + 8)) * s, side = p.x + far + 40 * s > a.x + a.width || x < p.x && p.x - far - 40 * s > a.x ? -1 : 1;
        goes(new double[]{p.x + side * far, Math.max(a.y + 124 * s, Math.min(a.y + a.height, p.y + 71 * s)), 0}, p.x); Toys.add(new Ring(p.x, p.y, a, far / s - 40, 4)); bit = null; does(i -> { show(Poses.POINT); return i >= 50; });
    }
    /** She is in the middle of something. */
    boolean busy() { return bit != null && !gone; }
    /** How she feels about it. Comes back at once. */
    void feels(final int clip, final int steps) { if (gone) here(); n = 0; if (!gone) bit = i -> { if (y < floor() - 1) { perched = false; idles(0); n = 0; return false; } show(clip); return i >= steps; }; }
    /** Lets go of everything; she is herself again as soon as she is down. */
    void ends(long ms) { stays = System.currentTimeMillis() + ms; over = true; thinks = false; ring(); }
    /** What she is doing now is not wanted any more. */
    void stops() { bit = null; ring(); }

    private static void spark(Point p) { Rectangle a = screen(p); Toys.add(new Ring(p.x, p.y, a, 0, .4)); }

    /** Where she pressed: a ring that opens. With a size: a frame of light round it that stays for a while. */
    static final class Ring extends Moment {
        final double wide; Ring(double x, double y, Rectangle a, double wide, double life) { super(x, y, a, life); this.wide = wide / s; }
        double half() { return Math.max(30, wide + 14); }
        double[] look() { return new double[]{Math.round(age * 30)}; }
        void shape(Graphics2D g) {
            double p = Math.min(1, age / life), r = wide > 0 ? wide + 3 * Math.sin(age * 5) : 5 + 20 * (1 - (1 - p) * (1 - p)), k = wide > 0 ? Math.min(1, Math.min(age * 5, (life - age) * 3)) : 1 - p; if (k <= 0) return;
            java.awt.Shape o = new java.awt.geom.Ellipse2D.Double(-r, -r, 2 * r, 2 * r); g.setStroke(new BasicStroke(4.2f)); g.setColor(new Color(255, 255, 255, (int) (200 * k))); g.draw(o); g.setStroke(new BasicStroke(2f)); g.setColor(new Color(0xC2, 0x3A, 0x5A, (int) (255 * k))); g.draw(o);
        }
    }
}
