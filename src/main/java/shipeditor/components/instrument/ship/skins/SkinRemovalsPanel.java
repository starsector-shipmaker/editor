package shipeditor.components.instrument.ship.skins;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import shipeditor.utility.text.StringManager;

import shipeditor.components.ComponentEnums.EditorInstrument;
import shipeditor.components.datafiles.entities.HullmodCSVEntry;
import shipeditor.components.datafiles.entities.WingCSVEntry;
import shipeditor.components.viewer.layers.ship.data.ShipSkin;
import shipeditor.representation.GameDataRepository;
import shipeditor.undo.UndoOverseer;
import shipeditor.undo.edits.features.SkinOverrideEdits.SkinListOverrideEdit;
import shipeditor.utility.components.ComponentUtilities;
import shipeditor.utility.components.UIConstants;
import shipeditor.utility.themes.Themes;
import org.kordamp.ikonli.boxicons.BoxiconsRegular;
import org.kordamp.ikonli.swing.FontIcon;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2", "MS_EXPOSE_REP"})
public class SkinRemovalsPanel extends AbstractSkinOverridesPanel<AbstractTableModel> {

    private final JPanel contentContainer;

    public SkinRemovalsPanel() {
        super(EditorInstrument.SKIN_REMOVALS);
        this.setLayout(new BorderLayout());

        JPanel headerPanel = createChooserPanel();

        JPanel topContainer = new JPanel(new BorderLayout());
        topContainer.add(headerPanel, BorderLayout.PAGE_START);
        topContainer.add(statusLabel, BorderLayout.CENTER);

        contentContainer = new JPanel();
        contentContainer.setLayout(new BoxLayout(contentContainer, BoxLayout.Y_AXIS));

        JScrollPane scrollPane = new JScrollPane(contentContainer);
        scrollPane.setBorder(UIConstants.EMPTY_BORDER);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);

        this.add(topContainer, BorderLayout.PAGE_START);
        this.add(scrollPane, BorderLayout.CENTER);

