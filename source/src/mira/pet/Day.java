package mira.pet;

import mira.engine.Mascot;
import java.awt.Point;
import java.util.Calendar;
import java.util.List;

/** The time of the day and the weather, and what she does because of them. Looked at once a second, and that costs next to nothing. */
final class Day {
    private Day() {}
    /** For the tests: another time. */
    static volatile Long mockNow = null;
    static long now() { Long m = mockNow; return m != null ? m : System.currentTimeMillis(); }
    static boolean on() { return Cfg.on("TimeOfDay"); }
    private static int hour = 12, minute, month, day, year; private static long read = 0;
    static int hour() { return hour; }
    static boolean night() { return on() && (hour >= 22 || hour < 5); }

    /** How awake she is: 1 by day, .35 in the middle of the night. */
    static double energy() { if (!on()) return 1; double[] e = {.45, .38, .35, .35, .38, .5, .7, .9, 1, 1, 1, 1, .95, .85, .8, .9, 1, 1, 1, 1, .92, .82, .68, .55}; return e[hour] + (e[(hour + 1) % 24] - e[hour]) * minute / 60; }
    /** What she does by herself: less wild when she is tired or it is hot, close to you in a thunderstorm. */
    static double weight(String n) {
        double e = energy(), f = 1; boolean fast = n.startsWith("Run") || n.startsWith("Jump") || n.startsWith("Climb") || n.startsWith("Grab") || n.contains("ThrowIE"), rests = n.startsWith("Sit") || n.equals("LieDown");
        if (fast) f *= e * e * (Weather.hot() ? .55 : 1); if (rests) f *= 1 + 1.8 * (1 - e) + (Weather.hot() ? .5 : 0);
        if (Weather.on() && Weather.now == Weather.STORM && (n.equals("ChaseMouse") || n.equals("SitAndFaceMouse"))) f *= 2.5;
        return f;
    }

    // ------------------------------------------------------------ once a second

    private static long seen = 0, works = 0, sleepy = 0, sky = 0, warned = 0; private static int skyWas = Weather.UNKNOWN; private static String owed = null; private static long until;
    static void reset() { seen = works = sleepy = sky = read = 0; owed = null; skyWas = Weather.UNKNOWN; }

    static void tick(List<Mascot> all) {
        long now = now(); if (now - read >= 5000 || now < read) { read = now; Calendar c = Calendar.getInstance(); c.setTimeInMillis(now); hour = c.get(Calendar.HOUR_OF_DAY); minute = c.get(Calendar.MINUTE); month = c.get(Calendar.MONTH) + 1; day = c.get(Calendar.DAY_OF_MONTH); year = c.get(Calendar.YEAR); }
        Weather.tick(System.currentTimeMillis());
        long idle = Desktop.idleMillis(), away = seen == 0 ? 0 : now - seen; boolean here = idle >= 0 && idle < 5000;
        if (here) { if (works == 0 || away > 300000) works = now; if (away > 20 * 60000L) owe(now, "back"); seen = now; } else if (seen == 0 && idle >= 0) seen = now - idle;
        if (all.isEmpty() || Brain.quiet() || Desktop.foregroundFullscreen()) return;
        if (on()) {
            String today = year + "-" + month + "-" + day;
            if (here && !today.equals(Cfg.get("Met")) && hour >= 5) { Cfg.setAndStore("Met", today); owe(now, "day"); }
            if (month == 1 && day == 1 && hour == 0 && minute < 10 && idle < 15 * 60000L && !("" + year).equals(Cfg.get("NewYear"))) { Cfg.setAndStore("NewYear", "" + year); Cfg.setAndStore("Met", today); owed = null; Mascot m = all.get(0); Fireworks.start(Cookie.area(m), 24000, true); Brain.later(2600, () -> says(m, "Happy New Year!", 4)); Toys.tell("new year"); }
            if (here && works > 0 && now - works > 90 * 60000L && now - warned > 90 * 60000L) { warned = now; owe(now, "rest"); }
        }
        Mascot m = all.get(0); if (!Brain.interruptible(m) || !Brain.onFloor(m) || Brain.life(m).sulking() || Fireworks.on() || Games.on() || Brain.busy()) return;
        if (owed != null) { String o = owed; owed = null; if (now < until) { hello(m, o); return; } }
        if (night()) { if (sleepy == 0) sleepy = now + 120000 + Brain.rnd.nextInt(240000); if (now > sleepy) { sleepy = now + 420000 + Brain.rnd.nextInt(420000); sleeps(m, idle); return; } } else sleepy = 0;
        if (Weather.on()) skies(m, now);
    }
    private static void owe(long now, String what) { if (owed == null || what.equals("day")) owed = what; until = now + 600000; }

