package de.liam.teamender.listener;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public class AdminGuiHolder implements InventoryHolder {
    private final int page;
    private final String filter;
    private Inventory inventory;

    public AdminGuiHolder(int page, String filter) {
        this.page = page;
        this.filter = filter;
    }

    public int getPage() {
        return page;
    }

    public String getFilter() {
        return filter;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
