package com.skillbridge.web.config;

import com.skillbridge.database.ConnectionProvider;
import com.skillbridge.database.DataSourceConnectionProvider;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.util.StringUtils;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.Locale;

/**
 * Configures HikariCP MySQL 8.4 connectivity from environment variables when
 * {@code skillbridge.db.enabled=true}, and provides a non-connecting fallback
 * {@link ConnectionProvider} when running isolated tests without MySQL.
 */
@Configuration
@EnableConfigurationProperties(DatabaseProperties.class)
public class DatabaseConfiguration {

    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(name = "skillbridge.db.enabled", havingValue = "true")
    public HikariDataSource dataSource(DatabaseProperties properties, Environment environment) {
        boolean qaProfile = environment.acceptsProfiles(Profiles.of("qa"));
        boolean prodProfile = environment.acceptsProfiles(Profiles.of("prod"));

        String url;
        String username;
        String password;
        if (qaProfile) {
            url = firstText(properties.getUrl(), environment.getProperty("SKILLBRIDGE_QA_DB_URL"));
            username = firstText(properties.getUsername(), environment.getProperty("SKILLBRIDGE_QA_DB_USER"));
            password = firstPassword(properties.getPassword(), environment.getProperty("SKILLBRIDGE_QA_DB_PASSWORD"));
            if (!StringUtils.hasText(url) || !StringUtils.hasText(username)) {
                throw new IllegalStateException(
                        "QA profile requires explicit SKILLBRIDGE_QA_DB_URL and SKILLBRIDGE_QA_DB_USER without falling back to default local credentials.");
            }
            if (targetsDefaultSkillBridgeSchema(url)) {
                throw new IllegalStateException(
                        "QA profile must target an isolated QA schema such as skillbridge_qa, never the primary skillbridge schema.");
            }
        } else {
            url = firstText(
                    properties.getUrl(),
                    environment.getProperty("SKILLBRIDGE_DB_URL"),
                    environment.getProperty("SPRING_DATASOURCE_URL"));
            username = firstText(
                    properties.getUsername(),
                    environment.getProperty("SKILLBRIDGE_DB_USER"),
                    environment.getProperty("SPRING_DATASOURCE_USERNAME"));
            password = firstPassword(
                    properties.getPassword(),
                    environment.getProperty("SKILLBRIDGE_DB_PASSWORD"),
                    environment.getProperty("SPRING_DATASOURCE_PASSWORD"));
        }

        if (!StringUtils.hasText(url)) {
            throw new IllegalStateException(
                    "Database URL is missing. Set SKILLBRIDGE_DB_URL before starting with database enabled.");
        }
        if (!StringUtils.hasText(username)) {
            throw new IllegalStateException(
                    "Database username is missing. Set SKILLBRIDGE_DB_USER before starting with database enabled.");
        }
        if (prodProfile && !StringUtils.hasText(password)) {
            throw new IllegalStateException(
                    "Database password is missing. Set SKILLBRIDGE_DB_PASSWORD before starting the production profile.");
        }
        if (prodProfile && !hasEnforcedTlsParameter(url)) {
            throw new IllegalStateException(
                    "Production database URL must explicitly enforce TLS (e.g. sslMode=REQUIRED, VERIFY_CA, or VERIFY_IDENTITY; PREFERRED/DISABLED are forbidden).");
        }

        DatabaseProperties.Pool pool = properties.getPool();
        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl(url);
        hikari.setUsername(username);
        hikari.setPassword(password);
        hikari.setDriverClassName(properties.getDriverClassName());
        hikari.setPoolName(pool.getPoolName());
        hikari.setMaximumPoolSize(pool.getMaximumPoolSize());
        hikari.setMinimumIdle(pool.getMinimumIdle());
        hikari.setConnectionTimeout(pool.getConnectionTimeoutMs());
        hikari.setIdleTimeout(pool.getIdleTimeoutMs());
        hikari.setMaxLifetime(pool.getMaxLifetimeMs());
        hikari.setInitializationFailTimeout(pool.getInitializationFailTimeoutMs());
        hikari.addDataSourceProperty("cachePrepStmts", "true");
        hikari.addDataSourceProperty("prepStmtCacheSize", "250");
        hikari.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        return new HikariDataSource(hikari);
    }

    @Bean
    @ConditionalOnProperty(name = "skillbridge.db.enabled", havingValue = "true")
    public DataSourceConnectionProvider dataSourceConnectionProvider(DataSource dataSource) {
        return new DataSourceConnectionProvider(dataSource);
    }

    @Bean
    @ConditionalOnMissingBean(ConnectionProvider.class)
    public ConnectionProvider disabledConnectionProvider() {
        return () -> {
            throw new SQLException(
                    "Database access is disabled in the active profile. Enable the 'local' profile and set SKILLBRIDGE_DB_* environment variables.");
        };
    }

    private static boolean targetsDefaultSkillBridgeSchema(String jdbcUrl) {
        if (!StringUtils.hasText(jdbcUrl)) {
            return false;
        }
        String withoutQuery = jdbcUrl;
        int queryIdx = withoutQuery.indexOf('?');
        if (queryIdx >= 0) {
            withoutQuery = withoutQuery.substring(0, queryIdx);
        }
        int lastSlash = withoutQuery.lastIndexOf('/');
        if (lastSlash < 0 || lastSlash == withoutQuery.length() - 1) {
            return false;
        }
        String schema = withoutQuery.substring(lastSlash + 1).trim().toLowerCase(Locale.ROOT);
        return "skillbridge".equals(schema);
    }

    public static boolean hasEnforcedTlsParameter(String jdbcUrl) {
        if (!StringUtils.hasText(jdbcUrl)) {
            return false;
        }
        String lower = jdbcUrl.toLowerCase(Locale.ROOT);
        if (lower.contains("usessl=false")
                || lower.contains("sslmode=disabled")
                || lower.contains("sslmode=preferred")) {
            return false;
        }
        return lower.contains("sslmode=required")
                || lower.contains("sslmode=verify_ca")
                || lower.contains("sslmode=verify_identity")
                || lower.contains("requiressl=true");
    }

    private static String firstText(String... candidates) {
        for (String candidate : candidates) {
            if (StringUtils.hasText(candidate)) {
                return candidate.trim();
            }
        }
        return "";
    }

    private static String firstPassword(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isEmpty()) {
                return candidate;
            }
        }
        return "";
    }
}
