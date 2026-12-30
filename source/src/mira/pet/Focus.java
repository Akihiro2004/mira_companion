package mira.pet;

import mira.engine.Mascot;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Focus mode: she sits where she is least in the way, does nothing else and never lets the pointer come near, for so many minutes or until it is turned off. After a round with an end she comes and says that it is time for a rest. */
public final class Focus {
    private Focus() {}
    private static final Logger log = Logger.getLogger(Focus.class.getName());
    /** Test hook: how long a minute is. */
    static volatile long minute = 60000;
    static volatile boolean noCards = false;
    static final int USUAL = 25, REST = 5;

    private static volatile long until = 0, rest = 0;
    private static volatile int last = USUAL;
    private static volatile String who = "Mira";
    private static volatile Toast card = null;

    static final int ALWAYS = -1;
    private static final long NEVER = Long.MAX_VALUE / 2;

    public static boolean on() { return until > 0; }
    static boolean endless() { return until == NEVER; }
    /** For the menu: what is going on. */
    static String state() { return endless() ? "Focus is on" : "Focus, " + minutes(left()) + " left"; }
    private static String minutes(int n) { return n + (n == 1 ? " minute" : " minutes"); }
    static boolean resting() { return rest > 0; }
    /** Minutes that are left, at least 1. */
    static int left() { return on() ? (int) Math.max(1, Math.ceil((until - System.currentTimeMillis()) / (double) minute)) : 0; }

    static void start(int minutes, Mascot m) {
        final boolean always = minutes == ALWAYS;
        if (!always) last = minutes <= 0 ? USUAL : Math.min(240, minutes);
        close(); rest = 0;
        Brain.stopDancing();
        if (m == null) m = Brain.first(who);
        if (m == null) { List<Mascot> all = Brain.mascots(); if (all.isEmpty()) return; m = all.get(0); }
        who = Brain.base(m.getImageSet());
        for (Mascot o : Brain.mascots()) { Brain.life(o).boredom = 0; }
        until = always ? NEVER : System.currentTimeMillis() + last * minute;
        Cfg.setAndStore("FocusAlways", Boolean.toString(always));
        settle(m);
        String end = new java.text.SimpleDateFormat("HH:mm").format(new java.util.Date(until));
        if (!noCards) Toast.show("Focus is on", always ? "Turn it off in the tray, next to the clock" : minutes(last) + ", until " + end);
        log.info("focus: " + (always ? "always" : last + " min"));
    }

    public static void stopNow() { stop(Brain.first(who)); }
    /** Enough of it before the time is up. */
    static void stop(Mascot m) {
        boolean was = on() || resting();
        until = rest = 0; Sight.stop();
        close();
        if (Cfg.on("FocusAlways")) Cfg.setAndStore("FocusAlways", "false");
        if (was) for (Mascot o : Brain.mascots()) if (seated(o)) Brain.later(part != null && part.hidden() ? 1300 : 0, () -> Brain.actSoon(o, 6, "HeartHeartHeart", "StandUp"));
    }
    private static void close() { Toast t = card; card = null; if (t != null) t.shut(); }

    // ------------------------------------------------------------ out of the way

    /** How near the pointer may come to her (at her normal size), and how far away the next place has to be. */
    static final double NEAR = 125, CLEAR = 175;
    private static final double HALF = 50, SITS = 112, LOW = 44, DOWN = 16;             // half her width; how tall she is when she sits, and when she only looks over the edge
    private static volatile Shy part = null; private static int turn = 0;
    static double costs(double k, double s) { Shy p = part; return p == null ? 0 : p.cost(k, false, false, s); }
    static String place() { Shy p = part; return p == null ? "none" : "SIT GO SINK UNDER RISE NAP".split(" ")[p.way] + (p.low ? " low" : ""); }
    private static boolean seated(Mascot m) { return Brain.behaviorName(m).startsWith("Quiet"); }

