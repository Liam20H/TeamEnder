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
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public class TeamManager {
    private static final long INVENTORY_LEASE_MILLIS = 30_000L;
    private final TeamEnderPlugin plugin;
    private final UUID serverId = UUID.randomUUID();
    private final Map<UUID, Team> teamsById = new ConcurrentHashMap<>();
    private final Map<UUID, Team> teamsByPlayer = new ConcurrentHashMap<>();
    private final Map<String, Team> teamsByName = new ConcurrentHashMap<>();
    private final Map<UUID, Invite> invites = new ConcurrentHashMap<>();
    private final java.util.Set<UUID> leasedInventories = ConcurrentHashMap.newKeySet();
    private final java.util.Set<UUID> openingInventories = ConcurrentHashMap.newKeySet();
    private final java.util.Set<UUID> releasingInventories = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean storageMigrationActive = new AtomicBoolean();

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
                teamsByName.put(team.getName().toLowerCase(Locale.ROOT), team);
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
        return teamsByName.get(name.toLowerCase(Locale.ROOT));
    }

    public Team getTeam(Player player) {
        return teamsByPlayer.get(player.getUniqueId());
    }

    public Team getPlayerTeam(UUID playerId) {
        return teamsByPlayer.get(playerId);
    }

    public Collection<Team> getTeams() {
        return teamsById.values();
    }

    public boolean nameAvailable(String name) {
        return teamsByName.get(name.toLowerCase(Locale.ROOT)) == null;
    }

    public Team createTeam(Player owner, String name) {
        Team team = new Team(UUID.randomUUID(), name, "aqua", owner.getUniqueId(), plugin.getConfigManager().defaultSlots());
        team.getMembers().put(owner.getUniqueId(), TeamRole.OWNER);
        teamsById.put(team.getId(), team);
        teamsByName.put(name.toLowerCase(Locale.ROOT), team);
        team.setDirty(true);
        teamsByPlayer.put(owner.getUniqueId(), team);
        ensureLiveInventory(team);
        saveTeamAsync(team, () -> saveMemberAsync(team.getId(), owner.getUniqueId(), TeamRole.OWNER));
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
        saveTeamAsync(team, null);
    }

    private void saveTeamAsync(Team team, Runnable onSuccess) {
        byte[] inventoryData = team.getLiveInventory() == null
                ? team.getPersistedInventory()
                : InventorySerializer.serialize(team.getLiveInventory().getContents());
        long savedVersion = team.getDirtyVersion();
        Team snapshot = new Team(team.getId(), team.getName(), team.getColor(), team.getOwner(), team.getSlots());
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                synchronized (team) {
                    if (teamsById.get(team.getId()) != team) {
                        return;
                    }
                    plugin.getStorage().saveTeam(snapshot, inventoryData, serverId);
                    team.markSaved(savedVersion);
                }
                if (onSuccess != null) {
                    Bukkit.getScheduler().runTask(plugin, onSuccess);
                }
            } catch (Exception exception) {
                plugin.getLogger().warning("Konnte Team nicht speichern: " + exception.getMessage());
            }
        });
    }

    public void saveTeamSync(Team team) {
        try {
            byte[] inventoryData = team.getLiveInventory() == null
                    ? team.getPersistedInventory()
                    : InventorySerializer.serialize(team.getLiveInventory().getContents());
            long savedVersion = team.getDirtyVersion();
            Team snapshot = new Team(team.getId(), team.getName(), team.getColor(), team.getOwner(), team.getSlots());
            plugin.getStorage().saveTeam(snapshot, inventoryData, serverId);
            team.markSaved(savedVersion);
        } catch (Exception exception) {
            plugin.getLogger().warning("Konnte Team nicht speichern: " + exception.getMessage());
        }
    }

    public void openTeamInventory(Player player, Team team) {
        if (storageMigrationActive.get()) {
            player.sendMessage(plugin.getMessageManager().message("migration_in_progress", null));
            return;
        }
        UUID teamId = team.getId();
        if (releasingInventories.contains(teamId)) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> openTeamInventory(player, team), 5L);
            return;
        }
        if (leasedInventories.contains(teamId) && !openingInventories.contains(teamId)) {
            ensureLiveInventory(team);
            player.openInventory(team.getLiveInventory());
            return;
        }
        if (!openingInventories.add(teamId)) {
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean acquired = false;
            Team latest = null;
            Exception failure = null;
            try {
                long now = System.currentTimeMillis();
                acquired = plugin.getStorage().acquireInventoryLease(
                        teamId, serverId, now, now + INVENTORY_LEASE_MILLIS);
                if (acquired) {
                    latest = plugin.getStorage().loadTeam(teamId);
                }
            } catch (Exception exception) {
                failure = exception;
            }
            boolean leaseAcquired = acquired;
            Team latestTeam = latest;
            Exception loadFailure = failure;
            Bukkit.getScheduler().runTask(plugin, () -> {
                openingInventories.remove(teamId);
                if (loadFailure != null) {
                    plugin.getLogger().warning("Team-Kisten-Sperre konnte nicht geladen werden: "
                            + loadFailure.getMessage());
                    player.sendMessage(plugin.getMessageManager().message("chest_open_failed", null));
                    if (leaseAcquired) {
                        releaseLeaseAsync(teamId);
                    }
                    return;
                }
                if (!leaseAcquired) {
                    player.sendMessage(plugin.getMessageManager().message("chest_busy", null));
                    return;
                }
                if (latestTeam == null) {
                    releaseLeaseAsync(teamId);
                    player.sendMessage(plugin.getMessageManager().message("not_in_team", null));
                    return;
                }
                try {
                    refreshCachedTeam(team, latestTeam);
                } catch (RuntimeException exception) {
                    plugin.getLogger().warning("Team-Kiste konnte nicht aktualisiert werden: "
                            + exception.getMessage());
                    player.sendMessage(plugin.getMessageManager().message("chest_open_failed", null));
                    releaseLeaseAsync(teamId);
                    return;
                }
                if (!player.isOnline()
                        || (!player.hasPermission("teamender.admin")
                        && getTeam(player) != team)) {
                    releaseLeaseAsync(teamId);
                    return;
                }
                leasedInventories.add(teamId);
                try {
                    player.openInventory(team.getLiveInventory());
                } catch (RuntimeException exception) {
                    leasedInventories.remove(teamId);
                    plugin.getLogger().warning("Team-Kiste konnte nicht geöffnet werden: "
                            + exception.getMessage());
                    player.sendMessage(plugin.getMessageManager().message("chest_open_failed", null));
                    releaseLeaseAsync(teamId);
                }
            });
        });
    }

    private void refreshCachedTeam(Team team, Team latest) {
        teamsByName.remove(team.getName().toLowerCase(Locale.ROOT));
        for (UUID memberId : team.getMembers().keySet()) {
            teamsByPlayer.remove(memberId, team);
        }
        team.setName(latest.getName());
        team.setColor(latest.getColor());
        team.setOwner(latest.getOwner());
        team.setSlots(latest.getSlots());
        team.getMembers().clear();
        team.getMembers().putAll(latest.getMembers());
        for (UUID memberId : team.getMembers().keySet()) {
            teamsByPlayer.put(memberId, team);
        }
        teamsByName.put(team.getName().toLowerCase(Locale.ROOT), team);

        team.setLiveInventory(Bukkit.createInventory(
                new TeamInventoryHolder(team),
                team.getSlots(),
                plugin.getMessageManager().raw("<color:" + team.getColor() + ">Team: " + team.getName())));
        byte[] inventoryData = latest.getPersistedInventory();
        ItemStack[] contents = inventoryData == null
                ? new ItemStack[team.getSlots()]
                : InventorySerializer.deserialize(inventoryData);
        if (contents.length != team.getSlots()) {
            ItemStack[] resized = new ItemStack[team.getSlots()];
            System.arraycopy(contents, 0, resized, 0, Math.min(contents.length, resized.length));
            contents = resized;
        }
        team.getLiveInventory().setContents(contents);
        team.setPersistedInventory(inventoryData);
        team.setDirty(false);
    }

    public boolean hasInventoryLease(UUID teamId) {
        return leasedInventories.contains(teamId);
    }

    public Collection<Team> getLeasedTeams() {
        return leasedInventories.stream().map(teamsById::get).filter(java.util.Objects::nonNull).toList();
    }

    public void maintainInventoryLease(Team team) {
        UUID teamId = team.getId();
        if (!leasedInventories.contains(teamId)) {
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean renewed;
            try {
                renewed = plugin.getStorage().renewInventoryLease(
                        teamId, serverId, System.currentTimeMillis() + INVENTORY_LEASE_MILLIS);
            } catch (Exception exception) {
                plugin.getLogger().warning("Team-Kisten-Sperre konnte nicht verlängert werden: "
                        + exception.getMessage());
                renewed = false;
            }
            boolean leaseRenewed = renewed;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!leaseRenewed) {
                    loseInventoryLease(team);
                    return;
                }
                if (!team.getLiveInventory().getViewers().isEmpty()) {
                    return;
                }
                if (team.isDirty()) {
                    saveTeamAsync(team, () -> releaseLeaseIfUnused(team));
                } else {
                    releaseLeaseIfUnused(team);
                }
            });
        });
    }

    private void releaseLeaseIfUnused(Team team) {
        if (!team.getLiveInventory().getViewers().isEmpty()
                || !leasedInventories.contains(team.getId())) {
            return;
        }
        releaseLeaseAsync(team.getId());
    }

    private void releaseLeaseAsync(UUID teamId) {
        if (!releasingInventories.add(teamId)) {
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                plugin.getStorage().releaseInventoryLease(teamId, serverId);
            } catch (Exception exception) {
                plugin.getLogger().warning("Team-Kisten-Sperre konnte nicht freigegeben werden: "
                        + exception.getMessage());
                releasingInventories.remove(teamId);
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                releasingInventories.remove(teamId);
                leasedInventories.remove(teamId);
            });
        });
    }

    private void loseInventoryLease(Team team) {
        leasedInventories.remove(team.getId());
        for (HumanEntity viewer : new ArrayList<>(team.getLiveInventory().getViewers())) {
            viewer.sendMessage(plugin.getMessageManager().message("chest_lock_lost", null));
            viewer.closeInventory();
        }
    }

    public void onTeamInventoryClosed(Team team) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!leasedInventories.contains(team.getId())
                    || !team.getLiveInventory().getViewers().isEmpty()) {
                return;
            }
            saveTeamAsync(team, () -> releaseLeaseIfUnused(team));
        });
    }

    public void saveMemberAsync(UUID teamId, UUID playerId, TeamRole role) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Team team = teamsById.get(teamId);
            if (team == null) {
                return;
            }
            try {
                synchronized (team) {
                    if (teamsById.get(teamId) == team) {
                        plugin.getStorage().saveMember(teamId, playerId, role, System.currentTimeMillis());
                    }
                }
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

    public void invite(UUID inviterId, UUID targetId, UUID teamId) {
        invites.put(targetId, new Invite(inviterId, teamId,
                System.currentTimeMillis() + plugin.getConfigManager().inviteTimeoutSeconds() * 1000L));
    }

    public Invite getInvite(Player player) {
        return getInvite(player.getUniqueId());
    }

    public Invite getInvite(UUID playerId) {
        Invite invite = invites.get(playerId);
        if (invite == null) {
            return null;
        }
        if (invite.expiresAt() < System.currentTimeMillis()) {
            invites.remove(playerId);
            return null;
        }
        return invite;
    }

    public void removeInvite(UUID playerId) {
        invites.remove(playerId);
    }

    public boolean addMember(Team team, UUID playerId, TeamRole role) {
        if (team.getMembers().size() >= plugin.getConfigManager().maxMembers()
                || teamsByPlayer.containsKey(playerId)) {
            return false;
        }
        team.getMembers().put(playerId, role);
        teamsByPlayer.put(playerId, team);
        saveMemberAsync(team.getId(), playerId, role);
        plugin.getNametagManager().updateAll();
        return true;
    }

    public boolean changeRole(Team team, UUID playerId, TeamRole role) {
        if (playerId.equals(team.getOwner()) || !team.getMembers().containsKey(playerId)
                || (role != TeamRole.MODERATOR && role != TeamRole.MEMBER)) {
            return false;
        }
        team.getMembers().put(playerId, role);
        saveMemberAsync(team.getId(), playerId, role);
        return true;
    }

    public boolean canManageTeam(Team team, UUID playerId) {
        TeamRole role = team.getMembers().get(playerId);
        return role == TeamRole.OWNER || role == TeamRole.MODERATOR;
    }

    public boolean transferOwnership(Team team, UUID newOwner) {
        if (!team.getMembers().containsKey(newOwner)) {
            return false;
        }
        UUID previousOwner = team.getOwner();
        if (previousOwner.equals(newOwner)) {
            return true;
        }
        team.getMembers().put(previousOwner, TeamRole.MEMBER);
        team.getMembers().put(newOwner, TeamRole.OWNER);
        team.setOwner(newOwner);
        team.setDirty(true);
        saveMemberAsync(team.getId(), previousOwner, TeamRole.MEMBER);
        saveMemberAsync(team.getId(), newOwner, TeamRole.OWNER);
        saveTeamAsync(team);
        plugin.getNametagManager().updateAll();
        return true;
    }

    public void broadcastTeamChat(Team team, Player sender, String message) {
        for (UUID memberId : team.getMembers().keySet()) {
            Player recipient = Bukkit.getPlayer(memberId);
            if (recipient != null) {
                recipient.sendMessage(plugin.getMessageManager().raw("<dark_gray>[<aqua>" + team.getName()
                        + "</aqua>] </dark_gray>").append(
                        net.kyori.adventure.text.Component.text(sender.getName() + ": " + message)));
            }
        }
    }

    public void removeMember(Team team, UUID playerId) {
        team.getMembers().remove(playerId);
        teamsByPlayer.remove(playerId);
        deleteMemberAsync(playerId);
        plugin.getNametagManager().updateAll();
    }

    public boolean resizeTeam(Team team, int slots) {
        if (!hasInventoryLease(team.getId()) || team.getLiveInventory() == null
                || slots != 27 && slots != 54) {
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
        teamsByName.remove(team.getName().toLowerCase(Locale.ROOT));
        team.setName(name);
        teamsByName.put(name.toLowerCase(Locale.ROOT), team);
        team.setDirty(true);
        ensureLiveInventory(team);
        saveTeamAsync(team);
        plugin.getNametagManager().updateAll();
    }

    public void setColor(Team team, String color) {
        team.setColor(color);
        team.setDirty(true);
        saveTeamAsync(team);
        plugin.getNametagManager().updateAll();
    }

    public boolean disband(Team team, boolean dropItems, Consumer<Boolean> completion) {
        if (!hasInventoryLease(team.getId())) {
            return false;
        }
        Player owner = Bukkit.getPlayer(team.getOwner());
        if (dropItems && owner == null) {
            return false;
        }
        org.bukkit.Location dropLocation = owner == null ? null : owner.getLocation().clone();
        ItemStack[] itemsToDrop = dropItems && team.getLiveInventory() != null
                ? team.getLiveInventory().getContents().clone()
                : new ItemStack[0];
        leasedInventories.remove(team.getId());
        if (team.getLiveInventory() != null) {
            for (HumanEntity viewer : new ArrayList<>(team.getLiveInventory().getViewers())) {
                viewer.closeInventory();
            }
        }
        teamsByName.remove(team.getName().toLowerCase(Locale.ROOT));
        teamsById.remove(team.getId());
        for (UUID member : team.getMembers().keySet()) {
            teamsByPlayer.remove(member, team);
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Exception failure = null;
            try {
                synchronized (team) {
                    plugin.getStorage().deleteTeam(team.getId());
                }
            } catch (Exception exception) {
                failure = exception;
            }
            Exception deleteFailure = failure;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (deleteFailure != null) {
                    plugin.getLogger().warning("Konnte Team nicht löschen: " + deleteFailure.getMessage());
                    teamsById.put(team.getId(), team);
                    teamsByName.put(team.getName().toLowerCase(Locale.ROOT), team);
                    for (UUID member : team.getMembers().keySet()) {
                        teamsByPlayer.put(member, team);
                    }
                    leasedInventories.add(team.getId());
                    completion.accept(false);
                    return;
                }
                if (dropLocation != null && dropLocation.getWorld() != null) {
                    for (ItemStack item : itemsToDrop) {
                        if (item != null) {
                            dropLocation.getWorld().dropItemNaturally(dropLocation, item);
                        }
                    }
                }
                plugin.getNametagManager().updateAll();
                completion.accept(true);
            });
        });
        return true;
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

    public boolean beginStorageMigration() {
        return storageMigrationActive.compareAndSet(false, true);
    }

    public void finishStorageMigration() {
        storageMigrationActive.set(false);
    }

    public boolean isStorageMigrationActive() {
        return storageMigrationActive.get();
    }

    public void shutdown() {
        saveAllDirtySync();
        for (UUID teamId : leasedInventories) {
            try {
                plugin.getStorage().releaseInventoryLease(teamId, serverId);
            } catch (Exception exception) {
                plugin.getLogger().warning("Team-Kisten-Sperre konnte beim Shutdown nicht freigegeben werden: "
                        + exception.getMessage());
            }
        }
        leasedInventories.clear();
    }
}
