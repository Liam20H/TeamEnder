package de.liam.teamender.storage;

import de.liam.teamender.model.Team;
import de.liam.teamender.model.TeamRole;

import java.util.List;
import java.util.UUID;

public interface StorageProvider extends AutoCloseable {
    void initialize() throws Exception;
    List<Team> loadAll() throws Exception;
    default Team loadTeam(UUID teamId) throws Exception {
        return loadAll().stream().filter(team -> team.getId().equals(teamId)).findFirst().orElse(null);
    }
    void saveTeam(Team team, byte[] inventoryData, UUID leaseOwner) throws Exception;
    default boolean acquireInventoryLease(UUID teamId, UUID serverId, long now, long expiresAt) throws Exception {
        return true;
    }
    default boolean renewInventoryLease(UUID teamId, UUID serverId, long expiresAt) throws Exception {
        return true;
    }
    default void releaseInventoryLease(UUID teamId, UUID serverId) throws Exception {}
    void deleteTeam(UUID teamId) throws Exception;
    void saveMember(UUID teamId, UUID playerId, TeamRole role, long joinedAt) throws Exception;
    void deleteMember(UUID playerId) throws Exception;
}
