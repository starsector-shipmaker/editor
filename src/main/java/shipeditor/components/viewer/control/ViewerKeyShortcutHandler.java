package shipeditor.components.viewer.control;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import lombok.extern.log4j.Log4j2;
import shipeditor.communication.EventBus;
import shipeditor.communication.events.components.ComponentEvents.DeleteButtonPressed;
import shipeditor.communication.events.viewer.ViewerRepaintQueued;
import shipeditor.communication.events.viewer.control.ControlEvents.CycleWeaponFrameQueued;
import shipeditor.communication.events.viewer.points.PointEvents.PointRemoveQueued;
import shipeditor.communication.events.viewer.points.PointEvents.PointSelectedConfirmed;
import shipeditor.components.ComponentEnums.EditorInstrument;
import shipeditor.components.datafiles.entities.WeaponCSVEntry;
import shipeditor.components.instrument.ship.slots.WeaponSlotClipboard;
import shipeditor.components.viewer.PrimaryViewer;
import shipeditor.components.viewer.entities.BaseWorldPoint;
import shipeditor.components.viewer.entities.weapon.WeaponSlotPoint;
import shipeditor.components.viewer.layers.LayerPainter;
import shipeditor.components.viewer.layers.ship.ShipLayer;
import shipeditor.components.viewer.layers.ship.ShipPainter;
import shipeditor.components.viewer.layers.weapon.WeaponPainter;
import shipeditor.components.viewer.painters.points.ship.WeaponSlotPainter;
import shipeditor.utility.components.dialog.DialogUtilities;
import shipeditor.utility.overseers.StaticController;

import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.KeyboardFocusManager;
import java.awt.event.KeyEvent;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Handles viewer keyboard shortcuts, weapon-slot cycling/fitting, clipboard copy/paste,
 * and weapon animation frame cycling.
 */
@Log4j2
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2"})
final class ViewerKeyShortcutHandler {

    private static final int LAYER_DRAG_HOTKEY = KeyEvent.VK_SHIFT;

    private final PrimaryViewer parentViewer;
    private final Runnable resetHandCursor;

    ViewerKeyShortcutHandler(PrimaryViewer parentViewer, Runnable resetHandCursor) {
        this.parentViewer = parentViewer;
        this.resetHandCursor = resetHandCursor;
    }

    void handleKeyPressed(KeyEvent keyEvent) {
        Component focusOwner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        handleKeyPressed(keyEvent, focusOwner);
    }

    void handleKeyPressed(KeyEvent keyEvent, Component focusOwner) {
        int keyCode = keyEvent.getKeyCode();
        boolean isCtrlDown = keyEvent.isControlDown();
        boolean isTextFieldFocused = focusOwner instanceof JTextComponent;

        if (keyCode == LAYER_DRAG_HOTKEY && StaticController.getEditorMode() != EditorInstrument.BOUNDS) {
            resetHandCursor.run();
            parentViewer.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
            parentViewer.setRepaintQueued();
            return;
        }
        if (isTextFieldFocused) {
            return;
        }

        boolean modifierDown = isCtrlDown || keyEvent.isAltDown() || keyEvent.isMetaDown();
        CanvasInteractionPolicy.KeyAction keyAction = CanvasInteractionPolicy.resolveKey(
                StaticController.getEditorMode(), keyCode, keyEvent.isShiftDown(),
                modifierDown, isCanvasFocused(focusOwner));
        if (keyAction != CanvasInteractionPolicy.KeyAction.NONE) {
            log.debug("Key {} resolved to canvas action {}", KeyEvent.getKeyText(keyCode), keyAction);
            keyEvent.consume();
            handleCanvasKeyAction(keyAction);
            return;
        }

        switch (keyCode) {
            case KeyEvent.VK_BACK_SPACE -> {
                if (isCanvasFocused(focusOwner)) {
                    EventBus.publish(new PointRemoveQueued(null, false));
                    EventBus.publish(new DeleteButtonPressed());
                    keyEvent.consume();
                }
            }
            case KeyEvent.VK_C -> {
                if (isCtrlDown && isCanvasFocused(focusOwner)
                        && StaticController.getEditorMode() == EditorInstrument.WEAPON_SLOTS) {
                    WeaponSlotPainter painter = StaticController.getSelectedSlotPainter();
                    if (painter != null) {
                        WeaponSlotPoint selected = painter.getSelected();
                        if (selected != null) {
                            WeaponSlotClipboard.copy(List.of(selected));
                        }
                    }
                    keyEvent.consume();
                }
            }
            case KeyEvent.VK_V -> {
                if (isCtrlDown && isCanvasFocused(focusOwner)
                        && StaticController.getEditorMode() == EditorInstrument.WEAPON_SLOTS) {
                    WeaponSlotPainter painter = StaticController.getSelectedSlotPainter();
                    if (painter != null && WeaponSlotClipboard.hasData()) {
                        Point2D target = StaticController.getFinalWorldCursor();
                        painter.pasteSlots(WeaponSlotClipboard.getClipboard(), target);
                    }
                    keyEvent.consume();
                }
            }
            case KeyEvent.VK_F6 -> EventBus.publish(new CycleWeaponFrameQueued());
            default -> { }
        }
    }

