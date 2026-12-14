package shipeditor.parsing.loading;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import shipeditor.representation.weapon.WeaponSpecFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class WeaponSpecMalformedInputTest {
    @Test
    void rejectsMissingArraySeparatorWithoutInventingValues(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("weapon.wpn");
        Files.writeString(file, "{\"id\":\"test\",\"turretAngleOffsets\":[0, 5-7, 7]}");
        assertNull(JsonSpecLoader.parseCorrectableJSON(file.toFile(), WeaponSpecFile.class));

        Files.writeString(file, "{\"id\":\"test\",\"turretAngleOffsets\":[0, 5, -7, 7]}");
        assertNotNull(JsonSpecLoader.parseCorrectableJSON(file.toFile(), WeaponSpecFile.class));
    }
}
