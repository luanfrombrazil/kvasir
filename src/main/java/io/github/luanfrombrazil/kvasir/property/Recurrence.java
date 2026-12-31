package io.github.luanfrombrazil.kvasir.property;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * The days an RRULE generates (RFC 5545, 3.3.10), for the rules a study calendar needs: FREQ
 * (DAILY, WEEKLY, MONTHLY, YEARLY), INTERVAL, COUNT, UNTIL and, in weekly rules, BYDAY.
 * Example: "FREQ=WEEKLY;BYDAY=TU" is a class every Tuesday.
 */
public final class Recurrence {

    /** No rule generates more than this, so a rule without an end cannot run forever. */
    private static final int MAX_OCCURRENCES = 2000;
    private static final Map<String, DayOfWeek> DAYS = Map.of("MO", DayOfWeek.MONDAY, "TU", DayOfWeek.TUESDAY,
            "WE", DayOfWeek.WEDNESDAY, "TH", DayOfWeek.THURSDAY, "FR", DayOfWeek.FRIDAY,
            "SA", DayOfWeek.SATURDAY, "SU", DayOfWeek.SUNDAY);

    private Recurrence() {
    }

    /**
     * The start days of the date's occurrences, from the first one on, that touch the period.
     * A date without a rule has only its own day.
     */
    public static List<LocalDate> startsTouching(DateProperty date, LocalDate from, LocalDate to) {
        long length = ChronoUnit.DAYS.between(date.day(), date.lastDay());
        List<LocalDate> starts = new ArrayList<>();
        for (LocalDate start : starts(date, to)) {
            if (!start.plusDays(length).isBefore(from)) {
                starts.add(start);
            }
        }
        return starts;
    }

    /** Every start day up to the given day, in order. */
    static List<LocalDate> starts(DateProperty date, LocalDate upTo) {
        if (date.recurrence() == null) {
            return date.day().isAfter(upTo) ? List.of() : List.of(date.day());
        }
        Map<String, String> rule = parse(date.recurrence());
        String frequency = rule.getOrDefault("FREQ", "");
        int interval = Math.max(1, number(rule.get("INTERVAL"), 1));
        int count = number(rule.get("COUNT"), Integer.MAX_VALUE);
        LocalDate until = until(rule.get("UNTIL"));
        LocalDate last = until == null || until.isAfter(upTo) ? upTo : until;
        List<LocalDate> starts = new ArrayList<>();
        LocalDate first = date.day();
        switch (frequency) {
            case "DAILY" -> {
                for (LocalDate day = first; !day.isAfter(last) && starts.size() < Math.min(count, MAX_OCCURRENCES);
                     day = day.plusDays(interval)) {
                    starts.add(day);
                }
            }
            case "WEEKLY" -> {
                TreeSet<DayOfWeek> days = new TreeSet<>();
                for (String code : rule.getOrDefault("BYDAY", "").split(",")) {
                    DayOfWeek day = DAYS.get(code.strip().toUpperCase(Locale.ROOT));
                    if (day != null) {
                        days.add(day);
                    }
                }
                if (days.isEmpty()) {
                    days.add(first.getDayOfWeek());
                }
                LocalDate weekStart = first.minusDays(first.getDayOfWeek().getValue() - 1);
                outer:
                for (LocalDate week = weekStart; !week.isAfter(last); week = week.plusWeeks(interval)) {
                    for (DayOfWeek day : days) {
                        LocalDate candidate = week.plusDays(day.getValue() - 1);
                        if (candidate.isBefore(first)) {
                            continue;
                        }
                        if (candidate.isAfter(last) || starts.size() >= Math.min(count, MAX_OCCURRENCES)) {
                            break outer;
                        }
                        starts.add(candidate);
                    }
                }
            }
            case "MONTHLY", "YEARLY" -> {
                boolean monthly = frequency.equals("MONTHLY");
                for (int i = 0; starts.size() < Math.min(count, MAX_OCCURRENCES); i += interval) {
                    LocalDate day = monthly ? first.plusMonths(i) : first.plusYears(i);
                    if (day.isAfter(last)) {
                        break;
                    }
                    // The 31st does not exist in every month: such months are skipped, as RFC 5545 says.
                    if (day.getDayOfMonth() == first.getDayOfMonth()) {
                        starts.add(day);
                    }
                }
            }
            default -> {
                if (!first.isAfter(upTo)) {
                    starts.add(first);
                }
            }
        }
        return starts;
    }

    private static Map<String, String> parse(String text) {
        Map<String, String> rule = new HashMap<>();
        String body = text.startsWith("RRULE:") ? text.substring("RRULE:".length()) : text;
        for (String part : body.split(";")) {
            int equals = part.indexOf('=');
            if (equals > 0) {
                rule.put(part.substring(0, equals).strip().toUpperCase(Locale.ROOT), part.substring(equals + 1).strip());
            }
        }
        return rule;
    }

    private static int number(String text, int fallback) {
        try {
            return text == null ? fallback : Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** UNTIL as a day: "20261215" or "20261215T235959Z". */
    private static LocalDate until(String text) {
        if (text == null || text.length() < 8) {
            return null;
        }
        try {
            return LocalDate.parse(text.substring(0, 8), DateTimeFormatter.BASIC_ISO_DATE);
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
    }
}
