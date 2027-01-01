package mira.pet;

import mira.engine.Main;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Every setting and what it is without the user (kept in settings.properties, see Home). "@Key": one of the engine, kept as plain "Key". */
public final class Cfg {
    private Cfg() {}
    private static final Logger log = Logger.getLogger(Cfg.class.getName());
    private static final String PREFIX = "Mira.";
    static final Map<String, String> DEFAULTS = new LinkedHashMap<String, String>();

    static {
        put("@Scaling", Screens.fits(), "@Filter", "bicubic", "@ActivityLevel", "normal", "@Throwing", "true", "@Sounds", "true", "@Multiscreen", "true", "@ClickThrough", "false", "@RememberPositions", "true");
        put("Smooth", "true", "StayOn", "any", "CpuBusyPercent", "85");
        put("Life", "true", "LonelyMinutes", "10", "SulkThrows", "3", "SulkWindowSeconds", "120", "SulkSeconds", "90");
        put("PokeReact", "true", "PetHearts", "true", "Cookies", "true", "CookieBank", "true", "Diary", "true", "Replay", "true", "Rps", "true");
        put("ToySounds", "true", "ToysAlone", "true", "BestBall", "0", "BestBalloon", "0", "BestCatch", "0", "BestSneak", "0", "BestStars", "0");
        put("SitInWindows", "true", "SitOnUi", "true", "MusicDance", "true", "Lonely", "true", "LockRest", "true", "HideFullscreen", "true");
        put("SnackSounds", "true", "FireworkSounds", "true", "RemindSound", "true", "FocusAlways", "false", "FocusSight", "true", "UpdateCheck", "true", "UpdateSkip", "", "TimeOfDay", "true", "Weather", "true", "Wishes", "true", "WeatherCity", "", "Met", "", "NewYear", "", "Autostart", "false");
        put("Maker", "gemini", "CallsYou", "", "VoiceLanguage", "en", "BarAt", "", "AdvancedStart", "false", "Words", "captions", "WordSize", "15", "AskFirst", "true", "Microphone", "", "Speaker", "");
    }
    private static void put(String... kv) { for (int i = 0; i < kv.length; i += 2) DEFAULTS.put(kv[i], kv[i + 1]); }

    private static Properties props() { return Main.getInstance().getProperties(); }
    static String prop(String k) { return k.startsWith("@") ? k.substring(1) : PREFIX + k; }

    /** Writes what is missing, so that everybody who reads them finds a value. */
    public static void ensureDefaults() {
        props().keySet().removeIf(k -> String.valueOf(k).startsWith(PREFIX) && !String.valueOf(k).startsWith(PREFIX + "Affinity.") && !String.valueOf(k).startsWith(PREFIX + "Mood.") && !DEFAULTS.containsKey(String.valueOf(k).substring(PREFIX.length())));
        for (Map.Entry<String, String> e : DEFAULTS.entrySet()) props().putIfAbsent(prop(e.getKey()), e.getValue());
    }

    public static String get(String k) { String v = props().getProperty(prop(k)), d = DEFAULTS.get(k); return v != null ? v.trim() : d == null ? "" : d; }
    public static boolean on(String k) { return "true".equalsIgnoreCase(get(k)); }
    public static int i(String k) { return (int) Math.round(d(k)); }
    public static double d(String k) { for (String v : new String[]{get(k), DEFAULTS.get(k)}) try { return Double.parseDouble(v); } catch (RuntimeException e) { } return 0; }

    public static void set(String k, String v) { props().setProperty(prop(k), v == null ? "" : v); }
    public static void setAndStore(String k, String v) { set(k, v); store(); }
    public static void store() { try { Home.store(props()); } catch (Throwable t) { log.log(Level.WARNING, "settings are not saved", t); } }
}
