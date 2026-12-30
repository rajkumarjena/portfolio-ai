package com.artech.portfolio;

import com.artech.portfolio.bond.config.AppBondConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

@EnableConfigurationProperties({AppBondConfig.class})
@SpringBootApplication
@EnableScheduling
public class PortfolioApplication {

    public static void main(String[] args) {
        // SQLite stores LocalDate as epoch millis at JVM-default-zone midnight.
        // Production runs in UTC, so pin the JVM to UTC here: planner dates are
        // then written and read as UTC-midnight dates on every machine.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(PortfolioApplication.class, args);
    }

}
