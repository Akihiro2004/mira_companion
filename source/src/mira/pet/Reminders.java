package mira.pet;

import mira.engine.Mascot;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/** What she is to remind of: she comes to the mouse and a card says what it was. Kept in conf/reminders.tsv, also when she was closed meanwhile. */
final class Reminders {
    private static final Logger log = Logger.getLogger(Reminders.class.getName());
    private Reminders() {}

    static final class Item { long due; String what = ""; }

    private static final List<Item> items = new ArrayList<Item>();                 // lock: items; the next one first
    /** The settings window looks again. */
    static volatile Runnable watcher = null;

    static long now() { return System.currentTimeMillis(); }
    static List<Item> list() { synchronized (items) { return new ArrayList<Item>(items); } }
    static void add(Item i) { synchronized (items) { items.add(i); items.sort((a, b) -> Long.compare(a.due, b.due)); } changed(); }
    static void remove(Item i) { synchronized (items) { items.remove(i); } changed(); }

    static void quick(int minutes) {
        Item i = new Item(); i.due = now() + minutes * 60000L; add(i);
        Toast.show("Reminder set", "At " + clock(i.due));
    }

    private static File file() { return mira.pet.Home.file("reminders.tsv"); }
    static void load() {
        try {
            if (!file().isFile()) return;
            synchronized (items) {
                items.clear();
                for (String l : Files.readAllLines(file().toPath(), StandardCharsets.UTF_8)) {
                    int t = l.indexOf('\t'); if (t < 0) continue;
                    try { Item i = new Item(); i.due = Long.parseLong(l.substring(0, t)); i.what = l.substring(t + 1).trim(); items.add(i); } catch (NumberFormatException e) { }
                }
                items.sort((a, b) -> Long.compare(a.due, b.due));
            }
        } catch (Exception e) { log.log(Level.WARNING, "reminders", e); }
    }
    private static void changed() {
        try {
            StringBuilder b = new StringBuilder(); for (Item i : list()) b.append(i.due).append('\t').append(i.what.replaceAll("[\\t\\r\\n]+", " ")).append('\n');
            Files.write(file().toPath(), b.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) { log.log(Level.WARNING, "reminders", e); }
        Runnable r = watcher; if (r != null) r.run();
    }

    static String clock(long t) { return new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date(t)); }
    /** "Today 3:42 PM" */
    static String when(long t) {
        Calendar a = Calendar.getInstance(), b = Calendar.getInstance(); b.setTimeInMillis(t);
        int days = 0; while (days < 2 && !(a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR))) { a.add(Calendar.DATE, 1); days++; }
        return (days == 0 ? "Today" : days == 1 ? "Tomorrow" : new SimpleDateFormat("MMM d", Locale.ENGLISH).format(new Date(t))) + " " + clock(t);
    }

    static void tick(long now) {
        if (Hush.asleep()) return;                                                 // the screen is locked: when it is open again
        for (final Item i : list()) if (i.due <= now) { remove(i); ring(i); }
    }

    private static void ring(final Item i) {
        if (Cfg.on("RemindSound")) AudioOut.playWavBytes("reminder", AudioOut.chimeWav());
        Mascot m = Brain.greeter(); if (m != null) Brain.actSoon(m, 10, "ChaseMouse");
        final Toast[] c = {null};
        c[0] = Toast.card(i.what.isEmpty() ? "Time's up" : i.what, i.what.isEmpty() ? "You asked me to tell you." : "You asked me to remind you.", when(i.due), new String[]{"Got it", "In 5 minutes"}, k -> {
            if (c[0] != null) c[0].shut();
            if (k == 1) { Item n = new Item(); n.what = i.what; n.due = now() + 5 * 60000L; add(n); }
        });
    }
}
