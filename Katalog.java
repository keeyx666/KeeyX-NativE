package com.x.keeyx.core;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Katalog liga & klub + pencari logo. Isi data diambil apa adanya dari konstanta JavaScript
 * (CLUB_FULL, CLUB_COL, LEAGUE_CAT, LOGO_EMB, ...) ke assets/katalog.json; fungsi-fungsinya
 * (logoTok, embLogo, clubTheme, clubInitials, leagueFullName, ...) adalah terjemahan langsung dari versi JavaScript.
 */
public final class Katalog {

  public static final class Liga {
    public final String id, raw, name, ctry; public final String lv;
    Liga(String id, String raw, String name, String ctry, String lv) { this.id = id; this.raw = raw; this.name = name; this.ctry = ctry; this.lv = lv; }
  }

  private static final class Warna { final Pattern re; final String[] c; Warna(Pattern re, String[] c) { this.re = re; this.c = c; } }

  public final List<Liga> ligaKatalog = new ArrayList<>();
  public final Map<String, String> ligaLabel = new HashMap<>();
  public final Map<String, int[]> anggotaKatalog = new LinkedHashMap<>();
  public final Map<String, String> klubNamaLengkap = new HashMap<>();
  public final Map<String, String> klubNamaZh = new HashMap<>();
  public final Map<String, String> klubNama2 = new HashMap<>();
  public final Map<String, String[]> klubWarna = new HashMap<>();
  public final Map<String, String[]> klubAksen = new HashMap<>();
  public final Map<String, Map<String, String>> klubMerek = new HashMap<>();
  private final Map<String, String> logoAlias = new HashMap<>();
  private final Set<String> logoUmum = new HashSet<>();
  private final Map<String, String> logoZh = new HashMap<>();
  private final List<Warna> warnaNama = new ArrayList<>();
  private final List<String> logoKey = new ArrayList<>();
  private final List<String> logoFile = new ArrayList<>();
  private final Map<String, Set<String>> embSets = new LinkedHashMap<>();
  private final Map<String, String> embCache = new HashMap<>();

  // ------------------------------------------------------------------ muat
  public static Katalog fromJson(String json) {
    Json.Obj o = (Json.Obj) Json.parse(json);
    Katalog k = new Katalog();
    Json.Arr lc = o.arr("ligaKatalog");
    for (int i = 0; i < lc.size(); i++) {
      Json.Obj l = (Json.Obj) lc.get(i);
      k.ligaKatalog.add(new Liga(l.str("id"), l.str("raw"), l.str("name"), l.str("ctry"), String.valueOf(l.get("lv"))));
    }
    strMap(o.obj("ligaLabel"), k.ligaLabel);
    Json.Obj am = o.obj("anggotaKatalog");
    for (String key : am.keys()) {
      Json.Arr a = (Json.Arr) am.get(key); int[] r = new int[a.size()];
      for (int i = 0; i < r.length; i++) r[i] = (int) ((Json.Num) a.get(i)).l();
      k.anggotaKatalog.put(key, r);
    }
    strMap(o.obj("klubNamaLengkap"), k.klubNamaLengkap);
    strMap(o.obj("klubNamaZh"), k.klubNamaZh);
    strMap(o.obj("klubNama2"), k.klubNama2);
    strArrMap(o.obj("klubWarna"), k.klubWarna);
    strArrMap(o.obj("klubAksen"), k.klubAksen);
    Json.Obj mk = o.obj("klubMerek");
    for (String key : mk.keys()) { Map<String, String> m = new LinkedHashMap<>(); strMap((Json.Obj) mk.get(key), m); k.klubMerek.put(key, m); }
    strMap(o.obj("logoAlias"), k.logoAlias);
    Json.Arr lu = o.arr("logoUmum");
    for (int i = 0; i < lu.size(); i++) k.logoUmum.add((String) lu.get(i));
    strMap(o.obj("logoZh"), k.logoZh);
    Json.Arr wn = o.arr("warnaNama");
    for (int i = 0; i < wn.size(); i++) {
      Json.Obj w = (Json.Obj) wn.get(i); Json.Arr c = w.arr("c");
      String fl = w.str("flags");
      k.warnaNama.add(new Warna(Pattern.compile(w.str("re"), fl.indexOf('i') >= 0 ? Pattern.CASE_INSENSITIVE : 0), new String[] { (String) c.get(0), (String) c.get(1) }));
    }
    Json.Arr lg = o.arr("logo");
    for (int i = 0; i < lg.size(); i++) {
      Json.Arr p = (Json.Arr) lg.get(i);
      k.logoKey.add((String) p.get(0)); k.logoFile.add((String) p.get(1));
    }
    return k;
  }

