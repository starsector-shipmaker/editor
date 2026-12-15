package shipeditor.parsing.saving;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import shipeditor.components.datafiles.entities.ShipCSVEntry;
import shipeditor.parsing.loading.CsvLoader;
import shipeditor.persistence.Settings;
import shipeditor.persistence.SettingsManager;
import shipeditor.persistence.database.DatabaseManager;
import shipeditor.persistence.database.IndexedFile;
import shipeditor.representation.GameDataRepository;
import shipeditor.representation.ship.HullSpecFile;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

@ResourceLock("SettingsManager")
@ResourceLock("DatabaseManager")
class SaveCSVValidationTest {
    @Test
    void skipsCommentedRowsAndRepeatedHeaderButKeepsRealProblems() {
        Map<String, String> comment = Map.of("name", " #Torrent", "id", "dara_torrent");
        Map<String, String> active = Map.of("name", "Torrent", "id", "dara_torrent");
        Map<String, String> header = Map.of("name", "name", "id", "id");
        List<Map<String, String>> rows = List.of(header, comment, active);
        assertNull(SaveCSVAction.getValidationWarningMessage(rows, id -> true));
        assertSame(active, SaveCSVAction.findActiveRow(rows, "dara_torrent"));

        String warning = SaveCSVAction.getValidationWarningMessage(
                List.of(header, comment, active, active, Map.of("name", "Missing", "id", "missing")),
                id -> !id.equals("missing"));
        assertTrue(warning.contains("- dara_torrent"));
        assertTrue(warning.contains("- missing"));
        assertFalse(warning.contains("- id\n"));
        assertTrue(SaveCSVAction.isActiveDataRow(Map.of("name", "Ship named id", "id", "id")));
    }

    @Test
    void savesNewIndexedHullIntoMissingOrExistingShipTable(@TempDir Path directory) throws Exception {
        Path core = directory.resolve("core");
        Path coreTable = core.resolve(ShipCSVEntry.TABLE_PATH_IN_PACKAGE);
        Files.createDirectories(coreTable.getParent());
        Files.writeString(coreTable, "name,id,designation,hitpoints\n");
        Path mod = directory.resolve("mods/example");
        Files.createDirectories(mod);
        Files.writeString(mod.resolve("mod_info.json"), "{}");
        Path table = mod.resolve(ShipCSVEntry.TABLE_PATH_IN_PACKAGE);

        Settings previousSettings = SettingsManager.getSettings();
        Settings settings = SettingsManager.getMapperForSettingsFile().convertValue(
                Map.of("coreFolderPath", core.toString(), "modFolderPath", mod.getParent().toString()), Settings.class);
        GameDataRepository repository = SettingsManager.getGameData();
        Field databasePath = DatabaseManager.class.getDeclaredField("databaseFilePath");
        databasePath.setAccessible(true);
        Object previousDatabasePath = databasePath.get(null);
        SettingsManager.setSettings(settings);
        databasePath.set(null, directory.resolve("index.sqlite"));
        try {
            DatabaseManager.initializeDatabase();
            repository.reset();
            ShipCSVEntry first = indexedShip("first", "First", mod);
            assertEquals(table, first.getTableFilePath());
            assertFalse(Files.exists(table));
            SaveCSVAction.prepareShipCsvFields(first);
            assertEquals("", first.getRowData().get("hitpoints"));
            first.getRowData().put("hitpoints", "2000");
            SaveCSVAction.saveCSVEntry(first);
            assertEquals("name,id,designation,hitpoints", Files.readAllLines(table).get(0));
            assertEquals("2000", CsvLoader.reparseCSVForPath(table).get(0).get("hitpoints"));

            // Reload the target with a mod-specific column and a disabled row for the next hull.
            Files.writeString(table, "name,id,designation,hitpoints,custom\n"
                    + "First,first,,2000,preserved\n#Disabled,second,,1000,keep comment\n");
            CsvLoader.reparseCSVForPath(table);
            ShipCSVEntry second = indexedShip("second", "Second", mod);
            SaveCSVAction.prepareShipCsvFields(second);
            assertEquals("", second.getRowData().get("custom"));
            second.getRowData().put("hitpoints", "3000");
            SaveCSVAction.saveCSVEntry(second);
            second.getRowData().put("hitpoints", "3200");
            SaveCSVAction.saveCSVEntry(second);
            List<Map<String, String>> rows = CsvLoader.reparseCSVForPath(table);
            assertEquals(3, rows.size());
            assertEquals("preserved", rows.get(0).get("custom"));
            assertEquals("#Disabled", rows.get(1).get("name"));
            assertEquals("3200", SaveCSVAction.findActiveRow(rows, "second").get("hitpoints"));
        } finally {
            repository.reset();
            DatabaseManager.deleteDatabase();
            databasePath.set(null, previousDatabasePath);
            SettingsManager.setSettings(previousSettings);
        }
    }

    private static ShipCSVEntry indexedShip(String id, String name, Path mod) {
        HullSpecFile spec = new HullSpecFile();
        spec.setHullId(id);
        spec.setHullName(name);
        GameDataRepository.putSpec(spec);
        return SettingsManager.getGameData().getOrCreateShipEntry(IndexedFile.builder()
                .modId(mod.getFileName().toString()).entityId(id).entityName(name).fileName(id + ".ship").build());
    }
}
