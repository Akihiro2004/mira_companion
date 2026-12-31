package mira.pet;

import mira.engine.Mascot;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/**
 * The diary: how often they were petted today, how many cookies, who won ... Only numbers are kept (conf/diary.tsv, only on this PC), never what was said, the name of a file or a song.
 * On the 7th, 30th, 100th ... day they celebrate, once.
 */
final class Diary {
    private Diary() {}
    private static final Logger log = Logger.getLogger(Diary.class.getName());
    /** Test hooks. */
    static File file = mira.pet.Home.file("diary.tsv");
    static volatile boolean noCards = false;
    static volatile Consumer<String> told = null;
    private static void tell(String s) { log.fine(s); Consumer<String> c = told; if (c != null) c.accept(s); }

    static boolean on() { return Cfg.on("Diary"); }

    // ------------------------------------------------------------ the numbers

    private static Map<String, Map<String, Integer>> days = null;          // "2026-12-29" -> pat, cookie ...; lock: the class
    static String party = ""; private static String first = null;                         // the first day; the last one that was celebrated
    private static boolean fresh = false; private static long saved = 0;
    private static String key(Calendar c) { return new SimpleDateFormat("yyyy-MM-dd").format(c.getTime()); }

    private static void load() {
        if (days != null) return;
        days = new TreeMap<String, Map<String, Integer>>(); first = null; party = "";
        try {
            if (file.isFile()) for (String x : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
                String[] p = x.split("\t"); if (x.startsWith("#") || p.length < 2) continue;
                if (p[0].equals("first") && day(p[1]) != null) first = p[1];
                else if (p[0].equals("party")) party = p[1];
                else if (day(p[0]) != null) { Map<String, Integer> m = new LinkedHashMap<String, Integer>(); for (String s : p[1].split(" ")) { int i = s.indexOf('='); if (i > 0) try { m.put(s.substring(0, i), Math.max(0, Integer.parseInt(s.substring(i + 1)))); } catch (NumberFormatException e) { } } days.put(p[0], m); }
            }
        } catch (Exception e) { log.log(Level.WARNING, "diary", e); }
        if (first == null) { first = key(began()); fresh = true; }
    }
    /** Since when they are on this PC: their folder was made that day. */
    private static Calendar began() {
        Calendar c = Calendar.getInstance();
        try { long t = Files.readAttributes(new File("./conf").toPath(), BasicFileAttributes.class).creationTime().toMillis(); if (t < c.getTimeInMillis() && t > new SimpleDateFormat("yyyy").parse("2025").getTime()) c.setTimeInMillis(t); } catch (Exception e) { log.log(Level.FINE, "began", e); }
        return c;
    }
    private static Calendar day(String s) { try { SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd"); f.setLenient(false); Calendar c = Calendar.getInstance(); c.setTime(f.parse(s)); return c; } catch (Exception e) { return null; } }
    static synchronized void save() {
        if (days == null || !fresh) return;
        fresh = false; saved = System.currentTimeMillis();
        StringBuilder b = new StringBuilder("# their diary: how often what happened on which day, only numbers and only on this PC; written by the pet, can be deleted\nfirst\t" + first + "\n"); if (!party.isEmpty()) b.append("party\t").append(party).append('\n');
        int skip = days.size() - 800;
        for (Map.Entry<String, Map<String, Integer>> d : days.entrySet()) { if (skip-- > 0 || d.getValue().isEmpty()) continue; b.append(d.getKey()).append('\t'); String z = ""; for (Map.Entry<String, Integer> e : d.getValue().entrySet()) { b.append(z).append(e.getKey()).append('=').append(e.getValue()); z = " "; } b.append('\n'); }
        try {
            File n = new File(file.getPath() + ".new"); if (file.getParentFile() != null) file.getParentFile().mkdirs();
            Files.write(n.toPath(), b.toString().getBytes(StandardCharsets.UTF_8)); Files.move(n.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) { log.log(Level.WARNING, "diary", e); }
    }
    static synchronized void again() { days = null; saved = 0; last = 0; }
    /** Something has happened: pat, cookie, steal, win, lose, talk, song, photo, file, min, focus (minutes), rounds. */
    static synchronized void count(String what) {
        if (!on()) return;
        load(); String k = key(Calendar.getInstance()); Map<String, Integer> m = days.get(k); if (m == null) days.put(k, m = new LinkedHashMap<String, Integer>());
        Integer n = m.get(what); m.put(what, n == null ? 1 : n + 1); fresh = true;
    }
    static synchronized int today(String what) { load(); Map<String, Integer> m = days.get(key(Calendar.getInstance())); Integer n = m == null ? null : m.get(what); return n == null ? 0 : n; }

    // ------------------------------------------------------------ how long they know each other

    static synchronized String since() { load(); return first; }
    /** 1 on the first day. */
    static synchronized int nth(Calendar c) {
        load(); Calendar a = day(first), b = day(key(c)); if (a == null || b == null) return 1;
        return (int) Math.max(1, Math.round((b.getTimeInMillis() - a.getTimeInMillis()) / 86400000.0) + 1);
    }
    static int nth() { return nth(Calendar.getInstance()); }
    static boolean milestone(int n) { return n == 7 || n == 30 || n == 50 || n == 100 || n == 200 || n == 300 || n == 500 || n > 0 && (n % 365 == 0 || n % 1000 == 0); }
    static synchronized void met(Calendar c) { load(); first = key(c); fresh = true; save(); }

    private static long last = 0;
    /** Once in a second. */
    static void tick(long now) {
        if (!on()) return;
        long idle = Desktop.idleMillis();
        if (now - last >= 60000 || now < last) { boolean one = last > 0; last = now; if (one && idle < 5 * 60000L && !Desktop.locked()) count("min"); }
        if (fresh && now - saved > 60000) save();
        int n = nth(); if (!milestone(n) || idle > 30000) return;
        synchronized (Diary.class) { if (party.equals(key(Calendar.getInstance()))) return; }
        if (Brain.quiet() || Brain.floorTaken() || Desktop.foregroundFullscreen() || Desktop.locked() || !Roles.possible()) return;
        celebrate(n);
    }

    // ------------------------------------------------------------ the page of today

    private static volatile Toast card = null;
    private static void celebrate(int n) {
        final Mascot a = Brain.first("Mira"); if (a == null || Brain.left(a) || a.isDragging()) return;
        synchronized (Diary.class) { load(); party = key(Calendar.getInstance()); fresh = true; save(); }
        tell("day " + n); Brain.actSoon(a, 5, "ChaseMouse");
        Brain.later(2200, () -> { card(true); Brain.later(1500, Brain::danceAll); });
    }
    static void show(Mascot near) { card(false); save(); }
    private static void card(boolean feast) {
        try {
            BufferedImage im = feast ? big(nth()) : page();
            Photo.folder.mkdirs(); File f = new File(Photo.folder, (feast ? "days_" : "diary_") + key(Calendar.getInstance()) + ".png"); ImageIO.write(im, "png", f); last(f);
            if (noCards) return;
            Toast was = card; card = null; if (was != null) was.shut();
            card = Photo.done(im, f, null, feast ? "Day " + nth() + " together" : "Today's diary", Photo.DRAG, 300, 30000);
        } catch (Throwable t) { log.log(Level.WARNING, "diary", t); }
    }
    static volatile File lastFile = null; private static void last(File f) { lastFile = f; }

    private static final Color PAPER = new Color(0xFF, 0xFA, 0xF0), INK = new Color(0x5A, 0x3A, 0x48), LINE = new Color(0xEE, 0xDD, 0xCE), RED = new Color(0xC9, 0x46, 0x58), SOFT = new Color(0xA0, 0x82, 0x8A);
    private static final int W = 360;
    private static Font font(int style, float size) { return Menus.font().deriveFont(style, size); }
    private static String date(Calendar c) { return new SimpleDateFormat("EEEE, MMMM d", java.util.Locale.ENGLISH).format(c.getTime()); }
    private static String time(int min) { return min < 60 ? min + " min" : min / 60 + " h " + min % 60 + " min"; }
    /** The rows of the page: only what has happened, five at the most. */
    static List<String[]> rows() {
        List<String[]> l = new ArrayList<String[]>();
        if (today("min") > 0) l.add(new String[]{"Together", time(today("min"))});
        if (today("focus") > 0) l.add(new String[]{"Focus", time(today("focus"))});
        row(l, "Pats", "pat"); row(l, "Cookies eaten", "cookie"); row(l, "Other snacks", "snack"); row(l, "Cookies you stole", "steal");
        if (today("win") + today("lose") > 0) l.add(new String[]{"Rock, paper, scissors", today("win") + " won, " + today("lose") + " lost"});
        row(l, "Played with toys", "toy"); row(l, "Games", "game"); row(l, "High fives", "five"); row(l, "Photos", "photo"); row(l, "Found her hiding", "hide");
        return l.size() > 8 ? new ArrayList<String[]>(l.subList(0, 8)) : l;
    }
    private static void row(List<String[]> l, String name, String what) { int n = today(what); if (n > 0) l.add(new String[]{name, "" + n}); }
    private static void her(Graphics2D g, int y, int h) { BufferedImage p = Photo.pose("Mira", Brain.rnd.nextInt(3)); int w = (int) Math.round(p.getWidth() * h / (double) p.getHeight()); g.drawImage(p, (W - w) / 2, y - h, w, h, null); }

    private static BufferedImage sheet(int h, java.util.function.Consumer<Graphics2D> paint) {
        int k = 3, e = 8; BufferedImage o = new BufferedImage((W + 2 * e) * k, (h + 2 * e) * k, BufferedImage.TYPE_INT_ARGB); Graphics2D g = o.createGraphics(); UiArt.quality(g);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.scale(k, k); g.translate(e, e); g.setColor(PAPER); g.fillRoundRect(0, 0, W, h, 26, 26); g.setColor(new Color(0x92, 0x3A, 0x4E)); g.setStroke(new BasicStroke(2.2f)); g.drawRoundRect(0, 0, W, h, 26, 26);
        paint.accept(g); g.dispose(); return o;
    }
    static BufferedImage page() {
        final List<String[]> r = rows(); final Font f = font(Font.PLAIN, 15.5f); final int top = 78, rh = 34, h = top + Math.max(1, r.size()) * rh + 198;
        return sheet(h, g -> {
            g.setColor(INK); g.setFont(font(Font.BOLD, 20f)); g.drawString(date(Calendar.getInstance()), 24, 42);
            String n = "Day " + nth(); g.setFont(font(Font.BOLD, 14f)); int nw = g.getFontMetrics().stringWidth(n) + 22; g.setColor(RED); g.fillRoundRect(W - 22 - nw, 22, nw, 28, 28, 28); g.setColor(Color.WHITE); g.drawString(n, W - 22 - nw + 11, 41);
            g.setStroke(new BasicStroke(1.4f)); g.setColor(LINE); g.drawLine(22, 62, W - 22, 62);
            if (r.isEmpty()) { g.setColor(SOFT); g.setFont(f); g.drawString("Your day together just started", 26, top + 22); }
            for (int i = 0; i < r.size(); i++) { int y = top + i * rh; g.setFont(f); g.setColor(INK); g.drawString(r.get(i)[0], 26, y + 22); g.setFont(font(Font.BOLD, 16.5f)); g.setColor(RED); String v = r.get(i)[1]; g.drawString(v, W - 26 - g.getFontMetrics().stringWidth(v), y + 22); g.setColor(LINE); g.drawLine(22, y + rh, W - 22, y + rh); }
            her(g, h - 14, 156);
        });
    }
    static BufferedImage big(final int n) {
        final int h = 330;
        return sheet(h, g -> {
            String s = "Day " + n; g.setFont(font(Font.BOLD, 46f)); g.setColor(RED); g.drawString(s, (W - g.getFontMetrics().stringWidth(s)) / 2, 72);
            Calendar c = day(since()); String t = "since " + new SimpleDateFormat("MMMM d, yyyy", java.util.Locale.ENGLISH).format(c == null ? new Date() : c.getTime()); g.setFont(font(Font.PLAIN, 15f)); g.setColor(SOFT); g.drawString(t, (W - g.getFontMetrics().stringWidth(t)) / 2, 100);
            her(g, h - 14, 204);
        });
    }
}
