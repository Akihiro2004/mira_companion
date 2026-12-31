package mira.pet;

import mira.engine.Mascot;
import java.awt.*;
import java.awt.geom.*;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

/** Something else to eat than cookies: she fetches it, or takes it out of your hand, and eats it bite by bite. */
final class Food extends Toys.Toy {
    static final int DONUT = 0, STRAWBERRY = 1, ONIGIRI = 2, DANGO = 3, ICE = 4, CAKE = 5, BOBA = 6, COCOA = 7;
    static final String[] NAMES = {"Donut", "Strawberry", "Rice ball", "Dango", "Ice cream", "Cake", "Bubble tea", "Hot cocoa"}, WANTS = {"a donut", "a strawberry", "a rice ball", "dango", "ice cream", "cake", "bubble tea", "hot cocoa"};
    private static final int[] BITES = {4, 2, 4, 3, 4, 4, 4, 4};
    /** How far it reaches below its middle. */
    private static final double[] LOW = {9.9, 11, 8.6, 15, 15, 7.8, 14, 9.5}, TOP = {9.9, 11, 9, 16.5, 16.6, 7, 16, 9.4};
    final int kind; volatile int bites; volatile double lift; private double steam; long stolen;                       // stolen: when the user took it away from her
    Food(int kind) { this.kind = kind; }
    boolean drink() { return kind >= BOBA; }
    int of() { return BITES[kind]; }
    double low() { return LOW[kind]; }
    /** How far it has to come up from her hands so that its upper edge is at her mouth. */
    double toMouth() { double gone = drink() ? 0 : kind == DANGO ? 8.2 * bites : (TOP[kind] + LOW[kind]) * bites / of(); return Math.max(1, Math.min(Math.min(11, LOW[kind] - 2.4), 19.5 - rest() - TOP[kind] + gone)); }
    /** Long ones are held a little higher, or they would go into the floor when she picks them up. */
    double rest() { return Math.max(1, LOW[kind] - 12); }

    double half() { return 19; } double my() { return y; }
    double[] look() { return new double[]{bites, Math.round(angle * 40), kind == COCOA && by == null ? Math.round(Math.min(20, steam) * 10) : 0}; }
    int state() { return bites * 64 + (int) (lift * 3) << 1; }
    void grabbed() { angle = 0; }
    void moved(Point c, double dt) { super.moved(c, dt); y = Math.min(y, floor() - low() * s); }
    void fly(double dt) {
        if (steam < 21) steam += dt; if (rested > 0) return;
        vy += 1500 * s * dt; vx *= Math.exp(-.6 * dt); x += vx * dt; y += vy * dt; double r = 13 * s;
        if (x < a.x + r) { x = a.x + r; vx = Math.abs(vx) * .4; } if (x > a.x + a.width - r) { x = a.x + a.width - r; vx = -Math.abs(vx) * .4; }
        angle = Math.max(-.35, Math.min(.35, vx / (900 * s)));
        if (y > floor() - low() * s) { y = floor() - low() * s; boolean hard = vy > 140 * s; if (hard) sound(Sounds.TAP, vy / (1800 * s)); vy = hard ? -vy * .24 : 0; vx *= .55; if (!hard && Math.abs(vx) < 20 * s) { vx = vy = angle = 0; rested = System.currentTimeMillis(); } }
    }
    boolean still() { return super.still() && (kind != COCOA || steam > 20); }
    void inHands(Graphics2D g, boolean right) { g.translate(0, -lift - rest()); if (kind == STRAWBERRY) g.scale(1, -1); if (right) g.scale(-1, 1); draw(g, false); }
    void place(Graphics2D g) { g.rotate(angle); draw(g, true); }
    void shape(Graphics2D g) { draw(g, false); }

    // ------------------------------------------------------------------ how it looks

