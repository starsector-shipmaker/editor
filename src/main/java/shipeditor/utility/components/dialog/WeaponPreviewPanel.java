package shipeditor.utility.components.dialog;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import shipeditor.components.datafiles.entities.WeaponCSVEntry;
import shipeditor.components.viewer.entities.weapon.WeaponSlotPoint;
import shipeditor.representation.weapon.WeaponEnums.WeaponSize;
import shipeditor.representation.weapon.WeaponEnums.WeaponType;
import shipeditor.representation.weapon.WeaponSpecFile;
import shipeditor.utility.components.ComponentUtilities;
import shipeditor.utility.graphics.Sprite;
import shipeditor.utility.text.StringManager;
import shipeditor.utility.themes.Themes;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Image;
import java.util.Map;
import java.util.Optional;

/**
 * Displays sprite preview, metadata, compatibility status, and CSV stats for the selected weapon
 * in {@link PickWeaponDialog}.
 */
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2"})
final class WeaponPreviewPanel extends JPanel {

    private final JLabel previewImageLabel;
    private final JLabel previewNameLabel;
    private final JLabel previewIdLabel;
    private final JLabel previewTypeSizeLabel;
    private final JLabel previewPackageLabel;
    private final JLabel previewStatsLabel;
    private final JLabel previewCompatibilityLabel;

    WeaponPreviewPanel() {
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBorder(new CompoundBorder(
                new LineBorder(Themes.getBorderColor(), 1, true),
                new EmptyBorder(12, 14, 12, 14)
        ));
        setMinimumSize(new Dimension(280, 200));

        previewImageLabel = new JLabel();
        previewImageLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        previewImageLabel.setBorder(BorderFactory.createEmptyBorder(4, 4, 10, 4));

        previewNameLabel = new JLabel(StringManager.getString("SELECT_A_WEAPON"));
        previewNameLabel.setFont(previewNameLabel.getFont().deriveFont(Font.BOLD, 14f));
        previewNameLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        previewIdLabel = new JLabel(" ");
        previewIdLabel.setForeground(Themes.getDisabledTextColor());
        previewIdLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        previewTypeSizeLabel = new JLabel(" ");
        previewTypeSizeLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        previewPackageLabel = new JLabel(" ");
        previewPackageLabel.setForeground(Themes.getAccentTextColor());
        previewPackageLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        previewStatsLabel = new JLabel(" ");
        previewStatsLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        previewCompatibilityLabel = new JLabel(" ");
        previewCompatibilityLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        add(previewImageLabel);
        add(previewNameLabel);
        add(previewIdLabel);
        add(Box.createVerticalStrut(6));
        add(previewTypeSizeLabel);
        add(previewPackageLabel);
        add(Box.createVerticalStrut(6));
        add(previewCompatibilityLabel);
        add(Box.createVerticalStrut(8));
        add(previewStatsLabel);
        add(Box.createVerticalGlue());
    }

    void showIncompatibleStatus(WeaponSlotPoint slotPoint, String reason) {
        previewCompatibilityLabel.setForeground(Themes.getErrorColor());
        previewCompatibilityLabel.setText("<html>" + StringManager.getString("INCOMPATIBLE_WITH_SLOT")
                + slotPoint.getId() + "<br>" + reason + "</html>");
    }

    void updatePreview(WeaponCSVEntry weapon,
                       String pkgName,
                       WeaponSlotPoint slotPoint,
                       Optional<String> incompatibilityReason) {
        if (weapon == null) {
            previewImageLabel.setIcon(null);
            previewNameLabel.setText(StringManager.getString("SELECT_A_WEAPON"));
            previewIdLabel.setText(" ");
            previewTypeSizeLabel.setText(" ");
            previewPackageLabel.setText(" ");
            previewStatsLabel.setText(" ");
            previewCompatibilityLabel.setText(" ");
            return;
        }

        Sprite sprite = weapon.getWeaponImage();
        if (sprite != null && sprite.getImage() != null) {
            Image scaled = ComponentUtilities.resizeImageToSquareLimit(sprite.getImage(), 80);
            previewImageLabel.setIcon(new ImageIcon(scaled));
        } else {
            previewImageLabel.setIcon(null);
        }

        previewNameLabel.setText(weapon.toString());
        previewIdLabel.setText(StringManager.getString("ID_1") + weapon.getWeaponID());

        WeaponType type = weapon.getType();
        WeaponSize size = weapon.getSize();
        String typeSizeText = (type != null ? type.getDisplayedName() : "Unknown") + " / "
                + (size != null ? size.getDisplayedName() : "Unknown");
        previewTypeSizeLabel.setText(typeSizeText);
        if (type != null && type.getColor() != null) {
            previewTypeSizeLabel.setForeground(type.getUiTextColor(getBackground()));
        }

        previewPackageLabel.setText(StringManager.getString("MOD") + pkgName);

        if (slotPoint != null) {
            if (incompatibilityReason.isEmpty()) {
                previewCompatibilityLabel.setText(StringManager.getString("FITS_SLOT") + slotPoint.getId()
                        + " (" + slotPoint.getWeaponType() + " " + slotPoint.getWeaponSize() + ")");
                previewCompatibilityLabel.setForeground(Themes.getSuccessColor());
            } else {
                previewCompatibilityLabel.setText("<html>" + StringManager.getString("INCOMPATIBLE_WITH_SLOT")
                        + slotPoint.getId() + " (" + slotPoint.getWeaponType() + " " + slotPoint.getWeaponSize()
                        + ")<br>" + incompatibilityReason.get() + "</html>");
                previewCompatibilityLabel.setForeground(Themes.getErrorColor());
            }
        } else {
            previewCompatibilityLabel.setText(" ");
        }

        previewStatsLabel.setText(buildStatsHtml(weapon));
        revalidate();
        repaint();
    }

    private static String buildStatsHtml(WeaponCSVEntry weapon) {
        Map<String, String> row = weapon.getRowData();
        if (row == null || row.isEmpty()) {
            return " ";
        }
        StringBuilder sb = new StringBuilder("<html><body style='font-size:11px;'>");
        String op = row.get("OPs");
        String range = row.get("range");
        String dmg = row.get("damage/second");
        if (dmg == null || dmg.isBlank()) {
            dmg = row.get("damage/shot");
        }
        String primaryRole = row.get("primaryRoleStr");

        if (op != null && !op.isBlank()) {
            sb.append("<b>Ordnance Points:</b> ").append(op).append("<br>");
        }
        if (range != null && !range.isBlank()) {
            sb.append("<b>Range:</b> ").append(range).append("<br>");
        }
        if (dmg != null && !dmg.isBlank()) {
            sb.append("<b>Damage:</b> ").append(dmg).append("<br>");
        }
        if (primaryRole != null && !primaryRole.isBlank()) {
            sb.append("<b>Role:</b> ").append(primaryRole).append("<br>");
        }

        WeaponSpecFile spec = weapon.getSpecFile();
        if (spec != null && spec.getWeaponSpecFilePath() != null) {
            sb.append("<b>Spec:</b> ").append(spec.getWeaponSpecFilePath().getFileName()).append("<br>");
        }

        sb.append("</body></html>");
        return sb.toString();
    }
}
