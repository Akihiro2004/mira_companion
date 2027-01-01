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
        final boolean always = minutes == ALWAYS; if (Advanced.on()) Advanced.stop();
        if (!always) last = minutes <= 0 ? USUAL : Math.min(240, minutes);
        close(); rest = 0;
        Brain.stopDancing();
        if (m == null) m = Brain.first(who);
        if (m == null) { List<Mascot> all = Brain.mascots(); if (all.isEmpty()) return; m = all.get(0); }
        who = Brain.base(m.getImageSet());
        for (Mascot o : Brain.mascots()) { Brain.life(o).boredom = Math.min(30, Brain.life(o).boredom); }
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
        if (was) for (Mascot o : Brain.mascots()) if (seated(o)) Brain.actSoon(o, 6, "HeartHeartHeart", "StandUp");
    }
    private static void close() { Toast t = card; card = null; if (t != null) t.shut(); }

    // ------------------------------------------------------------ out of the way

    /** How near the pointer may come to her (at her normal size), and how far away the next place has to be. */
    static final double NEAR = 125, CLEAR = 175;
    private static final double HALF = 50, SITS = 112;                                   // half her width; how tall she is when she sits
    private static volatile Shy part = null; private static int turn = 0;
    static double costs(double k, double s) { Shy p = part; return p == null ? 0 : p.cost(k, false, s); }
    static String place() { Shy p = part; return p == null ? "none" : "SIT GO CAUGHT NAP".split(" ")[p.way]; }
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
     * She sits where she is least in the way, runs from the pointer on her own feet and at her own speed, and looks for a better place when the screen changes.
     * In a corner she turns round and runs past the pointer. Who catches her may click her: she stops and looks up for a moment.
     */
    private static final class Shy extends Acts.Part {
        static final int SIT = 0, GO = 1, CAUGHT = 2, NAP = 3;
        static final long STAYS = 2200;
        int way = SIT; long since = System.currentTimeMillis(), moved = 0, met = since, looked = 0, better = 0, on = 0, eager; double x = Double.NaN, to, v, liked = Double.NaN; boolean hurry, past;
        double cx, cy, mx, my; boolean pointer; int[] r;

        private void set(int w, long now) { way = w; since = now; }
        private double free(double k, double ahead, double s) { return pointer ? gap(cx + mx * ahead, cy + my * ahead, k, r[2], SITS, s) : 1e9; }
        /** Is the pointer there, or about to be there? */
        private boolean near(double k, double s) {
            if (free(k, 0, s) < NEAR * s) return true;
            return Math.hypot(mx, my) * 1000 > 260 * s && free(k, 260, s) < NEAR * .8 * s && free(k, 260, s) < free(k, 0, s);
        }
        /** The way there leads past the pointer. */
        private boolean passes(double k) { return pointer && (k - cx) * (x - cx) < 0; }
        /** What it costs to be there: how much the user needs that spot, how near the pointer is, and the way. */
        private double cost(double k, boolean flees, double s) {
            double w = Math.max(1, r[1] - r[0]), far = Math.abs(k - x) / w, n = Sight.need(k - HALF * s, k + HALF * s, r[2] - SITS * s), calm = Math.max(0, 1 - n / .5);
            double c = n + .40 * Math.max(0, 1 - (free(k, 0, s) - NEAR * s) / (NEAR * 2.4 * s)) + (flees ? .30 : .05) * far - .13 * calm * Math.max(0, 1 - Math.min(k - r[0], r[1] - k) / (90 * s));     // corners are good, if they are quiet
            if (flees && passes(k)) c += .8;                                                                                               // away from it, and past it only out of a corner
            if (flees && way == GO && hurry && (k - x) * v < 0) c += .9;                                                                   // no to and fro
            return !Double.isNaN(liked) && Math.abs(k - liked) < 40 * s ? c - .20 * calm : c;
        }
        /** The best place now, in {@code to}; what it costs. */
        private double choose(boolean flees, double s) {
            double best = 1e9, most = -1, step = 12 * s; int n = (int) ((r[1] - r[0]) / step); boolean found = false;
            for (int i = 0; i <= n; i++) { double k = i == n ? r[1] : r[0] + i * step, g = free(k, 0, s);
                if (g >= CLEAR * s) { double c = cost(k, flees, s); if (c < best) { best = c; to = k; } found = true; }
                else if (!found && g > most) { most = g; to = k; }
            }
            return found ? best : 9;
        }
        /** Off to the place that has been chosen. */
        private void off(boolean flees, long now, double s) {
            moved = now; better = 0; if (Math.abs(to - x) < 14 * s) return;
            if (way != GO) v = 0; hurry = flees; past = passes(to); set(GO, now);
            tell2((past ? "runs past" : flees ? "runs" : "strolls") + String.format(" %d>%d %.2f>%.2f", (int) x, (int) to, cost(x, flees, s), cost(to, flees, s)));
        }
        @Override boolean step(Mascot m, long now) {
            if (!on()) return false;
            double s = Screens.scaling(); r = room(m); Point p = m.getAnchor(), c = Brain.cursorNow();
            if (Double.isNaN(x)) x = p.x; x = Math.max(r[0], Math.min(r[1], x));
            if (c != null) { if (pointer) { mx += ((c.x - cx) / 40 - mx) * .45; my += ((c.y - cy) / 40 - my) * .45; } cx = c.x; cy = c.y; }
            pointer = c != null;
            boolean near = near(x, s); if (near) met = now;
            if (free(x, 0, s) >= 1) { if (on <= now) on = 0; } else if (on == 0) on = now;
            if (way != CAUGHT && on > 0 && now - on > (way == GO && past ? 800 : 120) && now - moved > (way == GO ? 0 : 400)) { v = 0; past = false; set(CAUGHT, now); tell2("caught"); }      // running past it is not being caught
            switch (way) {
                case CAUGHT:
                    show(Acts.LOOK_UP); m.setLookRight(cx > x);
                    if (now - since > STAYS || free(x, 0, s) >= 1 && now - since > 700) { set(SIT, now); on = now + 1200; if (near) { choose(true, s); off(true, now, s); } }
                    break;
                case SIT: case NAP: {
                    if (near && now - moved > 160) { choose(true, s); off(true, now, s); if (way == GO) break; }
                    if (now - looked > 500) {                                        // a better place, if it stays better for a while
                        looked = now; boolean fresh = now < eager || now - Sight.changed < 9000; double here = cost(x, false, s), best = choose(false, s);
                        if (here - best < (fresh || now - since > 15000 ? .07 : .13)) better = 0; else if (better == 0) better = now;
                        else if (now - better > (fresh ? 700 : 3500) && now - moved > (fresh ? 1500 : 12000) && now - met > 1200) { off(false, now, s); if (way == GO) break; }
                    }
                    if (way == SIT && now - moved > 8 * 60000L && now - met > 8 * 60000L) set(NAP, now);              // so quiet that she falls asleep
                    if (way == NAP) show(Acts.ASLEEP); else show(pointer && now - met < 1800 && now - since < 1800 ? Acts.LOOK_UP : Acts.SIT);
                    m.setLookRight(clip == Acts.LOOK_UP ? cx > x : x < (r[0] + r[1]) / 2.0);
                    break;
                }
                default: {
                    if (near && !hurry || hurry && !past && now - moved > 240 && near(to, s)) { choose(true, s); off(true, now, s); }
                    double d = to - x, top = (hurry ? Acts.DASHES : Math.abs(d) > 260 * s ? Acts.RUNS : Acts.WALKS) * s, want = Math.signum(d) * Math.min(top, Math.max(2 * s, Math.abs(d) * .34));       // slows down before she is there
                    v += Math.max(-4 * s, Math.min(4 * s, want - v)); if (Math.abs(d) <= Math.max(2, Math.abs(v))) { x = to; past = false; set(SIT, now); show(Acts.SIT); break; }
                    x += v; goes(m, v);
                }
            }
            Acts.at(m, x, r[2]); int w = (int) ((way == GO ? 92 : 58) * s), h = (int) ((way == GO ? 134 : 118) * s); Sight.self(new Rectangle((int) x - w, r[2] - h, 2 * w, h + 4));
            return true;
        }
        @Override void dropped(Mascot m) { if (on() && way != SIT) set(SIT, System.currentTimeMillis()); }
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
        p.x = Double.NaN; p.way = Shy.SIT; p.since = p.moved = System.currentTimeMillis(); if (carried) p.liked = at.x; carried = false;            // she likes it where she was put
        Acts.start(m, "Quiet", p);
    }

    private static long counted = 0;                                   // the last minute that is in the diary; those of a round that was broken off count too
    /** Every second. */
    static void tick(long now) {
        if (until > 0) { if (counted == 0) counted = now; while (now - counted >= minute - Math.min(1500, minute / 20) && now <= until + minute) { counted += minute; Diary.count("focus"); } } else counted = 0;
        if (until > 0 && now >= until) {
            until = 0; counted = 0; Sight.stop(); Diary.count("rounds"); for (Mascot o : Brain.mascots()) Mood.feel(o, "focus");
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
                AudioOut.play(AudioOut.BELL, Focus.class, AudioOut.chimeWav());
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
