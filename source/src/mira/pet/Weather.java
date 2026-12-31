package mira.pet;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the weather is like where the user lives. From open-meteo.com, which wants neither a key nor a name: it is told a city, or its place to a tenth of a degree, and nothing else.
 * Looked up every three quarters of an hour; without the internet there is simply no weather.
 */
final class Weather {
    private Weather() {}
    private static final Logger log = Logger.getLogger(Weather.class.getName());
    static final int UNKNOWN = -1, CLEAR = 0, CLOUDS = 1, FOG = 2, RAIN = 3, SNOW = 4, STORM = 5;
    /** What it is now, how warm it feels, and since when it is like that. */
    static volatile int now = UNKNOWN; static volatile double feels = 20; static volatile long since = 0;
    /** The settings window looks again. */
    static volatile Runnable watcher = null;
    private static volatile String place = "", of = null, trouble = ""; private static volatile double lat, lon;
    private static long next = 0; private static int failed = 0; private static volatile boolean asks = false;
    /** For the tests: no internet. */
    static volatile boolean mock = false;

    static boolean on() { return Cfg.on("Weather"); }
    static boolean hot() { return on() && now != UNKNOWN && feels >= 35; }
    static boolean cold() { return on() && now != UNKNOWN && feels <= 6; }
    static boolean wet() { return on() && (now == RAIN || now == STORM); }

    /** Once a second; the asking itself runs on a thread of its own. */
    static void tick(long t) {
        if (mock) return; if (!on()) { now = UNKNOWN; next = 0; return; }
        if (t < next || asks) return; next = t + 45 * 60000L; asks = true;
        Thread a = new Thread(() -> { try { ask(city()); failed = 0; trouble = ""; } catch (Exception e) { log.log(Level.FINE, "weather", e); trouble = e instanceof NoCity ? "I do not know this city" : "No answer, trying again later"; next = System.currentTimeMillis() + 60000L * Math.min(45, 2 << Math.min(5, failed++)); if (failed > 4 || e instanceof NoCity) now = UNKNOWN; } asks = false; Runnable w = watcher; if (w != null) w.run(); }, "MiraWeather");
        a.setDaemon(true); a.setPriority(Thread.MIN_PRIORITY); a.start();
    }
    /** Another city: at once. */
    static void again() { next = 0; failed = 0; }

    private static final class NoCity extends Exception { }
    private static void ask(String city) throws Exception {
        if (!city.equals(of)) {
            String a = load("https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&format=json&name=" + URLEncoder.encode(city, "UTF-8")); if (!a.contains("\"latitude\"")) throw new NoCity();
            lat = number(a, "latitude"); lon = number(a, "longitude"); Matcher n = Pattern.compile("\"name\":\"([^\"\\\\]{1,60})\"").matcher(a); place = n.find() ? n.group(1) : city; of = city;
        }
        String a = load(String.format(java.util.Locale.ROOT, "https://api.open-meteo.com/v1/forecast?latitude=%.1f&longitude=%.1f&current=apparent_temperature,weather_code", lat, lon)); a = a.substring(a.indexOf("\"current\":{"));
        is(kind((int) number(a, "weather_code")), number(a, "apparent_temperature"));
    }
    static void is(int kind, double warm) { if (kind != now) since = System.currentTimeMillis(); now = kind; feels = warm; }
    /** The numbers of the World Meteorological Organization. */
    static int kind(int c) { return c < 2 ? CLEAR : c < 4 ? CLOUDS : c < 50 ? FOG : c < 70 || c >= 80 && c < 83 ? RAIN : c < 80 || c < 90 ? SNOW : STORM; }
    static double number(String json, String key) { Matcher m = Pattern.compile("\"" + key + "\":(-?[0-9.]+)").matcher(json); if (!m.find()) throw new IllegalArgumentException(key); return Double.parseDouble(m.group(1)); }
    private static String load(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection(); c.setConnectTimeout(12000); c.setReadTimeout(12000); c.setRequestProperty("User-Agent", "Mira/" + Updater.VERSION);
        if (c.getResponseCode() != 200) throw new java.io.IOException("answer " + c.getResponseCode());
        try (InputStream i = c.getInputStream()) { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[4096]; for (int n; (n = i.read(b)) > 0 && o.size() < 65536; ) o.write(b, 0, n); return o.toString("UTF-8"); }
    }

    /** For the settings: "Jakarta: rain, feels like 31 °C". */
    static String words() {
        if (!on()) return "Off"; if (!trouble.isEmpty()) return trouble; if (now == UNKNOWN) return "Looking it up";
        boolean f = "US".equals(country()); return place + ": " + new String[]{"clear", "cloudy", "fog", "rain", "snow", "thunderstorm"}[now] + ", feels like " + Math.round(f ? feels * 1.8 + 32 : feels) + (f ? " \u00b0F" : " \u00b0C");
    }

    // ------------------------------------------------------------ where

    static String city() { String c = Cfg.get("WeatherCity").trim(); return c.isEmpty() ? guess() : c; }
    /** The region and the time zone set in Windows say enough; nobody is located. */
    static String guess() {
        Matcher m = Pattern.compile(country() + ":([^;]+);").matcher(CITIES); if (m.find()) return m.group(1);
        String z = java.util.TimeZone.getDefault().getID(); return z.contains("/") && !z.startsWith("Etc/") ? z.substring(z.lastIndexOf('/') + 1).replace('_', ' ') : "London";
    }
    private static String country() { try { return com.sun.jna.platform.win32.Advapi32Util.registryGetStringValue(com.sun.jna.platform.win32.WinReg.HKEY_CURRENT_USER, "Control Panel\\International\\Geo", "Name"); } catch (Throwable t) { return "??"; } }
    /** Countries that share the name of their time zone with others. Large ones with several zones are left to the zone. */
    private static final String CITIES = "ID:Jakarta;TH:Bangkok;VN:Ho Chi Minh City;KH:Phnom Penh;MY:Kuala Lumpur;SG:Singapore;PH:Manila;TW:Taipei;HK:Hong Kong;CN:Shanghai;JP:Tokyo;KR:Seoul;IN:New Delhi;PK:Karachi;BD:Dhaka;AE:Dubai;SA:Riyadh;TR:Istanbul;EG:Cairo;ZA:Johannesburg;NG:Lagos;KE:Nairobi;"
        + "DE:Berlin;AT:Vienna;CH:Zurich;NL:Amsterdam;BE:Brussels;FR:Paris;ES:Madrid;PT:Lisbon;IT:Rome;GB:London;IE:Dublin;SE:Stockholm;NO:Oslo;DK:Copenhagen;FI:Helsinki;PL:Warsaw;CZ:Prague;SK:Bratislava;HU:Budapest;RO:Bucharest;BG:Sofia;GR:Athens;HR:Zagreb;RS:Belgrade;UA:Kyiv;AR:Buenos Aires;CL:Santiago;CO:Bogota;PE:Lima;NZ:Auckland;";
}
