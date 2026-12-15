package shipeditor.representation;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;
import shipeditor.communication.EventBus;
import shipeditor.communication.events.files.FileEvents.HullmodDataSet;
import shipeditor.communication.events.files.FileEvents.WingDataSet;
import shipeditor.components.datafiles.entities.CSVEntry;
import shipeditor.components.datafiles.entities.HullmodCSVEntry;
import shipeditor.components.datafiles.entities.ShipCSVEntry;
import shipeditor.components.datafiles.entities.ShipSystemCSVEntry;
import shipeditor.components.datafiles.entities.WeaponCSVEntry;
import shipeditor.components.datafiles.entities.WingCSVEntry;
import shipeditor.parsing.loading.CsvLoader;
import shipeditor.persistence.SettingsManager;
import shipeditor.persistence.database.DatabaseQueryService;
import shipeditor.persistence.database.IndexedFile;
import shipeditor.representation.ship.EngineStyle;
import shipeditor.representation.ship.HullStyle;
import shipeditor.representation.ship.ShipSpecFile;
import shipeditor.representation.ship.VariantFile;
import shipeditor.representation.weapon.ProjectileSpecFile;
import shipeditor.utility.text.StringConstants;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

@Log4j2
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2", "MS_EXPOSE_REP"})
public class GameDataRepository {

    public static class CachedCSVData {
        private final List<Map<String, String>> rawData;
        private final Object schema;

        public CachedCSVData(List<Map<String, String>> rawData, Object schema) {
            this.rawData = rawData;
            this.schema = schema;
        }

        public List<Map<String, String>> getRawData() {
            return rawData;
        }

        public Object getSchema() {
            return schema;
        }
    }

    private final CsvPackageCache csvCache = new CsvPackageCache();
    private final VariantSpecIndex specIndex = new VariantSpecIndex();

    private final CsvEntityStore<ShipCSVEntry> shipStore = new CsvEntityStore<>(
            ShipCSVEntry.TABLE_PATH_IN_PACKAGE,
            (r, f, p) -> new ShipCSVEntry(r, null, f, StringConstants.SHIP_DATA_CSV, p),
            CsvLoader::getNormalValidationPredicate,
            null);

    private final CsvEntityStore<WeaponCSVEntry> weaponStore = new CsvEntityStore<>(
            Paths.get("data", "weapons", "weapon_data.csv"),
            WeaponCSVEntry::new,
            CsvLoader::getNormalValidationPredicate,
            null);

    private final CsvEntityStore<HullmodCSVEntry> hullmodStore = new CsvEntityStore<>(
            Paths.get("data", "hullmods", "hull_mods.csv"),
            HullmodCSVEntry::new,
            CsvLoader::getNormalValidationPredicate,
            id -> new HullmodCSVEntry(createSyntheticRow(id), null, null));

    private final CsvEntityStore<ShipSystemCSVEntry> shipSystemStore = new CsvEntityStore<>(
            Paths.get("data", "shipsystems", "ship_systems.csv"),
            ShipSystemCSVEntry::new,
            CsvLoader::getNormalValidationPredicate,
            id -> new ShipSystemCSVEntry(createSyntheticRow(id), null, null));

    private final CsvEntityStore<WingCSVEntry> wingStore = new CsvEntityStore<>(
            Paths.get("data", "hulls", "wing_data.csv"),
            WingCSVEntry::new,
            CsvLoader::getWingValidationPredicate,
            id -> new WingCSVEntry(createSyntheticRow(id), null, null));

    @Getter
    private volatile Map<Path, List<ProjectileSpecFile>> projectileEntriesByPackage;

    @Getter @Setter
    private volatile boolean shipDataLoaded;

    @Getter
    private volatile boolean hullmodDataLoaded;

    @Getter @Setter
    private volatile boolean shipsystemDataLoaded;

    @Getter
    private volatile boolean wingDataLoaded;

    @Getter @Setter
    private volatile boolean weaponsDataLoaded;

    public GameDataRepository() {
    }

    private static Map<String, String> createSyntheticRow(String id) {
        Map<String, String> row = new HashMap<>();
        row.put(StringConstants.ID, id);
        row.put(StringConstants.NAME, id);
        return row;
    }

    // --- Raw CSV & package cache delegation ---

    public void putRawCSVDataForPath(Path path, List<Map<String, String>> rawData) {
        csvCache.putRawCSVDataForPath(path, rawData);
    }

    public void putCsvSchemaForPath(Path path, Object schema) {
        csvCache.putCsvSchemaForPath(path, schema);
    }

    public void putCachedCSVData(Path path, List<Map<String, String>> rawData, Object schema) {
        csvCache.putCachedCSVData(path, rawData, schema);
    }

    public List<Map<String, String>> getRawCSVDataForPath(Path path) {
        return csvCache.getRawCSVDataForPath(path);
    }

