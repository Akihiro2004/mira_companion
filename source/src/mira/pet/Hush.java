package mira.pet;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;

/**
 * No sound: told so in the menu (until the next start, or until a song is asked for; the captions stay), or because the screen is locked.
 * While it is locked they also stand still and say nothing; a reminder waits until the user is back.
 */
public final class Hush {
    private Hush() {}
    private static volatile boolean asleep = false;

    static boolean silent() { return asleep; }
    /** Read by the engine in every step. */
    public static boolean asleep() { return asleep; }


    /** Once a second. True: nothing more to do, nobody is there. */
    static boolean look() {
        boolean now = Cfg.on("LockRest") && locked();
        if (now && !asleep) { asleep = true; AudioOut.stopAll(); }
        else if (!now) asleep = false;
        return now;
    }

    private static boolean locked() {
        if (Desktop.mockLocked != null) return Desktop.mockLocked;
        try { return Win.locked(); } catch (Throwable t) { return false; }
    }

    /** Windows itself says whether the session is locked, in every language. */
    private static final class Win {
        interface Wts extends StdCallLibrary {
            Wts I = Native.load("wtsapi32", Wts.class);
            boolean WTSQuerySessionInformationW(Pointer server, int session, int what, PointerByReference to, IntByReference size);
            void WTSFreeMemory(Pointer p);
        }
        static boolean locked() {
            PointerByReference p = new PointerByReference(); IntByReference n = new IntByReference();
            if (!Wts.I.WTSQuerySessionInformationW(null, -1, 25, p, n) || p.getValue() == null) return false;      // the current session, WTSSessionInfoEx
            try { return n.getValue() >= 20 && p.getValue().getInt(0) == 1 && p.getValue().getInt(16) == 0; }       // level 1; flags: 0 locked, 1 not, -1 unknown
            finally { Wts.I.WTSFreeMemory(p.getValue()); }
        }
    }
}
