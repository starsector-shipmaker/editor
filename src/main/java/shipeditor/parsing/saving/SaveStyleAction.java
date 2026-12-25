package shipeditor.parsing.saving;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.log4j.Log4j2;
import shipeditor.components.viewer.layers.LayerManager;
import shipeditor.parsing.FileUtilities;
import shipeditor.parsing.JsonProcessor;
import shipeditor.representation.ship.EngineStyle;
import shipeditor.representation.ship.HullStyle;
import shipeditor.utility.Errors;
import shipeditor.utility.components.ToastManager;
import shipeditor.utility.overseers.StaticController;

import javax.swing.JOptionPane;
import java.awt.Color;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Patches edited colors into hull and engine style JSON files while preserving all unrecognized mod properties.
 */
@Log4j2
public final class SaveStyleAction {

    private SaveStyleAction() {
    }

    public static boolean saveDirtyStyles(List<Object> dirtyStyles) {
        if (dirtyStyles == null || dirtyStyles.isEmpty()) {
            return true;
        }
        Map<Path, List<Object>> byPath = new LinkedHashMap<>();
        for (Object style : dirtyStyles) {
            Path path = resolvePath(style);
            if (path == null) {
                ToastManager.show("Cannot save style: source file path is unknown", ToastManager.ToastLevel.WARNING);
                return false;
            }
            byPath.computeIfAbsent(path.toAbsolutePath().normalize(), ignored -> new ArrayList<>()).add(style);
        }

        LayerManager layerManager = StaticController.getLayerManager();
        for (Map.Entry<Path, List<Object>> entry : byPath.entrySet()) {
            Path filePath = entry.getKey();
            try {
                patchStyleFile(filePath, entry.getValue());
                if (layerManager != null) {
                    for (Object savedStyle : entry.getValue()) {
                        layerManager.markStyleSaved(savedStyle);
                    }
                }
                ToastManager.show("Saved " + filePath.getFileName(), ToastManager.ToastLevel.SUCCESS);
            } catch (IOException e) {
                log.error("Failed to save style file {}", filePath, e);
                if (!java.awt.GraphicsEnvironment.isHeadless()) {
                    JOptionPane.showMessageDialog(Errors.resolveDialogOwner(),
                            "Could not save style file: " + filePath,
                            "File saving error",
                            JOptionPane.ERROR_MESSAGE);
                }
                return false;
            }
        }
        return true;
    }

    private static Path resolvePath(Object style) {
        if (style instanceof HullStyle hullStyle) {
            return hullStyle.getFilePath();
        } else if (style instanceof EngineStyle engineStyle) {
            return engineStyle.getFilePath();
        }
        return null;
    }

    private static void patchStyleFile(Path filePath, List<Object> styles) throws IOException {
        if (!Files.isRegularFile(filePath)) {
            throw new IOException("Style file does not exist on disk: " + filePath);
        }
        ObjectMapper mapper = FileUtilities.getConfigured();
        String cleaned = JsonProcessor.straightenMalformed(filePath.toFile());
        if (cleaned == null || cleaned.isBlank()) {
            throw new IOException("Could not read JSON from style file: " + filePath);
        }
        JsonNode rootNode = mapper.readTree(cleaned);
        if (!(rootNode instanceof ObjectNode root)) {
            throw new IOException("Style file root is not a JSON object: " + filePath);
        }

        log.debug("Patching {} modified style entry/entries in {}", styles.size(), filePath);
        for (Object style : styles) {
            if (style instanceof HullStyle hullStyle) {
                ObjectNode styleNode = findOrCreateStyleNode(root, hullStyle.getHullStyleID());
                writeColorProperty(styleNode, "shieldRingColor", hullStyle.getShieldRingColor());
                writeColorProperty(styleNode, "shieldInnerColor", hullStyle.getShieldInnerColor());
            } else if (style instanceof EngineStyle engineStyle) {
                ObjectNode styleNode = findOrCreateStyleNode(root, engineStyle.getEngineStyleID());
                writeColorProperty(styleNode, "engineColor", engineStyle.getEngineColor());
                writeColorProperty(styleNode, "contrailColor", engineStyle.getContrailColor());
            }
        }

        Path parent = filePath.getParent();
        if (parent == null) {
            throw new IOException("Cannot determine directory for " + filePath);
        }
        Files.createDirectories(parent);
        Path tempPath = Files.createTempFile(parent, ".style-save-", ".tmp");
        try {
            mapper.writerWithDefaultPrettyPrinter().writeValue(tempPath.toFile(), root);
            try {
                Files.move(tempPath, filePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tempPath, filePath, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tempPath);
        }
    }

    private static ObjectNode findOrCreateStyleNode(ObjectNode root, String styleId) {
        JsonNode existing = root.get(styleId);
        if (existing instanceof ObjectNode obj) {
            return obj;
        }
        ObjectNode created = root.objectNode();
        root.set(styleId, created);
        return created;
    }

    private static void writeColorProperty(ObjectNode node, String key, Color color) {
        if (color == null) {
            node.remove(key);
            return;
        }
        ArrayNode array = node.putArray(key);
        array.add(color.getRed());
        array.add(color.getGreen());
        array.add(color.getBlue());
        array.add(color.getAlpha());
    }
}
