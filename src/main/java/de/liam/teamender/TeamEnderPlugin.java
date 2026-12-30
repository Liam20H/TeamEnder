package de.liam.teamender;

import de.liam.teamender.command.TeamChestCommand;
import de.liam.teamender.config.ConfigManager;
import de.liam.teamender.config.DatabaseConfig;
import de.liam.teamender.config.MessageManager;
import de.liam.teamender.listener.CraftingListener;
import de.liam.teamender.listener.EnderChestListener;
import de.liam.teamender.listener.InventoryListener;
import de.liam.teamender.listener.PlayerConnectionListener;
import de.liam.teamender.manager.ItemManager;
import de.liam.teamender.manager.NametagManager;
import de.liam.teamender.manager.PlaceholderHook;
import de.liam.teamender.manager.SaveScheduler;
import de.liam.teamender.manager.TeamBackupManager;
import de.liam.teamender.manager.TeamManager;
import de.liam.teamender.storage.StorageProvider;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public class TeamEnderPlugin extends JavaPlugin {
    private ConfigManager configManager;
    private DatabaseConfig databaseConfig;
    private MessageManager messageManager;
    private StorageProvider storage;
    private TeamManager teamManager;
    private NametagManager nametagManager;
    private ItemManager itemManager;
    private SaveScheduler saveScheduler;
    private TeamBackupManager teamBackupManager;
    private PlaceholderHook placeholderHook;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResource("messages.yml", false);

        configManager = new ConfigManager(this);
        databaseConfig = new DatabaseConfig(this);
        messageManager = new MessageManager(this);
        configManager.reload();

        try {
            storage = databaseConfig.createProvider();
            storage.initialize();
        } catch (Exception exception) {
            getLogger().severe("Datenbank konnte nicht initialisiert werden ("
                    + exception.getClass().getSimpleName() + "): " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        teamManager = new TeamManager(this);
        teamBackupManager = new TeamBackupManager(this, teamManager);
        nametagManager = new NametagManager(this);
        itemManager = new ItemManager(this);
        saveScheduler = new SaveScheduler(this);

        teamManager.load();
        itemManager.registerCraftingRecipes();
        nametagManager.updateAll();
        saveScheduler.start();

        Bukkit.getPluginManager().registerEvents(new InventoryListener(this), this);
        Bukkit.getPluginManager().registerEvents(new CraftingListener(this), this);
        Bukkit.getPluginManager().registerEvents(new EnderChestListener(this), this);
        Bukkit.getPluginManager().registerEvents(new PlayerConnectionListener(this), this);

        TeamChestCommand commandExecutor = new TeamChestCommand(this);
        PluginCommand command = getCommand("teamchest");
        if (command != null) {
            command.setExecutor(commandExecutor);
            command.setTabCompleter(commandExecutor);
        }

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            placeholderHook = new PlaceholderHook(this);
            placeholderHook.register();
        }
    }

    @Override
    public void onDisable() {
        if (saveScheduler != null) {
            saveScheduler.stop();
        }
        if (itemManager != null) {
            itemManager.unregisterCraftingRecipes();
        }
        HandlerList.unregisterAll(this);
        if (teamManager != null) {
            for (de.liam.teamender.model.Team team : teamManager.getTeams()) {
                if (team.getLiveInventory() != null) {
                    for (HumanEntity viewer : List.copyOf(team.getLiveInventory().getViewers())) {
                        viewer.closeInventory();
                    }
                }
            }
            teamManager.saveAllDirtySync();
        }
        if (placeholderHook != null) {
            placeholderHook.unregister();
        }
        if (storage != null) {
            try {
                storage.close();
            } catch (Exception exception) {
                getLogger().warning("Storage konnte nicht geschlossen werden: " + exception.getMessage());
            }
        }
    }

    public void reloadPlugin() {
        configManager.reload();
        databaseConfig.reload();
        messageManager.reload();
        saveScheduler.stop();
        saveScheduler.start();
        itemManager.unregisterCraftingRecipes();
        itemManager.registerCraftingRecipes();
        nametagManager.updateAll();
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public DatabaseConfig getDatabaseConfig() {
        return databaseConfig;
    }

    public MessageManager getMessageManager() {
        return messageManager;
    }

    public StorageProvider getStorage() {
        return storage;
    }

    public TeamManager getTeamManager() {
        return teamManager;
    }

    public NametagManager getNametagManager() {
        return nametagManager;
    }

    public ItemManager getItemManager() {
        return itemManager;
    }

    public TeamBackupManager getTeamBackupManager() {
        return teamBackupManager;
    }
}
