package com.pathfinder.database;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/** Centralized JDBC connection factory. Configuration is loaded on demand so a missing
 * properties file can be reported by the Swing startup dialog instead of crashing class initialization. */
public final class DBConnection {
    private static final Path CONFIG_FILE = Path.of("config", "app.properties");
    private DBConnection() {}

    private static Properties loadConfig() throws SQLException {
        if (!Files.isRegularFile(CONFIG_FILE)) {
            throw new SQLException("Missing config/app.properties. Copy config/app.properties.example to config/app.properties and configure MySQL.");
        }
        Properties properties = new Properties();
        try (InputStream in = Files.newInputStream(CONFIG_FILE)) {
            properties.load(in);
        } catch (IOException e) {
            throw new SQLException("Cannot read config/app.properties: " + e.getMessage(), e);
        }
        String url = properties.getProperty("db.url", "").trim();
        String user = properties.getProperty("db.user", "").trim();
        if (url.isEmpty() || user.isEmpty()) {
            throw new SQLException("Database configuration is incomplete. Set db.url and db.user in config/app.properties.");
        }
        return properties;
    }

    public static Connection getConnection() throws SQLException {
        Properties config = loadConfig();
        return DriverManager.getConnection(
                config.getProperty("db.url").trim(),
                config.getProperty("db.user").trim(),
                config.getProperty("db.password", ""));
    }
}
