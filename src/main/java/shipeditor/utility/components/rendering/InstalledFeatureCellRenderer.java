package shipeditor.utility.components.rendering;

import shipeditor.utility.text.StringManager;

import shipeditor.components.datafiles.entities.CSVEntry;
import shipeditor.components.instrument.ship.shared.InstalledFeatureList;
import shipeditor.components.viewer.entities.weapon.WeaponSlotPoint;
import shipeditor.components.viewer.ViewerEnums.FeatureOverrideState;
import shipeditor.components.viewer.painters.points.ship.features.InstalledFeature;
import shipeditor.representation.RepresentationEnums.SizeEnum;
import shipeditor.representation.weapon.WeaponEnums.WeaponSize;
import shipeditor.representation.weapon.WeaponEnums.WeaponType;
import shipeditor.utility.components.ComponentUtilities;
import shipeditor.utility.themes.Themes;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import java.awt.Color;
import java.awt.Component;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.WeakHashMap;
import shipeditor.utility.graphics.Sprite;
import shipeditor.components.datafiles.entities.ShipCSVEntry;
import shipeditor.utility.text.StringConstants;

public class InstalledFeatureCellRenderer extends BoxPanelCellRenderer<InstalledFeature> {

    private static final Border SLOT_ID_DEFAULT_BORDER = new EmptyBorder(0, 4, 0, 0);
    private static final Border SLOT_ID_MISSING_BORDER = new EmptyBorder(0, 1, 0, 0);
    private static final Border FEATURE_ID_BORDER = new EmptyBorder(0, 0, 0, 3);

    private final Map<BufferedImage, ImageIcon> iconCache = new WeakHashMap<>();

    private final JLabel slotSizeIcon;
    private final JLabel slotTypeIcon;
    private final JLabel slotIDText;
    private final JLabel spriteIcon;

    private final JLabel featureIDText;
    private final JLabel featureTypeIcon;
    private final JLabel featureSizeIcon;

    public InstalledFeatureCellRenderer() {
        slotTypeIcon = new JLabel();
        slotSizeIcon = new JLabel();

        slotIDText = new JLabel();
        slotIDText.setBorder(SLOT_ID_DEFAULT_BORDER);

        spriteIcon = new JLabel();
        spriteIcon.setBorder(SLOT_ID_DEFAULT_BORDER);

        JPanel leftContainer = getLeftContainer();
        leftContainer.add(spriteIcon);
        leftContainer.add(slotSizeIcon);
        leftContainer.add(slotTypeIcon);
        leftContainer.add(slotIDText);

        featureIDText = new JLabel();
        featureTypeIcon = new JLabel();
        featureSizeIcon = new JLabel();

        JPanel rightContainer = getRightContainer();
        rightContainer.add(featureIDText);
        rightContainer.add(featureTypeIcon);
        rightContainer.add(featureSizeIcon);
    }

