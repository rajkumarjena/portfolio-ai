package com.artech.portfolio.migration;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Monthly Planner dates are calendar dates, not instants. SQLite stores them as
 * epoch milliseconds, so a row saved while the JVM ran in IST carries 18:30 UTC
 * of the previous day instead of 00:00 UTC. This step truncates every planner
 * date to the date only - UTC midnight of the nearest day - so the same calendar
 * date is read on every machine. Rows already at UTC midnight and text dates are
 * normalized too.
 */
final class PlannerDateMigration {

    private static final long DAY_MILLIS = 86_400_000L;
    private static final long HALF_DAY_MILLIS = 43_200_000L;

    private static final String[][] PLANNER_DATE_COLUMNS = {
            {"monthly_plan_entry", "plan_month"},
            {"monthly_plan_entry", "start_date"},
            {"monthly_plan_entry", "end_date"},
            {"monthly_plan_history", "plan_month"},
            {"monthly_fund_transfer", "transfer_date"}
    };

    private PlannerDateMigration() {
    }

    static void migrate(Connection connection) throws SQLException {
        int updated = 0;
        try (Statement statement = connection.createStatement()) {
            for (String[] target : PLANNER_DATE_COLUMNS) {
                String table = target[0];
                String column = target[1];
                Set<String> columns = DataMigrations.columns(connection, table);
                if (!columns.contains(column)) {
                    continue;
                }
                try (ResultSet rs = statement.executeQuery(
                        "SELECT id, " + column + " FROM " + table
                                + " WHERE typeof(" + column + ") = 'text'")) {
                    List<long[]> conversions = new ArrayList<>();
                    while (rs.next()) {
                        String raw = rs.getString(2);
                        if (raw == null || !raw.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
                            continue;
                        }
                        long millis = LocalDate.parse(raw.substring(0, 10))
                                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
                        conversions.add(new long[]{rs.getLong(1), millis});
                    }
                    if (!conversions.isEmpty()) {
                        try (PreparedStatement update = connection.prepareStatement(
                                "UPDATE " + table + " SET " + column + " = ? WHERE id = ?")) {
                            for (long[] conversion : conversions) {
                                update.setLong(1, conversion[1]);
                                update.setLong(2, conversion[0]);
                                update.addBatch();
                            }
                            for (int count : update.executeBatch()) {
                                updated += Math.max(count, 0);
                            }
                        }
                    }
                }
                updated += statement.executeUpdate("UPDATE " + table
                        + " SET " + column + " = ((" + column + " + " + HALF_DAY_MILLIS + ") / " + DAY_MILLIS
                        + ") * " + DAY_MILLIS
                        + " WHERE typeof(" + column + ") = 'integer'"
                        + " AND " + column + " % " + DAY_MILLIS + " != 0");
            }
        }
        org.slf4j.LoggerFactory.getLogger(PlannerDateMigration.class)
                .info("Planner dates truncated to UTC midnight: {} value(s)", updated);
    }
}
