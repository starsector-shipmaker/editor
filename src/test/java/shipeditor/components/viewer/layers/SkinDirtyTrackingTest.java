package shipeditor.components.viewer.layers;

import org.junit.jupiter.api.Test;
import shipeditor.components.viewer.layers.ship.ShipLayer;
import shipeditor.components.viewer.layers.ship.data.ShipSkin;
import shipeditor.components.viewer.layers.ship.data.ShipVariant;

import static org.junit.jupiter.api.Assertions.*;

class SkinDirtyTrackingTest {
    @Test
    void csvRowsAreTrackedIndependentlyForTheSameFile() {
        LayerManager manager = new LayerManager();
        var first = new shipeditor.components.datafiles.entities.ShipCSVEntry(
                new java.util.HashMap<>(java.util.Map.of("id", "first")), null,
                java.nio.file.Path.of("mod"), "ship_data.csv", java.nio.file.Path.of("mod/data/hulls/ship_data.csv"));
        var second = new shipeditor.components.datafiles.entities.ShipCSVEntry(
                new java.util.HashMap<>(java.util.Map.of("id", "second")), null,
                java.nio.file.Path.of("mod"), "ship_data.csv", java.nio.file.Path.of("mod/data/hulls/ship_data.csv"));
        manager.markCsvUnsaved(first);
        manager.markCsvUnsaved(second);
        manager.markCsvSaved(first);
        assertEquals(java.util.List.of(second), manager.getDirtyCsvEntries());
    }

    @Test
    void projectileChangesRemainDirtyUntilSaved() {
        LayerManager manager = new LayerManager();
        var projectile = new shipeditor.components.viewer.layers.weapon.ProjectileLayer();
        manager.markUnsaved(projectile, "projectile");
        assertTrue(manager.isLayerDirty(projectile));
        assertTrue(manager.isCategoryDirty(projectile, "projectile"));
        manager.markSaved(projectile, "projectile");
        assertFalse(manager.isLayerDirty(projectile));
    }

    @Test
    void savingOneSkinKeepsOtherSkinsDirty() {
        LayerManager manager = new LayerManager();
        ShipLayer layer = new ShipLayer();
        ShipSkin first = new ShipSkin.Builder().withSkinHullId("first").build();
        ShipSkin second = new ShipSkin.Builder().withSkinHullId("second").build();

        manager.markSkinUnsaved(layer, first);
        manager.markSkinUnsaved(layer, second);
        manager.markSkinSaved(layer, first);

        assertFalse(manager.isSkinDirty(layer, first));
        assertTrue(manager.isSkinDirty(layer, second));
        assertTrue(manager.isCategoryDirty(layer, "skin"));
        manager.markSkinSaved(layer, second);
        assertFalse(manager.isCategoryDirty(layer, "skin"));
    }

    @Test
    void savingOneVariantKeepsOtherVariantsDirty() {
        LayerManager manager = new LayerManager();
        ShipLayer layer = new ShipLayer();
        ShipVariant first = new ShipVariant(false);
        ShipVariant second = new ShipVariant(false);
        manager.markVariantUnsaved(layer, first);
        manager.markVariantUnsaved(layer, second);
        manager.markVariantSaved(layer, first);
        assertFalse(manager.isVariantDirty(layer, first));
        assertTrue(manager.isVariantDirty(layer, second));
        assertTrue(manager.isCategoryDirty(layer, "variant"));
        assertEquals(1, manager.getDirtyVariants(layer).size());
        manager.markVariantSaved(layer, second);
        assertFalse(manager.isCategoryDirty(layer, "variant"));
    }
}
