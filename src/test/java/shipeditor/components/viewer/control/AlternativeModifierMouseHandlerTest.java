package shipeditor.components.viewer.control;

import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;

import static org.junit.jupiter.api.Assertions.*;

class AlternativeModifierMouseHandlerTest {
    @Test
    void addsAltWithoutLosingMouseButtonOrOtherModifiers() {
        JPanel canvas = new JPanel();
        MouseEvent original = new MouseEvent(canvas, MouseEvent.MOUSE_DRAGGED, 123,
                InputEvent.CTRL_DOWN_MASK | InputEvent.BUTTON1_DOWN_MASK,
                12, 34, 112, 134, 0, false, MouseEvent.NOBUTTON);

        MouseEvent adjusted = AlternativeModifierMouseHandler.withAlternativeModifier(original, true);
        assertTrue(adjusted.isAltDown());
        assertTrue(adjusted.isControlDown());
        assertTrue((adjusted.getModifiersEx() & InputEvent.BUTTON1_DOWN_MASK) != 0);
        assertEquals(original.getPoint(), adjusted.getPoint());
        assertEquals(original.getWhen(), adjusted.getWhen());
        assertSame(original, AlternativeModifierMouseHandler.withAlternativeModifier(original, false));
    }
}
