package mira.pet;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.zip.GZIPInputStream;

/** What the user says into the microphone, as text. Done on this PC by TinyASR (github.com/dkaraush/tinyasr): nothing of it is kept or sent. The library and its 120 MB are only there while the microphone is on. */
final class Voice {
    private static final Logger log = Logger.getLogger(Voice.class.getName());
    private interface T extends Library {
        int tinyasr_version();
        Pointer tinyasr_load_file(byte[] model, byte[] vad, byte[] err, long n);
        void tinyasr_set_threads(Pointer m, int n);
        void tinyasr_free(Pointer m);
        Pointer tinyasr_session_new(Pointer m, byte[] lang, Pointer clock, int beam, int low, byte[] err, long n);
        Pointer tinyasr_session_push(Pointer s, float[] pcm, long n);
        Pointer tinyasr_session_finish(Pointer s);
        void tinyasr_session_set_context(Pointer s, byte[] title, byte[] description, byte[] caption, float score);
        void tinyasr_session_free(Pointer s);
    }
    private static final class Lib { static final T I = (T) Native.loadLibrary(new File("lib/tinyasr.dll").getAbsolutePath(), T.class); }
    private static byte[] c(String s) { return (s + "\0").getBytes(StandardCharsets.UTF_8); }
    private static String said(byte[] err) { int n = 0; while (n < err.length && err[n] != 0) n++; return new String(err, 0, n, StandardCharsets.UTF_8); }

    /** What it understands: code and name. */
    static final String[] CODES = {"en", "id", "ms", "es", "pt", "it", "fr", "de", "nl", "sv", "da", "no-Bokmål", "fi", "is", "pl", "cs", "sk", "hu", "ro", "bg", "hr", "sr", "sl", "el", "ru", "uk", "be", "lt", "lv", "et", "tr", "az", "ka", "hy", "he", "ar", "fa", "ur", "hi", "mr", "bn", "gu", "pa", "ta", "te", "kn", "ml", "th", "lo", "my", "km", "vi", "zh-Hans", "zh-Hant", "yue", "ja", "ko", "mn", "kk", "uz-Latn", "af", "am"};
    static final String[] NAMES = {"English", "Indonesian", "Malay", "Spanish", "Portuguese", "Italian", "French", "German", "Dutch", "Swedish", "Danish", "Norwegian", "Finnish", "Icelandic", "Polish", "Czech", "Slovak", "Hungarian", "Romanian", "Bulgarian", "Croatian", "Serbian", "Slovenian", "Greek", "Russian", "Ukrainian", "Belarusian", "Lithuanian", "Latvian", "Estonian", "Turkish", "Azerbaijani", "Georgian", "Armenian", "Hebrew", "Arabic", "Persian", "Urdu", "Hindi", "Marathi", "Bengali", "Gujarati", "Punjabi", "Tamil", "Telugu", "Kannada", "Malayalam", "Thai", "Lao", "Burmese", "Khmer", "Vietnamese", "Chinese (simplified)", "Chinese (traditional)", "Cantonese", "Japanese", "Korean", "Mongolian", "Kazakh", "Uzbek", "Afrikaans", "Amharic"};

    // ------------------------------------------------------------------ the files

    private static final String LIST = System.getProperty("mira.voices", "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models.json");
    private static File dir() { File d = Home.file("voice"); d.mkdirs(); return d; }
    private static java.util.Properties map() { java.util.Properties p = new java.util.Properties(); File f = new File(dir(), "languages.properties"); if (f.isFile()) try (InputStream i = Files.newInputStream(f.toPath())) { p.load(i); } catch (IOException e) { } return p; }
    private static File file(String lang) { String n = map().getProperty(lang, ""); File f = new File(dir(), n); return !n.isEmpty() && f.isFile() ? f : null; }
    static boolean has(String lang) { return file(lang) != null && file("silero-vad") != null; }
    /** How much there is on the disk, in MB. */
    static long size() { long n = 0; File[] l = dir().listFiles(); if (l != null) for (File f : l) n += f.length(); return n >> 20; }
    static void clear() { File[] l = dir().listFiles(); if (l != null) for (File f : l) f.delete(); }

