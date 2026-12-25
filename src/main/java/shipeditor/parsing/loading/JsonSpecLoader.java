package shipeditor.parsing.loading;

import shipeditor.utility.text.StringManager;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.type.TypeFactory;
import lombok.extern.log4j.Log4j2;
import shipeditor.parsing.FileUtilities;
import shipeditor.parsing.JsonProcessor;
import shipeditor.persistence.SettingsManager;
import shipeditor.representation.GameDataRepository;
import shipeditor.representation.ship.HullSpecFile;
import shipeditor.representation.ship.SkinSpecFile;
import shipeditor.representation.ship.VariantFile;
import shipeditor.representation.weapon.ProjectileSpecFile;
import shipeditor.representation.weapon.WeaponSpecFile;
import shipeditor.utility.Errors;
import shipeditor.utility.text.StringConstants;
import java.io.File;
import java.io.IOException;

@Log4j2
public final class JsonSpecLoader {

    private JsonSpecLoader() {
    }

    public static HullSpecFile loadHullFile(File file) {
        return loadHullFile(file, true);
    }

    public static HullSpecFile loadHullFile(File file, boolean showPopups) {
        if (file == null) {
            return null;
        }
        HullSpecFile hullSpecFile = loadDataFile(file, StringConstants.SHIP_EXTENSION, HullSpecFile.class, showPopups);
        if (hullSpecFile != null) {
            hullSpecFile.setFilePath(file.toPath());
            GameDataRepository.putSpec(hullSpecFile);
        }
        return hullSpecFile;
    }

    public static WeaponSpecFile loadWeaponFile(File file) {
        return loadWeaponFile(file, true);
    }

    public static WeaponSpecFile loadWeaponFile(File file, boolean showPopups) {
        if (file == null) {
            return null;
        }
        WeaponSpecFile weaponSpecFile = loadDataFile(file, StringConstants.WEAPON_EXTENSION, WeaponSpecFile.class, showPopups);
        if (weaponSpecFile != null) {
            weaponSpecFile.setWeaponSpecFilePath(file.toPath());

            if (weaponSpecFile.getType() == null) {
                log.error(StringManager.getString("WEAPON_TYPE_NULL"), file.getName());
            }

        }
        return weaponSpecFile;
    }

    public static SkinSpecFile loadSkinFile(File file) {
        if (file == null) {
            return null;
        }
        SkinSpecFile skinSpecFile = loadDataFile(file, StringConstants.SKIN_EXTENSION, SkinSpecFile.class);
        if (skinSpecFile != null) {
            skinSpecFile.setFilePath(file.toPath());
            GameDataRepository.putSpec(skinSpecFile);
        }
        return skinSpecFile;
    }

    public static VariantFile loadVariantFile(File file) {
        if (file == null) {
            return null;
        }
        VariantFile variantFile = loadDataFile(file, StringConstants.VARIANT_EXTENSION, VariantFile.class);
        if (variantFile != null) {
            variantFile.setVariantFilePath(file.toPath());
            if (variantFile.getVariantId() == null) {
                variantFile.setVariantId(file.getName().replace(StringConstants.VARIANT_EXTENSION, ""));
            }
        }
        return variantFile;
    }

    public static ProjectileSpecFile loadProjectileFile(File file) {
        if (file == null) {
            return null;
        }
        ProjectileSpecFile projectileFile = loadDataFile(file, StringConstants.PROJECTILE_EXTENSION, ProjectileSpecFile.class);
        if (projectileFile != null) {
            projectileFile.setProjectileSpecFilePath(file.toPath());
        }
        return projectileFile;
    }

    public static <T> T loadDataFile(File file, String extension, Class<T> dataClass) {
        return loadDataFile(file, extension, dataClass, true);
    }

    public static <T> T loadDataFile(File file, String extension, Class<T> dataClass, boolean showPopups) {
        if (file == null || !file.exists()) {
            log.error(StringManager.getString("DATA_FILE_NOT_EXIST"), file != null ? file.getPath() : "null");
            return null;
        }
        String toString = file.getPath();
        if (extension == null || !toString.endsWith(extension)) {
            throw new IllegalArgumentException(StringManager.getString("INVALID_FILE_EXTENSION"));
        }

        if (file.length() == 0) {
            log.warn(StringManager.getString("DATA_FILE_EMPTY"), file.getName());
            return null;
        }

        if (SettingsManager.isDeveloperModeEnabled()) {
            log.trace(StringManager.getString("OPENING_DATA_FILE"), file.getName());
        }

        T dataFile = parseCorrectableJSON(file, dataClass);
        if (dataFile == null) {
            log.debug(StringManager.getString("DATA_FILE_PARSE_FAILED"), file.getName());
            if (showPopups && SettingsManager.areFileErrorPopupsEnabled()) {
                Errors.showFileError(StringManager.getString("DATA_FILE_PARSE_EXCEPTION") + file, new Exception("Failed to parse correctable JSON"));
            }
        }
        return dataFile;
    }

    public static <T> T parseCorrectableJSON(File file, Class<T> target) {
        if (file == null || target == null) {
            return null;
        }
        ObjectMapper objectMapper = FileUtilities.getConfigured();

        TypeFactory typeFactory = objectMapper.getTypeFactory();
        JavaType javaType = typeFactory.constructType(target);

        return parseCorrectableJSON(file, javaType);
    }

    public static <T> T parseCorrectableJSON(File file, JavaType targetType) {
        if (file == null || targetType == null) {
            return null;
        }
        T result;
        ObjectMapper objectMapper = FileUtilities.getConfigured();

        String content = JsonProcessor.straightenMalformed(file);
        if (content == null || content.trim().isEmpty()) {
            log.error("Data file contains no readable JSON: {}", file.getAbsolutePath());
            return null;
        }
        try (JsonParser parser = objectMapper.createParser(content)) {
            result = objectMapper.readValue(parser, targetType);
        } catch (JsonProcessingException e) {
            JsonProcessingException detail = e;
            Throwable cause = e.getCause();
            while (cause != null) {
                if (cause instanceof JsonProcessingException jsonCause) {
                    detail = jsonCause;
                }
                cause = cause.getCause();
            }
            var location = detail.getLocation();
            log.error("Unable to parse {} at processed line {}, column {}: {}", file.getAbsolutePath(),
                    location != null ? location.getLineNr() : -1,
                    location != null ? location.getColumnNr() : -1, detail.getOriginalMessage());
            log.debug("JSON parsing failure for {}", file, e);
            result = null;
        } catch (IOException e) {
            log.error(StringManager.getString("CORRECTED_JSON_PARSE_FAILED"), file.getName(), e);
            result = null;
        }
        return result;
    }
}
