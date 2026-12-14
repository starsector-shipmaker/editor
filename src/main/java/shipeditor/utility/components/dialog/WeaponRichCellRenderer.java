package shipeditor.utility.components.dialog;

import shipeditor.components.datafiles.entities.WeaponCSVEntry;
import shipeditor.representation.weapon.WeaponEnums.WeaponSize;
import shipeditor.representation.weapon.WeaponEnums.WeaponType;
import shipeditor.utility.components.ComponentUtilities;
import shipeditor.utility.graphics.Sprite;
import shipeditor.utility.themes.Themes;

import javax.swing.DefaultListCellRenderer;
import javax.swing.ImageIcon;
import javax.swing.JList;
import java.awt.Component;
import java.awt.Image;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Renders weapon entries with scaled icon caching, type coloring, and slot incompatibility tooltips.
 */
final class WeaponRichCellRenderer extends DefaultListCellRenderer {

    private final Function<WeaponCSVEntry, String> packageNameLookup;
    private final Function<WeaponCSVEntry, Optional<String>> incompatibilityLookup;
    private final Map<WeaponCSVEntry, ImageIcon> listIconCache = new HashMap<>();

    WeaponRichCellRenderer(Function<WeaponCSVEntry, String> packageNameLookup,
                           Function<WeaponCSVEntry, Optional<String>> incompatibilityLookup) {
        this.packageNameLookup = packageNameLookup;
        this.incompatibilityLookup = incompatibilityLookup;
    }

    @Override
    public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                  boolean isSelected, boolean cellHasFocus) {
        super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
        if (value instanceof WeaponCSVEntry entry) {
            String pkgName = packageNameLookup.apply(entry);
            WeaponType type = entry.getType();
            WeaponSize size = entry.getSize();
            String typeStr = type != null ? type.getDisplayedName() : "Unknown";
            String sizeStr = size != null ? size.getDisplayedName() : "Unknown";

            setText(entry + " (" + entry.getWeaponID() + ")  [" + typeStr + " / " + sizeStr + "]  [" + pkgName + "]");

            Optional<String> reason = incompatibilityLookup.apply(entry);
            if (reason.isPresent()) {
                setForeground(Themes.getDisabledTextColor());
                setToolTipText(reason.get());
            } else {
                setToolTipText(null);
                if (!isSelected && type != null && type.getColor() != null) {
                    setForeground(type.getColor());
                }
            }

            ImageIcon cachedIcon = listIconCache.get(entry);
            if (cachedIcon == null && !listIconCache.containsKey(entry)) {
                Sprite sprite = entry.getWeaponImage();
                if (sprite != null && sprite.getImage() != null) {
                    Image scaled = ComponentUtilities.resizeImageToSquareLimit(sprite.getImage(), 28);
                    cachedIcon = new ImageIcon(scaled);
                }
                listIconCache.put(entry, cachedIcon);
            }
            setIcon(cachedIcon);
        }
        return this;
    }
}
