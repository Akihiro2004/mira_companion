package mira.pet;

import mira.engine.Mascot;

/** The one switch of advanced mode. Without it nothing of it runs, and when it ends nothing of it stays: no window, no thread, no keys in memory, no voice. */
public final class Advanced {
    private Advanced() {}
    public static final String START = "Advanced mode", STOP = "Back to light mode";
    private static volatile boolean on;
    public static boolean on() { return on; }

    public static synchronized void start() {
        if (on) return; if (Focus.on()) Focus.stopNow(); on = true; Apps.learn(); Bar.open(); Mascot m = Brain.first("Mira"); String n = Cfg.get("CallsYou").trim();
        if (Mind.ready()) Speech.say(m, "Okay, big brain on.\nWhat are we doing" + (n.isEmpty() ? "?" : ", " + n + "?"), true); else { Speech.say(m, "I need a key before I can think.\nPick one in the settings.", true); Settings.open(Settings.ADVANCED); }
    }
    public static synchronized void stop() {
        if (!on) return; on = false; Agent.stop(); Bar.close(); Speech.away(); synchronized (Agent.talk) { Agent.talk.clear(); } Hands.free(); Mind.free();
        Brain.later(2500, () -> { if (!on) { Poses.free(); System.gc(); } });                                                              // gives the memory back to Windows
    }
    public static void turn() { if (on) stop(); else start(); }
}
