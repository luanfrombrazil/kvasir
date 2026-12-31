package io.github.luanfrombrazil.kvasir.dag;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * The one rule of dependencies (D-52): no cycles. Written once for anything that has
 * prerequisites, whatever it is: the graph's nodes, the track's cards, the AI's proposals.
 * Depends on nothing, so the graph uses it without knowing what a card is.
 */
public final class Dag {

    private Dag() {
    }

    /** Whether "to" is "from" or can be reached from it by following "next" any number of times. */
    public static <T> boolean reaches(T from, T to, Function<? super T, ? extends Collection<? extends T>> next) {
        Set<T> seen = new HashSet<>();
        ArrayDeque<T> pending = new ArrayDeque<>(List.of(from));
        while (!pending.isEmpty()) {
            T node = pending.pop();
            if (node.equals(to)) {
                return true;
            }
            if (seen.add(node)) {
                pending.addAll(next.apply(node));
            }
        }
        return false;
    }

    /**
     * False for a node onto itself, a repeated connection, or one that would close a cycle: the
     * prerequisite already depends, directly or not, on the dependent.
     */
    public static <T> boolean canConnect(T prerequisite, T dependent,
                                         Function<? super T, ? extends Collection<? extends T>> dependenciesOf) {
        return !prerequisite.equals(dependent)
                && !dependenciesOf.apply(dependent).contains(prerequisite)
                && !reaches(prerequisite, dependent, dependenciesOf);
    }

    /**
     * The longest chain of dependencies before the node, the column it goes in; a loop counts once.
     * "known" keeps the depths already worked out, for the next nodes of the same level.
     */
    public static <T> int depth(T node, Function<? super T, ? extends Collection<? extends T>> dependenciesOf,
                                Map<T, Integer> known) {
        return depth(node, dependenciesOf, known, new HashSet<>());
    }

    private static <T> int depth(T node, Function<? super T, ? extends Collection<? extends T>> dependenciesOf,
                                 Map<T, Integer> known, Set<T> visiting) {
        Integer done = known.get(node);
        if (done != null) {
            return done;
        }
        if (!visiting.add(node)) {
            return 0;
        }
        int deepest = 0;
        for (T dependency : dependenciesOf.apply(node)) {
            deepest = Math.max(deepest, depth(dependency, dependenciesOf, known, visiting) + 1);
        }
        visiting.remove(node);
        known.put(node, deepest);
        return deepest;
    }
}
