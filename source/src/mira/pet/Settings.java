package mira.pet;

import mira.engine.Mascot;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JColorChooser;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

/** The settings window: pages at the side, cards of settings. */
final class Settings {
    static final Color ACCENT = Skin.RIBBON, ACCENT_DARK = Skin.RIBBON_DARK, SIDE = Skin.PAPER, SIDE_SEL = Skin.LILAC, SIDE_TEXT = Skin.NAVY, BG = Skin.PAPER, CARD = Skin.MIST, LINE = Skin.LILAC, TEXT = Skin.NAVY, MUTED = Skin.SLATE;

    private static final String FAMILY = "Segoe UI";
    /** What the font lacks (a Chinese window title, say) comes from the fonts of Windows. */
    static Font ui(int style, float size) { return style == Font.BOLD ? Skin.title(size) : face(FAMILY, style, size); }
    static Font face(String family, int style, float size) {
        Font x = new Font(family, style, Math.round(size));
        try { x = (Font) Class.forName("sun.font.FontUtilities").getMethod("getCompositeFontUIResource", Font.class).invoke(null, x); } catch (Throwable t) { }
        return x.deriveFont((float) Math.round(size * Skin.S));                            // whole pixels: the letters stay sharp and evenly spaced
    }

    private final JDialog d;
    private final Map<String, Supplier<String>> values = new LinkedHashMap<String, Supplier<String>>();
    private final Map<String, Runnable> resetters = new LinkedHashMap<String, Runnable>();
    private final List<Runnable> onChange = new ArrayList<Runnable>();
    private final CardLayout cards = new CardLayout();
    private final JPanel pages = new JPanel(cards);
    private final JPanel side = new JPanel();
    private final List<SideItem> sideItems = new ArrayList<SideItem>();
    private final Map<String, List<String>> pageKeys = new LinkedHashMap<String, List<String>>();
    private String currentPage;
    private List<String> collecting;

    private static Settings there;
    static void open(final String page) {
        SwingUtilities.invokeLater(() -> {
            try {
                if (there == null || !there.d.isDisplayable()) there = new Settings();
                if (page != null && there.pageKeys.containsKey(page)) there.select(page);
                there.d.setVisible(true); there.d.toFront();
            } catch (Throwable t) { java.util.logging.Logger.getLogger(Settings.class.getName()).log(java.util.logging.Level.WARNING, "settings", t); }
        });
    }

