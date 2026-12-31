package mira.pet;

import mira.engine.Main;
import mira.engine.Manager;
import mira.engine.Mascot;
import mira.engine.Extras;
import mira.engine.config.Configuration;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Mood, boredom and affection, clicks, and whatever has to be looked at once a second. Runs on one daemon thread.
 * Every entry point catches Throwable: a feature error must never take the mascots down.
 */
public final class Brain {
    private static final Logger log = Logger.getLogger(Brain.class.getName());
    static final Random rnd = new Random();

    public static final class Life {
        public double mood = 60, boredom = 0, affinity = 50;
        public long sulkUntil = 0, lastTouch = System.currentTimeMillis();
        final Deque<Long> throwsAt = new ArrayDeque<Long>();
        String lastBehavior = "";
        /** How often she has had something lately (Mood), and when she does something of her own next. */
        final Map<String, double[]> had = new java.util.HashMap<String, double[]>();
        long idea = 0;
        /** Counts what the user asked it to do: only the last wish is still followed up. */
        volatile int order = 0;
        /** While a reaction to a poke or a pat is on screen, another click is another poke, not "be quiet". */
        volatile long pokeUntil = 0;
        volatile long lastPat = 0;
        /** What it sits on inside a full-screen window, and when it goes there again. */
        Ledges.Ledge sat = null;
        long nextVisit = 0, nextTop = 0, leaves = 0, fell = 0;
        int falls = 0;
        public boolean sulking() { return System.currentTimeMillis() < sulkUntil; }
    }

    private static final Map<Mascot, Life> lives = new WeakHashMap<Mascot, Life>();
    private static volatile boolean started = false;
    private static long tickNo = 0;
    private Brain() {}

    // ------------------------------------------------------------ lifecycle

    public static synchronized void start() {
        if (started) return;
        started = true;
        try {
            try { MenuAim.install(); } catch (Throwable t) { log.log(Level.WARNING, "menu aim", t); }
            Reminders.load();
            Updater.start();
            Thread t = new Thread(() -> {
                while (true) {
                    try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
                    try { tick(); } catch (Throwable e) { log.log(Level.FINE, "brain tick", e); }
                }
            }, "MiraBrain");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            t.start();
            Ledges.start();
            if (Cfg.on("FocusAlways")) later(3000, () -> Focus.start(Focus.ALWAYS, null));
            Music.start();
            log.info("started");
        } catch (Throwable e) {
            log.log(Level.WARNING, "brain start failed", e);
        }
    }

    public static void shutdown() {
        try { AudioOut.stopAll(); } catch (Throwable t) { }
    }

    /** Those who have left the screen. A line that was still being thought up, or whose voice was still being made, must not bring them back: its words stayed in the air for good. */
    private static final java.util.Set<Mascot> left = java.util.Collections.newSetFromMap(new WeakHashMap<Mascot, Boolean>());      // lock: lives
    public static boolean left(Mascot m) { synchronized (lives) { return left.contains(m); } }

    public static Life life(Mascot m) {
        synchronized (lives) {
            if (left.contains(m)) return new Life();                            // nothing of it is kept
            Life l = lives.get(m);
            if (l == null) {
                l = new Life();
                l.affinity = savedAffinity(m.getImageSet()); Mood.load(base(m.getImageSet()), l);
                lives.put(m, l);
            }
            return l;
        }
    }

    static double savedAffinity(String set) {
        try { return Math.max(0, Math.min(100, Double.parseDouble(Cfg.get("Affinity." + base(set))))); } catch (Exception e) { return 50; }
    }

    static String base(String set) { return set; }

    // ------------------------------------------------------------ mascots

    private static Method getManager;
    private static Field mascotsField;

