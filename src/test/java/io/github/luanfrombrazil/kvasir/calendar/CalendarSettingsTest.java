package io.github.luanfrombrazil.kvasir.calendar;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Configurações › Calendário, as the calendar reads it. */
class CalendarSettingsTest {

    @Test
    void theWeekStartsOnTheDayChosenAndCanLeaveTheWeekendOut() {
        LocalDate wednesday = LocalDate.of(2026, 12, 9);
        assertEquals(LocalDate.of(2026, 12, 6), CalendarSettings.DEFAULT.weekStart(wednesday));
        CalendarSettings monday = CalendarSettings.DEFAULT.withWeek(DayOfWeek.MONDAY, false);
        assertEquals(LocalDate.of(2026, 12, 7), monday.weekStart(wednesday));
        assertEquals(LocalDate.of(2026, 12, 7), monday.weekStart(LocalDate.of(2026, 12, 13)), "Sunday ends the week");
        assertFalse(monday.shows(LocalDate.of(2026, 12, 12)));
        assertTrue(monday.shows(wednesday));
    }

    @Test
    void theHoursAreWrittenIn24hOrAmPm() {
        CalendarSettings twelve = CalendarSettings.DEFAULT.withClock(false, "");
        assertEquals("15:00", CalendarSettings.DEFAULT.time(LocalTime.of(15, 0)));
        assertEquals("3:00 PM", twelve.time(LocalTime.of(15, 0)));
        assertEquals("12 AM", twelve.hour(0));
        assertEquals("12 PM", twelve.hour(12));
        assertEquals("08:00", CalendarSettings.DEFAULT.hour(8));
    }

    @Test
    void aNewDateLastsTheDurationChosenAndTheSettingsComeBack() {
        CalendarSettings settings = CalendarSettings.DEFAULT.withEventMinutes(30).withWorkHours(9, 17)
                .withClock(false, "America/Sao_Paulo").withReminder(10).withShown(true, false)
                .withOverlap(CalendarSettings.REFUSE).withWeek(DayOfWeek.MONDAY, false);
        assertEquals(LocalTime.of(10, 30), settings.endOf(LocalTime.of(10, 0)));
        assertEquals(LocalTime.of(23, 59), settings.endOf(LocalTime.of(23, 45)));
        assertEquals(settings, CalendarSettings.fromData(settings.toData()));
        assertEquals("", CalendarSettings.DEFAULT.withClock(true, "Lugar/Nenhum").zone(), "an unknown zone is the system's");
    }

    @Test
    void theLineOfTheTimeNowIsOnUntilTurnedOffAndComesBackAsSaved() {
        assertTrue(CalendarSettings.DEFAULT.nowLine());
        assertTrue(CalendarSettings.fromData(Map.of("overlap", "allow")).nowLine(), "settings saved before it");
        CalendarSettings off = CalendarSettings.DEFAULT.withNowLine(false);
        assertFalse(off.nowLine());
        assertFalse(off.withWorkHours(9, 17).withOverlap(CalendarSettings.HIGHLIGHT).nowLine(), "kept by the other changes");
        assertEquals(off, CalendarSettings.fromData(off.toData()));
    }
}
