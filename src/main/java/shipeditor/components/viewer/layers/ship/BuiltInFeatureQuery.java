package shipeditor.components.viewer.layers.ship;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.apache.commons.collections4.map.ListOrderedMap;
import shipeditor.components.viewer.ViewerEnums.FeatureOverrideState;
import shipeditor.components.viewer.entities.weapon.SlotData;
import shipeditor.components.viewer.layers.ship.data.ShipSkin;
import shipeditor.components.viewer.painters.points.ship.WeaponSlotPainter;
import shipeditor.components.viewer.painters.points.ship.features.InstalledFeature;
import shipeditor.undo.EditDispatch;

import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * Queries, filters, override-stamps, and reorders base-hull and skin built-in/decorative features.
 */
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2"})
final class BuiltInFeatureQuery {

    private final ShipLayer parent;

    BuiltInFeatureQuery(ShipLayer parent) {
        this.parent = parent;
    }

    Map<String, InstalledFeature> getBuiltInsFromBaseHull() {
        ShipPainter painter = parent.getPainter();
        Map<String, InstalledFeature> result = getFilteredInstallables(
                painter::getBuiltInWeapons,
                (slotPainter, featureEntry) -> featureEntry.getValue().isNormalWeapon());
        stampOverrideStates(result);
        return result;
    }

    Map<String, InstalledFeature> getDecorativesFromBaseHull() {
        ShipPainter painter = parent.getPainter();
        Map<String, InstalledFeature> result = getFilteredInstallables(
                painter::getBuiltInWeapons,
                (slotPainter, featureEntry) -> featureEntry.getValue().isDecoWeapon());
        stampOverrideStates(result);
        return result;
    }

    List<String> getBuiltInsRemovedBySkin() {
        ShipPainter painter = parent.getPainter();
        if (painter == null) {
            return null;
        }
        ShipSkin activeSkin = painter.getActiveSkin();
        if (activeSkin != null && !activeSkin.isBase()) {
            return activeSkin.getRemoveBuiltInWeapons();
        }
        return null;
    }

    Map<String, InstalledFeature> getBuiltInsFromSkin() {
        ShipPainter painter = parent.getPainter();
        ShipSkin activeSkin = painter.getActiveSkin();
        if (activeSkin != null && !activeSkin.isBase()) {
            return getFilteredInstallables(
                    activeSkin::getInitializedBuiltIns,
                    (slotPainter, featureEntry) -> featureEntry.getValue().isNormalWeapon());
        }
        return null;
    }

    Map<String, InstalledFeature> getDecorativesFromSkin() {
        ShipPainter painter = parent.getPainter();
        ShipSkin activeSkin = painter.getActiveSkin();
        if (activeSkin != null && !activeSkin.isBase()) {
            return getFilteredInstallables(
                    activeSkin::getInitializedBuiltIns,
                    (slotPainter, featureEntry) -> featureEntry.getValue().isDecoWeapon());
        }
        return null;
    }

    FeatureOverrideState getOverrideState(SlotData slotPoint) {
        ShipPainter shipPainter = parent.getPainter();
        ShipSkin skin = shipPainter.getActiveSkin();
        if (skin == null || skin.isBase()) {
            return FeatureOverrideState.NORMAL;
        }
        List<String> removals = getBuiltInsRemovedBySkin();
        if (removals != null && removals.contains(slotPoint.getId())) {
            return FeatureOverrideState.REMOVED;
        }
        Map<String, InstalledFeature> skinBuiltIns = skin.getInitializedBuiltIns();
        if (skinBuiltIns != null && skinBuiltIns.containsKey(slotPoint.getId())) {
            return FeatureOverrideState.OVERRIDDEN;
        }
        return FeatureOverrideState.NORMAL;
    }

