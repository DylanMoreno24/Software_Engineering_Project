package com.rent_a_car_system.anomaly;

import com.rent_a_car_system.TimeLogDAO;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The layer Person 2's admin screens call.
 *
 *   getFlaggedLogs()  ->  get_flagged_logs()
 *   resolveFlag(...)  ->  resolve_flag(log_id, action, corrected_times)
 *
 * Flag statuses are saved in the AnomalyFlag table (through FlagDAO), so an
 * admin's decision survives a restart. Corrected times are written to the
 * TimeLog table (through TimeLogDAO).
 */
public class FlagService {

    private final AnomalyDetector detector;
    private final FlagDAO flagDAO;
    private final TimeLogDAO timeLogDAO;

    // Flags from the latest detection run. Key is "logId:type" so the same
    // problem on the same log is never added twice.
    private final Map<String, Flag> flags = new LinkedHashMap<>();

    public FlagService(AnomalyDetector detector, FlagDAO flagDAO, TimeLogDAO timeLogDAO) {
        this.detector = detector;
        this.flagDAO = flagDAO;
        this.timeLogDAO = timeLogDAO;
    }

    /**
     * Runs the detector. New flags are saved to the database. Flags already on
     * file keep their saved status, so a dismissed or resolved flag does not
     * come back.
     *
     * @return how many new flags were added
     * @throws SQLException if the database cannot be reached
     */
    public int runDetection(List<AnomalyDetector.Shift> shifts, LocalDateTime now) throws SQLException {
        Map<String, Flag.FlagStatus> saved = flagDAO.loadStatuses();
        flags.clear();
        int added = 0;

        for (Flag f : detector.detect(shifts, now)) {
            String key = f.getLogId() + ":" + f.getType();
            Flag.FlagStatus savedStatus = saved.get(key);

            if (savedStatus != null) {
                f.setStatus(savedStatus);          // already on file: restore its status
            } else if (flagDAO.insert(f, now)) {
                added++;                           // new: saved to the database
            }
            flags.put(key, f);
        }
        return added;
    }

    /**
     * Flags still waiting for the administrator (status NEEDS_REVIEW), as of
     * the last runDetection call. Call runDetection when the admin screen opens.
     */
    public List<Flag> getFlaggedLogs() {
        List<Flag> pending = new ArrayList<>();
        for (Flag f : flags.values()) {
            if (f.getStatus() == Flag.FlagStatus.NEEDS_REVIEW) {
                pending.add(f);
            }
        }
        return pending;
    }

    /**
     * Applies the administrator's decision to every pending flag on a log.
     *
     * @param action         "confirm", "dismiss", or "correct"
     * @param correctedTimes for "correct" only: {newClockIn, newClockOut}; ignored otherwise
     * @return true if at least one flag was updated, false if the log had no
     *         pending flags, the input was invalid, or the correction failed
     * @throws SQLException if the database cannot be reached
     */
    public boolean resolveFlag(int logId, String action, LocalDateTime[] correctedTimes) throws SQLException {
        if (action == null) return false;

        Flag.FlagStatus newStatus;
        switch (action.toLowerCase(Locale.ROOT)) {
            case "confirm":
                newStatus = Flag.FlagStatus.CONFIRMED;
                break;
            case "dismiss":
                newStatus = Flag.FlagStatus.DISMISSED;
                break;
            case "correct":
                if (correctedTimes == null || correctedTimes.length != 2
                        || correctedTimes[0] == null || correctedTimes[1] == null
                        || !correctedTimes[1].isAfter(correctedTimes[0])) {
                    return false; // need a valid clock-in and a later clock-out
                }
                // Fix the time log FIRST. If that fails, the flag stays pending.
                // Pay is only ever changed here, by the admin.
                if (!timeLogDAO.updateTimes(logId, correctedTimes[0], correctedTimes[1])) {
                    return false;
                }
                newStatus = Flag.FlagStatus.CORRECTED;
                break;
            default:
                return false;
        }

        int rows = flagDAO.updateStatus(logId, newStatus, LocalDateTime.now());

        // keep the in-memory copies in step with the database
        for (Flag f : flags.values()) {
            if (f.getLogId() == logId && f.getStatus() == Flag.FlagStatus.NEEDS_REVIEW) {
                f.setStatus(newStatus);
            }
        }
        return rows > 0;
    }
}