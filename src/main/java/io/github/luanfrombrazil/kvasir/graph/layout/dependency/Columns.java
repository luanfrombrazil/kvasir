package io.github.luanfrombrazil.kvasir.graph.layout.dependency;

import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The snap columns of the dependency layout (D-83). They go on forever both ways, so a column
 * can be negative. A card the user never dragged sits in the first column its chain allows.
 */
public final class Columns {

    private Columns() {
    }

    /**
     * The column of each arranged card: the connected ones and the loose ones the user put in a column.
     * A chosen column holds unless the chosen columns of the card's prerequisites push it further right;
     * prerequisites that were never dragged step left to make room, even past column 0.
     */
    public static Map<String, Integer> assign(Graph graph) {
        List<String> order = topologicalOrder(graph);
        // The leftmost column each card can take, from the chosen columns before it.
        Map<String, Integer> lowest = new HashMap<>();
        for (String id : order) {
            Integer bound = graph.node(id).column();
            for (String prerequisite : graph.dependenciesOf(id)) {
                Integer before = lowest.get(prerequisite);
                if (before != null) {
                    bound = bound == null ? before + 1 : Math.max(bound, before + 1);
                }
            }
            if (bound != null) {
                lowest.put(id, bound);
            }
        }
        // The rightmost column each card that was never dragged can take, from the chosen columns after it.
        Map<String, Integer> highest = new HashMap<>();
        for (String id : order.reversed()) {
            if (graph.node(id).column() != null) {
                highest.put(id, lowest.get(id));
                continue;
            }
            Integer bound = null;
            for (String dependent : graph.dependentsOf(id)) {
                Integer after = highest.get(dependent);
                if (after != null) {
                    bound = bound == null ? after - 1 : Math.min(bound, after - 1);
                }
            }
            if (bound != null) {
                highest.put(id, bound);
            }
        }
        Map<String, Integer> columns = new LinkedHashMap<>();
        for (String id : order) {
            int column;
            if (graph.node(id).column() != null) {
                column = lowest.get(id);
            } else {
                column = graph.dependenciesOf(id).stream().mapToInt(p -> columns.get(p) + 1).max().orElse(0);
                Integer bound = highest.get(id);
                if (bound != null) {
                    column = Math.min(column, bound);
                }
            }
            columns.put(id, column);
        }
        return columns;
    }

    /** Whether the card fits in the column: strictly right of its prerequisites and left of its dependents. */
    public static boolean allows(Graph graph, Map<String, Integer> columns, String id, int column) {
        for (String prerequisite : graph.dependenciesOf(id)) {
            Integer other = columns.get(prerequisite);
            if (other != null && other >= column) {
                return false;
            }
        }
        for (String dependent : graph.dependentsOf(id)) {
            Integer other = columns.get(dependent);
            if (other != null && other <= column) {
                return false;
            }
        }
        return true;
    }

    /**
     * The columns to choose when the source becomes a prerequisite of the target, worked out
     * before the connection exists. A source that is not already left of the target goes to the
     * column right before it, and its own prerequisites that end up in the way step left too.
     * The target is the reference and does not move.
     *
     * @return the cards whose column must be chosen; empty when nothing moves
     */
    public static Map<String, Integer> forConnection(Graph graph, String source, String target) {
        Map<String, Integer> columns = new HashMap<>(assign(graph));
        Integer targetColumn = columns.get(target);
        Integer sourceColumn = columns.get(source);
        if (targetColumn == null || (sourceColumn != null && sourceColumn < targetColumn)) {
            return Map.of();
        }
        Map<String, Integer> chosen = new LinkedHashMap<>();
        chosen.put(source, targetColumn - 1);
        columns.put(source, targetColumn - 1);
        ArrayDeque<String> pending = new ArrayDeque<>(List.of(source));
        while (!pending.isEmpty()) {
            String id = pending.pop();
            int column = columns.get(id);
            for (String prerequisite : graph.dependenciesOf(id)) {
                Integer current = columns.get(prerequisite);
                if (current != null && current >= column) {
                    int next = graph.dependentsOf(prerequisite).stream()
                            .mapToInt(d -> columns.getOrDefault(d, Integer.MAX_VALUE)).min().orElseThrow() - 1;
                    chosen.put(prerequisite, next);
                    columns.put(prerequisite, next);
                    pending.push(prerequisite);
                }
            }
        }
        return chosen;
    }

    /** The arranged cards in Kahn order, so each comes after everything it depends on. */
    private static List<String> topologicalOrder(Graph graph) {
        Map<String, Integer> remaining = new HashMap<>();
        ArrayDeque<String> queue = new ArrayDeque<>();
        for (Node node : graph.nodes()) {
            if (!arranged(graph, node)) {
                continue;
            }
            remaining.put(node.id(), graph.dependenciesOf(node.id()).size());
            if (graph.dependenciesOf(node.id()).isEmpty()) {
                queue.add(node.id());
            }
        }
        List<String> order = new ArrayList<>();
        while (!queue.isEmpty()) {
            String id = queue.poll();
            order.add(id);
            for (String dependent : graph.dependentsOf(id)) {
                if (remaining.merge(dependent, -1, Integer::sum) == 0) {
                    queue.add(dependent);
                }
            }
        }
        return order;
    }

    /** A loose card joins the columns only when the user put it in one and it is not pinned to a point. */
    private static boolean arranged(Graph graph, Node node) {
        return !graph.loose(node.id()) || (node.column() != null && node.fixed() == null);
    }
}
