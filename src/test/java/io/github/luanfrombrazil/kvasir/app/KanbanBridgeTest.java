package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.kanban.KanbanCard;
import io.github.luanfrombrazil.kvasir.kanban.KanbanColumn;
import io.github.luanfrombrazil.kvasir.property.SelectionProperty;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.track.Selection;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KanbanBridgeTest {

    private final Track track = new Track("t", "T", "#fff", "t");

    KanbanBridgeTest() {
        track.states().add(new StateOption("todo", "Disponível", "#e7b53c", StateOption.Category.AVAILABLE));
        track.states().add(new StateOption("done", "Concluído", "#47b26b", StateOption.Category.DONE));
        track.selections().add(new Selection("term", "Semestre",
                List.of(new Selection.Option("1", "1º"), new Selection.Option("2", "2º"))));
    }

    private Card card(String id, String title, String state) {
        Card card = new Card(id, title, "t/" + id + ".tex");
        if (state != null) {
            card.properties().add(new StateProperty(state));
        }
        track.cards().add(card);
        return card;
    }

    private static List<String> names(List<KanbanColumn> columns) {
        return columns.stream().map(KanbanColumn::name).toList();
    }

    private static List<String> titles(KanbanColumn column) {
        return column.cards().stream().map(KanbanCard::title).toList();
    }

    @Test
    void oneColumnPerStateInTheUsersOrderAndSemValorForTheRest() {
        card("a", "Estatística", "todo");
        card("b", "Cálculo I", "todo");
        card("c", "Física", "done");
        card("d", "Sem estado", null);
        card("e", "Estado apagado", "gone");

        List<KanbanColumn> columns = KanbanBridge.build(track, track.cards(), KanbanBridge.Grouping.STATE,
                KanbanBridge.Sort.TITLE, false, c -> "");

        assertEquals(List.of("Disponível", "Concluído", "Sem valor"), names(columns));
        assertEquals(List.of("Cálculo I", "Estatística"), titles(columns.get(0)));
        assertEquals(List.of("Física"), titles(columns.get(1)));
        assertEquals(List.of("Estado apagado", "Sem estado"), titles(columns.get(2)));
    }

    @Test
    void groupsByAnotherSelectionOrByTypeAndSortsDescending() {
        card("a", "Álgebra", "todo").properties().add(new SelectionProperty("term", "2"));
        card("b", "Cálculo", "todo").properties().add(new SelectionProperty("term", "2"));
        card("c", "Desenho", "todo").setShape(io.github.luanfrombrazil.kvasir.card.CardShape.TASK);

        List<KanbanColumn> bySelection = KanbanBridge.build(track, track.cards(),
                KanbanBridge.Grouping.fromKey("selection:term", track), KanbanBridge.Sort.TITLE, true, c -> "");
        assertEquals(List.of("1º", "2º", "Sem valor"), names(bySelection));

        assertEquals(List.of("Cálculo", "Álgebra"), titles(bySelection.get(1)));

        List<KanbanColumn> byType = KanbanBridge.build(track, track.cards(),
                KanbanBridge.Grouping.TYPE, KanbanBridge.Sort.TITLE, false, c -> "");
        assertEquals(List.of("Módulo", "Assunto", "Atividade", "Nota", "Vídeo", "Projeto"), names(byType));
        assertEquals(List.of("Desenho"), titles(byType.get(2)));
    }

    @Test
    void semValorIsHiddenWhenEveryCardHasAValue() {
        card("a", "Estatística", "todo");
        card("b", "Física", "done");

        List<KanbanColumn> columns = KanbanBridge.build(track, track.cards(), KanbanBridge.Grouping.STATE,
                KanbanBridge.Sort.TITLE, false, c -> "");

        assertEquals(List.of("Disponível", "Concluído"), names(columns));
    }

    @Test
    void anUnknownOrDeletedGroupingFallsBackToTheState() {
        assertEquals(KanbanBridge.Grouping.STATE, KanbanBridge.Grouping.fromKey("selection:gone", track));
        assertEquals(KanbanBridge.Grouping.STATE, KanbanBridge.Grouping.fromKey(null, track));
        assertEquals("selection:term", KanbanBridge.Grouping.fromKey("selection:term", track).key());
    }

    @Test
    void aRepetitionThatEndedShowsItsLastTime() {
        java.time.LocalDate today = java.time.LocalDate.of(2026, 12, 6);
        Card card = card("a", "Cálculo I", "todo");
        card.properties().add(io.github.luanfrombrazil.kvasir.property.DateProperty.onDay("Aula", today.minusDays(26))
                .withRecurrence("FREQ=WEEKLY;COUNT=3"));
        assertEquals("Aula · 24/11", KanbanBridge.nextDate(card, today));
        card.properties().add(new io.github.luanfrombrazil.kvasir.property.DateProperty("p", "Semestre", "",
                today.minusDays(60).atStartOfDay(), today.minusDays(1).atStartOfDay(), true, null, null,
                io.github.luanfrombrazil.kvasir.property.DateProperty.CONFIRMED, null, 0));
        assertEquals("Semestre · 07/10", KanbanBridge.nextDate(card, today));
    }
}
