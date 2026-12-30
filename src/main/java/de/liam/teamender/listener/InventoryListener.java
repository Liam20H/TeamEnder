package de.liam.teamender.listener;

import de.liam.teamender.TeamEnderPlugin;
import de.liam.teamender.TeamInventoryHolder;
import de.liam.teamender.model.Team;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public class InventoryListener implements Listener {
    private final TeamEnderPlugin plugin;

    public InventoryListener(TeamEnderPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof AdminGuiHolder holder) {
            event.setCancelled(true);
            if (event.getClickedInventory() != event.getView().getTopInventory()) {
                return;
            }
            ItemStack item = event.getCurrentItem();
            if (item == null || !item.hasItemMeta()) {
                return;
            }
            var data = item.getItemMeta().getPersistentDataContainer();
            String action = data.get(
                    org.bukkit.NamespacedKey.fromString("teamender:admin_action"),
                    org.bukkit.persistence.PersistentDataType.STRING);
            if (action != null) {
                if (!action.equals("filter")) {
                    org.bukkit.command.PluginCommand command = plugin.getCommand("teamchest");
                    if (command != null && command.getExecutor() instanceof
                            de.liam.teamender.command.TeamChestCommand executor) {
                        int page = holder.getPage() + (action.equals("next") ? 1 : -1);
                        executor.openAdminGui((org.bukkit.entity.Player) event.getWhoClicked(),
                                page, holder.getFilter());
                    }
                }
                return;
            }
            String teamId = data.get(
                    org.bukkit.NamespacedKey.fromString("teamender:admin_team"),
                    org.bukkit.persistence.PersistentDataType.STRING);
            if (teamId == null) {
                return;
            }
            java.util.UUID parsedId;
            try {
                parsedId = java.util.UUID.fromString(teamId);
            } catch (IllegalArgumentException exception) {
                return;
            }
            de.liam.teamender.model.Team team = plugin.getTeamManager().getTeam(parsedId);
            if (team == null) {
                return;
            }
            org.bukkit.entity.Player player = (org.bukkit.entity.Player) event.getWhoClicked();
            if (event.isRightClick()) {
                player.sendMessage(plugin.getMessageManager().message("prefix", null)
                        .append(net.kyori.adventure.text.Component.text(" Team: " + team.getName())));
                for (java.util.UUID memberId : team.getMembers().keySet()) {
                    org.bukkit.OfflinePlayer member = plugin.getServer().getOfflinePlayer(memberId);
                    player.sendMessage(net.kyori.adventure.text.Component.text(
                            "- " + member.getName() + " (" + team.getMembers().get(memberId) + ")"));
                }
            } else {
                plugin.getTeamManager().openTeamInventory(player, team);
            }
            return;
        }
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof TeamInventoryHolder holder)) {
            return;
        }
        Team team = holder.getTeam();
        if (!plugin.getTeamManager().hasInventoryLease(team.getId())) {
            event.setCancelled(true);
            event.getWhoClicked().sendMessage(plugin.getMessageManager().message("chest_lock_lost", null));
            return;
        }
        if (event.getCurrentItem() != null && isBlacklisted(event.getCurrentItem())) {
            if (event.getClickedInventory() == top) {
                event.setCancelled(true);
                return;
            }
        }
        if (event.getCursor() != null && isBlacklisted(event.getCursor())) {
            if (event.getRawSlot() < top.getSize()) {
                event.setCancelled(true);
                return;
            }
        }
        team.setDirty(true);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getInventory().getHolder() instanceof TeamInventoryHolder holder)) {
            return;
        }
        if (!plugin.getTeamManager().hasInventoryLease(holder.getTeam().getId())) {
            event.setCancelled(true);
            event.getWhoClicked().sendMessage(plugin.getMessageManager().message("chest_lock_lost", null));
            return;
        }
        for (ItemStack item : event.getNewItems().values()) {
            if (isBlacklisted(item)) {
                event.setCancelled(true);
                return;
            }
        }
        holder.getTeam().setDirty(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof TeamInventoryHolder holder)) {
            return;
        }
        plugin.getTeamManager().onTeamInventoryClosed(holder.getTeam());
    }

    private boolean isBlacklisted(ItemStack item) {
        if (item == null) {
            return false;
        }
        List<String> materials = plugin.getConfigManager().get().getStringList("chest.blacklist-materials");
        try {
            return materials.stream().anyMatch(name -> item.getType() == Material.valueOf(name.toUpperCase()));
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
