package mira.pet;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.win32.StdCallLibrary;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * How much the user needs every spot along the bottom of the screen, where she sits in focus mode. A coarse grid over that strip, each square from 0 (wallpaper) upwards:
 * whose window it is, how much there is to see (writing and buttons have many edges), whether it moves (a film, a chat), whether it changes while the user types (the line they write in),
 * and where the pointer works. What was learned about a window is remembered while Mira runs. Only these numbers: no picture is kept, and private windows are not looked at.
 */
final class Sight {
    private Sight() {}
    private static final Logger log = Logger.getLogger(Sight.class.getName());
    /** One dot at 100 %: letters are larger on a screen with a higher scale, and the squares with them. */
    static final int DOT = Math.max(1, (int) Math.round(Skin.S)), CELL = 16 * DOT;
    /** Test hooks: {x, y, w, h} gives the pixels; the windows, the topmost first, the one in front is the first. */
    interface Shot { int[] take(int x, int y, int w, int h); }
    static volatile Shot mockShot = null; static volatile List<Rectangle> mockWindows = null; static volatile String mockApp = null; static volatile Boolean mockTyping = null;
    static volatile double cost = 0;                                       // ms for one look

    /** What was seen of one program. */
    private static final class App {
        final int cols, rows; final float[] detail, moves, typed, heat; final boolean[] known; float[] was; long at;
        App(int cols, int rows) { this.cols = cols; this.rows = rows; int n = cols * rows; detail = new float[n]; moves = new float[n]; typed = new float[n]; heat = new float[n]; known = new boolean[n]; }
    }
    private static final Map<String, App> apps = new LinkedHashMap<String, App>(16, .75f, true) { @Override protected boolean removeEldestEntry(Map.Entry<String, App> e) { return size() > 10; } };

    /** The finished map; a new one takes its place, it is never changed. */
    private static final class Grid { Rectangle at; int cols, rows; float[] need; long since; }
    private static volatile Grid grid = null;
    private static volatile Thread eyes; private static volatile Rectangle strip; private static volatile Rectangle body = new Rectangle();
    /** Another window has come to the front, at that time. */
    static volatile long changed = 0;

    static boolean on() { return Cfg.on("FocusSight"); }
    static synchronized void start(Rectangle at) {
        strip = at; if (eyes != null && eyes.isAlive()) return;
        eyes = new Thread(Sight::loop, "Mira-Sight"); eyes.setDaemon(true); eyes.setPriority(Thread.MIN_PRIORITY); eyes.start();
    }
    static void stop() { Thread t = eyes; eyes = null; grid = null; if (t != null) t.interrupt(); }
    /** Where she is: there she only sees herself. */
    static void self(Rectangle r) { body = r; }

    /** From 0: how much would be in the way there. An unknown place costs nothing. */
    static double need(double x0, double x1, double y0) {
        Grid g = grid; if (g == null) return 0; double sum = 0, most = 0, n = 0;
        for (int c = Math.max(0, (int) ((x0 - g.at.x) / CELL)); c <= Math.min(g.cols - 1, (int) ((x1 - g.at.x) / CELL)); c++)
            for (int r = Math.max(0, (int) ((y0 - g.at.y) / CELL)); r < g.rows; r++) { double v = g.need[r * g.cols + c]; sum += v; most = Math.max(most, v); n++; }
        return n == 0 ? 0 : sum / n * .75 + most * .25;                                   // one important line under her counts too
    }
    static boolean ready() { return grid != null; }

    // ------------------------------------------------------------ looking

