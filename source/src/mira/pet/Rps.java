package mira.pet;

import mira.engine.Mascot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Rock, paper, scissors with the user, for a cookie or just so. The movement: Roles, action/Role.java. */
final class Rps {
    private Rps() {}
    private static final Logger log = Logger.getLogger(Rps.class.getName());
    static final int ROCK = 0, SCISSORS = 1, PAPER = 2;                          // the order of the pictures; each one beats the next
    static final String[] NAMES = {"Rock", "Scissors", "Paper"};
    private static final int IN = 6, SW = 12, RE = 6, HOLD = 12, UP = 8, WAVE = 12, BET = 37, LET = 29;            // BET: she takes a cookie out of her pocket (m_bet.py), from the picture LET on it is not in her hand any more
    static final long STEP = 40, SWING = 480, LATE = 520;
    static volatile double wager = 0.4;
    static volatile long GAP_MS = 20 * 60000L, THINK_MS = 30000;
    static volatile int[] mock = null; private static int mocked = 0;            // what they show, one after the other
    static volatile boolean noCards = false;
    static volatile Consumer<String> told = null;
    private static void tell(String s) { log.fine(s); Consumer<String> c = told; if (c != null) c.accept(s); }
    private static volatile long last = System.currentTimeMillis();

    static boolean on() { return Cfg.on("Rps"); }
    static boolean beats(int a, int b) { return (a + 1) % 3 == b; }
    private static int any() { int[] k = mock; synchronized (Rps.class) { return k != null ? k[mocked++ % k.length] : Brain.rnd.nextInt(3); } }
    static synchronized void mocked(int... k) { mock = k.length == 0 ? null : k; mocked = 0; }

    /** One of the girls. */
    private static final class Player extends Roles.Part {
        private static final int STAND = 0, RAISE = 1, READY = 2, SWINGS = 3, LOWER = 4, POCKET = 5;
        volatile int mode = STAND, kind = ROCK; volatile long t0, late;
        Player(int x, boolean right) { super(x); this.right = right; }
        void go(int mode) { t0 = System.currentTimeMillis(); this.mode = mode; }
        @Override public int picture(long now) {
            long t = now - t0; int k = (int) (t / STEP);
            if (mode == RAISE) return k < IN ? 1 + k : 1 + IN;
            if (mode == READY) return 1 + IN;
            if (mode == LOWER) return k < IN ? IN - k : 0;
            if (mode == POCKET) return k < BET ? 1 + IN + SW + 3 * (RE + HOLD) + k : 0;
            if (mode != SWINGS) return 0;
            if (t < 0) return 1 + IN;
            if (t < 3 * SWING) { int i = (int) ((t % SWING) * SW / SWING); return 1 + IN + i; }
            t -= 3 * SWING + late;
            if (t < 0) return 1 + IN + (int) ((t + late) * 5 / Math.max(1, late)) % SW;                       // she waits what the other one shows
            k = (int) (t / STEP);
            return 1 + IN + SW + kind * (RE + HOLD) + (k < RE ? k : RE + (int) ((t - RE * STEP) / 110) % HOLD);
        }
    }

    private static int far() { return (int) (92 * Screens.scaling()); }

    // ------------------------------------------------------------ a cookie as the stake

    /** She takes one out of her pocket, shows it and tosses it to the place {@code to}. */
    private static void puts(final Mascot m, final Player a, final int to, final List<Cookie.Piece> pot) throws Roles.Over, InterruptedException {
        a.go(Player.POCKET);
        Roles.pause(LET * STEP);
        double s = Screens.scaling(); java.awt.Point p = m.getAnchor();
        synchronized (pot) { pot.add(Cookie.stake(p.x + (a.right ? 37 : -37) * s, p.y - 56 * s, to)); }
        tell("puts " + Brain.base(m.getImageSet()));
        Roles.pause((BET - LET) * STEP + 80);
        a.go(Player.STAND);
    }
    /** The game could not be finished: everybody has the own one back. */
    private static void back(List<Cookie.Piece> pot, Mascot... of) {
        for (int i = 0; i < pot.size(); i++) { List<Cookie.Piece> one = new ArrayList<Cookie.Piece>(pot.subList(i, i + 1)); if (!one.get(0).stake) continue; if (one.get(0).yours) Cookie.lose(one); else Cookie.toHer(one, of[Math.min(i, of.length - 1)]); }
    }

    // ------------------------------------------------------------ the two of them

