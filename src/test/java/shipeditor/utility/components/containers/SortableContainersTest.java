package shipeditor.utility.components.containers;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import shipeditor.utility.themes.Themes;

import javax.swing.DefaultListModel;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Component;
import java.awt.Point;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTargetContext;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SortableContainersTest {

    private static final DataFlavor STRING_FLAVOR = DataFlavor.stringFlavor;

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
    void sortableListAndTreePreserveCustomRenderersAcrossUpdateUi() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            FlatDarkLaf.setup();
            Themes.setupColors();

            DefaultListModel<String> model = new DefaultListModel<>();
            model.addElement("Alpha");
            model.addElement("Beta");

            TestSortableList customList = new TestSortableList(model);
            ListCellRenderer<String> customRenderer = (list, value, index, isSelected, cellHasFocus) ->
                    new JLabel(value);
            customList.setCellRenderer(customRenderer);

            TestSortableList defaultList = new TestSortableList(model);

            FlatLightLaf.setup();
            Themes.setupColors();
            customList.updateUI();
            defaultList.updateUI();

            assertSame(customRenderer, customList.getCellRenderer());

            Color listBg = defaultList.getBackground();
            Component evenComp = defaultList.getCellRenderer().getListCellRendererComponent(
                    defaultList, "Alpha", 0, false, false);
            Color evenBg = evenComp.getBackground();
            Component oddComp = defaultList.getCellRenderer().getListCellRendererComponent(
                    defaultList, "Beta", 1, false, false);
            Color oddBg = oddComp.getBackground();
            assertEquals(Themes.getAlternateRowBackgroundColor(listBg), evenBg);
            assertEquals(listBg, oddBg);
        });
    }

    @Test
    void sortableListDropHonorsAcceptAndRejectContractsAndGuardsEmptyFlavors() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            DefaultListModel<String> model = new DefaultListModel<>();
            model.addElement("First");
            TestSortableList list = new TestSortableList(model);
            list.setFixedCellWidth(120);
            list.setFixedCellHeight(20);
            list.setSize(120, 80);

            Transferable validTransferable = new StringSelection("Second");
            RecordingDragEvent dragOver = new RecordingDragEvent(
                    list.getDropTarget().getDropTargetContext(), new Point(10, 35), validTransferable);
            list.getDropTarget().dragOver(dragOver);

            Transferable emptyFlavors = new EmptyFlavorTransferable();
            RecordingDropEvent emptyDrop = new RecordingDropEvent(
                    list.getDropTarget().getDropTargetContext(), new Point(10, 35), emptyFlavors);
            list.getDropTarget().drop(emptyDrop);
            assertTrue(emptyDrop.rejected);
            assertFalse(emptyDrop.accepted);
            assertEquals(1, model.size());

            list.getDropTarget().dragOver(dragOver);
            RecordingDropEvent validDrop = new RecordingDropEvent(
                    list.getDropTarget().getDropTargetContext(), new Point(10, 35), validTransferable);
            list.getDropTarget().drop(validDrop);
            assertTrue(validDrop.accepted);
            assertFalse(validDrop.rejected);
            assertTrue(validDrop.completed);
            assertTrue(validDrop.completeSuccess);
            assertEquals(2, model.size());
            assertTrue(list.sortedCalled.get());
        });
    }

    @Test
    void sortableTabbedPaneDropRejectsCrossPaneInvalidAndEmptyFlavorDrops() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            TestSortableTabbedPane pane = new TestSortableTabbedPane();
            pane.addTab("Tab A", new JPanel());
            pane.addTab("Tab B", new JPanel());
            pane.setSize(300, 120);
            pane.doLayout();

            TestSortableTabbedPane otherPane = new TestSortableTabbedPane();
            DataFlavor tabFlavor = new DataFlavor(DataFlavor.javaJVMLocalObjectMimeType, "SortableTab");

            // Invalid dragTabIndex (-1) must reject without throwing IndexOutOfBoundsException
            RecordingDropEvent invalidIndexDrop = new RecordingDropEvent(
                    pane.getDropTarget().getDropTargetContext(), new Point(200, 10),
                    new TabSourceTransferable(tabFlavor, pane));
            pane.getDropTarget().drop(invalidIndexDrop);
            assertTrue(invalidIndexDrop.rejected);
            assertFalse(invalidIndexDrop.accepted);

            // Empty flavors must reject cleanly
            pane.setDragTabIndex(0);
            RecordingDropEvent emptyDrop = new RecordingDropEvent(
                    pane.getDropTarget().getDropTargetContext(), new Point(200, 10),
                    new EmptyFlavorTransferable());
            pane.getDropTarget().drop(emptyDrop);
            assertTrue(emptyDrop.rejected);
            assertFalse(emptyDrop.accepted);

            // Cross-pane drop must accept and complete(false), leaving tab order intact and resetting dragTabIndex
            pane.setDragTabIndex(0);
            RecordingDropEvent crossPaneDrop = new RecordingDropEvent(
                    pane.getDropTarget().getDropTargetContext(), new Point(100, 10),
                    new TabSourceTransferable(tabFlavor, otherPane));
            pane.getDropTarget().drop(crossPaneDrop);
            assertTrue(crossPaneDrop.accepted);
            assertTrue(crossPaneDrop.completed);
            assertFalse(crossPaneDrop.completeSuccess);
            assertEquals("Tab A", pane.getTitleAt(0));
            assertEquals(-1, pane.getDragTabIndex());
        });
    }

    private static final class TestSortableList extends SortableList<String> {
        private final AtomicBoolean sortedCalled = new AtomicBoolean(false);

        private TestSortableList(DefaultListModel<String> model) {
            super(model);
        }

        @Override
        protected void sortListModel() {
            sortedCalled.set(true);
        }

        @Override
        protected Transferable createTransferableFromEntry(String entry) {
            return createSingleEntryTransferable(entry, STRING_FLAVOR);
        }

        @Override
        protected boolean isSupported(Transferable transferable) {
            return transferable != null && transferable.isDataFlavorSupported(STRING_FLAVOR);
        }
    }

    private static final class TestSortableTabbedPane extends SortableTabbedPane {
        @Override
        protected void sortTabObjects() {
        }
    }

    private static final class EmptyFlavorTransferable implements Transferable {
        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[0];
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return false;
        }

        @Override
        public Object getTransferData(DataFlavor flavor) {
            return null;
        }
    }

    private static final class TabSourceTransferable implements Transferable {
        private final DataFlavor tabFlavor;
        private final Object source;

        private TabSourceTransferable(DataFlavor tabFlavor, Object source) {
            this.tabFlavor = tabFlavor;
            this.source = source;
        }

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[] {tabFlavor};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return tabFlavor.getHumanPresentableName().equals(flavor.getHumanPresentableName());
        }

        @Override
        public Object getTransferData(DataFlavor flavor) {
            return source;
        }
    }

    private static final class RecordingDragEvent extends DropTargetDragEvent {
        private final Transferable transferable;

        private RecordingDragEvent(DropTargetContext dtc, Point loc, Transferable transferable) {
            super(dtc, loc, DnDConstants.ACTION_MOVE, DnDConstants.ACTION_MOVE);
            this.transferable = transferable;
        }

        @Override
        public Transferable getTransferable() {
            return transferable;
        }

        @Override
        public void acceptDrag(int dragOperation) {
        }

        @Override
        public void rejectDrag() {
        }
    }

    private static final class RecordingDropEvent extends DropTargetDropEvent {
        private final Transferable transferable;
        private boolean accepted;
        private boolean rejected;
        private boolean completed;
        private boolean completeSuccess;

        private RecordingDropEvent(DropTargetContext dtc, Point loc, Transferable transferable) {
            super(dtc, loc, DnDConstants.ACTION_MOVE, DnDConstants.ACTION_MOVE);
            this.transferable = transferable;
        }

        @Override
        public Transferable getTransferable() {
            return transferable;
        }

        @Override
        public void acceptDrop(int dropAction) {
            accepted = true;
        }

        @Override
        public void rejectDrop() {
            rejected = true;
        }

        @Override
        public void dropComplete(boolean success) {
            completed = true;
            completeSuccess = success;
        }
    }
}
