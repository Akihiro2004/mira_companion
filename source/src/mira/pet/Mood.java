package mira.pet;

import mira.engine.Mascot;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Mood, affection and boredom: what changes them, all in one table, and what they change in her. Everything the two of you do counts; the same thing again and again counts less and less.
 */
final class Mood {
    private Mood() {}
    private static final Map<String, double[]> TABLE = new HashMap<String, double[]>();
    private static void put(String what, double mood, double fond, double bored) { TABLE.put(what, new double[]{mood, fond, bored}); }
    static {
        put("pat", 6, 1.2, -25); put("click", 1.5, .3, -10); put("clicks", -2, 0, -5); put("annoyed", -6, -.6, 0); put("carried", 1, .1, -10); put("thrown", -8, -1.5, -10); put("sulks", -15, -1, 0);
        put("snack", 5, .6, -18); put("cookie", 5, .6, -18); put("stolen", -5, -.4, 0); put("shares", 4, .5, -15);
        put("talk", 2, .5, -20); put("toy", 4, .6, -30); put("own toy", 2, 0, -25); put("game", 2, .3, -35); put("won", 7, .7, -30); put("lost", 2, .4, -20); put("five", 6, .8, -30); put("found", 5, .8, -35); put("hides", 3, .4, -30);
        put("dance", 5, .3, -25); put("alone dance", 6, 0, -45); put("photo", 4, .5, -15); put("fireworks", 7, .6, -35); put("focus", 4, .8, 0); put("back", 6, .5, -30); put("wish", 9, 1.6, -30); put("weather", 3, .3, -10); put("ignored", -4, -.3, 0);
    }
    /** Something has happened. */
    static void feel(Mascot m, String what) {
        double[] t = TABLE.get(what); if (m == null || t == null) return;
        Brain.Life l = Brain.life(m); long now = System.currentTimeMillis();
        synchronized (l) {
            double[] had = l.had.get(what); double n = had == null ? 0 : had[0] * Math.exp(-(now - had[1]) / 480000); l.had.put(what, new double[]{n + 1, now});
            double less = 1 / (1 + .3 * n); if (l.sulking()) less *= .4;
            l.mood = in(l.mood + (t[0] > 0 ? t[0] * less : t[0])); l.affinity = in(l.affinity + (t[1] > 0 ? t[1] * less * (1.15 - l.affinity / 100) : t[1])); l.boredom = in(l.boredom + t[2] * Math.max(.5, less)); l.lastTouch = now;
        }
        Toys.tell("feels " + what);
    }
    static double in(double v) { return Math.max(0, Math.min(100, v)); }

    /** Once a second. */
    static void tick(Mascot m, Brain.Life l, long now, List<Mascot> all) {
        String b = Brain.behaviorName(m); double rise = 100.0 / Math.max(1, Cfg.d("LonelyMinutes") * 60), mood = 0; Acts.Part p = Acts.plays(m) ? Acts.of(m) : null;
        if (p instanceof Games.Game) { rise = -1.5; mood = .05; } else if (p instanceof Notice.Watch) { rise = -.8; mood = .12; } else if (p instanceof Playing) { boolean u = ((Playing) p).user(); rise = u ? -1 : -.5; mood = u ? .05 : .02; }
        else if (p != null) rise = -.5; else if (b.equals("Dance")) { rise = -.7; mood = .06; } else if (b.equals("Snack") || b.equals("Rps") || b.equals("Lonely") || b.equals("Photo")) { rise = -.4; mood = .02; }
        else if (b.equals("Doze") || Brain.quiet()) rise *= .25; else if (b.startsWith("Climb") || b.startsWith("Jump") || b.startsWith("Run") || Ledges.under(m) != null) rise *= .6;
        synchronized (l) {
            l.boredom = in(l.boredom + rise); double rest = 55 + (l.affinity - 50) * .3 - Math.max(0, l.boredom - 60) * .35; l.mood = in(l.mood + mood + (rest - l.mood) * .0025);
            if (now - l.lastTouch > 1800000 && l.affinity > 40) l.affinity -= 1 / 3600.0;                        // nobody for half an hour: one point an hour
        }
        Wish.tick(m, l, now);
        if (now > l.idea && l.idea > 0) idea(m, l, now); else if (l.idea == 0) l.idea = now + 60000;
    }

