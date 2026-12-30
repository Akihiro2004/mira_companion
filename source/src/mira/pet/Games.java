package mira.pet;

import mira.engine.Mascot;
import java.awt.*;
import java.awt.geom.*;
import java.util.ArrayList;
import java.util.List;

/** Games with her: catch her, find the cookie, sneak up on her, catch the stars, high five. Hide and seek: Hide.java; rock, paper, scissors: Rps.java. */
public final class Games {
    private Games() {}
    static final int CATCH = 0, CUPS = 1, SNEAK = 2, STARS = 3, FIVE = 4;
    static final String[] NAMES = {"Catch me", "Find the cookie", "Sneak up on her", "Star catcher", "High five"};
    private static volatile Game now = null;
    static boolean on() { return now != null; }
    static boolean click(Mascot m) { Game g = now; return g != null && Acts.of(m) == g && g.click(m); }
    static void stop() { Game g = now; if (g != null) { g.stopped = true; } }

    static void start(int kind, Mascot m) {
        if (m == null || on() || Focus.on() || Cinema.on()) return;
        Game g = kind == CATCH ? new CatchMe() : kind == CUPS ? new Cups() : kind == SNEAK ? new Sneak() : kind == STARS ? new Stars() : new HighFive();
        now = g; Toys.tell("game " + NAMES[kind]); begin(g, m, 25);
    }
    private static void begin(final Game g, final Mascot m, final int tries) {
        if (now != g) return; if (tries == 0 || Focus.on() || Cinema.on()) { now = null; return; }
        if (!m.isDragging() && Acts.start(m, "Play", g)) { Brain.touch(Brain.life(m)); Diary.count("game"); return; }
        Brain.letGo(m); Brain.later(200, () -> begin(g, m, tries - 1));
    }

    abstract static class Game extends Mover {
        int phase; boolean stopped; Sign sign; long began; final List<Toys.Toy> mine = new ArrayList<Toys.Toy>();
        abstract boolean game(Mascot m);
        boolean click(Mascot m) { return false; }
        @Override final boolean act(Mascot m) {
            if (began == 0) began = now; if (up() && !hopping) return true;
            if (stopped || Focus.on() || !game(m)) { finish(); return false; } return true;
        }
        @Override void dropped(Mascot m) { finish(); }
        private void finish() { synchronized (Toys.all) { for (Toys.Toy t : mine) t.leaves = true; mine.clear(); if (sign != null) { sign.leaves = true; sign = null; } Toys.all.notifyAll(); } if (Games.now == this) Games.now = null; }
        void add(Toys.Toy t) { t.a = a; mine.add(t); Toys.add(t); }
        /** What stands above: a line, how much of the time is left (-1: no bar). */
        void says(String text, double bar) { if (sign == null || sign.leaves) { sign = new Sign(a); Toys.add(sign); } sign.text = text; sign.bar = bar; }
        void phase(int p) { phase = p; next(); }
        long ms() { return now - since; }
        void result(final String title, final String text) { Toys.tell("result " + title + " / " + text); if (!Toys.quiet) Brain.later(500, () -> Toast.show(title, text)); }
        /** True: better than ever. */
        boolean best(String key, int n) { if (n <= Cfg.i(key)) return false; Cfg.set(key, "" + n); Brain.later(0, Cfg::store); return true; }
        void spark(double sx, double sy, int n) { Toys.add(new Spark(sx, sy, a, n)); }
        void word(String w, double sx, double sy) { Toys.add(new Word(w, sx, sy, a, .9)); }
        boolean cheers() { vx = 0; show(Acts.CHEER, Math.min(47, steps())); return steps() < 48; }
        static void ding() { Sounds.play(Sounds.DING, .8); }
        static void feel(Mascot m, double mood) { Brain.Life l = Brain.life(m); l.mood = Math.min(100, l.mood + mood); l.affinity = Math.min(100, l.affinity + .5); l.boredom = 0; }
    }

    // ------------------------------------------------------------------ click her five times