    @SuppressWarnings("unchecked")
    public static List<Mascot> mascots() {
        try {
            if (getManager == null) { getManager = Main.class.getDeclaredMethod("getManager"); getManager.setAccessible(true); }
            List<Mascot> l = (List<Mascot>) engineList((Manager) getManager.invoke(Main.getInstance()));
            return copy(l);
        } catch (Throwable t) { return new ArrayList<Mascot>(); }
    }
    /**
     * The list as it is now, WITHOUT waiting for the engine. The engine holds its list while it moves everybody, and they ask for things of ours meanwhile (cookies, whose turn it is);
     * whoever holds one of those and waited here for the list stopped everything for good (27 December: the cookies). Two looks that agree: not in the middle of a change.
     */
    @SuppressWarnings("unchecked")
    public static List<Mascot> copy(List<Mascot> l) {
        Object[] a = l.toArray();
        for (int i = 0; i < 1000; i++) {
            Object[] b = l.toArray();
            boolean same = Arrays.equals(a, b);
            for (int k = 0; same && k < b.length; k++) same = b[k] != null;
            if (same) break;
            a = b;
            if (i > 20) Thread.yield();
        }
        List<Mascot> r = new ArrayList<Mascot>(a.length);
        for (Object o : a) if (o != null && !r.contains(o)) r.add((Mascot) o);
        return r;
    }
    /** For the tests: called whenever somebody is about to take the lock of the engine. */
    public static volatile Runnable locking = null;

    /** The list the engine holds while it moves everybody (see Mascot.engineLock). */
    public static Object engineList(Manager mgr) {
        if (mgr == null) return null;
        try {
            if (mascotsField == null) { Field f = Manager.class.getDeclaredField("mascots"); f.setAccessible(true); mascotsField = f; }
            return mascotsField.get(mgr);
        } catch (Throwable t) { return null; }
    }

    /**
     * How many there are (of this character, or all when null), without waiting for the engine: the conditions in the behaviour files ask for it,
     * also on the event thread and while holding locks of their own.
     */
    @SuppressWarnings("unchecked")
    public static int engineCount(Manager mgr, String set) {
        List<Mascot> l = (List<Mascot>) engineList(mgr);
        if (l == null) return 0;
        if (set == null) return l.size();
        int n = 0;
        for (Object o : l.toArray()) if (o != null && set.equals(((Mascot) o).getImageSet())) n++;
        return n;
    }

    static Mascot first(String set) {
        for (Mascot m : mascots()) if (set.equals(base(m.getImageSet()))) return m;
        return null;
    }

    static boolean onFloor(Mascot m) {
        try { return m.getEnvironment().getFloor().isOn(m.getAnchor()); } catch (Throwable t) { return false; }
    }

    static String behaviorName(Mascot m) {
        try { String s = m.getBehavior().toString(); return s.startsWith("Behavior(") ? s.substring(9, s.length() - 1) : s; } catch (Throwable t) { return ""; }
    }

    /**
     * Behaviours that must never be cut short: held, thrown, falling, or with a window in her hands.
     */
    static boolean protectedBehavior(String b) {
        return b != null && (b.equals("Dragged") || b.equals("Thrown") || b.startsWith("Fall") || b.contains("ThrowIE"));
    }

    /** True when the brain may replace the mascot's current behaviour. */
    public static boolean interruptible(Mascot m) {
        try {
            if (m == null || m.isDragging() || Extras.isBusy(m) || Petting.isOn(m) || Ledges.travels(m) || Errand.pending(m)) return false;
            String b = behaviorName(m);
            return !protectedBehavior(b) && !b.equals("ChaseMouse") && !b.equals("Dance") && !b.equals("ShellSlide") && !b.equals("Snack") && !b.equals("Sing") && !b.equals("Ride") && !b.equals("Carry") && !b.equals("Want") && !b.equals("Rps") && !b.equals("Lonely") && !b.equals("Play") && !b.equals("Photo") && !b.equals("Eve") && !b.equals("Rum") && !b.equals("Ram") && !b.equals("Hide") && !b.equals("Listen") && !b.equals("Doze") && !b.equals("Yawn");           // on its way to the mouse, dancing or singing: no other idea of its own in between
        } catch (Throwable t) { return false; }
    }

    /** Carrying a window: this must never be cut short. */
    static boolean contact(String b) { return b.contains("ThrowIE"); }

    /**
     * For what the user asks for (clicks, talk box): only real contact, being held or flying can stop it.
     * act() below is for the brain's own ideas and also leaves alone asking for a hug or running to somebody, which they do much of the time.
     */
    static boolean actNow(Mascot m, String name) {
        try {
            if (m == null || Extras.isBusy(m) || Petting.isDown(m) || (Cinema.on() || Focus.on() && !name.startsWith("Quiet"))) return false;
            String b = behaviorName(m);
            if (b.equals("Dragged") || contact(b) || (b.equals("Thrown") || b.startsWith("Fall")) && !onFloor(m)) return false;
            Configuration c = Main.getInstance().getConfiguration(m.getImageSet());
            if (c == null || !c.getBehaviorNames().contains(name) || Extras.menuBlockReason(m, c, name) != null) return false;
            m.setBehavior(c.buildBehavior(name));
            return true;
        } catch (Throwable t) {
            log.log(Level.FINE, "actNow " + name, t);
            return false;
        }
    }

