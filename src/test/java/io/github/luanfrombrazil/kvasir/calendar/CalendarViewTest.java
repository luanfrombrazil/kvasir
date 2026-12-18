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
}
