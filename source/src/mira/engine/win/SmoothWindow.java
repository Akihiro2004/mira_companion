package mira.engine.win;

import mira.engine.Extras;
import mira.engine.image.TranslucentWindow;
import mira.engine.win.jna.User32;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;
import java.awt.Component;

/**
 * Hands Windows a finished picture together with its place, in one step and from the drawing thread.
 * The original way moves the window first and repaints it later on the event thread, which is fine for 25 pictures a second, not for 60.
 */
public final class SmoothWindow {
    private interface Usr extends StdCallLibrary {
        int UpdateLayeredWindow(Pointer window, Pointer screen, Pointer place, Pointer size, Pointer source, Pointer from, int key, Pointer blend, int flags);
    }
    private interface Gdi extends StdCallLibrary {
        Pointer CreateCompatibleDC(Pointer dc);
        Pointer CreateDIBSection(Pointer dc, Pointer header, int usage, PointerByReference bits, Pointer section, int offset);
        Pointer SelectObject(Pointer dc, Pointer object);
        int DeleteObject(Pointer object);
        int DeleteDC(Pointer dc);
    }
    private interface Dwm extends StdCallLibrary { int DwmFlush(); int DwmGetWindowAttribute(Pointer window, int what, Pointer to, int size); }

    private static final class Lib {
        static final Usr usr = Native.load("user32", Usr.class);
        static final Gdi gdi = Native.load("gdi32", Gdi.class);
    }
    private static final class Screen { static final Dwm dwm = Native.load("dwmapi", Dwm.class); }

    private final WindowsTranslucentWindow win;
    private final Pointer hwnd;
    private final Memory args = new Memory(32);                  // place 0, size 8, from 16, blend 24
    private Pointer dc, bitmap, oldBitmap, bits;
    private int w, h;
    /** For the tests: everything so far to the side that nobody sees it. */
    public static volatile int shift = 0;
    private boolean closed, ghost;

    /** Never takes a click, is no window one can switch to. */
    public void ghost() { ghost = true; User32.INSTANCE.SetWindowLongW(hwnd, -20, User32.INSTANCE.GetWindowLongW(hwnd, -20) | 0x80000 | 0x20 | 0x80 | 0x8000000); }
    public Pointer handle() { return hwnd; }

    private SmoothWindow(WindowsTranslucentWindow win, Pointer hwnd) { this.win = win; this.hwnd = hwnd; }

    /** Null when this kind of window cannot do it (not Windows). The window may still be hidden. */
    public static SmoothWindow of(TranslucentWindow window) {
        if (!(window instanceof WindowsTranslucentWindow)) return null;
        WindowsTranslucentWindow t = (WindowsTranslucentWindow) window;
        if (!t.isDisplayable()) t.addNotify();
        Pointer p = Native.getComponentPointer((Component) t);
        if (p == null || User32.INSTANCE.IsWindow(p) == 0) return null;
        SmoothWindow s = new SmoothWindow(t, p);
        t.smooth = true;
        return s;
    }

    /** px: w x h, premultiplied ARGB; null: the same picture as before. False when Windows refused. */
    public synchronized boolean present(int[] px, int w, int h, int x, int y, int alpha) {
        if (closed) return false;
        if (dc == null || w != this.w || h != this.h) { free(); if (!make(w, h)) { free(); return false; } }
        int style = User32.INSTANCE.GetWindowLongW(hwnd, -20), want = style | 0x80000;
        want = ghost || Extras.isClickThrough() ? want | 0x20 : want & ~0x20;
        if (want != style) User32.INSTANCE.SetWindowLongW(hwnd, -20, want);
        if (px != null) bits.write(0, px, 0, w * h);
        args.setInt(0, x + shift); args.setInt(4, y); args.setInt(8, w); args.setInt(12, h); args.setInt(16, 0); args.setInt(20, 0);
        args.setInt(24, 0x01000000 | Math.max(0, Math.min(255, alpha)) << 16);
        return Lib.usr.UpdateLayeredWindow(hwnd, null, args, args.share(8), dc, args.share(16), 0, args.share(24), 2) != 0;
    }

