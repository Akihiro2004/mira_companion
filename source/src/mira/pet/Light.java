package mira.pet;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicComboPopup;
import javax.swing.plaf.basic.BasicFormattedTextFieldUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicScrollPaneUI;
import javax.swing.plaf.basic.BasicSliderUI;
import javax.swing.plaf.basic.BasicSpinnerUI;
import javax.swing.plaf.basic.BasicTextAreaUI;
import javax.swing.plaf.basic.BasicTextFieldUI;
import javax.swing.plaf.basic.ComboPopup;
import javax.swing.text.JTextComponent;

/** Light look for the controls in our own windows, whatever the pet's theme is (its dark theme paints them black). */
final class Light {
    private Light() {}

    static final Color EDGE = Skin.LILAC, PICK = Skin.BLUSH, GROOVE = Skin.LILAC;

    private static void colours(JTextComponent f) {
        f.setOpaque(true);
        f.setBackground(Color.WHITE);
        f.setForeground(Settings.TEXT);
        f.setCaretColor(Settings.ACCENT_DARK);
        f.setSelectionColor(PICK);
        f.setSelectedTextColor(Settings.TEXT);
    }

    static Border edge(int top, int left, int bottom, int right) {
        final Border in = Skin.pad(top + 1, left + 1, bottom + 1, right + 1);
        return new javax.swing.border.AbstractBorder() {                          // round corners: what is outside of them gets the colour of the ground
            @Override public java.awt.Insets getBorderInsets(Component c) { return in.getBorderInsets(c); }
            @Override public java.awt.Insets getBorderInsets(Component c, java.awt.Insets i) { java.awt.Insets n = in.getBorderInsets(c); i.set(n.top, n.left, n.bottom, n.right); return i; }
            @Override public void paintBorder(Component c, Graphics g0, int x, int y, int w, int h) {
                Graphics2D g = smooth(g0); java.awt.geom.Area a = new java.awt.geom.Area(new Rectangle(x, y, w, h)); a.subtract(new java.awt.geom.Area(Skin.box(x + .5, y + .5, w - 1, h - 1, 9 * Skin.S)));
                g.setColor(Skin.MIST); g.fill(a); g.setColor(EDGE); g.draw(Skin.box(x + .5, y + .5, w - 1.5, h - 1.5, 9 * Skin.S)); g.dispose();
            }
        };
    }

    static JTextField field(JTextField f) {
        f.setUI(new BasicTextFieldUI());
        colours(f);
        f.setBorder(edge(5, 8, 5, 8));
        return f;
    }

    static JTextArea area(JTextArea a) {
        a.setUI(new BasicTextAreaUI());
        colours(a);
        a.setBorder(new EmptyBorder(5, 7, 5, 7));
        return a;
    }

    static JSpinner spinner(JSpinner s) {
        s.setUI(new BasicSpinnerUI() {
            @Override protected Component createNextButton() { JButton b = new Arrow(true, false, 22, 13); installNextButtonListeners(b); return b; }
            @Override protected Component createPreviousButton() { JButton b = new Arrow(false, false, 22, 13); installPreviousButtonListeners(b); return b; }
        });
        s.setOpaque(true);
        s.setBackground(Color.WHITE);
        s.setBorder(edge(3, 8, 3, 6));
        JComponent ed = s.getEditor();
        ed.setOpaque(true);
        ed.setBackground(Color.WHITE);
        if (ed instanceof JSpinner.DefaultEditor) {
            JFormattedTextField f = ((JSpinner.DefaultEditor) ed).getTextField();
            f.setUI(new BasicFormattedTextFieldUI());
            colours(f);
            f.setFont(s.getFont());
            f.setBorder(Skin.pad(0, 0, 0, 6));
        }
        return s;
    }

