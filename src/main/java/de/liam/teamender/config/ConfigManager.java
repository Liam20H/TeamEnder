package de.liam.teamender.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public class ConfigManager {
    private final JavaPlugin plugin;
    private FileConfiguration config;

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        plugin.reloadConfig();
        config = plugin.getConfig();
    }

    public FileConfiguration get() {
        if (config == null) {
            reload();
        }
        return config;
    }

    public int defaultSlots() {
        int slots = get().getInt("chest.default-slots", 27);
        return slots == 54 ? 54 : 27;
    }

    public int inviteTimeoutSeconds() {
        return Math.max(1, get().getInt("team.invite-timeout-seconds", 60));
    }

    public int maxNameLength() {
        return Math.max(1, get().getInt("team.max-name-length", 12));
    }

    public int maxMembers() {
        return Math.max(1, get().getInt("team.max-members", 10));
    }

    public int autoSaveMinutes() {
        return Math.max(1, get().getInt("chest.auto-save-minutes", 5));
    }

    public int backupRetentionPerTeam() {
        return Math.max(1, get().getInt("backup.max-per-team", 20));
    }
}
