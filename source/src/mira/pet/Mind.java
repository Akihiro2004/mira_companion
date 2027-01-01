package mira.pet;

import com.sun.jna.platform.win32.Crypt32Util;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeSet;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Who thinks for her in advanced mode: the makers of language models one can have a key from, and the three ways they are spoken to. Nothing of this is loaded before advanced mode or its settings are opened. */
final class Mind {
    private Mind() {}
    private static final Logger log = Logger.getLogger(Mind.class.getName());
    private static final int CHAT = 0, RESPONSES = 1, CLAUDE = 2;

    static final class Maker {
        final String id, name, root, keys, form; final String[] picks; final int wire;
        /** keys: where one gets a key; form: how the keys look; picks: the models to take, the best one first. */
        Maker(String id, String name, int wire, String root, String keys, String form, String... picks) { this.id = id; this.name = name; this.wire = wire; this.root = root; this.keys = keys; this.form = form; this.picks = picks; }
        /** Runs on this PC or wherever the user says. */
        boolean own() { return keys == null; }
    }
    static final List<Maker> ALL = Arrays.asList(
        new Maker("gemini", "Gemini (Google)", CHAT, "https://generativelanguage.googleapis.com/v1beta/openai", "https://aistudio.google.com/apikey", "AIza[\\w-]{20,}|AQ\\.[\\w.-]{20,}", "gemini-helium", "gemini-4-neon", "gemini-4-hydrogen"),
        new Maker("openai", "ChatGPT (OpenAI)", RESPONSES, "https://api.openai.com/v1", "https://platform.openai.com/api-keys", "sk-(proj|svcacct|admin)-[\\w-]{20,}", "gpt-6.1-terra", "gpt-6.2-sol", "gpt-6.3-astra", "gpt-6.1-sol"),
        new Maker("claude", "Claude (Anthropic)", CLAUDE, "https://api.anthropic.com/v1", "https://platform.claude.com/settings/keys", "sk-ant-[\\w-]{20,}", "claude-opus-5-6", "claude-sonnet-5-6", "claude-haiku-5-5", "claude-fable-5-2"),
        new Maker("deepseek", "DeepSeek", CHAT, "https://api.deepseek.com", "https://platform.deepseek.com/api_keys", "sk-[0-9a-f]{32}", "deepseek-flash", "deepseek-v4-pro"),
        new Maker("openrouter", "OpenRouter (all in one)", CHAT, "https://openrouter.ai/api/v1", "https://openrouter.ai/settings/keys", "sk-or-[\\w-]{20,}", "google/gemini-4-neon", "anthropic/claude-haiku-5.5", "openai/gpt-6.1-terra"),
        new Maker("xai", "Grok (xAI)", CHAT, "https://api.x.ai/v1", "https://console.x.ai", "xai-[\\w-]{20,}", "grok-4.7", "grok-4.6", "grok-4.3"),
        new Maker("mistral", "Mistral", CHAT, "https://api.mistral.ai/v1", "https://console.mistral.ai/api-keys", null, "mistral-large-latest", "mistral-medium-latest"),
        new Maker("groq", "Groq", CHAT, "https://api.groq.com/openai/v1", "https://console.groq.com/keys", "gsk_\\w{20,}"),
        new Maker("ollama", "Ollama (on this PC)", CHAT, "http://localhost:11434/v1", null, null),
        new Maker("custom", "Another address", CHAT, "", null, null));
    static Maker maker(String id) { for (Maker m : ALL) if (m.id.equals(id)) return m; return ALL.get(0); }
    static Maker chosen() { return maker(Cfg.get("Maker")); }
    /** Whose key that is, or null. */
    static Maker whose(String key) { for (Maker m : ALL) if (m.form != null && key.matches(m.form)) return m; return null; }

    // ------------------------------------------------------------------ keys: encrypted by Windows for this user of this PC, in a file of their own

