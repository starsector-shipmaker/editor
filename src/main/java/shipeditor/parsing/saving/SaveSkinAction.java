package shipeditor.parsing.saving;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.log4j.Log4j2;
import shipeditor.components.datafiles.entities.HullmodCSVEntry;
import shipeditor.components.datafiles.entities.WingCSVEntry;
import shipeditor.components.datafiles.entities.WeaponCSVEntry;
import shipeditor.components.datafiles.entities.ShipCSVEntry;
import shipeditor.components.viewer.entities.engine.EngineDataOverride;
import shipeditor.components.viewer.entities.weapon.WeaponSlotOverride;
import shipeditor.components.viewer.layers.ship.data.ShipSkin;
import shipeditor.parsing.FileUtilities;
import shipeditor.parsing.JsonProcessor;
import shipeditor.parsing.loading.JsonSpecLoader;
import shipeditor.persistence.SettingsManager;
import shipeditor.representation.GameDataRepository;
import shipeditor.representation.ship.SkinSpecFile;
import shipeditor.utility.text.StringConstants;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Saves the editable skin overrides while preserving other mod data. */
@Log4j2
public final class SaveSkinAction {
    private SaveSkinAction() {
    }

    public static boolean saveSkin(ShipSkin skin) {
        if (skin == null || skin.isBase()) return false;
        Path target = skin.getSkinFilePath();
        if (target == null) {
            JFileChooser chooser = FileUtilities.getHullFileChooser();
            chooser.setFileFilter(new FileNameExtensionFilter("Skin files (*.skin)", "skin"));
            chooser.setSelectedFile(new java.io.File(chooser.getCurrentDirectory(), skin.getSkinHullId() + ".skin"));
            if (chooser.showSaveDialog(shipeditor.PrimaryWindow.getInstance()) != JFileChooser.APPROVE_OPTION) return false;
            target = FileUtilities.ensureFileExtension(chooser, "skin").toPath();
        }
        try {
            writeSkin(target, skin);
            skin.setSkinFilePath(target);
            SkinSpecFile saved = JsonSpecLoader.loadSkinFile(target.toFile());
            if (saved != null) {
                saved.setContainingPackage(skin.getContainingPackage());
                ShipCSVEntry entry = GameDataRepository.retrieveShipCSVEntryByID(skin.getBaseHullId());
                if (entry != null) {
                    entry.getSkins().put(saved.getSkinHullId(), saved);
                    SkinSpecFile selected = entry.getActiveSkinSpecFile();
                    if (selected != null && java.util.Objects.equals(selected.getSkinHullId(), saved.getSkinHullId())) {
                        entry.setActiveSkinSpecFile(saved);
                    }
                }
            }
            SaveActionUtilities.indexSavedFile(target, StringConstants.SKIN_TYPE,
                    shipeditor.representation.DocumentChangeManager.DocumentType.SKIN, skin);
            log.info("Saved skin to {}", target);
            return true;
        } catch (IOException e) {
            log.error("Could not save skin to {}", target, e);
            JOptionPane.showMessageDialog(shipeditor.PrimaryWindow.getInstance(), "Could not save skin: " + target,
                    "File saving error", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    static void writeSkin(Path target, ShipSkin skin) throws IOException {
        ObjectMapper mapper = FileUtilities.getConfigured();
        ObjectNode root;
        if (Files.exists(target)) {
            String input = Files.readString(target, StandardCharsets.UTF_8);
            JsonNode parsed = mapper.readTree(JsonProcessor.straightenMalformedText(input));
            if (!(parsed instanceof ObjectNode object)) throw new IOException("Skin file is not a JSON object: " + target);
            root = object;
        } else {
            root = mapper.createObjectNode();
            putString(root, "baseHullId", skin.getBaseHullId());
            putString(root, "skinHullId", skin.getSkinHullId());
        }
        putString(root, "hullName", skin.getHullName());
        putList(root, "removeWeaponSlots", skin.getRemoveWeaponSlots(), Function.identity());
        putList(root, "removeEngineSlots", skin.getRemoveEngineSlots(), Function.identity());
        putList(root, "removeBuiltInWeapons", skin.getRemoveBuiltInWeapons(), Function.identity());
        putResolvedIds(root, "removeBuiltInMods", skin.getRemoveBuiltInMods(), HullmodCSVEntry::getID, true);
        putResolvedIds(root, "removeBuiltInWings", skin.getRemoveBuiltInWings(), WingCSVEntry::getID, false);
        putResolvedIds(root, "builtInMods", skin.getBuiltInMods(), HullmodCSVEntry::getID, true);
        putResolvedIds(root, "builtInWings", skin.getBuiltInWings(), WingCSVEntry::getID, false);
        updateBuiltInWeapons(root, skin.getBuiltInWeapons());
        updateWeaponChanges(root, skin.getWeaponSlotChanges());
        updateEngineChanges(root, skin.getEngineSlotChanges());

        Path absolute = target.toAbsolutePath();
        Path parent = absolute.getParent();
        if (parent == null) {
            throw new IOException("Cannot determine parent directory for " + absolute);
        }
        Files.createDirectories(parent);
        Path temporary = Files.createTempFile(parent, ".skin-save-", ".tmp");
        try {
            mapper.writerWithDefaultPrettyPrinter().writeValue(temporary.toFile(), root);
            try {
                Files.move(temporary, absolute, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, absolute, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void updateBuiltInWeapons(ObjectNode root, Map<String, WeaponCSVEntry> weapons) {
        ObjectNode old = root.path("builtInWeapons") instanceof ObjectNode object ? object : root.objectNode();
        ObjectNode updated = root.objectNode();
        GameDataRepository data = SettingsManager.getGameData();
        old.fields().forEachRemaining(entry -> {
            String id = entry.getValue().asText();
            if (data == null || !data.getAllWeaponEntries().containsKey(id)) {
                updated.set(entry.getKey(), entry.getValue());
            }
        });
        if (weapons != null) {
            weapons.forEach((slot, weapon) -> {
                if (weapon != null) updated.put(slot, weapon.getWeaponID());
            });
        }
        if (!updated.isEmpty() || root.has("builtInWeapons")) root.set("builtInWeapons", updated);
    }

    private static void putString(ObjectNode node, String key, String value) {
        if (value == null) node.remove(key); else node.put(key, value);
    }

    private static <T> void putList(ObjectNode root, String key, List<T> values, Function<T, ?> convert) {
        if (values == null || values.isEmpty()) {
            if (root.has(key)) root.putArray(key);
            return;
        }
        ArrayNode array = root.putArray(key);
        for (T value : values) array.addPOJO(convert.apply(value));
    }

    private static <T> void putResolvedIds(ObjectNode root, String key, List<T> values,
                                            Function<T, String> id, boolean hullmods) {
        JsonNode old = root.path(key).deepCopy();
        putList(root, key, values, id);
        GameDataRepository data = SettingsManager.getGameData();
        if (old.isArray()) {
            for (JsonNode item : old) {
                String text = item.asText();
                boolean resolved = data != null && (hullmods ? data.getAllHullmodEntries().containsKey(text)
                        : data.getAllWingEntries().containsKey(text));
                if (!resolved) {
                    ArrayNode array = root.withArray(key);
                    boolean present = false;
                    for (JsonNode current : array) if (text.equals(current.asText())) present = true;
                    if (!present) array.add(text);
                }
            }
        }
    }

    private static void updateWeaponChanges(ObjectNode root, Map<String, WeaponSlotOverride> changes) {
        ObjectNode old = root.path("weaponSlotChanges") instanceof ObjectNode object ? object : root.objectNode();
        if (changes == null || changes.isEmpty()) {
            if (root.has("weaponSlotChanges")) root.putObject("weaponSlotChanges");
            return;
        }
        ObjectNode updated = root.objectNode();
        changes.forEach((id, value) -> {
            ObjectNode slot = old.path(id) instanceof ObjectNode object ? object.deepCopy() : root.objectNode();
            if (value.getWeaponType() != null) slot.put("type", value.getWeaponType().getId());
            if (value.getWeaponSize() != null) slot.put("size", value.getWeaponSize().getId());
            if (value.getWeaponMount() != null) slot.put("mount", value.getWeaponMount().getId());
            putNumber(slot, "angle", value.getBoxedAngle());
            putNumber(slot, "arc", value.getBoxedArc());
            putNumber(slot, "renderOrderMod", value.getRenderOrderModBoxed());
            updated.set(id, slot);
        });
        root.set("weaponSlotChanges", updated);
    }

    private static void updateEngineChanges(ObjectNode root, Map<Integer, EngineDataOverride> changes) {
        ObjectNode old = root.path("engineSlotChanges") instanceof ObjectNode object ? object : root.objectNode();
        if (changes == null || changes.isEmpty()) {
            if (root.has("engineSlotChanges")) root.putObject("engineSlotChanges");
            return;
        }
        ObjectNode updated = root.objectNode();
        changes.forEach((id, value) -> {
            String key = id.toString();
            ObjectNode slot = old.path(key) instanceof ObjectNode object ? object.deepCopy() : root.objectNode();
            putNumber(slot, "angle", value.getAngle());
            putNumber(slot, "width", value.getWidth());
            putNumber(slot, "length", value.getLength());
            putString(slot, "style", value.getStyleID());
            updated.set(key, slot);
        });
        root.set("engineSlotChanges", updated);
    }

    private static void putNumber(ObjectNode node, String key, Number value) {
        if (value == null) node.remove(key);
        else if (value instanceof Integer integer) node.put(key, integer);
        else node.put(key, value.doubleValue());
    }
}
