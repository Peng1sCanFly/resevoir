
package projectcsi.reservoir;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class EventDAO {

    private static final String EVENT_QUERY =
            "SELECT e.*, "
            + "a.first_name || ' ' || a.last_name AS host_name, "
            + "COALESCE(SUM(r.number_of_tickets), 0) "
            + "AS tickets_reserved "
            + "FROM events e "
            + "JOIN accounts a "
            + "ON e.host_account_id = a.account_id "
            + "LEFT JOIN reservations r "
            + "ON e.event_id = r.event_id ";

    // Save a newly created event to SQLite.
    public boolean createEvent(int hostAccountId, Event event)
            throws SQLException {

        if (hostAccountId <= 0
                || event.getCapacity() <= 0
                || !Double.isFinite(event.getPrice())
                || event.getPrice() < 0) {

            throw new IllegalArgumentException(
                    "Invalid event information."
            );
        }

        String sql =
                "INSERT INTO events ("
                + "host_account_id, "
                + "event_name, "
                + "description, "
                + "location, "
                + "event_date, "
                + "event_time, "
                + "end_time, "
                + "capacity, "
                + "price_per_ticket"
                + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, hostAccountId);
            stmt.setString(2, event.getEventName());
            stmt.setString(3, event.getDescription());
            stmt.setString(4, event.getLocation());
            stmt.setString(5, event.getDate());
            stmt.setString(6, event.getTime());
            stmt.setString(7, event.getEndTime());
            stmt.setInt(8, event.getCapacity());
            stmt.setDouble(9, event.getPrice());

            return stmt.executeUpdate() == 1;
        }
    }

    // Retrieve all events hosted on Reservoir.
    public List<Event> getAllEvents() throws SQLException {

        String sql = EVENT_QUERY
                + "GROUP BY e.event_id "
                + "ORDER BY e.event_date, e.event_time";

        List<Event> events = new ArrayList<>();

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                events.add(mapEvent(rs));
            }
        }

        return events;
    }

    // Retrieve events hosted by a specific user.
    public List<Event> getHostedEvents(int accountId)
            throws SQLException {

        String sql = EVENT_QUERY
                + "WHERE e.host_account_id = ? "
                + "GROUP BY e.event_id "
                + "ORDER BY e.event_date, e.event_time";

        List<Event> events = new ArrayList<>();

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, accountId);

            try (ResultSet rs = stmt.executeQuery()) {

                while (rs.next()) {
                    events.add(mapEvent(rs));
                }
            }
        }

        return events;
    }

    // Retrieve events a specific user registered for.
    public List<Event> getRegisteredEvents(int accountId)
            throws SQLException {

        String sql = EVENT_QUERY
                + "WHERE EXISTS ("
                + "SELECT 1 FROM reservations ur "
                + "WHERE ur.event_id = e.event_id "
                + "AND ur.account_id = ?"
                + ") "
                + "GROUP BY e.event_id "
                + "ORDER BY e.event_date, e.event_time";

        List<Event> events = new ArrayList<>();

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, accountId);

            try (ResultSet rs = stmt.executeQuery()) {

                while (rs.next()) {
                    events.add(mapEvent(rs));
                }
            }
        }

        return events;
    }

    // Convert database results into Event objects.
    private Event mapEvent(ResultSet rs)
            throws SQLException {

        return new Event(
                rs.getInt("event_id"),
                rs.getInt("host_account_id"),
                rs.getString("host_name"),
                rs.getString("event_name"),
                rs.getString("description"),
                rs.getString("location"),
                rs.getString("event_date"),
                rs.getString("event_time"),
                rs.getString("end_time"),
                rs.getInt("capacity"),
                rs.getDouble("price_per_ticket"),
                rs.getInt("tickets_reserved")
        );
    }

    // Test event retrieval.
    public static void main(String[] args) {

        EventDAO dao = new EventDAO();

        try {
            System.out.println("=== ALL PLATFORM EVENTS ===");

            for (Event event : dao.getAllEvents()) {

                System.out.println(
                        event.getEventName()
                        + " | Host: " + event.getHostName()
                        + " | Remaining capacity: "
                        + event.getRemainingCapacity()
                );
            }

            System.out.println(
                    "\n=== EVENTS HOSTED BY ACCOUNT 1 ==="
            );

            for (Event event : dao.getHostedEvents(1)) {
                System.out.println(event.getEventName());
            }

            System.out.println(
                    "\n=== EVENTS REGISTERED BY ACCOUNT 2 ==="
            );

            for (Event event : dao.getRegisteredEvents(2)) {
                System.out.println(event.getEventName());
            }

            System.out.println("\n=== USER FILTERING TESTS ===");

            System.out.println(
                    "Account 4 registered events: "
                    + dao.getRegisteredEvents(4).size()
            );

            System.out.println(
                    "Account 2 hosted events: "
                    + dao.getHostedEvents(2).size()
            );

        } catch (SQLException e) {

            System.out.println(
                    "Database error: " + e.getMessage()
            );

            e.printStackTrace();
        }
    }
}
