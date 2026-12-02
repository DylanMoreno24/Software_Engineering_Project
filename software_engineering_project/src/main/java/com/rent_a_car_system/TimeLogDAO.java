package com.rent_a_car_system;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * SQL access for clocking, shift reads, and time-log corrections.
 */
public class TimeLogDAO {

    /** Finds the single unfinished shift for an employee. */
    Integer findOpenLog(Connection conn, int employeeId) throws SQLException {
        String query = "SELECT LogID FROM TimeLog WHERE EmployeeID = ? AND ClockOut IS NULL "
                + "ORDER BY ClockIn DESC";
        try (PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setInt(1, employeeId);
            try (java.sql.ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                int logId = rs.getInt("LogID");
                if (rs.next()) {
                    throw new SQLException("More than one open time log exists for employee " + employeeId + ".");
                }
                return logId;
            }
        }
    }

    /** Inserts a clock-in using the caller's transaction. */
    void insertClockIn(Connection conn, int employeeId, LocalDateTime clockIn) throws SQLException {
        String query = "INSERT INTO TimeLog (EmployeeID, ClockIn) VALUES (?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setInt(1, employeeId);
            ps.setTimestamp(2, Timestamp.valueOf(clockIn));
            ps.executeUpdate();
        }
    }

    /** Closes an unfinished time log using the caller's transaction. */
    boolean closeLog(Connection conn, int logId, LocalDateTime clockOut) throws SQLException {
        String query = "UPDATE TimeLog SET ClockOut = ? WHERE LogID = ? AND ClockOut IS NULL";
        try (PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setTimestamp(1, Timestamp.valueOf(clockOut));
            ps.setInt(2, logId);
            return ps.executeUpdate() == 1;
        }
    }

    /** Loads all shifts for one employee; a null second value marks an open shift. */
    List<LocalDateTime[]> loadShifts(Connection conn, int employeeId) throws SQLException {
        List<LocalDateTime[]> shifts = new ArrayList<>();
        String query = "SELECT ClockIn, ClockOut FROM TimeLog WHERE EmployeeID = ? AND ClockIn IS NOT NULL";
        try (PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setInt(1, employeeId);
            try (java.sql.ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp in = rs.getTimestamp("ClockIn");
                    Timestamp out = rs.getTimestamp("ClockOut");
                    shifts.add(new LocalDateTime[]{
                            in.toLocalDateTime(),
                            out == null ? null : out.toLocalDateTime()
                    });
                }
            }
        }
        return shifts;
    }

    /**
     * Replaces the clock-in and clock-out times of one log entry.
     *
     * @param logId         the log to correct
     * @param newClockIn    corrected clock-in time
     * @param newClockOut   corrected clock-out time
     * @return true if one row was updated
     * @throws SQLException if the database cannot be reached or the update fails
     */
    public boolean updateTimes(int logId, LocalDateTime newClockIn, LocalDateTime newClockOut) throws SQLException {
        String query = "UPDATE TimeLog SET ClockIn = ?, ClockOut = ? WHERE LogID = ?";

        try (Connection conn = new DatabaseConnection().getConnection();
             PreparedStatement ps = conn.prepareStatement(query)) {

            ps.setTimestamp(1, Timestamp.valueOf(newClockIn));
            ps.setTimestamp(2, Timestamp.valueOf(newClockOut));
            ps.setInt(3, logId);

            return ps.executeUpdate() == 1;
        }
    }
}
