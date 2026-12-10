import com.x.keeyx.core.Json;
import com.x.keeyx.core.SaveFile;
import com.x.keeyx.core.SaveWorkspace;
import java.nio.charset.StandardCharsets;

public final class SaveWorkspaceSmoke {
    public static void main(String[] args) throws Exception {
        String sourceJson = "{\"format\":\"73ml-save\",\"meta\":{\"iml_finance_v1\":\"{\\\"budget\\\":1200,\\\"unknown\\\":\\\"keep\\\"}\",\"iml_coach_v1\":\"{\\\"name\\\":\\\"Coach\\\",\\\"wallet\\\":{\\\"balance_eur\\\":300},\\\"attributes\\\":{\\\"coaching\\\":45,\\\"negotiation\\\":40,\\\"youth\\\":35,\\\"management\\\":30},\\\"extra\\\":true}\"},\"summary\":{\"team_name\":\"Club\",\"league_name\":\"League\"},\"tables\":{\"gameplayers\":{\"rows\":[[\"card-1\",0,\"{\\\"goal\\\":2,\\\"_nation_id\\\":204,\\\"assist\\\":3,\\\"games\\\":4,\\\"additional_skill_id\\\":[1,2],\\\"_iml_contract\\\":{\\\"wage\\\":200,\\\"until\\\":50,\\\"other\\\":\\\"keep\\\"},\\\"_iml_ca\\\":{\\\"ca\\\":300,\\\"pa\\\":400},\\\"parameters\\\":[0,0,0,0,0,0,0,0,0,0,0,0,0,0,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,0,0,0,0,0,0,0,0,0,25,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0],\\\"untouched\\\":\\\"yes\\\"}\"]]}}}";
        Json.Obj fixture = (Json.Obj) Json.parse(sourceJson);
        Json.Arr playerRows = fixture.obj("tables").obj("gameplayers").arr("rows");
        Json.Arr playerRow = (Json.Arr) playerRows.get(0);
        Json.Obj playerFixture = (Json.Obj) Json.parse((String) playerRow.get(2));
        playerFixture.put("_careerplan_base_parameters", Json.parse(Json.stringify(playerFixture.arr("parameters"))));
        playerRow.set(2, Json.stringify(playerFixture));
        Json.Arr secondPlayerRow = new Json.Arr(); secondPlayerRow.add("card-2"); secondPlayerRow.add(new Json.Num("0"));
        secondPlayerRow.add("{\"goal\":0,\"assist\":0,\"games\":0,\"_nation_id\":204,\"parameters\":[0,0,0,0,0,0,0,0,0,0,0,0,0,0,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,0,0,0,0,0,0,0,0,0,25,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0]}");
        playerRows.add(secondPlayerRow);
        fixture.obj("meta").put("iml_health_v1", "{\"cards\":{\"card-1\":{\"fatigue\":30,\"injury\":\"injured\",\"extra\":\"keep\"},\"card-2\":{\"fatigue\":10,\"injury\":null}}}");
        Json.Obj financeFixture = (Json.Obj) Json.parse(fixture.obj("meta").str("iml_finance_v1"));
        financeFixture.put("relationships", Json.parse("{\"players\":{\"pid1\":{\"card\":\"card-1\"},\"pid2\":{\"card\":\"card-2\"}}}"));
        fixture.obj("meta").put("iml_finance_v1", Json.stringify(financeFixture));
        fixture.obj("meta").put("iml_world_v1", "{\"season\":6,\"log\":[{\"event\":1}],\"retirements\":{\"old1\":true},\"left\":{\"clubZ\":true},\"sbase\":{\"clubs\":{\"clubA\":{}}},\"players\":{\"pid1\":{\"nat\":\"ARG\",\"id\":\"pid1\",\"name\":\"Test Player\",\"pos\":\"CF\",\"club\":\"clubA\",\"extra\":true},\"pid2\":{\"nat\":\"ENG\",\"id\":\"pid2\",\"name\":\"Second Player\",\"pos\":\"CF\",\"club\":\"clubA\"}},\"clubs\":{\"clubA\":{\"roster\":[\"pid1\",\"pid2\"]}}}");
        fixture.obj("meta").put("my_league_history_v1", "[{\"season\":1},{\"season\":2}]");
        fixture.obj("meta").put("my_league_history_7", "{\"season\":2,\"played\":{\"1\":{\"user_match\":{\"sim\":{\"process\":[1,2],\"extra\":\"keep\"}}}}}");
        fixture.obj("meta").put("iml_news_leagues_v1", "{\"history\":[{\"title\":\"a\"}],\"leagues\":{\"1\":{\"schedule_v2\":[1]}}}");
        fixture.obj("meta").put("iml_honors_v1", "[{\"season\":1,\"team\":\"Club\",\"trophy\":\"\",\"trophies\":[],\"top4\":false,\"unknown\":\"keep\"}]");
        fixture.obj("meta").put("iml_transfer_v1", "{\"active\":[{\"player\":\"card-1\"}]}");
        fixture.obj("meta").put("iml_training_v1", "{\"plan\":{\"days\":[\"normal\",\"recovery\",\"rest\",\"normal\",\"normal\"],\"focus\":\"balanced\",\"extra\":\"keep\"},\"extra\":true}");
        fixture.obj("summary").put("season", new Json.Num("6"));
        fixture.obj("summary").put("team", new Json.Num("1"));
        fixture.obj("summary").put("comp", new Json.Num("1"));
        for (int season : new int[]{1, 2, 3, 4}) fixture.obj("meta").put("my_league_history_" + season, "[{\"season\":" + season + "}]");
        fixture.obj("meta").put("iml_world_lg_100", "{\"competition\":100,\"clubs\":{\"1\":{\"name\":\"Current Club\"}},\"players\":{}}");
        fixture.obj("meta").put("iml_world_lg_999", "{\"competition\":999,\"clubs\":{\"2\":{\"name\":\"Unused Club\"}},\"players\":{}}");
        Json.Arr telemetryRows = new Json.Arr(); telemetryRows.add(Json.parse("[1,2,3]")); telemetryRows.add(Json.parse("[4,5,6]"));
        Json.Obj telemetryTable = new Json.Obj(); telemetryTable.put("rows", telemetryRows);
        fixture.obj("tables").put("iml_match_telemetry", telemetryTable);
        Json.Arr ratingRows = new Json.Arr();
        for (int season : new int[]{1, 3, 4, 5, 6}) {
            Json.Arr rating = new Json.Arr(); rating.add("1:1"); rating.add(new Json.Num(String.valueOf(season))); rating.add(new Json.Num("80"));
            ratingRows.add(rating);
        }
        Json.Arr otherRating = new Json.Arr(); otherRating.add("2:2"); otherRating.add(new Json.Num("6")); otherRating.add(new Json.Num("70"));
        ratingRows.add(otherRating);
        Json.Obj ratingTable = new Json.Obj(); ratingTable.put("rows", ratingRows);
        fixture.obj("tables").put("iml_player_ratings", ratingTable);
        Json.Obj squadData = (Json.Obj) Json.parse("{\"squad_data\":{\"player_list\":[{\"gameplayer_id\":{\"id\":\"card-1\"},\"uniform_number\":7},{\"gameplayer_id\":{\"id\":\"card-2\"},\"uniform_number\":10}],\"squad_gameplan\":{\"match_plan_settings\":{\"order\":[0,1]}}}}");
        Json.Arr squadRow = new Json.Arr(); squadRow.add("squad"); squadRow.add(Json.stringify(squadData));
        Json.Arr squadRows = new Json.Arr(); squadRows.add(squadRow);
        Json.Obj squadTable = new Json.Obj(); squadTable.put("rows", squadRows);
        fixture.obj("tables").put("squads", squadTable);
        Json.Obj squadFixture = (Json.Obj) Json.parse((String) squadRow.get(1));
        Json.Obj gameplanFixture = squadFixture.obj("squad_data").obj("squad_gameplan");
        Json.Arr formationList = new Json.Arr();
        Json.Obj formation = new Json.Obj();
        Json.Arr offensive = new Json.Arr();
        for (int i = 0; i < 11; i++) {
            Json.Obj point = new Json.Obj();
            point.put("role", i == 0 ? "GK" : "ST");
            point.put("position_x", new Json.Num("3"));
            point.put("position_y", new Json.Num("52"));
            point.put("keep", "unknown");
            offensive.add(point);
        }
        formation.put("formation_offensive", offensive);
        formationList.add(formation);
        gameplanFixture.put("formation", formationList);
        squadRow.set(1, Json.stringify(squadFixture));
        sourceJson = Json.stringify(fixture);
        byte[] original = SaveFile.gzip(sourceJson.getBytes(StandardCharsets.UTF_8));
        byte[] originalCopy = original.clone();
        java.util.List<SaveWorkspace.DonorLeagueSummary> donorPreview = SaveWorkspace.inspectDonorLeagues(original);
        if (donorPreview.size() < 2) throw new AssertionError("donor league preview should detect world leagues");
        boolean donorMainFound = false;
        for (SaveWorkspace.DonorLeagueSummary item : donorPreview) {
            if ("iml_world_v1".equals(item.key) && item.clubs == 1 && item.players == 2) donorMainFound = true;
        }
        if (!donorMainFound) throw new AssertionError("donor league preview counts mismatch");
        // Donor import is transactional and keeps donor bytes untouched.
        Json.Obj donorRootFixture = SaveFile.load(original);
        Json.Obj donorLeagueFixture = (Json.Obj) Json.parse(donorRootFixture.obj("meta").str("iml_world_lg_999"));
        donorLeagueFixture.obj("players").put("donor-player", Json.parse("{\"id\":\"donor-player\",\"club\":\"2\",\"card\":\"donor-card\",\"born\":\"1990-02-28\",\"until\":4,\"extra\":\"keep\"}"));
        donorRootFixture.obj("meta").put("iml_world_lg_999", Json.stringify(donorLeagueFixture));
        byte[] donorImportBytes = SaveFile.gzip(Json.stringify(donorRootFixture).getBytes(StandardCharsets.UTF_8));
        byte[] donorImportCopy = donorImportBytes.clone();
        SaveWorkspace donorImportWorkspace = SaveWorkspace.open(original);
        SaveWorkspace.ImportDonorResult donorImportResult = donorImportWorkspace.importDonorLeague(donorImportBytes, "999");
        if (donorImportResult.clubs != 1 || donorImportResult.playersCopied != 1)
            throw new AssertionError("donor import counts mismatch");
        Json.Obj donorImportedRoot = SaveFile.load(donorImportWorkspace.export());
        Json.Obj donorImportedWorld = (Json.Obj) Json.parse(donorImportedRoot.obj("meta").str("iml_world_lg_999"));
        Json.Obj importedDonorPlayer = donorImportedWorld.obj("players").obj("donor-player");
        if (importedDonorPlayer == null || !"keep".equals(importedDonorPlayer.str("extra"))
                || !"1990-02-28".equals(importedDonorPlayer.str("born")))
            throw new AssertionError("donor import failed to preserve player data");
        if (!java.util.Arrays.equals(donorImportBytes, donorImportCopy))
            throw new AssertionError("donor import modified donor bytes");
        SaveWorkspace worldSummaryWorkspace = SaveWorkspace.open(original);
        java.util.List<SaveWorkspace.WorldLeagueSummary> worldSummaries = worldSummaryWorkspace.worldLeagueSummaries();
        boolean detailedWorldFound = false;
        for (SaveWorkspace.WorldLeagueSummary worldSummary : worldSummaries) {
            if ("iml_world_v1".equals(worldSummary.key)) {
                detailedWorldFound = "6".equals(worldSummary.season) && worldSummary.logEntries == 1
                        && worldSummary.retirements == 1 && worldSummary.leftClubs == 1
                        && worldSummary.baseClubs == 1;
            }
        }
        if (!detailedWorldFound) throw new AssertionError("world league detail counters failed");

        Json.Obj duplicateRoot = SaveFile.load(original);
        Json.Arr duplicateRows = duplicateRoot.obj("tables").obj("gameplayers").arr("rows");
        Json.Arr firstPlayerRow = (Json.Arr) duplicateRows.get(0);
        Json.Obj firstPlayer = (Json.Obj) Json.parse((String) firstPlayerRow.get(2));
        firstPlayer.put("_overall", new Json.Num("95"));
        firstPlayerRow.set(2, Json.stringify(firstPlayer));
        Json.Arr duplicateRow = new Json.Arr(); duplicateRow.add("card-3"); duplicateRow.add(new Json.Num("0"));
        duplicateRow.add("{\"goal\":0,\"assist\":0,\"games\":0,\"_overall\":90,\"parameters\":[0,0,0,0,0,0,0,0,0,0,0,0,0,0,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,40,0,0,0,0,0,0,0,0,0,25,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0]}");
        duplicateRows.add(duplicateRow);
        Json.Obj duplicateWorld = (Json.Obj) Json.parse(duplicateRoot.obj("meta").str("iml_world_v1"));
        duplicateWorld.obj("players").put("pid3", Json.parse("{\"card\":\"card-3\",\"name\":\"Test Player\",\"club\":\"clubA\"}"));
        duplicateWorld.obj("clubs").obj("clubA").arr("roster").add("pid3");
        duplicateRoot.obj("meta").put("iml_world_v1", Json.stringify(duplicateWorld));
        Json.Obj duplicateFinance = (Json.Obj) Json.parse(duplicateRoot.obj("meta").str("iml_finance_v1"));
        duplicateFinance.obj("relationships").obj("players").put("pid3", Json.parse("{\"card\":\"card-3\"}"));
        duplicateRoot.obj("meta").put("iml_finance_v1", Json.stringify(duplicateFinance));
        byte[] duplicateSource = SaveFile.gzip(Json.stringify(duplicateRoot).getBytes(StandardCharsets.UTF_8));
        byte[] duplicateCopy = duplicateSource.clone();
        SaveWorkspace duplicateWorkspace = SaveWorkspace.open(duplicateSource);
        java.util.List<SaveWorkspace.DuplicatePlayerGroup> duplicateGroups = duplicateWorkspace.duplicatePlayerGroups();
        if (duplicateGroups.size() != 1 || duplicateGroups.get(0).keepIndex != 0
                || duplicateGroups.get(0).removeIndexes.size() != 1)
            throw new AssertionError("duplicate player detection or best-card selection failed");
        if (duplicateWorkspace.dedupePlayers() != 1 || duplicateWorkspace.playerCount() != 2)
            throw new AssertionError("duplicate player removal failed");
        Json.Obj dedupedSave = SaveFile.load(duplicateWorkspace.export());
        Json.Obj dedupedWorld = (Json.Obj) Json.parse(dedupedSave.obj("meta").str("iml_world_v1"));
        if (dedupedWorld.obj("players").get("pid3") != null
                || dedupedWorld.obj("clubs").obj("clubA").arr("roster").a.contains("pid3"))
            throw new AssertionError("duplicate world record or club roster was not removed");
        Json.Obj dedupedFinance = (Json.Obj) Json.parse(dedupedSave.obj("meta").str("iml_finance_v1"));
        if (dedupedFinance.obj("relationships").obj("players").get("pid3") != null)
            throw new AssertionError("duplicate finance relationship was not removed");
        if (!java.util.Arrays.equals(duplicateSource, duplicateCopy))
            throw new AssertionError("dedupe modified source bytes");

        SaveWorkspace rawWorkspace = SaveWorkspace.open(original);
        java.util.List<String> rawOptions = rawWorkspace.jsonEditorOptions();
        if (!rawOptions.contains("summary") || !rawOptions.contains("m:iml_finance_v1")
                || !rawOptions.contains("t:gameplayers")) throw new AssertionError("raw JSON editor options missing");
        Json.Obj financeRaw = (Json.Obj) Json.parse(rawWorkspace.readJsonEditorValue("m:iml_finance_v1"));
        financeRaw.put("budget", new Json.Num("777"));
        rawWorkspace.applyJsonEditorValue("m:iml_finance_v1", Json.stringify(financeRaw));
        rawWorkspace.applyJsonEditorValue("summary", "{\"team_name\":\"New Club\",\"league_name\":\"League\",\"season\":6,\"team\":1,\"comp\":1}");
        boolean invalidRawRejected = false;
        try { rawWorkspace.applyJsonEditorValue("m:iml_finance_v1", "{bad json"); }
        catch (java.io.IOException expected) { invalidRawRejected = true; }
        if (!invalidRawRejected) throw new AssertionError("invalid raw JSON should be rejected");
        boolean invalidPlayersTableRejected = false;
        try { rawWorkspace.applyJsonEditorValue("t:gameplayers", "{\"rows\":[[1]]}"); }
        catch (java.io.IOException expected) { invalidPlayersTableRejected = true; }
        if (!invalidPlayersTableRejected) throw new AssertionError("malformed gameplayers table should be rejected");
        boolean invalidPlayerPayloadRejected = false;
        try { rawWorkspace.applyJsonEditorValue("t:gameplayers", "{\"rows\":[[1,0,\"[]\"]]}"); }
        catch (java.io.IOException expected) { invalidPlayerPayloadRejected = true; }
        if (!invalidPlayerPayloadRejected) throw new AssertionError("non-object player payload should be rejected");
        Json.Obj rawSaved = SaveFile.load(rawWorkspace.export());
        Json.Obj rawFinanceSaved = (Json.Obj) Json.parse(rawSaved.obj("meta").str("iml_finance_v1"));
        if (((Json.Num)rawFinanceSaved.get("budget")).d() != 777 || !"keep".equals(rawFinanceSaved.str("unknown"))
                || !"New Club".equals(rawSaved.obj("summary").str("team_name")))
            throw new AssertionError("raw JSON apply failed or removed unknown data");

        SaveWorkspace deleteWithWorld = SaveWorkspace.open(original);
        deleteWithWorld.removePlayer(0, false);
        Json.Obj deletedSave = SaveFile.load(deleteWithWorld.export());
        if (deletedSave.obj("tables").obj("gameplayers").arr("rows").size() != 1)
            throw new AssertionError("player row was not removed");
        Json.Obj deletedWorld = (Json.Obj) Json.parse(deletedSave.obj("meta").str("iml_world_v1"));
        if (deletedWorld.obj("players").get("pid1") != null)
            throw new AssertionError("world player record should be removed");
        Json.Arr deletedRoster = deletedWorld.obj("clubs").obj("clubA").arr("roster");
        if (deletedRoster.size() != 1 || !"pid2".equals(String.valueOf(deletedRoster.get(0))))
            throw new AssertionError("club roster reference was not removed");
        Json.Obj deletedFinance = (Json.Obj) Json.parse(deletedSave.obj("meta").str("iml_finance_v1"));
        if (deletedFinance.obj("relationships").obj("players").get("pid1") != null)
            throw new AssertionError("finance relationship should be removed");
        Json.Obj deletedHealth = (Json.Obj) Json.parse(deletedSave.obj("meta").str("iml_health_v1"));
        if (deletedHealth.obj("cards").get("card-1") != null)
            throw new AssertionError("player health record should be removed");

        SaveWorkspace compact = SaveWorkspace.open(original);
        SaveWorkspace.CompactResult compactResult = compact.compactSave("micro");
        if (compactResult.historiesRemoved != 3 || compactResult.ratingsRemoved != 5
                || compactResult.telemetryRemoved != 2 || compactResult.newsRemoved != 1
                || compactResult.worldsRemoved != 1) throw new AssertionError("micro compaction counts mismatch");
        Json.Obj compactSave = SaveFile.load(compact.export());
        Json.Obj compactMeta = compactSave.obj("meta");
        if (compactMeta.has("my_league_history_1") || compactMeta.has("my_league_history_2")
                || compactMeta.has("my_league_history_3") || !compactMeta.has("my_league_history_4")
                || !compactMeta.has("my_league_history_7"))
            throw new AssertionError("micro compaction history retention mismatch");
        if (!compactMeta.has("iml_world_lg_100") || compactMeta.has("iml_world_lg_999"))
            throw new AssertionError("micro compaction world preservation mismatch");
        if (compactMeta.has("iml_news_leagues_v1")
                || compactSave.obj("tables").obj("iml_match_telemetry").arr("rows").size() != 0)
            throw new AssertionError("micro compaction telemetry/news mismatch");
        Json.Arr compactRatingRows = compactSave.obj("tables").obj("iml_player_ratings").arr("rows");
        if (compactRatingRows.size() != 1 || !"1:1".equals(String.valueOf(((Json.Arr)compactRatingRows.get(0)).get(0))))
            throw new AssertionError("micro compaction rating scope mismatch");
        if (!compactMeta.has("iml_honors_v1") || !compactMeta.has("iml_transfer_v1"))
            throw new AssertionError("micro compaction should preserve honors and transfer data");

        SaveWorkspace squadWorkspace = SaveWorkspace.open(original);
        if (squadWorkspace.squadMembers().size() != 2 || squadWorkspace.squadMembers().get(0).slot != 0)
            throw new AssertionError("squad list/formation slot read failed");
        squadWorkspace.setSquadSlot(0, 1);
        if (squadWorkspace.squadMembers().get(0).slot != 1 || squadWorkspace.squadMembers().get(1).slot != 0)
            throw new AssertionError("occupied squad slot should swap without collision");
        squadWorkspace.setSquadSlot(0, 255);
        if (squadWorkspace.squadMembers().get(0).slot != 255)
            throw new AssertionError("reserve slot assignment failed");
        squadWorkspace.setSquadSlot(0, 0);
        if (squadWorkspace.squadMembers().get(0).slot != 0 || squadWorkspace.squadMembers().get(1).slot != 255)
            throw new AssertionError("squad slot restoration failed");
        squadWorkspace.removePlayerFromSquad(0);
        if (squadWorkspace.squadMembers().size() != 1 || squadWorkspace.playerCount() != 2)
            throw new AssertionError("removing from squad should not remove the player from save");
        squadWorkspace.addPlayerToSquad(0);
        if (squadWorkspace.squadMembers().size() != 2)
            throw new AssertionError("adding player to squad failed");
        boolean addedCardFound = false;
        for (SaveWorkspace.SquadMember member : squadWorkspace.squadMembers())
            if ("card-1".equals(member.cardId) && member.uniformNumber == 1) addedCardFound = true;
        if (!addedCardFound) throw new AssertionError("new squad player should receive an available shirt number");

        SaveWorkspace lightCompact = SaveWorkspace.open(original);
        SaveWorkspace.CompactResult lightResult = lightCompact.compactSave("ringan");
        if (lightResult.historiesRemoved != 0 || lightResult.ratingsRemoved != 1
                || lightResult.telemetryRemoved != 0 || lightResult.newsRemoved != 0
                || lightResult.worldsRemoved != 0) throw new AssertionError("light compaction mismatch");

        SaveWorkspace miniCompact = SaveWorkspace.open(original);
        SaveWorkspace.CompactResult miniResult = miniCompact.compactSave("mini");
        if (miniResult.historiesRemoved != 3 || miniResult.ratingsRemoved != 4
                || miniResult.telemetryRemoved != 0 || miniResult.newsRemoved != 0
                || miniResult.worldsRemoved != 0) throw new AssertionError("mini compaction mismatch");

        SaveWorkspace maxCompact = SaveWorkspace.open(original);
        SaveWorkspace.CompactResult maxResult = maxCompact.compactSave("maks");
        if (maxResult.historiesRemoved != 5 || maxResult.ratingsRemoved != 5
                || maxResult.telemetryRemoved != 2 || maxResult.newsRemoved != 1
                || maxResult.worldsRemoved != 1) throw new AssertionError("max compaction mismatch");

        SaveWorkspace archive = SaveWorkspace.open(original);
        SaveWorkspace.ArchiveReport archiveReport = archive.archiveReport();
        if (archiveReport.count != 6) throw new AssertionError("archive report count mismatch: " + archiveReport.count);
        if (archive.cleanArchive() != 6) throw new AssertionError("archive clean count mismatch");
        Json.Obj archiveSaved = SaveFile.load(archive.export());
        Json.Obj archiveMeta = archiveSaved.obj("meta");
        if (!"[]".equals(archiveMeta.str("my_league_history_v1"))) throw new AssertionError("season history was not cleared");
        Json.Obj news = (Json.Obj) Json.parse(archiveMeta.str("iml_news_leagues_v1"));
        if (news.arr("history").size() != 0 || news.obj("leagues") == null)
            throw new AssertionError("news history was not cleared without preserving league data");
        if (!archiveMeta.has("iml_honors_v1") || !archiveMeta.has("iml_transfer_v1"))
            throw new AssertionError("honors or active transfer data should be preserved");
        Json.Obj seasonHistory = (Json.Obj) Json.parse(archiveMeta.str("my_league_history_7"));
        Json.Obj sim = seasonHistory.obj("played").obj("1").obj("user_match").obj("sim");
        if (sim.has("process") || !"keep".equals(sim.str("extra"))) throw new AssertionError("simulation process cleanup failed");
        Json.Arr compactedRatings = archiveSaved.obj("tables").obj("iml_player_ratings").arr("rows");
        if (compactedRatings.size() != 4) throw new AssertionError("old player ratings were not trimmed");
        if (!java.util.Arrays.equals(original, originalCopy)) throw new AssertionError("archive cleanup changed source bytes");

        SaveWorkspace deleteKeepWorld = SaveWorkspace.open(original);
        deleteKeepWorld.removePlayer(0, true);
        Json.Obj keptSave = SaveFile.load(deleteKeepWorld.export());
        Json.Obj keptWorld = (Json.Obj) Json.parse(keptSave.obj("meta").str("iml_world_v1"));
        if (keptWorld.obj("players").get("pid1") == null)
            throw new AssertionError("world player record should remain when requested");
        Json.Obj keptFinance = (Json.Obj) Json.parse(keptSave.obj("meta").str("iml_finance_v1"));
        if (keptFinance.obj("relationships").obj("players").get("pid1") == null)
            throw new AssertionError("finance relationship should remain when requested");
        if (!java.util.Arrays.equals(original, originalCopy))
            throw new AssertionError("removePlayer must not modify source bytes");

        // Atomic same-world club transfer: both squads and club metadata swap, source stays untouched.
        Json.Obj transferRoot = (Json.Obj) Json.parse(Json.stringify(fixture));
        Json.Obj transferSummary = transferRoot.obj("summary");
        transferSummary.put("team", new Json.Num("1"));
        transferSummary.put("comp", new Json.Num("10"));
        transferSummary.put("finished", Boolean.FALSE);
        Json.Obj transferWorld = (Json.Obj) Json.parse("{\"competition\":10,\"clubs\":{\"1\":{\"name\":\"Old Club\",\"budget\":100,\"payroll\":20,\"extra\":\"preserve\"},\"2\":{\"name\":\"New Club\",\"budget\":250,\"payroll\":35}},\"players\":{\"p1\":{\"club\":1,\"extra\":true},\"p2\":{\"club\":2}}}");
        transferRoot.obj("meta").put("iml_world_v1", Json.stringify(transferWorld));
        transferRoot.obj("meta").put("my_league_state_v1", "{\"team_id\":1,\"competition_id\":10,\"fixture\":1,\"schedule_v2\":[{\"match_list\":[{\"home_team_id\":1,\"away_team_id\":2,\"home_goals\":0,\"away_goals\":0}]}],\"played\":{}}");
        transferRoot.obj("meta").put("iml_coach_v1", "{\"employment\":{\"club\":1},\"unknown\":\"keep\"}");
        byte[] transferSource = SaveFile.gzip(Json.stringify(transferRoot).getBytes(StandardCharsets.UTF_8));
        byte[] transferSourceCopy = transferSource.clone();
        SaveWorkspace transferWorkspace = SaveWorkspace.open(transferSource);
        SaveWorkspace.TransferResult transferResult = transferWorkspace.transferClubInMainWorld("2", false);
        if (transferResult.movedPlayers != 1 || transferResult.receivedPlayers != 1)
            throw new AssertionError("transfer player counts mismatch");
        Json.Obj transferSaved = SaveFile.load(transferWorkspace.export());
        Json.Obj swappedWorld = (Json.Obj) Json.parse(transferSaved.obj("meta").str("iml_world_v1"));
        if (((Json.Num) swappedWorld.obj("players").obj("p1").get("club")).d() != 2
                || ((Json.Num) swappedWorld.obj("players").obj("p2").get("club")).d() != 1
                || ((Json.Num) swappedWorld.obj("clubs").obj("1").get("budget")).d() != 250
                || !"preserve".equals(swappedWorld.obj("clubs").obj("1").str("extra")))
            throw new AssertionError("transfer did not swap squad/club data while preserving unknown fields");
        if (((Json.Num) transferSaved.obj("summary").get("team")).d() != 2
                || ((Json.Num) ((Json.Obj) Json.parse(transferSaved.obj("meta").str("my_league_state_v1"))).get("team_id")).d() != 2
                || ((Json.Num) ((Json.Obj) Json.parse(transferSaved.obj("meta").str("iml_coach_v1"))).obj("employment").get("club")).d() != 2)
            throw new AssertionError("transfer did not update save identity and coach employment");
        if (!java.util.Arrays.equals(transferSource, transferSourceCopy))
            throw new AssertionError("transfer modified source bytes");

        SaveWorkspace w = SaveWorkspace.open(original);
        if (w.isDirty()) throw new AssertionError("opening must not mark dirty");
        java.util.List<SaveWorkspace.FormationSlot> formationSlots = w.formationSlots();
        if (formationSlots.size() != 11 || formationSlots.get(0).x != 3 || formationSlots.get(0).y != 52)
            throw new AssertionError("formation coordinates were not read");
        w.setFormationPosition(0, 2.5, 61);
        Json.Obj formationSaved = SaveFile.load(w.export());
        Json.Arr savedSquadRows = formationSaved.obj("tables").obj("squads").arr("rows");
        Json.Arr formationSquadRow = (Json.Arr) savedSquadRows.get(0);
        Json.Obj formationSavedSquad = (Json.Obj) Json.parse((String) formationSquadRow.get(1));
        Json.Obj savedPoint = (Json.Obj) formationSavedSquad.obj("squad_data").obj("squad_gameplan")
                .arr("formation").get(0);
        Json.Obj savedFirstPoint = (Json.Obj) savedPoint.arr("formation_offensive").get(0);
        if (((Json.Num) savedFirstPoint.get("position_x")).d() != 2.5
                || ((Json.Num) savedFirstPoint.get("position_y")).d() != 61
                || !"unknown".equals(savedFirstPoint.get("keep")))
            throw new AssertionError("formation update failed or unknown field was lost");
        w.setFormationRole(0, "CB");
        Json.Obj roleSaved = SaveFile.load(w.export());
        Json.Arr roleSquadRows = roleSaved.obj("tables").obj("squads").arr("rows");
        Json.Obj roleSquad = (Json.Obj) Json.parse((String) ((Json.Arr) roleSquadRows.get(0)).get(1));
        Json.Obj roleFormation = (Json.Obj) roleSquad.obj("squad_data").obj("squad_gameplan").arr("formation").get(0);
        Json.Obj rolePoint = (Json.Obj) roleFormation.arr("formation_offensive").get(0);
        if (!"CB".equals(rolePoint.str("role")) || !"unknown".equals(rolePoint.str("keep")))
            throw new AssertionError("formation role update failed or unknown field was lost");
        boolean invalidRoleRejected = false;
        try { w.setFormationRole(0, "ST"); } catch (java.io.IOException expected) { invalidRoleRejected = true; }
        if (!invalidRoleRejected) throw new AssertionError("unsupported formation role was accepted");
        boolean invalidFormationRejected = false;
        try { w.setFormationPosition(0, 9, 50); } catch (java.io.IOException expected) { invalidFormationRejected = true; }
        if (!invalidFormationRejected) throw new AssertionError("invalid formation coordinate was accepted");
        w.setPlayerStat(0, "goal", 12);
        w.setPlayerNationId(0, 236);
        if (w.playerPlayStyle(0, 0) != 0) throw new AssertionError("missing play style should default to zero");
        w.setPlayerPlayStyle(0, 0, 7);
        w.setPlayerPlayStyle(0, 1, 28);
        boolean invalidPlayStyleRejected = false;
        try { w.setPlayerPlayStyle(0, 0, 28); } catch (java.io.IOException expected) { invalidPlayStyleRejected = true; }
        if (!invalidPlayStyleRejected) throw new AssertionError("invalid attack play style should be rejected");
        if (w.worldLeagueSummaries().size() < 1) throw new AssertionError("world league summary missing");
        java.util.List<SaveWorkspace.WorldClubSummary> worldClubs = w.worldClubSummaries("iml_world_v1");
        if (worldClubs.size() != 1 || !"clubA".equals(worldClubs.get(0).clubId)
                || worldClubs.get(0).players != 2) throw new AssertionError("world club detail summary mismatch");
        if (!w.worldClubSummaries("invalid-key").isEmpty()) throw new AssertionError("invalid world key should be ignored");
        if (w.historySummaries().size() != 3) throw new AssertionError("history/trophy summary missing");
        boolean honorsFound = false;
        for (SaveWorkspace.HistorySummary h : w.historySummaries()) if ("iml_honors_v1".equals(h.key)) honorsFound = true;
        if (!honorsFound) throw new AssertionError("honors summary missing");
        java.util.List<SaveWorkspace.HonorSeason> honorRows = w.honorSeasons();
        if (honorRows.size() != 1 || !"1".equals(honorRows.get(0).season))
            throw new AssertionError("honor season listing failed");
        w.toggleHonor("1", "league");
        w.toggleHonor("1", "scorer");
        w.toggleHonor("1", "top4");
        Json.Obj honorExport = SaveFile.load(w.export());
        Json.Arr editedHonors = (Json.Arr) Json.parse(honorExport.obj("meta").str("iml_honors_v1"));
        Json.Obj editedHonor = (Json.Obj) editedHonors.get(0);
        if (!Boolean.TRUE.equals(editedHonor.get("is_champion")) || !Boolean.TRUE.equals(editedHonor.get("top4"))
                || !"keep".equals(editedHonor.str("unknown")))
            throw new AssertionError("honor trophy edit or unknown field preservation failed");
        boolean invalidHonorRejected = false;
        try { w.toggleHonor("1", "ucl"); } catch (java.io.IOException expected) { invalidHonorRejected = true; }
        if (!invalidHonorRejected) throw new AssertionError("unsupported European trophy toggle should be rejected");
        if (!"Test Player".equals(w.playerName(0))) throw new AssertionError("player name scan failed");
        if (w.playerNationId(0) != 236) throw new AssertionError("player nation id patch failed");
        if (w.playerJerseyNumber(0) != 7) throw new AssertionError("shirt number read failed");
        w.setPlayerJerseyNumber(0, 10);
        if (w.playerJerseyNumber(0) != 10) throw new AssertionError("shirt number update failed");
        w.setPlayerCaPa(0, 500, 700);
        w.setPlayerAge(0, 28);
        w.setPlayerWage(0, 500);
        w.setPlayerContractUntil(0, 60);
        w.setAdditionalSkillSlot(0, 1, 3);
        boolean duplicateRejected = false;
        try { w.setAdditionalSkillSlot(0, 1, 1); } catch (java.io.IOException expected) { duplicateRejected = true; }
        if (!duplicateRejected) throw new AssertionError("duplicate skill should be rejected");
        boolean invalidSkillRejected = false;
        try { w.setAdditionalSkillSlot(0, 1, 75); } catch (java.io.IOException expected) { invalidSkillRejected = true; }
        if (!invalidSkillRejected) throw new AssertionError("out-of-range skill should be rejected");
        boolean fractionalStatRejected = false;
        try { w.setPlayerStat(0, "goal", 2.5); } catch (java.io.IOException expected) { fractionalStatRejected = true; }
        if (!fractionalStatRejected) throw new AssertionError("fractional stat should be rejected");
        boolean invalidCaRejected = false;
        try { w.setPlayerCaPa(0, 600, 500); } catch (java.io.IOException expected) { invalidCaRejected = true; }
        if (!invalidCaRejected) throw new AssertionError("PA below CA should be rejected");
        w.setAdditionalSkillSlot(0, 0, 0);
        w.setNativeSkill(0, "oneTouchPass", true);
        w.setNativeSkill(0, "shadowHunt", true);
        if (!w.nativeSkills(0).contains("oneTouchPass") || !w.nativeSkills(0).contains("shadowHunt")) throw new AssertionError("native skill list patch failed");
        w.setNativeSkill(0, "oneTouchPass", false);
        if (!w.healPlayer(0)) throw new AssertionError("healPlayer should change the selected player");
        if (w.healAllPlayers() != 1) throw new AssertionError("healAllPlayers should heal the remaining player state");
        w.setPlayerParameter(0, 14, 99);
        w.setPlayerParameter(0, 33, 6);
        boolean invalidFormRejected = false;
        try { w.setPlayerParameter(0, 33, 9); } catch (java.io.IOException expected) { invalidFormRejected = true; }
        if (!invalidFormRejected) throw new AssertionError("form value above 8 should be rejected");
        w.setPlayerHeight(0, 190);
        w.setPlayerWeight(0, 80);
        w.setPlayerFoot(0, 1);
        if (w.playerHeight(0) != 190 || w.playerWeight(0) != 80 || w.playerFoot(0) != 1) throw new AssertionError("physical player fields failed");
        w.setPlayerParameter(0, 0, 12);
        if (w.playerParameter(0, 1) != 2) throw new AssertionError("primary position proficiency should be set");
        w.setPlayerParameter(0, 1, 1);
        w.setFinanceBudget(9000);
        w.setCoachWallet(500);
        w.setCoachName("Native Coach");
        w.setCoachAttribute("coaching", 90);
        SaveWorkspace.TrainingPlan training = w.trainingPlan();
        if (!"recovery".equals(training.days[1]) || !"balanced".equals(training.focus))
            throw new AssertionError("training plan read failed");
        w.setTrainingPlan(new String[]{"normal", "rest", "recovery", "normal", "rest"}, "attack");
        if (!java.util.Arrays.equals(original, originalCopy)) throw new AssertionError("source bytes changed");
        if (!w.isDirty()) throw new AssertionError("edits should mark dirty");
        Json.Obj saved = SaveFile.load(w.export());
        Json.Obj tables = saved.obj("tables");
        Json.Arr row = tables.obj("gameplayers").arr("rows");
        Json.Obj player = (Json.Obj) Json.parse((String)((Json.Arr)row.get(0)).get(2));
        if (((Json.Num)player.get("goal")).d() != 12 || !"yes".equals(player.str("untouched"))) throw new AssertionError("player patch failed");
        if (((Json.Num)player.arr("play_style").get(0)).d() != 7
                || ((Json.Num)player.arr("play_style").get(1)).d() != 28
                || ((Json.Num)player.arr("parameters").get(61)).d() != 7
                || ((Json.Num)player.arr("parameters").get(62)).d() != 28
                || ((Json.Num)player.arr("_careerplan_base_parameters").get(61)).d() != 7
                || ((Json.Num)player.arr("_careerplan_base_parameters").get(62)).d() != 28)
            throw new AssertionError("play style patch or parameter synchronization failed");
        if (((Json.Num)player.obj("_iml_ca").get("ca")).d() != 500 || ((Json.Num)player.obj("_iml_ca").get("pa")).d() != 700) throw new AssertionError("CA/PA patch failed");
        if (((Json.Num)player.obj("_iml_contract").get("wage")).d() != 500 || ((Json.Num)player.obj("_iml_contract").get("until")).d() != 60 || !"keep".equals(player.obj("_iml_contract").str("other"))) throw new AssertionError("contract patch failed");
        if (w.playerAge(0) != 28) throw new AssertionError("age calculation failed");
        if (((Json.Num)player.arr("parameters").get(14)).d() != 99
                || ((Json.Num)player.arr("_careerplan_base_parameters").get(14)).d() != 99
                || ((Json.Num)player.arr("parameters").get(33)).d() != 6
                || ((Json.Num)player.arr("_careerplan_base_parameters").get(33)).d() != 6) throw new AssertionError("attribute/base patch failed");
        if (((Json.Num)player.arr("parameters").get(82)).d() != 0
                || ((Json.Num)player.arr("parameters").get(89)).d() != 1
                || ((Json.Num)player.arr("_careerplan_base_parameters").get(82)).d() != 0
                || ((Json.Num)player.arr("_careerplan_base_parameters").get(89)).d() != 1) throw new AssertionError("native skill flags mismatch");
        if (w.additionalSkills(0).length != 1 || w.additionalSkills(0)[0] != 3
                || ((Json.Num)player.arr("additional_skill_id").get(0)).d() != 3) throw new AssertionError("additional skill patch failed");
        if (((Json.Num)player.arr("parameters").get(0)).d() != 12 || ((Json.Num)player.arr("parameters").get(1)).d() != 1
                || ((Json.Num)player.arr("parameters").get(1)).d() == 2) throw new AssertionError("position patch failed");
        Json.Obj finance = (Json.Obj) Json.parse(saved.obj("meta").str("iml_finance_v1"));
        if (((Json.Num)finance.get("budget")).d() != 9000 || !"keep".equals(finance.str("unknown"))) throw new AssertionError("finance patch failed");
        Json.Arr squadRowsSaved = saved.obj("tables").obj("squads").arr("rows");
        Json.Arr savedSquadRow = (Json.Arr) squadRowsSaved.get(0);
        Json.Obj savedSquad = (Json.Obj) Json.parse((String) savedSquadRow.get(1));
        Json.Arr savedPlayerList = savedSquad.obj("squad_data").arr("player_list");
        if (((Json.Num)((Json.Obj)savedPlayerList.get(1)).get("uniform_number")).d() != 7) throw new AssertionError("shirt number swap failed");
        Json.Obj world = (Json.Obj) Json.parse(saved.obj("meta").str("iml_world_v1"));
        if (!"ESP".equals(world.obj("players").obj("pid1").str("nat"))) throw new AssertionError("world nationality sync failed");
        Json.Obj health = (Json.Obj) Json.parse(saved.obj("meta").str("iml_health_v1"));
        Json.Obj healed = health.obj("cards").obj("card-1");
        if (((Json.Num)healed.get("fatigue")).d() != 0 || healed.get("injury") != Json.NULL
                || !"keep".equals(healed.str("extra"))) throw new AssertionError("health patch failed");
        Json.Obj healedSecond = health.obj("cards").obj("card-2");
        if (((Json.Num)healedSecond.get("fatigue")).d() != 0) throw new AssertionError("heal all patch failed");
        Json.Obj trainingSaved = (Json.Obj) Json.parse(saved.obj("meta").str("iml_training_v1"));
        if (!"attack".equals(trainingSaved.obj("plan").str("focus"))
                || !"keep".equals(trainingSaved.obj("plan").str("extra"))
                || !Boolean.TRUE.equals(trainingSaved.get("extra"))
                || !"rest".equals(trainingSaved.obj("plan").arr("days").get(1)))
            throw new AssertionError("training plan patch failed or removed unknown fields");
        Json.Obj coach = (Json.Obj) Json.parse(saved.obj("meta").str("iml_coach_v1"));
        if (!"Native Coach".equals(coach.str("name")) || ((Json.Num)coach.obj("wallet").get("balance_eur")).d() != 500
                || !Boolean.TRUE.equals(coach.get("extra"))) throw new AssertionError("coach patch failed");
        w.markExported();
        if (w.isDirty()) throw new AssertionError("successful export should clear dirty state");
        if (!"Double Touch".equals(com.x.keeyx.core.SkillCatalog.name(1))
                || !"Steamroller".equals(com.x.keeyx.core.SkillCatalog.name(74))) throw new AssertionError("skill catalog mismatch");
        if (com.x.keeyx.core.NativeSkillCatalog.all().length != 64) throw new AssertionError("native skill map count mismatch");
        if (com.x.keeyx.core.NationalityCatalog.all().length != 55
                || !"ESP".equals(com.x.keeyx.core.NationalityCatalog.get(236).code)) throw new AssertionError("nationality catalog mismatch");
        com.x.keeyx.core.CardCatalog.Card haaland = com.x.keeyx.core.CardCatalog.get("89138556701095");
        if (haaland == null || !"Erling Haaland".equals(haaland.name) || !haaland.label.startsWith("Big Time")) throw new AssertionError("card catalog mismatch");
        System.out.println("SaveWorkspace smoke test: PASS (source unchanged; unknown fields preserved; skill catalog intact)");
    }
}
