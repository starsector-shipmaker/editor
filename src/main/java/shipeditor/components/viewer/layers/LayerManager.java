package shipeditor.components.viewer.layers;

import shipeditor.utility.text.StringManager;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;
import shipeditor.communication.EventBus;
import shipeditor.communication.events.files.FileEvents.HullFileOpened;
import shipeditor.communication.events.files.FileEvents.SkinFileOpened;
import shipeditor.communication.events.viewer.layers.LayerEvents.ViewerLayerRemovalConfirmed;
import shipeditor.communication.events.viewer.layers.LayerEvents.LayerWasSelected;
import shipeditor.communication.events.viewer.layers.LayerEvents.LayerSpriteLoadQueued;
import shipeditor.communication.events.viewer.layers.LayerEvents.ActiveLayerUpdated;
import shipeditor.communication.events.viewer.layers.LayerEvents.LayerRemovalQueued;
import shipeditor.communication.events.viewer.layers.LayerEvents.LayerShipDataInitialized;
import shipeditor.communication.events.viewer.layers.LayerEvents.ShipLayerCreated;
import shipeditor.communication.events.viewer.layers.LayerEvents.WeaponLayerCreated;
import shipeditor.components.datafiles.entities.ShipCSVEntry;
import shipeditor.components.datafiles.entities.CSVEntry;
import shipeditor.components.viewer.layers.ship.ShipLayer;
import shipeditor.components.viewer.layers.ship.ShipPainter;
import shipeditor.components.viewer.layers.ship.data.ActiveShipSpec;
import shipeditor.components.viewer.layers.ship.data.ShipHull;
import shipeditor.components.viewer.layers.ship.data.ShipSkin;
import shipeditor.components.viewer.layers.ship.data.ShipVariant;
import shipeditor.components.viewer.layers.weapon.WeaponLayer;
import shipeditor.representation.GameDataRepository;
import shipeditor.representation.DocumentChangeManager;
import shipeditor.representation.DocumentChangeManager.DocumentType;
import shipeditor.representation.ship.EngineStyle;
import shipeditor.representation.ship.HullSpecFile;
import shipeditor.representation.ship.HullStyle;
import shipeditor.representation.ship.SkinSpecFile;
import shipeditor.representation.weapon.ProjectileSpecFile;
import shipeditor.utility.graphics.Sprite;
import shipeditor.utility.overseers.StaticController;

import javax.swing.JOptionPane;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import shipeditor.communication.events.components.ComponentEvents.LayerTabUpdated;
import shipeditor.communication.events.components.ComponentEvents.StandaloneDataDirtyChanged;
import shipeditor.communication.events.files.FileEvents.SpriteOpened;
import shipeditor.communication.events.files.FileEvents.HullmodDataSet;
import shipeditor.communication.events.files.FileEvents.WingDataSet;
import shipeditor.communication.events.viewer.layers.LayerEvents.ShipLayerCreationQueued;
import shipeditor.communication.events.viewer.layers.LayerEvents.WeaponLayerCreationQueued;
import shipeditor.communication.events.viewer.layers.LayerEvents.LastLayerSelectQueued;
import shipeditor.communication.events.viewer.layers.LayerEvents.LayerOpacityChangeQueued;
import shipeditor.communication.events.viewer.layers.LayerEvents.ActiveLayerRemovalQueued;

@Getter
@SuppressWarnings("OverlyCoupledClass")
@Log4j2
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2", "MS_EXPOSE_REP"})
public class LayerManager {

    @Setter
    private List<ViewerLayer> layers = new ArrayList<>();

    private ViewerLayer activeLayer;

    private final DocumentChangeManager documentChanges = new DocumentChangeManager();
    private final Map<Path, Path> csvDocuments = new HashMap<>();
    private final Set<ProjectileSpecFile> trackedProjectiles = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Object> trackedStyles = Collections.newSetFromMap(new IdentityHashMap<>());

