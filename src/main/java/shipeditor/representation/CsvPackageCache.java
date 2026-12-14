package shipeditor.representation;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import lombok.extern.log4j.Log4j2;
import shipeditor.components.datafiles.entities.CSVEntry;
import shipeditor.parsing.loading.FileLoading;
import shipeditor.parsing.loading.LibModFilter;
import shipeditor.persistence.SettingsManager;
import shipeditor.persistence.database.DatabaseQueryService;
import shipeditor.utility.DataProblemsRegistry;

import java.lang.ref.SoftReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Manages in-memory {@link SoftReference} caching and SQLite-backed CSV row caching
 * for game data packages.
 */
@Log4j2
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2"})
final class CsvPackageCache {

    private static final TypeReference<List<Map<String, String>>> LIST_MAP_TYPE =
            new TypeReference<>() {};

    private final Map<Path, SoftReference<GameDataRepository.CachedCSVData>> csvCacheByPath =
            new ConcurrentHashMap<>();

    void putRawCSVDataForPath(Path path, List<Map<String, String>> rawData) {
        csvCacheByPath.compute(path, (k, ref) -> {
            GameDataRepository.CachedCSVData existing = ref != null ? ref.get() : null;
            Object schema = existing != null ? existing.getSchema() : null;
            return new SoftReference<>(new GameDataRepository.CachedCSVData(rawData, schema));
        });
    }

    void putCsvSchemaForPath(Path path, Object schema) {
        csvCacheByPath.compute(path, (k, ref) -> {
            GameDataRepository.CachedCSVData existing = ref != null ? ref.get() : null;
            List<Map<String, String>> rawData = existing != null ? existing.getRawData() : null;
            return new SoftReference<>(new GameDataRepository.CachedCSVData(rawData, schema));
        });
    }

    void putCachedCSVData(Path path, List<Map<String, String>> rawData, Object schema) {
        csvCacheByPath.put(path, new SoftReference<>(new GameDataRepository.CachedCSVData(rawData, schema)));
    }

    /**
     * Retrieves raw CSV data for the given path. If the {@link SoftReference} was cleared by GC,
     * transparently re-parses the CSV from disk.
     */
    List<Map<String, String>> getRawCSVDataForPath(Path path) {
        SoftReference<GameDataRepository.CachedCSVData> ref = csvCacheByPath.get(path);
        if (ref != null) {
            GameDataRepository.CachedCSVData cached = ref.get();
            if (cached != null && cached.getRawData() != null) {
                return cached.getRawData();
            }
        }
        List<Map<String, String>> reparsed = FileLoading.reparseCSVForPath(path);
        if (reparsed != null) {
            SoftReference<GameDataRepository.CachedCSVData> refreshedRef = csvCacheByPath.get(path);
            GameDataRepository.CachedCSVData refreshed = refreshedRef != null ? refreshedRef.get() : null;
            if (refreshed != null && refreshed.getRawData() != null) {
                return refreshed.getRawData();
            }
        }
        return reparsed;
    }

    /**
     * Retrieves the CSV schema for the given path. If the {@link SoftReference} was cleared by GC,
     * transparently re-parses to recover the schema.
     */
    Object getCsvSchemaForPath(Path path) {
        SoftReference<GameDataRepository.CachedCSVData> ref = csvCacheByPath.get(path);
        if (ref != null) {
            GameDataRepository.CachedCSVData cached = ref.get();
            if (cached != null && cached.getSchema() != null) {
                return cached.getSchema();
            }
        }
        FileLoading.reparseCSVForPath(path);
        SoftReference<GameDataRepository.CachedCSVData> refreshedRef = csvCacheByPath.get(path);
        GameDataRepository.CachedCSVData refreshed = refreshedRef != null ? refreshedRef.get() : null;
        return refreshed != null ? refreshed.getSchema() : null;
    }

    <T extends CSVEntry> Map<Path, List<T>> loadCsvEntriesByPackage(
            Path relativePath,
            CsvEntryFactory<T> factory,
            Predicate<Map<String, String>> validator) {
        Map<Path, List<T>> result = new LinkedHashMap<>();
        List<Path> searchFolders = new ArrayList<>();
        Path coreFolder = SettingsManager.getCoreFolderPath();
        if (coreFolder != null) {
            searchFolders.add(coreFolder);
        }
        searchFolders.addAll(SettingsManager.getAllModFolders());
        ObjectMapper mapper = SettingsManager.getMapperForSettingsFile();

        for (Path modFolder : searchFolders) {
            Path modFolderName = modFolder.getFileName();
            if (modFolderName == null) {
                continue;
            }
            String modId = modFolderName.toString();
            if (!SettingsManager.isModActive(modId) && !SettingsManager.isCoreFolder(modFolder)) {
                continue;
            }
            if (LibModFilter.isLibMod(modFolder)) {
                continue;
            }
            Path csvPath = modFolder.resolve(relativePath);
            if (!Files.exists(csvPath)) {
                continue;
            }
            List<Map<String, String>> rows = loadCsvRowsWithCache(csvPath, modId, mapper);
            if (rows == null) {
                continue;
            }
            List<T> entries = new ArrayList<>();
            int skippedRows = 0;
            for (Map<String, String> row : rows) {
                if (validator != null && !validator.test(row)) {
                    skippedRows++;
                    log.debug("Skipped CSV row {} in {}: failed validation", skippedRows, csvPath);
                    continue;
                }
                entries.add(factory.create(row, modFolder, csvPath));
            }
            if (skippedRows > 0) {
                log.info("CSV load: skipped {} blank/comment/invalid row(s) in {}", skippedRows, csvPath);
                DataProblemsRegistry.recordSkippedRows(csvPath.toString(), skippedRows);
            }
            if (!entries.isEmpty()) {
                result.put(modFolder, entries);
            }
        }
        return result;
    }

    private List<Map<String, String>> loadCsvRowsWithCache(Path csvPath, String modId, ObjectMapper mapper) {
        long diskModified = csvPath.toFile().lastModified();
        DatabaseQueryService.CsvCacheRow cached = DatabaseQueryService.getCsvCache(csvPath);

        if (cached != null && cached.lastModified() == diskModified) {
            try {
                return mapper.readValue(cached.rowsJson(), LIST_MAP_TYPE);
            } catch (Exception e) {
                log.warn("Failed to deserialize CSV cache for {}, falling back to disk", csvPath, e);
            }
        }

        List<Map<String, String>> rows = getRawCSVDataForPath(csvPath);
        if (rows != null) {
            try {
                String rowsJson = mapper.writeValueAsString(rows);
                Path parent = csvPath.getParent();
                String parentStr = parent != null ? parent.toAbsolutePath().toString() : "";
                DatabaseQueryService.ensureModExists(modId, modId, parentStr);
                DatabaseQueryService.upsertCsvCache(csvPath, modId, diskModified, rowsJson);
            } catch (Exception e) {
                log.warn("Failed to write CSV cache for {}", csvPath, e);
            }
        }
        return rows;
    }

    void clear() {
        csvCacheByPath.clear();
    }
}
