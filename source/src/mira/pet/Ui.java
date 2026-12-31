package mira.pet;

import mira.engine.Mascot;
import java.util.List;
import javax.swing.JMenu;
import javax.swing.JMenuItem;

/** What stands in her right-click menu (MenuPanel draws it), and the way to the settings window. */
public final class Ui {
    private Ui() {}

    public static void panel(javax.swing.JPopupMenu popup, Mascot m, List<JMenuItem> acts, JMenuItem come, JMenuItem windows, JMenuItem pause, JMenuItem bye) {
        Replay.mark();
        MenuPanel.fill(popup, m, acts, come, windows, pause, bye);
    }

    private static JMenuItem item(JMenu l, String name, String tip, Runnable act) {
        JMenuItem i = new JMenuItem(name); if (tip != null) i.setToolTipText(tip); i.addActionListener(e -> act.run()); l.add(i); return i;
    }

    static final String SNACKS_AWAY = "Put the snacks away";
    static JMenu snacks(final Mascot m) {
        JMenu l = new JMenu("Snacks");
        for (int k = 0; k < Food.NAMES.length; k++) { final int kind = k; item(l, Food.NAMES[k], Wish.wants(Food.NAMES[k]) ? "She would love this now" : "It drops down. She fetches it, or takes it out of your hand", () -> Food.give(kind, m)).putClientProperty("food", kind); }
        if (Food.any()) item(l, SNACKS_AWAY, "Or right-click one of them", Food::away);
        if (!Cfg.on("Cookies")) return l;
        item(l, "Give her a cookie", "A cookie drops down. Drag it to her, or steal it back while she eats", () -> Cookie.give(m));
        item(l, "Make it rain cookies", "They fall into a pile. Every one can be picked up", () -> Cookie.pile(m, CookieHeap.POUR));
        if (Cookie.littered()) item(l, Cookie.CLEAR, "Or right-click any cookie", Cookie::away);
        if (Bank.on()) item(l, "Who has more cookies?", "The ones you two won and stole", () -> Bank.show(m));
        return l;
    }

    static JMenu dances(final Mascot m) {
        JMenu l = new JMenu("Dance");
        item(l, "Dance", null, Brain::danceAll);
        item(l, "Slow sway", "Both arms up, left and right", () -> Lonely.dance(m));
        item(l, "Fireworks", "A short show on your desktop. The mouse keeps working", () -> Fireworks.start(Cookie.area(m), 12000, true));
        return l;
    }

    static JMenu photo(final Mascot m) {
        JMenu l = new JMenu("Photo");
        item(l, "Take a photo", "She poses. You get a picture with a clear background, without your desktop", () -> Photo.take(m));
        if (Replay.on() && Cfg.on("Smooth")) item(l, "Save the last 10 seconds", "What she just did, as a GIF with a clear background", () -> Replay.take(m));
        item(l, "Put her on a screenshot\u2026", "Mira as a sticker on any picture", () -> Snap.open(m));
        if (Diary.on()) item(l, "Today's diary", "Pats, cookies and wins of the day", () -> Diary.show(m));
        item(l, "Open the photo folder", null, Photo::folder);
        return l;
    }

    static JMenu later() {
        JMenu l = new JMenu("Reminders");
        for (final int min : new int[]{5, 10, 30, 60}) item(l, min == 60 ? "In 1 hour" : "In " + min + " minutes", null, () -> Reminders.quick(min));
        item(l, "Write a reminder\u2026", null, () -> showSettings(Settings.REMIND));
        return l;
    }

    static JMenu focus(final Mascot m) {
        JMenu l = new JMenu("Focus");
        l.setToolTipText("She sits in a corner, stays quiet and keeps out of the mouse's way");
        item(l, "Until I turn it off", null, () -> Focus.start(Focus.ALWAYS, m));
        for (final int min : new int[]{15, 25, 45, 60}) item(l, min + " minutes", null, () -> Focus.start(min, m));
        return l;
    }

    static JMenu toys(final Mascot m) {
        JMenu l = new JMenu("Toys"); final String[] tips = {"Throw it. She catches it and throws it back", "She keeps it in the air. Hold it to move it, right-click to put it away", "Throw it. She fetches it and sends it back", "Hangs on your mouse, she jumps for it. Click to put it down", "Drag the bottle around to blow bubbles"};
        for (int k = 0; k < Toys.NAMES.length; k++) { final int kind = k; item(l, Toys.NAMES[k], tips[k], () -> Toys.give(kind, m)); }
        if (Toys.any() && !Food.only()) item(l, Toys.CLEAR, "Or right-click any toy", Toys::away);
        return l;
    }

    static JMenu game(final Mascot m) {
        JMenu l = new JMenu("Games");
        if (Games.on()) { item(l, "Stop the game", null, Games::stop); return l; }
        final String[] tips = {"Click her five times before the time is up. She dodges", "Follow the cup with the cookie. Two of three right and it is yours", "Move only while her eyes are closed, and not too fast", "She runs under your mouse. Stars and hearts count, clouds do not", "Click her hand, or swing your mouse through it"};
        for (int k = 0; k < Games.NAMES.length; k++) { final int kind = k; item(l, Games.NAMES[k], tips[k], () -> Games.start(kind, m)); }
        if (Hide.possible()) item(l, "Hide and seek", "She hides behind a window and peeks out. Click her to find her", () -> Hide.start(m, false));
        item(l, "Rock, paper, scissors", null, () -> Rps.user(m, false));
        if (Cookie.on()) item(l, "Play for a cookie", "Rock, paper, scissors. She bets one and you bet one, the winner takes both", () -> Rps.user(m, true));
        return l;
    }

    public static void showSettings() { Settings.open(null); }
    public static void showSettings(String page) { Settings.open(page); }
}