    Map<String, InstalledFeature> getFilteredInstallables(
            Supplier<Map<String, InstalledFeature>> getter,
            BiFunction<WeaponSlotPainter, Map.Entry<String, InstalledFeature>, Boolean> filter) {
        ShipPainter painter = parent.getPainter();
        if (painter == null) {
            return null;
        }
        Map<String, InstalledFeature> installedFeatureMap = getter.get();
        if (installedFeatureMap == null) {
            return null;
        }
        WeaponSlotPainter slotPainter = painter.getWeaponSlotPainter();
        if (slotPainter == null) {
            return null;
        }

        Map<String, InstalledFeature> result = new ListOrderedMap<>();
        for (Map.Entry<String, InstalledFeature> featureEntry : installedFeatureMap.entrySet()) {
            if (Boolean.TRUE.equals(filter.apply(slotPainter, featureEntry))) {
                result.put(featureEntry.getKey(), featureEntry.getValue());
            }
        }
        return result;
    }

    void setBaseBuiltInsWithNewNormal(Map<String, InstalledFeature> rearrangedNormal) {
        updateBaseBuiltIns(rearrangedNormal, getDecorativesFromBaseHull());
    }

    void setSkinBuiltInsWithNewNormal(Map<String, InstalledFeature> rearrangedNormal) {
        updateSkinBuiltIns(rearrangedNormal, getDecorativesFromSkin());
    }

    void setBaseBuiltInsWithNewDecos(Map<String, InstalledFeature> rearrangedDecos) {
        updateBaseBuiltIns(getBuiltInsFromBaseHull(), rearrangedDecos);
    }

    void setSkinBuiltInsWithNewDecos(Map<String, InstalledFeature> rearrangedDecos) {
        updateSkinBuiltIns(getBuiltInsFromSkin(), rearrangedDecos);
    }

    private void stampOverrideStates(Map<String, InstalledFeature> features) {
        if (features == null) {
            return;
        }
        ShipPainter painter = parent.getPainter();
        if (painter == null) {
            return;
        }
        WeaponSlotPainter slotPainter = painter.getWeaponSlotPainter();
        if (slotPainter == null) {
            return;
        }

        for (Map.Entry<String, InstalledFeature> entry : features.entrySet()) {
            SlotData slotPoint = slotPainter.getSlotByID(entry.getKey());
            if (slotPoint != null) {
                entry.getValue().setOverrideState(getOverrideState(slotPoint));
            } else {
                entry.getValue().setOverrideState(FeatureOverrideState.NORMAL);
            }
        }
    }

    private static Map<String, InstalledFeature> combineBuiltIns(Map<String, InstalledFeature> first,
                                                                 Map<String, InstalledFeature> second) {
        Map<String, InstalledFeature> combined = new ListOrderedMap<>();
        if (first != null) {
            combined.putAll(first);
        }
        if (second != null) {
            combined.putAll(second);
        }
        return combined;
    }

    private void updateBaseBuiltIns(Map<String, InstalledFeature> first, Map<String, InstalledFeature> second) {
        Map<String, InstalledFeature> combined = combineBuiltIns(first, second);
        ShipPainter shipPainter = parent.getPainter();
        for (InstalledFeature feature : combined.values()) {
            feature.setContainedInBuiltIns(true);
        }
        Map<String, InstalledFeature> oldCollection = shipPainter.getBuiltInWeapons();
        EditDispatch.postBuiltInFeaturesSorted(shipPainter::setBuiltInWeapons, oldCollection, combined);
    }

    private void updateSkinBuiltIns(Map<String, InstalledFeature> first, Map<String, InstalledFeature> second) {
        Map<String, InstalledFeature> combined = combineBuiltIns(first, second);
        ShipPainter shipPainter = parent.getPainter();
        ShipSkin activeSkin = shipPainter.getActiveSkin();
        var reconstructed = ShipSkin.reconstructAsEntries(combined);
        var oldCollection = activeSkin.getBuiltInWeapons();
        EditDispatch.postBuiltInFeaturesSorted(activeSkin::setBuiltInWeapons, oldCollection, reconstructed);
    }
}
