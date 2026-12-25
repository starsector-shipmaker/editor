package shipeditor.components.dialogs;

import shipeditor.utility.text.StringManager;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Getter;
import lombok.extern.log4j.Log4j2;
import shipeditor.persistence.GameDataPackage;
import shipeditor.persistence.Settings;
import shipeditor.persistence.SettingsManager;
import shipeditor.utility.components.dialog.DialogSearchField;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.ExecutionException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Log4j2
public class ModSelectionDialog extends JDialog {

    @Getter
    public static class ModInfo {
        private final String folderName;
        private final Path folderPath;
        private String id = "";
        private String name = "";
        private String version = "";
        private String author = "";
        private String description = "";

        public ModInfo(String folderName, Path folderPath) {
            this.folderName = folderName;
            this.folderPath = folderPath;
            this.name = folderName;
            parseModInfoJson();
        }

        private void parseModInfoJson() {
            File modInfoFile = folderPath.resolve("mod_info.json").toFile();
            if (!modInfoFile.exists()) {
                return;
            }

            try {
                JsonNode root = shipeditor.parsing.loading.JsonSpecLoader.parseCorrectableJSON(modInfoFile, JsonNode.class);
                if (root != null) {
                    if (root.has("id")) id = root.get("id").asText().trim();
                    else if (root.has("ID")) id = root.get("ID").asText().trim();

                    if (root.has("name")) name = root.get("name").asText().trim();
                    if (root.has("version")) version = root.get("version").asText().trim();
                    if (root.has("author")) author = root.get("author").asText().trim();
                    if (root.has("description")) description = root.get("description").asText().trim();
                } else {
                    fallbackRegexParse(modInfoFile);
                }
            } catch (Exception e) {
                log.warn("Standard JSON parse failed for {}, attempting regex fallback", folderName, e);
                fallbackRegexParse(modInfoFile);
            }

            if (name.isEmpty()) {
                name = folderName;
            }
        }

        private void fallbackRegexParse(File modInfoFile) {
            try {
                String content = Files.readString(modInfoFile.toPath());
                id = extractRegex(content, "[\"']?(?:id|ID)[\"']?\\s*:\\s*[\"']([^\"']+)[\"']");
                name = extractRegex(content, "[\"']?name[\"']?\\s*:\\s*[\"']([^\"']+)[\"']");
                version = extractRegex(content, "[\"']?version[\"']?\\s*:\\s*[\"']?([^\"',\\s]+)[\"']?");
                author = extractRegex(content, "[\"']?author[\"']?\\s*:\\s*[\"']([^\"']+)[\"']");
            } catch (java.io.IOException ignored) {
                log.warn("Regex fallback failed to read file {}", modInfoFile.getName(), ignored);
            }
        }

        private String extractRegex(String text, String regex) {
            Pattern pattern = Pattern.compile(regex);
            Matcher matcher = pattern.matcher(text);
            return matcher.find() ? matcher.group(1).trim() : "";
        }

        public boolean matchesQuery(String query) {
            if (query == null || query.isBlank()) return true;
            String q = query.strip().toLowerCase(Locale.ROOT);
            return folderName.toLowerCase(Locale.ROOT).contains(q)
                    || name.toLowerCase(Locale.ROOT).contains(q)
                    || id.toLowerCase(Locale.ROOT).contains(q)
                    || author.toLowerCase(Locale.ROOT).contains(q);
        }
    }

    private final Map<String, JCheckBox> modCheckboxes = new HashMap<>();
    private final Map<String, JPanel> modCardPanels = new HashMap<>();
    private final Map<String, ModInfo> modMetadataMap = new HashMap<>();
    private final Settings settings = SettingsManager.getSettings();
    private boolean resultIsLoad = false;

    // Visible for testing
    SwingWorker<List<String>, Void> fetchWorker;

    public ModSelectionDialog(Window owner) {
        super(owner, StringManager.getString("SELECT_MODS_TO_INDEX"), ModalityType.APPLICATION_MODAL);
        initUI(owner == null);
    }