    private static void feel(Mascot m, double mood, double affinity) { Brain.Life l = Brain.life(m); l.mood = Math.max(0, Math.min(100, l.mood + mood)); l.affinity = Math.max(0, Math.min(100, l.affinity + affinity)); l.boredom = 0; }
    /** Until she has finished talking, at least a moment. */
    private static void hush(Mascot m, long most) throws Roles.Over, InterruptedException {
        long end = System.currentTimeMillis() + most;
        Roles.pause(Math.min(most, 1300));
        while (Brain.midTalk(m) && System.currentTimeMillis() < end) Roles.pause(100);
        Roles.pause(150);
    }
    private static void call(Mascot girl) throws Roles.Over, InterruptedException { Brain.sayCategory(girl, "rps.call", true); Roles.pause(250); }

    // ------------------------------------------------------------ with the user

    private static volatile int choice = -1;
    private static volatile boolean waits = false;
    private static volatile Toast card = null;
    static boolean waiting() { return waits; }
    static void choose(int k) { if (waits) { choice = k; Toast c = card; card = null; if (c != null) c.shut(); } }
    private static final int[] BUTTONS = {SCISSORS, ROCK, PAPER};

    /** {@code stake}: for a cookie. False: not now. */
    static boolean user(final Mascot m, final boolean stake) {
        if (m == null || !Roles.possible()) return false;
        return Roles.start("Rps", () -> {
            last = System.currentTimeMillis();
            final List<Cookie.Piece> pot = new ArrayList<Cookie.Piece>(); boolean bet = stake && Cookie.on();
            int d = far(), x = Roles.middle(Arrays.asList(m), d + (int) (50 * Screens.scaling()));
            java.awt.Rectangle w = Cookie.area(m);
            boolean right = x < w.x + w.width / 2;                              // she looks to the middle of the screen
            final Player a = new Player(x, right); 
            Map<Mascot, Roles.Part> all = new LinkedHashMap<Mascot, Roles.Part>();
            all.put(m, a);
            tell("user");
            Brain.sayCategory(m, "rps.you", true);
            Roles.gather(all, 20000);
            int draws = 0;
            try {
                if (bet) {
                    tell("bet");
                    Brain.sayCategory(m, "rps.stake", true);
                    puts(m, a, x + (int) ((a.right ? 52 : -52) * Screens.scaling()), pot);
                    synchronized (pot) { pot.add(Cookie.atMouse()); }
                    hush(m, 3600);
                }
                a.go(Player.RAISE);
                while (true) {
                    choice = -1; waits = true;
                    if (!noCards) card = Toast.card("Rock, paper, scissors", "What do you play?", null, new String[]{NAMES[SCISSORS], NAMES[ROCK], NAMES[PAPER]}, k -> choose(BUTTONS[Math.max(0, Math.min(2, k))]));
                    tell("asks");
                    for (long end = System.currentTimeMillis() + THINK_MS; choice < 0 && System.currentTimeMillis() < end; ) Roles.pause(80);
                    waits = false; int you = choice; shut();
                    if (you < 0) { tell("bored"); a.go(Player.LOWER); Brain.sayCategory(m, "rps.bored", true); Roles.pause(400); return; }
                    call(m);
                    int she = any();
                    if (she == you && ++draws > 3) she = (you + 1 + Brain.rnd.nextInt(2)) % 3;
                    a.kind = she; a.late = 0; a.go(Player.SWINGS);
                    Roles.pause(3 * SWING + 480);
                    int r = she == you ? 0 : beats(you, she) ? 1 : -1;
                    tell("show " + NAMES[you] + " " + NAMES[she] + (r == 0 ? " draw" : r > 0 ? " you" : " she"));
                    if (r != 0) Diary.count(r > 0 ? "win" : "lose");
                    if (bet && r != 0) { if (r > 0) { Bank.moves(m, null, 1); Cookie.toUser(pot); } else { Bank.moves(null, m, 1); Cookie.toHer(pot, m); } }
                    if (!noCards) Toast.show(r == 0 ? "A draw. Again!" : r > 0 ? "You win!" : "Mira wins!", "You: " + NAMES[you].toLowerCase() + ". Mira: " + NAMES[she].toLowerCase() + "." + (bet && r != 0 ? r > 0 ? " Both cookies are yours." : " She takes both cookies." : ""));
                    Brain.sayCategory(m, r == 0 ? "rps.draw" : bet ? r > 0 ? "rps.yours" : "rps.pay" : r > 0 ? "rps.lost" : "rps.won", true);
                    hush(m, bet ? 4600 : 3200);
                    if (r != 0) { feel(m, r > 0 ? 1 : 5, 0.6); a.go(Player.LOWER); Roles.pause(400); last = System.currentTimeMillis(); return; }
                    a.go(Player.READY); Roles.pause(300);
                }
            } finally { waits = false; shut(); back(pot, m); }
        });
    }
    private static void shut() { Toast c = card; card = null; if (c != null) c.shut(); }



}
