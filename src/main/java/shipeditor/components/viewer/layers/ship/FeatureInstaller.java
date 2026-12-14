package shipeditor.components.viewer.layers.ship;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import lombok.extern.log4j.Log4j2;
import shipeditor.components.ComponentEnums.EditorInstrument;
import shipeditor.components.datafiles.entities.InstallableEntry;
import shipeditor.components.datafiles.entities.WeaponCSVEntry;
import shipeditor.components.viewer.ViewerEnums.FireMode;
import shipeditor.components.viewer.control.ControlPredicates;
import shipeditor.components.viewer.entities.weapon.SlotData;
import shipeditor.components.viewer.entities.weapon.WeaponSlotPoint;
import shipeditor.components.viewer.layers.LayerFactory;
import shipeditor.components.viewer.layers.ship.data.ShipSkin;
import shipeditor.components.viewer.layers.ship.data.ShipVariant;
import shipeditor.components.viewer.layers.ship.data.Variant;
import shipeditor.components.viewer.layers.weapon.WeaponPainter;
import shipeditor.components.viewer.painters.points.ship.WeaponSlotPainter;
import shipeditor.components.viewer.painters.points.ship.features.FittedWeaponGroup;
import shipeditor.components.viewer.painters.points.ship.features.InstalledFeature;
import shipeditor.representation.ship.VariantFile;
import shipeditor.representation.weapon.WeaponEnums.WeaponType;
import shipeditor.representation.weapon.WeaponSpecFile;
import shipeditor.undo.CompoundUndoHelper;
import shipeditor.undo.EditDispatch;
import shipeditor.utility.UtilityEnums.EditCategory;
import shipeditor.utility.overseers.StaticController;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Performs mirror-aware weapon, module, and built-in installation and removal for a {@link ShipLayer}.
 */
@Log4j2
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2"})
final class FeatureInstaller {

    private final ShipLayer parent;

    FeatureInstaller(ShipLayer parent) {
        this.parent = parent;
    }

    void addModuleToSelectedSlot(VariantFile moduleVariant) {
        chooseWeaponPointAndInstall((editorInstrument, slotPoint) -> {
            boolean choseVariant = moduleVariant != null && !moduleVariant.isEmpty();
            if (editorInstrument == EditorInstrument.VARIANT_MODULES && choseVariant && slotPoint.isModule()) {
                installModule(slotPoint, moduleVariant);
            }
        });
    }

    void addWeaponToSelectedSlot(WeaponCSVEntry weaponEntry) {
        chooseWeaponPointAndInstall((editorInstrument, slotPoint) -> {
            if (!WeaponType.isWeaponFitting(slotPoint, weaponEntry)) {
                return;
            }
            switch (editorInstrument) {
                case VARIANT_WEAPONS -> {
                    if (slotPoint.isFittable()) {
                        installWeapon(slotPoint, weaponEntry);
                    }
                }
                case WEAPON_SLOTS -> {
                    if (slotPoint.isBuiltIn()) {
                        installBuiltIn(slotPoint, weaponEntry);
                    }
                }
                default -> { }
            }
        });
    }

    void uninstallWeapon(SlotData selected) {
        ShipPainter shipPainter = parent.getPainter();
        if (shipPainter == null || shipPainter.isUninitialized()) {
            return;
        }
        handleFeatureRemoval(selected, EditorInstrument.VARIANT_WEAPONS, shipPainter);
    }

    int installWeaponOnSlots(Collection<? extends SlotData> slots, WeaponCSVEntry weapon) {
        if (slots == null || slots.isEmpty() || weapon == null) {
            return 0;
        }
        try {
            ShipPainter shipPainter = parent.getPainter();
            ShipVariant variant = ensureEditableVariant(shipPainter);
            if (variant == null || variant.isEmpty()) {
                return 0;
            }
            if (weapon.getSpecFile() == null) {
                log.warn("Cannot install weapon {} on slots: no weapon spec file loaded", weapon.getWeaponID());
                return 0;
            }

            Set<SlotData> expandedSlots = new LinkedHashSet<>();
            for (SlotData slot : slots) {
                if (slot != null) {
                    expandedSlots.add(slot);
                    WeaponSlotPoint mirrored = getMirroredSlot(slot, shipPainter);
                    if (mirrored != null) {
                        expandedSlots.add(mirrored);
                    }
                }
            }

            List<SlotData> eligible = new ArrayList<>();
            for (SlotData slot : expandedSlots) {
                if (slot instanceof WeaponSlotPoint fittableSlot && fittableSlot.isFittable()
                        && WeaponType.isWeaponFitting(slot, weapon)) {
                    eligible.add(slot);
                } else {
                    log.debug("Skipping slot {} for weapon {}: not fittable or incompatible",
                            slot.getId(), weapon.getWeaponID());
                }
            }
            if (eligible.isEmpty()) {
                return 0;
            }

            log.debug("Installing weapon {} on {} slot(s)", weapon.getWeaponID(), eligible.size());
            String editName = "Install " + weapon + " on " + eligible.size() + " slot(s)";
            return CompoundUndoHelper.runAsSingleUndoStep(editName, shipPainter, variant, EditCategory.VARIANT, () -> {
                int installed = 0;
                for (SlotData slot : eligible) {
                    installWeaponSingle(slot, weapon, variant);
                    installed++;
                }
                return installed;
            });
        } catch (RuntimeException e) {
            log.error("Failed to install weapon {} on slots", weapon.getWeaponID(), e);
            return 0;
        }
    }

