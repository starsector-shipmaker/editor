package shipeditor.components.viewer.control;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import lombok.Getter;
import lombok.extern.log4j.Log4j2;
import shipeditor.communication.EventBus;
import shipeditor.communication.events.viewer.ViewerRepaintQueued;
import shipeditor.communication.events.viewer.control.ControlEvents.CycleWeaponFrameQueued;
import shipeditor.communication.events.viewer.control.ControlEvents.FeatureInstallQueued;
import shipeditor.communication.events.viewer.control.ControlEvents.LayerAnchorDragged;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerCursorMoved;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerMouseReleased;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerRawKeyPressed;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerRawKeyReleased;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerRawMouseDragged;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerRawMouseMoved;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerRawMousePressed;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerRotationSet;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerRotationToggled;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerTransformChanged;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerTransformsReset;
import shipeditor.communication.events.viewer.layers.LayerEvents.LayerRotationQueued;
import shipeditor.communication.events.viewer.points.PointEvents.PointCreationQueued;
import shipeditor.communication.events.viewer.points.PointEvents.PointDragQueued;
import shipeditor.communication.events.viewer.points.PointEvents.PointRemoveQueued;
import shipeditor.communication.events.viewer.points.PointEvents.PointSelectQueued;
import shipeditor.communication.events.viewer.points.PointEvents.PointSelectedConfirmed;
import shipeditor.components.ComponentEnums.EditorInstrument;
import shipeditor.components.viewer.PrimaryViewer;
import shipeditor.components.viewer.ViewerDropReceiver;
import shipeditor.components.viewer.ViewerEnums.PointSelectionMode;
import shipeditor.components.viewer.entities.BaseWorldPoint;
import shipeditor.components.viewer.entities.weapon.WeaponSlotPoint;
import shipeditor.components.viewer.layers.LayerManager;
import shipeditor.components.viewer.layers.LayerPainter;
import shipeditor.components.viewer.layers.ViewerLayer;
import shipeditor.components.viewer.layers.ship.ShipPainter;
import shipeditor.components.viewer.painters.points.AbstractPointPainter;
import shipeditor.components.viewer.painters.points.ship.WeaponSlotPainter;
import shipeditor.utility.Utility;
import shipeditor.utility.overseers.StaticController;

import javax.swing.SwingUtilities;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.util.List;

/**
 * Collects viewer mouse/keyboard input, delegates camera/marquee/shortcut responsibilities
 * to focused controllers, and publishes input events on the {@link EventBus}.
 */
@Log4j2
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2", "MS_EXPOSE_REP"})
public final class LayerViewerControls implements ViewerControl {

    private final PrimaryViewer parentViewer;
    private final ViewerCameraController cameraController;
    private final ViewerMarqueeSelector marqueeSelector;
    private final ViewerKeyShortcutHandler keyShortcutHandler;

    private final Point previousPoint = new Point();
    private final Point pressPoint = new Point();
    private final Point layerDragPoint = new Point();

    private boolean pointDragActive;
    private boolean handCursorActive;

    @Getter
    private Point mousePoint = new Point();

    private LayerViewerControls(PrimaryViewer parent) {
        this.parentViewer = parent;
        this.cameraController = new ViewerCameraController(parent);
        this.marqueeSelector = new ViewerMarqueeSelector(parent);
        this.keyShortcutHandler = new ViewerKeyShortcutHandler(parent, () -> this.handCursorActive = false);
        this.initListeners();
    }

    public static LayerViewerControls create(PrimaryViewer parent) {
        return new LayerViewerControls(parent);
    }

    public boolean isRotationEnabled() {
        return cameraController.isRotationEnabled();
    }

    public double getZoomLevel() {
        return cameraController.getZoomLevel();
    }

    public double getRotationDegree() {
        return cameraController.getRotationDegree();
    }

    public boolean isMarqueeSelectionActive() {
        return marqueeSelector.isMarqueeSelectionActive();
    }

