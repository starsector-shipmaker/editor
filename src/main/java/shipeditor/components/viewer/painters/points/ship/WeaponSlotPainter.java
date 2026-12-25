package shipeditor.components.viewer.painters.points.ship;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;
import org.joml.Matrix4f;
import shipeditor.communication.BusEventListener;
import shipeditor.communication.EventBus;
import shipeditor.communication.events.BusEvent;
import shipeditor.communication.events.viewer.ViewerRepaintQueued;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerRawMousePressed;
import shipeditor.communication.events.viewer.points.PointEvents.PointCreationQueued;
import shipeditor.communication.events.viewer.points.PointEvents.PointSelectQueued;
import shipeditor.communication.events.viewer.points.PointEvents.PointSelectedConfirmed;
import shipeditor.communication.events.viewer.points.PointEvents.SlotPointsSorted;
import shipeditor.communication.events.viewer.points.PointEvents.WeaponSlotInsertedConfirmed;
import shipeditor.components.ComponentEnums.EditorInstrument;
import shipeditor.components.instrument.ship.slots.WeaponSlotClipboard;
import shipeditor.components.viewer.control.ControlPredicates;
import shipeditor.components.viewer.entities.BaseWorldPoint;
import shipeditor.components.viewer.entities.WorldPoint;
import shipeditor.components.viewer.entities.weapon.WeaponSlotOverride;
import shipeditor.components.viewer.entities.weapon.WeaponSlotPoint;
import shipeditor.components.viewer.layers.ship.ShipPainter;
import shipeditor.components.viewer.layers.ship.data.ShipSkin;
import shipeditor.representation.weapon.WeaponEnums.WeaponMount;
import shipeditor.representation.weapon.WeaponEnums.WeaponSize;
import shipeditor.representation.weapon.WeaponEnums.WeaponType;
import shipeditor.undo.EditDispatch;
import shipeditor.utility.graphics.opengl.ShapeRenderer;
import shipeditor.utility.graphics.opengl.SpriteRenderer;
import shipeditor.utility.overseers.StaticController;

import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static shipeditor.components.viewer.ViewerEnums.PainterVisibility.ALWAYS_SHOWN;
import static shipeditor.components.viewer.ViewerEnums.PainterVisibility.SHOWN_WHEN_EDITED;

/**
 * Manages weapon slot points (excluding launch bays, which use their own painter),
 * selection lifecycle, context-menu interaction, and paint orchestration.
 */
@Log4j2
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2", "MS_EXPOSE_REP"})
public class WeaponSlotPainter extends AbstractSlotPainter {

    private static final Matrix4f IDENTITY_MATRIX = new Matrix4f();

    @Getter @Setter
    private List<WeaponSlotPoint> slotPoints;

    private final Map<String, WeaponSlotPoint> slotsByID = new HashMap<>();

    private final WeaponSlotOverlayRenderer overlayRenderer = new WeaponSlotOverlayRenderer();

    public WeaponSlotPainter(ShipPainter parent) {
        super(parent);
        this.slotPoints = new ArrayList<>();
    }

    @Override
    public WeaponSlotPoint getSelected() {
        return (WeaponSlotPoint) super.getSelected();
    }

