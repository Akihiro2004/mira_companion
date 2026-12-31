package mira.pet;

import java.util.Random;

/** Small sounds of the toys and games, made here: soft and short. */
final class Sounds {
    private Sounds() {}
    static final int BOING = 0, TAP = 1, POP = 2, WHOOSH = 3, BLOB = 4, DING = 5, CLAP = 6, SAD = 7, TICK = 8, MUNCH = 9, SLURP = 10;
    private static final byte[][][] made = new byte[11][3][]; private static final long[] last = new long[11];
    static volatile int played = 0;
    /** loud: 0 to 1. */
    static void play(final int what, double loud) {
        long now = System.currentTimeMillis(); synchronized (last) { if (now - last[what] < 45) return; last[what] = now; }
        final String channel = what >= MUNCH ? AudioOut.SNACKS : AudioOut.PLAY; if (loud < .05 || !AudioOut.on(channel)) return; played++; final int l = loud < .3 ? 0 : loud < .65 ? 1 : 2;
        Brain.later(0, () -> { byte[] w; synchronized (made) { w = made[what][l]; if (w == null) w = made[what][l] = make(what, new double[]{.10, .2, .34}[l]); } AudioOut.play(channel, "toy" + what, w); });
    }
    static byte[] make(int what, double loud) {
        int sr = 22050; double len = new double[]{.20, .11, .07, .28, .09, .7, .13, .5, .05, .16, .3}[what]; int n = (int) (sr * len); byte[] o = new byte[2 * n]; Random r = new Random(7); double ph = 0, low = 0, low2 = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / sr, p = t / len, e = Math.min(1, t / .002), v = 0, w = r.nextDouble() * 2 - 1;
            switch (what) {
                case BOING: ph += (120 + 85 * Math.exp(-t * 26)) / sr; v = (Math.sin(2 * Math.PI * ph) + .25 * Math.sin(4 * Math.PI * ph)) * Math.exp(-t * 19); break;
                case TAP: ph += (210 + 120 * Math.exp(-t * 60)) / sr; low += (w - low) * .25; v = (Math.sin(2 * Math.PI * ph) * .8 + low * .5 * Math.exp(-t * 90)) * Math.exp(-t * 38); break;
                case POP: ph += (520 + 900 * p) / sr; v = Math.sin(2 * Math.PI * ph) * Math.exp(-t * 60); break;
                case WHOOSH: low += (w - low) * (.05 + .22 * Math.sin(Math.PI * p)); low2 += (low - low2) * .3; v = low2 * 2.2 * Math.sin(Math.PI * p); break;
                case BLOB: ph += (260 + 420 * p) / sr; v = Math.sin(2 * Math.PI * ph) * Math.sin(Math.PI * Math.min(1, p * 1.05)) * .7; break;
                case DING: v = 0; for (double[] k : new double[][]{{0, 1046.5}, {.09, 1318.5}, {.18, 1568}}) if (t >= k[0]) { double x = t - k[0]; v += .5 * Math.exp(-x * 7) * (Math.sin(2 * Math.PI * k[1] * x) + .25 * Math.exp(-x * 9) * Math.sin(4 * Math.PI * k[1] * x)) * Math.min(1, x / .003); } break;
                case CLAP: low += (w - low) * .55; v = low * (Math.exp(-t * 60) + .5 * Math.exp(-Math.abs(t - .012) * 160)) * 1.3; break;
                case SAD: ph += (420 - 150 * p) / sr; v = Math.sin(2 * Math.PI * ph) * Math.exp(-t * 5) * .6; break;
                case MUNCH: low += (w - low) * .42; v = low * 1.5 * (Math.exp(-t * 55) + .7 * Math.exp(-Math.abs(t - .055) * 110) + .4 * Math.exp(-Math.abs(t - .1) * 120)); break;
                case SLURP: low += (w - low) * (.1 + .25 * p); low2 += (low - low2) * .5; v = (low - low2) * 3 * Math.sin(Math.PI * p) * (.6 + .4 * Math.sin(2 * Math.PI * (28 + 14 * p) * t)); break;
                default: ph += 900.0 / sr; v = Math.sin(2 * Math.PI * ph) * Math.exp(-t * 90);
            }
            short q = (short) (Math.max(-1, Math.min(1, v * e * Math.min(1, (1 - p) * 12) * loud)) * 32767); o[2 * i] = (byte) q; o[2 * i + 1] = (byte) (q >> 8);
        }
        return AudioOut.wav(o, sr);
    }
}