    void handleKeyReleased(KeyEvent keyEvent) {
        if (keyEvent.getKeyCode() == LAYER_DRAG_HOTKEY) {
            resetHandCursor.run();
            parentViewer.setCursor(Cursor.getDefaultCursor());
            parentViewer.setRepaintQueued();
        }
    }

    void cycleWeaponFrame() {
        LayerPainter active = parentViewer.getSelectedLayer();
        if (active instanceof ShipPainter shipPainter) {
            shipPainter.cycleWeaponFrames();
            EventBus.publish(new ViewerRepaintQueued());
        } else if (active instanceof WeaponPainter weaponPainter) {
            weaponPainter.cycleNextFrame();
            EventBus.publish(new ViewerRepaintQueued());
        }
    }

    void pickAndInstallWeapon(WeaponSlotPainter slotPainter, WeaponSlotPoint primary) {
        var layer = StaticController.getActiveLayer();
        if (!(layer instanceof ShipLayer shipLayer)) {
            return;
        }
        List<WeaponSlotPoint> targets = collectSelectedFittableSlots(slotPainter, primary);
        log.debug("Opening weapon picker for slot {} with {} target slot(s)", primary.getId(), targets.size());
        WeaponCSVEntry picked = DialogUtilities.showWeaponPickerDialog(primary);
        if (picked == null) {
            return;
        }
        if (targets.size() > 1) {
            int installed = shipLayer.getFeaturesOverseer().installWeaponOnSlots(targets, picked);
            log.debug("Installed weapon on {} of {} selected slots", installed, targets.size());
        } else {
            shipLayer.getFeaturesOverseer().installWeapon(primary, picked);
        }
    }

    boolean isCanvasFocused(Component focusOwner) {
        return parentViewer != null && focusOwner != null && SwingUtilities.isDescendingFrom(focusOwner, parentViewer);
    }

    private void handleCanvasKeyAction(CanvasInteractionPolicy.KeyAction action) {
        if (!(parentViewer.getSelectedLayer() instanceof ShipPainter shipPainter)
                || shipPainter.isUninitialized()) {
            return;
        }
        WeaponSlotPainter slotPainter = shipPainter.getWeaponSlotPainter();
        if (slotPainter == null) {
            return;
        }
        switch (action) {
            case OPEN_WEAPON_PICKER -> {
                WeaponSlotPoint primary = slotPainter.getSelected();
                if (primary != null && primary.isFittable()) {
                    SwingUtilities.invokeLater(() -> pickAndInstallWeapon(slotPainter, primary));
                }
            }
            case CLEAR_WEAPONS -> clearSelectedWeapons(slotPainter);
            case NEXT_SLOT -> cycleSelectedSlot(slotPainter, false);
            case PREVIOUS_SLOT -> cycleSelectedSlot(slotPainter, true);
            default -> { }
        }
    }

    private void clearSelectedWeapons(WeaponSlotPainter slotPainter) {
        WeaponSlotPoint primary = slotPainter.getSelected();
        var layer = StaticController.getActiveLayer();
        if (primary == null || !primary.isFittable() || !(layer instanceof ShipLayer shipLayer)) {
            return;
        }
        List<WeaponSlotPoint> targets = collectSelectedFittableSlots(slotPainter, primary);
        log.debug("Clearing weapons on {} selected slot(s)", targets.size());
        for (WeaponSlotPoint slot : targets) {
            shipLayer.getFeaturesOverseer().uninstallWeapon(slot);
        }
        EventBus.publish(new ViewerRepaintQueued());
    }

    private void cycleSelectedSlot(WeaponSlotPainter slotPainter, boolean backwards) {
        List<WeaponSlotPoint> candidates = slotPainter.getEligibleForSelection();
        WeaponSlotPoint next = CanvasInteractionPolicy.cycle(candidates, slotPainter.getSelected(), backwards);
        if (next == null) {
            return;
        }
        slotPainter.setSelected(next);
        EventBus.publish(new PointSelectedConfirmed(next));
        EventBus.publish(new ViewerRepaintQueued());
    }

    private List<WeaponSlotPoint> collectSelectedFittableSlots(WeaponSlotPainter slotPainter,
                                                               WeaponSlotPoint primary) {
        List<WeaponSlotPoint> result = new ArrayList<>();
        result.add(primary);
        for (BaseWorldPoint point : slotPainter.getSelectedPoints()) {
            if (point != primary && point instanceof WeaponSlotPoint slot && slot.isFittable()) {
                result.add(slot);
            }
        }
        return result;
    }
}