    /** Something the user asked for: at once if possible, otherwise as soon as it is free. Comes down from a wall when it has to. False when it cannot do that at all. */
    static boolean go(Mascot m, String... names) {
        Configuration c = Main.getInstance().getConfiguration(m.getImageSet());
        boolean knows = false;
        if (c != null) for (String n : names) knows |= c.getBehaviorNames().contains(n);
        if (!knows) return false;
        goSoon(m, ++life(m).order, 60, names);
        return true;
    }

    private static void goSoon(final Mascot m, final int order, final int tries, final String... names) {
        if (life(m).order != order) return;
        for (String n : names) if (actNow(m, n)) return;
        letGo(m);
        if (tries > 1) later(300, () -> goSoon(m, order, tries - 1, names));
    }

    /** Starts a behavior if the character has it and nothing blocks it (never cuts a hug / throw / fall short). */
    public static boolean act(Mascot m, String name) {
        try {
            if (m == null || m.isDragging() || Focus.on() || Cinema.on() || !interruptible(m)) return false;
            Configuration c = Main.getInstance().getConfiguration(m.getImageSet());
            if (c == null || !c.getBehaviorNames().contains(name)) return false;
            if (Extras.menuBlockReason(m, c, name) != null) return false;
            m.setBehavior(c.buildBehavior(name));
            return true;
        } catch (Throwable t) {
            log.log(Level.FINE, "act " + name, t);
            return false;
        }
    }

    // ------------------------------------------------------------ state queries

    public static boolean busy() { return Perf.cpuBusy() || Desktop.foregroundFullscreen(); }
    public static boolean quiet() { return Focus.on() || Cinema.on(); }

    // ------------------------------------------------------------ the tick

    static void tick() {
        tickNo++;
        long now = System.currentTimeMillis();
        if (tickNo % 3 == 1) { try { Perf.sample(); } catch (Throwable t) { } }
        tidy(now);
        if (Hush.look()) return;                                                   // the screen is locked: they rest
        Acts.tick();
        boolean lifeOn = Cfg.on("Life");
        Point cursor = null;
        try { PointerInfo pi = MouseInfo.getPointerInfo(); if (pi != null) cursor = pi.getLocation(); } catch (Throwable t) { }
        List<Mascot> all = mascots();
        for (Mascot m : all) {
            try {
                Life l = life(m);
                String b = behaviorName(m);
                if (!b.equals(l.lastBehavior)) {
                    l.lastBehavior = b;
                }
                if (b.endsWith("Blush") || Petting.isDown(m)) onPetted(m);       // still being rubbed (each press already counted as a pat)
                if (m.isDragging()) l.lastTouch = now;
                if (!lifeOn) continue;
                Mood.tick(m, l, now, all);
                if (l.sulking() && cursor != null) avoidCursor(m, cursor);
                if (Focus.on()) l.boredom = Math.min(l.boredom, 30);
                if (l.boredom >= 100 && !l.sulking() && !m.isDragging() && !Extras.isBusy(m)) lonely(m, l, all);
            } catch (Throwable t) { log.log(Level.FINE, "life", t); }
        }
        if (tickNo % 60 == 0) saveAffinity(all);
        try { perch(now, all); } catch (Throwable t) { log.log(Level.FINE, "perch", t); }
        try { Reminders.tick(now); } catch (Throwable t) { log.log(Level.FINE, "reminders", t); }
        try { Lonely.tick(now); } catch (Throwable t) { log.log(Level.FINE, "lonely", t); }
        try { Hide.tick(); } catch (Throwable t) { log.log(Level.FINE, "hide", t); }
        try { Diary.tick(now); } catch (Throwable t) { log.log(Level.FINE, "diary", t); }
        try { Cinema.tick(now); } catch (Throwable t) { log.log(Level.FINE, "cinema", t); }
        try { Day.tick(all); } catch (Throwable t) { log.log(Level.FINE, "day", t); }
        try { Focus.tick(now); } catch (Throwable t) { log.log(Level.FINE, "focus", t); }
    }

