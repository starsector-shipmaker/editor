package shipeditor.components.instrument.ship.bounds;

import shipeditor.utility.text.StringManager;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

import lombok.Getter;
import shipeditor.communication.events.viewer.ViewerRepaintQueued;
import shipeditor.communication.events.viewer.points.PointEvents.InstrumentModeChanged;
import shipeditor.components.viewer.control.BoundsPlacement.Tool;
import javax.swing.ButtonGroup;
import javax.swing.JToggleButton;
import shipeditor.communication.events.viewer.control.ControlEvents.ViewerRawKeyPressed;
import javax.swing.MenuSelectionManager;
import javax.swing.text.JTextComponent;
import java.awt.GridLayout;
import java.awt.event.KeyEvent;
import shipeditor.communication.EventBus;
import shipeditor.components.ComponentEnums.EditorInstrument;
import shipeditor.components.instrument.ship.AbstractShipPropertiesPanel;
import shipeditor.components.viewer.entities.BoundPoint;
import shipeditor.components.viewer.layers.LayerPainter;
import shipeditor.components.viewer.layers.ship.ShipPainter;
import shipeditor.components.viewer.ViewerEnums.PainterVisibility;
import shipeditor.components.viewer.painters.points.ship.BoundPointsPainter;
import shipeditor.utility.components.ComponentUtilities;
import shipeditor.utility.components.widgets.PointLocationWidget;
import shipeditor.utility.objects.Pair;
import shipeditor.utility.themes.Themes;
import org.kordamp.ikonli.boxicons.BoxiconsRegular;
import org.kordamp.ikonli.swing.FontIcon;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.util.LinkedHashMap;
import java.util.Map;
import shipeditor.communication.events.components.ComponentEvents.InstrumentRepaintQueued;
import shipeditor.communication.events.viewer.points.PointEvents.BoundInsertedConfirmed;
import shipeditor.communication.events.viewer.points.PointEvents.PointAddConfirmed;
import shipeditor.communication.events.viewer.points.PointEvents.PointRemovedConfirmed;

@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2", "MS_EXPOSE_REP"})
public class BoundsPanel extends AbstractShipPropertiesPanel {

    @Getter
    private BoundList boundList;

    private DefaultListModel<BoundPoint> model;

    private PointLocationWidget selectedBoundWidget;

    private BoundPointsPainter toolPainter;
    private JToggleButton selectButton;
    private JLabel toolHint;

    public BoundsPanel() {
        EventBus.subscribe(this, InstrumentModeChanged.class, event -> {
            if (event.newMode() != EditorInstrument.BOUNDS && toolPainter != null) {
                selectTool(Tool.SELECT);
            }
        });
        // The OpenGL canvas receives AWT key events even when Swing bindings are bypassed.
        EventBus.subscribe(this, ViewerRawKeyPressed.class, event -> {
            KeyEvent key = event.keyEvent();
            if (key.getKeyCode() == KeyEvent.VK_ESCAPE && toolPainter != null && toolPainter.isInteractionEnabled()
                    && !(key.getComponent() instanceof JTextComponent)
                    && MenuSelectionManager.defaultManager().getSelectedPath().length == 0
                    && toolPainter.getPlacement().activeTool() != Tool.SELECT) {
                selectTool(Tool.SELECT);
                key.consume();
            }
        });
        this.initPointListeners();
    }

    private void initPointListeners() {
        EventBus.subscribe(this, event -> {
            if (event instanceof InstrumentRepaintQueued checked) {
                if (checked.editorMode() == EditorInstrument.BOUNDS) {
                    LayerPainter cachedLayerPainter = getCachedLayerPainter();
                    if (cachedLayerPainter != null) {
                        BoundPointsPainter boundsPainter = ((ShipPainter) cachedLayerPainter).getBoundsPainter();
                        this.model = this.boundList.synchronizeModel(this.model, boundsPainter.getPointsIndex());
                    }
                    this.refresh(cachedLayerPainter);
                }
            }
        });
        EventBus.subscribe(this, event -> {
            if (event instanceof PointAddConfirmed checked && checked.point() instanceof BoundPoint point) {
                model.addElement(point);
                boundList.setSelectedIndex(model.indexOf(point));
            }
        });
        EventBus.subscribe(this, event -> {
            if (event instanceof BoundInsertedConfirmed checked) {
                model.insertElementAt(checked.toInsert(), checked.precedingIndex());
                boundList.setSelectedIndex(model.indexOf(checked.toInsert()));
            }
        });
        EventBus.subscribe(this, event -> {
            if (event instanceof PointRemovedConfirmed checked && checked.point() instanceof BoundPoint point) {
                model.removeElement(point);
            }
        });
    }

