package com.skillbridge.database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;

/**
 * {@link ConnectionProvider} backed by a {@link DataSource} (e.g., HikariCP pool
 * or a container-managed DataSource).
 */
public class DataSourceConnectionProvider implements ConnectionProvider, AutoCloseable {

    private final DataSource dataSource;
    private final boolean ownsDataSource;

    /**
     * Wraps an externally configured and managed {@link DataSource}.
     */
    public DataSourceConnectionProvider(DataSource dataSource) {
        this(dataSource, false);
    }

    private DataSourceConnectionProvider(DataSource dataSource, boolean ownsDataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource must not be null");
        this.ownsDataSource = ownsDataSource;
    }

    /**
     * Creates a pooled {@link DataSourceConnectionProvider} backed by {@link HikariDataSource}
     * using credentials and URL supplied strictly via {@link DatabaseConfig}.
     */
    public static DataSourceConnectionProvider fromConfigWithHikari(DatabaseConfig config) {
        return new DataSourceConnectionProvider(createHikariDataSource(config), true);
    }

    /**
     * Builds a {@link HikariDataSource} from an explicit {@link DatabaseConfig} without
     * hardcoding credentials, hostnames, ports, or connection URLs.
     */
    public static HikariDataSource createHikariDataSource(DatabaseConfig config) {
        HikariConfig hikariConfig = buildHikariConfig(config);
        return new HikariDataSource(hikariConfig);
    }

    static HikariConfig buildHikariConfig(DatabaseConfig config) {
        if (config == null || !config.hasCredentials()) {
            throw new IllegalArgumentException(
                    "DatabaseConfig with non-blank JDBC URL and username is required to configure HikariCP.");
        }
        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl(config.getUrl());
        hikari.setUsername(config.getUser());
        hikari.setPassword(config.getPassword());
        hikari.setPoolName("SkillBridgeHikariPool");
        hikari.setMaximumPoolSize(10);
        hikari.setMinimumIdle(2);
        hikari.setConnectionTimeout(10_000L);
        return hikari;
    }

    @Override
    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public DataSource getDataSource() {
        return dataSource;
    }

    @Override
    public void close() {
        if (ownsDataSource && dataSource instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception ignored) {
                // Best-effort pool shutdown
            }
        }
    }
}