    private static long tidied = 0; private static int again = 0;
    /**
     * Gives back what is no longer used. Java would rather take more from Windows than look for it; it takes some 40 ms, so only while nothing moves.
     * It hands the memory back in four rounds (0, 10, 40, 100 %).
     */
    private static void tidy(long now) {
        Runtime r = Runtime.getRuntime(); long all = r.totalMemory() >> 20;
        if (again == 0 && (all < 72 || now - tidied < 90000) || now - tidied < 3000) return;
        if (Fireworks.on() || Games.on() || Toys.any() && !Focus.on()) return;
        for (Mascot m : mascots()) { String b = behaviorName(m); if (m.isDragging() || !(b.startsWith("Sit") || b.equals("LieDown") || b.equals("StandUp") || b.equals("Doze") || b.equals("Quiet") || Cinema.on())) return; }
        again = again == 0 ? 3 : again - 1; tidied = now; System.gc();
    }

    // ------------------------------------------------------------ inside a window that fills the screen

    /** A web page or a game fills the screen: now and then they go and sit on something in it (see Ledges), and say so. */
    private static void perch(long now, List<Mascot> all) {
        boolean any = Ledges.any();
        int n = 0;
        for (Mascot m : all) {
            Life l = life(m);
            Long d = Ledges.dropped.remove(m);
            if (d != null && now - d < 4000) {
                l.falls = now - l.fell > 180000 ? 1 : l.falls + 1;                  // a film, or somebody who scrolls all the time: it takes longer and longer until they try again
                l.fell = now; l.sat = null;
                l.nextVisit = now + (6000 + rnd.nextInt(9000)) * (1L << Math.min(5, l.falls - 1));
                
            }
            d = Ledges.gaveWay.remove(m);
            if (d != null && now - d < 4000) { l.nextVisit = now + 20000 + rnd.nextInt(20000);  }
            if (!any) {
                l.sat = null; if (l.falls == 0 || now - l.fell > 180000) l.nextVisit = 0;
                // the window in front: soon after it has come, and now and then after that; she is lazier when she is tired
                if (Ledges.onTop(m)) {
                    l.nextTop = now + 40000 + rnd.nextInt(50000); if (l.leaves == 0) l.leaves = now + 45000 + rnd.nextInt(60000);
                    if (now > l.leaves && interruptible(m) && Ledges.leap(m, m.getAnchor().x + (rnd.nextBoolean() ? 1 : -1) * (120 + rnd.nextInt(300)))) l.leaves = 0;       // down again for a while
                    continue;
                }
                l.leaves = 0; if (Ledges.top(m) == null) l.nextTop = 0; else if (l.nextTop == 0) l.nextTop = now + 4000 + rnd.nextInt(8000);
                else if (now > l.nextTop && !l.sulking()) l.nextTop = now + (Ledges.climb(m) ? (long) ((45000 + rnd.nextInt(45000)) / Math.max(.35, Day.energy())) : 2500);
                continue;
            }
            Ledges.Ledge on = Ledges.under(m);
            if (on == null) l.sat = null; else if (l.sat != on) l.sat = on;
            if (l.nextVisit == 0) { l.nextVisit = now + 800 + 4500L * n++ + rnd.nextInt(3500); continue; }
            if (now < l.nextVisit || l.sulking()) continue;
            if (on != null) { l.nextVisit = now + 25000 + rnd.nextInt(35000); if (rnd.nextDouble() < 0.35) Ledges.visit(m); }
            else l.nextVisit = now + (Ledges.visit(m) ? 25000 + rnd.nextInt(25000) : 2000 + rnd.nextInt(3000));
        }
    }

    static void saveAffinity(List<Mascot> all) {
        boolean ch = false;
        for (Mascot m : all) {
            Life l = life(m);
            String k = "Affinity." + base(m.getImageSet()), v = String.valueOf(Math.round(l.affinity));
            if (!v.equals(Cfg.get(k)) || tickNo % 600 == 0) { Cfg.set(k, v); ch = true; } Mood.save(base(m.getImageSet()), l);
        }
        if (ch) Cfg.store();
    }


