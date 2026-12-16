package shipeditor.components.viewer.control;

import java.awt.event.InputEvent;

/** Per-ship bounds tool with temporary keyboard overrides. */
public final class BoundsPlacement {
    public enum Tool { SELECT, ADD, INSERT }

    private static final int SHIFT = InputEvent.SHIFT_DOWN_MASK;
    private static final int CTRL = InputEvent.CTRL_DOWN_MASK;
    private Tool selected = Tool.SELECT;
    private int modifiers;
    private int suppressed;

    public void select(Tool tool) {
        selected = tool;
        // Escape must keep working even if the shortcut is still held.
        suppressed = modifiers;
    }

    public void setHotkey(boolean shift, boolean pressed) {
        int mask = shift ? SHIFT : CTRL;
        updateModifiers(pressed ? modifiers | mask : modifiers & ~mask);
    }

    public void updateModifiers(int mask) {
        modifiers = mask & (SHIFT | CTRL);
        suppressed &= modifiers;
    }

    public Tool activeTool() {
        int held = modifiers & ~suppressed;
        if ((held & CTRL) != 0) return Tool.INSERT;
        if ((held & SHIFT) != 0) return Tool.ADD;
        return selected;
    }
}
