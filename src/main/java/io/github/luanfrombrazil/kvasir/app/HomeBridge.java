package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardTree;
import io.github.luanfrombrazil.kvasir.home.HomeView;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.Recurrence;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** Turns the cards of every track into the lists of the start page. The page never sees a Card. */
final class HomeBridge {

    static final int LIMIT = 4;
    private static final Locale PT = Locale.of("pt", "BR");

    private HomeBridge() {
    }

    private record Found(Track track, Card card) {
    }

    /** Recentes: the last change to the note or to the properties, latest first (5.1). */
    static List<HomeView.Recent> recent(List<Track> tracks, Function<Card, Instant> lastChanged, Instant now) {
        record Dated(Found found, Instant when) {
        }
        List<Dated> dated = new ArrayList<>();
        for (Found found : all(tracks)) {
            Instant when = lastChanged.apply(found.card());
            if (when != null) {
                dated.add(new Dated(found, when));
            }
        }
        return dated.stream()
                .sorted(Comparator.comparing(Dated::when).reversed())
                .limit(LIMIT)
                .map(d -> new HomeView.Recent(d.found().card().id(), d.found().card().title(), d.found().track().name(),
                        TrackGraphBridge.color(d.found().track(), d.found().card()),
                        CalendarBridge.color(d.found().track()), ago(d.when(), now)))
                .toList();
    }

    /**
     * Próximos: dates of today and the next 7 days, and the late ones of cards not done, earliest
     * first (5.1).
     */
    static List<HomeView.Upcoming> upcoming(List<Track> tracks, LocalDateTime now) {
        record Next(Found found, DateProperty date, LocalDate day) {
        }
        LocalDate today = now.toLocalDate();
        List<Next> next = new ArrayList<>();
        for (Found found : all(tracks)) {
            boolean done = done(found.track(), found.card());
            for (var property : found.card().properties()) {
                if (!(property instanceof DateProperty date) || "CANCELLED".equals(date.status())) {
                    continue;
                }
                LocalDate from = done ? today : today.minusDays(60);
                Recurrence.startsTouching(date, from, today.plusDays(7)).stream()
                        .filter(day -> !day.isBefore(today) || !done)
                        .findFirst()
                        .ifPresent(day -> next.add(new Next(found, date, day)));
            }
        }
        return next.stream()
                .sorted(Comparator.comparing(Next::day)
                        .thenComparing(n -> n.date().time() == null ? LocalTime.MIN : n.date().time()))
                .limit(LIMIT)
                .map(n -> {
                    String name = n.date().name() == null || n.date().name().isBlank() ? "" : n.date().name() + " · ";
                    return new HomeView.Upcoming(n.found().card().id(), n.found().card().title(),
                            name + n.found().track().name(), TrackGraphBridge.color(n.found().track(), n.found().card()),
                            CalendarBridge.color(n.found().track()), when(n.day(), n.date().time(), today),
                            n.day().equals(today));
                })
                .toList();
    }

    /** "Hoje 14:00", "Amanhã", "Ter 19", or "Atrasado" for a day already gone. */
    static String when(LocalDate day, LocalTime time, LocalDate today) {
        String hour = time == null ? "" : " " + String.format("%02d:%02d", time.getHour(), time.getMinute());
        if (day.isBefore(today)) {
            return "Atrasado";
        }
        if (day.equals(today)) {
            return "Hoje" + hour;
        }
        if (day.equals(today.plusDays(1))) {
            return "Amanhã" + hour;
        }
        String weekday = day.getDayOfWeek().getDisplayName(TextStyle.SHORT, PT).replace(".", "");
        return Character.toUpperCase(weekday.charAt(0)) + weekday.substring(1) + " " + day.getDayOfMonth();
    }

    /** "agora", "há 40 min", "há 3 h", "ontem", "há 5 dias", or the date. */
    static String ago(Instant when, Instant now) {
        Duration gone = Duration.between(when, now);
        if (gone.toMinutes() < 1) {
            return "agora";
        }
        if (gone.toMinutes() < 60) {
            return "há " + gone.toMinutes() + " min";
        }
        LocalDate day = LocalDate.ofInstant(when, io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.appZone());
        LocalDate today = LocalDate.ofInstant(now, io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.appZone());
        if (day.equals(today)) {
            return "há " + gone.toHours() + " h";
        }
        if (day.equals(today.minusDays(1))) {
            return "ontem";
        }
        long days = Duration.between(day.atStartOfDay(), today.atStartOfDay()).toDays();
        if (days < 7) {
            return "há " + days + " dias";
        }
        return String.format("%02d/%02d", day.getDayOfMonth(), day.getMonthValue());
    }

    private static boolean done(Track track, Card card) {
        return card.property(StateProperty.class).flatMap(state -> track.option(state.optionId()))
                .filter(option -> option.category() == StateOption.Category.DONE).isPresent();
    }

    private static List<Found> all(List<Track> tracks) {
        List<Found> found = new ArrayList<>();
        for (Track track : tracks) {
            collect(track, track.cards(), found);
        }
        return found;
    }

    private static void collect(Track track, List<Card> cards, List<Found> into) {
        for (Card card : CardTree.all(cards)) {
            into.add(new Found(track, card));
        }
    }
}