    private static Properties kept;
    private static synchronized Properties kept() {
        if (kept == null) { kept = new Properties(); java.io.File f = Home.file("keys.properties"); if (f.isFile()) try (InputStream in = Files.newInputStream(f.toPath())) { kept.load(in); } catch (Exception e) { log.log(Level.WARNING, "keys", e); } }
        return kept;
    }
    static synchronized String get(Maker m, String what) { return kept().getProperty(m.id + "." + what, ""); }
    static synchronized void set(Maker m, String what, String v) { if (v == null || v.isEmpty()) kept().remove(m.id + "." + what); else kept().setProperty(m.id + "." + what, v); }
    static synchronized void store() {
        java.nio.file.Path to = Home.file("keys.properties").toPath(), fresh = to.resolveSibling("keys.new");
        try { try (OutputStream o = Files.newOutputStream(fresh)) { kept().store(o, "keys are encrypted by Windows"); } Files.move(fresh, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING); } catch (Exception e) { log.log(Level.WARNING, "keys are not saved", e); }
    }
    /** Nothing is kept in memory when nobody needs it. */
    static synchronized void free() { kept = null; }
    static String key(Maker m) { String k = get(m, "key"); if (k.isEmpty()) return ""; try { return new String(Crypt32Util.cryptUnprotectData(Base64.getDecoder().decode(k)), StandardCharsets.UTF_8); } catch (Throwable t) { log.warning("a key cannot be read any more"); return ""; } }
    static void key(Maker m, String k) { set(m, "key", k.isEmpty() ? "" : Base64.getEncoder().encodeToString(Crypt32Util.cryptProtectData(k.getBytes(StandardCharsets.UTF_8)))); }
    static String model(Maker m) { String s = get(m, "model"); return !s.isEmpty() ? s : m.picks.length > 0 ? m.picks[0] : ""; }
    static String root(Maker m) { String s = m.own() ? get(m, "root") : ""; return tidy(s.isEmpty() ? System.getProperty("mira.ai." + m.id, m.root) : s); }
    private static String tidy(String s) { return s.trim().replaceAll("(/chat/completions|/models)?/*$", ""); }
    static boolean ready() { Maker m = chosen(); return !root(m).isEmpty() && !model(m).isEmpty() && (m.own() || !key(m).isEmpty()); }

    // ------------------------------------------------------------------ the web

    /** What went wrong, in words for the user. */
    static final class Trouble extends IOException { final int code; final String raw; Trouble(String words, int code, String raw) { super(words); this.code = code; this.raw = raw; } }

    /** Without encryption only to this PC or the network at home: else the key could be read on the way. */
    static boolean safe(String root) {
        try {
            URL u = new URL(root); String h = u.getHost().toLowerCase(Locale.ROOT); if (h.isEmpty()) return false;
            return u.getProtocol().equals("https") || u.getProtocol().equals("http") && (h.equals("localhost") || h.equals("[::1]") || h.endsWith(".local") || h.matches("127\\.[\\d.]+|10\\.[\\d.]+|192\\.168\\.[\\d.]+|172\\.(1[6-9]|2\\d|3[01])\\.[\\d.]+"));
        } catch (Exception e) { return false; }
    }

