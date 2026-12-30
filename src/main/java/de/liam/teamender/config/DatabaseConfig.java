package de.liam.teamender.config;

import de.liam.teamender.storage.MariaDbStorage;
import de.liam.teamender.storage.SQLiteStorage;
import de.liam.teamender.storage.StorageProvider;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.Locale;

public class DatabaseConfig {
    private final JavaPlugin plugin;
    private FileConfiguration config;

    public DatabaseConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "database.yml");
        if (!file.exists()) {
            plugin.saveResource("database.yml", false);
        }
        config = YamlConfiguration.loadConfiguration(file);
    }

    public StorageProvider createProvider() {
        String configuredType = config.getString("storage.type", "sqlite");
        if (configuredType == null || configuredType.isBlank()) {
            throw new IllegalArgumentException("database.yml: storage.type darf nicht leer sein.");
        }
        String type = configuredType.toLowerCase(Locale.ROOT);
        if (type.equals("sqlite")) {
            String filename = config.getString("sqlite.file", "data.db");
            if (filename == null || filename.isBlank()) {
                throw new IllegalArgumentException("database.yml: sqlite.file darf nicht leer sein.");
            }
            File dataFolder;
            File databaseFile;
            try {
                dataFolder = plugin.getDataFolder().getCanonicalFile();
                databaseFile = new File(dataFolder, filename).getCanonicalFile();
            } catch (IOException exception) {
                throw new IllegalArgumentException("SQLite-Dateipfad konnte nicht aufgelöst werden.", exception);
            }
            if (!databaseFile.toPath().startsWith(dataFolder.toPath())
                    || databaseFile.toPath().equals(dataFolder.toPath())) {
                throw new IllegalArgumentException("sqlite.file muss innerhalb des TeamEnder-Datenordners liegen.");
            }
            return new SQLiteStorage(databaseFile);
        }
        if (type.equals("mysql") || type.equals("mariadb")) {
            return createMariaDbProvider();
        }
        throw new IllegalArgumentException("Unbekannter database.yml storage.type: " + type
                + " (erlaubt: sqlite, mysql, mariadb).");
    }

    public boolean isSqliteStorage() {
        return "sqlite".equalsIgnoreCase(config.getString("storage.type", "sqlite"));
    }

    public MariaDbStorage createMariaDbProvider() {
        String host = required("mysql.host");
        String database = required("mysql.database");
        String username = required("mysql.username");
        if (!host.matches("[A-Za-z0-9.-]+") || !database.matches("[A-Za-z0-9_]+")) {
            throw new IllegalArgumentException("database.yml: mysql.host oder mysql.database ist ungültig.");
        }
        int port = config.getInt("mysql.port", 3306);
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("database.yml: mysql.port muss zwischen 1 und 65535 liegen.");
        }
        boolean useSsl = config.getBoolean("mysql.use-ssl", false);
        String jdbcUrl = "jdbc:mariadb://" + host + ":" + port + "/" + database
                + "?sslMode=" + (useSsl ? "verify-full" : "disable");
        int maximumPoolSize = Math.max(1, Math.min(64, config.getInt("pool.maximum-size", 10)));
        return new MariaDbStorage(jdbcUrl, username, config.getString("mysql.password", ""), maximumPoolSize);
    }

    private String required(String path) {
        String value = config.getString(path);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("database.yml: " + path + " darf nicht leer sein.");
        }
        return value;
    }
}