    int installWeaponOnMatchingSlots(WeaponCSVEntry weapon) {
        if (weapon == null) {
            return 0;
        }
        ShipPainter shipPainter = parent.getPainter();
        if (shipPainter == null || shipPainter.isUninitialized()) {
            return 0;
        }
        WeaponSlotPainter slotPainter = shipPainter.getWeaponSlotPainter();
        if (slotPainter == null) {
            return 0;
        }

        ShipVariant variant = shipPainter.getActiveVariant();
        List<SlotData> matching = new ArrayList<>();
        for (WeaponSlotPoint slot : slotPainter.getSlotPoints()) {
            if (slot.isFittable() && WeaponType.isWeaponFitting(slot, weapon) && isSlotEmpty(slot, variant)) {
                matching.add(slot);
            }
        }
        log.debug("Found {} empty slot(s) matching weapon {}", matching.size(), weapon.getWeaponID());
        return installWeaponOnSlots(matching, weapon);
    }

    void installWeapon(SlotData selected, WeaponCSVEntry forInstall) {
        if (selected == null || forInstall == null) {
            return;
        }
        if (selected instanceof WeaponSlotPoint sp && !sp.isFittable()) {
            return;
        }
        if (!WeaponType.isWeaponFitting(selected, forInstall)) {
            return;
        }
        ShipPainter shipPainter = parent.getPainter();
        ShipVariant activeVariant = ensureEditableVariant(shipPainter);
        if (activeVariant == null || activeVariant.isEmpty() || forInstall.getSpecFile() == null) {
            return;
        }

        WeaponSlotPoint mirrored = getMirroredSlot(selected, shipPainter);
        if (mirrored != null && mirrored.isFittable() && WeaponType.isWeaponFitting(mirrored, forInstall)) {
            String editName = "Install " + forInstall + " on mirrored slots";
            CompoundUndoHelper.runAsSingleUndoStep(editName, shipPainter, activeVariant, EditCategory.VARIANT, () -> {
                installWeaponSingle(selected, forInstall, activeVariant);
                installWeaponSingle(mirrored, forInstall, activeVariant);
                return 2;
            });
        } else {
            installWeaponSingle(selected, forInstall, activeVariant);
        }
    }

    void uninstallBuiltIn(SlotData selected) {
        ShipPainter shipPainter = parent.getPainter();
        if (shipPainter == null || shipPainter.isUninitialized()) {
            return;
        }
        uninstallBuiltInSingle(selected, shipPainter);
        WeaponSlotPoint mirrored = getMirroredSlot(selected, shipPainter);
        if (mirrored != null) {
            uninstallBuiltInSingle(mirrored, shipPainter);
        }
    }

    void installBuiltIn(SlotData selected, WeaponCSVEntry forInstall) {
        if (selected == null || forInstall == null) {
            return;
        }
        ShipPainter shipPainter = parent.getPainter();
        if (shipPainter == null || shipPainter.isUninitialized()) {
            return;
        }

        installBuiltInSingle(selected, forInstall, shipPainter);
        WeaponSlotPoint mirrored = getMirroredSlot(selected, shipPainter);
        if (mirrored != null && mirrored.isBuiltIn() && WeaponType.isWeaponFitting(mirrored, forInstall)) {
            installBuiltInSingle(mirrored, forInstall, shipPainter);
        }
    }

    static void handleFeatureRemoval(SlotData selected, EditorInstrument mode, ShipPainter shipPainter) {
        removeFeatureFromSingleSlot(selected, mode, shipPainter);
        WeaponSlotPoint mirrored = getMirroredSlot(selected, shipPainter);
        if (mirrored != null) {
            removeFeatureFromSingleSlot(mirrored, mode, shipPainter);
        }
    }

