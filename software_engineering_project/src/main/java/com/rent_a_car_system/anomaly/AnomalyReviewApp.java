package com.rent_a_car_system.anomaly;

import com.rent_a_car_system.TimeLogDAO;

import javax.swing.*;
import java.sql.SQLException;

/**
 * Opens the admin review screen connected to the real Access database.
 * Call AnomalyReviewApp.open() from your admin menu, or run main() on its own.
 */
public class AnomalyReviewApp {

    /** Builds the window, makes sure the table exists, and runs detection. */
    public static void open() {
        try {
            AnomalySchema.ensureTable();
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(null, ex.getMessage(),
                    "Could not open the database", JOptionPane.ERROR_MESSAGE);
            return;
        }

        FlagService service = new FlagService(new AnomalyDetector(), new FlagDAO(), new TimeLogDAO());
        ShiftLoader loader = new ShiftLoader();
        AnomalyReviewPanel panel = new AnomalyReviewPanel(service, loader::loadAll);

        JFrame frame = new JFrame("Time Log Review");
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.setContentPane(panel);
        frame.setSize(1000, 560);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        panel.refresh();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) { }
            open();
        });
    }
}