    static final class CatchMe extends Game {
        static final int GOAL = 5; static final long TIME = 40000; int got; long cool, free, start; double run;
        @Override boolean game(Mascot m) {
            if (phase == 0) { says("Catch me! Click her " + GOAL + " times", 1); if (ms() < 1500) { vx = 0; show(Acts.TEASE); return true; } start = now; phase(1); }
            if (phase == 2) { if (cheers()) return true; return false; }
            double left = 1 - (now - start) / (double) TIME;
            if (left <= 0) { result("She got away", "You caught her " + got + " of " + GOAL + " times"); feel(m, 4); phase(2); return true; }
            says(got + " of " + GOAL, left); if (up()) { hopLook(now < free); return true; } if (now < free) { vx = 0; show(Acts.STAND); return true; }
            Point c = mouse(); if (c == null) { if (Math.abs(run) > 0) run = 0; show(Acts.TEASE); vx = 0; return true; }
            double dx = x - c.x, d = Math.hypot(dx, y - 55 * s - c.y) / s, away = dx >= 0 ? 1 : -1, room = (away > 0 ? a.x + a.width - x : x - a.x) / s;
            if (d < 125 && now > cool) {                                                                         // close: out of there, sometimes a little too late
                cool = now + 520 + Brain.rnd.nextInt(620); if (Brain.rnd.nextInt(100) < 16) { run = 0; vx = 0; m.setLookRight(c.x > x); show(Acts.TEASE); return true; }
                if (room < 210 || Brain.rnd.nextInt(100) < 28) { vx = (room < 210 ? -away : Brain.rnd.nextBoolean() ? 1 : -1) * (15 + got) * s; m.setLookRight(vx > 0); hop(62 + Brain.rnd.nextInt(30)); hopLook(false); run = vx > 0 ? 1 : -1; return true; }
                run = away;
            }
            if (d > 330 && now > cool) { run = 0; to(m, x, 4); face(m, c.x); show(steps() / 40 % 2 == 0 ? Acts.TEASE : Acts.STAND); return true; }
            if (run == 0) run = away; double goal = run > 0 ? a.x + a.width - 60 * s : a.x + 60 * s; if (Math.abs(goal - x) < 60 * s && d < 260) run = -run;
            to(m, goal, d < 190 ? 11 + got * .6 : 7); return true;
        }
        @Override boolean click(Mascot m) {
            synchronized (Toys.all) {
                if (phase != 1 || now < free) return true; got++; free = now + 1100; cool = free; vx = 0; if (!up()) hop(20);
                spark(x, y - 70 * s, 8); word("" + got, x, y - 140 * s); Sounds.play(Sounds.POP, .7); Toys.tell("caught " + got);
                if (got >= GOAL) { int sec = (int) ((now - start + 999) / 1000); boolean b = Cfg.i("BestCatch") == 0 || sec < Cfg.i("BestCatch"); if (b) { Cfg.set("BestCatch", "" + sec); Brain.later(0, Cfg::store); } ding(); result("You caught her!", GOAL + " times in " + sec + " seconds" + (b ? ". That is your best" : ". Your best: " + Cfg.i("BestCatch"))); feel(m, 8); says("Caught!", -1); phase(2); }
            }
            return true;
        }
    }

    // ------------------------------------------------------------------ a cookie under one of three cups

