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
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Component;
import java.awt.Image;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * Renders weapon entries with async scaled icon caching, type coloring, and slot incompatibility tooltips.
 */
final class WeaponRichCellRenderer extends DefaultListCellRenderer {

    private final Function<WeaponCSVEntry, String> packageNameLookup;
    private final Function<WeaponCSVEntry, Optional<String>> incompatibilityLookup;
    private final Map<WeaponCSVEntry, Optional<ImageIcon>> listIconCache = new HashMap<>();
    private final Set<WeaponCSVEntry> pendingLoads = new HashSet<>();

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
            WeaponType type = entry.getKnownType();
            WeaponSize size = entry.getKnownSize();
            String typeStr = type != null ? type.getDisplayedName() : "Unknown";
            String sizeStr = size != null ? size.getDisplayedName() : "Unknown";

            setText(entry + " (" + entry.getWeaponID() + ")  [" + typeStr + " / " + sizeStr + "]  [" + pkgName + "]");

            if (entry.isSpecLoadAttempted()) {
                Optional<String> reason = incompatibilityLookup.apply(entry);
                if (reason.isPresent()) {
                    setForeground(isSelected ? list.getSelectionForeground() : Themes.getDisabledTextColor());
                    setToolTipText(reason.get());
                } else {
                    setToolTipText(null);
                    if (!isSelected && type != null && type.getColor() != null) {
                        Color rowBg = list.getBackground();
                        setForeground(type.getUiTextColor(rowBg));
                    }
                }
            } else {
                setToolTipText(null);
                if (!isSelected && type != null && type.getColor() != null) {
                    setForeground(type.getUiTextColor(list.getBackground()));
                }
            }

            Optional<ImageIcon> cachedEntry = listIconCache.get(entry);
            if (cachedEntry != null) {
                setIcon(cachedEntry.orElse(null));
            } else {
                setIcon(null);
                if (pendingLoads.add(entry)) {
                    CompletableFuture.supplyAsync(() -> {
                        Sprite sprite = entry.getWeaponImage();
                        if (sprite != null && sprite.getImage() != null) {
                            Image scaled = ComponentUtilities.resizeImageToSquareLimit(sprite.getImage(), 28);
                            return Optional.of(new ImageIcon(scaled));
                        }
                        return Optional.<ImageIcon>empty();
                    }).whenComplete((iconOpt, err) -> SwingUtilities.invokeLater(() -> {
                        pendingLoads.remove(entry);
                        listIconCache.put(entry, err == null && iconOpt != null ? iconOpt : Optional.empty());
                        if (list.isDisplayable()) {
                            list.repaint();
                        }
                    }));
                }
            }
        }
        return this;
    }
}
