package shipeditor.utility.components.containers;

import javax.swing.ListModel;

import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;
import shipeditor.utility.Errors;
import shipeditor.utility.themes.Themes;

import javax.swing.DefaultListModel;
import javax.swing.JList;
import javax.swing.ListCellRenderer;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.*;
import java.io.IOException;
import java.util.function.Consumer;

@Log4j2
@SuppressWarnings("NoopMethodInAbstractClass")
public abstract class SortableList<E> extends JList<E> implements DragGestureListener, DragSourceListener {

    private final Rectangle targetLine = new Rectangle();
    private int draggedIndex = -1;
    private int targetIndex = -1;

    @Getter @Setter
    private boolean dragEnabled;

    @SuppressWarnings("ThisEscapedInObjectConstruction")
    protected SortableList(ListModel<E> dataModel) {
        super(dataModel);
        int actionCopyOrMove = DnDConstants.ACTION_COPY_OR_MOVE;
        new DropTarget(this, actionCopyOrMove, new ItemDropTargetListener(), true);
        DragSource.getDefaultDragSource().createDefaultDragGestureRecognizer(this, actionCopyOrMove, this);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (enabled) {
            this.setBackground(Themes.getListBackgroundColor());
        } else {
            this.setBackground(Themes.getListDisabledColor());
        }
    }

    protected abstract void sortListModel();

    protected abstract Transferable createTransferableFromEntry(E entry);

    protected final Transferable createSingleEntryTransferable(E entry, DataFlavor entryFlavor) {
        DataFlavor sourceFlavor = new DataFlavor(this.getClass(), String.valueOf(this.hashCode()));
        return new Transferable() {
            @Override
            public DataFlavor[] getTransferDataFlavors() {
                return new DataFlavor[] {entryFlavor, sourceFlavor};
            }

            @Override
            public boolean isDataFlavorSupported(DataFlavor flavor) {
                return flavor.equals(entryFlavor);
            }

            @Override
            public Object getTransferData(DataFlavor flavor) {
                return entry;
            }
        };
    }

    protected abstract boolean isSupported(Transferable transferable);

    @SuppressWarnings({"ParameterHidesMemberVariable", "BooleanMethodNameMustStartWithQuestion"})
    protected boolean confirmDrop(int targetIndex, E entry) {
        if (!this.isEnabled() || !(getModel() instanceof DefaultListModel<E> model)) {
            return false;
        }
        int clampedIndex = Math.max(0, Math.min(targetIndex, model.size()));
        model.add(clampedIndex, entry);
        setSelectedIndex(clampedIndex);
        return true;
    }

    protected void actOnSelectedEntry(Consumer<E> action) {
        int index = this.getSelectedIndex();
        if (index != -1) {
            ListModel<E> listModel = this.getModel();
            E feature = listModel.getElementAt(index);
            action.accept(feature);
        }
    }

    @Override
    public void updateUI() {
        ListCellRenderer<? super E> existing = getCellRenderer();
        boolean hasCustomRenderer = existing != null
                && !(existing instanceof javax.swing.plaf.UIResource)
                && !(existing instanceof StripedDefaultRenderer);
        if (!hasCustomRenderer) {
            setCellRenderer(null);
        }
        super.updateUI();
        if (hasCustomRenderer) {
            setCellRenderer(existing);
            if (existing instanceof Component comp) {
                javax.swing.SwingUtilities.updateComponentTreeUI(comp);
            }
            return;
        }
        ListCellRenderer<? super E> renderer = getCellRenderer();
        setCellRenderer(new StripedDefaultRenderer<>(renderer));
    }

    private static final class StripedDefaultRenderer<E> implements ListCellRenderer<E> {
        private final ListCellRenderer<? super E> delegate;

        private StripedDefaultRenderer(ListCellRenderer<? super E> delegate) {
            this.delegate = delegate;
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends E> list, E value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            Component c = delegate.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (isSelected) {
                c.setForeground(list.getSelectionForeground());
                c.setBackground(list.getSelectionBackground());
            } else {
                c.setForeground(list.getForeground());
                Color listBg = list.getBackground();
                c.setBackground(index % 2 == 0
                        ? Themes.getAlternateRowBackgroundColor(listBg)
                        : listBg);
            }
            return c;
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (targetIndex >= 0) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setPaint(Color.GRAY);
            g2.fill(targetLine);
            g2.dispose();
        }
    }

