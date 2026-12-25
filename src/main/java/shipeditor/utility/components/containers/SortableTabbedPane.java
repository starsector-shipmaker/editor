package shipeditor.utility.components.containers;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;

import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JRootPane;
import javax.swing.JTabbedPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.metal.MetalTabbedPaneUI;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.dnd.*;
import java.awt.image.BufferedImage;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.IntStream;

@Log4j2
@SuppressWarnings("AbstractClassWithOnlyOneDirectInheritor")
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2", "MS_EXPOSE_REP"})
public abstract class SortableTabbedPane extends JTabbedPane {

    private static final String SCROLL_TABS_BACKWARD_ACTION = "scrollTabsBackwardAction";
    private static final String SCROLL_TABS_FORWARD_ACTION = "scrollTabsForwardAction";
    private static final String TABBED_PANE_TEXT_ICON_GAP = "TabbedPane.textIconGap";
    private final TabbedGlassPane glassPane;

    private final DropTarget dropTarget;

    @Override
    public synchronized DropTarget getDropTarget() {
        return dropTarget;
    }

    @Getter @Setter
    private volatile int dragTabIndex = -1;

    private Rectangle backwardScroller = new Rectangle();
    private Rectangle forwardScroller = new Rectangle();

    @SuppressWarnings("ThisEscapedInObjectConstruction")
    protected SortableTabbedPane() {
        glassPane = new TabbedGlassPane(this);
        int ops = DnDConstants.ACTION_COPY_OR_MOVE;
        dropTarget = new DropTarget(glassPane, ops, new TabDropTargetListener(), true);
        DragSource.getDefaultDragSource().createDefaultDragGestureRecognizer(
                this, ops, new TabDragGestureListener());
    }

    @SuppressWarnings("MethodOnlyUsedFromInnerClass")
    private int getTargetTabIndex(Point glassPoint) {
        Point tabPoint = SwingUtilities.convertPoint(glassPane, glassPoint, this);
        Point point;
        if (SortableTabbedPane.isTopBottomTabPlacement(getTabPlacement())) {
            point = new Point(1, 0);
        } else {
            point = new Point(0, 1);
        }
        IntStream intStream = IntStream.range(0, getTabCount()).filter(index -> {
            Rectangle bounds = getBoundsAt(index);
            if (bounds == null) {
                return false;
            }
            bounds.translate(-bounds.width * point.x / 2, -bounds.height * point.y / 2);
            return bounds.contains(tabPoint);
        });
        IntSupplier intSupplier = () -> {
            int count = getTabCount();
            if (count == 0) return -1;
            Rectangle bounds = getBoundsAt(count - 1);
            if (bounds == null) {
                return -1;
            }
            bounds.translate(bounds.width * point.x / 2, bounds.height * point.y / 2);
            return bounds.contains(tabPoint) ? count : -1;
        };
        OptionalInt first = intStream.findFirst();
        return first.orElseGet(intSupplier);
    }

