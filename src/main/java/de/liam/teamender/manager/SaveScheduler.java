package de.liam.teamender.manager;

import de.liam.teamender.TeamEnderPlugin;
import de.liam.teamender.model.Team;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

public class SaveScheduler {
    private final TeamEnderPlugin plugin;
    private BukkitTask task;

    public SaveScheduler(TeamEnderPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        long ticks = plugin.getConfigManager().autoSaveMinutes() * 60L * 20L;
        task = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, () -> {
            for (Team team : plugin.getTeamManager().getTeams()) {
                if (team.isDirty()) {
                    plugin.getTeamManager().saveTeamAsync(team);
                }
            }
        }, ticks, ticks);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }
}
