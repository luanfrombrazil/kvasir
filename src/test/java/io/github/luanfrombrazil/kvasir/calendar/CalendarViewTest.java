package io.github.luanfrombrazil.kvasir.calendar;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CalendarViewTest {

    @Test
    void theHoursSnapToAQuarterAndStayInsideTheDay() {
        assertEquals(0, CalendarView.minuteAt(-20, 44));
        assertEquals(9 * 60, CalendarView.minuteAt(9 * 44, 44));
        assertEquals(9 * 60 + 15, CalendarView.minuteAt(9 * 44 + 10, 44));
        assertEquals(24 * 60 - CalendarView.SNAP, CalendarView.minuteAt(30 * 44, 44));
    }

    @Test
    void aWeekIntoTheNextYearShowsBothYears() {
        String inside = CalendarView.weekTitle(java.time.LocalDate.of(2026, 12, 6));
        assertEquals(1, inside.split(" de ").length - 1, inside);
        org.junit.jupiter.api.Assertions.assertTrue(inside.endsWith(" de 2026"), inside);
        String across = CalendarView.weekTitle(java.time.LocalDate.of(2026, 12, 27));
        org.junit.jupiter.api.Assertions.assertTrue(across.startsWith("27 dez") && across.contains(" de 2026 – 2 jan"), across);
        org.junit.jupiter.api.Assertions.assertTrue(across.endsWith(" de 2027"), across);
    }
}
