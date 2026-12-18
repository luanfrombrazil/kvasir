package io.github.luanfrombrazil.kvasir.property;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The parts of an RRULE the date editor shows (RFC 5545, 3.3.10): how often, every how many,
 * on which days of the week, and when it ends, never, after a number of times (COUNT) or on a
 * day (UNTIL). {@link Recurrence} computes the days; this only reads and writes the rule.
 *
 * @param frequency DAILY, WEEKLY, MONTHLY or YEARLY
 * @param interval  every how many days, weeks, months or years, at least 1
 * @param days      the days of a weekly rule; empty takes the day of the date itself
 * @param count     how many times it happens, or null
 * @param until     the last day it may happen, or null; with a count, the count wins
 */
public record RecurrenceRule(String frequency, int interval, Set<DayOfWeek> days, Integer count, LocalDate until) {

    public static final List<String> FREQUENCIES = List.of("DAILY", "WEEKLY", "MONTHLY", "YEARLY");
    private static final List<String> CODES = List.of("MO", "TU", "WE", "TH", "FR", "SA", "SU");

    public RecurrenceRule {
        interval = Math.max(1, interval);
        days = days == null || days.isEmpty() ? EnumSet.noneOf(DayOfWeek.class) : EnumSet.copyOf(days);
        if (count != null) {
            count = Math.max(1, count);
            until = null;
        }
    }

    /** Every week, every month...: the plain rule of that frequency. */
    public static RecurrenceRule every(String frequency) {
        return new RecurrenceRule(frequency, 1, Set.of(), null, null);
    }

    /** The rule written in a date, or null for a date that does not repeat or a rule without FREQ. */
    public static RecurrenceRule parse(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        Map<String, String> parts = new LinkedHashMap<>();
        String body = text.startsWith("RRULE:") ? text.substring("RRULE:".length()) : text;
        for (String part : body.split(";")) {
            int equals = part.indexOf('=');
            if (equals > 0) {
                parts.put(part.substring(0, equals).strip().toUpperCase(Locale.ROOT), part.substring(equals + 1).strip());
            }
        }
        String frequency = parts.getOrDefault("FREQ", "").toUpperCase(Locale.ROOT);
        if (!FREQUENCIES.contains(frequency)) {
            return null;
        }
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (String code : parts.getOrDefault("BYDAY", "").split(",")) {
            int index = CODES.indexOf(code.strip().toUpperCase(Locale.ROOT));
            if (index >= 0) {
                days.add(DayOfWeek.of(index + 1));
            }
        }
        LocalDate until = null;
        String untilText = parts.get("UNTIL");
        if (untilText != null && untilText.length() >= 8) {
            try {
                until = LocalDate.parse(untilText.substring(0, 8), DateTimeFormatter.BASIC_ISO_DATE);
            } catch (java.time.format.DateTimeParseException e) {
                until = null;
            }
        }
        return new RecurrenceRule(frequency, number(parts.get("INTERVAL"), 1), days,
                parts.containsKey("COUNT") ? number(parts.get("COUNT"), 1) : null, until);
    }

    private static int number(String text, int fallback) {
        try {
            return text == null ? fallback : Integer.parseInt(text.strip());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** The RRULE, without the "RRULE:" prefix, in the order RFC 5545 shows. */
    public String toRule() {
        List<String> parts = new ArrayList<>(List.of("FREQ=" + frequency));
        if (interval > 1) {
            parts.add("INTERVAL=" + interval);
        }
        if ("WEEKLY".equals(frequency) && !days.isEmpty()) {
            parts.add("BYDAY=" + String.join(",", days.stream().map(day -> CODES.get(day.getValue() - 1)).toList()));
        }
        if (count != null) {
            parts.add("COUNT=" + count);
        } else if (until != null) {
            parts.add("UNTIL=" + until.format(DateTimeFormatter.BASIC_ISO_DATE));
        }
        return String.join(";", parts);
    }

    public RecurrenceRule withFrequency(String next) {
        return new RecurrenceRule(next, interval, "WEEKLY".equals(next) ? days : Set.of(), count, until);
    }

    public RecurrenceRule withInterval(int next) {
        return new RecurrenceRule(frequency, next, days, count, until);
    }

    public RecurrenceRule withDays(Set<DayOfWeek> next) {
        return new RecurrenceRule(frequency, interval, next, count, until);
    }

    /** Ends after that many times. */
    public RecurrenceRule endingAfter(int times) {
        return new RecurrenceRule(frequency, interval, days, times, null);
    }

    /** Ends on that day, the day itself included. */
    public RecurrenceRule endingOn(LocalDate day) {
        return new RecurrenceRule(frequency, interval, days, null, day);
    }

    /** Never ends. */
    public RecurrenceRule endless() {
        return new RecurrenceRule(frequency, interval, days, null, null);
    }

    /** "A cada 2 semanas: seg, qua · 10 vezes", as the date's line in the editor shows it. */
    public String describe() {
        String unit = switch (frequency) {
            case "DAILY" -> interval == 1 ? "Todo dia" : "A cada " + interval + " dias";
            case "WEEKLY" -> interval == 1 ? "Toda semana" : "A cada " + interval + " semanas";
            case "MONTHLY" -> interval == 1 ? "Todo mês" : "A cada " + interval + " meses";
            default -> interval == 1 ? "Todo ano" : "A cada " + interval + " anos";
        };
        StringBuilder text = new StringBuilder(unit);
        if ("WEEKLY".equals(frequency) && !days.isEmpty()) {
            Locale ptBr = Locale.of("pt", "BR");
            text.append(": ").append(String.join(", ", days.stream()
                    .map(day -> day.getDisplayName(java.time.format.TextStyle.SHORT, ptBr).replace(".", "")).toList()));
        }
        if (count != null) {
            text.append(" · ").append(count).append(count == 1 ? " vez" : " vezes");
        } else if (until != null) {
            text.append(" · até ").append(until.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        }
        return text.toString();
    }
}
