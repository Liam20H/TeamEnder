package de.liam.teamender.manager;

import de.liam.teamender.TeamEnderPlugin;
import de.liam.teamender.model.Team;
import de.liam.teamender.storage.InventorySerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;

public class TeamBackupManager {
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");
    private final TeamEnderPlugin plugin;
    private final File backupDirectory;
    private final TeamManager teamManager;

    public TeamBackupManager(TeamEnderPlugin plugin, TeamManager teamManager) {
        this.plugin = plugin;
        this.backupDirectory = new File(plugin.getDataFolder(), "backups");
        this.teamManager = teamManager;
    }

    public String createBackup(Team team) throws IOException {
        if (!teamManager.hasInventoryLease(team.getId())) {
            throw new IOException("Die Team-Kiste muss vor dem Backup geöffnet sein.");
        }
        if (team.getLiveInventory() == null) {
            teamManager.ensureLiveInventory(team);
        }
        if (!backupDirectory.exists() && !backupDirectory.mkdirs()) {
            throw new IOException("Backup-Verzeichnis konnte nicht erstellt werden.");
        }

        String filename = "team-" + team.getId() + "-"
                + LocalDateTime.now().format(FILE_TIME) + ".yml";
        YamlConfiguration backup = new YamlConfiguration();
        backup.set("team-id", team.getId().toString());
        backup.set("team-name", team.getName());
        backup.set("slots", team.getSlots());
        backup.set("created-at", System.currentTimeMillis());
        backup.set("inventory", Base64.getEncoder().encodeToString(
                InventorySerializer.serialize(team.getLiveInventory().getContents())));
        backup.save(new File(backupDirectory, filename));
        rotateBackups(team);
        return filename;
    }

    private void rotateBackups(Team team) throws IOException {
        List<java.nio.file.Path> backups;
        String prefix = "team-" + team.getId() + "-";
        try (var files = Files.list(backupDirectory.toPath())) {
            backups = files
                    .filter(path -> path.getFileName().toString().startsWith(prefix)
                            && path.getFileName().toString().endsWith(".yml"))
                    .sorted(Comparator.comparing((java.nio.file.Path path) ->
                            path.getFileName().toString()).reversed())
                    .toList();
        }
        for (int index = plugin.getConfigManager().backupRetentionPerTeam(); index < backups.size(); index++) {
            Files.deleteIfExists(backups.get(index));
        }
    }

    public boolean restoreInventory(Team team, String filename) throws IOException {
        if (!teamManager.hasInventoryLease(team.getId())) {
            throw new IOException("Die Team-Kiste muss vor der Wiederherstellung geöffnet sein.");
        }
        if (filename == null || !filename.matches("[A-Za-z0-9._-]+\\.yml")) {
            return false;
        }
        File file = new File(backupDirectory, filename);
        if (!file.isFile()) {
            return false;
        }
        YamlConfiguration backup = YamlConfiguration.loadConfiguration(file);
        if (!team.getId().toString().equals(backup.getString("team-id"))) {
            return false;
        }

        String encodedInventory = backup.getString("inventory");
        if (encodedInventory == null || team.getLiveInventory() == null) {
            return false;
        }
        ItemStack[] archivedContents;
        try {
            archivedContents = InventorySerializer.deserialize(Base64.getDecoder().decode(encodedInventory));
        } catch (IllegalArgumentException exception) {
            return false;
        }
        if (archivedContents.length > team.getLiveInventory().getSize()) {
            return false;
        }
        ItemStack[] contents = new ItemStack[team.getLiveInventory().getSize()];
        System.arraycopy(archivedContents, 0, contents, 0, archivedContents.length);
        team.getLiveInventory().setContents(contents);
        team.setDirty(true);
        teamManager.saveTeamAsync(team);
        return true;
    }

    public List<String> listBackups(Team team) throws IOException {
        if (!backupDirectory.isDirectory()) {
            return List.of();
        }
        String prefix = "team-" + team.getId() + "-";
        try (var files = Files.list(backupDirectory.toPath())) {
            return files
                    .map(path -> path.getFileName().toString())
                    .filter(name -> name.startsWith(prefix) && name.endsWith(".yml"))
                    .sorted(Comparator.reverseOrder())
                    .toList();
        }
    }
}
