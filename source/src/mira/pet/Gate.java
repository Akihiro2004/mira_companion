package mira.pet;

import com.sun.jna.platform.win32.Advapi32Util;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinBase;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.platform.win32.WinReg;
import java.io.File;
import java.util.logging.Level;
import java.util.logging.Logger;

/** What Mira.exe (windows/launcher.c) has to say: started a second time she is called, and the installer asks her to leave. And whether Windows starts her. */
public final class Gate {
    private Gate() {}
    private static final Logger log = Logger.getLogger(Gate.class.getName());
    private static final String RUN = "Software\\Microsoft\\Windows\\CurrentVersion\\Run", NAME = "Mira";

    /** The program that started her; null when Java did. */
    static File exe() { String p = System.getProperty("mira.exe"); return p == null ? null : new File(p).getAbsoluteFile(); }

    public static void open(Runnable come, Runnable quit) {
        if (exe() == null) return;
        if (System.getProperty("mira.updated") != null) Updater.updated();
        try { Cfg.set("Autostart", "" + Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, RUN, NAME)); } catch (Throwable t) { log.log(Level.WARNING, "autostart", t); }
        Thread t = new Thread(() -> {
            try {
                Kernel32 k = Kernel32.INSTANCE;
                WinNT.HANDLE[] both = {k.CreateEvent(null, false, false, "Local\\Mira-Come"), k.CreateEvent(null, false, false, "Local\\Mira-Quit")};
                while (true) {
                    int which = k.WaitForMultipleObjects(2, both, false, WinBase.INFINITE);
                    if (which != 0 && which != 1) return;
                    java.awt.EventQueue.invokeLater(which == 0 ? come : quit);
                }
            } catch (Throwable e) { log.log(Level.WARNING, "gate", e); }
        }, "MiraGate");
        t.setDaemon(true); t.start();
    }

    /** After the settings were saved. */
    static void autostart(boolean on) {
        if (exe() == null) return;
        try {
            if (on) Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, RUN, NAME, "\"" + exe() + "\"");
            else if (Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, RUN, NAME)) Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, RUN, NAME);
        } catch (Throwable t) { log.log(Level.WARNING, "autostart", t); }
    }
}
