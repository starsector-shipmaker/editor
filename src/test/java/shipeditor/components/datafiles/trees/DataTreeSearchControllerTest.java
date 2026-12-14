package shipeditor.components.datafiles.trees;

import org.junit.jupiter.api.Test;
import shipeditor.communication.EventBus;
import shipeditor.components.ComponentEnums.OpenDataTarget;

import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import java.awt.event.ActionEvent;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class DataTreeSearchControllerTest {
    @Test
    void navigatesMatchesAndClearsWithoutLosingSelection() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            TestPanel panel = new TestPanel();
            try {
                DefaultMutableTreeNode root = panel.getRootNode();
                DefaultMutableTreeNode first = new DefaultMutableTreeNode("Alpha one");
                DefaultMutableTreeNode second = new DefaultMutableTreeNode("Alpha two");
                root.add(first);
                root.add(second);
                ((DefaultTreeModel) panel.getTree().getModel()).reload();

                JPanel search = new DataTreeSearchController(panel, panel.getTree()).createSearchContainer();
                JTextField field = (JTextField) search.getComponent(0);
                field.setText("alpha");
                runAction(field, "nextMatch");
                assertSame(first, panel.getTree().getSelectionPath().getLastPathComponent());
                runAction(field, "nextMatch");
                assertSame(second, panel.getTree().getSelectionPath().getLastPathComponent());
                runAction(field, "nextMatch");
                assertSame(first, panel.getTree().getSelectionPath().getLastPathComponent());
                runAction(field, "previousMatch");
                assertSame(second, panel.getTree().getSelectionPath().getLastPathComponent());
                runAction(field, "clearSearch");
                assertEquals("", field.getText());
                assertSame(second, panel.getTree().getSelectionPath().getLastPathComponent());
            } finally {
                EventBus.unsubscribeByParent(panel);
            }
        });
    }

    private static void runAction(JTextField field, String name) {
        field.getActionMap().get(name).actionPerformed(new ActionEvent(field, ActionEvent.ACTION_PERFORMED, name));
    }

    private static class TestPanel extends DataTreePanel {
        TestPanel() { super("Root"); }
        @Override protected boolean isDataLoaded() { return true; }
        @Override protected void initTreePanelListeners(JPanel panel) { }
        @Override protected List<DefaultMutableTreeNode> buildTreeNodesBackground() { return List.of(); }
        @Override protected String getTooltipForEntry(Object entry) { return null; }
        @Override protected Class<?> getEntryClass() { return String.class; }
        @Override protected void openEntryPath(OpenDataTarget target) { }
    }
}
