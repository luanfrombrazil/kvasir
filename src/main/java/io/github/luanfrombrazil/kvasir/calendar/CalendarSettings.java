package io.github.luanfrombrazil.kvasir.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Configurações › Calendário: how the calendar draws the days and the hours, and what a new date
 * gets. One for the whole app, kept with the other settings.
 *
 * @param firstDay        the day the week starts on, Sunday or Monday
 * @param weekends        whether Saturday and Sunday are drawn
 * @param workStart       the first hour of the working day; the week opens there
 * @param workEnd         the hour the working day ends; the hours out of it are shaded
 * @param eventMinutes    how long a new date with a time lasts
 * @param clock24         15:00 or 3 PM
 * @param zone            the time zone of the dates and of "now"; empty for the system's
 * @param reminderMinutes the notice a new date gets, minutes before it; negative for none
 * @param weekNumbers     whether the number of the week is shown
 * @param showDone        whether the dates of the cards done are shown
 * @param overlap         two dates at the same time: {@link #ALLOW}, {@link #HIGHLIGHT} or {@link #REFUSE}
 * @param nowLine         whether a line marks the time now on today's hours, in the Dia and Semana views
 */
public record CalendarSettings(DayOfWeek firstDay, boolean weekends, int workStart, int workEnd, int eventMinutes,
                               boolean clock24, String zone, int reminderMinutes, boolean weekNumbers,
                               boolean showDone, String overlap, boolean nowLine) {

    public static final String ALLOW = "allow";
    public static final String HIGHLIGHT = "highlight";
    public static final String REFUSE = "refuse";

    public static final CalendarSettings DEFAULT = new CalendarSettings(DayOfWeek.SUNDAY, true, 8, 18, 60, true, "",
            -1, false, true, ALLOW, true);

    private static volatile CalendarSettings current = DEFAULT;

    public CalendarSettings {
        firstDay = firstDay == DayOfWeek.MONDAY ? DayOfWeek.MONDAY : DayOfWeek.SUNDAY;
        workStart = Math.clamp(workStart, 0, 23);
        workEnd = Math.clamp(workEnd, workStart + 1, 24);
        eventMinutes = Math.clamp(eventMinutes, 5, 24 * 60);
        zone = zone == null || !valid(zone) ? "" : zone.strip();
        reminderMinutes = Math.clamp(reminderMinutes, -1, 60 * 24 * 14);
        overlap = HIGHLIGHT.equals(overlap) || REFUSE.equals(overlap) ? overlap : ALLOW;
    }

    private static boolean valid(String zone) {
        if (zone.isBlank()) {
            return true;
        }
        try {
            ZoneId.of(zone.strip());
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The settings in use now. */
    public static CalendarSettings current() {
        return current;
    }

    public static void set(CalendarSettings settings) {
        current = settings == null ? DEFAULT : settings;
    }

    public ZoneId zoneId() {
        return zone.isEmpty() ? ZoneId.systemDefault() : ZoneId.of(zone);
    }

    /**
     * The time zone of the whole app: the calendar's when one is chosen, the system's otherwise.
     * Today, late, the study day of the flashcards: all of them follow it, so they agree.
     */
    public static ZoneId appZone() {
        return current.zoneId();
    }

    /** Now, in the time zone of the calendar. */
    public static LocalDateTime now() {
        return LocalDateTime.now(current.zoneId());
    }

    public static LocalDate today() {
        return LocalDate.now(current.zoneId());
    }

    /** "15:00" or "3:00 PM". */
    public String time(LocalTime time) {
        return time.format(clock24 ? DateTimeFormatter.ofPattern("HH:mm")
                : DateTimeFormatter.ofPattern("h:mm a", Locale.US));
    }

    /** The label of an hour on the left of the week: "08:00" or "8 AM". */
    public String hour(int hour) {
        if (clock24) {
            return String.format("%02d:00", hour);
        }
        int twelve = hour % 12 == 0 ? 12 : hour % 12;
        return twelve + (hour < 12 ? " AM" : " PM");
    }

    /** The first day of the week that holds that day. */
    public LocalDate weekStart(LocalDate day) {
        int back = (day.getDayOfWeek().getValue() - firstDay.getValue() + 7) % 7;
        return day.minusDays(back);
    }

    public boolean shows(LocalDate day) {
        return weekends || (day.getDayOfWeek() != DayOfWeek.SATURDAY && day.getDayOfWeek() != DayOfWeek.SUNDAY);
    }

    /** The end of a new date that starts then, never past the day. */
    public LocalTime endOf(LocalTime start) {
        int minutes = start.getHour() * 60 + start.getMinute() + eventMinutes;
        return minutes >= 24 * 60 ? LocalTime.of(23, 59) : LocalTime.of(minutes / 60, minutes % 60);
    }

    public CalendarSettings withWeek(DayOfWeek first, boolean withWeekends) {
        return new CalendarSettings(first, withWeekends, workStart, workEnd, eventMinutes, clock24, zone,
                reminderMinutes, weekNumbers, showDone, overlap, nowLine);
    }

    public CalendarSettings withWorkHours(int start, int end) {
        return new CalendarSettings(firstDay, weekends, start, end, eventMinutes, clock24, zone, reminderMinutes,
                weekNumbers, showDone, overlap, nowLine);
    }

    public CalendarSettings withEventMinutes(int minutes) {
        return new CalendarSettings(firstDay, weekends, workStart, workEnd, minutes, clock24, zone, reminderMinutes,
                weekNumbers, showDone, overlap, nowLine);
    }

    public CalendarSettings withClock(boolean is24, String newZone) {
        return new CalendarSettings(firstDay, weekends, workStart, workEnd, eventMinutes, is24, newZone,
                reminderMinutes, weekNumbers, showDone, overlap, nowLine);
    }

    public CalendarSettings withReminder(int minutes) {
        return new CalendarSettings(firstDay, weekends, workStart, workEnd, eventMinutes, clock24, zone, minutes,
                weekNumbers, showDone, overlap, nowLine);
    }

    public CalendarSettings withShown(boolean numbers, boolean done) {
        return new CalendarSettings(firstDay, weekends, workStart, workEnd, eventMinutes, clock24, zone,
                reminderMinutes, numbers, done, overlap, nowLine);
    }

    public CalendarSettings withOverlap(String value) {
        return new CalendarSettings(firstDay, weekends, workStart, workEnd, eventMinutes, clock24, zone,
                reminderMinutes, weekNumbers, showDone, value, nowLine);
    }

    public CalendarSettings withNowLine(boolean shown) {
        return new CalendarSettings(firstDay, weekends, workStart, workEnd, eventMinutes, clock24, zone,
                reminderMinutes, weekNumbers, showDone, overlap, shown);
    }

    public Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("firstDay", firstDay.name());
        data.put("weekends", weekends);
        data.put("workStart", workStart);
        data.put("workEnd", workEnd);
        data.put("eventMinutes", eventMinutes);
        data.put("clock24", clock24);
        data.put("zone", zone);
        data.put("reminderMinutes", reminderMinutes);
        data.put("weekNumbers", weekNumbers);
        data.put("showDone", showDone);
        data.put("overlap", overlap);
        data.put("nowLine", nowLine);
        return data;
    }

    public static CalendarSettings fromData(Object value) {
        if (!(value instanceof Map<?, ?> data)) {
            return DEFAULT;
        }
        CalendarSettings d = DEFAULT;
        return new CalendarSettings("MONDAY".equals(data.get("firstDay")) ? DayOfWeek.MONDAY : DayOfWeek.SUNDAY,
                flag(data, "weekends", d.weekends), number(data, "workStart", d.workStart),
                number(data, "workEnd", d.workEnd), number(data, "eventMinutes", d.eventMinutes),
                flag(data, "clock24", d.clock24), data.get("zone") instanceof String z ? z : "",
                number(data, "reminderMinutes", d.reminderMinutes), flag(data, "weekNumbers", d.weekNumbers),
                flag(data, "showDone", d.showDone), String.valueOf(data.get("overlap")),
                flag(data, "nowLine", d.nowLine));
    }

    private static int number(Map<?, ?> data, String key, int fallback) {
        return data.get(key) instanceof Number n ? n.intValue() : fallback;
    }

    private static boolean flag(Map<?, ?> data, String key, boolean fallback) {
        return data.get(key) instanceof Boolean b ? b : fallback;
    }
}
