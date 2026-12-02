package com.rent_a_car_system.ui;

<<<<<<< HEAD
import com.rent_a_car_system.BackendService;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
=======
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.sql.SQLException;
>>>>>>> 5e2f90e (added AI to the admin dashboard)
import java.util.List;
import java.util.Locale;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;

import com.rent_a_car_system.BackendService;
import com.rent_a_car_system.TimeLogDAO;
import com.rent_a_car_system.anomaly.AnomalyDetector;
import com.rent_a_car_system.anomaly.AnomalyReviewPanel;
import com.rent_a_car_system.anomaly.AnomalySchema;
import com.rent_a_car_system.anomaly.FlagDAO;
import com.rent_a_car_system.anomaly.FlagService;
import com.rent_a_car_system.anomaly.ShiftLoader;

public class AdminDashboard extends JFrame {
    private final String currentId;
    private final DefaultTableModel model;
    private final JTable table;

    /** The AI review screen. Created the first time the Time Log Review tab is opened. */
    private AnomalyReviewPanel anomalyPanel;

    public AdminDashboard(String id, String name) {
        this.currentId = id;
        setTitle("Admin Dashboard - Management");
        setSize(1000, 600);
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

        LocalDate today = LocalDate.now();
        JTextField reportStart = new JTextField(today.withDayOfMonth(1).toString(), 10);
        JTextField reportEnd = new JTextField(today.toString(), 10);
        JButton generateBtn = new JButton("Generate Salary Report");
        JPanel reportControls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        reportControls.add(new JLabel("Start date (yyyy-MM-dd):"));
        reportControls.add(reportStart);
        reportControls.add(new JLabel("End date:"));
        reportControls.add(reportEnd);
        reportControls.add(generateBtn);
        reportPanel.add(reportControls, BorderLayout.NORTH);
        generateBtn.addActionListener(e -> {
            LocalDate from;
            LocalDate to;
            try {
                from = LocalDate.parse(reportStart.getText().trim());
                to = LocalDate.parse(reportEnd.getText().trim());
            } catch (DateTimeParseException ex) {
                JOptionPane.showMessageDialog(this, "Enter dates in yyyy-MM-dd format.",
                        "Invalid date range", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (to.isBefore(from)) {
                JOptionPane.showMessageDialog(this, "End date must be on or after the start date.",
                        "Invalid date range", JOptionPane.WARNING_MESSAGE);
                return;
            }

            List<String[]> data = BackendService.getAllSalaries(from.toString(), to.toString());
            String error = BackendService.getLastError();
            if (error != null) {
                JOptionPane.showMessageDialog(this, error, "Could not generate report", JOptionPane.ERROR_MESSAGE);
                return;
            }
            double totalPay = 0;
            StringBuilder sb = new StringBuilder("Payroll Report (")
                    .append(from).append(" to ").append(to).append(")\n\n");
            for (String[] row : data) {
                double pay = Double.parseDouble(row[2]);
                totalPay += pay;
                sb.append(row[0]).append(" | Hours: ").append(row[1])
                        .append(" | Pay: $").append(String.format(Locale.US, "%.2f", pay)).append("\n");
            }
            sb.append("\nTotal payroll: $").append(String.format(Locale.US, "%.2f", totalPay));
            reportArea.setText(sb.toString());
        });
        tabs.addTab("Salary Report", reportPanel);

        // TAB 3: Time Log Review (AI anomaly detection)
        // The screen is built the first time the tab is opened, so the dashboard
        // still opens quickly and still works if the review part has a problem.
        JPanel anomalyHolder = new JPanel(new BorderLayout());
        anomalyHolder.add(new JLabel("Loading time log review...", SwingConstants.CENTER), BorderLayout.CENTER);
        tabs.addTab("Time Log Review", anomalyHolder);
        tabs.addChangeListener(e -> {
            if (tabs.getSelectedComponent() == anomalyHolder) {
                openAnomalyTab(anomalyHolder);
            }
        });

        add(tabs);

        // Initial Data Load
        refreshTable();
    }

    /**
     * Called each time the Time Log Review tab is selected. The first call builds
     * the review screen; later calls run detection again so new flags show up.
     */
    private void openAnomalyTab(JPanel holder) {
        if (anomalyPanel != null) {
            anomalyPanel.refresh();
            return;
        }
        try {
            AnomalySchema.ensureTable();   // creates the AnomalyFlag table if it is missing
            FlagService service = new FlagService(new AnomalyDetector(), new FlagDAO(), new TimeLogDAO());
            anomalyPanel = new AnomalyReviewPanel(service, new ShiftLoader()::loadAll);

            holder.removeAll();
            holder.add(anomalyPanel, BorderLayout.CENTER);
            holder.revalidate();
            holder.repaint();
            anomalyPanel.refresh();
        } catch (SQLException ex) {
            holder.removeAll();
            holder.add(new JLabel("Time log review is unavailable: " + ex.getMessage(),
                    SwingConstants.CENTER), BorderLayout.CENTER);
            holder.revalidate();
            holder.repaint();
        }
    }

    /** Reloads the employee table from the backend. */
    private void refreshTable() {
        model.setRowCount(0);
        List<String[]> employees = BackendService.getAllEmployees();
        String error = BackendService.getLastError();
        if (error != null) {
            JOptionPane.showMessageDialog(this, error, "Could not load employees", JOptionPane.ERROR_MESSAGE);
            return;
        }
        for (String[] row : employees) {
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