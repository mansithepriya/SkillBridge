package com.skillbridge.web;

import com.skillbridge.dao.InvitationDao;
import com.skillbridge.dao.ProjectDao;
import com.skillbridge.dao.SkillDao;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.database.ConnectionProvider;
import com.skillbridge.database.DataSourceConnectionProvider;
import com.skillbridge.service.AuthService;
import com.skillbridge.service.DashboardService;
import com.skillbridge.service.InvitationService;
import com.skillbridge.service.MatchingService;
import com.skillbridge.service.ProjectService;
import com.skillbridge.service.StudentService;
import com.skillbridge.web.config.CoreServiceConfiguration;
import com.skillbridge.web.config.DatabaseConfiguration;
import com.skillbridge.web.config.ProductionConfigurationValidator;
import com.skillbridge.web.config.ProxyTrustProperties;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.lang.reflect.Field;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(DatabaseConfiguration.class, CoreServiceConfiguration.class);

    @Test
    void localProfileBindsHikariDataSourceFromEnvironmentVariablesAndWiresDaos() {
        Map<String, Object> fakeEnv = Map.of(
                "SKILLBRIDGE_DB_URL", "jdbc:mysql://mysql.example.internal:3306/skillbridge?serverTimezone=UTC",
                "SKILLBRIDGE_DB_USER", "skillbridge_env_user",
                "SKILLBRIDGE_DB_PASSWORD", "env_only_secret"
        );

        contextRunner
                .withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("systemEnvironment", fakeEnv)))
                .withPropertyValues("spring.profiles.active=local")
                .run(context -> {
                    assertTrue(context.getStartupFailure() == null,
                            () -> "Context should start without connecting eagerly: " + context.getStartupFailure());

                    HikariDataSource dataSource = context.getBean(HikariDataSource.class);
                    assertEquals("jdbc:mysql://mysql.example.internal:3306/skillbridge?serverTimezone=UTC",
                            dataSource.getJdbcUrl());
                    assertEquals("skillbridge_env_user", dataSource.getUsername());
                    assertEquals("env_only_secret", dataSource.getPassword());
                    assertEquals("com.mysql.cj.jdbc.Driver", dataSource.getDriverClassName());
                    assertEquals("SkillBridgeLocalHikariPool", dataSource.getPoolName());
                    assertEquals(10, dataSource.getMaximumPoolSize());
                    assertEquals(2, dataSource.getMinimumIdle());

                    ConnectionProvider provider = context.getBean(ConnectionProvider.class);
                    DataSourceConnectionProvider dsProvider = assertInstanceOf(DataSourceConnectionProvider.class, provider);
                    assertSame(dataSource, dsProvider.getDataSource());

                    assertSame(provider, readField(context.getBean(StudentDao.class), "connectionProvider"));
                    assertSame(provider, readField(context.getBean(SkillDao.class), "connectionProvider"));
                    assertSame(provider, readField(context.getBean(ProjectDao.class), "connectionProvider"));
                    assertSame(provider, readField(context.getBean(InvitationDao.class), "connectionProvider"));

                    assertNotNull(context.getBean(AuthService.class));
                    assertNotNull(context.getBean(StudentService.class));
                    assertNotNull(context.getBean(ProjectService.class));
                    assertNotNull(context.getBean(MatchingService.class));
                    assertNotNull(context.getBean(InvitationService.class));
                    assertNotNull(context.getBean(DashboardService.class));
                });
    }

    @Test
    void qaProfileRequiresExplicitQaUrlAndDoesNotFallBackToDefaultSkillBridgeSchema() {
        Map<String, Object> poisonedEnv = Map.of(
                "SKILLBRIDGE_QA_DB_URL", "",
                "SKILLBRIDGE_QA_DB_USER", "",
                "SKILLBRIDGE_DB_URL", "jdbc:mysql://localhost:3306/skillbridge?serverTimezone=UTC",
                "SKILLBRIDGE_DB_USER", "dev_user",
                "SKILLBRIDGE_DB_PASSWORD", "dev_secret"
        );
        contextRunner
                .withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("poisonedSystemEnvironment", poisonedEnv)))
                .withPropertyValues("spring.profiles.active=qa")
                .run(context -> assertNotNull(context.getStartupFailure(),
                        "QA profile must fail fast rather than falling back to SKILLBRIDGE_DB_URL"));

        Map<String, Object> primaryTargetInQaEnv = Map.of(
                "SKILLBRIDGE_QA_DB_URL", "jdbc:mysql://localhost:3306/skillbridge?serverTimezone=UTC",
                "SKILLBRIDGE_QA_DB_USER", "qa_user",
                "SKILLBRIDGE_QA_DB_PASSWORD", "qa_secret"
        );
        contextRunner
                .withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("primaryTargetInQaEnv", primaryTargetInQaEnv)))
                .withPropertyValues("spring.profiles.active=qa")
                .run(context -> assertNotNull(context.getStartupFailure(),
                        "QA profile must refuse connecting to the non-QA skillbridge schema"));
    }

    @Test
    void prodProfileRejectsInsecureCookiesMissingDbCredentialsWeakTlsMissingProxySecretAndStartsWhenValid() {
        ApplicationContextRunner prodRunner = new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(
                        DatabaseConfiguration.class,
                        CoreServiceConfiguration.class,
                        ProxyTrustProperties.class,
                        ProductionConfigurationValidator.class);

        Map<String, Object> validProdEnv = Map.of(
                "SKILLBRIDGE_DB_URL", "jdbc:mysql://managed-mysql.example.internal:3306/skillbridge?sslMode=REQUIRED&serverTimezone=UTC",
                "SKILLBRIDGE_DB_USER", "skillbridge_prod",
                "SKILLBRIDGE_DB_PASSWORD", "strong_prod_secret",
                "CORS_ALLOWED_ORIGINS", "https://app.skillbridge.example.com",
                "SESSION_COOKIE_SECURE", "true",
                "SKILLBRIDGE_PROXY_SECRET", "staging-proxy-secret-32-chars-minimum-01"
        );

        prodRunner
                .withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("validProdEnv", validProdEnv)))
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "skillbridge.db.pool.initialization-fail-timeout-ms=-1")
                .run(context -> {
                    assertTrue(context.getStartupFailure() == null,
                            () -> "Valid prod config should initialize cleanly: " + context.getStartupFailure());
                    HikariDataSource ds = context.getBean(HikariDataSource.class);
                    assertEquals("SkillBridgeProdHikariPool", ds.getPoolName());
                });

        // Rejects SESSION_COOKIE_SECURE=false
        prodRunner
                .withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("insecureCookieEnv", Map.of(
                                "SKILLBRIDGE_DB_URL", "jdbc:mysql://managed-mysql.example.internal:3306/skillbridge?sslMode=REQUIRED",
                                "SKILLBRIDGE_DB_USER", "skillbridge_prod",
                                "SKILLBRIDGE_DB_PASSWORD", "strong_prod_secret",
                                "CORS_ALLOWED_ORIGINS", "https://app.skillbridge.example.com",
                                "SESSION_COOKIE_SECURE", "false",
                                "SKILLBRIDGE_PROXY_SECRET", "staging-proxy-secret-32-chars-minimum-01"
                        ))))
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "skillbridge.db.pool.initialization-fail-timeout-ms=-1")
                .run(context -> assertNotNull(context.getStartupFailure(),
                        "Production must refuse starting when SESSION_COOKIE_SECURE=false"));

        // Rejects missing CORS_ALLOWED_ORIGINS
        prodRunner
                .withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("missingCorsEnv", Map.of(
                                "SKILLBRIDGE_DB_URL", "jdbc:mysql://managed-mysql.example.internal:3306/skillbridge?sslMode=REQUIRED",
                                "SKILLBRIDGE_DB_USER", "skillbridge_prod",
                                "SKILLBRIDGE_DB_PASSWORD", "strong_prod_secret",
                                "SESSION_COOKIE_SECURE", "true",
                                "SKILLBRIDGE_PROXY_SECRET", "staging-proxy-secret-32-chars-minimum-01"
                        ))))
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "skillbridge.db.pool.initialization-fail-timeout-ms=-1")
                .run(context -> assertNotNull(context.getStartupFailure(),
                        "Production must require explicit HTTPS CORS origins"));

        // Rejects wildcard or non-HTTPS CORS origin
        prodRunner
                .withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("httpCorsEnv", Map.of(
                                "SKILLBRIDGE_DB_URL", "jdbc:mysql://managed-mysql.example.internal:3306/skillbridge?sslMode=REQUIRED",
                                "SKILLBRIDGE_DB_USER", "skillbridge_prod",
                                "SKILLBRIDGE_DB_PASSWORD", "strong_prod_secret",
                                "CORS_ALLOWED_ORIGINS", "http://app.skillbridge.example.com",
                                "SESSION_COOKIE_SECURE", "true",
                                "SKILLBRIDGE_PROXY_SECRET", "staging-proxy-secret-32-chars-minimum-01"
                        ))))
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "skillbridge.db.pool.initialization-fail-timeout-ms=-1")
                .run(context -> assertNotNull(context.getStartupFailure(),
                        "Production must reject non-HTTPS CORS origins"));

        // Rejects disabled, PREFERRED, or omitted database TLS
        for (String weakUrl : new String[]{
                "jdbc:mysql://managed-mysql.example.internal:3306/skillbridge?sslMode=DISABLED",
                "jdbc:mysql://managed-mysql.example.internal:3306/skillbridge?sslMode=PREFERRED",
                "jdbc:mysql://managed-mysql.example.internal:3306/skillbridge?serverTimezone=UTC"
        }) {
            prodRunner
                    .withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                            new SystemEnvironmentPropertySource("weakTlsDbEnv", Map.of(
                                    "SKILLBRIDGE_DB_URL", weakUrl,
                                    "SKILLBRIDGE_DB_USER", "skillbridge_prod",
                                    "SKILLBRIDGE_DB_PASSWORD", "strong_prod_secret",
                                    "CORS_ALLOWED_ORIGINS", "https://app.skillbridge.example.com",
                                    "SESSION_COOKIE_SECURE", "true",
                                    "SKILLBRIDGE_PROXY_SECRET", "staging-proxy-secret-32-chars-minimum-01"
                            ))))
                    .withPropertyValues(
                            "spring.profiles.active=prod",
                            "skillbridge.db.pool.initialization-fail-timeout-ms=-1")
                    .run(context -> assertNotNull(context.getStartupFailure(),
                            "Production must refuse non-enforced TLS URL: " + weakUrl));
        }

        // Rejects missing or weak SKILLBRIDGE_PROXY_SECRET
        prodRunner
                .withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("missingProxySecretEnv", Map.of(
                                "SKILLBRIDGE_DB_URL", "jdbc:mysql://managed-mysql.example.internal:3306/skillbridge?sslMode=REQUIRED",
                                "SKILLBRIDGE_DB_USER", "skillbridge_prod",
                                "SKILLBRIDGE_DB_PASSWORD", "strong_prod_secret",
                                "CORS_ALLOWED_ORIGINS", "https://app.skillbridge.example.com",
                                "SESSION_COOKIE_SECURE", "true",
                                "SKILLBRIDGE_PROXY_SECRET", "too-short"
                        ))))
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "skillbridge.db.pool.initialization-fail-timeout-ms=-1")
                .run(context -> assertNotNull(context.getStartupFailure(),
                        "Production must require >= 32-char SKILLBRIDGE_PROXY_SECRET"));
    }

    @Test
    void localProfileFailsFastWhenDatabaseCredentialsAreMissing() {
        contextRunner
                .withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                        new MapPropertySource("emptyOverride", Map.of(
                                "SKILLBRIDGE_DB_USER", "",
                                "SPRING_DATASOURCE_USERNAME", ""
                        ))))
                .withPropertyValues("spring.profiles.active=local")
                .run(context -> {
                    assertNotNull(context.getStartupFailure(),
                            "Database-enabled context must not fall back to hardcoded credentials");
                });
    }

    private static Object readField(Object target, String fieldName) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }
}
