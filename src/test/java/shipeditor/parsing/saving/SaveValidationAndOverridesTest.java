package shipeditor.parsing.saving;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import shipeditor.components.instrument.weapon.WeaponFirePanelUtilities;
import shipeditor.components.viewer.entities.weapon.WeaponSlotOverride;
import shipeditor.components.viewer.entities.weapon.WeaponSlotPoint;
import shipeditor.components.viewer.layers.LayerManager;
import shipeditor.representation.ship.HullStyle;
import shipeditor.representation.weapon.ProjectileSpecFile;
import shipeditor.undo.UndoOverseer;
import shipeditor.undo.edits.features.PropertyValueEdit;
import shipeditor.utility.UtilityEnums.EditCategory;

import javax.swing.JPanel;
import javax.swing.JTextField;
import java.awt.Color;
import java.awt.geom.Point2D;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SaveValidationAndOverridesTest {

    @BeforeEach
    @AfterEach
    void cleanupGlobals() {
        UndoOverseer.setPaused(false);
        UndoOverseer.getUndoStack().clear();
        UndoOverseer.getRedoStack().clear();
    }

    @Test
    void invalidAndSkipPropertiesControlEditorCommit() {
        JTextField field = new JTextField("bad");
        WeaponFirePanelUtilities.setFieldValidationError(field, "Must be a number");
        assertFalse(SaveCoordinator.commitEditor(field));

        field.putClientProperty(SaveCoordinator.SKIP_COMMIT_PROPERTY, Boolean.TRUE);
        WeaponFirePanelUtilities.clearFieldValidation(field);
        assertTrue(SaveCoordinator.commitEditor(field));

        AtomicBoolean committerResult = new AtomicBoolean(false);
        JPanel owner = new JPanel();
        SaveCoordinator.registerPendingCommitter(owner, committerResult::get);
        try {
            assertFalse(SaveCoordinator.commitPendingCommitters());
            committerResult.set(true);
            assertTrue(SaveCoordinator.commitPendingCommitters());
        } finally {
            committerResult.set(true);
        }
    }

    @Test
    void standaloneProjectileAndStyleEditsTrackDirtyStateAndUndo() {
        LayerManager layerManager = new LayerManager();

        ProjectileSpecFile spec = new ProjectileSpecFile();
        spec.setId("test_proj");
        spec.setLength(10.0);

        PropertyValueEdit<Double> projEdit = new PropertyValueEdit<>(
                "Length", EditCategory.PROJECTILE, spec, null, 10.0, 25.0, spec::setLength, null);
        assertEquals(EditCategory.PROJECTILE, projEdit.getCategory());
        spec.setLength(25.0);
        UndoOverseer.post(projEdit);

        UndoOverseer.getUndoAction().actionPerformed(null);
        assertEquals(10.0, spec.getLength());
        UndoOverseer.getRedoAction().actionPerformed(null);
        assertEquals(25.0, spec.getLength());

        layerManager.markStandaloneProjectileUnsaved(spec);
        assertTrue(layerManager.isStandaloneProjectileDirty(spec));
        assertTrue(layerManager.getDirtyStandaloneProjectiles().contains(spec));
        layerManager.markStandaloneProjectileSaved(spec);
        assertFalse(layerManager.isStandaloneProjectileDirty(spec));

        HullStyle style = new HullStyle();
        Color oldColor = new Color(10, 20, 30, 255);
        Color newColor = new Color(40, 50, 60, 255);
        style.setShieldRingColor(oldColor);
        PropertyValueEdit<Color> styleEdit = new PropertyValueEdit<>(
                "Shield color", EditCategory.STYLE, style, null, oldColor, newColor, style::setShieldRingColor, null);
        assertEquals(EditCategory.STYLE, styleEdit.getCategory());
        styleEdit.redo();
        assertEquals(newColor, style.getShieldRingColor());
        styleEdit.undo();
        assertEquals(oldColor, style.getShieldRingColor());

        layerManager.markStyleUnsaved(style);
        assertTrue(layerManager.isStyleDirty(style));
        assertTrue(layerManager.getDirtyStyles().contains(style));
        layerManager.markStyleSaved(style);
        assertFalse(layerManager.isStyleDirty(style));
    }

    @Test
    void slotSkinOverridePreservesBaseAngleAndBaseArc() {
        WeaponSlotPoint slot = new WeaponSlotPoint(new Point2D.Double(10, 20), null);
        slot.setAngle(15.0);
        slot.setArc(90.0);

        WeaponSlotOverride override = WeaponSlotOverride.builder()
                .angle(60.0)
                .arc(180.0)
                .build();
        slot.setSkinOverride(override);

        assertEquals(15.0, slot.getBaseAngle());
        assertEquals(90.0, slot.getBaseArc());
        assertEquals(60.0, slot.getAngle());
        assertEquals(180.0, slot.getArc());

        slot.setSkinOverride(null);
        assertEquals(15.0, slot.getAngle());
        assertEquals(90.0, slot.getArc());
    }
}
