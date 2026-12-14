package shipeditor.parsing.loading;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import shipeditor.persistence.database.DatabaseManager;
import shipeditor.persistence.database.DatabaseQueryService;
import shipeditor.persistence.database.IndexedFile;
import shipeditor.utility.text.StringConstants;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

@ResourceLock("DatabaseManager")
class SavedFileIndexTest {
    @TempDir
    Path directory;

    @Test
    void savedFilesAreInsertedAndUpdatedWithoutChangingTheirIdentity() throws Exception {
        Field databasePath = DatabaseManager.class.getDeclaredField("databaseFilePath");
        databasePath.setAccessible(true);
        databasePath.set(null, directory.resolve("index.sqlite"));
        try {
            DatabaseManager.initializeDatabase();
            DatabaseQueryService.ensureModExists("test-mod", "Test", directory.toString());
            Path unowned = directory.resolve("unowned.proj");
            Files.writeString(unowned, "{\"id\":\"unowned\"}");
            assertFalse(IndexScannerTask.indexSavedFileForMod(unowned, StringConstants.PROJECTILE_TYPE, "missing-mod"));
            assertTrue(Files.exists(unowned));
            Path hull = directory.resolve("yeoman.ship");
            Files.writeString(hull, "{\"hullId\":\"yeoman\",\"hullName\":\"Yeoman\",\"spriteName\":\"graphics/yeoman.png\",\"hullSize\":\"FRIGATE\"}");
            assertTrue(IndexScannerTask.indexSavedFileForMod(hull, StringConstants.SHIP_TYPE, "test-mod"));
            IndexedFile first = DatabaseQueryService.getFileByPath(hull.toString());
            assertNotNull(first);
            assertEquals("yeoman", first.getEntityId());
            assertEquals("graphics/yeoman.png", first.getSpritePath());
            Files.writeString(hull, "{\"hullId\":\"yeoman2\",\"hullName\":\"New Name\"}");
            assertTrue(IndexScannerTask.indexSavedFileForMod(hull, StringConstants.SHIP_TYPE, "test-mod"));
            IndexedFile updated = DatabaseQueryService.getFileByPath(hull.toString());
            assertEquals(first.getUuid(), updated.getUuid());
            assertEquals("yeoman2", updated.getEntityId());
            assertEquals("New Name", updated.getEntityName());

            Path variant = directory.resolve("yeoman.variant");
            Files.writeString(variant, "{\"variantId\":\"yeoman_combat\",\"hullId\":\"yeoman2\"}");
            assertTrue(IndexScannerTask.indexSavedFileForMod(variant, StringConstants.VARIANT_TYPE, "test-mod"));
            IndexedFile indexedVariant = DatabaseQueryService.getFileByPath(variant.toString());
            assertNotNull(indexedVariant);
            assertEquals("yeoman_combat", indexedVariant.getEntityId());
            assertEquals("yeoman2", indexedVariant.getMetadataJson());

            Path skin = directory.resolve("yeoman.skin");
            Files.writeString(skin, "{\"skinHullId\":\"yeoman_skin\",\"baseHullId\":\"yeoman2\"}");
            assertTrue(IndexScannerTask.indexSavedFileForMod(skin, StringConstants.SKIN_TYPE, "test-mod"));
            IndexedFile indexedSkin = DatabaseQueryService.getFileByPath(skin.toString());
            assertNotNull(indexedSkin);
            assertEquals("yeoman_skin", indexedSkin.getEntityId());
            assertEquals("yeoman2", indexedSkin.getMetadataJson());

            Path weapon = directory.resolve("cannon.wpn");
            Files.writeString(weapon, "{\"id\":\"cannon\",\"turretSprite\":\"graphics/cannon.png\"}");
            assertTrue(IndexScannerTask.indexSavedFileForMod(weapon, StringConstants.WEAPON_TYPE, "test-mod"));
            IndexedFile indexedWeapon = DatabaseQueryService.getFileByPath(weapon.toString());
            assertNotNull(indexedWeapon);
            assertEquals("cannon", indexedWeapon.getEntityId());
            assertEquals("graphics/cannon.png", indexedWeapon.getSpritePath());

            Path projectile = directory.resolve("shot.proj");
            Files.writeString(projectile, "{\"id\":\"shot\"}");
            assertTrue(IndexScannerTask.indexSavedFileForMod(projectile, StringConstants.PROJECTILE_TYPE, "test-mod"));
            IndexedFile indexedProjectile = DatabaseQueryService.getFileByPath(projectile.toString());
            assertNotNull(indexedProjectile);
            assertEquals("shot", indexedProjectile.getEntityId());
        } finally {
            DatabaseManager.deleteDatabase();
            databasePath.set(null, null);
            DatabaseQueryService.clearTypeCache();
        }
    }
}