        this.initEventListening();
    }

    @Override
    protected void refreshContent() {
        updateSkinChooser();
        contentContainer.removeAll();

        if (cachedPainter == null || cachedPainter.isUninitialized()) {
            statusLabel.setText(StringManager.getString("NO_SHIP_LAYER_SELECTED"));
            contentContainer.revalidate();
            contentContainer.repaint();
            return;
        }

        ShipSkin activeSkin = cachedPainter.getActiveSkin();
        boolean isSkinActive = activeSkin != null && !activeSkin.isBase();

        if (isSkinActive) {
            statusLabel.setText(StringManager.getString("SKIN") + activeSkin);
        } else {
            statusLabel.setText(StringManager.getString("NO_SKIN_ACTIVE_SELECT_A_SKIN_IN_THE_SKIN_DATA_TAB"));
        }

        contentContainer.add(createRemovalListPanel("Remove Weapon Slots", activeSkin,
                isSkinActive ? activeSkin::getRemoveWeaponSlots : () -> null,
                isSkinActive ? activeSkin::setRemoveWeaponSlots : list -> {},
                String.class, "Enter Slot ID", isSkinActive));

        contentContainer.add(createRemovalListPanel("Remove Engine Slots", activeSkin,
                isSkinActive ? activeSkin::getRemoveEngineSlots : () -> null,
                isSkinActive ? activeSkin::setRemoveEngineSlots : list -> {},
                Integer.class, "Enter Engine Index (e.g. 0)", isSkinActive));

        contentContainer.add(createRemovalListPanel("Remove Built-in Weapons", activeSkin,
                isSkinActive ? activeSkin::getRemoveBuiltInWeapons : () -> null,
                isSkinActive ? activeSkin::setRemoveBuiltInWeapons : list -> {},
                String.class, "Enter Slot ID", isSkinActive));

        contentContainer.add(createRemovalListPanel("Remove Built-in Hullmods", activeSkin,
                isSkinActive ? activeSkin::getRemoveBuiltInMods : () -> null,
                isSkinActive ? activeSkin::setRemoveBuiltInMods : list -> {},
                HullmodCSVEntry.class, "Enter Hullmod ID", isSkinActive));

        contentContainer.add(createRemovalListPanel("Remove Built-in Wings", activeSkin,
                isSkinActive ? activeSkin::getRemoveBuiltInWings : () -> null,
                isSkinActive ? activeSkin::setRemoveBuiltInWings : list -> {},
                WingCSVEntry.class, "Enter Wing ID", isSkinActive));

        contentContainer.add(Box.createVerticalGlue());
        contentContainer.revalidate();
        contentContainer.repaint();
    }

    private <T> JPanel createRemovalListPanel(String title, ShipSkin skin,
                                              Supplier<List<T>> getter, Consumer<List<T>> setter,
                                              Class<T> typeClass, String inputHint,
                                              boolean isSkinActive) {
        JPanel panel = new JPanel(new BorderLayout());
        ComponentUtilities.outfitPanelWithTitle(panel, title);

        List<T> currentList = getter.get();
        if (currentList == null) currentList = new ArrayList<>();

        DefaultListModel<String> listModel = new DefaultListModel<>();
        for (T item : currentList) {
            if (item instanceof HullmodCSVEntry entry) {
                listModel.addElement(entry.getID());
            } else if (item instanceof WingCSVEntry entry) {
                listModel.addElement(entry.getID());
            } else {
                listModel.addElement(String.valueOf(item));
            }
        }

        JList<String> jList = new JList<>(listModel);
        jList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        jList.setVisibleRowCount(4);
        jList.setEnabled(isSkinActive);
        jList.setToolTipText("Right-click or press Delete to remove selected entry");
        JScrollPane scrollPane = new JScrollPane(jList);
        panel.add(scrollPane, BorderLayout.CENTER);

        Runnable removeSelected = () -> {
            if (!isSkinActive || skin == null) return;
            int selected = jList.getSelectedIndex();
            if (selected != -1) {
                List<T> newList = new ArrayList<>(getter.get());
                newList.remove(selected);
                if (newList.isEmpty()) newList = null;

                var edit = new SkinListOverrideEdit<>(setter, getter.get(), newList, EditorInstrument.SKIN_REMOVALS, skin);
                UndoOverseer.post(edit);
                edit.redo();
            }
        };

        jList.getInputMap(JComponent.WHEN_FOCUSED).put(
                KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_DELETE, 0), "removeEntry");
        jList.getInputMap(JComponent.WHEN_FOCUSED).put(
                KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_BACK_SPACE, 0), "removeEntry");
        jList.getActionMap().put("removeEntry", new RunnableAction(removeSelected));
        jList.addMouseListener(new RemovalPopupMouseAdapter(jList, isSkinActive, removeSelected));

        JPanel controlPanel = new JPanel(new BorderLayout(4, 0));
        JTextField inputField = new JTextField();
        inputField.setToolTipText(inputHint);
        inputField.putClientProperty("JTextField.placeholderText", inputHint);
        inputField.setEnabled(isSkinActive);
        JButton addButton = new JButton(StringManager.getString("ADD_1"),
                FontIcon.of(BoxiconsRegular.PLUS_CIRCLE, 14, Themes.getIconColor()));
        addButton.setMargin(new Insets(1, 6, 1, 6));
        addButton.setEnabled(isSkinActive);

        Runnable addEntry = () -> {
            if (!isSkinActive || skin == null) return;
            String text = inputField.getText().trim();
            if (text.isEmpty() || listModel.contains(text)) return;

            T item = parseInput(text, typeClass);
            if (item != null) {
                List<T> newList = new ArrayList<>(getter.get() != null ? getter.get() : new ArrayList<>());
                newList.add(item);

                var edit = new SkinListOverrideEdit<>(setter, getter.get(), newList, EditorInstrument.SKIN_REMOVALS, skin);
                UndoOverseer.post(edit);
                edit.redo();
            }
        };

        addButton.addActionListener(e -> addEntry.run());
        inputField.addActionListener(e -> addEntry.run());

        controlPanel.add(inputField, BorderLayout.CENTER);
        controlPanel.add(addButton, BorderLayout.LINE_END);
        controlPanel.setBorder(new EmptyBorder(4, 0, 0, 0));

        panel.add(controlPanel, BorderLayout.PAGE_END);
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 160));

        return panel;
    }

    @SuppressWarnings("unchecked")
    private <T> T parseInput(String input, Class<T> typeClass) {
        if (typeClass == String.class) {
            return (T) input;
        } else if (typeClass == Integer.class) {
            try {
                return (T) Integer.valueOf(input);
            } catch (NumberFormatException e) {
                return null;
            }
        } else if (typeClass == HullmodCSVEntry.class) {
            HullmodCSVEntry entry = GameDataRepository.retrieveHullmodCSVEntryByID(input);
            if (entry == null) {
                JOptionPane.showMessageDialog(this, StringManager.getString("UNKNOWN_HULLMOD_ID_MSG") + input, "Error", JOptionPane.ERROR_MESSAGE);
            }
            return (T) entry;
        } else if (typeClass == WingCSVEntry.class) {
            WingCSVEntry entry = GameDataRepository.retrieveWingCSVEntryByID(input);
            if (entry == null) {
                JOptionPane.showMessageDialog(this, StringManager.getString("UNKNOWN_WING_ID_MSG") + input, "Error", JOptionPane.ERROR_MESSAGE);
            }
            return (T) entry;
        }
        return null;
    }

    private static final class RunnableAction extends AbstractAction {
        private final Runnable action;

        private RunnableAction(Runnable action) {
            this.action = action;
        }

        @Override
        public void actionPerformed(java.awt.event.ActionEvent e) {
            action.run();
        }
    }

    private static final class RemovalPopupMouseAdapter extends java.awt.event.MouseAdapter {
        private final JList<String> list;
        private final boolean skinActive;
        private final Runnable removeSelected;

        private RemovalPopupMouseAdapter(JList<String> list, boolean skinActive, Runnable removeSelected) {
            this.list = list;
            this.skinActive = skinActive;
            this.removeSelected = removeSelected;
        }

        @Override
        public void mousePressed(java.awt.event.MouseEvent e) {
            if (SwingUtilities.isRightMouseButton(e) && skinActive) {
                int idx = list.locationToIndex(e.getPoint());
                if (idx >= 0) {
                    list.setSelectedIndex(idx);
                    JPopupMenu menu = new JPopupMenu();
                    JMenuItem removeItem = new JMenuItem(StringManager.getString("REMOVE"));
                    removeItem.addActionListener(ev -> removeSelected.run());
                    menu.add(removeItem);
                    menu.show(list, e.getX(), e.getY());
                }
            }
        }
    }
}