    @SuppressWarnings("MethodOnlyUsedFromInnerClass")
    private void initGlassPane(Point tabPoint) {
        JRootPane rootPane = getRootPane();
        rootPane.setGlassPane(glassPane);

        Component component = this.getTabComponentAt(dragTabIndex);
        Supplier<Component> componentSupplier = () -> {
            String title = getTitleAt(dragTabIndex);
            Icon icon = getIconAt(dragTabIndex);
            JLabel label = new JLabel(title, icon, SwingConstants.LEADING);
            label.setIconTextGap(UIManager.getInt(TABBED_PANE_TEXT_ICON_GAP));
            return label;
        };
        Component copy = Optional.ofNullable(component).orElseGet(componentSupplier);
        Dimension preferredSize = copy.getPreferredSize();
        BufferedImage image = new BufferedImage(preferredSize.width, preferredSize.height,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics2D = image.createGraphics();
        SwingUtilities.paintComponent(graphics2D, copy, glassPane, 0, 0,
                preferredSize.width, preferredSize.height);
        graphics2D.dispose();
        glassPane.setDraggingGhost(image);
        if (component != null) {
            setTabComponentAt(dragTabIndex, component);
        }

        Point glassPt = SwingUtilities.convertPoint(this, tabPoint, glassPane);
        glassPane.setPoint(glassPt);
        glassPane.setVisible(true);
    }

    private static boolean isTopBottomTabPlacement(int tabPlacement) {
        return tabPlacement == SwingConstants.TOP || tabPlacement == SwingConstants.BOTTOM;
    }

    protected abstract void sortTabObjects();

    private class TabDropTargetListener extends DropTargetAdapter {
        private static final Point HIDDEN_POINT = new Point(0, -1000);

        private static Optional<TabbedGlassPane> getGlassPane(Component component) {
            Class<TabbedGlassPane> paneClass = TabbedGlassPane.class;
            Predicate<Component> isInstance = paneClass::isInstance;
            Function<Component, TabbedGlassPane> cast = paneClass::cast;
            return Optional.ofNullable(component).filter(isInstance).map(cast);
        }

        private DataFlavor findTabFlavor(DataFlavor[] dataFlavors, Transferable transferable) {
            if (dataFlavors == null || transferable == null) {
                return null;
            }
            for (DataFlavor flavor : dataFlavors) {
                if (flavor != null
                        && TabDragGestureListener.TabTransferable.NAME.equals(flavor.getHumanPresentableName())
                        && transferable.isDataFlavorSupported(flavor)) {
                    return flavor;
                }
            }
            return null;
        }

        @Override public void dragEnter(DropTargetDragEvent dtde) {
            DropTargetContext dropTargetContext = dtde.getDropTargetContext();
            Component component = dropTargetContext.getComponent();
            Optional<TabbedGlassPane> glassPaneOptional = TabDropTargetListener.getGlassPane(component);
            glassPaneOptional.ifPresent(pane -> {
                Transferable transferable = dtde.getTransferable();
                DataFlavor[] dataFlavors = dtde.getCurrentDataFlavors();
                if (findTabFlavor(dataFlavors, transferable) != null) {
                    dtde.acceptDrag(dtde.getDropAction());
                } else {
                    dtde.rejectDrag();
                }
            });
        }

        @Override public void dragExit(DropTargetEvent dte) {
            DropTargetContext dropTargetContext = dte.getDropTargetContext();
            Component component = dropTargetContext.getComponent();
            Optional<TabbedGlassPane> glassPaneOptional = TabDropTargetListener.getGlassPane(component);
            glassPaneOptional.ifPresent(pane -> {
                pane.setPoint(HIDDEN_POINT);
                pane.setTargetRect(0, 0, 0, 0);
                pane.repaint();
            });
        }

        @Override public void dragOver(DropTargetDragEvent dtde) {
            DropTargetContext dropTargetContext = dtde.getDropTargetContext();
            Component component = dropTargetContext.getComponent();
            Optional<TabbedGlassPane> glassPaneOptional = TabDropTargetListener.getGlassPane(component);
            glassPaneOptional.ifPresent(pane -> {
                Point glassPt = dtde.getLocation();

                SortableTabbedPane tabbedPane = pane.getTabbedPane();
                this.initTargetLine(tabbedPane.getTargetTabIndex(glassPt));
                this.autoScrollTest(glassPt);

                pane.setPoint(glassPt);
                pane.repaint();
            });
        }

        @Override public void drop(DropTargetDropEvent dtde) {
            DropTargetContext dropTargetContext = dtde.getDropTargetContext();
            Component c = dropTargetContext.getComponent();
            Optional<TabbedGlassPane> tabbedGlassPane = TabDropTargetListener.getGlassPane(c);
            if (tabbedGlassPane.isEmpty()) {
                dtde.rejectDrop();
                return;
            }
            TabbedGlassPane pane = tabbedGlassPane.get();
            SortableTabbedPane tabbedPane = pane.getTabbedPane();
            boolean accepted = false;
            boolean success = false;
            try {
                Transferable transferable = dtde.getTransferable();
                DataFlavor[] dataFlavors = transferable != null ? transferable.getTransferDataFlavors() : null;
                DataFlavor tabFlavor = findTabFlavor(dataFlavors, transferable);
                int dragged = tabbedPane.getDragTabIndex();
                int target = tabbedPane.getTargetTabIndex(dtde.getLocation());
                if (tabFlavor == null || dragged < 0 || dragged >= tabbedPane.getTabCount()
                        || target < 0 || target > tabbedPane.getTabCount() || dragged == target) {
                    dtde.rejectDrop();
                    return;
                }

                dtde.acceptDrop(DnDConstants.ACTION_MOVE);
                accepted = true;

                Object transferData = transferable.getTransferData(tabFlavor);
                if (transferData != tabbedPane) {
                    log.debug("Rejected cross-pane tab drop on SortableTabbedPane");
                    return;
                }

                success = this.convertTab(dragged, target);
            } catch (java.awt.datatransfer.UnsupportedFlavorException | java.io.IOException | RuntimeException ex) {
                log.error("Failed to conclude tab drop on SortableTabbedPane", ex);
            } finally {
                if (accepted) {
                    dtde.dropComplete(success);
                }
                tabbedPane.setDragTabIndex(-1);
                pane.setVisible(false);
            }
        }

        private boolean convertTab(int dragged, int target) {
            int tabCount = getTabCount();
            if (dragged < 0 || dragged >= tabCount || target < 0 || target > tabCount || dragged == target) {
                return false;
            }
            final Component component = getComponentAt(dragged);
            final Component tab = getTabComponentAt(dragged);
            final String title = getTitleAt(dragged);
            final Icon icon = getIconAt(dragged);
            final String tip = getToolTipTextAt(dragged);
            final boolean isEnabled = isEnabledAt(dragged);
            int targetIndex = dragged > target ? target : target - 1;
            if (targetIndex < 0 || targetIndex >= tabCount) {
                return false;
            }
            remove(dragged);
            insertTab(title, icon, component, tip, targetIndex);
            setEnabledAt(targetIndex, isEnabled);
            if (isEnabled) {
                setSelectedIndex(targetIndex);
            }
            setTabComponentAt(targetIndex, tab);
            sortTabObjects();
            return true;
        }

        private void autoScrollTest(Point glassPoint) {
            Rectangle bounds = getTabAreaBounds();
            int scrollerSize = 20;
            int buttonSize = 30;
            if (SortableTabbedPane.isTopBottomTabPlacement(getTabPlacement())) {
                backwardScroller.setBounds(bounds.x, bounds.y, scrollerSize, bounds.height);
                forwardScroller.setBounds(bounds.x + bounds.width - scrollerSize - buttonSize, bounds.y,
                        scrollerSize + buttonSize, bounds.height);
            } else {
                backwardScroller.setBounds(bounds.x, bounds.y, bounds.width, scrollerSize);
                forwardScroller.setBounds(bounds.x, bounds.y + bounds.height - scrollerSize - buttonSize,
                        bounds.width, scrollerSize + buttonSize);
            }
            backwardScroller = SwingUtilities.convertRectangle(getParent(),
                    backwardScroller, glassPane);
            forwardScroller = SwingUtilities.convertRectangle(getParent(),
                    forwardScroller, glassPane);
            if (backwardScroller.contains(glassPoint)) {
                clickArrowButton(SCROLL_TABS_BACKWARD_ACTION);
            } else if (forwardScroller.contains(glassPoint)) {
                clickArrowButton(SCROLL_TABS_FORWARD_ACTION);
            }
        }

        private Rectangle getTabAreaBounds() {
            Rectangle bounds = getBounds();

            Component selectedComponent = getSelectedComponent();
            Function<Component, Rectangle> getBounds = a -> a.getBounds();
            Supplier<Rectangle> supplier = Rectangle::new;
            Rectangle selectedComponentBounds = Optional.ofNullable(selectedComponent)
                    .map(getBounds)
                    .orElseGet(supplier);

            int placement = getTabPlacement();
            if (SortableTabbedPane.isTopBottomTabPlacement(placement)) {
                bounds.height = bounds.height - selectedComponentBounds.height;
                if (placement == SwingConstants.BOTTOM) {
                    bounds.y += selectedComponentBounds.y + selectedComponentBounds.height;
                }
            } else {
                bounds.width = bounds.width - selectedComponentBounds.width;
                if (placement == SwingConstants.RIGHT) {
                    bounds.x += selectedComponentBounds.x + selectedComponentBounds.width;
                }
            }

            bounds.grow(2, 2);
            return bounds;
        }

        private void clickArrowButton(String actionKey) {
            JButton forwardButton = null;
            JButton backwardButton = null;
            for (Component c : getComponents()) {
                if (c instanceof JButton) {
                    if (Objects.isNull(forwardButton)) {
                        forwardButton = (JButton) c;
                    } else if (Objects.isNull(backwardButton)) {
                        backwardButton = (JButton) c;
                    }
                }
            }
            JButton b = SCROLL_TABS_FORWARD_ACTION.equals(actionKey) ? forwardButton : backwardButton;
            Optional.ofNullable(b)
                    .filter(a -> a.isEnabled())
                    .ifPresent(a -> a.doClick());
        }

        private void initTargetLine(int next) {
            boolean isSideNeighbor = next < 0 || dragTabIndex == next || next - dragTabIndex == 1;
            if (isSideNeighbor) {
                glassPane.setTargetRect(0, 0, 0, 0);
                return;
            }
            int max = Math.max(0, next - 1);
            Rectangle boundsAt = getBoundsAt(max);
            Optional.ofNullable(boundsAt).ifPresent(boundsRect -> {
                final Rectangle converted = SwingUtilities.convertRectangle(SortableTabbedPane.this,
                        boundsRect, glassPane);
                int min = Math.min(next, 1);
                int lineSize = 3;
                if (SortableTabbedPane.isTopBottomTabPlacement(getTabPlacement())) {
                    glassPane.setTargetRect(converted.x + converted.width * min - lineSize / 2,
                            converted.y, lineSize, converted.height);
                } else {
                    glassPane.setTargetRect(converted.x, converted.y + converted.height * min - lineSize / 2,
                            converted.width, lineSize);
                }
            });
        }

    }

    private static class TabbedGlassPane extends JComponent {

        @Getter
        public final SortableTabbedPane tabbedPane;
        private final Rectangle line = new Rectangle();
        private final Point location = new Point();
        @Getter @Setter
        private transient BufferedImage draggingGhost;

        TabbedGlassPane(SortableTabbedPane pane) {
            this.tabbedPane = pane;
        }

        void setTargetRect(int x, int y, int width, int height) {
            line.setBounds(x, y, width, height);
        }

        void setPoint(Point point) {
            this.location.setLocation(point);
        }

        @Override
        public boolean isOpaque() {
            return false;
        }

        @Override
        public void setVisible(boolean aFlag) {
            super.setVisible(aFlag);
            if (!aFlag) {
                this.setTargetRect(0, 0, 0, 0);
                this.setDraggingGhost(null);
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.5f));
            if (draggingGhost != null) {
                double x = location.getX() - draggingGhost.getWidth(this) / 2.0d;
                double y = location.getY() - draggingGhost.getHeight(this) / 2.0d;
                g2.drawImage(draggingGhost, (int) x, (int) y, this);
            }
            g2.setPaint(Color.BLACK);
            g2.fill(line);
            g2.dispose();
        }

    }