    static <E> JComboBox<E> combo(JComboBox<E> b) {
        b.setUI(new BasicComboBoxUI() {
            @Override protected JButton createArrowButton() { return new Arrow(false, false, 26, 26); }
            @Override public void paintCurrentValueBackground(Graphics g, Rectangle r, boolean focus) { g.setColor(Color.WHITE); g.fillRect(r.x, r.y, r.width, r.height); }
            @Override public void paintCurrentValue(Graphics g, Rectangle r, boolean focus) { super.paintCurrentValue(g, r, false); }
            @Override protected ComboPopup createPopup() {
                BasicComboPopup p = new BasicComboPopup(comboBox) {
                    @Override protected JScrollPane createScroller() { return scroll(super.createScroller(), Color.WHITE); }
                };
                p.setBorder(BorderFactory.createLineBorder(EDGE, 1));
                return p;
            }
        });
        b.setOpaque(true);
        b.setBackground(Color.WHITE);
        b.setForeground(Settings.TEXT);
        b.setBorder(edge(0, 0, 0, 0));
        b.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object v, int i, boolean sel, boolean focus) {
                JLabel l = (JLabel) super.getListCellRendererComponent(list, v, i, sel, false);
                l.setOpaque(true);
                l.setBorder(Skin.pad(5, 10, 5, 10));
                l.setBackground(sel && i >= 0 ? PICK : Color.WHITE);
                l.setForeground(Settings.TEXT);
                return l;
            }
        });
        if (b.isEditable() && b.getEditor().getEditorComponent() instanceof JTextField) {
            JTextField f = (JTextField) b.getEditor().getEditorComponent();
            f.setUI(new BasicTextFieldUI());
            colours(f);
            f.setFont(b.getFont());
            f.setBorder(Skin.pad(0, 8, 0, 4));
        }
        return b;
    }

    static JSlider slider(JSlider s) {
        s.setUI(new BasicSliderUI(s) {
            @Override protected Dimension getThumbSize() { return Skin.size(16, 16); }
            @Override public void paintFocus(Graphics g) { }
            @Override public void paintTrack(Graphics g0) {
                Graphics2D g = smooth(g0);
                int y = trackRect.y + trackRect.height / 2 - 3;
                g.setColor(GROOVE);
                g.fillRoundRect(trackRect.x, y, trackRect.width, 6, 6, 6);
                g.setColor(Settings.ACCENT);
                g.fillRoundRect(trackRect.x, y, Math.max(6, thumbRect.x + thumbRect.width / 2 - trackRect.x), 6, 6, 6);
                g.dispose();
            }
            @Override public void paintThumb(Graphics g0) {
                Graphics2D g = smooth(g0);
                g.setColor(Color.WHITE);
                g.fillOval(thumbRect.x + 1, thumbRect.y + 1, Skin.px(13), Skin.px(13));
                g.setColor(Settings.ACCENT);
                g.setStroke(new BasicStroke(2.4f));
                g.drawOval(thumbRect.x + 1, thumbRect.y + 1, Skin.px(13), Skin.px(13));
                g.dispose();
            }
        });
        s.setOpaque(false);
        return s;
    }

    /** No border, thin rounded scroll bars. */
    static JScrollPane scroll(JScrollPane sp, Color bg) {
        sp.setUI(new BasicScrollPaneUI());
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.setViewportBorder(null);
        sp.setBackground(bg);
        sp.getViewport().setBackground(bg);
        for (JScrollBar b : new JScrollBar[]{sp.getVerticalScrollBar(), sp.getHorizontalScrollBar()}) {
            if (b == null) continue;                 // drop-down lists have no horizontal bar
            b.setUI(new SlimBar(bg));
            b.setPreferredSize(Skin.size(10, 10));
            b.setBorder(null);
        }
        return sp;
    }

    static Graphics2D smooth(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g;
    }

    /** Small arrow for spinners and drop-down lists. */
    private static final class Arrow extends JButton {
        final boolean up, rim;
        /** {@code rim}: draws the outer edge itself (the theme lets spinner buttons cover the spinner's border). */
        Arrow(boolean up, boolean rim, int w, int h) {
            this.up = up;
            this.rim = rim;
            setPreferredSize(Skin.size(w, h));
            setMinimumSize(Skin.size(w, h));
            setBorder(null);
            setFocusable(false);
            setOpaque(false);
            setContentAreaFilled(false);
            setRolloverEnabled(true);
        }
        @Override public void updateUI() { setUI(new BasicButtonUI()); }
        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            g.setColor(getModel().isPressed() ? PICK : getModel().isRollover() ? Skin.MIST : Color.WHITE);
            g.fillRect(0, 0, getWidth(), getHeight());
            if (rim) {
                g.setColor(EDGE);
                g.fillRect(getWidth() - 1, 0, 1, getHeight());
                g.fillRect(0, up ? 0 : getHeight() - 1, getWidth(), 1);
            }
            g.setColor(isEnabled() ? Settings.ACCENT_DARK : EDGE);
            g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int x = getWidth() / 2, y = getHeight() / 2, d = up ? 2 : -2;
            g.drawPolyline(new int[]{x - 4, x, x + 4}, new int[]{y + d, y - d, y + d}, 3);
            g.dispose();
        }
    }

    /** Thin rounded scroll bar without arrow buttons. */
    static final class SlimBar extends BasicScrollBarUI {
        final Color bg;
        SlimBar(Color bg) { this.bg = bg; }
        @Override protected JButton createDecreaseButton(int o) { return none(); }
        @Override protected JButton createIncreaseButton(int o) { return none(); }
        private static JButton none() {
            JButton b = new JButton();
            Dimension z = new Dimension(0, 0);
            b.setPreferredSize(z); b.setMinimumSize(z); b.setMaximumSize(z);
            return b;
        }
        @Override protected void paintTrack(Graphics g, JComponent c, Rectangle r) { g.setColor(bg); g.fillRect(0, 0, c.getWidth(), c.getHeight()); }
        @Override protected void paintThumb(Graphics g0, JComponent c, Rectangle r) {
            if (r.isEmpty()) return;
            Graphics2D g = smooth(g0);
            g.setColor(isDragging ? Settings.ACCENT : isThumbRollover() ? Skin.FAINT : Skin.LILAC);
            g.fillRoundRect(r.x + 2, r.y + 2, r.width - 4, r.height - 4, 6, 6);
            g.dispose();
        }
    }
}