    /** Gets what is missing for this language; percent goes from 0 to 100. */
    static void fetch(String lang, IntConsumer percent) throws IOException {
        int version; try { version = Lib.I.tinyasr_version(); } catch (Throwable t) { throw new IOException("the voice library does not start", t); }
        List<?> all; try (InputStream i = get(LIST, null)) { java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream(); copy(i, b, 1 << 20, null); all = (List<?>) Json.read(new String(b.toByteArray(), StandardCharsets.UTF_8)); } catch (RuntimeException e) { throw new IOException("the list of voices makes no sense"); }
        java.util.Properties p = map(); String[] need = {lang, "silero-vad"};
        for (final String l : need) {
            if (file(l) != null) continue;
            String url = null; long best = -1; for (Object o : all) { Object v = Json.at(o, "version"); long n = v instanceof Long ? (Long) v : 99999; if (n <= version && n > best && Json.many(o, "languages").contains(l)) { best = n; url = Json.str(o, "model"); } }
            String name = url == null ? "" : url.substring(url.lastIndexOf('/') + 1).replaceFirst("\\.gz$", ""); if (!name.matches("[\\w.-]+") || !url.startsWith(LIST.substring(0, LIST.lastIndexOf('/') + 1))) throw new IOException("there is no voice file for " + l);
            File to = new File(dir(), name), part = new File(dir(), name + ".part");
            if (!to.isFile()) {
                final long[] total = {1}, got = {0}; final boolean big = l.equals(lang);
                try (InputStream raw = get(url, total); OutputStream o = Files.newOutputStream(part.toPath())) {
                    InputStream counted = new java.io.FilterInputStream(raw) { @Override public int read(byte[] b, int off, int len) throws IOException { int n = super.read(b, off, len); if (n > 0) got[0] += n; if (big && percent != null) percent.accept((int) Math.min(99, got[0] * 100 / Math.max(1, total[0]))); return n; } };
                    copy(new GZIPInputStream(counted, 1 << 16), o, 400 << 20, null);
                } catch (IOException e) { part.delete(); throw e; }
                Files.move(part.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            p.setProperty(l, name); try (OutputStream o = Files.newOutputStream(new File(dir(), "languages.properties").toPath())) { p.store(o, null); }
        }
        if (percent != null) percent.accept(100);
    }
    private static InputStream get(String url, long[] size) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection(); c.setConnectTimeout(12000); c.setReadTimeout(30000); c.setRequestProperty("User-Agent", "Mira"); if (c.getResponseCode() != 200) throw new IOException("answer " + c.getResponseCode()); if (size != null) size[0] = c.getContentLengthLong(); return c.getInputStream();
    }
    private static void copy(InputStream i, OutputStream o, long most, Object no) throws IOException { byte[] b = new byte[1 << 16]; long all = 0; for (int n; (n = i.read(b)) > 0; ) { o.write(b, 0, n); if ((all += n) > most) throw new IOException("too long"); } }

    // ------------------------------------------------------------------ listening

    /** For the tests: sound instead of the microphone (16 kHz, one channel, 16 bits). */
    static volatile InputStream mock;
    private final String lang; private final Consumer<String> partial, sentence, news, over; private volatile boolean on = true; volatile double level;
    /** partial: what is heard so far; sentence: a whole one; news: another microphone is used now (its name), or nothing at all comes from this one ("?" and its name); over: it has ended, with what went wrong or null. None of them on the event thread. */
    Voice(String lang, Consumer<String> partial, Consumer<String> sentence, Consumer<String> news, Consumer<String> over) { this.lang = lang; this.news = news; this.partial = partial; this.sentence = sentence; this.over = over; Thread t = new Thread(this::run, "MiraHears"); t.setDaemon(true); t.start(); }
    void stop() { on = false; }

    private static final String NONE = "I can't get to your microphone. Is one plugged in, and may desktop apps use it in the privacy settings of Windows?";
    private final StringBuilder words = new StringBuilder(); private boolean ended;
    private void run() {
        Pointer m = null, s = null; Devices.Ear mic = null; String wrong = null; byte[] err = new byte[500];
        try {
            InputStream in = mock;
            String wants = ""; if (in == null) { try { wants = Devices.now(Devices.MIC); mic = Devices.ear(); } catch (Exception e) { log.log(Level.INFO, "microphone", e); wrong = NONE; return; } if (!Cfg.get(Devices.MIC).isEmpty() && !mic.name.equals(Cfg.get(Devices.MIC))) news.accept(mic.name); }      // it listens while the rest loads: the first word is not lost
            T t = Lib.I; m = t.tinyasr_load_file(c(file(lang).getPath()), c(file("silero-vad").getPath()), err, err.length); if (m == null) throw new IOException(said(err));
            t.tinyasr_set_threads(m, Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)));
            s = t.tinyasr_session_new(m, c(lang), null, 0, 0, err, err.length); if (s == null) throw new IOException(said(err)); t.tinyasr_session_set_context(s, c("Mira"), null, null, 0);
            byte[] b = new byte[3200]; float[] pcm = new float[1600]; long still = 0, quiet = 0, looked = System.currentTimeMillis(), dead = 0; String shown = ""; boolean alive = false;
            while (on) {
                int n = in != null ? in.read(b, 0, b.length) : mic.read(b); if (in != null && n <= 0) break;
                if (in == null && (n == 0 || System.currentTimeMillis() - looked > 2000)) {                                   // pulled out, plugged in again, or Windows or the user changed to another one
                    looked = System.currentTimeMillis(); String now = Devices.now(Devices.MIC); if (n == 0 || !now.equals(wants)) { String was = mic.name; mic.close(); level = 0; mic = null; for (int i = 0; mic == null; i++) try { now = Devices.now(Devices.MIC); mic = Devices.ear(); } catch (Exception e) { if (!on) return; if (i > 8) { wrong = NONE; return; } Thread.sleep(500); } wants = now; alive = false; dead = 0; if (!mic.name.equals(was)) news.accept(mic.name); continue; }
                }
                n /= 2; double sum = 0;
                for (int i = 0; i < n; i++) { pcm[i] = (short) (b[2 * i] & 255 | b[2 * i + 1] << 8) / 32768f; sum += pcm[i] * pcm[i]; } level = Math.sqrt(sum / n); if (in == null && !alive) { if (level > 2e-5) alive = true; else if ((dead += n) >= 16000 * 6 && dead - n < 16000 * 6) news.accept("?" + mic.name); }
                String now = events(t.tinyasr_session_push(s, pcm, n)); if (!now.equals(shown)) { shown = now; still = 0; partial.accept(now); } else still += n;
                if (words.length() > 0 && (ended || still > 16000 * 2.4)) { String w = words.toString().trim(); words.setLength(0); shown = ""; partial.accept(""); if (!w.isEmpty()) sentence.accept(w); } ended = false;
                quiet = now.isEmpty() ? quiet + n : 0; if (quiet > 16000L * 300) { wrong = ""; break; }                  // forgotten: five minutes without a word
            }
            if (on || words.length() > 0) { events(t.tinyasr_session_finish(s)); String w = words.toString().trim(); if (!w.isEmpty()) sentence.accept(w); }
        } catch (Throwable e) { log.log(Level.WARNING, "voice", e); wrong = "My ears don't work right now."; }
        finally { on = false; level = 0; if (mic != null) try { mic.close(); } catch (Throwable e) { } try { if (s != null) Lib.I.tinyasr_session_free(s); if (m != null) Lib.I.tinyasr_free(m); } catch (Throwable e) { } over.accept(wrong); }
    }
    /** Everything heard of this sentence so far. */
    private String events(Pointer p) {
        if (p == null) return words.toString(); StringBuilder open = new StringBuilder(); String s = p.getString(0, "UTF-8"); if (s.length() < 3) return last();
        for (Object e : (List<?>) Json.read(s)) {
            String t = Json.str(e, "type");
            if (t.equals("commit")) { add(words, Json.many(e, "words")); tail = ""; } else if (t.equals("partial")) { open.setLength(0); add(open, Json.many(e, "open")); add(open, Json.many(e, "tail")); tail = open.toString(); } else if (t.equals("eou")) { Object q = Json.at(e, "p"); ended |= q instanceof Number && ((Number) q).doubleValue() > .5; }
        }
        return last();
    }
    private String tail = "";
    private String last() { return (words + (words.length() > 0 && !tail.isEmpty() && !tail.startsWith(" ") ? " " : "") + tail).trim(); }
    private static void add(StringBuilder b, List<?> l) { for (Object w : l) { if (b.length() > 0 && !Boolean.TRUE.equals(Json.at(w, "join"))) b.append(' '); b.append(Json.str(w, "text")); } }
}
