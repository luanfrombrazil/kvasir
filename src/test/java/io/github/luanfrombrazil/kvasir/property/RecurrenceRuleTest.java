package io.github.luanfrombrazil.kvasir.property;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RecurrenceRuleTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 2);

    @Test
    void aRuleIsReadAndWrittenBackTheSame() {
        RecurrenceRule rule = RecurrenceRule.parse("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE;COUNT=6");
        assertEquals("WEEKLY", rule.frequency());
        assertEquals(2, rule.interval());
        assertEquals(EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), rule.days());
        assertEquals(6, rule.count());
        assertEquals("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE;COUNT=6", rule.toRule());
        assertEquals("FREQ=DAILY;UNTIL=20261215", RecurrenceRule.parse("RRULE:FREQ=DAILY;UNTIL=20261215T235959Z").toRule());
        assertNull(RecurrenceRule.parse(null));
        assertNull(RecurrenceRule.parse("FREQ=HOURLY"));
    }

    @Test
    void theEditorsChoicesMakeTheRuleTheCalendarFollows() {
        RecurrenceRule rule = RecurrenceRule.every("DAILY").withFrequency("WEEKLY").withInterval(2)
                .withDays(EnumSet.of(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY)).endingAfter(4);
        DateProperty date = DateProperty.at("Aula", MONDAY, LocalTime.of(10, 0)).withRecurrence(rule.toRule());
        assertEquals(List.of(MONDAY.plusDays(1), MONDAY.plusDays(3), MONDAY.plusDays(15), MONDAY.plusDays(17)),
                Recurrence.starts(date, MONDAY.plusYears(1)));
        RecurrenceRule until = rule.endingOn(MONDAY.plusDays(10));
        assertNull(until.count());
        assertEquals(List.of(MONDAY.plusDays(1), MONDAY.plusDays(3)),
                Recurrence.starts(date.withRecurrence(until.toRule()), MONDAY.plusYears(1)));
        assertEquals("FREQ=WEEKLY;INTERVAL=2;BYDAY=TU,TH", until.endless().toRule());
        assertEquals("FREQ=MONTHLY;INTERVAL=2;COUNT=4", rule.withFrequency("MONTHLY").toRule());
    }

    @Test
    void theRuleIsDescribedInPortuguese() {
        assertEquals("Toda semana", RecurrenceRule.every("WEEKLY").describe());
        assertEquals("A cada 2 semanas: seg, qua · 10 vezes",
                RecurrenceRule.parse("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE;COUNT=10").describe());
        assertEquals("Todo mês · até 15/12/2026", RecurrenceRule.parse("FREQ=MONTHLY;UNTIL=20261215").describe());
    }

    @Test
    void aDateEndsOnItsOwnDay() {
        DateProperty date = DateProperty.between("Aula", MONDAY, LocalTime.of(14, 0), LocalTime.of(15, 30));
        assertEquals(LocalTime.of(15, 30), date.endTime());
        assertEquals(LocalTime.of(16, 0), date.withEnd(LocalTime.of(16, 0)).endTime());
        assertNull(date.withEnd(LocalTime.of(13, 0)).endTime());
        assertNull(DateProperty.onDay("Prova", MONDAY).withEnd(LocalTime.of(10, 0)).endTime());
        // Moving the time keeps the length.
        assertEquals(LocalTime.of(10, 30), date.withTime(LocalTime.of(9, 0)).endTime());
    }
}
