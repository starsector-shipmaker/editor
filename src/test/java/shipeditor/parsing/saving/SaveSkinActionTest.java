package shipeditor.parsing.saving;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.io.TempDir;
import shipeditor.components.datafiles.entities.HullmodCSVEntry;
import shipeditor.components.datafiles.entities.WingCSVEntry;
import shipeditor.components.datafiles.entities.WeaponCSVEntry;
import shipeditor.components.viewer.entities.engine.EngineDataOverride;
import shipeditor.components.viewer.entities.weapon.WeaponSlotOverride;
import shipeditor.components.viewer.layers.ship.data.ShipSkin;
import shipeditor.parsing.FileUtilities;
import shipeditor.representation.ship.EngineSlot;
import shipeditor.representation.weapon.WeaponEnums.WeaponType;
import shipeditor.representation.weapon.WeaponSlot;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SaveSkinActionTest {
    @TempDir
    Path directory;

    @AfterEach
    void clearRepositoryCaches() {
        shipeditor.persistence.SettingsManager.getGameData().reset();
    }

    @Test
    void invalidExistingSkinIsNotOverwritten() throws Exception {
        Path file = directory.resolve("broken.skin");
        String original = "{ broken";
        Files.writeString(file, original);
        ShipSkin skin = new ShipSkin.Builder().withSkinHullId("broken").withHullName("New").build();
        assertThrows(java.io.IOException.class, () -> SaveSkinAction.writeSkin(file, skin));
        assertEquals(original, Files.readString(file));
    }

    @Test
    void preservesOtherFieldsWhileSavingSkinTabs() throws Exception {
        Path file = directory.resolve("frigate.skin");
        Files.writeString(file, """
                { "baseHullId":"frigate", "skinHullId":"frigate_custom", "hullName":"Old",
                  "customField":{"kept":true}, "removeBuiltInMods":["unknown_mod"],
                  "builtInWeapons":{"WS 099":"unknown_weapon"},
                  "weaponSlotChanges":{"WS 001":{"type":"BALLISTIC","renderOrderMod":2,"custom":17}},
                  "engineSlotChanges":{"0":{"angle":10,"customEngine":true}} }
                """);
        WeaponSlot slot = new WeaponSlot();
        slot.setType("BALLISTIC");
        slot.setRenderOrderMod(2);
        EngineSlot engine = new EngineSlot();
        engine.setAngle(10.0);
        ShipSkin skin = new ShipSkin.Builder().withBaseHullId("frigate").withSkinHullId("frigate_custom")
                .withHullName("New name").withWeaponSlotChanges(Map.of("WS 001", slot))
                .withEngineSlotChanges(Map.of("0", engine)).build();
        assertEquals(2, skin.getWeaponSlotChanges().get("WS 001").getRenderOrderModBoxed());
        skin.setRemoveWeaponSlots(List.of("WS 002"));
        skin.setBuiltInMods(List.of(new HullmodCSVEntry(Map.of("id", "mod_a"), null, null)));
        skin.setBuiltInWings(List.of(new WingCSVEntry(Map.of("id", "wing_a"), null, null)));
        skin.setBuiltInWeapons(Map.of("WS 002", new WeaponCSVEntry(Map.of("id", "weapon_a"), null, null)));
        skin.setWeaponSlotChanges(Map.of("WS 001", WeaponSlotOverride.builder().slotID("WS 001")
                .weaponType(WeaponType.ENERGY).renderOrderMod(3).build()));
        skin.setEngineSlotChanges(Map.of(0, EngineDataOverride.builder().index(0).angle(45.0).build()));

        SaveSkinAction.writeSkin(file, skin);
        JsonNode root = FileUtilities.getConfigured().readTree(file.toFile());
        assertEquals("New name", root.path("hullName").asText());
        assertTrue(root.path("customField").path("kept").asBoolean());
        assertEquals("unknown_mod", root.path("removeBuiltInMods").get(0).asText());
        assertEquals("WS 002", root.path("removeWeaponSlots").get(0).asText());
        assertEquals("mod_a", root.path("builtInMods").get(0).asText());
        assertEquals("wing_a", root.path("builtInWings").get(0).asText());
        assertEquals("weapon_a", root.path("builtInWeapons").path("WS 002").asText());
        assertEquals("unknown_weapon", root.path("builtInWeapons").path("WS 099").asText());
        assertEquals("ENERGY", root.path("weaponSlotChanges").path("WS 001").path("type").asText());
        assertEquals(3, root.path("weaponSlotChanges").path("WS 001").path("renderOrderMod").asInt());
        assertEquals(17, root.path("weaponSlotChanges").path("WS 001").path("custom").asInt());
        assertEquals(45.0, root.path("engineSlotChanges").path("0").path("angle").asDouble());
        assertTrue(root.path("engineSlotChanges").path("0").path("customEngine").asBoolean());
        assertFalse(root.has("removeEngineSlots"));
    }
}
