package shipeditor.utility.components.containers;

import org.junit.jupiter.api.Test;

import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Rectangle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextScrollPanelTest {

    @Test
    void returnsPositiveUnitAndBlockScrollIncrements() {
        TextScrollPanel panel = new TextScrollPanel(new BorderLayout());

        Rectangle viewport = new Rectangle(0, 0, 320, 480);
        assertTrue(panel.getScrollableUnitIncrement(viewport, SwingConstants.VERTICAL, 1) > 0);
        assertTrue(panel.getScrollableUnitIncrement(viewport, SwingConstants.HORIZONTAL, -1) > 0);

        assertEquals(464, panel.getScrollableBlockIncrement(viewport, SwingConstants.VERTICAL, 1));
        assertEquals(304, panel.getScrollableBlockIncrement(viewport, SwingConstants.HORIZONTAL, 1));

        assertTrue(panel.getScrollableBlockIncrement(null, SwingConstants.VERTICAL, 1) > 0);
        assertTrue(panel.getScrollableBlockIncrement(new Rectangle(0, 0, 8, 8), SwingConstants.VERTICAL, 1) > 0);
        assertTrue(panel.getScrollableTracksViewportWidth());
        assertFalse(panel.getScrollableTracksViewportHeight());
    }
}
