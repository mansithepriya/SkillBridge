package com.skillbridge.database;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Central JDBC connection factory and connectivity verifier for MySQL 8.x.
 */
public class DatabaseConnectionManager {

    private DatabaseConfig config;

    public DatabaseConnectionManager() {
        this(DatabaseConfig.load());
    }

    public DatabaseConnectionManager(DatabaseConfig config) {
        this.config = config;
    }

    public void reloadConfig(DatabaseConfig newConfig) {
        this.config = newConfig;
    }

    public DatabaseConfig getConfig() {
        return config;
    }

    public Connection getConnection() throws SQLException {
        if (!config.hasCredentials()) {
            throw new SQLException("Database credentials are not configured. Set SKILLBRIDGE_DB_USER / SKILLBRIDGE_DB_PASSWORD or create config/db.properties.");
        }
        return DriverManager.getConnection(config.getUrl(), config.getUser(), config.getPassword());
    }

    public String testConnectivity() {
        try (Connection conn = getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            return String.format("Connected: %s %s (%s)",
                    meta.getDatabaseProductName(),
                    meta.getDatabaseProductVersion(),
                    conn.getCatalog());
        } catch (SQLException ex) {
            return "Disconnected: " + ex.getMessage();
        }
    }

    public boolean isAvailable() {
        try (Connection conn = getConnection()) {
            return conn.isValid(2);
        } catch (SQLException ex) {
            return false;
        }
    }
}
