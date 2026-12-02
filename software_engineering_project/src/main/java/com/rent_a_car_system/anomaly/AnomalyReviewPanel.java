package com.rent_a_car_system.anomaly;

import com.rent_a_car_system.TimeLogDAO;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;

/**
 * Admin screen for reviewing flagged time logs (Swing).
 *
 * Shows every flag with status NEEDS_REVIEW. The admin selects a row and
 * clicks Confirm, Dismiss, or Correct Times. All database work runs in a
 * background thread so the window never freezes.
 *
 * Usage:
 *   AnomalyReviewPanel panel = new AnomalyReviewPanel(flagService, () -> myShiftLoader());
 *   frame.add(panel);
 *   panel.refresh();   // runs detection and fills the table
 *
 * Run main() in this file to try it with fake in-memory data (no database).
 */
public class AnomalyReviewPanel extends JPanel {

    /** Supplies the shifts to check. Person 1's TimeLog data goes in here. */
    @FunctionalInterface
    public interface ShiftSource {
        List<AnomalyDetector.Shift> load() throws SQLException;
    }

    private static final DateTimeFormatter CELL_FMT =
            DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US);

    private final FlagService service;
    private final ShiftSource shiftSource;
    private final Map<Integer, AnomalyDetector.Shift> shiftsById = new HashMap<>();

    private final FlagTableModel model = new FlagTableModel();
    private final JTable table = new JTable(model);
    private final JTextArea details = new JTextArea(3, 20);
    private final JLabel status = new JLabel(" ");
    private final JComboBox<String> typeFilter = new JComboBox<>();

    private final JButton refreshBtn = new JButton("Run Detection");
    private final JButton confirmBtn = new JButton("Confirm");
    private final JButton dismissBtn = new JButton("Dismiss");
    private final JButton correctBtn = new JButton("Correct Times...");

    private List<Flag> allPending = new ArrayList<>();

    public AnomalyReviewPanel(FlagService service, ShiftSource shiftSource) {
        this.service = service;
        this.shiftSource = shiftSource;
        buildUi();
        updateButtons();
    }

    // ------------------------------------------------------------------
    // Layout
    // ------------------------------------------------------------------

    private void buildUi() {
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        // Top bar: title, filter, refresh
        JLabel title = new JLabel("Flagged Time Logs");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 18f));

        typeFilter.addItem("All issues");
        for (Flag.AnomalyType t : Flag.AnomalyType.values()) {
            typeFilter.addItem(prettyType(t));
        }
        typeFilter.addActionListener(e -> applyFilter());

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.add(new JLabel("Show:"));
        right.add(typeFilter);
        right.add(refreshBtn);

        JPanel top = new JPanel(new BorderLayout());
        top.add(title, BorderLayout.WEST);
        top.add(right, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        // Table
        table.setRowHeight(26);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(60);
        table.getColumnModel().getColumn(1).setPreferredWidth(80);
        table.getColumnModel().getColumn(2).setPreferredWidth(150);
        table.getColumnModel().getColumn(3).setPreferredWidth(130);
        table.getColumnModel().getColumn(4).setPreferredWidth(130);
        table.getColumnModel().getColumn(5).setPreferredWidth(380);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showDetails();
                updateButtons();
            }
        });

        // Details box under the table
        details.setEditable(false);
        details.setLineWrap(true);
        details.setWrapStyleWord(true);
        details.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        JScrollPane detailScroll = new JScrollPane(details);
        detailScroll.setBorder(BorderFactory.createTitledBorder("Why it was flagged"));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(table), detailScroll);
        split.setResizeWeight(0.8);
        add(split, BorderLayout.CENTER);

        // Bottom: status text + action buttons
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.add(dismissBtn);
        actions.add(correctBtn);
        actions.add(confirmBtn);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(status, BorderLayout.WEST);
        bottom.add(actions, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);

        refreshBtn.addActionListener(e -> refresh());
        confirmBtn.addActionListener(e -> resolveSelected("confirm"));
        dismissBtn.addActionListener(e -> resolveSelected("dismiss"));
        correctBtn.addActionListener(e -> correctSelected());

        confirmBtn.setToolTipText("The entry is wrong or suspicious and the flag is valid. Times stay as they are.");
        dismissBtn.setToolTipText("False alarm. The flag will not come back.");
        correctBtn.setToolTipText("Fix the clock-in and clock-out times on the time log.");
    }

    // ------------------------------------------------------------------
    // Loading
    // ------------------------------------------------------------------

    /** Loads shifts, runs detection, and refills the table. Safe to call from any thread. */
    public void refresh() {
        setBusy(true, "Running detection...");
        new SwingWorker<Integer, Void>() {
            @Override
            protected Integer doInBackground() throws Exception {
                List<AnomalyDetector.Shift> shifts = shiftSource.load();
                shiftsById.clear();
                for (AnomalyDetector.Shift s : shifts) shiftsById.put(s.getLogId(), s);
                return service.runDetection(shifts, LocalDateTime.now());
            }

            @Override
            protected void done() {
                try {
                    int added = get();
                    loadPending();
                    setBusy(false, allPending.size() + " flag(s) need review. " + added + " new.");
                } catch (Exception ex) {
                    setBusy(false, "Detection failed.");
                    showError("Could not run detection", ex);
                }
            }
        }.execute();
    }

    private void loadPending() {
        allPending = service.getFlaggedLogs();
        applyFilter();
    }

    private void applyFilter() {
        int idx = typeFilter.getSelectedIndex(); // 0 = all
        List<Flag> shown = new ArrayList<>();
        for (Flag f : allPending) {
            if (idx <= 0 || f.getType() == Flag.AnomalyType.values()[idx - 1]) shown.add(f);
        }
        model.setFlags(shown);
        showDetails();
        updateButtons();
    }

    // ------------------------------------------------------------------
    // Actions
    // ------------------------------------------------------------------

    private Flag selectedFlag() {
        int row = table.getSelectedRow();
        if (row < 0) return null;
        return model.getFlag(table.convertRowIndexToModel(row));
    }

    /** How many pending flags share this log (resolveFlag updates all of them). */
    private int pendingCountOnLog(int logId) {
        int n = 0;
        for (Flag f : allPending) if (f.getLogId() == logId) n++;
        return n;
    }

    private void resolveSelected(String action) {
        Flag f = selectedFlag();
        if (f == null) return;

        int others = pendingCountOnLog(f.getLogId());
        String verb = action.equals("confirm") ? "Confirm" : "Dismiss";
        String msg = verb + " the flag on log #" + f.getLogId() + "?";
        if (others > 1) {
            msg += "\nThis log has " + others + " pending flags. All of them will be " +
                    (action.equals("confirm") ? "confirmed." : "dismissed.");
        }
        if (JOptionPane.showConfirmDialog(this, msg, verb, JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }
        runResolve(f.getLogId(), action, null);
    }

    private void correctSelected() {
        Flag f = selectedFlag();
        if (f == null) return;

        AnomalyDetector.Shift s = shiftsById.get(f.getLogId());
        LocalDateTime in = (s != null) ? s.getClockIn() : LocalDateTime.now().minusHours(8);
        LocalDateTime out = (s != null && s.getClockOut() != null) ? s.getClockOut() : in.plusHours(8);

        JSpinner inSpinner = dateTimeSpinner(in);
        JSpinner outSpinner = dateTimeSpinner(out);

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        form.add(new JLabel("New clock-in:"));
        form.add(inSpinner);
        form.add(new JLabel("New clock-out:"));
        form.add(outSpinner);

        while (true) {
            int result = JOptionPane.showConfirmDialog(this, form,
                    "Correct times for log #" + f.getLogId(),
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (result != JOptionPane.OK_OPTION) return;

            LocalDateTime newIn = toLocal((Date) inSpinner.getValue());
            LocalDateTime newOut = toLocal((Date) outSpinner.getValue());
            if (!newOut.isAfter(newIn)) {
                JOptionPane.showMessageDialog(this, "Clock-out must be after clock-in.",
                        "Invalid times", JOptionPane.WARNING_MESSAGE);
                continue;
            }
            runResolve(f.getLogId(), "correct", new LocalDateTime[]{newIn, newOut});
            return;
        }
    }

    private void runResolve(int logId, String action, LocalDateTime[] times) {
        setBusy(true, "Saving...");
        new SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() throws Exception {
                return service.resolveFlag(logId, action, times);
            }

            @Override
            protected void done() {
                try {
                    boolean ok = get();
                    loadPending();
                    setBusy(false, ok
                            ? "Saved. " + allPending.size() + " flag(s) left."
                            : "Nothing was changed.");
                    if (!ok) {
                        JOptionPane.showMessageDialog(AnomalyReviewPanel.this,
                                "The change was not saved. The log may already be resolved, "
                                        + "or the database update failed.",
                                "Not saved", JOptionPane.WARNING_MESSAGE);
                    }
                } catch (Exception ex) {
                    setBusy(false, "Save failed.");
                    showError("Could not save the decision", ex);
                }
            }
        }.execute();
    }

    // ------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------

    private void showDetails() {
        Flag f = selectedFlag();
        if (f == null) {
            details.setText("Select a flag to see why it was raised.");
            return;
        }
        details.setText(f.getReason());
        details.setCaretPosition(0);
    }

    private void updateButtons() {
        boolean selected = selectedFlag() != null && refreshBtn.isEnabled();
        confirmBtn.setEnabled(selected);
        dismissBtn.setEnabled(selected);
        correctBtn.setEnabled(selected);
    }

    private void setBusy(boolean busy, String message) {
        refreshBtn.setEnabled(!busy);
        status.setText(message);
        setCursor(busy ? Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR) : Cursor.getDefaultCursor());
        updateButtons();
    }

    private void showError(String title, Exception ex) {
        Throwable cause = (ex.getCause() != null) ? ex.getCause() : ex;
        JOptionPane.showMessageDialog(this, cause.getMessage(), title, JOptionPane.ERROR_MESSAGE);
    }

    private static JSpinner dateTimeSpinner(LocalDateTime value) {
        SpinnerDateModel m = new SpinnerDateModel(Timestamp.valueOf(value), null, null, Calendar.MINUTE);
        JSpinner sp = new JSpinner(m);
        sp.setEditor(new JSpinner.DateEditor(sp, "yyyy-MM-dd h:mm a"));
        return sp;
    }

    private static LocalDateTime toLocal(Date d) {
        return new Timestamp(d.getTime()).toLocalDateTime();
    }

    private static String prettyType(Flag.AnomalyType t) {
        switch (t) {
            case MISSING_CLOCK_OUT:    return "Missing clock-out";
            case UNUSUAL_SHIFT_LENGTH: return "Unusual shift length";
            case ODD_CLOCK_IN_TIME:    return "Odd clock-in time";
            case EXCESS_WEEKLY_HOURS:  return "Excess weekly hours";
            default:                   return t.name();
        }
    }

    // ------------------------------------------------------------------
    // Table model
    // ------------------------------------------------------------------

    private class FlagTableModel extends AbstractTableModel {
        private final String[] cols = {"Log", "Employee", "Issue", "Clock In", "Clock Out", "Details"};
        private List<Flag> flags = new ArrayList<>();

        void setFlags(List<Flag> flags) {
            this.flags = flags;
            fireTableDataChanged();
        }

        Flag getFlag(int row) { return flags.get(row); }

        @Override public int getRowCount() { return flags.size(); }
        @Override public int getColumnCount() { return cols.length; }
        @Override public String getColumnName(int c) { return cols[c]; }

        @Override
        public Class<?> getColumnClass(int c) {
            return (c <= 1) ? Integer.class : String.class;
        }

        @Override
        public Object getValueAt(int row, int col) {
            Flag f = flags.get(row);
            AnomalyDetector.Shift s = shiftsById.get(f.getLogId());
            switch (col) {
                case 0: return f.getLogId();
                case 1: return f.getEmployeeId();
                case 2: return prettyType(f.getType());
                case 3: return (s == null) ? "" : s.getClockIn().format(CELL_FMT);
                case 4: return (s == null) ? ""
                        : (s.getClockOut() == null ? "(still open)" : s.getClockOut().format(CELL_FMT));
                default: return f.getReason();
            }
        }
    }

    // ------------------------------------------------------------------
    // Demo: run this file directly to try the screen without a database
    // ------------------------------------------------------------------

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) { }

            // In-memory stand-ins so no database is needed.
            Map<String, Flag.FlagStatus> fakeStatuses = new HashMap<>();
            FlagDAO fakeFlagDao = new FlagDAO() {
                @Override public Map<String, Flag.FlagStatus> loadStatuses() {
                    return new HashMap<>(fakeStatuses);
                }
                @Override public boolean insert(Flag f, LocalDateTime now) {
                    fakeStatuses.put(f.getLogId() + ":" + f.getType(), f.getStatus());
                    return true;
                }
                @Override public int updateStatus(int logId, Flag.FlagStatus s, LocalDateTime now) {
                    int n = 0;
                    for (Map.Entry<String, Flag.FlagStatus> e : fakeStatuses.entrySet()) {
                        if (e.getKey().startsWith(logId + ":")
                                && e.getValue() == Flag.FlagStatus.NEEDS_REVIEW) {
                            e.setValue(s);
                            n++;
                        }
                    }
                    return n;
                }
            };
            TimeLogDAO fakeTimeDao = new TimeLogDAO() {
                @Override public boolean updateTimes(int id, LocalDateTime in, LocalDateTime out) {
                    return true;
                }
            };

            FlagService service = new FlagService(new AnomalyDetector(), fakeFlagDao, fakeTimeDao);
            AnomalyReviewPanel panel = new AnomalyReviewPanel(service, AnomalyReviewPanel::demoShifts);

            JFrame frame = new JFrame("Time Log Review");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(panel);
            frame.setSize(1000, 560);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            panel.refresh();
        });
    }

    private static List<AnomalyDetector.Shift> demoShifts() {
        List<AnomalyDetector.Shift> list = new ArrayList<>();
        LocalDateTime base = LocalDateTime.now().minusDays(10).withHour(9).withMinute(0).withSecond(0).withNano(0);
        int id = 1;
        // Employee 1: eight normal 9-to-5 shifts, then one 15-hour shift
        for (int d = 0; d < 8; d++) {
            LocalDateTime in = base.plusDays(d);
            list.add(new AnomalyDetector.Shift(id++, 1, in, in.plusHours(8)));
        }
        LocalDateTime longIn = base.plusDays(8);
        list.add(new AnomalyDetector.Shift(id++, 1, longIn, longIn.plusHours(15)));
        // Employee 2: normal shifts, then one that was never clocked out
        for (int d = 0; d < 6; d++) {
            LocalDateTime in = base.plusDays(d).withHour(13);
            list.add(new AnomalyDetector.Shift(id++, 2, in, in.plusHours(7)));
        }
        list.add(new AnomalyDetector.Shift(id++, 2, LocalDateTime.now().minusDays(2), null));
        return list;
    }
}
