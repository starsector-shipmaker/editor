package shipeditor.utility.components.rendering;

import shipeditor.utility.text.StringManager;

import shipeditor.components.datafiles.entities.HullmodCSVEntry;
import shipeditor.components.datafiles.entities.OrdnancedCSVEntry;
import shipeditor.components.datafiles.entities.WingCSVEntry;
import shipeditor.representation.RepresentationEnums.HullSize;
import shipeditor.utility.overseers.StaticController;

import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JList;
import java.awt.Color;
import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

public class OrdnancedEntryCellRenderer extends PanelListCellRenderer<OrdnancedCSVEntry>{

    private final JLabel iconLabel;

    private final JLabel textLabel;

    private final JLabel ordnanceLabel;

    public OrdnancedEntryCellRenderer() {
        iconLabel = new JLabel();
        iconLabel.setOpaque(false);
        iconLabel.setBorder(null);

        textLabel = new JLabel();
        ordnanceLabel = new JLabel();
        this.setLayout(new GridBagLayout());

        GridBagConstraints constraints = new GridBagConstraints();
        constraints.anchor = GridBagConstraints.LINE_START;
        constraints.insets = new Insets(2, 2, 0, 0);
        constraints.gridx = 0;
        constraints.gridy = 0;
        constraints.gridheight = 2;
        constraints.fill = GridBagConstraints.VERTICAL;
        this.add(iconLabel, constraints);

        constraints.gridx = 1;
        constraints.gridy = 0;
        constraints.insets = new Insets(0, 4, 0, 0);
        constraints.weightx = 1;
        constraints.gridheight = 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        this.add(textLabel, constraints);

        constraints.gridx = 1;
        constraints.gridy = 1;
        this.add(ordnanceLabel, constraints);
    }

    @Override
    public Component getListCellRendererComponent(JList<? extends OrdnancedCSVEntry> list, OrdnancedCSVEntry value,
                                                  int index, boolean isSelected, boolean cellHasFocus) {
        super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
        if (value == null) {
            return this;
        }

        Color foreground = list.getForeground();
        if (isSelected) {
            foreground = list.getSelectionForeground();
        }

        textLabel.setForeground(foreground);
        ordnanceLabel.setForeground(foreground);

        Runnable repaintList = () -> {
            if (list.isDisplayable()) {
                list.repaint();
            }
        };

        if (value instanceof HullmodCSVEntry hullmod) {
            ImageIcon cached = hullmod.getCachedIcon(32);
            if (cached != null) {
                iconLabel.setIcon(cached);
                iconLabel.setText(null);
            } else {
                iconLabel.setIcon(null);
                iconLabel.setText(StringManager.getString("EMPTY_STRING"));
                hullmod.preloadIconAsync(32, repaintList);
            }
            textLabel.setText(hullmod.getEntryName());
        } else if (value instanceof WingCSVEntry wing) {
            ImageIcon cached = wing.getCachedIcon(32);
            if (cached != null) {
                iconLabel.setIcon(cached);
                iconLabel.setText(null);
            } else if (wing.hasAttemptedIconLoad()) {
                iconLabel.setIcon(null);
                iconLabel.setText(StringManager.getString("EMPTY_STRING_1"));
            } else {
                iconLabel.setIcon(null);
                iconLabel.setText(StringManager.getString("EMPTY_STRING"));
                wing.preloadIconAsync(32, repaintList);
            }
            String cachedName = wing.getDisplayedName();
            if (cachedName != null && !cachedName.isBlank()) {
                textLabel.setText(cachedName);
            } else {
                textLabel.setText(wing.toString());
                wing.preloadEntryNameAsync(repaintList);
            }
        } else {
            JLabel label = value.getIconLabel();
            if (label != null) {
                iconLabel.setIcon(label.getIcon());
                iconLabel.setText(label.getText());
            } else {
                iconLabel.setIcon(null);
                iconLabel.setText(StringManager.getString("EMPTY_STRING_1"));
            }
            textLabel.setText(value.getEntryName());
        }

        HullSize size = StaticController.getSizeOfActiveLayer();
        if (size != null) {
            int ordnanceCost = value.getOrdnanceCost(size);
            ordnanceLabel.setText(StringManager.getString("OP") + ordnanceCost);
        }

        this.setToolTipText(value.getMultilineTooltip());

        return this;
    }

}
