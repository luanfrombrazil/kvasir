package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarSettings;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.kanban.KanbanCard;
import io.github.luanfrombrazil.kvasir.kanban.KanbanColumn;
import io.github.luanfrombrazil.kvasir.property.ProgressProperty;
import io.github.luanfrombrazil.kvasir.property.SelectionProperty;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.property.TasksProperty;
import io.github.luanfrombrazil.kvasir.track.Selection;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.scene.paint.Color;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/** Turns one level of a track into the columns of the board. The board never sees a Card. */
final class KanbanBridge {

    /** Selections have no colors of their own; their columns take the first ones of the tracks, in order. */
    private static final List<Color> SELECTION_COLORS = Vault.TRACK_COLORS.stream().limit(6).map(Color::web).toList();
    static final String NO_VALUE_NAME = "Sem valor";

    /** What the board is grouped by: the state, the type, or one of the track's selections. */
    record Grouping(Kind kind, String selectionId) {

        enum Kind { STATE, TYPE, SELECTION }

        static final Grouping STATE = new Grouping(Kind.STATE, null);
        static final Grouping TYPE = new Grouping(Kind.TYPE, null);

        static Grouping selection(String id) {
            return new Grouping(Kind.SELECTION, id);
        }

        /** How it is saved in the settings. */
        String key() {
            return kind == Kind.SELECTION ? "selection:" + selectionId : kind.name().toLowerCase(Locale.ROOT);
        }

        /** The saved grouping, or the state when it is unknown or its selection was deleted. */
        static Grouping fromKey(String key, Track track) {
            if ("type".equals(key)) {
                return TYPE;
            }
            if (key != null && key.startsWith("selection:")) {
                String id = key.substring("selection:".length());
                if (track.selections().stream().anyMatch(s -> s.id().equals(id))) {
                    return selection(id);
                }
            }
            return STATE;
        }

        String name(Track track) {
            return switch (kind) {
                case STATE -> "Estado";
                case TYPE -> "Tipo";
                case SELECTION -> track.selections().stream().filter(s -> s.id().equals(selectionId))
                        .map(Selection::name).findFirst().orElse("Seleção apagada");
            };
        }
    }

    /** The order of the cards inside each column (only the board has it, 2.3). */
    enum Sort {
        TITLE("Título"), PROGRESS("Progresso"), TYPE("Tipo");

        private final String label;

