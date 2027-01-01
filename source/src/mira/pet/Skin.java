package mira.pet;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** How everything around Mira looks: the colours of her hair and dress, the card, small drawings. */
public final class Skin {
    private Skin() {}
    static final Color PAPER = new Color(0xFDFBFF), MIST = new Color(0xF3F0FB), LILAC = new Color(0xE6E0F5), SKY = new Color(0xCFE5FA);
    static final Color NAVY = new Color(0x2A2F55), SLATE = new Color(0x6E7096), FAINT = new Color(0xB4B2CC);
    static final Color RIBBON = new Color(0xC23A5A), RIBBON_DARK = new Color(0x9C2A46), BLUSH = new Color(0xFAD6E0);

    /** Windows can show everything larger; the program is told how much and draws itself that much larger. */
    static final double S = scale();
    private static double scale() { try { return Math.max(1, Math.min(3, Toolkit.getDefaultToolkit().getScreenResolution() / 96.0)); } catch (Throwable t) { return 1; } }
    static int px(double n) { return (int) Math.round(n * S); }
    static Dimension size(double w, double h) { return new Dimension(px(w), px(h)); }
    static EmptyBorder pad(double top, double left, double bottom, double right) { return new EmptyBorder(px(top), px(left), px(bottom), px(right)); }
    /** The width of a text that is broken into lines: in the HTML of Swing "1px" is 1.3 pixels. */
    static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>"); }
    static String wrap(String html, double wide) { return "<html><div style='width:" + (int) (px(wide) / 1.3) + "px'>" + html + "</div></html>"; }

    // ------------------------------------------------------------------ fonts

    /** Names and headings. */
    static Font title(float size) { return Settings.face("Segoe UI Semibold", Font.PLAIN, size); }

    // ------------------------------------------------------------------ drawing

