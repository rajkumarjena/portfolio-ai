package com.artech.portfolio.migration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The data migration module converts old PAN references to client ids, drops
 * PAN data columns and truncates planner dates. Each step runs only once.
 */
class DataMigrationsTest {

    private static final long DEC_1_UTC = LocalDate.of(2026, 12, 1)
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    private static final long DEC_1_IST = DEC_1_UTC - 19_800_000L;

    @Test
    void convertsPanReferencesAndRunsOnce(@TempDir Path tempDir) throws Exception {
        String url = "jdbc:sqlite:" + tempDir.resolve("migration.db");
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE client (id INTEGER PRIMARY KEY, name TEXT, pan TEXT)");
            s.execute("INSERT INTO client VALUES (1, 'Raj', 'AIGPR6090R'), (2, 'Sonalika', 'BCCPM4525P')");
            s.execute("CREATE TABLE credentials (id INTEGER PRIMARY KEY, owner_pan TEXT, client_pan TEXT, app_name TEXT)");
            s.execute("INSERT INTO credentials VALUES (1, 'aigpr6090r', 'AIGPR6090R', 'Zerodha')");
            s.execute("CREATE TABLE credential_audit (id INTEGER PRIMARY KEY, performed_by TEXT)");
            s.execute("INSERT INTO credential_audit VALUES (1, 'BCCPM4525P')");
            s.execute("CREATE TABLE vault_config (id INTEGER PRIMARY KEY, owner_pan TEXT, salt TEXT)");
            s.execute("INSERT INTO vault_config VALUES (1, NULL, 'x')");
            s.execute("CREATE TABLE mf_folios (id INTEGER PRIMARY KEY, owner_pan TEXT, folio_pan TEXT, pan_kyc TEXT, folio_no TEXT)");
            s.execute("INSERT INTO mf_folios VALUES (1, 'AIGPR6090R', 'AIGPR6090R', 'OK', 'F1')");
            s.execute("CREATE TABLE mf_import_batch (id INTEGER PRIMARY KEY, pan TEXT, file_name TEXT, report_pan TEXT)");
            s.execute("INSERT INTO mf_import_batch VALUES (1, 'BCCPM4525P', 'a.pdf', 'X')");
            s.execute("CREATE TABLE monthly_plan_entry (id INTEGER PRIMARY KEY, plan_month INTEGER, start_date INTEGER, end_date INTEGER)");
            s.execute("INSERT INTO monthly_plan_entry VALUES (1, " + DEC_1_IST + ", " + DEC_1_IST + ", NULL)");
            s.execute("INSERT INTO monthly_plan_entry VALUES (2, " + DEC_1_UTC + ", NULL, NULL)");
        }

