import com.x.keeyx.core.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

public class UjiKatalog {
  static int gagal = 0, total = 0;
  static String S(Object o) { return o == Json.NULL || o == null ? null : (String) o; }
  static void cek(String grup, Object in, String got, String exp) {
    total++;
    if (!java.util.Objects.equals(got, exp)) { if (gagal++ < 15) System.out.println("BEDA [" + grup + "] input=" + in + " java=" + got + " js=" + exp); }
  }
  static String arr(String[] a) { return a == null ? null : String.join("|", a); }
  static String arr(Json.Arr a) { if (a == null) return null; StringBuilder b = new StringBuilder(); for (int i = 0; i < a.size(); i++) { if (i > 0) b.append('|'); b.append((String) a.get(i)); } return b.toString(); }
  public static void main(String[] x) throws Exception {
    Katalog k = Katalog.fromJson(new String(Files.readAllBytes(Paths.get(x[0])), StandardCharsets.UTF_8));
    Json.Obj c = (Json.Obj) Json.parse(new String(Files.readAllBytes(Paths.get(x[1])), StandardCharsets.UTF_8));
    Json.Arr a;
    a = c.arr("embLogo");     for (int i = 0; i < a.size(); i++) { Json.Obj o = (Json.Obj) a.get(i); cek("embLogo", o.get("id") + "/" + o.get("n"), k.embLogo(S(o.get("id")), S(o.get("n"))), S(o.get("exp"))); }
    a = c.arr("nameTheme");   for (int i = 0; i < a.size(); i++) { Json.Obj o = (Json.Obj) a.get(i); Object e = o.get("exp"); cek("nameTheme", o.get("id") + "/" + o.get("n"), arr(k.nameTheme(S(o.get("id")), S(o.get("n")))), e instanceof Json.Arr ? arr((Json.Arr) e) : null); }
    a = c.arr("dispTeam");    for (int i = 0; i < a.size(); i++) { Json.Obj o = (Json.Obj) a.get(i); cek("dispTeam", o.get("id") + "/" + o.get("n"), k.dispTeam(S(o.get("id")), S(o.get("n"))), S(o.get("exp"))); }
    a = c.arr("clubTheme");   for (int i = 0; i < a.size(); i++) { Json.Obj o = (Json.Obj) a.get(i); cek("clubTheme", o.get("id"), arr(k.clubTheme(S(o.get("id")))), arr((Json.Arr) o.get("exp"))); }
    a = c.arr("initials");    for (int i = 0; i < a.size(); i++) { Json.Obj o = (Json.Obj) a.get(i); cek("initials", o.get("n"), Katalog.clubInitials(S(o.get("n"))), S(o.get("exp"))); }
    a = c.arr("logoTok");     for (int i = 0; i < a.size(); i++) { Json.Obj o = (Json.Obj) a.get(i); cek("logoTok", o.get("n"), Katalog.logoTok(S(o.get("n"))), S(o.get("exp"))); }
    a = c.arr("leagueFull");  for (int i = 0; i < a.size(); i++) { Json.Obj o = (Json.Obj) a.get(i); cek("leagueFull", o.get("id") + "/" + o.get("raw"), k.leagueFullName(S(o.get("id")), S(o.get("raw"))), S(o.get("exp"))); }
    a = c.arr("dispLeague");  for (int i = 0; i < a.size(); i++) { Json.Obj o = (Json.Obj) a.get(i); cek("dispLeague", o.get("id") + "/" + o.get("raw"), k.dispLeague(S(o.get("id")), S(o.get("raw"))), S(o.get("exp"))); }
    System.out.println("Dicek: " + total + " kasus, beda dari JavaScript: " + gagal);
  }
}
