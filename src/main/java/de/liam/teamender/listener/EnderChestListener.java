package de.liam.teamender.listener;

import de.liam.teamender.TeamEnderPlugin;
import de.liam.teamender.model.Team;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.event.block.Action;

public class EnderChestListener implements Listener {
    private final TeamEnderPlugin plugin;

    public EnderChestListener(TeamEnderPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack held = event.getItem();
        boolean heldTeamChest = plugin.getItemManager().isTeamChest(held);
        boolean blockTeamChest = false;
        if (event.getClickedBlock() != null && event.getClickedBlock().getType() == Material.ENDER_CHEST
                && event.getClickedBlock().getState() instanceof TileState tileState) {
            Byte value = tileState.getPersistentDataContainer().get(
                    de.liam.teamender.manager.ItemManager.TEAM_CHEST_KEY, PersistentDataType.BYTE);
            blockTeamChest = Byte.valueOf((byte) 1).equals(value);
        }

        boolean shiftOpeningEnabled = plugin.getConfigManager().get()
                .getBoolean("chest.open-on-shift-right-click", true);
        if (!heldTeamChest && !(blockTeamChest
                && (!shiftOpeningEnabled || event.getPlayer().isSneaking()))) {
            return;
        }
        event.setCancelled(true);
        Team team = plugin.getTeamManager().getTeam(event.getPlayer());
        if (team == null) {
            plugin.getTeamManager();
            event.getPlayer().sendMessage(plugin.getMessageManager().message("not_in_team", null));
            return;
        }
        plugin.getTeamManager().ensureLiveInventory(team);
        event.getPlayer().openInventory(team.getLiveInventory());
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        if (!plugin.getItemManager().isTeamChest(event.getItemInHand())) {
            return;
        }
        Block block = event.getBlockPlaced();
        if (block.getState() instanceof TileState tileState) {
            tileState.getPersistentDataContainer().set(
                    de.liam.teamender.manager.ItemManager.TEAM_CHEST_KEY, PersistentDataType.BYTE, (byte) 1);
            tileState.update();
        }
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (block.getType() != Material.ENDER_CHEST
                || !(block.getState() instanceof TileState tileState)) {
            return;
        }
        Byte value = tileState.getPersistentDataContainer().get(
                de.liam.teamender.manager.ItemManager.TEAM_CHEST_KEY, PersistentDataType.BYTE);
        if (!Byte.valueOf((byte) 1).equals(value)) {
            return;
        }
        event.setDropItems(false);
        if (event.getPlayer().getGameMode() != GameMode.CREATIVE) {
            block.getWorld().dropItemNaturally(block.getLocation(), plugin.getItemManager().createTeamChestItem());
        }
    }
}