    private static void loop() {
        String front = ""; long due = 0, last = 0, stirred = 0; Point at = null; long idleWas = 0; boolean typing = false; int soon = 0;
        try {
            while (Thread.currentThread() == eyes) {
                Thread.sleep(200); long now = System.currentTimeMillis();
                if (Desktop.locked() || Cinema.on() || !Focus.on()) continue;
                Rectangle z = strip; Win.Scene s = scene(); if (z == null || s == null) continue;
                App a = app(s.key, z);
                // the user: writes, or works with the pointer
                Point c = Brain.cursorNow(); long idle = Desktop.idleMillis(); boolean still = c == null || c.equals(at), pressed = Petting.mockButton == null && mockShot == null && (Menus.button(false) || Menus.button(true));
                Boolean mt = mockTyping; if (mt != null) typing = mt; else if (idle >= 0 && idle < 220 && still && !pressed) { typing = true; stirred = now; } else if (!still || idle > 2500) typing = false;
                if (!still || idle >= 0 && idle < 400) stirred = now; at = c;
                if (c != null && idle < 60000 && z.x <= c.x && c.x < z.x + z.width) heat(a, z, c, pressed ? .5f : still ? .02f : .035f);
                if (!s.key.equals(front)) { front = s.key; changed = now; soon = 0; due = now + 350; }
                if (now < due) continue;
                if (!Hush.asleep()) { long t = System.nanoTime(); look(a, z, s, typing, last == 0 ? 0 : now - last); cost += ((System.nanoTime() - t) / 1e6 - cost) * .2; last = now; }
                due = now + (soon++ < 2 ? 900 : Perf.cpuBusy() ? 6000 : typing ? 800 : now - stirred < 4000 ? 1500 : 5000);
            }
        } catch (InterruptedException e) { } catch (Throwable t) { log.log(Level.WARNING, "sight", t); }
    }
    private static App app(String key, Rectangle z) {
        int cols = (z.width + CELL - 1) / CELL, rows = (z.height + CELL - 1) / CELL;
        synchronized (apps) { App a = apps.get(key); if (a == null || a.cols != cols || a.rows != rows) apps.put(key, a = new App(cols, rows)); return a; }
    }
    /** The pointer works here: the squares near it, and a little also when it is higher up. */
    private static void heat(App a, Rectangle z, Point c, float much) {
        int cx = (c.x - z.x) / CELL, cy = (c.y - z.y) / CELL; double up = Math.max(0, -cy) / 10.0; if (up > 2.5) return; much *= Math.exp(-up * up);
        for (int r = 0; r < a.rows; r++) for (int x = Math.max(0, cx - 7); x <= Math.min(a.cols - 1, cx + 7); x++) { int dy = cy < 0 ? 0 : r - cy; double d = (x - cx) * (x - cx) + dy * dy; int i = r * a.cols + x; a.heat[i] = Math.min(1, a.heat[i] + much * (float) Math.exp(-d / 14)); }
    }