    static final class Cups extends Game {
        static final int GO = 0, SET = 1, SHOWS = 2, SHUFFLES = 3, ASKS = 4, TELLS = 5, ENDS = 6; final Cup[] cup = new Cup[3]; int round, right, left, prize; boolean hit; double side, base;
        double slot(int i) { return base + side * (92 + 58 * i) * s; }
        @Override boolean game(Mascot m) {
            switch (phase) {
                case GO: if (side == 0) { side = x < a.getCenterX() ? 1 : -1; double most = 250 * s; base = side > 0 ? Math.max(a.x + 60 * s, Math.min(a.x + a.width - most, x)) : Math.min(a.x + a.width - 60 * s, Math.max(a.x + most, x)); }
                    if (!to(m, base, 7)) return true; m.setLookRight(side > 0); for (int i = 0; i < 3; i++) { Cup c = cup[i] = new Cup(); c.x = c.tx = slot(i); c.y = a.y + a.height; c.lift = 1.3; add(c); } Sounds.play(Sounds.TAP, .5); phase(SET); return true;
                case SET: says("Round " + (round + 1) + " of 3: watch the cookie", -1); show(Acts.STAND); if (ms() < 700) return true; prize = Brain.rnd.nextInt(3); for (int i = 0; i < 3; i++) { cup[i].prize = i == prize; cup[i].up = i == prize ? 1 : 0; cup[i].clicked = false; } phase(SHOWS); return true;
                case SHOWS: show(Acts.HOLD); if (ms() > 1300) for (Cup c : cup) c.up = 0; if (ms() < 1900) return true; left = 4 + 2 * round; phase(SHUFFLES); return true;
                case SHUFFLES: { says("Keep your eyes on it", -1); show(Acts.SWING, steps() % 12); for (Cup c : cup) if (c.p < 1) return true;
                    if (left-- <= 0) { for (Cup c : cup) c.clicked = false; phase(ASKS); return true; }
                    int i = Brain.rnd.nextInt(3), k = (i + 1 + Brain.rnd.nextInt(2)) % 3; double sec = .46 - .09 * round; cup[i].go(cup[k].tx, sec, 1); cup[k].go(cup[i].sx, sec, -1); Sounds.play(Sounds.WHOOSH, .2); return true; }
                case ASKS: says("Where is it? Click a cup", 1 - ms() / 20000.0); vx = 0; show(Acts.STAND); if (ms() > 20000) { result("Another time", "She keeps the cookie"); return false; }
                    for (Cup c : cup) if (c.clicked) { hit = c.prize; c.up = 1; for (Cup o : cup) if (o.prize) o.up = 1; if (hit) { right++; spark(c.x, c.y - 26 * s, 7); ding(); } else Sounds.play(Sounds.SAD, .6); Toys.tell(hit ? "right" : "wrong"); phase(TELLS); return true; } return true;
                case TELLS: says(hit ? "Right!" : "Not that one", -1); if (hit) show(Acts.CHEER, Math.min(47, steps())); else show(Acts.TEASE); if (ms() < 1950) return true; for (Cup c : cup) c.up = 0; if (++round < 3) { phase(SET); return true; }
                    if (right >= 2) { for (Cup c : cup) if (c.prize) { c.up = 1; c.prize = false; if (Cookie.on()) { double cx = c.x, cy = c.y - 24 * s; Brain.later(0, () -> { Cookie.Piece q = Cookie.drop(cx, cy, null); if (q != null) q.yours = true; }); } } } feel(m, 5); result(right == 3 ? "All three right!" : right + " of 3 right", right >= 2 ? Cookie.on() ? "The cookie is yours" : "Sharp eyes" : "Mira was faster than your eyes"); phase(ENDS); return true;
                default: if (right >= 2) return cheers(); vx = 0; show(Acts.TEASE); return ms() < 1400;
            }
        }
    }

    // ------------------------------------------------------------------ red light, green light

    static final class Sneak extends Game {
        static final int GO = 0, LINE = 1, GREEN = 2, TURNS = 3, RED = 4, SEEN = 5, WON = 6; static final int LIVES = 3; double side; long wait, start; int lost; Point stood; double noise, px, py;
        boolean behind(Point c) { return c != null && Math.abs(c.x - x) > a.width * .55; }
        @Override boolean game(Mascot m) {
            Point c = mouse(); double v = 0; if (c != null) { v = Math.hypot(c.x - px, c.y - py) / .04; px = c.x; py = c.y; } noise += (Math.min(2, v / (a.width * .36)) - noise) * .3;
            switch (phase) {
                case GO: if (side == 0) { side = c != null && c.x > a.getCenterX() ? -1 : 1; } if (!to(m, side > 0 ? a.x + a.width - 90 * s : a.x + 90 * s, 9)) return true; m.setLookRight(side < 0); phase(LINE); return true;
                case LINE: says("Move your mouse to the other side", -1); show(Acts.STAND); if (ms() > 25000) return false; if (!behind(c)) { stood = null; return true; } if (stood == null) { stood = c; next(); } if (ms() < 700) return true; if (start == 0) start = now; green(); return true;
                case GREEN: says("Sneak up on her, slowly", Math.min(1, noise)); show(Acts.SHUT, steps() % 38); if (sign != null) sign.loud = noise > .75;
                    if (c != null && Math.hypot(c.x - x, c.y - (y - 55 * s)) < 62 * s) { int sec = (int) ((now - start + 999) / 1000); boolean b = Cfg.i("BestSneak") == 0 || sec < Cfg.i("BestSneak"); if (b) { Cfg.set("BestSneak", "" + sec); Brain.later(0, Cfg::store); } says("Boo!", -1); hop(38); spark(x, y - 70 * s, 8); ding(); feel(m, 8); result("You got her!", "In " + sec + " seconds" + (b ? ". That is your best" : ". Your best: " + Cfg.i("BestSneak"))); phase(WON); return true; }
                    if (now > wait || noise > 1) { Toys.tell(noise > 1 ? "heard" : "turns"); phase(TURNS); } return true;
                case TURNS: says("Stop!", -1); show(Acts.SHUT, Math.min(53, 39 + steps() * 2)); if (ms() < 300) return true; stood = c; wait = now + 1300 + Brain.rnd.nextInt(1300); Sounds.play(Sounds.TICK, .5); phase(RED); return true;
                case RED: says("Don't move", -1); show(Acts.STAND); if (ms() < 220) { stood = c; return true; }
                    if (c != null && (stood == null || Math.hypot(c.x - stood.x, c.y - stood.y) > 7 * s)) { lost++; Sounds.play(Sounds.SAD, .6); Toys.tell("seen"); word("!", x, y - 140 * s); phase(SEEN); return true; } if (now > wait) green(); return true;
                case SEEN: { says(lost >= LIVES ? "She saw you" : "She saw you! " + (LIVES - lost) + (LIVES - lost == 1 ? " try" : " tries") + " left", -1); vx = 0; show(Acts.TEASE); if (ms() < 1700) return true; if (lost >= LIVES) { feel(m, 5); result("She saw you", "Slow and steady wins. Try again"); return false; } stood = null; phase(LINE); return true; }
                default: if (up()) { hopLook(true); next(); return true; } return cheers();
            }
        }
        private void green() { wait = now + 1500 + Brain.rnd.nextInt(2300); noise = 0; phase(GREEN); }
    }

