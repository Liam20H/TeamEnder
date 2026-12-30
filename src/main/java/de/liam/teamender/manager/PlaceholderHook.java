package de.liam.teamender.manager;

import de.liam.teamender.TeamEnderPlugin;
import de.liam.teamender.model.Team;
import de.liam.teamender.model.TeamRole;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class PlaceholderHook extends PlaceholderExpansion {
    private final TeamEnderPlugin plugin;

    public PlaceholderHook(TeamEnderPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "teamender";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Liam";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onPlaceholderRequest(Player player, @NotNull String params) {
        if (player == null) {
            return "";
        }
        Team team = plugin.getTeamManager().getTeam(player);
        if (team == null) {
            return "";
        }
        return switch (params.toLowerCase()) {
            case "team" -> team.getName();
            case "team_colored" -> "<" + team.getColor() + ">" + team.getName();
            case "role" -> {
                TeamRole role = team.getMembers().get(player.getUniqueId());
                yield role == null ? "" : role.name();
            }
            case "color" -> team.getColor();
            default -> "";
        };
    }
}