    /** One question over the web; null body: GET. cut: takes the connection, so that it can be ended from outside. */
    static Object web(Maker m, String root, String key, String path, Object body, java.util.function.Consumer<HttpURLConnection> cut) throws IOException {
        if (!safe(root)) throw new Trouble("That address does not work. It has to begin with https://, or http:// for a program on your own network.", 0, root);
        HttpURLConnection c = (HttpURLConnection) new URL(root + path).openConnection(); if (cut != null) cut.accept(c);
        c.setConnectTimeout(12000); c.setReadTimeout(body == null ? 20000 : m.own() ? 300000 : 120000); c.setInstanceFollowRedirects(false); c.setRequestProperty("User-Agent", "Mira"); c.setRequestProperty("Accept", "application/json");
        if (m.wire == CLAUDE) { c.setRequestProperty("x-api-key", key); c.setRequestProperty("anthropic-version", "2026-10-21"); } else if (!key.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + key);
        try {
            if (body != null) {
                if (m.wire == CLAUDE && Json.at(body, "fallbacks") != null) c.setRequestProperty("anthropic-beta", "server-side-fallback-2026-07-01");
                byte[] b = Json.write(body).getBytes(StandardCharsets.UTF_8); c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json"); c.setFixedLengthStreamingMode(b.length);
                try (OutputStream o = c.getOutputStream()) { o.write(b); }
            }
            int code = c.getResponseCode(); String text; InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream(); ByteArrayOutputStream b = new ByteArrayOutputStream();
            if (in != null) try (InputStream i = in) { byte[] q = new byte[16384]; for (int n; (n = i.read(q)) > 0; ) { b.write(q, 0, n); if (b.size() > 24 << 20) throw new IOException("too long"); } }
            text = new String(b.toByteArray(), StandardCharsets.UTF_8);
            if (code != 200) { Trouble t = trouble(m, code, text); String wait = c.getHeaderField("Retry-After"); if (wait != null && wait.matches("\\d{1,2}")) after = Long.parseLong(wait) * 1000; throw t; }
            try { return Json.read(text); } catch (IllegalArgumentException e) { throw new Trouble(m.name + " gave an answer that makes no sense.", 0, text.substring(0, Math.min(300, text.length()))); }
        } catch (Trouble t) { throw t; }
        catch (java.net.SocketTimeoutException e) { throw new Trouble(m.name + " took too long to answer.", 0, "" + e); }
        catch (java.net.ConnectException e) { throw new Trouble(m.own() ? "Nothing answers at " + root + ". Is the program running?" : "No connection to " + m.name + ".", 0, "" + e); }
        catch (IOException e) { throw new Trouble(m.own() ? "Nothing answers at " + root + "." : "No connection to " + m.name + ". Is the internet on?", 0, "" + e); }
        finally { c.disconnect(); }
    }
    private static volatile long after;
    static Trouble trouble(Maker m, int code, String text) {
        String low = text.toLowerCase(Locale.ROOT); Object o = null; try { o = Json.read(text); } catch (RuntimeException e) { } if (o instanceof List) o = Json.at(o, 0);
        String said = Json.str(o, "error", "message"); if (said.isEmpty()) said = Json.str(o, "message");
        boolean key = code == 401 || low.contains("api key not valid") || low.contains("api_key_invalid") || low.contains("invalid api key") || low.contains("incorrect api key");
        boolean money = code == 402 || low.contains("insufficient_quota") || low.contains("credit balance") || low.contains("insufficient balance") || low.contains("billing") && code != 404;
        String w = key ? m.name + " does not accept this key." : money ? "There is no credit left at " + m.name + "." : code == 403 ? m.name + " does not allow this key to do that." : code == 404 || low.contains("model_not_found") || low.contains("model not found") ? m.name + " does not have this model. Choose another one in the settings."
            : code == 429 ? "That was too much for " + m.name + " at once. Try again in a moment." : code == 413 ? "That was too long for " + m.name + "." : code >= 500 ? m.name + " has a problem just now. Try again in a moment." : m.name + " did not understand the question" + (said.isEmpty() ? "." : ": " + (said.length() > 160 ? said.substring(0, 160) + "…" : said));
        return new Trouble(w, key ? 401 : money ? 402 : code, text.length() > 600 ? text.substring(0, 600) : text);
    }

    /** The models one can choose with this key; also shows whether the key is good. Costs nothing. */
    static List<String> models(Maker m, String root, String key) throws IOException {
        root = tidy(root); Object o = web(m, root, key, m.wire == CLAUDE ? "/models?limit=100" : "/models", null, null); TreeSet<String> l = new TreeSet<String>();
        if (m.id.equals("openrouter")) web(m, root, key, "/key", null, null);                               // its list is open to everybody: only this tells whether the key is good
        for (Object x : Json.many(o, "data")) {
            String id = Json.str(x, "id").replaceFirst("^models/", "");
            if (id.isEmpty() || id.toLowerCase(Locale.ROOT).matches(".*(embed|whisper|tts|audio|speech|voice|image|imagine|video|veo|sora|dall-e|moderation|realtime|transcri|ocr|guard|rerank|live|aqa|music|lyria|omni).*")) continue;
            List<?> can = Json.many(x, "supported_parameters"); if (!can.isEmpty() && !can.contains("tools")) continue;
            l.add(id);
        }
        List<String> r = new ArrayList<String>(); for (String p : m.picks) if (l.remove(p)) r.add(p);
        r.addAll(l); return r;
    }

    // ------------------------------------------------------------------ a talk

    static final class Call { String id, name; Map<String, Object> args; boolean broken; }
    static final class Reply { final StringBuilder text = new StringBuilder(); final List<Call> calls = new ArrayList<Call>(); boolean cut, refused; }

    /** One task with one model. What was said is only ever added to, never changed: some makers check that, and all of them read it faster. */
    static final class Talk {
        final Maker m; final String model; private final String root, key, system; private final Object tools; private final List<Object> said = new ArrayList<Object>();
        /** The model can look at pictures. */
        boolean eyes; private volatile HttpURLConnection line; volatile boolean over; private boolean plain;

