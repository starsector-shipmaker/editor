package shipeditor.undo;

import lombok.extern.log4j.Log4j2;
import shipeditor.components.viewer.layers.LayerPainter;
import shipeditor.utility.UtilityEnums.EditCategory;

import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.IntSupplier;

/**
 * Utility for collapsing multiple edits posted during a batch operation into a single compound undo step.
 */
@Log4j2
public final class CompoundUndoHelper {

    private CompoundUndoHelper() {
    }

    /**
     * Runs {@code action} and merges all edits it posted to {@link UndoOverseer} into one compound edit,
     * so a single undo reverts the entire batch.
     */
    public static int runAsSingleUndoStep(String editName,
                                          LayerPainter painter,
                                          Object targetEntity,
                                          EditCategory category,
                                          IntSupplier action) {
        Deque<Edit> undoStack = UndoOverseer.getUndoStack();
        Edit marker = undoStack.peekFirst();

        int result = action.getAsInt();

        if (marker != null && !undoStack.contains(marker)) {
            log.debug("Undo stack was trimmed during batch operation '{}', leaving edits ungrouped", editName);
            return result;
        }
        List<Edit> posted = new ArrayList<>();
        while (!undoStack.isEmpty() && undoStack.peekFirst() != marker) {
            posted.add(undoStack.pollFirst());
        }
        if (posted.size() < 2) {
            for (int i = posted.size() - 1; i >= 0; i--) {
                undoStack.addFirst(posted.get(i));
            }
            return result;
        }
        log.debug("Grouping {} edits into compound edit '{}'", posted.size(), editName);
        CompoundBatchEdit compound = new CompoundBatchEdit(editName, painter, category);
        compound.setTargetEntity(targetEntity);
        for (int i = posted.size() - 1; i >= 0; i--) {
            compound.add(posted.get(i));
        }
        UndoOverseer.post(compound);
        return result;
    }

    private static final class CompoundBatchEdit extends AbstractEdit {
        private final String name;
        private final LayerPainter painter;
        private final EditCategory category;

        private CompoundBatchEdit(String name, LayerPainter painter, EditCategory category) {
            this.name = name;
            this.painter = painter;
            this.category = category;
        }

        @Override
        public void undo() {
            undoSubEdits();
        }

        @Override
        public void redo() {
            redoSubEdits();
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public EditCategory getCategory() {
            return category;
        }

        @Override
        public LayerPainter getLayerPainter() {
            return painter;
        }
    }
}
