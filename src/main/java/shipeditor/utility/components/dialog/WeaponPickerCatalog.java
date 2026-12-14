package shipeditor.utility.components.dialog;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import shipeditor.components.datafiles.entities.WeaponCSVEntry;
import shipeditor.components.viewer.entities.weapon.WeaponSlotPoint;
import shipeditor.persistence.SettingsManager;
import shipeditor.persistence.database.DatabaseQueryService;
import shipeditor.persistence.database.IndexedFile;
import shipeditor.representation.GameDataRepository;
import shipeditor.representation.weapon.WeaponEnums.WeaponSize;
import shipeditor.representation.weapon.WeaponEnums.WeaponType;
import shipeditor.utility.text.StringConstants;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Loads, indexes, and filters selectable weapons for {@link PickWeaponDialog} without Swing coupling.
 */
@SuppressFBWarnings({"EI_EXPOSE_REP", "EI_EXPOSE_REP2"})
final class WeaponPickerCatalog {

    record FilterCriteria(
            String searchQuery,
            String packageFilter,
            String typeFilter,
            String sizeFilter,
            boolean matchSlotOnly) {
    }

    private final List<WeaponCSVEntry> allIndexedWeapons;
    private final Map<WeaponCSVEntry, String> weaponPackageNameMap;
    private final Path shipPackage;

    WeaponPickerCatalog(List<WeaponCSVEntry> weapons,
                        Map<WeaponCSVEntry, String> packageNameMap,
                        Path shipPackage) {
        this.allIndexedWeapons = new ArrayList<>(weapons);
        this.weaponPackageNameMap = new HashMap<>(packageNameMap);
        this.shipPackage = shipPackage;
    }

    static WeaponPickerCatalog loadFromEnvironment(boolean excludeBuiltIns, Path shipPackage) {
        List<WeaponCSVEntry> weapons = new ArrayList<>();
        Map<WeaponCSVEntry, String> packageMap = new HashMap<>();

        Set<String> seenWeaponIds = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        GameDataRepository gameData = SettingsManager.getGameData();

        List<IndexedFile> dbWeaponFiles = DatabaseQueryService.getFilesByType(StringConstants.WEAPON_TYPE);
        Set<String> indexedSpecIds = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (dbWeaponFiles != null) {
            for (IndexedFile file : dbWeaponFiles) {
                if (file.getEntityId() != null && !file.getEntityId().isBlank()) {
                    indexedSpecIds.add(file.getEntityId());
                }
            }
        }

        if (gameData != null) {
            Map<String, WeaponCSVEntry> allMap = gameData.getAllWeaponEntries();
            if (allMap != null) {
                for (WeaponCSVEntry weapon : allMap.values()) {
                    String wid = weapon.getWeaponID();
                    if (wid != null && !wid.isBlank()
                            && (indexedSpecIds.isEmpty() || indexedSpecIds.contains(wid))
                            && (!excludeBuiltIns || !weapon.isBuiltIn())
                            && seenWeaponIds.add(wid)) {
                        weapons.add(weapon);
                        packageMap.put(weapon, DialogHelper.resolvePackageName(weapon.getPackageFolderPath()));
                    }
                }
            }
        }

        if (dbWeaponFiles != null && gameData != null) {
            for (int i = dbWeaponFiles.size() - 1; i >= 0; i--) {
                IndexedFile file = dbWeaponFiles.get(i);
                if (file.getEntityId() != null && !file.getEntityId().isBlank()
                        && !seenWeaponIds.contains(file.getEntityId())) {
                    WeaponCSVEntry entry = gameData.getOrCreateWeaponEntry(file);
                    if (entry != null && entry.getWeaponID() != null && !entry.getWeaponID().isBlank()
                            && (!excludeBuiltIns || !entry.isBuiltIn())
                            && seenWeaponIds.add(entry.getWeaponID())) {
                        weapons.add(entry);
                        packageMap.put(entry, DialogHelper.resolveModIdName(file.getModId()));
                    }
                }
            }
        }

        weapons.sort(Comparator.comparing(WeaponCSVEntry::getWeaponID, String.CASE_INSENSITIVE_ORDER));
        return new WeaponPickerCatalog(weapons, packageMap, shipPackage);
    }

