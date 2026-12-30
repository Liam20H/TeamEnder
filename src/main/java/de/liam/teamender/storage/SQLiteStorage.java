package de.liam.teamender.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import de.liam.teamender.model.Team;
import de.liam.teamender.model.TeamRole;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class SQLiteStorage implements StorageProvider {
    private final File databaseFile;
    private HikariDataSource dataSource;

    public SQLiteStorage(File databaseFile) {
        this.databaseFile = databaseFile;
    }

    @Override
    public void initialize() throws Exception {
        File parent = databaseFile.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:sqlite:" + databaseFile.getAbsolutePath());
        config.setMaximumPoolSize(4);
        config.setPoolName("TeamEnder-SQLite");
        dataSource = new HikariDataSource(config);

        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS te_teams (
                    team_id CHAR(36) PRIMARY KEY,
                    name VARCHAR(16) NOT NULL UNIQUE,
                    color VARCHAR(32) NOT NULL DEFAULT 'aqua',
                    owner_uuid CHAR(36) NOT NULL,
                    slots INT NOT NULL DEFAULT 27,
                    inventory_data BLOB,
                    updated_at BIGINT NOT NULL
                )
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS te_members (
                    player_uuid CHAR(36) PRIMARY KEY,
                    team_id CHAR(36) NOT NULL,
                    role VARCHAR(16) NOT NULL,
                    joined_at BIGINT NOT NULL,
                    FOREIGN KEY (team_id) REFERENCES te_teams(team_id) ON DELETE CASCADE
                )
                """);
        }
    }

    @Override
    public List<Team> loadAll() throws Exception {
        List<Team> teams = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT team_id, name, color, owner_uuid, slots, inventory_data FROM te_teams");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                Team team = new Team(
                        UUID.fromString(result.getString("team_id")),
                        result.getString("name"),
                        result.getString("color"),
                        UUID.fromString(result.getString("owner_uuid")),
                        result.getInt("slots"));
                byte[] inventoryData = result.getBytes("inventory_data");
                team.setPersistedInventory(inventoryData);
                teams.add(team);
            }
        }

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT player_uuid, team_id, role FROM te_members");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                UUID teamId = UUID.fromString(result.getString("team_id"));
                for (Team team : teams) {
                    if (team.getId().equals(teamId)) {
                        team.getMembers().put(UUID.fromString(result.getString("player_uuid")),
                                TeamRole.valueOf(result.getString("role")));
                        break;
                    }
                }
            }
        }
        return teams;
    }

    @Override
    public void saveTeam(Team team) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                 INSERT INTO te_teams(team_id, name, color, owner_uuid, slots, inventory_data, updated_at)
                 VALUES (?, ?, ?, ?, ?, ?, ?)
                 ON CONFLICT(team_id) DO UPDATE SET
                    name = excluded.name,
                    color = excluded.color,
                    owner_uuid = excluded.owner_uuid,
                    slots = excluded.slots,
                    inventory_data = excluded.inventory_data,
                    updated_at = excluded.updated_at
                 """)) {
            byte[] inventoryData = team.getLiveInventory() == null
                    ? null
                    : InventorySerializer.serialize(team.getLiveInventory().getContents());
            statement.setString(1, team.getId().toString());
            statement.setString(2, team.getName());
            statement.setString(3, team.getColor());
            statement.setString(4, team.getOwner().toString());
            statement.setInt(5, team.getSlots());
            statement.setBytes(6, inventoryData);
            statement.setLong(7, System.currentTimeMillis());
            statement.executeUpdate();
        }
    }

    @Override
    public void deleteTeam(UUID teamId) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM te_teams WHERE team_id = ?")) {
            statement.setString(1, teamId.toString());
            statement.executeUpdate();
        }
    }

    @Override
    public void saveMember(UUID teamId, UUID playerId, TeamRole role, long joinedAt) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                 INSERT INTO te_members(player_uuid, team_id, role, joined_at)
                 VALUES (?, ?, ?, ?)
                 ON CONFLICT(player_uuid) DO UPDATE SET
                    team_id = excluded.team_id,
                    role = excluded.role,
                    joined_at = excluded.joined_at
                 """)) {
            statement.setString(1, playerId.toString());
            statement.setString(2, teamId.toString());
            statement.setString(3, role.name());
            statement.setLong(4, joinedAt);
            statement.executeUpdate();
        }
    }

    @Override
    public void deleteMember(UUID playerId) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM te_members WHERE player_uuid = ?")) {
            statement.setString(1, playerId.toString());
            statement.executeUpdate();
        }
    }

    @Override
    public void close() {
        if (dataSource != null) {
            dataSource.close();
        }
    }
}
