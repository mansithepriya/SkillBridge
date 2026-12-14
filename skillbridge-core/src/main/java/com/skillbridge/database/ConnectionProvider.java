package com.skillbridge.database;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Framework-agnostic contract for acquiring JDBC connections from either a
 * DriverManager-backed desktop configuration or a pooled DataSource.
 */
@FunctionalInterface
public interface ConnectionProvider {

    /**
     * Returns an open JDBC {@link Connection}. Callers are responsible for closing it.
     */
    Connection getConnection() throws SQLException;
}
