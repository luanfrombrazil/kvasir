package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarEntry;
import io.github.luanfrombrazil.kvasir.calendar.CalendarSource;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardTree;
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
        for (Card card : CardTree.all(cards)) {
            boolean done = done(track, card);
            java.time.Duration watch = watchTime(track, card);
            for (var property : kept.test(track, card) ? card.properties() : List.<Property>of()) {
                if (property instanceof DateProperty date && !CANCELLED.equals(date.status())) {
                    long length = ChronoUnit.DAYS.between(date.day(), date.lastDay());
                    for (LocalDate start : Recurrence.startsTouching(date, from, to)) {
                        for (LocalDate day = start; !day.isAfter(start.plusDays(length)); day = day.plusDays(1)) {
                            if (!day.isBefore(from) && !day.isAfter(to)) {
                                into.add(new CalendarEntry(card.id(), date.uid(), track.id(), label(date, card),
                                        color(track), day, date.time(), done, start, end(date, watch), start.plusDays(length)));
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * The end of a date on its last day: its own, or, for a Vídeo card whose date has a start and no
     * end, the start plus the time its videos take to watch, so the calendar shows it as a block of
     * that length. It ends at midnight at the latest.
     */
    static java.time.LocalTime end(DateProperty date, java.time.Duration watch) {
        if (date.time() != null && date.lastDay().isAfter(date.day())) {
            return date.end().toLocalTime();
        }
        if (date.endTime() != null || date.time() == null || watch == null) {
            return date.endTime();
        }
        long left = java.time.Duration.between(date.time(), java.time.LocalTime.MAX).toMinutes();
        return date.time().plusMinutes(Math.min(Math.max(1, watch.toMinutes()), left));
    }

    /** How long the videos of a Vídeo card take to watch, from the length each one keeps; null when none says. */
    static java.time.Duration watchTime(Track track, Card card) {
        if (TrackGraphBridge.shape(track, card) != io.github.luanfrombrazil.kvasir.card.CardShape.VIDEO) {
            return null;
        }
        java.time.Duration total = java.time.Duration.ZERO;
        for (var video : card.property(io.github.luanfrombrazil.kvasir.property.VideosProperty.class)
                .map(io.github.luanfrombrazil.kvasir.property.VideosProperty::videos).orElse(List.of())) {
            java.time.Duration length = length(video.duration());
            if (length != null) {
                total = total.plus(length);
            }
        }
        return total.isZero() ? null : total;
    }

    /** "12:34" or "1:02:05" as a duration, or null. */
    static java.time.Duration length(String text) {
        if (text == null || !text.matches("\\d+(:\\d{2}){1,2}")) {
            return null;
        }
        long seconds = 0;
        for (String part : text.split(":")) {
            seconds = seconds * 60 + Long.parseLong(part);
        }
        return java.time.Duration.ofSeconds(seconds);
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
            return Palette.CALENDAR_FALLBACK;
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