    // ------------------------------------------------------------------ she runs under the mouse and catches what falls

    static final class Stars extends Game {
        static final long TIME = 45000; int score; long start, due, wet;
        @Override boolean game(Mascot m) {
            if (phase == 0) { says("She follows your mouse. Catch the stars!", 1); vx = 0; show(Acts.HOLD); if (ms() < 2400) return true; start = now; phase(1); }
            if (phase == 2) { return cheers(); }
            double p = (now - start) / (double) TIME; if (p < 1) says("" + score, 1 - p);
            if (now > due && p < .95) { due = now + (long) (820 - 400 * p) + Brain.rnd.nextInt(200); int r = Brain.rnd.nextInt(100); Drop d = new Drop(r < 12 ? 1 : r < 34 ? 2 : 0, 125 + 95 * p); double w = Math.min(a.width - 120 * s, 1300 * s), l = Math.max(a.x + 60 * s, Math.min(a.x + a.width - 60 * s - w, x - w / 2)); d.x = l + Brain.rnd.nextDouble() * w; d.y = a.y + 14 * s; add(d); }
            for (Toys.Toy t : new ArrayList<Toys.Toy>(mine)) { Drop d = (Drop) t; if (d.leaves) { mine.remove(d); continue; } double h = (floor - d.y) / s; if (now > wet && Math.abs(d.x - x) < 29 * s && h > 58 && h < 128) { d.leaves = true; d.fade = 0; mine.remove(d); if (d.kind == 2) { score = Math.max(0, score - 2); wet = now + 1200; next(); vx = 0; Sounds.play(Sounds.SAD, .5); word("-2", d.x, d.y - 24 * s); } else { int n = d.kind == 1 ? 3 : 1; score += n; spark(d.x, d.y, 6); word("+" + n, d.x, d.y - 24 * s); Sounds.play(d.kind == 1 ? Sounds.DING : Sounds.POP, .5); } Toys.tell("score " + score); } }
            if (p >= 1 && mine.isEmpty() || p > 1.2) { boolean b = best("BestStars", score); feel(m, 6); if (b) ding(); result(score + (score == 1 ? " star" : " stars"), b ? "A new record" : "Your record: " + Cfg.i("BestStars")); phase(2); return true; }
            if (now < wet) { vx = 0; show(Acts.TRIP, Math.min(29, steps())); return true; }
            Point c = Brain.cursorNow(); if (c == null) { show(Acts.STAND); return true; } if (to(m, c.x, 12.5)) show(Acts.RAISE, 5); return true;
        }
    }

    // ------------------------------------------------------------------ high five

