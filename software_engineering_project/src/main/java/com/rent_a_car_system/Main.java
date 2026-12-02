package com.rent_a_car_system;

import com.rent_a_car_system.ui.LoginScreen;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.sql.SQLException;

/** Application entry point for the Rent-a-Car System. */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                BackendService.initializeDatabase();
            } catch (SQLException e) {
                JOptionPane.showMessageDialog(null, e.getMessage(),
                        "Database unavailable", JOptionPane.ERROR_MESSAGE);
            }
            new LoginScreen().setVisible(true);
        });
    }
}
