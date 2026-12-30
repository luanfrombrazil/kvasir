package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.filter.Field;
import io.github.luanfrombrazil.kvasir.filter.Filter;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.ProgressProperty;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.property.SelectionProperty;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.property.TasksProperty;
import io.github.luanfrombrazil.kvasir.property.TextProperty;
import io.github.luanfrombrazil.kvasir.track.Selection;
import io.github.luanfrombrazil.kvasir.track.Track;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Offers the properties of a track's cards to the filters: which fields there are, and the value
 * each card has in each one. The filter itself never sees a Card.
 */
final class FilterBridge {

    static final String TITLE = "title";
    static final String STATE = "state";
    static final String TYPE = "type";
    static final String SELECTION = "selection:";
    static final String DATE = "date";
    static final String PROGRESS = "progress";
    static final String OPEN_TASKS = "open-tasks";
    static final String TEXT = "text";
    static final String WORKS = "works";
    static final String VIDEOS = "videos";
    /** Where a card came from (M-14): only the AI, so far, as the option "IA". */
    static final String ORIGIN = "origin";
    static final String FROM_AI = "ai";

    private FilterBridge() {
    }

    /** The fields of the track, in the order the screen lists them. */
    static List<Field> fields(Track track) {
        List<Field> fields = new ArrayList<>();
        fields.add(new Field(TITLE, "Título", Filter.Kind.TEXT));
        fields.add(new Field(STATE, "Estado", Filter.Kind.SELECTION, track.states().stream()
                .map(s -> new Field.Option(s.id(), s.name(), s.color())).toList()));
        fields.add(new Field(TYPE, "Tipo", Filter.Kind.SELECTION, MainView.TYPE_SHAPES.stream()
                .map(t -> new Field.Option(t.key(), t.title(), null)).toList()));
        for (Selection selection : track.selections()) {
            fields.add(new Field(SELECTION + selection.id(), selection.name(), Filter.Kind.SELECTION,
                    selection.options().stream().map(o -> new Field.Option(o.id(), o.name(), null)).toList()));
        }
        fields.add(new Field(DATE, "Data", Filter.Kind.DATE));
        fields.add(new Field(PROGRESS, "Progresso", Filter.Kind.NUMBER));
        fields.add(new Field(OPEN_TASKS, "Tarefas abertas", Filter.Kind.NUMBER));
        fields.add(new Field(TEXT, "Texto", Filter.Kind.TEXT));
        fields.add(new Field(WORKS, "Bibliografia", Filter.Kind.NUMBER));
        fields.add(new Field(VIDEOS, "Vídeos", Filter.Kind.NUMBER));
        fields.add(new Field(ORIGIN, "Origem", Filter.Kind.SELECTION, List.of(new Field.Option(FROM_AI, "IA", null))));
        return fields;
    }

    /**
     * The values of one card, field by field; null where the card lacks the property.
     *
     * @param fromAi the cards the AI made and the user accepted, as kept in .kvasir/ai/origin.yaml
     */
    static Function<String, Filter.Value> values(Track track, Card card, Set<String> fromAi) {
        return key -> value(track, card, key, fromAi);
    }

    /** Whether the card passes the filter today. */
    static boolean accepts(Filter.Condition filter, Track track, Card card, Set<String> fromAi) {
        return Filter.isEmpty(filter) || Filter.accepts(filter, values(track, card, fromAi), io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.today());
    }

    /**
     * The same for a card of another track, as the calendar shows them together: the states, types
     * and selections of the two tracks are the same when they have the same name.
     */
    static boolean accepts(Filter.Condition filter, Track home, Track track, Card card, Set<String> fromAi) {
        if (home == track) {
            return accepts(filter, track, card, fromAi);
        }
        return Filter.isEmpty(filter) || Filter.accepts(filter, key -> {
            String own = key;
            if (key.startsWith(SELECTION)) {
                String name = field(home, key).map(Field::name).orElse(null);
                own = fields(track).stream().filter(f -> f.key().startsWith(SELECTION) && f.name().equalsIgnoreCase(name))
                        .map(Field::key).findFirst().orElse(null);
            }
            Filter.Value value = own == null ? null : value(track, card, own, fromAi);
            return value instanceof Filter.Choice choice ? translated(choice, field(track, own), field(home, key)) : value;
        }, io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.today());
    }

