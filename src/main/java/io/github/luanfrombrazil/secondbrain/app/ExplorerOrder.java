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
    private static final String SORTED = "sorted";
    private static final String HIDDEN = "hidden";

    private ExplorerOrder() {
    }

    static boolean sorted(Track track) {
        return track.views().get(KEY) instanceof Map<?, ?> data && Boolean.TRUE.equals(data.get(SORTED));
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
        store(track, sorted, hidden(track));
    }

    static void setHidden(Track track, Category category, boolean hide) {
        Set<Category> hidden = hidden(track);
        if (hide) {
            hidden.add(category);
        } else {
            hidden.remove(category);
        }
        store(track, sorted(track), hidden);
    }

    private static void store(Track track, boolean sorted, Set<Category> hidden) {
        if (!sorted && hidden.isEmpty()) {
            track.views().remove(KEY);
            return;
        }
        Map<String, Object> data = new HashMap<>();
        if (sorted) {
            data.put(SORTED, true);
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
