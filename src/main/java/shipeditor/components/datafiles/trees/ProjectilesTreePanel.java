package shipeditor.components.datafiles.trees;

import shipeditor.utility.text.StringManager;

import lombok.extern.log4j.Log4j2;
import shipeditor.communication.EventBus;
import shipeditor.communication.events.components.ComponentEvents.StandaloneDataDirtyChanged;
import shipeditor.communication.events.viewer.ViewerRepaintQueued;
import shipeditor.components.ComponentEnums.OpenDataTarget;
import shipeditor.components.instrument.weapon.WeaponFirePanelUtilities;
import shipeditor.components.viewer.layers.LayerManager;
import shipeditor.components.viewer.layers.weapon.ProjectileLayer;
import shipeditor.components.viewer.layers.weapon.ProjectileLayerPainter;
import shipeditor.parsing.FileUtilities;
import shipeditor.parsing.loading.FileLoading;
import shipeditor.parsing.saving.SaveCoordinator;
import shipeditor.parsing.saving.SaveProjectileAction;
import shipeditor.persistence.GameDataPackage;
import shipeditor.persistence.SettingsManager;
import shipeditor.representation.GameDataRepository;
import shipeditor.representation.weapon.ProjectileSpecFile;
import shipeditor.undo.UndoOverseer;
import shipeditor.undo.edits.features.PropertyValueEdit;
import shipeditor.utility.UtilityEnums.EditCategory;
import shipeditor.utility.components.ComponentUtilities;
import shipeditor.utility.graphics.SmartColorPaste;
import shipeditor.utility.graphics.Sprite;
import shipeditor.utility.overseers.StaticController;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.event.TreeSelectionEvent;
import javax.swing.event.TreeSelectionListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.MutableTreeNode;
import javax.swing.tree.TreePath;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.io.File;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import com.fasterxml.jackson.databind.JsonNode;
import shipeditor.communication.events.files.FileEvents.WeaponTreeReloadQueued;

@Log4j2
public class ProjectilesTreePanel extends DataTreePanel {

    private ProjectileSpecFile currentDisplayedSpec;
    private JButton saveProjectileButton;

    public ProjectilesTreePanel() {
        super("Projectile file packages");
    }

    @Override
    protected boolean isDataLoaded() {
        return SettingsManager.getGameData().isWeaponsDataLoaded();
    }


    @Override
    protected void initTreePanelListeners(JPanel passedTreePanel) {
        EventBus.subscribe(this, event -> {
            if (event instanceof WeaponTreeReloadQueued) {
                this.queueReload();
            } else if (event instanceof StandaloneDataDirtyChanged) {
                updateSaveButtonState();
            }
        });

        JTree tree = getTree();
        tree.addMouseListener(createContextMenuListener());
        getTree().addMouseListener(new DoubleClickLayerLoader());
        tree.addTreeSelectionListener(new ProjectileSelectionListener());
    }

    private Map<String, List<shipeditor.persistence.database.IndexedFile>> fetchProjectilesByMod() {
        java.util.List<shipeditor.persistence.database.IndexedFile> projFiles = shipeditor.persistence.database.DatabaseQueryService.getFilesByType(shipeditor.utility.text.StringConstants.PROJECTILE_TYPE);
        Map<String, List<shipeditor.persistence.database.IndexedFile>> byMod = new java.util.LinkedHashMap<>();
        if (projFiles != null) {
            for (shipeditor.persistence.database.IndexedFile file : projFiles) {
                byMod.computeIfAbsent(file.getModId(), k -> new java.util.ArrayList<>()).add(file);
            }
        }
        return byMod;
    }

