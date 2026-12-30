package de.liam.teamender.manager;

import de.liam.teamender.TeamEnderPlugin;
import de.liam.teamender.model.Team;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

public class SaveScheduler {
    private final TeamEnderPlugin plugin;
    private BukkitTask task;
    private BukkitTask leaseTask;

    public SaveScheduler(TeamEnderPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        long ticks = plugin.getConfigManager().autoSaveMinutes() * 60L * 20L;
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Team team : plugin.getTeamManager().getTeams()) {
                if (team.isDirty()) {
                    plugin.getTeamManager().saveTeamAsync(team);
                }
            }
        }, ticks, ticks);
        leaseTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Team team : plugin.getTeamManager().getLeasedTeams()) {
                plugin.getTeamManager().maintainInventoryLease(team);
            }
        }, 100L, 100L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (leaseTask != null) {
            leaseTask.cancel();
            leaseTask = null;
        }
    }
}