    static final class HighFive extends Game {
        Point was;
        @Override boolean game(Mascot m) {
            Point c = mouse(); if (phase == 1) return cheers();
            if (ms() < 60 && c != null) m.setLookRight(c.x > x); vx = 0; show(Acts.PALM, Math.min(23, steps()));
            double hx = x + (m.isLookRight() ? 25 : -25) * s, hy = y - 76 * s; if (steps() > 12 && c != null && was != null && was.distance(c) > 24 * s && Line2D.ptSegDist(was.x, was.y, c.x, c.y, hx, hy) < 16 * s) clap(m); was = c;       // a swing through her hand counts as well
            return ms() < 9000;
        }
        private void clap(Mascot m) { double hx = x + (m.isLookRight() ? 25 : -25) * s, hy = y - 76 * s; spark(hx, hy, 8); word("Clap!", hx, hy - 34 * s); Sounds.play(Sounds.CLAP, 1); feel(m, 6); Diary.count("five"); Toys.tell("clap"); phase(1); }
        @Override boolean click(Mascot m) { synchronized (Toys.all) { if (phase == 0 && steps() > 8) clap(m); } return true; }
    }
}

/** What a game says, in a pill at the top of the screen. */
final class Sign extends Toys.Toy {
    String text = ""; double bar = -1; boolean loud; final double k = Skin.S / s;
    Sign(Rectangle a) { this.a = a; ghost = true; x = a.getCenterX(); y = a.y + 64 * Skin.S; }
    double half() { return 215 * k; } double my() { return y; }
    void fly(double dt) { } boolean still() { return fade == 1; }
    double[] look() { return new double[]{text.hashCode(), Math.round(bar * 200), loud ? 1 : 0}; }
    void shape(Graphics2D g) {
        g.scale(k / Skin.S, k / Skin.S); double u = Skin.S; g.setFont(Skin.title(16)); double w = g.getFontMetrics().stringWidth(text), wide = Math.max(w + 44 * u, bar >= 0 ? 170 * u : 0), h = (bar >= 0 ? 52 : 42) * u;
        for (int i = 4; i > 0; i--) { g.setColor(new Color(42, 47, 85, 9)); g.fill(Skin.box(-wide / 2 - i * u, -h / 2 - i * u + 3 * u, wide + 2 * i * u, h + 2 * i * u, 16 * u + i * u)); }
        g.setColor(Skin.PAPER); g.fill(Skin.box(-wide / 2, -h / 2, wide, h, 16 * u)); g.setColor(Skin.LILAC); g.setStroke(Skin.line(1)); g.draw(Skin.box(-wide / 2, -h / 2, wide, h, 16 * u));
        g.setColor(Skin.NAVY); Skin.words(g, text, -w / 2, -h / 2 + (bar >= 0 ? 4 : 0) * u, (bar >= 0 ? 34 : 42) * u);
        if (bar >= 0) { double l = wide - 40 * u, q = Math.max(0, Math.min(1, bar)); g.setColor(Skin.LILAC); g.fill(Skin.box(-l / 2, h / 2 - 14 * u, l, 4 * u, 2 * u)); if (q > 0) { g.setColor(loud ? Skin.RIBBON : new Color(0x8DBFEF)); g.fill(Skin.box(-l / 2, h / 2 - 14 * u, Math.max(4 * u, l * q), 4 * u, 2 * u)); } }
    }
}