  private static void strMap(Json.Obj o, Map<String, String> out) { for (String k : o.keys()) out.put(k, (String) o.get(k)); }
  private static void strArrMap(Json.Obj o, Map<String, String[]> out) {
    for (String k : o.keys()) { Json.Arr a = (Json.Arr) o.get(k); String[] r = new String[a.size()]; for (int i = 0; i < r.length; i++) r[i] = (String) a.get(i); out.put(k, r); }
  }

  // ------------------------------------------------------------------ util gaya JavaScript
  private static boolean jsWs(char c) {
    return c == '\t' || c == '\n' || c == 0x0B || c == '\f' || c == '\r' || c == ' ' || c == 0xA0 || c == 0x1680
        || (c >= 0x2000 && c <= 0x200A) || c == 0x2028 || c == 0x2029 || c == 0x202F || c == 0x205F || c == 0x3000 || c == 0xFEFF;
  }
  /** String.prototype.trim milik JavaScript. */
  static String jsTrim(String s) {
    int a = 0, b = s.length();
    while (a < b && jsWs(s.charAt(a))) a++;
    while (b > a && jsWs(s.charAt(b - 1))) b--;
    return s.substring(a, b);
  }
  private static final Pattern WS_RUN = Pattern.compile("[\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]+");
  private static final Pattern STOP = Pattern.compile("FC|AFC|CD|UD|CF|SD|CA|RCD|AD|CE|SL|SC|AC|AS|BV|SV|CP|AZ", Pattern.CASE_INSENSITIVE);
  private static final Pattern STOP2 = Pattern.compile("stade|de|du|des|la|le|les|us|usl|en|avant|football|foot|club|mfc|co|[0-9]+", Pattern.CASE_INSENSITIVE);
  private static final Pattern RESERVE = Pattern.compile("(^|\\s)(b|ii|u[0-9][0-9]|reserves?)(\\s|$)", Pattern.CASE_INSENSITIVE);
  private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");
  private static final Pattern DIAKRITIK = Pattern.compile("[\\u0300-\\u036f]");

  private static boolean truthy(String s) { return s != null && !s.isEmpty(); }

  /** Number(s) milik JavaScript untuk string (dipakai +id). NaN bila bukan angka. */
  static double jsNumber(String s) {
    if (s == null) return 0;
    String t = jsTrim(s);
    if (t.isEmpty()) return 0;
    if (t.equals("Infinity") || t.equals("+Infinity")) return Double.POSITIVE_INFINITY;
    if (t.equals("-Infinity")) return Double.NEGATIVE_INFINITY;
    if (t.length() > 2 && t.charAt(0) == '0') {
      char x = t.charAt(1); int radix = (x == 'x' || x == 'X') ? 16 : (x == 'o' || x == 'O') ? 8 : (x == 'b' || x == 'B') ? 2 : 0;
      if (radix != 0) { try { return new java.math.BigInteger(t.substring(2), radix).doubleValue(); } catch (NumberFormatException e) { return Double.NaN; } }
    }
    if (!t.matches("[+-]?([0-9]+\\.?[0-9]*|\\.[0-9]+)([eE][+-]?[0-9]+)?")) return Double.NaN;
    return Double.parseDouble(t);
  }
  private static String jsNumStr(double d) {
    if (Double.isNaN(d)) return "NaN";
    if (Double.isInfinite(d)) return d > 0 ? "Infinity" : "-Infinity";
    if (d == Math.rint(d) && Math.abs(d) < 1e21) return new java.math.BigDecimal(d).toBigInteger().toString();
    return Double.toString(d);
  }

  // ------------------------------------------------------------------ nama & liga
  public String dispTeam(String team, String teamName) {
    String k = String.valueOf(team);
    String v = klubNamaLengkap.get(k); if (truthy(v)) return v;
    v = klubNama2.get(k); if (truthy(v)) return v;
    return truthy(teamName) ? teamName : "";
  }

  public Liga leagueCat(String id) {
    String k = String.valueOf(id);
    for (Liga l : ligaKatalog) if (l.id.equals(k)) return l;
    return null;
  }

  public String leagueFullName(String id, String raw) {
    Liga c = leagueCat(id);
    if (c == null && raw != null) for (Liga l : ligaKatalog) if (l.raw.equals(raw)) { c = l; break; }
    if (c != null) return c.name + " (" + c.ctry + ", divisi " + c.lv + ")";
    String lab = raw == null ? null : ligaLabel.get(raw);
    if (truthy(lab)) return lab;
    if (truthy(raw)) return raw;
    return "Liga " + id; // id null -> "Liga null", sama dengan JS
  }

  public String dispLeague(String comp, String leagueName) {
    Liga c = leagueCat(comp);
    if (c != null) return c.name;
    String lab = leagueName == null ? null : ligaLabel.get(leagueName);
    if (truthy(lab)) return lab;
    return truthy(leagueName) ? leagueName : "";
  }

