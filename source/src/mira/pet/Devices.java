package mira.pet;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;

/** The microphones and speakers of this computer. Chosen ones are kept by name; while one is not there, she uses what Windows uses, and comes back to it when it is plugged in again. */
final class Devices {
    private Devices() {}
    private static final Logger log = Logger.getLogger(Devices.class.getName());
    /** The settings, and which kind is meant. Empty: the same as Windows. */
    static final String MIC = "Microphone", OUT = "Speaker";
    static final AudioFormat EAR = new AudioFormat(16000, 16, 1, true, false);
    /** For the tests: what list gives, and what a microphone hears. */
    static volatile Function<String, List<String>> mock; static volatile Function<String, InputStream> mockEar;

    /** The one Windows uses by itself ("" if there is none), then all that are connected. */
    static List<String> list(String kind) {
        if (mock != null) return new ArrayList<String>(mock.apply(kind)); List<String> l = new ArrayList<String>();
        try { char[] to = new char[16000]; int n = Hands.Eyes.I.sounds(kind.equals(MIC) ? 1 : 0, to, to.length); if (n > 0) { for (String s : new String(to, 0, n).split("\n", -1)) l.add(s.trim()); l.remove(l.size() - 1); } } catch (Throwable t) { log.log(Level.INFO, "devices", t); }
        if (l.isEmpty()) { l.add(""); for (Mixer.Info i : mixers()) if (fits(i, kind) && !i.getName().startsWith("Primary Sound")) l.add(i.getName()); } return l;
    }
    /** The one to use now: the chosen one, or while that is not there the one of Windows. */
    static String now(String kind) { List<String> l = list(kind); String s = Cfg.get(kind); return l.indexOf(s) > 0 ? s : l.get(0); }

    private static boolean fits(Mixer.Info i, String kind) { try { return AudioSystem.getMixer(i).isLineSupported(kind.equals(MIC) ? new DataLine.Info(TargetDataLine.class, EAR) : new javax.sound.sampled.Line.Info(Clip.class)); } catch (RuntimeException e) { return false; } }
    private static Mixer.Info[] mixers() {
        // Java only looks again when the number of devices is another one; one out and one in would go unnoticed
        try { Class<?> c = Class.forName("com.sun.media.sound.DirectAudioDeviceProvider"); java.lang.reflect.Field f = c.getDeclaredField("infos"); f.setAccessible(true); synchronized (c) { f.set(null, null); } } catch (Throwable t) { }
        return AudioSystem.getMixerInfo();
    }
    /** Java shortens long names and breaks foreign letters. */
    static boolean same(String java, String name) { String j = java.replaceAll("[^ -~]|\\?", "").trim(), n = name.replaceAll("[^ -~]|\\?", "").trim(); return java.equals(name) || j.length() > 3 && (j.equals(n) || java.length() >= 30 && n.startsWith(j)); }
    /** Null: the one of Windows. */
    static Mixer.Info mixer(String kind, String name) { if (!name.isEmpty()) for (Mixer.Info i : mixers()) if (same(i.getName(), name) && fits(i, kind)) return i; return null; }

    /** A clip on the chosen speaker. Null: none is chosen or it is not there, so everything is as Windows has it. */
    static Clip clip(String s) {
        if (s.isEmpty() || list(OUT).indexOf(s) < 1) return null; try { Mixer.Info i = mixer(OUT, s); return i == null ? null : AudioSystem.getClip(i); } catch (Exception e) { log.log(Level.INFO, "speaker", e); return null; }
    }

    /** An open microphone. */
    static final class Ear implements Closeable {
        final String name; private final TargetDataLine line; private final InputStream in;
        /** Exactly this one; "" is the one of Windows. */
        Ear(String name) throws Exception {
            this.name = name; if (mockEar != null) { line = null; in = mockEar.apply(name); if (in == null) throw new IOException("no " + name); return; } in = null;
            Mixer.Info i = mixer(MIC, name.equals(list(MIC).get(0)) ? "" : name); if (i == null && !name.isEmpty() && !name.equals(list(MIC).get(0))) throw new IOException("Java does not know " + name);
            TargetDataLine l = i == null ? AudioSystem.getTargetDataLine(EAR) : AudioSystem.getTargetDataLine(EAR, i); try { l.open(EAR, 32000); l.start(); } catch (Exception e) { l.close(); throw e; } line = l;
        }
        /** 0: it gives nothing any more, as when it was pulled out. Never waits for ever. */
        int read(byte[] b) throws IOException {
            if (in != null) return Math.max(0, in.read(b, 0, b.length));
            for (int i = 0; i < 150 && line.isOpen(); i++) { if (line.available() >= b.length) return Math.max(0, line.read(b, 0, b.length)); try { Thread.sleep(10); } catch (InterruptedException e) { return 0; } } return 0;
        }
        @Override public void close() { try { if (line != null) line.close(); else if (in != null) in.close(); } catch (Throwable t) { } }
    }
    /** The microphone to use now; if it does not open, as when another program keeps it for itself, the one of Windows. */
    static Ear ear() throws Exception { String n = now(MIC), d = list(MIC).get(0); try { return new Ear(n); } catch (Exception e) { log.log(Level.INFO, "microphone " + n, e); if (n.equals(d)) throw e; return new Ear(d); } }
    /** How loud it is, 0 to 1. */
    static double loud(byte[] b, int n) { double s = 0; for (int i = 0; i + 1 < n; i += 2) { double v = (short) (b[i] & 255 | b[i + 1] << 8) / 32768.0; s += v * v; } return n < 2 ? 0 : Math.sqrt(s / (n / 2)); }

    /** Listens to all microphones at once for some seconds and gives the one that hears the user best, or null. Nothing is kept. */
    static String hears(double seconds) {
        final List<String> l = list(MIC); final List<Thread> all = new ArrayList<Thread>(); final double[] best = {0}; final String[] name = {null}; final long end = System.currentTimeMillis() + (long) (seconds * 1000);
        for (final String n : new java.util.LinkedHashSet<String>(l.subList(1, l.size()))) {
            Thread t = new Thread(() -> {
                try (Ear e = new Ear(n)) {
                    byte[] b = new byte[3200]; List<Double> v = new ArrayList<Double>(); while (System.currentTimeMillis() < end) { int k = e.read(b); if (k == 0) break; v.add(loud(b, k)); } if (v.size() < 5) return; java.util.Collections.sort(v);
                    double talk = v.get((int) (v.size() * .85)), still = v.get((int) (v.size() * .1)), is = talk - still; synchronized (best) { if (talk > .004 && is > best[0]) { best[0] = is; name[0] = n; } }   // a voice comes and goes, a hum does not
                } catch (Exception e) { log.log(Level.FINE, "tries " + n, e); }
            }, "MiraTries"); t.setDaemon(true); t.start(); all.add(t);
        }
        for (Thread t : all) try { t.join(Math.max(1, end + 2500 - System.currentTimeMillis())); } catch (InterruptedException e) { return null; } synchronized (best) { return name[0]; }
    }
}
