package com.rent_a_car_system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseSchemaTest {

    @TempDir
    Path tempDirectory;

    @Test
    void createsCoreTablesAndCanBeCalledMoreThanOnce() throws SQLException {
        Path databaseFile = tempDirectory.resolve("schema.accdb");
        String databasePath = databaseFile.toAbsolutePath().toString().replace('\\', '/');
        try (Connection connection = DriverManager.getConnection(
                "jdbc:ucanaccess://" + databasePath + ";newDatabaseVersion=V2010")) {
            DatabaseSchema.ensureTables(connection);
            DatabaseSchema.ensureTables(connection);

            assertTrue(tableExists(connection, "Employee"));
            assertTrue(tableExists(connection, "TimeLog"));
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
