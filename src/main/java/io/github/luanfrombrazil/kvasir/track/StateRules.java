package io.github.luanfrombrazil.kvasir.track;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.BibliographyProperty;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.property.TasksProperty;
import io.github.luanfrombrazil.kvasir.property.VideosProperty;
import io.github.luanfrombrazil.kvasir.track.StateOption.Category;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** The automatic state changes (D-40 to D-46). States inform; nothing here ever locks a card. */
public final class StateRules {

    /** @param from the option before the change */
    public record Change(Card card, String from, String to) {
    }

    private StateRules() {
    }

    /** The dependency rules for the whole track. Same as {@link #reevaluate(Track, Card)} with no exception. */
    public static List<Change> reevaluate(Track track) {
        return reevaluate(track, null);
    }

    /**
     * Applies the dependency rules and returns what changed.
     *
     * @param chosenByUser a card whose state the user has just picked: it stays as chosen, or null
     */
    public static List<Change> reevaluate(Track track, Card chosenByUser) {
        List<Change> changes = new ArrayList<>();
        finishModules(track, track.cards(), chosenByUser, changes);
        applyBlocking(track, track.cards(), false, chosenByUser, changes);
        return changes;
    }

    /**
     * A card with inner cards is finished when every inner card is Done and its own tasks, if it
     * has any, are all checked: the progress of a Módulo counts both. Inner Módulos are settled
     * first, so a finished one counts for its parent. Like the tasks, this never reopens a card.
     */
    private static void finishModules(Track track, List<Card> level, Card chosenByUser, List<Change> changes) {
        Map<String, Card> byId = new HashMap<>();
        level.forEach(card -> byId.put(card.id(), card));
        for (Card card : level) {
            if (card.innerCards().isEmpty()) {
                continue;
            }
            finishModules(track, card.innerCards(), chosenByUser, changes);
            if (card == chosenByUser) {
                continue;
            }
            card.property(StateProperty.class).ifPresent(state -> {
                Category category = categoryOf(track, state);
                boolean innerDone = card.innerCards().stream().allMatch(inner -> inner.property(StateProperty.class)
                        .map(s -> categoryOf(track, s) == Category.DONE).orElse(false));
                boolean tasksDone = card.property(TasksProperty.class)
                        .map(tasks -> tasks.doneCount() == tasks.tasks().size()).orElse(true);
                boolean free = category != Category.BLOCKED || !hasPendingDependency(track, card, byId);
                if (innerDone && tasksDone && free && (category == Category.AVAILABLE
                        || category == Category.IN_PROGRESS || category == Category.BLOCKED)) {
                    if (moveTo(track, card, state, Category.DONE, changes)) {
                        state.setPreviousOptionId(null);
                    }
                }
            });
        }
    }

    /**
     * The checklist of this card changed: the first task starts it, the last one finishes it,
     * and unchecking reopens it. This only runs on a change, so a card the user forced to
     * Done before 100% stays Done. Any card with tasks follows them, with or without the
     * progress bar; a Blocked card with no pending prerequisite is finished by its last task too.
     */
    public static List<Change> tasksChanged(Track track, Card card) {
        List<Change> changes = new ArrayList<>();
        Optional<StateProperty> state = card.property(StateProperty.class);
        Optional<TasksProperty> tasks = card.property(TasksProperty.class);
        if (state.isEmpty() || tasks.isEmpty()) {
            return changes;
        }
        Category category = categoryOf(track, state.get());
        int done = tasks.get().doneCount();
        int total = tasks.get().tasks().size();
        if (total == 0) {
            return changes;
        }
        boolean free = category != Category.BLOCKED || !hasPendingDependency(track, card, levelOf(track.cards(), card));
        if ((category == Category.AVAILABLE || category == Category.IN_PROGRESS || category == Category.BLOCKED)
                && done == total && free) {
            if (moveTo(track, card, state.get(), Category.DONE, changes)) {
                state.get().setPreviousOptionId(null);
            }
        } else if (category == Category.AVAILABLE && done > 0) {
            moveTo(track, card, state.get(), Category.IN_PROGRESS, changes);
        } else if (category == Category.DONE && done < total) {
            moveTo(track, card, state.get(), Category.IN_PROGRESS, changes);
        }
        return changes;
    }