    private static java.util.Optional<Field> field(Track track, String key) {
        return fields(track).stream().filter(f -> f.key().equals(key)).findFirst();
    }

    private static Filter.Choice translated(Filter.Choice choice, java.util.Optional<Field> from, java.util.Optional<Field> to) {
        return new Filter.Choice(choice.ids().stream().map(id -> {
            String name = from.map(f -> f.optionName(id)).orElse(id);
            // An option the other track lacks is none of its own, whatever its id.
            return to.stream().flatMap(f -> f.options().stream()).filter(o -> o.name().equalsIgnoreCase(name))
                    .map(Field.Option::id).findFirst().orElse("\0" + id);
        }).collect(java.util.stream.Collectors.toSet()));
    }

    /** How many items the card's property of that kind holds; null when it has none. */
    private static <P extends io.github.luanfrombrazil.kvasir.property.Property> Filter.Value count(
            Card card, PropertyKind<P> kind) {
        return card.property(kind.type()).map(p -> (Filter.Value) new Filter.Number(kind.count(p))).orElse(null);
    }

    private static Filter.Value value(Track track, Card card, String key, Set<String> fromAi) {
        if (key.startsWith(SELECTION)) {
            String id = key.substring(SELECTION.length());
            return card.properties().stream().filter(SelectionProperty.class::isInstance)
                    .map(SelectionProperty.class::cast).filter(s -> s.selectionId().equals(id)).findFirst()
                    .map(s -> (Filter.Value) new Filter.Choice(Set.of(s.optionId()))).orElse(null);
        }
        return switch (key) {
            case TITLE -> new Filter.Text(card.title());
            case STATE -> card.property(StateProperty.class)
                    .map(s -> (Filter.Value) new Filter.Choice(Set.of(s.optionId()))).orElse(null);
            case TYPE -> new Filter.Choice(Set.of(TrackGraphBridge.shape(track, card).key()));
            case DATE -> {
                // A repeating date counts on each day it comes back, up to two years from now.
                LocalDate horizon = io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.today().plusYears(2);
                List<LocalDate> days = card.properties().stream().filter(DateProperty.class::isInstance)
                        .map(DateProperty.class::cast)
                        .flatMap(date -> date.recurrence() == null ? java.util.stream.Stream.of(date.day())
                                : io.github.luanfrombrazil.kvasir.property.Recurrence
                                        .startsTouching(date, date.day(), horizon).stream())
                        .sorted().toList();
                yield days.isEmpty() ? null : new Filter.Dates(days);
            }
            case PROGRESS -> card.property(ProgressProperty.class).isEmpty() ? null : new Filter.Number(
                    Math.round(100 * TrackGraphBridge.progress(track, card,
                            card.property(TasksProperty.class).map(t -> t.tasks().size()).orElse(0),
                            card.property(TasksProperty.class).map(TasksProperty::doneCount).orElse(0))));
            case OPEN_TASKS -> card.property(TasksProperty.class).map(t -> (Filter.Value) new Filter.Number(
                    t.tasks().size() - t.doneCount())).orElse(null);
            case TEXT -> card.properties().stream().filter(TextProperty.class::isInstance)
                    .map(p -> ((TextProperty) p).value()).filter(v -> v != null && !v.isBlank())
                    .reduce((a, b) -> a + "\n" + b).map(v -> (Filter.Value) new Filter.Text(v)).orElse(null);
            case WORKS -> count(card, PropertyKind.BIBLIOGRAPHY);
            case VIDEOS -> count(card, PropertyKind.VIDEOS);
            case ORIGIN -> fromAi.contains(card.id()) ? new Filter.Choice(Set.of(FROM_AI)) : null;
            default -> null;
        };
    }
}
