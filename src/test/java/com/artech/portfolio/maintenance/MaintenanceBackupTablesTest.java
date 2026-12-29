package com.artech.portfolio.maintenance;

import org.junit.jupiter.api.Test;
import org.sqlite.SQLiteDataSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The backup must capture EVERY table of the live database - including tables
 * added by processes developed after the backup feature was written.
 *
 * VACUUM INTO copies the whole SQLite file, and prepareBackup now checks the
 * snapshot against the live table list, so a new table is backed up and
 * verified with no change in MaintenanceService.
 */
class MaintenanceBackupTablesTest {

    @Test
    void backupCapturesAllTablesIncludingATableFromAFutureProcess() throws Exception {
        Path dir = Files.createTempDirectory("maintenance-backup-");
        Path db = dir.resolve("portfolio.db");
        String url = "jdbc:sqlite:" + db;

        try (Connection c = DriverManager.getConnection(url);
             Statement s = c.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("CREATE TABLE client (id INTEGER PRIMARY KEY, name TEXT)");
            s.execute("CREATE TABLE bond (id INTEGER PRIMARY KEY, name TEXT)");
            s.execute("CREATE TABLE share_holding_investor (id INTEGER PRIMARY KEY)");
            s.execute("CREATE TABLE bond_sip (id INTEGER PRIMARY KEY)");
            s.execute("CREATE TABLE app_data_migration (id INTEGER PRIMARY KEY)");
            // configuration and monthly planner tables must be in every snapshot
            s.execute("CREATE TABLE app_param_config (id INTEGER PRIMARY KEY, param_name TEXT, param_value TEXT)");
            s.execute("CREATE TABLE monthly_plan_entry (id INTEGER PRIMARY KEY, category TEXT, amount REAL)");
            s.execute("CREATE TABLE monthly_plan_history (id INTEGER PRIMARY KEY, category TEXT)");
            s.execute("CREATE TABLE monthly_fund_transfer (id INTEGER PRIMARY KEY, amount REAL)");
            // a module that did not exist when the backup feature was designed
            s.execute("CREATE TABLE future_process_data (id INTEGER PRIMARY KEY, note TEXT)");
            s.execute("INSERT INTO client (name) VALUES ('Sonalika Mohapatra')");
            s.execute("INSERT INTO app_param_config (param_name, param_value) VALUES ('Issuer', 'India Bonds')");
            s.execute("INSERT INTO monthly_plan_entry (category, amount) VALUES ('SALARY', 180000)");
            s.execute("INSERT INTO monthly_plan_history (category) VALUES ('SALARY')");
            s.execute("INSERT INTO monthly_fund_transfer (amount) VALUES (10000)");
            s.execute("INSERT INTO future_process_data (note) VALUES ('must be in the backup')");
        }

        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl(url);
        Path log = dir.resolve("springboot.log");
        MaintenanceService service = new MaintenanceService(dataSource, url, log.toString(), 0);

        MaintenanceService.BackupSnapshot snapshot = service.prepareBackup();
        try {
            Set<String> tables = new TreeSet<>();
            try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + snapshot.path());
                 Statement s = c.createStatement();
                 ResultSet r = s.executeQuery(
                         "SELECT name FROM sqlite_master WHERE type='table'")) {
                while (r.next()) {
                    tables.add(r.getString(1));
                }
            }
            assertTrue(tables.contains("future_process_data"),
                    "a table added after the backup feature must be in the snapshot: " + tables);
            assertTrue(tables.contains("app_param_config") && tables.contains("monthly_plan_entry")
                    && tables.contains("monthly_plan_history")
                    && tables.contains("monthly_fund_transfer"),
                    "configuration and planner tables must be in the snapshot: " + tables);
            try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + snapshot.path());
                 Statement s = c.createStatement()) {
                for (String table : java.util.List.of("app_param_config", "monthly_plan_entry",
                        "monthly_plan_history", "monthly_fund_transfer")) {
                    try (ResultSet r = s.executeQuery("SELECT COUNT(*) FROM " + table)) {
                        assertTrue(r.next() && r.getInt(1) == 1,
                                "the row of " + table + " must be in the snapshot");
                    }
                }
            }
            assertTrue(tables.contains("client") && tables.contains("bond_sip")
                    && tables.contains("share_holding_investor"), "all tables expected: " + tables);

            try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + snapshot.path());
                 Statement s = c.createStatement();
                 ResultSet r = s.executeQuery(
                         "SELECT note FROM future_process_data")) {
                assertTrue(r.next());
                assertEquals("must be in the backup", r.getString(1),
                        "rows of a future process table must be in the snapshot");
            }
        } finally {
            service.finishBackup();
            Files.deleteIfExists(snapshot.path());
        }
    }
}
