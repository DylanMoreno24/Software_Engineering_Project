package com.rent_a_car_system;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;

/**
 * All SQL for the TimeLog table (minimal version; Person 1 owns the full one).
 * TimeLogDAO
 */
public class TimeLogDAO {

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
