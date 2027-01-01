package mira.pet;

import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinUser;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.util.Locale;

/** What is in front on the desktop, and whether anybody is there. Only looked at, never kept. */
public final class Desktop {
    private Desktop() {}
    static final boolean WIN = com.sun.jna.Platform.isWindows();
    /** Test hooks. */
    static volatile Rectangle mockFullscreen = null;
    static volatile Boolean mockLocked = null;
    static volatile Long mockIdle = null;

    /** Windows she never looks into. */
    private static final String[] PRIVATE = {"incognito", "inprivate", "private browsing", "password", "proton pass", "bitwarden", "keepass", "lastpass", "dashlane", "nordpass", "enpass"};
    static boolean blacklisted(String title) {
        String low = title.toLowerCase(Locale.ROOT);
        for (String k : PRIVATE) if (low.contains(k)) return true;
        return false;
    }

    static boolean locked() { return mockLocked != null ? mockLocked : Hush.asleep(); }

    /** Milliseconds since the last key press or mouse move anywhere (Windows only tells when, not what), or -1. */
    static long idleMillis() {
        if (mockIdle != null) return mockIdle;
        try {
            WinUser.LASTINPUTINFO i = new WinUser.LASTINPUTINFO();
            return User32.INSTANCE.GetLastInputInfo(i) ? (com.sun.jna.platform.win32.Kernel32.INSTANCE.GetTickCount() - i.dwTime) & 0xFFFFFFFFL : -1;
        } catch (Throwable t) { return -1; }
    }

    interface Look extends com.sun.jna.Library {
        Look I = com.sun.jna.Native.load("user32", Look.class);
        WinDef.HWND WindowFromPoint(WinDef.POINT.ByValue at); WinDef.HWND GetAncestor(WinDef.HWND h, int what);
    }

    public static boolean foregroundFullscreen() { return fullscreen() != null; }

    /** The screen that the program in front fills from edge to edge (a film, a game, a slideshow), or null. */
    static Rectangle fullscreen() {
        if (mockFullscreen != null) return mockFullscreen.isEmpty() ? null : mockFullscreen;
        try {
            WinDef.HWND h = User32.INSTANCE.GetForegroundWindow();
            for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) { Rectangle s = d.getDefaultConfiguration().getBounds(); if (fills(h, s)) return s; }
        } catch (Throwable e) { }
        return null;
    }
    /** Is this screen filled by one program, also while the user works on another screen? */
    static boolean filled(Rectangle s) {
        if (mockFullscreen != null) return mockFullscreen.contains(s);
        try {
            if (fills(User32.INSTANCE.GetForegroundWindow(), s)) return true;
            WinDef.POINT.ByValue at = new WinDef.POINT.ByValue(); at.x = s.x + s.width / 2; at.y = s.y + s.height / 2;
            WinDef.HWND h = Look.I.WindowFromPoint(at);
            return h != null && fills(Look.I.GetAncestor(h, 2), s);
        } catch (Throwable e) { return false; }
    }
    private static boolean fills(WinDef.HWND h, Rectangle s) {
        User32 u = User32.INSTANCE;
        if (h == null || !u.IsWindowVisible(h)) return false;
        char[] c = new char[128]; String cls = new String(c, 0, Math.max(0, u.GetClassName(h, c, c.length)));
        if (cls.startsWith("SunAwt") || cls.matches("Progman|WorkerW|Shell_TrayWnd|Windows\\.UI\\.Core\\.CoreWindow|XamlExplorerHostIslandWindow|MultitaskingViewFrame|ForegroundStaging")) return false;
        char[] t = new char[256]; if (new String(t, 0, Math.max(0, u.GetWindowText(h, t, t.length))).contains("Snipping")) return false;
        if ((u.GetWindowLong(h, WinUser.GWL_STYLE) & 0xC00000) == 0xC00000) return false;            // it has a title bar: only maximised, with the taskbar out of the way
        WinDef.RECT r = new WinDef.RECT();
        return u.GetWindowRect(h, r) && new Rectangle(r.left, r.top, r.right - r.left, r.bottom - r.top).contains(s);
    }
}
