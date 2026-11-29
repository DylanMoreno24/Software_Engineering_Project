package com.rent_a_car_system;

import java.util.*;

public class BackendService {
    // database layout: {ID: [Name, Role, Rate, Status]}
    private static Map<String, String[]> employeeDb = new HashMap<>();
    static {
        employeeDb.put("101", new String[]{"Alice", "employee", "16.0", "ClockedOut"});
        employeeDb.put("102", new String[]{"Bob", "employee", "17.5", "ClockedOut"});
        employeeDb.put("103", new String[]{"Charlie", "admin", "22.0", "ClockedOut"});
    }

    public static String[] validateLogin(String id) {
        return employeeDb.get(id);
    }

    public static String toggleClockStatus(String id) {
        String[] data = employeeDb.get(id);
        if (data != null) {
            String newStatus = data[3].equals("ClockedIn") ? "ClockedOut" : "ClockedIn";
            data[3] = newStatus;
            return newStatus;
        }
        return "Error";
    }

    public static double getHours(String id, String start, String end) {
        return 32.5; // Placeholder
    }

    public static double calculateSalary(String id, String start, String end) {
        return 520.00; // Placeholder
    }

    public static void addEmployee(String id, String name, String role, String rate) {
        employeeDb.put(id, new String[]{name, role, rate, "ClockedOut"});
    }

    public static void deleteEmployee(String id) {
        employeeDb.remove(id);
    }

    public static void setHourlyRate(String id, String rate) {
        if(employeeDb.containsKey(id)) {
            employeeDb.get(id)[2] = rate;
        }
    }

    public static List<String[]> getAllSalaries() {
        List<String[]> reports = new ArrayList<>();
        reports.add(new String[]{"Alice", "32.5", "520.0"});
        reports.add(new String[]{"Bob", "20.0", "350.0"});
        reports.add(new String[]{"Charlie", "40.0", "880.0"});
        return reports;
    }
}
