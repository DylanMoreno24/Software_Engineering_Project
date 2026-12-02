package com.rent_a_car_system;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** SQL access for employee records. Callers own the connection and transaction. */
final class EmployeeDAO {

    private static final String CLOCKED_IN = "ClockedIn";
    private static final String CLOCKED_OUT = "ClockedOut";

    String[] findActive(Connection connection, int employeeId) throws SQLException {
        String query = "SELECT [Name], Role, HourlyRate, CurrentStatus FROM Employee "
                + "WHERE EmployeeID = ? AND (Active IS NULL OR Active = ?)";
        try (PreparedStatement ps = connection.prepareStatement(query)) {
            ps.setInt(1, employeeId);
            ps.setBoolean(2, true);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                BigDecimal rate = rs.getBigDecimal("HourlyRate");
                String role = rs.getString("Role");
                return new String[]{
                        rs.getString("Name"),
                        role == null ? "employee" : role.trim().toLowerCase(),
                        String.valueOf(rate == null ? 0.0 : rate.doubleValue()),
                        isClockedIn(rs.getString("CurrentStatus")) ? CLOCKED_IN : CLOCKED_OUT
                };
            }
        }
    }

    List<String[]> listActive(Connection connection) throws SQLException {
        List<String[]> employees = new ArrayList<>();
        String query = "SELECT EmployeeID, [Name], Role, HourlyRate, CurrentStatus FROM Employee "
                + "WHERE (Active IS NULL OR Active = ?) ORDER BY EmployeeID";
        try (PreparedStatement ps = connection.prepareStatement(query)) {
            ps.setBoolean(1, true);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BigDecimal rate = rs.getBigDecimal("HourlyRate");
                    String role = rs.getString("Role");
                    employees.add(new String[]{
                            String.valueOf(rs.getInt("EmployeeID")),
                            rs.getString("Name"),
                            role == null ? "employee" : role.trim().toLowerCase(),
                            String.valueOf(rate == null ? 0.0 : rate.doubleValue()),
                            isClockedIn(rs.getString("CurrentStatus")) ? CLOCKED_IN : CLOCKED_OUT
                    });
                }
            }
        }
        return employees;
    }

    List<Object[]> listActivePayroll(Connection connection) throws SQLException {
        List<Object[]> employees = new ArrayList<>();
        String query = "SELECT EmployeeID, [Name], HourlyRate FROM Employee "
                + "WHERE (Active IS NULL OR Active = ?) ORDER BY EmployeeID";
        try (PreparedStatement ps = connection.prepareStatement(query)) {
            ps.setBoolean(1, true);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BigDecimal rate = rs.getBigDecimal("HourlyRate");
                    employees.add(new Object[]{
                            rs.getInt("EmployeeID"),
                            rs.getString("Name"),
                            rate == null ? 0.0 : rate.doubleValue()
                    });
                }
            }
        }
        return employees;
    }

    double getHourlyRate(Connection connection, int employeeId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT HourlyRate FROM Employee WHERE EmployeeID = ?")) {
            ps.setInt(1, employeeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return 0.0;
                BigDecimal rate = rs.getBigDecimal(1);
                return rate == null ? 0.0 : rate.doubleValue();
            }
        }
    }

    boolean updateStatus(Connection connection, int employeeId, String status) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE Employee SET CurrentStatus = ? WHERE EmployeeID = ?")) {
            ps.setString(1, status);
            ps.setInt(2, employeeId);
            return ps.executeUpdate() == 1;
        }
    }

    boolean add(Connection connection, int employeeId, String name, String role, BigDecimal rate)
            throws SQLException {
        String reactivate = "UPDATE Employee SET [Name] = ?, Role = ?, HourlyRate = ?, Active = ?, CurrentStatus = ? "
                + "WHERE EmployeeID = ? AND Active = ?";
        try (PreparedStatement ps = connection.prepareStatement(reactivate)) {
            ps.setString(1, name);
            ps.setString(2, role);
            ps.setBigDecimal(3, rate);
            ps.setBoolean(4, true);
            ps.setString(5, CLOCKED_OUT);
            ps.setInt(6, employeeId);
            ps.setBoolean(7, false);
            if (ps.executeUpdate() > 0) return true;
        }
        String insert = "INSERT INTO Employee (EmployeeID, [Name], Role, HourlyRate, Active, CurrentStatus) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(insert)) {
            ps.setInt(1, employeeId);
            ps.setString(2, name);
            ps.setString(3, role);
            ps.setBigDecimal(4, rate);
            ps.setBoolean(5, true);
            ps.setString(6, CLOCKED_OUT);
            ps.executeUpdate();
            return true;
        }
    }

    boolean deactivate(Connection connection, int employeeId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE Employee SET Active = ? WHERE EmployeeID = ?")) {
            ps.setBoolean(1, false);
            ps.setInt(2, employeeId);
            return ps.executeUpdate() > 0;
        }
    }

    boolean setHourlyRate(Connection connection, int employeeId, BigDecimal rate) throws SQLException {
        String query = "UPDATE Employee SET HourlyRate = ? WHERE EmployeeID = ? "
                + "AND (Active IS NULL OR Active = ?)";
        try (PreparedStatement ps = connection.prepareStatement(query)) {
            ps.setBigDecimal(1, rate);
            ps.setInt(2, employeeId);
            ps.setBoolean(3, true);
            return ps.executeUpdate() > 0;
        }
    }

    private static boolean isClockedIn(String status) {
        return status != null && (status.equalsIgnoreCase(CLOCKED_IN) || status.equalsIgnoreCase("In"));
    }
}
