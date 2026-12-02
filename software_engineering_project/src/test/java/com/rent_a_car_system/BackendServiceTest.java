package com.rent_a_car_system;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BackendServiceTest {

    @Test
    void hoursForMidnightShiftAreClippedToEachDateInTheRange() {
        List<LocalDateTime[]> shifts = Collections.singletonList(
                new LocalDateTime[]{
                        LocalDateTime.of(2026, 10, 1, 22, 0),
                        LocalDateTime.of(2026, 10, 2, 6, 0)
                }
        );

        assertEquals(2.0, BackendService.hoursInRange(shifts,
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 1)), 0.001);
        assertEquals(6.0, BackendService.hoursInRange(shifts,
                LocalDate.of(2026, 10, 2), LocalDate.of(2026, 10, 2)), 0.001);
        assertEquals(8.0, BackendService.hoursInRange(shifts,
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 2)), 0.001);
    }

    @Test
    void openShiftIsNotIncludedInPayrollHours() {
        List<LocalDateTime[]> shifts = Collections.singletonList(
                new LocalDateTime[]{
                        LocalDateTime.of(2026, 10, 1, 9, 0),
                        null
                }
        );

        assertEquals(0.0, BackendService.hoursInRange(shifts,
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 1)), 0.001);
    }
}