    /** She is happy to see you. */
    private static void hello(Mascot m, String why) {
        boolean first = why.equals("day"), rest = why.equals("rest"); String s = rest ? "Time for a little break?" : month == 12 && (day == 24 || day == 25) ? "Merry Christmas!" : month == 2 && day == 14 && first ? "Happy Valentine's Day!" : !first ? "Welcome back!" : hour < 11 ? "Good morning!" : hour < 17 ? "Hi there!" : "Good evening!";
        if (!Acts.start(m, "Play", new Hello(s, first && hour < 11 || rest))) { owe(now(), why); return; }
        if (!rest) Mood.feel(m, "back"); Toys.tell("hello " + s);
    }
    private static void sleeps(Mascot m, long idle) {
        if (!Brain.act(m, idle > 120000 || Brain.rnd.nextInt(5) < 2 ? "Doze" : "Yawn")) return;
        Toys.tell("sleepy");
    }
    /** When it begins, and now and then as long as it lasts. */
    private static void skies(Mascot m, long now) {
        int k = Weather.now; if (k != skyWas) { boolean first = skyWas == Weather.UNKNOWN; skyWas = k; sky = now + (first ? 45000 : 3000); }
        if (now < sky || k != Weather.RAIN && k != Weather.SNOW && k != Weather.STORM) return;
        sky = now + 720000 + Brain.rnd.nextInt(600000);
        if (Acts.start(m, "Play", new Sky(k == Weather.SNOW))) { Mood.feel(m, "weather"); Toys.tell("weather " + k); if (k == Weather.STORM) Brain.later(42000, () -> Brain.act(m, "ChaseMouse")); }
    }
    static void says(Mascot m, String what, double seconds) { if (Advanced.on()) { if (Speech.shown() == null) Speech.say(m, what, true); return; } Point p = m.getAnchor(); double s = Toys.size(); Toys.add(new Word(what, p.x, p.y - 128 * s, Cookie.area(m), seconds) { @Override void fly(double dt) { age += dt; if (age >= life) { leaves = true; fade = 0; } Point q = m.getAnchor(); double h = half() * s; x = Math.max(a.x + h, Math.min(a.x + a.width - h, q.x)); y = q.y - 130 * s; } }); }

    /** Stretches when she has just got up, then hops and waves with both arms. */
    static final class Hello extends Mover {
        final String text; final boolean yawns; int phase = 0; Hello(String text, boolean yawns) { this.text = text; this.yawns = yawns; if (!yawns) phase = 1; }
        @Override double holds() { return up() ? Notice.NOT_NOW : .4; }
        @Override boolean act(Mascot m) {
            int f = steps(); vx = 0; if (up()) { hopLook(true); return true; }
            if (phase == 0) { if (f < 10) show(Acts.STAND); else show(Acts.YAWN, Math.min(4, (f - 10) / 8)); if (f > 56) { phase = 1; next(); } return true; }
            if (phase == 1) { Point c = mouse(); if (c != null) face(m, c.x); if (f == 2) says(m, text, 3.2); if (f == 3 || f == 20) { hop(17); hopLook(true); return true; } show(Acts.RAISE, Math.min(5, f)); if (f > 34) { phase = 2; next(); } return true; }
            show(Acts.CHEER, Math.min(47, f)); return f < 48;
        }
    }

    /** Rain: she opens her umbrella and takes a little walk under it. Snow: she looks up and is happy about the flakes. */
    static final class Sky extends Mover {
        final boolean snow; final Umbrella u = new Umbrella(); Drops d; int phase = 0; double goal, home; boolean sits;
        Sky(boolean snow) { this.snow = snow; }
        @Override double holds() { return up() ? Notice.NOT_NOW : .35; }
        @Override boolean act(Mascot m) {
            int f = steps(); if (up()) { hopLook(true); return true; }
            if (d == null) { home = x; d = new Drops(m, snow, snow ? null : u, a); Toys.add(d); if (!snow) { u.a = a; u.x = x; u.y = y; Toys.add(u); } sits = Brain.rnd.nextInt(3) == 0; goal = x + (x < a.getCenterX() ? 1 : -1) * (130 + Brain.rnd.nextInt(170)) * s; }
            if (snow) {
                vx = 0; if (phase == 0) { eyes = true; show(Acts.STAND); if (f > 70) { phase = 1; next(); } return true; }
                if (phase == 1) { eyes = true; show(Acts.RAISE, Math.min(5, f)); if (f > 40) { phase = 2; next(); hop(16); } return true; }
                if (phase < 5) { eyes = !sits; show(sits ? Acts.LOOK_UP : Acts.STAND); if (f > 110) { phase++; next(); if (!sits) hop(14); } return true; }
                eyes = false; d.ends = true; show(Acts.CHEER, Math.min(47, f)); return f < 48;
            }
            switch (phase) {
                case 0: vx = 0; eyes = true; show(Acts.STAND); if (f > 34) { phase = 1; next(); Toys.take(u, m, x, y, 0); } return true;                       // the first drops
                case 1: vx = 0; eyes = f > 14; show(Acts.HOLD); u.open = Math.min(1, f / 9.0); if (f > 75) { phase = 2; next(); } return true;
                case 2: eyes = false; if (to(m, goal, 1.9, true)) { phase = 3; next(); } return true;
                case 3: vx = 0; eyes = true; show(Acts.HOLD); if (f > 110) { phase = 4; next(); } return true;
                case 4: eyes = false; if (to(m, home, 1.9, true)) { phase = 5; next(); } return true;
                case 5: vx = 0; d.ends = true; eyes = f > 20; show(Acts.HOLD); if (f > 60) { phase = 6; next(); } return true;
                default: vx = 0; eyes = false; show(Acts.HOLD); u.open = Math.max(0, 1 - f / 9.0); if (f < 12) return true; ends(); return false;
            }
        }
        private void ends() { synchronized (Toys.all) { if (d != null) d.ends = true; u.by = null; u.was = null; u.leaves = true; u.fade = 0; } }
        @Override void dropped(Mascot m) { ends(); }
    }
}
