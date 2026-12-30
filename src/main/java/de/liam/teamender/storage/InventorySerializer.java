package de.liam.teamender.storage;

import org.bukkit.inventory.ItemStack;

public final class InventorySerializer {
    private InventorySerializer() {}

    public static byte[] serialize(ItemStack[] contents) {
        return ItemStack.serializeItemsAsBytes(contents);
    }

    public static ItemStack[] deserialize(byte[] data) {
        if (data == null || data.length == 0) {
            return new ItemStack[0];
        }
        return ItemStack.deserializeItemsFromBytes(data);
    }
}
