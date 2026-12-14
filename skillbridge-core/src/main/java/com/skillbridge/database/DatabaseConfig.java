package com.skillbridge.database;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * Loads MySQL JDBC configuration from environment variables or config/db.properties
 * without embedding credentials in source code.
 */
public class DatabaseConfig {

    public static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/skillbridge?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&createDatabaseIfNotExist=true";

    private final String url;
    private final String user;
    private final String password;

    public DatabaseConfig(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    public static DatabaseConfig load() {
        Properties props = new Properties();
        Path configPath = resolveConfigPath();
        if (Files.exists(configPath)) {
            try (InputStream in = Files.newInputStream(configPath)) {
                props.load(in);
            } catch (IOException ignored) {
                // Fall back to environment variables if local properties cannot be read
            }
        }

        String envUrl = System.getenv("SKILLBRIDGE_DB_URL");
        String envUser = System.getenv("SKILLBRIDGE_DB_USER");
        String envPass = System.getenv("SKILLBRIDGE_DB_PASSWORD");

        String url = firstNonBlank(envUrl, props.getProperty("db.url"), DEFAULT_URL);
        String user = firstNonBlank(envUser, props.getProperty("db.user"), "");
        String pass = envPass != null ? envPass : props.getProperty("db.password", "");

        return new DatabaseConfig(url, user, pass);
    }

    public String getUrl() {
        return url;
    }

    public String getUser() {
        return user;
    }

    public String getPassword() {
        return password;
    }

    public boolean hasCredentials() {
        return url != null && !url.isBlank() && user != null && !user.isBlank();
    }

    private static Path resolveConfigPath() {
        Path direct = Paths.get("config", "db.properties");
        if (Files.exists(direct)) {
            return direct;
        }
        Path parent = Paths.get("..", "config", "db.properties");
        return Files.exists(parent) ? parent : direct;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return "";
    }
}