    private static final Color SHADE = new Color(58, 40, 96, 46), DOUGH = new Color(0xE8B07A), RED = new Color(0xE34B63), LEAF = new Color(0x84BE74), CREAM = new Color(0xFFF7EE), TEA = new Color(0xD9A982), PEARLS = new Color(0x4A2F3C), WAFFLE = new Color(0xE9B26F);
    private static BasicStroke line(double w) { return new BasicStroke((float) w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND); }
    private static Path2D path(double... p) { Path2D q = new Path2D.Double(); q.moveTo(p[0], p[1]); for (int i = 2; i + 5 < p.length + 0; i += 6) q.curveTo(p[i], p[i + 1], p[i + 2], p[i + 3], p[i + 4], p[i + 5]); q.closePath(); return q; }
    private static Shape round(double x, double y, double r) { return new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r); }

    /** What is still there of a shape: it is eaten from above (a strawberry from its tip). */
    private Area left(Shape all) {
        Area r = new Area(all); if (bites == 0 || drink() || kind == DANGO) return r; Rectangle2D b = r.getBounds2D(); boolean tip = kind == STRAWBERRY; double x = b.getCenterX(), y = tip ? b.getMaxY() : b.getMinY(), d = tip ? -1 : 1, h = b.getHeight() * bites / of();
        if (bites > 1) r.subtract(new Area(new Rectangle2D.Double(b.getX() - 1, Math.min(y, y + d * (h - 4)) - (d > 0 ? 9 : 0), b.getWidth() + 2, Math.abs(h - 4) + 9)));
        double[][] c = bites == 1 ? new double[][]{{-3.4, 5.2}, {2.8, 5.6}} : new double[][]{{-8.6, 4.4}, {-2.6, 4.9}, {3.6, 4.5}, {9.2, 4.6}}; for (double[] k : c) r.subtract(new Area(round(x + k[0], y + d * (bites == 1 ? .6 : h - 4), k[1]))); return r;
    }
    /** Colours are kept inside, the outline goes round what is left. */
    private void body(Graphics2D g, Shape all, java.util.function.Consumer<Graphics2D> inside) { Area r = left(all); if (r.isEmpty()) return; Graphics2D q = (Graphics2D) g.create(); q.clip(r); inside.accept(q); q.dispose(); g.setStroke(line(1.15)); g.setColor(Toys.INK); g.draw(r); }

    private void draw(Graphics2D g, boolean lies) {
        if (kind == DONUT || kind == ONIGIRI || kind == CAKE) g.scale(.86, .86);
        switch (kind) {
            case DONUT: {
                Area ring = new Area(new Ellipse2D.Double(-12, -11.5, 24, 23)); ring.subtract(new Area(new Ellipse2D.Double(-3.7, -4, 7.4, 6.6)));
                body(g, ring, q -> { q.setColor(DOUGH); q.fillRect(-13, -13, 26, 26); q.setColor(SHADE); q.fill(minus(ring, new Ellipse2D.Double(-13.5, -14.5, 25, 24.5))); Path2D i = new Path2D.Double(); for (int k = 0; k <= 64; k++) { double u = k * Math.PI / 32, r = 9.7 + .75 * Math.sin(u * 7 + 1); if (k == 0) i.moveTo(Math.cos(u) * r, Math.sin(u) * r * .94 - .8); else i.lineTo(Math.cos(u) * r, Math.sin(u) * r * .94 - .8); } i.closePath(); Area ice = new Area(i); ice.subtract(new Area(new Ellipse2D.Double(-4.9, -5.2, 9.8, 8.6)));
                    q.setColor(Toys.ROSE); q.fill(ice); q.setColor(new Color(255, 255, 255, 120)); q.setStroke(line(1.5)); q.draw(new Arc2D.Double(-8, -8.4, 16, 15, 112, 46, Arc2D.OPEN)); q.setStroke(line(1.25)); Color[] c = {Toys.WINE, Toys.PEARL, new Color(0x7FA9E6), Toys.HONEY}; double[][] z = {{-6.8, 1.5, .6}, {-4.2, 6, -.5}, {.6, 7.4, .3}, {5.4, 5.2, 1}, {7.6, .6, -.4}, {5.6, -4.6, .8}, {1.4, -7.4, -.2}, {-2.6, -6.9, 1.1}, {3.4, 7.2, -1}}; for (int k = 0; k < z.length; k++) { q.setColor(c[k % 4]); double dx = Math.cos(z[k][2]) * .95, dy = Math.sin(z[k][2]) * .95; q.draw(new Line2D.Double(z[k][0] - dx, z[k][1] - dy, z[k][0] + dx, z[k][1] + dy)); } }); break; }
            case STRAWBERRY: {
                Shape b = path(0, 11, -4.6, 10.6, -10.6, 1.6, -9.6, -3.4, -8.6, -8, -3, -8.4, 0, -6.8, 3, -8.4, 8.6, -8, 9.6, -3.4, 10.6, 1.6, 4.6, 10.6, 0, 11);
                body(g, b, q -> { q.setColor(RED); q.fill(b); q.setColor(SHADE); q.fill(minus(b, new Ellipse2D.Double(-13, -13, 20.5, 25))); q.setColor(new Color(255, 255, 255, 120)); q.fill(new Ellipse2D.Double(-7, -4.8, 3.4, 4.6)); q.setColor(Toys.HONEY); for (double[] z : new double[][]{{-2.6, -2}, {3.2, -2.4}, {6.6, .2}, {-5.4, 2.6}, {.4, 2.2}, {4, 4.4}, {-1.8, 6.4}}) q.fill(new Ellipse2D.Double(z[0] - .55, z[1] - .85, 1.1, 1.7)); });
                Path2D l = new Path2D.Double(); l.moveTo(0, -11.2); double[][] t = {{3.2, -10.6, 7.4, -6.6}, {4.2, -7.2, 3.2, -3.8}, {1, -6.4, 0, -4}, {-1, -6.4, -3.2, -3.8}, {-4.2, -7.2, -7.4, -6.6}, {-3.2, -10.6, 0, -11.2}}; for (double[] k : t) l.quadTo(k[0], k[1], k[2], k[3]); l.closePath(); g.setColor(LEAF); g.fill(l); g.setColor(Toys.INK); g.setStroke(line(1)); g.draw(l); break; }
            case ONIGIRI: {
                Shape b = path(0, -10.5, 4, -10.5, 5.4, -7.2, 7.6, -3, 10, 1.4, 12.4, 5, 11.4, 7.6, 10.2, 10.4, 6, 10, 0, 10, -6, 10, -10.2, 10.4, -11.4, 7.6, -12.4, 5, -10, 1.4, -7.6, -3, -5.4, -7.2, -4, -10.5, 0, -10.5);
                body(g, b, q -> { q.setColor(CREAM); q.fill(b); q.setColor(SHADE); q.fill(minus(b, new Ellipse2D.Double(-17, -17, 28, 30))); q.setColor(new Color(150, 140, 170, 70)); q.setStroke(line(.8)); for (double[] z : new double[][]{{-3, -5}, {1.6, -6}, {-5.4, -.6}, {4.6, -1.6}, {-.4, -2.4}, {7.6, 3.4}, {-8.2, 4}}) q.draw(new Line2D.Double(z[0], z[1], z[0] + 1, z[1] + .7)); Shape n = new RoundRectangle2D.Double(-4.8, 1.6, 9.6, 10, 1.6, 1.6); q.setColor(new Color(0x2F4A45)); q.fill(n); q.setColor(new Color(255, 255, 255, 34)); q.fill(new Rectangle2D.Double(-3.4, 2.4, 2, 8)); q.setColor(Toys.INK); q.setStroke(line(.9)); q.draw(n); }); break; }
            case DANGO: {
                g.setStroke(line(2.7)); g.setColor(Toys.INK); g.draw(new Line2D.Double(0, -10 + 0, 0, 14)); g.setStroke(line(1.2)); g.setColor(DOUGH); g.draw(new Line2D.Double(0, -10, 0, 14)); Color[] c = {new Color(0xA9D08E), CREAM, Toys.ROSE};
                for (int k = 0; k < 3 - bites; k++) { double y = 4.6 - k * 8.2; Shape b = new Ellipse2D.Double(-5.3, y - 4.7, 10.6, 9.4); g.setColor(c[k]); g.fill(b); Area sh = new Area(b); sh.subtract(new Area(new Ellipse2D.Double(-6.8, y - 6.4, 10.8, 10))); g.setColor(SHADE); g.fill(sh); g.setColor(new Color(255, 255, 255, 190)); g.fill(new Ellipse2D.Double(-3.2, y - 3.2, 2.7, 1.6)); g.setStroke(line(1.1)); g.setColor(Toys.INK); g.draw(b); } break; }
            case ICE: {
                Shape cone = path(-6.6, -1, -4, 5, -2, 10, -.7, 14.2, -.4, 15.2, .4, 15.2, .7, 14.2, 2, 10, 4, 5, 6.6, -1, 3, .5, -3, .5, -6.6, -1), ball = path(-8.4, -2.4, -11, -13, -4, -16.6, 0, -16.6, 4, -16.6, 11, -13, 8.4, -2.4, 7.6, .6, 5.4, .4, 4, -1, 2.6, 1.6, .4, 1.4, -.6, -.4, -2, 1.8, -4, 1.4, -4.8, -.6, -6, .8, -8, .4, -8.4, -2.4); Area all = new Area(cone); all.add(new Area(ball));
                body(g, all, q -> { q.setColor(WAFFLE); q.fill(cone); q.setColor(new Color(160, 96, 60, 150)); q.setStroke(line(.7)); for (int k = -3; k < 5; k++) { q.draw(new Line2D.Double(-9, k * 4, 9, k * 4 + 11)); q.draw(new Line2D.Double(9, k * 4, -9, k * 4 + 11)); } q.setColor(Toys.ROSE); q.fill(ball); q.setColor(SHADE); q.fill(minus(ball, new Ellipse2D.Double(-12.5, -20, 19.5, 19.5))); q.setColor(new Color(255, 255, 255, 200)); q.fill(new Ellipse2D.Double(-5.6, -13.4, 3.6, 2.2)); q.setColor(Toys.INK); q.setStroke(line(.9)); q.draw(ball); }); break; }
            case CAKE: {
                Shape b = path(-12, -3.6, -11.6, -4.6, 9, -8.6, 11.4, -7.4, 12, -6.6, 12, 6, 11.6, 7.6, 10.8, 9, -10.6, 9, -11.6, 8.2, -12.2, 7.4, -12, -2, -12, -3.6);
                body(g, b, q -> { q.setColor(new Color(0xF6D79C)); q.fill(b); q.setColor(CREAM); q.fill(path(-13, -1.2, -6, -2.6, 8, -5, 13, -5.4, 13, -12, -13, -12, -13, -1.2)); q.fill(new Rectangle2D.Double(-13, 2, 26, 2.4)); q.setColor(RED); for (double z : new double[]{-8, -2.4, 3.2, 8.6}) q.fill(new Ellipse2D.Double(z - 1.5, 2, 3, 2.3)); q.setColor(SHADE); q.fill(new Rectangle2D.Double(-13, 6.8, 26, 3)); q.setColor(new Color(160, 96, 60, 60)); q.setStroke(line(.8)); q.draw(new Line2D.Double(-12, 1.6, 12, 1.6)); });
                if (bites == 0) { Shape r = path(2.6, -14.8, 5.4, -14.6, 6.8, -9.8, 5.6, -7.8, 4.2, -6.4, 0, -6, -.8, -7.4, -2, -9.6, .2, -14.8, 2.6, -14.8); g.setColor(RED); g.fill(r); g.setColor(new Color(255, 255, 255, 150)); g.fill(new Ellipse2D.Double(.8, -12.4, 1.5, 2.2)); g.setColor(Toys.INK); g.setStroke(line(1)); g.draw(r); } break; }
            case BOBA: {
                double k = bites / (double) of(); g.setStroke(line(3.6)); g.setColor(Toys.INK); g.draw(new Line2D.Double(1.6, 6, 3.6, -16)); g.setStroke(line(1.9)); g.setColor(Toys.ROSE); g.draw(new Line2D.Double(1.6, 6, 3.6, -16));
                Shape c = path(-8.6, -7, -8, 0, -7.2, 8, -6.6, 12.6, -6.4, 14, 6.4, 14, 6.6, 12.6, 7.2, 8, 8, 0, 8.6, -7, 4, -7, -4, -7, -8.6, -7); Shape clip = g.getClip(); g.setColor(new Color(255, 255, 255, 120)); g.fill(c); g.clip(c); double top = -4 + 17 * k; g.setColor(TEA); g.fill(new Rectangle2D.Double(-10, top, 20, 20)); g.setColor(new Color(255, 255, 255, 70)); g.fill(new Rectangle2D.Double(-10, top, 20, 2)); g.setColor(PEARLS); double[][] z = {{-4.4, 11.4}, {0, 12}, {4.2, 11.2}, {-2.2, 8.2}, {2.4, 8.4}, {5.4, 7.6}, {-5.4, 7.4}, {.2, 5.2}}; for (int i = 0; i < z.length - 2 * bites; i++) g.fill(round(z[i][0], z[i][1], 1.75));
                g.setColor(SHADE); g.fill(new Rectangle2D.Double(4.6, -8, 5, 23)); g.setColor(new Color(255, 255, 255, 130)); g.fill(new Rectangle2D.Double(-6, -5, 1.6, 15)); g.setClip(clip); g.setStroke(line(1.15)); g.setColor(Toys.INK); g.draw(c); Shape lid = new RoundRectangle2D.Double(-9.6, -9.4, 19.2, 3, 2.4, 2.4); g.setColor(Toys.PEARL); g.fill(lid); g.setColor(Toys.INK); g.draw(lid); break; }
            default: {
                Shape ear = new Ellipse2D.Double(4.6, -4.4, 9, 9.4); g.setStroke(line(3.6)); g.setColor(Toys.INK); g.draw(ear); g.setStroke(line(1.6)); g.setColor(Toys.ICE); g.draw(ear);
                Shape c = path(-8.6, -7, -8.8, 0, -8.4, 5, -7.2, 8, -6.4, 9.6, 6.4, 9.6, 7.2, 8, 8.4, 5, 8.8, 0, 8.6, -7, 4, -7, -4, -7, -8.6, -7); g.setColor(Toys.ICE); g.fill(c); g.setColor(SHADE); g.fill(minus(c, new Ellipse2D.Double(-15, -14, 20.5, 26))); g.setColor(Toys.WINE); g.fill(Look.heart(-.6, 1.4, .38)); g.setStroke(line(1.15)); g.setColor(Toys.INK); g.draw(c);
                Shape rim = new Ellipse2D.Double(-8.7, -9.4, 17.4, 5); g.setColor(new Color(0x7A4A3A)); g.fill(rim); if (bites < 2) { g.setColor(CREAM); g.fill(new RoundRectangle2D.Double(-5.2, -9.8, 4.2, 3.4, 1.4, 1.4)); g.fill(new RoundRectangle2D.Double(.6, -9.2, 4, 3.2, 1.4, 1.4)); } g.setColor(Toys.INK); g.draw(rim);
                if (lies && steam < 20) { g.setStroke(line(1.2)); for (int i = -1; i < 2; i += 2) { double u = steam * 1.6 + i; Path2D p = new Path2D.Double(); p.moveTo(i * 2.6, -11.5); p.curveTo(i * 2.6 + 2 * Math.sin(u), -13.5, i * 2.6 - 2 * Math.sin(u), -15.5, i * 2.6 + Math.sin(u), -17.6); g.setColor(new Color(255, 255, 255, (int) (190 * Math.min(1, (20 - steam) / 4)))); g.draw(p); } } }
        }
    }
    private static Area minus(Shape a, Shape b) { Area r = new Area(a); r.subtract(new Area(b)); return r; }

    // ------------------------------------------------------------------ giving

    static void give(int kind, Mascot m) {
        if (Focus.on()) return; Food t = new Food(kind); Rectangle a = Cookie.area(m); Point c = Brain.cursorNow(); boolean here = c != null && a.contains(c); t.a = a; double side = m.getAnchor().x < a.getCenterX() ? 1 : -1;
        t.x = Math.max(a.x + 40 * t.s, Math.min(a.x + a.width - 40 * t.s, here ? c.x : m.getAnchor().x + side * 120 * t.s)); t.y = here ? Math.min(c.y, t.floor() - 90 * t.s) : a.y + a.height * .45; t.vy = -150 * t.s; t.touched = t.born;
        synchronized (Toys.all) { int n = 0; for (int i = Toys.all.size() - 1; i >= 0; i--) if (Toys.all.get(i) instanceof Food && ++n >= 5 && Toys.all.get(i).by == null) Toys.all.get(i).leaves = true; }
        Toys.add(t); Toys.tell("gives " + NAMES[kind]);
    }
    static boolean any() { for (Toys.Toy t : Toys.list()) if (t instanceof Food && !t.leaves) return true; return false; }
    /** Nothing but snacks lies around. */
    static boolean only() { for (Toys.Toy t : Toys.list()) if (!(t instanceof Food) && !t.ghost && !t.leaves) return false; return any(); }
    /** For the menu: a size high, in the middle of the point. */
    static void paint(Graphics2D g0, int kind, double x, double y, double k) { Food f = new Food(kind); Graphics2D g = (Graphics2D) g0.create(); g.translate(x, y); g.scale(k, k); g.translate(0, (TOP[kind] - LOW[kind]) / 2); f.shape(g); g.dispose(); }
    static void away() { synchronized (Toys.all) { for (Toys.Toy t : Toys.all) if (t instanceof Food) t.leaves = true; Toys.all.notifyAll(); } }

    private static final Map<Mascot, ArrayDeque<Long>> eaten = new WeakHashMap<Mascot, ArrayDeque<Long>>(); private static long said = 0;
    static synchronized boolean full(Mascot m) { ArrayDeque<Long> q = eaten.get(m); if (q == null) return false; while (!q.isEmpty() && System.currentTimeMillis() - q.peekFirst() > Cookie.FULL_MS) q.pollFirst(); return q.size() >= Cookie.FULL; }
    static synchronized void ate(Mascot m) { ArrayDeque<Long> q = eaten.get(m); if (q == null) eaten.put(m, q = new ArrayDeque<Long>()); q.addLast(System.currentTimeMillis()); }
    /** Would she like it? When she is full she says so, once in a while. */
    static boolean wants(Food t, Mascot m, long now) {
        if (now < t.enough) return false; if (!full(m)) return true;
        if (now - t.touched < 6000 && now - said > 20000 && Notice.hold(m) < 1) { said = now; Brain.later(400, () -> { Day.says(m, "I'm full!", 2); Eyes.glance(m, 900); }); } return false;
    }
}