    private static final Map<Mascot, Long> lastAvoid = new WeakHashMap<Mascot, Long>();

    static void avoidCursor(Mascot m, Point c) {
        if (m.isDragging() || !onFloor(m) || !interruptible(m)) return;
        long now = System.currentTimeMillis();
        synchronized (lastAvoid) {
            Long t = lastAvoid.get(m);
            if (t != null && now - t < 4000) return;   // at most once every 4 s, so it never fights other animations
            lastAvoid.put(m, now);
        }
        int dx = c.x - m.getAnchor().x, dy = c.y - m.getAnchor().y;
        if (Math.abs(dx) > 180 || dy > 60 || dy < -260) return;
        String b = behaviorName(m);
        if (b.startsWith("WalkLeftAlongFloor") || b.startsWith("WalkRightAlongFloor")) return;
        act(m, dx > 0 ? "WalkLeftAlongFloorAndSit" : "WalkRightAlongFloorAndSit");
    }

    // ------------------------------------------------------------ events from the engine

    /**
     * Left button pressed on a mascot, called after the engine handled the press (so its behaviour already tells head from body).
     * Head = a pat. Clicked on the body while it is talking = "be quiet" (when the button is let go). Body otherwise = the start of a click or a drag.
     */
    public static void onMousePressed(Mascot m) {
        try {
            Life l = life(m);
            l.lastTouch = System.currentTimeMillis();
            long now = System.currentTimeMillis();
            boolean head = Petting.isDown(m) || behaviorName(m).endsWith("Blush");
            Point c = cursorNow();
            synchronized (presses) { presses.put(m, new long[]{now, c == null ? 0 : c.x, c == null ? 0 : c.y, head ? 1 : 0}); }
            if (head) onPetted(m);
        } catch (Throwable t) { }
    }

    private static final Map<Mascot, Object[]> beforePress = new WeakHashMap<Mascot, Object[]>();

    /** Before the engine picks the mascot up: remember where it was and what it was doing. */
    public static void beforeMousePressed(Mascot m) {
        try { synchronized (beforePress) { beforePress.put(m, new Object[]{new Point(m.getAnchor()), behaviorName(m)}); } } catch (Throwable t) { }
    }

    /**
     * After the engine let go of a mascot that was only clicked. The engine would drop it: fall, bounce and then stand dazed for 4-8 s,
     * with no chance to react. So put it back and let it carry on; real drags and throws still fall.
     */
    public static void afterClick(Mascot m) {
        try {
            Object[] b;
            synchronized (beforePress) { b = beforePress.remove(m); }
            Object drop = m.getBehavior();
            if (b == null || drop == null) return;
            synchronized (m.engineLock()) {                                                    // the engine moves it under this lock
                if (!behaviorName(m).equals("Thrown")) return;                                 // a pat: nothing was picked up
                String was = (String) b[1];
                Point dropped = m.getAnchor();
                m.setAnchor((Point) b[0]);
                boolean floor = onFloor(m), held = floor || m.getEnvironment().getWall().isOn(m.getAnchor()) || m.getEnvironment().getCeiling().isOn(m.getAnchor());
                if (floor && protectedBehavior(was) && !contact(was)) was = "StandUp";         // it had already landed, or was only asking for a hug or running to somebody
                Configuration c = Main.getInstance().getConfiguration(m.getImageSet());
                if (held && c != null && !protectedBehavior(was) && c.getBehaviorNames().contains(was)) {
                    Extras.takeThrowGeneration(m);                                        // forget the "thrown by the user" mark as well
                    m.setBehavior(c.buildBehavior(was));
                } else m.setAnchor(dropped);                                                   // clicked in mid-air or during a hug: it falls as before
            }
        } catch (Throwable t) { log.log(Level.FINE, "after click", t); }
    }

    // ------------------------------------------------------------ poke / double-click

    /** Clicks closer together than this belong together: two open the talk box, three or more are poking. */
    static final int CLICK_GAP_MS = 350;
    private static final class Clicks { int burst; java.util.TimerTask pending; }

