package shipeditor.parsing.saving;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.dataformat.csv.CsvMapper;
import com.fasterxml.jackson.dataformat.csv.CsvSchema;
import lombok.extern.log4j.Log4j2;
import shipeditor.components.datafiles.entities.CSVEntry;
import shipeditor.persistence.SettingsManager;
import shipeditor.utility.Errors;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JOptionPane;
import shipeditor.components.datafiles.entities.ShipCSVEntry;
import shipeditor.persistence.database.DatabaseQueryService;
import shipeditor.representation.GameDataRepository;
import shipeditor.utility.components.ToastManager;
import shipeditor.utility.text.StringConstants;

@Log4j2
public class SaveCSVAction {

    public static void prepareShipCsvFields(ShipCSVEntry entry) {
        Path path = entry.getTableFilePath();
        if (path == null) return;
        try {
            CsvSchema schema = getSchema(path, true);
            if (schema != null) {
                for (CsvSchema.Column column : schema) {
                    String name = stripBom(column.getName());
                    if (!"id".equalsIgnoreCase(name.trim())) entry.getRowData().putIfAbsent(name, "");
                }
            }
        } catch (IOException e) {
            log.error("Failed to load ship CSV columns for {}", path, e);
        }
    }

    public static void saveCSVEntry(CSVEntry entry) {
        if (entry == null || entry.getTableFilePath() == null) {
            return;
        }
        Path path = entry.getTableFilePath();
        String rowId = entry.getID();
        if (rowId == null || rowId.isBlank()) {
            ToastManager.show("Enter an ID before saving the CSV row", ToastManager.ToastLevel.WARNING);
            return;
        }
        GameDataRepository repository = SettingsManager.getGameData();

        try {
            boolean newShipTable = entry instanceof ShipCSVEntry && canInitializeShipTable(path);
            CsvSchema schema = getSchema(path, entry instanceof ShipCSVEntry);
            List<Map<String, String>> rawData = newShipTable ? List.of() : repository.getRawCSVDataForPath(path);
            if (rawData == null || schema == null || !hasIdColumn(schema)) {
                log.error("Cannot save CSV because the rows or columns could not be read for {}", path);
                ToastManager.show("Could not read CSV columns for " + path.getFileName(), ToastManager.ToastLevel.WARNING);
                return;
            }
            List<Map<String, String>> updatedRows = updateRows(rawData, entry, rowId);
            Path fileName = path.getFileName();
            if (fileName != null
                    && StringConstants.SHIP_DATA_CSV.equalsIgnoreCase(fileName.toString())
                    && !confirmShipRows(updatedRows)) {
                return;
            }

            writeTable(path, schema, updatedRows);
            repository.putCachedCSVData(path, updatedRows, schema);
            DatabaseQueryService.clearCsvCache();
            var layerManager = shipeditor.utility.overseers.StaticController.getLayerManager();
            if (layerManager != null) layerManager.markCsvSaved(entry);
            log.info("Saved CSV to {}", path);
            ToastManager.show("Saved " + path.getFileName(), ToastManager.ToastLevel.SUCCESS);
        } catch (IOException e) {
            log.error("Failed to save CSV to {}", path, e);
            Errors.printToStream(e);
            ToastManager.show("Could not save " + path.getFileName(), ToastManager.ToastLevel.WARNING);
        }
    }

    private static CsvSchema getSchema(Path path, boolean shipEntry) throws IOException {
        Path schemaPath = path;
        if (shipEntry && canInitializeShipTable(path)) {
            Path coreFolder = SettingsManager.getCoreFolderPath();
            if (coreFolder == null) return null;
            schemaPath = coreFolder.resolve(ShipCSVEntry.TABLE_PATH_IN_PACKAGE);
        }
        return (CsvSchema) SettingsManager.getGameData().getCsvSchemaForPath(schemaPath);
    }

    private static boolean canInitializeShipTable(Path path) throws IOException {
        Path fileName = path.getFileName();
        return fileName != null
                && StringConstants.SHIP_DATA_CSV.equalsIgnoreCase(fileName.toString())
                && (Files.notExists(path) || (Files.isRegularFile(path) && Files.size(path) == 0));
    }

    private static boolean hasIdColumn(CsvSchema schema) {
        for (CsvSchema.Column column : schema) {
            if ("id".equalsIgnoreCase(stripBom(column.getName()).trim())) return true;
        }
        return false;
    }

    private static List<Map<String, String>> updateRows(List<Map<String, String>> rows, CSVEntry entry, String rowId) {
        List<Map<String, String>> updated = new ArrayList<>(rows);
        Map<String, String> existing = findActiveRow(rows, rowId);
        Map<String, String> row = existing != null ? new LinkedHashMap<>(existing) : new LinkedHashMap<>();
        row.putAll(entry.getRowData());
        row.put(findRowIdKey(row), rowId);
        if (existing != null) {
            updated.set(rows.indexOf(existing), row);
        } else {
            updated.add(row);
        }
        return updated;
    }