    public void recordIndexOutcome(Object document, DocumentType type, Path path,
                                   shipeditor.parsing.loading.IndexScannerTask.IndexOutcome outcome) {
        if (document instanceof ViewerLayer layer) {
            documentChanges.recordIndexOutcome(layer, type, layer, path, outcome);
            return;
        }
        for (ViewerLayer layer : layers) {
            if (layer instanceof ShipLayer shipLayer
                    && ((document instanceof ShipSkin skin && shipLayer.getSkins().contains(skin))
                    || (document instanceof ShipVariant variant && (shipLayer.getActiveVariant() == variant
                    || shipLayer.getLoadedVariants().containsValue(variant))))) {
                documentChanges.recordIndexOutcome(layer, type, document, path, outcome);
            }
        }
    }

    public void retryFailedIndexes() {
        for (var failed : documentChanges.getFailedIndexes()) {
            String type = switch (failed.type()) {
                case HULL -> shipeditor.utility.text.StringConstants.SHIP_TYPE;
                case SKIN -> shipeditor.utility.text.StringConstants.SKIN_TYPE;
                case VARIANT -> shipeditor.utility.text.StringConstants.VARIANT_TYPE;
                case WEAPON -> shipeditor.utility.text.StringConstants.WEAPON_TYPE;
                case PROJECTILE -> shipeditor.utility.text.StringConstants.PROJECTILE_TYPE;
                case CSV, STYLE -> null;
            };
            if (type == null) continue;
            var outcome = shipeditor.parsing.loading.IndexScannerTask.indexSavedFile(failed.path(), type);
            documentChanges.recordIndexOutcome(failed.owner(), failed.type(), failed.document(), failed.path(), outcome);
        }
    }

    public void markStandaloneProjectileUnsaved(ProjectileSpecFile spec) {
        if (spec == null) return;
        trackedProjectiles.add(spec);
        documentChanges.markDirty(spec, DocumentType.PROJECTILE, spec);
        for (ViewerLayer layer : layers) {
            if (layer instanceof shipeditor.components.viewer.layers.weapon.ProjectileLayer projLayer
                    && projLayer.getSpecFile() == spec) {
                markUnsaved(projLayer, "projectile");
            }
        }
        EventBus.publish(new StandaloneDataDirtyChanged());
    }

    public void markStandaloneProjectileSaved(ProjectileSpecFile spec) {
        if (spec == null) return;
        documentChanges.markSaved(spec, DocumentType.PROJECTILE, spec);
        for (ViewerLayer layer : layers) {
            if (layer instanceof shipeditor.components.viewer.layers.weapon.ProjectileLayer projLayer
                    && projLayer.getSpecFile() == spec) {
                markSaved(projLayer, "projectile");
            }
        }
        EventBus.publish(new StandaloneDataDirtyChanged());
    }

    public boolean isStandaloneProjectileDirty(ProjectileSpecFile spec) {
        return spec != null && documentChanges.isDirty(spec, DocumentType.PROJECTILE, spec);
    }

    public List<ProjectileSpecFile> getDirtyStandaloneProjectiles() {
        List<ProjectileSpecFile> result = new ArrayList<>();
        for (ProjectileSpecFile spec : trackedProjectiles) {
            if (isStandaloneProjectileDirty(spec)) {
                result.add(spec);
            }
        }
        return result;
    }

    public void markStyleUnsaved(Object style) {
        if (!(style instanceof HullStyle || style instanceof EngineStyle)) return;
        trackedStyles.add(style);
        documentChanges.markDirty(style, DocumentType.STYLE, style);
        EventBus.publish(new StandaloneDataDirtyChanged());
    }

    public void markStyleSaved(Object style) {
        if (style == null) return;
        documentChanges.markSaved(style, DocumentType.STYLE, style);
        EventBus.publish(new StandaloneDataDirtyChanged());
    }

