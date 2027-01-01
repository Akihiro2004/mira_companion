package mira.pet;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;

/** The little bar of advanced mode: write to her, talk to her, stop her. Her face opens what was said. Only used on the event thread, except the static parts. */
final class Bar {
    private static final Logger log = Logger.getLogger(Bar.class.getName());
    private static volatile Bar there;
    static void open() { SwingUtilities.invokeLater(() -> { if (there == null && Advanced.on()) try { there = new Bar(); } catch (Throwable t) { log.log(Level.WARNING, "bar", t); } }); }
    static void close() { SwingUtilities.invokeLater(() -> { Bar b = there; there = null; if (b != null) b.ends(); }); }
    static void changed() { SwingUtilities.invokeLater(() -> { Bar b = there; if (b != null) b.looks(); }); }
    /** Where its paper is on the screen, or null. */
    static Rectangle place() { Bar b = there; return b == null || !b.w.isVisible() ? null : b.paper(); }
    /** For the tests. */
    static Bar get() { return there; }

    private static final int WIDE = 372, HIGH = 46, TALK = 250;
    private static final String MIC = "#R 9 3.4 6 10.6 3;-M 5.8 11.4 C 5.8 19.4 18.2 19.4 18.2 11.4;-M 12 17.4 L 12 20.6;-M 9 20.6 L 15 20.6", SEND = "-M 12 18.6 L 12 5.8;-M 6.6 11 L 12 5.6 L 17.4 11", HALT = ".R 7.2 7.2 9.6 9.6 2";

    final JDialog w; final JTextField text; final JComponent mic, send; private final JPanel all; private final Timer clock; private JScrollPane talk; private JTextPane page; private int shown;
    private volatile Voice voice; private String heard = "", tells; private long tellsUntil; private int loads = -1;