        Sort(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private KanbanBridge() {
    }

    static List<KanbanColumn> build(Track track, List<Card> level, Grouping grouping, Sort sort, boolean descending,
                                    Function<Card, String> noteText) {
        Map<String, List<Card>> byValue = new LinkedHashMap<>();
        List<KanbanColumn> empty = columns(track, grouping);
        empty.forEach(column -> byValue.put(column.id(), new ArrayList<>()));
        for (Card card : level) {
            String value = valueOf(track, card, grouping);
            byValue.get(byValue.containsKey(value) ? value : null).add(card);
        }
        Comparator<Card> order = comparator(track, sort);
        if (descending) {
            order = order.reversed();
        }
        List<KanbanColumn> columns = new ArrayList<>();
        for (KanbanColumn column : empty) {
            List<KanbanCard> cards = byValue.get(column.id()).stream().sorted(order)
                    .map(card -> card(track, card, noteText)).toList();
            if (column.id() == null && cards.isEmpty()) {
                continue; // "Sem valor" only shows when some card has no value
            }
            columns.add(new KanbanColumn(column.id(), column.name(), column.color(), cards));
        }
        return columns;
    }

    /** One column per option, in the user's order, then "Sem valor" for the cards without one (dropped later when empty). */
    private static List<KanbanColumn> columns(Track track, Grouping grouping) {
        List<KanbanColumn> columns = new ArrayList<>();
        switch (grouping.kind()) {
            case STATE -> track.states().forEach(option ->
                    columns.add(new KanbanColumn(option.id(), option.name(), Color.web(option.color()), List.of())));
            case TYPE -> {
                // Every card has a type (D-117), so there is no "Sem valor" column.
                for (CardShape shape : MainView.TYPE_SHAPES) {
                    columns.add(new KanbanColumn(shape.key(), shape.title(), Palette.KIND, List.of()));
                }
                return columns;
            }
            case SELECTION -> track.selections().stream().filter(s -> s.id().equals(grouping.selectionId()))
                    .findFirst().ifPresent(selection -> {
                        for (int i = 0; i < selection.options().size(); i++) {
                            Selection.Option option = selection.options().get(i);
                            columns.add(new KanbanColumn(option.id(), option.name(),
                                    SELECTION_COLORS.get(i % SELECTION_COLORS.size()), List.of()));
                        }
                    });
        }
        columns.add(new KanbanColumn(null, NO_VALUE_NAME, Palette.NO_STATE, List.of()));
        return columns;
    }

    /** The card's option for the grouping, or null when it has none. */
    static String valueOf(Track track, Card card, Grouping grouping) {
        return switch (grouping.kind()) {
            case STATE -> card.property(StateProperty.class).map(StateProperty::optionId).orElse(null);
            case TYPE -> TrackGraphBridge.shape(track, card).key();
            case SELECTION -> card.properties().stream()
                    .filter(p -> p instanceof SelectionProperty s && s.selectionId().equals(grouping.selectionId()))
                    .map(p -> ((SelectionProperty) p).optionId()).findFirst().orElse(null);
        };
    }

    private static Comparator<Card> comparator(Track track, Sort sort) {
        Collator collator = Collator.getInstance(Locale.of("pt", "BR"));
        collator.setStrength(Collator.PRIMARY);
        Comparator<Card> byTitle = Comparator.comparing(Card::title, collator);
        return switch (sort) {
            case TITLE -> byTitle;
            case PROGRESS -> Comparator.<Card>comparingDouble(card -> progress(track, card)).thenComparing(byTitle);
            case TYPE -> Comparator.comparing((Card card) -> typeName(track, card), collator).thenComparing(byTitle);
        };
    }

    private static KanbanCard card(Track track, Card card, Function<Card, String> noteText) {
        int total = card.property(TasksProperty.class).map(p -> p.tasks().size()).orElse(0);
        int done = card.property(TasksProperty.class).map(TasksProperty::doneCount).orElse(0);
        return new KanbanCard(card.id(), card.title(), TrackGraphBridge.color(track, card), typeName(track, card),
                TrackGraphBridge.progress(track, card, total, done), card.property(ProgressProperty.class).isPresent(),
                done, total, TrackGraphBridge.inError(track, card, noteText), nextDate(card, CalendarSettings.today()),
                TrackGraphBridge.shape(track, card) == io.github.luanfrombrazil.kvasir.card.CardShape.CONTAINER,
                io.github.luanfrombrazil.kvasir.card.CardShape.icon(TrackGraphBridge.shape(track, card)));
    }

    /** The first date from today on, or the latest one when all have passed: "Prova 1 · 28/11". */
    static String nextDate(Card card, java.time.LocalDate today) {
        List<io.github.luanfrombrazil.kvasir.property.DateProperty> dates = card.properties().stream()
                .filter(io.github.luanfrombrazil.kvasir.property.DateProperty.class::isInstance)
                .map(io.github.luanfrombrazil.kvasir.property.DateProperty.class::cast)
                .toList();
        if (dates.isEmpty()) {
            return "";
        }
        java.time.LocalDate best = null;
        String name = "";
        for (var date : dates) {
            List<java.time.LocalDate> next = io.github.luanfrombrazil.kvasir.property.Recurrence
                    .startsTouching(date, today, today.plusYears(2));
            java.time.LocalDate day = next.isEmpty() ? null : next.getFirst();
            if (day != null && (best == null || day.isBefore(best))) {
                best = day;
                name = date.name();
            }
        }
        if (best == null) {
            // All have passed: the one that ended last, and of a repetition that ended, its last time.
            java.time.LocalDate bestEnd = null;
            for (var date : dates) {
                List<java.time.LocalDate> past = io.github.luanfrombrazil.kvasir.property.Recurrence
                        .startsTouching(date, date.day(), today);
                java.time.LocalDate day = past.isEmpty() ? date.day() : past.getLast();
                java.time.LocalDate end = day.plusDays(java.time.temporal.ChronoUnit.DAYS.between(date.day(), date.lastDay()));
                if (bestEnd == null || end.isAfter(bestEnd)) {
                    best = day;
                    bestEnd = end;
                    name = date.name();
                }
            }
        }
        String day = best.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM"));
        return name == null || name.isBlank() ? day : name + " · " + day;
    }

    private static double progress(Track track, Card card) {
        int total = card.property(TasksProperty.class).map(p -> p.tasks().size()).orElse(0);
        int done = card.property(TasksProperty.class).map(TasksProperty::doneCount).orElse(0);
        return TrackGraphBridge.progress(track, card, total, done);
    }

    private static String typeName(Track track, Card card) {
        return TrackGraphBridge.shape(track, card).title();
    }
}
