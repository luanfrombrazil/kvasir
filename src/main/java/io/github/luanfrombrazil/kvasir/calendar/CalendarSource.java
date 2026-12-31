package io.github.luanfrombrazil.kvasir.calendar;

import javafx.scene.paint.Color;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** What the calendar shows and what the user does on it; the calendar never sees the model's Card. */
public interface CalendarSource {

    /** One calendar per track, as the Google "Meus calendários" (5.7). */
    record TrackCalendar(String id, String name, Color color, boolean visible) {
    }

    /** A card of the open level with no date yet, listed at the side to be dragged to a day; the color is its state. */
    record Undated(String id, String title, Color color, String typeName) {
    }

    /** The entries of the visible tracks that fall in the period, both days included. */
    List<CalendarEntry> entries(LocalDate from, LocalDate to);

    List<TrackCalendar> tracks();

    List<Undated> undated();

    void trackShown(String trackId, boolean shown);

    /** A date dragged from the day its occurrence starts to another; the name and the time stay. */
    void moveDate(String cardId, String dateUid, LocalDate from, LocalDate to);

    /** A date dropped on an hour of the week, or on the all-day band with a null time. */
    void setDateTime(String cardId, String dateUid, LocalTime time);

    /** A card without dates dropped on a day: it gets its first date there. */
    void addDate(String cardId, LocalDate day, LocalTime time);

    /** A double click on an empty day, or a click on an hour of the week: a new card in the open level, with that date. */
    void createCard(String title, LocalDate day, LocalTime time);

    /** A click and a drag on the hours of the week: a new card from one time to the other. */
    default void createCard(String title, LocalDate day, LocalTime start, LocalTime end) {
        createCard(title, day, start);
    }

    /** Duplicar data: the same date again on its card, with a uid of its own. */
    default void duplicateDate(String cardId, String dateUid) {
    }

    /**
     * The bottom edge of a date's block dragged on the week: the time it ends on the day of that block,
     * {@code days} after the day its occurrence starts.
     */
    default void setDateEnd(String cardId, String dateUid, int days, LocalTime end) {
    }

    /** False while the vault has no track, so a card has nowhere to go. */
    default boolean canCreateCard() {
        return true;
    }

    /** A reminder of no card, made where a card would be. */
    default void createReminder(String text, LocalDate day, LocalTime time) {
    }

    /** Hoje, with the day already shown: its note. */
    default void openToday() {
    }

    /** A double click on a date. */
    void openCard(String cardId);

    /** Whether the entry is a date of a card, and not a reminder of no card. */
    default boolean isCard(String cardId) {
        return true;
    }

    /** Abrir nota, from the menu of a date. */
    default void openNote(String cardId) {
    }

    /** Mostrar no grafo, from the menu of a date. */
    default void showInGraph(String cardId) {
    }

    /** Editar data…: the card's editor, with the date open. */
    default void editDate(String cardId, String dateUid) {
        openCard(cardId);
    }

    /** Remover esta data: the card stays; a reminder goes away. */
    default void removeDate(String cardId, String dateUid) {
    }
}
