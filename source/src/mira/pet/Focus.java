package mira.pet;

import mira.engine.Mascot;
import java.awt.Point;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Focus mode: she sits in a corner, does nothing else and keeps out of the pointer's way, for so many minutes or until it is turned off. After a round with an end she comes and says that it is time for a rest. */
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
        if (!noCards) Toast.show("Focus is on", always ? "Until you turn it off" : minutes(last) + ", until " + end);
        log.info("focus: " + (always ? "always" : last + " min"));
    }

    public static void stopNow() { stop(Brain.first(who)); }
    /** Enough of it before the time is up. */
    static void stop(Mascot m) {
        boolean was = on() || resting();
        until = rest = 0;
        close();
        if (Cfg.on("FocusAlways")) Cfg.setAndStore("FocusAlways", "false");
        if (was) for (Mascot o : Brain.mascots()) if (seated(o)) Brain.actSoon(o, 6, "HeartHeartHeart", "StandUp");
    }
    private static void close() { Toast t = card; card = null; if (t != null) t.shut(); }

    // ------------------------------------------------------------ out of the way

    /** For the action "Quiet": where she is to sit, whether she runs there, and whether she looks up at the pointer before she goes. */
    private static volatile int goal = 0; private static volatile boolean hurry = false, shy = false;
    public static int goal() { return goal; }
    public static boolean hurry() { return hurry; }
    public static boolean shy() { return shy; }

    private static int home = 0, turn = 0; private static boolean carried = false;
    private static long close = 0, away = 0, moved = 0, still = 0;
    private static boolean seated(Mascot m) { return Brain.behaviorName(m).startsWith("Quiet"); }

    /** She takes the corner that is nearer to her, unless the pointer is there. */
    private static void settle(Mascot m) {
        int[] r = room(m); Point c = Brain.cursorNow(); int x = m.getAnchor().x, a = x - r[0] < r[1] - x ? 0 : 1; double s = Screens.scaling();
        if (c != null && gap(c, r[a], r[2], s) < 160 * s) a = 1 - a;
        home = r[a]; carried = false; close = away = 0; still = System.currentTimeMillis();
        go(m, home, Math.abs(home - x) > 500, false);
        final int t = ++turn; Brain.later(500, () -> watch(m, t));
    }
    /** Where she can sit without being cut off: the first and the last place, and the floor. */
    private static int[] room(Mascot m) {
        mira.engine.environment.Area w = m.getEnvironment().getWorkArea(); int e = (int) (62 * Screens.scaling());
        return new int[]{w.getLeft() + e, w.getRight() - e, w.getBottom()};
    }
    /** From the pointer to somebody who sits there; 0: it is on her. */
    static double gap(Point c, int x, int floor, double s) {
        double dx = Math.max(0, Math.abs(c.x - x) - 52 * s), dy = Math.max(0, Math.max(floor - 112 * s - c.y, c.y - floor));
        return Math.hypot(dx, dy);
    }
    /** The best place away from the pointer: near to her, a corner if there is one, and not past the pointer if that can be helped. */
    static int refuge(int x, Point c, int[] room, double s) {
        double free = 210 * s, best = Double.MAX_VALUE; int to = x;
        for (int k : new int[]{room[0], room[1], (int) (c.x - free), (int) (c.x + free)}) {
            if (k < room[0] || k > room[1] || Math.abs(k - c.x) < free * .95) continue;
            double cost = Math.abs(k - x) + ((k - c.x) * (double) (x - c.x) < 0 ? 200 * s : 0) - (k == room[0] || k == room[1] ? 150 * s : 0);
            if (cost < best) { best = cost; to = k; }
        }
        return to;
    }
    private static void go(Mascot m, int x, boolean run, boolean look) { goal = x; hurry = run; shy = look; moved = System.currentTimeMillis(); Brain.actSoon(m, 8, "Quiet"); }

    /** Eight times a second as long as it lasts. */
    private static void watch(final Mascot m, final int t) {
        if (!on() || t != turn || Brain.left(m)) return;
        try { look(m); } catch (Throwable e) { log.log(Level.FINE, "quiet", e); }
        Brain.later(125, () -> watch(m, t));
    }
    private static void look(Mascot m) {
        long now = System.currentTimeMillis(); String b = Brain.behaviorName(m); int[] r = room(m); Point p = m.getAnchor();
        if (Cinema.on()) return;
        if (m.isDragging() || b.equals("Dragged") || b.equals("Thrown")) { carried = true; return; }
        if (!m.isAnimating() || m.isPaused() || b.startsWith("Fall")) return;                                // her menu is open, or she is in the air
        if (Math.abs(p.y - r[2]) > 2) { Brain.letGo(m); return; }                                            // on a window or a wall: down first
        if (carried) { carried = false; home = Math.max(r[0], Math.min(r[1], p.x)); go(m, home, false, false); return; }      // she stays where she was put
        if (!seated(m)) { if (now - moved > 2500) go(m, home, false, false); return; }
        Point c = Brain.cursorNow(); if (c == null) return;
        double s = Screens.scaling(), d = gap(c, p.x, r[2], s);
        if (d > 85 * s) close = 0; else if (close == 0) close = now;
        // the pointer that comes straight to her wants her menu: she waits a little before she goes
        if (close > 0 && now - close > (d == 0 ? 1600 : 650) && now - moved > 1800) {
            int to = refuge(p.x, c, r, s); close = 0; away = 0; still = now;
            if (to != p.x) go(m, to, d < 30 * s || Math.abs(to - p.x) > 450 * s, true);
            return;
        }
        if (Math.abs(p.x - home) > 30 && b.equals("Quiet") && now - moved > 6000) {                             // back to her corner when it has been free for a while
            boolean free = gap(c, home, r[2], s) > 260 * s && gap(c, (home + p.x) / 2, r[2], s) > 160 * s;
            if (!free) away = now; else if (away == 0) away = now; else if (now - away > 20000) { away = 0; still = now; go(m, home, false, false); }
        } else if (b.equals("Quiet") && now - still > 8 * 60000L) Brain.actNow(m, "QuietNap");                  // so quiet that she falls asleep
    }

    private static long counted = 0;                                   // the last minute that is in the diary; those of a round that was broken off count too
    /** Every second. */
    static void tick(long now) {
        if (until > 0) { if (counted == 0) counted = now; while (now - counted >= minute - Math.min(1500, minute / 20) && now <= until + minute) { counted += minute; Diary.count("focus"); } } else counted = 0;
        if (until > 0 && now >= until) {
            until = 0; counted = 0; Diary.count("rounds");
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