    @Override
    protected java.util.List<DefaultMutableTreeNode> buildTreeNodesBackground() {
        Map<String, List<shipeditor.persistence.database.IndexedFile>> byMod = fetchProjectilesByMod();
        if (byMod == null || byMod.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        java.util.List<DefaultMutableTreeNode> packageRoots = new java.util.ArrayList<>();
        for (Map.Entry<String, List<shipeditor.persistence.database.IndexedFile>> folder : byMod.entrySet()) {
            String modId = folder.getKey();
            if (SettingsManager.isModActive(modId)) {
                packageRoots.add(createPackageNode(folder));
            }
        }
        return packageRoots;
    }

    @Override
    protected void onTreePopulated() {
        resetInfoPanel();
    }

    private static DefaultMutableTreeNode createPackageNode(Map.Entry<String, List<shipeditor.persistence.database.IndexedFile>> folder) {
        String modId = folder.getKey();

        DefaultMutableTreeNode result = DataTreeSupport.createPackageRootNode(modId,
                SettingsManager.isCoreFolder(modId));

        for (shipeditor.persistence.database.IndexedFile entry : folder.getValue()) {
            MutableTreeNode node = new DefaultMutableTreeNode(entry);
            result.add(node);
        }

        return result;
    }

    @Override
    protected Class<?> getEntryClass() {
        return shipeditor.persistence.database.IndexedFile.class;
    }

    @Override
    protected String getTooltipForEntry(Object entry) {
        if (entry instanceof shipeditor.persistence.database.IndexedFile proj) {
            return "<html><b>" + proj.getEntityId() + "</b><br>(Double-click to load sprite)</html>";
        } else if (entry instanceof GameDataPackage dataPackage) {
            return DataTreePanel.getTooltipForPackage(dataPackage);
        }
        return null;
    }

    @Override
    JPopupMenu getContextMenu() {
        JPopupMenu menu = super.getContextMenu();
        DefaultMutableTreeNode cachedSelectForMenu = getCachedSelectForMenu();
        if (cachedSelectForMenu != null && cachedSelectForMenu.getUserObject() instanceof shipeditor.persistence.database.IndexedFile) {
            menu.addSeparator();
            JMenuItem loadAsLayer = new JMenuItem(StringManager.getString("LOAD_AS_PROJECTILE_LAYER"));
            loadAsLayer.addActionListener(new LoadLayerFromTree());
            menu.add(loadAsLayer);
        }
        return menu;
    }

    @Override
    protected void openEntryPath(OpenDataTarget target) {
        DefaultMutableTreeNode cachedSelectForMenu = getCachedSelectForMenu();
        if (cachedSelectForMenu == null || !(cachedSelectForMenu.getUserObject() instanceof shipeditor.persistence.database.IndexedFile checked))
            return;
        Path toOpen = checked.getFilePath();
        if (target == OpenDataTarget.CONTAINER && toOpen != null) {
            toOpen = toOpen.getParent();
        }
        if (toOpen != null) {
            FileUtilities.openPathInDesktop(toOpen);
        }
    }

    // Right panel population

    private class ProjectileSelectionListener implements TreeSelectionListener {
        @Override
        public void valueChanged(TreeSelectionEvent e) {
            TreePath path = e.getNewLeadSelectionPath();
            if (path == null) {
                resetInfoPanel();
                return;
            }
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) path.getLastPathComponent();
            if (node.getUserObject() instanceof shipeditor.persistence.database.IndexedFile spec) {
                ProjectileSpecFile parsed = GameDataRepository.getProjectileByID(spec.getEntityId());
                if (parsed != null) {
                    updateEntryPanel(parsed);
                } else {
                    resetInfoPanel();
                }
            } else {
                resetInfoPanel();
            }
        }
    }

    @Override
    protected void resetInfoPanel() {
        currentDisplayedSpec = null;
        saveProjectileButton = null;
        super.resetInfoPanel();
    }

    private void updateSaveButtonState() {
        if (saveProjectileButton == null || currentDisplayedSpec == null) {
            return;
        }
        LayerManager manager = StaticController.getLayerManager();
        boolean dirty = manager != null && manager.isStandaloneProjectileDirty(currentDisplayedSpec);
        saveProjectileButton.setText(dirty ? "Save Projectile *" : "Save Projectile");
        saveProjectileButton.setEnabled(dirty);
    }