    public Point getMarqueeStartPoint() {
        return marqueeSelector.getMarqueeStartPoint();
    }

    public Point getMarqueeEndPoint() {
        return marqueeSelector.getMarqueeEndPoint();
    }

    private void initListeners() {
        EventBus.subscribe(this, ViewerTransformsReset.class, event -> cameraController.resetTransforms());
        EventBus.subscribe(this, ViewerRotationToggled.class,
                event -> cameraController.setRotationEnabled(event.isSelected()));
        EventBus.subscribe(this, ViewerRotationSet.class, event -> rotateExact(event.degrees()));
        EventBus.subscribe(this, CycleWeaponFrameQueued.class, event -> keyShortcutHandler.cycleWeaponFrame());
        EventBus.subscribe(this, ViewerRawKeyPressed.class,
                event -> keyShortcutHandler.handleKeyPressed(event.keyEvent()));
        EventBus.subscribe(this, ViewerRawKeyReleased.class,
                event -> keyShortcutHandler.handleKeyReleased(event.keyEvent()));
    }

    private boolean isHoveringFittableSlot() {
        if (!(parentViewer.getSelectedLayer() instanceof ShipPainter shipPainter)
                || shipPainter.isUninitialized()) {
            return false;
        }
        WeaponSlotPainter slotPainter = shipPainter.getWeaponSlotPainter();
        if (slotPainter == null) {
            return false;
        }
        for (WeaponSlotPoint slot : slotPainter.getEligibleForSelection()) {
            if (slot.isFittable() && slot.isCursorInBounds()) {
                return true;
            }
        }
        return false;
    }

    private void updateHoverCursor(MouseEvent event) {
        if (event.isShiftDown()) {
            return;
        }
        EditorInstrument mode = StaticController.getEditorMode();
        boolean wantHand = mode == EditorInstrument.VARIANT_WEAPONS
                && CanvasInteractionPolicy.shouldShowHandCursor(mode, this.isHoveringFittableSlot());
        if (wantHand == this.handCursorActive) {
            return;
        }
        this.handCursorActive = wantHand;
        this.parentViewer.setCursor(wantHand ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                : Cursor.getDefaultCursor());
    }

    @Override
    public void mouseClicked(MouseEvent e) {
        EditorInstrument mode = StaticController.getEditorMode();
        CanvasInteractionPolicy.DoubleClickAction action = CanvasInteractionPolicy.resolveDoubleClick(
                mode, SwingUtilities.isLeftMouseButton(e), e.getClickCount());
        if (action != CanvasInteractionPolicy.DoubleClickAction.OPEN_WEAPON_PICKER) {
            return;
        }
        log.debug("Double-click resolved to {} in mode {}", action, mode);
        LayerPainter activePainter = parentViewer.getSelectedLayer();
        if (activePainter instanceof ShipPainter shipPainter) {
            WeaponSlotPainter slotPainter = shipPainter.getWeaponSlotPainter();
            WeaponSlotPoint slot = slotPainter.getSelected();
            if (slot == null || !slot.isCursorInBounds()) {
                BaseWorldPoint closest = slotPainter.findClosestPointToScreen(
                        e.getPoint(), parentViewer.getWorldToScreen(), 20.0);
                if (closest instanceof WeaponSlotPoint candidate) {
                    slot = candidate;
                    slotPainter.setSelected(slot);
                    EventBus.publish(new PointSelectedConfirmed(slot));
                }
            }
            if (slot != null && slot.isFittable()) {
                keyShortcutHandler.pickAndInstallWeapon(slotPainter, slot);
            }
        }
    }

    private boolean isPlacingBound(MouseEvent event) {
        if (StaticController.getEditorMode() != EditorInstrument.BOUNDS
                || !(parentViewer.getSelectedLayer() instanceof ShipPainter ship) || ship.isUninitialized()) {
            return false;
        }
        var bounds = ship.getBoundsPainter();
        if (bounds == null || !bounds.isInteractionEnabled()) return false;
        BoundsPlacement placement = bounds.getPlacement();
        placement.updateModifiers(event.getModifiersEx());
        return placement.activeTool() != BoundsPlacement.Tool.SELECT && !event.isAltDown();
    }