    private static final Map<Mascot, long[]> presses = new WeakHashMap<Mascot, long[]>();
    private static final Map<Mascot, Long> clickedAt = new WeakHashMap<Mascot, Long>();
    private static final Map<Mascot, Clicks> clicks = new WeakHashMap<Mascot, Clicks>();
    private static final Map<Mascot, Deque<Long>> pokes = new WeakHashMap<Mascot, Deque<Long>>();
    /** Test hook: replaces the real pointer position. */
    public static volatile Point mockCursor = null;

    static Point cursorNow() {
        if (mockCursor != null) return mockCursor;
        try { PointerInfo pi = MouseInfo.getPointerInfo(); return pi == null ? null : pi.getLocation(); } catch (Throwable t) { return null; }
    }

    /** Left button released on a mascot (before the engine handles it). True for a click: a short press without moving. */
    public static boolean onMouseReleased(final Mascot m) {
        try {
            long[] p;
            synchronized (presses) { p = presses.remove(m); }
            if (p == null) return false;
            long now = System.currentTimeMillis();
            Point c = cursorNow();
            if (now - p[0] > 400 || c != null && Math.abs(c.x - p[1]) + Math.abs(c.y - p[2]) > 8) return false;   // held or dragged
            synchronized (clickedAt) { clickedAt.put(m, now); }        // the engine ends every press with a "throw"; onRelease() skips this one
            if (!Cfg.on("PokeReact") || Focus.on()) return true;
            final boolean poke = p[3] == 0;                            // not a pat, and not the click that hushed it
            final boolean pat = Petting.isOn(m) || behaviorName(m).endsWith("Blush");
            int n = 0, burst;
            synchronized (clicks) {
                Clicks k = clicks.get(m);
                if (k == null) clicks.put(m, k = new Clicks());
                if (k.pending != null) k.pending.cancel(); else k.burst = 0;
                burst = ++k.burst;
                if (poke) n = countPokes(m, now, true);
                final Clicks fk = k;
                k.pending = new java.util.TimerTask() {
                    @Override public void run() {
                        int b;
                        synchronized (clicks) { if (fk.pending != this) return; fk.pending = null; b = fk.burst; }
                        try {
                            if (b == 1 && poke) onPoke(m);
                            else if (b == 1 && pat && rnd.nextDouble() < 0.4) actSoon(m, 3, "HeartHeartHeart");
                            else if (b == 2) {
                                synchronized (pokes) { pokes.remove(m); }
                                lookAtUser(m);
                            }
                        } catch (Throwable t) { log.log(Level.FINE, "click", t); }
                    }
                };
                timer.schedule(k.pending, CLICK_GAP_MS);
            }
            if (burst >= 3 && (n == 3 || n >= 5)) later(0, () -> onPoke(m));   // fast poking: react while it is still going on
            return true;
        } catch (Throwable t) { return false; }
    }

    /** Sits down and follows the pointer with its eyes. */
    static void lookAtUser(Mascot m) { if (onFloor(m)) actSoon(m, 3, "SitAndFaceMouse"); }

    /** How often it was poked in the last 6 s (optionally counting one more). */
    private static int countPokes(Mascot m, long now, boolean add) {
        synchronized (pokes) {
            Deque<Long> d = pokes.get(m);
            if (d == null) pokes.put(m, d = new ArrayDeque<Long>());
            while (!d.isEmpty() && now - d.peekFirst() > 6000) d.pollFirst();
            if (add) d.addLast(now);
            return d.size();
        }
    }

    /** Test hook: last poke reaction level (1 = poke, 2 = annoyed, 3 = angry). */
    public static volatile int lastPokeLevel = 0;

    static void onPoke(final Mascot m) {
        final Life l = life(m);
        final long now = System.currentTimeMillis();
        int n = countPokes(m, now, false);
        final int level = n >= 5 ? 3 : n >= 3 ? 2 : 1;
        final boolean grumpy = l.sulking();
        if (level == 3) {
            synchronized (pokes) { pokes.remove(m); }
            Mood.feel(m, "annoyed");
            l.sulkUntil = Math.max(l.sulkUntil, now + 25000);
        } else if (level == 2) Mood.feel(m, "clicks");
        else if (!grumpy) Mood.feel(m, "click");
        l.pokeUntil = now + 6000;
        lastPokeLevel = level;
        if (level == 3) {
            Point c = cursorNow();
            String away = c != null && c.x > m.getAnchor().x ? "WalkLeftAlongFloorAndSit" : "WalkRightAlongFloorAndSit";
            if (!onFloor(m)) { }
            else actSoon(m, 3, away);
        } else if (level == 1 && !grumpy && rnd.nextDouble() < 0.4 && onFloor(m)) actSoon(m, 3, "Wink", "SitAndFaceMouse");
        else if (!grumpy) lookAtUser(m);
    }

