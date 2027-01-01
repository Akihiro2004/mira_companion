package mira.pet;

import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;

/** Which speaker and which microphone she uses, with a way to try both. Part of the sound page. */
final class Plugs {
    private final Settings of; private final Box speaker, mic; private final Level level = new Level(); private final Skin.Pill test, find; private volatile int nr; private volatile boolean hears;

    /** All that are connected, looked up again whenever it opens: one may have been plugged in meanwhile. */
    private final class Box extends JComboBox<String> {
        final String kind; final List<String> names = new ArrayList<String>(); private boolean fills;
        Box(String kind) {
            this.kind = kind; setFont(Settings.ui(Font.PLAIN, 13)); Light.combo(this); setPreferredSize(Skin.size(270, 30)); setMaximumRowCount(12); fill(Cfg.get(kind)); of.keep(kind, this::chosen, () -> fill(""));
            addActionListener(e -> { if (fills) return; setToolTipText((String) getSelectedItem()); if (kind.equals(Devices.MIC) && hears) listens(); });
            addPopupMenuListener(new PopupMenuListener() { public void popupMenuWillBecomeVisible(PopupMenuEvent e) { fill(chosen()); } public void popupMenuWillBecomeInvisible(PopupMenuEvent e) { } public void popupMenuCanceled(PopupMenuEvent e) { } });
        }
        String chosen() { int i = getSelectedIndex(); return i < 0 || i >= names.size() ? "" : names.get(i); }
        void fill(String now) {
            fills = true; try {
                List<String> l = Devices.list(kind); names.clear(); removeAllItems(); names.add(""); addItem("Same as Windows" + (l.get(0).isEmpty() ? "" : ": " + l.get(0)));
                for (String s : l.subList(1, l.size())) if (!s.isEmpty() && !names.contains(s)) { names.add(s); addItem(s); } if (!names.contains(now)) { names.add(now); addItem(now + " (not plugged in)"); } setSelectedIndex(names.indexOf(now)); setToolTipText((String) getSelectedItem());
            } finally { fills = false; }
        }
    }
    /** How loud it is at the moment. */
    private static final class Level extends JComponent {
        volatile double v; private double now; volatile String says = "";
        Level() { setPreferredSize(Skin.size(200, 24)); setMinimumSize(new Dimension(Skin.px(100), Skin.px(24))); }
        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = Skin.pen(g0); now = Math.max(v, now * .8); int h = Skin.px(6); double y = (getHeight() - h) / 2.0, x = now <= 0 ? 0 : Math.max(0, Math.min(1, (20 * Math.log10(now) + 60) / 50));        // -60 dB is nothing, -10 dB is loud
            if (!says.isEmpty()) { g.setFont(Settings.ui(Font.PLAIN, 12.5f)); g.setColor(Settings.MUTED); Skin.words(g, Skin.Pill.fit(says, g.getFontMetrics(), getWidth()), 0, 0, getHeight()); }
            else { g.setColor(Skin.MIST); g.fill(Skin.box(0, y, getWidth(), h, h)); if (x > .02) { g.setColor(Skin.RIBBON); g.fill(Skin.box(0, y, Math.max(h, getWidth() * x), h, h)); } } g.dispose();
        }
    }

    Plugs(Settings s, JPanel p) {
        of = s; Settings.Card a = s.new Card(p, "Speaker and microphone");
        speaker = new Box(Devices.OUT); a.add("Speaker", "Where her sounds come out", speaker);
        a.add("Try it", null, new Skin.Pill("Play a sound", false, () -> { final String n = speaker.chosen(); Brain.later(0, () -> AudioOut.tries(n)); }).card());
        mic = new Box(Devices.MIC); a.add("Microphone", "For talking to her in advanced mode", mic);
        test = new Skin.Pill("Test", false, this::listens0).card(); find = new Skin.Pill("Find mine", false, this::finds).card(); find.setToolTipText(Skin.wrap("Talk for four seconds. She listens to all microphones and takes the one that hears you best", 250));
        JPanel two = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, Skin.px(8), 0)), foot = new JPanel(new java.awt.BorderLayout(Skin.px(12), 0)); two.setOpaque(false); two.add(find); two.add(test); two.setMinimumSize(two.getPreferredSize()); foot.setOpaque(false); foot.setBorder(Skin.pad(2, 0, 2, 0)); foot.add(level); foot.add(two, java.awt.BorderLayout.EAST); foot.setMinimumSize(new Dimension(Skin.px(100), foot.getPreferredSize().height)); a.full(foot); level.says = "Press Test and say something";
        s.window().addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { nr++; } });
    }
    private void says(String s) { level.v = 0; level.now = 0; level.says = s; level.repaint(); }
    private void listens0() { if (hears) { nr++; hears = false; test.text("Test"); says("Press Test and say something"); } else listens(); }
    /** Shows for a while what the chosen one hears. Nothing of it is kept. */
    private void listens() {
        final int my = ++nr; hears = true; test.text("Stop"); says(""); String c = mic.chosen(); final String n = c.isEmpty() ? Devices.list(Devices.MIC).get(0) : c;
        Thread t = new Thread(() -> {
            String end = "Press Test and say something"; double most = 0;
            try (Devices.Ear e = new Devices.Ear(n)) { byte[] b = new byte[1600]; for (long until = System.currentTimeMillis() + 20000; nr == my && System.currentTimeMillis() < until; ) { int k = e.read(b); if (k == 0) { end = "It was unplugged"; break; } level.v = Devices.loud(b, k); most = Math.max(most, level.v); SwingUtilities.invokeLater(level::repaint); } if (most < 2e-5 && !end.startsWith("It")) end = "Nothing came from it. Is it muted?"; }
            catch (Exception e) { end = "It does not open. Does another program use it?"; }
            final String s = end; SwingUtilities.invokeLater(() -> { if (nr != my) return; hears = false; test.text("Test"); says(s); });
        }, "MiraTries"); t.setDaemon(true); t.start();
    }
    private void finds() {
        final int my = ++nr; hears = false; test.text("Test"); says("Talk now, for four seconds…");
        Thread t = new Thread(() -> { final String n = Devices.hears(4); SwingUtilities.invokeLater(() -> { if (nr != my) return; if (n == null) { says("I heard nobody. Talk a bit louder and try again"); return; } mic.fill(n); says("Found it: " + n); }); }, "MiraTries"); t.setDaemon(true); t.start();
    }
}