    /**
     * A card without tasks follows what it has instead: opening its video or its book, or writing
     * its note, starts it; once every video is marked watched and every book of the Biblioteca in
     * it is read to the end, it is done. A card with tasks follows the tasks, a Módulo its inner
     * cards, and a Blocked card waits. Like the tasks, this never reopens a card.
     *
     * @param started  the user has just opened one of its videos or books, or written its note
     * @param bookRead for a key of the bibliography: whether that book is read to the end, or
     *                 null when it is not in the Biblioteca, so it is not counted
     */
    public static List<Change> sourcesChanged(Track track, Card card, boolean started, Function<String, Boolean> bookRead) {
        List<Change> changes = new ArrayList<>();
        Optional<StateProperty> state = card.property(StateProperty.class);
        boolean hasTasks = card.property(TasksProperty.class).map(t -> !t.tasks().isEmpty()).orElse(false);
        if (state.isEmpty() || hasTasks || !card.innerCards().isEmpty()) {
            return changes;
        }
        Category category = categoryOf(track, state.get());
        if (category != Category.AVAILABLE && category != Category.IN_PROGRESS) {
            return changes;
        }
        List<VideosProperty.Video> videos = card.property(VideosProperty.class)
                .map(VideosProperty::videos).orElse(List.of());
        List<Boolean> books = card.property(BibliographyProperty.class).map(BibliographyProperty::works)
                .orElse(List.of()).stream().map(work -> bookRead.apply(work.key()))
                .filter(read -> read != null).toList();
        boolean any = !videos.isEmpty() || !books.isEmpty();
        boolean finished = any && videos.stream().allMatch(VideosProperty.Video::watched)
                && books.stream().allMatch(Boolean::booleanValue);
        boolean begun = started || videos.stream().anyMatch(VideosProperty.Video::watched)
                || books.stream().anyMatch(Boolean::booleanValue);
        if (finished) {
            if (moveTo(track, card, state.get(), Category.DONE, changes)) {
                state.get().setPreviousOptionId(null);
            }
        } else if (category == Category.AVAILABLE && begun) {
            moveTo(track, card, state.get(), Category.IN_PROGRESS, changes);
        }
        return changes;
    }

    private static void applyBlocking(Track track, List<Card> level, boolean parentBlocked, Card chosenByUser,
                                      List<Change> changes) {
        Map<String, Card> byId = new HashMap<>();
        level.forEach(card -> byId.put(card.id(), card));
        for (Card card : level) {
            boolean blocked = parentBlocked || hasPendingDependency(track, card, byId);
            card.property(StateProperty.class).filter(state -> card != chosenByUser).ifPresent(state -> {
                Category category = categoryOf(track, state);
                if (blocked && (category == Category.AVAILABLE || category == Category.IN_PROGRESS)) {
                    String previous = state.optionId();
                    if (moveTo(track, card, state, Category.BLOCKED, changes)) {
                        state.setPreviousOptionId(previous);
                    }
                } else if (!blocked && category == Category.BLOCKED) {
                    release(track, card, state, changes);
                }
            });
            applyBlocking(track, card.innerCards(), blocked, chosenByUser, changes);
        }
    }

    /** The cards of the level the card is in, by id; empty when it is not in the track. */
    private static Map<String, Card> levelOf(List<Card> level, Card card) {
        if (level.contains(card)) {
            Map<String, Card> byId = new HashMap<>();
            level.forEach(c -> byId.put(c.id(), c));
            return byId;
        }
        for (Card inner : level) {
            Map<String, Card> found = levelOf(inner.innerCards(), card);
            if (!found.isEmpty()) {
                return found;
            }
        }
        return Map.of();
    }

    /** A dependency without a state, or missing from this level, blocks nobody (D-45). */
    private static boolean hasPendingDependency(Track track, Card card, Map<String, Card> byId) {
        return card.dependencies().stream()
                .map(byId::get)
                .filter(dependency -> dependency != null)
                .map(dependency -> dependency.property(StateProperty.class))
                .flatMap(Optional::stream)
                .anyMatch(state -> categoryOf(track, state) != Category.DONE);
    }

    /** Goes back to the option held before the block, or to the first available one (D-41). */
    private static void release(Track track, Card card, StateProperty state, List<Change> changes) {
        String previous = state.previousOptionId();
        if (previous != null && track.option(previous).isPresent()) {
            changes.add(new Change(card, state.optionId(), previous));
            state.setOptionId(previous);
        } else {
            moveTo(track, card, state, Category.AVAILABLE, changes);
        }
        state.setPreviousOptionId(null);
    }

    private static boolean moveTo(Track track, Card card, StateProperty state, Category category, List<Change> changes) {
        Optional<StateOption> option = track.firstOption(category);
        option.ifPresent(o -> {
            changes.add(new Change(card, state.optionId(), o.id()));
            state.setOptionId(o.id());
        });
        return option.isPresent();
    }

    /** Null when the option was deleted: the card is then in error and the rules leave it alone. */
    private static Category categoryOf(Track track, StateProperty state) {
        return track.option(state.optionId()).map(StateOption::category).orElse(null);
    }
}