    public boolean isStyleDirty(Object style) {
        return style != null && documentChanges.isDirty(style, DocumentType.STYLE, style);
    }

    public List<Object> getDirtyStyles() {
        List<Object> result = new ArrayList<>();
        for (Object style : trackedStyles) {
            if (isStyleDirty(style)) {
                result.add(style);
            }
        }
        return result;
    }

    public void markCsvUnsaved(CSVEntry entry) {
        if (entry == null || entry.getTableFilePath() == null) return;
        Path path = entry.getTableFilePath().toAbsolutePath().normalize();
        Path owner = csvDocuments.computeIfAbsent(path, ignored -> path);
        documentChanges.markDirty(owner, DocumentType.CSV, entry);
    }

    public void markCsvSaved(CSVEntry entry) {
        if (entry == null || entry.getTableFilePath() == null) return;
        Path owner = csvDocuments.get(entry.getTableFilePath().toAbsolutePath().normalize());
        if (owner != null) documentChanges.markSaved(owner, DocumentType.CSV, entry);
    }

    public List<CSVEntry> getDirtyCsvEntries() {
        List<CSVEntry> result = new ArrayList<>();
        for (Path owner : csvDocuments.values()) {
            result.addAll(documentChanges.getDirtyDocuments(owner, DocumentType.CSV, CSVEntry.class));
        }
        return result;
    }

    public List<String> getUnsavedLayerNames() {
        return getUnsavedLayerNames(layer -> true);
    }

    public List<String> getUnsavedLayerNames(Predicate<ViewerLayer> include) {
        List<String> names = new ArrayList<>();
        for (ViewerLayer layer : documentChanges.getDirtyOwners(ViewerLayer.class)) {
            if (!include.test(layer)) continue;
            String layerName = "";
            if (layer instanceof ShipLayer shipLayer) {
                ShipHull shipHull = shipLayer.getHull();
                if (shipHull != null && shipHull.getHullName() != null && !shipHull.getHullName().isEmpty()) {
                    layerName = shipHull.getHullName();
                } else if (shipLayer.getHullFileName() != null && !shipLayer.getHullFileName().isEmpty()) {
                    layerName = shipLayer.getHullFileName();
                }
                
                ShipPainter painter = shipLayer.getPainter();
                if (painter != null) {
                    ShipSkin activeSkin = painter.getActiveSkin();
                    if (activeSkin != null && !activeSkin.isBase() && activeSkin.getHullName() != null) {
                        layerName = activeSkin.getHullName();
                    }
                }
            }
            if (layerName.isEmpty()) {
                LayerPainter painter = layer.getPainter();
                if (painter != null && painter.getSprite() != null && painter.getSprite().getFilename() != null && !painter.getSprite().getFilename().isEmpty()) {
                    layerName = painter.getSprite().getFilename();
                }
            }
            if (layerName.isEmpty()) {
                int index = this.layers.indexOf(layer) + 1;
                layerName = "Layer " + index;
            }
            names.add(layerName);
        }
        return names;
    }

    public void markUnsaved(ViewerLayer layer, String changeType) {
        if ("variant".equals(changeType) && layer instanceof ShipLayer shipLayer) {
            ShipVariant variant = shipLayer.getActiveVariant();
            if (variant != null && !variant.isEmpty()) {
                markVariantUnsaved(shipLayer, variant);
                return;
            }
        }
        if ("skin".equals(changeType) && layer instanceof ShipLayer shipLayer) {
            ShipSkin skin = shipLayer.getActiveSkin();
            if (skin != null && !skin.isBase()) {
                markSkinUnsaved(shipLayer, skin);
                return;
            }
        }
        DocumentType type = documentType(changeType);
        if (type != null) documentChanges.markDirty(layer, type, layer);
        markCategoryUnsaved(layer, changeType);
    }

