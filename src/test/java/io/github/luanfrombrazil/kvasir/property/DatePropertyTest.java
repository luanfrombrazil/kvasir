package io.github.luanfrombrazil.kvasir.property;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatePropertyTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 20);

    @Test
    void aDateSurvivesTheCardFileWithEveryIcalendarField() {
        DateProperty date = DateProperty.at("Prova", DAY, LocalTime.of(14, 0)).withRecurrence("FREQ=WEEKLY;BYDAY=FR");

        DateProperty read = (DateProperty) Properties.fromData(DateProperty.KIND, date.toData()).orElseThrow();

        assertEquals(date, read);
        assertEquals("2026-11-20T14:00", date.toData().get("start"));
    }

    @Test
    void anEndDaysAfterTheStartIsOnThatDay() {
        DateProperty trip = DateProperty.at("Viagem", DAY, LocalTime.of(22, 0)).withEnd(2, LocalTime.of(9, 0));
        assertEquals(DAY.plusDays(2).atTime(9, 0), trip.end());
        assertEquals(DAY.plusDays(2), trip.lastDay());
        assertEquals(null, DateProperty.at("Viagem", DAY, LocalTime.of(22, 0)).withEnd(0, LocalTime.of(9, 0)).end(),
                "an end before the start is no end");
    }

    @Test
    void aCopyKeepsEverythingButItsUid() {
        DateProperty date = DateProperty.at("Aula", DAY, LocalTime.of(14, 0)).withEnd(LocalTime.of(16, 0))
                .withRecurrence("FREQ=WEEKLY;BYDAY=FR").withAlarms(List.of(10, 60));
        DateProperty copy = date.copy();
        assertNotEquals(date.uid(), copy.uid());
        assertEquals(List.of(date.name(), date.start(), date.end(), date.recurrence(), date.alarms(), date.timeZone()),
                List.of(copy.name(), copy.start(), copy.end(), copy.recurrence(), copy.alarms(), copy.timeZone()));
    }

    @Test
    void anAllDayDateIsSavedAsADayWithoutTimeZone() {
        DateProperty date = DateProperty.onDay("Entrega", DAY);

        assertEquals("2026-11-20", date.toData().get("start"));
        assertTrue(date.allDay());
        assertNull(date.timeZone());
        assertNull(date.time());
    }

    @Test
    void movingKeepsTheTimeAndTheLengthAndRaisesTheSequence() {
        DateProperty week = new DateProperty("u", "Semana de entrega", "", DAY.atTime(9, 0), DAY.plusDays(4).atTime(18, 0),
                false, "America/Sao_Paulo", null, DateProperty.CONFIRMED, java.time.Instant.EPOCH, 0);

        DateProperty moved = week.movedTo(DAY.plusDays(7));

        assertEquals(LocalDateTime.of(2026, 11, 27, 9, 0), moved.start());
        assertEquals(LocalDateTime.of(2026, 12, 1, 18, 0), moved.end());
        assertEquals(1, moved.sequence());
    }

    @Test
    void takingTheTimeAwayMakesItAllDay() {
        DateProperty date = DateProperty.at("Aula", DAY, LocalTime.of(8, 30)).withTime(null);

        assertTrue(date.allDay());
        assertEquals(DAY.atStartOfDay(), date.start());
    }

    @Test
    void anAllDayDateOfSeveralDaysKeepsItsLastDayWhenItGetsATime() {
        DateProperty week = new DateProperty("u", "Semana de provas", "", DAY.atStartOfDay(),
                DAY.plusDays(4).atStartOfDay(), true, null, null, DateProperty.CONFIRMED, java.time.Instant.EPOCH, 0);

        DateProperty timed = week.withTime(LocalTime.of(9, 0));

        assertEquals(DAY.atTime(9, 0), timed.start());
        assertEquals(DAY.plusDays(4).atTime(9, 0), timed.end());
        assertEquals(DAY.plusDays(4), timed.lastDay());
        DateProperty back = timed.withTime(null);
        assertTrue(back.allDay());
        assertEquals(DAY.plusDays(4), back.lastDay());
        assertNull(DateProperty.onDay("Entrega", DAY).withTime(LocalTime.of(9, 0)).end());
    }

    @Test
    void aWeeklyRuleGivesEveryChosenWeekdayUntilItsEnd() {
        DateProperty date = DateProperty.onDay("Aula", LocalDate.of(2026, 11, 3))
                .withRecurrence("FREQ=WEEKLY;BYDAY=TU,TH;UNTIL=20261112");

        assertEquals(List.of(LocalDate.of(2026, 11, 3), LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 10),
                        LocalDate.of(2026, 11, 12)),
                Recurrence.startsTouching(date, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)));
    }

    @Test
    void countAndIntervalLimitTheOccurrencesAndThePeriodCutsThem() {
        DateProperty daily = DateProperty.onDay("Revisão", DAY).withRecurrence("FREQ=DAILY;INTERVAL=2;COUNT=3");
        assertEquals(List.of(DAY, DAY.plusDays(2), DAY.plusDays(4)),
                Recurrence.startsTouching(daily, DAY.minusDays(30), DAY.plusDays(30)));

        DateProperty monthly = DateProperty.onDay("Pagamento", LocalDate.of(2026, 1, 31)).withRecurrence("FREQ=MONTHLY");
        // Months without a 31st are skipped.
        assertEquals(List.of(LocalDate.of(2026, 3, 31), LocalDate.of(2026, 5, 31)),
                Recurrence.startsTouching(monthly, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 15)));
    }

    @Test
    void aDateWithoutARuleTouchesThePeriodWhenAnyOfItsDaysIsInside() {
        DateProperty week = new DateProperty("u", "Semana", "", DAY.atStartOfDay(), DAY.plusDays(6).atStartOfDay(),
                true, null, null, DateProperty.CONFIRMED, java.time.Instant.EPOCH, 0);

        assertEquals(List.of(DAY), Recurrence.startsTouching(week, DAY.plusDays(5), DAY.plusDays(10)));
        assertEquals(List.of(), Recurrence.startsTouching(week, DAY.plusDays(7), DAY.plusDays(10)));
    }
}
