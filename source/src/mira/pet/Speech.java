package mira.pet;

import mira.engine.Mascot;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.TexturePaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** What she says, over her head. Each line comes by itself under the one before; when it is full it starts anew. It goes with her and lets the mouse through. */
final class Speech extends Toys.Toy {
    private static final int WIDE = 250, LINES = 9, SIDE = 15, EDGE = 11, TAIL = 11;
    private static final Color EDGED = new Color(0x4A, 0x1C, 0x3E);
    private static Speech now;

    /** last: nothing comes after it, she gives time to read it. */
    static void say(Mascot m, String text, boolean last) { List<String> l = new ArrayList<String>(); for (String s : text.split("\n+")) if (!s.trim().isEmpty()) l.add(s.trim()); if (l.isEmpty()) return; Speech b = there(m); synchronized (Toys.all) { b.dots = false; b.fill(l); } }
    /** Three dots while she thinks; null: no more. */
    static void thinks(Mascot m) { if (m == null) { hush(); return; } Speech b = there(m); synchronized (Toys.all) { b.dots = true; } }
    static void hush() { synchronized (Toys.all) { if (now != null) now.dots = false; } }
    static void away() { synchronized (Toys.all) { if (now != null) now.leaves = true; now = null; } }
    static String shown() { synchronized (Toys.all) { Speech b = now; if (b == null || b.leaves) return null; StringBuilder s = new StringBuilder(); for (List<String> q : b.said) for (String l : q) s.append(s.length() > 0 ? " " : "").append(l); return s.length() == 0 && b.dots ? "..." : s.toString(); } }
    private static Speech there(Mascot m) { synchronized (Toys.all) { if (now == null || now.leaves || !Toys.all.contains(now)) { now = new Speech(m); now.place(); Toys.add(now); } else if (m != null) now.m = m; return now; } }

    private Mascot m; private boolean dots, under; private double age, next, until, tail; private int drawn;
    /** What is still to come, and what stands there, each broken into lines. */
    private final List<List<String>> comes = new ArrayList<List<String>>(), said = new ArrayList<List<String>>();
    private BufferedImage pic; private int wide = 1, high = 1, full, was; private double rise; private double grow = 1, lively;
    private final boolean plain = !Cfg.get("Words").equals("bubble"); private final int size = Math.max(11, Math.min(26, Cfg.i("WordSize"))), LINE = Math.round(size * (plain ? 1.3f : 1.38f)); private double typed;
    /** As subtitles they are bolder: they stand on whatever is behind them. */
    private final Font font = Settings.ui(plain ? Font.BOLD : Font.PLAIN, size + (plain ? 1 : 0)); private final FontMetrics f; private final double k = Skin.S;
    private Speech(Mascot m) { this.m = m; ghost = true; f = new java.awt.Canvas().getFontMetrics(font); a = Cookie.area(m); }

    private void fill(List<String> l) { comes.clear(); said.clear(); for (String s : l) { List<String> w = wrap(s); for (int i = 0; i < w.size(); i += LINES) comes.add(new ArrayList<String>(w.subList(i, Math.min(w.size(), i + LINES)))); } next = age; until = age + 3; }
    private int wide() { return (int) (WIDE * k * Math.max(1, size / 15.0)); }
    /** No word stands alone in the last line: then all of them are a little narrower. */
    private List<String> wrap(String s) {
        int most = wide(); List<String> best = wrap(s, most); if (best.size() < 2) return best;
        for (int w = most; w > most / 2 && f.stringWidth(best.get(best.size() - 1)) < w * .45; w -= most / 20) { List<String> l = wrap(s, w); if (l.size() > best.size()) break; best = l; }
        return best;
    }
    private List<String> wrap(String s, int most) {
        List<String> l = new ArrayList<String>(); StringBuilder b = new StringBuilder();
        for (String w : s.split(" +")) {
            if (b.length() > 0 && f.stringWidth(b + " " + w) > most) { l.add(b.toString()); b.setLength(0); }
            while (f.stringWidth(w) > most) { int n = w.length(); while (n > 1 && f.stringWidth(w.substring(0, n)) > most) n--; l.add(w.substring(0, n)); w = w.substring(n); }                       // an address, or a language without spaces
            b.append(b.length() > 0 ? " " : "").append(w);
        }
        if (b.length() > 0) l.add(b.toString()); return l;
    }
    private static int letters(List<String> l) { int n = 0; for (String s : l) n += s.length(); return n; }