    public boolean showDialog() {
        setVisible(true);
        return resultIsLoad;
    }

    private JLabel statusLabel;
    private JTextField searchField;
    private JPanel checkboxContainer;

    private JLabel emptyLabel;
    private JButton selectShownButton;
    private JButton clearShownButton;
    private JButton syncGameButton;
    private JButton refreshDiskButton;
    private JButton saveButton;
    private boolean syncing;

    private void initUI(boolean startup) {
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        if (startup) {
            setType(Window.Type.NORMAL);
            var icon = ModSelectionDialog.class.getResource("/icon.png");
            if (icon != null) setIconImage(new ImageIcon(icon).getImage());
        }
        setLayout(new BorderLayout(10, 10));
        setMinimumSize(new Dimension(520, 430));
        setSize(700, 650);
        setLocationRelativeTo(getOwner());

        // Header Panel
        JPanel headerPanel = new JPanel(new BorderLayout(5, 5));
        headerPanel.setBorder(new EmptyBorder(12, 16, 8, 16));
        headerPanel.setBackground(UIManager.getColor("Panel.background"));

        JLabel titleLabel = new JLabel(StringManager.getString("SELECT_MODS_TO_INDEX"));
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 16f));
        JLabel subtitleLabel = new JLabel(StringManager.getString("CHOOSE_WHICH_MOD_PACKAGES_TO_PARSE_INTO_THE_EDITOR_DATABASE"));
        subtitleLabel.setFont(subtitleLabel.getFont().deriveFont(11f));
        subtitleLabel.setForeground(UIManager.getColor("Label.disabledForeground"));

        JPanel titleBox = new JPanel(new GridLayout(2, 1, 2, 2));
        titleBox.setOpaque(false);
        titleBox.add(titleLabel);
        titleBox.add(subtitleLabel);
        headerPanel.add(titleBox, BorderLayout.NORTH);

        // Search Filter Field
        searchField = new JTextField();
        searchField.putClientProperty("JTextField.placeholderText", "Search by name, ID, author, or folder...");
        searchField.putClientProperty("JTextField.showClearButton", true);
        searchField.getAccessibleContext().setAccessibleName("Search mods");
        Runnable applyPendingFilter = DialogSearchField.configure(searchField, this::filterCheckboxes, null, null);
        headerPanel.add(searchField, BorderLayout.SOUTH);

        add(headerPanel, BorderLayout.NORTH);

        // Checkbox Panel inside ScrollPane
        checkboxContainer = new JPanel();
        checkboxContainer.setLayout(new BoxLayout(checkboxContainer, BoxLayout.Y_AXIS));
        checkboxContainer.setBorder(new EmptyBorder(8, 12, 8, 12));

        emptyLabel = new JLabel();
        emptyLabel.setBorder(new EmptyBorder(12, 8, 12, 8));

        JScrollPane scrollPane = new JScrollPane(checkboxContainer);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        add(scrollPane, BorderLayout.CENTER);

        // Bottom Controls Panel
        JPanel bottomPanel = new JPanel(new BorderLayout(5, 5));
        bottomPanel.setBorder(new EmptyBorder(8, 16, 12, 16));

        JPanel toolsBar = new JPanel(new GridLayout(0, 2, 6, 4));
        selectShownButton = new JButton("Select shown");
        selectShownButton.addActionListener(event -> setShownModsSelected(true, applyPendingFilter));
        toolsBar.add(selectShownButton);

        clearShownButton = new JButton("Deselect shown");
        clearShownButton.addActionListener(event -> setShownModsSelected(false, applyPendingFilter));
        toolsBar.add(clearShownButton);

        syncGameButton = new JButton(StringManager.getString("SYNC_FROM_GAME"));
        syncGameButton.setToolTipText(StringManager.getString("IMPORT_ENABLED_MODS_FROM_STARSECTOR_S_ENABLED_MODS_JSON"));
        syncGameButton.addActionListener(event -> fetchFromEnabledMods());
        toolsBar.add(syncGameButton);

        refreshDiskButton = new JButton(StringManager.getString("REFRESH_DISK"));
        refreshDiskButton.setToolTipText(StringManager.getString("RESCAN_THE_MODS_FOLDER_FOR_NEWLY_ADDED_OR_DELETED_MODS"));
        refreshDiskButton.addActionListener(event -> rebuildModList());
        toolsBar.add(refreshDiskButton);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        JButton closeButton = new JButton(startup ? "Continue to editor" : StringManager.getString("CANCEL"));
        closeButton.setToolTipText(startup ? "Open the editor with your saved selection (Esc)" : "Discard changes (Esc)");
        closeButton.addActionListener(event -> dispose());
        buttonPanel.add(closeButton);

        saveButton = new JButton(StringManager.getString("INDEX_SELECTED_MODS"));
        saveButton.setFont(saveButton.getFont().deriveFont(Font.BOLD));
        saveButton.addActionListener(event -> {
            applySelection();
            resultIsLoad = true;
            dispose();
        });
        buttonPanel.add(saveButton);
        getRootPane().setDefaultButton(saveButton);

        KeyStroke escape = KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(escape, "dismissModSelection");
        getRootPane().getActionMap().put("dismissModSelection", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                dispose();
            }
        });
        searchField.getInputMap().remove(escape);

        statusLabel = new JLabel();

        JPanel southContent = new JPanel(new BorderLayout(5, 8));
        southContent.add(toolsBar, BorderLayout.NORTH);

        JPanel actionRow = new JPanel(new BorderLayout(0, 4));
        actionRow.add(statusLabel, BorderLayout.NORTH);
        actionRow.add(buttonPanel, BorderLayout.SOUTH);
        southContent.add(actionRow, BorderLayout.SOUTH);

        bottomPanel.add(southContent, BorderLayout.CENTER);
        add(bottomPanel, BorderLayout.SOUTH);

        rebuildModList();
        if (settings.getDataPackages() == null || settings.getDataPackages().isEmpty()) {
            String folder = settings.getModFolderPath();
            if (folder != null && Files.isRegularFile(Paths.get(folder, "enabled_mods.json"))) {
                fetchFromEnabledMods();
            }
        }
    }

    private void rebuildModList() {
        log.debug("Refreshing the mod index selector");
        Map<String, Boolean> pendingSelection = new HashMap<>();
        modCheckboxes.forEach((folder, box) -> pendingSelection.put(folder, box.isSelected()));
        checkboxContainer.removeAll();
        modCheckboxes.clear();
        modCardPanels.clear();
        modMetadataMap.clear();
        
        SettingsManager.invalidateModCache();
        List<Path> modFolders = SettingsManager.getAllModFolders();
        for (Path modFolder : modFolders) {
            if (shipeditor.parsing.loading.LibModFilter.isLibMod(modFolder)) continue;
            Path fileNamePath = modFolder.getFileName();
            if (fileNamePath == null) continue;
            String folderName = fileNamePath.toString();
            if (SettingsManager.isCoreFolder(folderName)) continue;

            ModInfo info = new ModInfo(folderName, modFolder);
            modMetadataMap.put(folderName, info);

            GameDataPackage pkg = settings.getPackage(folderName);
            boolean isEnabled = pendingSelection.getOrDefault(folderName, pkg == null || !pkg.isDisabled());

            JPanel cardPanel = createModCardPanel(info, isEnabled);
            modCardPanels.put(folderName, cardPanel);

        }
        
        List<ModInfo> sortedMods = new ArrayList<>(modMetadataMap.values());
        sortedMods.sort(Comparator.comparing(ModInfo::getName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(ModInfo::getFolderName));
        for (ModInfo mod : sortedMods) {
            checkboxContainer.add(modCardPanels.get(mod.getFolderName()));
        }
        checkboxContainer.add(emptyLabel);
        filterCheckboxes();
    }

    private JPanel createModCardPanel(ModInfo info, boolean isEnabled) {
        JPanel card = new JPanel(new BorderLayout(8, 0));
        card.setBorder(BorderFactory.createCompoundBorder(new EmptyBorder(0, 0, 4, 0), new CompoundBorder(
                new LineBorder(UIManager.getColor("Component.borderColor") != null ? UIManager.getColor("Component.borderColor") : Color.LIGHT_GRAY, 1, true),
                new EmptyBorder(6, 8, 6, 8)
        )));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 59));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);

        JCheckBox checkBox = new JCheckBox("", isEnabled);
        checkBox.getAccessibleContext().setAccessibleName(info.getName());
        checkBox.addActionListener(e -> updateStatusLabel());
        modCheckboxes.put(info.getFolderName(), checkBox);
        card.add(checkBox, BorderLayout.WEST);

        StringBuilder sb = new StringBuilder();
        sb.append("<html><b><font size='+1'>").append(escapeHtml(info.getName())).append("</font></b>");
        if (!info.getVersion().isEmpty()) {
            sb.append(" <font color='#0078D7'>v").append(escapeHtml(info.getVersion())).append("</font>");
        }
        if (!info.getAuthor().isEmpty()) {
            sb.append(" <font color='#777777'>by ").append(escapeHtml(info.getAuthor())).append("</font>");
        }
        sb.append("<br><font size='-1' color='#777777'>");
        if (!info.getId().isEmpty()) {
            sb.append("ID: <b>").append(escapeHtml(info.getId())).append("</b> | ");
        }
        sb.append("Folder: <i>").append(escapeHtml(info.getFolderName())).append("</i></font></html>");

        JLabel detailsLabel = new JLabel(sb.toString());
        detailsLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        detailsLabel.addMouseListener(new ToggleCheckBoxMouseAdapter(checkBox));
        card.add(detailsLabel, BorderLayout.CENTER);

        return card;
    }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private void filterCheckboxes() {
        String text = searchField.getText();
        for (Map.Entry<String, ModInfo> entry : modMetadataMap.entrySet()) {
            String folderName = entry.getKey();
            ModInfo info = entry.getValue();
            boolean visible = info.matchesQuery(text);

            JPanel card = modCardPanels.get(folderName);
            if (card != null) {
                card.setVisible(visible);
            }
        }
        emptyLabel.setText(modCheckboxes.isEmpty() ? "No indexable mods found." : "No mods match your search.");
        emptyLabel.setVisible(modCardPanels.values().stream().noneMatch(Component::isVisible));
        checkboxContainer.revalidate();
        checkboxContainer.repaint();
        updateStatusLabel();
    }

    private void setShownModsSelected(boolean selected, Runnable applyPendingFilter) {
        applyPendingFilter.run();
        modCheckboxes.forEach((folder, box) -> {
            if (modCardPanels.get(folder).isVisible()) box.setSelected(selected);
        });
        updateStatusLabel();
    }

    private void updateStatusLabel() {
        long selectedCount = modCheckboxes.values().stream().filter(JCheckBox::isSelected).count();
        long visibleCount = modCardPanels.values().stream().filter(Component::isVisible).count();
        selectShownButton.setEnabled(!syncing && visibleCount > 0);
        clearShownButton.setEnabled(!syncing && visibleCount > 0);
        statusLabel.setText(String.format("%d selected · %d of %d shown", selectedCount, visibleCount, modCheckboxes.size()));
    }

    private void applySelection() {
        for (Map.Entry<String, JCheckBox> entry : modCheckboxes.entrySet()) {
            String folderName = entry.getKey();
            boolean isEnabled = entry.getValue().isSelected();

            GameDataPackage pkg = settings.getPackage(folderName);
            if (pkg == null) {
                settings.addDataPackage(folderName);
                pkg = settings.getPackage(folderName);
            }
            if (pkg != null) {
                pkg.setDisabled(!isEnabled);
            }
        }

        // Ensure core is always loaded
        String coreFolderName = SettingsManager.getCoreFolderName();
        if (coreFolderName != null) {
            GameDataPackage corePkg = settings.getPackage(coreFolderName);
            if (corePkg != null) {
                corePkg.setDisabled(false);
            }
        }

        SettingsManager.updateFileFromRuntime();
    }

    private void setSyncing(boolean syncing) {
        this.syncing = syncing;
        syncGameButton.setEnabled(!syncing);
        refreshDiskButton.setEnabled(!syncing);
        saveButton.setEnabled(!syncing);
        saveButton.setText(StringManager.getString(syncing ? "SYNCING" : "INDEX_SELECTED_MODS"));
        modCheckboxes.values().forEach(box -> box.setEnabled(!syncing));
        updateStatusLabel();
    }

    private void fetchFromEnabledMods() {
        String modFolderPath = settings.getModFolderPath();
        File enabledModsFile = modFolderPath == null || modFolderPath.isBlank() ? null
                : Paths.get(modFolderPath, "enabled_mods.json").toFile();
        if (enabledModsFile == null || !enabledModsFile.isFile()) {
            statusLabel.setText("Could not find enabled_mods.json in the mods folder.");
            return;
        }

        log.debug("Importing enabled mods from {}", enabledModsFile);
        setSyncing(true);
        Map<String, ModInfo> mods = Map.copyOf(modMetadataMap);
        fetchWorker = new SwingWorker<>() {
            @Override
            protected List<String> doInBackground() throws java.io.IOException {
                ObjectMapper mapper = SettingsManager.getMapperForSettingsFile();
                JsonNode root = mapper.readTree(enabledModsFile);
                JsonNode enabledMods = root == null ? null : root.get("enabledMods");
                if (enabledMods == null || !enabledMods.isArray()) {
                    throw new java.io.IOException("Missing enabledMods array");
                }

                Set<String> enabledIds = new HashSet<>();
                for (JsonNode mod : enabledMods) {
                    if (mod.isTextual()) enabledIds.add(mod.asText().strip().toLowerCase(Locale.ROOT));
                }

                List<String> enabledFolders = new ArrayList<>();
                for (ModInfo info : mods.values()) {
                    if (enabledIds.contains(info.getFolderName().toLowerCase(Locale.ROOT))
                            || (!info.getId().isEmpty() && enabledIds.contains(info.getId().toLowerCase(Locale.ROOT)))) {
                        enabledFolders.add(info.getFolderName());
                    }
                }
                return enabledFolders;
            }

            @Override
            protected void done() {
                if (isCancelled()) return;
                setSyncing(false);
                try {
                    Set<String> enabledFolders = new HashSet<>(get());
                    modCheckboxes.forEach((folder, box) -> box.setSelected(enabledFolders.contains(folder)));
                    updateStatusLabel();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    log.warn("Interrupted while syncing enabled mods", e);
                } catch (ExecutionException e) {
                    log.warn("Could not sync enabled mods from {}", enabledModsFile, e.getCause());
                    statusLabel.setText("Could not read enabled_mods.json. Your selection was kept.");
                }
            }
        };
        fetchWorker.execute();
    }

    @Override
    public void dispose() {
        if (fetchWorker != null) fetchWorker.cancel(true);
        super.dispose();
    }

    private static final class ToggleCheckBoxMouseAdapter extends java.awt.event.MouseAdapter {
        private final JCheckBox checkBox;

        private ToggleCheckBoxMouseAdapter(JCheckBox checkBox) {
            this.checkBox = checkBox;
        }

        @Override
        public void mouseClicked(java.awt.event.MouseEvent event) {
            if (SwingUtilities.isLeftMouseButton(event) && event.getClickCount() == 1) {
                checkBox.doClick(0);
            }
        }
    }
}