    int getTotalCount() {
        return allIndexedWeapons.size();
    }

    String getPackageName(WeaponCSVEntry weapon, String fallback) {
        return weaponPackageNameMap.getOrDefault(weapon, fallback);
    }

    String[] buildPackageList() {
        Set<String> uniquePackages = new HashSet<>(weaponPackageNameMap.values());
        List<String> sortedPackages = new ArrayList<>(uniquePackages);
        sortedPackages.remove("Starsector Core");
        Collections.sort(sortedPackages, String.CASE_INSENSITIVE_ORDER);

        List<String> list = new ArrayList<>();
        list.add("All Indexed Mods (" + allIndexedWeapons.size() + " weapons)");
        list.add("Starsector Core");
        if (shipPackage != null) {
            String shipModName = DialogHelper.resolvePackageName(shipPackage);
            if (!"Starsector Core".equals(shipModName) && !list.contains(shipModName)) {
                list.add("Ship's Mod (" + shipModName + ")");
            }
        }
        list.addAll(sortedPackages);
        return list.toArray(new String[0]);
    }

    List<WeaponCSVEntry> filter(FilterCriteria criteria, WeaponSlotPoint slotPoint) {
        String filter = criteria.searchQuery() != null
                ? criteria.searchQuery().toLowerCase(Locale.ROOT).trim()
                : "";
        String selectedPackageFilter = criteria.packageFilter();
        String selectedType = criteria.typeFilter() != null ? criteria.typeFilter() : "All Types";
        String selectedSize = criteria.sizeFilter() != null ? criteria.sizeFilter() : "All Sizes";
        boolean matchSlot = criteria.matchSlotOnly();

        List<WeaponCSVEntry> matched = new ArrayList<>();
        for (WeaponCSVEntry weapon : allIndexedWeapons) {
            if (matchSlot && slotPoint != null && !WeaponType.isWeaponFitting(slotPoint, weapon)) {
                continue;
            }
            if (!matchesPackage(weapon, selectedPackageFilter)) {
                continue;
            }
            if (!"All Types".equals(selectedType)) {
                WeaponType type = weapon.getType();
                if (type == null || !type.getDisplayedName().equalsIgnoreCase(selectedType)) {
                    continue;
                }
            }
            if (!"All Sizes".equals(selectedSize)) {
                WeaponSize size = weapon.getSize();
                if (size == null || !size.getDisplayedName().equalsIgnoreCase(selectedSize)) {
                    continue;
                }
            }
            if (!filter.isEmpty()) {
                String id = weapon.getWeaponID() != null ? weapon.getWeaponID().toLowerCase(Locale.ROOT) : "";
                String name = weapon.toString().toLowerCase(Locale.ROOT);
                String pkg = weaponPackageNameMap.getOrDefault(weapon, "").toLowerCase(Locale.ROOT);
                if (!id.contains(filter) && !name.contains(filter) && !pkg.contains(filter)) {
                    continue;
                }
            }
            matched.add(weapon);
        }
        return matched;
    }

    private boolean matchesPackage(WeaponCSVEntry weapon, String selectedPackageFilter) {
        if (selectedPackageFilter == null || selectedPackageFilter.startsWith("All Indexed Mods")) {
            return true;
        }
        String weaponPkg = weaponPackageNameMap.getOrDefault(weapon, "");
        if ("Starsector Core".equals(selectedPackageFilter)) {
            return "Starsector Core".equals(weaponPkg);
        }
        if (selectedPackageFilter.startsWith("Ship's Mod")) {
            String shipPkgName = DialogHelper.resolvePackageName(shipPackage);
            return shipPkgName.equals(weaponPkg);
        }
        return selectedPackageFilter.equals(weaponPkg);
    }
}
