package shipeditor.representation;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import lombok.Getter;
import lombok.Setter;
import shipeditor.parsing.loading.FileLoading;
import shipeditor.persistence.database.DatabaseQueryService;
import shipeditor.persistence.database.IndexedFile;
import shipeditor.representation.ship.EngineStyle;
import shipeditor.representation.ship.HullStyle;
import shipeditor.representation.ship.ShipSpecFile;
import shipeditor.representation.ship.SkinSpecFile;
import shipeditor.representation.ship.VariantFile;
import shipeditor.representation.weapon.ProjectileSpecFile;
import shipeditor.utility.text.StringConstants;

import java.io.File;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds parsed ship specs, variants (plus hull-to-variants reverse index),
 * projectiles, and hull/engine style catalogs.
 */
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2"})
final class VariantSpecIndex {

    @Getter
    private final Map<String, ShipSpecFile> allSpecEntries = new ConcurrentHashMap<>();

    @Getter
    private final Map<String, ProjectileSpecFile> allProjectiles = new ConcurrentHashMap<>();

    @Setter
    private volatile Map<String, HullStyle> allHullStyles;

    @Setter
    private volatile Map<String, EngineStyle> allEngineStyles;

    @Setter
    private volatile Map<String, VariantFile> allVariants;

    @Getter
    private volatile Map<String, Map<String, VariantFile>> variantsByHullID = new ConcurrentHashMap<>();

    ShipSpecFile retrieveSpecByID(String hullID) {
        if (hullID == null) {
            return null;
        }
        ShipSpecFile spec = allSpecEntries.get(hullID);
        if (spec == null) {
            Path filePath = DatabaseQueryService.getFilePathForEntity(hullID, "SHIP");
            if (filePath != null) {
                spec = FileLoading.loadHullFile(filePath.toFile());
            } else {
                filePath = DatabaseQueryService.getFilePathForEntity(hullID, "SKIN");
                if (filePath != null) {
                    spec = FileLoading.loadSkinFile(filePath.toFile());
                }
            }
            if (spec != null) {
                putSpec(spec);
            }
        }
        return spec;
    }

    String getBaseHullID(String shipHullID) {
        ShipSpecFile specFile = retrieveSpecByID(shipHullID);
        if (specFile == null) {
            return null;
        }
        if (specFile instanceof SkinSpecFile checkedSkin) {
            return checkedSkin.getBaseHullId();
        }
        return specFile.getHullId();
    }

    void putSpec(ShipSpecFile specFile) {
        if (specFile == null || specFile.getHullId() == null) {
            return;
        }
        allSpecEntries.put(specFile.getHullId(), specFile);
    }

    void reindexSpecEntry(String oldID, String newID) {
        if (oldID == null || newID == null) {
            return;
        }
        ShipSpecFile spec = allSpecEntries.remove(oldID);
        if (spec != null) {
            allSpecEntries.put(newID, spec);
        }
    }

    Map<String, HullStyle> getAllHullStyles() {
        if (allHullStyles == null) {
            synchronized (this) {
                if (allHullStyles == null) {
                    FileLoading.loadHullStyles().run();
                }
            }
        }
        return allHullStyles;
    }

    Map<String, EngineStyle> getAllEngineStyles() {
        if (allEngineStyles == null) {
            synchronized (this) {
                if (allEngineStyles == null) {
                    FileLoading.loadEngineStyles().run();
                }
            }
        }
        return allEngineStyles;
    }

    Map<String, VariantFile> getAllVariants() {
        if (allVariants == null) {
            synchronized (this) {
                if (allVariants == null) {
                    Map<String, VariantFile> loadedVariants = new ConcurrentHashMap<>();
                    List<IndexedFile> dbFiles = DatabaseQueryService.getFilesByType("VARIANT");
                    dbFiles.parallelStream().forEach(dbFile -> {
                        if (dbFile != null && dbFile.getFilePath() != null) {
                            File variantFile = dbFile.getFilePath().toFile();
                            VariantFile mapped = FileLoading.loadVariantFile(variantFile);
                            if (mapped != null && mapped.getVariantId() != null) {
                                loadedVariants.put(mapped.getVariantId(), mapped);
                            }
                        }
                    });
                    this.allVariants = loadedVariants;
                    rebuildVariantsByHullIndex();
                }
            }
        }
        return allVariants;
    }

    void putVariant(VariantFile variantFile) {
        if (variantFile == null || variantFile.getVariantId() == null) {
            return;
        }
        Map<String, VariantFile> variants = getAllVariants();
        if (variants != null) {
            variants.put(variantFile.getVariantId(), variantFile);
            String hullId = variantFile.getHullId();
            if (hullId != null) {
                variantsByHullID
                        .computeIfAbsent(hullId, k -> new ConcurrentHashMap<>())
                        .put(variantFile.getVariantId(), variantFile);
            }
        }
    }

    Map<String, VariantFile> getMatchingForHullID(String shipHullID) {
        if (shipHullID == null) {
            return new HashMap<>();
        }
        getAllVariants();
        Map<String, VariantFile> indexed = variantsByHullID.get(shipHullID);
        if (indexed != null) {
            return new HashMap<>(indexed);
        }
        return new HashMap<>();
    }

    void rebuildVariantsByHullIndex() {
        Map<String, Map<String, VariantFile>> index = new ConcurrentHashMap<>();
        Map<String, VariantFile> variants = allVariants;
        if (variants != null) {
            for (Map.Entry<String, VariantFile> entry : variants.entrySet()) {
                String variantId = entry.getKey();
                VariantFile variantFile = entry.getValue();
                if (variantId != null && variantFile != null) {
                    String hullId = variantFile.getHullId();
                    if (hullId != null) {
                        index.computeIfAbsent(hullId, k -> new ConcurrentHashMap<>())
                                .put(variantId, variantFile);
                    }
                }
            }
        }
        this.variantsByHullID = index;
    }

    ProjectileSpecFile getProjectileByID(String projectileID) {
        if (projectileID == null) {
            return null;
        }
        ProjectileSpecFile spec = allProjectiles.get(projectileID);
        if (spec == null) {
            Path filePath = DatabaseQueryService.getFilePathForEntity(projectileID, StringConstants.PROJECTILE_TYPE);
            if (filePath != null) {
                spec = FileLoading.loadProjectileFile(filePath.toFile());
                if (spec != null) {
                    allProjectiles.put(projectileID, spec);
                }
            }
        }
        return spec;
    }

    void reset() {
        allSpecEntries.clear();
        allVariants = null;
        allHullStyles = null;
        allEngineStyles = null;
        variantsByHullID.clear();
        allProjectiles.clear();
    }
}