    @Override
    public void mousePressed(MouseEvent e) {
        Point point = e.getPoint();
        this.pressPoint.setLocation(point);
        if (this.parentViewer.getSelectedLayer() != null) {
            LayerPainter selected = this.parentViewer.getSelectedLayer();
            AffineTransform worldToScreen = this.parentViewer.getTransformWorldToScreen();
            Point2D anchor = selected.getAnchor();
            Point2D transformed = worldToScreen.transform(anchor, null);
            this.layerDragPoint.setLocation(e.getX() - transformed.getX(), e.getY() - transformed.getY());
        }

        BaseWorldPoint clickedPoint = null;
        AbstractPointPainter clickedPainter = null;
        LayerPainter activePainter = parentViewer.getSelectedLayer();
        if (activePainter != null) {
            for (AbstractPointPainter pointPainter : activePainter.getAllPainters()) {
                if (CanvasInteractionPolicy.canSelectPoints(pointPainter)) {
                    for (BaseWorldPoint p : pointPainter.getPointsIndex()) {
                        if (p.isCursorInBounds()) {
                            clickedPoint = p;
                            clickedPainter = pointPainter;
                            break;
                        }
                    }
                }
                if (clickedPoint != null) {
                    break;
                }
            }
        }
        this.pointDragActive = CanvasInteractionPolicy.canDragPoints(clickedPainter);

        if (SwingUtilities.isLeftMouseButton(e)) {
            if (clickedPoint == null && isPlacingBound(e)) {
                EventBus.publish(new PointCreationQueued(resolveWorldPosition(point)));
                parentViewer.setRepaintQueued();
                return;
            }
            CanvasInteractionPolicy.PressAction pressAction = CanvasInteractionPolicy.resolveLeftPress(
                    clickedPoint != null, e.isShiftDown(), e.isControlDown(), StaticController.getEditorMode());
            log.debug("Left press resolved to {} (drag allowed: {})", pressAction, this.pointDragActive);
            switch (pressAction) {
                case TOGGLE_SELECTION -> {
                    if (clickedPainter.getSelectedPoints().contains(clickedPoint)) {
                        clickedPainter.removePointFromSelection(clickedPoint);
                    } else {
                        clickedPainter.addPointToSelection(clickedPoint);
                        if (e.isControlDown()) {
                            clickedPainter.setSelected(clickedPoint);
                        }
                    }
                    this.pointDragActive = false;
                    EventBus.publish(new PointSelectedConfirmed(clickedPainter.getSelected()));
                    EventBus.publish(new ViewerRepaintQueued());
                }
                case SELECT_POINT -> {
                    if (!clickedPainter.getSelectedPoints().contains(clickedPoint)
                            || clickedPainter.getSelected() != clickedPoint) {
                        clickedPainter.setSelected(clickedPoint);
                    }
                    EventBus.publish(new PointSelectedConfirmed(clickedPoint));
                    EventBus.publish(new ViewerRepaintQueued());
                }
                case START_MARQUEE -> marqueeSelector.begin(e.getPoint());
                default -> { }
            }
        }

        if (e.getButton() == MouseEvent.BUTTON1 && StaticController.getEditorMode() != EditorInstrument.BOUNDS) {
            if (clickedPoint == null) {
                publishMousePressWithPosition(e, point);
            } else if (e.isControlDown()) {
                EventBus.publish(new FeatureInstallQueued(resolveWorldPosition(point)));
            }
        }
        if (ControlPredicates.REMOVE_POINT_PREDICATE.test(e)) {
            EventBus.publish(new PointRemoveQueued(null, false));
        }
        EventBus.publish(new ViewerRawMousePressed(e));
        if (!ControlPredicates.SELECT_POINT_PREDICATE.test(e)) {
            return;
        }
        if (ControlPredicates.getSelectionMode() == PointSelectionMode.STRICT) {
            EventBus.publish(new PointSelectQueued(null));
        }
    }

