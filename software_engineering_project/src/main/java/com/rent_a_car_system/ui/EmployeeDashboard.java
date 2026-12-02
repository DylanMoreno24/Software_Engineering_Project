package com.rent_a_car_system.ui;

import com.rent_a_car_system.BackendService;

import javax.swing.*;
import java.awt.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;

public class EmployeeDashboard extends JFrame {
    public EmployeeDashboard(String id, String name, String status) {
        setTitle("Employee Dashboard - " + name);
        setSize(560, 360);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel mainPanel = new JPanel(new BorderLayout(12, 12));
        mainPanel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JPanel statusBanner = new JPanel(new GridLayout(2, 1, 4, 4));
        statusBanner.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        statusBanner.setBackground("ClockedIn".equals(status) ? new Color(220, 245, 220) : new Color(250, 225, 225));
        statusBanner.add(new JLabel("Current status: " + status));
        String lastClockTime = BackendService.getLastClockTime(id);
        statusBanner.add(new JLabel(lastClockTime.isEmpty() ? "No clock event recorded yet." : "Last clock event: " + lastClockTime));
        mainPanel.add(statusBanner, BorderLayout.NORTH);

        String today = LocalDate.now().toString();
        JTextField start = new JTextField(today, 10);
        JTextField end = new JTextField(today, 10);
        JButton viewButton = new JButton("View Summary");

        JPanel datePanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 12));
        datePanel.add(new JLabel("Start date (yyyy-MM-dd):"));
        datePanel.add(start);
        datePanel.add(new JLabel("End date:"));
        datePanel.add(end);
        datePanel.add(viewButton);
        mainPanel.add(datePanel, BorderLayout.CENTER);

        JLabel hoursValue = new JLabel("-");
        JLabel salaryValue = new JLabel("-");
        JPanel summaryCard = new JPanel(new GridLayout(2, 2, 12, 10));
        summaryCard.setBorder(BorderFactory.createTitledBorder("Pay period summary"));
        summaryCard.add(new JLabel("Hours worked:"));
        summaryCard.add(hoursValue);
        summaryCard.add(new JLabel("Salary earned:"));
        summaryCard.add(salaryValue);
        mainPanel.add(summaryCard, BorderLayout.SOUTH);

        viewButton.addActionListener(e -> {
            LocalDate from;
            LocalDate to;
            try {
                from = LocalDate.parse(start.getText().trim());
                to = LocalDate.parse(end.getText().trim());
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

            double hours = BackendService.getHours(id, from.toString(), to.toString());
            double salary = BackendService.calculateSalary(id, from.toString(), to.toString());
            String error = BackendService.getLastError();
            if (error != null) {
                JOptionPane.showMessageDialog(this, error, "Could not load summary", JOptionPane.ERROR_MESSAGE);
                return;
            }
            hoursValue.setText(String.format(Locale.US, "%.1f", hours));
            salaryValue.setText(String.format(Locale.US, "$%.2f", salary));
        });

        add(mainPanel);
    }
}
