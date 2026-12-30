package com.artech.portfolio.migration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;

import java.sql.Connection;
import java.sql.DriverManager;

/**
 * Single data migration / correction module of the application.
 *
 * <p>It runs once, right after deployment, before the Spring context starts, so
 * Hibernate always sees a schema and data that already match the entities. Every
 * step is recorded in {@code app_data_migration} and runs only once; an
 * already-migrated database starts with no work. Set
 * {@code portfolio.migration.enabled=false} to skip it.</p>
 */
public class DataMigrationModule implements EnvironmentPostProcessor {

    private static final Logger log = LoggerFactory.getLogger(DataMigrationModule.class);

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!environment.getProperty("portfolio.migration.enabled", Boolean.class, true)) {
            return;
        }
        // Spring Boot tests define their own throwaway databases, so the module
        // does not run inside the test runner.
        if (org.springframework.util.ClassUtils.isPresent(
                "org.junit.platform.commons.JUnitException", getClass().getClassLoader())) {
            return;
        }
        String url = environment.getProperty("spring.datasource.url");
        if (url == null || !url.startsWith("jdbc:sqlite:")) {
            return;
        }
        String path = url.substring("jdbc:sqlite:".length());
        int query = path.indexOf('?');
        if (query >= 0) {
            path = path.substring(0, query);
        }
        if (path.isBlank() || ":memory:".equals(path)) {
            return;
        }
        try {
            Class.forName("org.sqlite.JDBC");
            try (Connection connection = DriverManager.getConnection(url)) {
                DataMigrations.run(connection);
            }
        } catch (Exception e) {
            // The schema must match the code, so a failed migration stops startup.
            throw new IllegalStateException("Data migration module failed: " + e.getMessage(), e);
        }
    }
}
