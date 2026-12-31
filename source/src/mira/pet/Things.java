package mira.pet;

import mira.engine.Mascot;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;

/** The toys themselves: how they look and how they move. In the colours and the outline of her pictures. */
final class Ball extends Toys.Toy {
    static final double R = 12.5, G = 1250, BOUNCE = .77;
    double squash, squashing; boolean side; int rally; boolean thrown;
    double half() { return R * 1.42; }
    double[] look() { return new double[]{Math.round(angle * 60), Math.round(squash * 60), side ? 1 : 0}; }
    void grabbed() { squash = .10; side = false; spin = 0; }
    void dropped() { thrown = true; spin = vx / (R * s) * .4; }
    void moved(Point c, double dt) { super.moved(c, dt); y = Math.min(y, floor() - R * s); squash += (.06 - squash) * Math.min(1, dt * 12); }
    /** One step of the way: {x, y, vx, vy}. How hard it hit: 0 nothing, > 0 the floor, < 0 a wall. */
    static double go(double[] b, double dt, Rectangle a, double s) {
        double r = R * s, hit = 0; b[3] += G * s * dt; b[0] += b[2] * dt; b[1] += b[3] * dt; double k = Math.exp(-.12 * dt); b[2] *= k; b[3] *= k;
        if (b[0] < a.x + r) { b[0] = a.x + r; hit = -Math.abs(b[2]); b[2] = Math.abs(b[2]) * .82; }
        if (b[0] > a.x + a.width - r) { b[0] = a.x + a.width - r; hit = -Math.abs(b[2]); b[2] = -Math.abs(b[2]) * .82; }
        if (b[1] < a.y + r && b[3] < 0) { b[1] = a.y + r; b[3] *= -.6; }
        if (b[1] > a.y + a.height - r) { b[1] = a.y + a.height - r; hit = b[3]; b[3] = b[3] > 70 * s ? -b[3] * BOUNCE : 0; if (b[3] == 0) b[2] *= Math.exp(-.75 * dt); else b[2] *= .97; }
        return hit;
    }
    void fly(double dt) {
        if (rested > 0) return;
        double[] b = {x, y, vx, vy}; double hit = go(b, dt, a, s); x = b[0]; y = b[1]; vx = b[2]; vy = b[3];
        boolean on = y >= floor() - R * s - .5 && vy == 0;
        if (Math.abs(hit) > 90 * s) { squash = Math.max(squash, Math.min(.30, Math.abs(hit) / (3400 * s))); squashing = 0; side = hit < 0; if (Math.abs(hit) > 170 * s) sound(Sounds.BOING, Math.abs(hit) / (1100 * s)); }
        if (on) spin = vx / (R * s); else spin *= Math.exp(-.3 * dt);
        if (hit > 0) spin = spin * .4 + vx / (R * s) * .6;
        angle += spin * dt; squashing += (-900 * squash - 26 * squashing) * dt; squash += squashing * dt;
        if (on && Math.abs(vx) < 5 * s && Math.abs(squash) < .01) { vx = spin = squash = 0; rested = System.currentTimeMillis(); thrown = false; rally = 0; }
    }
    void place(Graphics2D g) { double q = squash; if (side) g.scale(1 - q, 1 + q * .7); else { g.translate(0, q * R); g.scale(1 + q * .7, 1 - q); } shape(g); }
    void shape(Graphics2D g) {
        Shape disc = new Ellipse2D.Double(-R, -R, 2 * R, 2 * R); g.setColor(Toys.PEARL); g.fill(disc);
        double px = Math.cos(angle - 1) * R * .34, py = Math.sin(angle - 1) * R * .34; Color[] c = {Toys.WINE, Toys.ICE, Toys.ROSE};
        for (int i = 0; i < 3; i++) {
            double u = angle + i * Math.PI * 2 / 3, v = u + Math.PI / 3; Path2D p = new Path2D.Double(); p.moveTo(px, py);
            p.quadTo(px * .5 + Math.cos(u - .42) * R * .62, py * .5 + Math.sin(u - .42) * R * .62, Math.cos(u) * R, Math.sin(u) * R); p.append(new Arc2D.Double(-R, -R, 2 * R, 2 * R, -Math.toDegrees(u), -60, Arc2D.OPEN), true);
            p.quadTo(px * .5 + Math.cos(v - .42) * R * .62, py * .5 + Math.sin(v - .42) * R * .62, px, py); p.closePath(); g.setColor(c[i]); g.fill(p);
            g.setColor(new Color(46, 32, 66, 120)); Stroke was = g.getStroke(); g.setStroke(new BasicStroke(.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(p); g.setStroke(was);
        }
        g.setColor(Toys.PEARL); g.fill(new Ellipse2D.Double(px - 2.3, py - 2.3, 4.6, 4.6)); g.setColor(new Color(46, 32, 66, 120)); g.draw(new Ellipse2D.Double(px - 2.3, py - 2.3, 4.6, 4.6));
        Look.shade(g, disc, R); g.setColor(Toys.INK); g.draw(disc);
    }
}

/** What all of them have in common: soft shade below, a light spot above, as on her hair beads and shoes. */
final class Look {
    private Look() {}
    static void shade(Graphics2D g, Shape disc, double r) {
        Area a = new Area(disc); a.subtract(new Area(new Ellipse2D.Double(-r * 1.28, -r * 1.34, r * 2.2, r * 2.2))); g.setColor(new Color(58, 40, 96, 52)); g.fill(a);
        AffineTransform t = g.getTransform(); g.translate(-r * .46, -r * .52); g.rotate(-.7); g.setColor(new Color(255, 255, 255, 225)); g.fill(new Ellipse2D.Double(-r * .23, -r * .11, r * .46, r * .22)); g.fill(new Ellipse2D.Double(-r * .44, -r * .08, r * .13, r * .13)); g.setTransform(t);
    }
    static Path2D heart(double x, double y, double k) { Path2D q = new Path2D.Double(); q.moveTo(x, y + 8.5 * k); q.curveTo(x - 4 * k, y + 4.8 * k, x - 9.4 * k, y + 1.4 * k, x - 9.4 * k, y - 3.2 * k); q.curveTo(x - 9.4 * k, y - 7 * k, x - 6.8 * k, y - 9 * k, x - 4.4 * k, y - 9 * k); q.curveTo(x - 2.2 * k, y - 9 * k, x - .7 * k, y - 7.6 * k, x, y - 5.9 * k); q.curveTo(x + .7 * k, y - 7.6 * k, x + 2.2 * k, y - 9 * k, x + 4.4 * k, y - 9 * k); q.curveTo(x + 6.8 * k, y - 9 * k, x + 9.4 * k, y - 7 * k, x + 9.4 * k, y - 3.2 * k); q.curveTo(x + 9.4 * k, y + 1.4 * k, x + 4 * k, y + 4.8 * k, x, y + 8.5 * k); q.closePath(); return q; }
    /** A star with round corners. */
    static Shape star(double r, double turn) { Path2D p = new Path2D.Double(); for (int i = 0; i < 10; i++) { double q = i % 2 == 0 ? r : r * .56, u = turn - Math.PI / 2 + i * Math.PI / 5; if (i == 0) p.moveTo(Math.cos(u) * q, Math.sin(u) * q); else p.lineTo(Math.cos(u) * q, Math.sin(u) * q); } p.closePath(); Area a = new Area(p); a.add(new Area(new BasicStroke((float) (r * .3), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(p))); return a; }
    static void words(Graphics2D g, String n, double y, float size, Color c) { g.setFont(Skin.title(13).deriveFont(size)); java.awt.font.GlyphVector v = g.getFont().createGlyphVector(g.getFontRenderContext(), n); Rectangle2D r = v.getVisualBounds(); Shape o = v.getOutline((float) -r.getCenterX(), (float) (y - r.getCenterY())); if (c != null) { g.setColor(c); g.fill(o); return; } Stroke was = g.getStroke(); g.setColor(Toys.INK); g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(o); g.setStroke(was); g.setColor(Color.WHITE); g.fill(o); }
}

/** A string: points that hang on each other. */
final class Cord {
    final double[] x, y, ox, oy; final double each;
    Cord(int n, double each, double px, double py) { x = new double[n]; y = new double[n]; ox = new double[n]; oy = new double[n]; this.each = each; for (int i = 0; i < n; i++) { x[i] = ox[i] = px; y[i] = oy[i] = py + i * each; } }
    void step(double px, double py, double dt, double g, double drag, double end, Rectangle a) {
        double k = Math.exp(-drag * dt); for (int i = 1; i < x.length; i++) { double nx = x[i] + (x[i] - ox[i]) * k, ny = y[i] + (y[i] - oy[i]) * k + g * dt * dt; ox[i] = x[i]; oy[i] = y[i]; x[i] = nx; y[i] = ny; }
        for (int n = 0; n < 8; n++) { x[0] = px; y[0] = py; for (int i = 1; i < x.length; i++) { double dx = x[i] - x[i - 1], dy = y[i] - y[i - 1], d = Math.hypot(dx, dy); if (d < 1e-6 || d < each && i < x.length - 1 && d > each * .6) continue; double e = (d - each) / d, w = i == 1 ? 1 : i == x.length - 1 ? end : .5; x[i] -= dx * e * w; y[i] -= dy * e * w; if (i > 1) { x[i - 1] += dx * e * (1 - w); y[i - 1] += dy * e * (1 - w); } } }
        if (a != null) for (int i = 1; i < x.length; i++) if (y[i] > a.y + a.height - 1) { y[i] = a.y + a.height - 1; ox[i] = x[i] - (x[i] - ox[i]) * .6; }
    }
    void draw(Graphics2D g, double mx, double my, double s) { Path2D p = new Path2D.Double(); p.moveTo((x[0] - mx) / s, (y[0] - my) / s); for (int i = 1; i < x.length - 1; i++) p.quadTo((x[i] - mx) / s, (y[i] - my) / s, ((x[i] + x[i + 1]) / 2 - mx) / s, ((y[i] + y[i + 1]) / 2 - my) / s); int e = x.length - 1; p.lineTo((x[e] - mx) / s, (y[e] - my) / s); g.draw(p); }
}

final class Balloon extends Toys.Toy {
    static final double R = 17, RY = 20, TAIL = 40;
    Cord cord; int hits; long bumped; double puff, puffing; double wind;
    double half() { return 47; } double my() { return y + 25 * s; }
    double[] look() { return new double[]{Math.round(cord == null ? 0 : (cord.x[7] - x) * 4), Math.round(cord == null ? 0 : (cord.x[4] - x) * 4), cord == null ? 0 : Math.round((cord.y[7] - y) * 4), hits, Math.round(angle * 80), Math.round(puff * 80)}; }
    void dropped() { double v = Math.hypot(vx, vy), most = 420 * s; if (v > most) { vx *= most / v; vy *= most / v; } }
    void moved(Point c, double dt) { super.moved(c, dt); y = Math.min(y, floor() - RY * s); string(dt); }
    private void string(double dt) { if (cord == null) cord = new Cord(8, TAIL / 7 * s, x, y + RY * s); cord.step(x - Math.sin(angle) * RY * s, y + (RY + 2) * s, dt, 700 * s, 3, .5, a); }
    /** She taps it: away from there and up. */
    void tap(double dx, double dy) { long now = System.currentTimeMillis(); if (now - bumped < 260) return; bumped = now; rested = 0; hits++; vx += dx; vy = dy; puff = .12; puffing = 0; sound(Sounds.TAP, .7); Toys.tell("tap she " + hits); if (hits > 1 && hits % 10 == 0) Toys.add(new Spark(x, y, a, 7)); }
    void fly(double dt) {
        if (rested > 0) return; long now = System.currentTimeMillis(); wind += dt; vy += 118 * s * dt; vx += Math.sin(wind * 1.3) * 9 * s * dt; double k = Math.exp(-1.75 * dt); vx *= k; vy *= k; x += vx * dt; y += vy * dt;
        if (x < a.x + R * s) { x = a.x + R * s; vx = Math.abs(vx) * .7; } if (x > a.x + a.width - R * s) { x = a.x + a.width - R * s; vx = -Math.abs(vx) * .7; } if (y < a.y + RY * s) { y = a.y + RY * s; vy = Math.abs(vy) * .5; }
        boolean on = false; if (y > floor() - RY * s) { y = floor() - RY * s; on = true; if (hits > 0) end(); vy = vy > 40 * s ? -vy * .35 : 0; vx *= Math.exp(-2 * dt); }
        angle += (Math.max(-.35, Math.min(.35, vx / (380 * s))) - angle) * Math.min(1, dt * 5); puffing += (-420 * puff - 17 * puffing) * dt; puff += puffing * dt; string(dt);
        if (on && Math.hypot(vx, vy) < 3 * s && Math.abs(puff) < .01 && now - touched > 2500) { rested = now; vx = vy = 0; }
    }
    /** It touched the floor. */
    private void end() {
        final int n = hits; hits = 0; Toys.tell("rally " + n); if (n < 3) return; final boolean best = n > Cfg.i("BestBalloon"); if (best) Cfg.set("BestBalloon", "" + n);
        Toys.all.add(new Word(best ? "New record: " + n : n + " in a row", x, floor() - 150 * s, a, best ? 2.2 : 1.4)); if (best) { sound(Sounds.DING, .8); Brain.later(0, Cfg::store); }
    }
    void place(Graphics2D g) { g.translate(0, -25); if (cord != null) { g.setColor(Toys.INK); Stroke was = g.getStroke(); g.setStroke(new BasicStroke(.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); cord.draw(g, x, y, s); g.setStroke(was); } g.rotate(angle); g.scale(1 + puff, 1 - puff); shape(g); }
    void shape(Graphics2D g) {
        Path2D k = new Path2D.Double(); k.moveTo(0, RY - .5); k.lineTo(-3.1, RY + 4); k.quadTo(0, RY + 2.8, 3.1, RY + 4); k.closePath(); g.setColor(new Color(0xE07F9C)); g.fill(k); g.setColor(Toys.INK); g.draw(k);
        Path2D b = new Path2D.Double(); b.moveTo(0, RY); b.curveTo(-9, RY - 3, -R, 6, -R, -4); b.curveTo(-R, -14, -9.5, -RY, 0, -RY); b.curveTo(9.5, -RY, R, -14, R, -4); b.curveTo(R, 6, 9, RY - 3, 0, RY); b.closePath();
        g.setColor(Toys.ROSE); g.fill(b); Look.shade(g, b, R * 1.08);
        if (hits > 0) Look.words(g, "" + hits, -1.5, hits > 99 ? 12 : 16, new Color(0x8E2C48)); else { g.setColor(new Color(0xEE86A4)); g.fill(Look.heart(0, -1, .72)); }
        g.setColor(Toys.INK); g.draw(b);
    }
}

final class Plane extends Toys.Toy {
    static final double L = 17, G = 430, V = 235;
    /** v: how fast, up: which way it points (up is positive), way: 1 right, -1 left, turn: goes over to the other side when it flies a turn. */
    double v, up, turn = 1; int way = 1; boolean flies;
    double half() { return 21; }
    double[] look() { return new double[]{Math.round(up * 60), Math.round(turn * 30), way}; }
    void grabbed() { flies = false; }
    void moved(Point c, double dt) { double ox = x; super.moved(c, dt); y = Math.min(y, floor() - 6 * s); double d = x - ox; if (Math.abs(d) > 1.5) way = d > 0 ? 1 : -1; turn += (way - turn) * Math.min(1, dt * 14); up += (.12 - up) * Math.min(1, dt * 10); }
    void dropped() { launch(vx, vy); }
    void launch(double fx, double fy) { v = Math.max(60 * s, Math.min(720 * s, Math.hypot(fx, fy))); if (Math.abs(fx) > 20 * s) way = fx > 0 ? 1 : -1; up = Math.max(-1.2, Math.min(1.2, Math.atan2(-fy, Math.abs(fx) + 1))); flies = true; rested = 0; sound(Sounds.WHOOSH, Math.min(1, v / (600 * s))); }
    void first() { way = x < a.getCenterX() ? 1 : -1; turn = way; launch(way * 260 * s, -60 * s); }
    void fly(double dt) {
        if (rested > 0) return; turn += (way - turn) * Math.min(1, dt * 7);
        if (!flies) { vy += 500 * s * dt; vx *= Math.exp(-3 * dt); x += vx * dt; y += vy * dt; double in = Math.max(a.x + 20 * s, Math.min(a.x + a.width - 20 * s, x)); if (in != x) { vx = 0; x += (in - x) * Math.min(1, dt * 9) + Math.signum(in - x) * Math.min(Math.abs(in - x), 20 * s * dt); } up *= Math.exp(-6 * dt); if (y >= floor() - 6 * s) { y = floor() - 6 * s; vy = 0; if (Math.abs(vx) < 4 * s && Math.abs(up) < .02 && Math.abs(turn - way) < .03) { up = 0; turn = way; rested = System.currentTimeMillis(); } } return; }
        double lift = G / (V * V * s) * v * v; v += (-G * s * Math.sin(up) - G / (7.0 * V * V * s) * v * v) * dt; v = Math.max(45 * s, v); up += (lift - G * s * Math.cos(up)) / v * dt; up -= up * .55 * dt;                    // it wants to glide: a fast one climbs first, a slow one dips
        if (up > 2.2) { up = Math.PI - up; way = -way; turn = -turn; }
        x += way * v * Math.cos(up) * dt; y -= v * Math.sin(up) * dt; double r = 14 * s;
        if (x < a.x + r && way < 0 || x > a.x + a.width - r && way > 0) { way = -way; v *= .9; x = Math.max(a.x + r, Math.min(a.x + a.width - r, x)); sound(Sounds.TAP, .3); }                      // turns before the edge
        if (y < a.y + r) { y = a.y + r; up = Math.min(up, -.15); }
        if (y > floor() - 6 * s) { y = floor() - 6 * s; if (up < -.5 && v > 300 * s) { up = .5; v *= .45; } else { flies = false; vx = way * v * .8; vy = 0; } }
    }
    void inHands(Graphics2D g, boolean right) { double t = turn, u = up; int w = way; turn = way = right ? 1 : -1; up = .28; place(g); turn = t; up = u; way = w; }
    void place(Graphics2D g) { double k = Math.abs(turn) < .12 ? Math.signum(turn == 0 ? 1 : turn) * .12 : turn; g.scale(k, 1); g.rotate(-up); shape(g); }
    void shape(Graphics2D g) {
        Path2D far = new Path2D.Double(), keel = new Path2D.Double(), near = new Path2D.Double();
        far.moveTo(L, -.5); far.lineTo(-13, -11.5); far.lineTo(-9.5, -2.5); far.closePath(); keel.moveTo(L, -.5); keel.lineTo(-9.5, -2.5); keel.lineTo(-10.5, 6.3); keel.closePath(); near.moveTo(L, -.5); near.lineTo(-17, -3.4); near.lineTo(-6.5, 2.6); near.closePath();
        g.setColor(Toys.ICE); g.fill(far); g.setColor(Toys.INK); g.draw(far); g.setColor(Toys.LILAC); g.fill(keel); g.setColor(Toys.INK); g.draw(keel); g.setColor(Color.WHITE); g.fill(near); g.setColor(Toys.INK); g.draw(near);
        g.setColor(Toys.WINE); g.fill(Look.heart(-6.4, -1.2, .17));
    }
}

/** Hangs on the mouse while it is held; let go, it lies on the floor with its string. */
final class Star extends Toys.Toy {
    static final double R = 9.5, LONG = 84; static final int N = 12;
    final Cord cord = new Cord(N, LONG / (N - 1) * s, 0, 0); double hx, hy; boolean placed; long caught; Mascot by2; double px, py; int count;
    double half() { return LONG + 16; } double mx() { return hx; } double my() { return hy + 12 * s; }
    double[] look() { double[] d = new double[2 * N + 2]; for (int i = 0; i < N; i++) { d[2 * i] = Math.round((cord.x[i] - hx) * 4); d[2 * i + 1] = Math.round((cord.y[i] - hy) * 4); } d[2 * N] = Math.round(angle * 40); d[2 * N + 1] = held ? 1 : 0; return d; }
    /** It hangs on the mouse from the beginning; a click puts it down. */
    void first() { held = true; Point c = Brain.cursorNow(); hx = c == null ? x : c.x; hy = c == null ? y : c.y; start(); }
    boolean wasDown = true;
    /** A click puts it down. */
    boolean clicked(boolean down) { boolean c = down && !wasDown; wasDown = down; return c; }
    void start() { for (int i = 0; i < N; i++) { cord.x[i] = cord.ox[i] = hx + (i % 2) * .3; cord.y[i] = cord.oy[i] = hy + i * cord.each * .5; } placed = true; }
    void grabbed() { wasDown = true; }
    void moved(Point c, double dt) { hx = c.x; hy = c.y; rope(dt); }
    void dropped() { }
    private void rope(double dt) {
        if (!placed) start(); int n = Math.max(1, (int) Math.ceil(dt / .008));
        for (int i = 0; i < n; i++) { cord.step(hx, hy, dt / n, 1500 * s, held ? .9 : 3, .12, a); int e = N - 1; if (caught > System.currentTimeMillis() && by2 != null) { cord.x[e] = cord.ox[e] = px; cord.y[e] = cord.oy[e] = py; } if (cord.y[e] > floor() - R * s) { cord.y[e] = floor() - R * s; cord.ox[e] = cord.x[e] - (cord.x[e] - cord.ox[e]) * .8; } }
        double ox = x; x = cord.x[N - 1]; y = cord.y[N - 1]; vx += ((x - ox) / Math.max(.004, dt) - vx) * .3; angle += (Math.max(-.7, Math.min(.7, Math.atan2(cord.x[N - 2] - x, y - cord.y[N - 2]))) * .8 - angle) * Math.min(1, dt * 14);
    }
    void fly(double dt) {
        if (rested > 0) return; vy = Math.min(900 * s, vy + 1400 * s * dt); hy += vy * dt; if (hy > floor() - 3 * s) { hy = floor() - 3 * s; vy = 0; } rope(dt);
        double m = 0; for (int i = 0; i < N; i++) m = Math.max(m, Math.hypot(cord.x[i] - cord.ox[i], cord.y[i] - cord.oy[i])); if (vy == 0 && (m < .06 || System.currentTimeMillis() - touched > 5000)) { rested = System.currentTimeMillis(); angle = 0; }
    }
    void place(Graphics2D g) {
        g.translate(0, -12); g.setColor(Toys.WINE); cord.draw(g, hx, hy, s); AffineTransform t = g.getTransform();
        g.setColor(Toys.WINE); g.fill(new Ellipse2D.Double(-3.6, -3.6, 7.2, 7.2)); g.setColor(Toys.INK); g.draw(new Ellipse2D.Double(-3.6, -3.6, 7.2, 7.2)); g.setColor(new Color(255, 255, 255, 200)); g.fill(new Ellipse2D.Double(-2, -2.2, 1.8, 1.4));
        g.translate((x - hx) / s, (y - hy) / s); g.rotate(angle); shape(g); g.setTransform(t);
    }
    void shape(Graphics2D g) {
        Shape q = Look.star(R * .86, 0); g.setColor(Toys.HONEY); g.fill(q); Area d = new Area(q); d.subtract(new Area(new Ellipse2D.Double(-R * 1.5, -R * 1.7, R * 2.6, R * 2.5))); g.setColor(new Color(214, 120, 60, 90)); g.fill(d); g.setColor(Toys.INK); g.draw(q);
        g.fill(new Ellipse2D.Double(-3.4, -1, 1.7, 2.3)); g.fill(new Ellipse2D.Double(1.7, -1, 1.7, 2.3)); Stroke was = g.getStroke(); g.setStroke(new BasicStroke(.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(new Arc2D.Double(-1.3, .6, 2.6, 2.2, 200, 140, Arc2D.OPEN)); g.setStroke(was);
        g.setColor(new Color(240, 110, 120, 130)); g.fill(new Ellipse2D.Double(-5.4, 1.3, 2.4, 1.4)); g.fill(new Ellipse2D.Double(3, 1.3, 2.4, 1.4));
    }
}

/** The bottle with the bubbles: move it about to blow some, or just click it. */
final class Bottle extends Toys.Toy {
    double due, mine; long blowing = System.currentTimeMillis() + 1800;
    double half() { return 24; }
    double[] look() { return new double[]{Math.round(angle * 60)}; }
    void grabbed() { mine = 0; blowing = System.currentTimeMillis() + 500; }
    void dropped() { vx *= .4; vy *= .4; blowing = Math.max(blowing, System.currentTimeMillis() + 900); }
    void moved(Point c, double dt) { double ox = x, oy = y; super.moved(c, dt); y = Math.min(y, floor() - 13 * s); double d = Math.hypot(x - ox, y - oy); mine += d; angle += (Math.max(-.5, Math.min(.5, (x - ox) / Math.max(.004, dt) / (900 * s))) - angle) * Math.min(1, dt * 9); if (d > 1.2) blow(dt, (x - ox) / Math.max(.004, dt) * .25, 14); }
    private void blow(double dt, double push, double many) {
        due -= dt * many; if (due > 0) return; due = 1; int n = 0; for (Toys.Toy t : Toys.all) if (t instanceof Bubble) n++; if (n >= 16) return;
        Bubble b = new Bubble(); b.a = a; b.x = x + (9 + 4 * Brain.rnd.nextDouble()) * s; b.y = y - 20 * s; b.vx = push + (Brain.rnd.nextDouble() - .5) * 120 * s; b.vy = -(30 + 80 * Brain.rnd.nextDouble()) * s; Toys.all.add(b); sound(Sounds.BLOB, .25);
    }
    void fly(double dt) {
        long now = System.currentTimeMillis(); if (now < blowing) { rested = 0; blow(dt, 0, 9); } if (rested > 0) return;
        vy += 1300 * s * dt; x += vx * dt; y += vy * dt; if (y > floor() - 13 * s) { y = floor() - 13 * s; vy = vy > 120 * s ? -vy * .25 : 0; vx *= Math.exp(-9 * dt); } if (x < a.x + 12 * s || x > a.x + a.width - 12 * s) { vx = -vx * .4; x = Math.max(a.x + 12 * s, Math.min(a.x + a.width - 12 * s, x)); }
        angle *= Math.exp(-9 * dt); if (vy == 0 && Math.abs(vx) < 3 * s && Math.abs(angle) < .01 && now > blowing) { angle = 0; rested = now; }
    }
    void place(Graphics2D g) { g.rotate(angle, 0, 13); shape(g); }
    void shape(Graphics2D g) {
        g.setColor(Toys.WINE); Stroke was = g.getStroke(); g.setStroke(new BasicStroke(2.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(Toys.INK); g.draw(new Line2D.Double(2, -7, 8, -15)); g.draw(new Ellipse2D.Double(6.6, -22.4, 7.4, 7.4)); g.setStroke(new BasicStroke(1.05f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(Toys.HONEY); g.draw(new Line2D.Double(2, -7, 8, -15)); g.draw(new Ellipse2D.Double(6.6, -22.4, 7.4, 7.4)); g.setColor(new Color(190, 225, 250, 120)); g.fill(new Ellipse2D.Double(7.3, -21.7, 6, 6)); g.setStroke(was);
        Shape neck = new RoundRectangle2D.Double(-4.6, -9.5, 9.2, 6, 2.4, 2.4), b = new RoundRectangle2D.Double(-8.5, -5.5, 17, 18.5, 8, 8); g.setColor(Toys.WINE); g.fill(neck); g.setColor(Toys.INK); g.draw(neck); g.setColor(Toys.ICE); g.fill(b); Area d = new Area(b); d.subtract(new Area(new Ellipse2D.Double(-15, -16, 21, 27))); g.setColor(new Color(58, 40, 96, 46)); g.fill(d);
        g.setColor(Toys.PEARL); g.fill(new RoundRectangle2D.Double(-6, -.6, 12, 9, 3.4, 3.4)); g.setColor(Toys.WINE); g.fill(Look.heart(0, 4.2, .33)); g.setColor(new Color(255, 255, 255, 220)); g.fill(new Ellipse2D.Double(-6.6, -4, 2.2, 1.6)); g.setColor(Toys.INK); g.draw(b);
    }
}

final class Bubble extends Toys.Toy {
    final double r = 5.5 + 7.5 * Math.pow(Brain.rnd.nextDouble(), 1.5), phase = Brain.rnd.nextDouble() * 6; final long until = System.currentTimeMillis() + 6500 + Brain.rnd.nextInt(5000); double age;
    { ghost = true; }
    double half() { return r * 1.12 + 1; }
    double[] look() { return new double[]{Math.round(Math.min(1, age * 5) * 20), Math.round(Math.sin(age * 5 + phase) * 5)}; }
    void fly(double dt) {
        age += dt; vx += Math.sin(age * 1.6 + phase) * 26 * s * dt; vy += ((age < 1.2 ? -26 : 5 + 13 * Math.sin(phase)) * s - vy) * Math.min(1, dt * 1.4); vx *= Math.exp(-1.1 * dt); x += vx * dt; y += vy * dt; Point c = Brain.cursorNow();
        if (age > .35 && c != null && Math.hypot(c.x - x, c.y - y) < (r + 2) * s) pop(true); else if (System.currentTimeMillis() > until || y < a.y + r * s || y > a.y + a.height - r * s || x < a.x || x > a.x + a.width) pop(false);
    }
    void pop(boolean user) { if (leaves) return; leaves = true; fade = 0; Spray q = new Spray(x, y, a, r); Toys.all.add(q); if (Cfg.on("ToySounds")) Sounds.play(Sounds.POP, user ? .55 : .3); for (Toys.Toy t : Toys.all) if (user && t instanceof Bottle) t.touched = System.currentTimeMillis(); }
    void place(Graphics2D g) { double k = Math.min(1, age * 5), w = .035 * Math.round(Math.sin(age * 5 + phase) * 5) / 5; g.scale(k * (1 + w), k * (1 - w)); shape(g); }
    void shape(Graphics2D g) {
        Shape d = new Ellipse2D.Double(-r, -r, 2 * r, 2 * r); g.setPaint(new RadialGradientPaint(new Point2D.Double(0, 0), (float) r, new float[]{0, .62f, 1}, new Color[]{new Color(255, 255, 255, 14), new Color(206, 228, 252, 46), new Color(247, 190, 222, 150)})); g.fill(d);
        g.setStroke(new BasicStroke(.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(112, 124, 190, 190)); g.draw(d); g.setColor(new Color(255, 255, 255, 235)); g.setStroke(new BasicStroke((float) (r * .13), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(new Arc2D.Double(-r * .74, -r * .74, r * 1.48, r * 1.48, 118, 44, Arc2D.OPEN)); g.setColor(new Color(255, 255, 255, 150)); g.draw(new Arc2D.Double(-r * .74, -r * .74, r * 1.48, r * 1.48, 300, 28, Arc2D.OPEN));
    }
}

/** Something that is only to be seen for a moment. */
abstract class Moment extends Toys.Toy {
    double age, life; { ghost = true; }
    Moment(double x, double y, Rectangle a, double life) { this.x = x; this.y = y; this.a = a; this.life = life; }
    void fly(double dt) { age += dt; if (age >= life) { leaves = true; fade = 0; } }
    double[] look() { return new double[]{Math.round(age * 200)}; }
}
/** A burst bubble. */
final class Spray extends Moment {
    final double r; Spray(double x, double y, Rectangle a, double r) { super(x, y, a, .22); this.r = r; } double half() { return r * 1.8; }
    void shape(Graphics2D g) { double p = age / life; g.setColor(new Color(130, 140, 205, (int) (200 * Math.max(0, 1 - p)))); g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); for (int i = 0; i < 8; i++) { double u = i * Math.PI / 4 + .3, q = r * (.85 + .6 * p), e = q + r * .22 * (1 - p); g.draw(new Line2D.Double(Math.cos(u) * q, Math.sin(u) * q, Math.cos(u) * e, Math.sin(u) * e)); } }
}
/** Little stars fly apart. */
final class Spark extends Moment {
    final int n; final double turn = Brain.rnd.nextDouble() * 6; Spark(double x, double y, Rectangle a, int n) { super(x, y, a, .55); this.n = n; } double half() { return 34; }
    void shape(Graphics2D g) { double p = Math.min(1, age / life), out = 8 + 22 * (1 - (1 - p) * (1 - p)), k = p < .2 ? p / .2 : 1 - (p - .2) / .8; if (k <= 0) return; Color[] c = {Toys.HONEY, Toys.ROSE, Toys.ICE}; g.setStroke(new BasicStroke(.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); for (int i = 0; i < n; i++) { double u = turn + i * 2 * Math.PI / n; AffineTransform t = g.getTransform(); g.translate(Math.cos(u) * out, Math.sin(u) * out * .9 + 6 * p * p); g.scale(k, k); Shape q = Look.star(i % 2 == 0 ? 3.4 : 2.6, u + p * 2); g.setColor(c[i % 3]); g.fill(q); g.setColor(Toys.INK); g.draw(q); g.setTransform(t); } }
}
/** A few words or a number that rise. */
class Word extends Moment {
    final String text; Word(String text, double x, double y, Rectangle a, double life) { super(x, y, a, life); this.text = text; } double half() { return Math.max(18, text.length() * 4.6 + 8); }
    void fly(double dt) { super.fly(dt); y -= 26 * s * dt * Math.max(0, 1 - age / life); double h = half() * s; x = Math.max(a.x + h, Math.min(a.x + a.width - h, x)); }
    double[] look() { return new double[]{Math.round(Math.min(1, age * 6) * 24), Math.round(Math.max(0, age - life + .3) * 80)}; }
    void shape(Graphics2D g) { double p = Math.min(1, age * 6), k = p < 1 ? .5 + .62 * Math.sin(p * Math.PI / 2 * 1.15) : 1; g.setComposite(AlphaComposite.SrcOver.derive((float) Math.max(0, Math.min(1, (life - age) / .3)))); g.scale(k, k); Look.words(g, text, 0, text.length() < 4 ? 17 : 13, null); }
}

// ------------------------------------------------------------------ the weather

/** Her umbrella: she holds it over her shoulder, so all of it but the handle is behind her. */
final class Umbrella extends Toys.Toy {
    volatile double open; { ghost = true; }
    double half() { return 60; } void fly(double dt) { } double room() { return 38; } int state() { return (int) (open * 20) << 1; }
    void shape(Graphics2D g) { }
    /** The piece of the stick between her fingers, with the crook below. */
    void inHands(Graphics2D g, boolean right) { int d = right ? -1 : 1; Path2D p = new Path2D.Double(); p.moveTo(d * .9, -4.6); p.lineTo(-d * 1.2, 9); p.curveTo(-d * 2.6, 15.5, -d * 9, 14.5, -d * 7.6, 9.4); stick(g, p); }
    private static void stick(Graphics2D g, Shape p) { g.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(Toys.INK); g.draw(p); g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(0xC98F6B)); g.draw(p); g.setStroke(new BasicStroke((float) Toys.LINE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); }
    private BufferedImage pic; private boolean picRight;
    /** Everything below what is there already: painted into a picture of its own first, once. */
    void behind(Graphics2D g, boolean right) {
        BufferedImage p = pic; if (p == null || picRight != right || open < 1) { int n = (int) Math.ceil(190 * s); p = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB_PRE); Graphics2D q = Toys.pen(p); q.translate(95 * s, 125 * s); q.scale(right ? -s : s, s); whole(q); q.dispose(); pic = open < 1 ? null : p; picRight = right; }
        AffineTransform t = new AffineTransform(); t.translate(-95, -125); t.scale(1 / s, 1 / s); g.drawImage(p, t, null);
    }
    private void whole(Graphics2D g) {
        double o = open; g.rotate(Math.toRadians(8)); stick(g, new Line2D.Double(0, 0, 0, -92)); g.translate(0, -88 - 3 * (1 - o)); double w = 9 + 41 * o, h = 40 - 13 * o, dip = 5 * o;
        Path2D c = new Path2D.Double(); c.moveTo(-w, h); c.curveTo(-w * .92, h * .1, -w * .42, 0, 0, 0); c.curveTo(w * .42, 0, w * .92, h * .1, w, h); double[] e = {w, w * .52, 0, -w * .52, -w}; for (int i = 0; i < 4; i++) c.quadTo((e[i] + e[i + 1]) / 2, h - dip * 1.5, e[i + 1], h + (i == 3 ? 0 : 1.5 * o)); c.closePath();
        g.setColor(Toys.WINE); g.fill(c); Shape clip = g.getClip(); g.clip(c); g.setColor(new Color(58, 40, 96, 52)); Path2D sh = new Path2D.Double(); sh.moveTo(w, -4); sh.lineTo(w * .35, 0); sh.quadTo(w * .85, h * .5, w * .55, h + 4); sh.lineTo(w + 4, h + 4); sh.closePath(); g.fill(sh);
        g.setColor(Toys.PEARL); g.setStroke(new BasicStroke(1.6f)); Path2D r = new Path2D.Double(); r.moveTo(-w, h - 5); for (int i = 4; i > 0; i--) r.quadTo((e[i] + e[i - 1]) / 2, h - dip * 1.5 - 5, e[i - 1], h - 3.6); g.draw(r);
        g.setColor(new Color(255, 255, 255, 60)); g.fill(new Ellipse2D.Double(-w * .62, h * .16, w * .5, h * .24)); g.setClip(clip);
        g.setStroke(new BasicStroke((float) Toys.LINE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(46, 32, 66, 130)); for (double k : new double[]{-.52, 0, .52}) { Path2D l = new Path2D.Double(); l.moveTo(0, 0); l.quadTo(k * w * .95, h * .25, k * w, h + 1); g.draw(l); }
        g.setStroke(new BasicStroke(1.25f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(Toys.INK); g.draw(c); g.setColor(Toys.PEARL); Shape tip = new Ellipse2D.Double(-1.9, -5, 3.8, 5.4); g.fill(tip); g.setColor(Toys.INK); g.draw(tip);
    }
}
/** A little rain or snow, only round her. */
final class Drops extends Moment {
    static final int N = 26; final Mascot m; final boolean snow; final Umbrella u; volatile boolean ends; private final double[][] d = new double[N][]; private double left;
    Drops(Mascot m, boolean snow, Umbrella u, Rectangle a) { super(m.getAnchor().x, m.getAnchor().y - 76 * Toys.size(), a, 1e9); this.m = m; this.snow = snow; this.u = u; for (int i = 0; i < N; i++) { d[i] = new double[4]; anew(d[i]); d[i][1] = -90 - Brain.rnd.nextDouble() * (snow ? 160 : 190); } }
    double half() { return 90; }
    private void anew(double[] q) { q[0] = (Brain.rnd.nextDouble() - .5) * 168; q[1] = ends ? 999 : -90 - Brain.rnd.nextDouble() * 24; q[2] = snow ? 1.3 + Brain.rnd.nextDouble() * 1.7 : 5 + Brain.rnd.nextDouble() * 4; q[3] = snow ? Brain.rnd.nextDouble() * 6 : 0; }
    void fly(double dt) {
        age += dt; Point p = m.getAnchor(); x = Math.max(a.x + 60 * s, Math.min(a.x + a.width - 60 * s, p.x)); y = a.y + a.height - 76 * s; double rel = (p.x - x) / s; boolean any = false, open = u != null && u.open > .8;
        for (double[] q : d) {
            if (q[1] > 500) continue; any = true;
            if (q[3] < 0 && !snow) { q[3] += dt; if (q[3] >= 0) { q[3] = 0; anew(q); } continue; }                        // it splashes
            q[1] += (snow ? 15 + q[2] * 7 : 265) * dt; if (snow) { q[3] += dt; q[0] += Math.sin(q[3] * 1.5) * 9 * dt; } else q[0] -= 26 * dt;
            double over = Math.abs(q[0] - rel) / 46, floor = snow ? 75 : open && over < 1 ? -66 + 25 * over * over : Math.abs(q[0] - rel) < 24 && u != null && !open ? -40 : 74; if (q[1] > floor && q[1] < floor + 12) { q[1] = floor; if (snow) anew(q); else q[3] = -.16; } else if (q[1] > 76) anew(q);
        }
        if (ends && (!any || (left += dt) > 9)) { leaves = true; fade = 0; }
    }
    /** Thirty pictures a second are enough for this. */
    double[] look() { return new double[]{Math.floor(age * (snow ? 24 : 32))}; }
    void shape(Graphics2D g) {
        for (double[] q : d) {
            if (q[1] < -88 || q[1] > 80) continue; double k = Math.min(1, (90 - Math.abs(q[0])) / 16) * Math.min(1, (q[1] + 90) / 18); if (k <= 0) continue;
            if (snow) { Shape f = new Ellipse2D.Double(q[0] - q[2], q[1] - q[2], 2 * q[2], 2 * q[2]); g.setColor(new Color(255, 255, 255, (int) (245 * k))); g.fill(f); g.setStroke(new BasicStroke(.7f)); g.setColor(new Color(120, 134, 190, (int) (150 * k))); g.draw(f); continue; }
            g.setStroke(new BasicStroke(1.25f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(96, 142, 214, (int) (205 * k)));
            if (q[3] < 0) { double p = 1 + q[3] / .16, r = 2 + 4 * p; g.setColor(new Color(96, 142, 214, (int) (200 * k * (1 - p)))); g.draw(new Arc2D.Double(q[0] - r, q[1] - r * .7, 2 * r, r * 1.4, 20, 50, Arc2D.OPEN)); g.draw(new Arc2D.Double(q[0] - r, q[1] - r * .7, 2 * r, r * 1.4, 110, 50, Arc2D.OPEN)); }
            else g.draw(new Line2D.Double(q[0], q[1], q[0] + q[2] * .1, q[1] - q[2]));
        }
    }
}
