package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.Card;

import io.github.luanfrombrazil.secondbrain.list.CardListView;
import io.github.luanfrombrazil.secondbrain.list.ListRow;
import io.github.luanfrombrazil.secondbrain.property.BibliographyProperty;
import io.github.luanfrombrazil.secondbrain.property.DateProperty;
import io.github.luanfrombrazil.secondbrain.property.ProgressProperty;
import io.github.luanfrombrazil.secondbrain.property.SelectionProperty;
import io.github.luanfrombrazil.secondbrain.property.StateProperty;
import io.github.luanfrombrazil.secondbrain.property.TasksProperty;
import io.github.luanfrombrazil.secondbrain.property.TextProperty;
import io.github.luanfrombrazil.secondbrain.property.VideosProperty;
import io.github.luanfrombrazil.secondbrain.track.Selection;
import io.github.luanfrombrazil.secondbrain.track.Track;
import javafx.scene.paint.Color;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Turns the cards of a level into the lines of the Lista; the list never sees a Card. */
final class ListBridge {

    static final String STATE = "state";
    static final String TYPE = "type";
    static final String SELECTION = "selection:";
    static final String NEXT_DATE = "next-date";
    static final String PROGRESS = "progress";
    static final String TASKS = "tasks";
    static final String WORKS = "works";
    static final String VIDEOS = "videos";
    static final String TEXT = "text";

    /** What a new list shows, besides the title. */
    static final List<String> DEFAULT_COLUMNS = List.of(TYPE, STATE, PROGRESS, NEXT_DATE);

    private ListBridge() {
    }

    /** Every column the track offers, in the order the chooser lists them. */
    static List<CardListView.Column> columns(Track track) {
        List<CardListView.Column> columns = new ArrayList<>();
        columns.add(new CardListView.Column(TYPE, "Tipo"));
        columns.add(new CardListView.Column(STATE, "Estado"));
        for (Selection selection : track.selections()) {
            columns.add(new CardListView.Column(SELECTION + selection.id(), selection.name()));
        }
        columns.add(new CardListView.Column(PROGRESS, "Progresso"));
        columns.add(new CardListView.Column(NEXT_DATE, "Próxima data"));
        columns.add(new CardListView.Column(TASKS, "Tarefas"));
        columns.add(new CardListView.Column(WORKS, "Bibliografia"));
        columns.add(new CardListView.Column(VIDEOS, "Vídeos"));
        columns.add(new CardListView.Column(TEXT, "Texto"));
        return columns;
    }

    static List<ListRow> rows(Track track, List<Card> cards) {
        return cards.stream().map(card -> row(track, card)).toList();
    }

    static ListRow row(Track track, Card card) {
        Map<String, ListRow.Cell> cells = new HashMap<>();
        card.property(StateProperty.class).flatMap(state -> track.option(state.optionId())).ifPresent(option ->
                cells.put(STATE, new ListRow.Cell(option.name(), track.states().indexOf(option), Color.web(option.color()))));
        var type = TrackGraphBridge.shape(track, card);
        cells.put(TYPE, new ListRow.Cell(type.title(), MainView.TYPE_SHAPES.indexOf(type), null).withIcon(type.icon()));
        for (Selection selection : track.selections()) {
            card.properties().stream().filter(SelectionProperty.class::isInstance).map(SelectionProperty.class::cast)
                    .filter(p -> p.selectionId().equals(selection.id())).findFirst()
                    .flatMap(p -> selection.options().stream().filter(o -> o.id().equals(p.optionId())).findFirst())
                    .ifPresent(option -> cells.put(SELECTION + selection.id(),
                            new ListRow.Cell(option.name(), selection.options().indexOf(option), null)));
        }
        LocalDate today = LocalDate.now();
        card.properties().stream().filter(DateProperty.class::isInstance).map(DateProperty.class::cast)
                .filter(date -> !date.day().isBefore(today))
                .min(java.util.Comparator.comparing(DateProperty::day))
                .ifPresent(date -> cells.put(NEXT_DATE, new ListRow.Cell(TrackGraphBridge.nextDate(card), date.day(), null)
                        .withIcon("calendar")));
        var tasks = card.property(TasksProperty.class);
        if (card.property(ProgressProperty.class).isPresent()) {
            double progress = TrackGraphBridge.progress(track, card,
                    tasks.map(t -> t.tasks().size()).orElse(0), tasks.map(TasksProperty::doneCount).orElse(0));
            int all = tasks.map(t -> t.tasks().size()).orElse(0) + card.innerCards().size();
            if (all > 0) {
                cells.put(PROGRESS, new ListRow.Cell(Math.round(progress * all) + "/" + all,
                        (int) Math.round(progress * 100), null).withProgress(progress));
            }
        }
        tasks.filter(t -> !t.tasks().isEmpty()).ifPresent(t -> cells.put(TASKS,
                new ListRow.Cell(t.doneCount() + "/" + t.tasks().size(), t.tasks().size() - t.doneCount(), null)));
        card.property(BibliographyProperty.class).ifPresent(b -> cells.put(WORKS,
                new ListRow.Cell(String.valueOf(b.works().size()), b.works().size(), null)));
        card.property(VideosProperty.class).ifPresent(v -> cells.put(VIDEOS,
                new ListRow.Cell(String.valueOf(v.videos().size()), v.videos().size(), null)));
        card.properties().stream().filter(TextProperty.class::isInstance).map(p -> ((TextProperty) p).value())
                .filter(v -> v != null && !v.isBlank()).findFirst()
                .ifPresent(text -> cells.put(TEXT, new ListRow.Cell(text.lines().findFirst().orElse(text))));
        return new ListRow(card.id(), card.title(), cells);
    }
}