    public Object getCsvSchemaForPath(Path path) {
        return csvCache.getCsvSchemaForPath(path);
    }

    public <T extends CSVEntry> Map<Path, List<T>> loadCsvEntriesByPackage(
            Path relativePath, CsvEntryFactory<T> factory) {
        return csvCache.loadCsvEntriesByPackage(relativePath, factory, null);
    }

    public <T extends CSVEntry> Map<Path, List<T>> loadCsvEntriesByPackage(
            Path relativePath, CsvEntryFactory<T> factory, Predicate<Map<String, String>> validator) {
        return csvCache.loadCsvEntriesByPackage(relativePath, factory, validator);
    }

    // --- CSV entity stores ---

    public Map<String, ShipCSVEntry> getAllShipEntries() {
        return shipStore.getAllEntries(csvCache);
    }

    public void setAllShipEntries(Map<String, ShipCSVEntry> entries) {
        shipStore.setAllEntries(entries);
    }

    public Map<Path, List<ShipCSVEntry>> getShipEntriesByPackage() {
        return shipStore.getEntriesByPackage(csvCache);
    }

    public void setShipEntriesByPackage(Map<Path, List<ShipCSVEntry>> shipEntries) {
        shipStore.setEntriesByPackage(shipEntries);
    }

    public Map<String, WeaponCSVEntry> getAllWeaponEntries() {
        return weaponStore.getAllEntries(csvCache);
    }

    public void setAllWeaponEntries(Map<String, WeaponCSVEntry> entries) {
        weaponStore.setAllEntries(entries);
    }

    public Map<Path, List<WeaponCSVEntry>> getWeaponEntriesByPackage() {
        return weaponStore.getEntriesByPackage(csvCache);
    }

    public void setWeaponEntriesByPackage(Map<Path, List<WeaponCSVEntry>> weaponEntries) {
        weaponStore.setEntriesByPackage(weaponEntries);
    }

    public void setProjectileEntriesByPackage(Map<Path, List<ProjectileSpecFile>> projectileEntries) {
        this.projectileEntriesByPackage = projectileEntries;
        if (projectileEntries != null) {
            SettingsManager.announcePackages(projectileEntries);
        }
    }

    public Map<String, HullmodCSVEntry> getAllHullmodEntries() {
        return hullmodStore.getAllEntries(csvCache);
    }

    public Map<Path, List<HullmodCSVEntry>> getHullmodEntriesByPackage() {
        return hullmodStore.getEntriesByPackage(csvCache);
    }

    public void setHullmodEntriesByPackage(Map<Path, List<HullmodCSVEntry>> hullmodEntries) {
        hullmodStore.setEntriesByPackage(hullmodEntries);
    }

    public Map<String, ShipSystemCSVEntry> getAllShipsystemEntries() {
        return shipSystemStore.getAllEntries(csvCache);
    }

    public Map<Path, List<ShipSystemCSVEntry>> getShipSystemEntriesByPackage() {
        return shipSystemStore.getEntriesByPackage(csvCache);
    }

    public void setShipSystemEntriesByPackage(Map<Path, List<ShipSystemCSVEntry>> shipSystemEntries) {
        shipSystemStore.setEntriesByPackage(shipSystemEntries);
    }

    public Map<String, WingCSVEntry> getAllWingEntries() {
        return wingStore.getAllEntries(csvCache);
    }

    public Map<Path, List<WingCSVEntry>> getWingEntriesByPackage() {
        return wingStore.getEntriesByPackage(csvCache);
    }

    public void setWingEntriesByPackage(Map<Path, List<WingCSVEntry>> wingEntries) {
        wingStore.setEntriesByPackage(wingEntries);
    }

    public void reset() {
        specIndex.reset();
        shipStore.reset();
        weaponStore.reset();
        hullmodStore.reset();
        shipSystemStore.reset();
        wingStore.reset();
        csvCache.clear();
        projectileEntriesByPackage = null;

        shipDataLoaded = false;
        hullmodDataLoaded = false;
        shipsystemDataLoaded = false;
        wingDataLoaded = false;
        weaponsDataLoaded = false;
    }

    // --- Entry lookup & synthetic creation ---

