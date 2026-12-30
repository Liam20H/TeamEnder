package de.liam.teamender.listener;

import de.liam.teamender.TeamEnderPlugin;
import de.liam.teamender.manager.ItemManager;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;

public class CraftingListener implements Listener {
    private final TeamEnderPlugin plugin;

    public CraftingListener(TeamEnderPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPrepare(PrepareItemCraftEvent event) {
        if (!plugin.getConfigManager().get().getBoolean("chest.crafting-conversion-enabled", true)) {
            return;
        }
        ItemStack[] matrix = event.getInventory().getMatrix();
        int chestCount = 0;
        boolean teamChest = false;
        boolean vanillaChest = false;
        for (ItemStack item : matrix) {
            if (item == null || item.getType() != Material.ENDER_CHEST) {
                continue;
            }
            chestCount++;
            if (plugin.getItemManager().isTeamChest(item)) {
                teamChest = true;
            } else {
                vanillaChest = true;
            }
        }
        if (chestCount != 1) {
            event.getInventory().setResult(null);
            return;
        }
        if (teamChest == vanillaChest) {
            event.getInventory().setResult(null);
        } else if (teamChest) {
            event.getInventory().setResult(new ItemStack(Material.ENDER_CHEST));
        } else {
            event.getInventory().setResult(plugin.getItemManager().createTeamChestItem());
        }
    }
}
