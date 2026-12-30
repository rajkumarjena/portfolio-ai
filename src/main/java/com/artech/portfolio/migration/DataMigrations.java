package com.artech.portfolio.migration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * All one-time data migrations and corrections of the application.
 *
 * <p>Each step runs at most once, tracked by name in {@code app_data_migration}.
 * The order matters: older schema fixes run before the PAN-to-client-id move.</p>
 */
public final class DataMigrations {

    private static final Logger log = LoggerFactory.getLogger(DataMigrations.class);

    private static final List<String> MF_IMPORT_BATCH_OBSOLETE_COLUMNS = List.of(
            "error_count", "exists_count", "holding_count", "mapped_count",
            "new_count", "new_scheme_count", "txn_line_count",
            "rpt_current", "rpt_holdings_count", "rpt_invested", "rpt_profit",
            "rpt_txn_count", "rpt_units",
            "report_pan", "validation_details");

    private interface Step {
        void run(Connection connection) throws Exception;
    }

    private record NamedStep(String name, Step step) {
    }

    private DataMigrations() {
    }

    /** Runs every step that has not run yet. Safe to call on every deployment. */
    public static void run(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS app_data_migration (name TEXT PRIMARY KEY)");
        }
        Set<String> applied = new HashSet<>();
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT name FROM app_data_migration")) {
            while (rs.next()) {
                applied.add(rs.getString(1));
            }
        }
        List<NamedStep> steps = List.of(
                new NamedStep("bond_v9_schema", DataMigrations::bondV9Schema),
                new NamedStep("bond_v12_sip_start_date", DataMigrations::bondV12SipStartDate),
                new NamedStep("fd_v1_drop_tenure", DataMigrations::fdV1DropTenure),
                new NamedStep("mf_import_batch_cleanup", DataMigrations::mfImportBatchCleanup),
                new NamedStep("mf_amc_normalization", MfAmcMigration::migrate),
                new NamedStep("planner_date_only", PlannerDateMigration::migrate),
                new NamedStep("pan_to_client_id", PanToClientIdMigration::migrate),
                new NamedStep("legacy_client_backfill", DataMigrations::legacyClientBackfill),
                new NamedStep("share_v6_market_feed", ShareMarketPriceMigration::migrate));
        for (NamedStep step : steps) {
            if (applied.contains(step.name())) {
                continue;
            }
            try {
                step.step().run(connection);
            } catch (Exception e) {
                throw new SQLException("Migration step '" + step.name() + "' failed: " + e.getMessage(), e);
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO app_data_migration (name) VALUES (?)")) {
                insert.setString(1, step.name());
                insert.executeUpdate();
            }
            log.info("Data migration step '{}' complete", step.name());
        }
    }

    // ------------------------------------------------------------ bond_v9_schema

    private static void bondV9Schema(Connection connection) throws SQLException {
        try (Statement s = connection.createStatement()) {
            Set<String> sipColumns = columns(connection, "bond_sip");
            if (!sipColumns.isEmpty()) {
                if (sipColumns.contains("create_date")) {
                    if (!sipColumns.contains("investment_date")) {
                        s.execute("ALTER TABLE bond_sip RENAME COLUMN create_date TO investment_date");
                    } else {
                        s.executeUpdate("UPDATE bond_sip SET investment_date = create_date WHERE investment_date IS NULL");
                        s.execute("ALTER TABLE bond_sip DROP COLUMN create_date");
                    }
                }
                if (sipColumns.contains("actual_sip_amount")) {
                    s.execute("ALTER TABLE bond_sip DROP COLUMN actual_sip_amount");
                }
                normalizeTextDates(connection, s, "bond_sip", "investment_date");
                normalizeTextDates(connection, s, "bond_sip", "sip_date");
            }
            if (columns(connection, "bond").contains("investment_type")) {
                s.executeUpdate("UPDATE bond SET investment_type = 'One Time Investment' "
                        + "WHERE investment_type IS NULL OR investment_type = ''");
                s.executeUpdate("UPDATE bond SET status = 'EXECUTED' "
                        + "WHERE status IS NULL OR status = ''");
            }
            s.execute("DROP TABLE IF EXISTS bond_sip_transaction");
        }
    }

    private static void bondV12SipStartDate(Connection connection) throws SQLException {
        if (!columns(connection, "bond").contains("investment_type")) {
            return;
        }
        try (Statement s = connection.createStatement()) {
            s.executeUpdate("UPDATE bond SET investment_date = interest_payment_start_date "
                    + "WHERE bond_sip_id IS NOT NULL "
                    + "AND investment_type = 'SIP Investment' "
                    + "AND interest_payment_start_date IS NOT NULL");
        }
    }

    private static void normalizeTextDates(Connection connection, Statement statement,
                                           String table, String column) throws SQLException {
        try (ResultSet rs = statement.executeQuery("SELECT id, " + column + " FROM " + table
                + " WHERE typeof(" + column + ") = 'text'")) {
            java.util.List<long[]> conversions = new java.util.ArrayList<>();
            while (rs.next()) {
                String raw = rs.getString(2);
                if (raw == null || !raw.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
                    continue;
                }
                long millis = java.time.LocalDate.parse(raw.substring(0, 10))
                        .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
                conversions.add(new long[]{rs.getLong(1), millis});
            }
            if (conversions.isEmpty()) {
                return;
            }
            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE " + table + " SET " + column + " = ? WHERE id = ?")) {
                for (long[] conversion : conversions) {
                    update.setLong(1, conversion[1]);
                    update.setLong(2, conversion[0]);
                    update.addBatch();
                }
                update.executeBatch();
            }
        }
    }

    // ------------------------------------------------------------ fd_v1_drop_tenure

    private static void fdV1DropTenure(Connection connection) throws SQLException {
        if (columns(connection, "fixed_deposit").contains("tenure_months")) {
            try (Statement s = connection.createStatement()) {
                s.execute("ALTER TABLE fixed_deposit DROP COLUMN tenure_months");
            }
        }
    }

    // ------------------------------------------------------- mf_import_batch_cleanup

    private static void mfImportBatchCleanup(Connection connection) throws SQLException {
        Set<String> columns = columns(connection, "mf_import_batch");
        if (columns.isEmpty()) {
            return;
        }
        try (Statement s = connection.createStatement()) {
            for (String column : MF_IMPORT_BATCH_OBSOLETE_COLUMNS) {
                if (columns.contains(column)) {
                    s.execute("ALTER TABLE mf_import_batch DROP COLUMN " + column);
                }
            }
        }
    }

    // ------------------------------------------------------- legacy_client_backfill

    private static void legacyClientBackfill(Connection connection) throws SQLException {
        try (Statement s = connection.createStatement()) {
            if (columns(connection, "fixed_deposit").contains("client_id")) {
                s.executeUpdate("UPDATE fixed_deposit SET client_id = (SELECT MIN(id) FROM client) "
                        + "WHERE client_id IS NULL");
            }
            if (columns(connection, "bond").contains("client_id")) {
                s.executeUpdate("UPDATE bond SET client_id = (SELECT MIN(id) FROM client) "
                        + "WHERE client_id IS NULL");
            }
        }
    }

    /** Lower-case column names of one table (empty when the table does not exist). */
    static Set<String> columns(Connection connection, String table) throws SQLException {
        Set<String> names = new HashSet<>();
        try (ResultSet rs = connection.createStatement()
                .executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                names.add(rs.getString("name").toLowerCase(Locale.ROOT));
            }
        }
        return names;
    }
}