    private void chooseWeaponPointAndInstall(BiConsumer<EditorInstrument, WeaponSlotPoint> installAction) {
        ShipPainter shipPainter = parent.getPainter();
        if (shipPainter == null || shipPainter.isUninitialized()) {
            return;
        }
        WeaponSlotPainter slotPainter = shipPainter.getWeaponSlotPainter();
        WeaponSlotPoint selected = slotPainter.getSelected();
        List<WeaponSlotPoint> eligibleSlots = slotPainter.getEligibleForSelection();
        if (selected == null || !eligibleSlots.contains(selected)) {
            return;
        }
        installAction.accept(StaticController.getEditorMode(), selected);
    }

    private ShipVariant ensureEditableVariant(ShipPainter shipPainter) {
        if (shipPainter == null || shipPainter.isUninitialized()) {
            return null;
        }
        return StaticController.getOrCreateEditableVariant(parent);
    }

    private void installModule(SlotData selected, Variant variantFile) {
        ShipPainter shipPainter = parent.getPainter();
        ShipVariant activeVariant = ensureEditableVariant(shipPainter);
        if (activeVariant == null || activeVariant.isEmpty()) {
            return;
        }
        installModuleSingle(selected, variantFile, activeVariant);
        WeaponSlotPoint mirrored = getMirroredSlot(selected, shipPainter);
        if (mirrored != null && mirrored.isModule()) {
            installModuleSingle(mirrored, variantFile, activeVariant);
        }
    }

    private static WeaponSlotPoint getMirroredSlot(SlotData slot, ShipPainter shipPainter) {
        if (!ControlPredicates.isMirrorModeEnabled() || shipPainter == null
                || !(slot instanceof WeaponSlotPoint slotPoint)) {
            return null;
        }
        WeaponSlotPainter slotPainter = shipPainter.getWeaponSlotPainter();
        if (slotPainter == null) {
            return null;
        }
        var counterpart = slotPainter.getMirroredCounterpart(slotPoint);
        if (counterpart instanceof WeaponSlotPoint mirroredSlot && mirroredSlot != slotPoint) {
            return mirroredSlot;
        }
        return null;
    }

    private static void removeFeatureFromSingleSlot(SlotData selected, EditorInstrument mode, ShipPainter shipPainter) {
        String slotID = selected.getId();
        switch (mode) {
            case VARIANT_WEAPONS -> {
                ShipVariant variant = shipPainter.getActiveVariant();
                if (variant == null || variant.isEmpty()) {
                    return;
                }
                FittedWeaponGroup targetGroup = variant.getGroupWithExistingMapping(slotID);
                if (targetGroup != null) {
                    targetGroup.removeBySlotID(slotID);
                }
            }
            case VARIANT_MODULES -> {
                ShipVariant variant = shipPainter.getActiveVariant();
                if (variant == null || variant.isEmpty()) {
                    return;
                }
                Map<String, InstalledFeature> modules = variant.getFittedModules();
                InstalledFeature toRemove = modules.get(slotID);
                if (toRemove == null) {
                    return;
                }
                EditDispatch.postFeatureUninstalled(modules, slotID, toRemove, null);
            }
            default -> { }
        }
    }

    private static boolean isSlotEmpty(SlotData slot, ShipVariant variant) {
        if (variant == null || variant.isEmpty()) {
            return true;
        }
        FittedWeaponGroup group = variant.getGroupWithExistingMapping(slot.getId());
        return group == null || group.getWeapons() == null || group.getWeapons().get(slot.getId()) == null;
    }

    private static void installWeaponSingle(SlotData selected, WeaponCSVEntry forInstall, ShipVariant activeVariant) {
        WeaponSpecFile specFile = forInstall.getSpecFile();
        if (specFile == null) {
            return;
        }

        String slotID = selected.getId();
        List<FittedWeaponGroup> weaponGroups = activeVariant.getWeaponGroups();
        WeaponPainter weaponPainter = forInstall.createPainterFromEntry(null, specFile);
        InstalledFeature feature = InstalledFeature.of(slotID, forInstall.getWeaponID(), weaponPainter, forInstall);

        FittedWeaponGroup targetGroup = activeVariant.getGroupWithExistingMapping(slotID);
        Map<String, InstalledFeature> groupWeapons;
        if (targetGroup != null) {
            groupWeapons = targetGroup.getWeapons();
            InstalledFeature existing = groupWeapons.get(slotID);
            EditDispatch.postFeatureUninstalled(groupWeapons, slotID, existing, null);
        } else if (weaponGroups.isEmpty()) {
            FittedWeaponGroup newGroup = new FittedWeaponGroup(activeVariant, false, FireMode.ALTERNATING);
            weaponGroups.add(newGroup);
            targetGroup = newGroup;
        } else {
            targetGroup = weaponGroups.get(0);
        }

        if (targetGroup == null) {
            targetGroup = new FittedWeaponGroup(activeVariant, false, FireMode.LINKED);
            weaponGroups.add(targetGroup);
        }
        groupWeapons = targetGroup.getWeapons();
        feature.setParentGroup(targetGroup);
        commenceInstall(slotID, feature, groupWeapons, null);
    }