    private void updateEntryPanel(ProjectileSpecFile spec) {
        currentDisplayedSpec = spec;
        JPanel infoPanel = getLeftInfoPanel();
        infoPanel.removeAll();
        infoPanel.setLayout(new javax.swing.BoxLayout(infoPanel, javax.swing.BoxLayout.Y_AXIS));

        JPanel saveBar = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 2));
        saveProjectileButton = new JButton("Save Projectile");
        saveProjectileButton.addActionListener(e -> {
            if (!SaveCoordinator.commitFocusedEditor()) {
                return;
            }
            SaveProjectileAction.saveProjectileSpec(spec, null);
            updateSaveButtonState();
        });
        saveBar.add(saveProjectileButton);
        saveBar.setAlignmentX(LEFT_ALIGNMENT);
        infoPanel.add(saveBar);
        updateSaveButtonState();

        ComponentUtilities.InfoPanelBuilder builder = new ComponentUtilities.InfoPanelBuilder("Projectile Info");

        // Sprite preview
        Sprite sprite = loadProjectileSprite(spec);
        builder.addSpritePreview(sprite);

        // File path
        Path specFilePath = spec.getProjectileSpecFilePath();
        if (specFilePath != null) {
            builder.addWrappingPathLabel("Proj file: ", specFilePath);
        }

        JPanel specFilePanel = builder.getPanel();
        int row = builder.getRow();

        // Core identity fields
        row = addStringEditor(spec, specFilePanel, "ID", spec::getId, spec::setId, row);
        row = addStringEditor(spec, specFilePanel, "Spec class", spec::getSpecClass, spec::setSpecClass, row);
        row = addStringEditor(spec, specFilePanel, "Missile type", spec::getMissileType, spec::setMissileType, row);
        row = addStringEditor(spec, specFilePanel, "Spawn type", spec::getSpawnType, spec::setSpawnType, row);

        // Sprite paths
        row = addStringEditor(spec, specFilePanel, "Sprite", spec::getSprite, spec::setSprite, row);
        row = addStringEditor(spec, specFilePanel, "Bullet sprite", spec::getBulletSprite, spec::setBulletSprite, row);

        // Geometry (read-only derived size/center)
        if (spec.getSize() != null) {
            row = addReadOnlyField(specFilePanel, "Size (int[])", Arrays.toString(spec.getSize()), row);
        }
        if (spec.getCenter() != null) {
            Point2D.Double center = spec.getCenter();
            row = addReadOnlyField(specFilePanel, "Center", String.format("[%.1f, %.1f]", center.x, center.y), row);
        }
        row = addDoubleEditor(spec, specFilePanel, "Length", spec::getLength, spec::setLength, row);
        row = addDoubleEditor(spec, specFilePanel, "Width", spec::getWidth, spec::setWidth, row);

        // Collision
        row = addDoubleEditor(spec, specFilePanel, "Collision radius", spec::getCollisionRadius, spec::setCollisionRadius, row);
        row = addStringEditor(spec, specFilePanel, "Collision class", spec::getCollisionClass, spec::setCollisionClass, row);
        row = addStringEditor(spec, specFilePanel, "Collision (fighter)", spec::getCollisionClassByFighter,
                spec::setCollisionClassByFighter, row);

        // Colors (Editable via text or smart-paste for simplicity in tree panel)
        row = addColorEditor(spec, specFilePanel, "Fringe color", spec::getFringeColor, spec::setFringeColor, row);
        row = addColorEditor(spec, specFilePanel, "Core color", spec::getCoreColor, spec::setCoreColor, row);
        row = addColorEditor(spec, specFilePanel, "Explosion color", spec::getExplosionColor, spec::setExplosionColor, row);
        row = addColorEditor(spec, specFilePanel, "Glow color", spec::getGlowColor, spec::setGlowColor, row);

        // Visual params
        row = addDoubleEditor(spec, specFilePanel, "Explosion radius", spec::getExplosionRadius, spec::setExplosionRadius, row);
        row = addDoubleEditor(spec, specFilePanel, "Glow radius", spec::getGlowRadius, spec::setGlowRadius, row);
        row = addDoubleEditor(spec, specFilePanel, "Hit glow radius", spec::getHitGlowRadius, spec::setHitGlowRadius, row);
        row = addDoubleEditor(spec, specFilePanel, "Fade time", spec::getFadeTime, spec::setFadeTime, row);
        row = addDoubleEditor(spec, specFilePanel, "Flameout time", spec::getFlameoutTime, spec::setFlameoutTime, row);
        row = addDoubleEditor(spec, specFilePanel, "No engine glow time", spec::getNoEngineGlowTime,
                spec::setNoEngineGlowTime, row);
        row = addDoubleEditor(spec, specFilePanel, "Arming time", spec::getArmingTime, spec::setArmingTime, row);

        // Texture
        row = addDoubleEditor(spec, specFilePanel, "Texture scroll speed", spec::getTextureScrollSpeed,
                spec::setTextureScrollSpeed, row);
        row = addDoubleEditor(spec, specFilePanel, "Pixels per texel", spec::getPixelsPerTexel, spec::setPixelsPerTexel, row);
        row = addStringListEditor(spec, specFilePanel, "Texture type", spec::getTextureType, spec::setTextureType, row);

        // Effects / scripts
        row = addStringEditor(spec, specFilePanel, "On-fire effect", spec::getOnFireEffect, spec::setOnFireEffect, row);
        row = addStringEditor(spec, specFilePanel, "On-hit effect", spec::getOnHitEffect, spec::setOnHitEffect, row);

        // Passthrough flags
        row = addBooleanEditor(spec, specFilePanel, "Pass-through missiles", spec::getPassThroughMissiles,
                spec::setPassThroughMissiles, row);
        row = addBooleanEditor(spec, specFilePanel, "Pass-through fighters", spec::getPassThroughFighters,
                spec::setPassThroughFighters, row);
        row = addBooleanEditor(spec, specFilePanel, "Pass-through fighters (destroyed)",
                spec::getPassThroughFightersOnlyWhenDestroyed,
                spec::setPassThroughFightersOnlyWhenDestroyed, row);

        // Complex nested specs (just show as read-only text area for now)
        row = addJsonSummary(specFilePanel, "Engine spec", spec.getEngineSpec(), row);
        row = addJsonSummary(specFilePanel, "Engine slots", spec.getEngineSlots(), row);
        row = addJsonSummary(specFilePanel, "Behavior spec", spec.getBehaviorSpec(), row);
        row = addJsonSummary(specFilePanel, "Explosion spec", spec.getExplosionSpec(), row);

        // Add glue at the bottom
        GridBagConstraints glueConstraints = new GridBagConstraints();
        glueConstraints.gridx = 0;
        glueConstraints.gridy = row;
        glueConstraints.weighty = 1.0;
        specFilePanel.add(javax.swing.Box.createVerticalGlue(), glueConstraints);

        infoPanel.add(builder.getPanel());
        infoPanel.add(javax.swing.Box.createVerticalStrut(20));

        infoPanel.revalidate();
        infoPanel.repaint();
    }

    private <T> void commitUndoableChange(ProjectileSpecFile spec,
                                          String propertyName,
                                          T oldValue,
                                          T newValue,
                                          Consumer<T> setter) {
        if (Objects.equals(oldValue, newValue)) {
            return;
        }
        setter.accept(newValue);
        PropertyValueEdit<T> edit = new PropertyValueEdit<>(
                "Projectile " + propertyName,
                EditCategory.PROJECTILE,
                spec,
                null,
                oldValue,
                newValue,
                setter,
                () -> SwingUtilities.invokeLater(() -> {
                    if (currentDisplayedSpec == spec) {
                        updateEntryPanel(spec);
                    } else {
                        updateSaveButtonState();
                    }
                    EventBus.publish(new ViewerRepaintQueued());
                })
        );
        UndoOverseer.post(edit);
        EventBus.publish(new ViewerRepaintQueued());
    }

    private Sprite loadProjectileSprite(ProjectileSpecFile spec) {
        String spritePath = spec.getSprite();
        if (spritePath == null || spritePath.isBlank()) {
            spritePath = spec.getBulletSprite();
        }
        if (spritePath == null || spritePath.isBlank()) {
            return null;
        }
        Path containingPackage = spec.getContainingPackage();
        File file = FileLoading.fetchDataFile(Path.of(spritePath), containingPackage);
        if (file != null && file.isFile()) {
            return FileLoading.loadSprite(file);
        }
        return null;
    }

    private static int addReadOnlyField(JPanel container, String key, String value, int row) {
        javax.swing.JTextField field = new javax.swing.JTextField(value != null ? value : "", 15);
        field.setEditable(false);
        ComponentUtilities.addLabelAndComponent(container, new JLabel(key + ":"), field, row++);
        return row;
    }

    private int addStringEditor(ProjectileSpecFile spec, JPanel container, String key,
                                Supplier<String> getter, Consumer<String> setter, int row) {
        String initial = getter.get();
        javax.swing.JTextField field = new javax.swing.JTextField(initial != null ? initial : "", 15);
        Runnable commit = () -> {
            String oldVal = getter.get();
            String newVal = field.getText().isEmpty() ? null : field.getText();
            commitUndoableChange(spec, key, oldVal, newVal, setter);
        };
        field.addActionListener(e -> commit.run());
        WeaponFirePanelUtilities.commitOnFocusLoss(field);
        ComponentUtilities.addLabelAndComponent(container, new JLabel(key + ":"), field, row++);
        return row;
    }

    private int addStringListEditor(ProjectileSpecFile spec, JPanel container, String key,
                                    Supplier<List<String>> getter, Consumer<List<String>> setter, int row) {
        List<String> value = getter.get();
        String text = value == null ? "" : String.join(", ", value);
        javax.swing.JTextField field = new javax.swing.JTextField(text, 15);
        field.addActionListener(e -> {
            List<String> oldVal = getter.get();
            List<String> newVal;
            if (field.getText().isEmpty()) {
                newVal = null;
            } else {
                List<String> list = Arrays.stream(field.getText().split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toList();
                newVal = list.isEmpty() ? null : new java.util.ArrayList<>(list);
            }
            commitUndoableChange(spec, key, oldVal, newVal, setter);
        });
        WeaponFirePanelUtilities.commitOnFocusLoss(field);
        ComponentUtilities.addLabelAndComponent(container, new JLabel(key + ":"), field, row++);
        return row;
    }

    private int addDoubleEditor(ProjectileSpecFile spec, JPanel container, String key,
                                Supplier<Double> getter, Consumer<Double> setter, int row) {
        Double value = getter.get();
        String formatted = value != null
                ? ((Double.compare(value, Math.floor(value)) == 0) ? String.valueOf(value.intValue()) : String.valueOf(value))
                : "";
        javax.swing.JTextField field = new javax.swing.JTextField(formatted, 15);
        WeaponFirePanelUtilities.installValidationReset(field);
        field.addActionListener(e -> {
            try {
                String raw = field.getText().trim();
                Double newVal = raw.isEmpty() ? null : Double.parseDouble(raw);
                WeaponFirePanelUtilities.clearFieldValidation(field);
                commitUndoableChange(spec, key, getter.get(), newVal, setter);
            } catch (NumberFormatException ex) {
                WeaponFirePanelUtilities.setFieldValidationError(field, "Enter a valid number");
            }
        });
        WeaponFirePanelUtilities.commitOnFocusLoss(field);
        ComponentUtilities.addLabelAndComponent(container, new JLabel(key + ":"), field, row++);
        return row;
    }

    private int addBooleanEditor(ProjectileSpecFile spec, JPanel container, String key,
                                 Supplier<Boolean> getter, Consumer<Boolean> setter, int row) {
        Boolean value = getter.get();
        javax.swing.JCheckBox check = new javax.swing.JCheckBox();
        check.setSelected(Boolean.TRUE.equals(value));
        check.addActionListener(e -> commitUndoableChange(spec, key, getter.get(), check.isSelected(), setter));
        ComponentUtilities.addLabelAndComponent(container, new JLabel(key + ":"), check, row++);
        return row;
    }

    private int addColorEditor(ProjectileSpecFile spec, JPanel container, String key,
                               Supplier<Color> getter, Consumer<Color> setter, int row) {
        Color color = getter.get();
        String text = color == null ? ""
                : String.format("%d, %d, %d, %d", color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha());
        javax.swing.JTextField field = new javax.swing.JTextField(text, 15);
        WeaponFirePanelUtilities.installValidationReset(field);
        SmartColorPaste.install(field, pastedColor -> {
            String starsectorFormat = pastedColor.getRed() + ", " + pastedColor.getGreen() + ", "
                    + pastedColor.getBlue() + ", " + pastedColor.getAlpha();
            field.setText(starsectorFormat);
            WeaponFirePanelUtilities.clearFieldValidation(field);
            commitUndoableChange(spec, key, getter.get(), pastedColor, setter);
        });
        field.addActionListener(e -> {
            try {
                String raw = field.getText().trim();
                Color newColor;
                if (raw.isEmpty()) {
                    newColor = null;
                } else {
                    String[] parts = raw.split(",");
                    if (parts.length < 3 || parts.length > 4) {
                        WeaponFirePanelUtilities.setFieldValidationError(field, "Enter R, G, B or R, G, B, A");
                        return;
                    }
                    int r = parseColorComponent(parts[0]);
                    int g = parseColorComponent(parts[1]);
                    int b = parseColorComponent(parts[2]);
                    int a = parts.length == 4 ? parseColorComponent(parts[3]) : 255;
                    newColor = new Color(r, g, b, a);
                }
                WeaponFirePanelUtilities.clearFieldValidation(field);
                commitUndoableChange(spec, key, getter.get(), newColor, setter);
            } catch (IllegalArgumentException ex) {
                WeaponFirePanelUtilities.setFieldValidationError(field, "Color components must be integers 0-255");
            }
        });
        WeaponFirePanelUtilities.commitOnFocusLoss(field);
        ComponentUtilities.addLabelAndComponent(container, new JLabel(key + ":"), field, row++);
        return row;
    }

    private static int parseColorComponent(String raw) {
        int val = Integer.parseInt(raw.trim());
        if (val < 0 || val > 255) {
            throw new IllegalArgumentException("Color component out of range: " + val);
        }
        return val;
    }

    private static int addJsonSummary(JPanel container, String key, JsonNode node, int row) {
        if (node == null || node.isMissingNode() || node.isNull())
            return row;

        StringBuilder sb = new StringBuilder();
        if (node.isObject()) {
            var fields = node.fields();
            while (fields.hasNext()) {
                var field = fields.next();
                JsonNode val = field.getValue();
                sb.append(field.getKey()).append(": ").append(val.isValueNode() ? val.asText() : val.toString())
                        .append("\n");
            }
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                JsonNode element = node.get(i);
                if (element.isObject() && element.has("id")) {
                    sb.append("[").append(i).append("] id: ").append(element.get("id").asText()).append("\n");
                } else {
                    sb.append("[").append(i).append("] ").append(element.toString()).append("\n");
                }
            }
        }

        javax.swing.JTextArea area = new javax.swing.JTextArea(sb.toString().trim());
        area.setEditable(false);
        area.setOpaque(false);
        area.setFont(new javax.swing.JTextField().getFont());
        ComponentUtilities.addLabelAndComponent(container, new JLabel(key + ":"), area, row++);
        return row;
    }

    // Layer loading

    private class LoadLayerFromTree extends AbstractAction {
        @Override
        public boolean isEnabled() {
            DefaultMutableTreeNode cachedSelectForMenu = getCachedSelectForMenu();
            return super.isEnabled() && cachedSelectForMenu != null && cachedSelectForMenu.getUserObject() instanceof shipeditor.persistence.database.IndexedFile;
        }

        @Override
        public void actionPerformed(ActionEvent e) {
            DefaultMutableTreeNode cachedSelectForMenu = getCachedSelectForMenu();
            if (cachedSelectForMenu != null && cachedSelectForMenu.getUserObject() instanceof shipeditor.persistence.database.IndexedFile checked) {
                ProjectileSpecFile parsed = GameDataRepository.getProjectileByID(checked.getEntityId());
                if (parsed != null) {
                    loadProjectileAsLayer(parsed);
                }
            }
        }
    }

    private class DoubleClickLayerLoader extends MouseAdapter {
        @Override
        public void mousePressed(MouseEvent e) {
            DefaultMutableTreeNode node = DataTreeSupport.getDoubleClickedNode(getTree(), e);
            if (node != null && node.getUserObject() instanceof shipeditor.persistence.database.IndexedFile checked) {
                ProjectileSpecFile parsed = GameDataRepository.getProjectileByID(checked.getEntityId());
                if (parsed != null) {
                    loadProjectileAsLayer(parsed);
                }
            }
        }
    }

    private void loadProjectileAsLayer(ProjectileSpecFile specFile) {
        ProjectileLayer layer = new ProjectileLayer();
        layer.setSpecFile(specFile);

        String spritePathStr = specFile.getSprite();
        if (spritePathStr != null && !spritePathStr.trim().isEmpty()) {
            Path spritePath = Path.of(spritePathStr);
            Path containingPackage = specFile.getContainingPackage();
            java.io.File file = FileLoading.fetchDataFile(spritePath, containingPackage);

            if (file != null && file.isFile()) {
                shipeditor.utility.graphics.Sprite sprite = FileLoading.loadSprite(file);
                ProjectileLayerPainter painter = new ProjectileLayerPainter(layer, sprite, specFile);
                layer.setPainter(painter);
            } else {
                log.error("Invalid sprite file resolved for projectile {}: {}", specFile.getId(), file);
            }

            shipeditor.communication.events.viewer.layers.LayerEvents.ProjectileLayerCreated event = new shipeditor.communication.events.viewer.layers.LayerEvents.ProjectileLayerCreated(
                    layer);
            shipeditor.utility.overseers.StaticController.getViewer().getLayerManager().getLayers().add(layer);
            shipeditor.communication.EventBus.publish(event);
        }
    }

    @Override
    protected JTree createCustomTree() {
        JTree custom = super.createCustomTree();
        custom.setCellRenderer(new ProjectilesTreeCellRenderer());
        return custom;
    }

    private static class ProjectilesTreeCellRenderer extends TreeEntryRenderer {
        @Override
        protected void customizeEntry(Object object, boolean leaf) {
            if (object instanceof shipeditor.persistence.database.IndexedFile checked && leaf) {
                setText(checked.getEntityId());
            }
        }
    }

}
