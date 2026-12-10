package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.Card;
import io.github.luanfrombrazil.secondbrain.graph.Edge;
import io.github.luanfrombrazil.secondbrain.graph.view.data.Look;
import io.github.luanfrombrazil.secondbrain.track.Track;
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
        track.states().add(new io.github.luanfrombrazil.secondbrain.track.StateOption(
                "doing", "Em andamento", "#4f8fea", io.github.luanfrombrazil.secondbrain.track.StateOption.Category.IN_PROGRESS));
        track.types().add(new io.github.luanfrombrazil.secondbrain.card.CardType("course", "Disciplina", "book", List.of()));
        Card card = new Card("a", "Cálculo II", "t/calculo-ii.tex");
        card.setTypeId("course");
        var tasks = new io.github.luanfrombrazil.secondbrain.property.TasksProperty();
        tasks.tasks().add(new io.github.luanfrombrazil.secondbrain.property.TasksProperty.Task("Lista 1", false));
        tasks.tasks().add(new io.github.luanfrombrazil.secondbrain.property.TasksProperty.Task("Lista 2", true));
        card.properties().add(new io.github.luanfrombrazil.secondbrain.property.StateProperty("doing"));
        card.properties().add(tasks);
        card.properties().add(new io.github.luanfrombrazil.secondbrain.property.TextProperty("Professor", "Ana"));
        track.cards().add(card);

        var data = TrackGraphBridge.build(track, track.cards(), c -> "").cards().get("a");

        assertEquals(List.of(new io.github.luanfrombrazil.secondbrain.graph.view.data.CardData.Task("Lista 1", false),
                new io.github.luanfrombrazil.secondbrain.graph.view.data.CardData.Task("Lista 2", true)), data.tasks());
        assertEquals(1, data.tasksDone());
        // The state is the stripe and the type is the shape: the open card lists only the blocks of the screens.
        assertEquals(List.of(new io.github.luanfrombrazil.secondbrain.graph.view.data.CardData.Detail(
                "Ana", "Professor", "Propriedades", "document")), data.details());
    }

    @Test
    void theFreeTextShowsOnItsOwnWithoutNameOrHeading() {
        Track track = new Track("t", "T", "#fff", "t");
        Card card = new Card("a", "Cálculo II", "t/calculo-ii.tex");
        card.properties().add(new io.github.luanfrombrazil.secondbrain.property.TextProperty(CardEditorPane.TEXT, "Prova na sala 3"));
        track.cards().add(card);

        var data = TrackGraphBridge.build(track, track.cards(), c -> "").cards().get("a");

        assertEquals(List.of(new io.github.luanfrombrazil.secondbrain.graph.view.data.CardData.Detail(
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
        track.states().add(new io.github.luanfrombrazil.secondbrain.track.StateOption(
                "done", "Concluído", "#3a8f5c", io.github.luanfrombrazil.secondbrain.track.StateOption.Category.DONE));
        track.types().add(new io.github.luanfrombrazil.secondbrain.card.CardType("course", "Disciplina", "", List.of(),
                io.github.luanfrombrazil.secondbrain.card.CardShape.CONTAINER));
        track.types().add(new io.github.luanfrombrazil.secondbrain.card.CardType("idea", "Nota", "", List.of(),
                io.github.luanfrombrazil.secondbrain.card.CardShape.NOTE));
        Card course = new Card("a", "Cálculo II", "t/calculo-ii.tex");
        course.setTypeId("course");
        Card limits = new Card("b", "Limites", "t/calculo-ii/limites.tex");
        limits.properties().add(new io.github.luanfrombrazil.secondbrain.property.StateProperty("done"));
        Card derivatives = new Card("c", "Derivadas", "t/calculo-ii/derivadas.tex");
        derivatives.dependencies().add("b");
        course.innerCards().addAll(List.of(limits, derivatives));
        Card idea = new Card("d", "Ideia", "t/ideia.tex");
        idea.setTypeId("idea");
        idea.setNoteColor(io.github.luanfrombrazil.secondbrain.card.NoteColor.GREEN);
        idea.setTape(io.github.luanfrombrazil.secondbrain.card.NoteTape.ONE_CORNER, 2);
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
    void theCardsOwnShapeWinsOverItsTypeAndInnerCardsMakeAModule() {
        Track track = new Track("t", "T", "#fff", "t");
        track.types().add(new io.github.luanfrombrazil.secondbrain.card.CardType("task", "Atividade", "check", List.of())
                .withShape(io.github.luanfrombrazil.secondbrain.card.CardShape.TASK));
        Card own = new Card("a", "Ideia", "t/ideia.tex");
        own.setTypeId("task");
        own.setShape(io.github.luanfrombrazil.secondbrain.card.CardShape.NOTE);
        Card old = new Card("b", "Lista", "t/lista.tex");
        old.setTypeId("task");
        Card plain = new Card("c", "Solto", "t/solto.tex");
        Card module = new Card("d", "Cálculo", "t/calculo.tex");
        module.setShape(io.github.luanfrombrazil.secondbrain.card.CardShape.TOPIC);
        module.innerCards().add(new Card("e", "Limites", "t/limites.tex"));

        assertEquals(io.github.luanfrombrazil.secondbrain.card.CardShape.NOTE, TrackGraphBridge.shape(track, own));
        assertEquals(io.github.luanfrombrazil.secondbrain.card.CardShape.TASK, TrackGraphBridge.shape(track, old));
        assertEquals(io.github.luanfrombrazil.secondbrain.card.CardShape.TOPIC, TrackGraphBridge.shape(track, plain));
        assertEquals(io.github.luanfrombrazil.secondbrain.card.CardShape.CONTAINER, TrackGraphBridge.shape(track, module));
    }

    @Test
    void aDeckPutInTheGraphIsANodeWithDashedLinksToItsCards() {
        Track track = new Track("t", "T", "#fff", "t");
        Card derivadas = new Card("a", "Derivadas", "t/derivadas.tex");
        Card integrais = new Card("b", "Integrais", "t/integrais.tex");
        var deck = new TrackGraphBridge.PlacedDeck(TrackGraphBridge.DECK_NODE + "d", "Fórmulas",
                javafx.scene.paint.Color.web("#3574f0"), 3, 1, 2, 12, new double[]{40, 60}, List.of("a", "z"));
        TrackGraphBridge.View view = TrackGraphBridge.build(track, List.of(derivadas, integrais), c -> "",
                List.of(), List.of(deck));
        assertEquals(new io.github.luanfrombrazil.secondbrain.graph.Point(40, 60), view.graph().node("deck:d").fixed());
        assertEquals(new Look.Deck(3, 1, 2, 12), view.cards().get("deck:d").look());
        assertEquals(List.of(new Edge("deck:d", "a")), view.graph().links(),
                "a dashed link to the linked card of this graph only");
        assertEquals(List.of(), view.graph().connections(), "never a dependency");
    }
}
