package mira.pet;

import mira.engine.Main;
import mira.engine.Mascot;
import mira.engine.action.Action;
import mira.engine.action.Inner;
import mira.engine.action.Stay;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * On her way to the mouse she may fall off an edge. The engine forgets what she was about to do; here she gets up and runs on.
 * Anything else that happens in between (grabbed, petted, another idea) and the errand is off.
 */
public final class Errand {
    private Errand() {}
    private static final Logger log = Logger.getLogger(Errand.class.getName());
    private static final String GOAL = "ChaseMouse", FALL = "Fall";
    /** So many falls on one errand, so long altogether, and so many steps she stands before she runs on (0.3 s). */
    private static final int TRIES = 6, LONGEST = 60000, BREATH = 8;
    private static final class Trip { final long since = System.currentTimeMillis(); int falls, stood; boolean old() { return falls > TRIES || System.currentTimeMillis() - since > LONGEST; } }
    private static final Map<Mascot, Trip> trips = Collections.synchronizedMap(new WeakHashMap<Mascot, Trip>());

    public static boolean pending(Mascot m) { return trips.containsKey(m); }

    /** A behaviour begins. */
    public static void begins(Mascot m, String name) { if (!name.equals(FALL) && !name.equals(GOAL)) trips.remove(m); }

    /** The ground is gone from under her while she was doing this. */
    public static void fell(Mascot m, String name) {
        Trip t = trips.get(m);
        if (name.equals(GOAL)) { if (t == null || t.old()) trips.put(m, t = new Trip()); t.falls++; } else if (!name.equals(FALL)) { trips.remove(m); return; }
        if (t != null) t.stood = 0;
    }

    /** Every step of a behaviour: true when she has gone on, which is a new behaviour then. */
    public static boolean goesOn(Mascot m, String name, Action action, boolean finished) {
        Trip t = trips.get(m);
        if (t == null) return false;
        if (t.old() || name.equals(GOAL) && finished) { trips.remove(m); return false; }
        if (!name.equals(FALL) || !finished && (!Brain.onFloor(m) || !(Inner.of(action) instanceof Stay) || ++t.stood < BREATH)) return false;       // falling, bouncing, getting up
        try {
            t.stood = 0;
            m.setBehavior(Main.getInstance().getConfiguration(m.getImageSet()).buildBehavior(GOAL));
            return true;
        } catch (Throwable e) { log.log(Level.FINE, "goes on", e); trips.remove(m); return false; }
    }
}