        try (Connection c = DriverManager.getConnection(url)) {
            DataMigrations.run(c);
        }

        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            assertEquals("Zerodha", text(s, "SELECT app_name FROM credentials WHERE client_id = 1"));
            assertFalse(hasColumn(s, "credentials", "owner_pan"));
            assertFalse(hasColumn(s, "credentials", "client_pan"));
            assertEquals(2L, number(s, "SELECT performed_by_client_id FROM credential_audit WHERE id = 1"));
            assertFalse(hasColumn(s, "credential_audit", "performed_by"));
            // Ownerless vault follows the credentials owner (Raj, client 1).
            assertEquals(1L, number(s, "SELECT client_id FROM vault_config WHERE id = 1"));
            assertFalse(hasColumn(s, "vault_config", "owner_pan"));
            assertEquals(1L, number(s, "SELECT client_id FROM mf_folios WHERE id = 1"));
            assertFalse(hasColumn(s, "mf_folios", "owner_pan"));
            assertFalse(hasColumn(s, "mf_folios", "folio_pan"));
            assertFalse(hasColumn(s, "mf_folios", "pan_kyc"));
            assertEquals(2L, number(s, "SELECT client_id FROM mf_import_batch WHERE id = 1"));
            assertFalse(hasColumn(s, "mf_import_batch", "pan"));
            assertFalse(hasColumn(s, "mf_import_batch", "report_pan"));
            assertEquals(DEC_1_UTC, number(s, "SELECT plan_month FROM monthly_plan_entry WHERE id = 1"));
            assertEquals(DEC_1_UTC, number(s, "SELECT plan_month FROM monthly_plan_entry WHERE id = 2"));
        }

        // Second run: markers stop every step.
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            int before = countMarkers(s);
            DataMigrations.run(c);
            assertEquals(before, countMarkers(s));
        }
    }

    @Test
    void onlyClientPanRemainsInDatabase(@TempDir Path tempDir) throws Exception {
        String url = "jdbc:sqlite:" + tempDir.resolve("pan.db");
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE client (id INTEGER PRIMARY KEY, pan TEXT)");
            s.execute("INSERT INTO client VALUES (1, 'ABCDE1234F')");
            s.execute("CREATE TABLE bond (id INTEGER PRIMARY KEY)");
            s.execute("INSERT INTO bond VALUES (1)");
        }
        try (Connection c = DriverManager.getConnection(url)) {
            DataMigrations.run(c);
        }
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            assertTrue(hasColumn(s, "client", "pan"));
            assertTrue(hasColumn(s, "app_data_migration", "name"));
        }
    }

    @Test
    void movesShareHoldingPricesToMarketFeed(@TempDir Path tempDir) throws Exception {
        String url = "jdbc:sqlite:" + tempDir.resolve("shares.db");
        long dec1 = DEC_1_UTC;
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE share_holding (id INTEGER PRIMARY KEY, client_id INTEGER, isin TEXT, "
                    + "description TEXT, closing_price NUMERIC, current_balance NUMERIC, "
                    + "previous_description TEXT, previous_closing_price NUMERIC, "
                    + "created_at INTEGER, updated_at INTEGER)");
            s.execute("INSERT INTO share_holding VALUES "
                    + "(1, 1, 'ine021a01026', 'OLD NAME', 10.0, 5, NULL, NULL, " + dec1 + ", " + dec1 + ")");
            s.execute("INSERT INTO share_holding VALUES "
                    + "(2, 1, 'INE021A01026', 'ASIAN PAINTS LIMITED', 2468.0, 10, NULL, NULL, "
                    + dec1 + ", " + (dec1 + 1000) + ")");
            s.execute("CREATE TABLE share_import_row (id INTEGER PRIMARY KEY, client_id INTEGER, "
                    + "isin TEXT, description TEXT, closing_price NUMERIC)");
        }

        try (Connection c = DriverManager.getConnection(url)) {
            DataMigrations.run(c);
        }

        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            assertEquals(1L, number(s, "SELECT COUNT(*) FROM market_share_price"));
            assertEquals("ASIAN PAINTS LIMITED",
                    text(s, "SELECT description FROM market_share_price WHERE isin = 'INE021A01026'"));
            assertEquals(2468.0, number(s, "SELECT CAST(market_price AS INTEGER) FROM market_share_price"));
            assertEquals(dec1, number(s, "SELECT price_date FROM market_share_price"));
            assertTrue(hasColumn(s, "share_import_row", "statement_date"));
            assertFalse(hasColumn(s, "share_holding", "description"));
            assertFalse(hasColumn(s, "share_holding", "closing_price"));
            assertFalse(hasColumn(s, "share_holding", "previous_description"));
            assertFalse(hasColumn(s, "share_holding", "previous_closing_price"));
            assertTrue(hasColumn(s, "market_price_review", "client_id"));
        }
    }

    private static String text(Statement s, String sql) throws Exception {
        try (ResultSet rs = s.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private static long number(Statement s, String sql) throws Exception {
        try (ResultSet rs = s.executeQuery(sql)) {
            return rs.next() ? rs.getLong(1) : -1L;
        }
    }

    private static boolean hasColumn(Statement s, String table, String column) throws Exception {
        try (ResultSet rs = s.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int countMarkers(Statement s) throws Exception {
        try (ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM app_data_migration")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