    static void later(long ms, final Runnable r) {
        timer.schedule(new java.util.TimerTask() { @Override public void run() { try { r.run(); } catch (Throwable t) { } } }, ms);
    }

    /** Starts the first animation that is possible; keeps trying (every 0.3 s) while the mascot is in the middle of something. */
    static void actSoon(final Mascot m, final int tries, final String... names) {
        for (String n : names) if (actNow(m, n)) return;
        if (tries > 1) later(300, () -> actSoon(m, tries - 1, names));
    }

    // ------------------------------------------------------------ words

    // Mira has no words yet. The games and animations say here what she would talk about at that moment, so a voice can be added in this one place.
    static boolean sayCategory(Mascot m, String about, boolean asked) { return false; }
    static boolean aside(Mascot m, String about) { return sayCategory(m, about, false); }
    static boolean midTalk(Mascot m) { return AudioOut.isPlaying(m); }
    static boolean floorTaken() { return false; }
    static void inTurn(Mascot m, int tries, Runnable r) { if (!left(m)) r.run(); }
    static void afterSpeaking(Mascot m, long delay, Runnable r) { later(delay, r); }

    /** Another one to play with. */
    static Mascot other(Mascot m) { for (Mascot o : mascots()) if (o != m && !o.isDragging() && !base(o.getImageSet()).equals(base(m.getImageSet()))) return o; return null; }

    /** Nobody played with them for a while: one of them comes to the mouse and complains; the others wait their turn. */
    private static void lonely(Mascot m, Life l, List<Mascot> all) {
        if (!act(m, "ChaseMouse")) { l.boredom = 92; return; }         // in the middle of something: a little later
        l.boredom = 40 + rnd.nextInt(20);
        sayCategory(m, "lonely", false);
        for (Mascot o : all) if (o != m) life(o).boredom = Math.min(life(o).boredom, 45 + rnd.nextInt(20));
    }

    static Mascot greeter() {
        List<Mascot> c = new ArrayList<Mascot>();
        for (Mascot m : mascots()) if (!m.isDragging()) c.add(m);
        return c.isEmpty() ? null : c.get(rnd.nextInt(c.size()));
    }

    private static final java.util.Timer timer = new java.util.Timer("MiraTimer", true);

    /** Drag released. Whether that was a throw or she was put down gently turns out on the way down (PutDown). */
    public static void onRelease(final Mascot m) {
        try {
            synchronized (clickedAt) {
                Long t = clickedAt.get(m);
                if (t != null && System.currentTimeMillis() - t < 300) return;     // a click, not a throw
            }
            PutDown.begin(m);
        } catch (Throwable t) { }
    }

    public static void onUserThrow(Mascot m) {
        try {
            Life l = life(m);
            long now = System.currentTimeMillis();
            Mood.feel(m, "thrown");
            l.throwsAt.addLast(now);
            long win = Cfg.i("SulkWindowSeconds") * 1000L;
            while (!l.throwsAt.isEmpty() && now - l.throwsAt.peekFirst() > win) l.throwsAt.removeFirst();
            if (Cfg.on("Life") && l.throwsAt.size() >= Math.max(1, Cfg.i("SulkThrows"))) {
                l.throwsAt.clear();
                l.sulkUntil = now + Cfg.i("SulkSeconds") * 1000L;
                Mood.feel(m, "sulks");
                aside(m, "sulk");
            } else if (rnd.nextDouble() < 0.4) {
                aside(m, "thrown");
            }
        } catch (Throwable t) { }
    }

    public static void onPetted(Mascot m) {
        try {
            Life l = life(m);
            long now = System.currentTimeMillis();
            if (now - l.lastPat < 2500) return;              // one long rub counts again every 2.5 s
            l.lastPat = now; Diary.count("pat");
            Mood.feel(m, "pat");
            if (l.sulking()) l.sulkUntil -= 20000;
            l.pokeUntil = now + 6000;
        } catch (Throwable t) { }
    }

