package io.github.luanfrombrazil.kvasir.graph.layout.dependency;

import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.Point;
import io.github.luanfrombrazil.kvasir.graph.layout.ColumnLayout;
import io.github.luanfrombrazil.kvasir.graph.layout.Tunable;
import io.github.luanfrombrazil.kvasir.graph.layout.common.Forest;
import io.github.luanfrombrazil.kvasir.graph.layout.common.LooseCards;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Columns by depth: each card sits to the right of everything it depends on, in the column
 * the user chose or else the first one its chain allows (see {@link Columns}).
 * A parent is centered between its children; with a single child, both share a row.
 */
public final class DependencyLayout implements ColumnLayout {

    private double columnGap = 130;
    private double rowGap = 40;

    private static final int ORDERING_PASSES = 3;
    private static final double LINE_CLEARANCE = 20;

    @Override
    public String name() {
        return "Por dependência";
    }

    @Override
    public List<Tunable> tunables() {
        return List.of(
                new Tunable("Folga entre colunas", 30, 400, () -> columnGap, v -> columnGap = v),
                new Tunable("Folga entre linhas", 5, 200, () -> rowGap, v -> rowGap = v));
    }

    @Override
    public boolean curvesConnections() {
        return true;
    }

    @Override
    public Map<String, Point> compute(Graph graph) {
        Map<String, Integer> columns = Columns.assign(graph);
        return LooseCards.place(graph, arrange(graph, columns, new Forest(graph, columns)), rowGap);
    }

    @Override
    public Map<String, Integer> columns(Graph graph) {
        return Columns.assign(graph);
    }

    @Override
    public double columnX(int column) {
        return column * (Node.WIDTH + columnGap);
    }

    @Override
    public int columnAt(double x) {
        return (int) Math.round(x / (Node.WIDTH + columnGap));
    }

    @Override
    public boolean allows(Graph graph, String id, int column) {
        return Columns.allows(graph, Columns.assign(graph), id, column);
    }

    private Map<String, Point> arrange(Graph graph, Map<String, Integer> columns, Forest f) {
        double stepX = Node.WIDTH + columnGap;
        double stepY = Node.HEIGHT + rowGap;

        Map<String, Double> ys = new HashMap<>();
        for (int pass = 0; ; pass++) {
            distribute(graph, f, stepY, ys);
            if (pass == ORDERING_PASSES) {
                break;
            }
            reorder(graph, f, ys);
        }

        centerMergesAndSeparate(graph, columns, f, stepY, ys);
        clearSkippingConnections(graph, columns, f, ys);
        centerMergesAndSeparate(graph, columns, f, stepY, ys);

        Map<String, Point> positions = new HashMap<>();
        ys.forEach((id, y) -> positions.put(id, new Point(columns.get(id) * stepX, y)));
        return positions;
    }

    /**
     * A connection that skips columns must not pass behind the cards in between: a card
     * in its way steps aside, taking along the cards that hang from it.
     */
    private void clearSkippingConnections(Graph graph, Map<String, Integer> layers, Forest f, Map<String, Double> ys) {
        TreeMap<Integer, List<String>> columns = new TreeMap<>();
        ys.keySet().stream().sorted().forEach(id ->
                columns.computeIfAbsent(layers.get(id), k -> new ArrayList<>()).add(id));
        for (Edge edge : graph.connections()) {
            int from = layers.get(edge.source());
            int to = layers.get(edge.target());
            for (int layer = from + 1; layer < to; layer++) {
                double progress = (double) (layer - from) / (to - from);
                for (String id : columns.getOrDefault(layer, List.of())) {
                    double lineY = ys.get(edge.source()) + (ys.get(edge.target()) - ys.get(edge.source())) * progress;
                    double distance = ys.get(id) - lineY;
                    double half = graph.height(id) / 2;
                    if (Math.abs(distance) < half + LINE_CLEARANCE) {
                        shift(id, (distance >= 0 ? 1 : -1) * (half + Node.HEIGHT / 2) - distance, f, ys);
                    }
                }
            }
        }
    }

    /**
     * Column by column: a card with several parents moves to the middle of them, taking its
     * subtree along, and cards that end up too close are pushed apart.
     */
    private void centerMergesAndSeparate(Graph graph, Map<String, Integer> layers, Forest f, double stepY,
                                         Map<String, Double> ys) {
        TreeMap<Integer, List<String>> columns = new TreeMap<>();
        ys.keySet().forEach(id -> columns.computeIfAbsent(layers.get(id), k -> new ArrayList<>()).add(id));
        for (List<String> column : columns.values()) {
            for (String id : column) {
                List<String> parents = graph.dependenciesOf(id);
                if (parents.size() >= 2) {
                    double top = parents.stream().mapToDouble(ys::get).min().orElseThrow();
                    double bottom = parents.stream().mapToDouble(ys::get).max().orElseThrow();
                    shift(id, (top + bottom) / 2 - ys.get(id), f, ys);
                }
            }
            column.sort(Comparator.comparingDouble((String id) -> ys.get(id)).thenComparing(Comparator.naturalOrder()));
            for (int i = 1; i < column.size(); i++) {
                double missing = ys.get(column.get(i - 1)) + (graph.height(column.get(i - 1)) + graph.height(column.get(i))) / 2
                        + rowGap - ys.get(column.get(i));
                if (missing > 0) {
                    shift(column.get(i), missing, f, ys);
                }
            }
        }
    }

    private void shift(String id, double delta, Forest f, Map<String, Double> ys) {
        ys.merge(id, delta, Double::sum);
        f.children.get(id).forEach(child -> shift(child, delta, f, ys));
    }

    private void distribute(Graph graph, Forest f, double stepY, Map<String, Double> ys) {
        ys.clear();
        double[] cursor = {0};
        for (String root : f.roots) {
            place(graph, root, f, ys, cursor, 0);
            cursor[0] += stepY * 0.5;
        }
    }

    /** @param carried the tallest card of the single-child chain above, which shares this row */
    private double place(Graph graph, String id, Forest f, Map<String, Double> ys, double[] cursor, double carried) {
        List<String> children = f.children.get(id);
        double y;
        if (children.isEmpty()) {
            // Each row is as tall as its tallest card, so a thin card leaves no hole and a tall one no overlap.
            double height = Math.max(carried, graph.height(id));
            y = cursor[0] + (height - Node.HEIGHT) / 2;
            cursor[0] += height + rowGap;
        } else {
            double passed = children.size() == 1 ? Math.max(carried, graph.height(id)) : 0;
            double first = place(graph, children.getFirst(), f, ys, cursor, passed);
            double last = first;
            for (String child : children.subList(1, children.size())) {
                last = place(graph, child, f, ys, cursor, passed);
            }
            y = (first + last) / 2;
        }
        ys.put(id, y);
        return y;
    }

    /** Moves each card toward the mean height of its prerequisites, so fewer arrows cross. */
    private void reorder(Graph graph, Forest f, Map<String, Double> ys) {
        Comparator<String> order = Comparator
                .comparingDouble((String id) -> graph.dependenciesOf(id).stream()
                        .mapToDouble(ys::get).average().orElse(ys.get(id)))
                .thenComparing(Comparator.naturalOrder());
        f.roots.sort(order);
        f.children.values().forEach(list -> list.sort(order));
    }
}
