package shipeditor.components.datafiles.entities;

import shipeditor.utility.text.StringManager;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;
import shipeditor.parsing.loading.FileLoading;
import shipeditor.persistence.SettingsManager;
import shipeditor.representation.*;
import shipeditor.representation.RepresentationEnums.HullSize;
import shipeditor.representation.ship.ShipSpecFile;
import shipeditor.representation.ship.VariantFile;
import shipeditor.utility.Utility;
import shipeditor.utility.components.ComponentUtilities;
import shipeditor.utility.graphics.Sprite;
import shipeditor.utility.text.StringConstants;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import java.awt.Image;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Log4j2
@Getter
@SuppressFBWarnings({ "EI_EXPOSE_REP", "EI_EXPOSE_REP2", "MS_EXPOSE_REP" })
public class WingCSVEntry implements OrdnancedCSVEntry {

    private final Map<String, String> rowData;

    private final Path packageFolderPath;

    private final Path tableFilePath;

    private String wingID;

    @Setter
    private volatile String displayedName;

    @Getter
    private volatile ShipSpecFile wingMemberSpec;

    private volatile Sprite memberSprite;

    public WingCSVEntry(Map<String, String> row, Path folder, Path tablePath) {
        this.rowData = row;
        packageFolderPath = folder;
        this.tableFilePath = tablePath;
        wingID = this.rowData.get("id");
    }

    @Override
    public String getID() {
        return wingID;
    }

    public void setWingID(String newID) {
        this.wingID = newID;
        this.rowData.put("id", newID);
    }

    @Override
    public String toString() {
        String name = rowData != null ? rowData.get(StringConstants.ID) : wingID;
        if (name == null || name.isEmpty()) {
            name = StringManager.getString("UNTITLED");
        }
        return name;
    }

    public VariantFile retrieveMemberVariant() {
        if (rowData == null) return null;
        String variantID = rowData.get(StringConstants.VARIANT);
        if (variantID == null) return null;
        var gameData = SettingsManager.getGameData();
        if (gameData == null) return null;
        var allVariants = gameData.getAllVariants();
        if (allVariants == null) return null;
        return allVariants.get(variantID);
    }

    @Override
    public String getMultilineTooltip() {
        String entryID = "Wing ID: " + this.getWingID();
        return Utility.getWithLinebreaks(entryID);
    }

    private ShipSpecFile retrieveSpec() {
        VariantFile variantFile = retrieveMemberVariant();
        if (variantFile == null) {
            return null;
        }

        String hullID = variantFile.getHullId();
        ShipSpecFile desiredSpec = GameDataRepository.retrieveSpecByID(hullID);

        this.wingMemberSpec = desiredSpec;
        return desiredSpec;
    }

    private Sprite getWingMemberSprite() {
        if (this.memberSprite != null) {
            return this.memberSprite;
        }

        ShipSpecFile specFile;
        if (this.wingMemberSpec == null) {
            specFile = this.retrieveSpec();
        } else {
            specFile = this.wingMemberSpec;
        }

        if (specFile != null) {
            String spriteName = specFile.getSpriteName();
            if (spriteName == null || spriteName.isEmpty()) {
                log.warn("Wing member sprite loading warning: spriteName is null or empty for: " + this.wingID);
                return null;
            }
            Path of = Path.of(spriteName);
            File spriteFile = FileLoading.fetchDataFile(of, packageFolderPath);
            Sprite result = FileLoading.loadSprite(spriteFile);
            this.memberSprite = result;
            return result;
        } else {
            log.warn("Wing member sprite loading failed, specFile is null for: " + this.wingID);
            return null;
        }
    }

    /**
     * @param size irrelevant, should be null.
     */
    @Override
    public int getOrdnanceCost(HullSize size) {
        String tableValue = this.rowData.get("op cost");
        return Utility.parseIntegerOrDefault(tableValue, 0);
    }

    @Override
    public String getEntryName() {
        if (this.displayedName != null && !this.displayedName.isBlank()) {
            return this.displayedName;
        }

        ShipSpecFile specFile;
        if (this.wingMemberSpec == null) {
            specFile = this.retrieveSpec();
        } else {
            specFile = this.wingMemberSpec;
        }

        String result = null;
        VariantFile variant = this.retrieveMemberVariant();

        if (variant != null && variant.getShipHullId() != null) {
            ShipCSVEntry entry = GameDataRepository.retrieveShipCSVEntryByID(variant.getShipHullId());
            if (entry != null) {
                result = entry.getShipName();
                if (result == null || result.isBlank()) {
                    result = entry.toString();
                }
            }
            if ((result == null || result.isBlank()) && specFile != null) {
                result = specFile.getHullName();
            }
            if (result == null || result.isBlank()) {
                result = variant.getShipHullId();
            }

            String drone = "Drone";
            String displayName = variant.getDisplayName();
            if (displayName != null && !displayName.isBlank()) {
                if (result != null && !result.isBlank() && !(result.endsWith(drone) && displayName.equals(drone))) {
                    if (!result.endsWith(displayName)) {
                        result = result + " " + displayName;
                    }
                } else if (result == null || result.isBlank()) {
                    result = displayName;
                }
            }
        }

        if (result == null || result.isBlank()) {
            if (specFile != null && specFile.getHullName() != null && !specFile.getHullName().isBlank()) {
                result = specFile.getHullName();
            }
        }

        if (result == null || result.isBlank()) {
            result = this.getWingID();
        }

        if (result == null || result.isBlank()) {
            result = StringManager.getString("UNTITLED");
        }

        this.setDisplayedName(result);
        return result;
    }

