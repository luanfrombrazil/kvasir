package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.filter.Filter;
import io.github.luanfrombrazil.kvasir.list.ListRow;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.ProgressProperty;
import io.github.luanfrombrazil.kvasir.property.SelectionProperty;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.property.TasksProperty;
import io.github.luanfrombrazil.kvasir.track.Selection;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SavedViewsTest {

    private final Track track = new Track("t", "T", "#fff", "t");

    SavedViewsTest() {
        track.states().add(new StateOption("todo", "Disponível", "#e7b53c", StateOption.Category.AVAILABLE));
        track.states().add(new StateOption("done", "Concluído", "#47b26b", StateOption.Category.DONE));
        track.selections().add(new Selection("term", "Semestre",
                List.of(new Selection.Option("1", "1º"), new Selection.Option("2", "2º"))));
    }

    private static final Filter.Group COURSES = new Filter.Group(Filter.Join.ALL, false,
            List.of(new Filter.Rule(FilterBridge.TYPE, Filter.Operator.IS, List.of("task"))));

    @Test
    void aModuleStartsWithOneViewAndSavesOthersApart() {
        SavedViews list = SavedViews.of(track, "list", "Lista");
        assertEquals("Lista", list.current().name());
        assertTrue(Filter.isEmpty(list.current().filter()));
        list.saveAs("Disciplinas");
        list.update(list.current().withFilter(COURSES).withOption("columns", List.of("state")));
        SavedViews read = SavedViews.of(track, "list", "Lista");
        assertEquals(List.of("Lista", "Disciplinas"), read.all().stream().map(SavedViews.View::name).toList());
        assertEquals("Disciplinas", read.current().name());
        assertEquals(COURSES, read.current().filter());
        assertEquals(List.of("state"), read.current().options().get("columns"));
        // The copy changes apart: the first view keeps no filter.
        assertTrue(Filter.isEmpty(read.all().getFirst().filter()));
        read.rename(read.current().id(), "Só disciplinas");
        assertTrue(read.delete(read.current().id()));
        assertFalse(read.delete(read.current().id()));
        assertEquals("Lista", SavedViews.of(track, "list", "Lista").current().name());
        // Each module keeps its own.
        assertEquals("Grafo", SavedViews.of(track, "graph", "Grafo").current().name());
    }

    @Test
    void theCardsGiveTheFilterTheirValues() {
        Card card = new Card("a", "Cálculo II", "t/a.tex");
        card.setShape(io.github.luanfrombrazil.kvasir.card.CardShape.TASK);
        card.properties().add(new StateProperty("todo"));
        card.properties().add(new SelectionProperty("term", "2"));
        card.properties().add(new ProgressProperty());
        TasksProperty tasks = new TasksProperty();
        tasks.tasks().add(new TasksProperty.Task("Lista 1", true));
        tasks.tasks().add(new TasksProperty.Task("Lista 2", false));
        card.properties().add(tasks);
        card.properties().add(DateProperty.onDay("Prova", LocalDate.now().plusDays(3)));
        var values = FilterBridge.values(track, card, java.util.Set.of());
        assertEquals(new Filter.Choice(Set.of("todo")), values.apply(FilterBridge.STATE));
        assertEquals(new Filter.Choice(Set.of("task")), values.apply(FilterBridge.TYPE));
        assertEquals(new Filter.Choice(Set.of("2")), values.apply(FilterBridge.SELECTION + "term"));
        assertEquals(new Filter.Number(50), values.apply(FilterBridge.PROGRESS));
        assertEquals(new Filter.Number(1), values.apply(FilterBridge.OPEN_TASKS));
        assertNull(values.apply(FilterBridge.WORKS));
        assertTrue(FilterBridge.accepts(COURSES, track, card, java.util.Set.of()));
        assertTrue(FilterBridge.accepts(new Filter.Group(Filter.Join.ALL, false, List.of(
                new Filter.Rule(FilterBridge.DATE, Filter.Operator.NEXT_DAYS, List.of("7")))), track, card, java.util.Set.of()));
        assertEquals(List.of("Título", "Estado", "Tipo", "Semestre", "Data", "Progresso", "Tarefas abertas", "Texto",
                "Bibliografia", "Vídeos", "Origem"), FilterBridge.fields(track).stream().map(f -> f.name()).toList());

        ListRow row = ListBridge.row(track, card);
        assertEquals("Disponível", row.cells().get(ListBridge.STATE).text());
        assertEquals("2º", row.cells().get(ListBridge.SELECTION + "term").text());
        assertEquals("1/2", row.cells().get(ListBridge.PROGRESS).text());
        assertEquals("1/2", row.cells().get(ListBridge.TASKS).text());
        assertTrue(row.cells().get(ListBridge.NEXT_DATE).text().startsWith("Prova · "));
        assertNull(row.cells().get(ListBridge.WORKS));
    }

    @Test
    void aRepeatingDateFallsInTheNextDaysWhenItComesBack() {
        Card card = new Card("a", "Cálculo II", "t/a.tex");
        card.properties().add(DateProperty.onDay("Aula", LocalDate.now().minusDays(26)).withRecurrence("FREQ=WEEKLY"));
        var nextWeek = new Filter.Group(Filter.Join.ALL, false, List.of(
                new Filter.Rule(FilterBridge.DATE, Filter.Operator.NEXT_DAYS, List.of("7"))));
        assertTrue(FilterBridge.accepts(nextWeek, track, card, java.util.Set.of()));
        Card ended = new Card("b", "Cálculo I", "t/b.tex");
        ended.properties().add(DateProperty.onDay("Aula", LocalDate.now().minusDays(26))
                .withRecurrence("FREQ=WEEKLY;COUNT=3"));
        assertFalse(FilterBridge.accepts(nextWeek, track, ended, java.util.Set.of()));
    }
}
