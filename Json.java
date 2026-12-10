package com.x.keeyx.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON murni untuk berkas save. Niatnya satu: hasil tulis ulang SAMA PERSIS dengan yang dihasilkan JavaScript
 * (JSON.parse dengan teks angka asli + JSON.stringify), jadi data tidak berubah.
 *
 * Aturan yang ditiru dari JavaScript:
 *  - angka disimpan sebagai teks aslinya (200.0 tetap 200.0, bilangan besar tidak dibulatkan);
 *  - kunci objek bertipe indeks (0, 1, 2 ... tanpa nol di depan) selalu diurutkan naik lebih dulu,
 *    sisanya menurut urutan masuk;
 *  - string ditulis seperti JSON.stringify: hanya " \ dan karakter kontrol yang di-escape, huruf non-ASCII apa adanya.
 */
public final class Json {
  private Json() {}

  /** Angka dengan teks aslinya. */
  public static final class Num {
    public final String raw;
    public Num(String raw) { this.raw = raw; }
    public double d() { return Double.parseDouble(raw); }
    public long l() { return (long) Double.parseDouble(raw); }
    @Override public String toString() { return raw; }
  }

  /** Objek dengan urutan kunci ala JavaScript. */
  public static final class Obj {
    private final LinkedHashMap<String, Object> idx = new LinkedHashMap<>(); // kunci indeks (diurutkan saat tulis)
    private final LinkedHashMap<String, Object> oth = new LinkedHashMap<>();
    private boolean idxSorted = true;
    private long lastIdx = -1;

    public static boolean isIndexKey(String k) {
      int n = k.length();
      if (n == 0 || n > 10) return false;
      char c0 = k.charAt(0);
      if (c0 == '0') return n == 1;
      long v = 0;
      for (int i = 0; i < n; i++) {
        char c = k.charAt(i);
        if (c < '0' || c > '9') return false;
        v = v * 10 + (c - '0');
      }
      return v < 4294967295L;
    }

    public Object put(String k, Object v) {
      if (isIndexKey(k)) {
        long n = Long.parseLong(k);
        if (!idx.containsKey(k)) { if (n < lastIdx) idxSorted = false; else lastIdx = n; }
        return idx.put(k, v);
      }
      return oth.put(k, v);
    }
    public Object get(String k) { Object v = idx.get(k); return v != null ? v : oth.get(k); }
    public boolean has(String k) { return idx.containsKey(k) || oth.containsKey(k); }
    public Object remove(String k) { Object v = idx.remove(k); if (v == null) v = oth.remove(k); return v; }
    public int size() { return idx.size() + oth.size(); }

    /** Kunci menurut urutan JavaScript. */
    public List<String> keys() {
      List<String> out = new ArrayList<>(size());
      if (!idx.isEmpty()) {
        List<String> a = new ArrayList<>(idx.keySet());
        if (!idxSorted) Collections.sort(a, (x, y) -> Long.compare(Long.parseLong(x), Long.parseLong(y)));
        out.addAll(a);
      }
      out.addAll(oth.keySet());
      return out;
    }
    public Obj obj(String k) { Object v = get(k); return v instanceof Obj ? (Obj) v : null; }
    public Arr arr(String k) { Object v = get(k); return v instanceof Arr ? (Arr) v : null; }
    public String str(String k) { Object v = get(k); return v instanceof String ? (String) v : null; }
  }

  /** Larik. */
  public static final class Arr {
    public final ArrayList<Object> a;
    public Arr() { a = new ArrayList<>(); }
    public Arr(int cap) { a = new ArrayList<>(cap); }
    public int size() { return a.size(); }
    public Object get(int i) { return a.get(i); }
    public void add(Object v) { a.add(v); }
    public Object set(int i, Object v) { return a.set(i, v); }
  }

  /** null di JSON. */
  public static final Object NULL = new Object() { @Override public String toString() { return "null"; } };

  // ---------------------------------------------------------------- parse
  public static Object parse(String s) {
    P p = new P(s);
    p.ws();
    Object v = p.value();
    p.ws();
    if (p.i != s.length()) throw p.err("sisa teks setelah JSON");
    return v;
  }

