package shipeditor.utility.components.containers;

import javax.swing.JPanel;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import java.awt.Dimension;
import java.awt.LayoutManager;
import java.awt.Rectangle;

public class TextScrollPanel extends JPanel implements Scrollable {

    private static final int DEFAULT_UNIT_INCREMENT = 16;

    public TextScrollPanel(LayoutManager layout) {
        super(layout);
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
        return DEFAULT_UNIT_INCREMENT;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
        if (visibleRect == null) {
            return DEFAULT_UNIT_INCREMENT;
        }
        int span = orientation == SwingConstants.VERTICAL ? visibleRect.height : visibleRect.width;
        return Math.max(DEFAULT_UNIT_INCREMENT, span - DEFAULT_UNIT_INCREMENT);
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return false;
    }

}