    private static class TabDragGestureListener implements DragGestureListener {
        private final DragSourceListener handler = new TabDragSourceListener();

        @Override public void dragGestureRecognized(DragGestureEvent dge) {
            Optional.ofNullable(dge.getComponent())
                    .filter(SortableTabbedPane.class::isInstance)
                    .map(SortableTabbedPane.class::cast)
                    .filter(tabbedPane -> tabbedPane.getTabCount() > 1)
                    .ifPresent(pane -> startDrag(dge, pane));
        }

        private void startDrag(DragGestureEvent e, SortableTabbedPane tabbedPane) {
            Point tabPoint = e.getDragOrigin();
            int indexAtLocation = tabbedPane.indexAtLocation(tabPoint.x, tabPoint.y);
            int selectedIndex = tabbedPane.getSelectedIndex();
            boolean isTabRunsRotated = !(tabbedPane.getUI() instanceof MetalTabbedPaneUI)
                    && tabbedPane.getTabLayoutPolicy() == JTabbedPane.WRAP_TAB_LAYOUT
                    && indexAtLocation != selectedIndex;
            tabbedPane.dragTabIndex = isTabRunsRotated ? selectedIndex : indexAtLocation;
            if (tabbedPane.dragTabIndex >= 0 && tabbedPane.isEnabledAt(tabbedPane.dragTabIndex)) {
                tabbedPane.initGlassPane(tabPoint);
                try {
                    e.startDrag(DragSource.DefaultMoveDrop, new TabTransferable(tabbedPane), handler);
                } catch (InvalidDnDOperationException ex) {
                    throw new IllegalStateException(ex);
                }
            }
        }

