package com.rent_a_car_system.ui;

import com.rent_a_car_system.BackendService;
import com.rent_a_car_system.Main;
import javax.swing.*;
import java.awt.*;

public class LoginScreen extends JFrame {
    public LoginScreen() {
        setTitle("Rent-a-Car System | Login");
        setSize(400, 300);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel panel = new JPanel(new GridLayout(4, 1, 10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(50, 50, 50, 50));

        JLabel label = new JLabel("Enter Employee ID:");
        JTextField idField = new JTextField();
        JButton loginBtn = new JButton("Login");
        JLabel statusLabel = new JLabel("Status: Unknown");

        panel.add(label);
        panel.add(idField);
        panel.add(loginBtn);
        panel.add(statusLabel);

        add(panel);

        loginBtn.addActionListener(e -> {
            String id = idField.getText();
            String[] data = BackendService.validateLogin(id);

            if (data != null) {
                String newStatus = BackendService.toggleClockStatus(id);
                if ("Error".equals(newStatus)) {
                    String error = BackendService.getLastError();
                    JOptionPane.showMessageDialog(this,
                            error == null ? "Could not update the clock status." : error,
                            "Clocking failed", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                statusLabel.setText("Status: " + newStatus);

                if ("admin".equals(data[1])) {
                    new AdminDashboard(id, data[0]).setVisible(true);
                    dispose();
                } else {
                    new EmployeeDashboard(id, data[0], newStatus).setVisible(true);
                    dispose();
                }
            } else {
                String error = BackendService.getLastError();
                JOptionPane.showMessageDialog(this,
                        error == null ? "Invalid employee ID." : "Could not access the database:\n" + error,
                        "Login failed", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    public static void main(String[] args) {
        Main.main(args);
    }
}
