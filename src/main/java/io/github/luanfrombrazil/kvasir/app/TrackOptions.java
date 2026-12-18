package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.SelectionProperty;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.track.Selection;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Changes to the states and selections of a track (Configurações › Estados e seleções): names,
 * colors and options. A state or option taken away never leaves a card pointing at
 * nothing: the cards that had it move to another state, or lose that selection.
 */
final class TrackOptions {

    private final Vault vault;
    private final Track track;

    TrackOptions(Vault vault, Track track) {
        this.vault = vault;
        this.track = track;
    }

    // States

    void changeState(String id, String name, String color, StateOption.Category category) throws IOException {
        List<StateOption> states = track.states();
        for (int i = 0; i < states.size(); i++) {
            StateOption state = states.get(i);
            if (state.id().equals(id)) {
                states.set(i, new StateOption(id, name == null || name.isBlank() ? state.name() : name.strip(),
                        color == null ? state.color() : color,
                        category == null || state.base() ? state.category() : category));
                vault.saveTrack(track);
                return;
            }
        }
    }

    /** A state of the user's own, which counts as in progress. */
    StateOption addState(String name, String color) throws IOException {
        StateOption state = new StateOption(UUID.randomUUID().toString(), name.strip(), color,
                StateOption.Category.IN_PROGRESS);
        track.states().add(state);
        vault.saveTrack(track);
        return state;
    }

    /**
     * Takes a state away; its cards go to the first other state of the same category, or else to
     * the first state. The base states and the last state of a track stay.
     *
     * @return whether it was taken away
     */
    boolean removeState(String id) throws IOException {
        StateOption gone = track.states().stream().filter(s -> s.id().equals(id)).findFirst().orElse(null);
        if (gone == null || gone.base() || track.states().size() <= 1) {
            return false;
        }
        StateOption heir = track.states().stream().filter(s -> !s.id().equals(id) && s.category() == gone.category())
                .findFirst().orElse(track.states().stream().filter(s -> !s.id().equals(id)).findFirst().orElseThrow());
        List<Card> changed = new ArrayList<>();
        for (Card card : all()) {
            card.property(StateProperty.class).ifPresent(state -> {
                boolean touched = false;
                if (id.equals(state.optionId())) {
                    state.setOptionId(heir.id());
                    touched = true;
                }
                if (id.equals(state.previousOptionId())) {
                    state.setPreviousOptionId(heir.id());
                    touched = true;
                }
                if (touched) {
                    changed.add(card);
                }
            });
        }
        track.states().remove(gone);
        vault.saveTrack(track);
        vault.saveCards(track, changed);
        return true;
    }

    /** Moves the state one place up (-1) or down (1) in the list. */
    void moveState(String id, int step) throws IOException {
        List<StateOption> states = track.states();
        for (int i = 0; i < states.size(); i++) {
            if (states.get(i).id().equals(id)) {
                int to = i + step;
                if (to >= 0 && to < states.size()) {
                    states.add(to, states.remove(i));
                    vault.saveTrack(track);
                }
                return;
            }
        }
    }

    // Selections

    void renameSelection(String id, String name) throws IOException {
        replaceSelection(id, s -> new Selection(id, name.strip(), s.options()));
    }

    void addOption(String selectionId, String name) throws IOException {
        replaceSelection(selectionId, s -> {
            List<Selection.Option> options = new ArrayList<>(s.options());
            options.add(new Selection.Option(UUID.randomUUID().toString(), name.strip()));
            return new Selection(s.id(), s.name(), options);
        });
    }

    void renameOption(String selectionId, String optionId, String name) throws IOException {
        replaceSelection(selectionId, s -> new Selection(s.id(), s.name(), s.options().stream()
                .map(o -> o.id().equals(optionId) ? new Selection.Option(o.id(), name.strip()) : o).toList()));
    }

    /** Takes an option away; the cards that had it lose this selection. */
    void removeOption(String selectionId, String optionId) throws IOException {
        replaceSelection(selectionId, s -> new Selection(s.id(), s.name(),
                s.options().stream().filter(o -> !o.id().equals(optionId)).toList()));
        clearCards(p -> p.selectionId().equals(selectionId) && p.optionId().equals(optionId));
    }

    /** Takes a whole selection away, from the track and from every card. */
    void removeSelection(String selectionId) throws IOException {
        track.selections().removeIf(s -> s.id().equals(selectionId));
        vault.saveTrack(track);
        clearCards(p -> p.selectionId().equals(selectionId));
    }

    private void clearCards(java.util.function.Predicate<SelectionProperty> which) throws IOException {
        List<Card> changed = new ArrayList<>();
        for (Card card : all()) {
            if (card.properties().removeIf(p -> p instanceof SelectionProperty s && which.test(s))) {
                changed.add(card);
            }
        }
        vault.saveCards(track, changed);
    }

    private void replaceSelection(String id, java.util.function.UnaryOperator<Selection> change) throws IOException {
        List<Selection> selections = track.selections();
        for (int i = 0; i < selections.size(); i++) {
            if (selections.get(i).id().equals(id)) {
                selections.set(i, change.apply(selections.get(i)));
                vault.saveTrack(track);
                return;
            }
        }
    }

    private List<Card> all() {
        List<Card> all = new ArrayList<>();
        collect(track.cards(), all);
        return all;
    }

    private static void collect(List<Card> cards, List<Card> into) {
        for (Card card : cards) {
            into.add(card);
            collect(card.innerCards(), into);
        }
    }
}
