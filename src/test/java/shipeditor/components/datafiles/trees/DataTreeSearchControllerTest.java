package shipeditor.components.datafiles.trees;

import org.junit.jupiter.api.Test;
import shipeditor.communication.EventBus;
import shipeditor.components.ComponentEnums.OpenDataTarget;
import shipeditor.persistence.database.IndexedFile;

import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.ActionEvent;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void findsIndexedEntriesByFilenameAndIdInsideCollapsedPackages() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            TestPanel panel = new TestPanel();
            try {
                DefaultMutableTreeNode packageNode = new DefaultMutableTreeNode("Example mod");
                DefaultMutableTreeNode match = new DefaultMutableTreeNode(IndexedFile.builder()
                        .entityName("Displayed Name").entityId("internal_id").fileName("other-filename.proj").build());
                packageNode.add(match);
                panel.getRootNode().add(packageNode);
                ((DefaultTreeModel) panel.getTree().getModel()).reload();

                JPanel search = new DataTreeSearchController(panel, panel.getTree()).createSearchContainer();
                JTextField field = (JTextField) search.getComponent(0);
                field.setText("  OTHER-FILENAME.PROJ  ");
                runAction(field, "nextMatch");
                assertSame(match, panel.getTree().getLastSelectedPathComponent());

                panel.getTree().clearSelection();
                field.setText("internal_id");
                runAction(field, "nextMatch");
                assertSame(match, panel.getTree().getLastSelectedPathComponent());
            } finally {
                EventBus.unsubscribeByParent(panel);
            }
        });
    }

    @Test
    void hullAndWeaponFiltersRevealMatchingLeaves() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            String previousHullQuery = ShipFilterPanel.getCurrentTextFilter();
            String previousWeaponQuery = WeaponFilterPanel.getCurrentTextFilter();
            List<DataTreePanel> panels = List.of(new HullsTreePanel(), new WeaponsTreePanel());
            try {
                for (DataTreePanel panel : panels) {
                    JTextField field = findTextField(panel);
                    field.setText("  matching-id  ");
                    field.postActionEvent();
                    String currentQuery = panel instanceof HullsTreePanel ? ShipFilterPanel.getCurrentTextFilter()
                            : WeaponFilterPanel.getCurrentTextFilter();
                    assertEquals("matching-id", currentQuery);

                    DefaultMutableTreeNode folder = new DefaultMutableTreeNode("Example mod");
                    DefaultMutableTreeNode match = new DefaultMutableTreeNode("matching-id");
                    folder.add(match);
                    panel.getRootNode().add(folder);
                    panel.sortAndExpandTree();
                    panel.onTreePopulated();
                    assertTrue(panel.getTree().getRowForPath(new TreePath(match.getPath())) >= 0);
                    runAction(field, "clearSearch");
                    field.postActionEvent();
                    assertEquals("", panel instanceof HullsTreePanel ? ShipFilterPanel.getCurrentTextFilter()
                            : WeaponFilterPanel.getCurrentTextFilter());
                }
            } finally {
                panels.forEach(EventBus::unsubscribeByParent);
                ShipFilterPanel.setCurrentTextFilter(previousHullQuery);
                WeaponFilterPanel.setCurrentTextFilter(previousWeaponQuery);
            }
        });
    }

    private static JTextField findTextField(Container panel) {
        for (Component child : panel.getComponents()) {
            if (child instanceof JTextField field) return field;
            if (child instanceof Container container) {
                JTextField field = findTextField(container);
                if (field != null) return field;
            }
        }
        return null;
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
