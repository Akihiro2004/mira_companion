package mira.pet;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;

/**
 * Small cards in the bottom-right corner (above the taskbar); they never take the focus.
 * A notice goes away by itself; a card with buttons (see Reminders) stays until it is clicked.
 */
public final class Toast {
    /** The notice there is, and the cards that wait for a click, from the corner upwards. Only used on the event thread. */
    private static Toast notice = null;
    private java.awt.image.BufferedImage picture = null;
    private static final List<Toast> cards = new ArrayList<Toast>();

    /** The file that is dragged out of the card with its picture (always as a copy: it stays where it is), or null. */
    volatile File file = null;
    private volatile boolean dragging = false;
    /** Goes away by itself after a while, but not out of the user's hand. */
    void shutIn(long ms) { Brain.later(ms, () -> { if (dragging) shutIn(4000); else shut(); }); }
    static final class Carried implements java.awt.datatransfer.Transferable {
        final List<File> l; Carried(File f) { l = java.util.Collections.singletonList(f.getAbsoluteFile()); }
        @Override public java.awt.datatransfer.DataFlavor[] getTransferDataFlavors() { return new java.awt.datatransfer.DataFlavor[]{java.awt.datatransfer.DataFlavor.javaFileListFlavor}; }
        @Override public boolean isDataFlavorSupported(java.awt.datatransfer.DataFlavor d) { return d.equals(java.awt.datatransfer.DataFlavor.javaFileListFlavor); }
        @Override public Object getTransferData(java.awt.datatransfer.DataFlavor d) { return l; }
    }
    private void canBeDragged(final JLabel p) {
        p.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        p.addMouseListener(new MouseAdapter() { });                          // a press on the picture is no click on the card
        java.awt.dnd.DragSource.getDefaultDragSource().createDefaultDragGestureRecognizer(p, java.awt.dnd.DnDConstants.ACTION_COPY, e -> {
            File f = file; if (f == null || !f.isFile()) return;
            try {
                dragging = true;
                e.startDrag(java.awt.dnd.DragSource.DefaultCopyDrop, new Carried(f), new java.awt.dnd.DragSourceAdapter() { @Override public void dragDropEnd(java.awt.dnd.DragSourceDropEvent x) { dragging = false; } });
            } catch (Throwable t) { dragging = false; }
        });
    }
    private JWindow w;
    private Timer life, anim;
    private boolean translucent;
    private volatile boolean gone = false;
    /** Which button a click beside the buttons counts as. */
    volatile int touch = 0;
    private int x, y;

    Toast() {}

    /** A notice for 5 seconds; a click closes it. */
    public static void show(final String title, final String text) {
        final Toast t = new Toast();
        SwingUtilities.invokeLater(() -> {
            try {
                if (notice != null) notice.dispose();
                notice = t;
                t.build(title, Skin.wrap(Skin.esc(text), 250), null, null, k -> t.shut());
                t.life = new Timer(5000, e -> t.shut());
                t.life.setRepeats(false);
                t.life.start();
            } catch (Throwable e) { }
        });
    }

    /** Stays until it is clicked: done gets the number of the button (0 for a click anywhere else). {@code text}: words of the user, shown as they are. */
    static Toast card(final String title, final String text, final String small, final String[] buttons, final IntConsumer done) { return card(title, text, small, buttons, null, done); }
    /** {@code picture}: shown above the buttons, or null. */
    static Toast card(final String title, final String text, final String small, final String[] buttons, final java.awt.image.BufferedImage picture, final IntConsumer done) {
        final Toast t = new Toast();
        t.picture = picture;
        SwingUtilities.invokeLater(() -> {
            try {
                if (t.gone) return;
                cards.add(t);
                t.build(title, Skin.wrap(Skin.esc(text), 250), small, buttons, done);
            } catch (Throwable e) { }
        });
        return t;
    }

    private void build(String title, String text, String small, String[] buttons, final IntConsumer done) {
        make(title, text, small, buttons, done);
        fly();
    }