/** A cup, upside down; x, y: the middle of its foot. */
final class Cup extends Toys.Toy {
    double tx, sx, p = 1, sec, way, lift, up; boolean prize, clicked;
    double half() { return 47; } double my() { return y - 26 * s; }
    void go(double to, double sec, double way) { sx = tx; tx = to; p = 0; this.sec = sec; this.way = way; rested = 0; }
    void fly(double dt) { if (p < 1) { p = Math.min(1, p + dt / sec); x = sx + (tx - sx) * Acts.ease(p); } lift += (up - lift) * Math.min(1, dt * 13); if (Math.abs(up - lift) < .004) lift = up; }
    boolean still() { return false; }
    double[] look() { return new double[]{Math.round(lift * 60), prize ? 1 : 0, Math.round(Math.sin(Math.PI * p) * way * 30)}; }
    void place(Graphics2D g) {
        double q = 1 + .10 * Math.sin(Math.PI * p) * way; g.translate(0, 26);
        if (prize && lift > .02) { AffineTransform t = g.getTransform(); g.translate(-13.5, -26.5); g.drawImage(Cookie.sprite(0, 0, (int) Math.round(27 * s)), AffineTransform.getScaleInstance(1 / s, 1 / s), null); g.setTransform(t); }
        g.scale(q, q); g.translate(0, -30 * lift); g.rotate(-.24 * Math.min(1, lift), 16, 0); shape(g);
    }
    void shape(Graphics2D g) {
        Path2D b = new Path2D.Double(); b.moveTo(-19, -1.5); b.lineTo(-13.5, -35); b.quadTo(-13, -38, -10, -38); b.lineTo(10, -38); b.quadTo(13, -38, 13.5, -35); b.lineTo(19, -1.5); b.closePath(); g.setColor(Toys.NAVY); g.fill(b);
        Shape was = g.getClip(); g.clip(b); g.setColor(new Color(255, 255, 255, 36)); g.fill(new Rectangle2D.Double(-12.5, -40, 6, 42)); g.setColor(new Color(20, 14, 50, 70)); g.fill(new Rectangle2D.Double(9.5, -40, 12, 42)); g.setColor(Toys.WINE); g.fill(new Rectangle2D.Double(-22, -10.5, 44, 4)); g.setClip(was);
        g.setColor(Toys.PEARL); g.fill(Look.heart(0, -22, .55)); g.setColor(Toys.INK); g.draw(b); Shape rim = new RoundRectangle2D.Double(-20.5, -4, 41, 4.4, 4, 4); g.setColor(Toys.WINE); g.fill(rim); g.setColor(Toys.INK); g.draw(rim);
    }
}

/** Falls from the sky: 0 a star, 1 a heart, 2 a rain cloud. */
final class Drop extends Toys.Toy {
    final int kind; final double fast, phase = Brain.rnd.nextDouble() * 6; double age; { ghost = true; }
    Drop(int kind, double fast) { this.kind = kind; this.fast = fast; }
    double half() { return 15; }
    double[] look() { return new double[]{kind == 0 ? Math.round(Math.sin(age * 2.4 + phase) * 9) : 0, Math.round(Math.min(1, age * 5) * 12)}; }
    void fly(double dt) { age += dt; y += fast * s * dt; x += Math.sin(age * 2 + phase) * 18 * s * dt; if (y > floor() - 9 * s) { if (!leaves && kind < 2) Toys.all.add(new Spray(x, y, a, 7)); leaves = true; fade = 0; } }
    void shape(Graphics2D g) {
        double q = Math.min(1, age * 5); g.scale(q, q);
        if (kind == 0) { g.rotate(Math.round(Math.sin(age * 2.4 + phase) * 9) / 9.0 * .35); Shape p = Look.star(9.2, 0); g.setColor(Toys.HONEY); g.fill(p); Area d = new Area(p); d.subtract(new Area(new Ellipse2D.Double(-15, -17, 26, 25))); g.setColor(new Color(214, 120, 60, 90)); g.fill(d); g.setColor(new Color(255, 255, 255, 220)); g.fill(new Ellipse2D.Double(-4.4, -4.6, 3.4, 2)); g.setColor(Toys.INK); g.draw(p); }
        else if (kind == 1) { Shape p = Look.heart(0, 0, 1.15); g.setColor(new Color(0xEE6F90)); g.fill(p); g.setColor(new Color(255, 255, 255, 220)); g.fill(new Ellipse2D.Double(-7.4, -7.4, 4.4, 2.8)); g.setColor(Toys.INK); g.draw(p); }
        else { g.setColor(new Color(0x7FB4E6)); g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); for (int i = -1; i < 2; i++) g.draw(new Line2D.Double(i * 5.4 + 1, 7.4, i * 5.4 - .4, 11)); Area p = new Area(new Ellipse2D.Double(-12, -5, 12, 10)); p.add(new Area(new Ellipse2D.Double(-6.5, -10, 13, 13))); p.add(new Area(new Ellipse2D.Double(1, -6, 11, 11))); p.add(new Area(new Rectangle2D.Double(-6, -1, 12, 6))); g.setColor(new Color(0xA9AFD0)); g.fill(p); g.setColor(new Color(255, 255, 255, 70)); g.fill(new Ellipse2D.Double(-4.4, -8.4, 7, 4)); g.setColor(Toys.INK); g.setStroke(new BasicStroke((float) Toys.LINE, 1, 1)); g.draw(p); }
    }
}
