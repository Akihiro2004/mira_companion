package mira.engine.win;

import mira.engine.Main;
import mira.engine.environment.Area;
import mira.engine.environment.Environment;
import mira.engine.win.jna.Dwmapi;
import mira.engine.win.jna.Gdi32;
import mira.engine.win.jna.RECT;
import mira.engine.win.jna.User32;
import com.sun.jna.NativeLong;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.LongByReference;

import java.awt.*;
import java.util.logging.Logger;

/**
 * Original Author: Yuki Yamada of <a href="http://www.group-finity.com/Shimeji/">Group Finity</a>
 * <p>
 * Currently developed by Shimeji-ee Group.
 */
class WindowsEnvironment extends Environment {
    public static Area workArea = new Area();

    public static Area activeIE = new Area();

    private static Pointer activeIEobject = null;


    private enum IEResult {
        INVALID,
        NOT_IE,
        IE_OUT_OF_BOUNDS,
        IE
    }

    private static final Logger log = Logger.getLogger(WindowsEnvironment.class.getName());

    /** Every window with a title, but not the desktop itself. Asked anew each time: many programs show a window first and give it its title later. */
    private static boolean isIE(final Pointer ie) {
        char[] title = new char[64]; int n = User32.INSTANCE.GetWindowTextW(ie, title, title.length);
        return n > 0 && !new String(title, 0, n).equals("Program Manager");
    }
    /** Something that lies over the others without being a window to the user: one can click through it, or it is a tool or a widget that is not in the taskbar. Often nothing of it is to be seen. */
    private static boolean overlay(Pointer w) {
        int style = User32.INSTANCE.GetWindowLongW(w, -20);
        return (style & 0x20) != 0 || (style & (0x80 | 0x8000000)) != 0 && (style & 0x40000) == 0;
    }

    private static IEResult isViableIE(Pointer ie) {
        if (User32.INSTANCE.IsWindowVisible(ie) != 0 && !overlay(ie)) {
            // metro apps can be closed or minimised and still be considered "visible" by User32
            // have to consider the new cloaked variable instead
            LongByReference flagsRef = new LongByReference();
            NativeLong result = Dwmapi.INSTANCE.DwmGetWindowAttribute(ie, Dwmapi.DWMWA_CLOAKED, flagsRef, 8);
            if (result.longValue() != 0x80070057 && (result.longValue() != 0 || flagsRef.getValue() != 0)) // unsupported on 7 so skip the check
            {
                return IEResult.NOT_IE;
            }

            /* int flags = User32.INSTANCE.GetWindowLongW(ie, User32.GWL_STYLE);
            if ((flags & User32.WS_MAXIMIZE) != 0) {
                return IEResult.INVALID;
            } */

            if (User32.INSTANCE.IsZoomed(ie) != 0) {
                return IEResult.INVALID;
            }

            if (isIE(ie) && User32.INSTANCE.IsIconic(ie) == 0) {
                Rectangle ieRect = getIERect(ie);
                if (ieRect.intersects(getScreenRect())) {
                    return IEResult.IE;
                } else {
                    return IEResult.IE_OUT_OF_BOUNDS;
                }
            }
        }

        return IEResult.NOT_IE;
    }

    /** The window she is on stays hers while it can be seen under her, also when another one comes to the front. */
    private static boolean keeps(Pointer w) {
        Point p = mira.pet.Ledges.on(activeIE);
        if (w == null || p == null || User32.INSTANCE.IsWindow(w) == 0 || isViableIE(w) != IEResult.IE) return false;
        final boolean[] free = {false};
        User32.INSTANCE.EnumWindows((o, data) -> {                  // from the top down to hers
            if (o.equals(w)) { free[0] = true; return false; }
            if (User32.INSTANCE.IsWindowVisible(o) == 0 || User32.INSTANCE.IsIconic(o) != 0 || (User32.INSTANCE.GetWindowLongW(o, -20) & 0x20) != 0 || cloaked(o) || SmoothWindow.ours(o)) return true;
            return !getIERect(o).contains(p.x, p.y + 4);
        }, null);
        return free[0];
    }
    private static boolean cloaked(Pointer w) {
        LongByReference f = new LongByReference();
        return Dwmapi.INSTANCE.DwmGetWindowAttribute(w, Dwmapi.DWMWA_CLOAKED, f, 8).longValue() == 0 && f.getValue() != 0;
    }

    static Pointer standsOn() { return activeIEobject; }

    private static Pointer findActiveIE() {
        if (keeps(activeIEobject)) return activeIEobject;
        activeIEobject = null;

        User32.INSTANCE.EnumWindows((ie, data) -> {
            switch (isViableIE(ie)) {
                case IE:
                    activeIEobject = ie;
                    return false;

                case IE_OUT_OF_BOUNDS:
                case NOT_IE: // Valid window but not interactive according to user settings
                    return true;

                case INVALID: // Something invalid is the foreground object
                default:
                    activeIEobject = null;
                    return false;
            }
        }, null);

        return activeIEobject;

        /* Pointer ie = User32.INSTANCE.GetWindow(User32.INSTANCE.GetForegroundWindow(), User32.GW_HWNDFIRST);
        boolean continueFlag = true;

        while (continueFlag && User32.INSTANCE.IsWindow(ie) != 0) {
            switch (isViableIE(ie)) {
                case IE:
                    return ie;

                case IE_OUT_OF_BOUNDS:
                case NOT_IE: // Valid window but not interactive according to user settings
                    ie = User32.INSTANCE.GetWindow(ie, User32.GW_HWNDNEXT);
                    break;

                case INVALID: // Something invalid is the foreground object
                    continueFlag = false;
                    break;
            }
        }

        return null; */
    }

