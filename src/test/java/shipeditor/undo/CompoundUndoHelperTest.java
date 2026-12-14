package shipeditor.undo;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import shipeditor.utility.UtilityEnums.EditCategory;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CompoundUndoHelperTest {

    private static final class RecordingEdit extends AbstractEdit {
        private final String name;
        private final List<String> log;

        private RecordingEdit(String name, List<String> log) {
            this.name = name;
            this.log = log;
        }

        @Override
        public void undo() {
            log.add("undo:" + name);
        }

        @Override
        public void redo() {
            log.add("redo:" + name);
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public EditCategory getCategory() {
            return EditCategory.VARIANT;
        }
    }

    @BeforeEach
    @AfterEach
    void resetStacks() {
        UndoOverseer.setPaused(false);
        UndoOverseer.getUndoStack().clear();
        UndoOverseer.getRedoStack().clear();
    }

    @Test
    void groupsMultipleEditsIntoSingleUndoRedoStep() {
        List<String> events = new ArrayList<>();
        Object target = new Object();

        int count = CompoundUndoHelper.runAsSingleUndoStep("Batch Install", null, target, EditCategory.VARIANT, () -> {
            UndoOverseer.post(new RecordingEdit("A", events));
            UndoOverseer.post(new RecordingEdit("B", events));
            UndoOverseer.post(new RecordingEdit("C", events));
            return 3;
        });

        assertEquals(3, count);
        assertEquals(1, UndoOverseer.getUndoStack().size());
        Edit compound = UndoOverseer.getUndoStack().peekFirst();
        assertNotNull(compound);
        assertEquals("Batch Install", compound.getName());
        assertSame(target, compound.getTargetEntity());

        UndoOverseer.getUndoAction().actionPerformed(null);
        assertEquals(List.of("undo:C", "undo:B", "undo:A"), events);

        events.clear();
        UndoOverseer.getRedoAction().actionPerformed(null);
        assertEquals(List.of("redo:A", "redo:B", "redo:C"), events);
    }

    @Test
    void preservesSingleEditWithoutWrapping() {
        List<String> events = new ArrayList<>();
        RecordingEdit single = new RecordingEdit("Only", events);

        int count = CompoundUndoHelper.runAsSingleUndoStep("Single", null, null, EditCategory.VARIANT, () -> {
            UndoOverseer.post(single);
            return 1;
        });

        assertEquals(1, count);
        assertEquals(1, UndoOverseer.getUndoStack().size());
        assertSame(single, UndoOverseer.getUndoStack().peekFirst());
    }
}
