package shipeditor.components.viewer.control;

import org.junit.jupiter.api.Test;
import shipeditor.components.viewer.control.BoundsPlacement.Tool;

import static java.awt.event.InputEvent.CTRL_DOWN_MASK;
import static java.awt.event.InputEvent.SHIFT_DOWN_MASK;
import static org.junit.jupiter.api.Assertions.assertEquals;

class BoundsPlacementTest {
    @Test
    void escapeStopsPlacementUntilHeldKeysAreReleased() {
        BoundsPlacement placement = new BoundsPlacement();
        placement.select(Tool.ADD);
        placement.updateModifiers(CTRL_DOWN_MASK | SHIFT_DOWN_MASK);
        assertEquals(Tool.INSERT, placement.activeTool());
        placement.select(Tool.SELECT);
        placement.updateModifiers(CTRL_DOWN_MASK | SHIFT_DOWN_MASK);
        assertEquals(Tool.SELECT, placement.activeTool());
        placement.setHotkey(false, false);
        assertEquals(Tool.SELECT, placement.activeTool());
        placement.setHotkey(true, false);
        placement.setHotkey(true, true);
        assertEquals(Tool.ADD, placement.activeTool());
    }

    @Test
    void mouseModifiersOverrideThePersistentToolAndRecoverFromMissedKeyEvents() {
        BoundsPlacement placement = new BoundsPlacement();
        assertEquals(Tool.SELECT, placement.activeTool());
        placement.select(Tool.INSERT);
        placement.updateModifiers(SHIFT_DOWN_MASK);
        assertEquals(Tool.ADD, placement.activeTool());
        placement.updateModifiers(0);
        assertEquals(Tool.INSERT, placement.activeTool());
        placement.select(Tool.SELECT);
        placement.updateModifiers(CTRL_DOWN_MASK);
        assertEquals(Tool.INSERT, placement.activeTool());
        placement.updateModifiers(0);
        assertEquals(Tool.SELECT, placement.activeTool());
    }
}