    private static DocumentType documentType(String category) {
        if (category == null) return null;
        return switch (category) {
            case "hull" -> DocumentType.HULL;
            case "skin" -> DocumentType.SKIN;
            case "variant" -> DocumentType.VARIANT;
            case "weapon" -> DocumentType.WEAPON;
            case "projectile" -> DocumentType.PROJECTILE;
            default -> null;
        };
    }

    private void markCategoryUnsaved(ViewerLayer layer, String changeType) {
        EventBus.publish(new LayerTabUpdated(layer));
    }

    public void markSaved(ViewerLayer layer, String changeType) {
        DocumentType type = documentType(changeType);
        if (type != null && documentChanges.isTypeDirty(layer, type)) {
            documentChanges.clearType(layer, type);
            EventBus.publish(new LayerTabUpdated(layer));
        }
    }

    public void markSkinUnsaved(ShipLayer layer, ShipSkin skin) {
        if (layer == null || skin == null || skin.isBase()) return;
        documentChanges.markDirty(layer, DocumentType.SKIN, skin);
        markCategoryUnsaved(layer, "skin");
    }

    public void markVariantUnsaved(ShipLayer layer, ShipVariant variant) {
        if (layer == null || variant == null || variant.isEmpty()) return;
        documentChanges.markDirty(layer, DocumentType.VARIANT, variant);
        markCategoryUnsaved(layer, "variant");
    }

    public boolean isVariantDirty(ShipLayer layer, ShipVariant variant) {
        return documentChanges.isDirty(layer, DocumentType.VARIANT, variant);
    }

    public List<ShipVariant> getDirtyVariants(ShipLayer layer) {
        return documentChanges.getDirtyDocuments(layer, DocumentType.VARIANT, ShipVariant.class);
    }

    public void markVariantSaved(ShipLayer layer, ShipVariant variant) {
        if (!documentChanges.isDirty(layer, DocumentType.VARIANT, variant)) return;
        documentChanges.markSaved(layer, DocumentType.VARIANT, variant);
        if (getDirtyVariants(layer).isEmpty()) {
            documentChanges.clearType(layer, DocumentType.VARIANT);
        }
        EventBus.publish(new LayerTabUpdated(layer));
    }

    public boolean isSkinDirty(ShipLayer layer, ShipSkin skin) {
        return documentChanges.isDirty(layer, DocumentType.SKIN, skin);
    }

    public List<ShipSkin> getDirtySkins(ShipLayer layer) {
        return documentChanges.getDirtyDocuments(layer, DocumentType.SKIN, ShipSkin.class);
    }

    public void markSkinSaved(ShipLayer layer, ShipSkin skin) {
        if (!documentChanges.isDirty(layer, DocumentType.SKIN, skin)) return;
        documentChanges.markSaved(layer, DocumentType.SKIN, skin);
        if (getDirtySkins(layer).isEmpty()) {
            documentChanges.clearType(layer, DocumentType.SKIN);
        }
        EventBus.publish(new LayerTabUpdated(layer));
    }

    public boolean isLayerDirty(ViewerLayer layer) {
        return documentChanges.isOwnerDirty(layer);
    }

    public boolean isCategoryDirty(ViewerLayer layer, String category) {
        DocumentType type = documentType(category);
        return type != null && documentChanges.isTypeDirty(layer, type);
    }

    public boolean isHullDirty(ViewerLayer layer) {
        return isCategoryDirty(layer, "hull");
    }

    public boolean isVariantDirty(ViewerLayer layer) {
        return isCategoryDirty(layer, "variant");
    }

    public void initListeners() {
        this.initLayerListening();
        this.initOpenSpriteListener();
        this.initOpenHullListener();
    }

    public boolean isEmpty() {
        return layers.isEmpty();
    }

    public void activateLastLayer() {
        if (layers.isEmpty()) return;
        ViewerLayer next = layers.get(layers.size() - 1);
        this.setActiveLayer(next);
    }

