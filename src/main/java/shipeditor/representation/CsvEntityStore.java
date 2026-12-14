package shipeditor.representation;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import shipeditor.components.datafiles.entities.CSVEntry;
import shipeditor.persistence.SettingsManager;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Thread-safe lazy store for a single family of {@link CSVEntry} records indexed both
 * by package path and by entity ID, with optional synthetic fallback entries.
 */
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2"})
final class CsvEntityStore<T extends CSVEntry> {

    private final Path relativeCsvPath;
    private final CsvEntryFactory<T> entryFactory;
    private final Supplier<Predicate<Map<String, String>>> validatorSupplier;
    private final Function<String, T> syntheticFactory;

    private volatile Map<Path, List<T>> entriesByPackage;
    private volatile Map<String, T> allEntries;
    private final Map<String, T> syntheticEntries = new ConcurrentHashMap<>();

    CsvEntityStore(Path relativeCsvPath,
                   CsvEntryFactory<T> entryFactory,
                   Supplier<Predicate<Map<String, String>>> validatorSupplier,
                   Function<String, T> syntheticFactory) {
        this.relativeCsvPath = relativeCsvPath;
        this.entryFactory = entryFactory;
        this.validatorSupplier = validatorSupplier;
        this.syntheticFactory = syntheticFactory;
    }

    Map<Path, List<T>> getEntriesByPackage(CsvPackageCache cache) {
        Map<Path, List<T>> local = entriesByPackage;
        if (local == null) {
            synchronized (this) {
                local = entriesByPackage;
                if (local == null) {
                    local = cache.loadCsvEntriesByPackage(relativeCsvPath, entryFactory, validatorSupplier.get());
                    entriesByPackage = local;
                }
            }
        }
        return local;
    }

    Map<String, T> getAllEntries(CsvPackageCache cache) {
        Map<String, T> local = allEntries;
        if (local == null) {
            synchronized (this) {
                local = allEntries;
                if (local == null) {
                    local = flattenPackageEntries(getEntriesByPackage(cache));
                    allEntries = local;
                }
            }
        }
        return local;
    }

    void setEntriesByPackage(Map<Path, List<T>> entries) {
        this.entriesByPackage = entries;
        Map<String, T> flattened = new ConcurrentHashMap<>();
        if (entries != null) {
            for (List<T> list : entries.values()) {
                for (T entry : list) {
                    if (entry.getID() != null && !entry.getID().isEmpty()) {
                        flattened.put(entry.getID(), entry);
                    }
                }
            }
            SettingsManager.announcePackages(entries);
        }
        this.allEntries = flattened;
    }

    void setAllEntries(Map<String, T> entries) {
        this.allEntries = entries;
    }

    T getOrCreateSynthetic(String id, CsvPackageCache cache) {
        if (id == null || id.isBlank()) {
            return null;
        }
        Map<String, T> entries = getAllEntries(cache);
        if (entries != null) {
            T existing = entries.get(id);
            if (existing != null) {
                return existing;
            }
        }
        if (syntheticFactory == null) {
            return null;
        }
        return syntheticEntries.computeIfAbsent(id, syntheticFactory);
    }

    void reindex(String oldID, String newID, T entry) {
        Map<String, T> map = allEntries;
        if (map == null || newID == null || entry == null) {
            return;
        }
        if (oldID != null) {
            map.remove(oldID);
        }
        map.put(newID, entry);
    }

    void reset() {
        allEntries = null;
        entriesByPackage = null;
        syntheticEntries.clear();
    }

    private static <T extends CSVEntry> Map<String, T> flattenPackageEntries(Map<Path, List<T>> packageMap) {
        Map<String, T> local = new ConcurrentHashMap<>();
        if (packageMap != null) {
            for (List<T> list : packageMap.values()) {
                for (T entry : list) {
                    if (entry.getID() != null && !entry.getID().isBlank()) {
                        local.put(entry.getID(), entry);
                    }
                }
            }
        }
        return local;
    }
}