    private static void look(App a, Rectangle z, Win.Scene s, boolean typing, long gone) {
        int cols = a.cols, rows = a.rows, n = cols * rows; long now = System.currentTimeMillis();
        float slow = (float) Math.pow(.5, gone / 180000.0), quick = (float) Math.pow(.5, gone / 25000.0), long2 = (float) Math.pow(.5, gone / 300000.0);
        Rectangle me = body; int[] px = s.secret ? null : shot(z.x, z.y, z.width, z.height); float[] lum = px == null ? null : new float[n * 4]; boolean fresh = a.was != null && now - a.at < 20000;
        for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) {
            int i = r * cols + c; a.heat[i] *= slow; a.moves[i] *= quick; a.typed[i] *= long2;
            Rectangle q = new Rectangle(z.x + c * CELL, z.y + r * CELL, CELL, CELL);
            if (px == null || me.intersects(q)) { if (lum != null) java.util.Arrays.fill(lum, i * 4, i * 4 + 4, -1); continue; }
            int edges = 0, all = 0, x0 = c * CELL, y0 = r * CELL; float[] quarter = new float[4]; int[] count = new int[4];
            for (int y = y0; y < Math.min(y0 + CELL, z.height - DOT); y += 2 * DOT) for (int x = x0; x < Math.min(x0 + CELL, z.width - DOT); x += 2 * DOT) {
                int v = light(px[y * z.width + x]); if (Math.abs(v - light(px[y * z.width + x + DOT])) > 26 || Math.abs(v - light(px[(y + DOT) * z.width + x])) > 26) edges++;
                int k = (y - y0) / (CELL / 2) * 2 + (x - x0) / (CELL / 2); quarter[k] += v; count[k]++; all++;
            }
            if (all == 0) continue;
            a.detail[i] = Math.min(1, edges / (all * .22f)); a.known[i] = true; float diff = 0;
            for (int k = 0; k < 4; k++) { float v = count[k] == 0 ? 0 : quarter[k] / count[k]; lum[i * 4 + k] = v; if (fresh && a.was[i * 4 + k] >= 0) diff = Math.max(diff, Math.abs(v - a.was[i * 4 + k])); }
            if (diff > 5) { a.moves[i] = Math.min(1, a.moves[i] + .3f); if (typing) a.typed[i] = 1; }
        }
        if (lum != null) { a.was = lum; a.at = now; }
        Rectangle caret = mockShot != null ? null : Win.caret(); if (caret != null) { caret.grow(150 * DOT, 26 * DOT); caret = caret.intersection(z); if (!caret.isEmpty()) for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) if (caret.intersects(z.x + c * CELL, z.y + r * CELL, CELL, CELL)) a.typed[r * cols + c] = 1; }
        // all of it together; what she covers herself is guessed from beside her
        float[] need = new float[n];
        for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) {
            int i = r * cols + c, x = z.x + c * CELL + CELL / 2, y = z.y + r * CELL + CELL / 2, k = s.top(x, y); float d = a.known[i] ? a.detail[i] : beside(a, r, c);
            if (k < 0) { need[i] = .10f * d + .5f * a.heat[i]; continue; }                                      // the wallpaper
            Rectangle w = s.windows.get(k); double u = Math.min(1, Math.abs(x - w.getCenterX()) / (w.width / 2.0)); boolean front = k == s.front;
            need[i] = (float) ((front ? .14 : .08) + (front ? .12 : .05) * (1 - u) + (x > w.x + w.width - 22 ? .12 : 0)            // more in the middle, and the bar at the edge
                + (front ? .60 : .38) * (s.secret && front ? .5 : d) + .55 * a.moves[i] + .95 * spread(a, r, c, me.contains(x, y)) + .55 * a.heat[i]);
        }
        Grid g = new Grid(); g.at = z; g.cols = cols; g.rows = rows; g.need = need; g.since = now; if (Focus.on()) grid = g;
    }
    /** A line somebody writes in is as wide as its field: what is beside the changed squares belongs to it. Behind her it only goes on if it is on both sides of her (or the screen ends there). */
    private static float spread(App a, int r, int c, boolean behind) {
        float less = behind ? .02f : .09f, v = 0, w = behind ? 1 : 0; int far = behind ? 16 : 6;
        for (int way = -1; way <= 1; way += 2) { float b = 0; for (int k = 0; k <= far; k++) { int x = c + way * k; if (x < 0 || x >= a.cols) { if (behind) b = 1; break; } b = Math.max(b, a.typed[r * a.cols + x] * (1 - k * less)); } v = Math.max(v, b); w = Math.min(w, b); }
        return behind ? w : v;
    }
    private static float beside(App a, int r, int c) {
        float v = 0; int n = 0; for (int way = -1; way <= 1; way += 2) for (int k = 1, near = 0; k < 18 && near < 5; k++) { int x = c + way * k; if (x < 0 || x >= a.cols) break; if (a.known[r * a.cols + x]) { v += a.detail[r * a.cols + x]; n++; near++; } }
        float up = 0; int m = 0; for (int k = 1; k <= r && m < 5; k++) if (a.known[(r - k) * a.cols + c]) { up += a.detail[(r - k) * a.cols + c]; m++; }
        return n + m == 0 ? .35f : Math.min(1, Math.max(n == 0 ? 0 : v / n, m == 0 ? 0 : up / m) + .08f);                       // text goes on beside her, and a list goes on below what is over her head
    }
    private static int light(int p) { return ((p >> 16 & 255) * 3 + (p >> 8 & 255) * 6 + (p & 255)) / 10; }
    private static int[] shot(int x, int y, int w, int h) { Shot k = mockShot; if (k != null) return k.take(x, y, w, h); if (!on()) return null; try { return Ledges.shot(x, y, w, h); } catch (Throwable t) { return null; } }

    // ------------------------------------------------------------ the windows

    private static Win.Scene scene() {
        List<Rectangle> k = mockWindows; if (k == null) { if (mockShot != null || !Desktop.WIN) return null; try { return Win.scene(); } catch (Throwable t) { log.log(Level.FINE, "windows", t); return null; } }
        Win.Scene s = new Win.Scene(); s.windows.addAll(k); s.front = k.isEmpty() ? -1 : 0; s.key = mockApp + k; return s;
    }
    private static final class Win {
        static final class Scene {
            final List<Rectangle> windows = new ArrayList<Rectangle>(); int front = -1; String key = ""; boolean secret;
            int top(int x, int y) { for (int i = 0; i < windows.size(); i++) if (windows.get(i).contains(x, y)) return i; return -1; }
        }
        interface U extends StdCallLibrary {
            U I = (U) Native.loadLibrary("user32", U.class);
            Pointer GetForegroundWindow(); int GetClassNameW(Pointer w, char[] c, int n); int GetWindowThreadProcessId(Pointer w, int[] pid); boolean GetGUIThreadInfo(int thread, Pointer info); boolean ClientToScreen(Pointer w, int[] p);
        }
        private static String cls(Pointer w) { char[] c = new char[96]; return new String(c, 0, Math.max(0, U.I.GetClassNameW(w, c, c.length))); }
        /** Every window one can see, the topmost first, without our own and those that one can click through. */
        static Scene scene() {
            final Scene s = new Scene(); final Pointer front = U.I.GetForegroundWindow(); final Rectangle z = strip;
            Reach.Win.U.I.EnumWindows((w, d) -> {
                try {
                    Reach.Win.U u = Reach.Win.U.I; if (!u.IsWindowVisible(w) || u.IsIconic(w) || (u.GetWindowLongW(w, -20) & 0x20) != 0) return true;
                    Rectangle r = Reach.Win.rect(w); if (r == null || r.width < 40 || r.height < 24 || !r.intersects(z)) { if (w.equals(front)) s.key = cls(w) + "|" + Pointer.nativeValue(w) + "|" + r; return true; }
                    int[] hidden = new int[1]; if (Reach.Win.D.I.DwmGetWindowAttribute(w, 14, hidden, 4) == 0 && hidden[0] != 0) return true;
                    String c = cls(w); if (c.startsWith("SunAwt") || c.matches("Progman|WorkerW|Shell_TrayWnd|Shell_SecondaryTrayWnd|Windows\\.UI\\.Core\\.CoreWindow|Xaml.*|ForegroundStaging")) return true;
                    r = mira.engine.win.SmoothWindow.seen(w, r); s.windows.add(r);
                    if (w.equals(front)) { s.front = s.windows.size() - 1; s.key = c + "|" + Pointer.nativeValue(w) + "|" + r; s.secret = Desktop.blacklisted(Reach.Win.title(w)); }
                } catch (Throwable t) { log.log(Level.FINE, "window", t); }
                return true;
            }, null);
            if (s.front < 0 && s.key.isEmpty()) s.front = s.windows.isEmpty() ? -1 : 0;                      // the taskbar or our own menu is in front: the one below it is meant
            return s;
        }
        /** Where the text cursor of the program in front blinks, if it tells. */
        static Rectangle caret() {
            try {
                Pointer w = U.I.GetForegroundWindow(); if (w == null) return null; Memory i = new Memory(72); i.clear(); i.setInt(0, 72);
                if (!U.I.GetGUIThreadInfo(U.I.GetWindowThreadProcessId(w, null), i)) return null; Pointer c = i.getPointer(48); int h = i.getInt(68) - i.getInt(60); if (c == null || h <= 0) return null;
                int[] p = {i.getInt(56), i.getInt(60)}; return U.I.ClientToScreen(c, p) ? new Rectangle(p[0], p[1], 2, h) : null;
            } catch (Throwable t) { return null; }
        }
    }
}
