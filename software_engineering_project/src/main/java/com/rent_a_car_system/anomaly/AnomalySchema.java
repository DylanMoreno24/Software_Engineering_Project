package com.rent_a_car_system.anomaly;

import com.rent_a_car_system.DatabaseConnection;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Makes sure the AnomalyFlag table exists. Safe to call every time the
 * program starts: it does nothing if the table is already there.
 *
 * Matches the project's SQL script. TimeLog must already exist because
 * AnomalyFlag has a foreign key to it.
 */
public class AnomalySchema {

    /**
     * @throws SQLException if the database cannot be reached or the table cannot be created
     */
    public static void ensureTable() throws SQLException {
        try (Connection conn = new DatabaseConnection().getConnection()) {
            try (ResultSet rs = conn.getMetaData().getTables(null, null, "AnomalyFlag", new String[]{"TABLE"})) {
                if (rs.next()) return;
            }
            try (Statement st = conn.createStatement()) {
                st.executeUpdate(
                    "CREATE TABLE AnomalyFlag ("
                  + "FlagID COUNTER NOT NULL PRIMARY KEY, "
                  + "LogID LONG NOT NULL, "
                  + "FlagType TEXT(50) NOT NULL, "
                  + "FlagStatus TEXT(20) NOT NULL, "
                  + "DateFlagged DATETIME, "
                  + "DateResolved DATETIME)");
                st.executeUpdate("CREATE UNIQUE INDEX idx_flag_log_type ON AnomalyFlag (LogID, FlagType)");
                st.executeUpdate("ALTER TABLE AnomalyFlag ADD CONSTRAINT fk_flag_timelog "
                               + "FOREIGN KEY (LogID) REFERENCES TimeLog (LogID)");
            }
        }
    }
}