    private static void settle(Mascot m) {
        part = new Shy(); int[] r = room(m); double s = Screens.scaling(); Rectangle a = Cookie.area(m);
        Sight.start(new Rectangle(a.x, (int) (r[2] - 190 * s), a.width, (int) (190 * s))); part.eager = System.currentTimeMillis() + 2500;
        Acts.start(m, "Quiet", part); final int t = ++turn; Brain.later(300, () -> watch(m, t));
    }
    /** Where she can sit without being cut off: the first and the last place, and the floor. */
    private static int[] room(Mascot m) {
        mira.engine.environment.Area w = m.getEnvironment().getWorkArea(); int e = (int) (62 * Screens.scaling());
        return new int[]{w.getLeft() + e, w.getRight() - e, w.getBottom()};
    }
    /** From the pointer to somebody who sits there; 0: it is on her. */
    static double gap(double cx, double cy, double x, int floor, double tall, double s) {
        double dx = Math.max(0, Math.abs(cx - x) - HALF * s), dy = Math.max(0, Math.max(floor - tall * s - cy, cy - floor));
        return Math.hypot(dx, dy);
    }

    /**
     * She sits where she is least in the way, never lets the pointer come near, and looks for a better place when the screen changes.
     * Somewhere near she runs to. When the pointer is in between, or already too near, she sinks behind the taskbar and comes up at the other place.
     * When every place is needed she only looks over the edge.
     */
    private static final class Shy extends Acts.Part {
        static final int SIT = 0, GO = 1, SINK = 2, UNDER = 3, RISE = 4, NAP = 5;
        static final long SINKS = 210, RISES = 620;
        int way = SIT; long since = System.currentTimeMillis(), moved = 0, met = since, looked = 0, better = 0, wait, eager; double x = Double.NaN, to, v, liked = Double.NaN; boolean low, next, hurry, ends;
        double cx, cy, mx, my; boolean pointer; int[] r;