    public ShipCSVEntry getOrCreateShipEntry(IndexedFile file) {
        if (file == null || file.getEntityId() == null) {
            return null;
        }
        Map<String, ShipCSVEntry> entries = getAllShipEntries();
        ShipCSVEntry existing = entries.get(file.getEntityId());
        if (existing != null) {
            existing.enrichFromIndexedFile(file);
            return existing;
        }

        Path folder = SettingsManager.getFolderForModId(file.getModId());
        Map<String, String> row = new LinkedHashMap<>();
        row.put(StringConstants.ID, file.getEntityId());
        if (file.getEntityName() != null && !file.getEntityName().isBlank()) {
            row.put(StringConstants.NAME, file.getEntityName());
        }
        if (file.getDesignation() != null && !file.getDesignation().isBlank()) {
            row.put(StringConstants.DESIGNATION, file.getDesignation());
        }
        Path tablePath = folder != null ? folder.resolve(ShipCSVEntry.TABLE_PATH_IN_PACKAGE) : null;
        ShipCSVEntry synthetic = new ShipCSVEntry(row, null, folder, file.getFileName(), tablePath);
        synthetic.enrichFromIndexedFile(file);
        ShipCSVEntry previous = entries.putIfAbsent(file.getEntityId(), synthetic);
        return previous != null ? previous : synthetic;
    }

    public static ShipCSVEntry retrieveShipCSVEntryByID(String baseHullID) {
        if (baseHullID == null) {
            return null;
        }
        GameDataRepository dataRepository = SettingsManager.getGameData();
        if (dataRepository == null) {
            return null;
        }
        Map<String, ShipCSVEntry> shipEntries = dataRepository.getAllShipEntries();
        if (shipEntries != null) {
            ShipCSVEntry found = shipEntries.get(baseHullID);
            if (found != null) {
                return found;
            }
        }
        IndexedFile file = DatabaseQueryService.getFileByEntityId(baseHullID, StringConstants.SHIP_TYPE);
        return file != null ? dataRepository.getOrCreateShipEntry(file) : null;
    }

    public HullmodCSVEntry getOrCreateHullmodEntry(String hullmodID) {
        return hullmodStore.getOrCreateSynthetic(hullmodID, csvCache);
    }

    public static HullmodCSVEntry retrieveHullmodCSVEntryByID(String hullmodID) {
        if (hullmodID == null) {
            return null;
        }
        GameDataRepository dataRepository = SettingsManager.getGameData();
        return dataRepository != null ? dataRepository.getOrCreateHullmodEntry(hullmodID) : null;
    }

    public WingCSVEntry getOrCreateWingEntry(String wingID) {
        return wingStore.getOrCreateSynthetic(wingID, csvCache);
    }

    public static WingCSVEntry retrieveWingCSVEntryByID(String wingID) {
        if (wingID == null) {
            return null;
        }
        GameDataRepository dataRepository = SettingsManager.getGameData();
        return dataRepository != null ? dataRepository.getOrCreateWingEntry(wingID) : null;
    }

    public ShipSystemCSVEntry getOrCreateShipsystemEntry(String systemID) {
        return shipSystemStore.getOrCreateSynthetic(systemID, csvCache);
    }

    public static ShipSystemCSVEntry retrieveShipsystemCSVEntryByID(String systemID) {
        if (systemID == null) {
            return null;
        }
        GameDataRepository dataRepository = SettingsManager.getGameData();
        return dataRepository != null ? dataRepository.getOrCreateShipsystemEntry(systemID) : null;
    }

    public WeaponCSVEntry getOrCreateWeaponEntry(IndexedFile file) {
        if (file == null || file.getEntityId() == null) {
            return null;
        }
        Map<String, WeaponCSVEntry> entries = getAllWeaponEntries();
        WeaponCSVEntry existing = entries.get(file.getEntityId());
        if (existing != null) {
            return existing;
        }

        Path folder = SettingsManager.getFolderForModId(file.getModId());
        Map<String, String> row = new HashMap<>();
        row.put(StringConstants.ID, file.getEntityId());
        if (file.getEntityName() != null && !file.getEntityName().isBlank()) {
            row.put(StringConstants.NAME, file.getEntityName());
        }
        WeaponCSVEntry synthetic = new WeaponCSVEntry(row, folder, null);
        entries.put(file.getEntityId(), synthetic);
        return synthetic;
    }

    public static WeaponCSVEntry retrieveWeaponCSVEntryByID(String weaponID) {
        if (weaponID == null) {
            return null;
        }
        GameDataRepository dataRepository = SettingsManager.getGameData();
        if (dataRepository == null) {
            return null;
        }
        Map<String, WeaponCSVEntry> weaponEntries = dataRepository.getAllWeaponEntries();
        if (weaponEntries != null) {
            WeaponCSVEntry found = weaponEntries.get(weaponID);
            if (found != null) {
                return found;
            }
        }
        IndexedFile file = DatabaseQueryService.getFileByEntityId(weaponID, StringConstants.WEAPON_TYPE);
        return file != null ? dataRepository.getOrCreateWeaponEntry(file) : null;
    }

    public static WeaponCSVEntry getWeaponByID(String weaponID) {
        return retrieveWeaponCSVEntryByID(weaponID);
    }

    // --- Specs, variants, projectiles, and styles ---

