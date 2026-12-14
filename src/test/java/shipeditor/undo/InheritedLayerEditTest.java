package shipeditor.undo;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import shipeditor.communication.EventBus;
import shipeditor.components.viewer.entities.BaseWorldPoint;
import shipeditor.components.viewer.layers.LayerPainter;
import shipeditor.components.viewer.layers.ViewerLayer;
import shipeditor.undo.edits.points.PointEdits.PointDragEdit;
import shipeditor.utility.UtilityEnums.EditCategory;

import java.awt.geom.Point2D;

import static org.junit.jupiter.api.Assertions.*;

class InheritedLayerEditTest {
    private static class TestPainter extends LayerPainter {
        TestPainter() {
            super(new ViewerLayer() {});
        }

        @Override
        public Point2D getEntityCenter() {
            return getSpriteCenter();
        }
    }

    private static class ParentEdit extends AbstractEdit {
        private final LayerPainter painter;

        ParentEdit(LayerPainter painter) {
            this.painter = painter;
        }

        @Override public void undo() { }
        @Override public void redo() { }
        @Override public String getName() { return "Test"; }
        @Override public EditCategory getCategory() { return EditCategory.NONE; }
    }

    private static class ChildEdit extends ParentEdit {
        ChildEdit(LayerPainter painter) {
            super(painter);
        }
    }

    @AfterEach
    void clearHistory() {
        UndoOverseer.getUndoStack().clear();
        UndoOverseer.getRedoStack().clear();
    }

    @Test
    void inheritedPainterIsFoundAndHistoryIsRemovedWithItsLayer() {
        TestPainter painter = new TestPainter();
        try {
            ChildEdit edit = new ChildEdit(painter);
            assertSame(painter, edit.getLayerPainter());
            UndoOverseer.post(edit);
            UndoOverseer.cleanupRemovedLayer(painter);
            assertTrue(UndoOverseer.getUndoStack().isEmpty());
        } finally {
            EventBus.unsubscribeByParent(painter);
        }
    }

    @Test
    void anchorMovementAdjustsNestedPointDragHistory() {
        BaseWorldPoint point = new BaseWorldPoint();
        Point2D oldPosition = new Point2D.Double(10, 20);
        Point2D newPosition = new Point2D.Double(15, 25);
        ParentEdit parent = new ParentEdit(null);
        ParentEdit nested = new ParentEdit(null);
        nested.add(new PointDragEdit(point, oldPosition, newPosition));
        parent.add(nested);
        UndoOverseer.post(parent);

        UndoOverseer.adjustPointEditsOffset(point, new Point2D.Double(3, 4));

        assertEquals(new Point2D.Double(7, 16), oldPosition);
        assertEquals(new Point2D.Double(12, 21), newPosition);
    }
}