        boolean hidden() { return low || way == SINK || way == UNDER; }
        private void set(int w, long now) { way = w; since = now; }
        private double free(double k, boolean low, double ahead, double s) { return pointer ? gap(cx + mx * ahead, cy + my * ahead, k, r[2], low ? LOW : SITS, s) : 1e9; }
        /** Is the pointer there, or about to be there? */
        private boolean near(double k, boolean low, double s) {
            if (free(k, low, 0, s) < NEAR * s) return true;
            return Math.hypot(mx, my) * 1000 > 260 * s && free(k, low, 260, s) < NEAR * .8 * s && free(k, low, 260, s) < free(k, low, 0, s);
        }
        /** What it costs to be there: how much the user needs that spot, how near the pointer is, and the way. */
        private double cost(double k, boolean low, boolean flees, double s) {
            double g = free(k, low, 0, s), w = Math.max(1, r[1] - r[0]), far = Math.abs(k - x) / w;
            double n = Sight.need(k - HALF * s, k + HALF * s, r[2] - (low ? LOW : SITS) * s);
            if (low) n = Math.max(n, .5 * Sight.need(k - HALF * s, k + HALF * s, r[2] - SITS * s));                                          // right under the line somebody writes is not out of the way
            double calm = Math.max(0, 1 - n / .5), c = n * (low ? .6 + .4 * Math.max(0, Math.min(1, (n - .72) / .12)) : 1) + .40 * Math.max(0, 1 - (g - NEAR * s) / (NEAR * 2.4 * s));
            c += (low ? .15 : 0) + (flees ? .30 : .05) * far - .13 * calm * Math.max(0, 1 - Math.min(k - r[0], r[1] - k) / (90 * s));                       // corners are good, if they are quiet
            if (flees && pointer && (k - cx) * (x - cx) < 0) c += .12;                                                                     // not past the pointer
            return !Double.isNaN(liked) && Math.abs(k - liked) < 40 * s ? c - .20 * calm : c;
        }
        /** The best place now, in {@code to} and {@code next}; what it costs. */
        private double choose(boolean flees, double s) {
            double best = 1e9, most = -1; double step = 12 * s; int n = (int) ((r[1] - r[0]) / step); boolean found = false;
            for (int i = 0; i <= n; i++) { double k = i == n ? r[1] : r[0] + i * step;
                for (int l = 0; l < 2; l++) {
                    double g = free(k, l == 1, 0, s);
                    if (g >= CLEAR * s) { double c = cost(k, l == 1, flees, s); if (c < best) { best = c; to = k; next = l == 1; } found = true; }
                    else if (!found && g > most) { most = g; to = k; next = l == 1; }
                }
            }
            return found ? best : 9;
        }
        /** Off to the place that has been chosen. */
        private void off(boolean flees, long now, double s) {
            double d = Math.abs(to - x); moved = now; better = 0; hurry = flees;
            if (d < 14 * s && next == low) return;
            double least = 1e9; for (int i = 0; i <= 10; i++) least = Math.min(least, free(x + (to - x) * i / 10, false, 0, s));
            boolean under = low || next || flees && free(x, low, 0, s) < 34 * s || least < NEAR * .55 * s || d > (flees ? 620 : 900) * s;
            v = 0; set(under ? SINK : GO, now); tell2((flees ? under ? "ducks" : "runs" : under ? "slips over" : "strolls") + String.format(" %d%s>%d%s %.2f>%.2f", (int) x, low ? "low" : "", (int) to, next ? "low" : "", cost(x, low, flees, s), cost(to, next, flees, s)));
        }
        @Override boolean step(Mascot m, long now) {
            if (!on()) { if (!low && way != SINK && way != UNDER) return false; if (!ends) { ends = true; low = false; show(Acts.SIT); set(RISE, now); } }
            double s = Screens.scaling(); r = room(m); Point p = m.getAnchor(), c = Brain.cursorNow();
            if (Double.isNaN(x)) x = Math.max(r[0], Math.min(r[1], p.x)); x = Math.max(r[0], Math.min(r[1], x));
            if (c != null) { if (pointer) { mx += ((c.x - cx) / 40 - mx) * .45; my += ((c.y - cy) / 40 - my) * .45; } cx = c.x; cy = c.y; }
            pointer = c != null;
            boolean near = way != UNDER && near(x, low, s); if (near) met = now;
            switch (way) {
                case SIT: case NAP: {
                    if (near && now - moved > 160) { choose(true, s); off(true, now, s); break; }
                    if (now - looked > 500) {                                        // a better place, if it stays better for a while
                        looked = now; boolean fresh = now < eager || now - Sight.changed < 9000; double here = cost(x, low, false, s), best = choose(false, s);
                        if (here - best < (fresh || now - since > 15000 ? .07 : .13)) better = 0; else if (better == 0) better = now;
                        else if (now - better > (fresh ? 700 : 3500) && now - moved > (fresh ? 1500 : 12000) && now - met > 1200) { off(false, now, s); if (way != SIT && way != NAP) break; }
                    }
                    if (way == SIT && !low && now - moved > 8 * 60000L && now - met > 8 * 60000L) set(NAP, now);              // so quiet that she falls asleep
                    if (way == NAP) show(Acts.ASLEEP); else if (low) show(Acts.LIE); else show(pointer && now - met < 1800 && now - since < 1800 ? Acts.LOOK_UP : Acts.SIT);
                    m.setLookRight(way == SIT && !low && clip == Acts.LOOK_UP ? cx > x : x < (r[0] + r[1]) / 2.0);
                    break;
                }
                case GO: {
                    if (near && !hurry || hurry && now - moved > 240 && near(to, next, s)) { choose(true, s); off(true, now, s); if (way != GO) break; }
                    double d = to - x, top = (hurry ? 21 : 2) * s, want = Math.signum(d) * Math.min(top, Math.max((hurry ? 5 : 2) * s, Math.abs(d) * .34));       // starts at once, slows down before she is there
                    v += Math.max(-7 * s, Math.min(7 * s, want - v)); if (Math.abs(d) <= Math.max(2, Math.abs(v))) { x = to; low = next; set(SIT, now); show(Acts.SIT); break; }
                    x += v; goes(m, v); break;
                }
                case SINK: if (now - since >= SINKS) { choose(hurry, s); wait = (long) (260 + Math.abs(to - x) / (2.6 * s)); x = to; low = next; set(UNDER, now); } break;
                case UNDER: if (now - since > wait) { if (near(x, low, s)) { choose(true, s); x = to; low = next; since = now; wait = 300; } else { show(low ? Acts.LIE : Acts.SIT); m.setLookRight(x < (r[0] + r[1]) / 2.0); set(RISE, now); } } break;
                case RISE: if (near && !ends) { choose(true, s); hurry = true; moved = now; set(SINK, now); } else if (now - since > (low ? 420 : RISES + 520)) { if (ends) return false; set(SIT, now); } break;
                default: return false;
            }
            Acts.at(m, x, r[2]); body(s);
            return true;
        }
        private void body(double s) { int w = (int) ((way == GO ? 92 : low ? 78 : 58) * s), h = (int) ((way == GO ? 134 : low ? 52 : 118) * s); Sight.self(way == UNDER ? new Rectangle() : new Rectangle((int) x - w, r[2] - h, 2 * w, h + 4)); }
        @Override Hide.View view(long now) {
            if (r == null || way == GO || way == NAP || way == SIT && !low) return null;
            Hide.View w = new Hide.View(); double s = Screens.scaling(), t = now - since; w.floor = r[2]; double all = (low ? 66 : 132), rest = low ? DOWN : 0;
            if (way == UNDER) w.nothing = true;
            else if (way == SIT) w.down = rest * s;
            else if (way == SINK) { double k = Math.min(1, t / SINKS); w.down = (rest + (all - rest) * k * k) * s; if (k >= 1) w.nothing = true; }
            else if (low) w.down = (all - (all - rest) * Acts.ease(t / 420)) * s;
            else { double peek = 74, k = t < 300 ? (all - (all - peek) * Acts.ease(t / 300)) : t < 820 ? peek : peek * (1 - Acts.ease((t - 820) / 320)); w.down = k * s; }           // first only the eyes, then all of her
            return w;
        }
        @Override void dropped(Mascot m) { if (on() && way != SIT) { set(SIT, System.currentTimeMillis()); } }
    }
    /** Test hook: what she does. */
    static volatile java.util.function.Consumer<String> told = null;
    private static void tell2(String s) { log.fine(s); java.util.function.Consumer<String> c = told; if (c != null) c.accept(s); }

