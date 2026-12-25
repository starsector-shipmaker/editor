package shipeditor.parsing.saving;

import shipeditor.utility.Errors;
import shipeditor.utility.text.StringManager;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.log4j.Log4j2;
import shipeditor.components.viewer.layers.LayerManager;
import shipeditor.components.viewer.layers.weapon.ProjectileLayer;
import shipeditor.parsing.FileUtilities;
import shipeditor.representation.weapon.ProjectileSpecFile;
import shipeditor.utility.components.ToastManager;
import shipeditor.utility.overseers.StaticController;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Log4j2
public final class SaveProjectileAction {

    private SaveProjectileAction() {
    }

    static void saveProjectileFromLayer(ProjectileLayer projectileLayer) {
        if (projectileLayer == null) {
            return;
        }
        ProjectileSpecFile projectileSpecFile = projectileLayer.getSpecFile();
        if (projectileSpecFile == null) {
            return;
        }
        File target = promptTargetFile(projectileSpecFile);
        if (target != null) {
            writeProjectileSpec(target, projectileSpecFile, projectileLayer);
        }
    }

    public static boolean saveProjectileSpec(ProjectileSpecFile projectileSpecFile, ProjectileLayer optionalLayer) {
        if (projectileSpecFile == null) {
            return false;
        }
        Path existingPath = projectileSpecFile.getProjectileSpecFilePath();
        File target;
        if (existingPath != null && Files.isRegularFile(existingPath)) {
            target = existingPath.toFile();
        } else {
            target = promptTargetFile(projectileSpecFile);
        }
        if (target == null) {
            return false;
        }
        return writeProjectileSpec(target, projectileSpecFile, optionalLayer);
    }

    private static File promptTargetFile(ProjectileSpecFile projectileSpecFile) {
        JFileChooser fileChooser = FileUtilities.getFileChooser();
        File currentDirectory = fileChooser.getCurrentDirectory();
        File initial = new File(currentDirectory,
                projectileSpecFile.getId() != null ? projectileSpecFile.getId() + ".proj" : "new_projectile.proj");
        fileChooser.setSelectedFile(initial);

        Path specFilePath = projectileSpecFile.getProjectileSpecFilePath();
        if (specFilePath != null) {
            File originalPath = specFilePath.toFile();
            if (originalPath.isFile()) {
                fileChooser.setSelectedFile(originalPath);
            }
        }

        int returnVal = fileChooser.showSaveDialog(Errors.resolveDialogOwner());
        FileUtilities.setLastGeneralDirectory(fileChooser.getCurrentDirectory());
        if (returnVal != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        File result = fileChooser.getSelectedFile();
        if (!result.getName().endsWith(".proj")) {
            result = new File(result.getParentFile(), result.getName() + ".proj");
        }
        return result;
    }

    private static boolean writeProjectileSpec(File result, ProjectileSpecFile projectileSpecFile,
                                               ProjectileLayer projectileLayer) {
        log.info("Commencing projectile saving: {}", result);

        ObjectMapper objectMapper = FileUtilities.getConfigured();
        try {
            SaveActionUtilities.mergeUnrecognizedProperties(result, projectileSpecFile.getUnrecognizedProperties(), ProjectileSpecFile.class);

            projectileSpecFile.setProjectileSpecFilePath(result.toPath());
            objectMapper.writeValue(result, projectileSpecFile);

            LayerManager layerManager = StaticController.getLayerManager();
            Object indexTarget = projectileLayer != null ? projectileLayer : projectileSpecFile;
            SaveActionUtilities.indexSavedFile(result.toPath(), shipeditor.utility.text.StringConstants.PROJECTILE_TYPE,
                    shipeditor.representation.DocumentChangeManager.DocumentType.PROJECTILE, indexTarget);

            if (layerManager != null) {
                layerManager.markStandaloneProjectileSaved(projectileSpecFile);
                if (projectileLayer != null) {
                    layerManager.markSaved(projectileLayer, "projectile");
                }
            }
            ToastManager.show("Saved " + result.getName() + " to " + result, ToastManager.ToastLevel.SUCCESS);
            return true;
        } catch (IOException e) {
            log.error("Projectile file saving failed: {}", result.getName(), e);
            if (!java.awt.GraphicsEnvironment.isHeadless()) {
                JOptionPane.showMessageDialog(Errors.resolveDialogOwner(),
                        StringManager.getString("PROJECTILE_FILE_SAVING_FAILED_EXCEPTION_MSG") + result,
                        StringManager.getString("FILE_SAVING_ERROR"),
                        JOptionPane.ERROR_MESSAGE);
            }
            return false;
        }
    }
}
