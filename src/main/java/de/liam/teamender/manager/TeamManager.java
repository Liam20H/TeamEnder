package de.liam.teamender.manager;

import de.liam.teamender.TeamEnderPlugin;
import de.liam.teamender.TeamInventoryHolder;
import de.liam.teamender.model.Team;
import de.liam.teamender.model.TeamRole;
import de.liam.teamender.storage.InventorySerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.HumanEntity;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class TeamManager {
    private final TeamEnderPlugin plugin;
    private final Map<UUID, Team> teamsById = new ConcurrentHashMap<>();
    private final Map<UUID, Team> teamsByPlayer = new ConcurrentHashMap<>();
    private final Map<String, Team> teamsByName = new ConcurrentHashMap<>();
    private final Map<UUID, Invite> invites = new ConcurrentHashMap<>();

    public TeamManager(TeamEnderPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        teamsById.clear();
        teamsByPlayer.clear();
        teamsByName.clear();
        try {
            for (Team team : plugin.getStorage().loadAll()) {
                teamsById.put(team.getId(), team);
                teamsByName.put(team.getName().toLowerCase(), team);
                for (UUID playerId : team.getMembers().keySet()) {
                    teamsByPlayer.put(playerId, team);
                }
                ensureLiveInventory(team);
                if (team.getPersistedInventory() != null) {
                    ItemStack[] items = InventorySerializer.deserialize(team.getPersistedInventory());
                    team.getLiveInventory().setContents(items);
                    team.setDirty(false);
                }
            }
        } catch (Exception exception) {
            plugin.getLogger().severe("Konnte Teams nicht laden: " + exception.getMessage());
        }
    }

    public Team getTeam(UUID teamId) {
        return teamsById.get(teamId);
    }

    public Team getTeamByName(String name) {
        return teamsByName.get(name.toLowerCase());
    }

    public Team getTeam(Player player) {
        return teamsByPlayer.get(player.getUniqueId());
    }

    public Team getTeam(UUID playerId) {
        return teamsByPlayer.get(playerId);
    }

    public Collection<Team> getTeams() {
        return teamsById.values();
    }

    public boolean nameAvailable(String name) {
        return teamsByName.get(name.toLowerCase()) == null;
    }

    public Team createTeam(Player owner, String name) {
        Team team = new Team(UUID.randomUUID(), name, "aqua", owner.getUniqueId(), plugin.getConfigManager().defaultSlots());
        team.getMembers().put(owner.getUniqueId(), TeamRole.OWNER);
        teamsById.put(team.getId(), team);
        teamsByName.put(name.toLowerCase(), team);
        teamsByPlayer.put(owner.getUniqueId(), team);
        ensureLiveInventory(team);
        saveTeamAsync(team);
        saveMemberAsync(team.getId(), owner.getUniqueId(), TeamRole.OWNER);
        plugin.getNametagManager().updateAll();
        return team;
    }

    public void ensureLiveInventory(Team team) {
        if (team.getLiveInventory() == null) {
            Inventory inventory = Bukkit.createInventory(
                    new TeamInventoryHolder(team),
                    team.getSlots(),
                    plugin.getMessageManager().raw("<color:" + team.getColor() + ">Team: " + team.getName()));
            team.setLiveInventory(inventory);
        }
    }

    public void saveTeamAsync(Team team) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                plugin.getStorage().saveTeam(team);
                team.setDirty(false);
            } catch (Exception exception) {
                plugin.getLogger().warning("Konnte Team nicht speichern: " + exception.getMessage());
            }
        });
    }

    public void saveTeamSync(Team team) {
        try {
            plugin.getStorage().saveTeam(team);
            team.setDirty(false);
        } catch (Exception exception) {
            plugin.getLogger().warning("Konnte Team nicht speichern: " + exception.getMessage());
        }
    }

    public void saveMemberAsync(UUID teamId, UUID playerId, TeamRole role) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                plugin.getStorage().saveMember(teamId, playerId, role, System.currentTimeMillis());
            } catch (Exception exception) {
                plugin.getLogger().warning("Konnte Mitglied nicht speichern: " + exception.getMessage());
            }
        });
    }

    public void deleteMemberAsync(UUID playerId) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                plugin.getStorage().deleteMember(playerId);
            } catch (Exception exception) {
                plugin.getLogger().warning("Konnte Mitglied nicht löschen: " + exception.getMessage());
            }
        });
    }

    public void invite(Player inviter, Player target) {
        invites.put(target.getUniqueId(), new Invite(inviter.getUniqueId(), getTeam(inviter).getId(),
                System.currentTimeMillis() + plugin.getConfigManager().inviteTimeoutSeconds() * 1000L));
    }

    public Invite getInvite(Player player) {
        Invite invite = invites.get(player.getUniqueId());
        if (invite == null) {
            return null;
        }
        if (invite.expiresAt() < System.currentTimeMillis()) {
            invites.remove(player.getUniqueId());
            return null;
        }
        return invite;
    }

    public void removeInvite(UUID playerId) {
        invites.remove(playerId);
    }

    public void addMember(Team team, UUID playerId, TeamRole role) {
        team.getMembers().put(playerId, role);
        teamsByPlayer.put(playerId, team);
        saveMemberAsync(team.getId(), playerId, role);
        plugin.getNametagManager().updateAll();
    }

    public void removeMember(Team team, UUID playerId) {
        team.getMembers().remove(playerId);
        teamsByPlayer.remove(playerId);
        deleteMemberAsync(playerId);
        plugin.getNametagManager().updateAll();
    }

    public boolean resizeTeam(Team team, int slots) {
        if (slots != 27 && slots != 54) {
            return false;
        }
        if (slots < team.getSlots()) {
            for (int index = slots; index < team.getLiveInventory().getSize(); index++) {
                if (team.getLiveInventory().getItem(index) != null) {
                    return false;
                }
            }
        }
        ItemStack[] oldContents = team.getLiveInventory().getContents();
        Inventory replacement = Bukkit.createInventory(new TeamInventoryHolder(team), slots,
                plugin.getMessageManager().raw("<color:" + team.getColor() + ">Team: " + team.getName()));
        for (int index = 0; index < Math.min(oldContents.length, slots); index++) {
            replacement.setItem(index, oldContents[index]);
        }
        for (HumanEntity player : new ArrayList<>(team.getLiveInventory().getViewers())) {
            player.closeInventory();
        }
        team.setSlots(slots);
        team.setLiveInventory(replacement);
        team.setDirty(true);
        saveTeamAsync(team);
        return true;
    }

    public void renameTeam(Team team, String name) {
        teamsByName.remove(team.getName().toLowerCase());
        team.setName(name);
        teamsByName.put(name.toLowerCase(), team);
        ensureLiveInventory(team);
        saveTeamAsync(team);
        plugin.getNametagManager().updateAll();
    }

    public void setColor(Team team, String color) {
        team.setColor(color);
        saveTeamAsync(team);
        plugin.getNametagManager().updateAll();
    }

    public void disband(Team team, boolean dropItems) {
        if (dropItems && team.getLiveInventory() != null) {
            for (ItemStack item : team.getLiveInventory().getContents()) {
                if (item != null) {
                    Player owner = Bukkit.getPlayer(team.getOwner());
                    if (owner != null) {
                        owner.getWorld().dropItemNaturally(owner.getLocation(), item);
                    }
                }
            }
        }
        teamsByName.remove(team.getName().toLowerCase());
        teamsById.remove(team.getId());
        for (UUID member : team.getMembers().keySet()) {
            teamsByPlayer.remove(member);
            deleteMemberAsync(member);
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                plugin.getStorage().deleteTeam(team.getId());
            } catch (Exception exception) {
                plugin.getLogger().warning("Konnte Team nicht löschen: " + exception.getMessage());
            }
        });
        plugin.getNametagManager().updateAll();
    }

    public boolean inventoryHasItems(Team team) {
        if (team.getLiveInventory() == null) {
            return false;
        }
        for (ItemStack item : team.getLiveInventory().getContents()) {
            if (item != null) {
                return true;
            }
        }
        return false;
    }

    public record Invite(UUID inviterId, UUID teamId, long expiresAt) {}

    public void saveAllDirtySync() {
        for (Team team : teamsById.values()) {
            if (team.isDirty()) {
                saveTeamSync(team);
            }
        }
    }
}
