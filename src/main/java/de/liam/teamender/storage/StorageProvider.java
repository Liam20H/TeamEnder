package de.liam.teamender.storage;

import de.liam.teamender.model.Team;
import de.liam.teamender.model.TeamRole;

import java.util.List;
import java.util.UUID;

public interface StorageProvider extends AutoCloseable {
    void initialize() throws Exception;
    List<Team> loadAll() throws Exception;
    void saveTeam(Team team, byte[] inventoryData) throws Exception;
    void deleteTeam(UUID teamId) throws Exception;
    void saveMember(UUID teamId, UUID playerId, TeamRole role, long joinedAt) throws Exception;
    void deleteMember(UUID playerId) throws Exception;
}