    Settings() {
        d = new JDialog((java.awt.Window) null, "Mira settings");
        d.setUndecorated(true); d.getRootPane().setWindowDecorationStyle(javax.swing.JRootPane.NONE);
        d.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        try { d.setIconImages(Skin.icons()); } catch (Throwable t) { }
        Skin.Card all = new Skin.Card(new BorderLayout(), 0) {
            @Override void inside(Graphics2D g, Rectangle r) { g.setColor(Skin.MIST); g.fillRect(r.x, r.y, Skin.px(SIDE_WIDE), r.height); }
        };
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setOpaque(false);
        side.setBorder(Skin.pad(24, 0, 14, 0));
        side.setPreferredSize(Skin.size(SIDE_WIDE, 10));
        JLabel brand = new JLabel("Mira");
        brand.setFont(Skin.title(17)); brand.setForeground(TEXT); brand.setBorder(Skin.pad(0, 22, 18, 0)); brand.setIconTextGap(Skin.px(10));
        java.awt.image.BufferedImage mark = Skin.pic("icon_256", Skin.px(28)); if (mark != null) brand.setIcon(new javax.swing.ImageIcon(mark));
        brand.setAlignmentX(Component.LEFT_ALIGNMENT);
        side.add(brand);
        pages.setOpaque(false);

        buildEnginePage();
        buildLifePage();
        buildDayPage();
        buildSoundPage();
        buildRemindPage();
        brains = page(ADVANCED, "Advanced mode", "Mira thinks with an AI of your choice, talks with you and works on your PC.");
        side.add(Box.createVerticalGlue());

        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.setBorder(Skin.pad(12, 28, 20, 24));
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, Skin.px(8), 0));
        right.setOpaque(false);
        south.add(new Skin.Pill("Reset this page", false, () -> { List<String> ks = pageKeys.get(currentPage); if (ks != null) for (String k : ks) { Runnable r = resetters.get(k); if (r != null) r.run(); } changed(); }), BorderLayout.WEST);
        right.add(new Skin.Pill("Cancel", false, d::dispose));
        right.add(new Skin.Pill("Save", true, this::save));
        south.add(right, BorderLayout.EAST);

        JPanel main = new JPanel(new BorderLayout());
        main.setOpaque(false);
        main.add(pages, BorderLayout.CENTER);
        main.add(south, BorderLayout.SOUTH);
        all.add(side, BorderLayout.WEST);
        all.add(main, BorderLayout.CENTER);
        all.setPreferredSize(Skin.size(820, 640));
        d.setContentPane(all);
        Skin.clear(d);
        Skin.drag(all, d);
        d.getRootPane().registerKeyboardAction(e -> d.dispose(), javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        d.pack();
        Rectangle room = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        if (d.getHeight() > room.height) d.setSize(d.getWidth(), room.height);
        d.setLocation(room.x + (room.width - d.getWidth()) / 2, room.y + (room.height - d.getHeight()) / 2);
        select(sideItems.get(0).name);
    }
    private static final int SIDE_WIDE = 196;

    void save() {
        boolean images = false, engine = false; String city = Cfg.get("WeatherCity");
        for (Map.Entry<String, Supplier<String>> e : values.entrySet()) {
            String k = e.getKey(), v = e.getValue().get();
            if (k.startsWith("@") && !v.equals(Cfg.get(k))) { engine = true; images |= k.equals("@Scaling"); }
            Cfg.set(k, v);
        }
        if (!city.equals(Cfg.get("WeatherCity"))) Weather.again();
        for (Runnable r : saving) r.run();
        Cfg.store(); Gate.autostart(Cfg.on("Autostart"));
        if (engine) mira.engine.Extras.engineSettingsChanged(images);
        d.dispose();
    }


    private void changed() { for (Runnable r : onChange) { try { r.run(); } catch (Throwable t) { } } }

    /** Current value in the form (unsaved), falling back to the saved setting. */
    String formValue(String k) { Supplier<String> s = values.get(k); return s != null ? s.get() : Cfg.get(k); }

    // ------------------------------------------------------------------ pages

    private JPanel page(String name, String title, String subtitle) {
        SideItem si = new SideItem(name);
        sideItems.add(si);
        side.add(si);
        collecting = new ArrayList<String>();
        pageKeys.put(name, collecting);
        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBackground(BG);
        body.setBorder(Skin.pad(0, 28, 16, 18));
        JPanel holder = new TrackWidth();
        holder.setBackground(BG);
        holder.add(body, BorderLayout.NORTH);
        JScrollPane sp = Light.scroll(new JScrollPane(holder), BG);
        sp.getVerticalScrollBar().setUnitIncrement(Skin.px(18));
        sp.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        JPanel words = new JPanel(new BorderLayout(0, Skin.px(2)));
        words.setOpaque(false);
        words.setBorder(Skin.pad(22, 30, 10, 20));
        JLabel t = new JLabel(title);
        t.setFont(Skin.title(20)); t.setForeground(TEXT);
        words.add(t, BorderLayout.CENTER);
        words.add(new Skin.Knob(Skin.CROSS, null, d::dispose), BorderLayout.EAST);
        if (subtitle != null) {
            JLabel s = new JLabel(Skin.wrap(subtitle, 440));
            s.setFont(ui(Font.PLAIN, 13)); s.setForeground(MUTED);
            words.add(s, BorderLayout.SOUTH);
        }
        JPanel whole = new JPanel(new BorderLayout());
        whole.setOpaque(false);
        whole.add(words, BorderLayout.NORTH);
        whole.add(sp, BorderLayout.CENTER);
        pages.add(whole, name);
        return body;
    }

    List<SideItem> sideItems() { return sideItems; }
    JDialog window() { return d; }
    static final String ADVANCED = "Advanced";
    /** Filled when somebody opens it: in light mode nothing of it is loaded. */
    private JPanel brains;
    private final List<Runnable> saving = new ArrayList<Runnable>();
    void saving(Runnable r) { saving.add(r); }
    void keep(String key, Supplier<String> get, Runnable reset) { reg(key, get, reset); }
    void select(String name) {
        if (name.equals(ADVANCED) && brains != null) { JPanel p = brains; brains = null; collecting = pageKeys.get(ADVANCED); new Brains(this, p); }
        currentPage = name;
        cards.show(pages, name);
        for (SideItem s : sideItems) s.repaint();
    }

    /** The page one is on has a ribbon like the ones in her hair. */
    final class SideItem extends Skin.Press {
        final String name;
        SideItem(final String name) {
            super(() -> select(name), null);
            this.name = name;
            setAlignmentX(Component.LEFT_ALIGNMENT);
            setPreferredSize(Skin.size(SIDE_WIDE, 40)); setMaximumSize(getPreferredSize());
        }
        @Override void draw(Graphics2D g, int w, int h) {
            boolean sel = name.equals(currentPage); double s = Skin.S;
            if (sel || over) { g.setColor(sel ? Color.WHITE : Skin.mix(Skin.MIST, Skin.LILAC, .6)); g.fill(Skin.box(12 * s, 2 * s, w - 24 * s, h - 4 * s, 9 * s)); }
            g.setFont(ui(sel ? Font.BOLD : Font.PLAIN, 14)); g.setColor(sel ? ACCENT : TEXT);
            Skin.words(g, name, 24 * s, 0, h);
        }
    }

    /** Page body that always fits the window's width (only scrolls vertically). */
    static final class TrackWidth extends JPanel implements javax.swing.Scrollable {
        TrackWidth() { super(new BorderLayout()); }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle r, int o, int dir) { return 18; }
        public int getScrollableBlockIncrement(Rectangle r, int o, int dir) { return Math.max(18, r.height - 40); }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() { return false; }
    }

    /** A white rounded card with rows. */
    final class Card extends JPanel {
        /** Width of a row (text and control together) when the window is as narrow as it can be. */
        final int ROOM = Skin.px(510);
        int row = 0;
        private JLabel title = null;
        @Override public void setVisible(boolean v) { super.setVisible(v); if (title != null) title.setVisible(v); }
        Card(JPanel page, String heading) {
            super(new GridBagLayout());
            setOpaque(false);
            setBorder(Skin.pad(6, 16, 6, 16));
            setAlignmentX(Component.LEFT_ALIGNMENT);
            if (heading != null) {
                JLabel h = new JLabel(heading);
                h.setFont(Skin.title(14));
                h.setForeground(TEXT);
                h.setAlignmentX(Component.LEFT_ALIGNMENT);
                h.setBorder(Skin.pad(16, 4, 7, 0));
                page.add(title = h);
            }
            else if (page.getComponentCount() > 0) page.add(Box.createVerticalStrut(Skin.px(10)));
            page.add(this);
        }
        @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); }
        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(CARD);
            g.fill(Skin.box(0, 0, getWidth(), getHeight(), 12 * Skin.S));
            g.dispose();
        }

        /** label (+ grey note) on the left, control on the right. */
        <T extends JComponent> T add(String label, String note, T control) {
            if (row > 0) {
                JPanel sep = new JPanel(null); sep.setBackground(LINE); sep.setPreferredSize(new Dimension(1, 1)); sep.setMinimumSize(new Dimension(1, 1));
                GridBagConstraints s = gbc(0, row++); s.gridwidth = 2; s.fill = GridBagConstraints.HORIZONTAL; s.insets = new Insets(0, 0, 0, 0);
                super.add(sep, s);
            }
            JPanel left = new JPanel();
            left.setOpaque(false);
            left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
            int room = ROOM - Skin.px(24) - control.getPreferredSize().width;                                  // in HTML "1px" is 1.3 pixels
            JLabel l = new JLabel(label);
            l.setFont(ui(Font.PLAIN, 14)); l.setForeground(TEXT);
            if (l.getPreferredSize().width > room - 6) l.setText("<html><div style='width:" + (int) ((room - 6) / 1.3) + "px'>" + label + "</div></html>");
            left.add(l);
            if (note != null) {
                JLabel n = new JLabel("<html><div style='width:" + Math.min((int) (Skin.px(330) / 1.3), (int) (room / 1.3)) + "px'>" + note + "</div></html>");
                n.setFont(ui(Font.PLAIN, 12)); n.setForeground(MUTED);
                n.setBorder(Skin.pad(1, 0, 0, 0));
                left.add(n);
            }
            GridBagConstraints a = gbc(0, row); a.weightx = 1; a.fill = GridBagConstraints.HORIZONTAL; a.insets = new Insets(Skin.px(9), 0, Skin.px(9), Skin.px(16));
            JPanel line = new JPanel(new GridBagLayout());                                       // every row divides its width by itself, a wide control elsewhere does not squeeze this text
            line.setOpaque(false);
            line.add(left, a);
            control.setMinimumSize(control.getPreferredSize());
            left.setMinimumSize(new Dimension(Skin.px(140), left.getPreferredSize().height));
            GridBagConstraints b = gbc(1, row); b.anchor = GridBagConstraints.EAST; b.insets = new Insets(Skin.px(8), 0, Skin.px(8), 0);
            line.add(control, b);
            GridBagConstraints w = gbc(0, row++); w.gridwidth = 2; w.weightx = 1; w.fill = GridBagConstraints.HORIZONTAL;
            super.add(line, w);
            return control;
        }


        void full(JComponent c) {
            GridBagConstraints a = gbc(0, row++); a.gridwidth = 2; a.weightx = 1; a.fill = GridBagConstraints.HORIZONTAL; a.insets = new Insets(4, 0, 8, 0);
            super.add(c, a);
        }
    }

    static GridBagConstraints gbc(int x, int y) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = x; g.gridy = y; g.anchor = GridBagConstraints.WEST;
        return g;
    }

    // ------------------------------------------------------------------ controls (each registers its key)

    private void reg(String key, Supplier<String> get, Runnable reset) {
        values.put(key, get);
        resetters.put(key, reset);
        if (collecting != null) collecting.add(key);
    }

    Toggle toggle(Card c, String key, String label, String note) {
        final Toggle t = new Toggle(Cfg.on(key));
        reg(key, () -> Boolean.toString(t.on), () -> t.set("true".equalsIgnoreCase(Cfg.DEFAULTS.get(key))));
        return c.add(label, note, t);
    }

    JSpinner number(Card c, String key, String label, String note, double min, double max, double step) {
        boolean dbl = step < 1;
        double v = Math.max(min, Math.min(max, Cfg.d(key)));
        final JSpinner s = new JSpinner(dbl ? new SpinnerNumberModel(v, min, max, step) : new SpinnerNumberModel((int) Math.round(v), (int) min, (int) max, (int) step));
        s.setPreferredSize(Skin.size(96, 30));
        s.setFont(ui(Font.PLAIN, 13));
        Light.spinner(s);
        s.addChangeListener(e -> changed());
        reg(key, () -> { Object o = s.getValue(); return dbl ? String.valueOf(Math.round(((Number) o).doubleValue() * 100) / 100.0) : String.valueOf(((Number) o).intValue()); },
            () -> { try { double dv = Double.parseDouble(Cfg.DEFAULTS.get(key)); s.setValue(dbl ? (Object) dv : (Object) (int) Math.round(dv)); } catch (Exception e) { } });
        return c.add(label, note, s);
    }


    JComboBox<String> combo(Card c, String key, String label, String note, String[] shown, String[] stored, boolean editable) {
        final JComboBox<String> b = new JComboBox<String>(stored == null ? shown : shown);
        b.setEditable(editable);
        b.setFont(ui(Font.PLAIN, 13));
        Light.combo(b);
        b.setPreferredSize(Skin.size(220, 30));
        String cur = Cfg.get(key);
        int idx = stored == null ? -1 : Arrays.asList(stored).indexOf(cur);
        if (idx >= 0) b.setSelectedIndex(idx); else b.setSelectedItem(cur);
        b.addActionListener(e -> changed());
        reg(key, () -> {
            int i = b.getSelectedIndex();
            if (stored != null && i >= 0 && i < stored.length && !editable) return stored[i];
            Object o = b.isEditable() ? b.getEditor().getItem() : b.getSelectedItem();
            return o == null ? "" : o.toString();
        }, () -> { String dv = Cfg.DEFAULTS.get(key); int i = stored == null ? -1 : Arrays.asList(stored).indexOf(dv); if (i >= 0) b.setSelectedIndex(i); else b.setSelectedItem(dv); });
        return c.add(label, note, b);
    }





    /** Two-or-more option segmented control stored as one key. */
    Segmented segmented(Card c, String key, String label, String note, String[] shown, String[] stored) {
        final Segmented s = new Segmented(shown, Math.max(0, Arrays.asList(stored).indexOf(Cfg.get(key))));
        reg(key, () -> stored[s.sel], () -> s.set(Math.max(0, Arrays.asList(stored).indexOf(Cfg.DEFAULTS.get(key)))));
        return c.add(label, note, s);
    }

    class Toggle extends JComponent {
        boolean on;
        Toggle(boolean on) {
            this.on = on;
            setPreferredSize(Skin.size(36, 26));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() { @Override public void mousePressed(MouseEvent e) { set(!Toggle.this.on); changed(); } });
        }
        void set(boolean v) { on = v; repaint(); }
        @Override protected void paintComponent(Graphics g0) { Graphics2D g = Skin.pen(g0); Skin.toggle(g, on, getWidth(), getHeight() / 2.0); g.dispose(); }
    }


    final class Segmented extends JComponent {
        final String[] labels;
        int sel;
        Segmented(String[] said, int sel) {
            this.labels = said; this.sel = sel;
            int wide = Skin.px(52);
            for (String s : labels) wide = Math.max(wide, getFontMetrics(ui(Font.BOLD, 13)).stringWidth(s));
            setPreferredSize(new Dimension(labels.length * (wide + Skin.px(24)), Skin.px(32)));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) { set(Math.min(Segmented.this.labels.length - 1, e.getX() * Segmented.this.labels.length / Math.max(1, getWidth()))); changed(); }
            });
        }
        void set(int i) { sel = i; repaint(); }
        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = Skin.pen(g0);
            double w = getWidth(), h = getHeight(), n = labels.length, cw = w / n, e = 3 * Skin.S;
            g.setColor(Color.WHITE); g.fill(Skin.box(0, 0, w, h, 9 * Skin.S));
            g.setColor(ACCENT); g.fill(Skin.box(sel * cw + e, e, cw - 2 * e, h - 2 * e, 7 * Skin.S));
            for (int i = 0; i < n; i++) {
                g.setFont(ui(i == sel ? Font.BOLD : Font.PLAIN, 13)); g.setColor(i == sel ? Color.WHITE : TEXT);
                Skin.words(g, labels[i], i * cw + (cw - g.getFontMetrics().stringWidth(labels[i])) / 2, 0, h);
            }
            g.dispose();
        }
    }

    static JButton flatButton(String text, final boolean primary) {
        JButton b = new JButton(text) {
            boolean hover;
            {
                setContentAreaFilled(false); setFocusPainted(false); setBorderPainted(false);
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                    @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
                });
            }
            @Override protected void paintComponent(Graphics g0) {
                Graphics2D g = Skin.pen(g0); double r = Math.min(getHeight(), Skin.px(36)) / 2.0;
                g.setColor(!isEnabled() ? LINE : primary ? hover ? ACCENT_DARK : ACCENT : hover ? LINE : Color.WHITE); g.fill(Skin.box(0, 0, getWidth(), getHeight(), r));
                g.dispose();
                super.paintComponent(g0);
            }
        };
        b.setFont(ui(Font.BOLD, 13));
        b.setForeground(primary ? Color.WHITE : TEXT);
        b.setBorder(Skin.pad(6, 15, 7, 15));
        return b;
    }

    // ------------------------------------------------------------------ live caption preview


    // ------------------------------------------------------------------ the pages





    private void buildLifePage() {
        JPanel p = page("Mood & play", "Mood & play", "How Mira feels and what you two can do together.");
        Card a = new Card(p, null);
        toggle(a, "Life", "Mood, boredom and affection", "They change what she likes to do");
        number(a, "LonelyMinutes", "Comes looking for you after", "Minutes without any attention", 1, 240, 1);
        Card i = new Card(p, "Together");
        toggle(i, "PokeReact", "Pats and pokes", "Hold the mouse on her head to pat her, click her body to poke her. Too many pokes make her sulk");
        toggle(i, "PetHearts", "Hearts while you pat her", null);
        toggle(i, "Cookies", "Cookies", "Feed her by hand, or steal the cookie back");
        toggle(i, "CookieBank", "Cookie savings", "Counts the cookies you win from each other");
        toggle(i, "Wishes", "Wishes", "Now and then a small bubble shows what she would like. She is happiest when she gets it");
        toggle(i, "ToysAlone", "Plays with toys on her own", "Now and then she picks up a toy that lies around");
        toggle(i, "Diary", "Diary", "Pats, cookies, toys and wins of the day. It stays on this PC");
        toggle(i, "Replay", "Keep the last 10 seconds", "So you can save what she just did as a GIF. Only Mira is in it, never your desktop");
        Card w = new Card(p, "On her own");
        toggle(w, "SitInWindows", "Sits on your windows", "She rides along when you move them");
        toggle(w, "SitOnUi", "Sits on things in big windows", "She looks for edges to sit on. Nothing on your screen is saved or sent");
        toggle(w, "MusicDance", "Dances to your music", "She hears how loud it is, nothing is recorded");
        toggle(w, "Lonely", "Dances by herself sometimes", null);
        toggle(w, "LockRest", "Rests while the PC is locked", null);
        Card q = new Card(p, "In focus mode");
        toggle(q, "FocusSight", "Keeps clear of what you work on", "She looks at the bottom edge of the screen and sits where you need it least. Nothing is saved or sent, and private windows are never looked at");
        Card s = new Card(p, "Sulking");
        number(s, "SulkThrows", "Throws until she sulks", "Then she avoids the mouse for a while", 1, 50, 1);
        number(s, "SulkWindowSeconds", "Within this many seconds", null, 10, 3600, 10);
        number(s, "SulkSeconds", "Seconds she stays angry", "Pats cheer her up sooner", 5, 3600, 5);
    }

    private void buildDayPage() {
        JPanel p = page("Day & weather", "Day & weather", "What time it is and what it is like outside, and what she makes of it.");
        Card a = new Card(p, null);
        toggle(a, "TimeOfDay", "Knows what time it is", "Lively by day, sleepy at night. She says good morning and reminds you of a break");
        Card w = new Card(p, "Outside");
        toggle(w, "Weather", "Knows the weather", "An umbrella when it rains, snowflakes when it snows. She asks open-meteo.com about your city every 45 minutes, nothing else is sent");
        final JTextField city = Light.field(new JTextField(Cfg.get("WeatherCity"), 16)); city.setFont(ui(Font.PLAIN, 13));
        reg("WeatherCity", () -> city.getText().trim(), () -> city.setText(""));
        w.add("City", "Leave it empty and she goes by the region set in Windows", city);
        final JLabel now = new JLabel(Weather.words()); now.setFont(ui(Font.PLAIN, 13)); now.setForeground(MUTED); now.setBorder(Skin.pad(6, 2, 6, 2)); w.full(now);
        final Runnable again = () -> SwingUtilities.invokeLater(() -> now.setText(Weather.words())); Weather.watcher = again;
        d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { if (Weather.watcher == again) Weather.watcher = null; } });
    }

    private void buildSoundPage() {
        JPanel p = page("Sound", "Sound", "Which sounds you want to hear.");
        toggle(new Card(p, null), "@Sounds", "All sounds", "Turn this off and she is completely silent");
        Card a = new Card(p, "One by one");
        toggle(a, AudioOut.PLAY, "Toys and games", "Bouncing, popping, clapping");
        toggle(a, AudioOut.SNACKS, "Snacks", "Small bites and sips");
        toggle(a, AudioOut.FIREWORKS, "Fireworks", null);
        toggle(a, AudioOut.BELL, "Reminder bell", "Rings before a reminder and when focus time is over");
        new Plugs(this, p);
    }

    static final String REMIND = "Reminders";
    private void buildRemindPage() {
        JPanel p = page(REMIND, REMIND, "She tells you when it is time.");
        Card a = new Card(p, null);
        final JTextField what = Light.field(new JTextField(16)); what.setFont(ui(Font.PLAIN, 13));
        final JSpinner in = Light.spinner(sized(new JSpinner(new SpinnerNumberModel(30, 1, 1440, 5)), 80));
        final Runnable add = () -> {
            Reminders.Item i = new Reminders.Item(); i.what = what.getText().trim(); i.due = Reminders.now() + ((Number) in.getValue()).intValue() * 60000L;
            Reminders.add(i); what.setText("");
        };
        what.addActionListener(e -> add.run());
        a.add("Remind me to", null, what);
        a.add("In how many minutes", null, in);
        a.add("A card pops up when it is time", null, new Skin.Pill("Add reminder", true, add));
        Card k = new Card(p, "Coming up");
        k.full(new Kept());
    }
    private static JSpinner sized(JSpinner s, int w) { s.setPreferredSize(Skin.size(w, 30)); s.setFont(ui(Font.PLAIN, 13)); return s; }

    /** What is still to come; each with a button that takes it away. */
    private final class Kept extends JPanel {
        Kept() {
            setOpaque(false);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            final Runnable again = () -> SwingUtilities.invokeLater(this::rebuild);
            Reminders.watcher = again;
            d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { if (Reminders.watcher == again) Reminders.watcher = null; } });
            rebuild();
        }
        private void rebuild() {
            removeAll();
            for (final Reminders.Item i : Reminders.list()) {
                JPanel row = new JPanel(new BorderLayout(Skin.px(10), 0));
                row.setOpaque(false); row.setBorder(Skin.pad(4, 2, 4, 2)); row.setAlignmentX(Component.LEFT_ALIGNMENT);
                JLabel what = new JLabel(Skin.wrap(Skin.esc(i.what.isEmpty() ? "Reminder" : i.what), 260)), when = new JLabel(Reminders.when(i.due));
                what.setFont(ui(Font.PLAIN, 14)); what.setForeground(TEXT); when.setFont(ui(Font.PLAIN, 12)); when.setForeground(MUTED);
                JPanel words = new JPanel(new BorderLayout()); words.setOpaque(false); words.add(what, BorderLayout.CENTER); words.add(when, BorderLayout.SOUTH);
                row.add(words, BorderLayout.CENTER);
                row.add(new Skin.Pill("Delete", false, () -> Reminders.remove(i)), BorderLayout.EAST);
                row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
                add(row);
            }
            if (getComponentCount() == 0) { JLabel l = new JLabel("Nothing coming up."); l.setFont(ui(Font.PLAIN, 13)); l.setForeground(MUTED); l.setBorder(Skin.pad(6, 2, 6, 2)); add(l); }
            revalidate(); repaint();
        }
    }

    private void buildEnginePage() {
        JPanel p = page("General", "General", "Size, movement and where Mira may go.");
        Card a = new Card(p, "Mira");
        number(a, "@Scaling", "Size", "She comes back in the new size after you save", 0.5, 4, 0.1);
        segmented(a, "@ActivityLevel", "Liveliness", "How often she thinks of something new to do", new String[]{"Calm", "Normal", "Lively"}, new String[]{"calm", "normal", "active"});
        toggle(a, "Smooth", "Smooth movement", "As smooth as your screen allows, a little less on battery");
        Card b = new Card(p, "On the desktop");
        toggle(b, "HideFullscreen", "Hides during full-screen videos", "She slips off the screen and peeks back in when you are done. Games and slideshows too");
        toggle(b, "@Throwing", "Carries windows away", "Now and then she grabs a window and throws it. The tray menu brings it back");
        String[][] sc = Screens.choices();
        combo(b, "StayOn", "Screen", "She walks back when you drop her on another one", sc[0], sc[1], false);
        toggle(b, "@Multiscreen", "Walks to other screens", null);
        if (Gate.exe() != null) toggle(b, "Autostart", "Starts with Windows", null);
        toggle(b, "@RememberPositions", "Starts where you left her", null);
        toggle(b, "@ClickThrough", "Clicks go through her", "You cannot touch her then. Turn it off again from the tray icon");
        Card v = new Card(p, "About");
        v.add("Mira " + Updater.VERSION, null, new Skin.Pill("Check for updates", false, () -> new Thread(() -> Updater.check(true), "MiraUpdate").start()));
        toggle(v, "UpdateCheck", "Tells you about new versions", "You decide when she updates");
    }
}
