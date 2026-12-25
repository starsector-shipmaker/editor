package shipeditor.components.viewer.control;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import shipeditor.communication.EventBus;
import shipeditor.communication.events.components.ComponentEvents.DeleteButtonPressed;

import javax.swing.JTextField;
import javax.swing.JTree;
import java.awt.event.KeyEvent;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ViewerKeyShortcutHandlerTest {

    @BeforeEach
    @AfterEach
    void resetBus() {
        EventBus.reset();
    }

    @Test
    void backspaceCopyAndPasteAreIgnoredWhenCanvasLacksFocus() {
        AtomicInteger deletes = new AtomicInteger();
        Object token = new Object();
        EventBus.subscribe(token, DeleteButtonPressed.class, e -> deletes.incrementAndGet());

        ViewerKeyShortcutHandler handler = new ViewerKeyShortcutHandler(null, () -> { });
        JTextField textField = new JTextField("hello");
        JTree tree = new JTree();

        KeyEvent textBackspace = new KeyEvent(
                textField, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0,
                KeyEvent.VK_BACK_SPACE, KeyEvent.CHAR_UNDEFINED);
        handler.handleKeyPressed(textBackspace, textField);
        assertFalse(textBackspace.isConsumed());

        KeyEvent treeBackspace = new KeyEvent(
                tree, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0,
                KeyEvent.VK_BACK_SPACE, KeyEvent.CHAR_UNDEFINED);
        handler.handleKeyPressed(treeBackspace, tree);
        assertFalse(treeBackspace.isConsumed());

        KeyEvent nullFocusBackspace = new KeyEvent(
                tree, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0,
                KeyEvent.VK_BACK_SPACE, KeyEvent.CHAR_UNDEFINED);
        handler.handleKeyPressed(nullFocusBackspace, null);
        assertFalse(nullFocusBackspace.isConsumed());

        KeyEvent treeCopy = new KeyEvent(
                tree, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), KeyEvent.CTRL_DOWN_MASK,
                KeyEvent.VK_C, 'c');
        handler.handleKeyPressed(treeCopy, tree);
        assertFalse(treeCopy.isConsumed());

        KeyEvent treePaste = new KeyEvent(
                tree, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), KeyEvent.CTRL_DOWN_MASK,
                KeyEvent.VK_V, 'v');
        handler.handleKeyPressed(treePaste, tree);
        assertFalse(treePaste.isConsumed());

        assertEquals(0, deletes.get());
    }
}
