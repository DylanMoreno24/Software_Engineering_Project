package com.rent_a_car_system;

import java.math.BigDecimal;
import java.sql.*;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class BackendService {

    private static final String CLOCKED_IN = "ClockedIn";
    private static final String CLOCKED_OUT = "ClockedOut";

    private static Connection conn;
    private static boolean hookAdded = false;
    private static volatile String lastError = null;
    private static final TimeLogDAO timeLogDAO = new TimeLogDAO();
    private static final EmployeeDAO employeeDAO = new EmployeeDAO();

    /** Why the last login lookup failed (database problem), or null if there was none. */
    public static String getLastError() {
        return lastError;
    }

    private static String describe(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null) root = root.getCause();
        String msg = String.valueOf(e.getMessage());
        return root == e ? msg : msg + " (" + root.getMessage() + ")";
    }

    // ---------------------------------------------------------------- database

    private static synchronized Connection getConnection() throws SQLException {
        if (conn == null || conn.isClosed()) {
            try {
                Class.forName("net.ucanaccess.jdbc.UcanaccessDriver");
            } catch (ClassNotFoundException e) {
                throw new SQLException("UCanAccess driver not found. Add the io.github.spannm:ucanaccess dependency to pom.xml.", e);
            }
            conn = new DatabaseConnection().getConnection();
            if (!hookAdded) {
                hookAdded = true;
                Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                    try { if (conn != null) conn.close(); } catch (SQLException ignored) { }
                }));
            }
        }
        return conn;
    }

    private static Integer parseId(String id) {
        try {
            return Integer.valueOf(id.trim());
        } catch (Exception e) {
            return null;
        }
    }

    public static synchronized void initializeDatabase() throws SQLException {
        getConnection();
    }

    // ------------------------------------------------------------ login / clock

    /** Returns {name, role, hourlyRate, status} for an active employee, or null if the ID is not valid. */
    public static synchronized String[] validateLogin(String id) {
        lastError = null;
        Integer empId = parseId(id);
        if (empId == null) return null;
        try {
            return employeeDAO.findActive(getConnection(), empId);
        } catch (Exception | LinkageError e) {
            e.printStackTrace();
            lastError = describe(e);
            return null;
        }
    }

    /**
     * Flips ClockedIn / ClockedOut using the computer's current time.
     * Clock-in adds a new TimeLog row; clock-out fills in ClockOut on the open row.
     * Returns the new status, or "Error".
     */
    public static synchronized String toggleClockStatus(String id) {
        lastError = null;
        Integer empId = parseId(id);
        if (empId == null) return "Error";
        Connection c = null;
        boolean oldAutoCommit = true;
        try {
            c = getConnection();
            oldAutoCommit = c.getAutoCommit();
            c.setAutoCommit(false);

            boolean found = employeeDAO.findActive(c, empId) != null;
            if (!found) { c.rollback(); return "Error"; }

            Integer openLog = timeLogDAO.findOpenLog(c, empId);
            LocalDateTime now = LocalDateTime.now();
            String newStatus;
            if (openLog != null) {
                newStatus = CLOCKED_OUT;
                if (!timeLogDAO.closeLog(c, openLog, now)) {
                    throw new SQLException("The open time log could not be closed.");
                }
            } else {
                newStatus = CLOCKED_IN;
                timeLogDAO.insertClockIn(c, empId, now);
            }
            if (!employeeDAO.updateStatus(c, empId, newStatus)) {
                throw new SQLException("The employee clock status could not be updated.");
            }
            c.commit();
            return newStatus;
        } catch (SQLException e) {
            e.printStackTrace();
            lastError = describe(e);
            try { if (c != null) c.rollback(); } catch (SQLException ignored) { }
            return "Error";
        } finally {
            try { if (c != null) c.setAutoCommit(oldAutoCommit); } catch (SQLException ignored) { }
        }
    }

    /** Time of the employee's latest clock-in or clock-out, e.g. "9:02 AM" (empty if none). */
    public static synchronized String getLastClockTime(String id) {
        lastError = null;
        Integer empId = parseId(id);
        if (empId == null) return "";
        String sql = "SELECT ClockIn, ClockOut FROM TimeLog WHERE EmployeeID = ? ORDER BY ClockIn DESC";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setInt(1, empId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return "";
                Timestamp t = rs.getTimestamp("ClockOut");
                if (t == null) t = rs.getTimestamp("ClockIn");
                if (t == null) return "";
                return t.toLocalDateTime().format(DateTimeFormatter.ofPattern("h:mm a", Locale.US));
            }
        } catch (SQLException e) {
            e.printStackTrace();
            lastError = describe(e);
            return "";
        }
    }

    // ------------------------------------------------------------- calculations

    /** Hours worked from start to end (yyyy-MM-dd, both days included), to the tenths place. */
    public static synchronized double getHours(String id, String start, String end) {
        lastError = null;
        Integer empId = parseId(id);
        LocalDate from = parseDate(start);
        LocalDate to = parseDate(end);
        if (empId == null || !isValidRange(from, to)) return 0.0;
        try {
            return hoursInRange(timeLogDAO.loadShifts(getConnection(), empId), from, to);
        } catch (SQLException e) {
            e.printStackTrace();
            lastError = describe(e);
            return 0.0;
        }
    }

    /** Salary for the date range: hours (to the tenth) x the employee's hourly rate. */
    public static synchronized double calculateSalary(String id, String start, String end) {
        lastError = null;
        Integer empId = parseId(id);
        LocalDate from = parseDate(start);
        LocalDate to = parseDate(end);
        if (empId == null || !isValidRange(from, to)) return 0.0;
        try {
            Connection c = getConnection();
            double hours = hoursInRange(timeLogDAO.loadShifts(c, empId), from, to);
            return Math.round(hours * employeeDAO.getHourlyRate(c, empId) * 100.0) / 100.0;
        } catch (SQLException e) {
            e.printStackTrace();
            lastError = describe(e);
            return 0.0;
        }
    }

    /** {name, hours, pay} for every active employee over all recorded time. */
    public static List<String[]> getAllSalaries() {
        return getAllSalaries("2000-01-01", LocalDate.now().toString());
    }

    /** {name, hours, pay} for every active employee between start and end (yyyy-MM-dd). */
    public static synchronized List<String[]> getAllSalaries(String start, String end) {
        lastError = null;
        List<String[]> reports = new ArrayList<>();
        LocalDate from = parseDate(start);
        LocalDate to = parseDate(end);
        if (!isValidRange(from, to)) return reports;
        try {
            Connection c = getConnection();
            List<Object[]> staff = employeeDAO.listActivePayroll(c);
            for (Object[] e : staff) {
                double hours = hoursInRange(timeLogDAO.loadShifts(c, (Integer) e[0]), from, to);
                double pay = Math.round(hours * (Double) e[2] * 100.0) / 100.0;
                reports.add(new String[]{(String) e[1], String.valueOf(hours), String.valueOf(pay)});
            }
        } catch (SQLException e) {
            e.printStackTrace();
            lastError = describe(e);
        }
        return reports;
    }

    /**
     * Adds up the hours of finished shifts inside [start, end] (both days included).
     * A shift that crosses midnight, or the edge of the range, counts only the part
     * inside the range. A shift with no clock-out is skipped (needs admin review).
     * Result is rounded to the tenths place.
     */
    static double hoursInRange(List<LocalDateTime[]> shifts, LocalDate start, LocalDate end) {
        LocalDateTime from = start.atStartOfDay();
        LocalDateTime to = end.plusDays(1).atStartOfDay();
        double total = 0;
        for (LocalDateTime[] s : shifts) {
            if (s[1] == null) continue;
            LocalDateTime a = s[0].isBefore(from) ? from : s[0];
            LocalDateTime b = s[1].isAfter(to) ? to : s[1];
            if (b.isAfter(a)) total += Duration.between(a, b).toSeconds() / 3600.0;
        }
        return Math.round(total * 10.0) / 10.0;
    }

    private static LocalDate parseDate(String s) {
        try {
            return LocalDate.parse(s.trim());
        } catch (Exception e) {
            System.err.println("Invalid date (use yyyy-MM-dd): " + s);
            return null;
        }
    }

    private static boolean isValidRange(LocalDate from, LocalDate to) {
        return from != null && to != null && !to.isBefore(from);
    }

    // -------------------------------------------------------- employee management

    /** Rows of {id, name, role, rate, status} for every active employee (for the admin table). */
    public static synchronized List<String[]> getAllEmployees() {
        lastError = null;
        try {
            return employeeDAO.listActive(getConnection());
        } catch (SQLException e) {
            e.printStackTrace();
            lastError = describe(e);
        }
        return new ArrayList<>();
    }

    /** Adds an employee (or re-activates a deleted one with the same ID). Returns true on success. */
    public static synchronized boolean addEmployee(String id, String name, String role, String rate) {
        Integer empId = parseId(id);
        if (empId == null || name == null || name.trim().isEmpty()) return false;
        BigDecimal pay;
        try {
            pay = new BigDecimal(rate.trim());
        } catch (Exception e) {
            return false;
        }
        if (pay.signum() < 0) return false;
        String cleanRole = "admin".equalsIgnoreCase(role == null ? "" : role.trim()) ? "admin" : "employee";
        try {
            return employeeDAO.add(getConnection(), empId, name.trim(), cleanRole, pay);
        } catch (SQLException e) {
            e.printStackTrace();
            lastError = describe(e);
            return false;
        }
    }

    /** Soft delete: the employee is marked inactive so past time logs stay in the database. */
    public static synchronized boolean deleteEmployee(String id) {
        Integer empId = parseId(id);
        if (empId == null) return false;
        try {
            return employeeDAO.deactivate(getConnection(), empId);
        } catch (SQLException e) {
            e.printStackTrace();
            lastError = describe(e);
            return false;
        }
    }

    public static synchronized boolean setHourlyRate(String id, String rate) {
        Integer empId = parseId(id);
        if (empId == null) return false;
        BigDecimal pay;
        try {
            pay = new BigDecimal(rate.trim());
        } catch (Exception e) {
            return false;
        }
        if (pay.signum() < 0) return false;
        try {
            return employeeDAO.setHourlyRate(getConnection(), empId, pay);
        } catch (SQLException e) {
            e.printStackTrace();
            lastError = describe(e);
            return false;
        }
    }
}