    @Override
    public void refreshContent(LayerPainter layerPainter) {
        DefaultListModel<BoundPoint> newModel = new DefaultListModel<>();

        if (!(layerPainter instanceof ShipPainter shipPainter) || shipPainter.isUninitialized()) {
            bindTools(null);
            this.model = newModel;
            this.boundList.setModel(newModel);

            fireClearingListeners(layerPainter);
            selectedBoundWidget.refresh(null);

            this.boundList.setEnabled(false);
            return;
        }

        BoundPointsPainter newBoundsPainter = shipPainter.getBoundsPainter();
        bindTools(newBoundsPainter);
        newModel.addAll(newBoundsPainter.getPointsIndex());

        this.model = newModel;
        this.boundList.setModel(newModel);
        this.boundList.setEnabled(true);

        fireRefresherListeners(layerPainter);
        selectedBoundWidget.refresh(layerPainter);
    }

    @Override
    protected void populateContent() {
        this.setLayout(new BorderLayout());

        JPanel topContainer = new JPanel(new BorderLayout());

        Map<JLabel, JComponent> topWidgets = new LinkedHashMap<>();

        var boundsOpacityWidget = createBoundsOpacityWidget();
        topWidgets.put(boundsOpacityWidget.getFirst(), boundsOpacityWidget.getSecond());

        var boundsVisibilityWidget = createBoundsVisibilityWidget();
        topWidgets.put(boundsVisibilityWidget.getFirst(), boundsVisibilityWidget.getSecond());

        Border bottomPadding = new EmptyBorder(0, 0, 4, 0);

        JPanel topWidgetsPanel = createWidgetsPanel(topWidgets);
        topWidgetsPanel.setBorder(bottomPadding);
        topContainer.add(topWidgetsPanel, BorderLayout.PAGE_START);
        selectedBoundWidget = createSelectedBoundLocationWidget();
        topContainer.add(selectedBoundWidget, BorderLayout.CENTER);
        topContainer.add(createPlacementTools(), BorderLayout.PAGE_END);
        this.add(topContainer, BorderLayout.PAGE_START);

        JPanel centerContainer = new JPanel(new BorderLayout());

        model = new DefaultListModel<>();
        boundList = new BoundList(model, () -> selectedBoundWidget.refresh(getCachedLayerPainter()));
        JScrollPane scrollableContainer = new JScrollPane(boundList);

        var reorderWidget = ComponentUtilities.createReorderCheckboxPanel(boundList);
        var reorderCheckbox = reorderWidget.getSecond();
        registerWidgetListeners(reorderCheckbox, layerPainter -> reorderCheckbox.setEnabled(false),
                layerPainter -> reorderCheckbox.setEnabled(true));
        
        JPanel listHeaderPanel = new JPanel(new BorderLayout());
        listHeaderPanel.add(reorderWidget.getFirst(), BorderLayout.WEST);

        JButton autoGenBtn = new JButton("Auto-Generate",
                FontIcon.of(BoxiconsRegular.SHAPE_POLYGON, 16, Themes.getIconColor()));
        autoGenBtn.setToolTipText(StringManager.getString("AUTOMATICALLY_GENERATE_COLLISION_BOUNDS_BASED_ON_THE_SPRITE_S_OPAQUE_PIXELS"));
        autoGenBtn.addActionListener(e -> autoGenerateBounds());
        registerWidgetListeners(autoGenBtn, 
                layerPainter -> autoGenBtn.setEnabled(false),
                layerPainter -> {
                    boolean hasSprite = layerPainter instanceof ShipPainter shipPainter && shipPainter.getSprite() != null && shipPainter.getSprite().getImage() != null;
                    autoGenBtn.setEnabled(hasSprite);
                });
        listHeaderPanel.add(autoGenBtn, BorderLayout.EAST);

        centerContainer.add(listHeaderPanel, BorderLayout.PAGE_START);

        centerContainer.add(scrollableContainer, BorderLayout.CENTER);

        this.add(centerContainer, BorderLayout.CENTER);
    }

