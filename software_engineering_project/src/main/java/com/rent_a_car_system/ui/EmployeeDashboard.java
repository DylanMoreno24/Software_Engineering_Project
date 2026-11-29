package com.rent_a_car_system.ui;

import com.rent_a_car_system.BackendService;
import javax.swing.*;
import java.awt.*;

public class EmployeeDashboard extends JFrame {
    public EmployeeDashboard(String id, String name, String status) {
        setTitle("Employee Dashboard - " + name);
        setSize(500, 400);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel mainPanel = new JPanel(new BorderLayout());

        // Status Banner
        JPanel statusBanner = new JPanel();
        statusBanner.setBackground(status.equals("ClockedIn") ? Color.GREEN : Color.RED);
        statusBanner.add(new JLabel("Current Status: " + status));
        mainPanel.add(statusBanner, BorderLayout.NORTH);

        // Date Picker Area
        JPanel datePanel = new JPanel();
        datePanel.add(new JLabel("Start Date:"));
        JTextField start = new JTextField("2023-11-01");
        datePanel.add(start);
        datePanel.add(new JLabel("End Date:"));
        JTextField end = new JTextField("2023-11-07");
        datePanel.add(end);
        JButton viewBtn = new JButton("View Summary");
        datePanel.add(viewBtn);
        mainPanel.add(datePanel, BorderLayout.CENTER);

        // Summary Card
        JPanel summaryCard = new JPanel();
        summaryCard.setBorder(BorderFactory.createLineBorder(Color.BLACK));
        summaryCard.setLayout(new GridLayout(2, 2));
        summaryCard.add(new JLabel("Hours Worked:"));
        summaryCard.add(new JLabel("32.5"));
        summaryCard.add(new JLabel("Salary Earned:"));
        summaryCard.add(new JLabel("$520.00"));
        mainPanel.add(summaryCard, BorderLayout.SOUTH);

        viewBtn.addActionListener(e -> {
            double hours = BackendService.getHours(id, start.getText(), end.getText());
            double salary = BackendService.calculateSalary(id, start.getText(), end.getText());
            JOptionPane.showMessageDialog(this, "Summary: " + hours + " hours, $" + salary);
        });

        add(mainPanel);
    }
}