    /** What she does because of how she feels, by herself. */
    static String last = "";
    private static void idea(Mascot m, Brain.Life l, long now) {
        if (Brain.quiet() || l.sulking() || !Brain.interruptible(m) || !Brain.onFloor(m) || Brain.busy() || Games.on() || Fireworks.on()) return;
        l.idea = now + 80000 + Brain.rnd.nextInt(100000); last = "";
        if (l.mood < 33) { if (Brain.act(m, l.affinity > 35 && Brain.rnd.nextInt(3) > 0 ? "ChaseMouse" : "SitDown")) last = "sad"; }            // she wants to be comforted, or to be left alone
        else if (l.boredom > 62 && Cfg.on("ToysAlone") && !Toys.any()) { Toys.hers(m); last = "own toy"; }
        else if (l.affinity > 72 && l.mood > 62 && Brain.rnd.nextInt(3) == 0) { if (Brain.act(m, Brain.rnd.nextBoolean() ? "HeartHeartHeart" : "SitAndFaceMouse")) last = "fond"; }
        else if (l.mood > 80 && Brain.rnd.nextInt(3) == 0) { if (Brain.act(m, Brain.rnd.nextBoolean() ? "MagicTrick" : "Wink")) last = "happy"; }
        if (!last.isEmpty()) Toys.tell("idea " + last);
    }

    /** How much rather, or how much less, she does this now. */
    static double weight(String n, Brain.Life l) {
        double good = (l.mood - 55) / 45, fond = (l.affinity - 50) / 50, bored = Math.max(0, l.boredom - 35) / 65, f = 1;                  // -1.2 to 1, -1 to 1, 0 to 1
        boolean fast = n.startsWith("Run") || n.startsWith("Jump") || n.startsWith("Climb") || n.startsWith("Grab") || n.contains("ThrowIE"), rests = n.startsWith("Sit") || n.equals("LieDown") || n.startsWith("Crawl"), sweet = n.equals("HeartHeartHeart") || n.equals("Wink") || n.equals("MagicTrick");
        if (n.equals("ChaseMouse") || n.equals("SitAndFaceMouse")) f *= Math.pow(3, fond) * (l.sulking() ? .04 : 1);
        else if (fast) f *= (1 + 1.6 * bored) * Math.pow(2.6, Math.min(.5, good));
        else if (rests) f *= Math.pow(.45, good) * (1 - .45 * bored);
        if (sweet) f *= Math.pow(3.2, good) * Math.pow(1.8, fond) * (l.sulking() ? 0 : 1);
        if (n.equals("Gymbag")) f *= 1 + bored;
        return f;
    }

    /** One or two words for the menu. */
    static String word(Mascot m, Brain.Life l) {
        String b = Brain.behaviorName(m);
        String w = Wish.word(m); return l.sulking() ? "Sulking" : w != null ? w : b.equals("Doze") ? "Sleepy" : l.mood < 20 ? "Very sad" : l.mood < 38 ? "A bit sad" : l.boredom > 80 ? "Very bored" : l.boredom > 60 ? "Getting bored" : l.mood > 85 ? "Over the moon" : l.mood > 72 ? "In a great mood" : l.affinity > 80 ? "Happy to be with you" : "Doing fine";
    }

    // ------------------------------------------------------------ from one day to the next

    static void load(String name, Brain.Life l) {
        String[] v = Cfg.get("Mood." + name).split(" "); if (v.length != 3) return;
        try { double gone = Math.max(0, (System.currentTimeMillis() / 60000 - Long.parseLong(v[2])) / 60.0), rest = 55 + (l.affinity - 50) * .3; l.mood = in(rest + (Double.parseDouble(v[0]) - rest) * Math.exp(-gone / 5)); l.boredom = Math.min(55, in(Double.parseDouble(v[1]) * Math.exp(-gone))); } catch (RuntimeException e) { }
    }
    static void save(String name, Brain.Life l) { Cfg.set("Mood." + name, Math.round(l.mood) + " " + Math.round(l.boredom) + " " + System.currentTimeMillis() / 60000); }
}
