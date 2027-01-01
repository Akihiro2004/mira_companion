package mira.pet;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Her hands and eyes on the computer in advanced mode: what is on the screen, and real clicks, keys and windows. Only Agent uses it, and only while she works on something the user asked for. */
final class Hands {
    private Hands() {}
    private static final Logger log = Logger.getLogger(Hands.class.getName());

    interface U extends StdCallLibrary {
        U I = (U) Native.loadLibrary("user32", U.class);
        int SendInput(int n, Pointer in, int size);
        boolean SetCursorPos(int x, int y);
        boolean GetCursorPos(int[] p);
        Pointer GetForegroundWindow();
        boolean SetForegroundWindow(Pointer w);
        boolean ShowWindow(Pointer w, int how);
        boolean PostMessageW(Pointer w, int what, Pointer a, Pointer b);
        int GetClassNameW(Pointer w, char[] t, int n);
        int GetWindowThreadProcessId(Pointer w, IntByReference pid);
        boolean SetWindowDisplayAffinity(Pointer w, int how);
        boolean SetWindowPos(Pointer w, Pointer after, int x, int y, int cx, int cy, int flags);
        short VkKeyScanW(char c);
        short GetAsyncKeyState(int key);
        Pointer GetDC(Pointer w);
        int ReleaseDC(Pointer w, Pointer dc);
    }
    private interface G extends StdCallLibrary {
        G I = (G) Native.loadLibrary("gdi32", G.class);
        Pointer CreateCompatibleDC(Pointer dc);
        Pointer CreateDIBSection(Pointer dc, Pointer info, int use, Pointer[] bits, Pointer section, int offset);
        Pointer SelectObject(Pointer dc, Pointer o);
        int SetStretchBltMode(Pointer dc, int mode);
        boolean SetBrushOrgEx(Pointer dc, int x, int y, Pointer old);
        boolean StretchBlt(Pointer to, int x, int y, int w, int h, Pointer from, int sx, int sy, int sw, int sh, int how);
        boolean DeleteObject(Pointer o);
        boolean DeleteDC(Pointer dc);
        boolean GdiFlush();
    }
    /** windows/eyes.cpp */
    private interface Eyes extends com.sun.jna.Library {
        Eyes I = (Eyes) Native.loadLibrary(new File("lib/eyes.dll").getAbsolutePath(), Eyes.class);
        int look(Pointer window, int words, char[] to, int room);
        int what(int x, int y, int typing, char[] to, int room);
        int named(Pointer window, char[] sort, char[] to, int room);
    }

    // ------------------------------------------------------------------ for the tests: nothing real is touched

    static volatile java.util.function.Consumer<String> mock;
    static volatile List<Win> mockWindows; static volatile List<Thing> mockThings; static volatile Thing mockWhat; static volatile Point mockUser;
    private static boolean told(String s) { java.util.function.Consumer<String> c = mock; if (c == null) return false; c.accept(s); return true; }

    // ------------------------------------------------------------------ what there is

    /** Something one can click, as Windows names it. */
    static final class Thing { int id; final String kind, name; final Rectangle r; final boolean secret; Thing(String kind, String name, Rectangle r, boolean secret) { this.kind = kind; this.name = name; this.r = r; this.secret = secret; } }
    static final class Win { int id; final Pointer w; final String title, app, sort; final Rectangle r; final boolean hidden, secret; Win(Pointer w, String title, String app, String sort, Rectangle r, boolean hidden) { this.w = w; this.title = title; this.app = app; this.sort = sort; this.r = r; this.hidden = hidden; secret = Desktop.blacklisted(title) || veiled(w, app); } }