/** She eats it. */
final class WithFood extends Playing {
    final Food e; WithFood(Food e, long now) { super(e, now); this.e = e; alone = false; }
    static final int EATS = 10, GLAD = 11; private boolean loved, begs; private int base; private long near; private double high;
    @Override double holds() { return up() ? Notice.NOT_NOW : phase == EATS || phase == HAS ? .55 : phase == GLAD ? .7 : .35; }
    @Override double low() { return e.low(); }
    @Override boolean act(Mascot m) { if (phase == EATS && e.bites >= e.of()) return eats(m); if (phase != GLAD) return super.act(m); vx = 0; int f = steps(); if (up()) { hopLook(true); return true; } show(loved ? Acts.HEART : Acts.CHEER, Math.min(loved ? 53 : 47, f)); return f < (loved ? 54 : 48); }
    @Override boolean plays(Mascot m) {
        if (phase == HAS) eat(m); if (phase == EATS) return eats(m); double dx = (e.x - x) / s, h = (floor - e.y) / s;
        if (e.held && e.stolen > 0) { begs(m, dx, h); return true; } begs = false;
        if (e.held) { if (Math.abs(dx) < 42 && h > 34 && h < 104 && now - e.touched < 400 && !up() && now - e.born > 900) { takes(m, dx); return true; } if (h > 34 && h < 118 && !up()) { if (to(m, e.x, 7)) face(m, e.x); eyes = Math.abs(vx) < s; } else watch(m); return true; }
        if (up()) { hopLook(false); return true; }
        if (e.rested == 0) { if (Math.abs(dx) < 19 && h > 44 && h < 100 && e.vy > 0) { m.setLookRight(dx > 0); chest(m); eat(m); show(Acts.HOLD); Toys.tell("catches"); return true; } double tx = e.x + e.vx * .3; if (to(m, tx, 10)) { face(m, e.x); show(Acts.HOLD); eyes = h > 90; } return true; }
        eyes = false; reach(m); return true;
    }
    /** Hers is in the hand of the user: she runs after it with her arms up, and has it back when it stays low for a moment. */
    private void begs(Mascot m, double dx, double h) {
        if (Math.abs(dx) > 48 || h > 118 || now - e.stolen < 1600) near = now; else if (now - near > 450 && !up()) { takes(m, dx); return; }
        if (up()) { hopLook(false); return; }
        if (!begs || Math.abs(dx) > 46) { begs = to(m, e.x, 10); if (!begs) return; next(); }
        face(m, e.x); int k = steps() % 28; if (k == 20) { hop(20); hopLook(false); } else show(Acts.RAISE, steps() < 6 ? steps() : 5);
    }
    private void takes(Mascot m, double dx) { e.held = false; m.setLookRight(dx > 0); chest(m); eat(m); show(Acts.HOLD); Toys.tell("takes"); }
    private void eat(Mascot m) { phase = EATS; base = e.bites; next(); if (e.stolen > 0) { e.stolen = 0; Mood.feel(m, "shares"); } }
    private boolean eats(Mascot m) {
        int f = steps(), wait = 12, bite = e.drink() ? 14 : 13, chew = e.drink() ? 22 : 25, k = f - wait, round = bite + chew; vx = 0; eyes = false;
        if (k < 0) { e.lift = 0; show(Acts.HOLD); return true; }
        int n = base + k / round, in = k % round; double up = in < bite ? Acts.ease(in / 7.0) : 1 - Acts.ease((in - bite) / 6.0);
        if (in == 0) high = e.toMouth(); e.lift = up * high;
        if (e.drink()) { if (in < 5) show(Acts.HOLD); else show(Acts.CHEW, (in - 5) % 12); } else if (in < bite) show(Acts.BITE, Math.min(7, in * 8 / bite)); else show(Acts.CHEW, (in - bite) % 12);
        if (in == 8 && e.bites <= n) { e.bites = n + 1; Sounds.play(e.drink() ? Sounds.SLURP : Sounds.MUNCH, .5); Toys.tell("bite " + e.bites); }
        if (e.bites < e.of() || in < bite) return true;
        if (!e.drink() || in >= round - 1) synchronized (Toys.all) { e.by = e.was = null; e.leaves = true; e.fade = 0; }
        if (in < round - 1) return true;
        Food.ate(m); loved = Wish.got(m, Food.NAMES[e.kind]); if (!loved) { Mood.feel(m, "snack"); loved = Brain.rnd.nextInt(3) == 0; } Diary.count("snack"); Toys.tell("eaten"); phase = GLAD; next(); return true;
    }
}

