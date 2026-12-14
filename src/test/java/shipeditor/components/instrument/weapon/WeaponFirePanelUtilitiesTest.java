package shipeditor.components.instrument.weapon;

import org.junit.jupiter.api.Test;

import javax.swing.JTextField;
import java.awt.event.FocusEvent;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class WeaponFirePanelUtilitiesTest {
    @Test
    void commitsChangedTextWhenFocusLeavesField() {
        AtomicReference<String> saved = new AtomicReference<>();
        JTextField field = WeaponFirePanelUtilities.createTextField(null, () -> true, saved::set, () -> { });
        field.setText("old");
        FocusEvent gained = new FocusEvent(field, FocusEvent.FOCUS_GAINED);
        for (var listener : field.getFocusListeners()) listener.focusGained(gained);
        FocusEvent lost = new FocusEvent(field, FocusEvent.FOCUS_LOST);
        for (var listener : field.getFocusListeners()) listener.focusLost(lost);
        assertNull(saved.get());
        field.setText("new");
        for (var listener : field.getFocusListeners()) listener.focusLost(lost);
        assertEquals("new", saved.get());
    }
}
