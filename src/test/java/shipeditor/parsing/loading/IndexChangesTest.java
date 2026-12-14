package shipeditor.parsing.loading;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import shipeditor.persistence.database.DatabaseQueryService;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class IndexChangesTest {
    @TempDir
    Path mod;

    @Test
    void detectsAddedChangedAndDeletedFilesRegardlessOfTimestamp() throws Exception {
        Path hulls = Files.createDirectories(mod.resolve("data/hulls"));
        Path ship = Files.writeString(hulls.resolve("ship.ship"), "{}");
        Files.setLastModifiedTime(ship, FileTime.fromMillis(1000));
        Map<String, DatabaseQueryService.FileInfo> indexed = new HashMap<>();
        assertTrue(IndexScannerTask.hasIndexChanges(mod, indexed));

        indexed.put(ship.toAbsolutePath().toString(), new DatabaseQueryService.FileInfo(1000, ""));
        assertFalse(IndexScannerTask.hasIndexChanges(mod, indexed));
        Files.setLastModifiedTime(ship, FileTime.fromMillis(500));
        assertTrue(IndexScannerTask.hasIndexChanges(mod, indexed));
        Files.setLastModifiedTime(ship, FileTime.fromMillis(1000));

        Path irrelevant = Files.writeString(hulls.resolve("other.csv"), "test");
        assertFalse(IndexScannerTask.hasIndexChanges(mod, indexed));
        Path csv = Files.writeString(hulls.resolve("ship_data.csv"), "id");
        assertTrue(IndexScannerTask.hasIndexChanges(mod, indexed));
        indexed.put(csv.toAbsolutePath().toString(), new DatabaseQueryService.FileInfo(csv.toFile().lastModified(), ""));
        assertFalse(IndexScannerTask.hasIndexChanges(mod, indexed));
        Files.delete(ship);
        assertTrue(IndexScannerTask.hasIndexChanges(mod, indexed));
        assertTrue(Files.exists(irrelevant));
    }

    @Test
    void checksTheSameSpecDirectoryAsTheScanner() throws Exception {
        Path outsideData = Files.writeString(mod.resolve("outside.ship"), "{}");
        assertTrue(IndexScannerTask.hasIndexChanges(mod, Map.of()));
        Files.createDirectories(mod.resolve("data"));
        assertFalse(IndexScannerTask.hasIndexChanges(mod, Map.of()));
        assertTrue(IndexScannerTask.fetchFilesWithExtensions(mod, java.util.Set.of("ship"))
                .get("ship").isEmpty());
        assertTrue(Files.exists(outsideData));
    }
}