    /** What she saw. Places are told to the model in the pixels of the picture: k of them for one on the screen. */
    static final class Look {
        Rectangle screen; int nr, of; double k; Win front; List<Win> windows = new ArrayList<Win>(); List<Thing> things = new ArrayList<Thing>(); byte[] jpg;
        int px(double x) { return (int) Math.round((x - screen.x) * k); } int py(double y) { return (int) Math.round((y - screen.y) * k); }
        Point real(double x, double y) { return new Point((int) Math.round(screen.x + Math.max(0, Math.min(screen.width - 1, x / k))), (int) Math.round(screen.y + Math.max(0, Math.min(screen.height - 1, y / k)))); }
        String words(boolean eyes) {
            StringBuilder b = new StringBuilder("Screen " + nr + " of " + of + ", " + (int) Math.round(screen.width * k) + " x " + (int) Math.round(screen.height * k) + " pixels.\nWindows:\n");
            for (Win w : windows) b.append("  w").append(w.id).append(w == front ? " (in front) " : w.hidden ? " (minimized) " : " ").append(w.secret ? "a private window, not yours to see or touch" : '"' + cut(w.title, 90) + '"' + (w.app.isEmpty() ? "" : " - " + w.app)).append('\n');
            if (windows.isEmpty()) b.append("  none\n");
            if (things.isEmpty()) b.append(front != null && !front.secret ? "This window does not tell what is in it" + (eyes ? ", use the picture.\n" : ".\n") : "");
            else { b.append("In the window in front (number, kind, name, middle):\n"); for (Thing t : things) b.append("  ").append(t.id).append(' ').append(t.kind).append(t.name.isEmpty() ? "" : " \"" + t.name + '"').append(t.secret ? " (password)" : "").append(" @ ").append(px(t.r.getCenterX())).append(',').append(py(t.r.getCenterY())).append('\n'); }
            return b.toString();
        }
    }
    static String cut(String s, int n) { return s.length() <= n ? s : s.substring(0, n - 1) + "…"; }

    private static final java.util.Map<Pointer, Boolean> veils = new java.util.concurrent.ConcurrentHashMap<Pointer, Boolean>();
    /** A private window of Chrome or one of its kin: the title does not say so, the button of the profile does. When it does not answer it counts as private. */
    private static boolean veiled(Pointer w, String app) {
        if (w == null || !app.toLowerCase(java.util.Locale.ROOT).matches("chrome|chromium|brave|vivaldi|thorium|arc|msedge")) return false; Boolean known = veils.get(w); if (known != null) return known;
        char[] to = new char[200]; int n; try { n = Eyes.I.named(w, "AvatarToolbarButton\0".toCharArray(), to, to.length); } catch (Throwable t) { return true; } if (n < 0) return true; if (n == 0) return false;
        boolean yes = new String(to, 0, n).toLowerCase(java.util.Locale.ROOT).matches("(?s).*(incogni|inkogni|inc\u00f3gni|\u0438\u043d\u043a\u043e\u0433\u043d|\u0456\u043d\u043a\u043e\u0433\u043d|samaran|penyamaran|priv\u00e9e|privat|an\u00f4nima|an\u00f3nima|gizli|\u1ea9n danh|\u30b7\u30fc\u30af\u30ec\u30c3\u30c8|\uc2dc\ud06c\ub9bf|\u65e0\u75d5|\u7121\u75d5|\u0627\u0644\u062a\u062e\u0641\u064a).*"); veils.put(w, yes); return yes;
    }
    /** All windows with a title, the one in front first. Not her own. */
    static List<Win> windows() {
        if (mockWindows != null) { int n = 0; for (Win w : mockWindows) w.id = ++n; return new ArrayList<Win>(mockWindows); }
        final List<Win> l = new ArrayList<Win>();
        Reach.Win.U.I.EnumWindows((w, d) -> {
            try {
                Reach.Win.U u = Reach.Win.U.I; if (!u.IsWindowVisible(w) || u.GetWindowTextLengthW(w) == 0 || ours(w)) return true;
                int[] cloak = new int[1]; if (Reach.Win.D.I.DwmGetWindowAttribute(w, 14, cloak, 4) == 0 && cloak[0] != 0) return true;
                int ex = u.GetWindowLongW(w, -20); String sort = sort(w); if ((ex & 0x80) != 0 && (ex & 0x40000) == 0 || sort.equals("Progman")) return true;
                boolean hidden = u.IsIconic(w); Rectangle r = Reach.Win.rect(w); if (r == null || !hidden && (r.width < 40 || r.height < 20)) return true;
                l.add(new Win(w, Reach.Win.title(w), app(w), sort, hidden ? r : mira.engine.win.SmoothWindow.seen(w, r), hidden));
            } catch (Throwable t) { }
            return l.size() < 24;
        }, null);
        int n = 0; for (Win w : l) w.id = ++n; return l;
    }
    static boolean ours(Pointer w) { if (w == null) return false; IntByReference p = new IntByReference(); U.I.GetWindowThreadProcessId(w, p); return p.getValue() == Kernel32.INSTANCE.GetCurrentProcessId(); }
    static String sort(Pointer w) { char[] t = new char[200]; return new String(t, 0, Math.max(0, U.I.GetClassNameW(w, t, t.length))); }
    private static String app(Pointer w) {
        IntByReference p = new IntByReference(); U.I.GetWindowThreadProcessId(w, p); WinNT.HANDLE h = Kernel32.INSTANCE.OpenProcess(0x1000, false, p.getValue()); if (h == null) return "";
        try { char[] c = new char[1024]; IntByReference n = new IntByReference(c.length); return Kernel32.INSTANCE.QueryFullProcessImageName(h, 0, c, n) ? new File(new String(c, 0, n.getValue())).getName().replaceFirst("(?i)\\.exe$", "") : ""; } finally { Kernel32.INSTANCE.CloseHandle(h); }
    }

