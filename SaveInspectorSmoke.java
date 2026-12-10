import com.x.keeyx.core.*;
public class SaveInspectorSmoke {
 public static void main(String[] a) throws Exception {
  Json.Obj root=new Json.Obj();
  root.put("format","73ml-save");
  Json.Obj summary=new Json.Obj(); summary.put("team_name","KeeyX FC"); summary.put("league_name","Test League");
  summary.put("season",new Json.Num("4")); summary.put("round",new Json.Num("12")); summary.put("rounds",new Json.Num("38"));
  summary.put("rank",new Json.Num("2")); summary.put("points",new Json.Num("28")); summary.put("won",new Json.Num("8"));
  summary.put("drawn",new Json.Num("4")); summary.put("lost",new Json.Num("0")); summary.put("date","2026-12-10"); root.put("summary",summary);
  Json.Obj tables=new Json.Obj();
  for(String k:new String[]{"gameplayers","clubs","squads"}) { Json.Obj t=new Json.Obj(); Json.Arr rows=new Json.Arr(); rows.add("row"); t.put("rows",rows); tables.put(k,t); }
  root.put("tables",tables); root.put("meta",new Json.Obj());
  SaveInspector.Result r=SaveInspector.inspect(SaveFile.save(root));
  if(!"KeeyX FC".equals(r.team)||r.players!=1||r.clubs!=1||r.squads!=1) throw new AssertionError();
  if(r.season!=4||r.round!=12||r.rounds!=38||r.rank!=2||r.points!=28||r.won!=8||r.drawn!=4||r.lost!=0||!"2026-12-10".equals(r.date)) throw new AssertionError("summary fields mismatch");
  System.out.println("SaveInspector smoke test: PASS");
 }
}