    @Override
    public JLabel getIconLabel() {
        return getIconLabel(32);
    }

    @Getter(lombok.AccessLevel.NONE)
    private final Map<Integer, ImageIcon> cachedIconsBySize = new ConcurrentHashMap<>();
    private volatile boolean iconLoadAttempted;
    @Getter(lombok.AccessLevel.NONE)
    private final AtomicBoolean iconLoading = new AtomicBoolean(false);
    @Getter(lombok.AccessLevel.NONE)
    private final List<Runnable> pendingIconCallbacks = new ArrayList<>();
    @Getter(lombok.AccessLevel.NONE)
    private final AtomicBoolean nameLoading = new AtomicBoolean(false);
    @Getter(lombok.AccessLevel.NONE)
    private final List<Runnable> pendingNameCallbacks = new ArrayList<>();

    public ImageIcon getCachedIcon(int maxSize) {
        ImageIcon existing = cachedIconsBySize.get(maxSize);
        if (existing != null) {
            return existing;
        }
        if (iconLoadAttempted && memberSprite != null && memberSprite.getImage() != null) {
            Image resized = ComponentUtilities.resizeImageToSquareLimit(memberSprite.getImage(), maxSize);
            ImageIcon created = new ImageIcon(resized);
            cachedIconsBySize.put(maxSize, created);
            return created;
        }
        return null;
    }

    public boolean hasAttemptedIconLoad() {
        return iconLoadAttempted;
    }

    public void preloadEntryNameAsync(Runnable onLoaded) {
        if (displayedName != null && !displayedName.isBlank()) {
            return;
        }
        synchronized (pendingNameCallbacks) {
            if (onLoaded != null) {
                pendingNameCallbacks.add(onLoaded);
            }
        }
        if (!nameLoading.compareAndSet(false, true)) {
            return;
        }
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            try {
                getEntryName();
            } catch (Throwable ex) {
                log.debug("Failed to preload wing name for {}", this.wingID, ex);
            } finally {
                nameLoading.set(false);
                javax.swing.SwingUtilities.invokeLater(() -> {
                    List<Runnable> callbacks;
                    synchronized (pendingNameCallbacks) {
                        callbacks = new ArrayList<>(pendingNameCallbacks);
                        pendingNameCallbacks.clear();
                    }
                    for (Runnable callback : callbacks) {
                        callback.run();
                    }
                });
            }
        });
    }

    public void preloadIconAsync(int maxSize, Runnable onLoaded) {
        if (cachedIconsBySize.containsKey(maxSize) || iconLoadAttempted) {
            if (onLoaded != null) {
                javax.swing.SwingUtilities.invokeLater(onLoaded);
            }
            return;
        }
        var gameData = SettingsManager.getGameData();
        if (gameData == null || !gameData.isShipDataLoaded()) {
            return;
        }
        synchronized (pendingIconCallbacks) {
            if (onLoaded != null) {
                pendingIconCallbacks.add(onLoaded);
            }
        }
        if (!iconLoading.compareAndSet(false, true)) {
            return;
        }
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            try {
                Sprite sprite = this.getWingMemberSprite();
                ImageIcon created = null;
                if (sprite != null && sprite.getImage() != null) {
                    Image resized = ComponentUtilities.resizeImageToSquareLimit(sprite.getImage(), maxSize);
                    created = new ImageIcon(resized);
                }
                ImageIcon finalIcon = created;
                javax.swing.SwingUtilities.invokeLater(() -> {
                    if (finalIcon != null) {
                        cachedIconsBySize.put(maxSize, finalIcon);
                    }
                    iconLoadAttempted = true;
                    notifyPendingIconCallbacks();
                });
            } catch (Throwable ex) {
                log.error("Failed to load wing icon for: {}", this.wingID, ex);
                javax.swing.SwingUtilities.invokeLater(() -> {
                    iconLoadAttempted = true;
                    notifyPendingIconCallbacks();
                });
            } finally {
                iconLoading.set(false);
            }
        });
    }

    private void notifyPendingIconCallbacks() {
        List<Runnable> callbacks;
        synchronized (pendingIconCallbacks) {
            callbacks = new ArrayList<>(pendingIconCallbacks);
            pendingIconCallbacks.clear();
        }
        for (Runnable callback : callbacks) {
            callback.run();
        }
    }

    @Override
    public JLabel getIconLabel(int maxSize) {
        ImageIcon existing = getCachedIcon(maxSize);
        if (existing != null) {
            String tooltip = this.memberSprite != null ? Utility.getTooltipForSprite(this.memberSprite) : null;
            JLabel label = new JLabel(existing);
            if (tooltip != null && !tooltip.isEmpty()) {
                label.setToolTipText(tooltip);
            }
            return label;
        }
        if (iconLoadAttempted) {
            return new JLabel(StringManager.getString("EMPTY_STRING_1"));
        }
        JLabel label = new JLabel(StringManager.getString("EMPTY_STRING"));
        preloadIconAsync(maxSize, () -> {
            ImageIcon loaded = getCachedIcon(maxSize);
            if (loaded != null) {
                label.setIcon(loaded);
                label.setText(null);
                if (this.memberSprite != null) {
                    String tooltip = Utility.getTooltipForSprite(this.memberSprite);
                    if (tooltip != null && !tooltip.isEmpty()) {
                        label.setToolTipText(tooltip);
                    }
                }
            } else {
                label.setText(StringManager.getString("EMPTY_STRING_1"));
            }
        });
        return label;
    }

}