        @SuppressWarnings("InnerClassTooDeeplyNested")
        private static class TabTransferable implements Transferable {
            private static final String NAME = "SortableTab";
            private final Component tabbedPane;

            TabTransferable(Component pane) {
                this.tabbedPane = pane;
            }

            @Override public Object getTransferData(DataFlavor flavor) {
                return tabbedPane;
            }

            @Override public DataFlavor[] getTransferDataFlavors() {
                return new DataFlavor[] {new DataFlavor(DataFlavor.javaJVMLocalObjectMimeType, NAME)};
            }

            @Override public boolean isDataFlavorSupported(DataFlavor flavor) {
                return NAME.equals(flavor.getHumanPresentableName());
            }
        }

        @SuppressWarnings({"PackageVisibleInnerClass", "InnerClassTooDeeplyNested"})
        static class TabDragSourceListener extends DragSourceAdapter {

            @Override public void dragEnter(DragSourceDragEvent dsde) {
                DragSourceContext dragSourceContext = dsde.getDragSourceContext();
                dragSourceContext.setCursor(DragSource.DefaultMoveDrop);
            }

            @Override public void dragExit(DragSourceEvent dse) {
                DragSourceContext dragSourceContext = dse.getDragSourceContext();
                dragSourceContext.setCursor(DragSource.DefaultMoveNoDrop);
            }

            @Override public void dragDropEnd(DragSourceDropEvent dsde) {
                DragSourceContext dragSourceContext = dsde.getDragSourceContext();
                Component component = dragSourceContext.getComponent();
                if (component instanceof SortableTabbedPane pane) {
                    pane.setDragTabIndex(-1);
                }
                if (component instanceof JComponent) {
                    JRootPane rp = ((JComponent) component).getRootPane();
                    if (rp != null && rp.getGlassPane() != null) {
                        rp.getGlassPane().setVisible(false);
                    }
                }
            }

        }

    }

}
