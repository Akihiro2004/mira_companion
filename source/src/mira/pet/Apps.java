package mira.pet;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.Advapi32Util;
import com.sun.jna.platform.win32.WinReg;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Which programs this computer has, which of them it uses for what, and how to open them. Learned when advanced mode starts and forgotten when it ends. */
final class Apps {
    private Apps() {}
    private static final Logger log = Logger.getLogger(Apps.class.getName());
    private interface S extends StdCallLibrary { S I = (S) Native.loadLibrary("shlwapi", S.class); int AssocQueryStringW(int how, int what, char[] of, char[] extra, char[] to, IntByReference n); }

    // ------------------------------------------------------------------ what there is

    /** For the tests: {name, id} of every program, {name, path} of every browser, and {kind, name, id} of what is used for what. */
    static volatile List<String[]> mock, mockBrowsers, mockRoles;
    private static volatile List<String[]> all, browsers, roles; private static volatile Thread learns; private static volatile long learned;
    /** Takes a second or two, so it begins before anybody asks. */
    static synchronized void learn() { if (learns != null || all != null || mock != null) return; Thread t = new Thread(() -> { browsers(); all(); roles(); }, "MiraLearns"); t.setDaemon(true); learns = t; t.start(); }
    static synchronized void free() { all = browsers = roles = null; learns = null; }

