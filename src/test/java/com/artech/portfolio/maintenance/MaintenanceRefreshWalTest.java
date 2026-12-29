package com.artech.portfolio.maintenance;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.sqlite.SQLiteDataSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Windows keeps a SQLite -wal / -shm file locked against DELETE while any
 * connection still has it open. Refresh must still replace the database by
 * emptying the sidecar files instead of deleting them.
 */
class MaintenanceRefreshWalTest {

    @Test
    void refreshSucceedsWhileTheLiveWalFileIsHeldOpen() throws Exception {
        Path dir = Files.createTempDirectory("maintenance-refresh-");
        Path live = dir.resolve("portfolio.db");
        String liveUrl = "jdbc:sqlite:" + live;

        try (Connection c = DriverManager.getConnection(liveUrl);
             Statement s = c.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            createSchema(s);
            s.execute("INSERT INTO app_data_migration (note) VALUES ('old database')");
        }

        // The uploaded replacement holds different data.
        Path upload = dir.resolve("upload.db");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + upload);
             Statement s = c.createStatement()) {
            createSchema(s);
            s.execute("INSERT INTO app_data_migration (note) VALUES ('new database')");
        }

        // Simulate another handle that still holds -wal open: refresh must not
        // depend on deleting it.
        try (Connection holder = DriverManager.getConnection(liveUrl);
             Statement hs = holder.createStatement()) {
            hs.execute("PRAGMA wal_autocheckpoint=0");
            hs.execute("INSERT INTO app_data_migration (note) VALUES ('uncheckpointed')");
            assertTrue(Files.exists(dir.resolve("portfolio.db-wal")),
                    "test setup: a -wal file must exist and be open");

            SQLiteDataSource dataSource = new SQLiteDataSource();
            dataSource.setUrl(liveUrl);
            MaintenanceService service = new MaintenanceService(
                    dataSource, liveUrl, dir.resolve("springboot.log").toString(), 0);
            MockMultipartFile file = new MockMultipartFile(
                    "file", "portfolio.db", "application/octet-stream", Files.readAllBytes(upload));

            service.refreshFrom(file);

            try (Connection c = DriverManager.getConnection(liveUrl);
                 Statement s = c.createStatement();
                 ResultSet r = s.executeQuery("SELECT note FROM app_data_migration")) {
                assertTrue(r.next(), "a row from the uploaded database must exist");
                assertEquals("new database", r.getString(1));
            }
            assertTrue(Files.exists(dir.resolve("portfolio.db.before-refresh")),
                    "the previous database must be kept as a safety copy");
        }
    }

    private static void createSchema(Statement s) throws Exception {
        s.execute("CREATE TABLE client (id INTEGER PRIMARY KEY, name TEXT)");
        s.execute("CREATE TABLE bond (id INTEGER PRIMARY KEY, name TEXT)");
        s.execute("CREATE TABLE bond_sip (id INTEGER PRIMARY KEY)");
        s.execute("CREATE TABLE share_holding_investor (id INTEGER PRIMARY KEY)");
        s.execute("CREATE TABLE app_param_config (id INTEGER PRIMARY KEY, param_name TEXT)");
        s.execute("CREATE TABLE monthly_plan_entry (id INTEGER PRIMARY KEY, amount REAL)");
        s.execute("CREATE TABLE monthly_plan_history (id INTEGER PRIMARY KEY, amount REAL)");
        s.execute("CREATE TABLE monthly_fund_transfer (id INTEGER PRIMARY KEY, amount REAL)");
        s.execute("CREATE TABLE app_data_migration (id INTEGER PRIMARY KEY, note TEXT)");
    }

    @Test
    void refreshRejectsAnIncompleteDatabaseWithoutPlannerAndConfigTables() throws Exception {
        Path dir = Files.createTempDirectory("maintenance-refresh-incomplete-");
        Path live = dir.resolve("portfolio.db");
        String liveUrl = "jdbc:sqlite:" + live;
        try (Connection c = DriverManager.getConnection(liveUrl);
             Statement s = c.createStatement()) {
            createSchema(s);
        }
        Path upload = dir.resolve("upload.db");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + upload);
             Statement s = c.createStatement()) {
            s.execute("CREATE TABLE client (id INTEGER PRIMARY KEY, name TEXT)");
            s.execute("CREATE TABLE bond (id INTEGER PRIMARY KEY, name TEXT)");
            s.execute("CREATE TABLE bond_sip (id INTEGER PRIMARY KEY)");
            s.execute("CREATE TABLE share_holding_investor (id INTEGER PRIMARY KEY)");
            s.execute("CREATE TABLE app_data_migration (id INTEGER PRIMARY KEY, note TEXT)");
        }
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl(liveUrl);
        MaintenanceService service = new MaintenanceService(
                dataSource, liveUrl, dir.resolve("springboot.log").toString(), 0);
        MockMultipartFile file = new MockMultipartFile(
                "file", "portfolio.db", "application/octet-stream", Files.readAllBytes(upload));
        RuntimeException error = org.junit.jupiter.api.Assertions.assertThrows(
                RuntimeException.class, () -> service.refreshFrom(file));
        assertTrue(error.getMessage().contains("monthly_plan_entry")
                        && error.getMessage().contains("app_param_config"),
                "the error must name the missing tables: " + error.getMessage());
    }
}