    private static void installModuleSingle(SlotData selected, Variant variantFile, ShipVariant activeVariant) {
        String slotID = selected.getId();
        Map<String, InstalledFeature> modules = activeVariant.getFittedModules();
        InstalledFeature moduleFeature = LayerFactory.createModuleFromVariant(slotID, variantFile);
        InstalledFeature existing = modules.get(slotID);
        if (existing != null) {
            EditDispatch.postFeatureUninstalled(modules, slotID, existing, null);
        }
        commenceInstall(slotID, moduleFeature, modules, null);
    }

    private static void uninstallBuiltInSingle(SlotData selected, ShipPainter shipPainter) {
        String slotID = selected.getId();
        ShipSkin activeSkin = shipPainter.getActiveSkin();
        if (activeSkin != null && !activeSkin.isBase()) {
            Map<String, WeaponCSVEntry> addedBySkin = activeSkin.getBuiltInWeapons();
            WeaponCSVEntry toRemove = addedBySkin.get(slotID);
            if (toRemove != null) {
                EditDispatch.postFeatureUninstalled(addedBySkin, slotID, toRemove, activeSkin::invalidateBuiltIns);
            }
        } else {
            Map<String, InstalledFeature> weapons = shipPainter.getBuiltInWeapons();
            InstalledFeature toRemove = weapons.get(slotID);
            if (toRemove != null) {
                EditDispatch.postFeatureUninstalled(weapons, slotID, toRemove, null);
            }
        }
    }

    private static void installBuiltInSingle(SlotData selected, WeaponCSVEntry forInstall, ShipPainter shipPainter) {
        ShipSkin activeSkin = shipPainter.getActiveSkin();
        String slotID = selected.getId();
        ShipVariant activeVariant = shipPainter.getActiveVariant();

        if (activeSkin != null && !activeSkin.isBase()) {
            Map<String, WeaponCSVEntry> skinBuiltIns = activeSkin.getBuiltInWeapons();
            Runnable invalidator = activeSkin::invalidateBuiltIns;
            removeExistingBeforeInstall(skinBuiltIns, activeVariant, slotID, invalidator);
            commenceInstall(slotID, forInstall, skinBuiltIns, invalidator);
        } else {
            Map<String, InstalledFeature> baseBuiltIns = shipPainter.getBuiltInWeapons();
            removeExistingBeforeInstall(baseBuiltIns, activeVariant, slotID, null);

            WeaponSpecFile specFile = forInstall.getSpecFile();
            WeaponPainter weaponPainter = forInstall.createPainterFromEntry(null, specFile);
            InstalledFeature feature = InstalledFeature.of(slotID, forInstall.getWeaponID(),
                    weaponPainter, forInstall);
            feature.setContainedInBuiltIns(true);
            commenceInstall(slotID, feature, baseBuiltIns, null);
        }
    }

    private static <T extends InstallableEntry> void removeExistingBeforeInstall(
            Map<String, T> collection,
            ShipVariant activeVariant,
            String slotID,
            Runnable builtInInvalidator) {
        T existingBuiltIn = collection.get(slotID);
        if (existingBuiltIn != null) {
            EditDispatch.postFeatureUninstalled(collection, slotID, existingBuiltIn, builtInInvalidator);
        } else if (activeVariant != null) {
            FittedWeaponGroup targetGroup = activeVariant.getGroupWithExistingMapping(slotID);
            if (targetGroup != null) {
                Map<String, InstalledFeature> groupWeapons = targetGroup.getWeapons();
                InstalledFeature existing = groupWeapons.get(slotID);
                EditDispatch.postFeatureUninstalled(groupWeapons, slotID, existing, null);
            }
        }
    }

    private static <T extends InstallableEntry> void commenceInstall(
            String slotID, T entry, Map<String, T> collection, Runnable invalidator) {
        EditDispatch.postFeatureInstalled(collection, slotID, entry, invalidator);
    }
}