    public static void disposed(Mascot m) {
        try {
            synchronized (lives) { left.add(m); lives.remove(m); }
            AudioOut.stop(m);
        } catch (Throwable t) { }
    }

    /** Behaviour weight multiplier from the stats. */
    public static double weightFactor(String name, Mascot m) {
        try {
            double f = 1.0;
            if (name != null && Focus.on()) { double w = Focus.weight(name); if (w <= 0) return 0; f = w; }
            if (m != null && name != null && Frames.high(m)) {                   // on top of something: she cannot crawl there, or pull anything out of the floor (the pictures end at the floor)
                if (name.startsWith("Crawl") || name.equals("Gymbag")) return 0;
            }
            if (m != null && name != null && (Ledges.active() || Ledges.under(m) != null)) {                  // inside a full-screen window
                if (name.contains("ThrowIE")) return 0;                             // nothing there can be carried away
                if (name.equals("JumpFromBottomOfIE") && m.getEnvironment().getActiveIE().getHeight() < 60) return 0;       // nothing to hang from
                if (Ledges.under(m) != null) {                                      // she has just climbed up there: mostly sit, not run off to somebody at once
                    if (name.startsWith("Sit") || name.equals("LieDown")) f = 5;
                    else if (name.endsWith("AndJump") || name.startsWith("JumpFrom")) f = 0.3;
                    else if (name.equals("ChaseMouse")) f = 0.06;
                }
            }
            if (m == null || name == null || !Cfg.on("Life") || Focus.on()) return f;
            Life l = life(m);
            return f * Mood.weight(name, l) * Day.weight(name);
        } catch (Throwable t) { return 1.0; }
    }

    /** From the menu: everybody dances. */
    static void danceAll() { for (Mascot m : mascots()) dance(m); }
    static boolean dance(Mascot m) { Mood.feel(m, "dance"); return go(m, "Dance") || go(m, "HeartHeartHeart", "Wink", "MagicTrick"); }

    /** Does anybody dance? */
    static boolean dancing() { for (Mascot m : mascots()) if (behaviorName(m).equals("Dance")) return true; return false; }

    /** The PC plays music (see Music): everybody who is free dances to it, for so many beats. {@code word}: one of them says something about it. Returns how many dance. */
    static int dance(final int beats) {
        List<Mascot> free = new ArrayList<Mascot>();
        for (Mascot m : mascots()) {
            Configuration c = Main.getInstance().getConfiguration(m.getImageSet());
            if (c != null && c.getBehaviorNames().contains("Dance") && onFloor(m) && interruptible(m) && !life(m).sulking()) free.add(m);
        }
        java.util.Collections.shuffle(free, rnd);
        Mascot says = null;
        for (Mascot m : free) if (says == null) says = m;
        if (says == null) return 0;
        free.remove(says);
        free.add(0, says);
        int n = 0;
        long wait = 0;
        for (final Mascot m : free) {
            if (n == 0) { mira.engine.action.Dance.beats(m, beats); if (!act(m, "Dance")) return 0; Mood.feel(m, "dance"); }
            else if (rnd.nextDouble() < 0.88) later(wait, () -> { if (Music.playing && onFloor(m)) { mira.engine.action.Dance.beats(m, beats); act(m, "Dance"); } });
            n++;
            wait += 500 + rnd.nextInt(1500);
        }
        return n;
    }

    /** The music has stopped: so do they, at the next beat. */
    static void stopDancing() { mira.engine.action.Dance.stop(); }

    /** Drops from a wall or the ceiling (the engine's own FallFromWall does not move away from the wall, so it grabs it again). */
    static void letGo(Mascot m) {
        try {
            String b = behaviorName(m);
            if (onFloor(m) || Extras.isBusy(m) || contact(b) || b.equals("Dragged") || b.equals("Thrown") || b.startsWith("Fall")) return;
            Point p = m.getAnchor();
            boolean wall = m.getEnvironment().getWall().isOn(p);
            m.setAnchor(new Point(p.x + (wall ? (m.isLookRight() ? -2 : 2) : 0), p.y + (wall ? 0 : 2)));
            m.setBehavior(Main.getInstance().getConfiguration(m.getImageSet()).buildBehavior("Fall"));
        } catch (Throwable t) { log.log(Level.FINE, "let go", t); }
    }
}