    static Graphics2D pen(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        UiArt.quality(g);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        Object like = Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints"); if (like instanceof Map) g.addRenderingHints((Map<?, ?>) like);   // letters as Windows draws them
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g;
    }
    static Stroke line(double w) { return new BasicStroke((float) (w * S), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND); }
    static Shape box(double x, double y, double w, double h, double r) { return new RoundRectangle2D.Double(x, y, w, h, 2 * r, 2 * r); }
    static Color mix(Color a, Color b, double k) { return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * k), (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * k), (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * k)); }
    /** Words in the middle of this height; returns how wide they are. */
    static int words(Graphics2D g, String s, double x, double y, double h) { FontMetrics f = g.getFontMetrics(); g.drawString(s, (float) x, (float) (y + (h - f.getHeight()) / 2 + f.getAscent())); return f.stringWidth(s); }

    private static final Map<String, BufferedImage> pics = new ConcurrentHashMap<String, BufferedImage>();
    /** Her icon in all the sizes that Windows may want for a window. */
    public static java.util.List<Image> icons() {
        java.util.List<Image> l = new java.util.ArrayList<>();
        for (int s : new int[]{16, 20, 24, 32, 40, 48, 64, 128, 256}) try { l.add(javax.imageio.ImageIO.read(new java.io.File("./ui/icon_" + s + ".png"))); } catch (Exception e) { }
        return l;
    }

    /** A picture of ui/ this high, made smaller in halves so that thin lines stay. */
    static BufferedImage pic(String name, int h) {
        BufferedImage im = pics.get(name + h);
        if (im != null) return im;
        im = UiArt.get(name);
        if (im == null) return null;
        for (boolean last = false; !last; ) {
            last = im.getHeight() < 2 * h;
            int hh = last ? h : im.getHeight() / 2, ww = Math.max(1, Math.round(im.getWidth() * (float) hh / im.getHeight()));
            BufferedImage n = new BufferedImage(ww, hh, BufferedImage.TYPE_INT_ARGB_PRE); Graphics2D g = n.createGraphics(); UiArt.quality(g);
            if (!last) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(im, 0, 0, ww, hh, null); g.dispose(); im = n;
        }
        pics.put(name + h, im);
        return im;
    }

    /** A switch, its right end at x, its middle at y. */
    static void toggle(Graphics2D g, boolean on, double x, double y) {
        double w = 34 * S, h = 20 * S, k = h - 6 * S; x -= w; y -= h / 2;
        g.setColor(on ? RIBBON : FAINT); g.fill(box(x, y, w, h, h / 2));
        g.setColor(Color.WHITE); g.fill(new Ellipse2D.Double(on ? x + w - k - 3 * S : x + 3 * S, y + 3 * S, k, k));
    }

    /** On a field of 24 x 24. Each part: '#' filled with the tint and drawn round, '-' a line, '.' filled with the ink, '*' with the red of her ribbon; M L C Z as in SVG, O an ellipse, R a round box. */
    static void icon(Graphics2D g0, String parts, double x, double y, double size, Color ink, Color tint) {
        Graphics2D g = (Graphics2D) g0.create(); g.translate(x, y); g.scale(size / 24, size / 24); g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (String p : parts.split(";")) {
            char how = p.charAt(0); Path2D s = new Path2D.Double(); String[] a = p.substring(1).trim().split(" +"); double[] v = new double[6];
            for (int i = 0; i < a.length; ) {
                char c = a[i++].charAt(0); int n = c == 'Z' ? 0 : c == 'C' ? 6 : c == 'O' ? 4 : c == 'R' ? 5 : 2;
                for (int k = 0; k < n; k++) v[k] = Double.parseDouble(a[i++]);
                if (c == 'M') s.moveTo(v[0], v[1]); else if (c == 'L') s.lineTo(v[0], v[1]); else if (c == 'C') s.curveTo(v[0], v[1], v[2], v[3], v[4], v[5]); else if (c == 'Z') s.closePath();
                else if (c == 'O') s.append(new Ellipse2D.Double(v[0] - v[2], v[1] - v[3], 2 * v[2], 2 * v[3]), false); else s.append(box(v[0], v[1], v[2], v[3], v[4]), false);
            }
            if (how == '#') { g.setColor(tint); g.fill(s); }
            g.setColor(how == '*' && ink != FAINT ? RIBBON : ink);
            if (how == '#' || how == '-') g.draw(s); else g.fill(s);
        }
        g.dispose();
    }
    static final String CROSS = "-M 7 7 L 17 17;-M 17 7 L 7 17", BACK = "-M 14.5 6 L 8.5 12 L 14.5 18", ON = "-M 9.5 6 L 15.5 12 L 9.5 18", UP = "-M 7 14.5 L 12 9.5 L 17 14.5", DOWN = "-M 7 9.5 L 12 14.5 L 17 9.5";

    // ------------------------------------------------------------------ the card

    /** A card with a soft shadow. The window round it is clear. */
    static class Card extends JPanel {
        static final int SIDE = 16, TOP = 10, FOOT = 22;
        double radius = 14;
        Card(LayoutManager l, int pad) { super(l); setOpaque(false); setBorder(pad(TOP + pad, SIDE + pad, FOOT + pad, SIDE + pad)); }
        Rectangle paper() { int t = px(TOP), s = px(SIDE); return new Rectangle(s, t, getWidth() - 2 * s, getHeight() - t - px(FOOT)); }
        void inside(Graphics2D g, Rectangle r) { }
        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = pen(g0); Rectangle r = paper(); double q = radius * S;
            for (int i = 14; i > 0; i--) { double d = i * S; g.setColor(new Color(24, 26, 56, i > 7 ? 2 : 4)); g.fill(box(r.x - d, r.y - d + 6 * S, r.width + 2 * d, r.height + 2 * d, q + d)); }
            g.setColor(new Color(42, 47, 85, 34)); g.fill(box(r.x - 1, r.y - 1, r.width + 2, r.height + 2, q + 1));          // a hair line keeps the edge clear on white
            g.dispose();
        }
        /** Paper and everything on it are painted on a solid picture first: Java draws the sharp letters of Windows only there, never on a clear window. */
        private BufferedImage solid;
        @Override protected void paintChildren(Graphics g0) {
            int w = getWidth(), h = getHeight(); if (w < 1 || h < 1) return;
            if (solid == null || solid.getWidth() != w || solid.getHeight() != h) solid = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Rectangle r = paper(); Graphics2D b = solid.createGraphics(); b.setClip(g0.getClip()); b.setFont(g0.getFont());
            b.setColor(PAPER); b.fillRect(0, 0, w, h); Graphics2D in = pen(b); inside(in, r); in.dispose(); super.paintChildren(b); b.dispose();
            Graphics2D g = pen(g0); g.setPaint(new TexturePaint(solid, new Rectangle(0, 0, w, h))); g.fill(box(r.x, r.y, r.width, r.height, radius * S)); g.dispose();
        }
    }
    /** Nothing but what is drawn is to be seen of this window. */
    static void clear(Window w) {
        try {
            w.setBackground(new Color(0, 0, 0, 0));
            if (w instanceof RootPaneContainer) { Container c = ((RootPaneContainer) w).getContentPane(); if (c instanceof JComponent) ((JComponent) c).setOpaque(false); ((RootPaneContainer) w).getRootPane().setOpaque(false); }
        } catch (Throwable t) { }
    }
    /** The window is moved with this part of it. */
    static void drag(final Component c, final Window w) {
        java.awt.event.MouseAdapter a = new java.awt.event.MouseAdapter() {
            Point from;
            @Override public void mousePressed(java.awt.event.MouseEvent e) { from = SwingUtilities.convertPoint(c, e.getPoint(), w); }
            @Override public void mouseDragged(java.awt.event.MouseEvent e) { if (from != null) w.setLocation(e.getXOnScreen() - from.x, e.getYOnScreen() - from.y); }
        };
        c.addMouseListener(a); c.addMouseMotionListener(a);
    }

    // ------------------------------------------------------------------ something to press

    abstract static class Press extends JComponent {
        boolean over, down;
        Press(final Runnable run, String tip) {
            if (tip != null) setToolTipText(wrap(tip, 250));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override public void mouseEntered(java.awt.event.MouseEvent e) { over = true; repaint(); }
                @Override public void mouseExited(java.awt.event.MouseEvent e) { over = down = false; repaint(); }
                @Override public void mousePressed(java.awt.event.MouseEvent e) { down = true; repaint(); }
                @Override public void mouseReleased(java.awt.event.MouseEvent e) { boolean go = down && contains(e.getPoint()) && able(); down = false; repaint(); if (go && run != null) SwingUtilities.invokeLater(run); }
            });
        }
        boolean able() { return true; }
        /** The ground behind it under the pointer. */
        Color lit(Color rest) { return !able() ? rest : down ? LILAC : over ? mix(MIST, LILAC, .45) : rest; }
        abstract void draw(Graphics2D g, int w, int h);
        @Override protected void paintComponent(Graphics g0) { Graphics2D g = pen(g0); draw(g, getWidth(), getHeight()); g.dispose(); }
        static String fit(String s, FontMetrics f, int w) {
            if (f.stringWidth(s) <= w) return s;
            int n = s.length(); while (n > 1 && f.stringWidth(s.substring(0, n) + "…") > w) n--;
            return s.substring(0, n) + "…";
        }
    }
    /** Only a drawing. */
    static final class Knob extends Press {
        final String icon;
        Knob(String icon, String tip, Runnable run) { super(run, tip); this.icon = icon; Dimension d = Skin.size(28, 28); setPreferredSize(d); setMinimumSize(d); setMaximumSize(d); }
        @Override void draw(Graphics2D g, int w, int h) {
            double d = Math.min(w, h); Color c = lit(null); if (c != null) { g.setColor(c); g.fill(box((w - d) / 2, (h - d) / 2, d, d, 8 * S)); }
            icon(g, icon, (w - d * .72) / 2, (h - d * .72) / 2, d * .72, SLATE, null);
        }
    }
    /** A button: the one that matters is red, the others are pale. */
    static final class Pill extends Press {
        private String text; final boolean main;
        private Color rest = MIST;
        void text(String s) { text = s; repaint(); }
        /** For one that stands on a card: a pale one would not be seen there. */
        Pill card() { rest = Color.WHITE; return this; }
        String says() { return text; }
        Pill(String text, boolean main, Runnable run) { super(run, null); this.text = text; this.main = main; setFont(title(13)); setPreferredSize(new Dimension(getFontMetrics(getFont()).stringWidth(text) + px(30), px(32))); }
        @Override void draw(Graphics2D g, int w, int h) {
            g.setColor(main ? over ? RIBBON_DARK : RIBBON : !over && !down ? rest : lit(MIST)); g.fill(box(0, 0, w, h, 9 * S));
            g.setFont(getFont()); g.setColor(main ? Color.WHITE : NAVY); String s = fit(text, g.getFontMetrics(), w - px(12)); words(g, s, (w - g.getFontMetrics().stringWidth(s)) / 2.0, 0, h);
        }
    }

    static {
        UIManager.put("Spinner.arrowButtonInsets", new javax.swing.plaf.InsetsUIResource(px(3), 0, px(3), px(6)));                       // else its arrows cover the round corners
        UIManager.put("ToolTip.background", new javax.swing.plaf.ColorUIResource(NAVY)); UIManager.put("ToolTip.foreground", new javax.swing.plaf.ColorUIResource(PAPER));
        UIManager.put("ToolTip.border", new javax.swing.plaf.BorderUIResource(pad(5, 8, 6, 8))); UIManager.put("ToolTipUI", "javax.swing.plaf.basic.BasicToolTipUI");
        try { UIManager.put("ToolTip.font", new javax.swing.plaf.FontUIResource(Settings.ui(Font.PLAIN, 12))); } catch (Throwable t) { }
    }
}
