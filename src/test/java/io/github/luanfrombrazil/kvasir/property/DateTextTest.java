package io.github.luanfrombrazil.kvasir.property;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DateTextTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 2);

    @Test
    void sameDayWithAnEndShowsBothTimes() {
        assertEquals("02/12/2026 · 05:00 – 18:00",
                DateText.describe(DateProperty.between("Prova", DAY, LocalTime.of(5, 0), LocalTime.of(18, 0))));
        assertEquals("02/12/2026 · 05:00", DateText.describe(DateProperty.at("Prova", DAY, LocalTime.of(5, 0))));
    }

    @Test
    void allDayOnOneDayShowsOnlyTheDay() {
        assertEquals("02/12/2026", DateText.describe(DateProperty.onDay("Prova", DAY)));
    }

    @Test
    void severalDaysShowTheFirstAndTheLast() {
        DateProperty allDay = new DateProperty("u", "Semana", "", DAY.atStartOfDay(), DAY.plusDays(2).atStartOfDay(),
                true, null, null, DateProperty.CONFIRMED, Instant.EPOCH, 0);
        assertEquals("02/12 – 04/12/2026", DateText.describe(allDay));
        DateProperty timed = new DateProperty("u", "Viagem", "", DAY.atTime(5, 0), DAY.plusDays(2).atTime(18, 0),
                false, null, null, DateProperty.CONFIRMED, Instant.EPOCH, 0);
        assertEquals("02/12 05:00 – 04/12 18:00", DateText.describe(timed));
    }

    @Test
    void aRepetitionComesAfterTheDate() {
        DateProperty weekly = DateProperty.between("Aula", DAY, LocalTime.of(8, 0), LocalTime.of(10, 0))
                .withRecurrence("FREQ=WEEKLY;INTERVAL=2");
        assertEquals("02/12/2026 · 08:00 – 10:00 · A cada 2 semanas", DateText.describe(weekly));
    }
}