    @Override
    public Component getListCellRendererComponent(JList<? extends InstalledFeature> list,
            InstalledFeature value, int index,
            boolean isSelected, boolean cellHasFocus) {
        super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
        if (value == null) {
            return this;
        }

        String slotID = value.getSlotID();

        var slotPainter = InstalledFeatureList.getSlotPainter();
        WeaponSlotPoint slotPoint = slotPainter != null ? slotPainter.getSlotByID(slotID) : null;

        Color foreground = isSelected ? list.getSelectionForeground() : list.getForeground();
        Color rowBg = isSelected ? list.getSelectionBackground() : list.getBackground();

        CSVEntry dataEntry = value.getDataEntry();

        if (dataEntry == null) {
            this.setToolTipText(StringManager.getString("EMPTY_SLOT"));
            featureIDText.setText(StringManager.getString("EMPTY_1"));
            Color disabled = isSelected ? foreground : Themes.getDisabledTextColor();
            slotIDText.setForeground(disabled);
            featureIDText.setForeground(disabled);
            featureTypeIcon.setVisible(false);
            featureSizeIcon.setVisible(false);
            spriteIcon.setIcon(null);

            slotIDText.setText(slotID + ":");
            if (slotPoint != null) {
                populateSlotInfo(value, slotPoint, disabled, rowBg, true);
            } else {
                slotTypeIcon.setVisible(false);
                slotSizeIcon.setVisible(false);
            }
            return this;
        }

        if (dataEntry instanceof ShipCSVEntry shipEntry) {
            StringBuilder sb = new StringBuilder("<html>");
            String name = shipEntry.getRowData().get("name");
            sb.append("Hull: ").append(name).append(" (").append(shipEntry.getHullID()).append(")<br>");
            sb.append("Variant: ").append(value.getID()).append("<br>");
            sb.append("Size: ").append(shipEntry.getSize().getDisplayedName()).append("<br>");
            String hints = shipEntry.getRowData().get(StringConstants.HINTS);
            if (hints != null && !hints.isEmpty()) {
                sb.append("Hints: ").append(hints);
            }
            sb.append("</html>");
            this.setToolTipText(sb.toString());
        } else {
            this.setToolTipText(dataEntry.getMultilineTooltip());
        }

        if (slotPoint != null) {
            foreground = populateSlotInfo(value, slotPoint, foreground, rowBg, isSelected);
        } else {
            Color errorColor = isSelected ? foreground : Themes.getErrorColor();
            this.setWarningText("[Slot Not Found]", errorColor);

            foreground = errorColor;
            setToolTipText(StringManager.getString("INVALIDATED_SLOT_NOT_FOUND"));

            slotIDText.setBorder(SLOT_ID_MISSING_BORDER);
        }

        slotIDText.setForeground(foreground);
        featureIDText.setForeground(foreground);

        slotIDText.setText(slotID + ":");

        featureIDText.setText(dataEntry.toString());
        featureIDText.setBorder(FEATURE_ID_BORDER);

        WeaponType featureType = value.getWeaponType();
        featureTypeIcon.setText(StringManager.getString("EMPTY_STRING_2") + featureType.getDisplayedName() + "]");
        featureTypeIcon.setForeground(isSelected ? foreground : featureType.getUiTextColor(rowBg));
        featureTypeIcon.setVisible(true);

        SizeEnum size = value.getSize();
        String sizeName = size != null ? size.getDisplayedName() : "?";
        featureSizeIcon.setText(StringManager.getString("EMPTY_STRING_2") + sizeName + "]");
        featureSizeIcon.setForeground(foreground);
        featureSizeIcon.setVisible(true);

        Sprite sprite = value.getFeaturePainter() != null ? value.getEntrySprite() : null;
        if (sprite != null && sprite.getImage() != null) {
            BufferedImage rawImg = sprite.getImage();
            ImageIcon cached = iconCache.get(rawImg);
            if (cached == null) {
                Image scaled = ComponentUtilities.resizeImageToSquareLimit(rawImg, 24);
                cached = new ImageIcon(scaled);
                iconCache.put(rawImg, cached);
            }
            spriteIcon.setIcon(cached);
        } else {
            spriteIcon.setIcon(null);
        }

        return this;
    }

    private Color populateSlotInfo(InstalledFeature value, WeaponSlotPoint slotPoint,
            Color foreground, Color rowBg, boolean useFixedColor) {
        Color foregroundColor = foreground;
        WeaponType weaponType = slotPoint.getWeaponType();
        slotTypeIcon.setVisible(true);
        slotTypeIcon.setText(StringManager.getString("EMPTY_STRING_2") + weaponType.getDisplayedName() + "]");
        slotTypeIcon.setForeground(useFixedColor ? foreground : weaponType.getUiTextColor(rowBg));

        slotIDText.setBorder(SLOT_ID_DEFAULT_BORDER);

        WeaponSize size = slotPoint.getWeaponSize();
        slotSizeIcon.setVisible(true);
        slotSizeIcon.setText(StringManager.getString("EMPTY_STRING_2") + size.getDisplayedName() + "]");
        slotSizeIcon.setForeground(foreground);

        if (value.getDataEntry() != null && !slotPoint.canFit(value)) {
            foregroundColor = Themes.getErrorColor();
            setToolTipText(StringManager.getString("INVALIDATED_WEAPON_UNFIT_FOR_SLOT"));
        } else {
            // Read the pre-computed override state from the feature itself.
            FeatureOverrideState state = value.getOverrideState();
            if (state != null) {
                switch (state) {
                    case REMOVED -> {
                        this.setWarningText("[Removed]", Themes.getWarningColor());
                        setToolTipText("Overridden: slot install removed");
                    }
                    case OVERRIDDEN -> {
                        this.setWarningText("[Overridden]", Themes.getSuccessColor());
                        setToolTipText("Overridden: slot install superseded");
                    }
                    default -> {
                    }
                }
            }
        }
        return foregroundColor;
    }

    private void setWarningText(String text, Color color) {
        slotTypeIcon.setText(text);
        slotTypeIcon.setForeground(color);
        slotTypeIcon.setVisible(true);

        slotSizeIcon.setText("");
        slotSizeIcon.setVisible(false);
    }

}
