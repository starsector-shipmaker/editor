package shipeditor.components.viewer.layers.ship;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import lombok.Getter;
import lombok.extern.log4j.Log4j2;
import shipeditor.communication.EventBus;
import shipeditor.communication.events.components.ComponentEvents.DeleteButtonPressed;
import shipeditor.communication.events.components.ComponentEvents.ShipEntryPicked;
import shipeditor.communication.events.components.ComponentEvents.WeaponEntryPicked;
import shipeditor.communication.events.viewer.control.ControlEvents.FeatureInstallQueued;
import shipeditor.components.ComponentEnums.EditorInstrument;
import shipeditor.components.datafiles.entities.WeaponCSVEntry;
import shipeditor.components.viewer.ViewerEnums.FeatureOverrideState;
import shipeditor.components.viewer.entities.weapon.SlotData;
import shipeditor.components.viewer.entities.weapon.WeaponSlotPoint;
import shipeditor.components.viewer.painters.points.ship.WeaponSlotPainter;
import shipeditor.components.viewer.painters.points.ship.features.InstalledFeature;
import shipeditor.representation.ship.VariantFile;
import shipeditor.utility.overseers.StaticController;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * Coordinates non-rendering interactions with installed features of a {@link ShipLayer},
 * delegating built-in queries to {@link BuiltInFeatureQuery} and mutations to {@link FeatureInstaller}.
 */
@Log4j2
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2", "MS_EXPOSE_REP"})
public class FeaturesOverseer {

    @Getter
    private WeaponCSVEntry weaponForInstall;

    @Getter
    private VariantFile moduleVariantForInstall;

    private final ShipLayer parent;
    private final BuiltInFeatureQuery builtInQuery;
    private final FeatureInstaller installer;

    FeaturesOverseer(ShipLayer layer) {
        this.parent = layer;
        this.builtInQuery = new BuiltInFeatureQuery(layer);
        this.installer = new FeatureInstaller(layer);
        this.initInstallListeners();
    }

    public Map<String, InstalledFeature> getBuiltInsFromBaseHull() {
        return builtInQuery.getBuiltInsFromBaseHull();
    }

    public Map<String, InstalledFeature> getDecorativesFromBaseHull() {
        return builtInQuery.getDecorativesFromBaseHull();
    }

    public List<String> getBuiltInsRemovedBySkin() {
        return builtInQuery.getBuiltInsRemovedBySkin();
    }

    public Map<String, InstalledFeature> getBuiltInsFromSkin() {
        return builtInQuery.getBuiltInsFromSkin();
    }

    public Map<String, InstalledFeature> getDecorativesFromSkin() {
        return builtInQuery.getDecorativesFromSkin();
    }

    public FeatureOverrideState getOverrideState(SlotData slotPoint) {
        return builtInQuery.getOverrideState(slotPoint);
    }

    Map<String, InstalledFeature> getFilteredInstallables(
            Supplier<Map<String, InstalledFeature>> getter,
            BiFunction<WeaponSlotPainter, Map.Entry<String, InstalledFeature>, Boolean> filter) {
        return builtInQuery.getFilteredInstallables(getter, filter);
    }

    public void setBaseBuiltInsWithNewNormal(Map<String, InstalledFeature> rearrangedNormal) {
        builtInQuery.setBaseBuiltInsWithNewNormal(rearrangedNormal);
    }

    public void setSkinBuiltInsWithNewNormal(Map<String, InstalledFeature> rearrangedNormal) {
        builtInQuery.setSkinBuiltInsWithNewNormal(rearrangedNormal);
    }

    public void setBaseBuiltInsWithNewDecos(Map<String, InstalledFeature> rearrangedDecos) {
        builtInQuery.setBaseBuiltInsWithNewDecos(rearrangedDecos);
    }

    public void setSkinBuiltInsWithNewDecos(Map<String, InstalledFeature> rearrangedDecos) {
        builtInQuery.setSkinBuiltInsWithNewDecos(rearrangedDecos);
    }

    public void cleanupListeners() {
        EventBus.unsubscribeByParent(this);
    }

    private void initInstallListeners() {
        EventBus.subscribe(this, ShipEntryPicked.class, FeaturesOverseer::onShipEntryPicked);
        EventBus.subscribe(this, WeaponEntryPicked.class, FeaturesOverseer::onWeaponEntryPicked);
        EventBus.subscribe(this, FeatureInstallQueued.class, FeaturesOverseer::onFeatureInstallQueued);
        EventBus.subscribe(this, DeleteButtonPressed.class, FeaturesOverseer::onDeleteButtonPressed);
    }

    private void onShipEntryPicked(ShipEntryPicked checked) {
        if (StaticController.getActiveLayer() == parent) {
            this.moduleVariantForInstall = checked.variant();
            this.weaponForInstall = null;
        }
    }

    private void onWeaponEntryPicked(WeaponEntryPicked checked) {
        if (StaticController.getActiveLayer() == parent) {
            this.weaponForInstall = checked.weapon();
            this.moduleVariantForInstall = null;
        }
    }

    private void onFeatureInstallQueued(FeatureInstallQueued event) {
        if (StaticController.getActiveLayer() != parent) {
            return;
        }
        if (moduleVariantForInstall != null) {
            addModuleToSelectedSlot(moduleVariantForInstall);
        }
        if (weaponForInstall != null) {
            addWeaponToSelectedSlot(weaponForInstall);
        }
    }

    private void onDeleteButtonPressed(DeleteButtonPressed event) {
        if (StaticController.getActiveLayer() != parent) {
            return;
        }
        ShipPainter shipPainter = parent.getPainter();
        if (shipPainter == null || shipPainter.isUninitialized()) {
            return;
        }
        WeaponSlotPainter slotPainter = shipPainter.getWeaponSlotPainter();
        EditorInstrument mode = StaticController.getEditorMode();
        WeaponSlotPoint selected = slotPainter.getSelected();
        List<WeaponSlotPoint> eligibleSlots = slotPainter.getEligibleForSelection();
        if (selected == null || !eligibleSlots.contains(selected)) {
            return;
        }
        FeatureInstaller.handleFeatureRemoval(selected, mode, shipPainter);
    }

    public void addModuleToSelectedSlot(VariantFile moduleVariant) {
        installer.addModuleToSelectedSlot(moduleVariant);
    }

    public void addWeaponToSelectedSlot(WeaponCSVEntry weaponEntry) {
        installer.addWeaponToSelectedSlot(weaponEntry);
    }

    public void uninstallWeapon(SlotData selected) {
        installer.uninstallWeapon(selected);
    }

    public int installWeaponOnSlots(Collection<? extends SlotData> slots, WeaponCSVEntry weapon) {
        return installer.installWeaponOnSlots(slots, weapon);
    }

    public int installWeaponOnMatchingSlots(WeaponCSVEntry weapon) {
        return installer.installWeaponOnMatchingSlots(weapon);
    }

    public void installWeapon(SlotData selected, WeaponCSVEntry forInstall) {
        installer.installWeapon(selected, forInstall);
    }

    public void uninstallBuiltIn(SlotData selected) {
        installer.uninstallBuiltIn(selected);
    }

    public void installBuiltIn(SlotData selected, WeaponCSVEntry forInstall) {
        installer.installBuiltIn(selected, forInstall);
    }
}
