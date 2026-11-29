package com.rent_a_car_system.ui;

import com.rent_a_car_system.BackendService;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

public class AdminDashboard extends JFrame {
    public AdminDashboard(String id, String name) {
        setTitle("Admin Dashboard - Management");
        setSize(800, 600);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JTabbedPane tabs = new JTabbedPane();

        // TAB 1: Employee Management
        JPanel mgmtPanel = new JPanel(new BorderLayout());
        String[] cols = {"ID", "Name", "Role", "Rate", "Status"};
        DefaultTableModel model = new DefaultTableModel(cols, 0);
        JTable table = new JTable(model);
        mgmtPanel.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel btnPanel = new JPanel();
        JButton addBtn = new JButton("Add Employee");
        JButton delBtn = new JButton("Delete Employee");
        JButton rateBtn = new JButton("Set Rate");
        btnPanel.add(addBtn); btnPanel.add(delBtn); btnPanel.add(rateBtn);
        mgmtPanel.add(btnPanel, BorderLayout.SOUTH);

        tabs.addTab("Employee Management", mgmtPanel);

        // TAB 2: Salary Report
        JPanel reportPanel = new JPanel(new BorderLayout());
        JTextArea reportArea = new JTextArea();
        reportArea.setEditable(false);
        reportPanel.add(new JScrollPane(reportArea), BorderLayout.CENTER);

        JButton generateBtn = new JButton("Generate Salary Report");
        generateBtn.addActionListener(e -> {
            List<String[]> data = BackendService.getAllSalaries();
            StringBuilder sb = new StringBuilder("Payroll Report:\n");
            for(String[] row : data) {
                sb.append(row[0]).append(" | Hours: ").append(row[1]).append(" | Pay: $").append(row[2]).append("\n");
            }
            reportArea.setText(sb.toString());
        });
        reportPanel.add(generateBtn, BorderLayout.SOUTH);
        tabs.addTab("Salary Report", reportPanel);

        add(tabs);

        // Initial Data Load
        refreshTable(model);
    }

    private void refreshTable(DefaultTableModel model) {
        model.setRowCount(0);
        // This would normally loop through a list from BackendService
        // For now, we hardcoded the mock data for the demo
        String[][] data = {
                {"101", "Alice", "employee", "16.0", "ClockedOut"},
                {"102", "Bob", "employee", "17.5", "ClockedOut"},
                {"103", "Charlie", "admin", "22.0", "ClockedOut"}
        };
        for(String[] row : data) model.addRow(row);
    }
}
