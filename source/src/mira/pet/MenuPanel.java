package mira.pet;

import mira.engine.Mascot;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/**
 * The right-click menu: a card. Below her name how she feels, then squares for what one does with her;
 * a square with more behind it turns the page inside the same card, and a long page scrolls.
 */
final class MenuPanel extends Skin.Card {
    private static final int WIDE = 296, HIGH = 330, COLS = 3, ROW = 36;
    private final Runnable close; private final Feel feel;
    private final JPanel stage = clear(new BorderLayout());
    private final List<JComponent> back = new ArrayList<JComponent>();
    private JComponent now;

    private static JPanel clear(LayoutManager l) { JPanel p = new JPanel(l); p.setOpaque(false); return p; }

    private MenuPanel(Mascot m, Runnable close) {
        super(new BorderLayout(), 14);
        this.close = close; feel = new Feel(m);
        add(stage, BorderLayout.CENTER);
    }

    static void fill(final JPopupMenu popup, final Mascot m, List<JMenuItem> acts, final JMenuItem come, final JMenuItem windows, final JMenuItem pause, final JMenuItem bye) {
        final Runnable close = () -> { MenuSelectionManager.defaultManager().clearSelectedPath(); popup.setVisible(false); };
        final MenuPanel me = new MenuPanel(m, close);
        JMenu act = new JMenu("Ask her to\u2026"); for (boolean can : new boolean[]{true, false}) for (JMenuItem i : acts) if (i.isEnabled() == can) act.add(i);     // what she cannot do just now comes last
        act.add(windows);
        JPanel grid = clear(new GridLayout(0, COLS, Skin.px(4), Skin.px(4)));
        grid.add(me.tile("Snacks", COOKIE, Ui.snacks(m)));
        grid.add(me.tile("Toys", TOY, Ui.toys(m)));
        grid.add(me.tile("Games", GAME, Ui.game(m)));
        grid.add(me.tile("Dance", DANCE, Ui.dances(m)));
        grid.add(me.tile("Photo", PHOTO, Ui.photo(m)));
        grid.add(me.tile("Focus", FOCUS, Ui.focus(m)));
        grid.add(me.tile("Reminders", BELL, Ui.later()));
        grid.add(me.tile("Ask her to\u2026", TELL, act));
        grid.add(new Tile("Settings", SET, null, () -> { close.run(); Ui.showSettings(); }));
        JPanel foot = clear(new GridLayout(1, 3, Skin.px(6), 0));
        if (Focus.on()) { foot = clear(new BorderLayout()); foot.add(new Skin.Pill(Menus.MAIN, true, () -> { close.run(); Focus.stop(m); })); }
        else for (final JMenuItem i : new JMenuItem[]{come, pause, bye}) foot.add(new Skin.Pill(i.getText(), false, () -> { close.run(); i.doClick(0); }));
        JPanel home = clear(new BorderLayout(0, Skin.px(10)));
        if (Games.on() || Toys.any()) { JPanel two = clear(new BorderLayout(0, Skin.px(8))); two.add(Games.on() ? new Skin.Pill("Stop the game", false, () -> { close.run(); Games.stop(); }) : new Skin.Pill(Food.only() ? Ui.SNACKS_AWAY : Toys.CLEAR, false, () -> { close.run(); Toys.away(); }), BorderLayout.NORTH); two.add(foot, BorderLayout.SOUTH); foot = two; }
        if (!Focus.on()) { JPanel two = clear(new BorderLayout(0, Skin.px(8))); two.add(new Skin.Pill(Advanced.on() ? Advanced.STOP : Advanced.START, false, () -> { close.run(); Advanced.turn(); }), BorderLayout.NORTH); two.add(foot, BorderLayout.SOUTH); foot = two; }
        if (Cookie.littered() && !Focus.on()) { JPanel two = clear(new BorderLayout(0, Skin.px(8))); two.add(new Skin.Pill(Cookie.CLEAR, false, () -> { close.run(); Cookie.away(); }), BorderLayout.NORTH); two.add(foot, BorderLayout.SOUTH); foot = two; }
        home.add(me.feel, BorderLayout.NORTH); home.add(grid, BorderLayout.CENTER); home.add(foot, BorderLayout.SOUTH);
        me.show(home);
        popup.add(me);
        Menus.prepareMascotPopup(popup, me.feel::look, close);
        popup.registerKeyboardAction(e -> { if (!me.goBack()) close.run(); }, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
    }
    private Tile tile(String name, String icon, JMenu menu) { return new Tile(name, icon, null, () -> open(name, menu)); }

    // ------------------------------------------------------------------ pages

    void open(String title, JMenu menu) {
        List<JComponent> rows = new ArrayList<JComponent>(); JPanel food = clear(new GridLayout(0, 4));
        for (Component c : menu.getMenuComponents()) {
            if (c instanceof JMenu) { final JMenu sub = (JMenu) c; rows.add(new Row(sub, () -> open(sub.getText(), sub))); }
            else if (c instanceof JCheckBoxMenuItem) { final JCheckBoxMenuItem i = (JCheckBoxMenuItem) c; Row[] r = {null}; r[0] = new Row(i, () -> { i.doClick(0); r[0].repaint(); }); rows.add(r[0]); }
            else if (c instanceof JMenuItem) { final JMenuItem i = (JMenuItem) c; Object k = i.getClientProperty("food"); if (k != null) { food.add(new Treat((Integer) k, i.getToolTipText(), () -> { close.run(); i.doClick(0); })); continue; } rows.add(new Row(i, () -> { close.run(); i.doClick(0); })); }
            else if (c instanceof JComponent) rows.add((JComponent) c);
        }
        FontMetrics f = getFontMetrics(Menus.font()); int most = 0; for (JComponent r : rows) if (r instanceof Row) most = Math.max(most, f.stringWidth(((Row) r).text()));
        JPanel list = clear(new GridLayout(0, rows.size() > 6 && most + Skin.px(24) <= Skin.px(WIDE) / 2 ? 2 : 1)); for (JComponent r : rows) list.add(r);      // short names stand two in a line when there are many
        JPanel top = new Up(); if (food.getComponentCount() > 0) { food.setBorder(Skin.pad(0, 0, 6, 0)); top.add(food, BorderLayout.NORTH); } top.add(list, BorderLayout.CENTER);
        JScrollPane s = Light.scroll(new JScrollPane(top, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER), Skin.PAPER);
        s.getVerticalScrollBar().setUnitIncrement(Skin.px(ROW));
        JPanel page = clear(new BorderLayout(0, Skin.px(8))), head = clear(new BorderLayout(Skin.px(10), 0));
        String n = name(title); JLabel t = new JLabel(n); t.setFont(Skin.title(17)); t.setForeground(Skin.NAVY);
        head.add(new Skin.Knob(Skin.BACK, null, this::goBack), BorderLayout.WEST); head.add(t, BorderLayout.CENTER);
        page.add(head, BorderLayout.NORTH); page.add(s, BorderLayout.CENTER);
        if (now != null) back.add(now);
        show(page);
    }
    boolean goBack() { if (back.isEmpty()) return false; show(back.remove(back.size() - 1)); return true; }
    private void show(JComponent p) { now = p; stage.removeAll(); stage.add(p, BorderLayout.CENTER);
        stage.setPreferredSize(null); stage.setPreferredSize(new Dimension(Skin.px(WIDE), back.isEmpty() ? stage.getPreferredSize().height : Math.min(Skin.px(HIGH), stage.getPreferredSize().height)));
        Window w = SwingUtilities.getWindowAncestor(this); if (w != null && isShowing()) { w.pack(); fits(w); }
        stage.revalidate(); stage.repaint();
    }
    /** A longer page does not leave the screen. */
    private static void fits(Window w) { Rectangle r = Screens.of(w.getLocation()); if (r != null) w.setLocation(Math.max(r.x, Math.min(w.getX(), r.x + r.width - w.getWidth())), Math.max(r.y, Math.min(w.getY(), r.y + r.height - w.getHeight()))); }

    static String name(String said) { String n = said == null ? "" : said.replaceAll("(…|\\.\\.\\.)$", ""); return n.isEmpty() ? n : n.substring(0, 1).toUpperCase() + n.substring(1); }

    /** As wide as the window over it: only up and down is scrolled. */
    private static final class Up extends JPanel implements Scrollable {
        Up() { super(new BorderLayout()); setBackground(Skin.PAPER); }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return Skin.px(ROW); }
        public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return Math.max(Skin.px(ROW), r.height - Skin.px(ROW)); }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() { return false; }
    }

    // ------------------------------------------------------------------ the parts

    /** Her name, how she feels in a word, and the three numbers behind it. */
    private final class Feel extends JPanel {
        final Mascot m; double mood = 50, fond, bored; boolean sulk; String word = "";
        Feel(Mascot m) {
            super(null); this.m = m; setOpaque(false); setPreferredSize(Skin.size(WIDE, 74));
            setToolTipText(Skin.wrap("Everything you do together counts. In a good mood she is lively and sweet, when she is sad she keeps to herself. Bored, she looks for something to do, and the more she likes you, the more she comes to you", 250));
            look();
        }
        void look() {
            try { Brain.Life l = Brain.life(m); mood = l.mood; fond = l.affinity; bored = l.boredom; sulk = l.sulking(); word = Mood.word(m, l); } catch (Throwable t) { }
            repaint();
        }
        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = Skin.pen(g0); double s = Skin.S;
            g.setFont(Skin.title(17)); g.setColor(Skin.NAVY); Skin.words(g, mira.engine.Main.WHO, 2 * s, 0, 24 * s);
            g.setFont(Settings.ui(Font.PLAIN, 13)); g.setColor(sulk ? Skin.RIBBON : Skin.SLATE);
            String how = Focus.on() ? Focus.state() : word;
            Skin.words(g, how, getWidth() - 2 * s - g.getFontMetrics().stringWidth(how), 0, 24 * s);
            Object[][] row = {{"Mood", mood, new Color(0xF08FA9)}, {"Affection", fond, Skin.RIBBON}, {"Boredom", bored, new Color(0x8DBFEF)}};
            double gap = 12 * s, each = (getWidth() - 2 * gap) / 3, x = 0, y = 34 * s; g.setFont(Settings.ui(Font.PLAIN, 12));
            for (Object[] r : row) {
                double v = Math.max(0, Math.min(100, (Double) r[1])); String n = "" + Math.round(v);
                g.setColor(Skin.SLATE); g.drawString((String) r[0], (float) (x + 2 * s), (float) (y + 12 * s));
                g.setColor(Skin.NAVY); g.drawString(n, (float) (x + each - 2 * s - g.getFontMetrics().stringWidth(n)), (float) (y + 12 * s));
                g.setColor(Skin.LILAC); g.fill(Skin.box(x, y + 18 * s, each, 4 * s, 2 * s));
                g.setColor((Color) r[2]); g.fill(Skin.box(x, y + 18 * s, Math.max(4 * s, each * v / 100), 4 * s, 2 * s));
                x += each + gap;
            }
            g.dispose();
        }
    }

    static final String COOKIE = "", TOY = "#O 12 12 8.4 8.4;-M 11 3.9 C 7.6 8.4 8.4 14.6 14.4 20;-M 11 3.9 C 14.4 6.6 18.4 7.6 19.6 8.6;-M 11 3.9 C 8 5.4 4.6 9 3.8 13.4", GAME = "#M 7 7.5 L 17 7.5 C 21 7.5 22.8 17 20.6 18.6 C 18.6 20 16.6 15.6 15 15.6 L 9 15.6 C 7.4 15.6 5.4 20 3.4 18.6 C 1.2 17 3 7.5 7 7.5 Z;-M 8 9.8 L 8 13.2;-M 6.3 11.5 L 9.7 11.5;.O 14.9 12.6 1.1 1.1;*O 17.3 10.4 1.1 1.1",
        DANCE = "-M 9.8 17.5 L 9.8 6.5 L 19.8 4.5 L 19.8 15.5;-M 9.8 10 L 19.8 8;#O 7 17.7 2.8 2.3;#O 17 15.7 2.8 2.3", PHOTO = "#R 3 7 18 12.5 3.4;-M 8 7 L 9.5 4.4 L 14.5 4.4 L 16 7;-O 12 13.2 3.5 3.5;*O 17.8 10 1 1",
        FOCUS = "#O 12 13.6 7.4 7.4;*O 12 13.6 1.2 1.2;-M 12 9.4 L 12 13.6 L 14.9 15.3;-M 10 2.9 L 14 2.9;-M 12 2.9 L 12 6", BELL = "#M 5 17.3 C 7 15.5 6.5 13.5 6.5 11 C 6.5 7.5 9 5.3 12 5.3 C 15 5.3 17.5 7.5 17.5 11 C 17.5 13.5 17 15.5 19 17.3 Z;-M 10 20.2 C 11 21.3 13 21.3 14 20.2;-M 12 5.3 L 12 3.4",
        TELL = "#M 6.5 4 L 17.5 4 C 19.5 4 21 5.5 21 7.5 L 21 13 C 21 15 19.5 16.5 17.5 16.5 L 12 16.5 L 7.5 20.5 L 7.5 16.5 L 6.5 16.5 C 4.5 16.5 3 15 3 13 L 3 7.5 C 3 5.5 4.5 4 6.5 4 Z;*M 12 13.7 C 7.4 10.8 8.4 7.2 10.3 7.2 C 11.2 7.2 11.8 7.8 12 8.5 C 12.2 7.8 12.8 7.2 13.7 7.2 C 15.6 7.2 16.6 10.8 12 13.7 Z",
        SET = "-M 4 8 L 20 8;-M 4 16 L 20 16;#O 9 8 2.8 2.8;#O 15 16 2.8 2.8";

    private static final class Tile extends Skin.Press {
        final String name, icon;
        Tile(String said, String icon, String tip, Runnable run) { super(run, tip); name = name(said); this.icon = icon; setPreferredSize(Skin.size(68, 68)); if (!able()) setCursor(Cursor.getDefaultCursor()); }
        /** In focus mode there is nothing to do with her. */
        @Override boolean able() { return !Focus.on(); }
        @Override void draw(Graphics2D g, int w, int h) {
            double s = Skin.S, z = 26 * s, x = (w - z) / 2, y = 10 * s;
            if (over && able()) { g.setColor(lit(null)); g.fill(Skin.box(0, 0, w, h, 10 * s)); }
            Color ink = able() ? Skin.NAVY : Skin.FAINT;
            if (icon.isEmpty()) cookie(g, w / 2.0, y + z / 2, z / 24, ink); else Skin.icon(g, icon, x, y, z, ink, able() ? Skin.BLUSH : Skin.MIST);
            float size = 12.5f; g.setFont(Settings.ui(Font.PLAIN, size)); while (size > 10 && g.getFontMetrics().stringWidth(name) > w - 4 * s) g.setFont(Settings.ui(Font.PLAIN, size -= .5f));
            String t = fit(name, g.getFontMetrics(), w - 2); g.setColor(ink); Skin.words(g, t, (w - g.getFontMetrics().stringWidth(t)) / 2.0, y + z + 3 * s, 20 * s);
        }
        /** A round one with a bite. */
        private static void cookie(Graphics2D g0, double x, double y, double k, Color ink) {
            Graphics2D g = (Graphics2D) g0.create(); g.translate(x, y); g.scale(k, k);
            Area a = new Area(new Ellipse2D.Double(-9, -9, 18, 18)); a.subtract(new Area(new Ellipse2D.Double(3, -12, 10, 10)));
            g.setColor(ink == Skin.NAVY ? Skin.BLUSH : Skin.MIST); g.fill(a); g.setColor(ink); g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(a);
            for (double[] c : new double[][]{{-3.6, -3}, {-2.4, 4}, {3.6, 2.4}}) g.fill(new Ellipse2D.Double(c[0] - 1.4, c[1] - 1.4, 2.8, 2.8));
            g.dispose();
        }
    }

    /** A snack with its picture; a small heart if she is just wishing for it. */
    private static final class Treat extends Skin.Press {
        final int kind;
        Treat(int kind, String tip, Runnable run) { super(run, tip); this.kind = kind; setPreferredSize(Skin.size(68, 72)); }
        @Override void draw(Graphics2D g, int w, int h) {
            double s = Skin.S; if (over) { g.setColor(lit(null)); g.fill(Skin.box(1, 1, w - 2, h - 2, 10 * s)); }
            Food.paint(g, kind, w / 2.0, 27 * s, 1.16 * s);
            if (Wish.wants(Food.NAMES[kind])) { Graphics2D q = (Graphics2D) g.create(); q.translate(w / 2.0 + 21 * s, 12 * s); q.scale(s, s); q.setColor(Skin.RIBBON); q.fill(Look.heart(0, 0, .5)); q.dispose(); }
            g.setFont(Settings.ui(Font.PLAIN, 12)); String t = fit(Food.NAMES[kind], g.getFontMetrics(), w - 2); g.setColor(Skin.NAVY); Skin.words(g, t, (w - g.getFontMetrics().stringWidth(t)) / 2.0, 49 * s, 18 * s);
        }
    }

    private static final class Row extends Skin.Press {
        final JMenuItem item;
        Row(JMenuItem item, Runnable run) { super(run, item.getToolTipText()); this.item = item; setPreferredSize(Skin.size(100, ROW)); if (!item.isEnabled()) setCursor(Cursor.getDefaultCursor()); }
        @Override boolean able() { return item.isEnabled(); }
        String text() { return name(item.getText()); }
        @Override void draw(Graphics2D g, int w, int h) {
            double s = Skin.S; int x = Skin.px(12), end = w - Skin.px(12);
            if (over && able()) { g.setColor(lit(null)); g.fill(Skin.box(0, 1, w - 2, h - 2, 9 * s)); }
            if (item instanceof JMenu) { Skin.icon(g, Skin.ON, end - 13 * s, (h - 16 * s) / 2, 16 * s, Skin.SLATE, null); end -= Skin.px(18); }
            if (item instanceof JCheckBoxMenuItem) { Skin.toggle(g, item.isSelected(), end, h / 2.0); end -= Skin.px(42); }
            g.setColor(able() ? Skin.NAVY : Skin.FAINT); g.setFont(Menus.font()); Skin.words(g, fit(text(), g.getFontMetrics(), end - x), x, 0, h);
        }
        @Override public String getToolTipText(MouseEvent e) { String t = super.getToolTipText(e); return t != null ? t : getFontMetrics(Menus.font()).stringWidth(text()) > getWidth() - Skin.px(24) ? text() : null; }
    }
}
