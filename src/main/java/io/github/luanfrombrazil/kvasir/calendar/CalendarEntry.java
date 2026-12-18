package io.github.luanfrombrazil.kvasir.calendar;

import javafx.scene.paint.Color;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * One date of a card on one day: a date covering several days, or repeating, gives one entry per day.
 *
 * @param label "nome da data · card"
 * @param color the color of the card's track
 * @param time  null for an all-day date
 * @param done  the card's state is in the Concluído category: shown with ✓
 * @param start the day the occurrence starts, which a drag moves from
 * @param end   the time it ends that day, or null: then the week draws it one hour long
 */
public record CalendarEntry(String cardId, String dateUid, String trackId, String label, Color color,
                            LocalDate day, LocalTime time, boolean done, LocalDate start, LocalTime end) {

    public CalendarEntry(String cardId, String dateUid, String trackId, String label, Color color,
                         LocalDate day, LocalTime time, boolean done, LocalDate start) {
        this(cardId, dateUid, trackId, label, color, day, time, done, start, null);
    }
}