/** She thinks of something she would like now: a small bubble with a picture of it. If she gets it she is very happy; if not, she forgets it. */
final class Wish extends Moment {
    private static final long LASTS = 12 * 60000L; private static volatile String what = null, says = ""; private static volatile Toys.Toy icon; private static long until, next, again; private static volatile Mascot who;
    static String word(Mascot m) { return what == null || who != m ? null : "Wants " + says; }
    static boolean wants(String name) { return name.equals(what); }

    static void tick(Mascot m, Brain.Life l, long now) {
        if (what != null) {
            if (!Cfg.on("Wishes") || Brain.left(who)) { what = null; return; }
            if (now > until) { what = null; Mood.feel(m, "ignored"); Toys.tell("forgets her wish"); return; }
            if (who == m && now > again && !Brain.quiet() && !m.isDragging() && !Desktop.foregroundFullscreen() && !Acts.plays(m) && Notice.hold(m) < .5) { again = now + 80000 + Brain.rnd.nextInt(50000); Toys.add(new Wish(m)); Eyes.glance(m, 2200); }
            return;
        }
        if (next == 0) next = now + 6 * 60000L; if (now < next || !Cfg.on("Wishes") || Brain.quiet() || l.sulking() || Desktop.idleMillis() > 120000) return;
        next = now + 25 * 60000L + Brain.rnd.nextInt(20 * 60000); int h = Day.hour(); boolean meal = h == 12 || h == 18 || h == 19;
        if (l.boredom > 45 && !meal) { int k = Brain.rnd.nextInt(3); wish(m, Toys.NAMES[k], new String[]{"to play ball", "a balloon", "a paper plane"}[k], k == 0 ? new Ball() : k == 1 ? new Balloon() : new Plane()); return; }
        if (Food.full(m)) return; int k = Weather.hot() ? Brain.rnd.nextBoolean() ? Food.ICE : Food.BOBA : Weather.cold() ? Food.COCOA : Weather.wet() && Brain.rnd.nextBoolean() ? Food.COCOA : meal && Brain.rnd.nextBoolean() ? Food.ONIGIRI : Brain.rnd.nextInt(Food.NAMES.length); food(m, k);
    }
    static void food(Mascot m, int k) { wish(m, Food.NAMES[k], Food.WANTS[k], new Food(k)); }
    static void wish(Mascot m, String name, String words, Toys.Toy pic) { says = words; icon = pic; who = m; until = System.currentTimeMillis() + LASTS; again = 0; what = name; Toys.tell("wants " + name); }
    /** Was it that? */
    static boolean got(Mascot m, String name) { if (m == null || who != m || !name.equals(what)) return false; what = null; next = System.currentTimeMillis() + 25 * 60000L; Mood.feel(m, "wish"); Toys.tell("wish came true"); return true; }

