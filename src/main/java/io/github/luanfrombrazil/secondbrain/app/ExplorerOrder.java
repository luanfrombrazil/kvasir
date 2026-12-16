package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.Card;
import io.github.luanfrombrazil.secondbrain.property.StateProperty;
import io.github.luanfrombrazil.secondbrain.track.StateOption;
import io.github.luanfrombrazil.secondbrain.track.StateOption.Category;
import io.github.luanfrombrazil.secondbrain.track.Track;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * How a track lists its cards in the explorer, kept in the track: in the order of the graph, the
 * cards that can be done or are done first and the blocked ones after, each in the order of its
 * dependencies; and which states are left out.
 */
final class ExplorerOrder {

    static final String KEY = "explorer";
    /** Kept by the first version, which had only the order of the graph. */
    private static final String SORTED = "sorted";
    private static final String SORT = "sort";
    private static final String HIDDEN = "hidden";

    private ExplorerOrder() {
    }

    /** How the cards are put in order; none keeps the order they have. */
    enum Sort {
        GRAPH("Ordem do grafo"), STATE("Estado"), NAME("Nome"), RECENT("Recentes");

        private final String text;

        Sort(String text) {
            this.text = text;
        }

        @Override
        public String toString() {
            return text;
        }
    }

    /** The order chosen for the track, or null for none. */
    static Sort sort(Track track) {
        if (track.views().get(KEY) instanceof Map<?, ?> data) {
            if (data.get(SORT) instanceof String name) {
                try {
                    return Sort.valueOf(name);
                } catch (IllegalArgumentException unknown) {
                    return null;
                }
            }
            if (Boolean.TRUE.equals(data.get(SORTED))) {
                return Sort.GRAPH;
            }
        }
        return null;
    }

    static boolean sorted(Track track) {
        return sort(track) != null;
    }

    static Set<Category> hidden(Track track) {
        Set<Category> hidden = new LinkedHashSet<>();
        if (track.views().get(KEY) instanceof Map<?, ?> data && data.get(HIDDEN) instanceof List<?> names) {
            for (Object name : names) {
                try {
                    hidden.add(Category.valueOf(String.valueOf(name)));
                } catch (IllegalArgumentException unknown) {
                    // a category from another version is ignored
                }
            }
        }
        return hidden;
    }

    static void setSorted(Track track, boolean sorted) {
        store(track, sorted ? Sort.GRAPH : null, hidden(track));
    }

    static void setSort(Track track, Sort sort) {
        store(track, sort, hidden(track));
    }

    static void setHidden(Track track, Category category, boolean hide) {
        Set<Category> hidden = hidden(track);
        if (hide) {
            hidden.add(category);
        } else {
            hidden.remove(category);
        }
        store(track, sort(track), hidden);
    }

    private static void store(Track track, Sort sort, Set<Category> hidden) {
        if (sort == null && hidden.isEmpty()) {
            track.views().remove(KEY);
            return;
        }
        Map<String, Object> data = new HashMap<>();
        if (sort != null) {
            data.put(SORT, sort.name());
        }
        if (!hidden.isEmpty()) {
            data.put(HIDDEN, hidden.stream().map(Enum::name).toList());
        }
        track.views().put(KEY, data);
    }

    /** The category of the card's state, or null when it has none. */
    static Category category(Track track, Card card) {
        return card.property(StateProperty.class)
                .flatMap(state -> track.option(state.optionId()))
                .map(StateOption::category)
                .orElse(null);
    }

    /** Whether the card shows in the explorer, by its state. */
    static boolean shown(Track track, Card card) {
        Category category = category(track, card);
        return category == null || !hidden(track).contains(category);
    }

    /** The cards of one level in the order chosen for the track, or as they are when there is none. */
    static List<Card> ordered(Track track, List<Card> level) {
        return ordered(track, level, card -> java.time.Instant.EPOCH);
    }

    /** @param modified when each card last changed, for Recentes */
    static List<Card> ordered(Track track, List<Card> level, java.util.function.Function<Card, java.time.Instant> modified) {
        Sort sort = sort(track);
        if (sort == null) {
            return new ArrayList<>(level);
        }
        if (sort == Sort.GRAPH) {
            return inGraphOrder(track, level);
        }
        Collator collator = Collator.getInstance(Locale.of("pt", "BR"));
        collator.setStrength(Collator.SECONDARY);
        List<Card> sorted = new ArrayList<>(level);
        Comparator<Card> byName = Comparator.comparing(Card::title, collator);
        Comparator<Card> order = switch (sort) {
            case NAME -> byName;
            case STATE -> Comparator.comparingInt((Card card) -> stateRank(track, card)).thenComparing(byName);
            default -> {
                Map<Card, java.time.Instant> when = new HashMap<>();
                level.forEach(card -> when.put(card, modified.apply(card)));
                yield Comparator.comparing((Card card) -> when.get(card)).reversed().thenComparing(byName);
            }
        };
        sorted.sort(order);
        return sorted;
    }

    /** In progress first, then what can be done, what is done, the blocked ones and those with no state. */
    private static int stateRank(Track track, Card card) {
        Category category = category(track, card);
        if (category == null) {
            return 4;
        }
        return switch (category) {
            case IN_PROGRESS -> 0;
            case AVAILABLE -> 1;
            case DONE -> 2;
            case BLOCKED -> 3;
        };
    }

    /**
     * The cards of one level in the order of the graph: not blocked before blocked, then by how
     * far each is from the start of its chain, then by title.
     */
    static List<Card> inGraphOrder(Track track, List<Card> level) {
        Map<String, Card> byId = new HashMap<>();
        level.forEach(card -> byId.put(card.id(), card));
        Map<String, Integer> depth = new HashMap<>();
        for (Card card : level) {
            depth(card, byId, depth, new java.util.HashSet<>());
        }
        Collator collator = Collator.getInstance(Locale.of("pt", "BR"));
        collator.setStrength(Collator.SECONDARY);
        List<Card> sorted = new ArrayList<>(level);
        sorted.sort(Comparator.comparing((Card card) -> category(track, card) == Category.BLOCKED)
                .thenComparing(card -> depth.get(card.id()))
                .thenComparing(Card::title, collator));
        return sorted;
    }

    /** The longest chain of dependencies before the card, in its level; a loop counts once. */
    private static int depth(Card card, Map<String, Card> byId, Map<String, Integer> known, Set<String> visiting) {
        Integer done = known.get(card.id());
        if (done != null) {
            return done;
        }
        if (!visiting.add(card.id())) {
            return 0;
        }
        int deepest = 0;
        for (String id : card.dependencies()) {
            Card dependency = byId.get(id);
            if (dependency != null) {
                deepest = Math.max(deepest, depth(dependency, byId, known, visiting) + 1);
            }
        }
        visiting.remove(card.id());
        known.put(card.id(), deepest);
        return deepest;
    }
}
