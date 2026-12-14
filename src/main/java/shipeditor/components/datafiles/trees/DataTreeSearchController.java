package shipeditor.components.datafiles.trees;

import shipeditor.utility.components.UIConstants;

import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.AbstractAction;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

public class DataTreeSearchController {

    private final DataTreePanel treePanel;
    private final JTree tree;
    private JTextField searchField;

    public DataTreeSearchController(DataTreePanel treePanel, JTree tree) {
        this.treePanel = treePanel;
        this.tree = tree;
    }

    public JPanel createSearchContainer() {
        JPanel searchContainer = new JPanel(new GridBagLayout());
        searchContainer.setBorder(UIConstants.EMPTY_BORDER);
        searchField = new JTextField();
        searchField.putClientProperty("JTextField.placeholderText", "Find in tree...");
        searchField.setToolTipText("Find entries by name. Press Enter for the next match, Shift+Enter for the previous match, or Escape to clear.");
        // Set the constraints for the search field.
        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0; // Allow horizontal expansion.
        gridBagConstraints.insets = new Insets(0, 0, 0, 0); // Set padding.
        // Add the search field to the container with the specified constraints.
        searchContainer.add(searchField, gridBagConstraints);
        
        javax.swing.Timer timer = new javax.swing.Timer(300, e -> {
            String query = searchField.getText();
            if (query.isEmpty()) {
                return;
            }
            List<DefaultMutableTreeNode> nodes = getMatchingNodes(query);
            if (!nodes.isEmpty()) {
                selectNode(nodes.get(0));
            }
        });
        timer.setRepeats(false);
        
        searchField.getDocument().addDocumentListener(new TimerRestartListener(timer));
        searchField.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "nextMatch");
        searchField.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, KeyEvent.SHIFT_DOWN_MASK), "previousMatch");
        searchField.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "clearSearch");
        searchField.getActionMap().put("nextMatch", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { timer.stop(); selectRelativeMatch(1); }
        });
        searchField.getActionMap().put("previousMatch", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { timer.stop(); selectRelativeMatch(-1); }
        });
        searchField.getActionMap().put("clearSearch", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { searchField.setText(""); }
        });
        
        return searchContainer;
    }

    private List<DefaultMutableTreeNode> getMatchingNodes(String input) {
        DefaultMutableTreeNode rootNode = treePanel.getRootNode();
        Enumeration<TreeNode> allNodes = rootNode.depthFirstEnumeration();
        Spliterator<TreeNode> spliterator = Spliterators.spliteratorUnknownSize(
                allNodes.asIterator(), Spliterator.ORDERED);
        Stream<TreeNode> stream = StreamSupport.stream(spliterator, false);
        return stream
                .filter(node -> node instanceof DefaultMutableTreeNode)
                .map(node -> (DefaultMutableTreeNode) node)
                .filter(node -> node != rootNode)
                .filter(node -> {
                    Object userObject = node.getUserObject();
                    if (userObject == null) return false;
                    String toString = userObject.toString().toLowerCase(Locale.ROOT);
                    return toString.contains(input.toLowerCase(java.util.Locale.ROOT));
                })
                .collect(Collectors.toList());
    }

    private void selectRelativeMatch(int direction) {
        String query = searchField.getText();
        if (query.isEmpty()) return;
        List<DefaultMutableTreeNode> nodes = getMatchingNodes(query);
        if (nodes.isEmpty()) return;
        TreePath current = tree.getSelectionPath();
        Object selected = current != null ? current.getLastPathComponent() : null;
        int index = nodes.indexOf(selected);
        int next = index < 0 ? (direction > 0 ? 0 : nodes.size() - 1)
                : Math.floorMod(index + direction, nodes.size());
        selectNode(nodes.get(next));
    }

    private void selectNode(DefaultMutableTreeNode node) {
        TreePath path = new TreePath(node.getPath());
        tree.setSelectionPath(path);
        tree.scrollPathToVisible(path);
    }

    private static class TimerRestartListener implements javax.swing.event.DocumentListener {
        private final javax.swing.Timer timer;

        public TimerRestartListener(javax.swing.Timer timer) {
            this.timer = timer;
        }

        @Override
        public void insertUpdate(javax.swing.event.DocumentEvent e) { timer.restart(); }
        @Override
        public void removeUpdate(javax.swing.event.DocumentEvent e) { timer.restart(); }
        @Override
        public void changedUpdate(javax.swing.event.DocumentEvent e) { timer.restart(); }
    }
}
