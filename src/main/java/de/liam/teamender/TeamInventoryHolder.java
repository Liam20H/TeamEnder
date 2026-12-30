package de.liam.teamender;

import de.liam.teamender.model.Team;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public class TeamInventoryHolder implements InventoryHolder {
    private final Team team;

    public TeamInventoryHolder(Team team) {
        this.team = team;
    }

    public Team getTeam() {
        return team;
    }

    @Override
    public Inventory getInventory() {
        return team.getLiveInventory();
    }
}
