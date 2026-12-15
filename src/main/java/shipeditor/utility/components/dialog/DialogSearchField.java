package shipeditor.utility.components.dialog;

import shipeditor.utility.components.widgets.SimpleDocumentListener;

import javax.swing.AbstractAction;
import javax.swing.JList;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.event.ActionEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.KeyEvent;

public final class DialogSearchField {

    private DialogSearchField() {
    }

    public static Runnable configure(JTextField field, Runnable applyFilter, JList<?> results, Runnable confirmResult) {
        Timer timer = new Timer(150, ignored -> applyFilter.run());
        timer.setRepeats(false);
        field.getDocument().addDocumentListener(new SimpleDocumentListener(timer::restart));

        Runnable applyPendingFilter = () -> {
            if (timer.isRunning()) {
                timer.stop();
                applyFilter.run();
            }
        };
        field.addActionListener(ignored -> {
            applyPendingFilter.run();
            if (confirmResult != null && results != null && results.getSelectedIndex() >= 0) {
                confirmResult.run();
            }
        });

        field.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "clearDialogSearch");
        field.getActionMap().put("clearDialogSearch", new AbstractAction() {
            @Override
            public boolean isEnabled() {
                return !field.getText().isEmpty();
            }

            @Override
            public void actionPerformed(ActionEvent event) {
                field.setText("");
                applyPendingFilter.run();
            }
        });

        if (results != null) {
            field.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0), "focusSearchResults");
            field.getActionMap().put("focusSearchResults", new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent event) {
                    applyPendingFilter.run();
                    if (results.getModel().getSize() == 0) return;
                    if (results.isSelectionEmpty()) results.setSelectedIndex(0);
                    results.requestFocusInWindow();
                }
            });
            if (confirmResult != null) {
                results.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "confirmSearchResult");
                results.getActionMap().put("confirmSearchResult", new AbstractAction() {
                    @Override
                    public void actionPerformed(ActionEvent event) {
                        applyPendingFilter.run();
                        if (results.getSelectedIndex() >= 0) confirmResult.run();
                    }
                });
            }
        }

        field.addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) return;
            if (field.isShowing()) {
                SwingUtilities.invokeLater(() -> {
                    if (field.isShowing()) field.requestFocusInWindow();
                });
            } else {
                applyPendingFilter.run();
            }
        });
        return applyPendingFilter;
    }
}
