package shipeditor.components.viewer.control;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import lombok.Getter;
import lombok.Setter;
import shipeditor.communication.EventBus;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerTransformRotated;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerZoomChanged;
import shipeditor.components.viewer.PrimaryViewer;
import shipeditor.utility.overseers.StaticController;

import javax.swing.Timer;
import java.awt.Point;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;

/**
 * Manages viewer zoom interpolation, rotation math, and grid snapping for {@link LayerViewerControls}.
 */
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2"})
final class ViewerCameraController {

    private final PrimaryViewer parentViewer;
    private final SmoothZoomHandler zoomHandler = new SmoothZoomHandler();

    @Getter @Setter
    private boolean rotationEnabled = true;

    @Getter
    private double zoomLevel = 1.0;

    @Getter
    private double rotationDegree;

    ViewerCameraController(PrimaryViewer parentViewer) {
        this.parentViewer = parentViewer;
    }

    void resetTransforms() {
        setZoomLevel(1.0);
        this.rotationDegree = 0.0;
        StaticController.setRotationRadians(0.0);
        EventBus.publish(new ViewerTransformRotated());
    }

    void handleMouseWheel(MouseWheelEvent e) {
        double wheelRotation = e.getPreciseWheelRotation();
        if (ControlPredicates.ROTATE_PREDICATE.test(e) && this.rotationEnabled) {
            double toRadians = Math.toRadians(wheelRotation);
            double resultRadians = toRadians * ControlPredicates.ROTATION_SPEED;
            rotateViewer(resultRadians);
            this.rotationDegree -= Math.toDegrees(resultRadians);
            if (this.rotationDegree >= 360) {
                this.rotationDegree -= 360;
            }
            this.rotationDegree = (this.rotationDegree + 360) % 360;
            StaticController.updateViewerRotation(-resultRadians, this.rotationDegree);
            EventBus.publish(new ViewerTransformRotated());
        } else {
            double speed = ControlPredicates.ZOOMING_SPEED * 0.10d;
            double d = Math.pow(1 + speed, -wheelRotation) - 1;
            double factor = 1.0 + d;
            double max = ControlPredicates.MAXIMUM_ZOOM;
            double min = ControlPredicates.MINIMUM_ZOOM;
            int x = e.getX();
            int y = e.getY();
            if (this.zoomLevel * factor >= max) {
                zoomHandler.startZoom(x, y, max);
            } else if (this.zoomLevel * factor <= min) {
                zoomHandler.startZoom(x, y, min);
            } else {
                zoomHandler.startZoom(x, y, this.zoomLevel * factor);
            }
        }
    }

    void setZoomExact(double level) {
        Point2D viewerMidPoint = parentViewer.getViewerMidpoint();
        zoomHandler.startZoom(viewerMidPoint.getX(), viewerMidPoint.getY(), level);
    }

    void setZoomLevel(double level) {
        this.zoomLevel = level;
        StaticController.setZoomLevel(level);
        EventBus.publish(new ViewerZoomChanged());
    }

    void rotateExact(double desiredDegrees) {
        double desiredRadians = Math.toRadians(desiredDegrees);
        double current = StaticController.getRotationRadians();
        double radiansChange = current - desiredRadians;
        rotateViewer(radiansChange);
        this.rotationDegree = desiredDegrees;
        StaticController.updateViewerRotation(-radiansChange, desiredDegrees);
        EventBus.publish(new ViewerTransformRotated());
    }

    private void rotateViewer(double angleRadians) {
        Point2D midpoint = parentViewer.getViewerMidpoint();
        this.parentViewer.rotate(midpoint.getX(), midpoint.getY(), angleRadians);
    }

    /**
     * Snaps a screen-space point to the scaled pixel grid defined by {@code snappingDivisor}
     * (e.g., 2.0f snaps to 0.5 scaled pixels; 1.0f snaps to whole pixels).
     */
    Point2D snapPointToGrid(Point2D input, float snappingDivisor) {
        AffineTransform worldToScreen = parentViewer.getWorldToScreen();
        Point2D anchor = worldToScreen.transform(new Point(0, 0), null);
        double scale = this.zoomLevel;
        double cursorRelX = (input.getX() - anchor.getX()) / scale;
        double cursorRelY = (input.getY() - anchor.getY()) / scale;
        double alignedCursorRelX = Math.round(cursorRelX * snappingDivisor) / snappingDivisor;
        double alignedCursorRelY = Math.round(cursorRelY * snappingDivisor) / snappingDivisor;
        double cursorX = anchor.getX() + alignedCursorRelX * scale;
        double cursorY = anchor.getY() + alignedCursorRelY * scale;
        input.setLocation(cursorX, cursorY);
        return input;
    }

    private final class SmoothZoomHandler {

        private static final int DELAY_MS = 6;
        private static final double SNAP_RATIO = 0.005;

        private final Timer zoomTimer;
        private double targetZoomLevel;
        private double currentZoomStep = 1.0;

        private double targetX;
        private double targetY;

        private SmoothZoomHandler() {
            zoomTimer = new Timer(DELAY_MS, e -> updateZoom());
        }

        void startZoom(double x, double y, double targetZoom) {
            this.currentZoomStep = ViewerCameraController.this.zoomLevel;

            if (zoomTimer.isRunning()) {
                double ratio = targetZoom / ViewerCameraController.this.zoomLevel;
                this.targetZoomLevel = this.targetZoomLevel * ratio;
            } else {
                this.targetZoomLevel = targetZoom;
            }

            this.targetZoomLevel = Math.max(ControlPredicates.MINIMUM_ZOOM,
                    Math.min(ControlPredicates.MAXIMUM_ZOOM, this.targetZoomLevel));
            this.targetX = x;
            this.targetY = y;

            double snapThreshold = this.targetZoomLevel * SNAP_RATIO;
            if (Math.abs(currentZoomStep - targetZoomLevel) < snapThreshold) {
                currentZoomStep = targetZoomLevel;
                applyZoomStep(currentZoomStep);
            } else {
                zoomTimer.start();
            }
        }

        private void updateZoom() {
            currentZoomStep *= Math.pow(targetZoomLevel / currentZoomStep, 0.12);
            applyZoomStep(currentZoomStep);

            double snapThreshold = this.targetZoomLevel * SNAP_RATIO;
            if (Math.abs(currentZoomStep - targetZoomLevel) < snapThreshold) {
                currentZoomStep = targetZoomLevel;
                applyZoomStep(currentZoomStep);
                zoomTimer.stop();
            }
        }

        private void applyZoomStep(double level) {
            double factor = level / ViewerCameraController.this.zoomLevel;
            parentViewer.zoom(targetX, targetY, factor, factor);
            ViewerCameraController.this.setZoomLevel(level);
            parentViewer.setRepaintQueued();
        }
    }
}
