package de.liam.teamender.manager;

import de.liam.teamender.TeamEnderPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

public class ItemManager {
    public static final NamespacedKey TEAM_CHEST_KEY = NamespacedKey.fromString("teamender:team_chest");
    private final TeamEnderPlugin plugin;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    public ItemManager(TeamEnderPlugin plugin) {
        this.plugin = plugin;
    }

    public ItemStack createTeamChestItem() {
        ItemStack item = new ItemStack(Material.ENDER_CHEST);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String name = plugin.getConfigManager().get().getString("chest.item-name",
                    "<aqua><bold>Team-Enderkiste</bold></aqua>");
            meta.displayName(miniMessage.deserialize(name));
            List<String> lore = plugin.getConfigManager().get().getStringList("chest.item-lore");
            List<Component> components = new ArrayList<>();
            for (String line : lore) {
                components.add(miniMessage.deserialize(line));
            }
            meta.lore(components);
            meta.getPersistentDataContainer().set(TEAM_CHEST_KEY, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean isTeamChest(ItemStack item) {
        if (item == null || item.getType() != Material.ENDER_CHEST || !item.hasItemMeta()) {
            return false;
        }
        Byte value = item.getItemMeta().getPersistentDataContainer().get(TEAM_CHEST_KEY, PersistentDataType.BYTE);
        return Byte.valueOf((byte) 1).equals(value);
    }

    public void registerCraftingRecipes() {
        if (!plugin.getConfigManager().get().getBoolean("chest.crafting-conversion-enabled", true)) {
            return;
        }
        ShapelessRecipe toTeam = new ShapelessRecipe(
                new NamespacedKey(plugin, "vanilla_to_team_chest"), createTeamChestItem());
        toTeam.addIngredient(Material.ENDER_CHEST);
        Bukkit.addRecipe(toTeam);

        ShapelessRecipe toVanilla = new ShapelessRecipe(
                new NamespacedKey(plugin, "team_to_vanilla_chest"),
                new ItemStack(Material.ENDER_CHEST));
        toVanilla.addIngredient(Material.ENDER_CHEST);
        Bukkit.addRecipe(toVanilla);
    }

    public void unregisterCraftingRecipes() {
        Bukkit.removeRecipe(new NamespacedKey(plugin, "vanilla_to_team_chest"));
        Bukkit.removeRecipe(new NamespacedKey(plugin, "team_to_vanilla_chest"));
    }
}
