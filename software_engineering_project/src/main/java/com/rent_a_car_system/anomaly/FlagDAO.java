package com.rent_a_car_system.anomaly;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import com.rent_a_car_system.DatabaseConnection;

/**
 * All SQL for the AnomalyFlag table.
 * FlagDAO
 */
public class FlagDAO {

    /**
     * Loads the saved status of every flag.
     * @return map of "logId:type" to status (empty if nothing is saved)
     * @throws SQLException if the database cannot be reached or the query fails
     */
    public Map<String, Flag.FlagStatus> loadStatuses() throws SQLException {
        Map<String, Flag.FlagStatus> result = new HashMap<>();
        String query = "SELECT LogID, FlagType, FlagStatus FROM AnomalyFlag";

        try (Connection conn = new DatabaseConnection().getConnection();
             PreparedStatement ps = conn.prepareStatement(query);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                result.put(rs.getInt("LogID") + ":" + rs.getString("FlagType"),
                           Flag.FlagStatus.valueOf(rs.getString("FlagStatus")));
            }
        }
        return result;
    }

    /**
     * Saves a newly detected flag.
     * @param f     the flag to save
     * @param now   the time it was flagged
     * @return true if the row was inserted
     * @throws SQLException if the database cannot be reached or the insert fails
     */
    public boolean insert(Flag f, LocalDateTime now) throws SQLException {
        String query = "INSERT INTO AnomalyFlag (LogID, FlagType, FlagStatus, DateFlagged) "
                     + "VALUES (?, ?, ?, ?)";

        try (Connection conn = new DatabaseConnection().getConnection();
             PreparedStatement ps = conn.prepareStatement(query)) {

            ps.setInt(1, f.getLogId());
            ps.setString(2, String.valueOf(f.getType()));
            ps.setString(3, f.getStatus().name());
            ps.setTimestamp(4, Timestamp.valueOf(now));

            return ps.executeUpdate() == 1;
        }
    }

    /**
     * Changes every pending flag on a log to a new status.
     * @param logId       the log whose pending flags are updated
     * @param newStatus   CONFIRMED, DISMISSED, or CORRECTED
     * @param now         the time it was resolved
     * @return how many flags were updated (0 if the log had no pending flags)
     * @throws SQLException if the database cannot be reached or the update fails
     */
    public int updateStatus(int logId, Flag.FlagStatus newStatus, LocalDateTime now) throws SQLException {
        String query = "UPDATE AnomalyFlag SET FlagStatus = ?, DateResolved = ? "
                     + "WHERE LogID = ? AND FlagStatus = ?";

        try (Connection conn = new DatabaseConnection().getConnection();
             PreparedStatement ps = conn.prepareStatement(query)) {

            ps.setString(1, newStatus.name());
            ps.setTimestamp(2, Timestamp.valueOf(now));
            ps.setInt(3, logId);
            ps.setString(4, Flag.FlagStatus.NEEDS_REVIEW.name());

            return ps.executeUpdate();
        }
    }
}