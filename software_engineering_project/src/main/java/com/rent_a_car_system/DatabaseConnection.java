package com.rent_a_car_system;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * The single place where the program connects to the Access database.
 * DatabaseConnection
 */
public class DatabaseConnection {
    private static final String DATABASE_FILE = "RentACarDB.accdb";

    // Folders to look in, relative to the working directory, in order.
    // "" means the working directory itself. If VS Code is opened on a parent
    // folder, add the name of the Maven project folder here.
    private static final String[] SEARCH_FOLDERS = { "", "data", "software_engineering_project" };

    /**
     * Creates a connection to the MS Access database.
     * @return Connection object used for querying data
     * @throws SQLException if the database file cannot be found or opened
     */
    public Connection getConnection() throws SQLException {
        Path workingDirectory = Paths.get(System.getProperty("user.dir"));
        Path databasePath = findDatabase(workingDirectory);

        String databaseUrl = "jdbc:ucanaccess://" + databasePath.toAbsolutePath()
                .toString().replace('\\', '/');
        Connection connection = DriverManager.getConnection(databaseUrl);
        try {
            DatabaseSchema.ensureTables(connection);
            return connection;
        } catch (SQLException e) {
            connection.close();
            throw e;
        }
    }

    /**
     * Looks for the database file in each search folder.
     * @param workingDirectory  the folder the program was started from
     * @return the path of the first copy found
     * @throws SQLException if the file is in none of the folders
     */
    private Path findDatabase(Path workingDirectory) throws SQLException {
        StringBuilder tried = new StringBuilder();
        String configuredPath = System.getProperty("rentacar.db");
        if (configuredPath == null || configuredPath.trim().isEmpty()) {
            configuredPath = System.getenv("RENTACAR_DB");
        }
        if (configuredPath != null && !configuredPath.trim().isEmpty()) {
            Path configured = Paths.get(configuredPath.trim()).toAbsolutePath();
            if (Files.isRegularFile(configured)) {
                return configured;
            }
            tried.append("\n  ").append(configured);
        }
        for (String folder : SEARCH_FOLDERS) {
            Path candidate = workingDirectory.resolve(folder).resolve(DATABASE_FILE);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
            tried.append("\n  ").append(candidate);
        }
        throw new SQLException("Database file " + DATABASE_FILE + " not found. Looked in:" + tried);
    }
}