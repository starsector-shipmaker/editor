package shipeditor.menubar;

import shipeditor.utility.text.StringManager;

import lombok.extern.log4j.Log4j2;
import org.kordamp.ikonli.boxicons.BoxiconsRegular;
import org.kordamp.ikonli.swing.FontIcon;
import shipeditor.utility.themes.Themes;

import javax.swing.JDialog;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.KeyStroke;
import java.awt.event.KeyEvent;

@Log4j2
public final class PrimaryMenuBar extends JMenuBar {

    private JDialog helpDialog;
    private JDialog logsDialog;

    public PrimaryMenuBar() {
        this.add(PrimaryMenuBar.createFileMenu());
        this.add(PrimaryMenuBar.createEditMenu());
        this.add(PrimaryMenuBar.createViewMenu());
        this.add(PrimaryMenuBar.createLayerMenu());
        this.add(PrimaryMenuBar.createDataMenu());
        this.add(this.createHelpMenu());
    }

    private static JMenu createFileMenu() {
        FileMenu fileMenu = new FileMenu();
        fileMenu.initialize();
        return fileMenu;
    }

    private static JMenu createViewMenu() {
        ViewMenu viewMenu = new ViewMenu();
        viewMenu.initialize();
        return viewMenu;
    }

    private static JMenu createEditMenu() {
        EditMenu editMenu = new EditMenu();
        editMenu.initialize();
        return editMenu;
    }

    private static JMenu createLayerMenu() {
        LayerMenu layerMenu = new LayerMenu();
        layerMenu.initialize();
        return layerMenu;
    }

    private static JMenu createDataMenu() {
        DataMenu dataMenu = new DataMenu();
        dataMenu.initialize();
        return dataMenu;
    }

    private JMenu createHelpMenu() {
        JMenu helpMenu = new JMenu(StringManager.getString("HELP"));
        
        JMenuItem helpItem = new JMenuItem(StringManager.getString("HELP"));
        helpItem.setIcon(FontIcon.of(BoxiconsRegular.HELP_CIRCLE, 16, Themes.getIconColor()));
        helpItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0));
        helpItem.addActionListener(e -> {
            if (helpDialog == null || !helpDialog.isDisplayable()) {
                helpDialog = new JDialog(shipeditor.PrimaryWindow.getInstance());
                helpDialog.setTitle(StringManager.getString("HELP"));
                helpDialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
                helpDialog.setSize(900, 650);
                helpDialog.setLocationRelativeTo(shipeditor.PrimaryWindow.getInstance());
                helpDialog.add(new shipeditor.components.help.HelpMainPanel());
            }
            helpDialog.setVisible(true);
            helpDialog.toFront();
        });
        helpMenu.add(helpItem);
        
        JMenuItem logsItem = new JMenuItem(StringManager.getString("LOGS"));
        logsItem.setIcon(FontIcon.of(BoxiconsRegular.FILE_BLANK, 16, Themes.getIconColor()));
        logsItem.addActionListener(e -> {
            if (logsDialog == null || !logsDialog.isDisplayable()) {
                logsDialog = new JDialog(shipeditor.PrimaryWindow.getInstance());
                logsDialog.setTitle(StringManager.getString("LOGS"));
                logsDialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
                logsDialog.setSize(800, 300);
                logsDialog.setLocationRelativeTo(shipeditor.PrimaryWindow.getInstance());
                logsDialog.add(new shipeditor.components.logging.LogsPanel());
            }
            logsDialog.setVisible(true);
            logsDialog.toFront();
        });
        helpMenu.add(logsItem);

        JMenuItem dataProblemsItem = new JMenuItem("Data Problems...");
        dataProblemsItem.setIcon(FontIcon.of(BoxiconsRegular.ERROR_CIRCLE, 16, Themes.getIconColor()));
        dataProblemsItem.addActionListener(e -> {
            shipeditor.utility.components.dialog.DataProblemsDialog dialog =
                    new shipeditor.utility.components.dialog.DataProblemsDialog(shipeditor.PrimaryWindow.getInstance());
            dialog.setVisible(true);
        });
        helpMenu.add(dataProblemsItem);
        
        return helpMenu;
    }

}
