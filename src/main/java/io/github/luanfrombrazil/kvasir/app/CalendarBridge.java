package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarEntry;
import io.github.luanfrombrazil.kvasir.calendar.CalendarSource;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.Property;
import io.github.luanfrombrazil.kvasir.property.Recurrence;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.scene.paint.Color;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;

/** Turns the dates of every track into the entries of the calendar. The calendar never sees a Card. */
final class CalendarBridge {

    private static final Color FALLBACK = Palette.CALENDAR_FALLBACK;
    private static final String CANCELLED = "CANCELLED";

    private CalendarBridge() {
    }

    /**
     * The entries of the period, both days included: one per day a date covers, and one per
     * occurrence of a repeating date. Cards inside inner graphs count too.
     *
     * @param kept the cards the filter lets through
     */
    static List<CalendarEntry> entries(Collection<Track> tracks, Set<String> hidden, BiPredicate<Track, Card> kept,
                                       LocalDate from, LocalDate to) {
        List<CalendarEntry> entries = new ArrayList<>();
        for (Track track : tracks) {
            if (!hidden.contains(track.id())) {
                collect(track, track.cards(), kept, from, to, entries);
            }
        }
        return entries;
    }

    private static void collect(Track track, List<Card> cards, BiPredicate<Track, Card> kept, LocalDate from, LocalDate to,
                                List<CalendarEntry> into) {
        for (Card card : cards) {
            boolean done = done(track, card);
            for (var property : kept.test(track, card) ? card.properties() : List.<Property>of()) {
                if (property instanceof DateProperty date && !CANCELLED.equals(date.status())) {
                    long length = ChronoUnit.DAYS.between(date.day(), date.lastDay());
                    for (LocalDate start : Recurrence.startsTouching(date, from, to)) {
                        for (LocalDate day = start; !day.isAfter(start.plusDays(length)); day = day.plusDays(1)) {
                            if (!day.isBefore(from) && !day.isAfter(to)) {
                                into.add(new CalendarEntry(card.id(), date.uid(), track.id(), label(date, card),
                                        color(track), day, date.time(), done, start, date.endTime()));
                            }
                        }
                    }
                }
            }
            collect(track, card.innerCards(), kept, from, to, into);
        }
    }

    /** "prova · Cálculo II", or only the card's title for a date without a name. */
    static String label(DateProperty date, Card card) {
        return date.name() == null || date.name().isBlank() ? card.title() : date.name() + " · " + card.title();
    }

    /** The ✓ comes from the category of the card's state (5.7). */
    private static boolean done(Track track, Card card) {
        return card.property(StateProperty.class).flatMap(state -> track.option(state.optionId()))
                .filter(option -> option.category() == StateOption.Category.DONE).isPresent();
    }

    static Color color(Track track) {
        try {
            return Color.web(track.color());
        } catch (RuntimeException e) {
            return FALLBACK;
        }
    }

    static List<CalendarSource.TrackCalendar> tracks(Collection<Track> tracks, Set<String> hidden) {
        return tracks.stream()
                .map(track -> new CalendarSource.TrackCalendar(track.id(), track.name(), color(track), !hidden.contains(track.id())))
                .toList();
    }

    /** The cards of the open level without any date. */
    static List<CalendarSource.Undated> undated(Track track, List<Card> level) {
        return level.stream()
                .filter(card -> card.property(DateProperty.class).isEmpty())
                .map(card -> new CalendarSource.Undated(card.id(), card.title(), TrackGraphBridge.color(track, card),
                        TrackGraphBridge.shape(track, card).title()))
                .toList();
    }
}
