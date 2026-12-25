package shipeditor.components.viewer.painters.points.ship;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import lombok.extern.log4j.Log4j2;
import org.joml.Matrix4f;
import shipeditor.components.ComponentEnums.EditorInstrument;
import shipeditor.components.datafiles.entities.WeaponCSVEntry;
import shipeditor.components.instrument.ship.slots.SlotCreationPane;
import shipeditor.components.viewer.control.ControlPredicates;
import shipeditor.components.viewer.entities.BaseWorldPoint;
import shipeditor.components.viewer.entities.weapon.SlotData;
import shipeditor.components.viewer.entities.weapon.SlotDrawer;
import shipeditor.components.viewer.entities.weapon.WeaponSlotPoint;
import shipeditor.components.viewer.layers.LayerPainter;
import shipeditor.components.viewer.layers.ship.ShipLayer;
import shipeditor.components.viewer.layers.ship.ShipPainter;
import shipeditor.components.viewer.layers.ship.data.ShipVariant;
import shipeditor.components.viewer.layers.weapon.WeaponPainter;
import shipeditor.components.viewer.painters.points.ship.features.FittedWeaponGroup;
import shipeditor.components.viewer.painters.points.ship.features.InstalledFeature;
import shipeditor.representation.weapon.WeaponEnums.WeaponSize;
import shipeditor.representation.weapon.WeaponEnums.WeaponType;
import shipeditor.utility.Utility;
import shipeditor.utility.graphics.opengl.ShapeRenderer;
import shipeditor.utility.graphics.opengl.SpriteRenderer;
import shipeditor.utility.graphics.opengl.TextRenderer;
import shipeditor.utility.overseers.StaticController;

import java.awt.Color;
import java.awt.Font;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Renders non-persistent overlays for {@link WeaponSlotPainter}: creation ghosts,
 * weapon-install hover previews, zoom-scaled slot ID labels, and hover tooltips.
 */
@Log4j2
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2"})
final class WeaponSlotOverlayRenderer {

    private static final float SLOT_TOOLTIP_OFFSET_Y = 12f;
    private static final float SLOT_TOOLTIP_LINE_HEIGHT = 15f;

    private final SlotDrawer slotMockDrawer = new SlotDrawer(null);
    private final SlotDrawer counterpartMockDrawer = new SlotDrawer(null);

    private transient InstalledFeature weaponPreviewFeature;
    private transient WeaponCSVEntry lastPreviewedEntry;

    void cleanup() {
        if (weaponPreviewFeature != null) {
            weaponPreviewFeature.cleanupForRemoval();
            weaponPreviewFeature = null;
        }
        lastPreviewedEntry = null;
    }

    void paintCreationGhost(WeaponSlotPainter painter,
                            SpriteRenderer spriteRenderer,
                            ShapeRenderer shapeRenderer,
                            Matrix4f projection,
                            Matrix4f view) {
        Point2D finalWorldCursor = StaticController.getFinalWorldCursor();
        Point2D worldCounterpart = painter.computeCounterpartPosition(finalWorldCursor);
        boolean mirrorMode = ControlPredicates.isMirrorModeEnabled();

        switch (SlotCreationPane.getMode()) {
            case BY_CLOSEST -> {
                SlotData closest = (SlotData) painter.findClosestPoint(finalWorldCursor);
                if (closest != null) {
                    applySlotSpec(slotMockDrawer, closest.getWeaponType(), closest.getWeaponMount(),
                            closest.getWeaponSize(), closest.getAngle(), closest.getArc());
                } else {
                    applyDefaultSlotSpec(slotMockDrawer);
                }
            }
            case BY_DEFAULT -> applyDefaultSlotSpec(slotMockDrawer);
        }

        slotMockDrawer.setPointPosition(finalWorldCursor);
        slotMockDrawer.paintSlotVisuals(spriteRenderer, shapeRenderer, projection, view);
        if (mirrorMode) {
            applySlotSpec(counterpartMockDrawer, slotMockDrawer.getType(), slotMockDrawer.getMount(),
                    slotMockDrawer.getSize(), Utility.flipAngle(slotMockDrawer.getAngle()),
                    slotMockDrawer.getArc());
            counterpartMockDrawer.setPointPosition(worldCounterpart);
            counterpartMockDrawer.paintSlotVisuals(spriteRenderer, shapeRenderer, projection, view);
        }
    }

    private static void applyDefaultSlotSpec(SlotDrawer drawer) {
        applySlotSpec(drawer, SlotCreationPane.getDefaultType(), SlotCreationPane.getDefaultMount(),
                SlotCreationPane.getDefaultSize(), SlotCreationPane.getDefaultAngle(),
                SlotCreationPane.getDefaultArc());
    }

