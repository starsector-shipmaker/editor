package shipeditor.components.datafiles.trees;

import org.junit.jupiter.api.Test;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import java.lang.reflect.InvocationTargetException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class DataTreePanelTest {

    @Test
    void testHeadlessTreePanelInstantiation() throws InterruptedException, InvocationTargetException {
        SwingUtilities.invokeAndWait(() -> {
            assertDoesNotThrow(() -> {
                HullsTreePanel hullsPanel = new HullsTreePanel();
                assertNotNull(hullsPanel.getTree());
                assertVerticalDetailsLayout(hullsPanel, true);

                WeaponsTreePanel weaponsPanel = new WeaponsTreePanel();
                assertNotNull(weaponsPanel.getTree());
                assertVerticalDetailsLayout(weaponsPanel, false);

                WingsTreePanel wingsPanel = new WingsTreePanel();
                assertNotNull(wingsPanel.getTree());
                assertVerticalDetailsLayout(wingsPanel, true);

                ProjectilesTreePanel projectilesPanel = new ProjectilesTreePanel();
                assertNotNull(projectilesPanel.getTree());
                assertVerticalDetailsLayout(projectilesPanel, false);

                HullmodsTreePanel hullmodsPanel = new HullmodsTreePanel();
                assertNotNull(hullmodsPanel.getTree());
                assertVerticalDetailsLayout(hullmodsPanel, true);

                ShipSystemsTreePanel systemsPanel = new ShipSystemsTreePanel();
                assertNotNull(systemsPanel.getTree());
                assertVerticalDetailsLayout(systemsPanel, true);
            });
        });
    }

    private static void assertVerticalDetailsLayout(DataTreePanel panel, boolean expectCsvTab) {
        java.awt.BorderLayout layout = assertInstanceOf(java.awt.BorderLayout.class, panel.getLayout());
        JSplitPane splitter = assertInstanceOf(JSplitPane.class, layout.getLayoutComponent(java.awt.BorderLayout.CENTER));
        assertEquals(JSplitPane.VERTICAL_SPLIT, splitter.getOrientation());
        if (expectCsvTab) {
            JTabbedPane tabs = assertInstanceOf(JTabbedPane.class, splitter.getBottomComponent());
            assertEquals(2, tabs.getTabCount());
            assertEquals("Overview", tabs.getTitleAt(0));
            assertEquals("CSV Data", tabs.getTitleAt(1));
        } else {
            assertInstanceOf(JScrollPane.class, splitter.getBottomComponent());
        }
    }

}
