package com.artech.portfolio.maintenance;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.server.servlet.context.ServletWebServerInitializedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * CRED_V2 data migration: the Credential Vault used to be one vault for the whole
 * application (a single vault_config row with no owner). V2 makes it multi-user,
 * one vault per client PAN.
 *
 * <p>This startup migration gives that existing single vault to the client who
 * actually owns the stored credentials - in production that is AIGPR6090R, the
 * client whose PAN is also their login id and their Master Password. The choice is
 * made from the data, never hard-coded, so the same code is correct on any copy of
 * the database.</p>
 *
 * <p>Nothing is deleted: the row keeps its salt and wrapped DEK, so the current
 * Master Password still opens it. The migration is idempotent and only ever
 * touches a row that has no owner.</p>
 */
@Component
public class CredV2Migration {

    private static final Logger log = LoggerFactory.getLogger(CredV2Migration.class);

    private final DataSource dataSource;

    public CredV2Migration(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** Runs whenever a real web server comes up (after Hibernate's own DDL). */
    @Order(20) // after the other start-up migrations
    @EventListener(ServletWebServerInitializedEvent.class)
    public void migrateOnStartup() {
        try {
            String owner = migrate();
            if (owner != null) {
                log.info("CRED_V2 migration complete: the existing vault now belongs to {}", owner);
            }
        } catch (Exception e) {
            // Never block startup - the log carries the detail for the admin.
            log.error("CRED_V2 vault migration failed", e);
        }
    }

    /**
     * Assigns an ownerless vault row to the client who owns the credentials.
     *
     * @return the PAN that received the vault, or null when nothing needed moving
     */
    String migrate() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            Set<String> columns = columns(connection, "vault_config");
            if (columns.isEmpty()) {
                return null; // no vault table yet - a fresh install creates it on demand
            }
            ensureColumn(connection, columns, "owner_pan", "TEXT");
            ensureColumn(connection, columns, "updated_at", "DATETIME");

            List<Long> ownerless = new ArrayList<>();
            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("""
                         SELECT id FROM vault_config
                         WHERE owner_pan IS NULL OR TRIM(owner_pan) = ''
                         ORDER BY id""")) {
                while (rs.next()) {
                    ownerless.add(rs.getLong(1));
                }
            }
            if (ownerless.isEmpty()) {
                return null;
            }

            String owner = credentialOwner(connection);
            if (owner == null) {
                owner = firstClient(connection);
            }
            if (owner == null) {
                log.warn("CRED_V2 migration: no client found, the existing vault stays unassigned");
                return null;
            }
            if (vaultOwnerExists(connection, owner)) {
                log.warn("CRED_V2 migration: {} already has a vault, the legacy vault stays unassigned",
                        owner);
                return null;
            }

            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE vault_config SET owner_pan = ? WHERE id = ?")) {
                update.setString(1, owner);
                update.setLong(2, ownerless.get(0));
                update.executeUpdate();
            }
            if (ownerless.size() > 1) {
                log.warn("CRED_V2 migration: {} extra unowned vault rows left untouched",
                        ownerless.size() - 1);
            }
            return owner;
        }
    }

    /** The client who owns the most stored credentials - the real vault user. */
    private String credentialOwner(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("""
                     SELECT cl.pan
                     FROM credentials cr
                     JOIN client cl ON UPPER(cl.pan) = UPPER(cr.owner_pan)
                     WHERE cr.owner_pan IS NOT NULL AND TRIM(cr.owner_pan) <> ''
                     GROUP BY cl.pan
                     ORDER BY COUNT(*) DESC, cl.id ASC
                     LIMIT 1""")) {
            return rs.next() ? rs.getString(1) : null;
        } catch (SQLException e) {
            log.warn("CRED_V2 migration: could not read credential owners ({})", e.getMessage());
            return null;
        }
    }

    /** Last resort: the earliest registered client, as StartupClientBackfill also does. */
    private String firstClient(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(
                     "SELECT pan FROM client ORDER BY id ASC LIMIT 1")) {
            return rs.next() ? rs.getString(1) : null;
        } catch (SQLException e) {
            log.warn("CRED_V2 migration: could not read clients ({})", e.getMessage());
            return null;
        }
    }

    private boolean vaultOwnerExists(Connection connection, String pan) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT COUNT(*) FROM vault_config WHERE UPPER(owner_pan) = UPPER(?)")) {
            query.setString(1, pan);
            try (ResultSet rs = query.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    /** Hibernate adds a new column itself, but an explicit guarded ALTER is cheaper than a surprise. */
    private void ensureColumn(Connection connection, Set<String> columns, String name, String type)
            throws SQLException {
        if (columns.contains(name)) {
            return;
        }
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE vault_config ADD COLUMN " + name + " " + type);
        }
        columns.add(name);
    }

    /** Column names of one table (empty when the table does not exist yet). */
    private Set<String> columns(Connection connection, String table) throws SQLException {
        Set<String> names = new HashSet<>();
        // Table names are compile-time constants above, never user input.
        try (ResultSet rs = connection.createStatement()
                .executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                names.add(rs.getString("name").toLowerCase());
            }
        }
        return names;
    }
}
