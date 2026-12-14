package com.skillbridge.database;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Central JDBC {@link ConnectionProvider} supporting both DriverManager desktop
 * configuration and externally configured {@link DataSource} pools.
 */
public class DatabaseConnectionManager implements ConnectionProvider {

    private DatabaseConfig config;
    private final DataSource dataSource;

    public DatabaseConnectionManager() {
        this(DatabaseConfig.load());
    }

    public DatabaseConnectionManager(DatabaseConfig config) {
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.dataSource = null;
    }

    public DatabaseConnectionManager(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource must not be null");
        this.config = null;
    }

    public void reloadConfig(DatabaseConfig newConfig) {
        if (this.dataSource != null) {
            throw new IllegalStateException("Cannot reload DriverManager config when backed by an external DataSource.");
        }
        this.config = Objects.requireNonNull(newConfig, "newConfig must not be null");
    }

    public DatabaseConfig getConfig() {
        return config;
    }

    @Override
    public Connection getConnection() throws SQLException {
        if (dataSource != null) {
            return dataSource.getConnection();
        }
        if (config == null || !config.hasCredentials()) {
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
