package shipeditor.parsing.saving;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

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
}
