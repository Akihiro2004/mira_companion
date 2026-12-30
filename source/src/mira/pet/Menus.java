package mira.pet;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.KeyStroke;
import javax.swing.MenuElement;
import javax.swing.MenuSelectionManager;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.plaf.basic.BasicPopupMenuUI;

/** The windows of her two menus (MenuPanel draws the right-click one), and "click anywhere else to close". */
public final class Menus {
    private Menus() {}

    static Font font() { return Settings.ui(Font.PLAIN, 13); }

    // ------------------------------------------------------------------ right-click menu

    private static final class Clear extends BasicPopupMenuUI {
        /** Round corners and a shadow need a window one can see through. */
        @Override public javax.swing.Popup getPopup(JPopupMenu p, int x, int y) {
            javax.swing.Popup r = super.getPopup(p, x, y); Window w = SwingUtilities.getWindowAncestor(p);
            if (w != null) Skin.clear(w);
            return r;
        }
    }

    /** The popup shows nothing of its own, is looked at again every second, and closes on a click anywhere outside it. */
    static void prepareMascotPopup(final JPopupMenu popup, final Runnable look, final Runnable close) {
        final Timer live = new Timer(1000, e -> look.run());
        popup.setUI(new Clear());
        popup.setOpaque(false);
        popup.setBorder(new javax.swing.border.EmptyBorder(0, 0, 0, 0));                  // null would bring the line of Windows back
        popup.addPopupMenuListener(new PopupMenuListener() {
            ClickAway watch;
            private void over() { if (watch != null) watch.stop(); live.stop(); }
            @Override public void popupMenuWillBecomeVisible(PopupMenuEvent e) { watch = new ClickAway(Menus::openPopupBounds, close); live.start(); }
            @Override public void popupMenuWillBecomeInvisible(PopupMenuEvent e) { over(); }
            @Override public void popupMenuCanceled(PopupMenuEvent e) { over(); }
        });
    }

    /** Screen rectangles of every popup menu that is open right now. */
    private static List<Rectangle> openPopupBounds() {
        List<Rectangle> out = new ArrayList<Rectangle>();
        for (MenuElement el : MenuSelectionManager.defaultManager().getSelectedPath()) {
            Component c = el.getComponent();
            if (c instanceof JPopupMenu && c.isShowing()) out.add(new Rectangle(c.getLocationOnScreen(), c.getSize()));
        }
        return out;
    }

    // ------------------------------------------------------------------ tray menu

    /** This line is the button that stands out. */
    public static final String MAIN = "Turn off focus";
    /** The menu of the tray icon: the same card, one line for each; what has nothing to run is grey. */
    public static JDialog trayForm(java.awt.Frame owner, String[] names, final Runnable[] acts) {
        final JDialog form = new JDialog(owner, false);
        final Runnable close = () -> { MenuSelectionManager.defaultManager().clearSelectedPath(); form.dispose(); };
        JPanel card = new Skin.Card(new GridLayout(0, 1), 6);
        for (int i = 0; i < names.length; i++) {
            final Runnable act = acts[i]; final String name = names[i];
            if (name.equals(MAIN)) { JPanel p = new JPanel(new BorderLayout()); p.setOpaque(false); p.setBorder(Skin.pad(2, 4, 2, 4)); p.add(new Skin.Pill(name, true, () -> { close.run(); act.run(); })); card.add(p); continue; }
            JComponent r = new Skin.Press(() -> { close.run(); act.run(); }, null) {
                @Override boolean able() { return act != null; }
                @Override void draw(Graphics2D g, int w, int h) {
                    if (over && able()) { g.setColor(lit(null)); g.fill(Skin.box(0, 1, w, h - 2, 9 * Skin.S)); }
                    g.setFont(font()); g.setColor(able() ? Skin.NAVY : Skin.FAINT); Skin.words(g, name, Skin.px(14), 0, h);
                }
            };
            r.setPreferredSize(Skin.size(200, 36)); card.add(r);
        }
        form.setUndecorated(true);
        form.getRootPane().setWindowDecorationStyle(javax.swing.JRootPane.NONE);
        form.setContentPane(card);
        Skin.clear(form);
        form.setAlwaysOnTop(true);
        form.pack();
        form.getRootPane().registerKeyboardAction(e -> close.run(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        form.addWindowListener(new java.awt.event.WindowAdapter() {
            ClickAway watch;
            @Override public void windowOpened(java.awt.event.WindowEvent e) { watch = new ClickAway(() -> Collections.singletonList(form.getBounds()), close); }
            @Override public void windowClosed(java.awt.event.WindowEvent e) { if (watch != null) watch.stop(); }
        });
        return form;
    }

    // ------------------------------------------------------------------ the mouse buttons, wherever the mouse is

    interface Keys extends com.sun.jna.Library {
        Keys I = com.sun.jna.Native.load("user32", Keys.class);
        int GetSystemMetrics(int index); short GetAsyncKeyState(int key);
    }
    /** Test hooks: they replace the real mouse button state / pointer position. */
    static volatile Boolean mockDown = null;
    static volatile Point mockPoint = null;

    /** Is this one key held down (whatever program is in front)? */
    static boolean down(int key) { try { return (Keys.I.GetAsyncKeyState(key) & 0x8000) != 0; } catch (Throwable t) { return false; } }
    /** The button one takes things with, and the other one (Windows can have them the other way round). */
    static boolean button(boolean second) { try { return down(second != (Keys.I.GetSystemMetrics(23) != 0) ? 0x02 : 0x01); } catch (Throwable t) { return false; } }
    static boolean anyButtonDown() { return mockDown != null ? mockDown : down(0x01) || down(0x02) || down(0x04); }

    /** A press outside every given rectangle closes the menu (works on the desktop and in other programs too). */
    private static final class ClickAway {
        final Timer timer;
        boolean wasDown = anyButtonDown();
        ClickAway(final Supplier<List<Rectangle>> inside, final Runnable close) {
            timer = new Timer(35, null);
            timer.addActionListener(e -> {
                boolean down = anyButtonDown();
                if (down && !wasDown) {
                    PointerInfo pi = mockPoint != null ? null : MouseInfo.getPointerInfo();
                    Point p = mockPoint != null ? mockPoint : pi == null ? null : pi.getLocation();
                    boolean hit = p == null;
                    if (p != null) for (Rectangle r : inside.get()) hit |= r.contains(p);
                    if (!hit) { stop(); close.run(); return; }
                }
                wasDown = down;
            });
            timer.start();
        }
        void stop() { timer.stop(); }
    }
}
