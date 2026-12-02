package com.rent_a_car_system.anomaly;

import com.rent_a_car_system.DatabaseConnection;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;

/**
 * Fills the database with test employees and time logs that trigger each of
 * the four anomaly types, then opens the review screen.
 *
 * Run main() with no arguments to load the test data and open the GUI.
 * Run main() with the argument "clean" to remove the test data again.
 *
 * Test employees use IDs 2001 to 2005, so real data is not touched.
 * Dates are worked out from today, so the "missing clock-out" case is always
 * old enough to be flagged. Running it twice is safe: old test data is
 * removed first.
 *
 *   2001 Test Long Shift    -> UNUSUAL_SHIFT_LENGTH  (one 16-hour shift)
 *   2002 Test Odd Start     -> ODD_CLOCK_IN_TIME     (usually 9 AM, once 2 AM)
 *   2003 Test Missing Out   -> MISSING_CLOCK_OUT     (clocked in, never out)
 *   2004 Test Overtime      -> EXCESS_WEEKLY_HOURS   (72 hours in one week)
 *   2005 Test Clean         -> no flags (control)
 */
public class AnomalyTestData {

    private static final int FIRST_ID = 2001;
    private static final int LAST_ID = 2005;

    public static void main(String[] args) throws SQLException {
        boolean cleanOnly = args.length > 0 && args[0].equalsIgnoreCase("clean");

        AnomalySchema.ensureTable();

        try (Connection conn = new DatabaseConnection().getConnection()) {
            clean(conn);
            if (cleanOnly) {
                System.out.println("Test data removed.");
                return;
            }
            seed(conn);
        }
        System.out.println("Test data loaded. Opening the review screen...");

        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) { }
            AnomalyReviewApp.open();
        });
    }

    // ------------------------------------------------------------------
    // Clean up
    // ------------------------------------------------------------------

    private static void clean(Connection conn) throws SQLException {
        String[] deletes = {
            "DELETE FROM AnomalyFlag WHERE LogID IN "
                + "(SELECT LogID FROM TimeLog WHERE EmployeeID BETWEEN ? AND ?)",
            "DELETE FROM TimeLog WHERE EmployeeID BETWEEN ? AND ?",
            "DELETE FROM Employee WHERE EmployeeID BETWEEN ? AND ?"
        };
        for (String sql : deletes) {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, FIRST_ID);
                ps.setInt(2, LAST_ID);
                ps.executeUpdate();
            }
        }
    }

    // ------------------------------------------------------------------
    // Seed
    // ------------------------------------------------------------------

    private static void seed(Connection conn) throws SQLException {
        addEmployee(conn, 2001, "Test Long Shift", 15.00);
        addEmployee(conn, 2002, "Test Odd Start", 15.00);
        addEmployee(conn, 2003, "Test Missing Out", 15.00);
        addEmployee(conn, 2004, "Test Overtime", 15.00);
        addEmployee(conn, 2005, "Test Clean", 15.00);

        // Two full weeks in the past, starting on a Monday.
        LocalDate weekA = LocalDate.now()
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusDays(14);
        LocalDate weekB = weekA.plusDays(7);

        // 2001: seven normal 9-to-5 days, then a 16-hour shift (Wed of week B)
        normalDays(conn, 2001, weekA, 5, 9, 8);
        normalDays(conn, 2001, weekB, 2, 9, 8);
        addLog(conn, 2001, weekB.plusDays(2).atTime(9, 0), weekB.plusDays(3).atTime(1, 0));

        // 2002: seven normal 9-to-5 days, then a shift starting at 2 AM
        normalDays(conn, 2002, weekA, 5, 9, 8);
        normalDays(conn, 2002, weekB, 2, 9, 8);
        addLog(conn, 2002, weekB.plusDays(2).atTime(2, 0), weekB.plusDays(2).atTime(10, 0));

        // 2003: six normal days, then clocked in two days ago and never clocked out
        normalDays(conn, 2003, weekA, 5, 9, 8);
        normalDays(conn, 2003, weekB, 1, 9, 8);
        addLog(conn, 2003, LocalDate.now().minusDays(2).atTime(9, 0), null);

        // 2004: a normal week, then six 12-hour days in a row (72 hours)
        normalDays(conn, 2004, weekA, 5, 7, 8);
        normalDays(conn, 2004, weekB, 6, 7, 12);

        // 2005: control. Steady shifts, should not be flagged.
        normalDays(conn, 2005, weekA, 5, 8, 8);
        normalDays(conn, 2005, weekB, 3, 8, 8);
    }

    /** Adds one shift per day starting at the given Monday, for the given number of days. */
    private static void normalDays(Connection conn, int employeeId, LocalDate monday,
                                   int days, int startHour, int lengthHours) throws SQLException {
        for (int d = 0; d < days; d++) {
            LocalDateTime in = monday.plusDays(d).atTime(startHour, 0);
            addLog(conn, employeeId, in, in.plusHours(lengthHours));
        }
    }

    private static void addEmployee(Connection conn, int id, String name, double rate) throws SQLException {
        String sql = "INSERT INTO Employee (EmployeeID, [Name], Role, HourlyRate, Active, CurrentStatus) "
                   + "VALUES (?, ?, 'employee', ?, ?, 'Out')";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.setString(2, name);
            ps.setDouble(3, rate);
            ps.setBoolean(4, true);
            ps.executeUpdate();
        }
    }

    private static void addLog(Connection conn, int employeeId, LocalDateTime in, LocalDateTime out)
            throws SQLException {
        String sql = "INSERT INTO TimeLog (EmployeeID, ClockIn, ClockOut) VALUES (?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, employeeId);
            ps.setTimestamp(2, Timestamp.valueOf(in));
            if (out == null) {
                ps.setNull(3, java.sql.Types.TIMESTAMP);
            } else {
                ps.setTimestamp(3, Timestamp.valueOf(out));
            }
            ps.executeUpdate();
        }
    }
}
