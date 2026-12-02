package com.rent_a_car_system;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/** Creates the core tables when the selected Access database is empty. */
public final class DatabaseSchema {

    private DatabaseSchema() {
    }

    public static void ensureTables(Connection connection) throws SQLException {
        if (!tableExists(connection, "Employee")) {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate(
                        "CREATE TABLE Employee ("
                                + "EmployeeID LONG NOT NULL, "
                                + "[Name] TEXT(100) NOT NULL, "
                                + "Role TEXT(20), "
                                + "HourlyRate CURRENCY, "
                                + "Active YESNO, "
                                + "CurrentStatus TEXT(20), "
                                + "CONSTRAINT pk_employee PRIMARY KEY (EmployeeID))");
            }
        }

        if (!tableExists(connection, "TimeLog")) {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate(
                        "CREATE TABLE TimeLog ("
                                + "LogID COUNTER NOT NULL, "
                                + "EmployeeID LONG NOT NULL, "
                                + "ClockIn DATETIME NOT NULL, "
                                + "ClockOut DATETIME, "
                                + "CONSTRAINT pk_timelog PRIMARY KEY (LogID))");
                statement.executeUpdate(
                        "ALTER TABLE TimeLog ADD CONSTRAINT fk_timelog_employee "
                                + "FOREIGN KEY (EmployeeID) REFERENCES Employee (EmployeeID)");
            }
        }
    }

    private static boolean tableExists(Connection connection, String expectedName) throws SQLException {
        try (ResultSet tables = connection.getMetaData().getTables(null, null, null, new String[]{"TABLE"})) {
            while (tables.next()) {
                if (expectedName.equalsIgnoreCase(tables.getString("TABLE_NAME"))) {
                    return true;
                }
            }
        }
        return false;
    }
}