    public void setActiveLayer(ViewerLayer newlySelected) {
        ViewerLayer old = this.activeLayer;
        this.activeLayer = newlySelected;
        StaticController.setActiveLayer(activeLayer);
        EventBus.publish(new LayerWasSelected(old, newlySelected));
    }

    public ShipLayer createShipLayer() {
        ShipLayer newLayer = new ShipLayer();
        layers.add(newLayer);
        EventBus.publish(new ShipLayerCreated(newLayer));
        return newLayer;
    }

    public WeaponLayer createWeaponLayer() {
        WeaponLayer newLayer = new WeaponLayer();
        layers.add(newLayer);
        EventBus.publish(new WeaponLayerCreated(newLayer));
        return newLayer;
    }

    public void addLayer(ViewerLayer newLayer) {
        layers.add(newLayer);
        if (newLayer instanceof ShipLayer sl) {
            EventBus.publish(new ShipLayerCreated(sl));
        } else if (newLayer instanceof WeaponLayer wl) {
            EventBus.publish(new WeaponLayerCreated(wl));
        }
    }

    @SuppressWarnings({"OverlyCoupledMethod"})
    private void initLayerListening() {
        // Creation & Removal Events
        EventBus.subscribe(this, event -> {
            if (event instanceof ShipLayerCreationQueued) this.createShipLayer();
            else if (event instanceof WeaponLayerCreationQueued) this.createWeaponLayer();
            else if (event instanceof LastLayerSelectQueued) activateLastLayer();
            else if (event instanceof ActiveLayerRemovalQueued) publishLayerRemoval(this.activeLayer);
            else if (event instanceof LayerRemovalQueued checked) publishLayerRemoval(checked.layer());
        });

        // Properties Events
        EventBus.subscribe(this, event -> {
            if (event instanceof LayerOpacityChangeQueued checked) {
                if (activeLayer == null) return;
                LayerPainter painter = activeLayer.getPainter();
                if (painter == null) return;
                painter.setSpriteOpacity(checked.changedValue());
            }
        });

        // Layer Data Flow Events
        EventBus.subscribe(this, event -> {
            if (event instanceof LayerShipDataInitialized checked) {
                ShipPainter source = checked.source();
                ShipLayer parentLayer = source.getParentLayer();
                if (parentLayer != null) {
                    this.setActiveLayer(parentLayer);
                    EventBus.publish(new ActiveLayerUpdated(this.getActiveLayer()));
                }
            } else if (event instanceof ActiveLayerUpdated checked) {
                setActiveLayer(checked.updated());
            }
        });

        // Game Data Loading Events
        EventBus.subscribe(this, event -> {
            if (event instanceof HullmodDataSet) actOnAllLayerHulls((a, b) -> a.loadBuiltInMods(b));
            else if (event instanceof WingDataSet) actOnAllLayerHulls((a, b) -> a.loadBuiltInWings(b));
        });
    }

    private void actOnAllLayerHulls(BiConsumer<ShipHull, HullSpecFile> action) {
        layers.forEach(layer -> {
            if (layer instanceof ShipLayer checkedLayer) {
                ShipHull hull = checkedLayer.getHull();
                if (hull != null) {
                    ShipCSVEntry shipEntry = GameDataRepository.retrieveShipCSVEntryByID(hull.getHullID());
                    if (shipEntry != null) {
                        HullSpecFile hullSpec = shipEntry.getHullSpecFile();
                        if (hullSpec != null) {
                            action.accept(hull, hullSpec);
                        }
                    }
                }
            }
        });
        setActiveLayer(this.getActiveLayer());
    }