  // ------------------------------------------------------------------ warna & inisial klub
  public String[] clubTheme(String id) {
    String[] c = klubWarna.get(String.valueOf(id));
    if (c != null) return c;
    double n = jsNumber(id); if (Double.isNaN(n)) n = 0;
    double h = (Math.abs(n) * 137) % 360;
    return new String[] { "hsl(" + jsNumStr(h) + ",55%,38%)", "hsl(" + jsNumStr((h + 30) % 360) + ",55%,18%)" };
  }

  public static String clubInitials(String n) {
    String src = truthy(n) ? n : "?";
    List<String> w = new ArrayList<>();
    for (String x : WS_RUN.split(src)) if (!x.isEmpty() && !STOP.matcher(x).matches()) w.add(x);
    List<String> w2 = new ArrayList<>();
    for (String x : w) if (!STOP2.matcher(x).matches()) w2.add(x);
    if (!w2.isEmpty()) w = w2;
    if (w.isEmpty()) return up(src.length() > 2 ? src.substring(0, 2) : src);
    String r;
    if (w.size() > 1) r = "" + w.get(0).charAt(0) + w.get(1).charAt(0);
    else { String a = w.get(0); r = a.length() > 3 ? a.substring(0, 3) : a; }
    return up(r);
  }
  private static String up(String s) { return s.toUpperCase(Locale.ROOT); }

  public String[] nameTheme(String team, String teamName) {
    String n = logoTok(truthy(dispTeam(team, teamName)) ? dispTeam(team, teamName) : (truthy(teamName) ? teamName : ""));
    for (Warna w : warnaNama) if (w.re.matcher(n).find()) return w.c;
    return null;
  }

  // ------------------------------------------------------------------ logo
  public static String logoTok(String n) {
    if (n == null) return "";
    String x = n.toLowerCase(Locale.ROOT);
    x = Normalizer.normalize(x, Normalizer.Form.NFD);
    x = DIAKRITIK.matcher(x).replaceAll("");
    x = x.replace("&", " and ");
    x = NON_ALNUM.matcher(x).replaceAll(" ");
    return jsTrim(x);
  }

  Set<String> logoSet(String n) {
    Set<String> out = new LinkedHashSet<>();
    for (String x : n.split(" ")) if (!x.isEmpty() && !logoUmum.contains(x)) out.add(x);
    return out;
  }
  private String sortedKey(Set<String> s) { List<String> l = new ArrayList<>(s); Collections.sort(l); return String.join(" ", l); }

  /** Berkas logo (mis. "logos/12.webp") untuk klub, atau "" bila tidak ada. */
  public String embLogo(String team, String teamName) {
    String id = String.valueOf(team);
    String name = jsTrim(teamName == null ? "" : teamName);
    String cacheKey = id + "|" + logoTok(name);
    String hit = embCache.get(cacheKey);
    if (hit != null) return hit;
    if (embSets.isEmpty()) for (String k : logoKey) embSets.put(k, logoSet(k));
    List<String> raw = new ArrayList<>();
    for (String r : new String[] { name, klubNamaLengkap.get(id), dispTeam(team, teamName) }) if (truthy(r)) raw.add(r);
    for (String r0 : raw) {
      String zh = logoZh.get(r0);
      String r = truthy(zh) ? zh : r0, nm = logoTok(r);
      List<String> cand = new ArrayList<>(); cand.add(nm);
      String al = logoAlias.get(nm); if (truthy(al)) cand.add(logoTok(al));
      Set<String> wanted = new HashSet<>();
      for (String x : cand) { String k = sortedKey(logoSet(x)); if (!k.isEmpty()) wanted.add(k); }
      for (int i = 0; i < logoKey.size(); i++) {
        if (wanted.contains(sortedKey(embSets.get(logoKey.get(i))))) { embCache.put(cacheKey, logoFile.get(i)); return logoFile.get(i); }
      }
    }
    for (String r0 : raw) {
      String zh = logoZh.get(r0);
      String r = truthy(zh) ? zh : r0;
      if (RESERVE.matcher(logoTok(r)).find()) continue;
      List<String> tk = new ArrayList<>();
      for (String x : logoSet(logoTok(r))) if (x.length() >= 3) tk.add(x);
      if (tk.isEmpty()) continue;
      List<Integer> hits = new ArrayList<>();
      for (int i = 0; i < logoKey.size(); i++) {
        Set<String> ks = embSets.get(logoKey.get(i));
        List<String> kd = new ArrayList<>();
        for (String x : ks) if (x.length() >= 3) kd.add(x);
        if (kd.isEmpty()) continue;
        boolean a = true; for (String x : tk) if (!ks.contains(x)) { a = false; break; }
        boolean b = true; for (String x : kd) if (!tk.contains(x)) { b = false; break; }
        if (a || b) hits.add(i);
      }
      if (hits.size() == 1) { String f = logoFile.get(hits.get(0)); embCache.put(cacheKey, f); return f; }
    }
    embCache.put(cacheKey, "");
    return "";
  }
}