    private static volatile Pointer last;
    /** The window the user works in: when her own little bar is in front, the one before. */
    static Pointer front() {
        if (mock != null) return null; Pointer f = U.I.GetForegroundWindow();
        if (f != null && !ours(f)) { String t = sort(f); if (!t.equals("Shell_TrayWnd") && !t.equals("Progman") && !t.equals("WorkerW")) last = f; return f; }
        return last != null && Reach.Win.U.I.IsWindow(last) ? last : null;
    }
    /** Brings it in front of the others. */
    static void raise(Pointer w) {
        if (mock != null || w == null) return; if (Reach.Win.U.I.IsIconic(w)) U.I.ShowWindow(w, 9);
        if (w.equals(U.I.GetForegroundWindow())) return; mouse(0x0001, 0);                                    // Windows only lets the program do that which gave the last input
        U.I.SetForegroundWindow(w); for (int i = 0; i < 20 && !w.equals(U.I.GetForegroundWindow()); i++) rest(20);
    }
    static void rest(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }

    static List<Rectangle> screens() {
        List<Rectangle> l = new ArrayList<Rectangle>(); for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) l.add(d.getDefaultConfiguration().getBounds()); return l;
    }

    /** nr 0: the screen with the window in front. */
    static Look look(int nr, boolean eyes) {
        Look l = new Look(); List<Rectangle> s = screens(); l.of = s.size(); l.windows = windows(); Pointer f = front();
        for (Win w : l.windows) if (!w.hidden && (f == null ? l.front == null : w.w.equals(f))) l.front = w;
        int at = nr - 1; if (at < 0 || at >= s.size()) { at = 0; if (l.front != null) for (int i = 0; i < s.size(); i++) if (s.get(i).contains(l.front.r.getCenterX(), l.front.r.getCenterY())) at = i; }
        l.screen = s.get(at); l.nr = at + 1; l.k = size(l.screen.width, l.screen.height);
        if (l.front != null && !l.front.secret) l.things = things(l.front.w, l.screen, eyes ? 110 : 190, !eyes);
        if (eyes) l.jpg = picture(l); return l;
    }
    /** As large as all models take a picture without making it smaller themselves: 1568 pixels a side, 1568 tiles of 28 x 28. */
    static double size(int w, int h) { double k = Math.min(1, 1568.0 / Math.max(w, h)); while (Math.ceil(Math.round(w * k) / 28.0) * Math.ceil(Math.round(h * k) / 28.0) > 1568) k *= .995; return k; }

    static List<Thing> read(String lines) {
        List<Thing> l = new ArrayList<Thing>();
        for (String s : lines.split("\n")) { String[] p = s.split("\t", 7); if (p.length < 7) continue; try { int x = Integer.parseInt(p[2]), y = Integer.parseInt(p[3]); l.add(new Thing(p[0], p[6], new Rectangle(x, y, Integer.parseInt(p[4]) - x, Integer.parseInt(p[5]) - y), p[1].equals("1"))); } catch (NumberFormatException e) { } }
        return l;
    }
    private static List<Thing> things(Pointer w, Rectangle screen, int most, boolean words) {
        List<Thing> all = mockThings != null ? mockThings : new ArrayList<Thing>(), l = new ArrayList<Thing>();
        if (mockThings == null) try { char[] to = new char[120000]; int n = Eyes.I.look(w, words ? 1 : 0, to, to.length); if (n > 0) all = read(new String(to, 0, n)); } catch (Throwable t) { log.log(Level.WARNING, "eyes", t); }
        for (Thing t : all) {
            if (l.size() >= most) break; if (t.r.width < 4 || t.r.height < 4 || !screen.contains(t.r.getCenterX(), t.r.getCenterY()) || t.name.isEmpty() && !t.kind.equals("field")) continue;
            boolean twice = false; for (Thing o : l) twice |= o.name.equals(t.name) && Math.abs(o.r.getCenterX() - t.r.getCenterX()) < 12 && Math.abs(o.r.getCenterY() - t.r.getCenterY()) < 12; if (twice) continue;
            t.id = l.size() + 1; l.add(t);
        }
        return l;
    }
    /** What is at this place, or where the keys go (p null). Null: unknown. */
    static Thing what(Point p) {
        if (mock != null) return mockWhat;
        if (p != null) through(true);
        try { char[] to = new char[1000]; int n = Eyes.I.what(p == null ? 0 : p.x, p == null ? 0 : p.y, p == null ? 1 : 0, to, to.length); List<Thing> l = n > 0 ? read(new String(to, 0, n)) : Collections.<Thing>emptyList(); return l.isEmpty() ? null : l.get(0); } catch (Throwable t) { return null; } finally { if (p != null) through(false); }
    }

    // ------------------------------------------------------------------ pictures of the screen

    /** That part of the screen, this large. */
    static int[] shot(Rectangle r, int w, int h) {
        Pointer sc = U.I.GetDC(null), mem = null, bm = null, old = null; if (sc == null) return null;
        try {
            mem = G.I.CreateCompatibleDC(sc); Memory info = new Memory(44); info.clear(); info.setInt(0, 40); info.setInt(4, w); info.setInt(8, -h); info.setShort(12, (short) 1); info.setShort(14, (short) 32);
            Pointer[] bits = new Pointer[1]; bm = G.I.CreateDIBSection(sc, info, 0, bits, null, 0); if (mem == null || bm == null || bits[0] == null) return null; old = G.I.SelectObject(mem, bm);
            G.I.SetStretchBltMode(mem, 4); G.I.SetBrushOrgEx(mem, 0, 0, null); if (!G.I.StretchBlt(mem, 0, 0, w, h, sc, r.x, r.y, r.width, r.height, 0x00CC0020)) return null; G.I.GdiFlush();
            return bits[0].getIntArray(0, w * h);
        } finally { if (old != null) G.I.SelectObject(mem, old); if (bm != null) G.I.DeleteObject(bm); if (mem != null) G.I.DeleteDC(mem); U.I.ReleaseDC(null, sc); }
    }
    /** The same without her own windows. */
    private static int[] bare(Rectangle r, int w, int h) { List<Pointer> mine = mine(); try { for (Pointer m : mine) U.I.SetWindowDisplayAffinity(m, 0x11); for (int i = 0; i < 2; i++) if (!mira.engine.win.SmoothWindow.waitForScreen()) rest(17); return shot(r, w, h); } catch (Throwable t) { log.log(Level.WARNING, "picture", t); return null; } finally { for (Pointer m : mine) U.I.SetWindowDisplayAffinity(m, 0); } }
    static volatile java.util.function.Function<Rectangle, BufferedImage> mockPatch;
    /** What can be seen there without her, to draw it for a moment (Touch). Goes nowhere. */
    static BufferedImage patch(Rectangle r) { if (mock != null) return mockPatch == null ? null : mockPatch.apply(r); int[] p = bare(r, r.width, r.height); if (p == null) return null; BufferedImage i = new BufferedImage(r.width, r.height, BufferedImage.TYPE_INT_RGB); i.getRaster().setDataElements(0, 0, r.width, r.height, p); return i; }
    /** She, her bar and her words are not in it, and private windows are grey. */
    private static byte[] picture(Look l) {
        int w = (int) Math.round(l.screen.width * l.k), h = (int) Math.round(l.screen.height * l.k); int[] p = null;
        if (mock != null) p = new int[w * h];
        else p = bare(l.screen, w, h);
        if (p == null) return null;
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); im.getRaster().setDataElements(0, 0, w, h, p); java.awt.Graphics2D g = im.createGraphics(); g.setColor(java.awt.Color.GRAY);
        for (int i = l.windows.size() - 1; i >= 0; i--) { Win x = l.windows.get(i); if (x.secret && !x.hidden) g.fillRect(l.px(x.r.x), l.py(x.r.y), (int) Math.ceil(x.r.width * l.k) + 1, (int) Math.ceil(x.r.height * l.k) + 1); } g.dispose();      // also where another window is over it: better too much than too little
        return jpg(im);
    }
    static byte[] jpg(BufferedImage im) {
        javax.imageio.ImageWriter w = javax.imageio.ImageIO.getImageWritersByFormatName("jpeg").next();
        try (ByteArrayOutputStream b = new ByteArrayOutputStream(); javax.imageio.stream.ImageOutputStream o = new javax.imageio.stream.MemoryCacheImageOutputStream(b)) {
            javax.imageio.ImageWriteParam q = w.getDefaultWriteParam(); q.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT); q.setCompressionQuality(.82f); w.setOutput(o); w.write(null, new javax.imageio.IIOImage(im, null, null), q); o.flush(); return b.toByteArray();
        } catch (java.io.IOException e) { return null; } finally { w.dispose(); }
    }
    private static List<Pointer> mine() {
        List<Pointer> l = new ArrayList<Pointer>(); for (java.awt.Window w : java.awt.Window.getWindows()) try { if (w.isDisplayable() && w.isVisible()) { Pointer p = Native.getComponentPointer(w); if (p != null) l.add(p); } } catch (Throwable t) { } return l;
    }
    /** Waits until nothing moves there any more, not longer than this. */
    static void settle(Rectangle r, long most) {
        if (mock != null) return; int[] was = null; long end = System.currentTimeMillis() + most; rest(120);
        while (System.currentTimeMillis() < end) {
            int[] p; try { p = shot(r, 96, 54); } catch (Throwable t) { return; } if (p == null) return;
            if (was != null) { int odd = 0; for (int i = 0; i < p.length; i++) if (Math.abs((p[i] >> 8 & 255) - (was[i] >> 8 & 255)) > 10) odd++; if (odd < p.length / 60) return; } was = p; rest(170);
        }
    }

    // ------------------------------------------------------------------ mouse and keys

    private static volatile Point put;
    static Point cursor() { if (mock != null) return mockUser != null ? mockUser : put; int[] p = new int[2]; return U.I.GetCursorPos(p) ? new Point(p[0], p[1]) : null; }
    /** The user has moved the mouse since she did: it is theirs then. */
    static boolean taken() { Point c = cursor(), p = put; return p != null && c != null && Math.abs(c.x - p.x) + Math.abs(c.y - p.y) > 24; }
    /** She has not touched the mouse yet, or gives it back. */
    static void forget() { put = null; }
    static void move(Point p) { put = p; if (!told("move " + p.x + "," + p.y)) { U.I.SetCursorPos(p.x, p.y); Point c = cursor(); if (c != null) put = c; } }
    private static final List<Pointer> open = new ArrayList<Pointer>();
    /** Her own windows (she, the bar, her words) let the mouse through while she clicks: else she would click on herself. */
    private static synchronized void through(boolean yes) {
        mira.engine.win.jna.User32 u = mira.engine.win.jna.User32.INSTANCE; mira.engine.Extras.passing = yes;                       // also for the pictures of her that come in the meantime
        if (yes) { for (Pointer p : mine()) { int s = u.GetWindowLongW(p, -20); if ((s & 0x80000) != 0 && (s & 0x20) == 0) { u.SetWindowLongW(p, -20, s | 0x20); open.add(p); } } }
        else { for (Pointer p : open) u.SetWindowLongW(p, -20, u.GetWindowLongW(p, -20) & ~0x20); open.clear(); }
    }
    private static void mouse(int how, int data) { Memory m = new Memory(40); m.clear(); m.setInt(0, 0); m.setInt(16, data); m.setInt(20, how); U.I.SendInput(1, m, 40); }
    static void button(boolean right, boolean down) { if (told((right ? "right " : "left ") + (down ? "down" : "up"))) return; boolean second = right != (com.sun.jna.platform.win32.User32.INSTANCE.GetSystemMetrics(23) != 0); if (down) through(true); mouse(second ? down ? 0x08 : 0x10 : down ? 0x02 : 0x04, 0); if (!down) { rest(50); through(false); } }
    static void press(boolean right) { button(right, true); if (mock == null) { rest(45); Point p = put, c = cursor(); if (p != null && c != null && !c.equals(p) && !taken()) U.I.SetCursorPos(p.x, p.y); } button(right, false); }
    /** Notches of the wheel: up and right are positive. */
    static void wheel(int notches, boolean sideways) { if (!told("wheel " + notches + (sideways ? " sideways" : ""))) { through(true); mouse(sideways ? 0x1000 : 0x0800, notches * 120); rest(12); through(false); } }

    private static void key(int vk, int scan, int flags) { Memory m = new Memory(40); m.clear(); m.setInt(0, 1); m.setShort(8, (short) vk); m.setShort(10, (short) scan); m.setInt(12, flags); U.I.SendInput(1, m, 40); }
    static volatile long escape;                                              // when she pressed Esc herself
    private static final String[] NAMES = {"ctrl", "shift", "alt", "win", "enter", "tab", "escape", "backspace", "delete", "insert", "home", "end", "pageup", "pagedown", "left", "up", "right", "down", "space", "capslock", "printscreen", "menu", "volumeup", "volumedown", "volumemute", "playpause", "nexttrack", "previoustrack"};
    private static final int[] CODES = {0x11, 0x10, 0x12, 0x5B, 0x0D, 0x09, 0x1B, 0x08, 0x2E, 0x2D, 0x24, 0x23, 0x21, 0x22, 0x25, 0x26, 0x27, 0x28, 0x20, 0x14, 0x2C, 0x5D, 0xAF, 0xAE, 0xAD, 0xB3, 0xB0, 0xB1};
    private static int code(String k) {
        k = k.trim().toLowerCase(Locale.ROOT).replaceAll("(?<=\\w)[ _-](?=\\w)", "");
        switch (k) { case "control": case "cmd": case "command": k = "ctrl"; break; case "option": k = "alt"; break; case "windows": case "super": case "meta": k = "win"; break; case "return": k = "enter"; break; case "esc": k = "escape"; break; case "del": k = "delete"; break; case "pgup": k = "pageup"; break; case "pgdn": case "pgdown": k = "pagedown"; break; case "arrowleft": case "arrowright": case "arrowup": case "arrowdown": k = k.substring(5); break; case "spacebar": case "": k = "space"; break; case "plus": k = "+"; break; case "minus": k = "-"; break; default: }
        int i = Arrays.asList(NAMES).indexOf(k); if (i >= 0) return CODES[i]; if (k.matches("f([1-9]|1\\d|2[0-4])")) return 0x6F + Integer.parseInt(k.substring(1));
        if (k.length() != 1) return -1; char c = k.charAt(0); if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') return Character.toUpperCase(c); short v = U.I.VkKeyScanW(c); return v == -1 ? -1 : v & 0xFF;
    }
    /** "ctrl+shift+t". Null: done; else what is wrong with it. */
    static String keys(String chord) {
        String[] k = chord.trim().endsWith("+") && chord.trim().length() > 1 ? (chord.trim().replaceAll("\\+*$", "") + "+plus").split("\\+") : chord.trim().equals("+") ? new String[]{"plus"} : chord.trim().split("\\s*\\+\\s*"); int[] c = new int[k.length]; for (int i = 0; i < k.length; i++) if ((c[i] = code(k[i])) < 0) return "There is no key \"" + k[i] + "\".";
        List<Integer> l = new ArrayList<Integer>(); for (int x : c) l.add(x);
        if (l.contains(0x11) && l.contains(0x12) && l.contains(0x2E) || l.contains(0x5B) && l.contains((int) 'L')) return "Those keys belong to the user.";
        if (l.contains(0x1B)) escape = System.currentTimeMillis();
        if (told("keys " + chord)) return null;
        for (int x : c) { key(x, 0, far(x)); rest(12); } rest(25); for (int i = c.length - 1; i >= 0; i--) { key(c[i], 0, far(c[i]) | 2); rest(8); } return null;
    }
    private static int far(int vk) { return vk >= 0x21 && vk <= 0x2E || vk == 0x5B || vk == 0x5D || vk >= 0xAD && vk <= 0xB3 ? 1 : 0; }
    /** These letters, whatever the keyboard has on it. A new line is Enter, or Shift and Enter where Enter would send. */
    static void type(String s, boolean soft) {
        if (told("type " + s)) return;
        for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c == '\r') continue; if (c == '\n') { if (soft) key(0x10, 0, 0); key(0x0D, 0, 0); key(0x0D, 0, 2); if (soft) key(0x10, 0, 2); } else if (c == '\t') { key(0x09, 0, 0); key(0x09, 0, 2); } else { key(0, c, 4); key(0, c, 6); } }
    }

    // ------------------------------------------------------------------ windows and programs

    static void place(Win w, int x, int y) { if (!told("window " + w.title + " " + x + "," + y)) { Rectangle all = Reach.Win.rect(w.w); Rectangle in = all == null ? w.r : mira.engine.win.SmoothWindow.seen(w.w, all); if (all != null) Reach.Win.put(w.w, x - (in.x - all.x), y - (in.y - all.y), false); } }
    static void size(Win w, Rectangle r) { if (!told("window " + w.title + " " + r.x + "," + r.y + " " + r.width + "x" + r.height)) { Rectangle all = Reach.Win.rect(w.w), in = all == null ? w.r : mira.engine.win.SmoothWindow.seen(w.w, all); if (all != null) U.I.SetWindowPos(w.w, null, r.x - (in.x - all.x), r.y - (in.y - all.y), r.width + all.width - in.width, r.height + all.height - in.height, 0x0014); } }
    /** 3 as large as the screen, 6 down to the taskbar, 9 back. */
    static void show(Win w, int how) { if (!told("show " + w.title + " " + how)) U.I.ShowWindow(w.w, how); }
    /** As if the user had clicked on the cross: a program with something not saved asks first. */
    static void close(Win w) { if (!told("close " + w.title)) U.I.PostMessageW(w.w, 0x0010, null, null); }

    private static List<String[]> apps;
    /** Nothing is kept when advanced mode is over. */
    static synchronized void free() { apps = null; last = null; put = null; veils.clear(); }
    static List<String[]> mockApps;
    /** Every program of the start menu: name and number. */
    static synchronized List<String[]> apps() {
        if (mockApps != null) return mockApps; if (apps != null) return apps;
        List<String[]> l = new ArrayList<String[]>();
        try {
            Process p = new ProcessBuilder(System.getenv("SystemRoot") + "\\System32\\WindowsPowerShell\\v1.0\\powershell.exe", "-NoProfile", "-NonInteractive", "-Command", "[Console]::OutputEncoding=[Text.Encoding]::UTF8; Get-StartApps | ForEach-Object { $_.Name + [char]9 + $_.AppID }").redirectErrorStream(true).start(); p.getOutputStream().close();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) { for (String s; (s = r.readLine()) != null; ) { String[] a = s.split("\t"); if (a.length == 2) l.add(a); } }
        } catch (Exception e) { log.log(Level.WARNING, "apps", e); }
        if (!l.isEmpty()) apps = l; return l;
    }
    /** The one that is meant, or null. */
    static String[] app(String name) {
        String n = plain(name); if (n.isEmpty()) return null; String[] best = null; int most = 0;
        for (String[] a : apps()) { String s = plain(a[0]); int fits = s.equals(n) ? 100 : s.startsWith(n + " ") ? 80 : s.endsWith(" " + n) ? 70 : (" " + s + " ").contains(" " + n + " ") ? 60 : n.startsWith(s + " ") || n.endsWith(" " + s) ? 50 : n.length() > 3 && s.contains(n) ? 40 : 0; if (s.matches(".*\\b(uninstall|help|readme|website|documentation|safe mode)\\b.*") && fits < 100) fits = Math.min(fits, 5); if (fits > most || fits == most && fits > 0 && s.length() < plain(best[0]).length()) { most = fits; best = a; } }
        return best;
    }
    private static String plain(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("\\.exe$", "").replaceAll("[^\\p{L}\\p{N}+#]+", " ").trim(); }
    static final List<String> FOLDERS = Arrays.asList("desktop", "documents", "downloads", "pictures", "music", "videos");
    /** A website, a folder or a program. Null: it opens; else what is wrong. */
    static String open(String what) throws Exception {
        String s = what.trim(), low = s.toLowerCase(Locale.ROOT);
        if (low.matches("(https?://)?([\\p{L}\\p{N}-]+\\.)+\\p{L}{2,}([/:?#].*)?") && !low.endsWith(".exe") && app(s) == null) { java.net.URI u = new java.net.URI(low.startsWith("http") ? s.replace(" ", "%20") : "https://" + s.replace(" ", "%20")); if (!told("browse " + u)) java.awt.Desktop.getDesktop().browse(u); return null; }
        if (low.matches("^[a-z][a-z0-9+.-]+:.*") && !low.matches("^[a-z]:.*")) return "Only websites that begin with https:// or http:// can be opened like this.";
        if (FOLDERS.contains(low)) { if (!told("folder " + low)) new ProcessBuilder("explorer.exe", "shell:" + (low.equals("documents") ? "Personal" : low.equals("pictures") ? "My Pictures" : low.equals("music") ? "My Music" : low.equals("videos") ? "My Video" : s)).start(); return null; }
        if (low.matches("^[a-z]:[\\\\/].*")) { File f = new File(s); if (!f.isDirectory()) return "Only folders can be opened by their path. Open the folder and click on the file."; if (!told("folder " + s)) new ProcessBuilder("explorer.exe", f.getCanonicalPath()).start(); return null; }
        String[] a = app(s); if (a == null) { StringBuilder b = new StringBuilder("There is no program \"" + s + "\" here. These are installed: "); int n = 0; for (String[] x : apps()) { if (n++ > 140) break; b.append(n > 1 ? ", " : "").append(x[0]); } return b.toString(); }
        if (!told("app " + a[0])) new ProcessBuilder("explorer.exe", "shell:AppsFolder\\" + a[1]).start(); return null;
    }
}
