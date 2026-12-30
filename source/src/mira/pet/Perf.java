package mira.pet;

import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinBase;

/** How busy the processor is: then she leaves it to the others. */
public final class Perf {
    private Perf() {}
    static volatile double mockCpu = -1;
    private static volatile boolean busy = false;
    private static double load = 0;
    private static long lastIdle = 0, lastAll = 0;

    public static boolean cpuBusy() { return busy; }

    /** Every few seconds. */
    static void sample() {
        double v = cpu();
        if (v < 0) return;
        load += (v - load) * 0.4;
        busy = load >= Cfg.i("CpuBusyPercent");
    }

    /**
     * Use of the whole processor since the last call in percent; -1 the first time.
     * Not Java's getSystemCpuLoad(): that needs a performance counter of Windows that is missing on some PCs, and then says -1 for ever.
     */
    private static double cpu() {
        if (mockCpu >= 0) return mockCpu;
        try {
            WinBase.FILETIME i = new WinBase.FILETIME(), k = new WinBase.FILETIME(), u = new WinBase.FILETIME();
            if (!Kernel32.INSTANCE.GetSystemTimes(i, k, u)) return -1;
            long idle = i.toDWordLong().longValue(), all = k.toDWordLong().longValue() + u.toDWordLong().longValue();       // the time of the kernel contains the idle time
            double v = lastAll == 0 || all <= lastAll ? -1 : Math.max(0, Math.min(100, 100.0 * (1 - (idle - lastIdle) / (double) (all - lastAll))));
            lastIdle = idle; lastAll = all;
            return v;
        } catch (Throwable t) { return -1; }
    }
}
