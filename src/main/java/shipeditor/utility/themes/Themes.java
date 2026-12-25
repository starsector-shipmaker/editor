package shipeditor.utility.themes;

import com.formdev.flatlaf.FlatLaf;
import shipeditor.utility.graphics.ColorUtilities;

import javax.swing.UIManager;
import java.awt.Color;

public final class Themes {

    private static final double MIN_AA_CONTRAST = 4.6;

    private Themes() {
    }

    public static Color getIconColor() {
        Color color = UIManager.getColor("Menu.icon.arrowColor");
        if (color != null) {
            return color;
        }
        return FlatLaf.isLafDark() ? Color.LIGHT_GRAY : Color.DARK_GRAY;
    }

    public static Color getDisabledIconColor() {
        Color color = UIManager.getColor("Menu.icon.disabledArrowColor");
        return color != null ? color : Color.GRAY;
    }

    public static Color getBorderColor() {
        Color color = UIManager.getColor("Component.borderColor");
        if (color != null) {
            return color;
        }
        return FlatLaf.isLafDark() ? new Color(0x555555) : new Color(0xC8C8C8);
    }

    public static Color getTextColor() {
        Color color = UIManager.getColor("Label.foreground");
        if (color != null) {
            return color;
        }
        return FlatLaf.isLafDark() ? Color.WHITE : Color.BLACK;
    }

    public static Color getDisabledTextColor() {
        Color color = UIManager.getColor("Label.disabledForeground");
        if (color != null) {
            return color;
        }
        return FlatLaf.isLafDark() ? new Color(0x9A9DA0) : new Color(0x6E6E6E);
    }

    public static Color getAccentTextColor() {
        return FlatLaf.isLafDark() ? new Color(0x64B5F6) : new Color(0x1558B0);
    }

    public static Color getCorePackageTextColor() {
        return Themes.getReddishFontColor();
    }

    public static Color getPinnedPackageTextColor() {
        return FlatLaf.isLafDark() ? new Color(0x64B5F6) : new Color(0x1558B0);
    }

    public static Color getDarkerBackgroundColor() {
        return ColorUtilities.getBlendedColor(Themes.getPanelDarkColor(), Color.BLACK, 0.15f);
    }

    public static Color getTabBackgroundColor() {
        return ColorUtilities.getBlendedColor(Themes.getTabColor(), Color.BLACK, 0.05f);
    }

    public static Color getBrighterSelectionColor() {
        Color color = UIManager.getColor("Button.default.hoverBackground");
        if (color != null) {
            return color;
        }
        return FlatLaf.isLafDark() ? new Color(0x4C5052) : new Color(0xDCDCDC);
    }

    public static Color getReddishFontColor() {
        return getErrorColor();
    }

    public static Color getPanelBackgroundColor() {
        Color color = UIManager.getColor("Panel.background");
        if (color != null) {
            return color;
        }
        return FlatLaf.isLafDark() ? new Color(0x3C3F41) : new Color(0xF2F2F2);
    }

    public static Color getPanelHighlightColor() {
        Color color = UIManager.getColor("TextArea.background");
        if (color != null) {
            return color;
        }
        return getListBackgroundColor();
    }

    public static Color getPanelDarkColor() {
        return ColorUtilities.getBlendedColor(Themes.getPanelBackgroundColor(), Color.BLACK, 0.15f);
    }

    public static Color getListBackgroundColor() {
        Color color = UIManager.getColor("List.background");
        if (color != null) {
            return color;
        }
        return FlatLaf.isLafDark() ? new Color(0x3C3F41) : Color.WHITE;
    }

    public static Color getListDisabledColor() {
        Color color = UIManager.getColor("ComboBox.disabledBackground");
        if (color != null) {
            return color;
        }
        return getPanelBackgroundColor();
    }