  private static final class P {
    final String s; int i;
    P(String s) { this.s = s; }
    RuntimeException err(String m) { return new IllegalArgumentException("JSON rusak di posisi " + i + ": " + m); }
    void ws() { int n = s.length(); while (i < n) { char c = s.charAt(i); if (c == ' ' || c == '\n' || c == '\r' || c == '\t') i++; else break; } }
    Object value() {
      if (i >= s.length()) throw err("data berakhir mendadak");
      char c = s.charAt(i);
      switch (c) {
        case '{': return object();
        case '[': return array();
        case '"': return string();
        case 't': lit("true"); return Boolean.TRUE;
        case 'f': lit("false"); return Boolean.FALSE;
        case 'n': lit("null"); return NULL;
        default: return number();
      }
    }
    void lit(String w) { if (!s.startsWith(w, i)) throw err("diharapkan " + w); i += w.length(); }
    Obj object() {
      Obj o = new Obj(); i++; ws();
      if (s.charAt(i) == '}') { i++; return o; }
      while (true) {
        ws(); if (s.charAt(i) != '"') throw err("kunci harus string");
        String k = string(); ws();
        if (s.charAt(i) != ':') throw err("diharapkan :"); i++; ws();
        o.put(k, value()); ws();
        char c = s.charAt(i++);
        if (c == ',') continue;
        if (c == '}') return o;
        throw err("diharapkan , atau }");
      }
    }
    Arr array() {
      Arr a = new Arr(); i++; ws();
      if (s.charAt(i) == ']') { i++; return a; }
      while (true) {
        ws(); a.add(value()); ws();
        char c = s.charAt(i++);
        if (c == ',') continue;
        if (c == ']') return a;
        throw err("diharapkan , atau ]");
      }
    }
    String string() {
      int st = ++i, n = s.length();
      // jalur cepat: tanpa escape
      while (i < n) { char c = s.charAt(i); if (c == '"') { String r = s.substring(st, i); i++; return r; } if (c == '\\') break; i++; }
      StringBuilder b = new StringBuilder(); b.append(s, st, i);
      while (i < n) {
        char c = s.charAt(i++);
        if (c == '"') return b.toString();
        if (c != '\\') { b.append(c); continue; }
        char e = s.charAt(i++);
        switch (e) {
          case '"': b.append('"'); break; case '\\': b.append('\\'); break; case '/': b.append('/'); break;
          case 'b': b.append('\b'); break; case 'f': b.append('\f'); break; case 'n': b.append('\n'); break;
          case 'r': b.append('\r'); break; case 't': b.append('\t'); break;
          case 'u': b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; break;
          default: throw err("escape tidak dikenal");
        }
      }
      throw err("string tidak ditutup");
    }
    Num number() {
      int st = i, n = s.length();
      while (i < n) { char c = s.charAt(i); if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') i++; else break; }
      if (st == i) throw err("nilai tidak dikenal");
      return new Num(s.substring(st, i));
    }
  }

  // ---------------------------------------------------------------- tulis
  public static String stringify(Object v) {
    StringBuilder b = new StringBuilder(1 << 20);
    write(b, v);
    return b.toString();
  }

  public static void write(StringBuilder b, Object v) {
    if (v instanceof Obj) {
      Obj o = (Obj) v; b.append('{'); boolean first = true;
      for (String k : o.keys()) { if (!first) b.append(','); first = false; str(b, k); b.append(':'); write(b, o.get(k)); }
      b.append('}');
    } else if (v instanceof Arr) {
      Arr a = (Arr) v; b.append('['); int n = a.size();
      for (int i = 0; i < n; i++) { if (i > 0) b.append(','); write(b, a.get(i)); }
      b.append(']');
    } else if (v instanceof String) str(b, (String) v);
    else if (v instanceof Num) b.append(((Num) v).raw);
    else if (v instanceof Boolean) b.append(((Boolean) v) ? "true" : "false");
    else b.append("null");
  }

  private static final char[] HEX = "0123456789abcdef".toCharArray();

  private static void str(StringBuilder b, String s) {
    b.append('"');
    int n = s.length();
    for (int i = 0; i < n; i++) {
      char c = s.charAt(i);
      switch (c) {
        case '"': b.append("\\\""); break;
        case '\\': b.append("\\\\"); break;
        case '\b': b.append("\\b"); break;
        case '\f': b.append("\\f"); break;
        case '\n': b.append("\\n"); break;
        case '\r': b.append("\\r"); break;
        case '\t': b.append("\\t"); break;
        default:
          boolean lone = false;
          if (Character.isHighSurrogate(c)) { if (i + 1 < n && Character.isLowSurrogate(s.charAt(i + 1))) { b.append(c).append(s.charAt(++i)); continue; } lone = true; }
          else if (Character.isLowSurrogate(c)) lone = true;
          if (c < 0x20 || lone) { b.append("\\u").append(HEX[(c >> 12) & 15]).append(HEX[(c >> 8) & 15]).append(HEX[(c >> 4) & 15]).append(HEX[c & 15]); }
          else b.append(c);
      }
    }
    b.append('"');
  }
}