    final Mascot m; final Toys.Toy pic = icon; Wish(Mascot m) { super(m.getAnchor().x, m.getAnchor().y - 150 * Toys.size(), Cookie.area(m), 8); this.m = m; }
    double half() { return 27; }
    void fly(double dt) {
        super.fly(dt); if (what == null || m.isDragging()) age = Math.max(age, life - .25); String b = Brain.behaviorName(m); double top = b.equals("LieDown") || b.equals("Doze") || b.startsWith("Crawl") ? 56 : b.startsWith("Sit") && !b.contains("Face") ? 88 : 122; Point p = m.getAnchor(); boolean right = p.x < a.x + a.width - 90 * s;
        double tx = p.x + (right ? 44 : -44) * s, ty = Math.max(a.y + 30 * s, p.y - (top + 22) * s), k = age < .1 ? 1 : 1 - Math.exp(-14 * dt); x += (tx - x) * k; y += (ty - y) * k; side = right ? 1 : -1;
    }
    private int side = 1;
    double[] look() { double p = Math.min(1, age * 5), q = Math.min(1, (life - age) * 5); return new double[]{Math.round(p * 20), Math.round(Math.max(0, q) * 20), side, Math.round(Math.sin(age * 2.4) * 6)}; }
    void shape(Graphics2D g) {
        double p = Math.min(1, age * 5), q = Math.max(0, Math.min(1, (life - age) * 5)), k = Math.min(p, q); if (k <= .02) return; k = k < 1 ? k * (1.35 - .35 * k) : 1; g.translate(0, Math.sin(age * 2.4)); g.scale(k * side, k); g.setStroke(new BasicStroke(1.15f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Area c = new Area(new Ellipse2D.Double(-17, -15, 34, 28)); for (double[] z : new double[][]{{-13, -6, 9}, {-3, -13, 10}, {10, -10, 9.5}, {15, 1, 8}, {7, 9, 8.5}, {-6, 9, 9}, {-15, 4, 7.5}}) c.add(new Area(new Ellipse2D.Double(z[0] - z[2], z[1] - z[2], 2 * z[2], 2 * z[2])));
        g.setColor(Toys.PEARL); g.fill(c); Area sh = new Area(c); sh.subtract(new Area(new Ellipse2D.Double(-26, -27, 46, 42))); g.setColor(new Color(58, 40, 96, 26)); g.fill(sh); g.setColor(Toys.INK); g.draw(c);
        for (double[] z : new double[][]{{-17.5, 18, 3.3}, {-22.4, 23, 1.9}}) { Shape o = new Ellipse2D.Double(z[0] - z[2], z[1] - z[2], 2 * z[2], 2 * z[2]); g.setColor(Toys.PEARL); g.fill(o); g.setColor(Toys.INK); g.draw(o); }
        g.scale(side * .82, .82); g.translate(0, -1.5); pic.shape(g);
    }
}
