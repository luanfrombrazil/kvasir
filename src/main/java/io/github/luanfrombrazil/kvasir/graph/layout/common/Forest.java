package io.github.luanfrombrazil.kvasir.graph.layout.common;

import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.Point;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The connected nodes, organized as trees. Each node has a main parent, chosen from the layer
 * right before it. Other dependencies remain connections but do not decide the position.
 */
public final class Forest {

    public final List<String> roots = new ArrayList<>();
    public final Map<String, List<String>> children = new HashMap<>();
    private final Map<String, Integer> leaves = new HashMap<>();

    public Forest(Graph graph) {
        this(graph, connectedLayers(graph));
    }

    /**
     * @param layers the layer of each node to arrange, such as the columns of the dependency layout;
     *               the main parent is the first prerequisite in the closest layer before it
     */
    public Forest(Graph graph, Map<String, Integer> layers) {
        Comparator<String> order = Comparator.naturalOrder();
        for (Node node : graph.nodes()) {
            if (!layers.containsKey(node.id())) {
                continue;
            }
            children.putIfAbsent(node.id(), new ArrayList<>());
            String parent = graph.dependenciesOf(node.id()).stream()
                    .filter(layers::containsKey)
                    .max(Comparator.comparingInt(layers::get))
                    .orElse(null);
            if (parent == null) {
                roots.add(node.id());
                continue;
            }
            children.computeIfAbsent(parent, p -> new ArrayList<>()).add(node.id());
        }
        roots.sort(order);
        children.values().forEach(list -> list.sort(order));
        roots.forEach(this::countLeaves);
    }

    private static Map<String, Integer> connectedLayers(Graph graph) {
        Map<String, Integer> layers = new HashMap<>();
        graph.nodes().stream().filter(node -> !graph.loose(node.id()))
                .forEach(node -> layers.put(node.id(), graph.layer(node.id())));
        return layers;
    }

    private int countLeaves(String id) {
        int total = children.get(id).stream().mapToInt(this::countLeaves).sum();
        int result = Math.max(1, total);
        leaves.put(id, result);
        return result;
    }

    public int leaves(String id) {
        return leaves.get(id);
    }
}