    /** Every program of the start menu: name and id. */
    private static List<String[]> read() {
        List<String[]> l = new ArrayList<String[]>();
        try {
            Process p = new ProcessBuilder(System.getenv("SystemRoot") + "\\System32\\WindowsPowerShell\\v1.0\\powershell.exe", "-NoProfile", "-NonInteractive", "-Command", "[Console]::OutputEncoding=[Text.Encoding]::UTF8; Get-StartApps | ForEach-Object { $_.Name + [char]9 + $_.AppID }").redirectErrorStream(true).start(); p.getOutputStream().close();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) { for (String s; (s = r.readLine()) != null; ) { String[] a = s.split("\t"); if (a.length == 2) l.add(a); } }
        } catch (Exception e) { log.log(Level.WARNING, "apps", e); }
        learned = System.currentTimeMillis(); return l;
    }
    private static final Object one = new Object();
    static List<String[]> all() { if (mock != null) return mock; synchronized (one) { List<String[]> l = all; if (l == null) { l = read(); if (!l.isEmpty() && Advanced.on()) all = l; } return l; } }
    /** Only what is known already: nobody waits for it. */
    private static List<String[]> known() { List<String[]> l = mock != null ? mock : all; return l == null ? new ArrayList<String[]>() : l; }

    /** Every browser as Windows lists them: name and path. */
    static List<String[]> browsers() {
        if (mockBrowsers != null) return mockBrowsers; List<String[]> l = browsers; if (l != null) return l; l = new ArrayList<String[]>(); String at = "SOFTWARE\\Clients\\StartMenuInternet";
        for (WinReg.HKEY h : new WinReg.HKEY[]{WinReg.HKEY_LOCAL_MACHINE, WinReg.HKEY_CURRENT_USER}) try {
            if (Advapi32Util.registryKeyExists(h, at)) for (String k : Advapi32Util.registryGetKeys(h, at)) try {
                String n = Advapi32Util.registryGetStringValue(h, at + "\\" + k, ""), c = Advapi32Util.registryGetStringValue(h, at + "\\" + k + "\\shell\\open\\command", "").trim(); final String p = c.startsWith("\"") ? c.substring(1, c.indexOf('"', 1)) : c;
                if (new File(p).isFile() && !p.toLowerCase(Locale.ROOT).endsWith("iexplore.exe") && l.stream().noneMatch(x -> x[1].equalsIgnoreCase(p))) l.add(new String[]{n, p});
            } catch (RuntimeException e) { }
        } catch (RuntimeException e) { }
        if (Advanced.on()) browsers = l; return l;
    }

    /** What kind of thing, how it is told, and the words one says for the program. */
    private static final String[][] KINDS = {{"https", "websites, searching, online videos", "(web )?browser|internet|the web|web"}, {"mailto", "mail", "e ?mail|mail (app|program)|e ?mail (app|program)"}, {".jpg", "pictures", "(photo|picture|image) viewer|gallery"}, {".mp4", "video files", "video player"}, {".mp3", "music files", "(music|media|audio) player"}, {".pdf", "PDF files", "pdf( reader| viewer)?"}, {".txt", "text files", "text editor|editor"}, {".docx", "documents", "word processor"}, {".xlsx", "tables", "spreadsheets?|table program"}, {".pptx", "slides", "presentations?"}};
    /** {kind, name, id or ""} for every kind that has a program of its own. */
    static List<String[]> roles() {
        if (mockRoles != null) return mockRoles; List<String[]> l = roles; if (l != null) return l; l = new ArrayList<String[]>();
        for (String[] k : KINDS) { String id = asked(k[0], 21), n = null; for (String[] a : known()) if (a[1].equalsIgnoreCase(id)) n = a[0]; if (n == null) n = asked(k[0], 4); if (!n.isEmpty()) l.add(new String[]{k[0], n, id}); }
        if (Advanced.on() && all != null) roles = l; return l;
    }
    private static String asked(String of, int what) { try { char[] to = new char[600]; IntByReference n = new IntByReference(to.length); return S.I.AssocQueryStringW(0x400, what, (of + "\0").toCharArray(), null, to, n) == 0 && n.getValue() > 1 ? new String(to, 0, n.getValue() - 1) : ""; } catch (Throwable t) { return ""; } }
    private static String[] role(String kind) { for (String[] r : roles()) if (r[0].equals(kind)) return r; return null; }
    /** The browser that websites open in. */
    static String browser() { String[] r = role("https"); return r == null ? "the browser" : r[1]; }

    private static final String ODD = "(?i).*\\b(uninstall|help|read ?me|web ?site|documentation|docs|manual|safe mode|release notes|license|support|reset|repair|configure|samples?|command prompt|tools prompt|home page|guide|tutorials?|changelog|updates?|updater|reporter|recovery|private browsing|32-bit|x86|arm64|verifier|diagnostic)\\b.*|.*\\.(hlp|chm|txt)", TOOLS = "(?i)^https?:.*|.*\\.(url|txt|chm|html?|hlp|msc|bat|cmd)|.*\\\\Windows Kits\\\\.*|\\{D65231B0-.*";
    /** What the model is told about this computer. Waits a little for what is still being learned. */
    static String words() {
        Thread t = learns; if (mock == null && t != null) try { t.join(5000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } 
        StringBuilder b = new StringBuilder("# This computer\nWhat opens what here: "); int n = 0; for (String[] r : roles()) for (String[] k : KINDS) if (k[0].equals(r[0])) b.append(n++ > 0 ? "; " : "").append(k[1]).append(": ").append(r[1]); b.append(".\n");
        String d = browser(); StringBuilder o = new StringBuilder(); for (String[] x : browsers()) if (!x[0].equals(d)) o.append(o.length() > 0 ? ", " : "").append(x[0]); if (o.length() > 0) b.append("Other browsers, only when they ask for one: ").append(o).append(".\n");
        java.util.Set<String> names = new java.util.LinkedHashSet<String>(); for (String[] a : known()) if (!a[0].matches(ODD) && !a[1].matches(TOOLS)) names.add(a[0]); String s = String.join(", ", names); if (s.length() > 5000) s = s.substring(0, s.lastIndexOf(',', 5000)) + " and more";
        return s.isEmpty() ? b.toString() : b.append("Installed programs: ").append(s).append(".\n").toString();
    }

    // ------------------------------------------------------------------ whose window it is

    private static boolean web(Hands.Win w) { String a = w.app.toLowerCase(Locale.ROOT); if (Music.kind(a) == Music.BROWSER) return true; for (String[] b : browsers()) if (new File(b[1]).getName().equalsIgnoreCase(a + ".exe")) return true; return false; }
    /** One website in a window of its own: made by a browser, but without tabs and address bar. */
    static boolean site(Hands.Win w) { return web(w) && (w.id().contains("_crx_") || w.app.equalsIgnoreCase("msedge") && w.id().contains("!")); }
    static boolean browser(Hands.Win w) { return web(w) && !site(w); }
    /** As the start menu calls it. */
    static String name(Hands.Win w) { String id = w.id(); if (!id.isEmpty()) for (String[] a : known()) if (id.equalsIgnoreCase(a[1])) return a[0]; if (browser(w)) for (String[] b : browsers()) if (new File(b[1]).getName().equalsIgnoreCase(w.app + ".exe")) return b[0]; for (String[] a : known()) if (!w.app.isEmpty() && ofExe(a[1], w.app)) return a[0]; return w.app.equalsIgnoreCase("ApplicationFrameHost") ? w.title : w.app; }
    private static boolean ofExe(String id, String exe) { String i = id.toLowerCase(Locale.ROOT), e = exe.toLowerCase(Locale.ROOT); return i.endsWith("\\" + e + ".exe") || i.contains("." + e + ".exe") || i.endsWith("." + e); }
    /** The window as the model is told of it. */
    static String tells(Hands.Win w) { String n = name(w); return '"' + Hands.cut(w.title, 90) + '"' + (n.isEmpty() ? "" : " - " + n) + (browser(w) ? ", a browser" : site(w) ? ", one website as a program, without tabs and address bar" : ""); }
    private static boolean belongs(String[] a, Hands.Win w) {
        String id = w.id().toLowerCase(Locale.ROOT), its = a[1].toLowerCase(Locale.ROOT); if (!id.isEmpty() && (id.equals(its) || id.startsWith(its + "."))) return !site(w) || id.equals(its);
        if (site(w)) return plain(w.title).contains(plain(a[0])); return !w.app.isEmpty() && (ofExe(a[1], w.app) || plain(w.app).equals(plain(a[0]))) || !browser(w) && (" " + plain(w.title) + " ").contains(" " + plain(a[0]) + " ") && !w.app.equalsIgnoreCase("explorer");
    }

    // ------------------------------------------------------------------ opening

    interface Go { void go() throws Exception; }
    /** What is to be opened, how its window is known and how to start it, or (no) what is wrong. site: its address, when it is a website. */
    static final class Opened { final String no, name; final Predicate<Hands.Win> fits; final Go go; String site; Opened(String no, String name, Predicate<Hands.Win> fits, Go go) { this.no = no; this.name = name; this.fits = fits; this.go = go; } }
    private static Opened no(String why) { return new Opened(why, null, null, null); }
    private static String plain(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("\\.exe$", "").replaceAll("[^\\p{L}\\p{N}+#]+", " ").trim(); }
    private static int fits(String name, String n) { String s = plain(name); int f = s.equals(n) ? 100 : s.startsWith(n + " ") ? 80 : s.endsWith(" " + n) ? 70 : (" " + s + " ").contains(" " + n + " ") ? 60 : n.startsWith(s + " ") || n.endsWith(" " + s) ? 50 : n.length() > 3 && s.contains(n) ? 40 : 0; return f < 100 && name.matches(ODD) ? Math.min(f, 5) : f; }
    /** The program that is meant, or null. */
    static String[] app(String name) {
        String n = plain(name); if (n.isEmpty()) return null; String[] best = null; int most = 0;
        for (int again = 0; again < 2; again++) {
            for (String[] a : all()) { int f = fits(a[0], n); if (f > most || f == most && f > 0 && a[0].length() < best[0].length()) { most = f; best = a; } }
            if (best != null || mock != null || System.currentTimeMillis() - learned < 60000) break; all = null;              // installed a moment ago?
        }
        return best;
    }
    static final List<String> FOLDERS = Arrays.asList("desktop", "documents", "downloads", "pictures", "music", "videos");
    private static final String SITES = "youtube|google|gmail|facebook|instagram|twitter|reddit|netflix|github|tiktok|linkedin|pinterest|twitch|amazon|tokopedia|chatgpt";

    /** Nothing is started yet. A website, a folder or a program; with: the browser for a website, when it is not to be the usual one. */
    static Opened open(String what, String with) throws Exception {
        String s = what.trim(), low = s.toLowerCase(Locale.ROOT), n = plain(s); String[] a = null;
        if (low.matches("(https?://)?([\\p{L}\\p{N}-]+\\.)+\\p{L}{2,}([/:?#].*)?") && !low.endsWith(".exe") && ((a = app(s)) == null || fits(a[0], n) < 100)) return site(s, with);
        if (low.matches("^[a-z][a-z0-9+.-]+:.*") && !low.matches("^[a-z]:.*")) return no("Only websites that begin with https:// or http:// can be opened like this.");
        final Predicate<Hands.Win> folder = w -> w.app.equalsIgnoreCase("explorer") && !w.sort.equals("#32770");
        if (FOLDERS.contains(low)) return new Opened(null, "The folder " + low, folder, () -> { if (!Hands.told("folder " + low)) new ProcessBuilder("explorer.exe", "shell:" + (low.equals("documents") ? "Personal" : low.equals("pictures") ? "My Pictures" : low.equals("music") ? "My Music" : low.equals("videos") ? "My Video" : s)).start(); });
        if (low.matches("^[a-z]:[\\\\/].*")) { File f = new File(s); if (!f.isDirectory()) return no("Only folders can be opened by their path. Open the folder and click on the file."); return new Opened(null, "The folder " + f.getName(), folder, () -> { if (!Hands.told("folder " + s)) new ProcessBuilder("explorer.exe", f.getCanonicalPath()).start(); }); }
        a = app(s); int f = a == null ? 0 : fits(a[0], n);
        if (f < 100) for (String[] k : KINDS) if (n.matches("(my |the |default )?(" + k[2] + ")")) { String[] r = role(k[0]); if (r != null) { String[] x = app(r[1]); for (String[] y : all()) if (y[1].equalsIgnoreCase(r[2])) x = y; if (x != null) { a = x; f = 100; } } }
        if (f < 100 && n.matches(SITES)) return site("https://www." + n + ".com", with);                                   // not installed here, so it is the website
        if (a == null) return no("There is no program \"" + s + "\" on this computer. Is it a website, open its address: it opens in " + browser() + ". Else take one of the installed programs that does the same, or tell them.");
        final String[] it = a; return new Opened(null, a[0], w -> belongs(it, w), () -> { if (!Hands.told("app " + it[0])) new ProcessBuilder("explorer.exe", it[1].matches("[a-z][\\w.]+://.*") ? it[1] : "shell:AppsFolder\\" + it[1]).start(); });
    }
    private static Opened site(String s, String with) throws Exception {
        java.net.URI u = new java.net.URI((s.toLowerCase(Locale.ROOT).startsWith("http") ? s : "https://" + s).replace(" ", "%20")); String n = plain(with), name = browser(); String[] b = null;
        if (!n.isEmpty()) { int most = 0; for (String[] x : browsers()) { int f = fits(x[0], n); if (f > most) { most = f; b = x; } } if (b == null) return no("There is no browser \"" + with + "\" here. Websites open in " + name + "."); }
        else for (String[] x : browsers()) if (x[0].equals(name)) b = x;
        final String[] by = b; final String exe = b == null ? null : new File(b[1]).getName(); Opened o = new Opened(null, "The website", w -> !w.secret && browser(w) && (exe == null || exe.equalsIgnoreCase(w.app + ".exe")),
            () -> { if (!Hands.told("browse " + u + (n.isEmpty() ? "" : " with " + by[0]))) { if (n.isEmpty()) java.awt.Desktop.getDesktop().browse(u); else new ProcessBuilder(by[1], u.toString()).start(); } }); o.site = u.toString(); return o;
    }
}
