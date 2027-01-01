package mira.pet;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;

/** Plays short WAV clips per speaker; everything fails silently. */
public final class AudioOut {
    private static final Logger log = Logger.getLogger(AudioOut.class.getName());
    private static final Map<Object, Clip> playing = new HashMap<Object, Clip>();
    private static final Random rnd = new Random();
    /** For tests: last thing played ("clip:..." / "wav:bytes" / "squeak"). */
    public static volatile String lastPlayed = null;
    public static volatile boolean disabledForTest = false;
    /** Test hook: who plays what, as in lastPlayed. */
    public static volatile java.util.function.BiConsumer<Object, String> heard = null;

    private AudioOut() {}

    public static boolean playFile(Object owner, File f) {
        try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
            if (Hush.silent()) { stop(owner); return true; }
            lastPlayed = "clip:" + f.getName();
            if (heard != null) heard.accept(owner, lastPlayed);
            return play(owner, AudioSystem.getAudioInputStream(in));
        } catch (Throwable t) {
            log.log(Level.FINE, "clip play failed " + f, t);
            return false;
        }
    }

    /** The switches in the settings; the one place where they are asked. A voice for her would get its own here. */
    static final String PLAY = "ToySounds", SNACKS = "SnackSounds", FIREWORKS = "FireworkSounds", BELL = "RemindSound";
    static boolean on(String channel) { return Cfg.on("@Sounds") && Cfg.on(channel) && !Hush.silent(); }
    static void play(String channel, Object owner, byte[] wav) { if (on(channel)) playWavBytes(owner, wav); }

    public static boolean playWavBytes(Object owner, byte[] wav) {
        try {
            if (Hush.silent()) { stop(owner); return true; }
            lastPlayed = "wav:" + wav.length;
            if (heard != null) heard.accept(owner, lastPlayed);
            return play(owner, AudioSystem.getAudioInputStream(new BufferedInputStream(new ByteArrayInputStream(wav))));
        } catch (Throwable t) {
            log.log(Level.FINE, "wav play failed", t);
            return false;
        }
    }

    /** The bell on this speaker, whatever is switched off: somebody wants to hear where it comes out. */
    static void tries(String speaker) { try { lastPlayed = "tries " + speaker; play("tries", AudioSystem.getAudioInputStream(new ByteArrayInputStream(chimeWav())), speaker); } catch (Throwable t) { log.log(Level.INFO, "speaker", t); } }
    private static boolean play(Object owner, AudioInputStream ais) throws Exception { return !Hush.silent() ? play(owner, ais, Cfg.get(Devices.OUT)) : stopped(owner); }
    private static boolean stopped(Object owner) { stop(owner); return true; }
    private static boolean play(Object owner, AudioInputStream ais, String speaker) throws Exception {
        stop(owner);
        if (disabledForTest) return true;
        Clip own = Devices.clip(speaker); AudioInputStream from = ais;
        if (own != null) {                                                                          // the chosen speaker; if it does not want to, the one of Windows
            java.io.ByteArrayOutputStream all = new java.io.ByteArrayOutputStream(); byte[] b = new byte[8192]; for (int n; (n = ais.read(b)) > 0; ) all.write(b, 0, n); b = all.toByteArray();
            try { own.open(ais.getFormat(), b, 0, b.length); } catch (Exception e) { log.log(Level.INFO, "speaker", e); own = null; from = new AudioInputStream(new ByteArrayInputStream(b), ais.getFormat(), b.length / ais.getFormat().getFrameSize()); }
        }
        final Clip clip = own != null ? own : AudioSystem.getClip();
        if (own == null) clip.open(from);
        try {
            FloatControl g = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            double vol = .8;
            float db = vol <= 0.001 ? g.getMinimum() : (float) (20 * Math.log10(vol));
            g.setValue(Math.max(g.getMinimum(), Math.min(g.getMaximum(), db)));
        } catch (Throwable t) { }
        clip.addLineListener(e -> { if (e.getType() == LineEvent.Type.STOP) { try { clip.close(); } catch (Throwable x) { } } });
        synchronized (playing) { playing.put(owner, clip); }
        clip.start();
        return true;
    }

    public static boolean isPlaying(Object owner) {
        synchronized (playing) { Clip c = playing.get(owner); return c != null && c.isOpen() && c.isRunning(); }
    }

    public static void stop(Object owner) {
        Clip c;
        synchronized (playing) { c = playing.remove(owner); }
        if (c != null) { try { c.stop(); c.close(); } catch (Throwable t) { } }
    }

    public static void stopAll() {
        Object[] keys;
        synchronized (playing) { keys = playing.keySet().toArray(); }
        for (Object k : keys) stop(k);
    }

    /** Two notes of a little bell, before a reminder. */
    public static byte[] chimeWav() {
        int sr = 22050, n = (int) (sr * 1.15);
        byte[] pcm = new byte[n * 2];
        double[][] notes = {{0, 1318.5}, {0.17, 1760}};
        for (int i = 0; i < n; i++) {
            double t = (double) i / sr, s = 0;
            for (double[] k : notes) if (t >= k[0]) {
                double x = t - k[0], env = Math.min(1, x / 0.004) * Math.exp(-x * 5.5);
                s += env * (Math.sin(2 * Math.PI * k[1] * x) + 0.35 * Math.exp(-x * 6) * Math.sin(2 * Math.PI * k[1] * 2.01 * x) + 0.12 * Math.exp(-x * 12) * Math.sin(2 * Math.PI * k[1] * 3.98 * x)) * 0.2;
            }
            short v = (short) (Math.max(-1, Math.min(1, s * Math.min(1, (n - i) / (sr * 0.05)))) * 32767);
            pcm[2 * i] = (byte) v; pcm[2 * i + 1] = (byte) (v >> 8);
        }
        return wav(pcm, sr);
    }

    public static byte[] wav(byte[] pcm16mono, int sr) {
        try {
            AudioFormat fmt = new AudioFormat(sr, 16, 1, true, false);
            AudioInputStream ais = new AudioInputStream(new ByteArrayInputStream(pcm16mono), fmt, pcm16mono.length / 2);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            AudioSystem.write(ais, javax.sound.sampled.AudioFileFormat.Type.WAVE, out);
            return out.toByteArray();
        } catch (Exception e) { return new byte[0]; }
    }
}
