package com.x.keeyx.core;

import java.io.IOException;

/**
 * Pemeriksa save tanpa mengubah isinya. Data hanya dibaca dan diringkas untuk layar pratinjau.
 */
public final class SaveInspector {
    private SaveInspector() {}

    public static Result inspect(byte[] bytes) throws IOException {
        Json.Obj save = SaveFile.load(bytes);
        if (!"73ml-save".equals(save.str("format")) || save.obj("tables") == null || save.obj("meta") == null) {
            throw new IOException("Format tidak dikenali sebagai save 73ML.");
        }
        Json.Obj summary = save.obj("summary");
        Json.Obj tables = save.obj("tables");
        int players = countRows(tables, "gameplayers");
        int clubs = countRows(tables, "clubs");
        int squads = countRows(tables, "squads");
        String team = summary == null ? null : summary.str("team_name");
        String league = summary == null ? null : summary.str("league_name");
        String date = summary == null ? null : summary.str("date");
        return new Result(team, league, players, clubs, squads,
                intValue(summary, "season"), intValue(summary, "round"), intValue(summary, "rounds"),
                intValue(summary, "rank"), intValue(summary, "points"), intValue(summary, "won"),
                intValue(summary, "drawn"), intValue(summary, "lost"), intValue(summary, "comp"), date);
    }

    private static int intValue(Json.Obj object, String key) {
        if (object == null) return -1;
        Object value = object.get(key);
        if (value instanceof Json.Num) return (int) ((Json.Num) value).d();
        if (value instanceof Number) return ((Number) value).intValue();
        return -1;
    }

    private static int countRows(Json.Obj tables, String key) {
        Json.Obj table = tables.obj(key);
        Json.Arr rows = table == null ? null : table.arr("rows");
        return rows == null ? 0 : rows.size();
    }

    public static final class Result {
        public final String team, league;
        public final int players, clubs, squads, season, round, rounds, rank, points, won, drawn, lost, comp;
        public final String date;
        Result(String team, String league, int players, int clubs, int squads,
               int season, int round, int rounds, int rank, int points, int won, int drawn, int lost, int comp, String date) {
            this.team = team; this.league = league;
            this.players = players; this.clubs = clubs; this.squads = squads;
            this.season = season; this.round = round; this.rounds = rounds; this.rank = rank;
            this.points = points; this.won = won; this.drawn = drawn; this.lost = lost; this.comp = comp; this.date = date;
        }
    }
}
