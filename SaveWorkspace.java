package com.x.keeyx.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Ruang kerja edit save: perubahan hanya berada di memori sampai export() dipanggil.
 * Struktur JSON yang tidak dikenal dipertahankan; hanya field yang diminta yang disentuh.
 */
public final class SaveWorkspace {
    private Json.Obj save;
    private boolean dirty;
    private java.util.Map<String,String> displayNameCache;

    private SaveWorkspace(Json.Obj save) { this.save = save; }

    public static SaveWorkspace open(byte[] source) throws IOException {
        Json.Obj root = SaveFile.load(source);
        if (!"73ml-save".equals(root.str("format")) || root.obj("tables") == null || root.obj("meta") == null) {
            throw new IOException("Format tidak dikenali sebagai save 73ml.");
        }
        return new SaveWorkspace(root);
    }

    public java.util.List<String> jsonEditorOptions() {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        out.add("summary");
        Json.Obj meta = save.obj("meta");
        if (meta != null) for (String key : meta.keys()) out.add("m:" + key);
        Json.Obj tables = save.obj("tables");
        if (tables != null) for (String key : tables.keys()) out.add("t:" + key);
        return out;
    }

    public String readJsonEditorValue(String selector) throws IOException {
        if ("summary".equals(selector)) return Json.stringify(save.obj("summary"));
        if (selector != null && selector.startsWith("m:")) {
            String key = selector.substring(2);
            Json.Obj meta = save.obj("meta");
            Object raw = meta == null ? null : meta.get(key);
            if (raw == null) throw new IOException("Metadata tidak ditemukan.");
            if (raw instanceof String) {
                try { return Json.stringify(Json.parse((String) raw)); }
                catch (RuntimeException ignored) { return Json.stringify(raw); }
            }
            return Json.stringify(raw);
        }
        if (selector != null && selector.startsWith("t:")) {
            String key = selector.substring(2);
            Json.Obj tables = save.obj("tables");
            Json.Obj table = tables == null ? null : tables.obj(key);
            if (table == null) throw new IOException("Tabel tidak ditemukan.");
            return Json.stringify(table);
        }
        throw new IOException("Bagian JSON tidak dikenal.");
    }

    public void applyJsonEditorValue(String selector, String jsonText) throws IOException {
        Object parsed;
        try { parsed = Json.parse(jsonText); }
        catch (RuntimeException e) { throw new IOException("JSON tidak valid: " + e.getMessage(), e); }
        Json.Obj working;
        try { working = (Json.Obj) Json.parse(Json.stringify(save)); }
        catch (RuntimeException e) { throw new IOException("Save tidak dapat disalin untuk editor JSON.", e); }
        if ("summary".equals(selector)) {
            if (!(parsed instanceof Json.Obj)) throw new IOException("Ringkasan save harus berupa objek JSON.");
            working.put("summary", parsed);
        } else if (selector != null && selector.startsWith("m:")) {
            String key = selector.substring(2);
            Json.Obj meta = working.obj("meta");
            if (meta == null || !meta.has(key)) throw new IOException("Metadata tidak ditemukan.");
            meta.put(key, Json.stringify(parsed));
        } else if (selector != null && selector.startsWith("t:")) {
            String key = selector.substring(2);
            if (!(parsed instanceof Json.Obj)) throw new IOException("Tabel harus berupa objek JSON.");
            Json.Obj tables = working.obj("tables");
            if (tables == null || !tables.has(key)) throw new IOException("Tabel tidak ditemukan.");
            Json.Obj table = (Json.Obj) parsed;
            if ("gameplayers".equals(key)) {
                Json.Arr rows = table.arr("rows");
                if (rows == null) throw new IOException("Tabel gameplayers harus memiliki rows.");
                for (int i = 0; i < rows.size(); i++) {
                    Json.Arr row = rows.get(i) instanceof Json.Arr ? (Json.Arr) rows.get(i) : null;
                    if (row == null || row.size() < 3 || row.get(0) == null || !(row.get(2) instanceof String))
                        throw new IOException("Baris pemain ke-" + (i + 1) + " tidak lengkap.");
                    try {
                        if (!(Json.parse((String) row.get(2)) instanceof Json.Obj))
                            throw new IOException("Data pemain ke-" + (i + 1) + " harus berupa objek JSON.");
                    } catch (RuntimeException e) {
                        throw new IOException("JSON pemain ke-" + (i + 1) + " rusak.", e);
                    }
                }
            }
            tables.put(key, table);
        } else {
            throw new IOException("Bagian JSON tidak dikenal.");
        }
        this.save = working;
        this.displayNameCache = null;
        this.dirty = true;
    }

    public boolean isDirty() { return dirty; }
    public void markExported() { dirty = false; }

    public void removePlayer(int index, boolean keepWorldRecord) throws IOException {
        Json.Obj working;
        try { working = (Json.Obj) Json.parse(Json.stringify(save)); }
        catch (RuntimeException e) { throw new IOException("Save tidak dapat disalin untuk operasi hapus.", e); }
        SaveWorkspace transaction = new SaveWorkspace(working);
        transaction.removePlayerInternal(index, keepWorldRecord);
        this.save = working;
        this.displayNameCache = null;
        this.dirty = true;
    }

    private void removePlayerInternal(int index, boolean keepWorldRecord) throws IOException {
        String cardId = playerCardId(index);
        WorldRef ref = findWorldRef(cardId);
        if (!keepWorldRecord) {
            if (ref != null) {
                Json.Obj world = metaObject(ref.key);
                Json.Obj players = world.obj("players");
                Json.Obj record = players == null ? null : players.obj(ref.playerId);
                if (record != null) {
                    Object club = record.get("club");
                    if (club != null) removePlayerFromClubRoster(world, String.valueOf(club), ref.playerId);
                    players.remove(ref.playerId);
                    putMetaObject(ref.key, world);
                }
            }
            try {
                Json.Obj finance = metaObject("iml_finance_v1");
                Json.Obj relationships = finance.obj("relationships");
                Json.Obj players = relationships == null ? null : relationships.obj("players");
                if (players != null) {
                    boolean changed = false;
                    for (String pid : new java.util.ArrayList<>(players.keys())) {
                        Json.Obj relationship = players.obj(pid);
                        if (relationship != null && relationship.get("card") != null
                                && cardId.equals(String.valueOf(relationship.get("card")))) {
                            players.remove(pid);
                            changed = true;
                        }
                    }
                    if (changed) putMetaObject("iml_finance_v1", finance);
                }
            } catch (IOException ignored) {}
        }

        try {
            Json.Obj health = metaObject("iml_health_v1");
            Json.Obj cards = health.obj("cards");
            if (cards != null && cards.remove(cardId) != null) putMetaObject("iml_health_v1", health);
        } catch (IOException ignored) {}

        purgeCardFromSquad(cardId);
        Json.Arr rows = requireRows("gameplayers");
        rows.a.remove(index);
        if (displayNameCache != null) displayNameCache.remove(cardId);
        dirty = true;
    }

    private static final class WorldRef {
        final String key, playerId;
        WorldRef(String key, String playerId) { this.key=key; this.playerId=playerId; }
    }

    private WorldRef findWorldRef(String cardId) {
        java.util.Map<String,String> pidToCard = new java.util.HashMap<>();
        java.util.Set<String> directCards = new java.util.HashSet<>();
        try {
            Json.Obj finance = metaObject("iml_finance_v1");
            Json.Obj rel = finance.obj("relationships");
            Json.Obj players = rel == null ? null : rel.obj("players");
            if (players != null) for (String pid : players.keys()) {
                Json.Obj r = players.obj(pid);
                if (r != null && r.get("card") != null) pidToCard.put(pid, String.valueOf(r.get("card")));
            }
        } catch (IOException ignored) {}
        Json.Obj meta = save.obj("meta");
        if (meta == null) return null;
        WorldRef direct = null, linked = null;
        for (String key : meta.keys()) {
            if (!key.matches("iml_world(_v1|_lg_[0-9]+)")) continue;
            Json.Obj world;
            try { world = metaObject(key); } catch (IOException ignored) { continue; }
            Json.Obj players = world.obj("players");
            if (players == null) continue;
            for (String pid : players.keys()) {
                Json.Obj record = players.obj(pid);
                if (record == null) continue;
                Object card = record.get("card");
                if (card != null) {
                    String c = String.valueOf(card);
                    if (c.equals(cardId) && !(directCards.contains(c) && pid.matches("c[0-9]+"))) direct = new WorldRef(key, pid);
                    directCards.add(c);
                } else if (cardId.equals(pidToCard.get(pid)) && !directCards.contains(cardId)) {
                    linked = new WorldRef(key, pid);
                }
            }
        }
        return direct != null ? direct : linked;
    }

    private void removePlayerFromClubRoster(Json.Obj world, String clubId, String playerId) {
        Json.Obj clubs = world.obj("clubs");
        Json.Obj club = clubs == null ? null : clubs.obj(clubId);
        Json.Obj players = world.obj("players");
        if (club != null && players != null) removeRosterReferences(club, players, playerId);
    }

    private void removeRosterReferences(Object value, Json.Obj players, String playerId) {
        if (value instanceof Json.Arr) {
            Json.Arr array = (Json.Arr) value;
            boolean roster = array.size() > 0;
            for (int i = 0; i < array.size(); i++) {
                Object item = array.get(i);
                if (!(item instanceof String || item instanceof Json.Num) || !players.has(String.valueOf(item))) {
                    roster = false; break;
                }
            }
            if (roster) {
                for (int i = array.size() - 1; i >= 0; i--) if (playerId.equals(String.valueOf(array.get(i)))) array.a.remove(i);
            } else {
                for (int i = 0; i < array.size(); i++) removeRosterReferences(array.get(i), players, playerId);
            }
        } else if (value instanceof Json.Obj) {
            Json.Obj object = (Json.Obj) value;
            for (String key : object.keys()) removeRosterReferences(object.get(key), players, playerId);
        }
    }

    private void purgeCardFromSquad(String cardId) throws IOException {
        Json.Arr rows = tableRows("squads");
        if (rows == null || rows.size() == 0) return;
        Json.Arr row = asArray(rows.get(0));
        if (row.size() < 2 || !(row.get(1) instanceof String)) return;
        Json.Obj squad = parseObject((String) row.get(1), "squad");
        Json.Obj data = squad.obj("squad_data");
        if (data == null) return;
        Json.Arr list = data.arr("player_list");
        if (list != null) {
            Json.Arr order = null;
            Json.Obj gameplan = data.obj("squad_gameplan");
            Json.Obj settings = gameplan == null ? null : gameplan.obj("match_plan_settings");
            if (settings != null) order = settings.arr("order");
            for (int i = list.size() - 1; i >= 0; i--) {
                Json.Obj entry = list.get(i) instanceof Json.Obj ? (Json.Obj) list.get(i) : null;
                Json.Obj ref = entry == null ? null : entry.obj("gameplayer_id");
                if (ref != null && cardId.equals(String.valueOf(ref.get("id")))) {
                    list.a.remove(i);
                    if (order != null && i < order.size()) {
                        order.a.remove(i);
                        order.add(new Json.Num("255"));
                    }
                }
            }
        }
        purgeRefs(data, cardId);
        row.set(1, Json.stringify(squad));
        dirty = true;
    }

    private void purgeRefs(Object value, String cardId) {
        if (value instanceof Json.Arr) {
            Json.Arr array = (Json.Arr) value;
            for (int i = array.size() - 1; i >= 0; i--) {
                Object item = array.get(i);
                if (refToCard(item, cardId)) array.a.remove(i);
                else purgeRefs(item, cardId);
            }
        } else if (value instanceof Json.Obj) {
            Json.Obj object = (Json.Obj) value;
            for (String key : object.keys()) purgeRefs(object.get(key), cardId);
        }
    }

    private boolean refToCard(Object value, String cardId) {
        if (value == null || value == Json.NULL) return false;
        if (value instanceof String || value instanceof Json.Num) {
            return cardId.length() >= 5 && cardId.equals(String.valueOf(value));
        }
        if (value instanceof Json.Obj) {
            Json.Obj object = (Json.Obj) value;
            Json.Obj gameplayer = object.obj("gameplayer_id");
            if (gameplayer != null && cardId.equals(String.valueOf(gameplayer.get("id")))) return true;
            return object.has("serial") && object.get("id") != null && cardId.equals(String.valueOf(object.get("id")));
        }
        return false;
    }

    public String playerName(int index) throws IOException {
        String cardId = playerCardId(index);
        if (displayNameCache == null) displayNameCache = scanPlayerNames();
        String name = displayNameCache.get(cardId);
        if (name == null || name.trim().isEmpty()) {
            CardCatalog.Card card = CardCatalog.get(cardId);
            if (card != null) name = card.name;
        }
        return name == null || name.trim().isEmpty() ? cardId : name;
    }

    private static final class NameTarget {
        final String card;
        final boolean playerId;
        NameTarget(String card, boolean playerId) { this.card = card; this.playerId = playerId; }
    }

    private java.util.Map<String,String> scanPlayerNames() throws IOException {
        java.util.Map<String,NameTarget> wanted = new java.util.HashMap<>();
        Json.Arr rows = requireRows("gameplayers");
        java.util.Set<String> cards = new java.util.HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            Json.Arr row = asArray(rows.get(i));
            String card = String.valueOf(row.get(0));
            cards.add(card);
            wanted.put(card, new NameTarget(card, false));
        }
        try {
            Json.Obj finance = metaObject("iml_finance_v1");
            Json.Obj relationships = finance.obj("relationships");
            Json.Obj players = relationships == null ? null : relationships.obj("players");
            if (players != null) for (String pid : players.keys()) {
                Json.Obj relation = players.obj(pid);
                if (relation != null && relation.get("card") != null) {
                    String card = String.valueOf(relation.get("card"));
                    if (cards.contains(card)) wanted.put(pid, new NameTarget(card, true));
                }
            }
        } catch (IOException ignored) {}

