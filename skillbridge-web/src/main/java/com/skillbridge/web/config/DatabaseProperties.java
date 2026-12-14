package com.skillbridge.web.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Externalized database and HikariCP pool settings bound from environment variables.
 * Never hardcodes credentials and never logs or exposes secrets.
 */
@ConfigurationProperties(prefix = "skillbridge.db")
public class DatabaseProperties {

    private boolean enabled;
    private String url;
    private String username;
    private String password = "";
    private String driverClassName = "com.mysql.cj.jdbc.Driver";
    private Pool pool = new Pool();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getDriverClassName() {
        return driverClassName;
    }

    public void setDriverClassName(String driverClassName) {
        this.driverClassName = driverClassName;
    }

    public Pool getPool() {
        return pool;
    }

    public void setPool(Pool pool) {
        this.pool = pool != null ? pool : new Pool();
    }

    public static class Pool {
        private String poolName = "SkillBridgeLocalHikariPool";
        private int maximumPoolSize = 10;
        private int minimumIdle = 2;
        private long connectionTimeoutMs = 10_000L;
        private long idleTimeoutMs = 300_000L;
        private long maxLifetimeMs = 1_800_000L;
        private long initializationFailTimeoutMs = -1L;

        public String getPoolName() {
            return poolName;
        }

        public void setPoolName(String poolName) {
            this.poolName = poolName;
        }

        public int getMaximumPoolSize() {
            return maximumPoolSize;
        }

        public void setMaximumPoolSize(int maximumPoolSize) {
            this.maximumPoolSize = maximumPoolSize;
        }

        public int getMinimumIdle() {
            return minimumIdle;
        }

        public void setMinimumIdle(int minimumIdle) {
            this.minimumIdle = minimumIdle;
        }

        public long getConnectionTimeoutMs() {
            return connectionTimeoutMs;
        }

        public void setConnectionTimeoutMs(long connectionTimeoutMs) {
            this.connectionTimeoutMs = connectionTimeoutMs;
        }

        public long getIdleTimeoutMs() {
            return idleTimeoutMs;
        }

        public void setIdleTimeoutMs(long idleTimeoutMs) {
            this.idleTimeoutMs = idleTimeoutMs;
        }

        public long getMaxLifetimeMs() {
            return maxLifetimeMs;
        }

        public void setMaxLifetimeMs(long maxLifetimeMs) {
            this.maxLifetimeMs = maxLifetimeMs;
        }

        public long getInitializationFailTimeoutMs() {
            return initializationFailTimeoutMs;
        }

        public void setInitializationFailTimeoutMs(long initializationFailTimeoutMs) {
            this.initializationFailTimeoutMs = initializationFailTimeoutMs;
        }
    }
}
