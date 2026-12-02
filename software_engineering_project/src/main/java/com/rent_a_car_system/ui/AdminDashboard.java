package com.rent_a_car_system.ui;

import com.rent_a_car_system.BackendService;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

public class AdminDashboard extends JFrame {
    private final String currentId;
    private final DefaultTableModel model;
    private final JTable table;

    public AdminDashboard(String id, String name) {
        this.currentId = id;
        setTitle("Admin Dashboard - Management");
        setSize(800, 600);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JTabbedPane tabs = new JTabbedPane();

        // TAB 1: Employee Management
        JPanel mgmtPanel = new JPanel(new BorderLayout());
        String[] cols = {"ID", "Name", "Role", "Rate", "Status"};
        model = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        mgmtPanel.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel btnPanel = new JPanel();
        JButton addBtn = new JButton("Add Employee");
        JButton delBtn = new JButton("Delete Employee");
        JButton rateBtn = new JButton("Set Rate");
        btnPanel.add(addBtn); btnPanel.add(delBtn); btnPanel.add(rateBtn);
        mgmtPanel.add(btnPanel, BorderLayout.SOUTH);

        addBtn.addActionListener(e -> addEmployee());
        delBtn.addActionListener(e -> deleteSelectedEmployee());
        rateBtn.addActionListener(e -> setRateForSelectedEmployee());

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
        refreshTable();
    }

    /** Reloads the employee table from the backend. */
    private void refreshTable() {
        model.setRowCount(0);
        for (String[] row : BackendService.getAllEmployees()) {
            model.addRow(row);
        }
    }

    private void addEmployee() {
        JTextField idField = new JTextField();
        JTextField nameField = new JTextField();
        JComboBox<String> roleBox = new JComboBox<>(new String[]{"employee", "admin"});
        JTextField rateField = new JTextField();

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        form.add(new JLabel("Employee ID:"));
        form.add(idField);
        form.add(new JLabel("Name:"));
        form.add(nameField);
        form.add(new JLabel("Role:"));
        form.add(roleBox);
        form.add(new JLabel("Hourly Rate:"));
        form.add(rateField);

        int choice = JOptionPane.showConfirmDialog(this, form, "Add Employee",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;

        String newId = idField.getText().trim();
        String newName = nameField.getText().trim();
        String rate = rateField.getText().trim();
        if (!newId.matches("\\d+")) {
            JOptionPane.showMessageDialog(this, "Employee ID must be a number.");
            return;
        }
        if (newName.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Name is required.");
            return;
        }
        if (!isValidRate(rate)) {
            JOptionPane.showMessageDialog(this, "Hourly rate must be a number such as 16.50.");
            return;
        }

        if (BackendService.addEmployee(newId, newName, (String) roleBox.getSelectedItem(), rate)) {
            JOptionPane.showMessageDialog(this, "Employee " + newName + " added.");
            refreshTable();
        } else {
            JOptionPane.showMessageDialog(this, "Could not add the employee. That ID may already be in use.");
        }
    }

    private void deleteSelectedEmployee() {
        int row = table.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Select an employee in the table first.");
            return;
        }
        String empId = (String) model.getValueAt(row, 0);
        String empName = (String) model.getValueAt(row, 1);
        if (empId.equals(currentId)) {
            JOptionPane.showMessageDialog(this, "You cannot delete the account you are logged in with.");
            return;
        }
        int choice = JOptionPane.showConfirmDialog(this,
                "Delete " + empName + " (ID " + empId + ")? Their past time logs are kept.",
                "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (choice != JOptionPane.YES_OPTION) return;

        if (BackendService.deleteEmployee(empId)) {
            JOptionPane.showMessageDialog(this, empName + " was deleted.");
            refreshTable();
        } else {
            JOptionPane.showMessageDialog(this, "Could not delete the employee.");
        }
    }

    private void setRateForSelectedEmployee() {
        int row = table.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Select an employee in the table first.");
            return;
        }
        String empId = (String) model.getValueAt(row, 0);
        String empName = (String) model.getValueAt(row, 1);
        String currentRate = (String) model.getValueAt(row, 3);

        String input = JOptionPane.showInputDialog(this,
                "New hourly rate for " + empName + ":", currentRate);
        if (input == null) return; // cancelled
        input = input.trim();
        if (!isValidRate(input)) {
            JOptionPane.showMessageDialog(this, "Hourly rate must be a number such as 16.50.");
            return;
        }

        if (BackendService.setHourlyRate(empId, input)) {
            JOptionPane.showMessageDialog(this, "Rate for " + empName + " updated to $" + input + ".");
            refreshTable();
        } else {
            JOptionPane.showMessageDialog(this, "Could not update the rate.");
        }
    }

    private static boolean isValidRate(String text) {
        try {
            return Double.parseDouble(text) >= 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}