        java.util.Map<String,String> found = new java.util.HashMap<>();
        Json.Obj meta = save.obj("meta");
        if (meta == null) return found;
        for (String key : meta.keys()) {
            if (key.matches("my_league_history(_v[0-9]+)?") || key.startsWith("iml_news_leagues")) continue;
            Object raw = meta.get(key);
            if (!(raw instanceof String)) continue;
            String json = ((String) raw).trim();
            if (json.isEmpty() || (json.charAt(0) != '{' && json.charAt(0) != '[')) continue;
            try { walkNames(Json.parse(json), wanted, found); } catch (RuntimeException ignored) {}
        }
        return found;
    }

    private void walkNames(Object value, java.util.Map<String,NameTarget> wanted,
                           java.util.Map<String,String> found) {
        if (value instanceof Json.Arr) {
            Json.Arr array = (Json.Arr) value;
            for (int i = 0; i < array.size(); i++) walkNames(array.get(i), wanted, found);
        } else if (value instanceof Json.Obj) {
            Json.Obj object = (Json.Obj) value;
            Object rawName = object.get("name");
            if (rawName instanceof String) {
                for (String field : new String[]{"id","pid","card","who","player"}) {
                    Object rawId = object.get(field);
                    if (rawId == null || rawId == Json.NULL) continue;
                    NameTarget target = wanted.get(String.valueOf(rawId));
                    if (target == null || found.containsKey(target.card)) continue;
                    if (target.playerId && "id".equals(field) && !object.has("pos") && !object.has("born")) continue;
                    found.put(target.card, (String) rawName);
                }
            }
            for (String key : object.keys()) walkNames(object.get(key), wanted, found);
        }
    }

    public int playerCount() {
        Json.Arr rows = tableRows("gameplayers");
        return rows == null ? 0 : rows.size();
    }

    public String playerCardId(int index) throws IOException {
        Json.Arr rows = requireRows("gameplayers");
        if (index < 0 || index >= rows.size()) throw new IOException("Indeks pemain di luar batas.");
        Json.Arr row = asArray(rows.get(index));
        Object id = row.get(0);
        return id instanceof String ? (String) id : String.valueOf(id);
    }

    public Json.Obj player(int index) throws IOException {
        Json.Arr rows = requireRows("gameplayers");
        if (index < 0 || index >= rows.size()) throw new IOException("Indeks pemain di luar batas.");
        Json.Arr row = asArray(rows.get(index));
        if (!(row.get(2) instanceof String)) throw new IOException("Data pemain tidak berupa JSON teks.");
        Object parsed;
        try { parsed = Json.parse((String) row.get(2)); }
        catch (RuntimeException e) { throw new IOException("Data pemain rusak.", e); }
        if (!(parsed instanceof Json.Obj)) throw new IOException("Data pemain bukan objek.");
        return (Json.Obj) parsed;
    }

    /** Ubah hanya statistik langsung yang juga digunakan oleh editor lama. */
    public void setPlayerStat(int index, String field, double value) throws IOException {
        if (!("goal".equals(field) || "assist".equals(field) || "games".equals(field))) {
            throw new IOException("Field statistik tidak diizinkan: " + field);
        }
        if (!Double.isFinite(value) || value < 0 || value > 1000000000d || value != Math.rint(value)) {
            throw new IOException("Nilai statistik harus bilangan bulat dalam batas yang diizinkan.");
        }
        Json.Obj p = player(index);
        p.put(field, new Json.Num(numberText(value)));
        writePlayer(index, p);
    }

    public double financeBudget() throws IOException {
        Json.Obj f = metaObject("iml_finance_v1");
        return number(f.get("budget"), "budget");
    }

    public void setFinanceBudget(double value) throws IOException {
        setMetaNumber("iml_finance_v1", "budget", value);
    }

    private static final int[][] AGE_TESTED = {
            {15,16},{17,16},{18,17},{19,18},{20,19},{21,20},{23,21},{24,22},{25,22},
            {28,24},{29,25},{30,26},{32,27},{33,28},{35,30},{39,34},{40,35},{42,37},{45,40}
    };

    public int playerJerseyNumber(int index) throws IOException {
        Json.Arr rows = tableRows("squads");
        if (rows == null || rows.size() == 0) throw new IOException("Data skuad tidak ditemukan.");
        Json.Arr row = asArray(rows.get(0));
        if (row.size() < 2 || !(row.get(1) instanceof String)) throw new IOException("Data formasi skuad tidak valid.");
        Json.Obj squad = parseObject((String) row.get(1), "squad");
        Json.Obj data = squad.obj("squad_data");
        Json.Arr list = data == null ? null : data.arr("player_list");
        if (list == null) throw new IOException("Daftar pemain skuad tidak ditemukan.");
        String cardId = playerCardId(index);
        for (int i = 0; i < list.size(); i++) {
            Json.Obj entry = list.get(i) instanceof Json.Obj ? (Json.Obj) list.get(i) : null;
            Json.Obj ref = entry == null ? null : entry.obj("gameplayer_id");
            if (ref != null && cardId.equals(String.valueOf(ref.get("id")))) return (int) number(entry.get("uniform_number"), "uniform_number");
        }
        throw new IOException("Pemain tidak ada di skuad.");
    }

    /** Change shirt number and swap with another player if the requested number is occupied. */
    public java.util.List<DuplicatePlayerGroup> duplicatePlayerGroups() throws IOException {
        java.util.LinkedHashMap<String,java.util.ArrayList<Integer>> groups = new java.util.LinkedHashMap<>();
        for (int i = 0; i < playerCount(); i++) {
            String name = playerName(i);
            if (name == null || name.trim().isEmpty()) continue;
            String key = normalizePlayerName(name);
            if (key.isEmpty()) continue;
            groups.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(i);
        }
        java.util.ArrayList<DuplicatePlayerGroup> out = new java.util.ArrayList<>();
        for (java.util.ArrayList<Integer> indexes : groups.values()) {
            if (indexes.size() < 2) continue;
            indexes.sort((a,b) -> {
                double scoreB = overallScore(b), scoreA = overallScore(a);
                int compare = Double.compare(scoreB, scoreA);
                return compare != 0 ? compare : Integer.compare(a, b);
            });
            int keep = indexes.get(0);
            out.add(new DuplicatePlayerGroup(playerName(keep), keep,
                    new java.util.ArrayList<>(indexes.subList(1, indexes.size()))));
        }
        return out;
    }

    public int dedupePlayers() throws IOException {
        java.util.List<DuplicatePlayerGroup> groups = duplicatePlayerGroups();
        java.util.ArrayList<Integer> remove = new java.util.ArrayList<>();
        for (DuplicatePlayerGroup group : groups) remove.addAll(group.removeIndexes);
        remove.sort(java.util.Collections.reverseOrder());
        if (remove.isEmpty()) return 0;
        Json.Obj working;
        try { working = (Json.Obj) Json.parse(Json.stringify(save)); }
        catch (RuntimeException e) { throw new IOException("Save tidak dapat disalin untuk menghapus kartu ganda.", e); }
        SaveWorkspace transaction = new SaveWorkspace(working);
        for (int index : remove) transaction.removePlayerInternal(index, false);
        this.save = working;
        this.displayNameCache = null;
        this.dirty = true;
        return remove.size();
    }

    private double overallScore(int index) {
        try {
            Object raw = player(index).get("_overall");
            return numericValue(raw, 0);
        } catch (Exception ignored) { return 0; }
    }

    private static String normalizePlayerName(String value) {
        String lower = value.toLowerCase(java.util.Locale.ROOT);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) out.append(c);
        }
        return out.toString();
    }

    public static final class DuplicatePlayerGroup {
        public final String name;
        public final int keepIndex;
        public final java.util.List<Integer> removeIndexes;
        DuplicatePlayerGroup(String name, int keepIndex, java.util.List<Integer> removeIndexes) {
            this.name=name; this.keepIndex=keepIndex;
            this.removeIndexes=java.util.Collections.unmodifiableList(removeIndexes);
        }
    }

    public java.util.List<SquadMember> squadMembers() throws IOException {
        java.util.ArrayList<SquadMember> out = new java.util.ArrayList<>();
        Json.Arr rows = tableRows("squads");
        if (rows == null || rows.size() == 0) return out;
        Json.Arr row = asArray(rows.get(0));
        if (row.size() < 2 || !(row.get(1) instanceof String)) return out;
        Json.Obj squad = parseObject((String) row.get(1), "squad");
        Json.Obj data = squad.obj("squad_data");
        Json.Arr list = data == null ? null : data.arr("player_list");
        Json.Obj gameplan = data == null ? null : data.obj("squad_gameplan");
        Json.Obj settings = gameplan == null ? null : gameplan.obj("match_plan_settings");
        Json.Arr order = settings == null ? null : settings.arr("order");
        if (list == null) return out;
        for (int i = 0; i < list.size(); i++) {
            Json.Obj entry = list.get(i) instanceof Json.Obj ? (Json.Obj) list.get(i) : null;
            Json.Obj ref = entry == null ? null : entry.obj("gameplayer_id");
            if (ref == null || ref.get("id") == null) continue;
            String cardId = String.valueOf(ref.get("id"));
            int number = (int) numericValue(entry.get("uniform_number"), 0);
            int slot = order != null && i < order.size() ? (int) numericValue(order.get(i), 255) : 255;
            String serial = ref.get("serial") == null ? "" : String.valueOf(ref.get("serial"));
            out.add(new SquadMember(cardId, serial, number, slot));
        }
        return out;
    }

    public void addPlayerToSquad(int playerIndex) throws IOException {
        String cardId = playerCardId(playerIndex);
        for (SquadMember member : squadMembers()) if (cardId.equals(member.cardId))
            throw new IOException("Pemain sudah ada di skuad.");
        Json.Arr rows = tableRows("squads");
        if (rows == null || rows.size() == 0) throw new IOException("Data skuad tidak ditemukan.");
        Json.Arr row = asArray(rows.get(0));
        if (row.size() < 2 || !(row.get(1) instanceof String)) throw new IOException("Data skuad tidak valid.");
        Json.Obj squad = parseObject((String) row.get(1), "squad");
        Json.Obj data = squad.obj("squad_data");
        if (data == null) throw new IOException("Struktur squad_data tidak ditemukan.");
        Json.Arr list = data.arr("player_list");
        if (list == null) { list = new Json.Arr(); data.put("player_list", list); }
        java.util.Set<Integer> usedNumbers = new java.util.HashSet<>();
        for (int i = 0; i < list.size(); i++) {
            Json.Obj entry = list.get(i) instanceof Json.Obj ? (Json.Obj) list.get(i) : null;
            if (entry != null) usedNumbers.add((int) numericValue(entry.get("uniform_number"), 0));
        }
        int number = 1;
        while (number <= 99 && usedNumbers.contains(number)) number++;
        if (number > 99) throw new IOException("Semua nomor punggung 1–99 sudah dipakai.");
        Json.Arr playerRows = requireRows("gameplayers");
        Json.Arr sourceRow = asArray(playerRows.get(playerIndex));
        Json.Obj ref = new Json.Obj();
        ref.put("id", cardId);
        if (sourceRow.size() > 1 && sourceRow.get(1) != null) ref.put("serial", sourceRow.get(1));
        Json.Obj entry = new Json.Obj();
        entry.put("gameplayer_id", ref);
        entry.put("uniform_number", new Json.Num(String.valueOf(number)));
        list.add(entry);
        row.set(1, Json.stringify(squad));
        dirty = true;
    }

    /** Atur slot pemain: 0-10 starter, 11-22 cadangan, 255 reserve. Slot yang terisi ditukar aman. */
    public void setSquadSlot(int playerIndex, int slot) throws IOException {
        if (!((slot >= 0 && slot < 23) || slot == 255)) throw new IOException("Slot skuad tidak valid.");
        String cardId = playerCardId(playerIndex);
        Json.Arr rows = tableRows("squads");
        if (rows == null || rows.size() == 0) throw new IOException("Data skuad tidak ditemukan.");
        Json.Arr row = asArray(rows.get(0));
        if (row.size() < 2 || !(row.get(1) instanceof String)) throw new IOException("Data skuad tidak valid.");
        Json.Obj squad = parseObject((String) row.get(1), "squad");
        Json.Obj data = squad.obj("squad_data");
        Json.Arr list = data == null ? null : data.arr("player_list");
        Json.Obj gameplan = data == null ? null : data.obj("squad_gameplan");
        Json.Obj settings = gameplan == null ? null : gameplan.obj("match_plan_settings");
        Json.Arr order = settings == null ? null : settings.arr("order");
        if (list == null || order == null) throw new IOException("Data urutan skuad tidak ditemukan.");
        while (order.size() < list.size()) order.add(new Json.Num("255"));
        int selected = -1;
        for (int i = 0; i < list.size(); i++) {
            Json.Obj entry = list.get(i) instanceof Json.Obj ? (Json.Obj) list.get(i) : null;
            Json.Obj ref = entry == null ? null : entry.obj("gameplayer_id");
            if (ref != null && cardId.equals(String.valueOf(ref.get("id")))) { selected = i; break; }
        }
        if (selected < 0) throw new IOException("Pemain tidak ada di daftar skuad.");
        int old = (int) numericValue(order.get(selected), 255);
        if (old == slot) return;
        if (slot != 255) {
            for (int i = 0; i < list.size(); i++) {
                if (i != selected && (int) numericValue(order.get(i), 255) == slot) {
                    order.set(i, new Json.Num(String.valueOf(old)));
                    break;
                }
            }
        }
        order.set(selected, new Json.Num(String.valueOf(slot)));
        row.set(1, Json.stringify(squad));
        dirty = true;
    }

    public static final class FormationSlot {
        public final int slot;
        public final String role;
        public final double x, y;
        FormationSlot(int slot, String role, double x, double y) {
            this.slot=slot; this.role=role; this.x=x; this.y=y;
        }
    }

    /** Membaca koordinat 11 posisi formasi ofensif tanpa mengubah struktur asli. */
    public java.util.List<FormationSlot> formationSlots() throws IOException {
        java.util.ArrayList<FormationSlot> out = new java.util.ArrayList<>();
        Json.Arr rows = tableRows("squads");
        if (rows == null || rows.size() == 0) return out;
        Json.Arr row = asArray(rows.get(0));
        if (row.size() < 2 || !(row.get(1) instanceof String)) return out;
        Json.Obj squad = parseObject((String) row.get(1), "squad");
        Json.Obj data = squad.obj("squad_data");
        Json.Obj gameplan = data == null ? null : data.obj("squad_gameplan");
        Json.Arr formations = gameplan == null ? null : gameplan.arr("formation");
        Json.Obj formation = formations == null || formations.size() == 0 || !(formations.get(0) instanceof Json.Obj) ? null : (Json.Obj) formations.get(0);
        Json.Arr positions = formation == null ? null : formation.arr("formation_offensive");
        if (positions == null) return out;
        for (int i = 0; i < Math.min(11, positions.size()); i++) {
            Json.Obj pos = positions.get(i) instanceof Json.Obj ? (Json.Obj) positions.get(i) : null;
            if (pos == null) continue;
            out.add(new FormationSlot(i, String.valueOf(pos.get("role") == null ? "?" : pos.get("role")),
                    numericValue(pos.get("position_x"), 3), numericValue(pos.get("position_y"), 52)));
        }
        return out;
    }

    /** Ubah peran posisi formasi menggunakan kode posisi yang dikenal game. */
    public void setFormationRole(int slot, String role) throws IOException {
        final java.util.Set<String> allowed = new java.util.HashSet<>(java.util.Arrays.asList(
                "GK", "CB", "LB", "RB", "DMF", "CMF", "LMF", "RMF", "AMF", "LWF", "RWF", "SS", "CF"));
        if (slot < 0 || slot > 10) throw new IOException("Nomor posisi formasi tidak valid.");
        String normalized = role == null ? "" : role.trim().toUpperCase(java.util.Locale.ROOT);
        if (!allowed.contains(normalized)) throw new IOException("Peran posisi tidak dikenal.");
        Json.Arr rows = tableRows("squads");
        if (rows == null || rows.size() == 0) throw new IOException("Data skuad tidak ditemukan.");
        Json.Arr row = asArray(rows.get(0));
        if (row.size() < 2 || !(row.get(1) instanceof String)) throw new IOException("Data skuad tidak valid.");
        Json.Obj squad = parseObject((String) row.get(1), "squad");
        Json.Obj data = squad.obj("squad_data");
        Json.Obj gameplan = data == null ? null : data.obj("squad_gameplan");
        Json.Arr formations = gameplan == null ? null : gameplan.arr("formation");
        Json.Obj formation = formations == null || formations.size() == 0 || !(formations.get(0) instanceof Json.Obj) ? null : (Json.Obj) formations.get(0);
        Json.Arr positions = formation == null ? null : formation.arr("formation_offensive");
        if (positions == null || slot >= positions.size()) throw new IOException("Data formasi ofensif tidak lengkap.");
        Json.Obj pos = positions.get(slot) instanceof Json.Obj ? (Json.Obj) positions.get(slot) : null;
        if (pos == null) throw new IOException("Data posisi formasi tidak valid.");
        if (normalized.equals(String.valueOf(pos.get("role")))) return;
        pos.put("role", normalized);
        row.set(1, Json.stringify(squad));
        dirty = true;
    }

    /** Ubah koordinat posisi formasi; field lain tetap dipertahankan. */
    public void setFormationPosition(int slot, double x, double y) throws IOException {
        if (slot < 0 || slot > 10) throw new IOException("Nomor posisi formasi tidak valid.");
        if (Double.isNaN(x) || Double.isInfinite(x) || x < 0 || x > 6
                || Double.isNaN(y) || Double.isInfinite(y) || y < 0 || y > 100)
            throw new IOException("Koordinat formasi di luar batas (X 0–6, Y 0–100).");
        Json.Arr rows = tableRows("squads");
        if (rows == null || rows.size() == 0) throw new IOException("Data skuad tidak ditemukan.");
        Json.Arr row = asArray(rows.get(0));
        if (row.size() < 2 || !(row.get(1) instanceof String)) throw new IOException("Data skuad tidak valid.");
        Json.Obj squad = parseObject((String) row.get(1), "squad");
        Json.Obj data = squad.obj("squad_data");
        Json.Obj gameplan = data == null ? null : data.obj("squad_gameplan");
        Json.Arr formations = gameplan == null ? null : gameplan.arr("formation");
        Json.Obj formation = formations == null || formations.size() == 0 || !(formations.get(0) instanceof Json.Obj) ? null : (Json.Obj) formations.get(0);
        Json.Arr positions = formation == null ? null : formation.arr("formation_offensive");
        if (positions == null || slot >= positions.size()) throw new IOException("Data formasi ofensif tidak lengkap.");
        Json.Obj pos = positions.get(slot) instanceof Json.Obj ? (Json.Obj) positions.get(slot) : null;
        if (pos == null) throw new IOException("Data posisi formasi tidak valid.");
        pos.put("position_x", new Json.Num(java.math.BigDecimal.valueOf(x).stripTrailingZeros().toPlainString()));
        pos.put("position_y", new Json.Num(java.math.BigDecimal.valueOf(y).stripTrailingZeros().toPlainString()));
        row.set(1, Json.stringify(squad));
        dirty = true;
    }

    public void removePlayerFromSquad(int playerIndex) throws IOException {
        String cardId = playerCardId(playerIndex);
        boolean exists = false;
        for (SquadMember member : squadMembers()) if (cardId.equals(member.cardId)) { exists = true; break; }
        if (!exists) throw new IOException("Pemain tidak ada di skuad.");
        purgeCardFromSquad(cardId);
    }

    public static final class SquadMember {
        public final String cardId, serial;
        public final int uniformNumber, slot;
        SquadMember(String cardId, String serial, int uniformNumber, int slot) {
            this.cardId=cardId; this.serial=serial; this.uniformNumber=uniformNumber; this.slot=slot;
        }
    }

    public void setPlayerJerseyNumber(int index, int number) throws IOException {
        if (number < 1 || number > 99) throw new IOException("Nomor punggung harus 1–99.");
        Json.Arr rows = tableRows("squads");
        if (rows == null || rows.size() == 0) throw new IOException("Data skuad tidak ditemukan.");
        Json.Arr row = asArray(rows.get(0));
        if (row.size() < 2 || !(row.get(1) instanceof String)) throw new IOException("Data formasi skuad tidak valid.");
        Json.Obj squad = parseObject((String) row.get(1), "squad");
        Json.Obj data = squad.obj("squad_data");
        Json.Arr list = data == null ? null : data.arr("player_list");
        if (list == null) throw new IOException("Daftar pemain skuad tidak ditemukan.");
        String cardId = playerCardId(index);
        Json.Obj selected = null, occupied = null;
        for (int i = 0; i < list.size(); i++) {
            Json.Obj entry = list.get(i) instanceof Json.Obj ? (Json.Obj) list.get(i) : null;
            if (entry == null) continue;
            Json.Obj ref = entry.obj("gameplayer_id");
            if (ref != null && cardId.equals(String.valueOf(ref.get("id")))) selected = entry;
            else if (number == (int) number(entry.get("uniform_number"), "uniform_number")) occupied = entry;
        }
        if (selected == null) throw new IOException("Pemain tidak ada di skuad.");
        int old = (int) number(selected.get("uniform_number"), "uniform_number");
        if (old == number) return;
        selected.put("uniform_number", new Json.Num(String.valueOf(number)));
        if (occupied != null) occupied.put("uniform_number", new Json.Num(String.valueOf(old)));
        row.set(1, Json.stringify(squad));
        dirty = true;
    }

    private Json.Obj parseObject(String raw, String label) throws IOException {
        try {
            Object parsed = Json.parse(raw);
            if (parsed instanceof Json.Obj) return (Json.Obj) parsed;
        } catch (RuntimeException e) {
            throw new IOException("Data " + label + " rusak.", e);
        }
        throw new IOException("Data " + label + " bukan objek.");
    }

    public int playerNationId(int index) throws IOException {
        Json.Obj p = player(index);
        Object raw = p.get("_nation_id");
        if (raw instanceof Json.Num || raw instanceof Number) return (int) number(raw, "_nation_id");
        CardCatalog.Card card = CardCatalog.get(playerCardId(index));
        if (card != null) return card.nationalityId;
        throw new IOException("ID kewarganegaraan pemain tidak ditemukan.");
    }

    public void setPlayerNationId(int index, int nationId) throws IOException {
        NationalityCatalog.Country country = NationalityCatalog.get(nationId);
        if (country == null) throw new IOException("ID kewarganegaraan tidak dikenal.");
        Json.Obj p = player(index);
        p.put("_nation_id", new Json.Num(String.valueOf(nationId)));
        writePlayer(index, p);
        if (!country.code.isEmpty()) syncWorldNationality(index, country.code);
    }

    private void syncWorldNationality(int index, String code) throws IOException {
        String cardId = playerCardId(index);
        java.util.Map<String,String> pidToCard = new java.util.HashMap<>();
        try {
            Json.Obj finance = metaObject("iml_finance_v1");
            Json.Obj relationships = finance.obj("relationships");
            Json.Obj players = relationships == null ? null : relationships.obj("players");
            if (players != null) for (String pid : players.keys()) {
                Json.Obj relationship = players.obj(pid);
                if (relationship != null && relationship.get("card") != null) {
                    String linkedCard = String.valueOf(relationship.get("card"));
                    if (linkedCard.equals(cardId)) pidToCard.put(pid, linkedCard);
                }
            }
        } catch (IOException ignored) {}

        Json.Obj meta = save.obj("meta");
        if (meta == null) return;
        for (String key : meta.keys()) {
            if (!key.matches("iml_world(_v1|_lg_[0-9]+)")) continue;
            Json.Obj world;
            try { world = metaObject(key); } catch (IOException ignored) { continue; }
            Json.Obj players = world.obj("players");
            if (players == null) continue;
            for (String pid : players.keys()) {
                Json.Obj record = players.obj(pid);
                if (record == null) continue;
                Object card = record.get("card");
                boolean direct = card != null && String.valueOf(card).equals(cardId);
                boolean linked = pidToCard.containsKey(pid);
                if (direct || linked) {
                    if (record.get("nat") instanceof String) {
                        record.put("nat", code);
                        putMetaObject(key, world);
                    }
                    return;
                }
            }
        }
    }

    private static final int[] ATTACK_STYLE_IDS = {0,1,2,3,4,5,6,7,8,10,11,12,13,14,15,18,19,20,21,34};
    private static final int[] DEFENCE_STYLE_IDS = {0,9,16,17,23,24,25,26,27,28,29,30,31,32,33};

    public int playerPlayStyle(int index, int slot) throws IOException {
        if (slot < 0 || slot > 1) throw new IOException("Slot gaya bermain tidak valid.");
        Json.Arr styles = player(index).arr("play_style");
        if (styles == null || styles.size() <= slot) return 0;
        return (int) number(styles.get(slot), "play_style");
    }

    public void setPlayerPlayStyle(int index, int slot, int styleId) throws IOException {
        if (slot < 0 || slot > 1) throw new IOException("Slot gaya bermain tidak valid.");
        int[] allowed = slot == 0 ? ATTACK_STYLE_IDS : DEFENCE_STYLE_IDS;
        boolean valid = false;
        for (int value : allowed) if (value == styleId) { valid = true; break; }
        if (!valid) throw new IOException("ID gaya bermain tidak dikenal.");
        Json.Obj player = player(index);
        Json.Arr styles = player.arr("play_style");
        if (styles == null) {
            styles = new Json.Arr(); styles.add(new Json.Num("0")); styles.add(new Json.Num("0"));
            player.put("play_style", styles);
        }
        while (styles.size() <= slot) styles.add(new Json.Num("0"));
        styles.set(slot, new Json.Num(String.valueOf(styleId)));
        Json.Arr parameters = player.arr("parameters");
        if (parameters != null) {
            while (parameters.size() <= 62) parameters.add(new Json.Num("0"));
            parameters.set(61 + slot, new Json.Num(String.valueOf(styleId)));
        }
        Json.Arr baseParameters = player.arr("_careerplan_base_parameters");
        if (baseParameters != null) {
            while (baseParameters.size() <= 62) baseParameters.add(new Json.Num("0"));
            baseParameters.set(61 + slot, new Json.Num(String.valueOf(styleId)));
        }
        writePlayer(index, player);
    }

    public int playerAge(int index) throws IOException {
        Json.Obj p = player(index);
        Json.Arr parameters = p.arr("parameters");
        if (parameters == null || parameters.size() <= 46) throw new IOException("Parameter umur pemain tidak ditemukan.");
        int base = baseAgeFrom46((int) number(parameters.get(46), "age"));
        int extra = p.has("_iml_years") ? (int) number(p.get("_iml_years"), "_iml_years") : 0;
        return base + Math.max(0, extra);
    }

    public void setPlayerAge(int index, int age) throws IOException {
        age = Math.max(16, age);
        Json.Obj p = player(index);
        Json.Arr parameters = p.arr("parameters");
        if (parameters == null || parameters.size() <= 46) throw new IOException("Parameter umur pemain tidak ditemukan.");
        int encoded = p46For(age);
        parameters.set(46, new Json.Num(String.valueOf(encoded)));
        Json.Arr base = p.arr("_careerplan_base_parameters");
        if (base != null && base.size() > 46) base.set(46, new Json.Num(String.valueOf(encoded)));
        p.put("_iml_years", new Json.Num(String.valueOf(Math.max(0, age - baseAgeFrom46(encoded)))));
        writePlayer(index, p);
    }

    public boolean hasPlayerContract(int index) throws IOException {
        Json.Obj contract = player(index).obj("_iml_contract");
        return contract != null && contract.has("wage") && contract.has("until");
    }

    public double playerWage(int index) throws IOException {
        Json.Obj contract = player(index).obj("_iml_contract");
        if (contract == null || !contract.has("wage")) throw new IOException("Gaji pemain tidak ditemukan.");
        return number(contract.get("wage"), "wage");
    }

    public int playerContractUntil(int index) throws IOException {
        Json.Obj contract = player(index).obj("_iml_contract");
        if (contract == null || !contract.has("until")) throw new IOException("Tanggal kontrak tidak ditemukan.");
        return (int) number(contract.get("until"), "until");
    }

    public void setPlayerWage(int index, double wage) throws IOException {
        if (!Double.isFinite(wage) || wage < 0 || wage > 1.0e12) throw new IOException("Nilai gaji di luar batas.");
        Json.Obj p = player(index);
        Json.Obj contract = p.obj("_iml_contract");
        if (contract == null) throw new IOException("Data kontrak pemain tidak ditemukan.");
        contract.put("wage", new Json.Num(numberText(wage)));
        writePlayer(index, p);
    }

    public void setPlayerContractUntil(int index, int until) throws IOException {
        if (until < 0 || until > 9999) throw new IOException("Nilai akhir kontrak di luar batas.");
        Json.Obj p = player(index);
        Json.Obj contract = p.obj("_iml_contract");
        if (contract == null) throw new IOException("Data kontrak pemain tidak ditemukan.");
        contract.put("until", new Json.Num(String.valueOf(until)));
        writePlayer(index, p);
    }

    private int baseAgeFrom46(int value) {
        for (int[] pair : AGE_TESTED) if (pair[0] == value) return pair[1];
        if (value > 45) return 24;
        if (value >= 32) return value - 5;
        if (value > 28) return value - 4;
        if (value > 24) return value - 3;
        return Math.max(16, value - (int) Math.floor((value - 10) / 6.0));
    }

    private int p46For(int age) {
        if (age <= 16) return 15;
        for (int[] pair : AGE_TESTED) if (pair[1] == age) return pair[0];
        for (int value = 16; value <= 45; value++) if (baseAgeFrom46(value) >= age) return value;
        return 45;
    }

    public ArchiveReport archiveReport() {
        java.util.ArrayList<ArchiveTarget> targets = new java.util.ArrayList<>();
        Json.Obj meta = save.obj("meta");
        if (meta == null) return new ArchiveReport(targets);
        addMetaArrayTarget(targets, meta, "iml_news_leagues_v1", "history", "Riwayat berita liga");
        for (String key : meta.keys()) {
            if (!key.matches("my_league_history(?:_v[0-9]+)?")) continue;
            try {
                Object value = Json.parse(String.valueOf(meta.get(key)));
                if (value instanceof Json.Arr) addTarget(targets, key, "", "history", "Riwayat liga/karier", (Json.Arr) value);
                else if (value instanceof Json.Obj) {
                    Json.Obj object = (Json.Obj) value;
                    for (String prop : new String[]{"history", "logs", "entries"})
                        addArrayTarget(targets, object, key, prop, "Riwayat liga/karier");
                }
            } catch (RuntimeException ignored) {}
        }
        for (String key : meta.keys()) {
            if (!key.matches("my_league_history_[0-9]+")) continue;
            try {
                Json.Obj history = parseMetaObject(meta, key);
                Json.Obj played = history == null ? null : history.obj("played");
                int count = 0;
                if (played != null) for (String round : played.keys()) {
                    Json.Obj event = played.obj(round);
                    Json.Obj userMatch = event == null ? null : event.obj("user_match");
                    Json.Obj sim = userMatch == null ? null : userMatch.obj("sim");
                    if (sim != null && sim.has("process")) count++;
                }
                if (count > 0) targets.add(new ArchiveTarget(key, "", "process",
                        "Detail simulasi laga musim " + (history.get("season") == null ? "lama" : String.valueOf(history.get("season"))), count));
            } catch (RuntimeException ignored) {}
        }
        Json.Arr ratings = tableRows("iml_player_ratings");
        int season = currentSeason();
        if (ratings != null && season > 3) {
            int count = 0;
            for (int i = 0; i < ratings.size(); i++) {
                Json.Arr row = asArrayQuiet(ratings.get(i));
                if (row != null && row.size() > 1 && numericValue(row.get(1), Integer.MAX_VALUE) < season - 2) count++;
            }
            if (count > 0) targets.add(new ArchiveTarget("iml_player_ratings", "", "ratings",
                    "Rating per laga musim 1–" + (season - 3), count));
        }
        return new ArchiveReport(targets);
    }

    public int cleanArchive() throws IOException {
        ArchiveReport report = archiveReport();
        if (report.count == 0) return 0;
        Json.Obj working;
        try { working = (Json.Obj) Json.parse(Json.stringify(save)); }
        catch (RuntimeException e) { throw new IOException("Save tidak dapat disalin untuk pembersihan.", e); }
        SaveWorkspace transaction = new SaveWorkspace(working);
        transaction.cleanArchiveInternal(report);
        this.save = working;
        this.displayNameCache = null;
        this.dirty = true;
        return report.count;
    }

    private void cleanArchiveInternal(ArchiveReport report) throws IOException {
        Json.Obj meta = save.obj("meta");
        for (ArchiveTarget target : report.targets) {
            if ("ratings".equals(target.kind)) {
                Json.Arr rows = tableRows("iml_player_ratings");
                if (rows == null) continue;
                int cutoff = currentSeason() - 2;
                rows.a.removeIf(value -> {
                    Json.Arr row = asArrayQuiet(value);
                    return row != null && row.size() > 1 && numericValue(row.get(1), Integer.MAX_VALUE) < cutoff;
                });
            } else if ("process".equals(target.kind)) {
                Json.Obj history = parseMetaObject(meta, target.key);
                Json.Obj played = history == null ? null : history.obj("played");
                if (played == null) continue;
                for (String round : played.keys()) {
                    Json.Obj event = played.obj(round);
                    Json.Obj userMatch = event == null ? null : event.obj("user_match");
                    Json.Obj sim = userMatch == null ? null : userMatch.obj("sim");
                    if (sim != null) sim.remove("process");
                }
                meta.put(target.key, Json.stringify(history));
            } else {
                Object raw = meta.get(target.key);
                Object parsed;
                try { parsed = Json.parse(String.valueOf(raw)); }
                catch (RuntimeException e) { continue; }
                if (target.path.isEmpty()) meta.put(target.key, "[]");
                else if (parsed instanceof Json.Obj) {
                    ((Json.Obj) parsed).put(target.path, new Json.Arr());
                    meta.put(target.key, Json.stringify(parsed));
                }
            }
        }
        dirty = true;
    }

    private void addMetaArrayTarget(java.util.List<ArchiveTarget> out, Json.Obj meta, String key, String path, String label) {
        Object raw = meta.get(key);
        if (!(raw instanceof String)) return;
        try {
            Object parsed = Json.parse((String) raw);
            if (parsed instanceof Json.Obj) addArrayTarget(out, (Json.Obj) parsed, key, path, label);
        } catch (RuntimeException ignored) {}
    }

    private void addArrayTarget(java.util.List<ArchiveTarget> out, Json.Obj object, String key, String path, String label) {
        Json.Arr array = object.arr(path);
        if (array != null) addTarget(out, key, path, "array", label, array);
    }

    private void addTarget(java.util.List<ArchiveTarget> out, String key, String path, String kind, String label, Json.Arr array) {
        if (array != null && array.size() > 0) out.add(new ArchiveTarget(key, path, kind, label, array.size()));
    }

    private Json.Obj parseMetaObject(Json.Obj meta, String key) {
        Object raw = meta == null ? null : meta.get(key);
        if (!(raw instanceof String)) return null;
        try { Object parsed = Json.parse((String) raw); return parsed instanceof Json.Obj ? (Json.Obj) parsed : null; }
        catch (RuntimeException ignored) { return null; }
    }

    private int currentSeason() {
        Json.Obj summary = save.obj("summary");
        return (int) numericValue(summary == null ? null : summary.get("season"), 0);
    }

    private static double numericValue(Object value, double fallback) {
        try {
            if (value instanceof Json.Num) return ((Json.Num) value).d();
            if (value instanceof Number) return ((Number) value).doubleValue();
            if (value instanceof String) return Double.parseDouble((String) value);
        } catch (RuntimeException ignored) {}
        return fallback;
    }

    private static Json.Arr asArrayQuiet(Object value) { return value instanceof Json.Arr ? (Json.Arr) value : null; }

    public static final class ArchiveTarget {
        public final String key, path, kind, label;
        public final int count;
        ArchiveTarget(String key, String path, String kind, String label, int count) {
            this.key=key; this.path=path; this.kind=kind; this.label=label; this.count=count;
        }
    }

    public static final class ArchiveReport {
        public final java.util.List<ArchiveTarget> targets;
        public final int count;
        ArchiveReport(java.util.List<ArchiveTarget> targets) {
            this.targets=java.util.Collections.unmodifiableList(new java.util.ArrayList<>(targets));
            int total=0; for (ArchiveTarget target : targets) total += target.count;
            this.count=total;
        }
    }

    public CompactResult compactSave(String preset) throws IOException {
        CompactOptions options = CompactOptions.forPreset(preset);
        Json.Obj working;
        try { working = (Json.Obj) Json.parse(Json.stringify(save)); }
        catch (RuntimeException e) { throw new IOException("Save tidak dapat disalin untuk kompresi.", e); }
        SaveWorkspace transaction = new SaveWorkspace(working);
        CompactResult result = transaction.compactInternal(options);
        if (result.total > 0) {
            this.save = working;
            this.displayNameCache = null;
            this.dirty = true;
        }
        return result;
    }

    private CompactResult compactInternal(CompactOptions options) throws IOException {
        Json.Obj meta = save.obj("meta");
        int historiesRemoved = 0, ratingsRemoved = 0, telemetryRemoved = 0, newsRemoved = 0, worldsRemoved = 0;
        java.util.ArrayList<String> historyKeys = new java.util.ArrayList<>();
        for (String key : meta.keys()) if (key.matches("my_league_history_[0-9]+")) historyKeys.add(key);
        historyKeys.sort((a,b) -> Long.compare(historyNumber(a), historyNumber(b)));
        if (!"keep".equals(options.history)) {
            int keep = "last2".equals(options.history) ? 2 : 0;
            int removeCount = Math.max(0, historyKeys.size() - keep);
            for (int i = 0; i < removeCount; i++) if (meta.remove(historyKeys.get(i)) != null) historiesRemoved++;
        }

        Json.Arr ratings = tableRows("iml_player_ratings");
        if (ratings != null && (options.ratingSeasons > 0 || options.onlyOwnRatings)) {
            Json.Obj summary = save.obj("summary");
            String ownKey = String.valueOf(summary == null ? "" : summary.get("comp")) + ":"
                    + String.valueOf(summary == null ? "" : summary.get("team"));
            java.util.LinkedHashMap<String,java.util.TreeSet<Integer>> seasons = new java.util.LinkedHashMap<>();
            for (int i = 0; i < ratings.size(); i++) {
                Json.Arr row = asArrayQuiet(ratings.get(i));
                if (row == null || row.size() < 2) continue;
                String comp = String.valueOf(row.get(0));
                if (options.onlyOwnRatings && !ownKey.equals(comp)) continue;
                int season = (int) numericValue(row.get(1), Integer.MIN_VALUE);
                if (season == Integer.MIN_VALUE) continue;
                seasons.computeIfAbsent(comp, k -> new java.util.TreeSet<>()).add(season);
            }
            final java.util.Map<String,java.util.Set<Integer>> keep = new java.util.HashMap<>();
            for (java.util.Map.Entry<String,java.util.TreeSet<Integer>> entry : seasons.entrySet()) {
                java.util.ArrayList<Integer> sorted = new java.util.ArrayList<>(entry.getValue());
                int start = options.ratingSeasons <= 0 ? 0 : Math.max(0, sorted.size() - options.ratingSeasons);
                keep.put(entry.getKey(), new java.util.HashSet<>(sorted.subList(start, sorted.size())));
            }
            int before = ratings.size();
            ratings.a.removeIf(value -> {
                Json.Arr row = asArrayQuiet(value);
                if (row == null || row.size() < 2) return false;
                String comp = String.valueOf(row.get(0));
                if (options.onlyOwnRatings && !ownKey.equals(comp)) return true;
                if (options.ratingSeasons <= 0) return false;
                int season = (int) numericValue(row.get(1), Integer.MIN_VALUE);
                return !keep.getOrDefault(comp, java.util.Collections.emptySet()).contains(season);
            });
            ratingsRemoved = before - ratings.size();
        }

        if (options.clearTelemetry) {
            Json.Arr telemetry = tableRows("iml_match_telemetry");
            if (telemetry != null && telemetry.size() > 0) {
                telemetryRemoved = telemetry.size();
                telemetry.a.clear();
            }
        }
        if (options.removeNews && meta.remove("iml_news_leagues_v1") != null) newsRemoved = 1;

        if (options.removeUnusedWorlds) {
            java.util.Set<String> usedWorlds = new java.util.HashSet<>();
            Json.Arr gamePlayers = tableRows("gameplayers");
            if (gamePlayers != null) for (int i = 0; i < gamePlayers.size(); i++) {
                try {
                    Json.Arr row = asArray(gamePlayers.get(i));
                    String cardId = String.valueOf(row.get(0));
                    WorldRef ref = findWorldRef(cardId);
                    if (ref != null) usedWorlds.add(ref.key);
                } catch (Exception ignored) {}
            }
            Json.Obj summary = save.obj("summary");
            String currentTeam = String.valueOf(summary == null ? "" : summary.get("team"));
            for (String key : new java.util.ArrayList<>(meta.keys())) {
                if (!key.matches("iml_world_lg_[0-9]+") || usedWorlds.contains(key)) continue;
                try {
                    Json.Obj world = metaObject(key);
                    Json.Obj clubs = world.obj("clubs");
                    if (clubs != null && clubs.has(currentTeam)) continue;
                    if (meta.remove(key) != null) worldsRemoved++;
                } catch (IOException ignored) {}
            }
        }
        return new CompactResult(historiesRemoved, ratingsRemoved, telemetryRemoved, newsRemoved, worldsRemoved);
    }

    private static long historyNumber(String key) {
        try { return Long.parseLong(key.substring("my_league_history_".length())); }
        catch (RuntimeException e) { return Long.MAX_VALUE; }
    }

    private static final class CompactOptions {
        final String history;
        final int ratingSeasons;
        final boolean onlyOwnRatings, clearTelemetry, removeNews, removeUnusedWorlds;
        CompactOptions(String history, int ratingSeasons, boolean onlyOwnRatings,
                       boolean clearTelemetry, boolean removeNews, boolean removeUnusedWorlds) {
            this.history=history; this.ratingSeasons=ratingSeasons; this.onlyOwnRatings=onlyOwnRatings;
            this.clearTelemetry=clearTelemetry; this.removeNews=removeNews; this.removeUnusedWorlds=removeUnusedWorlds;
        }
        static CompactOptions forPreset(String preset) throws IOException {
            if ("ringan".equals(preset)) return new CompactOptions("keep", 4, false, false, false, false);
            if ("mini".equals(preset)) return new CompactOptions("last2", 1, false, false, false, false);
            if ("micro".equals(preset)) return new CompactOptions("last2", 1, true, true, true, true);
            if ("maks".equals(preset)) return new CompactOptions("all", 1, true, true, true, true);
            throw new IOException("Preset kompresi tidak dikenal.");
        }
    }

    public static final class CompactResult {
        public final int historiesRemoved, ratingsRemoved, telemetryRemoved, newsRemoved, worldsRemoved;
        public final int total;
        CompactResult(int histories, int ratings, int telemetry, int news, int worlds) {
            historiesRemoved=histories; ratingsRemoved=ratings; telemetryRemoved=telemetry;
            newsRemoved=news; worldsRemoved=worlds;
            total=histories+ratings+telemetry+news+worlds;
        }
    }

    public java.util.List<HistorySummary> historySummaries() {
        java.util.ArrayList<HistorySummary> out = new java.util.ArrayList<>();
        Json.Obj meta = save.obj("meta");
        if (meta == null) return out;
        Object honorsRaw = meta.get("iml_honors_v1");
        if (honorsRaw instanceof String) {
            try {
                Object parsed = Json.parse((String) honorsRaw);
                if (parsed instanceof Json.Arr && ((Json.Arr) parsed).size() > 0)
                    out.add(new HistorySummary("iml_honors_v1", "Trofi & penghargaan", ((Json.Arr) parsed).size()));
            } catch (RuntimeException ignored) {}
        }
        for (String key : meta.keys()) {
            Object raw = meta.get(key);
            if (!(raw instanceof String)) continue;
            try {
                if ("iml_news_leagues_v1".equals(key)) {
                    Object parsed = Json.parse((String) raw);
                    Json.Obj news = parsed instanceof Json.Obj ? (Json.Obj) parsed : null;
                    Json.Arr history = news == null ? null : news.arr("history");
                    if (history != null && history.size() > 0) out.add(new HistorySummary(key, "Riwayat berita liga", history.size()));
                } else if (key.matches("my_league_history(_v[0-9]+)?")) {
                    Object parsed = Json.parse((String) raw);
                    if (parsed instanceof Json.Arr && ((Json.Arr) parsed).size() > 0) {
                        out.add(new HistorySummary(key, "Riwayat liga/karier", ((Json.Arr) parsed).size()));
                    }
                }
            } catch (RuntimeException ignored) {}
        }
        return out;
    }

    public static final class HistorySummary {
        public final String key, label;
        public final int entries;
        HistorySummary(String key, String label, int entries) { this.key=key; this.label=label; this.entries=entries; }
    }

    /** Season-level trophy rows supported by the legacy honors structure. */
    public java.util.List<HonorSeason> honorSeasons() throws IOException {
        java.util.ArrayList<HonorSeason> out = new java.util.ArrayList<>();
        Json.Obj meta = save.obj("meta");
        Object raw = meta == null ? null : meta.get("iml_honors_v1");
        if (!(raw instanceof String)) return out;
        Object parsed;
        try { parsed = Json.parse((String) raw); }
        catch (RuntimeException e) { throw new IOException("Data trofi/penghargaan rusak.", e); }
        if (!(parsed instanceof Json.Arr)) throw new IOException("Data trofi/penghargaan bukan daftar.");
        Json.Arr seasons = (Json.Arr) parsed;
        for (int i = 0; i < seasons.size(); i++) {
            Json.Obj season = seasons.get(i) instanceof Json.Obj ? (Json.Obj) seasons.get(i) : null;
            if (season == null || season.get("season") == null) continue;
            String id = String.valueOf(season.get("season"));
            java.util.List<String> trophies = new java.util.ArrayList<>();
            Object list = season.get("trophies");
            if (list instanceof Json.Arr) {
                Json.Arr a = (Json.Arr) list;
                for (int j = 0; j < a.size(); j++) if (a.get(j) instanceof String) trophies.add((String) a.get(j));
            } else if (season.get("trophy") instanceof String) {
                String value = (String) season.get("trophy");
                for (String t : value.split("、")) if (!t.isEmpty()) trophies.add(t);
            }
            out.add(new HonorSeason(id, trophies.contains("联赛冠军"), trophies.contains("联赛射手王"),
                    Boolean.TRUE.equals(season.get("top4"))));
        }
        return out;
    }

    /** Toggle the three non-European honors represented directly by iml_honors_v1. */
    public void toggleHonor(String seasonId, String kind) throws IOException {
        if (seasonId == null || !("league".equals(kind) || "scorer".equals(kind) || "top4".equals(kind)))
            throw new IOException("Jenis trofi tidak didukung.");
        Json.Obj meta = save.obj("meta");
        Object raw = meta == null ? null : meta.get("iml_honors_v1");
        if (!(raw instanceof String)) throw new IOException("Data trofi/penghargaan tidak ditemukan.");
        Json.Arr seasons;
        try {
            Object parsed = Json.parse((String) raw);
            if (!(parsed instanceof Json.Arr)) throw new IOException("Data trofi/penghargaan bukan daftar.");
            seasons = (Json.Arr) parsed;
        } catch (RuntimeException e) { throw new IOException("Data trofi/penghargaan rusak.", e); }
        Json.Obj selected = null;
        for (int i = 0; i < seasons.size(); i++) {
            Json.Obj row = seasons.get(i) instanceof Json.Obj ? (Json.Obj) seasons.get(i) : null;
            if (row != null && seasonId.equals(String.valueOf(row.get("season")))) { selected = row; break; }
        }
        if (selected == null) throw new IOException("Musim trofi tidak ditemukan.");
        if ("top4".equals(kind)) {
            selected.put("top4", !Boolean.TRUE.equals(selected.get("top4")));
        } else {
            java.util.ArrayList<String> trophies = new java.util.ArrayList<>();
            Object list = selected.get("trophies");
            if (list instanceof Json.Arr) {
                Json.Arr a = (Json.Arr) list;
                for (int i = 0; i < a.size(); i++) if (a.get(i) instanceof String) trophies.add((String) a.get(i));
            } else if (selected.get("trophy") instanceof String) {
                for (String t : ((String) selected.get("trophy")).split("、")) if (!t.isEmpty()) trophies.add(t);
            }
            String trophy = "league".equals(kind) ? "联赛冠军" : "联赛射手王";
            if (trophies.contains(trophy)) trophies.remove(trophy); else trophies.add(trophy);
            Json.Arr updated = new Json.Arr();
            for (String t : trophies) updated.add(t);
            selected.put("trophies", updated);
            selected.put("trophy", String.join("、", trophies));
            if ("league".equals(kind)) selected.put("is_champion", trophies.contains(trophy));
        }
        save.obj("meta").put("iml_honors_v1", Json.stringify(seasons));
        dirty = true;
    }

    public static final class HonorSeason {
        public final String season;
        public final boolean leagueChampion, topScorer, topFour;
        HonorSeason(String season, boolean leagueChampion, boolean topScorer, boolean topFour) {
            this.season=season; this.leagueChampion=leagueChampion; this.topScorer=topScorer; this.topFour=topFour;
        }
    }

    /** Inspect a donor save without modifying the active workspace. */
    public static java.util.List<DonorLeagueSummary> inspectDonorLeagues(byte[] donorFile) throws IOException {
        Json.Obj donor = SaveFile.load(donorFile);
        if (!"73ml-save".equals(donor.str("format")) || donor.obj("meta") == null) {
            throw new IOException("File backup bukan save 73ML yang valid.");
        }
        Json.Obj meta = donor.obj("meta");
        java.util.ArrayList<DonorLeagueSummary> out = new java.util.ArrayList<>();
        for (String key : meta.keys()) {
            if (!key.matches("iml_world(_v1|_lg_[0-9]+)")) continue;
            Object raw = meta.get(key);
            if (!(raw instanceof String)) continue;
            try {
                Object parsed = Json.parse((String) raw);
                if (!(parsed instanceof Json.Obj)) continue;
                Json.Obj world = (Json.Obj) parsed;
                Json.Obj clubs = world.obj("clubs"), players = world.obj("players");
                Object comp = world.get("competition");
                String competition = comp == null ? key.replace("iml_world_lg_", "") : String.valueOf(comp);
                out.add(new DonorLeagueSummary(key, competition, idText(world.get("season")),
                        clubs == null ? 0 : clubs.size(), players == null ? 0 : players.size()));
            } catch (RuntimeException ignored) { /* malformed donor league is omitted from preview */ }
        }
        if (out.isEmpty()) throw new IOException("Backup valid, tetapi tidak memiliki data liga dunia yang bisa dibaca.");
        return out;
    }

    /**
     * Import one missing league from a donor save. All records are assembled on a cloned save first;
     * the active workspace is replaced only after every required club and player record validates.
     */
    public ImportDonorResult importDonorLeague(byte[] donorFile, String competitionId) throws IOException {
        if (competitionId == null || !competitionId.matches("[0-9]+"))
            throw new IOException("ID kompetisi donor tidak valid.");
        Json.Obj donorRoot = SaveFile.load(donorFile);
        if (!"73ml-save".equals(donorRoot.str("format")) || donorRoot.obj("meta") == null)
            throw new IOException("File donor bukan save 73ML yang valid.");
        Json.Obj donorMeta = donorRoot.obj("meta");
        Json.Obj activeSummary = save.obj("summary");
        int activeSeason = (int) numericValue(activeSummary == null ? null : activeSummary.get("season"), 0);
        int donorSeason = (int) numericValue(donorRoot.obj("summary") == null ? null : donorRoot.obj("summary").get("season"), 0);
        int seasonDelta = activeSeason - donorSeason;

        // Build donor club index, rejecting malformed world objects rather than silently importing partial data.
        java.util.Map<String, Json.Obj> donorClubs = new java.util.LinkedHashMap<>();
        java.util.Map<String, Json.Obj> donorWorldByClub = new java.util.HashMap<>();
        for (String key : donorMeta.keys()) {
            if (!key.matches("iml_world(_v1|_lg_[0-9]+)")) continue;
            Object raw = donorMeta.get(key);
            if (!(raw instanceof String)) continue;
            Object parsed;
            try { parsed = Json.parse((String) raw); } catch (RuntimeException e) { continue; }
            if (!(parsed instanceof Json.Obj)) continue;
            Json.Obj world = (Json.Obj) parsed, clubs = world.obj("clubs");
            if (clubs == null) continue;
            for (String id : clubs.keys()) {
                Json.Obj club = clubs.obj(id);
                if (club != null) { donorClubs.put(id, club); donorWorldByClub.put(id, world); }
            }
        }
        if (donorClubs.isEmpty()) throw new IOException("Backup donor tidak memiliki data klub yang dapat diimpor.");

        // Prefer the active save's own membership for this competition.
        java.util.LinkedHashSet<String> memberIds = new java.util.LinkedHashSet<>();
        Json.Obj activeMeta = save.obj("meta");
        for (String key : activeMeta.keys()) {
            if (!key.matches("iml_world(_v1|_lg_[0-9]+)")) continue;
            Object raw = activeMeta.get(key);
            if (!(raw instanceof String)) continue;
            try {
                Json.Obj world = (Json.Obj) Json.parse((String) raw);
                if (competitionId.equals(idText(world.get("competition")))) {
                    Json.Obj clubs = world.obj("clubs");
                    if (clubs != null) memberIds.addAll(clubs.keys());
                }
            } catch (RuntimeException ignored) {}
        }
        if (memberIds.isEmpty()) {
            for (String key : donorMeta.keys()) {
                if (!key.matches("iml_world(_v1|_lg_[0-9]+)")) continue;
                Object raw = donorMeta.get(key);
                if (!(raw instanceof String)) continue;
                try {
                    Json.Obj world = (Json.Obj) Json.parse((String) raw);
                    if (competitionId.equals(idText(world.get("competition"))) && world.obj("clubs") != null)
                        memberIds.addAll(world.obj("clubs").keys());
                } catch (RuntimeException ignored) {}
            }
        }
        if (memberIds.isEmpty()) throw new IOException("Anggota kompetisi tidak ditemukan di save aktif maupun donor.");
        for (String id : memberIds) if (!donorClubs.containsKey(id))
            throw new IOException("Backup donor tidak memiliki data klub ID " + id + ". Tidak ada perubahan diterapkan.");

        // Collect IDs/cards already used anywhere in the active save.
        java.util.Set<String> existingPids = new java.util.HashSet<>(), existingCards = new java.util.HashSet<>();
        for (String key : activeMeta.keys()) {
            if (!key.matches("iml_world(_v1|_lg_[0-9]+)")) continue;
            Object raw = activeMeta.get(key);
            if (!(raw instanceof String)) continue;
            try {
                Json.Obj w = (Json.Obj) Json.parse((String) raw), players = w.obj("players");
                if (players != null) for (String pid : players.keys()) {
                    existingPids.add(pid); Json.Obj player = players.obj(pid);
                    if (player != null && player.get("card") != null) existingCards.add(idText(player.get("card")));
                }
            } catch (RuntimeException ignored) {}
        }
        Json.Obj tables = save.obj("tables"), gameplayers = tables == null ? null : tables.obj("gameplayers");
        Json.Arr cardRows = gameplayers == null ? null : gameplayers.arr("rows");
        if (cardRows != null) for (int i=0;i<cardRows.size();i++) {
            Object rowRaw=cardRows.get(i); if (rowRaw instanceof Json.Arr && ((Json.Arr)rowRaw).size()>0)
                existingCards.add(idText(((Json.Arr)rowRaw).get(0)));
        }
        try {
            Object financeRaw=activeMeta.get("iml_finance_v1");
            if (financeRaw instanceof String) {
                Json.Obj finance=(Json.Obj)Json.parse((String)financeRaw), rel=finance.obj("relationships"), players=rel==null?null:rel.obj("players");
                if(players!=null) existingPids.addAll(players.keys());
            }
        } catch(RuntimeException ignored){}

        Json.Obj template = null;
        for (String id : memberIds) { Json.Obj candidate=donorWorldByClub.get(id); if(candidate!=null && competitionId.equals(idText(candidate.get("competition")))) { template=candidate; break; } }
        if (template == null) template=donorWorldByClub.get(memberIds.iterator().next());
        Json.Obj imported = new Json.Obj();
        for(String key:template.keys()) if(!java.util.Arrays.asList("clubs","players","log","left","retirements","xl").contains(key))
            imported.put(key, Json.parse(Json.stringify(template.get(key))));
        imported.put("competition", template.get("competition") instanceof Json.Num ? new Json.Num(competitionId) : competitionId);
        imported.put("season", activeSeason);
        Json.Obj mainWorld = null;
        Object mainRaw=activeMeta.get("iml_world_v1");
        if(mainRaw instanceof String) try { mainWorld=(Json.Obj)Json.parse((String)mainRaw); } catch(RuntimeException ignored){}
        if(mainWorld!=null) for(String field:new String[]{"w2","yi","settled","ysalt"}) if(mainWorld.has(field)) imported.put(field,Json.parse(Json.stringify(mainWorld.get(field)))); else imported.remove(field);
        imported.put("log",new Json.Arr()); imported.put("left",new Json.Obj());
        boolean hasRetirements=template.has("retirements");
        if(hasRetirements) imported.put("retirements",new Json.Obj());
        Json.Obj clubsOut=new Json.Obj(), playersOut=new Json.Obj(); imported.put("clubs",clubsOut); imported.put("players",playersOut);
        Json.Obj sbase=imported.obj("sbase"); if(sbase!=null && sbase.obj("clubs")!=null) imported.put("sbase",sbase);
        int copied=0, skippedRetired=0, skippedDuplicate=0;
        for(String clubId:memberIds) {
            Json.Obj sourceWorld=donorWorldByClub.get(clubId), sourceClub=donorClubs.get(clubId);
            Json.Obj club=(Json.Obj)Json.parse(Json.stringify(sourceClub));
            clubsOut.put(clubId,club);
            Json.Obj sourcePlayers=sourceWorld.obj("players"); int clubCount=0;
            if(sourcePlayers!=null) for(String pid:sourcePlayers.keys()) {
                Json.Obj record=sourcePlayers.obj(pid); if(record==null || !clubId.equals(idText(record.get("club")))) continue;
                if("retired".equals(record.str("status"))) { skippedRetired++; continue; }
                String card=idText(record.get("card"));
                if(existingPids.contains(pid) || (!card.isEmpty() && existingCards.contains(card))) { skippedDuplicate++; continue; }
                Json.Obj player=(Json.Obj)Json.parse(Json.stringify(record));
                Object born=player.get("born");
                if(born instanceof String && ((String)born).matches("[0-9]{4}-[0-9]{2}-[0-9]{2}.*")) {
                    String b=(String)born; int year=Integer.parseInt(b.substring(0,4))+seasonDelta;
                    String md=b.substring(5,10); if("02-29".equals(md) && !((year % 4 == 0 && year % 100 != 0) || year % 400 == 0)) md="02-28";
                    player.put("born",String.format(java.util.Locale.ROOT,"%04d-%s%s",year,md,b.length()>10?b.substring(10):""));
                }
                for(String f:new String[]{"until","free_since","reborn_season","ret"}) if(player.get(f) instanceof Json.Num) {
                    int shifted=(int)((Json.Num)player.get(f)).d()+seasonDelta;
                    if("until".equals(f) && shifted<activeSeason) shifted=activeSeason;
                    player.put(f,new Json.Num(String.valueOf(shifted)));
                }
                playersOut.put(pid,player); existingPids.add(pid); if(!card.isEmpty()) existingCards.add(card); copied++; clubCount++;
            }
            club.put("n",new Json.Num(String.valueOf(clubCount)));
            Json.Obj sourceBase=sourceWorld.obj("sbase"), sourceBaseClubs=sourceBase==null?null:sourceBase.obj("clubs");
            Json.Obj targetBase=imported.obj("sbase"), targetBaseClubs=targetBase==null?null:targetBase.obj("clubs");
            if(sourceBaseClubs!=null && sourceBaseClubs.has(clubId) && targetBaseClubs!=null)
                targetBaseClubs.put(clubId,Json.parse(Json.stringify(sourceBaseClubs.get(clubId))));
        }
        // Commit to a cloned root only after every league record is assembled.
        Json.Obj working=(Json.Obj)Json.parse(Json.stringify(save));
        Json.Obj workingMeta=working.obj("meta"); String worldKey="iml_world_lg_"+competitionId;
        workingMeta.put(worldKey,Json.stringify(imported));
        Object membersRaw=workingMeta.get("iml_league_members_v1"); Json.Obj members;
        try { members=membersRaw instanceof String?(Json.Obj)Json.parse((String)membersRaw):new Json.Obj(); } catch(RuntimeException e){ members=new Json.Obj(); }
        Json.Obj memberMap=members.obj("members"); if(memberMap==null){memberMap=new Json.Obj();members.put("members",memberMap);}
        if(!memberMap.has(competitionId) || !(memberMap.get(competitionId) instanceof Json.Arr) || ((Json.Arr)memberMap.get(competitionId)).size()==0) {
            Json.Arr ids=new Json.Arr(); for(String id:memberIds) try{ids.add(new Json.Num(id));}catch(RuntimeException e){ids.add(id);} memberMap.put(competitionId,ids);
        }
        workingMeta.put("iml_league_members_v1",Json.stringify(members));
        this.save=working; this.displayNameCache=null; this.dirty=true;
        return new ImportDonorResult(competitionId,memberIds.size(),copied,skippedRetired,skippedDuplicate,seasonDelta);
    }

    public static final class ImportDonorResult {
        public final String competitionId; public final int clubs,playersCopied,retiredSkipped,duplicatesSkipped,seasonDelta;
        ImportDonorResult(String c,int clubs,int copied,int retired,int duplicates,int delta){
            competitionId=c;this.clubs=clubs;playersCopied=copied;retiredSkipped=retired;duplicatesSkipped=duplicates;seasonDelta=delta;
        }
    }

    public static final class DonorLeagueSummary {
        public final String key, competition, season;
        public final int clubs, players;
        DonorLeagueSummary(String key, String competition, String season, int clubs, int players) {
            this.key=key; this.competition=competition; this.season=season; this.clubs=clubs; this.players=players;
        }
    }

    public java.util.List<WorldLeagueSummary> worldLeagueSummaries() {
        java.util.ArrayList<WorldLeagueSummary> out = new java.util.ArrayList<>();
        Json.Obj meta = save.obj("meta");
        if (meta == null) return out;
        for (String key : meta.keys()) {
            if (!key.matches("iml_world(_v1|_lg_[0-9]+)")) continue;
            try {
                Json.Obj world = metaObject(key);
                Json.Obj clubs = world.obj("clubs");
                Json.Obj players = world.obj("players");
                Object comp = world.get("competition");
                String competition = comp == null ? key.replace("iml_world_lg_", "") : String.valueOf(comp);
                String league = "";
                if (clubs != null) for (String id : clubs.keys()) {
                    Json.Obj club = clubs.obj(id);
                    if (club != null && club.get("league") instanceof String) {
                        league = club.str("league");
                        break;
                    }
                }
                Json.Arr log = world.arr("log");
                Json.Obj retirements = world.obj("retirements");
                Json.Obj left = world.obj("left");
                Json.Obj sbase = world.obj("sbase");
                Json.Obj sbaseClubs = sbase == null ? null : sbase.obj("clubs");
                out.add(new WorldLeagueSummary(key, competition, league,
                        clubs == null ? 0 : clubs.size(), players == null ? 0 : players.size(),
                        idText(world.get("season")), log == null ? 0 : log.size(),
                        retirements == null ? 0 : retirements.size(), left == null ? 0 : left.size(),
                        sbaseClubs == null ? 0 : sbaseClubs.size()));
            } catch (IOException ignored) {}
        }
        return out;
    }

    public static final class WorldLeagueSummary {
        public final String key, competition, league, season;
        public final int clubs, players, logEntries, retirements, leftClubs, baseClubs;
        WorldLeagueSummary(String key, String competition, String league, int clubs, int players,
                           String season, int logEntries, int retirements, int leftClubs, int baseClubs) {
            this.key=key; this.competition=competition; this.league=league; this.clubs=clubs; this.players=players;
            this.season=season; this.logEntries=logEntries; this.retirements=retirements;
            this.leftClubs=leftClubs; this.baseClubs=baseClubs;
        }
    }

    /** Current club identity used by the native transfer preview. */
    public String currentClubId() {
        Json.Obj summary = save.obj("summary");
        return summary == null ? "" : idText(summary.get("team"));
    }

    public String currentCompetitionId() {
        Json.Obj summary = save.obj("summary");
        return summary == null ? "" : idText(summary.get("comp"));
    }

    public boolean currentSeasonFinished() {
        Json.Obj summary = save.obj("summary");
        return summary != null && (Boolean.TRUE.equals(summary.get("finished"))
                || "true".equalsIgnoreCase(String.valueOf(summary.get("finished"))));
    }

    public int currentPlayedRoundCount() {
        try {
            Json.Obj state = metaObject("my_league_state_v1");
            Json.Obj played = state.obj("played");
            return played == null ? 0 : played.size();
        } catch (IOException ignored) { return 0; }
    }

    public java.util.List<WorldClubSummary> worldClubSummaries(String worldKey) {
        java.util.ArrayList<WorldClubSummary> out = new java.util.ArrayList<>();
        if (worldKey == null || !worldKey.matches("iml_world(_v1|_lg_[0-9]+)")) return out;
        try {
            Json.Obj world = metaObject(worldKey);
            Json.Obj clubs = world.obj("clubs");
            Json.Obj players = world.obj("players");
            if (clubs == null) return out;
            java.util.Map<String,Integer> playerCounts = new java.util.HashMap<>();
            if (players != null) for (String playerId : players.keys()) {
                Json.Obj player = players.obj(playerId);
                if (player != null && player.get("club") != null) {
                    String clubId = String.valueOf(player.get("club"));
                    playerCounts.put(clubId, playerCounts.getOrDefault(clubId, 0) + 1);
                }
            }
            for (String clubId : clubs.keys()) {
                Json.Obj club = clubs.obj(clubId);
                if (club == null) continue;
                String rawName = firstString(club, "name", "club_name", "team_name", "short_name");
                String league = firstString(club, "league", "competition", "league_id");
                out.add(new WorldClubSummary(worldKey, clubId, rawName, league,
                        playerCounts.getOrDefault(clubId, 0)));
            }
        } catch (IOException ignored) {}
        return out;
    }

    private static String firstString(Json.Obj object, String... keys) {
        for (String key : keys) {
            Object value = object.get(key);
            if (value instanceof String && !((String) value).trim().isEmpty()) return ((String) value).trim();
            if (value instanceof Json.Num) return String.valueOf(((Json.Num) value).d());
        }
        return "";
    }

    /** Update basic club identity while preserving every unknown field in the world record. */
    public void setWorldClubDetails(String worldKey, String clubId, String clubName, String leagueName) throws IOException {
        if (worldKey == null || !worldKey.matches("iml_world(_v1|_lg_[0-9]+)")) throw new IOException("Kunci dunia tidak valid.");
        if (clubId == null || !clubId.matches("[0-9]+")) throw new IOException("ID klub tidak valid.");
        String name = clubName == null ? "" : clubName.trim();
        String league = leagueName == null ? "" : leagueName.trim();
        if (name.isEmpty()) throw new IOException("Nama klub tidak boleh kosong.");
        if (name.length() > 100 || league.length() > 100) throw new IOException("Nama terlalu panjang.");
        Json.Obj world = metaObject(worldKey);
        Json.Obj clubs = world.obj("clubs");
        Json.Obj club = clubs == null ? null : clubs.obj(clubId);
        if (club == null) throw new IOException("Klub tidak ditemukan.");
        String nameKey = club.has("name") ? "name" : club.has("club_name") ? "club_name" : club.has("team_name") ? "team_name" : "name";
        club.put(nameKey, name);
        if (!league.isEmpty()) {
            String leagueKey = club.has("league") ? "league" : club.has("competition") ? "competition" : "league";
            club.put(leagueKey, league);
        }
        putMetaObject(worldKey, world);
    }

    /**
     * Transfer aman antar-klub yang sama-sama tersimpan di dunia utama.
     * Semua validasi dilakukan pada salinan; save asli diganti hanya jika seluruh langkah berhasil.
     * Transfer lintas-dunia sengaja ditolak sampai migrasi liga/Eropa lintas metadata lengkap.
     */
    public TransferResult transferClubInMainWorld(String targetClubId, boolean useTargetBudget) throws IOException {
        if (targetClubId == null || !targetClubId.matches("[0-9]+")) throw new IOException("ID klub tujuan tidak valid.");
        Json.Obj working;
        try { working = (Json.Obj) Json.parse(Json.stringify(save)); }
        catch (RuntimeException e) { throw new IOException("Save tidak dapat disalin untuk transaksi perpindahan.", e); }
        SaveWorkspace tx = new SaveWorkspace(working);
        Json.Obj summary = working.obj("summary");
        if (summary == null) throw new IOException("Ringkasan save tidak ditemukan.");
        String oldId = idText(summary.get("team"));
        if (oldId.isEmpty()) throw new IOException("ID klub aktif tidak ditemukan.");
        if (oldId.equals(targetClubId)) throw new IOException("Klub tujuan sama dengan klub aktif.");
        boolean finished = Boolean.TRUE.equals(summary.get("finished")) || "true".equalsIgnoreCase(String.valueOf(summary.get("finished")));
        Json.Obj state = tx.metaObject("my_league_state_v1");
        Json.Obj played = state.obj("played");
        if (!finished && played != null && played.size() > 0)
            throw new IOException("Perpindahan hanya bisa dilakukan sebelum laga pertama atau setelah musim selesai.");
        Json.Arr schedule = state.arr("schedule_v2");
        if (schedule == null || schedule.size() == 0) throw new IOException("Jadwal liga aktif tidak ditemukan.");
        boolean targetInSchedule = false;
        for (int r = 0; r < schedule.size(); r++) {
            Object roundValue = schedule.get(r);
            Json.Obj round = roundValue instanceof Json.Obj ? (Json.Obj) roundValue : null;
            Json.Arr matches = round == null ? null : round.arr("match_list");
            if (matches == null) continue;
            for (int i = 0; i < matches.size(); i++) {
                Json.Obj match = matches.get(i) instanceof Json.Obj ? (Json.Obj) matches.get(i) : null;
                if (match != null && (targetClubId.equals(idText(match.get("home_team_id")))
                        || targetClubId.equals(idText(match.get("away_team_id"))))) targetInSchedule = true;
            }
        }
        if (!targetInSchedule) throw new IOException("Jadwal liga aktif tidak memuat klub tujuan. Transfer lintas liga belum didukung.");

        Json.Obj world = tx.metaObject("iml_world_v1");
        Json.Obj clubs = world.obj("clubs"), players = world.obj("players");
        Json.Obj oldClub = clubs == null ? null : clubs.obj(oldId);
        Json.Obj newClub = clubs == null ? null : clubs.obj(targetClubId);
        if (oldClub == null) throw new IOException("Data klub aktif tidak ditemukan di dunia utama.");
        if (newClub == null) throw new IOException("Data klub tujuan tidak ditemukan di dunia utama.");
        if (players == null) throw new IOException("Data pemain dunia tidak ditemukan.");

        java.util.ArrayList<String> mine = new java.util.ArrayList<>(), theirs = new java.util.ArrayList<>();
        for (String playerId : players.keys()) {
            Json.Obj player = players.obj(playerId);
            if (player == null || player.get("club") == null) continue;
            String club = idText(player.get("club"));
            if (oldId.equals(club)) mine.add(playerId);
            else if (targetClubId.equals(club)) theirs.add(playerId);
        }
        // Prepare the full swap before committing any state.
        for (String playerId : mine) players.obj(playerId).put("club", likeId(players.obj(playerId).get("club"), targetClubId));
        for (String playerId : theirs) players.obj(playerId).put("club", likeId(players.obj(playerId).get("club"), oldId));
        Object targetBudgetBeforeSwap = newClub.get("budget");
        String[] clubFields = {"n", "squad_value", "payroll", "wage_cap", "budget", "level"};
        for (String field : clubFields) {
            Object a = oldClub.get(field), b = newClub.get(field);
            if (isJsonNumber(a) && isJsonNumber(b)) { oldClub.put(field, b); newClub.put(field, a); }
        }
        if (useTargetBudget && isJsonNumber(targetBudgetBeforeSwap)) {
            Json.Obj finance = tx.metaObject("iml_finance_v1");
            finance.put("budget", targetBudgetBeforeSwap);
            tx.putMetaObject("iml_finance_v1", finance);
        }

        Object oldPlayed = state.get("played");
        if (oldPlayed instanceof Json.Obj) {
            Json.Obj adjusted = new Json.Obj();
            Json.Obj oldRounds = (Json.Obj) oldPlayed;
            for (String roundKey : oldRounds.keys()) {
                Json.Obj round = oldRounds.obj(roundKey);
                Json.Obj copy = round == null ? null : (Json.Obj) Json.parse(Json.stringify(round));
                if (copy != null) {
                    String result = roundResult(copy.arr("matches"), targetClubId);
                    if (result == null) copy.remove("result"); else copy.put("result", result);
                    adjusted.put(roundKey, copy);
                }
            }
            state.put("played", adjusted);
        }
        String comp = idText(world.get("competition"));
        if (comp.isEmpty()) comp = idText(state.get("competition_id"));
        state.put("team_id", likeId(state.get("team_id"), targetClubId));
        if (!comp.isEmpty()) state.put("competition_id", likeId(state.get("competition_id"), comp));
        summary.put("team", likeId(summary.get("team"), targetClubId));
        if (!comp.isEmpty()) summary.put("comp", likeId(summary.get("comp"), comp));
        String targetName = firstString(newClub, "name", "club_name", "team_name", "short_name");
        if (!targetName.isEmpty()) summary.put("team_name", targetName);
        String targetLeague = firstString(newClub, "league", "competition", "league_id");
        if (!targetLeague.isEmpty()) summary.put("league_name", targetLeague);
        summary.put("rounds", new Json.Num(String.valueOf(schedule.size())));
        if (!finished) {
            summary.put("round", new Json.Num("1")); summary.put("points", new Json.Num("0"));
            summary.put("won", new Json.Num("0")); summary.put("drawn", new Json.Num("0")); summary.put("lost", new Json.Num("0"));
        }
        // Keep the game's base-team identity aligned with the new club when that table exists.
        Json.Arr squadRows = tx.tableRows("squads");
        if (squadRows != null && squadRows.size() > 0) {
            Json.Arr squadRow = squadRows.get(0) instanceof Json.Arr ? (Json.Arr) squadRows.get(0) : null;
            if (squadRow != null && squadRow.size() > 1 && squadRow.get(1) instanceof String) {
                try {
                    Json.Obj squadRoot = (Json.Obj) Json.parse((String) squadRow.get(1));
                    Json.Arr baseTeams = squadRoot.arr("base_team");
                    if (baseTeams != null && baseTeams.size() > 0 && baseTeams.get(0) instanceof Json.Obj) {
                        Json.Obj base = (Json.Obj) baseTeams.get(0);
                        base.put("base_team_id", likeId(base.get("base_team_id"), targetClubId));
                        if (!targetName.isEmpty()) base.put("team_name", targetName);
                        squadRow.set(1, Json.stringify(squadRoot));
                    }
                } catch (RuntimeException ignored) { /* Preserve malformed/unknown squad payload unchanged. */ }
            }
        }
        // Update current European campaign identity when a campaign record is present.
        try {
            Json.Obj europe = tx.metaObject("iml_europe_v1");
            Json.Obj current = europe.obj("cur");
            if (current != null) {
                current.put("team", likeId(current.get("team"), targetClubId));
                Json.Obj competitions = current.obj("comps");
                if (competitions != null) {
                    String owner = null;
                    for (String key : competitions.keys()) {
                        Json.Obj entry = competitions.obj(key);
                        if (entry != null && (containsId(entry.arr("order"), targetClubId)
                                || containsId(entry.arr("ranked"), targetClubId))) { owner = key; break; }
                    }
                    current.put("own", owner == null ? Json.NULL : owner);
                }
                tx.putMetaObject("iml_europe_v1", europe);
            }
        } catch (IOException ignored) {}
        Json.Obj coach = null;
        try { coach = tx.metaObject("iml_coach_v1"); } catch (IOException ignored) {}
        if (coach != null) {
            Json.Obj employment = coach.obj("employment");
            if (employment != null) employment.put("club", likeId(employment.get("club"), targetClubId));
            tx.putMetaObject("iml_coach_v1", coach);
        }
        tx.putMetaObject("iml_world_v1", world);
        tx.putMetaObject("my_league_state_v1", state);
        tx.dirty = true;
        this.save = working;
        this.displayNameCache = null;
        this.dirty = true;
        return new TransferResult(oldId, targetClubId, mine.size(), theirs.size(), targetName);
    }

    private static boolean containsId(Json.Arr values, String id) {
        if (values == null) return false;
        for (int i = 0; i < values.size(); i++) if (id.equals(idText(values.get(i)))) return true;
        return false;
    }
    private static boolean isJsonNumber(Object value) { return value instanceof Json.Num || value instanceof Number; }
    private static Object likeId(Object original, String value) { return original instanceof String ? value : new Json.Num(value); }
    private static String roundResult(Json.Arr matches, String clubId) {
        if (matches == null) return null;
        for (int i = 0; i < matches.size(); i++) {
            Json.Obj match = matches.get(i) instanceof Json.Obj ? (Json.Obj) matches.get(i) : null;
            if (match == null) continue;
            boolean home = clubId.equals(idText(match.get("home_team_id")));
            boolean away = clubId.equals(idText(match.get("away_team_id")));
            if (!home && !away) continue;
            double gf = numericValue(match.get(home ? "home_goals" : "away_goals"), 0);
            double ga = numericValue(match.get(home ? "away_goals" : "home_goals"), 0);
            return gf > ga ? "WIN" : gf == ga ? "DRAW" : "LOSE";
        }
        return null;
    }
    public static final class TransferResult {
        public final String fromClubId, toClubId, targetName;
        public final int movedPlayers, receivedPlayers;
        TransferResult(String from, String to, int moved, int received, String name) {
            fromClubId=from; toClubId=to; movedPlayers=moved; receivedPlayers=received; targetName=name;
        }
    }

    /** Ringkasan hasil liga aktif; bersifat baca-saja dan tidak mengubah struktur save. */
    public java.util.List<MatchRoundSummary> matchRoundSummaries() {
        java.util.ArrayList<MatchRoundSummary> out = new java.util.ArrayList<>();
        Json.Obj meta = save.obj("meta");
        Json.Obj state = parseMetaObject(meta, "my_league_state_v1");
        Json.Obj played = state == null ? null : state.obj("played");
        if (played == null) return out;
        Json.Obj world = null;
        try { world = metaObject("iml_world_v1"); } catch (IOException ignored) {}
        Json.Obj clubs = world == null ? null : world.obj("clubs");
        for (String roundKey : played.keys()) {
            Json.Obj round = played.obj(roundKey);
            Json.Arr matches = round == null ? null : round.arr("matches");
            if (matches == null) continue;
            for (int i = 0; i < matches.size(); i++) {
                Json.Obj match = matches.get(i) instanceof Json.Obj ? (Json.Obj) matches.get(i) : null;
                if (match == null) continue;
                String homeId = idText(match.get("home_team_id"));
                String awayId = idText(match.get("away_team_id"));
                if (homeId.isEmpty() || awayId.isEmpty()) continue;
                Json.Obj home = clubs == null ? null : clubs.obj(homeId);
                Json.Obj away = clubs == null ? null : clubs.obj(awayId);
                String homeName = home == null ? "Klub " + homeId : firstString(home, "name", "club_name", "team_name", "short_name");
                String awayName = away == null ? "Klub " + awayId : firstString(away, "name", "club_name", "team_name", "short_name");
                if (homeName.isEmpty()) homeName = "Klub " + homeId;
                if (awayName.isEmpty()) awayName = "Klub " + awayId;
                int hg = (int) numericValue(match.get("home_goals"), 0);
                int ag = (int) numericValue(match.get("away_goals"), 0);
                out.add(new MatchRoundSummary(roundKey, homeName, awayName, hg, ag));
            }
        }
        java.util.Collections.reverse(out);
        return out;
    }

    /** Jadwal pertandingan mendatang dari liga aktif; baca-saja dan mempertahankan save apa adanya. */
    public java.util.List<MatchRoundSummary> upcomingMatchSummaries(int limit) {
        java.util.ArrayList<MatchRoundSummary> out = new java.util.ArrayList<>();
        Json.Obj meta = save.obj("meta");
        Json.Obj state = parseMetaObject(meta, "my_league_state_v1");
        Json.Arr schedule = state == null ? null : state.arr("schedule_v2");
        if (schedule == null || schedule.size() == 0) return out;
        int next = Math.max(1, (int) numericValue(state.get("fixture"), 1));
        Json.Obj world = null;
        try { world = metaObject("iml_world_v1"); } catch (IOException ignored) {}
        Json.Obj clubs = world == null ? null : world.obj("clubs");
        for (int r = next - 1; r < schedule.size() && out.size() < Math.max(1, limit); r++) {
            Json.Obj round = schedule.get(r) instanceof Json.Obj ? (Json.Obj) schedule.get(r) : null;
            Json.Arr matches = round == null ? null : round.arr("match_list");
            if (matches == null) continue;
            for (int i = 0; i < matches.size() && out.size() < Math.max(1, limit); i++) {
                Json.Obj match = matches.get(i) instanceof Json.Obj ? (Json.Obj) matches.get(i) : null;
                if (match == null) continue;
                String homeId = idText(match.get("home_team_id"));
                String awayId = idText(match.get("away_team_id"));
                if (homeId.isEmpty() || awayId.isEmpty()) continue;
                Json.Obj home = clubs == null ? null : clubs.obj(homeId);
                Json.Obj away = clubs == null ? null : clubs.obj(awayId);
                String homeName = home == null ? "Klub " + homeId : firstString(home, "name", "club_name", "team_name", "short_name");
                String awayName = away == null ? "Klub " + awayId : firstString(away, "name", "club_name", "team_name", "short_name");
                if (homeName.isEmpty()) homeName = "Klub " + homeId;
                if (awayName.isEmpty()) awayName = "Klub " + awayId;
                out.add(new MatchRoundSummary(String.valueOf(r + 1), homeName, awayName,
                        (int) numericValue(match.get("home_goals"), 0), (int) numericValue(match.get("away_goals"), 0)));
            }
        }
        return out;
    }

    private static String idText(Object value) {
        if (value == null) return "";
        if (value instanceof Json.Num) return String.valueOf((long) ((Json.Num) value).d());
        return String.valueOf(value);
    }

    public static final class MatchRoundSummary {
        public final String round, home, away;
        public final int homeGoals, awayGoals;
        MatchRoundSummary(String round, String home, String away, int homeGoals, int awayGoals) {
            this.round = round; this.home = home; this.away = away;
            this.homeGoals = homeGoals; this.awayGoals = awayGoals;
        }
    }

    public static final class WorldClubSummary {
        public final String worldKey, clubId, rawName, league;
        public final int players;
        WorldClubSummary(String worldKey, String clubId, String rawName, String league, int players) {
            this.worldKey=worldKey; this.clubId=clubId; this.rawName=rawName; this.league=league; this.players=players;
        }
    }

    public TrainingPlan trainingPlan() {
        String[] days = {"normal", "normal", "normal", "normal", "normal"};
        String focus = "";
        Json.Obj meta = save.obj("meta");
        Object raw = meta == null ? null : meta.get("iml_training_v1");
        if (raw instanceof String) {
            try {
                Object parsed = Json.parse((String) raw);
                Json.Obj training = parsed instanceof Json.Obj ? (Json.Obj) parsed : null;
                Json.Obj plan = training == null ? null : training.obj("plan");
                Json.Arr storedDays = plan == null ? null : plan.arr("days");
                if (storedDays != null) for (int i = 0; i < Math.min(5, storedDays.size()); i++) {
                    Object value = storedDays.get(i);
                    if (value instanceof String) days[i] = (String) value;
                }
                if (plan != null && plan.get("focus") instanceof String) focus = plan.str("focus");
            } catch (RuntimeException ignored) {}
        }
        return new TrainingPlan(days, focus);
    }

    public void setTrainingPlan(String[] days, String focus) throws IOException {
        if (days == null || days.length != 5) throw new IOException("Rencana latihan harus berisi lima hari.");
        TrainingPlan current = trainingPlan();
        Json.Obj meta = save.obj("meta");
        if (meta == null) throw new IOException("Metadata save tidak tersedia.");
        Json.Obj training = parseMetaObject(meta, "iml_training_v1");
        if (training == null) training = new Json.Obj();
        Json.Obj plan = training.obj("plan");
        if (plan == null) { plan = new Json.Obj(); training.put("plan", plan); }
        Json.Arr storedDays = plan.arr("days");
        if (storedDays == null) { storedDays = new Json.Arr(); plan.put("days", storedDays); }
        for (int i = 0; i < 5; i++) {
            String value = days[i] == null ? "" : days[i];
            if (!("normal".equals(value) || "recovery".equals(value) || "rest".equals(value)
                    || value.equals(current.days[i]))) throw new IOException("Pilihan latihan hari " + (i + 1) + " tidak dikenal.");
            if (storedDays.size() > i) storedDays.set(i, value);
            else storedDays.add(value);
        }
        String normalizedFocus = focus == null ? "" : focus;
        if (!(normalizedFocus.isEmpty() || "attack".equals(normalizedFocus) || "defence".equals(normalizedFocus)
                || "balanced".equals(normalizedFocus) || normalizedFocus.equals(current.focus)))
            throw new IOException("Fokus latihan tidak dikenal.");
        plan.put("focus", normalizedFocus);
        putMetaObject("iml_training_v1", training);
    }

    public static final class TrainingPlan {
        public final String[] days;
        public final String focus;
        TrainingPlan(String[] days, String focus) { this.days=days; this.focus=focus; }
    }

    public int healAllPlayers() throws IOException {
        Json.Obj health = metaObject("iml_health_v1");
        Json.Obj cards = health.obj("cards");
        if (cards == null) return 0;
        int changed = 0;
        for (String cardId : cards.keys()) {
            Json.Obj state = cards.obj(cardId);
            if (state == null) continue;
            Object fatigue = state.get("fatigue");
            Object injury = state.get("injury");
            boolean hasFatigue = fatigue instanceof Json.Num && ((Json.Num) fatigue).d() != 0;
            boolean hasInjury = injury != null && injury != Json.NULL && !Boolean.FALSE.equals(injury) && !"".equals(injury);
            if (hasFatigue || hasInjury) {
                state.put("fatigue", new Json.Num("0"));
                state.put("injury", Json.NULL);
                changed++;
            }
        }
        if (changed > 0) putMetaObject("iml_health_v1", health);
        return changed;
    }

    public boolean healPlayer(int index) throws IOException {
        String cardId = playerCardId(index);
        Json.Obj health = metaObject("iml_health_v1");
        Json.Obj cards = health.obj("cards");
        Json.Obj state = cards == null ? null : cards.obj(cardId);
        if (state == null) return false;
        Object fatigue = state.get("fatigue");
        Object injury = state.get("injury");
        boolean hasFatigue = fatigue instanceof Json.Num && ((Json.Num) fatigue).d() != 0;
        boolean hasInjury = injury != null && injury != Json.NULL && !Boolean.FALSE.equals(injury) && !"".equals(injury);
        if (!hasFatigue && !hasInjury) return false;
        state.put("fatigue", new Json.Num("0"));
        state.put("injury", Json.NULL);
        putMetaObject("iml_health_v1", health);
        return true;
    }

    public java.util.Set<String> nativeSkills(int index) throws IOException {
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        Json.Arr skills = player(index).arr("_skills");
        if (skills != null) for (int i = 0; i < skills.size(); i++) {
            Object value = skills.get(i);
            if (value instanceof String) out.add((String) value);
        }
        return out;
    }

    /** Update native skill list and synchronize the known game flags like the legacy syncFlags(). */
    public void setNativeSkill(int index, String key, boolean enabled) throws IOException {
        if (NativeSkillCatalog.get(key) == null) throw new IOException("Skill bawaan tidak dikenal.");
        Json.Obj p = player(index);
        Json.Arr source = p.arr("_skills");
        if (source == null) source = new Json.Arr();
        java.util.ArrayList<String> values = new java.util.ArrayList<>();
        for (int i = 0; i < source.size(); i++) {
            Object value = source.get(i);
            if (value instanceof String) values.add((String) value);
        }
        if (enabled) {
            java.util.LinkedHashSet<String> unique = new java.util.LinkedHashSet<>(values);
            unique.add(key);
            values = new java.util.ArrayList<>(unique);
        } else {
            values.removeIf(key::equals);
        }
        Json.Arr result = new Json.Arr();
        for (String value : values) result.add(value);
        p.put("_skills", result);
        syncNativeSkillFlags(p, values);
        writePlayer(index, p);
    }

    private void syncNativeSkillFlags(Json.Obj player, java.util.List<String> skills) throws IOException {
        java.util.HashSet<Integer> mapped = new java.util.HashSet<>();
        int max = 143;
        for (NativeSkillCatalog.Skill skill : NativeSkillCatalog.all()) {
            if (skill.flag >= 64 && skill.flag <= 143) mapped.add(skill.flag);
        }
        java.util.HashSet<Integer> keep = new java.util.HashSet<>();
        keep.add(65); keep.add(68); keep.add(69);
        for (String arrayName : new String[]{"parameters", "_careerplan_base_parameters"}) {
            Json.Arr params = player.arr(arrayName);
            if (params == null) continue;
            while (params.size() <= max) params.add(Json.NULL);
            for (int i = 64; i <= 143; i++) {
                if (!keep.contains(i) && mapped.contains(i)) params.set(i, new Json.Num("0"));
            }
            if (skills.contains("trackBack")) params.set(132, new Json.Num("0"));
            if (skills.contains("longRangeDrive")) params.set(116, new Json.Num("0"));
            for (String key : skills) {
                NativeSkillCatalog.Skill skill = NativeSkillCatalog.get(key);
                if (skill != null && skill.flag >= 64 && skill.flag <= 143) {
                    params.set(skill.flag, new Json.Num("1"));
                }
            }
        }
    }

    public int[] additionalSkills(int index) throws IOException {
        Json.Arr source = player(index).arr("additional_skill_id");
        if (source == null) return new int[0];
        int count = Math.min(5, source.size());
        int[] out = new int[count];
        for (int i = 0; i < count; i++) out[i] = (int) number(source.get(i), "additional_skill_id");
        return out;
    }

    /** Meniru setAs(): menghapus slot menggeser daftar; ID duplikat dan di luar 1–74 ditolak. */
    public void setAdditionalSkillSlot(int index, int slot, int skillId) throws IOException {
        if (slot < 0 || slot >= 5) throw new IOException("Slot skill harus 1–5.");
        if (skillId < 0 || skillId > 74) throw new IOException("ID skill harus 1–74 atau 0 untuk kosong.");
        Json.Obj p = player(index);
        Json.Arr old = p.arr("additional_skill_id");
        java.util.ArrayList<Integer> values = new java.util.ArrayList<>();
        if (old != null) for (int i = 0; i < old.size() && values.size() < 5; i++) {
            int v = (int) number(old.get(i), "additional_skill_id");
            if (v != 0) values.add(v);
        }
        if (skillId == 0) {
            if (slot < values.size()) values.remove(slot);
        } else {
            for (int i = 0; i < values.size(); i++) {
                if (i != slot && values.get(i) == skillId) throw new IOException("Skill tersebut sudah ada di slot lain.");
            }
            while (values.size() < slot) values.add(0);
            if (slot < values.size()) values.set(slot, skillId);
            else values.add(skillId);
        }
        Json.Arr result = new Json.Arr();
        for (int v : values) if (v != 0 && result.size() < 5) result.add(new Json.Num(String.valueOf(v)));
        p.put("additional_skill_id", result);
        writePlayer(index, p);
    }

    public double playerCa(int index) throws IOException {
        return playerNestedNumber(index, "_iml_ca", "ca");
    }

    public double playerPa(int index) throws IOException {
        return playerNestedNumber(index, "_iml_ca", "pa");
    }

    public void setPlayerCaPa(int index, double ca, double pa) throws IOException {
        if (!Double.isFinite(ca) || !Double.isFinite(pa)
                || ca < 180 || ca > 1000 || pa < ca || pa > 1000
                || ca != Math.rint(ca) || pa != Math.rint(pa)) {
            throw new IOException("CA/PA harus bilangan bulat 180–1000 dan PA tidak boleh di bawah CA.");
        }
        Json.Obj p = player(index);
        Json.Obj rating = p.obj("_iml_ca");
        if (rating == null) rating = new Json.Obj();
        rating.put("ca", new Json.Num(numberText(ca)));
        rating.put("pa", new Json.Num(numberText(pa)));
        p.put("_iml_ca", rating);
        writePlayer(index, p);
    }

    public int playerParameter(int index, int slot) throws IOException {
        if (slot < 0 || slot >= 63) throw new IOException("Slot atribut tidak dikenal.");
        Json.Arr params = player(index).arr("parameters");
        if (params == null || slot >= params.size()) throw new IOException("Array parameter pemain tidak lengkap.");
        return (int) number(params.get(slot), "parameter");
    }

    public int playerHeight(int index) throws IOException { return playerParameter(index, 47); }
    public int playerWeight(int index) throws IOException { return playerParameter(index, 48); }
    public int playerFoot(int index) throws IOException { return playerParameter(index, 43); }
    public void setPlayerHeight(int index, int cm) throws IOException { setPlayerParameter(index, 47, cm); }
    public void setPlayerWeight(int index, int kg) throws IOException { setPlayerParameter(index, 48, kg); }
    public void setPlayerFoot(int index, int foot) throws IOException { setPlayerParameter(index, 43, foot); }

    public void setPlayerParameter(int index, int slot, int value) throws IOException {
        if (slot < 0 || slot >= 63) throw new IOException("Slot atribut tidak dikenal.");
        int max;
        int min = 0;
        if (slot == 0) max = 12;
        else if (slot <= 13) max = 2;
        else if (slot == 33) max = 8;
        else if (slot == 43) max = 1;
        else if (slot == 47) { min = 100; max = 250; }
        else if (slot == 48) { min = 30; max = 200; }
        else if (slot == 61 || slot == 62) max = 74;
        else max = 99;
        if (value < min || value > max) throw new IOException("Nilai atribut di luar batas.");
        Json.Obj p = player(index);
        Json.Arr params = p.arr("parameters");
        if (params == null || slot >= params.size()) throw new IOException("Array parameter pemain tidak lengkap.");
        params.set(slot, new Json.Num(String.valueOf(value)));
        Json.Arr careerBase = p.arr("_careerplan_base_parameters");
        if (careerBase != null && slot < careerBase.size()) {
            careerBase.set(slot, new Json.Num(String.valueOf(value)));
        }
        if (slot == 0) {
            int[] positionToSlot = {13,10,11,12,6,7,8,9,5,3,4,2,1};
            int primarySkillSlot = positionToSlot[value];
            params.set(primarySkillSlot, new Json.Num("2"));
            if (careerBase != null && primarySkillSlot < careerBase.size()) {
                careerBase.set(primarySkillSlot, new Json.Num("2"));
            }
        }
        if (slot == 61 || slot == 62) {
            Json.Arr styles = p.arr("play_style");
            if (styles == null) {
                styles = new Json.Arr();
                styles.add(new Json.Num("0"));
                styles.add(new Json.Num("0"));
                p.put("play_style", styles);
            }
            while (styles.size() <= slot - 61) styles.add(new Json.Num("0"));
            styles.set(slot - 61, new Json.Num(String.valueOf(value)));
        }
        writePlayer(index, p);
    }

    private double playerNestedNumber(int index, String objectKey, String field) throws IOException {
        Json.Obj p = player(index);
        Json.Obj nested = p.obj(objectKey);
        if (nested == null) throw new IOException("Data " + objectKey + " tidak ditemukan.");
        return number(nested.get(field), field);
    }

    public double coachWallet() throws IOException {
        Json.Obj c = metaObject("iml_coach_v1");
        Json.Obj wallet = c.obj("wallet");
        if (wallet == null) throw new IOException("Saldo pelatih tidak ditemukan.");
        return number(wallet.get("balance_eur"), "balance_eur");
    }

    public void setCoachWallet(double value) throws IOException {
        checkMoney(value);
        Json.Obj c = metaObject("iml_coach_v1");
        Json.Obj wallet = c.obj("wallet");
        if (wallet == null) throw new IOException("Saldo pelatih tidak ditemukan.");
        wallet.put("balance_eur", new Json.Num(numberText(value)));
        putMetaObject("iml_coach_v1", c);
    }

    public String coachName() throws IOException {
        return metaObject("iml_coach_v1").str("name");
    }

    public int coachAttribute(String key) throws IOException {
        if (!("coaching".equals(key) || "negotiation".equals(key)
                || "youth".equals(key) || "management".equals(key))) {
            throw new IOException("Atribut pelatih tidak dikenal.");
        }
        Json.Obj a = metaObject("iml_coach_v1").obj("attributes");
        if (a == null) throw new IOException("Atribut pelatih tidak ditemukan.");
        return (int) number(a.get(key), key);
    }

    public void setCoachName(String name) throws IOException {
        if (name == null || name.trim().isEmpty() || name.length() > 120) {
            throw new IOException("Nama pelatih tidak valid.");
        }
        Json.Obj c = metaObject("iml_coach_v1");
        c.put("name", name.trim());
        putMetaObject("iml_coach_v1", c);
    }

    public void setCoachAttribute(String key, int value) throws IOException {
        if (value < 0 || value > 90) throw new IOException("Atribut harus berada pada rentang 0–90.");
        if (!("coaching".equals(key) || "negotiation".equals(key)
                || "youth".equals(key) || "management".equals(key))) {
            throw new IOException("Atribut pelatih tidak dikenal.");
        }
        Json.Obj c = metaObject("iml_coach_v1");
        Json.Obj a = c.obj("attributes");
        if (a == null || !a.has(key)) throw new IOException("Atribut tidak ditemukan pada save.");
        a.put(key, new Json.Num(String.valueOf(value)));
        putMetaObject("iml_coach_v1", c);
    }

    /** Menghasilkan file baru; tidak pernah menulis ke URI atau byte sumber. */
    public byte[] export() throws IOException {
        return SaveFile.save(save);
    }

    /** Ringkasan pratinjau untuk layar sebelum ekspor. */
    public SaveInspector.Result summary() throws IOException {
        return SaveInspector.inspect(SaveFile.save(save));
    }

    private void setMetaNumber(String key, String field, double value) throws IOException {
        checkMoney(value);
        Json.Obj o = metaObject(key);
        o.put(field, new Json.Num(numberText(value)));
        putMetaObject(key, o);
    }

    private void checkMoney(double value) throws IOException {
        if (!Double.isFinite(value) || Math.abs(value) > 1.0e15) throw new IOException("Nilai keuangan di luar batas.");
    }

    private Json.Obj metaObject(String key) throws IOException {
        Json.Obj meta = save.obj("meta");
        Object raw = meta == null ? null : meta.get(key);
        if (!(raw instanceof String)) throw new IOException("Data " + key + " tidak ditemukan.");
        try {
            Object parsed = Json.parse((String) raw);
            if (parsed instanceof Json.Obj) return (Json.Obj) parsed;
        } catch (RuntimeException e) {
            throw new IOException("Data " + key + " rusak.", e);
        }
        throw new IOException("Data " + key + " bukan objek.");
    }

    private void putMetaObject(String key, Json.Obj value) {
        save.obj("meta").put(key, Json.stringify(value));
        dirty = true;
    }

    private void writePlayer(int index, Json.Obj value) throws IOException {
        Json.Arr rows = requireRows("gameplayers");
        Json.Arr row = asArray(rows.get(index));
        row.set(2, Json.stringify(value));
        dirty = true;
    }

    private Json.Arr tableRows(String key) {
        Json.Obj tables = save.obj("tables");
        Json.Obj table = tables == null ? null : tables.obj(key);
        return table == null ? null : table.arr("rows");
    }

    private Json.Arr requireRows(String key) throws IOException {
        Json.Arr rows = tableRows(key);
        if (rows == null) throw new IOException("Tabel " + key + " tidak ditemukan.");
        return rows;
    }

    private Json.Arr asArray(Object value) throws IOException {
        if (value instanceof Json.Arr) return (Json.Arr) value;
        throw new IOException("Baris tabel save tidak valid.");
    }

    private double number(Object value, String field) throws IOException {
        try {
            if (value instanceof Json.Num) return ((Json.Num) value).d();
            if (value instanceof Number) return ((Number) value).doubleValue();
        } catch (RuntimeException ignored) {}
        throw new IOException("Nilai " + field + " tidak valid.");
    }

    private String numberText(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 9.0e15) return String.format(Locale.ROOT, "%.0f", value);
        return Double.toString(value);
    }
}
