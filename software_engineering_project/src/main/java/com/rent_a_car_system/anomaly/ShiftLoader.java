package com.rent_a_car_system.anomaly;

import com.rent_a_car_system.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the TimeLog table and turns each row into a Shift for the detector.
 * Kept separate from TimeLogDAO so Person 1's file does not need to change.
 *
 * Assumes TimeLog has the columns LogID, EmployeeID, ClockIn, ClockOut.
 * If your employee column has a different name, change EMPLOYEE_COLUMN.
 */
public class ShiftLoader {

    private static final String EMPLOYEE_COLUMN = "EmployeeID";

    /**
     * Loads every time log.
     * @return all shifts (ClockOut is null for logs still open)
     * @throws SQLException if the database cannot be reached or the query fails
     */
    public List<AnomalyDetector.Shift> loadAll() throws SQLException {
        List<AnomalyDetector.Shift> shifts = new ArrayList<>();
        String query = "SELECT LogID, " + EMPLOYEE_COLUMN + ", ClockIn, ClockOut FROM TimeLog "
                     + "WHERE ClockIn IS NOT NULL";

        try (Connection conn = new DatabaseConnection().getConnection();
             PreparedStatement ps = conn.prepareStatement(query);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                Timestamp in = rs.getTimestamp("ClockIn");
                Timestamp out = rs.getTimestamp("ClockOut");
                shifts.add(new AnomalyDetector.Shift(
                        rs.getInt("LogID"),
                        rs.getInt(EMPLOYEE_COLUMN),
                        in.toLocalDateTime(),
                        out == null ? null : out.toLocalDateTime()));
            }
        }
        return shifts;
    }
}
