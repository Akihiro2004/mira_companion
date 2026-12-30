package mira.pet;

import mira.engine.Mascot;
import mira.engine.Extras;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * The lonely dance: one of them dances all alone, both fists beside the cheeks; the other one comes, wonders what that is, and then they dance it together, in step.
 * Pictures: tools_src/draw2/m_lonely.py; the movement: Roles, action/Role.java.
 */
final class Lonely {
    private Lonely() {}
    private static final Logger log = Logger.getLogger(Lonely.class.getName());
    private static final int IN = 8, ROUND = 24;                                 // the pictures: into the dance, then once to the left and to the right
    static final long STEP = 40, TURN = ROUND * STEP;
    /** For the tests. */
    static volatile double chance = 1 / 1500.0;
    static volatile long GAP_MS = 15 * 60000L;
    static volatile Consumer<String> told = null;
    private static void tell(String s) { log.fine(s); Consumer<String> c = told; if (c != null) c.accept(s); }
    private static volatile long last = System.currentTimeMillis();

    static boolean on() { return Cfg.on("Lonely"); }

    static final class Dancer extends Roles.Part {
        /** {@code zero}: when the first turn began; the same for all, so they stay in step. */
        volatile long zero, from = Long.MAX_VALUE, till = Long.MAX_VALUE;
        Dancer(int x, boolean right) { super(x); this.right = right; }
        /** Begins with the next turn (of those that began at zero), or at once. The arms are up when the turn starts. */
        void begin(long zero) {
            long now = System.currentTimeMillis(), up = IN * STEP;
            if (zero <= 0) this.zero = now + up;
            else this.zero = zero + Math.max(0, (now + up - zero + TURN - 1) / TURN) * TURN;
            right = false;
            from = this.zero;
        }
        void end() { long now = System.currentTimeMillis(); till = from == Long.MAX_VALUE ? 0 : from + Math.max(0, (now - from + TURN - 1) / TURN) * TURN; }
        long left() { return Math.max(0, till - System.currentTimeMillis()) + IN * STEP; }
        @Override public int picture(long now) {
            if (from == Long.MAX_VALUE) return 0;
            if (now >= till) { int k = IN - 1 - (int) ((now - till) / STEP); return k < 0 ? 0 : 1 + k; }
            if (now < from) { int k = IN - (int) ((from - now + STEP - 1) / STEP); return k < 0 ? 0 : 1 + k; }
            int i = (int) ((now - from) % TURN / STEP);
            return 1 + IN + i;
        }
    }

    /** False: not now. */
    static boolean dance(final Mascot a) {
        if (a == null || Brain.left(a) || !Roles.possible()) return false;
        return Roles.start("Lonely", () -> {
            last = System.currentTimeMillis();
            final Dancer d = new Dancer(Roles.middle(Collections.singletonList(a), (int) (90 * Screens.scaling())), a.isLookRight());
            Roles.gather(Collections.<Mascot, Roles.Part>singletonMap(a, d), 20000);
            d.begin(0);
            Roles.pause(11000);
            d.end(); Roles.pause(d.left());
            Brain.Life l = Brain.life(a); l.mood = Math.min(100, l.mood + 6); l.boredom = 0;
            Brain.later(150, () -> Brain.actSoon(a, 4, "HeartHeartHeart", "Wink"));
            last = System.currentTimeMillis(); tell("done");
        });
    }

    // ------------------------------------------------------------ by themselves, by word, from the menu

    /** Once in a second. */
    static void tick(long now) {
        if (now - last < GAP_MS || !on() || Brain.rnd.nextDouble() >= chance || !Roles.possible() || Brain.quiet() || Brain.floorTaken() || Desktop.foregroundFullscreen()) return;
        Mascot m = Brain.first("Mira");
        if (m != null && free(m)) dance(m);
    }
    private static boolean free(Mascot m) { return !Brain.left(m) && Brain.onFloor(m) && Brain.interruptible(m) && !Petting.isDown(m) && !Brain.life(m).sulking(); }

}
