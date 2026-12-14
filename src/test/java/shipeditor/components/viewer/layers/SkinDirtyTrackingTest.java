package shipeditor.components.viewer.layers;

import org.junit.jupiter.api.Test;
import shipeditor.components.viewer.layers.ship.ShipLayer;
import shipeditor.components.viewer.layers.ship.data.ShipSkin;
import shipeditor.components.viewer.layers.ship.data.ShipVariant;

import static org.junit.jupiter.api.Assertions.*;

class SkinDirtyTrackingTest {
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