    private Pair<JLabel, JSlider> createBoundsOpacityWidget() {
        return createShipOpacityWidget(ShipPainter::getBoundsPainter, "BOUNDS_OPACITY");
    }

    private Pair<JLabel, JComboBox<PainterVisibility>> createBoundsVisibilityWidget() {
        return createShipVisibilityWidget(ShipPainter::getBoundsPainter, "BOUNDS_VIEW");
    }

    private JPanel createPlacementTools() {
        JPanel panel = new JPanel(new BorderLayout(0, 4));
        panel.setBorder(new EmptyBorder(4, 4, 6, 4));
        JPanel buttons = new JPanel(new GridLayout(1, 3, 4, 0));
        ButtonGroup group = new ButtonGroup();
        for (Tool tool : Tool.values()) {
            JToggleButton button = new JToggleButton(switch (tool) {
                case SELECT -> "Select";
                case ADD -> "Add";
                case INSERT -> "Insert";
            });
            if (tool == Tool.SELECT) selectButton = button;
            button.setToolTipText(toolHintFor(tool));
            button.addActionListener(event -> selectTool(tool));
            button.setEnabled(false);
            registerWidgetListeners(button, layer -> button.setEnabled(false), layer -> button.setEnabled(true));
            group.add(button);
            buttons.add(button);
        }
        selectButton.setSelected(true);
        toolHint = new JLabel(toolHintFor(Tool.SELECT), JLabel.CENTER);
        panel.add(buttons, BorderLayout.CENTER);
        panel.add(toolHint, BorderLayout.PAGE_END);
        return panel;
    }

    private static String toolHintFor(Tool tool) {
        return switch (tool) {
            case SELECT -> "Shift+click to add · Ctrl+click to insert";
            case ADD -> "Click to append · Esc to finish";
            case INSERT -> "Click near an edge to insert · Esc to finish";
        };
    }

    private void bindTools(BoundPointsPainter painter) {
        if (toolPainter == painter) return;
        selectTool(Tool.SELECT);
        toolPainter = painter;
    }

    private void selectTool(Tool tool) {
        if (tool == Tool.SELECT) selectButton.setSelected(true);
        toolHint.setText(toolHintFor(tool));
        if (toolPainter != null) {
            toolPainter.getPlacement().select(tool);
            EventBus.publish(new ViewerRepaintQueued());
        }
    }

    private PointLocationWidget createSelectedBoundLocationWidget() {
        return new BoundLocationWidget(this);
    }

    private void autoGenerateBounds() {
        LayerPainter layerPainter = getCachedLayerPainter();
        if (!(layerPainter instanceof ShipPainter shipPainter)) return;
        
        if (shipPainter.getSprite() == null || shipPainter.getSprite().getImage() == null) return;
        java.awt.image.BufferedImage image = shipPainter.getSprite().getImage();

        java.awt.geom.Point2D anchor = shipPainter.getAnchor();
        java.util.List<java.awt.geom.Point2D> generatedPoints = shipeditor.utility.graphics.CollisionHullGenerator.generateBounds(image, anchor);
        
        if (generatedPoints.isEmpty()) {
            javax.swing.JOptionPane.showMessageDialog(this, StringManager.getString("COULD_NOT_GENERATE_BOUNDS_SPRITE_MIGHT_B_MSG"), "Warning", javax.swing.JOptionPane.WARNING_MESSAGE);
            return;
        }

        BoundPointsPainter boundsPainter = shipPainter.getBoundsPainter();
        if (boundsPainter == null) return;
        java.util.List<BoundPoint> oldBounds = new java.util.ArrayList<>(boundsPainter.getPointsIndex());
        
        java.util.List<BoundPoint> newBounds = new java.util.ArrayList<>();
        for (java.awt.geom.Point2D point : generatedPoints) {
            newBounds.add(new BoundPoint(point, shipPainter));
        }

        selectTool(Tool.SELECT);
        shipeditor.undo.EditDispatch.postBoundsReplaced(boundsPainter, oldBounds, newBounds);
    }

}
