package com.artech.portfolio;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;

@SpringBootTest
class PortfolioApplicationTests {

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry registry) throws Exception {
		Path file = Files.createTempFile("portfolio-context-", ".db");
		Files.deleteIfExists(file);
		registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + file.toAbsolutePath());
		registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
	}

	@Test
	void contextLoads() {
	}

}