    /** Is she still at it? She was picked up, fell down or came back from a film: then she goes on. */
    private static void watch(final Mascot m, final int t) {
        if (!on() || t != turn || Brain.left(m)) { if (!on()) Sight.stop(); return; }
        try { look(m); } catch (Throwable e) { log.log(Level.FINE, "quiet", e); }
        Brain.later(200, () -> watch(m, t));
    }
    private static boolean carried = false;
    private static void look(Mascot m) {
        String b = Brain.behaviorName(m); Shy p = part; Point at = m.getAnchor(); int[] r = room(m);
        if (Cinema.on() || p == null) return;
        if (m.isDragging() || b.equals("Dragged") || b.equals("Thrown")) { carried = true; return; }
        if (!m.isAnimating() || m.isPaused() || b.startsWith("Fall")) return;                                // her menu is open, or she is in the air
        if (Math.abs(at.y - r[2]) > 2) { Brain.letGo(m); return; }                                           // on a window or a wall: down first
        if (b.equals("Quiet") && Acts.of(m) == p) { carried = false; return; }
        p.x = Double.NaN; p.way = Shy.SIT; p.low = false; p.since = p.moved = System.currentTimeMillis(); if (carried) p.liked = at.x; carried = false;            // she likes it where she was put
        Acts.start(m, "Quiet", p);
    }

