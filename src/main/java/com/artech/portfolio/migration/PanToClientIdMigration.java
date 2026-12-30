package com.artech.portfolio.migration;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Set;

/**
 * Moves every PAN reference that was used as an owner key to the client id and
 * removes PAN data columns. After this step the only PAN in the database is
 * {@code client.pan}, which is the login name.
 */
final class PanToClientIdMigration {

    private static final List<String> MF_OWNER_PAN_TABLES = List.of(
            "mf_folios", "mf_tmp_folios",
            "mf_folio_schemes", "mf_tmp_folio_schemes",
            "mf_folio_schemes_nominees", "mf_tmp_folio_schemes_nominees",
            "mf_folio_scheme_transactions", "mf_tmp_folio_scheme_transactions",
            "mf_folio_schemes_valuation", "mf_tmp_folio_schemes_valuation",
            "mf_portfolio_summary", "mf_tmp_portfolio_summary",
            "mf_summary_reconciliation");

    private PanToClientIdMigration() {
    }

    static void migrate(Connection connection) throws SQLException {
        // ---- credentials: owner_pan / client_pan -> client_id
        if (!DataMigrations.columns(connection, "credentials").isEmpty()) {
            addColumn(connection, "credentials", "client_id", "INTEGER");
            mapPanColumn(connection, "credentials", "owner_pan", "client_id");
            mapPanColumn(connection, "credentials", "client_pan", "client_id");
            dropColumn(connection, "credentials", "owner_pan");
            dropColumn(connection, "credentials", "client_pan");
        }

        // ---- credential_audit: performed_by (PAN) -> performed_by_client_id
        if (!DataMigrations.columns(connection, "credential_audit").isEmpty()) {
            addColumn(connection, "credential_audit", "performed_by_client_id", "INTEGER");
            mapPanColumn(connection, "credential_audit", "performed_by", "performed_by_client_id");
            dropColumn(connection, "credential_audit", "performed_by");
        }

        // ---- vault_config: owner_pan -> client_id
        if (!DataMigrations.columns(connection, "vault_config").isEmpty()) {
            addColumn(connection, "vault_config", "client_id", "INTEGER");
            mapPanColumn(connection, "vault_config", "owner_pan", "client_id");
            // A vault created before CRED_V2 has no owner: give it to the client
            // that owns the credentials, or to the first client.
            exec(connection, "UPDATE vault_config SET client_id = ("
                    + "SELECT cr.client_id FROM credentials cr WHERE cr.client_id IS NOT NULL "
                    + "GROUP BY cr.client_id ORDER BY COUNT(*) DESC, cr.client_id ASC LIMIT 1) "
                    + "WHERE client_id IS NULL");
            exec(connection, "UPDATE vault_config SET client_id = (SELECT MIN(id) FROM client) "
                    + "WHERE client_id IS NULL");
            dropColumn(connection, "vault_config", "owner_pan");
        }

        // ---- mutual fund tables: owner_pan -> client_id and drop folio PAN columns
        for (String table : MF_OWNER_PAN_TABLES) {
            if (DataMigrations.columns(connection, table).isEmpty()) {
                continue;
            }
            addColumn(connection, table, "client_id", "INTEGER");
            mapPanColumn(connection, table, "owner_pan", "client_id");
            dropColumn(connection, table, "owner_pan");
        }
        for (String table : List.of("mf_folios", "mf_tmp_folios")) {
            if (DataMigrations.columns(connection, table).isEmpty()) {
                continue;
            }
            dropColumn(connection, table, "folio_pan");
            dropColumn(connection, table, "pan_kyc");
        }

        // ---- mf_import_batch: pan -> client_id
        if (!DataMigrations.columns(connection, "mf_import_batch").isEmpty()) {
            addColumn(connection, "mf_import_batch", "client_id", "INTEGER");
            mapPanColumn(connection, "mf_import_batch", "pan", "client_id");
            dropColumn(connection, "mf_import_batch", "pan");
        }
    }

    private static void addColumn(Connection connection, String table, String column, String type)
            throws SQLException {
        Set<String> columns = DataMigrations.columns(connection, table);
        if (!columns.contains(column)) {
            exec(connection, "ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
        }
    }

    /** Backfills target from a PAN column through client.pan (case-insensitive). */
    private static void mapPanColumn(Connection connection, String table, String panColumn, String target)
            throws SQLException {
        if (!DataMigrations.columns(connection, table).contains(panColumn)) {
            return;
        }
        exec(connection, "UPDATE " + table + " SET " + target + " = ("
                + "SELECT MIN(cl.id) FROM client cl WHERE UPPER(TRIM(cl.pan)) = UPPER(TRIM(" + table + "." + panColumn + ")))"
                + " WHERE " + target + " IS NULL AND " + panColumn + " IS NOT NULL AND TRIM(" + panColumn + ") <> ''");
    }

    private static void dropColumn(Connection connection, String table, String column) throws SQLException {
        if (DataMigrations.columns(connection, table).contains(column)) {
            exec(connection, "ALTER TABLE " + table + " DROP COLUMN " + column);
        }
    }

    private static void exec(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }
}
