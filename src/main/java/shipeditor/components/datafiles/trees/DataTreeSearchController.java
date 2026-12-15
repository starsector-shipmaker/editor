package shipeditor.components.datafiles.trees;

import shipeditor.components.datafiles.entities.CSVEntry;
import shipeditor.persistence.database.IndexedFile;
import shipeditor.utility.components.UIConstants;
import shipeditor.utility.components.widgets.SimpleDocumentListener;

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
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public class DataTreeSearchController {

    private final DataTreePanel treePanel;
    private final JTree tree;
    private JTextField searchField;

    public DataTreeSearchController(DataTreePanel treePanel, JTree tree) {
        this.treePanel = treePanel;
        this.tree = tree;
    }

    public JPanel createSearchContainer() {
        searchField = new JTextField();
        searchField.putClientProperty("JTextField.placeholderText", "Find in tree...");
        searchField.setToolTipText("Find entries by name. Press Enter for the next match, Shift+Enter for the previous match, or Escape to clear.");
        javax.swing.Timer timer = new javax.swing.Timer(300, e -> selectFirstMatch());
        timer.setRepeats(false);
        
        searchField.getDocument().addDocumentListener(new SimpleDocumentListener(timer::restart));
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
        
        return wrapSearchField(searchField);
    }

    static JPanel createFilterContainer(String placeholder, String tooltip, String currentQuery,
                                        Consumer<String> applyFilter) {
        JTextField field = new JTextField(currentQuery);
        field.putClientProperty("JTextField.placeholderText", placeholder);
        field.setToolTipText(tooltip);
        Runnable apply = () -> applyFilter.accept(field.getText().strip());
        javax.swing.Timer timer = new javax.swing.Timer(300, e -> apply.run());
        timer.setRepeats(false);
        field.getDocument().addDocumentListener(new SimpleDocumentListener(timer::restart));
        field.addActionListener(e -> {
            timer.stop();
            apply.run();
        });
        field.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "clearSearch");
        field.getActionMap().put("clearSearch", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { field.setText(""); }
        });
        return wrapSearchField(field);
    }

    private static JPanel wrapSearchField(JTextField field) {
        JPanel container = new JPanel(new GridBagLayout());
        container.setBorder(UIConstants.EMPTY_BORDER);
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.weightx = 1.0;
        constraints.insets = new Insets(0, 0, 0, 0);
        container.add(field, constraints);
        return container;
    }

    void selectFirstMatch() {
        List<DefaultMutableTreeNode> nodes = getMatchingNodes(searchField.getText());
        if (!nodes.isEmpty()) {
            selectNode(nodes.get(0));
        }
    }

    private List<DefaultMutableTreeNode> getMatchingNodes(String input) {
        String query = input.strip().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return List.of();

        List<DefaultMutableTreeNode> matches = new ArrayList<>();
        DefaultMutableTreeNode rootNode = treePanel.getRootNode();
        Enumeration<TreeNode> allNodes = rootNode.depthFirstEnumeration();
        while (allNodes.hasMoreElements()) {
            if (allNodes.nextElement() instanceof DefaultMutableTreeNode node && node != rootNode
                    && matchesEntry(node.getUserObject(), query)) {
                matches.add(node);
            }
        }
        return matches;
    }

    private static boolean matchesEntry(Object entry, String query) {
        if (entry instanceof IndexedFile file) return matchesIndexedFile(file, query);
        if (entry instanceof CSVEntry csv && containsQuery(csv.getID(), query)) return true;
        return entry != null && containsQuery(entry.toString(), query);
    }

    static boolean matchesIndexedFile(IndexedFile file, String query) {
        return containsQuery(file.getEntityName(), query)
                || containsQuery(file.getEntityId(), query)
                || containsQuery(file.getFileName(), query)
                || containsQuery(file.getDesignation(), query);
    }

    static boolean containsQuery(String value, String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query);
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

}