    public boolean hasSlotsOfType(WeaponType type) {
        for (WeaponSlotPoint slotPoint : this.getSlotPoints()) {
            if (slotPoint.getWeaponType() == type) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected EditorInstrument getInstrumentType() {
        return EditorInstrument.WEAPON_SLOTS;
    }

    private void invalidateCaches() {
        this.slotsByID.clear();
    }

    public WeaponSlotPoint getSlotByID(String slotID) {
        WeaponSlotPoint result = this.slotsByID.get(slotID);
        if (result == null) {
            for (WeaponSlotPoint slotPoint : this.slotPoints) {
                if (slotPoint.getId().equals(slotID)) {
                    result = slotPoint;
                    break;
                }
            }
            if (result != null) {
                this.slotsByID.put(slotID, result);
            }
        }
        return result;
    }

    public boolean isSlotDecorative(String slotID) {
        WeaponSlotPoint slotPoint = this.getSlotByID(slotID);
        return slotPoint != null && slotPoint.isDecorative();
    }

    @Override
    protected void handleSizeOrArcChange(Point2D worldTarget) {
        WeaponSlotMirrorEditor.changeArcByTarget(this, worldTarget);
    }

    @Override
    public void cleanupListeners() {
        overlayRenderer.cleanup();
        super.cleanupListeners();
    }

    @Override
    protected void initSortingListeners() {
        EventBus.subscribe(this, SlotPointsSorted.class, (painter, checked) -> {
            if (!painter.isInteractionEnabled()) {
                return;
            }
            EditDispatch.postSlotsRearranged(painter, painter.slotPoints, checked.rearranged());
        });
    }

    @Override
    protected void initInteractionListeners() {
        super.initInteractionListeners();

        EventBus.subscribe(this, ViewerRawMousePressed.class, (painter, checked) -> {
            MouseEvent me = checked.mouseEvent();
            EditorInstrument mode = StaticController.getEditorMode();
            boolean activeLayer = painter.getParentLayer() != null && painter.getParentLayer().isLayerActive();
            boolean isModuleRightClick = SwingUtilities.isRightMouseButton(me)
                    && mode == EditorInstrument.VARIANT_MODULES && activeLayer;
            boolean isWeaponRightClick = SwingUtilities.isRightMouseButton(me)
                    && mode == EditorInstrument.VARIANT_WEAPONS && activeLayer;
            if (!painter.isInteractionEnabled() && !isModuleRightClick && !isWeaponRightClick) {
                return;
            }
            if (isModuleRightClick) {
                painter.handleRightClickContextMenu(me, true);
            } else if (isWeaponRightClick) {
                painter.handleRightClickContextMenu(me, false);
            }
        });
    }

    private void handleRightClickContextMenu(MouseEvent me, boolean moduleMode) {
        Point2D worldTarget = computeWorldTarget(me);
        WeaponSlotPoint closest = (WeaponSlotPoint) findClosestPoint(worldTarget);
        if (closest == null) {
            return;
        }
        boolean matches = moduleMode
                ? closest.getWeaponType() == WeaponType.STATION_MODULE
                : closest.isFittable();
        if (!matches) {
            return;
        }
        Point2D screenLoc = StaticController.getViewer().getWorldToScreen().transform(closest.getPosition(), null);
        if (me.getPoint().distanceSq(screenLoc) > 225.0) {
            return;
        }
        JPopupMenu contextMenu;
        if (moduleMode) {
            contextMenu = WeaponSlotContextMenu.createModuleContextMenu(closest, getParentLayer().getActiveVariant());
        } else {
            setSelected(closest);
            EventBus.publish(new PointSelectedConfirmed(closest));
            contextMenu = WeaponSlotContextMenu.createWeaponContextMenu(closest, getParentLayer().getParentLayer());
        }
        contextMenu.show(me.getComponent(), me.getX(), me.getY());
        me.consume();
    }

    @Override
    public ShipPainter getParentLayer() {
        return (ShipPainter) super.getParentLayer();
    }

    @Override
    protected void handleCreation(PointCreationQueued event) {
        if (!isCreationHotkeyPressed()) {
            return;
        }
        WeaponSlotCreationController.handleCreation(this, event.position());
    }

    public void pasteSlots(List<WeaponSlotClipboard.CopiedSlotData> copiedSlots, Point2D targetPosition) {
        WeaponSlotCreationController.pasteSlots(this, copiedSlots, targetPosition);
    }

    @Override
    protected void selectPointClosest() {
        Point2D cursor = StaticController.getCorrectedCursor();
        ShipPainter layer = this.getParentLayer();
        boolean insideSprite = layer != null && layer.isWorldCursorInsideSprite(cursor);

        BaseWorldPoint toSelect = insideSprite ? super.findClosestPoint(cursor) : null;
        WorldPoint selectedPoint = this.getSelected();
        if (selectedPoint == toSelect) {
            return;
        }

        if (selectedPoint != null) {
            selectedPoint.setPointSelected(false);
        }
        this.setSelected(toSelect);
        if (toSelect != null) {
            toSelect.setPointSelected(true);
        }
        EventBus.publish(new PointSelectedConfirmed(toSelect));
        EventBus.publish(new ViewerRepaintQueued());
    }

    public String generateUniqueSlotID() {
        return getParentLayer().generateUniqueSlotID("WS");
    }

    Point2D computeCounterpartPosition(Point2D position) {
        return this.createCounterpartPosition(position);
    }

    double computeTargetRotation(WorldPoint point, Point2D worldTarget) {
        return getTargetRotation(point, worldTarget);
    }

    void throwIllegalPointError() {
        this.throwIllegalPoint();
    }

    @Override
    public BaseWorldPoint getMirroredCounterpart(WorldPoint inputPoint) {
        if (!(inputPoint instanceof WeaponSlotPoint inputSlot)) {
            return super.getMirroredCounterpart(inputPoint);
        }
        return WeaponSlotMirrorEditor.findMirroredCounterpart(this, inputSlot);
    }

    public void changeSlotsIDWithMirrorCheck(String inputIDText, Iterable<WeaponSlotPoint> slots) {
        WeaponSlotMirrorEditor.changeSlotsID(this, inputIDText, slots);
    }

    public void changeSlotsTypeWithMirrorCheck(WeaponType inputType, Iterable<WeaponSlotPoint> slots) {
        WeaponSlotMirrorEditor.changeSlotsType(this, inputType, slots);
    }

    public void changeSlotsMountWithMirrorCheck(WeaponMount inputMount, Iterable<WeaponSlotPoint> slots) {
        WeaponSlotMirrorEditor.changeSlotsMount(this, inputMount, slots);
    }

    public void changeSlotsSizeWithMirrorCheck(WeaponSize inputSize, Iterable<WeaponSlotPoint> slots) {
        WeaponSlotMirrorEditor.changeSlotsSize(this, inputSize, slots);
    }

    public void changeArcWithMirrorCheck(WeaponSlotPoint slotPoint, double arcExtentDegrees) {
        slotPoint.changeSlotArc(arcExtentDegrees);
        actOnCounterpart(point -> point.changeSlotArc(arcExtentDegrees), slotPoint);
    }

    public void changeRenderOrderWithMirrorCheck(WeaponSlotPoint slotPoint, int renderOrder) {
        slotPoint.changeRenderOrder(renderOrder);
        actOnCounterpart(point -> point.changeRenderOrder(renderOrder), slotPoint);
    }

    public void insertPoint(BaseWorldPoint toInsert, int precedingIndex) {
        if (!(toInsert instanceof WeaponSlotPoint checked)) {
            throw new IllegalStateException("Attempted to insert incompatible point to WeaponSlotPainter!");
        }
        slotPoints.add(precedingIndex, checked);
        EventBus.publish(new WeaponSlotInsertedConfirmed(checked, precedingIndex));
        log.trace("Weapon slot inserted to painter: {}", checked);
    }

    public void resetSkinSlotOverride() {
        for (WeaponSlotPoint weaponSlotPoint : this.slotPoints) {
            weaponSlotPoint.setSkinOverride(null);
        }
    }

    public void toggleSkinSlotOverride(ShipSkin skin) {
        for (WeaponSlotPoint weaponSlotPoint : this.slotPoints) {
            WeaponSlotPainter.setSlotOverrideFromSkin(weaponSlotPoint, skin);
        }
    }

    public static void setSlotOverrideFromSkin(WeaponSlotPoint weaponSlotPoint, ShipSkin skin) {
        if (skin == null || skin.isBase()) {
            weaponSlotPoint.setSkinOverride(null);
            return;
        }
        String slotID = weaponSlotPoint.getId();
        Map<String, WeaponSlotOverride> weaponSlotChanges = skin.getWeaponSlotChanges();
        WeaponSlotOverride matchingOverride = weaponSlotChanges != null ? weaponSlotChanges.get(slotID) : null;
        weaponSlotPoint.setSkinOverride(matchingOverride);
    }

    @Override
    public List<WeaponSlotPoint> getPointsIndex() {
        return slotPoints;
    }

    @Override
    protected void addPointToIndex(BaseWorldPoint point) {
        if (point instanceof WeaponSlotPoint checked) {
            slotPoints.add(checked);
            invalidateCaches();
        } else {
            throwIllegalPoint();
        }
    }

    @Override
    protected void removePointFromIndex(BaseWorldPoint point) {
        if (point instanceof WeaponSlotPoint checked) {
            slotPoints.remove(checked);
            invalidateCaches();
        } else {
            throwIllegalPoint();
        }
    }

    @Override
    public int getIndexOfPoint(BaseWorldPoint point) {
        if (point instanceof WeaponSlotPoint checked) {
            return slotPoints.indexOf(checked);
        }
        throwIllegalPoint();
        return -1;
    }

    @Override
    protected void paintDelegates(SpriteRenderer spriteRenderer, ShapeRenderer shapeRenderer,
                                  Matrix4f projection, Matrix4f view) {
        this.paintSlots(spriteRenderer, shapeRenderer, projection, view, this.getPointsIndex());
    }

    private void paintSlots(SpriteRenderer spriteRenderer, ShapeRenderer shapeRenderer,
                            Matrix4f projection, Matrix4f view, Iterable<WeaponSlotPoint> slotPointList) {
        for (WeaponSlotPoint slotPoint : slotPointList) {
            this.paintDelegate(spriteRenderer, shapeRenderer, projection, view, slotPoint);
            slotPoint.setPaintSizeMultiplier(1);
        }
    }

    @Override
    protected void handleSelectionHighlight() {
        WorldPoint selection = this.getSelected();
        double full = 1.5d;
        if (selection != null && isSlotSelectionEnabled()) {
            this.setSlotPaintSize(selection, full);
            WorldPoint counterpart = this.getMirroredCounterpart(selection);
            if (counterpart != null && ControlPredicates.isMirrorModeEnabled()) {
                this.setSlotPaintSize(counterpart, full);
            }
        }
    }

    @Override
    protected void paintPainterContent(SpriteRenderer spriteRenderer, ShapeRenderer shapeRenderer,
                                       Matrix4f projection, Matrix4f view) {
        if (isInteractionEnabled() && isCreationHotkeyPressed()) {
            overlayRenderer.paintCreationGhost(this, spriteRenderer, shapeRenderer, projection, view);
        }
    }

    private void setSlotPaintSize(WorldPoint point, double value) {
        if (point instanceof WeaponSlotPoint checked) {
            checked.setPaintSizeMultiplier(value);
        } else {
            throwIllegalPoint();
        }
    }

    @Override
    protected Class<WeaponSlotPoint> getTypeReference() {
        return WeaponSlotPoint.class;
    }

    @SuppressWarnings("WeakerAccess")
    protected BusEventListener createSelectionListener() {
        return new SharedSelectionListener();
    }

    @Override
    public List<WeaponSlotPoint> getEligibleForSelection() {
        List<WeaponSlotPoint> allSlots = this.getSlotPoints();
        EditorInstrument mode = StaticController.getEditorMode();
        return switch (mode) {
            case VARIANT_WEAPONS -> {
                List<WeaponSlotPoint> filtered = new ArrayList<>();
                for (WeaponSlotPoint slot : allSlots) {
                    if (slot.isFittable()) {
                        filtered.add(slot);
                    }
                }
                yield filtered;
            }
            case VARIANT_MODULES -> {
                List<WeaponSlotPoint> filtered = new ArrayList<>();
                for (WeaponSlotPoint slot : allSlots) {
                    if (slot.isModule()) {
                        filtered.add(slot);
                    }
                }
                yield filtered;
            }
            default -> allSlots;
        };
    }

    @Override
    public void updateHoverStates(Point2D rawCursor, AffineTransform worldToScreen) {
        if (!this.isSlotSelectionEnabled()) {
            for (BaseWorldPoint point : this.getPointsIndex()) {
                point.setCursorInBounds(false);
            }
            return;
        }
        for (BaseWorldPoint point : this.getPointsIndex()) {
            point.updateCursorHitState(rawCursor, worldToScreen);
        }
    }

    @Override
    public void paint(SpriteRenderer spriteRenderer, ShapeRenderer shapeRenderer,
                      Matrix4f projection, Matrix4f view) {
        var visibility = this.getVisibilityMode();
        boolean isRightMode = visibility == ALWAYS_SHOWN || visibility == SHOWN_WHEN_EDITED;
        boolean visibleForRelatedMode = isVisibleForRelatedMode() && isRightMode;
        if (checkVisibility()) {
            shapeRenderer.begin(projection, IDENTITY_MATRIX);
            this.paintPainterContent(spriteRenderer, shapeRenderer, projection, view);
            this.handleSelectionHighlight();
            this.paintDelegates(spriteRenderer, shapeRenderer, projection, view);
            shapeRenderer.end();
            paintOverlays(spriteRenderer, shapeRenderer, projection, view);
        } else if (visibleForRelatedMode) {
            shapeRenderer.begin(projection, IDENTITY_MATRIX);
            this.handleSelectionHighlight();
            this.paintSlots(spriteRenderer, shapeRenderer, projection, view, this.getEligibleForSelection());
            shapeRenderer.end();
            paintOverlays(spriteRenderer, shapeRenderer, projection, view);
        }
    }

    private void paintOverlays(SpriteRenderer spriteRenderer, ShapeRenderer shapeRenderer,
                               Matrix4f projection, Matrix4f view) {
        overlayRenderer.paintSlotLabels(this, spriteRenderer, projection);
        overlayRenderer.paintWeaponPreview(this, spriteRenderer, shapeRenderer, projection, view);
        overlayRenderer.paintSlotTooltip(this, spriteRenderer, projection);
    }

    private boolean isVisibleForRelatedMode() {
        return isParentLayerActive() && SharedSelectionListener.isRelatedEditorModeActive();
    }

    private boolean isSlotSelectionEnabled() {
        return this.isInteractionEnabled() || isVisibleForRelatedMode();
    }

    @Override
    public boolean isSelectionEnabled() {
        return isSlotSelectionEnabled();
    }

    private class SharedSelectionListener implements BusEventListener {
        @Override
        public void handleEvent(BusEvent event) {
            if (event instanceof PointSelectQueued checked && WeaponSlotPainter.this.isPointEligible(checked.point())) {
                if (!isSlotSelectionEnabled()) {
                    return;
                }
                WeaponSlotPainter.this.handlePointSelectionEvent((BaseWorldPoint) checked.point());
            }
        }

        private static boolean isRelatedEditorModeActive() {
            EditorInstrument editorMode = StaticController.getEditorMode();
            return switch (editorMode) {
                case VARIANT_WEAPONS, VARIANT_MODULES, SKIN_SLOTS -> true;
                default -> false;
            };
        }
    }
}
