package projectcsi.reservoir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseConnection {

    private static final Path DATABASE_DIRECTORY = Paths.get(System.getProperty("user.home"), ".reservoir");

    private static final Path DATABASE_FILE = DATABASE_DIRECTORY.resolve("reservoir.db");

    private static final String URL = "jdbc:sqlite:" + DATABASE_FILE.toAbsolutePath();

    private DatabaseConnection() {
        // Utility class; do not create instances.
    }

    public static Connection getConnection() throws SQLException {

        try {
            Files.createDirectories(DATABASE_DIRECTORY);
        } catch (IOException e) {
            throw new SQLException("Could not create database directory.", e);
        }

        Connection connection = DriverManager.getConnection(URL);

        try {
            try (Statement stmt = connection.createStatement()) {
                stmt.execute("PRAGMA foreign_keys = ON");
                stmt.execute("PRAGMA busy_timeout = 5000");
            }

            initializeDatabase(connection);
            return connection;

        } catch (SQLException e) {
            try {
                connection.close();
            } catch (SQLException closeException) {
                e.addSuppressed(closeException);
            }
            throw e;
        }
    }

    private static synchronized void initializeDatabase(Connection connection)
            throws SQLException {

        connection.setAutoCommit(false);

        try (Statement stmt = connection.createStatement()) {

            // Store user accounts.
            stmt.execute(
                    "CREATE TABLE IF NOT EXISTS accounts ("
                            + "account_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "first_name TEXT NOT NULL, "
                            + "last_name TEXT NOT NULL, "
                            + "email TEXT NOT NULL UNIQUE, "
                            + "password_hash TEXT NOT NULL, "
                            + "phone_number TEXT, "
                            + "billing_address TEXT, "
                            + "created_at TEXT DEFAULT CURRENT_TIMESTAMP"
                            + ")");

            // Store events hosted by accounts.
            stmt.execute(
                    "CREATE TABLE IF NOT EXISTS events ("
                            + "event_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "host_account_id INTEGER NOT NULL, "
                            + "event_name TEXT NOT NULL, "
                            + "description TEXT, "
                            + "location TEXT NOT NULL, "
                            + "event_date TEXT NOT NULL, "
                            + "event_time TEXT NOT NULL, "
                            + "end_time TEXT, "
                            + "capacity INTEGER NOT NULL CHECK (capacity > 0), "
                            + "price_per_ticket NUMERIC NOT NULL DEFAULT 0 "
                            + "CHECK (price_per_ticket >= 0), "
                            + "created_at TEXT DEFAULT CURRENT_TIMESTAMP, "
                            + "FOREIGN KEY (host_account_id) "
                            + "REFERENCES accounts(account_id)"
                            + ")");

            // Store reservations made by accounts.
            stmt.execute(
                    "CREATE TABLE IF NOT EXISTS reservations ("
                            + "reservation_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "account_id INTEGER NOT NULL, "
                            + "event_name TEXT NOT NULL, "
                            + "location TEXT NOT NULL, "
                            + "event_date TEXT NOT NULL, "
                            + "event_time TEXT NOT NULL, "
                            + "end_time TEXT, "
                            + "number_of_tickets INTEGER NOT NULL, "
                            + "price_per_ticket NUMERIC NOT NULL, "
                            + "total_cost NUMERIC NOT NULL, "
                            + "section TEXT NOT NULL DEFAULT '', "
                            + "created_at TEXT DEFAULT CURRENT_TIMESTAMP, "
                            + "event_id INTEGER, "
                            + "FOREIGN KEY (account_id) "
                            + "REFERENCES accounts(account_id) ON DELETE CASCADE, "
                            + "FOREIGN KEY (event_id) "
                            + "REFERENCES events(event_id), "
                            + "UNIQUE (account_id, event_name, location, "
                            + "event_date, event_time, section)"
                            + ")");

            // Add columns introduced in later versions without deleting data.
            ensureColumn(
                    connection,
                    "events",
                    "end_time",
                    "ALTER TABLE events ADD COLUMN end_time TEXT");

            ensureColumn(
                    connection,
                    "reservations",
                    "end_time",
                    "ALTER TABLE reservations ADD COLUMN end_time TEXT");

            if (!hasEventIdColumn(connection)) {
                stmt.execute(
                        "ALTER TABLE reservations "
                                + "ADD COLUMN event_id INTEGER "
                                + "REFERENCES events(event_id)");
            }

            // Create or upgrade the saved payment methods table.
            createOrUpgradePaymentMethods(connection);

            // Indexes used by account-specific event and reservation queries.
            stmt.execute(
                    "CREATE INDEX IF NOT EXISTS idx_events_host "
                            + "ON events(host_account_id)");

            stmt.execute(
                    "CREATE INDEX IF NOT EXISTS idx_reservations_account "
                            + "ON reservations(account_id)");

            stmt.execute(
                    "CREATE INDEX IF NOT EXISTS idx_reservations_event "
                            + "ON reservations(event_id)");

            stmt.execute(
                    "CREATE INDEX IF NOT EXISTS idx_events_date_time "
                            + "ON events(event_date, event_time)");

            connection.commit();

        } catch (SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    private static void ensureColumn(
            Connection connection,
            String tableName,
            String columnName,
            String alterSql) throws SQLException {

        if (!hasColumn(connection, tableName, columnName)) {
            try (Statement stmt = connection.createStatement()) {
                stmt.execute(alterSql);
            }
        }
    }

    private static boolean hasColumn(
            Connection connection,
            String tableName,
            String columnName) throws SQLException {

        String sql = "PRAGMA table_info(" + tableName + ")";

        try (Statement stmt = connection.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                if (columnName.equalsIgnoreCase(rs.getString("name"))) {
                    return true;
                }
            }
        }

        return false;
    }

    private static boolean hasEventIdColumn(Connection connection)
            throws SQLException {
        return hasColumn(connection, "reservations", "event_id");
    }

    private static void createOrUpgradePaymentMethods(Connection connection)
            throws SQLException {

        boolean tableExists;

        try (PreparedStatement stmt = connection.prepareStatement(
                "SELECT name FROM sqlite_master "
                        + "WHERE type = 'table' AND name = 'payment_methods'");
                ResultSet rs = stmt.executeQuery()) {
            tableExists = rs.next();
        }

        if (!tableExists) {
            createPaymentMethodsTable(connection, "payment_methods");
            return;
        }

        /*
         * Earlier versions made cardholder_name, card_type, last_four, and
         * payment_token mandatory. The current saved-card form only needs
         * account_id, card_number, expiration_month, and expiration_year.
         *
         * Rebuild the table when necessary so older databases can use the
         * current form without losing existing payment-method records.
         */
        boolean needsUpgrade = !hasColumn(connection, "payment_methods", "card_number")
                || isColumnNotNull(connection, "payment_methods", "cardholder_name")
                || isColumnNotNull(connection, "payment_methods", "card_type")
                || isColumnNotNull(connection, "payment_methods", "last_four")
                || isColumnNotNull(connection, "payment_methods", "payment_token");

        if (!needsUpgrade) {
            return;
        }

        try (Statement stmt = connection.createStatement()) {
            stmt.execute("ALTER TABLE payment_methods RENAME TO payment_methods_old");
        }

        createPaymentMethodsTable(connection, "payment_methods");

        String cardholderName = selectColumnOrNull(
                connection, "payment_methods_old", "cardholder_name");
        String cardType = selectColumnOrNull(
                connection, "payment_methods_old", "card_type");
        String lastFour = selectColumnOrNull(
                connection, "payment_methods_old", "last_four");
        String cardNumber = selectColumnOrNull(
                connection, "payment_methods_old", "card_number");
        String paymentToken = selectColumnOrNull(
                connection, "payment_methods_old", "payment_token");
        String billingAddress = selectColumnOrNull(
                connection, "payment_methods_old", "billing_address");

        String copySql = "INSERT INTO payment_methods ("
                + "payment_id, account_id, cardholder_name, card_type, "
                + "last_four, card_number, expiration_month, "
                + "expiration_year, payment_token, billing_address"
                + ") SELECT "
                + "payment_id, account_id, "
                + cardholderName + ", "
                + cardType + ", "
                + lastFour + ", "
                + cardNumber + ", "
                + "expiration_month, expiration_year, "
                + paymentToken + ", "
                + billingAddress
                + " FROM payment_methods_old";

        try (Statement stmt = connection.createStatement()) {
            stmt.executeUpdate(copySql);
            stmt.execute("DROP TABLE payment_methods_old");
        }
    }

    private static void createPaymentMethodsTable(
            Connection connection,
            String tableName) throws SQLException {

        // tableName is an internal constant supplied by this class.
        String sql = "CREATE TABLE " + tableName + " ("
                + "payment_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "account_id INTEGER NOT NULL, "
                + "cardholder_name TEXT, "
                + "card_type TEXT, "
                + "last_four TEXT, "
                + "card_number TEXT, "
                + "expiration_month INTEGER NOT NULL, "
                + "expiration_year INTEGER NOT NULL, "
                + "payment_token TEXT UNIQUE, "
                + "billing_address TEXT, "
                + "FOREIGN KEY (account_id) "
                + "REFERENCES accounts(account_id) ON DELETE CASCADE"
                + ")";

        try (Statement stmt = connection.createStatement()) {
            stmt.execute(sql);
        }
    }

    private static boolean isColumnNotNull(
            Connection connection,
            String tableName,
            String columnName) throws SQLException {

        String sql = "PRAGMA table_info(" + tableName + ")";

        try (Statement stmt = connection.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                if (columnName.equalsIgnoreCase(rs.getString("name"))) {
                    return rs.getInt("notnull") == 1;
                }
            }
        }

        return false;
    }

    private static String selectColumnOrNull(
            Connection connection,
            String tableName,
            String columnName) throws SQLException {

        if (hasColumn(connection, tableName, columnName)) {
            return columnName;
        }

        return "NULL";
    }

    public static void main(String[] args) {

        try (Connection connection = getConnection()) {

            System.out.println(
                    "Successfully connected to Reservoir SQLite database!");

            System.out.println(
                    "Database location: " + DATABASE_FILE.toAbsolutePath());

            System.out.println(
                    "All database tables initialized successfully!");

            System.out.println(
                    "Hosted events and reservation integration initialized!");

        } catch (SQLException e) {

            System.out.println(
                    "Database connection failed: " + e.getMessage());

            e.printStackTrace();
        }
    }
}