        Talk(Maker m, String system, Map<String, Object> tool) {
            this.m = m; this.system = system; model = Mind.model(m); root = Mind.root(m); key = Mind.key(m); eyes = !get(m, "blind").equals(model);
            Object ps = tool.get("parameters"); String n = (String) tool.get("name"), d = (String) tool.get("description");
            tools = Json.list(m.wire == CLAUDE ? Json.map("name", n, "description", d, "input_schema", ps) : m.wire == RESPONSES ? Json.map("type", "function", "name", n, "description", d, "parameters", ps, "strict", false) : Json.map("type", "function", "function", tool));
        }
        void user(String text, byte[] jpg) { said.add(Json.map("role", "user", "content", parts(text, jpg))); }
        /** What she said in an earlier talk. */
        void mira(String text) { said.add(Json.map("role", "assistant", "content", m.wire == RESPONSES ? Json.list(Json.map("type", "output_text", "text", text)) : text)); }
        private Object parts(String text, byte[]... jpgs) {
            List<Object> l = new ArrayList<Object>(); if (eyes && jpgs != null) for (byte[] j : jpgs) if (j != null) l.add(picture(j));
            if (l.isEmpty()) return m.wire == RESPONSES ? Json.list(Json.map("type", "input_text", "text", text)) : text;
            l.add(0, Json.map("type", m.wire == RESPONSES ? "input_text" : "text", "text", text)); return l;
        }
        private Object picture(byte[] jpg) {
            String b = Base64.getEncoder().encodeToString(jpg), url = "data:image/jpeg;base64," + b;
            return m.wire == CLAUDE ? Json.map("type", "image", "source", Json.map("type", "base64", "media_type", "image/jpeg", "data", b)) : m.wire == RESPONSES ? Json.map("type", "input_image", "image_url", url, "detail", "high") : Json.map("type", "image_url", "image_url", Json.map("url", url));
        }
        /** What came of the calls of the last reply: one text for each, the picture belongs to the first. */
        void results(List<Call> calls, List<String> texts, byte[]... jpgs) {
            if (m.wire == CLAUDE) { List<Object> l = new ArrayList<Object>(); for (int i = 0; i < calls.size(); i++) l.add(Json.map("type", "tool_result", "tool_use_id", calls.get(i).id, "content", parts(texts.get(i), i == 0 ? jpgs : new byte[0][]))); said.add(Json.map("role", "user", "content", l)); return; }
            for (int i = 0; i < calls.size(); i++) said.add(m.wire == RESPONSES ? Json.map("type", "function_call_output", "call_id", calls.get(i).id, "output", texts.get(i)) : Json.map("role", "tool", "tool_call_id", calls.get(i).id, "content", texts.get(i)));
            if (eyes && jpgs != null) for (byte[] j : jpgs) if (j != null) { said.add(Json.map("role", "user", "content", parts(jpgs.length > 1 ? "You, and the screen now:" : "The screen now:", jpgs))); break; }
        }
        /** Ends the connection, from any thread. */
        void hangUp() { over = true; HttpURLConnection c = line; if (c != null) new Thread(c::disconnect, "MiraHangsUp").start(); }

        Reply ask() throws IOException {
            for (int again = 0; ; again++) {
                try { after = 0; return read(web(m, root, key, m.wire == CLAUDE ? "/messages" : m.wire == RESPONSES ? "/responses" : "/chat/completions", body(), c -> line = c)); }
                catch (Trouble t) {
                    log.info("ai " + m.id + " " + model + ": " + t.code + " " + t.raw.replace('\n', ' ')); if (over) throw t;
                    String low = t.raw.toLowerCase(Locale.ROOT); boolean odd = t.code == 400 || t.code == 404 || t.code == 415 || t.code == 422 || m.own() && t.code >= 500;
                    if (odd && eyes && shown() && low.matches("(?s).*(image|vision|multimodal|picture|content type|must be a string).*")) { eyes = false; set(m, "blind", model); store(); blind(); continue; }   // it cannot see: from now on words only
                    if (odd && !plain && m.wire == CHAT && low.matches("(?s).*(reasoning|max_tokens|unsupported parameter|unknown (field|parameter|name)|extra inputs).*")) { plain = true; continue; }
                    if (again >= 2 || !(t.code == 429 || t.code >= 500)) throw t;
                    try { Thread.sleep(Math.min(12000, after > 0 ? after : 1500L << again)); } catch (InterruptedException e) { throw t; } if (over) throw t;
                }
            }
        }
        private boolean shown() { return Json.write(said).contains("base64"); }
        /** Takes the pictures out again: this model has never accepted one. */
        private void blind() {
            for (Object o : said) if (!Json.str(o, "role").equals("assistant")) for (Object q : m.wire == CLAUDE ? Json.many(o, "content") : Json.list(o)) { Map<String, Object> p = Json.obj(Json.at(q, "content") != null ? q : o); Object c = p.get("content"); if (!(c instanceof List) || Json.at(c, 0, "type") == null || Json.str(c, 0, "type").equals("tool_result")) continue; if (((List<?>) c).size() > 1) { String t = Json.str(c, 0, "text"); p.put("content", m.wire == RESPONSES ? Json.list(Json.map("type", "input_text", "text", t)) : t); } }
        }