    private void publishLayerRemoval(ViewerLayer layer) {
        if (layer == null) return;
        int index = layers.indexOf(layer);
        if (index < 0) return;
        if (!shipeditor.utility.components.dialog.DialogHelper.confirmLayerRemoval(this, layer)) {
            return;
        }
        if (layers.size() >= 2) {
            // Select the previous layer, or the next one if removing the first.
            ViewerLayer adjacent = (index > 0) ? layers.get(index - 1) : layers.get(index + 1);
            this.setActiveLayer(adjacent);
        } else {
            this.setActiveLayer(null);
        }
        layers.remove(layer);
        documentChanges.clearOwner(layer);
        EventBus.publish(new ViewerLayerRemovalConfirmed(layer));
        EventBus.publish(new shipeditor.communication.events.viewer.control.ControlEvents.ViewerTransformsReset());
    }

    private void initOpenSpriteListener() {
        EventBus.subscribe(this, event -> {
            if (event instanceof SpriteOpened checked) {
                Sprite sprite = checked.sprite();
                if (activeLayer == null) return;
                EventBus.publish(new LayerSpriteLoadQueued(activeLayer, sprite));
            }
        });
    }

    private void initOpenHullListener() {
        EventBus.subscribe(this, event -> {
            if (event instanceof HullFileOpened checked) {
                HullSpecFile hullSpecFile = checked.hullSpecFile();
                if (activeLayer != null && activeLayer instanceof ShipLayer checkedLayer) {
                    boolean wasPaused = shipeditor.undo.UndoOverseer.isPaused();
                    shipeditor.undo.UndoOverseer.setPaused(true);
                    try {
                        checkedLayer.initializeHullData(hullSpecFile);
                    } finally {
                        shipeditor.undo.UndoOverseer.setPaused(wasPaused);
                        markSaved(checkedLayer, "hull");
                        markSaved(checkedLayer, "variant");
                    }
                } else {
                    throw new IllegalStateException("Hull file loaded onto invalid layer!");
                }
            } else if (event instanceof SkinFileOpened checked) {
                SkinSpecFile skinSpecFile = checked.skinSpecFile();
                if (activeLayer != null && activeLayer instanceof ShipLayer checkedLayer) {
                    ShipHull data = checkedLayer.getHull();
                    if (data != null) {
                        boolean hullWasDirty = isCategoryDirty(checkedLayer, "hull");
                        boolean wasPaused = shipeditor.undo.UndoOverseer.isPaused();
                        shipeditor.undo.UndoOverseer.setPaused(true);
                        try {
                            LayerManager.openSkinFile(checkedLayer, data, skinSpecFile, checked.setAsActive());
                        } finally {
                            shipeditor.undo.UndoOverseer.setPaused(wasPaused);
                            if (!hullWasDirty) {
                                markSaved(checkedLayer, "hull");
                            }
                        }
                    } else {
                        throw new IllegalStateException("Skin file loaded onto a null ship data!");
                    }
                    EventBus.publish(new ActiveLayerUpdated(checkedLayer));
                } else {
                    throw new IllegalStateException("Skin file loaded onto invalid layer!");
                }
            }
        });
    }

    @SuppressWarnings("BooleanParameter")
    public static void openSkinFile(ShipLayer checkedLayer, ShipHull data,
                                    SkinSpecFile skinSpecFile, boolean setAsActive) {
        String hullID = data.getHullID();
        if (!hullID.equals(skinSpecFile.getBaseHullId())) {
            Path skinFilePath = skinSpecFile.getFilePath();
            String pathString = skinFilePath != null ? skinFilePath.toString() : skinSpecFile.toString();
            JOptionPane.showMessageDialog(shipeditor.PrimaryWindow.getInstance(),
                    StringManager.getString("HULL_ID_OF_ACTIVE_LAYER_DOES_NOT_EQUAL_B_MSG") + pathString,
                    "Ship ID mismatch!",
                    JOptionPane.ERROR_MESSAGE);
            throw new IllegalStateException("Illegal skin file opening operation!");
        }
        ShipSkin created = checkedLayer.addSkin(skinSpecFile);
        if (setAsActive) {
            ShipPainter shipPainter = checkedLayer.getPainter();
            shipPainter.setActiveSpec(ActiveShipSpec.SKIN, created);
        }
    }

}
