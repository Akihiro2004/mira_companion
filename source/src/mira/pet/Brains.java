package mira.pet;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** The settings of advanced mode: which AI, its key and model, what she calls you and knows, which language she hears. Made only when somebody opens that page. */
final class Brains {
    private final Settings of; private final Map<String, String> draft = new HashMap<String, String>();
    private final JComboBox<String> maker = new JComboBox<String>(), model = new JComboBox<String>(); private final JTextField root; private final JPasswordField key; private final JLabel said = new JLabel(" ");
    private final Settings.Card brain; private final JPanel keyRow, rootRow; private final Skin.Pill get, test; private Mind.Maker m; private boolean fills; private int asks;

    Brains(Settings s, JPanel p) {
        of = s; m = Mind.chosen();
        brain = s.new Card(p, "Her brain");
        for (Mind.Maker x : Mind.ALL) maker.addItem(x.name); look(maker, 230); maker.setSelectedIndex(Mind.ALL.indexOf(m)); brain.add("AI", "You pay its maker for what she uses. Some are free for a little", maker);
        key = new JPasswordField() { @Override protected void paintComponent(Graphics g) { super.paintComponent(g); ghost(this, g, draft.containsKey(m.id + ".key") ? draft.get(m.id + ".key").isEmpty() : Mind.get(m, "key").isEmpty() ? true : false); } };
        key.setUI(new javax.swing.plaf.basic.BasicPasswordFieldUI()); key.setBackground(Color.WHITE); key.setForeground(Settings.TEXT); key.setCaretColor(Settings.ACCENT_DARK); key.setSelectionColor(Skin.BLUSH); key.setBorder(Light.edge(5, 8, 5, 8)); key.setFont(Settings.ui(Font.PLAIN, 13)); key.setPreferredSize(Skin.size(230, 30));
        root = Light.field(new JTextField()); root.setFont(Settings.ui(Font.PLAIN, 13)); root.setPreferredSize(Skin.size(230, 30));
        get = new Skin.Pill("Get a key", false, () -> { try { if (m.keys != null) java.awt.Desktop.getDesktop().browse(new java.net.URI(m.keys)); } catch (Exception e) { says("Open " + m.keys + " in your browser.", false); } }).card();
        keyRow = row(brain, "Key", "Kept encrypted on this PC, sent to nobody but the AI", key); rootRow = row(brain, "Address", "Of the program that answers, such as http://localhost:11434/v1", root);
        model.setEditable(true); look(model, 230); brain.add("Model", "It has to see pictures to work well on your screen", model);
        test = new Skin.Pill("Test", true, this::tries); JPanel foot = new JPanel(new BorderLayout(Skin.px(10), 0)); foot.setOpaque(false); foot.setBorder(Skin.pad(4, 0, 4, 0)); JPanel two = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, Skin.px(8), 0)); two.setOpaque(false); two.add(get); two.add(test); two.setMinimumSize(new java.awt.Dimension(two.getPreferredSize())); said.setFont(Settings.ui(Font.PLAIN, 12.5f)); said.setForeground(Settings.MUTED); foot.add(said, BorderLayout.CENTER); foot.add(two, BorderLayout.EAST); foot.setMinimumSize(new java.awt.Dimension(Skin.px(100), foot.getPreferredSize().height)); brain.full(foot);

        maker.addActionListener(e -> { if (!fills) { keeps(); m = Mind.ALL.get(maker.getSelectedIndex()); fill(); } });
        key.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { recognise(); } public void removeUpdate(DocumentEvent e) { } public void changedUpdate(DocumentEvent e) { }
        });
        fill();

        Settings.Card you = s.new Card(p, "You and her"); JTextField name = Light.field(new JTextField(Cfg.get("CallsYou"))); name.setFont(Settings.ui(Font.PLAIN, 13)); name.setPreferredSize(Skin.size(160, 30)); s.keep("CallsYou", () -> name.getText().trim().replaceAll("[\\r\\n]", " "), () -> name.setText("")); you.add("What she calls you", "Your name, a nickname, anything. Or just tell her: call me …", name);
        final JTextArea knows = Light.area(new JTextArea(Agent.remembered(), 4, 20)); knows.setLineWrap(true); knows.setWrapStyleWord(true); knows.setFont(Settings.ui(Font.PLAIN, 13)); final String was = knows.getText(); JScrollPane sp = Light.scroll(new JScrollPane(knows), Color.WHITE); JPanel box = new JPanel(new BorderLayout()); box.setBackground(Color.WHITE); box.setBorder(Light.edge(2, 2, 2, 2)); box.add(sp); box.setPreferredSize(Skin.size(200, 92)); box.setMinimumSize(box.getPreferredSize());
        JLabel l = new JLabel("What she remembers about you, one thing a line. Change it as you like"); l.setFont(Settings.ui(Font.PLAIN, 12)); l.setForeground(Settings.MUTED); l.setBorder(Skin.pad(4, 0, 2, 0)); you.full(l); you.full(box);

        Settings.Card words = s.new Card(p, "Her words"); s.combo(words, "Words", "Look", "How her answers stand over her head", new String[]{"Subtitles", "Speech bubble"}, new String[]{"captions", "bubble"}, false);
        s.combo(words, "WordSize", "Size", "", new String[]{"Small", "Normal", "Large", "Very large"}, new String[]{"13", "15", "18", "22"}, false);
        Settings.Card ears = s.new Card(p, "Talking to her"); s.combo(ears, "VoiceLanguage", "Language you speak", "Understood on this PC by TinyASR. The first time she downloads about 40 MB", Voice.NAMES, Voice.CODES, false);
        ears.add("Microphone", "Which one she uses, and a way to try it", new Skin.Pill("Choose", false, () -> s.select("Sound")).card());
        if (Voice.size() > 0) { final Skin.Pill[] d = {null}; d[0] = new Skin.Pill("Delete", false, () -> { Voice.clear(); d[0].setVisible(false); }).card(); ears.add("Voice files", Voice.size() + " MB on your disk", d[0]); }

        Settings.Card mode = s.new Card(p, "Advanced mode"); s.toggle(mode, "AdvancedStart", "On whenever Mira starts", "She needs more memory while it is on. In light mode nothing of it runs");
        s.toggle(mode, "AskFirst", "Ask me first", "Before she sends, buys, deletes or the like. Off: she does what you told her without asking. Passwords and private windows stay closed to her either way");
        mode.add("What leaves your PC", "Your words, and a picture of the screen whenever she has to look at it for what you asked. Private windows are greyed out first. It goes to the AI you chose and nowhere else", new JLabel());

        s.saving(() -> {
            keeps(); Cfg.set("Maker", m.id); for (Map.Entry<String, String> e : draft.entrySet()) { int i = e.getKey().indexOf('.'); Mind.Maker x = Mind.maker(e.getKey().substring(0, i)); String what = e.getKey().substring(i + 1); try { if (what.equals("key")) Mind.key(x, e.getValue()); else Mind.set(x, what, e.getValue()); } catch (Throwable t) { Logger.getLogger(Brains.class.getName()).log(Level.WARNING, "key", t); Toast.show("The key is not saved", "Windows could not encrypt it."); } }
            Mind.store(); if (!knows.getText().equals(was)) Agent.remembers(knows.getText());
        });
        s.window().addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { draft.clear(); key.setText(""); if (!Advanced.on()) Mind.free(); } });
    }
    private static void look(JComboBox<String> b, int wide) { b.setFont(Settings.ui(Font.PLAIN, 13)); Light.combo(b); b.setPreferredSize(Skin.size(wide, 30)); }
    private static JPanel row(Settings.Card c, String label, String note, JComponent field) { c.add(label, note, field); return (JPanel) field.getParent(); }
    private static void ghost(JPasswordField f, Graphics g0, boolean none) { if (f.getPassword().length > 0) return; Graphics2D g = Skin.pen(g0); g.setFont(f.getFont()); g.setColor(none ? Skin.FAINT : Skin.SLATE); Skin.words(g, none ? "Paste your key here" : "Saved. Paste a new one to change it", Skin.px(10), 0, f.getHeight()); g.dispose(); }

    /** What is in the fields now belongs to this maker. */
    private void keeps() {
        String k = new String(key.getPassword()).trim(); if (!k.isEmpty()) draft.put(m.id + ".key", k); String now = model(), d = m.picks.length > 0 ? m.picks[0] : ""; draft.put(m.id + ".model", now.equals(d) ? "" : now); if (m.own()) draft.put(m.id + ".root", root.getText().trim().equals(m.root) ? "" : root.getText().trim());
    }
    private String model() { Object o = model.getEditor().getItem(); return o == null ? "" : o.toString().trim(); }
    private String has(String what, String saved) { String s = draft.get(m.id + "." + what); return s != null ? s : saved; }
    private void fill() {
        fills = true; asks++; try {
            key.setText(has("key", "")); String r = has("root", Mind.get(m, "root")); root.setText(r.isEmpty() ? m.root : r); String d = has("model", Mind.get(m, "model")); list(java.util.Arrays.asList(m.picks), d.isEmpty() ? m.picks.length > 0 ? m.picks[0] : "" : d);
            rootRow.setVisible(m.own()); get.setVisible(!m.own()); says(" ", false); brain.revalidate(); key.repaint();
        } finally { fills = false; }
    }
    private void list(List<String> l, String now) { model.removeAllItems(); for (String x : l) model.addItem(x); model.setSelectedItem(now); model.getEditor().setItem(now); }
    /** A key tells by its looks whose it is. */
    private void recognise() {
        if (fills) return; final String k = new String(key.getPassword()).trim(); final Mind.Maker x = Mind.whose(k); if (x == null || x == m || m.own()) return;
        SwingUtilities.invokeLater(() -> { if (!new String(key.getPassword()).trim().equals(k)) return; fills = true; key.setText(""); fills = false; draft.remove(m.id + ".key"); maker.setSelectedIndex(Mind.ALL.indexOf(x)); fills = true; key.setText(k); fills = false; says("That is a key for " + x.name + ".", false); });
    }
    private void says(String s, boolean bad) { said.setText(s.equals(" ") ? s : Skin.wrap(Skin.esc(s), 250)); said.setForeground(bad ? Skin.RIBBON : Settings.MUTED); }
    /** Asks for the list of models: free, and it shows whether the key is good. */
    private void tries() {
        final Mind.Maker x = m; String k = new String(key.getPassword()).trim(); final String use = k.isEmpty() ? Mind.key(x) : k, r = x.own() ? root.getText().trim() : Mind.root(x); if (use.isEmpty() && !x.own()) { says("Paste your key first.", true); return; }
        final int nr = ++asks; says("Asking " + x.name + "…", false); Thread t = new Thread(() -> {
            List<String> l = null; String wrong = null; try { l = Mind.models(x, r, use); } catch (Throwable e) { wrong = e instanceof Mind.Trouble ? e.getMessage() : "That did not work."; } final List<String> got = l == null ? new ArrayList<String>() : l; final String bad = wrong;
            SwingUtilities.invokeLater(() -> { if (nr != asks || x != m) return; if (bad != null) { says(bad, true); return; } String now = model(); list(got, now.isEmpty() && !got.isEmpty() ? got.get(0) : now); says(got.isEmpty() ? "It answers, but names no model." : now.isEmpty() || got.contains(now) ? "Works. " + got.size() + " models to choose from." : "The key works, but \"" + now + "\" is not in its list. Choose another model.", !got.isEmpty() && !now.isEmpty() && !got.contains(now)); });
        }, "MiraAsks"); t.setDaemon(true); t.start();
    }
}
