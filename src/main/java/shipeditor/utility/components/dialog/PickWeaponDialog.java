package shipeditor.utility.components.dialog;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import lombok.extern.log4j.Log4j2;
import shipeditor.components.datafiles.entities.WeaponCSVEntry;
import shipeditor.components.viewer.entities.weapon.WeaponSlotPoint;
import shipeditor.components.viewer.layers.ship.ShipPainter;
import shipeditor.components.viewer.layers.ship.data.ShipSkin;
import shipeditor.representation.GameDataRepository;
import shipeditor.representation.weapon.WeaponEnums.WeaponType;
import shipeditor.utility.text.StringManager;
import shipeditor.utility.themes.Themes;

import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionListener;
import java.awt.event.HierarchyEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

@Log4j2
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2"})
public class PickWeaponDialog extends JPanel {

    private final WeaponSlotPoint slotPoint;
    private final WeaponPickerCatalog catalog;
    private final Runnable onDoubleClick;

    private DefaultListModel<WeaponCSVEntry> listModel;
    private JList<WeaponCSVEntry> weaponList;

    private JTextField searchField;
    private JComboBox<String> packageComboBox;
    private JComboBox<String> typeComboBox;
    private JComboBox<String> sizeComboBox;
    private JCheckBox slotCompatibilityCheckBox;
    private JLabel countLabel;

    private WeaponPreviewPanel previewPanel;
    private WeaponCSVEntry selectedWeapon;
    private boolean okGuardInstalled;

