package shipeditor.components.viewer.painters.points.ship;

import shipeditor.components.viewer.control.ControlPredicates;
import shipeditor.components.viewer.entities.BaseWorldPoint;
import shipeditor.components.viewer.entities.WorldPoint;
import shipeditor.components.viewer.entities.weapon.WeaponSlotPoint;
import shipeditor.components.viewer.layers.ship.ShipPainter;
import shipeditor.persistence.SettingsManager;
import shipeditor.representation.weapon.WeaponEnums.WeaponMount;
import shipeditor.representation.weapon.WeaponEnums.WeaponSize;
import shipeditor.representation.weapon.WeaponEnums.WeaponType;
import shipeditor.undo.EditDispatch;
import shipeditor.utility.components.dialog.DialogHelper;

import java.awt.geom.Point2D;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Handles mirrored weapon-slot counterpart resolution and mirror-aware slot property edits.
 */
final class WeaponSlotMirrorEditor {

    private WeaponSlotMirrorEditor() {
    }

    static WeaponSlotPoint findMirroredCounterpart(WeaponSlotPainter painter, WeaponSlotPoint inputSlot) {
        Point2D pointPosition = inputSlot.getPosition();
        Point2D counterpartPosition = painter.computeCounterpartPosition(pointPosition);
        double threshold = ControlPredicates.getMirrorPointLinkageTolerance();

        WeaponSlotPoint bestMatch = null;
        double bestDist = Double.MAX_VALUE;

        for (WeaponSlotPoint slot : painter.getPointsIndex()) {
            if (slot == inputSlot) {
                continue;
            }
            if (slot.getWeaponType() != inputSlot.getWeaponType()) {
                continue;
            }
            if (slot.getWeaponSize() != inputSlot.getWeaponSize()) {
                continue;
            }

            double dist = counterpartPosition.distance(slot.getPosition());
            if (dist <= threshold && dist < bestDist) {
                bestDist = dist;
                bestMatch = slot;
            }
        }
        return bestMatch;
    }

    private static Set<WeaponSlotPoint> collectSlotsWithCounterparts(WeaponSlotPainter painter,
                                                                     Iterable<WeaponSlotPoint> slots) {
        Set<WeaponSlotPoint> resultSet = new HashSet<>();
        for (WeaponSlotPoint point : slots) {
            resultSet.add(point);
            boolean mirrorMode = ControlPredicates.isMirrorModeEnabled();
            BaseWorldPoint mirroredCounterpart = painter.getMirroredCounterpart(point);
            if (mirrorMode && mirroredCounterpart instanceof WeaponSlotPoint checkedSlot) {
                resultSet.add(checkedSlot);
            }
        }
        return resultSet;
    }

    static void changeSlotsID(WeaponSlotPainter painter, String inputIDText, Iterable<WeaponSlotPoint> slots) {
        ShipPainter parentLayer = painter.getParentLayer();
        Set<String> existingIDs = parentLayer.getAllSlotIDs();
        if (SettingsManager.isNumericSuffixesForSlotsEnabled()) {
            Collection<WeaponSlotPoint> slotsWithCounterparts = collectSlotsWithCounterparts(painter, slots);
            for (WeaponSlotPoint slot : slotsWithCounterparts) {
                String newID = inputIDText.isEmpty()
                        ? parentLayer.generateUniqueSlotID("WS", existingIDs)
                        : parentLayer.generateUniqueSlotID(inputIDText, existingIDs);
                EditDispatch.postSlotIDChanged(slot, newID);
            }
        } else {
            for (WeaponSlotPoint slot : slots) {
                String newID = inputIDText.isEmpty()
                        ? parentLayer.generateUniqueSlotID("WS", existingIDs)
                        : inputIDText;
                if (!parentLayer.isGeneratedIDUnassigned(newID)) {
                    DialogHelper.showDuplicateIDError();
                    continue;
                }

                boolean mirrorMode = ControlPredicates.isMirrorModeEnabled();
                BaseWorldPoint mirroredCounterpart = painter.getMirroredCounterpart(slot);
                if (mirrorMode && mirroredCounterpart instanceof WeaponSlotPoint checkedSlot) {
                    EditDispatch.postSlotIDChanged(checkedSlot, newID + " [Mirrored]");
                }

                EditDispatch.postSlotIDChanged(slot, newID);
            }
        }
    }

    static void changeSlotsType(WeaponSlotPainter painter, WeaponType inputType, Iterable<WeaponSlotPoint> slots) {
        for (WeaponSlotPoint slot : collectSlotsWithCounterparts(painter, slots)) {
            slot.changeSlotType(inputType);
        }
    }

    static void changeSlotsMount(WeaponSlotPainter painter, WeaponMount inputMount, Iterable<WeaponSlotPoint> slots) {
        for (WeaponSlotPoint slot : collectSlotsWithCounterparts(painter, slots)) {
            slot.changeSlotMount(inputMount);
        }
    }

    static void changeSlotsSize(WeaponSlotPainter painter, WeaponSize inputSize, Iterable<WeaponSlotPoint> slots) {
        for (WeaponSlotPoint slot : collectSlotsWithCounterparts(painter, slots)) {
            slot.changeSlotSize(inputSize);
        }
    }

    static void changeArcByTarget(WeaponSlotPainter painter, Point2D worldTarget) {
        WorldPoint selected = painter.getSelected();
        if (selected instanceof WeaponSlotPoint checked) {
            double directionAngle = checked.getAngle();
            double targetAngle = painter.computeTargetRotation(checked, worldTarget);

            double angleDifference = targetAngle - directionAngle;
            if (angleDifference > 180) {
                angleDifference -= 360;
            } else if (angleDifference < -180) {
                angleDifference += 360;
            }

            double arcExtent = Math.abs(angleDifference) * 2;
            painter.changeArcWithMirrorCheck(checked, arcExtent);
        } else {
            painter.throwIllegalPointError();
        }
    }
}
