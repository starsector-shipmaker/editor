package shipeditor.utility.components.dialog;

import org.junit.jupiter.api.Test;
import shipeditor.components.datafiles.entities.WeaponCSVEntry;
import shipeditor.representation.weapon.WeaponEnums.WeaponType;
import shipeditor.representation.weapon.WeaponSpecFile;
import shipeditor.utility.text.StringConstants;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WeaponPickerCatalogTest {

    private static WeaponCSVEntry createWeapon(String id, String name) {
        Map<String, String> row = new HashMap<>();
        row.put(StringConstants.ID, id);
        row.put(StringConstants.NAME, name);
        return new WeaponCSVEntry(row, Path.of("core"), null);
    }

    @Test
    void filtersBySearchQueryAndPackage() {
        WeaponCSVEntry pulse = createWeapon("pulselaser", "Pulse Laser");
        WeaponCSVEntry rail = createWeapon("railgun", "Railgun");
        WeaponCSVEntry custom = createWeapon("mod_beam", "Custom Beam");

        Map<WeaponCSVEntry, String> pkgMap = new HashMap<>();
        pkgMap.put(pulse, "Starsector Core");
        pkgMap.put(rail, "Starsector Core");
        pkgMap.put(custom, "Example Mod");

        WeaponPickerCatalog catalog = new WeaponPickerCatalog(List.of(pulse, rail, custom), pkgMap, null);

        List<WeaponCSVEntry> byQuery = catalog.filter(
                new WeaponPickerCatalog.FilterCriteria("rail", null, "All Types", "All Sizes", false), null);
        assertEquals(List.of(rail), byQuery);

        List<WeaponCSVEntry> byCore = catalog.filter(
                new WeaponPickerCatalog.FilterCriteria("", "Starsector Core", "All Types", "All Sizes", false), null);
        assertEquals(2, byCore.size());
        assertTrue(byCore.contains(pulse));
        assertTrue(byCore.contains(rail));

        List<WeaponCSVEntry> byMod = catalog.filter(
                new WeaponPickerCatalog.FilterCriteria("", "Example Mod", "All Types", "All Sizes", false), null);
        assertEquals(List.of(custom), byMod);
    }

    @Test
    void buildsPackageDropdownWithCoreFirstAndSortedMods() {
        WeaponCSVEntry core = createWeapon("vulcan", "Vulcan");
        WeaponCSVEntry modZ = createWeapon("z_gun", "Z Gun");
        WeaponCSVEntry modA = createWeapon("a_gun", "A Gun");

        Map<WeaponCSVEntry, String> pkgMap = new HashMap<>();
        pkgMap.put(core, "Starsector Core");
        pkgMap.put(modZ, "Zeta Mod");
        pkgMap.put(modA, "Alpha Mod");

        WeaponPickerCatalog catalog = new WeaponPickerCatalog(List.of(core, modZ, modA), pkgMap, null);
        String[] options = catalog.buildPackageList();

        assertEquals(4, options.length);
        assertEquals("All Indexed Mods (3 weapons)", options[0]);
        assertEquals("Starsector Core", options[1]);
        assertEquals("Alpha Mod", options[2]);
        assertEquals("Zeta Mod", options[3]);
    }

    @Test
    void checksWeaponSpecsOnlyForTextMatches() {
        WeaponCSVEntry neverMatched = new WeaponCSVEntry(Map.of("id", "pulselaser", "name", "Pulse Laser"), null, null) {
            @Override
            public WeaponType getType() {
                throw new AssertionError("Search should skip specs outside the text results");
            }
        };
        WeaponCSVEntry rail = createWeapon("railgun", "Railgun");
        WeaponSpecFile spec = new WeaponSpecFile();
        spec.setType(WeaponType.BALLISTIC);
        rail.setSpecFile(spec);
        WeaponPickerCatalog catalog = new WeaponPickerCatalog(List.of(neverMatched, rail), Map.of(), null);
        var criteria = new WeaponPickerCatalog.FilterCriteria("  RAILGUN  ", null, "Ballistic", "All Sizes", false);
        assertEquals(List.of(rail), catalog.filter(criteria, null));
    }
}
