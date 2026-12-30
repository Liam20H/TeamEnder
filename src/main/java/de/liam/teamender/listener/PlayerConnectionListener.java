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
        var invite = plugin.getTeamManager().getInvite(event.getPlayer());
        if (invite != null) {
            var team = plugin.getTeamManager().getTeam(invite.teamId());
            if (team != null) {
                var inviter = plugin.getServer().getOfflinePlayer(invite.inviterId());
                event.getPlayer().sendMessage(plugin.getMessageManager().message("invite_received",
                        java.util.Map.of("player", inviter.getName() == null ? "Spieler" : inviter.getName(),
                                "team", team.getName())));
            } else {
                plugin.getTeamManager().removeInvite(event.getPlayer().getUniqueId());
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        de.liam.teamender.model.Team team = plugin.getTeamManager().getTeam(event.getPlayer());
        if (team != null && team.isDirty()) {
            plugin.getTeamManager().saveTeamAsync(team);
        }
    }
}