    @Override void fly(double dt) {
        age += dt; if (!said.isEmpty() && typed < letters(said.get(said.size() - 1))) { typed += dt * 48; drawn++; pic = null; } if (grow < 1) grow = Math.min(1, grow + dt * 6); rise = rise < .5 ? 0 : rise * Math.exp(-dt * 16);
        if (!comes.isEmpty() && age >= next) {
            List<String> l = comes.remove(0); int n = l.size(); for (List<String> q : said) n += q.size(); if (n > LINES) { said.clear(); } said.add(l); drawn++; typed = 0; grow = said.size() == 1 ? 0 : .6; pic = null;
            int all = 0; for (List<String> q : said) all += letters(q); double read = Math.max(Math.min(3, .9 + letters(l) * .038), letters(l) / 48.0 + .6); boolean full = false; if (!comes.isEmpty()) { int c = comes.get(0).size(); for (List<String> q : said) c += q.size(); full = c > LINES; }
            next = age + (full ? 1.2 + all * .045 : read); until = age + (comes.isEmpty() ? Math.min(30, 3 + all * .065) : 60);
        }
        if (comes.isEmpty() && age > until && !said.isEmpty()) { said.clear(); pic = null; drawn++; grow = 0; }
        if (said.isEmpty() && comes.isEmpty() && !dots) { leaves = true; if (now == this) now = null; }
        place();
    }
    /** Over her head, or beside it where there is no room above. Without her: under the bar. */
    private void place() {
        size(); double w = (wide + 2) / 2.0; Point head; double tall = 118 * s;
        if (m != null && m.getImage() != null && Brain.mascots().contains(m)) { Rectangle b = Smooth.bounds(m); Point c = m.getImage().getCenter(); head = new Point(b.x + c.x, (int) (b.y + c.y - tall)); } else { Rectangle b = Bar.place(); head = b == null ? new Point(a.x + a.width / 2, a.y + 200) : new Point(b.x + b.width / 2, b.y + b.height); }
        Rectangle scr = Cookie.area(m); if (scr == null) scr = a; a = scr; double cx = Math.max(scr.x + w + 6, Math.min(scr.x + scr.width - w - 6, head.x)); boolean low = m == null || head.y - full - TAIL * k < scr.y + 4;
        if (low && m != null) { double to = head.x + 46 * s + w; if (to + w > scr.x + scr.width) to = head.x - 46 * s - w; cx = to; }
        under = low; tail = low ? 0 : Math.max(-w + 24 * k, Math.min(w - 24 * k, head.x - cx)); x = cx; y = low ? Math.max(scr.y + high / 2.0 + 8, head.y + (m == null ? high / 2.0 + 10 : 30 * s + (high - full) / 2.0)) : head.y - TAIL * k - high / 2.0 + 2 * s;
    }
    private void size() {
        if (said.isEmpty()) { wide = (int) (62 * k); full = high = (int) (34 * k); was = 0; rise = 0; return; }
        int w = 0, n = 0; for (List<String> q : said) for (String l : q) { w = Math.max(w, f.stringWidth(l)); n++; } wide = w + (int) (2 * SIDE * k); full = (int) ((n * LINE + (said.size() - 1) * 5 + 2 * EDGE) * k); high = full;
        if (plain) { int left = (int) typed; for (String l : said.get(said.size() - 1)) { if (left <= 0 && l != said.get(said.size() - 1).get(0)) high -= LINE * k; left -= l.length(); } if (high > was && was > 0) rise += high - was; was = high; }      // the lines that are there stand on her head and make room for the next one
    }
    /** The window only grows in steps, a new one each time would flicker. */
    @Override double half() { return Math.max(wide() + 2 * SIDE * k, (LINES * LINE + 8 * 5 + 2 * EDGE + 2 * TAIL) * k) / 2 / s + 8; }
    @Override double[] look() { return new double[]{drawn, said.isEmpty() ? (int) (age * 20) % 24 : 0, Math.round(grow * 40), Math.round(tail), under ? 1 : 0, Math.round(rise)}; }
    @Override boolean still() { return false; }