    public PickWeaponDialog(WeaponSlotPoint slotPoint, Runnable onDoubleClick) {
        this.slotPoint = slotPoint;
        this.onDoubleClick = onDoubleClick;
        Path shipPackage = resolveShipPackage(slotPoint);
        this.catalog = WeaponPickerCatalog.loadFromEnvironment(shouldExcludeBuiltInWeapons(), shipPackage);

        this.setLayout(new BorderLayout(6, 6));
        this.setBorder(new EmptyBorder(8, 8, 8, 8));
        this.setPreferredSize(new Dimension(820, 560));

        this.add(createFilterPanel(), BorderLayout.PAGE_START);
        this.add(createCenterSplitPane(), BorderLayout.CENTER);

        this.applyFilters();

        this.addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && this.isShowing()) {
                installOkGuard();
            }
        });
    }

    /**
     * @return the reason the currently selected weapon cannot be installed into the slot,
     * or empty if it fits (or there is no slot/selection to check against).
     */
    public Optional<String> getSelectedIncompatibilityReason() {
        return getIncompatibilityReason(getSelectedWeapon());
    }

    public WeaponCSVEntry getSelectedWeapon() {
        return selectedWeapon != null ? selectedWeapon : weaponList.getSelectedValue();
    }

    private Optional<String> getIncompatibilityReason(WeaponCSVEntry weapon) {
        if (slotPoint == null || weapon == null) {
            return Optional.empty();
        }
        return WeaponType.getIncompatibilityReason(slotPoint, weapon);
    }

    private void confirmSelection() {
        selectedWeapon = weaponList.getSelectedValue();
        if (selectedWeapon == null || onDoubleClick == null) {
            return;
        }
        Optional<String> reason = getIncompatibilityReason(selectedWeapon);
        if (reason.isPresent()) {
            log.debug("Blocked confirmation of weapon {} for slot {}: {}", selectedWeapon.getWeaponID(),
                    slotPoint.getId(), reason.get());
            showIncompatibleMessage(reason.get());
            return;
        }
        onDoubleClick.run();
    }

    private void showIncompatibleMessage(String reason) {
        previewPanel.showIncompatibleStatus(slotPoint, reason);
        JOptionPane.showMessageDialog(this, reason, "Weapon cannot be installed", JOptionPane.WARNING_MESSAGE);
    }

    private void installOkGuard() {
        if (okGuardInstalled || slotPoint == null) {
            return;
        }
        try {
            JOptionPane pane = (JOptionPane) SwingUtilities.getAncestorOfClass(JOptionPane.class, this);
            if (pane == null) {
                return;
            }
            JButton okButton = findFirstButton(pane);
            if (okButton == null) {
                log.debug("OK button not found in option pane, incompatible-weapon guard not installed");
                return;
            }
            log.debug("Installing incompatible weapon guard on OK button '{}'", okButton.getText());
            ActionListener[] originals = okButton.getActionListeners();
            for (ActionListener original : originals) {
                okButton.removeActionListener(original);
            }
            okButton.addActionListener(event -> {
                Optional<String> reason = getSelectedIncompatibilityReason();
                if (reason.isPresent()) {
                    showIncompatibleMessage(reason.get());
                    return;
                }
                for (ActionListener original : originals) {
                    original.actionPerformed(event);
                }
            });
            okGuardInstalled = true;
        } catch (RuntimeException e) {
            log.error("Failed to install OK button guard on weapon picker", e);
        }
    }

    private JButton findFirstButton(Container container) {
        for (Component child : container.getComponents()) {
            if (child == this) {
                continue;
            }
            if (child instanceof JButton button) {
                return button;
            }
            if (child instanceof Container nested) {
                JButton found = findFirstButton(nested);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static Path resolveShipPackage(WeaponSlotPoint point) {
        if (point == null) {
            return null;
        }
        ShipPainter shipPainter = point.getParent();
        if (shipPainter != null) {
            ShipSkin activeSkin = shipPainter.getActiveSkin();
            if (activeSkin != null && !activeSkin.isBase()) {
                return activeSkin.getContainingPackage();
            }
            var shipHull = shipPainter.getParentLayer().getHull();
            if (shipHull != null) {
                var shipEntry = GameDataRepository.retrieveShipCSVEntryByID(shipHull.getHullID());
                if (shipEntry != null) {
                    return shipEntry.getPackageFolderPath();
                }
            }
        }
        return null;
    }

    private boolean shouldExcludeBuiltInWeapons() {
        return slotPoint == null || slotPoint.isFittable();
    }

    private JPanel createFilterPanel() {
        JPanel filterPanel = new JPanel();
        filterPanel.setLayout(new BoxLayout(filterPanel, BoxLayout.Y_AXIS));
        filterPanel.setBorder(new CompoundBorder(
                new LineBorder(Themes.getBorderColor(), 1, true),
                new EmptyBorder(6, 8, 6, 8)
        ));

        JPanel row1 = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(2, 4, 2, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0;
        row1.add(new JLabel(StringManager.getString("SEARCH_1")), gbc);

        gbc.gridx = 1;
        gbc.weightx = 0.55;
        searchField = new JTextField();
        searchField.setToolTipText(StringManager.getString("FILTER_WEAPONS_BY_ID_OR_NAME_SUBSTRING"));
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applyFilters(); }
            @Override public void removeUpdate(DocumentEvent e) { applyFilters(); }
            @Override public void changedUpdate(DocumentEvent e) { applyFilters(); }
        });
        searchField.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_DOWN && weaponList != null && listModel.getSize() > 0) {
                    weaponList.requestFocusInWindow();
                    if (weaponList.getSelectedIndex() == -1) {
                        weaponList.setSelectedIndex(0);
                    }
                } else if (e.getKeyCode() == KeyEvent.VK_ENTER && onDoubleClick != null) {
                    confirmSelection();
                }
            }
        });
        row1.add(searchField, gbc);

        SwingUtilities.invokeLater(() -> {
            if (searchField != null) {
                searchField.requestFocusInWindow();
            }
        });

        gbc.gridx = 2;
        gbc.weightx = 0;
        row1.add(new JLabel(StringManager.getString("MOD_PACKAGE")), gbc);

        gbc.gridx = 3;
        gbc.weightx = 0.45;
        packageComboBox = new JComboBox<>(catalog.buildPackageList());
        packageComboBox.addActionListener(e -> applyFilters());
        row1.add(packageComboBox, gbc);

        filterPanel.add(row1);

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 2));
        row2.add(new JLabel(StringManager.getString("TYPE")));
        String[] typeOptions = shouldExcludeBuiltInWeapons()
                ? new String[]{
                        "All Types", "Ballistic", "Energy", "Missile", "Composite",
                        "Synergy", "Hybrid", "Universal"
                }
                : new String[]{
                        "All Types", "Ballistic", "Energy", "Missile", "Composite",
                        "Synergy", "Hybrid", "Universal", "Built-In", "Decorative", "System"
                };
        typeComboBox = new JComboBox<>(typeOptions);
        typeComboBox.addActionListener(e -> applyFilters());
        row2.add(typeComboBox);

        row2.add(new JLabel(StringManager.getString("SIZE_1")));
        sizeComboBox = new JComboBox<>(new String[]{"All Sizes", "Small", "Medium", "Large"});
        sizeComboBox.addActionListener(e -> applyFilters());
        row2.add(sizeComboBox);

        slotCompatibilityCheckBox = new JCheckBox(StringManager.getString("SLOT_MATCH_ONLY"), slotPoint != null);
        slotCompatibilityCheckBox.setToolTipText(slotPoint != null
                ? "Only display weapons compatible with selected slot " + slotPoint.getId()
                        + " (" + slotPoint.getWeaponType() + " / " + slotPoint.getWeaponSize() + ")"
                : "Filter by weapon slot fit");
        slotCompatibilityCheckBox.addActionListener(e -> applyFilters());
        row2.add(slotCompatibilityCheckBox);

        countLabel = new JLabel(StringManager.getString("WEAPONS") + catalog.getTotalCount());
        countLabel.setForeground(Themes.getDisabledTextColor());
        row2.add(countLabel);

        filterPanel.add(row2);
        return filterPanel;
    }

    private JSplitPane createCenterSplitPane() {
        listModel = new DefaultListModel<>();
        weaponList = new JList<>(listModel);
        weaponList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        weaponList.setCellRenderer(new WeaponRichCellRenderer(
                entry -> catalog.getPackageName(entry, "Core"),
                this::getIncompatibilityReason));
        ToolTipManager.sharedInstance().registerComponent(weaponList);

        weaponList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                WeaponCSVEntry selected = weaponList.getSelectedValue();
                this.selectedWeapon = selected;
                updatePreview(selected);
            }
        });

        weaponList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    confirmSelection();
                }
            }
        });

        weaponList.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    confirmSelection();
                }
            }
        });

        JScrollPane listScroller = new JScrollPane(weaponList);
        listScroller.getVerticalScrollBar().setUnitIncrement(16);
        listScroller.setBorder(new LineBorder(Themes.getBorderColor()));
        listScroller.setMinimumSize(new Dimension(340, 200));

        previewPanel = new WeaponPreviewPanel();

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listScroller, previewPanel);
        splitPane.setDividerLocation(460);
        splitPane.setResizeWeight(0.6);
        splitPane.setBorder(null);
        return splitPane;
    }

    private void updatePreview(WeaponCSVEntry weapon) {
        String pkgName = weapon != null ? catalog.getPackageName(weapon, "Unknown Mod") : "Unknown Mod";
        previewPanel.updatePreview(weapon, pkgName, slotPoint, getIncompatibilityReason(weapon));
    }

    private void applyFilters() {
        WeaponPickerCatalog.FilterCriteria criteria = new WeaponPickerCatalog.FilterCriteria(
                searchField != null ? searchField.getText() : "",
                packageComboBox != null ? (String) packageComboBox.getSelectedItem() : null,
                typeComboBox != null ? (String) typeComboBox.getSelectedItem() : "All Types",
                sizeComboBox != null ? (String) sizeComboBox.getSelectedItem() : "All Sizes",
                slotCompatibilityCheckBox != null && slotCompatibilityCheckBox.isSelected()
        );

        List<WeaponCSVEntry> filtered = catalog.filter(criteria, slotPoint);
        listModel.clear();
        for (WeaponCSVEntry weapon : filtered) {
            listModel.addElement(weapon);
        }

        if (countLabel != null) {
            countLabel.setText(StringManager.getString("SHOWING") + filtered.size() + " of " + catalog.getTotalCount());
        }

        if (!listModel.isEmpty()) {
            weaponList.setSelectedIndex(0);
        } else {
            updatePreview(null);
        }
    }
}
