package io.github.luanfrombrazil.kvasir.property;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * The one way a date is written out, the same on the card in the graph, the open Módulo, the
 * card's editor and the date's own line: "02/12/2026 · 05:00 – 18:00", "02/12/2026",
 * "02/12 – 04/12/2026", "02/12 05:00 – 04/12 18:00", with the summary of the repetition after it.
 */
public final class DateText {

    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private DateText() {
    }

    public static String describe(DateProperty date) {
        String text = when(date);
        if (date.recurrence() != null) {
            RecurrenceRule rule = RecurrenceRule.parse(date.recurrence());
            text += " · " + (rule == null ? date.recurrence() : rule.describe());
        }
        return text;
    }

    private static String when(DateProperty date) {
        LocalDate first = date.day();
        LocalDate last = date.lastDay();
        if (date.allDay()) {
            if (last.equals(first)) {
                return first.format(FULL);
            }
            return (first.getYear() == last.getYear() ? first.format(SHORT) : first.format(FULL)) + " – " + last.format(FULL);
        }
        LocalDateTime start = date.start();
        LocalDateTime end = date.end();
        if (end == null || !end.isAfter(start)) {
            return first.format(FULL) + " · " + start.format(TIME);
        }
        if (end.toLocalDate().equals(first)) {
            return first.format(FULL) + " · " + start.format(TIME) + " – " + end.format(TIME);
        }
        return start.format(SHORT) + " " + start.format(TIME) + " – " + end.format(SHORT) + " " + end.format(TIME);
    }
}
