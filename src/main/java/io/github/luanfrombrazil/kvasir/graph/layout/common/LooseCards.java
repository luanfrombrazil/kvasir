package io.github.luanfrombrazil.kvasir.graph.layout.common;

import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.Point;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where cards without connections go: one with a fixed point stays there and pushes its
 * neighbours away, and the others line up in a strip below the arranged cards.
 */
public final class LooseCards {

    private static final int PER_STRIP_ROW = 8;
    private static final double MAGNETIC_RADIUS = 200;

    private LooseCards() {
    }

    /** @param arranged the positions of the connected cards, and of loose ones the layout placed itself */
    public static Map<String, Point> place(Graph graph, Map<String, Point> arranged, double rowGap) {
        Map<String, Point> positions = new HashMap<>(arranged);
        placeInStrip(graph, positions, rowGap);

        Set<String> fixedIds = new HashSet<>();
        for (Node node : graph.nodes()) {
            if (graph.loose(node.id()) && node.fixed() != null) {
                positions.put(node.id(), node.fixed());
                fixedIds.add(node.id());
            }
        }
        return MagneticRepulsion.apply(positions, fixedIds, MAGNETIC_RADIUS, connectedGroups(graph, arranged.keySet()));
    }

    /** The sets of cards joined by connections, which must move together. */
    private static List<Set<String>> connectedGroups(Graph graph, Set<String> arranged) {
        List<Set<String>> groups = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String start : arranged) {
            if (!seen.add(start)) {
                continue;
            }
            Set<String> group = new HashSet<>();
            ArrayDeque<String> pending = new ArrayDeque<>(List.of(start));
            while (!pending.isEmpty()) {
                String id = pending.pop();
                group.add(id);
                for (String next : graph.dependenciesOf(id)) {
                    if (seen.add(next)) {
                        pending.add(next);
                    }
                }
                for (String next : graph.dependentsOf(id)) {
                    if (seen.add(next)) {
                        pending.add(next);
                    }
                }
            }
            groups.add(group);
        }
        return groups;
    }

    private static void placeInStrip(Graph graph, Map<String, Point> positions, double rowGap) {
        double left = positions.values().stream().mapToDouble(Point::x).min().orElse(0);
        double bottom = positions.values().stream().mapToDouble(Point::y).max().orElse(0);
        double stepX = Node.WIDTH + 30;
        double tallest = graph.nodes().stream().filter(n -> graph.loose(n.id())).mapToDouble(Node::height)
                .max().orElse(Node.HEIGHT);
        double stepY = Math.max(Node.HEIGHT, tallest) + rowGap;
        double stripTop = positions.isEmpty() ? 0 : bottom + 1.6 * stepY;
        int i = 0;
        for (Node node : graph.nodes()) {
            if (graph.loose(node.id()) && node.fixed() == null && !positions.containsKey(node.id())) {
                positions.put(node.id(), new Point(
                        left + (i % PER_STRIP_ROW) * stepX,
                        stripTop + (i / PER_STRIP_ROW) * stepY));
                i++;
            }
        }
    }
}
