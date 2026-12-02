package com.rent_a_car_system;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.*;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Backend logic for the Rent-a-Car Time & Payroll system.
 *
 * The screens only call the public methods below (the agreed "contract").
 * Data lives in RentACarDB.accdb:
 *   Employee (EmployeeID, Name, Role, HourlyRate, Active, CurrentStatus)
 *   TimeLog  (LogID, EmployeeID, ClockIn, ClockOut)
 *
 * Needs the UCanAccess library (see pom.xml) to talk to the Access file.
 * The database file is found in this order: -Drentacar.db=PATH, the
 * RENTACAR_DB environment variable, ./RentACarDB.accdb, then
 * ./software_engineering_project/RentACarDB.accdb.
 */
public class BackendService {

    private static final String CLOCKED_IN = "ClockedIn";
    private static final String CLOCKED_OUT = "ClockedOut";

    private static Connection conn;
    private static boolean hookAdded = false;
    private static String lastError = null;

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
            conn = DriverManager.getConnection("jdbc:ucanaccess://" + findDatabaseFile());
            if (!hookAdded) {
                hookAdded = true;
                Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                    try { if (conn != null) conn.close(); } catch (SQLException ignored) { }
                }));
            }
        }
        return conn;
    }

    private static String findDatabaseFile() throws SQLException {
        List<String> candidates = new ArrayList<>();
        String prop = System.getProperty("rentacar.db");
        String env = System.getenv("RENTACAR_DB");
        if (prop != null) candidates.add(prop);
        if (env != null) candidates.add(env);
        candidates.add("RentACarDB.accdb");
        candidates.add("software_engineering_project/RentACarDB.accdb");
        for (String c : candidates) {
            Path p = Paths.get(c).toAbsolutePath();
            if (Files.exists(p)) return p.toString();
        }
        throw new SQLException("RentACarDB.accdb not found. Run from the project folder or set -Drentacar.db=PATH.");
    }

    private static Integer parseId(String id) {
        try {
            return Integer.valueOf(id.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean isClockedIn(String status) {
        return status != null && (status.equalsIgnoreCase(CLOCKED_IN) || status.equalsIgnoreCase("In"));
    }

    // ------------------------------------------------------------ login / clock

    /** Returns {name, role, hourlyRate, status} for an active employee, or null if the ID is not valid. */
    public static synchronized String[] validateLogin(String id) {
        lastError = null;
        Integer empId = parseId(id);
        if (empId == null) return null;
        String sql = "SELECT [Name], Role, HourlyRate, CurrentStatus FROM Employee "
                + "WHERE EmployeeID = ? AND (Active IS NULL OR Active = ?)";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setInt(1, empId);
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
        Integer empId = parseId(id);
        if (empId == null) return "Error";
        Connection c = null;
        boolean oldAutoCommit = true;
        try {
            c = getConnection();
            oldAutoCommit = c.getAutoCommit();
            c.setAutoCommit(false);

            String status = null;
            boolean found = false;
            try (PreparedStatement ps = c.prepareStatement("SELECT CurrentStatus FROM Employee WHERE EmployeeID = ?")) {
                ps.setInt(1, empId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) { found = true; status = rs.getString(1); }
                }
            }
            if (!found) { c.rollback(); return "Error"; }

            Timestamp now = Timestamp.valueOf(LocalDateTime.now());
            String newStatus;
            if (isClockedIn(status)) {
                newStatus = CLOCKED_OUT;
                Integer openLog = null;
                String find = "SELECT LogID FROM TimeLog WHERE EmployeeID = ? AND ClockOut IS NULL ORDER BY ClockIn DESC";
                try (PreparedStatement ps = c.prepareStatement(find)) {
                    ps.setInt(1, empId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) openLog = rs.getInt(1);
                    }
                }
                if (openLog != null) {
                    try (PreparedStatement ps = c.prepareStatement("UPDATE TimeLog SET ClockOut = ? WHERE LogID = ?")) {
                        ps.setTimestamp(1, now);
                        ps.setInt(2, openLog);
                        ps.executeUpdate();
                    }
                }
            } else {
                newStatus = CLOCKED_IN;
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO TimeLog (EmployeeID, ClockIn) VALUES (?, ?)")) {
                    ps.setInt(1, empId);
                    ps.setTimestamp(2, now);
                    ps.executeUpdate();
                }
            }
            try (PreparedStatement ps = c.prepareStatement("UPDATE Employee SET CurrentStatus = ? WHERE EmployeeID = ?")) {
                ps.setString(1, newStatus);
                ps.setInt(2, empId);
                ps.executeUpdate();
            }
            c.commit();
            return newStatus;
        } catch (SQLException e) {
            e.printStackTrace();
            try { if (c != null) c.rollback(); } catch (SQLException ignored) { }
            return "Error";
        } finally {
            try { if (c != null) c.setAutoCommit(oldAutoCommit); } catch (SQLException ignored) { }
        }
    }

    /** Time of the employee's latest clock-in or clock-out, e.g. "9:02 AM" (empty if none). */
    public static synchronized String getLastClockTime(String id) {
        Integer empId = parseId(id);
        if (empId == null) return "";
        String sql = "SELECT ClockIn, ClockOut FROM TimeLog WHERE EmployeeID = ? ORDER BY ClockIn DESC";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setInt(1, empId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return "";
                Timestamp t = rs.getTimestamp("ClockOut");
                if (t == null) t = rs.getTimestamp("ClockIn");
                return t.toLocalDateTime().format(DateTimeFormatter.ofPattern("h:mm a", Locale.US));
            }
        } catch (SQLException e) {
            e.printStackTrace();
            return "";
        }
    }

    // ------------------------------------------------------------- calculations

    /** Hours worked from start to end (yyyy-MM-dd, both days included), to the tenths place. */
    public static synchronized double getHours(String id, String start, String end) {
        Integer empId = parseId(id);
        LocalDate from = parseDate(start);
        LocalDate to = parseDate(end);
        if (empId == null || from == null || to == null) return 0.0;
        try {
            return hoursInRange(loadShifts(getConnection(), empId), from, to);
        } catch (SQLException e) {
            e.printStackTrace();
            return 0.0;
        }
    }

    /** Salary for the date range: hours (to the tenth) x the employee's hourly rate. */
    public static synchronized double calculateSalary(String id, String start, String end) {
        Integer empId = parseId(id);
        LocalDate from = parseDate(start);
        LocalDate to = parseDate(end);
        if (empId == null || from == null || to == null) return 0.0;
        try {
            Connection c = getConnection();
            double hours = hoursInRange(loadShifts(c, empId), from, to);
            return Math.round(hours * getRate(c, empId) * 100.0) / 100.0;
        } catch (SQLException e) {
            e.printStackTrace();
            return 0.0;
        }
    }

    /** {name, hours, pay} for every active employee over all recorded time. */
    public static List<String[]> getAllSalaries() {
        return getAllSalaries("2000-01-01", LocalDate.now().toString());
    }

    /** {name, hours, pay} for every active employee between start and end (yyyy-MM-dd). */
    public static synchronized List<String[]> getAllSalaries(String start, String end) {
        List<String[]> reports = new ArrayList<>();
        LocalDate from = parseDate(start);
        LocalDate to = parseDate(end);
        if (from == null || to == null) return reports;
        try {
            Connection c = getConnection();
            List<Object[]> staff = new ArrayList<>();
            String sql = "SELECT EmployeeID, [Name], HourlyRate FROM Employee "
                    + "WHERE (Active IS NULL OR Active = ?) ORDER BY EmployeeID";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setBoolean(1, true);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        BigDecimal rate = rs.getBigDecimal("HourlyRate");
                        staff.add(new Object[]{rs.getInt("EmployeeID"), rs.getString("Name"),
                                rate == null ? 0.0 : rate.doubleValue()});
                    }
                }
            }
            for (Object[] e : staff) {
                double hours = hoursInRange(loadShifts(c, (Integer) e[0]), from, to);
                double pay = Math.round(hours * (Double) e[2] * 100.0) / 100.0;
                reports.add(new String[]{(String) e[1], String.valueOf(hours), String.valueOf(pay)});
            }
        } catch (SQLException e) {
            e.printStackTrace();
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

    private static List<LocalDateTime[]> loadShifts(Connection c, int empId) throws SQLException {
        List<LocalDateTime[]> shifts = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT ClockIn, ClockOut FROM TimeLog WHERE EmployeeID = ?")) {
            ps.setInt(1, empId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp in = rs.getTimestamp("ClockIn");
                    Timestamp out = rs.getTimestamp("ClockOut");
                    if (in == null) continue;
                    shifts.add(new LocalDateTime[]{in.toLocalDateTime(), out == null ? null : out.toLocalDateTime()});
                }
            }
        }
        return shifts;
    }

    private static double getRate(Connection c, int empId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT HourlyRate FROM Employee WHERE EmployeeID = ?")) {
            ps.setInt(1, empId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    BigDecimal r = rs.getBigDecimal(1);
                    return r == null ? 0.0 : r.doubleValue();
                }
            }
        }
        return 0.0;
    }

    private static LocalDate parseDate(String s) {
        try {
            return LocalDate.parse(s.trim());
        } catch (Exception e) {
            System.err.println("Invalid date (use yyyy-MM-dd): " + s);
            return null;
        }
    }

    // -------------------------------------------------------- employee management

    /** Rows of {id, name, role, rate, status} for every active employee (for the admin table). */
    public static synchronized List<String[]> getAllEmployees() {
        List<String[]> rows = new ArrayList<>();
        String sql = "SELECT EmployeeID, [Name], Role, HourlyRate, CurrentStatus FROM Employee "
                + "WHERE (Active IS NULL OR Active = ?) ORDER BY EmployeeID";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setBoolean(1, true);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BigDecimal rate = rs.getBigDecimal("HourlyRate");
                    String role = rs.getString("Role");
                    rows.add(new String[]{
                            String.valueOf(rs.getInt("EmployeeID")),
                            rs.getString("Name"),
                            role == null ? "employee" : role.trim().toLowerCase(),
                            String.valueOf(rate == null ? 0.0 : rate.doubleValue()),
                            isClockedIn(rs.getString("CurrentStatus")) ? CLOCKED_IN : CLOCKED_OUT});
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return rows;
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
        String cleanRole = "admin".equalsIgnoreCase(role == null ? "" : role.trim()) ? "admin" : "employee";
        try {
            Connection c = getConnection();
            String reactivate = "UPDATE Employee SET [Name] = ?, Role = ?, HourlyRate = ?, Active = ?, CurrentStatus = ? "
                    + "WHERE EmployeeID = ? AND Active = ?";
            try (PreparedStatement ps = c.prepareStatement(reactivate)) {
                ps.setString(1, name.trim());
                ps.setString(2, cleanRole);
                ps.setBigDecimal(3, pay);
                ps.setBoolean(4, true);
                ps.setString(5, CLOCKED_OUT);
                ps.setInt(6, empId);
                ps.setBoolean(7, false);
                if (ps.executeUpdate() > 0) return true;
            }
            String insert = "INSERT INTO Employee (EmployeeID, [Name], Role, HourlyRate, Active, CurrentStatus) "
                    + "VALUES (?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ps = c.prepareStatement(insert)) {
                ps.setInt(1, empId);
                ps.setString(2, name.trim());
                ps.setString(3, cleanRole);
                ps.setBigDecimal(4, pay);
                ps.setBoolean(5, true);
                ps.setString(6, CLOCKED_OUT);
                ps.executeUpdate();
                return true;
            }
        } catch (SQLException e) {
            e.printStackTrace(); // e.g. the ID already exists
            return false;
        }
    }

    /** Soft delete: the employee is marked inactive so past time logs stay in the database. */
    public static synchronized boolean deleteEmployee(String id) {
        Integer empId = parseId(id);
        if (empId == null) return false;
        try (PreparedStatement ps = getConnection().prepareStatement("UPDATE Employee SET Active = ? WHERE EmployeeID = ?")) {
            ps.setBoolean(1, false);
            ps.setInt(2, empId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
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
        String sql = "UPDATE Employee SET HourlyRate = ? WHERE EmployeeID = ? AND (Active IS NULL OR Active = ?)";
        try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
            ps.setBigDecimal(1, pay);
            ps.setInt(2, empId);
            ps.setBoolean(3, true);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }
}