    @Override
    public void dragGestureRecognized(DragGestureEvent dge) {
        if (!dragEnabled || !this.isEnabled()) return;
        boolean moreThanOne = getSelectedIndices().length > 1;
        draggedIndex = locationToIndex(dge.getDragOrigin());
        if (moreThanOne || draggedIndex < 0) {
            return;
        }
        try {
            ListModel<E> listModel = this.getModel();
            E toDrag = listModel.getElementAt(draggedIndex);
            Transferable transferable = createTransferableFromEntry(toDrag);
            dge.startDrag(DragSource.DefaultMoveDrop, transferable, this);
        } catch (InvalidDnDOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Override
    public void dragEnter(DragSourceDragEvent dsde) {
        DragSourceContext dragSourceContext = dsde.getDragSourceContext();
        dragSourceContext.setCursor(DragSource.DefaultMoveDrop);
    }

    @Override
    public void dragExit(DragSourceEvent dse) {
        DragSourceContext dragSourceContext = dse.getDragSourceContext();
        dragSourceContext.setCursor(DragSource.DefaultMoveNoDrop);
    }

    @Override
    public void dragOver(DragSourceDragEvent dsde) {
    }

    @Override
    public void dragDropEnd(DragSourceDropEvent dsde) {
    }

    @Override
    public void dropActionChanged(DragSourceDragEvent dsde) {
    }

    private final class ItemDropTargetListener extends DropTargetAdapter {

        @Override
        public void dragExit(DropTargetEvent dte) {
            targetIndex = -1;
            repaint();
        }

        @Override
        public void dragEnter(DropTargetDragEvent dtde) {
            if (isDragAcceptable(dtde)) {
                dtde.acceptDrag(dtde.getDropAction());
            }
            else {
                dtde.rejectDrag();
            }
        }

        @Override
        public void dragOver(DropTargetDragEvent dtde) {
            if (isDragAcceptable(dtde)) {
                dtde.acceptDrag(dtde.getDropAction());
            }
            else {
                dtde.rejectDrag();
                return;
            }
            initTargetLine(dtde.getLocation());
            repaint();
        }

        private void initTargetLine(Point p) {
            Rectangle rect = getCellBounds(0, 0);
            int lineHeight = 2;
            if (rect == null) {
                targetIndex = 0;
                targetLine.setSize(SortableList.this.getWidth(), lineHeight);
                targetLine.setLocation(0, 0);
                return;
            }
            int cellHeight = rect.height;
            ListModel<E> model = getModel();
            int modelSize = model.getSize();
            targetIndex = -1;
            targetLine.setSize(rect.width, lineHeight);
            for (int i = 0; i < modelSize; i++) {
                rect.setLocation(0, cellHeight * i - cellHeight / 2);
                if (rect.contains(p)) {
                    targetIndex = i;
                    targetLine.setLocation(0, i * cellHeight);
                    break;
                }
            }
            if (targetIndex < 0) {
                targetIndex = modelSize;
                targetLine.setLocation(0, targetIndex * cellHeight - lineHeight);
            }
        }

        @Override
        public void drop(DropTargetDropEvent dtde) {
            boolean accepted = false;
            boolean success = false;
            try {
                if (!(getModel() instanceof DefaultListModel<E> model)
                        || !isDropAcceptable(dtde)
                        || targetIndex < 0) {
                    dtde.rejectDrop();
                    return;
                }
                Transferable transferable = dtde.getTransferable();
                DataFlavor[] dataFlavors = transferable != null ? transferable.getTransferDataFlavors() : null;
                if (dataFlavors == null || dataFlavors.length == 0) {
                    dtde.rejectDrop();
                    return;
                }

                dtde.acceptDrop(dtde.getDropAction());
                accepted = true;

                String hashCodeContainer = dataFlavors.length > 1 ? dataFlavors[1].getHumanPresentableName() : "";
                int hash = SortableList.this.hashCode();
                String hashCodeText = String.valueOf(hash);
                boolean fromOutside = !hashCodeContainer.equals(hashCodeText);

                if (fromOutside || draggedIndex < 0 || draggedIndex >= model.size() || model.isEmpty()) {
                    if (handleOutsideDrop(transferable, dataFlavors)) {
                        sortListModel();
                        success = true;
                    }
                } else {
                    commenceLocalDrop(model);
                    sortListModel();
                    success = true;
                }
            } catch (RuntimeException ex) {
                log.error("Failed to conclude drop on SortableList", ex);
            } finally {
                if (accepted) {
                    dtde.dropComplete(success);
                }
                targetIndex = -1;
                draggedIndex = -1;
                repaint();
            }
        }

        private void commenceLocalDrop(DefaultListModel<E> model) {
            if (draggedIndex < 0 || draggedIndex >= model.size()) {
                return;
            }
            int insertIndex = Math.max(0, Math.min(targetIndex, model.size()));
            E draggedElement = model.get(draggedIndex);
            if (insertIndex == draggedIndex) {
                setSelectedIndex(insertIndex);
            }
            else if (insertIndex < draggedIndex) {
                model.remove(draggedIndex);
                model.add(insertIndex, draggedElement);
                setSelectedIndex(insertIndex);
            }
            else {
                model.add(insertIndex, draggedElement);
                model.remove(draggedIndex);
                setSelectedIndex(insertIndex - 1);
            }
        }

        @SuppressWarnings("unchecked")
        private boolean handleOutsideDrop(Transferable transferable, DataFlavor[] dataFlavors) {
            if (transferable == null || dataFlavors == null || dataFlavors.length == 0) {
                return false;
            }
            E entry;
            try {
                entry = (E) transferable.getTransferData(dataFlavors[0]);
            } catch (UnsupportedFlavorException | IOException | ClassCastException e) {
                log.warn("Rejected invalid outside drop payload on SortableList", e);
                return false;
            }
            return confirmDrop(targetIndex, entry);
        }

        private boolean isDragAcceptable(DropTargetDragEvent e) {
            return SortableList.this.isEnabled() && isSupported(e.getTransferable());
        }

        private boolean isDropAcceptable(DropTargetDropEvent e) {
            return SortableList.this.isEnabled() && isSupported(e.getTransferable());
        }

    }

}