    private static void applySlotSpec(SlotDrawer drawer,
                                      WeaponType type,
                                      shipeditor.representation.weapon.WeaponEnums.WeaponMount mount,
                                      WeaponSize size,
                                      double angle,
                                      double arc) {
        drawer.setType(type);
        drawer.setMount(mount);
        drawer.setSize(size);
        drawer.setAngle(angle);
        drawer.setArc(arc);
    }

    void paintSlotLabels(WeaponSlotPainter painter, SpriteRenderer spriteRenderer, Matrix4f projection) {
        double zoomLevel = StaticController.getZoomLevel();
        Font font = Utility.getOrbitron(12);

        for (WeaponSlotPoint slot : painter.getPointsIndex()) {
            boolean isSelected = slot.isPointSelected();
            boolean isHovered = slot.isCursorInBounds();

            if (isSelected || isHovered || zoomLevel > 22) {
                float alpha = (isSelected || isHovered) ? 1.0f : (float) Math.min(1.0, (zoomLevel - 22.0) / 10.0);
                if (alpha <= 0.05f) {
                    continue;
                }

                String text = slot.getId();
                String builtIn = slot.getBuiltInWeaponName();
                if (builtIn != null && (isSelected || isHovered)) {
                    text = text + " [" + builtIn + "]";
                }

                Color textColor = isSelected ? Color.WHITE
                        : (isHovered ? new Color(255, 235, 130) : slot.getWeaponType().getColor());
                Point2D pos = slot.getPosition();
                Point2D labelPos = new Point2D.Double(pos.getX(), pos.getY() + 0.35);
                TextRenderer.drawTextGL(spriteRenderer, projection, text, font, textColor, labelPos, alpha);
            }
        }
    }

    void paintWeaponPreview(WeaponSlotPainter painter,
                            SpriteRenderer spriteRenderer,
                            ShapeRenderer shapeRenderer,
                            Matrix4f projection,
                            Matrix4f view) {
        EditorInstrument mode = StaticController.getEditorMode();
        if (mode != EditorInstrument.VARIANT_WEAPONS && mode != EditorInstrument.WEAPON_SLOTS) {
            return;
        }

        WeaponCSVEntry pickedWeapon = null;
        if (StaticController.getActiveLayer() instanceof ShipLayer layer) {
            pickedWeapon = layer.getFeaturesOverseer().getWeaponForInstall();
        }
        if (pickedWeapon == null) {
            return;
        }

        Point2D cursor = StaticController.getCorrectedCursor();
        WeaponSlotPoint hoveredSlot = (WeaponSlotPoint) painter.findClosestPoint(cursor);
        if (hoveredSlot == null) {
            return;
        }
        if (mode == EditorInstrument.VARIANT_WEAPONS && !hoveredSlot.isFittable()) {
            return;
        }
        if (mode == EditorInstrument.WEAPON_SLOTS && !hoveredSlot.isBuiltIn()) {
            return;
        }
        if (!WeaponType.isWeaponFitting(hoveredSlot, pickedWeapon)) {
            return;
        }

        if (lastPreviewedEntry != pickedWeapon || weaponPreviewFeature == null) {
            shipeditor.representation.weapon.WeaponSpecFile specFile = pickedWeapon.getSpecFile();
            if (specFile == null) {
                cleanup();
                return;
            }
            cleanup();
            WeaponPainter weaponPainter = pickedWeapon.createPainterFromEntry(null, specFile);
            weaponPreviewFeature = InstalledFeature.of(
                    hoveredSlot.getId(), pickedWeapon.getWeaponID(), weaponPainter, pickedWeapon);
            lastPreviewedEntry = pickedWeapon;
        }

        paintPreviewOnSlot(hoveredSlot, spriteRenderer, shapeRenderer, projection, view);

        if (ControlPredicates.isMirrorModeEnabled()) {
            BaseWorldPoint counterpart = painter.getMirroredCounterpart(hoveredSlot);
            if (counterpart instanceof WeaponSlotPoint mirroredSlot
                    && mirroredSlot != hoveredSlot
                    && WeaponType.isWeaponFitting(mirroredSlot, pickedWeapon)) {
                boolean eligible = (mode == EditorInstrument.VARIANT_WEAPONS && mirroredSlot.isFittable())
                        || (mode == EditorInstrument.WEAPON_SLOTS && mirroredSlot.isBuiltIn());
                if (eligible) {
                    paintPreviewOnSlot(mirroredSlot, spriteRenderer, shapeRenderer, projection, view);
                }
            }
        }
    }

