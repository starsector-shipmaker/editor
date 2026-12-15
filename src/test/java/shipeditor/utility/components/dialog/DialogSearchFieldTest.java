package shipeditor.utility.components.dialog;

import org.junit.jupiter.api.Test;

import javax.swing.DefaultListModel;
import javax.swing.JList;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class DialogSearchFieldTest {

    @Test
    void enterUsesCurrentResultsAndDoesNotConfirmAnEmptyList() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JTextField field = new JTextField();
            DefaultListModel<String> model = new DefaultListModel<>();
            JList<String> results = new JList<>(model);
            AtomicReference<String> confirmed = new AtomicReference<>();
            Runnable filter = () -> {
                String query = field.getText().toLowerCase(Locale.ROOT);
                model.clear();
                model.addAll(List.of("Cannon", "Laser").stream().filter(item -> item.toLowerCase(Locale.ROOT).contains(query)).toList());
                if (!model.isEmpty()) results.setSelectedIndex(0);
            };
            DialogSearchField.configure(field, filter, results, () -> confirmed.set(results.getSelectedValue()));
            filter.run();
            assertEquals("Cannon", results.getSelectedValue());

            field.setText("laser");
            field.postActionEvent();
            assertEquals("Laser", confirmed.get());

            confirmed.set(null);
            field.setText("missing");
            field.postActionEvent();
            assertTrue(model.isEmpty());
            assertNull(confirmed.get());

            var escape = field.getActionMap().get(field.getInputMap().get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0)));
            assertTrue(escape.isEnabled());
            escape.actionPerformed(new ActionEvent(field, ActionEvent.ACTION_PERFORMED, ""));
            assertEquals("", field.getText());
            assertEquals(2, model.getSize());
            assertFalse(escape.isEnabled());
        });
    }

    @Test
    void typingRefreshesAFilterWithoutPressingEnter() throws Exception {
        CountDownLatch refreshed = new CountDownLatch(1);
        AtomicReference<String> appliedText = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            JTextField field = new JTextField();
            DialogSearchField.configure(field, () -> {
                appliedText.set(field.getText());
                refreshed.countDown();
            }, null, null);
            field.setText("initial");
            field.setText("updated");
        });
        assertTrue(refreshed.await(3, TimeUnit.SECONDS));
        assertEquals("updated", appliedText.get());
    }
}
