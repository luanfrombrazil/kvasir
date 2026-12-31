package io.github.luanfrombrazil.kvasir.property;

import java.time.LocalTime;

/** The notices of a date in words: "10 min antes", "1 dia antes às 09:00". */
public final class AlarmText {

    private static final int DAY = 24 * 60;

    private AlarmText() {
    }

    public static String describe(int minutes, boolean allDay) {
        if (allDay) {
            int days = Math.ceilDiv(minutes, DAY);
            String when = " às " + LocalTime.MIN.plusMinutes(days * DAY - minutes);
            return days <= 0 ? "No dia" + when : days(days) + " antes" + when;
        }
        if (minutes == 0) {
            return "Na hora";
        }
        return span(Math.abs(minutes)) + (minutes > 0 ? " antes" : " depois");
    }

    /** "10 min", "1 h 30 min", "2 dias" */
    public static String span(long minutes) {
        if (minutes % DAY == 0) {
            return days(minutes / DAY);
        }
        if (minutes < 60) {
            return minutes + " min";
        }
        return minutes / 60 + " h" + (minutes % 60 == 0 ? "" : " " + minutes % 60 + " min");
    }

    private static String days(long days) {
        return days + (days == 1 ? " dia" : " dias");
    }
}
