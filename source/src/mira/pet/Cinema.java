package mira.pet;

import mira.engine.Main;
import mira.engine.Mascot;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * A film fills the screen: she notices it, runs out at the nearer side, looks round the edge once more to say goodbye, and is gone.
 * When it is over she peeks in, sees that the way is clear and comes back. Behaviour "Slip", action/Slip.java.
 */
public final class Cinema {
    private Cinema() {}
    private static final Logger log = Logger.getLogger(Cinema.class.getName());
    static final String WAY = "Slip";
    static final int OFF = -1, SEES = 0, DROPS = 1, LEAVES = 2, BYE = 3, GONE = 4, PEEKS = 5, COMES = 6;
    /** How long it has to be there, or gone, before she believes it. */
    static volatile long SURE_MS = 1200;

    private static volatile int phase = OFF;
    private static volatile long since = 0;
    private static volatile Rectangle screen = null;                       // the one the film is on
    private static volatile boolean right, called;                          // the side she leaves at; the user wants her in spite of the film
    private static double fall = 0, goal = 0;
    private static long changed = 0; private static boolean film = false;

    /** From the moment she leaves until she is back. */
    public static boolean on() { return phase != OFF; }
    /** Nothing of hers is to lie on the film, her cookies neither. */
    static boolean covers(Rectangle a) { Rectangle s = screen; return s != null && phase >= SEES && phase <= GONE && s.intersects(a); }
    static String state() { return phase + " " + (right ? "right" : "left"); }

    /** The user calls her: she comes, and this film does not send her away again. */
    public static void call() { called = true; }

    /** Every second. */
    static void tick(long now) {
        Mascot m = Brain.first(Main.WHO); if (m == null) { phase = OFF; return; }
        Rectangle at = on() ? screen : Screens.of(m.getAnchor());
        boolean is = Cfg.on("HideFullscreen") && at != null && Desktop.filled(at);
        if (is != film) { film = is; changed = now; }
        if (!is) called = false;
        boolean go = is && !called;
        if (now - changed < SURE_MS && !called) return;
        if (go && !on()) { if (Roles.of(m) == null || now - changed > 9000) { screen = at; begin(m); } }
        else if (go && phase >= PEEKS) set(LEAVES);
        else if (!go && phase >= SEES && phase <= LEAVES) { phase = OFF; stand(m); }
        else if (!go && (phase == BYE || phase == GONE)) set(PEEKS);
        if (on() && !Brain.behaviorName(m).equals(WAY) && !m.isDragging()) begin(m);                    // she was taken up, or something else came in between
    }
    private static void begin(Mascot m) {
        if (m.isDragging() || m.isPaused()) return;
        Brain.stopDancing();
        right = m.getAnchor().x > screen.x + screen.width / 2; fall = 0;
        try {
            synchronized (m.engineLock()) {
                set(on() && phase >= PEEKS ? LEAVES : Brain.onFloor(m) ? SEES : DROPS);
                m.setBehavior(Main.getInstance().getConfiguration(m.getImageSet()).buildBehavior(WAY));
            }
        } catch (Throwable t) { log.log(Level.WARNING, "slip", t); phase = OFF; }
    }
    private static void set(int p) { phase = p; since = System.currentTimeMillis(); }
    private static void stand(Mascot m) { screen = null; Brain.later(0, () -> { if (!Brain.actNow(m, Focus.on() ? "Quiet" : "Fall")) log.fine("stays"); }); }

    /** For the pictures of the action: 0 stands, 1 runs, 2 walks, 3 falls. */
    public static int pose() { int p = phase; return p == LEAVES ? 1 : p == COMES ? 2 : p == DROPS ? 3 : 0; }

    /** Every step of the engine, after the picture has moved her. False: she is back. */
    public static boolean step(Mascot m) {
        Rectangle s = screen; if (phase == OFF || s == null) return false;
        double k = Screens.scaling(); long t = System.currentTimeMillis() - since; Point p = m.getAnchor();
        int bottom = s.y + s.height, edge = right ? s.x + s.width : s.x, out = right ? 1 : -1;
        switch (phase) {
            case SEES: if (t > 750) set(p.y < bottom ? DROPS : LEAVES); break;
            case DROPS:                                                    // the taskbar is gone, and what she sat on is behind the film
                fall = Math.min(26 * k, fall + 1.7 * k); p = new Point(p.x, (int) Math.min(bottom, p.y + fall)); m.setAnchor(p);
                if (p.y >= bottom) set(LEAVES);
                break;
            case LEAVES: m.setLookRight(right); if ((p.x - edge) * out >= 72 * k) set(BYE); break;
            case BYE: case PEEKS: {
                boolean bye = phase == BYE; long wait = bye ? 550 : 250, in = 380, stay = bye ? 1150 : 1700; double f = (t - wait) / (double) in;
                if (t > wait + in + stay) f = bye ? 1 - (t - wait - in - stay) / 300.0 : 1;
                f = Math.max(0, Math.min(1, f)); f = f * f * (3 - 2 * f);
                m.setLookRight(!right); m.setAnchor(new Point((int) Math.round(edge + out * (72 - 66 * f) * k), bye ? bottom : m.getEnvironment().getWorkArea().getBottom()));
                if (t > wait + in + stay + (bye ? 300 : 0)) { set(bye ? GONE : COMES); goal = edge - out * (110 + 130 * Math.random()) * k; }
                break;
            }
            case GONE: m.setAnchor(new Point((int) Math.round(edge + out * 72 * k), bottom)); break;
            case COMES: m.setLookRight(!right); if ((p.x - goal) * out <= 0) { phase = OFF; screen = null; return false; } break;
            default: return false;
        }
        return true;
    }

    /** What may be drawn of her: only what is on that screen, not on the one beside it. */
    static Hide.View view() {
        Rectangle s = screen; int p = phase; if (s == null || p == OFF) return null;
        Hide.View v = new Hide.View(); v.nothing = p == GONE; v.only = s; return v;
    }
}
