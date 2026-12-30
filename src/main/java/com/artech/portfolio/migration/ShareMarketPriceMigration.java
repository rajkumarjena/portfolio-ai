package com.artech.portfolio.migration;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Set;

/**
 * SHARE_V6 10/20: moves the ISIN Description and Closing Price from
 * share_holding into the central Market Share Price Feed table, then removes
 * those columns from share_holding. Also creates the Review Market Price Feed
 * table and adds the CDSL statement date column to share_import_row.
 */
final class ShareMarketPriceMigration {

    private ShareMarketPriceMigration() {
    }

    static void migrate(Connection connection) throws SQLException {
        try (Statement s = connection.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS market_share_price ("
                    + "isin VARCHAR(255) PRIMARY KEY, description VARCHAR(500), "
                    + "market_price NUMERIC(19,4), price_date DATE)");
            s.execute("CREATE TABLE IF NOT EXISTS market_price_review ("
                    + "isin VARCHAR(255) NOT NULL, client_id BIGINT NOT NULL, "
                    + "market_price NUMERIC(19,4), last_update_date DATE, "
                    + "new_date DATE, status VARCHAR(20), PRIMARY KEY (isin, client_id))");
        }

        Set<String> holdingColumns = DataMigrations.columns(connection, "share_holding");
        if (!holdingColumns.isEmpty() && holdingColumns.contains("isin")) {
            copyHoldingPrices(connection, holdingColumns);
            dropColumn(connection, "share_holding", "description");
            dropColumn(connection, "share_holding", "closing_price");
            dropColumn(connection, "share_holding", "previous_description");
            dropColumn(connection, "share_holding", "previous_closing_price");
        }

        Set<String> importColumns = DataMigrations.columns(connection, "share_import_row");
        if (!importColumns.isEmpty() && !importColumns.contains("statement_date")) {
            try (Statement s = connection.createStatement()) {
                s.execute("ALTER TABLE share_import_row ADD COLUMN statement_date DATE");
            }
        }
    }

    /**
     * One central row per ISIN, using the most recently updated share_holding
     * row for its description and closing price. SQLite stores LocalDate as
     * epoch milliseconds, so the date is truncated to UTC start of day.
     */
    private static void copyHoldingPrices(Connection connection, Set<String> columns)
            throws SQLException {
        String description = columns.contains("description") ? "h.description" : "NULL";
        String price = columns.contains("closing_price") ? "h.closing_price" : "NULL";
        String rowDate = dateMillis("h", columns);
        String orderDate = orderMillis("h2", columns);
        String sql = "INSERT OR IGNORE INTO market_share_price "
                + "(isin, description, market_price, price_date) "
                + "SELECT UPPER(TRIM(h.isin)), " + description + ", " + price + ", "
                + "CASE WHEN " + rowDate + " IS NULL THEN NULL "
                + "ELSE (CAST(" + rowDate + " AS INTEGER) / 86400000) * 86400000 END "
                + "FROM share_holding h "
                + "WHERE h.isin IS NOT NULL AND TRIM(h.isin) <> '' "
                + "AND h.id = (SELECT h2.id FROM share_holding h2 "
                + "WHERE UPPER(TRIM(h2.isin)) = UPPER(TRIM(h.isin)) "
                + "ORDER BY " + orderDate + " DESC, h2.id DESC LIMIT 1)";
        try (Statement s = connection.createStatement()) {
            s.executeUpdate(sql);
        }
    }

    private static String dateMillis(String alias, Set<String> columns) {
        if (columns.contains("updated_at") && columns.contains("created_at")) {
            return "COALESCE(" + alias + ".updated_at, " + alias + ".created_at)";
        }
        if (columns.contains("updated_at")) {
            return alias + ".updated_at";
        }
        if (columns.contains("created_at")) {
            return alias + ".created_at";
        }
        return "NULL";
    }

    private static String orderMillis(String alias, Set<String> columns) {
        String value = dateMillis(alias, columns);
        return "NULL".equals(value) ? "0" : "COALESCE(" + value + ", 0)";
    }

    private static void dropColumn(Connection connection, String table, String column)
            throws SQLException {
        if (DataMigrations.columns(connection, table).contains(column)) {
            try (Statement s = connection.createStatement()) {
                s.execute("ALTER TABLE " + table + " DROP COLUMN " + column);
            }
        }
    }
}