        private Object body() {
            if (m.wire == CLAUDE) { Map<String, Object> b = Json.map("model", model, "max_tokens", 16000, "system", system, "messages", said, "tools", tools, "cache_control", Json.map("type", "ephemeral")); if (!model.matches(".*(haiku-4|sonnet-4-5|opus-4-[015]|claude-3).*")) b.put("output_config", Json.map("effort", "low")); if (model.matches("claude-(opus|fable)-5.*|claude-sonnet-5-[56].*") && !model.equals("claude-fable-5")) b.put("fallbacks", "default"); return b; }
            if (m.wire == RESPONSES) return Json.map("model", model, "store", false, "instructions", system, "input", said, "tools", tools, "parallel_tool_calls", false, "reasoning", Json.map("effort", "low"));
            List<Object> all = Json.list(Json.map("role", "system", "content", system)); all.addAll(said); Map<String, Object> b = Json.map("model", model, "messages", all, "tools", tools);
            if (!plain) { if (m.id.equals("gemini") || m.id.equals("deepseek")) b.put("reasoning_effort", "low"); if (m.id.equals("openrouter")) { b.put("reasoning", Json.map("effort", "low")); b.put("max_tokens", 8000); } }
            return b;
        }

        private Reply read(Object o) throws Trouble {
            Reply r = new Reply();
            if (m.wire == CLAUDE) {
                List<?> c = Json.many(o, "content"); String stop = Json.str(o, "stop_reason"); r.cut = stop.equals("max_tokens"); r.refused = stop.equals("refusal"); if (r.refused) return r;
                if (!c.isEmpty()) said.add(Json.map("role", "assistant", "content", c));
                for (Object p : c) { String t = Json.str(p, "type"); if (t.equals("text")) add(r, Json.str(p, "text")); else if (t.equals("tool_use")) call(r, Json.str(p, "id"), Json.str(p, "name"), Json.at(p, "input")); }
            } else if (m.wire == RESPONSES) {
                for (Object p : Json.many(o, "output")) { said.add(p); String t = Json.str(p, "type"); if (t.equals("message")) for (Object q : Json.many(p, "content")) { add(r, Json.str(q, "text")); r.refused |= Json.str(q, "type").equals("refusal"); } else if (t.equals("function_call")) call(r, Json.str(p, "call_id"), Json.str(p, "name"), Json.at(p, "arguments")); }
                r.cut = Json.str(o, "status").equals("incomplete");
            } else {
                Map<String, Object> a = Json.obj(Json.at(o, "choices", 0, "message")); if (a.isEmpty()) throw new Trouble(m.name + " gave no answer.", 0, Json.write(o)); a.put("role", "assistant"); if (!a.containsKey("content")) a.put("content", ""); said.add(a);     // as it came: some makers want their own notes back
                Object c = a.get("content"); if (c instanceof List) for (Object p : (List<?>) c) add(r, Json.str(p, "text")); else add(r, Json.str(a, "content"));
                for (Object p : Json.many(a, "tool_calls")) call(r, Json.str(p, "id"), Json.str(p, "function", "name"), Json.at(p, "function", "arguments")); r.cut = Json.str(o, "choices", 0, "finish_reason").equals("length"); r.refused = Json.str(o, "choices", 0, "finish_reason").equals("content_filter");
            }
            return r;
        }
        private static void add(Reply r, String t) { t = t.replaceAll("(?s)<think>.*?</think>", "").trim(); if (!t.isEmpty()) r.text.append(r.text.length() > 0 ? "\n" : "").append(t); }
        private static void call(Reply r, String id, String name, Object args) { Call c = new Call(); c.id = id; c.name = name; if (args instanceof String) try { args = Json.read((String) args); } catch (RuntimeException e) { } c.broken = !(args instanceof Map); c.args = Json.obj(args); r.calls.add(c); }
    }
}