    private static Rectangle getIERect(Pointer ie) {
        final RECT out = new RECT();
        User32.INSTANCE.GetWindowRect(ie, out);
        final RECT in = new RECT();
        if (getWindowRgnBox(ie, in) == User32.ERROR) {
            // log.log(Level.INFO, "getWindowRgnBox == User32.ERROR");
            in.left = 0;
            in.top = 0;
            in.right = out.right - out.left;
            in.bottom = out.bottom - out.top;
        }
        return SmoothWindow.seen(ie, new Rectangle(out.left + in.left, out.top + in.top, in.Width(), in.Height()));
    }

    private static int getWindowRgnBox(final Pointer window, final RECT rect) {

        Pointer hRgn = Gdi32.INSTANCE.CreateRectRgn(0, 0, 0, 0);
        try {
            if (User32.INSTANCE.GetWindowRgn(window, hRgn) == User32.ERROR) {
                return User32.ERROR;
            }
            Gdi32.INSTANCE.GetRgnBox(hRgn, rect);
            return 1;
        } finally {
            Gdi32.INSTANCE.DeleteObject(hRgn);
        }
    }

    private static boolean moveIE(final Pointer ie, final Rectangle rect) {

        if (ie == null) {
            return false;
        }

        final RECT out = new RECT();
        User32.INSTANCE.GetWindowRect(ie, out);
        final RECT in = new RECT();
        if (getWindowRgnBox(ie, in) == User32.ERROR) {
            // log.log(Level.INFO, "getWindowRgnBox == User32.ERROR");
            in.left = 0;
            in.top = 0;
            in.right = out.right - out.left;
            in.bottom = out.bottom - out.top;
        }

        final Rectangle all = new Rectangle(out.left, out.top, out.Width(), out.Height()), seen = getIERect(ie);
        User32.INSTANCE.MoveWindow(ie, rect.x - (seen.x - all.x), rect.y - (seen.y - all.y), rect.width + all.width - seen.width,
                rect.height + all.height - seen.height, 1);

        return true;
    }

    private static void restoreAllIEs() {
        User32.INSTANCE.EnumWindows(new User32.WNDENUMPROC() {
            int offset = 25;

            @Override
            public boolean callback(Pointer ie, Pointer data) {
                IEResult result = isViableIE(ie);
                if (result == IEResult.IE_OUT_OF_BOUNDS) {
                    final RECT workArea = new RECT();
                    User32.INSTANCE.SystemParametersInfoW(User32.SPI_GETWORKAREA, 0, workArea, 0);
                    final RECT rect = new RECT();
                    User32.INSTANCE.GetWindowRect(ie, rect);

                    rect.OffsetRect(workArea.left + offset - rect.left, workArea.top + offset - rect.top);
                    User32.INSTANCE.MoveWindow(ie, rect.left, rect.top, rect.Width(), rect.Height(), 1);
                    User32.INSTANCE.BringWindowToTop(ie);

                    offset += 25;
                }

                return true;
            }
        }, null);
    }

    @Override
    public void tick() {
        super.tick();
        workArea.set(getWorkAreaRect());

        final Pointer was = activeIEobject, is = findActiveIE();
        final Rectangle ieRect = getIERect(is);
        if (is != null && is.equals(was)) mira.pet.Ledges.ride(activeIE, ieRect);      // another window: she is not to be carried over to that one
        activeIE.setVisible(ieRect.intersects(getScreen().toRectangle()));
        activeIE.set(ieRect); activeIE.set(ieRect);                     // twice: whoever is on it has been carried already
    }

    @Override
    public void dispose() {
    }

    @Override
    public void moveActiveIE(final Point point) {
        moveIE(findActiveIE(), new Rectangle(point.x, point.y, activeIE.getWidth(), activeIE.getHeight()));
    }

    @Override
    public void restoreIE() {
        restoreAllIEs();
    }

    @Override
    public Area getWorkArea() {
        return workArea;
    }

    @Override
    public Area getActiveIE() {
        return activeIE;
    }

    @Override
    public String getActiveIETitle() {
        final Pointer ie = findActiveIE();

        final char[] title = new char[1024];

        final int titleLength = User32.INSTANCE.GetWindowTextW(ie, title, 1024);

        return new String(title, 0, titleLength);
    }

    private static Rectangle getWorkAreaRect() {
        final RECT rect = new RECT();
        User32.INSTANCE.SystemParametersInfoW(User32.SPI_GETWORKAREA, 0, rect, 0);
        return new Rectangle(rect.left, rect.top, rect.right - rect.left, rect.bottom - rect.top);
    }
}