    public static Color getAlternateRowBackgroundColor(Color listBackground) {
        Color base = listBackground != null ? listBackground : getListBackgroundColor();
        Color alternate = UIManager.getColor("Table.alternateRowColor");
        if (alternate != null && !alternate.equals(base)) {
            return alternate;
        }
        if (relativeLuminance(base) > 0.5) {
            return ColorUtilities.getBlendedColor(base, Color.BLACK, 0.05);
        }
        return ColorUtilities.getBlendedColor(base, Color.WHITE, 0.05);
    }

    private static Color getTabColor() {
        Color color = UIManager.getColor("TabbedPane.background");
        return color != null ? color : getPanelBackgroundColor();
    }

    public static void setupColors() {
        UIManager.put("SplitPane.background", null);
        UIManager.put("SplitPaneDivider.gripColor", null);
        UIManager.put("SplitPaneDivider.draggingColor", null);
        UIManager.put("TabbedPane.selectedBackground", null);

        UIManager.put("SplitPane.background", Themes.getPanelDarkColor());

        String gripColorID = "SplitPaneDivider.gripColor";
        Color gripColor = UIManager.getColor(gripColorID);
        if (gripColor != null) {
            UIManager.put(gripColorID, ColorUtilities.getBlendedColor(gripColor, Color.BLACK, 0.5f));
        }

        String dividerDraggingColorID = "SplitPaneDivider.draggingColor";
        Color dividerDraggingColor = UIManager.getColor(dividerDraggingColorID);
        if (dividerDraggingColor != null) {
            UIManager.put(dividerDraggingColorID, ColorUtilities.getBlendedColor(dividerDraggingColor, Color.BLACK, 0.25f));
        }

        Color tabColor = Themes.getTabColor();
        if (tabColor != null) {
            UIManager.put("TabbedPane.selectedBackground", ColorUtilities.getBlendedColor(tabColor, Color.WHITE, 0.05f));
        }
    }

    public static Color getSuccessColor() {
        return FlatLaf.isLafDark() ? new Color(0x6FCF97) : new Color(0x1B6E2D);
    }

    public static Color getWarningColor() {
        return FlatLaf.isLafDark() ? new Color(0xF2C94C) : new Color(0x8A5300);
    }

    public static Color getErrorColor() {
        return FlatLaf.isLafDark() ? new Color(0xFF8A8A) : new Color(0xB91C1C);
    }

    /**
     * Adjusts a semantic foreground color so it reaches WCAG AA text contrast against {@code background}
     * without changing canvas/OpenGL colors.
     */
    public static Color ensureReadableForeground(Color raw, Color background) {
        if (raw == null) {
            return getTextColor();
        }
        Color bg = background != null ? background : getListBackgroundColor();
        if (contrastRatio(raw, bg) >= MIN_AA_CONTRAST) {
            return raw;
        }
        boolean lightBg = relativeLuminance(bg) > 0.179;
        Color target = lightBg ? new Color(15, 15, 15) : new Color(245, 245, 245);
        double lo = 0.0;
        double hi = 1.0;
        for (int i = 0; i < 12; i++) {
            double mid = (lo + hi) * 0.5;
            Color candidate = ColorUtilities.getBlendedColor(raw, target, mid);
            if (contrastRatio(candidate, bg) >= MIN_AA_CONTRAST) {
                hi = mid;
            } else {
                lo = mid;
            }
        }
        return ColorUtilities.getBlendedColor(raw, target, hi);
    }

    public static double contrastRatio(Color first, Color second) {
        double l1 = relativeLuminance(first);
        double l2 = relativeLuminance(second);
        double lighter = Math.max(l1, l2);
        double darker = Math.min(l1, l2);
        return (lighter + 0.05) / (darker + 0.05);
    }

    private static double relativeLuminance(Color c) {
        double r = linearChannel(c.getRed() / 255.0);
        double g = linearChannel(c.getGreen() / 255.0);
        double b = linearChannel(c.getBlue() / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double linearChannel(double channel) {
        return channel <= 0.03928 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

}