    /** The window with everything in it, not on the screen yet. */
    JWindow make(String title, String text, String small, String[] buttons, final IntConsumer done) {
        w = new JWindow();
        w.setAlwaysOnTop(true);
        w.setFocusableWindowState(false);
        try { w.setType(Window.Type.UTILITY); } catch (Throwable t) { }
        translucent = w.getGraphicsConfiguration().getDevice().isWindowTranslucencySupported(java.awt.GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT);
        if (translucent) w.setBackground(new Color(0, 0, 0, 0));
        boolean ask = buttons != null;
        JPanel card = new Skin.Card(new BorderLayout(), 16);
        JLabel t = new JLabel(title);
        t.setFont(Skin.title(15));
        t.setForeground(Skin.NAVY);
        JLabel s = new JLabel(text);
        s.setFont(Settings.ui(Font.PLAIN, 13.5f));
        s.setForeground(ask ? Skin.NAVY : Skin.SLATE);
        s.setBorder(Skin.pad(2, 0, 0, 0));
        JPanel txt = new JPanel(new BorderLayout());
        txt.setOpaque(false);
        txt.add(t, BorderLayout.NORTH);
        txt.add(s, BorderLayout.CENTER);
        if (ask) {
            JPanel below = new JPanel(new BorderLayout(0, Skin.px(12)));
            below.setOpaque(false);
            below.setBorder(Skin.pad(small == null && picture == null ? 0 : 6, 0, 0, 0));
            JLabel m = new JLabel(small);
            m.setFont(Settings.ui(Font.PLAIN, 12.5f));
            m.setForeground(Skin.SLATE);
            if (picture != null) { JLabel p = new JLabel(new javax.swing.ImageIcon(picture)); p.setHorizontalAlignment(JLabel.LEFT); try { canBeDragged(p); } catch (Throwable x) { } below.add(p, BorderLayout.NORTH); } else if (small != null) below.add(m, BorderLayout.NORTH); else below.add(javax.swing.Box.createVerticalStrut(Skin.px(1)), BorderLayout.NORTH);
            JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            row.setOpaque(false);
            for (int i = 0; i < buttons.length; i++) { final int k = i; row.add(new Skin.Pill(buttons[i], i == 0, () -> done.accept(k))); row.add(javax.swing.Box.createHorizontalStrut(Skin.px(8))); }
            below.add(row, BorderLayout.CENTER);
            txt.add(below, BorderLayout.SOUTH);
        }
        card.add(txt, BorderLayout.CENTER);
        card.addMouseListener(new MouseAdapter() { @Override public void mousePressed(MouseEvent e) { done.accept(touch); } });
        w.setContentPane(card);
        w.pack();
        return w;
    }

    private void fly() {
        place(this);
        w.setLocation(x, y + 30);
        if (translucent) w.setOpacity(0f);
        w.setVisible(true);
        final long start = System.currentTimeMillis();
        anim = new Timer(15, e -> {
            if (w == null) { ((Timer) e.getSource()).stop(); return; }
            float p = Math.min(1f, (System.currentTimeMillis() - start) / 220f), ease = 1 - (1 - p) * (1 - p);
            w.setLocation(x, y + Math.round(30 * (1 - ease)));
            if (translucent) w.setOpacity(ease);
            if (p >= 1f) ((Timer) e.getSource()).stop();
        });
        anim.start();
    }

    /** Where everybody stands: the oldest card in the corner, the others above it, the notice on top. {@code fresh} is still on its way in. */
    private static void place(Toast fresh) {
        Rectangle wa = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        List<Toast> all = new ArrayList<Toast>(cards);
        if (notice != null) all.add(notice);
        int floor = wa.y + wa.height, right = wa.x + wa.width - 4, bottom = floor, wide = 0;
        for (Toast t : all) {
            if (t.w == null) continue;
            int h = t.w.getHeight();
            if (bottom - h < wa.y + 8 && bottom < floor) { right -= wide + 10; bottom = floor; wide = 0; }       // no room above: a new column
            t.x = right - t.w.getWidth(); t.y = bottom - h;
            wide = Math.max(wide, t.w.getWidth());
            bottom -= h + 6;
            if (t != fresh && (t.anim == null || !t.anim.isRunning())) t.w.setLocation(t.x, t.y);
        }
    }

    private void dispose() {
        gone = true;
        if (life != null) life.stop();
        if (anim != null) anim.stop();
        if (w != null) w.dispose();
        w = null;
        cards.remove(this);
        if (notice == this) notice = null;
    }

    /** Takes it away. */
    void shut() { gone = true; SwingUtilities.invokeLater(() -> { dispose(); place(null); }); }
}
