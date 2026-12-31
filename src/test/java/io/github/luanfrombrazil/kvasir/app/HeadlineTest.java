package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.graph.view.data.Headline;
import io.github.luanfrombrazil.kvasir.property.BibliographyProperty;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.TasksProperty;
import io.github.luanfrombrazil.kvasir.property.VideosProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** What a card without tasks shows under its title: date, then video, then bibliography; else nothing. */
class HeadlineTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 6);

    @Test
    void aDateWithinAWeekComesFirst() {
        Card card = card();
        card.properties().add(video());
        card.properties().add(DateProperty.onDay("Prova", TODAY.plusDays(3)));
        assertEquals(new Headline("calendar", "Prova · 09/12", "em 3 dias", false), TrackGraphBridge.headline(card, false, TODAY));
        card.properties().add(DateProperty.onDay("Entrega", TODAY.plusDays(1)));
        assertEquals("amanhã", TrackGraphBridge.headline(card, false, TODAY).detail());
    }

    @Test
    void aDateFartherThanAWeekGivesWayToTheVideo() {
        Card card = card();
        card.properties().add(DateProperty.onDay("Prova", TODAY.plusDays(8)));
        card.properties().add(video());
        assertEquals(new Headline("play", "Regra da cadeia", "Canal de Matemática", false),
                TrackGraphBridge.headline(card, false, TODAY));
    }

    @Test
    void aLateDateShowsUntilTheCardIsDone() {
        Card card = card();
        card.properties().add(DateProperty.onDay("Entrega", TODAY.minusDays(2)));
        assertEquals(new Headline("calendar", "Entrega · 04/12", "atrasada há 2 dias", true),
                TrackGraphBridge.headline(card, false, TODAY));
        assertNull(TrackGraphBridge.headline(card, true, TODAY));
    }

    @Test
    void aRepeatingDateShowsTheTimeItComesNext() {
        Card card = card();
        card.properties().add(DateProperty.onDay("Aula", TODAY.minusDays(26)).withRecurrence("FREQ=WEEKLY"));
        assertEquals(new Headline("calendar", "Aula · 08/12", "em 2 dias", false),
                TrackGraphBridge.headline(card, false, TODAY));
        Card ended = card();
        ended.properties().add(DateProperty.onDay("Aula", TODAY.minusDays(26)).withRecurrence("FREQ=WEEKLY;COUNT=3"));
        assertEquals(new Headline("calendar", "Aula · 24/11", "atrasada há 12 dias", true),
                TrackGraphBridge.headline(ended, false, TODAY));
    }

    @Test
    void aDateGoingOnShowsWhileTheCardIsNotDone() {
        Card card = card();
        card.properties().add(new DateProperty("u", "Semestre", "", TODAY.minusDays(30).atStartOfDay(),
                TODAY.plusDays(60).atStartOfDay(), true, null, null, DateProperty.CONFIRMED, null, 0));
        assertEquals(new Headline("calendar", "Semestre · 06/11 – 04/02", "em andamento", false),
                TrackGraphBridge.headline(card, false, TODAY));
        assertNull(TrackGraphBridge.headline(card, true, TODAY));
    }

    @Test
    void theBibliographyShowsTheFirstAuthorAndYearAndHowManyMore() {
        Card card = card();
        BibliographyProperty books = new BibliographyProperty();
        books.works().add(new BibliographyProperty.Work("Livros/Stewart - Cálculo 2016.pdf", "Cálculo",
                "Stewart, James and Clegg, Daniel", false));
        books.works().add(new BibliographyProperty.Work("Livros/Guidorizzi.pdf", "Um curso de cálculo", null, false));
        books.works().add(new BibliographyProperty.Work("Livros/Apostol.pdf", "Calculus", "Tom Apostol", false));
        card.properties().add(books);
        assertEquals(new Headline("book", "Stewart, 2016", "+2", false), TrackGraphBridge.headline(card, false, TODAY));
    }

    @Test
    void withNothingOfThatTheCardIsThinAndTasksKeepTheBar() {
        Track track = new Track("t", "T", "#fff", "t");
        Card empty = card();
        track.cards().add(empty);
        Card withTasks = new Card("b", "Com tarefas", "t/b.tex");
        TasksProperty tasks = new TasksProperty();
        tasks.tasks().add(new TasksProperty.Task("Lista 1", false));
        withTasks.properties().add(tasks);
        withTasks.properties().add(video());
        track.cards().add(withTasks);
        var cards = TrackGraphBridge.build(track, track.cards(), c -> "").cards();
        assertNull(cards.get("a").headline());
        assertNull(cards.get("b").headline());
    }

    @Test
    void theReferenceFallsBackToTheTitle() {
        assertEquals("Um curso de cálculo", TrackGraphBridge.reference(
                new BibliographyProperty.Work("Livros/Guidorizzi.pdf", "Um curso de cálculo", null, false)));
        assertEquals("Apostol", TrackGraphBridge.reference(
                new BibliographyProperty.Work("Livros/Apostol.pdf", "Calculus", "Tom Apostol", false)));
    }

    private static Card card() {
        return new Card("a", "Derivadas", "t/a.tex");
    }

    private static VideosProperty video() {
        VideosProperty videos = new VideosProperty();
        videos.videos().add(new VideosProperty.Video("https://youtu.be/a", "Regra da cadeia", "Canal de Matemática",
                "2021-03-12", null));
        return videos;
    }
}