    public Map<String, ShipSpecFile> getAllSpecEntries() {
        return specIndex.getAllSpecEntries();
    }

    public Map<String, ProjectileSpecFile> getAllProjectiles() {
        return specIndex.getAllProjectiles();
    }

    public Map<String, Map<String, VariantFile>> getVariantsByHullID() {
        return specIndex.getVariantsByHullID();
    }

    public Map<String, HullStyle> getAllHullStyles() {
        return specIndex.getAllHullStyles();
    }

    public void setAllHullStyles(Map<String, HullStyle> hullStyles) {
        specIndex.setAllHullStyles(hullStyles);
    }

    public Map<String, EngineStyle> getAllEngineStyles() {
        return specIndex.getAllEngineStyles();
    }

    public void setAllEngineStyles(Map<String, EngineStyle> engineStyles) {
        specIndex.setAllEngineStyles(engineStyles);
    }

    public Map<String, VariantFile> getAllVariants() {
        return specIndex.getAllVariants();
    }

    public void setAllVariants(Map<String, VariantFile> variants) {
        specIndex.setAllVariants(variants);
    }

    public void rebuildVariantsByHullIndex() {
        specIndex.rebuildVariantsByHullIndex();
    }

    public static ShipSpecFile retrieveSpecByID(String hullID) {
        GameDataRepository dataRepository = SettingsManager.getGameData();
        return dataRepository != null ? dataRepository.specIndex.retrieveSpecByID(hullID) : null;
    }

    public static String getBaseHullID(String shipHullID) {
        GameDataRepository dataRepository = SettingsManager.getGameData();
        return dataRepository != null ? dataRepository.specIndex.getBaseHullID(shipHullID) : null;
    }

    public static void putSpec(ShipSpecFile specFile) {
        GameDataRepository dataRepository = SettingsManager.getGameData();
        if (dataRepository != null) {
            dataRepository.specIndex.putSpec(specFile);
        }
    }

    public static void putVariant(VariantFile variantFile) {
        GameDataRepository dataRepository = SettingsManager.getGameData();
        if (dataRepository != null) {
            dataRepository.specIndex.putVariant(variantFile);
        }
    }

    public static HullStyle fetchStyleByID(String styleID) {
        if (styleID == null) {
            return null;
        }
        GameDataRepository dataRepository = SettingsManager.getGameData();
        if (dataRepository == null) {
            return null;
        }
        Map<String, HullStyle> allStyles = dataRepository.getAllHullStyles();
        return allStyles != null ? allStyles.get(styleID) : null;
    }

    public static VariantFile getVariantByID(String variantID) {
        if (variantID == null) {
            return null;
        }
        GameDataRepository dataRepository = SettingsManager.getGameData();
        if (dataRepository == null) {
            return null;
        }
        Map<String, VariantFile> variants = dataRepository.getAllVariants();
        return variants != null ? variants.get(variantID) : null;
    }

    public static ProjectileSpecFile getProjectileByID(String projectileID) {
        GameDataRepository dataRepository = SettingsManager.getGameData();
        return dataRepository != null ? dataRepository.specIndex.getProjectileByID(projectileID) : null;
    }

    public static Map<String, VariantFile> getMatchingForHullID(String shipHullID) {
        GameDataRepository dataRepository = SettingsManager.getGameData();
        return dataRepository != null ? dataRepository.specIndex.getMatchingForHullID(shipHullID) : new HashMap<>();
    }

    // --- Loaded state flags ---

    public void setHullmodDataLoaded(boolean hullmodsLoaded) {
        this.hullmodDataLoaded = hullmodsLoaded;
        EventBus.publish(new HullmodDataSet());
    }

    public void setWingDataLoaded(boolean wingsLoaded) {
        this.wingDataLoaded = wingsLoaded;
        EventBus.publish(new WingDataSet());
    }

    // --- Re-indexing methods for CSV ID changes ---

    public void reindexShipEntry(String oldID, String newID, ShipCSVEntry entry) {
        shipStore.reindex(oldID, newID, entry);
    }

    public void reindexSpecEntry(String oldID, String newID) {
        specIndex.reindexSpecEntry(oldID, newID);
    }

    public void reindexWeaponEntry(String oldID, String newID, WeaponCSVEntry entry) {
        weaponStore.reindex(oldID, newID, entry);
    }

    public void reindexHullmodEntry(String oldID, String newID, HullmodCSVEntry entry) {
        hullmodStore.reindex(oldID, newID, entry);
    }

    public void reindexWingEntry(String oldID, String newID, WingCSVEntry entry) {
        wingStore.reindex(oldID, newID, entry);
    }

    public void reindexShipSystemEntry(String oldID, String newID, ShipSystemCSVEntry entry) {
        shipSystemStore.reindex(oldID, newID, entry);
    }
}