    private static long counted = 0;                                   // the last minute that is in the diary; those of a round that was broken off count too
    /** Every second. */
    static void tick(long now) {
        if (until > 0) { if (counted == 0) counted = now; while (now - counted >= minute - Math.min(1500, minute / 20) && now <= until + minute) { counted += minute; Diary.count("focus"); } } else counted = 0;
        if (until > 0 && now >= until) {
            until = 0; counted = 0; Sight.stop(); Diary.count("rounds");
            for (Mascot o : Brain.mascots()) if (seated(o)) Brain.actSoon(o, 6, "StandUp");
            tell("focus.done");
            ask("Time for a break", "You focused for " + minutes(last), new String[]{"Break for " + REST + " minutes", "One more round", "No thanks"}, k -> { if (k == 0) rest = System.currentTimeMillis() + REST * minute; else if (k == 1) start(last, null); });
        } else if (rest > 0 && now >= rest) {
            rest = 0;
            tell("remind.due.none");
            ask("Break is over", "Focus for another " + minutes(last) + "?", new String[]{"One more round", "That's it for today"}, k -> { if (k == 0) start(last, null); });
        }
    }
    /** Test hook: the question that is on the screen. */
    static volatile java.util.function.IntConsumer asked = null;
    private static void ask(String title, String text, String[] buttons, final java.util.function.IntConsumer then) {
        close();
        asked = k -> { close(); asked = null; then.accept(k); };
        if (!noCards) card = Toast.card(title, text, null, buttons, k -> { java.util.function.IntConsumer a = asked; if (a != null) a.accept(k); });
    }

    /** A cookie for the user, for the work: it lies there until it is taken, or given to one of them. */
    private static void prize(Mascot m) throws InterruptedException {
        long end = System.currentTimeMillis() + 12000; Thread.sleep(700); while (Brain.midTalk(m) && System.currentTimeMillis() < end) Thread.sleep(100);
        if (Rps.on()) return;
        Cookie.Piece p = Cookie.drop(m.getAnchor().x + (m.isLookRight() ? 1 : -1) * 30 * Screens.scaling(), m.getAnchor().y - 62 * Screens.scaling(), null); if (p == null) return;
        p.yours = true; Bank.earned(1);
    }
    /** Comes to the mouse and says it. */
    private static void tell(final String what) {
        Mascot f = Brain.first(who);
        final Mascot m = f != null ? f : Brain.greeter();
        if (m == null) return;
        Thread t = new Thread(() -> {
            try {
                Brain.go(m, "ChaseMouse");
                if (Cfg.on("RemindSound")) AudioOut.playWavBytes(Focus.class, AudioOut.chimeWav());
                long end = System.currentTimeMillis() + 5000;
                while (System.currentTimeMillis() < end && Brain.behaviorName(m).equals("ChaseMouse")) Thread.sleep(100);
                Thread.sleep(400);
                if (what.equals("focus.done") && Cfg.on("Cookies")) prize(m);
            } catch (Throwable e) { log.log(Level.WARNING, "focus", e); }
        }, "MiraFocus");
        t.setDaemon(true);
        t.start();
    }

    /** What they do of their own accord meanwhile: sit, lie, look; nothing that runs about. */
    static double weight(String name) {
        if (name.startsWith("Sit") || name.equals("LieDown")) return 4;
        if (name.equals("StandUp")) return 0.4;
        if (Brain.protectedBehavior(name) && !name.startsWith("Fall") && !name.equals("Dragged") && !name.equals("Thrown")) return 0;
        return name.equals("ChaseMouse") || name.startsWith("Run") || name.startsWith("Dash") || name.startsWith("Jump") || name.startsWith("Climb") || name.startsWith("Crawl") ? 0 : 0.03;
    }
}
