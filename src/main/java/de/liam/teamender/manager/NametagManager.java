package de.liam.teamender.manager;

import de.liam.teamender.TeamEnderPlugin;
import de.liam.teamender.model.Team;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;

public class NametagManager {
    private final TeamEnderPlugin plugin;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    public NametagManager(TeamEnderPlugin plugin) {
        this.plugin = plugin;
    }

    public void updateAll() {
        if (!plugin.getConfigManager().get().getBoolean("nametag.enabled", true)) {
            clearAll();
            return;
        }
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        for (org.bukkit.scoreboard.Team oldTeam : scoreboard.getTeams()) {
            if (oldTeam.getName().startsWith("te_")) {
                oldTeam.unregister();
            }
        }
        for (Team team : plugin.getTeamManager().getTeams()) {
            String teamName = "te_" + team.getId().toString().replace("-", "").substring(0, 12);
            org.bukkit.scoreboard.Team scoreboardTeam = scoreboard.registerNewTeam(teamName);
            applyFormat(scoreboardTeam, team);
            for (java.util.UUID memberId : team.getMembers().keySet()) {
                Player member = Bukkit.getPlayer(memberId);
                if (member != null) {
                    scoreboardTeam.addEntry(member.getName());
                }
            }
        }
    }

    private void applyFormat(org.bukkit.scoreboard.Team scoreboardTeam, Team team) {
        String format = plugin.getConfigManager().get().getString("nametag.format",
                " <dark_gray>[<%color%>%team%</%color%>]</dark_gray>");
        format = format.replace("%team%", team.getName()).replace("%color%", team.getColor());
        Component component = miniMessage.deserialize(format);
        String position = plugin.getConfigManager().get().getString("nametag.position", "SUFFIX").toUpperCase();
        if ("PREFIX".equals(position)) {
            scoreboardTeam.prefix(component);
        } else {
            scoreboardTeam.suffix(component);
        }
    }

    public void updatePlayer(Player player) {
        updateAll();
    }

    public void clearAll() {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        for (org.bukkit.scoreboard.Team team : scoreboard.getTeams()) {
            if (team.getName().startsWith("te_")) {
                team.unregister();
            }
        }
    }
}
