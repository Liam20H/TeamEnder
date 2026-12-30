package de.liam.teamender.model;

import org.bukkit.inventory.Inventory;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public class Team {
    private final UUID id;
    private String name;
    private String color;
    private UUID owner;
    private int slots;
    private final Map<UUID, TeamRole> members = new ConcurrentHashMap<>();
    private Inventory liveInventory;
    private byte[] persistedInventory;
    private volatile boolean dirty;
    private final AtomicLong dirtyVersion = new AtomicLong();

    public Team(UUID id, String name, String color, UUID owner, int slots) {
        this.id = id;
        this.name = name;
        this.color = color;
        this.owner = owner;
        this.slots = slots;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }
    public UUID getOwner() { return owner; }
    public void setOwner(UUID owner) { this.owner = owner; }
    public int getSlots() { return slots; }
    public void setSlots(int slots) { this.slots = slots; }
    public Map<UUID, TeamRole> getMembers() { return members; }
    public Inventory getLiveInventory() { return liveInventory; }
    public void setLiveInventory(Inventory liveInventory) { this.liveInventory = liveInventory; }
    public byte[] getPersistedInventory() { return persistedInventory; }
    public void setPersistedInventory(byte[] persistedInventory) { this.persistedInventory = persistedInventory; }
    public boolean isDirty() { return dirty; }
    public void setDirty(boolean dirty) {
        if (dirty) {
            dirtyVersion.incrementAndGet();
        }
        this.dirty = dirty;
    }
    public long getDirtyVersion() { return dirtyVersion.get(); }
    public void markSaved(long savedVersion) {
        if (dirtyVersion.get() == savedVersion) {
            dirty = false;
        }
    }
}
