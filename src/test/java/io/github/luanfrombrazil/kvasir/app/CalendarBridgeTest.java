package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarEntry;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CalendarBridgeTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 20);

    @Test
    void everyTrackShowsItsDatesInItsColorAndAHiddenTrackShowsNone() {
        Track engineering = new Track("e", "Engenharia", "#4f8fea", "e");
        engineering.states().add(new StateOption("done", "Concluído", "#47b26b", StateOption.Category.DONE));
        Track languages = new Track("l", "Idiomas", "#e7b53c", "l");
        Card calculus = new Card("a", "Cálculo II", "e/calculo-ii.tex");
        calculus.properties().add(new StateProperty("done"));
        calculus.properties().add(DateProperty.onDay("Prova", DAY));
        Card inner = new Card("b", "Limites", "e/calculo-ii/limites.tex");
        inner.properties().add(new DateProperty("w", "Lista", "", DAY.atStartOfDay(), DAY.plusDays(2).atStartOfDay(),
                true, null, null, DateProperty.CONFIRMED, java.time.Instant.EPOCH, 0));
        calculus.innerCards().add(inner);
        engineering.cards().add(calculus);
        Card french = new Card("c", "Francês", "l/frances.tex");
        french.properties().add(DateProperty.onDay("", DAY));
        languages.cards().add(french);

        List<CalendarEntry> all = CalendarBridge.entries(List.of(engineering, languages), Set.of(), (t, c) -> true, DAY, DAY.plusDays(30));

        assertEquals(List.of("Prova · Cálculo II", "Lista · Limites", "Lista · Limites", "Lista · Limites", "Francês"),
                all.stream().map(CalendarEntry::label).toList());
        assertEquals(true, all.getFirst().done());
        assertEquals(javafx.scene.paint.Color.web("#e7b53c"), all.getLast().color());
        assertEquals(List.of(DAY, DAY.plusDays(1), DAY.plusDays(2)),
                all.stream().filter(e -> e.cardId().equals("b")).map(CalendarEntry::day).toList());

        assertEquals(List.of("Prova · Cálculo II", "Lista · Limites", "Lista · Limites", "Lista · Limites"),
                CalendarBridge.entries(List.of(engineering, languages), Set.of("l"), (t, c) -> true, DAY, DAY.plusDays(30))
                        .stream().map(CalendarEntry::label).toList());
    }

    @Test
    void aVideoWithAStartLastsAsLongAsItsVideos() {
        Track track = new Track("e", "Engenharia", "#4f8fea", "e");
        Card video = new Card("v", "Aula de limites", "e/aula.tex");
        video.setShape(io.github.luanfrombrazil.kvasir.card.CardShape.VIDEO);
        var videos = new io.github.luanfrombrazil.kvasir.property.VideosProperty();
        videos.videos().add(new io.github.luanfrombrazil.kvasir.property.VideosProperty.Video(
                "https://youtu.be/a", "Parte 1", null, null, null, "12:30"));
        videos.videos().add(new io.github.luanfrombrazil.kvasir.property.VideosProperty.Video(
                "https://youtu.be/b", "Parte 2", null, null, null, "1:02:30"));
        video.properties().add(videos);
        video.properties().add(DateProperty.at("Assistir", DAY, java.time.LocalTime.of(20, 0)));
        video.properties().add(DateProperty.onDay("Rever", DAY));
        video.properties().add(DateProperty.at("Tarde", DAY, java.time.LocalTime.of(23, 30)));
        track.cards().add(video);

        List<CalendarEntry> all = CalendarBridge.entries(List.of(track), Set.of(), (t, c) -> true, DAY, DAY);

        assertEquals(java.time.LocalTime.of(21, 15), all.get(0).end(), "the start plus 1:15 of video");
        assertEquals(null, all.get(1).end(), "a date of the whole day stays so");
        assertEquals(java.time.LocalTime.of(23, 59), all.get(2).end(), "it ends at midnight at the latest");
    }

    @Test
    void aDateWithAnEndOnItsDayGivesTheWeekItsLength() {
        Track track = new Track("e", "Engenharia", "#4f8fea", "e");
        Card card = new Card("a", "Cálculo II", "e/calculo-ii.tex");
        card.properties().add(DateProperty.between("Aula", DAY, java.time.LocalTime.of(14, 0), java.time.LocalTime.of(15, 30)));
        card.properties().add(DateProperty.at("Monitoria", DAY, java.time.LocalTime.of(18, 0)));
        track.cards().add(card);

        List<CalendarEntry> all = CalendarBridge.entries(List.of(track), Set.of(), (t, c) -> true, DAY, DAY);

        assertEquals(java.time.LocalTime.of(15, 30), all.get(0).end());
        assertEquals(null, all.get(1).end());
    }

    @Test
    void aDateOverNightFillsEachDayWithItsOwnHours() {
        Track track = new Track("e", "Engenharia", "#4f8fea", "e");
        Card trip = new Card("a", "Viagem", "e/viagem.tex");
        trip.properties().add(DateProperty.at("Viagem", DAY, java.time.LocalTime.of(22, 0))
                .withEnd(1, java.time.LocalTime.of(9, 0)));
        track.cards().add(trip);
        List<CalendarEntry> all = CalendarBridge.entries(List.of(track), Set.of(), (t, c) -> true, DAY, DAY.plusDays(1));
        assertEquals(List.of("22:00-23:59:59.999999999", "00:00-09:00"), all.stream()
                .map(entry -> entry.startThatDay() + "-" + entry.endThatDay()).toList(), "the hours of each day");
    }
}
