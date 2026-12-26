package com.artech.portfolio.common.config;

import com.artech.portfolio.common.ColumnLimitSafeDataSource;
import com.zaxxer.hikari.HikariDataSource;
import org.sqlite.SQLiteDataSource;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Builds the connection pool here instead of the default auto-configuration so
 * SQLite connections get the {@link ColumnLimitSafeDataSource} wrapper (the
 * "too many terms in compound SELECT" startup fix). All pool settings still
 * come from spring.datasource.hikari, and a non-SQLite URL keeps the standard
 * builder so a future database migration stays a properties-only change.
 */
@Configuration
public class DataSourceConfig {

    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    public HikariDataSource dataSource(DataSourceProperties properties) {
        String url = properties.getUrl();
        if (url != null && url.startsWith("jdbc:sqlite:")) {
            SQLiteDataSource sqlite = new SQLiteDataSource();
            sqlite.setUrl(url);
            HikariDataSource hikari = new HikariDataSource();
            hikari.setDataSource(new ColumnLimitSafeDataSource(sqlite));
            return hikari;
        }
        return properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }
}
