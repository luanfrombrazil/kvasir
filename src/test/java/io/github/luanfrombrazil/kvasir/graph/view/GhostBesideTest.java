package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A suggestion's copy of a card stands to the right of where the layout put the card: it pushes
 * nothing, and passes of the layout one after another leave every card where the first put it.
 */
class GhostBesideTest {

    @Test
    void tenPassesWithAGhostLeaveEveryCardInPlace() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                io.github.luanfrombrazil.kvasir.ui.Fonts.load();
                List<Node> nodes = List.of(new Node("a", null, null), new Node("b", null, null), new Node("c", null, null),
                        new Node("d", null, null));
                List<Edge> arrows = List.of(new Edge("a", "b"), new Edge("a", "c"), new Edge("b", "d"));
                Map<String, double[]> alone = places(view(nodes, arrows, Map.of()), List.of("a", "b", "c", "d"));
                List<Node> withGhost = new ArrayList<>(nodes);
                withGhost.add(new Node("ghost-b", null, null));
                List<Edge> ghostArrows = new ArrayList<>(arrows);
                ghostArrows.add(new Edge("a", "ghost-b"));
                GraphView view = view(withGhost, ghostArrows, Map.of("ghost-b", "b"));
                Map<String, double[]> first = places(view, List.of("a", "b", "c", "d", "ghost-b"));
                for (String id : alone.keySet()) {
                    assertEquals(alone.get(id)[0], first.get(id)[0], 1e-6, "the ghost pushed " + id);
                    assertEquals(alone.get(id)[1], first.get(id)[1], 1e-6, "the ghost pushed " + id);
                }
                assertEquals(first.get("b")[0] + Node.WIDTH + 40, first.get("ghost-b")[0], 1e-6);
                assertEquals(first.get("b")[1], first.get("ghost-b")[1], 1e-6);
                // The ghost takes room: the cards right of its card move aside, none is under it.
                GraphView.Visual ghost = view.visuals.get("ghost-b");
                GraphView.Visual after = view.visuals.get("d");
                assertEquals(view.visuals.get("b").targetX + Node.WIDTH + 40, ghost.targetX, 1e-6);
                assertEquals(first.get("d")[0] + Node.WIDTH + 40, after.targetX, 1e-6, "the card after it did not move aside");
                assertEquals(true, ghost.targetX + Node.WIDTH / 2 <= after.targetX - Node.WIDTH / 2,
                        "the ghost is over the card after it");
                for (int pass = 0; pass < 10; pass++) {
                    view.recompute();
                    view.settle();
                    Map<String, double[]> now = places(view, List.copyOf(first.keySet()));
                    for (String id : first.keySet()) {
                        assertEquals(first.get(id)[0], now.get(id)[0], 1e-6, id + " moved on pass " + pass);
                        assertEquals(first.get(id)[1], now.get(id)[1], 1e-6, id + " moved on pass " + pass);
                    }
                }
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    private static GraphView view(List<Node> nodes, List<Edge> arrows, Map<String, String> beside) {
        GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
        view.stopAnimation();
        new Scene(view, 1200, 700);
        view.resize(1200, 700);
        view.layout();
        Map<String, CardData> cards = new LinkedHashMap<>();
        nodes.forEach(n -> cards.put(n.id(), new CardData(n.id(), n.id(), Color.GRAY, 0, 0.5, List.of(), List.of(),
                false, false, false, false)));
        view.setProposals(Map.of(), Map.of(), beside);
        view.show(new Graph(nodes, arrows, List.of()), cards, List.of());
        view.settle();
        return view;
    }

    private static Map<String, double[]> places(GraphView view, List<String> ids) {
        Map<String, double[]> places = new LinkedHashMap<>();
        for (String id : ids) {
            GraphView.Visual v = view.visuals.get(id);
            places.put(id, new double[]{v.baseX, v.baseY});
        }
        return places;
    }
}
