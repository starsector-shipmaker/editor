package shipeditor.utility.themes;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import shipeditor.representation.weapon.WeaponEnums.WeaponType;

import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Color;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThemesContrastTest {

    private static final double MIN_WCAG_AA = 4.5;

    private LookAndFeel previousLaf;

    @BeforeEach
    void capturePreviousLaf() {
        previousLaf = UIManager.getLookAndFeel();
    }

    @AfterEach
    void restorePreviousLaf() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                if (previousLaf != null) {
                    UIManager.setLookAndFeel(previousLaf);
                } else {
                    FlatDarkLaf.setup();
                }
                Themes.setupColors();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Test
    void semanticAndWeaponColorsMeetWcagAaInDarkAndLightThemes() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            FlatDarkLaf.setup();
            Themes.setupColors();
            assertReadableColorsForCurrentTheme("FlatDarkLaf");

            FlatLightLaf.setup();
            Themes.setupColors();
            assertReadableColorsForCurrentTheme("FlatLightLaf");
        });
    }

    @Test
    void setupColorsIsNonCompoundingAcrossRepeatedCalls() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            FlatDarkLaf.setup();
            Themes.setupColors();
            Color firstListBg = Themes.getListBackgroundColor();
            Color firstHighlight = Themes.getPanelHighlightColor();
            Color firstDarker = Themes.getDarkerBackgroundColor();
            Color firstAccent = Themes.getAccentTextColor();

            Themes.setupColors();
            assertEquals(firstListBg, Themes.getListBackgroundColor());
            assertEquals(firstHighlight, Themes.getPanelHighlightColor());
            assertEquals(firstDarker, Themes.getDarkerBackgroundColor());
            assertEquals(firstAccent, Themes.getAccentTextColor());

            FlatLightLaf.setup();
            Themes.setupColors();
            Color lightListBg = Themes.getListBackgroundColor();
            Color lightHighlight = Themes.getPanelHighlightColor();
            Themes.setupColors();
            assertEquals(lightListBg, Themes.getListBackgroundColor());
            assertEquals(lightHighlight, Themes.getPanelHighlightColor());
        });
    }

    private static void assertReadableColorsForCurrentTheme(String themeName) {
        Color panelBg = Themes.getPanelBackgroundColor();
        Color listBg = Themes.getListBackgroundColor();

        assertContrast(themeName + " success/panel", Themes.getSuccessColor(), panelBg);
        assertContrast(themeName + " warning/panel", Themes.getWarningColor(), panelBg);
        assertContrast(themeName + " error/panel", Themes.getErrorColor(), panelBg);
        assertContrast(themeName + " accent/panel", Themes.getAccentTextColor(), panelBg);
        assertContrast(themeName + " pinned/panel", Themes.getPinnedPackageTextColor(), panelBg);
        assertContrast(themeName + " reddish/panel", Themes.getReddishFontColor(), panelBg);
        assertContrast(themeName + " text/altRow", Themes.getTextColor(), Themes.getAlternateRowBackgroundColor(listBg));

        for (WeaponType type : WeaponType.values()) {
            assertContrast(themeName + " weapon " + type + "/panel", type.getUiTextColor(panelBg), panelBg);
            assertContrast(themeName + " weapon " + type + "/default", type.getUiTextColor(), listBg);
        }
    }

    private static void assertContrast(String label, Color fg, Color bg) {
        double ratio = Themes.contrastRatio(fg, bg);
        assertTrue(ratio >= MIN_WCAG_AA,
                label + " contrast " + ratio + " below WCAG AA (" + MIN_WCAG_AA + "): fg=" + fg + ", bg=" + bg);
    }
}
