package mira.pet;

import java.io.File;

/** Where her own files are (settings, cookies, reminders ...): in %APPDATA%\\Mira when Mira.exe runs her, else in conf (or where -Dmira.data says). */
public final class Home {
    private Home() {}
    private static final File DIR = Gate.exe() != null && System.getenv("APPDATA") != null ? new File(System.getenv("APPDATA"), "Mira") : new File(System.getProperty("mira.data", "conf"));

    public static File file(String name) {
        DIR.mkdirs();
        return new File(DIR, name);
    }

    private static final Object SAVING = new Object();
    /** The settings. A half written file never takes the place of the good one. */
    public static void store(java.util.Properties p) throws java.io.IOException {
        synchronized (SAVING) {
            File to = file("settings.properties"), part = file("settings.part");
            try (java.io.FileOutputStream o = new java.io.FileOutputStream(part)) { p.store(o, "Mira"); }
            java.nio.file.Files.move(part.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
