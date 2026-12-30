package mira.pet;

import mira.engine.Mascot;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * The cookie accounts: what is won at paper, scissors, stone and what is stolen goes from one to the other (conf/cookies.tsv, only on this PC).  A cookie that is given back is booked back.
 */
final class Bank {
    private Bank() {}
    private static final Logger log = Logger.getLogger(Bank.class.getName());
    static final String YOU = "you", DEBT = "debt";
    static final String[] ALL = {YOU, "Mira"};
    /** Test hooks. */
    static File file = Home.file("cookies.tsv");
    static volatile long GAP_MS = 25 * 60000L, AFTER_MS = 6 * 60000L, WAIT_MS = 30000;
    static volatile double chance = 1 / 240.0;
    static volatile boolean noCards = false;
    static volatile Consumer<String> told = null;
    private static void tell(String s) { log.fine(s); Consumer<String> c = told; if (c != null) c.accept(s); }

    private static Map<String, Integer> of = null;                         // lock: the class
    private static volatile long last = 0, stolen = 0;
    private static volatile Toast card = null;

    static boolean on() { return Cookie.on() && Cfg.on("CookieBank"); }

    // ------------------------------------------------------------ the book

    private static void load() {
        if (of != null) return;
        of = new LinkedHashMap<String, Integer>();
        if (!file.isFile()) return;
        try {
            for (String x : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
                String[] p = x.split("\t");
                if (x.startsWith("#") || p.length != 2) continue;
                try { of.put(p[0], Math.max(-9999, Math.min(9999, Integer.parseInt(p[1].trim())))); } catch (NumberFormatException e) { }
            }
        } catch (Exception e) { log.log(Level.WARNING, "cookies", e); }
    }
    private static void save() {
        StringBuilder b = new StringBuilder("# who has how many cookies (only on this PC); written by the pet, can be deleted\n");
        for (Map.Entry<String, Integer> e : of.entrySet()) b.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        try {
            File n = new File(file.getPath() + ".new");
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            Files.write(n.toPath(), b.toString().getBytes(StandardCharsets.UTF_8));
            Files.move(n.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) { log.log(Level.WARNING, "cookies", e); }
    }
    static synchronized void again() { of = null; last = stolen = 0; }
    static synchronized int has(String who) { load(); Integer n = of.get(who); return n == null ? 0 : n; }
    /** The user has got some that belonged to nobody (after a round of focus). */
    static synchronized void earned(int n) { if (!on()) return; load(); add(YOU, n); save(); }
    private static void add(String who, int n) { of.put(who, Math.max(-9999, Math.min(9999, has(who) + n))); }

    private static String key(Mascot m) { return m == null ? YOU : Brain.base(m.getImageSet()); }
    /** n of them go from one to the other; null: the user. */
    static void moves(Mascot from, Mascot to, int n) { moves(key(from), key(to), n); }
    static synchronized void moves(String from, String to, int n) {
        if (!on() || n == 0 || from.equals(to)) return;
        load(); add(from, -n); add(to, n);
        save(); tell("book " + from + " " + to + " " + n);
    }
    /** Taken out of her hands by the user, or back in hers again (n = -1). */
    static synchronized void theft(Mascot victim, int n) {
        if (n > 0) Diary.count("steal");
        if (!on()) return;
        String v = key(victim);
        load(); add(v, -n); add(YOU, n);
        save(); tell("theft " + v + " " + n);
    }

    // ------------------------------------------------------------ who is the richest

    private static final List<String> TIE = Arrays.asList("Mira", YOU);
    static List<String> ranking() {
        List<String> l = new ArrayList<String>(TIE);
        java.util.Collections.sort(l, (a, b) -> has(b) - has(a));
        return l;
    }
    static void show(final Mascot near) {
        Toast was = card; if (was != null) was.shut();
        final Toast[] t = new Toast[1];
        t[0] = Toast.card("Who has more cookies?", "Won and stolen ones count", null, new String[]{"OK"}, picture(ranking()), b -> t[0].shut());
        card = t[0]; Brain.later(25000, () -> t[0].shut());
    }
    /** A line for each: a face, the name, how many. */
    static BufferedImage picture(List<String> l) {
        double s = Skin.S; int W = Skin.px(250), row = Skin.px(42); BufferedImage big = new BufferedImage(W, l.size() * row, BufferedImage.TYPE_INT_ARGB); Graphics2D g = Skin.pen(big.createGraphics());
        BufferedImage cookie = Cookie.sprite(0, 0, Skin.px(20));
        for (int i = 0; i < l.size(); i++) {
            String w = l.get(i), n = "" + has(w); double y = i * row, d = 30 * s, fy = y + (row - 4 * s - d) / 2; java.awt.geom.Ellipse2D c = new java.awt.geom.Ellipse2D.Double(8 * s, fy, d, d);
            g.setColor(Skin.MIST); g.fill(Skin.box(0, y, W, row - 4 * s, 14 * s));
            java.awt.Image face = w.equals(YOU) ? null : Skin.pic("avatar", (int) d + 1);
            if (face != null) { java.awt.Shape all = g.getClip(); g.clip(c); g.drawImage(face, (int) (8 * s), (int) fy, null); g.setClip(all); }
            else { g.setColor(Skin.SKY); g.fill(c); Skin.icon(g, "*M 12 18 C 4 12.5 5.6 6.5 9 6.5 C 10.6 6.5 11.6 7.5 12 8.8 C 12.4 7.5 13.4 6.5 15 6.5 C 18.4 6.5 20 12.5 12 18 Z", 8 * s + d * .15, fy + d * .15, d * .7, null, null); }
            g.setColor(Skin.NAVY); g.setFont(Settings.ui(Font.PLAIN, 14)); Skin.words(g, w.equals(YOU) ? "You" : w, 48 * s, y, row - 4 * s);
            g.setFont(Skin.title(16)); int nw = g.getFontMetrics().stringWidth(n); Skin.words(g, n, W - 14 * s - nw, y, row - 4 * s);
            g.drawImage(cookie, (int) (W - 14 * s - nw - 26 * s), (int) (y + (row - 4 * s - 20 * s) / 2), null);
        }
        g.dispose(); return big;
    }

}
