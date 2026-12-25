package shipeditor.components.datafiles.styles;

import com.formdev.flatlaf.ui.FlatLineBorder;
import lombok.Getter;
import lombok.extern.log4j.Log4j2;
import shipeditor.communication.EventBus;
import shipeditor.communication.events.components.ComponentEvents.StandaloneDataDirtyChanged;
import shipeditor.components.viewer.layers.LayerManager;
import shipeditor.parsing.saving.SaveStyleAction;
import shipeditor.undo.UndoOverseer;
import shipeditor.undo.edits.features.PropertyValueEdit;
import shipeditor.utility.UtilityEnums.EditCategory;
import shipeditor.utility.components.ComponentUtilities;
import shipeditor.utility.graphics.ColorUtilities;
import shipeditor.utility.overseers.StaticController;
import shipeditor.utility.text.StringManager;
import shipeditor.utility.themes.Themes;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

@Getter
@Log4j2
abstract class AbstractStylesPanel extends JPanel {

    protected static final int CONTENT_SIDE_PAD = 2;

    static final String ILLEGAL_STYLE_ARGUMENT = "Illegal style argument!";

    private final JPanel scrollerContent;
    private JButton saveStylesButton;

    AbstractStylesPanel() {
        this.setLayout(new BorderLayout());

        JPanel topContainer = this.createTopPanel();
        if (topContainer != null) {
            topContainer.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Themes.getBorderColor()));
            this.add(topContainer, BorderLayout.PAGE_START);
        }

        this.scrollerContent = new JPanel();
        scrollerContent.setLayout(new BoxLayout(scrollerContent, BoxLayout.PAGE_AXIS));
        JScrollPane scroller = new JScrollPane(scrollerContent);
        JScrollBar verticalScrollBar = scroller.getVerticalScrollBar();
        verticalScrollBar.setUnitIncrement(12);
        this.add(scroller, BorderLayout.CENTER);
        this.addHierarchyListener(e -> {
            if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (this.isShowing()) {
                    if (!this.isDataLoaded() && !shipeditor.parsing.loading.FileLoading.isLoadingInProgress()) {
                        javax.swing.Action loadAction = this.getLoadDataAction();
                        if (loadAction != null) {
                            loadAction.actionPerformed(null);
                        }
                    }
                }
            }
        });

        EventBus.subscribe(this, StandaloneDataDirtyChanged.class, event -> updateSaveButtonState());
        this.initListeners();
        updateSaveButtonState();
    }

    protected abstract boolean isDataLoaded();

    protected abstract javax.swing.Action getLoadDataAction();

    protected abstract boolean isHandledStyle(Object style);

    protected JPanel createTopPanel() {
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 4));
        saveStylesButton = new JButton("Save Modified Styles");
        saveStylesButton.addActionListener(e -> {
            LayerManager manager = StaticController.getLayerManager();
            if (manager == null) {
                return;
            }
            List<Object> matchingDirty = new java.util.ArrayList<>();
            for (Object style : manager.getDirtyStyles()) {
                if (isHandledStyle(style)) {
                    matchingDirty.add(style);
                }
            }
            SaveStyleAction.saveDirtyStyles(matchingDirty);
            updateSaveButtonState();
        });
        topPanel.add(saveStylesButton);
        return topPanel;
    }

    private void updateSaveButtonState() {
        if (saveStylesButton == null) {
            return;
        }
        LayerManager manager = StaticController.getLayerManager();
        int count = 0;
        if (manager != null) {
            for (Object style : manager.getDirtyStyles()) {
                if (isHandledStyle(style)) {
                    count++;
                }
            }
        }
        saveStylesButton.setEnabled(count > 0);
        saveStylesButton.setText(count > 0 ? "Save Modified Styles (" + count + ")" : "Save Modified Styles");
    }

    protected abstract void initListeners();

    JPanel createStylePanel(Object style) {
        JPanel stylePanel = new JPanel();
        stylePanel.setLayout(new BoxLayout(stylePanel, BoxLayout.PAGE_AXIS));

        Insets outsideInsets = new Insets(2, 2, 2, 2);
        Insets insideInsets = new Insets(6, 6, 6, 6);
        Border lineBorder = new FlatLineBorder(insideInsets, Themes.getBorderColor());
        Border outsideBorder = new EmptyBorder(outsideInsets);

        stylePanel.setBorder(BorderFactory.createCompoundBorder(outsideBorder, lineBorder));

        JPanel titleContainer = this.createStyleTitlePanel(style);
        stylePanel.add(titleContainer);

        JPanel contentContainer = this.createStyleContentPanel(style);
        stylePanel.add(contentContainer);

        return stylePanel;
    }

    /**
     * Rebuilds the scroller content with one style panel per given style.
     */
    protected void populateStyles(Map<String, ?> styles) {
        if (styles == null) return;
        log.debug("Populating {} with {} styles", this.getClass().getSimpleName(), styles.size());
        scrollerContent.removeAll();
        for (Object style : styles.values()) {
            scrollerContent.add(this.createStylePanel(style));
        }
        scrollerContent.revalidate();
        scrollerContent.repaint();
    }

    protected JPanel createStyleContentContainer() {
        JPanel contentContainer = new JPanel();
        contentContainer.setLayout(new BoxLayout(contentContainer, BoxLayout.PAGE_AXIS));
        return contentContainer;
    }

    protected <S> JPanel createUndoableColorRow(S style,
                                                String labelKey,
                                                Supplier<Color> getter,
                                                Consumer<Color> setter,
                                                Runnable onChanged) {
        JLabel label = new JLabel(StringManager.getString(labelKey));
        JLabel[] iconRef = new JLabel[1];
        Runnable updateSwatch = () -> {
            if (iconRef[0] != null) {
                Color current = getter.get();
                iconRef[0].setIcon(ComponentUtilities.createIconFromColor(
                        current != null ? current : Color.BLACK, 10, 10));
                iconRef[0].setToolTipText(current != null ? ColorUtilities.getColorBreakdown(current) : null);
            }
        };
        Color initialColor = getter.get();
        JPanel rowPanel = ComponentUtilities.createColorPropertyPanel(
                label, initialColor != null ? initialColor : Color.BLACK, CONTENT_SIDE_PAD, picked -> {
                    Color oldColor = getter.get();
                    if (Objects.equals(oldColor, picked)) {
                        return;
                    }
                    PropertyValueEdit<Color> edit = new PropertyValueEdit<>(
                            StringManager.getString(labelKey),
                            EditCategory.STYLE,
                            style,
                            null,
                            oldColor,
                            picked,
                            setter,
                            () -> {
                                updateSwatch.run();
                                if (onChanged != null) {
                                    onChanged.run();
                                }
                            }
                    );
                    setter.accept(picked);
                    updateSwatch.run();
                    if (onChanged != null) {
                        onChanged.run();
                    }
                    UndoOverseer.post(edit);
                });
        for (Component child : rowPanel.getComponents()) {
            if (child instanceof JLabel childLabel && childLabel != label) {
                iconRef[0] = childLabel;
                break;
            }
        }
        return rowPanel;
    }

    protected abstract JPanel createStyleTitlePanel(Object style);

    protected abstract JPanel createStyleContentPanel(Object style);

}