    private static boolean confirmShipRows(List<Map<String, String>> rows) {
        String warning = getValidationWarningMessage(rows);
        if (warning == null) return true;
        return JOptionPane.showConfirmDialog(Errors.resolveDialogOwner(), warning, "CSV Validation Failed",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    private static void writeTable(Path path, CsvSchema schema, List<Map<String, String>> rows) throws IOException {
        CsvSchema outputSchema = schema.withHeader();
        CsvMapper mapper = new CsvMapper();
        SimpleModule module = new SimpleModule();
        @SuppressWarnings("unchecked")
        Class<Map<?, ?>> mapClass = (Class<Map<?, ?>>) (Class<?>) Map.class;
        module.addSerializer(mapClass, new JsonSerializer<Map<?, ?>>() {
            @Override
            public void serialize(Map<?, ?> row, JsonGenerator gen, SerializerProvider serializers) throws IOException {
                gen.writeStartObject();
                for (CsvSchema.Column column : outputSchema) {
                    String name = column.getName();
                    Object value = row.containsKey(name) ? row.get(name) : row.get(stripBom(name));
                    if (value == null && "id".equalsIgnoreCase(stripBom(name).trim())) {
                        value = row.get("id");
                    }
                    gen.writeStringField(name, value != null ? value.toString() : "");
                }
                gen.writeEndObject();
            }
        });
        mapper.registerModule(module);

        Path absolutePath = path.toAbsolutePath();
        Path directory = absolutePath.getParent();
        Path fileName = absolutePath.getFileName();
        if (directory == null || fileName == null) {
            throw new IOException("Cannot determine target directory or filename for " + absolutePath);
        }
        Files.createDirectories(directory);
        Path tempPath = Files.createTempFile(directory, fileName.toString(), ".tmp");
        log.debug("Writing {} CSV rows to {}", rows.size(), path);
        try {
            mapper.writer(outputSchema).writeValue(tempPath.toFile(), rows);
            try {
                Files.move(tempPath, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tempPath, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            try {
                Files.deleteIfExists(tempPath);
            } catch (IOException e) {
                log.warn("Could not remove temporary CSV file {}", tempPath, e);
            }
        }
    }

    static Map<String, String> findActiveRow(List<Map<String, String>> rows, String id) {
        if (rows == null || id == null) return null;
        for (Map<String, String> row : rows) {
            if (!isActiveDataRow(row)) continue;
            String rowId = findRowId(row);
            if (rowId.trim().equalsIgnoreCase(id.trim())) return row;
        }
        return null;
    }

    public static String getValidationWarningMessage(List<Map<String, String>> rawData) {
        return getValidationWarningMessage(rawData, id -> GameDataRepository.retrieveSpecByID(id) != null);
    }

    static String getValidationWarningMessage(List<Map<String, String>> rawData,
                                              java.util.function.Predicate<String> hullExists) {
        Set<String> seenIds = new HashSet<>();
        Set<String> duplicateIds = new HashSet<>();
        Set<String> missingHullIds = new HashSet<>();

        if (rawData == null || rawData.isEmpty()) return null;

        for (Map<String, String> row : rawData) {
            if (!isActiveDataRow(row)) continue;
            String rowIdValue = findRowId(row);
            if (rowIdValue != null && !rowIdValue.trim().isEmpty()) {
                String cleanId = rowIdValue.trim();
                if (!seenIds.add(cleanId)) {
                    duplicateIds.add(cleanId);
                }
                if (!hullExists.test(cleanId)) {
                    missingHullIds.add(cleanId);
                }
            }
        }

        if (!duplicateIds.isEmpty() || !missingHullIds.isEmpty()) {
            StringBuilder warningMsg = new StringBuilder();
            warningMsg.append("WARNING: Saving this ship_data.csv may cause the game to crash on startup!\n\n");
            if (!missingHullIds.isEmpty()) {
                warningMsg.append("The following hull IDs do not have a corresponding .ship file:\n");
                int count = 0;
                for (String id : missingHullIds) {
                    if (count++ < 10) warningMsg.append("- ").append(id).append("\n");
                    else {
                        warningMsg.append("... and ").append(missingHullIds.size() - 10).append(" more.\n");
                        break;
                    }
                }
                warningMsg.append("\n");
            }
            if (!duplicateIds.isEmpty()) {
                warningMsg.append("The following hull IDs are duplicated in the CSV:\n");
                int count = 0;
                for (String id : duplicateIds) {
                    if (count++ < 10) warningMsg.append("- ").append(id).append("\n");
                    else {
                        warningMsg.append("... and ").append(duplicateIds.size() - 10).append(" more.\n");
                        break;
                    }
                }
                warningMsg.append("\n");
            }
            warningMsg.append("Do you want to save anyway?");
            return warningMsg.toString();
        }
        return null;
    }

    static boolean isActiveDataRow(Map<String, String> row) {
        String id = findRowId(row);
        if (id == null || id.isBlank() || id.trim().startsWith("#")) return false;
        String name = null;
        for (Map.Entry<String, String> cell : row.entrySet()) {
            if (cell.getKey() != null && stripBom(cell.getKey()).trim().equalsIgnoreCase("name")) {
                name = cell.getValue();
                break;
            }
        }
        if (name != null && name.stripLeading().startsWith("#")) return false;
        return !(id.trim().equalsIgnoreCase("id") && name != null && name.trim().equalsIgnoreCase("name"));
    }

    public static String findRowId(Map<String, String> row) {
        if (row == null) return null;
        for (Map.Entry<String, String> cell : row.entrySet()) {
            if (cell.getKey() == null) continue;
            if ("id".equalsIgnoreCase(stripBom(cell.getKey()).trim())) {
                return cell.getValue();
            }
        }
        return null;
    }

    public static String findRowIdKey(Map<String, String> row) {
        if (row == null) return "id";
        for (String key : row.keySet()) {
            if ("id".equalsIgnoreCase(stripBom(key).trim())) {
                return key;
            }
        }
        return "id";
    }

    private static String stripBom(String name) {
        return name.replace("\uFEFF", "").replace("\u00EF\u00BB\u00BF", "");
    }
}