    private Point2D resolveWorldPosition(Point2D screenInput) {
        AffineTransform screenToWorld = StaticController.getScreenToWorld();
        Point2D position = screenToWorld.transform(screenInput, null);
        if (ControlPredicates.isCursorSnappingEnabled()) {
            Point2D screenPoint = getAdjustedCursor();
            position = Utility.correctAdjustedCursor(screenPoint, screenToWorld);
        }
        return position;
    }

    private void publishMousePressWithPosition(MouseEvent event, Point2D point) {
        Point2D position = resolveWorldPosition(point);
        if (!event.isControlDown()) {
            EventBus.publish(new PointCreationQueued(position));
        } else {
            EventBus.publish(new FeatureInstallQueued(position));
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        EventBus.publish(new ViewerMouseReleased());
        this.pointDragActive = false;
        marqueeSelector.finish(e);
        this.parentViewer.setRepaintQueued();
    }

    @Override
    public void mouseEntered(MouseEvent e) {
    }

    @Override
    public void mouseExited(MouseEvent e) {
        if (this.handCursorActive) {
            this.handCursorActive = false;
            this.parentViewer.setCursor(Cursor.getDefaultCursor());
        }
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        int x = e.getX();
        int y = e.getY();
        LayerPainter selected = this.parentViewer.getSelectedLayer();
        AffineTransform screenToWorld = this.parentViewer.getScreenToWorld();
        if (ControlPredicates.TRANSLATE_PREDICATE.test(e)) {
            int dx = x - this.previousPoint.x;
            int dy = y - this.previousPoint.y;
            this.parentViewer.translate(dx, dy);
            EventBus.publish(new ViewerTransformChanged());
        } else if (ControlPredicates.LAYER_MOVE_PREDICATE.test(e)) {
            int dx = x - this.layerDragPoint.x;
            int dy = y - this.layerDragPoint.y;
            if (selected != null) {
                Point2D snappedDifference = cameraController.snapPointToGrid(new Point2D.Double(dx, dy), 1.0f);
                EventBus.publish(new LayerAnchorDragged(screenToWorld, selected, snappedDifference));
            }
        } else if (ControlPredicates.LAYER_ROTATE_PREDICATE.test(e)) {
            if (selected != null) {
                Point2D worldTarget = screenToWorld.transform(e.getPoint(), null);
                EventBus.publish(new LayerRotationQueued(selected, worldTarget));
            }
        } else if (SwingUtilities.isLeftMouseButton(e) && !this.pointDragActive) {
            marqueeSelector.updateDrag(e.getPoint());
        }
        this.previousPoint.setLocation(x, y);
        this.refreshCursorPosition(e);
        if (!marqueeSelector.isMarqueeSelectionActive()) {
            EventBus.publish(new ViewerRawMouseDragged(e));
        }
    }

    @Override
    public void mouseMoved(MouseEvent e) {
        this.previousPoint.setLocation(e.getX(), e.getY());
        boolean selectionHoldActive = isPlacingBound(e) || e.isControlDown() && ControlPredicates.isSelectionHoldingEnabled();
        if (ControlPredicates.getSelectionMode() == PointSelectionMode.CLOSEST && !selectionHoldActive
                && !ControlPredicates.LAYER_SELECT_PREDICATE.test(e)) {
            EventBus.publish(new PointSelectQueued(null));
        }
        this.refreshCursorPosition(e);
        EventBus.publish(new ViewerRawMouseMoved(e));
    }

    @Override
    public void mouseWheelMoved(MouseWheelEvent e) {
        cameraController.handleMouseWheel(e);
        this.refreshCursorPosition(e);
    }

    @Override
    public void setZoomExact(double level) {
        cameraController.setZoomExact(level);
    }

    @Override
    public void rotateExact(double desiredDegrees) {
        cameraController.rotateExact(desiredDegrees);
    }

    @Override
    public Point2D getAdjustedCursor() {
        Point mouse = new Point(this.getMousePoint());
        return cameraController.snapPointToGrid(mouse, 2.0f);
    }

    private void updateHoverStatesForAllPainters() {
        LayerPainter activePainter = parentViewer.getSelectedLayer();
        if (activePainter != null) {
            AffineTransform worldToScreen = parentViewer.getWorldToScreen();
            for (AbstractPointPainter pointPainter : activePainter.getAllPainters()) {
                pointPainter.updateHoverStates(this.mousePoint, worldToScreen);
            }
        }
    }

    @Override
    public void refreshCursorPosition(MouseEvent event) {
        this.mousePoint = event.getPoint();
        AffineTransform screenToWorld = StaticController.getScreenToWorld();
        Point2D adjusted = this.getAdjustedCursor();
        Point2D corrected = Utility.correctAdjustedCursor(adjusted, screenToWorld);
        EventBus.publish(new ViewerCursorMoved(this.mousePoint, adjusted, corrected));
        this.updateHoverStatesForAllPainters();
        this.updateHoverCursor(event);
        if (ControlPredicates.SELECT_POINT_PREDICATE.test(event)) {
            Point2D cursor = ControlPredicates.isCursorSnappingEnabled() ? adjusted : mousePoint;
            EventBus.publish(new PointDragQueued(screenToWorld, cursor));
        } else if (ControlPredicates.LAYER_SELECT_PREDICATE.test(event)) {
            this.tryMouseLayerSelection(mousePoint);
        }
        updateViewerCursorState();
        this.parentViewer.setRepaintQueued();
    }

    private void tryMouseLayerSelection(Point2D targetPoint) {
        LayerManager layerManager = parentViewer.getLayerManager();
        List<ViewerLayer> layers = layerManager.getLayers();
        if (layers.size() <= 1) {
            return;
        }
        ViewerLayer closestLayer = null;
        double closestDistance = Double.MAX_VALUE;
        Point2D cachedTransformedCenter = new Point2D.Double();
        AffineTransform worldToScreen = parentViewer.getWorldToScreen();
        AffineTransform transformCache = new AffineTransform();
        Point2D spriteCenterCached = new Point2D.Double();

        for (ViewerLayer layer : layers) {
            LayerPainter painter = layer.getPainter();
            AffineTransform transform = painter.getWithRotation(worldToScreen, transformCache);
            Point2D layerCenter = painter.getSpriteCenter(spriteCenterCached);
            Point2D transformed = transform.transform(layerCenter, cachedTransformedCenter);

            double checkedDistance = transformed.distance(targetPoint);
            if (checkedDistance < closestDistance) {
                closestLayer = layer;
                closestDistance = checkedDistance;
            }
        }

        if (closestLayer != null && !closestLayer.equals(layerManager.getActiveLayer())) {
            layerManager.setActiveLayer(closestLayer);
        }
    }

    private void updateViewerCursorState() {
        Rectangle viewerBounds = parentViewer.getBounds();
        parentViewer.setCursorInViewer(viewerBounds.contains(this.mousePoint));
    }

    @Override
    public void notifyCursorState(Point cursorLocation) {
        this.mousePoint = cursorLocation;
        AffineTransform screenToWorld = StaticController.getScreenToWorld();
        Point2D adjusted = this.getAdjustedCursor();
        Point2D corrected = Utility.correctAdjustedCursor(adjusted, screenToWorld);
        EventBus.publish(new ViewerCursorMoved(this.mousePoint, adjusted, corrected));
        this.updateHoverStatesForAllPainters();

        boolean dragInProgress = ViewerDropReceiver.isDragToViewerInProgress();
        boolean closestMode = ControlPredicates.getSelectionMode() == PointSelectionMode.CLOSEST;
        if (dragInProgress && closestMode) {
            updateViewerCursorState();
            EventBus.publish(new PointSelectQueued(null));
        }
    }
}
