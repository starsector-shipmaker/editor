package shipeditor.components.viewer.control;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import lombok.Getter;
import shipeditor.communication.EventBus;
import shipeditor.communication.events.viewer.points.PointEvents.PointSelectedConfirmed;
import shipeditor.components.viewer.PrimaryViewer;
import shipeditor.components.viewer.layers.LayerPainter;
import shipeditor.components.viewer.painters.points.AbstractPointPainter;

import javax.swing.SwingUtilities;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;

/**
 * Tracks rectangular marquee drag selection and empty-canvas click deselection.
 */
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2"})
final class ViewerMarqueeSelector {

    private static final double DRAG_ACTIVATION_DISTANCE = 5.0;

    private final PrimaryViewer parentViewer;

    @Getter
    private boolean marqueeSelectionActive;

    @Getter
    private Point marqueeStartPoint;

    @Getter
    private Point marqueeEndPoint;

    ViewerMarqueeSelector(PrimaryViewer parentViewer) {
        this.parentViewer = parentViewer;
    }

    void begin(Point point) {
        this.marqueeStartPoint = point;
        this.marqueeEndPoint = point;
    }

    boolean updateDrag(Point currentPoint) {
        if (this.marqueeStartPoint == null) {
            return false;
        }
        if (this.marqueeStartPoint.distance(currentPoint) > DRAG_ACTIVATION_DISTANCE) {
            this.marqueeSelectionActive = true;
            this.marqueeEndPoint = currentPoint;
            this.parentViewer.setRepaintQueued();
            return true;
        }
        return false;
    }

    void finish(MouseEvent e) {
        if (this.marqueeSelectionActive && this.marqueeStartPoint != null && this.marqueeEndPoint != null) {
            this.marqueeSelectionActive = false;
            int x = Math.min(this.marqueeStartPoint.x, this.marqueeEndPoint.x);
            int y = Math.min(this.marqueeStartPoint.y, this.marqueeEndPoint.y);
            int w = Math.abs(this.marqueeStartPoint.x - this.marqueeEndPoint.x);
            int h = Math.abs(this.marqueeStartPoint.y - this.marqueeEndPoint.y);
            Rectangle rect = new Rectangle(x, y, w, h);

            LayerPainter activePainter = parentViewer.getSelectedLayer();
            if (activePainter != null) {
                AffineTransform worldToScreen = parentViewer.getWorldToScreen();
                boolean cumulative = e.isShiftDown() || e.isControlDown();
                for (AbstractPointPainter pointPainter : activePainter.getAllPainters()) {
                    pointPainter.selectPointsInRect(rect, worldToScreen, cumulative);
                }
            }
        } else if (this.marqueeStartPoint != null) {
            LayerPainter activePainter = parentViewer.getSelectedLayer();
            if (activePainter != null) {
                for (AbstractPointPainter pointPainter : activePainter.getAllPainters()) {
                    boolean clear = CanvasInteractionPolicy.shouldClearSelectionOnEmptyClick(
                            CanvasInteractionPolicy.canSelectPoints(pointPainter), e.isShiftDown(),
                            e.isControlDown(), e.isAltDown(), SwingUtilities.isLeftMouseButton(e));
                    if (clear) {
                        pointPainter.clearSelection();
                        EventBus.publish(new PointSelectedConfirmed(null));
                    }
                }
            }
        }
        this.marqueeStartPoint = null;
        this.marqueeEndPoint = null;
    }
}
