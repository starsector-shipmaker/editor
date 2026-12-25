package shipeditor.utility;

import shipeditor.utility.text.StringManager;

import lombok.extern.log4j.Log4j2;
import shipeditor.PrimaryWindow;
import shipeditor.components.logging.StandardOutputRedirector;
import shipeditor.persistence.Settings;
import shipeditor.persistence.SettingsManager;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.io.File;
import java.io.FileNotFoundException;

@Log4j2
public final class Errors {

    private Errors() {
    }

    public static void initGlobalHandler() {
        Thread.UncaughtExceptionHandler globalExceptionHandler = new Handler();
        Thread.setDefaultUncaughtExceptionHandler(globalExceptionHandler);
    }

    public static Window resolveDialogOwner() {
        PrimaryWindow window = PrimaryWindow.getInstance();
        return (window != null && window.isShowing()) ? window : null;
    }

    public static void showFileError(String message) {
        Errors.showFileError(message, null);
    }

    public static void showFileError(String message, Throwable exception) {
        if (exception != null && SettingsManager.isDeveloperModeEnabled()) {
            Errors.printToStream(exception);
        }
        if (GraphicsEnvironment.isHeadless()) {
            log.error(StringManager.getString("FILE_ERROR_HEADLESS"), message);
            return;
        }
        Runnable dialogTask = () -> {
            if (!SettingsManager.areFileErrorPopupsEnabled()) {
                return;
            }
            Object[] options = {StringManager.getString("OPTION_OK"), StringManager.getString("OPTION_HIDE_FILE_ERRORS")};
            int result = JOptionPane.showOptionDialog(
                    resolveDialogOwner(),
                    message,
                    StringManager.getString("FILE_LOADING_ERROR"),
                    JOptionPane.DEFAULT_OPTION,
                    JOptionPane.ERROR_MESSAGE,
                    null,
                    options,
                    options[0]);

            if (result == 1) {
                Settings settings = SettingsManager.getSettings();
                settings.setShowLoadingErrors(false);
                if (SettingsManager.isDeveloperModeEnabled()) {
                    log.info(StringManager.getString("FILE_ERRORS_DISABLED_LOG"));
                }
            }
        };
        if (SwingUtilities.isEventDispatchThread()) {
            dialogTask.run();
        } else {
            log.error("File loading error (queued to EDT): {}", message);
            SwingUtilities.invokeLater(dialogTask);
        }
    }

    public static void showFileOpeningError(File toOpen, Throwable exception) {
        String filePath = toOpen.getAbsolutePath();

        if (SettingsManager.isDeveloperModeEnabled()) {
            log.error(StringManager.getString("FAILED_TO_OPEN_IN_EXPLORER"), filePath);
            Errors.printToStream(exception);
        }
        if (!GraphicsEnvironment.isHeadless()) {
            Runnable dialogTask = () -> JOptionPane.showMessageDialog(
                    resolveDialogOwner(),
                    StringManager.getString("FAILED_TO_OPEN_IN_EXPLORER_UI") + filePath,
                    StringManager.getString("FILE_LOADING_ERROR"),
                    JOptionPane.ERROR_MESSAGE);
            if (SwingUtilities.isEventDispatchThread()) {
                dialogTask.run();
            } else {
                SwingUtilities.invokeLater(dialogTask);
            }
        }
    }

    public static void showSpriteNotFound(String filePath) {
        String report = StringManager.getString("IMAGE_FILE_NOT_FOUND") + filePath;
        if (SettingsManager.isDeveloperModeEnabled()) {
            FileNotFoundException notFoundException = new FileNotFoundException(report);
            Errors.printToStream(notFoundException);
        }
        if (!GraphicsEnvironment.isHeadless()) {
            Runnable dialogTask = () -> JOptionPane.showMessageDialog(
                    resolveDialogOwner(),
                    report,
                    StringManager.getString("FILE_LOADING_ERROR"),
                    JOptionPane.ERROR_MESSAGE);
            if (SwingUtilities.isEventDispatchThread()) {
                dialogTask.run();
            } else {
                log.error(report);
                SwingUtilities.invokeLater(dialogTask);
            }
        } else {
            log.error(report);
        }
    }

    public static void printToStream(Throwable throwable) {
        java.io.PrintStream errorStream = StandardOutputRedirector.getErrorStreamProxy();
        if (errorStream != null) {
            throwable.printStackTrace(errorStream);
        } else {
            throwable.printStackTrace(System.err);
        }
    }

    private static class Handler implements Thread.UncaughtExceptionHandler {
        public void uncaughtException(Thread t, Throwable e) {
            // BREAKPOINT: Place debugger breakpoint here to catch silent Swing NPEs
            try {
                log.error(StringManager.getString("EXCEPTION_GLOBAL_HANDLER"), e);
                Errors.printToStream(e);
            } catch (Throwable fallback) {
                System.err.println(StringManager.getString("UNCAUGHT_EXCEPTION_FAILED_LOG"));
                e.printStackTrace(System.err);
                fallback.printStackTrace(System.err);
            }
        }
    }

}
