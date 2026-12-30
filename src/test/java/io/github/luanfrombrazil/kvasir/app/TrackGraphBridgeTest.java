package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TrackGraphBridgeTest {

    @Test
    void aMissingNoteOrADeletedStateLeavesTheCardInError() {
        Track track = new Track("t", "T", "#fff", "t");
        Card lost = new Card("a", "Sumiu", "t/sumiu.tex");
        track.cards().add(lost);
        java.util.Map<Card, String> none = new java.util.HashMap<>();
        assertEquals(true, TrackGraphBridge.build(track, track.cards(), none::get).cards().get("a").inError());
    }

    @Test
    void theExpandedCardListsTasksWithTheirMarksAndTheOtherProperties() {
        Track track = new Track("t", "T", "#fff", "t");
        track.states().add(new io.github.luanfrombrazil.kvasir.track.StateOption(
                "doing", "Em andamento", "#4f8fea", io.github.luanfrombrazil.kvasir.track.StateOption.Category.IN_PROGRESS));
        Card card = new Card("a", "Cálculo II", "t/calculo-ii.tex");
        var tasks = new io.github.luanfrombrazil.kvasir.property.TasksProperty();
        tasks.tasks().add(new io.github.luanfrombrazil.kvasir.property.TasksProperty.Task("Lista 1", false));
        tasks.tasks().add(new io.github.luanfrombrazil.kvasir.property.TasksProperty.Task("Lista 2", true));
        card.properties().add(new io.github.luanfrombrazil.kvasir.property.StateProperty("doing"));
        card.properties().add(tasks);
        card.properties().add(new io.github.luanfrombrazil.kvasir.property.TextProperty("Professor", "Ana"));
        track.cards().add(card);

        var data = TrackGraphBridge.build(track, track.cards(), c -> "").cards().get("a");

        assertEquals(List.of(new io.github.luanfrombrazil.kvasir.graph.view.data.CardData.Task("Lista 1", false),
                new io.github.luanfrombrazil.kvasir.graph.view.data.CardData.Task("Lista 2", true)), data.tasks());
        assertEquals(1, data.tasksDone());
        // The state is the stripe and the type is the shape: the open card lists only the blocks of the screens.
        assertEquals(List.of(new io.github.luanfrombrazil.kvasir.graph.view.data.CardData.Detail(
                "Ana", "Professor", "Propriedades", "document")), data.details());
    }

    @Test
    void aRepeatingDateCountsOnTheDayItComesNext() {
        java.time.LocalDate today = java.time.LocalDate.now();
        Card card = new Card("a", "Cálculo II", "t/calculo-ii.tex");
        // A class every week since a month ago, and an exam that has passed.
        card.properties().add(io.github.luanfrombrazil.kvasir.property.DateProperty.onDay("Aula", today.minusDays(28))
                .withRecurrence("FREQ=WEEKLY"));
        card.properties().add(io.github.luanfrombrazil.kvasir.property.DateProperty.onDay("Prova", today.minusDays(3)));

        assertEquals(today, TrackGraphBridge.next(card, today).day());
        assertEquals(today, TrackGraphBridge.due(card));
        assertEquals("Aula · " + String.format("%02d/%02d", today.getDayOfMonth(), today.getMonthValue()),
                TrackGraphBridge.nextDate(card));
        Track track = new Track("t", "T", "#fff", "t");
        assertEquals(today, ListBridge.row(track, card).cells().get(ListBridge.NEXT_DATE).order());

        Card ended = new Card("b", "Física", "t/fisica.tex");
        ended.properties().add(io.github.luanfrombrazil.kvasir.property.DateProperty.onDay("Aula", today.minusDays(28))
                .withRecurrence("FREQ=WEEKLY;COUNT=3"));
        assertEquals(null, TrackGraphBridge.next(ended, today));
        assertEquals(today.minusDays(14), TrackGraphBridge.due(ended), "the last time it happened");
    }

    @Test
    void theFreeTextShowsOnItsOwnWithoutNameOrHeading() {
        Track track = new Track("t", "T", "#fff", "t");
        Card card = new Card("a", "Cálculo II", "t/calculo-ii.tex");
        card.properties().add(new io.github.luanfrombrazil.kvasir.property.TextProperty(CardEditorPane.TEXT, "Prova na sala 3"));
        track.cards().add(card);

        var data = TrackGraphBridge.build(track, track.cards(), c -> "").cards().get("a");

        assertEquals(List.of(new io.github.luanfrombrazil.kvasir.graph.view.data.CardData.Detail(
                "Prova na sala 3", null, null, null)), data.details());
    }

    @Test
    void aNoteCommandBecomesALinkToTheCardWithThatFileName() {
        Track track = new Track("t", "T", "#fff", "t");
        Card calculus = new Card("a", "Cálculo I", "t/calculo-i.tex");
        Card statistics = new Card("b", "Estatística", "t/estatistica.tex");
        track.cards().addAll(List.of(calculus, statistics));
        Map<Card, String> notes = Map.of(
                calculus, "Ver \\nota{estatistica}{Estatística} e \\nota{nao-existe}{x} e \\nota{calculo-i}{eu}.",
                statistics, "");

        TrackGraphBridge.View view = TrackGraphBridge.build(track, track.cards(), notes::get);

        assertEquals(List.of(new Edge("a", "b")), view.graph().links());
    }

    @Test
    void theTypeShapeReachesTheGraphWithWhatOnlyThatShapeShows() {
        Track track = new Track("t", "T", "#fff", "t");
        track.states().add(new io.github.luanfrombrazil.kvasir.track.StateOption(
                "done", "Concluído", "#3a8f5c", io.github.luanfrombrazil.kvasir.track.StateOption.Category.DONE));
        Card course = new Card("a", "Cálculo II", "t/calculo-ii.tex");
        course.setShape(io.github.luanfrombrazil.kvasir.card.CardShape.CONTAINER);
        Card limits = new Card("b", "Limites", "t/calculo-ii/limites.tex");
        limits.properties().add(new io.github.luanfrombrazil.kvasir.property.StateProperty("done"));
        Card derivatives = new Card("c", "Derivadas", "t/calculo-ii/derivadas.tex");
        derivatives.dependencies().add("b");
        course.innerCards().addAll(List.of(limits, derivatives));
        Card idea = new Card("d", "Ideia", "t/ideia.tex");
        idea.setShape(io.github.luanfrombrazil.kvasir.card.CardShape.NOTE);
        idea.setNoteColor(io.github.luanfrombrazil.kvasir.card.NoteColor.GREEN);
        idea.setTape(io.github.luanfrombrazil.kvasir.card.NoteTape.ONE_CORNER, 2);
        track.cards().addAll(List.of(course, idea));

        var cards = TrackGraphBridge.build(track, track.cards(), c -> "").cards();

        var binder = (Look.Container) cards.get("a").look();
        assertEquals(1, binder.done());
        assertEquals(2, binder.total());
        assertEquals(List.of(0, 1), binder.preview().stream().map(Look.Dot::column).toList());
        var note = (Look.Note) cards.get("d").look();
        assertEquals(Look.Tape.ONE_CORNER, note.tape());
        assertEquals(javafx.scene.paint.Color.web("#7FC890"), note.color());
    }

    @Test
    void aFinishedModulePreviewsTheLastCardOfTheChain() {
        Track track = new Track("t", "T", "#fff", "t");
        track.states().add(new io.github.luanfrombrazil.kvasir.track.StateOption(
                "done", "Concluído", "#3a8f5c", io.github.luanfrombrazil.kvasir.track.StateOption.Category.DONE));
        Card course = new Card("a", "Cálculo II", "t/calculo-ii.tex");
        Card limits = new Card("b", "Limites", "t/calculo-ii/limites.tex");
        Card derivatives = new Card("c", "Derivadas", "t/calculo-ii/derivadas.tex");
        Card integrals = new Card("d", "Integrais", "t/calculo-ii/integrais.tex");
        derivatives.dependencies().add("b");
        integrals.dependencies().add("c");
        // In the file the last one of the chain comes first.
        for (Card c : List.of(integrals, limits, derivatives)) {
            c.properties().add(new io.github.luanfrombrazil.kvasir.property.StateProperty("done"));
            course.innerCards().add(c);
        }
        track.cards().add(course);

        var binder = (Look.Container) TrackGraphBridge.build(track, track.cards(), c -> "").cards().get("a").look();

        assertEquals(List.of("Integrais"), binder.preview().stream().filter(Look.Dot::current).map(Look.Dot::title).toList());
    }

    @Test
    void aTopicWithAStateAndNoTasksHasTheCheck() {
        Track track = new Track("t", "T", "#fff", "t");
        track.states().add(new io.github.luanfrombrazil.kvasir.track.StateOption(
                "done", "Concluído", "#3a8f5c", io.github.luanfrombrazil.kvasir.track.StateOption.Category.DONE));
        Card plain = new Card("a", "Limites", "t/limites.tex");
        plain.properties().add(new io.github.luanfrombrazil.kvasir.property.StateProperty("done"));
        Card withTasks = new Card("b", "Derivadas", "t/derivadas.tex");
        withTasks.properties().add(new io.github.luanfrombrazil.kvasir.property.StateProperty("done"));
        var tasks = new io.github.luanfrombrazil.kvasir.property.TasksProperty();
        tasks.tasks().add(new io.github.luanfrombrazil.kvasir.property.TasksProperty.Task("Ler", true));
        withTasks.properties().add(tasks);
        Card stateless = new Card("c", "Ideia", "t/ideia.tex");
        track.cards().addAll(List.of(plain, withTasks, stateless));

        var cards = TrackGraphBridge.build(track, track.cards(), c -> "").cards();

        assertEquals(new Look.Topic(true), cards.get("a").look());
        assertEquals(Look.TOPIC, cards.get("b").look(), "the tasks finish it");
        assertEquals(Look.TOPIC, cards.get("c").look(), "with no state there is nothing to finish");
    }

    @Test
    void aModuleNotStartedPreviewsTheStartOfTheChain() {
        Track track = new Track("t", "T", "#fff", "t");
        track.states().add(new io.github.luanfrombrazil.kvasir.track.StateOption(
                "blocked", "Bloqueado", "#e5484d", io.github.luanfrombrazil.kvasir.track.StateOption.Category.BLOCKED));
        Card course = new Card("a", "EDOs", "t/edos.tex");
        Card first = new Card("b", "Primeira ordem", "t/edos/primeira.tex");
        Card second = new Card("c", "Segunda ordem", "t/edos/segunda.tex");
        Card series = new Card("d", "Séries", "t/edos/series.tex");
        second.dependencies().add("b");
        series.dependencies().add("c");
        // Every one waits, as inside a blocked Módulo, and the middle of the chain comes first in the file.
        for (Card c : List.of(second, series, first)) {
            c.properties().add(new io.github.luanfrombrazil.kvasir.property.StateProperty("blocked"));
            course.innerCards().add(c);
        }
        track.cards().add(course);

        var binder = (Look.Container) TrackGraphBridge.build(track, track.cards(), c -> "").cards().get("a").look();

        assertEquals(List.of("Primeira ordem"), binder.preview().stream().filter(Look.Dot::current).map(Look.Dot::title).toList());
    }

    @Test
    void theCardsOwnTypeCountsAndInnerCardsMakeAModule() {
        Track track = new Track("t", "T", "#fff", "t");
        Card own = new Card("a", "Ideia", "t/ideia.tex");
        own.setShape(io.github.luanfrombrazil.kvasir.card.CardShape.NOTE);
        Card old = new Card("b", "Lista", "t/lista.tex");
        old.setShape(io.github.luanfrombrazil.kvasir.card.CardShape.TASK);
        Card plain = new Card("c", "Solto", "t/solto.tex");
        Card module = new Card("d", "Cálculo", "t/calculo.tex");
        module.setShape(io.github.luanfrombrazil.kvasir.card.CardShape.TOPIC);
        module.innerCards().add(new Card("e", "Limites", "t/limites.tex"));

        assertEquals(io.github.luanfrombrazil.kvasir.card.CardShape.NOTE, TrackGraphBridge.shape(track, own));
        assertEquals(io.github.luanfrombrazil.kvasir.card.CardShape.TASK, TrackGraphBridge.shape(track, old));
        assertEquals(io.github.luanfrombrazil.kvasir.card.CardShape.TOPIC, TrackGraphBridge.shape(track, plain));
        assertEquals(io.github.luanfrombrazil.kvasir.card.CardShape.CONTAINER, TrackGraphBridge.shape(track, module));
    }

    @Test
    void aDeckPutInTheGraphIsANodeWithDashedLinksToItsCards() {
        Track track = new Track("t", "T", "#fff", "t");
        Card derivadas = new Card("a", "Derivadas", "t/derivadas.tex");
        Card integrais = new Card("b", "Integrais", "t/integrais.tex");
        var deck = new TrackGraphBridge.PlacedDeck(TrackGraphBridge.DECK_NODE + "d", "Fórmulas",
                javafx.scene.paint.Color.web("#3574f0"), 3, 1, 2, 12, new double[]{40, 60}, List.of("a", "z"));
        TrackGraphBridge.View view = TrackGraphBridge.build(track, List.of(derivadas, integrais), c -> "",
                List.of(), List.of(deck), TrackGraphBridge.Context.NONE);
        assertEquals(new io.github.luanfrombrazil.kvasir.graph.Point(40, 60), view.graph().node("deck:d").fixed());
        assertEquals(new Look.Deck(3, 1, 2, 12), view.cards().get("deck:d").look());
        assertEquals(List.of(new Edge("deck:d", "a")), view.graph().links(),
                "a dashed link to the linked card of this graph only");
        assertEquals(List.of(), view.graph().connections(), "never a dependency");
    }
}
