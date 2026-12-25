package shipeditor.utility.components.containers.trees;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import shipeditor.utility.themes.Themes;

import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.MutableTreeNode;
import javax.swing.tree.TreeCellRenderer;

import static org.junit.jupiter.api.Assertions.assertSame;

class SortableTreeTest {

    private LookAndFeel previousLaf;

    @BeforeEach
    void capturePreviousLaf() {
        previousLaf = UIManager.getLookAndFeel();
    }

    @AfterEach
    void restorePreviousLaf() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                if (previousLaf != null) {
                    UIManager.setLookAndFeel(previousLaf);
                } else {
                    FlatDarkLaf.setup();
                }
                Themes.setupColors();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Test
    void preservesCustomCellRendererAcrossThemeSwitches() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            FlatDarkLaf.setup();
            Themes.setupColors();

            TestSortableTree tree = new TestSortableTree(new DefaultMutableTreeNode("root"));
            TreeCellRenderer customRenderer = new DefaultTreeCellRenderer();
            tree.setCellRenderer(customRenderer);

            FlatLightLaf.setup();
            Themes.setupColors();
            tree.updateUI();

            assertSame(customRenderer, tree.getCellRenderer());
        });
    }

    private static final class TestSortableTree extends SortableTree {
        private TestSortableTree(DefaultMutableTreeNode root) {
            super(root);
        }

        @Override
        public void sortTreeModel(DefaultMutableTreeNode dragged, DefaultMutableTreeNode target, int index) {
        }

        @Override
        public MutableTreeNode handleAdditionToRoot(MutableTreeNode target) {
            return target;
        }
    }
}
