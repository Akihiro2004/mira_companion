package mira.pet;

import mira.engine.Main;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * New versions come from the GitHub releases of this project (app.properties says which). She asks first; then the installer of the new version is loaded, checked and run without a window,
 * Mira closes, and the installer starts her again.
 */
public final class Updater {
    private Updater() {}
    private static final Logger log = Logger.getLogger(Updater.class.getName());
    private static final Properties app = new Properties();
    static { try (InputStream i = Updater.class.getResourceAsStream("/app.properties")) { app.load(i); } catch (Exception e) { log.log(Level.WARNING, "app.properties", e); } }
    public static final String VERSION = app.getProperty("version", "0"), REPO = app.getProperty("repo", "");
    /** Where to ask; another place only for trying it out. */
    private static final String API = System.getProperty("mira.releases", "https://api.github.com/repos/" + REPO + "/releases/latest");
    private static final String FROM = System.getProperty("mira.releases") == null ? "https://github.com/" + REPO + "/" : API.substring(0, API.lastIndexOf('/') + 1);
    private static final long EVERY = 6 * 3600000L, MOST = 600L << 20;
    private static volatile boolean busy = false;
    private static volatile Toast card = null;

    static final class Release { String version, url, page, sha; long size; }

    static void start() {
        long first = System.getProperty("mira.releases") == null ? 25000 : 3000;
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(first);
                while (true) { if (Cfg.on("UpdateCheck")) check(false); Thread.sleep(EVERY); }
            } catch (InterruptedException e) { }
        }, "MiraUpdate");
        t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start();
    }
    /** The first start after an update. The installer that did it is not needed any more. */
    public static void updated() {
        Brain.later(2500, () -> Toast.show("Mira is up to date", "This is version " + VERSION));
        Brain.later(20000, () -> { File[] old = new File(System.getProperty("java.io.tmpdir")).listFiles((d, n) -> n.startsWith("mira-update")); if (old != null) for (File d : old) { new File(d, "Mira-Setup.exe").delete(); d.delete(); } });
    }

    /** {@code asked}: the user wants to know, whatever the answer is. */
    static void check(boolean asked) {
        if (busy) return;
        try {
            Release r = latest();
            if (r == null || !newer(r.version, VERSION)) { if (asked) Toast.show("You have the newest version", "Mira " + VERSION); return; }
            if (!asked && r.version.equals(Cfg.get("UpdateSkip"))) return;
            while (!asked && (Focus.on() || Cinema.on() || Desktop.foregroundFullscreen())) Thread.sleep(30000);              // not in the middle of something
            ask(r);
        } catch (Exception e) {
            log.log(Level.INFO, "update: " + e);
            if (asked) Toast.show("Could not check for updates", "Please look at your internet connection and try again");
        }
    }
    private static void ask(final Release r) {
        Toast was = card; if (was != null) was.shut();
        final boolean can = r.url != null && installed() != null;
        card = Toast.card("Mira " + r.version + " is here", can ? "You have " + VERSION + ". She leaves for a moment and comes right back" : "You have " + VERSION, null,
            new String[]{can ? "Update now" : "Open download page", "Later", "Skip"}, k -> {
                card.shut();
                if (k == 2) Cfg.setAndStore("UpdateSkip", r.version);
                if (k != 0) return;
                if (!can) { try { java.awt.Desktop.getDesktop().browse(new URI(r.page)); } catch (Exception e) { log.log(Level.WARNING, "page", e); } return; }
                Thread t = new Thread(() -> install(r), "MiraUpdate"); t.start();
            });
    }

    /** The program that started her, when she was put here by the installer; else null. */
    private static File installed() {
        File f = Gate.exe(); return f != null && f.isFile() && new File(f.getParentFile(), "unins000.exe").isFile() ? f : null;
    }

    private static void install(Release r) {
        if (busy) return;
        busy = true;
        File to = null;
        try {
            Toast.show("Updating Mira", "Getting version " + r.version);
            File dir = Files.createTempDirectory("mira-update").toFile(); to = new File(dir, "Mira-Setup.exe");
            load(r, to);
            log.info("update: installing " + r.version);
            new ProcessBuilder(to.getPath(), "/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/UPDATED").directory(dir.getParentFile()).start();
            Main.getInstance().exit();
        } catch (Exception e) {
            log.log(Level.WARNING, "update", e);
            if (to != null) { to.delete(); to.getParentFile().delete(); }
            busy = false;
            Toast.show("The update did not work", "Nothing was changed. She will ask again later");
        }
    }

    // ------------------------------------------------------------ the answer of GitHub

    static Release latest() throws Exception {
        HttpURLConnection c = open(API); c.setRequestProperty("Accept", "application/vnd.github+json");
        int code = c.getResponseCode();
        if (code == 404) return null;                                       // nothing released so far
        if (code != 200) throw new IOException("answer " + code);
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        try (InputStream i = c.getInputStream()) { copy(i, b, 4 << 20, null); }
        return read(new String(b.toByteArray(), StandardCharsets.UTF_8));
    }
    static Release read(String json) throws Exception {
        javax.script.ScriptEngine e = new javax.script.ScriptEngineManager().getEngineByName("nashorn"); e.put("text", json);
        Map<?, ?> m = (Map<?, ?>) e.eval("JSON.parse(text)");
        Release r = new Release(); r.version = String.valueOf(m.get("tag_name")).replaceFirst("^[vV]", "").trim(); r.page = String.valueOf(m.get("html_url"));
        if (!r.page.startsWith("https://github.com/")) r.page = "https://github.com/" + REPO + "/releases";
        for (Object o : ((Map<?, ?>) m.get("assets")).values()) {
            Map<?, ?> a = (Map<?, ?>) o; String n = String.valueOf(a.get("name")), u = String.valueOf(a.get("browser_download_url")), d = String.valueOf(a.get("digest"));
            if (!n.matches("(?i)mira.*setup.*\\.exe") || !u.startsWith(FROM)) continue;
            r.url = u; r.size = ((Number) a.get("size")).longValue(); r.sha = d.startsWith("sha256:") ? d.substring(7) : null;
        }
        return r;
    }
    /** 1.10 comes after 1.9. */
    static boolean newer(String a, String b) {
        String[] x = a.split("[^0-9]+"), y = b.split("[^0-9]+");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            long p = i < x.length && !x[i].isEmpty() ? Long.parseLong(x[i]) : 0, q = i < y.length && !y[i].isEmpty() ? Long.parseLong(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }

    // ------------------------------------------------------------ loading

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setRequestProperty("User-Agent", "Mira/" + VERSION);
        return c;
    }
    private static void load(Release r, File to) throws Exception {
        if (r.sha == null) throw new IOException("no checksum");           // GitHub makes one for every file; without it nothing is run
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        HttpURLConnection c = open(r.url);
        if (c.getResponseCode() != 200) throw new IOException("answer " + c.getResponseCode());
        try (InputStream i = c.getInputStream(); OutputStream o = Files.newOutputStream(to.toPath())) { copy(i, o, MOST, sha); }
        StringBuilder h = new StringBuilder(); for (byte x : sha.digest()) h.append(String.format("%02x", x));
        if (to.length() != r.size || !h.toString().equalsIgnoreCase(r.sha)) throw new IOException("the file is not what GitHub says");
    }
    private static void copy(InputStream i, OutputStream o, long most, MessageDigest sha) throws IOException {
        byte[] b = new byte[65536]; long all = 0;
        for (int n; (n = i.read(b)) > 0; ) { if ((all += n) > most) throw new IOException("too large"); o.write(b, 0, n); if (sha != null) sha.update(b, 0, n); }
    }
}