    private boolean make(int w, int h) {
        dc = Lib.gdi.CreateCompatibleDC(null);
        if (dc == null) return false;
        Memory head = new Memory(40);
        head.clear();
        head.setInt(0, 40); head.setInt(4, w); head.setInt(8, -h); head.setShort(12, (short) 1); head.setShort(14, (short) 32);
        PointerByReference at = new PointerByReference();
        bitmap = Lib.gdi.CreateDIBSection(dc, head, 0, at, null, 0);
        if (bitmap == null || at.getValue() == null) return false;
        bits = at.getValue();
        oldBitmap = Lib.gdi.SelectObject(dc, bitmap);
        this.w = w; this.h = h;
        return true;
    }

    private void free() {
        if (dc != null && oldBitmap != null) Lib.gdi.SelectObject(dc, oldBitmap);
        if (bitmap != null) Lib.gdi.DeleteObject(bitmap);
        if (dc != null) Lib.gdi.DeleteDC(dc);
        dc = bitmap = oldBitmap = bits = null;
        w = h = 0;
    }

    /** Back to the original way of drawing (or the mascot is gone). */
    public synchronized void close() {
        if (closed) return;
        closed = true;
        free();
        win.smooth = false;
    }

    /** A window without the invisible border round it that Windows counts in (7 to 10 pixels, left, right and below). */
    public static java.awt.Rectangle seen(Pointer window, java.awt.Rectangle all) {
        try {
            if (window == null) return all;
            int[] in = EDGE.get(window);
            if (in == null || in[4] != all.width || in[5] != all.height) {
                in = edge(window, all);
                java.awt.Rectangle again = raw(window);                                   // it was moved between the two questions: ask again next time
                if (again != null && again.equals(all)) { if (EDGE.size() > 200) EDGE.clear(); EDGE.put(window, in); }
            }
            return new java.awt.Rectangle(all.x + in[0], all.y + in[1], all.width - in[0] - in[2], all.height - in[1] - in[3]);
        } catch (Throwable e) { return all; }
    }
    private static final java.util.Map<Pointer, int[]> EDGE = new java.util.concurrent.ConcurrentHashMap<Pointer, int[]>();
    private static java.awt.Rectangle raw(Pointer window) {
        mira.engine.win.jna.RECT r = new mira.engine.win.jna.RECT();
        return User32.INSTANCE.GetWindowRect(window, r) == 0 ? null : new java.awt.Rectangle(r.left, r.top, r.right - r.left, r.bottom - r.top);
    }
    private static int[] edge(Pointer window, java.awt.Rectangle all) {
        int[] none = {0, 0, 0, 0, all.width, all.height};
        Memory r = new Memory(16);
        if ( Screen.dwm.DwmGetWindowAttribute(window, 9, r, 16) != 0) return none;
        int l = r.getInt(0) - all.x, t = r.getInt(4) - all.y, right = all.x + all.width - r.getInt(8), b = all.y + all.height - r.getInt(12);
        if (Math.min(Math.min(l, t), Math.min(right, b)) < 0 || Math.max(Math.max(l, t), Math.max(right, b)) > 24) return none;       // measured in other pixels
        return new int[]{l, t, right, b, all.width, all.height};
    }
    /** Where that window is at this moment; null: gone. */
    public static java.awt.Rectangle now(Pointer window) {
        java.awt.Rectangle r = window == null || User32.INSTANCE.IsIconic(window) != 0 ? null : raw(window);
        return r == null ? null : seen(window, r);
    }
    /** The window the engine takes for the one to stand on. */
    public static Pointer standsOn() { return WindowsEnvironment.standsOn(); }
    public static mira.engine.environment.Area standsArea() { return WindowsEnvironment.activeIE; }
    static boolean ours(Pointer w) {
        com.sun.jna.ptr.IntByReference p = new com.sun.jna.ptr.IntByReference();
        com.sun.jna.platform.win32.User32.INSTANCE.GetWindowThreadProcessId(new com.sun.jna.platform.win32.WinDef.HWND(w), p);
        return p.getValue() == ME;
    }
    private static final int ME = com.sun.jna.platform.win32.Kernel32.INSTANCE.GetCurrentProcessId();

    /** Waits until the screen has shown the last picture. False when Windows cannot tell. */
    public static boolean waitForScreen() {
        try { return Screen.dwm.DwmFlush() == 0; } catch (Throwable t) { return false; }
    }
}
