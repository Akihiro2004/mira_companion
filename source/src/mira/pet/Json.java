package mira.pet;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads and writes JSON: objects are maps, lists are lists, whole numbers are Long, others Double. */
final class Json {
    private final String s; private int i;
    private Json(String s) { this.s = s; }

    static Object read(String s) {
        Json j = new Json(s); Object o = j.value(0); j.space(); if (j.i < s.length()) throw j.bad(); return o;
    }
    private IllegalArgumentException bad() { return new IllegalArgumentException("JSON at " + i); }
    private void space() { while (i < s.length() && " \t\r\n\uFEFF".indexOf(s.charAt(i)) >= 0) i++; }
    private char peek() { space(); if (i >= s.length()) throw bad(); return s.charAt(i); }
    private boolean take(char c) { if (peek() != c) return false; i++; return true; }
    private Object word(String w, Object v) { if (!s.startsWith(w, i)) throw bad(); i += w.length(); return v; }

    private Object value(int deep) {
        if (deep > 200) throw bad();
        char c = peek();
        if (c == '{') {
            i++; Map<String, Object> m = new LinkedHashMap<String, Object>(); if (take('}')) return m;
            do { if (peek() != '"') throw bad(); String k = text(); if (!take(':')) throw bad(); m.put(k, value(deep + 1)); } while (take(','));
            if (!take('}')) throw bad(); return m;
        }
        if (c == '[') { i++; List<Object> l = new ArrayList<Object>(); if (take(']')) return l; do l.add(value(deep + 1)); while (take(',')); if (!take(']')) throw bad(); return l; }
        if (c == '"') return text();
        if (c == 't') return word("true", Boolean.TRUE);
        if (c == 'f') return word("false", Boolean.FALSE);
        if (c == 'n') return word("null", null);
        int from = i; while (i < s.length() && "+-.eE0123456789".indexOf(s.charAt(i)) >= 0) i++;
        String n = s.substring(from, i);
        try { return n.matches("-?\\d{1,18}") ? (Object) Long.valueOf(n) : (Object) Double.valueOf(n); } catch (NumberFormatException e) { throw bad(); }
    }
    private String text() {
        StringBuilder b = new StringBuilder(); i++;
        while (true) {
            if (i >= s.length()) throw bad();
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c != '\\') { b.append(c); continue; }
            if (i >= s.length()) throw bad();
            c = s.charAt(i++);
            if (c == 'u') { if (i + 4 > s.length()) throw bad(); try { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); } catch (NumberFormatException e) { throw bad(); } i += 4; }
            else { int k = "nrtbf".indexOf(c); b.append(k < 0 ? c : "\n\r\t\b\f".charAt(k)); }
        }
    }

    static String write(Object o) { StringBuilder b = new StringBuilder(); write(o, b); return b.toString(); }
    private static void write(Object o, StringBuilder b) {
        if (o instanceof Map) { char c = '{'; for (Map.Entry<?, ?> e : ((Map<?, ?>) o).entrySet()) { b.append(c); write(String.valueOf(e.getKey()), b); b.append(':'); write(e.getValue(), b); c = ','; } b.append(c == '{' ? "{}" : "}"); }
        else if (o instanceof Iterable) { char c = '['; for (Object x : (Iterable<?>) o) { b.append(c); write(x, b); c = ','; } b.append(c == '[' ? "[]" : "]"); }
        else if (o == null || o instanceof Boolean || o instanceof Number) b.append(o);
        else {
            b.append('"'); String s = o.toString();
            for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c == '"' || c == '\\') b.append('\\').append(c); else if (c < 32 || c == 0x2028 || c == 0x2029 || Character.isSurrogate(c)) b.append(String.format("\\u%04x", (int) c)); else b.append(c); }
            b.append('"');
        }
    }

    /** map("a", 1, "b", "x") */
    static Map<String, Object> map(Object... kv) { Map<String, Object> m = new LinkedHashMap<String, Object>(); for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]); return m; }
    static List<Object> list(Object... v) { return new ArrayList<Object>(java.util.Arrays.asList(v)); }
    /** What stands at this path (names and numbers), or null. */
    static Object at(Object o, Object... path) {
        for (Object p : path) { if (p instanceof Integer) { List<?> l = o instanceof List ? (List<?>) o : null; int n = (Integer) p; o = l == null || n >= l.size() ? null : l.get(n); } else o = o instanceof Map ? ((Map<?, ?>) o).get(p) : null; }
        return o;
    }
    static String str(Object o, Object... path) { Object x = at(o, path); return x == null || x instanceof Map || x instanceof List ? "" : x.toString(); }
    static List<?> many(Object o, Object... path) { Object x = at(o, path); return x instanceof List ? (List<?>) x : new ArrayList<Object>(); }
    @SuppressWarnings("unchecked") static Map<String, Object> obj(Object o) { return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<String, Object>(); }
}
