package de.liam.teamender.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import de.liam.teamender.model.Team;
import de.liam.teamender.model.TeamRole;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class MariaDbStorage implements StorageProvider {
    private final String jdbcUrl;
    private final String username;
    private final String password;
    private final int maximumPoolSize;
    private HikariDataSource dataSource;

    public MariaDbStorage(String jdbcUrl, String username, String password, int maximumPoolSize) {
        this.jdbcUrl = jdbcUrl;
        this.username = username;
        this.password = password;
        this.maximumPoolSize = maximumPoolSize;
    }

    @Override
    public void initialize() throws Exception {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(jdbcUrl);
        config.setDriverClassName("org.mariadb.jdbc.Driver");
        config.setUsername(username);
        config.setPassword(password);
        config.setMaximumPoolSize(maximumPoolSize);
        config.setPoolName("TeamEnder-MariaDB");
        dataSource = new HikariDataSource(config);

        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS te_teams (
                    team_id CHAR(36) PRIMARY KEY,
                    name VARCHAR(16) NOT NULL UNIQUE,
                    color VARCHAR(32) NOT NULL DEFAULT 'aqua',
                    owner_uuid CHAR(36) NOT NULL,
                    slots INT NOT NULL DEFAULT 27,
                    inventory_data LONGBLOB,
                    updated_at BIGINT NOT NULL
                ) ENGINE=InnoDB
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS te_members (
                    player_uuid CHAR(36) PRIMARY KEY,
                    team_id CHAR(36) NOT NULL,
                    role VARCHAR(16) NOT NULL,
                    joined_at BIGINT NOT NULL,
                    CONSTRAINT fk_te_members_team
                        FOREIGN KEY (team_id) REFERENCES te_teams(team_id) ON DELETE CASCADE
                ) ENGINE=InnoDB
                """);
        }
    }

    @Override
    public List<Team> loadAll() throws Exception {
        List<Team> teams = new ArrayList<>();
        Map<UUID, Team> byId = new HashMap<>();
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT team_id, name, color, owner_uuid, slots, inventory_data FROM te_teams");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                Team team = new Team(
                        UUID.fromString(result.getString("team_id")),
                        result.getString("name"),
                        result.getString("color"),
                        UUID.fromString(result.getString("owner_uuid")),
                        result.getInt("slots"));
                team.setPersistedInventory(result.getBytes("inventory_data"));
                teams.add(team);
                byId.put(team.getId(), team);
            }
        }

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT player_uuid, team_id, role FROM te_members");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                Team team = byId.get(UUID.fromString(result.getString("team_id")));
                if (team != null) {
                    team.getMembers().put(
                            UUID.fromString(result.getString("player_uuid")),
                            TeamRole.valueOf(result.getString("role")));
                }
            }
        }
        return teams;
    }

    @Override
    public void saveTeam(Team team, byte[] inventoryData) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                 INSERT INTO te_teams(team_id, name, color, owner_uuid, slots, inventory_data, updated_at)
                 VALUES (?, ?, ?, ?, ?, ?, ?)
                 ON DUPLICATE KEY UPDATE
                    name = VALUES(name),
                    color = VALUES(color),
                    owner_uuid = VALUES(owner_uuid),
                    slots = VALUES(slots),
                    inventory_data = VALUES(inventory_data),
                    updated_at = VALUES(updated_at)
                 """)) {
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
                 ON DUPLICATE KEY UPDATE
                    team_id = VALUES(team_id),
                    role = VALUES(role),
                    joined_at = VALUES(joined_at)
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