    private void paintPreviewOnSlot(WeaponSlotPoint slot,
                                    SpriteRenderer spriteRenderer,
                                    ShapeRenderer shapeRenderer,
                                    Matrix4f projection,
                                    Matrix4f view) {
        weaponPreviewFeature.refreshPaintCircumstance(slot);
        LayerPainter featurePainter = weaponPreviewFeature.getFeaturePainter();
        if (featurePainter != null) {
            featurePainter.setSpriteOpacity(0.5f);
        }
        weaponPreviewFeature.paint(spriteRenderer, shapeRenderer, projection, view);
    }

    void paintSlotTooltip(WeaponSlotPainter painter, SpriteRenderer spriteRenderer, Matrix4f projection) {
        WeaponSlotPoint hovered = null;
        for (WeaponSlotPoint slot : painter.getPointsIndex()) {
            if (slot.isCursorInBounds()) {
                hovered = slot;
                break;
            }
        }
        if (hovered == null) {
            return;
        }

        try {
            log.trace("Painting hover tooltip for slot {}", hovered.getId());
            List<String> lines = new ArrayList<>();
            List<Color> colors = new ArrayList<>();
            buildSlotTooltip(painter, hovered, lines, colors);

            Point2D screenPos = StaticController.getViewer().getWorldToScreen()
                    .transform(hovered.getPosition(), null);
            float drawX = (float) (screenPos.getX() + 25 + StaticController.getZoomLevel() * 0.25);
            float drawY = (float) screenPos.getY() + SLOT_TOOLTIP_OFFSET_Y;
            Font font = Utility.getOrbitron(11);
            for (int i = 0; i < lines.size(); i++) {
                TextRenderer.drawTextScreenGL(spriteRenderer, projection,
                        lines.get(i), font, colors.get(i), drawX, drawY + i * SLOT_TOOLTIP_LINE_HEIGHT, 1.0f);
            }
        } catch (RuntimeException e) {
            log.error("Failed to paint slot tooltip for slot {}", hovered.getId(), e);
        }
    }

    private static void buildSlotTooltip(WeaponSlotPainter painter,
                                         WeaponSlotPoint slot,
                                         List<String> lines,
                                         List<Color> colors) {
        Color normal = new Color(235, 235, 235);
        WeaponType slotType = slot.getWeaponType();
        WeaponSize slotSize = slot.getWeaponSize();

        lines.add((slot.getId() != null ? slot.getId() : "No ID") + "  ["
                + (slotType != null ? slotType.getDisplayedName() : "?") + " / "
                + (slotSize != null ? slotSize.getDisplayedName() : "?") + "]");
        colors.add(slotType != null ? slotType.getColor() : normal);

        lines.add("Arc: " + Utility.round(slot.getArc(), 1) + "\u00B0  Angle: "
                + Utility.round(slot.getAngle(), 1) + "\u00B0");
        colors.add(normal);

        InstalledFeature fitted = findFittedWeapon(painter, slot);
        if (fitted != null) {
            lines.add("Fitted: " + fitted.getName());
            colors.add(new Color(130, 230, 130));
            lines.add("OP cost: " + fitted.getOPCost());
            colors.add(normal);
        } else {
            String builtIn = slot.getBuiltInWeaponName();
            if (builtIn != null) {
                lines.add("Built-in: " + builtIn);
                colors.add(new Color(195, 195, 195));
                lines.add("OP cost: 0 (built-in)");
                colors.add(normal);
            } else {
                lines.add("Fitted: (empty)");
                colors.add(new Color(160, 160, 160));
            }
        }

        if (StaticController.getEditorMode() == EditorInstrument.VARIANT_WEAPONS
                && StaticController.getActiveLayer() instanceof ShipLayer layer) {
            WeaponCSVEntry picked = layer.getFeaturesOverseer().getWeaponForInstall();
            if (picked != null && slot.isFittable()) {
                Optional<String> reason = WeaponType.getIncompatibilityReason(slot, picked);
                if (reason.isPresent()) {
                    lines.add("Cannot fit: " + reason.get());
                    colors.add(new Color(255, 100, 100));
                }
            }
        }
    }

    private static InstalledFeature findFittedWeapon(WeaponSlotPainter painter, WeaponSlotPoint slot) {
        ShipPainter shipPainter = painter.getParentLayer();
        if (shipPainter == null || slot.getId() == null) {
            return null;
        }
        ShipVariant variant = shipPainter.getActiveVariant();
        if (variant == null || variant.isEmpty()) {
            return null;
        }
        FittedWeaponGroup group = variant.getGroupWithExistingMapping(slot.getId());
        if (group == null || group.getWeapons() == null) {
            return null;
        }
        return group.getWeapons().get(slot.getId());
    }
}
