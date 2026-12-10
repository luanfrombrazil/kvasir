package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.Card;
import io.github.luanfrombrazil.secondbrain.property.DateProperty;
import io.github.luanfrombrazil.secondbrain.property.ProgressProperty;
import io.github.luanfrombrazil.secondbrain.property.SelectionProperty;
import io.github.luanfrombrazil.secondbrain.property.StateProperty;
import io.github.luanfrombrazil.secondbrain.property.TasksProperty;
import io.github.luanfrombrazil.secondbrain.property.TextProperty;
import io.github.luanfrombrazil.secondbrain.track.Selection;
import io.github.luanfrombrazil.secondbrain.track.StateOption;
import io.github.luanfrombrazil.secondbrain.track.Track;

/**
 * The initial properties of a type, one entry each, as kept in the track's file:
 * {@code tasks}, {@code progress}, {@code state}, {@code date:Prova}, {@code text:Professor}
 * {@code selection:<id of the selection>} . Choosing the type adds to the card the ones it
 * lacks; nothing stays linked to the type afterwards.
 */
final class TypeTemplate {

    static final String TASKS = "tasks";
    static final String PROGRESS = "progress";
    static final String STATE = "state";
    static final String DATE = "date:";
    static final String TEXT = "text:";
    static final String SELECTION = "selection:";

    private TypeTemplate() {
    }

    /** Adds the property of the entry to the card, unless it already has it; unknown entries are left out. */
    static void apply(Track track, Card card, String entry) {
        if (entry == null) {
            return;
        }
        if (entry.equals(TASKS) && card.property(TasksProperty.class).isEmpty()) {
            card.properties().add(new TasksProperty());
        } else if (entry.equals(PROGRESS) && card.property(ProgressProperty.class).isEmpty()) {
            if (card.property(TasksProperty.class).isEmpty()) {
                card.properties().add(new TasksProperty());
            }
            card.properties().add(new ProgressProperty());
        } else if (entry.equals(STATE) && card.property(StateProperty.class).isEmpty() && !track.states().isEmpty()) {
            card.properties().add(new StateProperty(
                    track.firstOption(StateOption.Category.AVAILABLE).orElse(track.states().getFirst()).id()));
        } else if (entry.startsWith(DATE)) {
            String name = entry.substring(DATE.length());
            boolean has = card.properties().stream()
                    .anyMatch(p -> p instanceof DateProperty d && name.equals(d.name()));
            if (!has) {
                card.properties().add(DateProperty.onDay(name, java.time.LocalDate.now()));
            }
        } else if (entry.startsWith(TEXT)) {
            String name = entry.substring(TEXT.length());
            boolean has = card.properties().stream()
                    .anyMatch(p -> p instanceof TextProperty t && name.equals(t.name()));
            if (!has) {
                card.properties().add(new TextProperty(name, ""));
            }
        } else if (entry.startsWith(SELECTION)) {
            String id = entry.substring(SELECTION.length());
            boolean has = card.properties().stream()
                    .anyMatch(p -> p instanceof SelectionProperty s && s.selectionId().equals(id));
            track.selections().stream().filter(s -> s.id().equals(id)).findFirst()
                    .filter(s -> !has && !s.options().isEmpty())
                    .ifPresent(s -> card.properties().add(new SelectionProperty(s.id(), s.options().getFirst().id())));
        }
    }

    /** How an entry reads in the settings: "Tarefas", "Data: Prova", "Seleção: Semestre". */
    static String label(Track track, String entry) {
        if (entry.equals(TASKS)) {
            return "Tarefas";
        }
        if (entry.equals(PROGRESS)) {
            return "Barra de progresso";
        }
        if (entry.equals(STATE)) {
            return "Estado";
        }
        if (entry.startsWith(DATE)) {
            return "Data: " + entry.substring(DATE.length());
        }
        if (entry.startsWith(TEXT)) {
            return "Texto: " + entry.substring(TEXT.length());
        }
        if (entry.startsWith(SELECTION)) {
            String id = entry.substring(SELECTION.length());
            return "Seleção: " + track.selections().stream().filter(s -> s.id().equals(id)).map(Selection::name)
                    .findFirst().orElse("apagada");
        }
        return entry;
    }
}
