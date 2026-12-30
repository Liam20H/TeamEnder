package de.liam.teamender.listener;

import de.liam.teamender.TeamEnderPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class PlayerConnectionListener implements Listener {
    private final TeamEnderPlugin plugin;

    public PlayerConnectionListener(TeamEnderPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        plugin.getNametagManager().updatePlayer(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        de.liam.teamender.model.Team team = plugin.getTeamManager().getTeam(event.getPlayer());
        if (team != null && team.isDirty()) {
            plugin.getTeamManager().saveTeamAsync(team);
        }
    }
}