    private Bar() {
        w = new JDialog((Window) null, "Mira"); w.setUndecorated(true); w.getRootPane().setWindowDecorationStyle(javax.swing.JRootPane.NONE); w.setAlwaysOnTop(true); w.setAutoRequestFocus(false); try { w.setType(Window.Type.UTILITY); } catch (Throwable t) { }
        Skin.Card card = new Skin.Card(new BorderLayout(), 0); card.radius = 23; all = card;
        text = new JTextField() {
            @Override protected void paintComponent(Graphics g0) { super.paintComponent(g0); if (!getText().isEmpty()) return; Graphics2D g = Skin.pen(g0); g.setFont(getFont()); g.setColor(heard.isEmpty() ? Skin.SLATE : Skin.NAVY); String s = hint(); java.awt.FontMetrics f = g.getFontMetrics(); while (!heard.isEmpty() && s.length() > 2 && f.stringWidth(s) > getWidth() - 4) s = "…" + s.substring(2); Skin.words(g, Skin.Press.fit(s, f, getWidth() - 4), 1, 0, getHeight()); g.dispose(); }
        };
        text.setUI(new javax.swing.plaf.basic.BasicTextFieldUI()); text.setBorder(null); text.setOpaque(false); text.setFont(Settings.ui(Font.PLAIN, 14.5f)); text.setForeground(Skin.NAVY); text.setCaretColor(Skin.RIBBON_DARK); text.setSelectionColor(Skin.BLUSH); text.setSelectedTextColor(Skin.NAVY);
        text.getAccessibleContext().setAccessibleName("Write to Mira"); text.addActionListener(e -> sends());
        text.addKeyListener(new KeyAdapter() { @Override public void keyPressed(KeyEvent e) { if (e.getKeyCode() == KeyEvent.VK_ESCAPE) { if (Agent.works()) Agent.stop(); else text.setText(""); } } });
        text.addFocusListener(new FocusAdapter() { @Override public void focusGained(FocusEvent e) { all.repaint(); } @Override public void focusLost(FocusEvent e) { all.repaint(); } });
        text.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() { public void insertUpdate(javax.swing.event.DocumentEvent e) { send.repaint(); } public void removeUpdate(javax.swing.event.DocumentEvent e) { send.repaint(); } public void changedUpdate(javax.swing.event.DocumentEvent e) { } });
        Face face = new Face(); mic = new Round(MIC, "Talk to her. Your voice stays on this PC, only the words go to the AI you chose") { @Override Color ground() { return voice != null ? Skin.RIBBON : null; } @Override void press() { listens(); } @Override void under(Graphics2D g, double x, double y, double r) { Voice v = voice; if (v != null && loads < 0) { double q = Math.min(1, v.level * 9) * 4 * Skin.S; g.setColor(Skin.BLUSH); g.fill(new Ellipse2D.Double(x - r - q, y - r - q, 2 * (r + q), 2 * (r + q))); } } };
        send = new Round(SEND, null) { @Override String icon() { return halts() ? HALT : SEND; } @Override Color ground() { return halts() || !text.getText().trim().isEmpty() ? Skin.RIBBON : null; } @Override void press() { if (halts()) Agent.stop(); else sends(); } };
        Round cross = new Round(Skin.CROSS, Advanced.STOP) { @Override void press() { Advanced.stop(); } };
        JPanel row = clear(new BorderLayout(Skin.px(8), 0)), right = clear(new java.awt.GridLayout(1, 3, Skin.px(2), 0)); right.add(mic); right.add(send); right.add(cross); row.add(face, BorderLayout.WEST); row.add(text, BorderLayout.CENTER); row.add(right, BorderLayout.EAST); row.setPreferredSize(Skin.size(WIDE, HIGH)); row.setBorder(Skin.pad(0, 7, 0, 7));
        all.add(row, BorderLayout.NORTH); w.setContentPane(all); Skin.clear(w); w.pack();
        Hold h = new Hold(); for (JComponent c : new JComponent[]{all, row, face}) { c.addMouseListener(h); c.addMouseMotionListener(h); }
        put(); looks(); w.setVisible(true);
        clock = new Timer(300, e -> tick()); clock.start();
    }
    private static JPanel clear(java.awt.LayoutManager l) { JPanel p = new JPanel(l); p.setOpaque(false); return p; }
    private Rectangle paper() { Rectangle r = ((Skin.Card) all).paper(); r.translate(w.getX(), w.getY()); return r; }
    private boolean halts() { return Agent.works() && text.getText().trim().isEmpty(); }

    /** What stands in the empty field. */
    private String hint() {
        if (tells != null && System.currentTimeMillis() < tellsUntil) return tells; if (loads >= 0) return "Getting her ears ready, " + loads + "%"; if (!heard.isEmpty()) return heard;
        String s = Agent.state(); if (s != null) return s.equals("Your turn") ? "You have the mouse, she waits" : s + "…"; return voice != null ? "Listening…" : "Ask Mira anything";
    }
    private void tells(String s) { tells = s; tellsUntil = System.currentTimeMillis() + 6000; text.repaint(); }

    private int beat;
    private void tick() {
        boolean film = Cinema.on(); if (w.isVisible() == film) w.setVisible(!film); if (film) return;
        if (++beat % 10 == 0 && !w.isAlwaysOnTop()) w.setAlwaysOnTop(true); if (voice != null) mic.repaint(); if (tells != null && System.currentTimeMillis() > tellsUntil) { tells = null; text.repaint(); }
    }
    private void looks() { text.repaint(); send.repaint(); send.setToolTipText(Skin.wrap(Agent.works() ? "Stop her. Esc does the same" : "Send", 250)); mic.repaint(); if (talk != null) tellsAll(); }
    private void sends() { String s = text.getText().trim(); if (s.isEmpty()) return; text.setText(""); Agent.hear(s); }
    private void ends() { clock.stop(); Voice v = voice; voice = null; if (v != null) v.stop(); Agent.ears(false); w.dispose(); }

    // ------------------------------------------------------------------ talking

    private void listens() {
        if (voice != null) { voice.stop(); voice = null; heard = ""; Agent.ears(false); looks(); return; } if (loads >= 0) return; final String lang = Cfg.get("VoiceLanguage"); int i = java.util.Arrays.asList(Voice.CODES).indexOf(lang);
        if (Voice.has(lang)) { hears(lang); return; }
        final Toast[] t = {null}; t[0] = Toast.card("Give Mira ears?", "To understand " + (i < 0 ? lang : Voice.NAMES[i]) + " she needs a voice file, about 40 MB. It stays on this PC, and so does your voice: only the words go to the AI you chose.", "Another language? Choose it in the settings.", new String[]{"Download", "Not now", "Settings"}, k -> {
            t[0].shut(); if (k == 2) Settings.open(Settings.ADVANCED); if (k != 0 || there != this) return; loads = 0; looks();
            Thread h = new Thread(() -> { String wrong = null; try { Voice.fetch(lang, p -> SwingUtilities.invokeLater(() -> { if (p != loads && loads >= 0) { loads = p; text.repaint(); } })); } catch (Throwable e) { log.log(Level.WARNING, "voice file", e); wrong = "The download did not work. Is the internet on?"; }
                final String w = wrong; SwingUtilities.invokeLater(() -> { loads = -1; if (there != this) return; if (w != null) tells(w); else hears(lang); looks(); }); }, "MiraEars"); h.setDaemon(true); h.start();
        }); t[0].touch = 1;
    }
    private void hears(String lang) {
        final Voice[] v = {null}; heard = "";
        v[0] = new Voice(lang, s -> SwingUtilities.invokeLater(() -> { if (voice == v[0]) { heard = s; Agent.ears(!s.trim().isEmpty()); text.repaint(); } }), s -> SwingUtilities.invokeLater(() -> { if (voice == v[0]) said(s); }), s -> SwingUtilities.invokeLater(() -> { if (voice == v[0]) ear(s); }), wrong -> SwingUtilities.invokeLater(() -> { if (voice != v[0]) return; voice = null; heard = ""; Agent.ears(false); if (wrong != null && !wrong.isEmpty()) { tells("No microphone"); deaf("Mira can't hear you", wrong); } looks(); }));
        voice = v[0]; looks();
    }
    private void ear(String s) { if (!s.startsWith("?")) tells("Listening with " + (s.isEmpty() ? "another microphone" : s)); else deaf("It is completely silent", "Nothing at all comes from " + (s.length() > 1 ? "\"" + s.substring(1) + "\"" : "your microphone") + ". It may be muted, or it is the wrong one."); }
    private static void deaf(String title, String what) { final Toast[] t = {null}; t[0] = Toast.card(title, what, null, new String[]{"Choose microphone", "Okay"}, k -> { t[0].shut(); if (k == 0) Settings.open("Sound"); }); t[0].touch = 1; }
    /** While she works, only what is meant for her counts: her name or a word to stop. */
    private void said(String s) { heard = ""; Agent.ears(false); if (s.replaceAll("[^\\p{L}\\p{N}]", "").length() < 2) return; if (Agent.works() && !Agent.stops(s) && !s.toLowerCase().contains("mira")) { tells("Say Mira or stop if you mean her"); return; } Agent.hear(s); }

    // ------------------------------------------------------------------ what was said

    private void opens() {
        if (talk != null) { all.remove(talk); talk = null; page = null; } else {
            page = new JTextPane(); page.setUI(new javax.swing.plaf.basic.BasicTextPaneUI()); page.setEditable(false); page.setBackground(Skin.PAPER); page.setBorder(Skin.pad(4, 18, 14, 14)); page.setSelectionColor(Skin.BLUSH); page.setSelectedTextColor(Skin.NAVY); page.setCursor(Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR));
            talk = Light.scroll(new JScrollPane(page, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER), Skin.PAPER); talk.setPreferredSize(Skin.size(WIDE, TALK)); talk.getVerticalScrollBar().setUnitIncrement(Skin.px(16)); all.add(talk, BorderLayout.CENTER); shown = -1; tellsAll();
        }
        Point p = w.getLocation(); w.pack(); w.setLocation(p); stays(); all.revalidate(); all.repaint();
    }
    private void tellsAll() {
        List<String[]> l; synchronized (Agent.talk) { l = new ArrayList<String[]>(Agent.talk); } int sum = java.util.Arrays.deepHashCode(l.toArray()); if (sum == shown) return; shown = sum; page.setText(""); javax.swing.text.StyledDocument d = page.getStyledDocument(); String was = "";
        try {
            for (String[] s : l) { if (s[0].equals("note")) continue; boolean she = s[0].equals("mira"); if (!s[0].equals(was)) d.insertString(d.getLength(), (d.getLength() > 0 ? "\n" : "") + (she ? "Mira" : "You") + "\n", style(she ? Skin.RIBBON : Skin.SLATE, 12.5f, true)); d.insertString(d.getLength(), s[1] + "\n", style(Skin.NAVY, 14, false)); was = s[0]; }
            if (d.getLength() == 0) d.insertString(0, "Nothing said yet.\nWhat you write and what she answers stands here until you leave advanced mode.", style(Skin.SLATE, 13.5f, false));
        } catch (javax.swing.text.BadLocationException e) { } page.setCaretPosition(d.getLength());
    }
    private static SimpleAttributeSet style(Color c, float size, boolean name) { SimpleAttributeSet a = new SimpleAttributeSet(); Font f = name ? Skin.title(size) : Settings.ui(Font.PLAIN, size); StyleConstants.setFontFamily(a, f.getFamily()); StyleConstants.setFontSize(a, f.getSize()); StyleConstants.setForeground(a, c); StyleConstants.setSpaceAbove(a, 2); return a; }

    // ------------------------------------------------------------------ its place

    /** Where the user left it, else in the middle at the top of the main screen. */
    private void put() {
        Rectangle a = Screens.all().isEmpty() ? new Rectangle(0, 0, 1280, 720) : Screens.all().get(0).work; int x = a.x + (a.width - w.getWidth()) / 2, y = a.y; String[] s = Cfg.get("BarAt").split(",");
        if (s.length == 2) try { x = Integer.parseInt(s[0].trim()); y = Integer.parseInt(s[1].trim()); } catch (NumberFormatException e) { } w.setLocation(x, y); stays();
    }
    /** Its paper never leaves the screen it is mostly on. */
    private void stays() {
        Rectangle p = paper(), a = null; long most = -1; for (Screens.One o : Screens.all()) { Rectangle i = o.work.intersection(p); long n = i.isEmpty() ? 0 : (long) i.width * i.height; if (n > most) { most = n; a = o.work; } } if (a == null) return; int g = Skin.px(4);
        int x = Math.max(a.x + g, Math.min(a.x + a.width - g - p.width, p.x)), y = Math.max(a.y + g, Math.min(a.y + a.height - g - p.height, p.y)); if (x != p.x || y != p.y) w.setLocation(w.getX() + x - p.x, w.getY() + y - p.y);
    }
    private final class Hold extends MouseAdapter {
        private Point from; private boolean moved;
        @Override public void mousePressed(MouseEvent e) { from = SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), w); moved = false; }
        @Override public void mouseDragged(MouseEvent e) { if (from == null) return; int x = e.getXOnScreen() - from.x, y = e.getYOnScreen() - from.y; if (!moved && Math.abs(x - w.getX()) + Math.abs(y - w.getY()) < 5) return; moved = true; w.setLocation(x, y); }
        @Override public void mouseReleased(MouseEvent e) { if (moved) { stays(); Cfg.setAndStore("BarAt", w.getX() + "," + w.getY()); } else if (e.getComponent() instanceof Face) opens(); from = null; }
    }

    // ------------------------------------------------------------------ its parts

    private final class Face extends JComponent {
        Face() { setPreferredSize(Skin.size(32, HIGH)); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); setToolTipText(Skin.wrap("What was said. Hold it to move the bar", 250)); }
        @Override protected void paintComponent(Graphics g0) { Graphics2D g = Skin.pen(g0); java.awt.image.BufferedImage i = Skin.pic("icon_256", Skin.px(30)); if (i != null) g.drawImage(i, (getWidth() - i.getWidth()) / 2, (getHeight() - i.getHeight()) / 2, null); g.dispose(); }
    }
    private abstract class Round extends Skin.Press {
        private final String icon;
        Round(String icon, String tip) { super(null, tip); this.icon = icon; setPreferredSize(Skin.size(32, HIGH)); addMouseListener(new MouseAdapter() { @Override public void mouseReleased(MouseEvent e) { if (contains(e.getPoint())) press(); } }); }
        abstract void press(); String icon() { return icon; } Color ground() { return null; } void under(Graphics2D g, double x, double y, double r) { }
        @Override void draw(Graphics2D g, int w, int h) { double r = 15 * Skin.S, x = w / 2.0, y = h / 2.0, i = 20 * Skin.S; under(g, x, y, r); Color c = ground(); boolean red = c != null; if (c == null) c = lit(null); else if (over) c = Skin.RIBBON_DARK; if (c != null) { g.setColor(c); g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r)); } Skin.icon(g, icon(), x - i / 2, y - i / 2, i, red ? Color.WHITE : Skin.SLATE, red ? new Color(255, 255, 255, 70) : Skin.PAPER); }
    }
}