    @Override void shape(Graphics2D g0) {
        if (said.isEmpty() && !dots) return; Graphics2D g = (Graphics2D) g0.create(); g.scale(1 / s, 1 / s); double w = wide, h = high, r = Math.min(h / 2, 15 * k), q = .82 + .18 * Acts.ease(grow); if (q < 1) { g.translate(tail, under ? 0 : h / 2); g.scale(q, q); g.translate(-tail, under ? 0 : -h / 2); }
        int part = (int) typed; if (plain && !said.isEmpty()) {                                       // white with a dark edge, on any ground
            double at = -h / 2 + EDGE * k + (under ? 0 : rise); g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(java.awt.RenderingHints.KEY_STROKE_CONTROL, java.awt.RenderingHints.VALUE_STROKE_PURE); java.awt.font.FontRenderContext c = g.getFontRenderContext(); Path2D all = new Path2D.Double(Path2D.WIND_NON_ZERO);
            for (int i = 0; i < said.size(); i++) { int left = i == said.size() - 1 ? part : 1 << 20; for (String t : said.get(i)) { String v = t.substring(0, Math.min(t.length(), Math.max(0, left))); left -= t.length(); if (!v.isEmpty()) all.append(font.createGlyphVector(c, v).getOutline((float) (-f.stringWidth(t) / 2.0), (float) (at + LINE * k * .78)), false); at += LINE * k; } at += 5 * k; }
            g.translate(0, 1.6 * k); g.setColor(new Color(20, 12, 34, 70)); g.setStroke(Skin.line(6.4)); g.draw(all); g.translate(0, -1.6 * k); g.setColor(EDGED); g.setStroke(Skin.line(4.6)); g.draw(all); g.setColor(Color.WHITE); g.fill(all); g.dispose(); return;
        }
        Area a = new Area(Skin.box(-w / 2, -h / 2, w, h, r)); if (!under) { Path2D t = new Path2D.Double(); double b = h / 2; t.moveTo(tail - 9 * k, b - 2); t.quadTo(tail - 3 * k, b + 3 * k, tail - 1 * k, b + (TAIL - 2) * k); t.quadTo(tail + 6 * k, b + 5 * k, tail + 9 * k, b - 2); t.closePath(); a.add(new Area(t)); }
        g.setColor(new Color(24, 26, 56, 16)); for (int i = 3; i > 0; i--) { g.setStroke(Skin.line(2 * i)); g.draw(a); } g.setColor(Skin.PAPER); g.fill(a); g.setColor(new Color(42, 47, 85, 60)); g.setStroke(Skin.line(1)); g.draw(a);
        if (said.isEmpty()) { for (int i = 0; i < 3; i++) { double p = Math.sin((age * 5.2 - i * .9)), e = 3.1 * k + .7 * k * Math.max(0, p); g.setColor(Skin.mix(Skin.FAINT, Skin.RIBBON, Math.max(0, p))); g.fill(new Ellipse2D.Double((i - 1) * 13 * k - e, -e - 2.2 * k * Math.max(0, p), 2 * e, 2 * e)); } g.dispose(); return; }
        if (pic == null) {                                                                              // words on a solid ground first: only there they are as sharp as those of Windows
            pic = new BufferedImage(wide, high, BufferedImage.TYPE_INT_RGB); Graphics2D b = pic.createGraphics(); b.setColor(Skin.PAPER); b.fillRect(0, 0, wide, high); b.dispose(); b = Skin.pen(pic.getGraphics()); b.setFont(font); b.setColor(Skin.NAVY); double at = EDGE * k;
            for (List<String> l : said) { int left = l == said.get(said.size() - 1) ? part : 1 << 20; for (String t : l) { String v = t.substring(0, Math.min(t.length(), Math.max(0, left))); left -= t.length(); Skin.words(b, v, Math.round(SIDE * k), Math.round(at), Math.round(LINE * k)); at += LINE * k; } at += 5 * k; } b.dispose();
        }
        g.setPaint(new TexturePaint(pic, new java.awt.geom.Rectangle2D.Double(-Math.round(w / 2), -Math.round(h / 2), wide, high))); g.fill(Skin.box(-w / 2 + 2 * k, -h / 2 + 2 * k, w - 4 * k, h - 4 * k, Math.max(1, r - 2 * k))); g.dispose();
    }
}
