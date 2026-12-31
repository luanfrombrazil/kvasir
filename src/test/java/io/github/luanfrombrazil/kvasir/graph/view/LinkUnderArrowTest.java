package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Two cards with an arrow and also a link between them show the arrow alone: the link is not drawn over it. */
class LinkUnderArrowTest {

    private static final List<Edge> ARROWS = List.of(new Edge("a", "b"));

    @Test
    void theArrowWinsOverTheLinkOfTheSameTwoCards() throws Exception {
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
                // The link the other way round from the arrow, and one to a card no arrow reaches.
                WritableImage both = render(List.of(new Edge("b", "a"), new Edge("a", "c")));
                WritableImage arrowOnly = render(List.of(new Edge("a", "c")));
                WritableImage noLinks = render(List.of());
                assertTrue(same(both, arrowOnly), "the link of two cards an arrow joins is drawn over the arrow");
                assertFalse(same(arrowOnly, noLinks), "a link no arrow lies under is not drawn");
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    @Test
    void theLooseLinksAreTheOnesNoArrowJoins() {
        Graph graph = new Graph(List.of(new Node("a", null, null), new Node("b", null, null), new Node("c", null, null)),
                ARROWS, List.of(new Edge("a", "b"), new Edge("b", "a"), new Edge("c", "a")));
        assertEquals(List.of(new Edge("c", "a")), graph.looseLinks());
        assertEquals(3, graph.links().size(), "the links are all kept");
    }

    private static WritableImage render(List<Edge> links) {
        GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
        view.stopAnimation();
        new Scene(view, 900, 500);
        view.resize(900, 500);
        view.layout();
        Map<String, CardData> cards = new LinkedHashMap<>();
        for (String id : List.of("a", "b", "c")) {
            cards.put(id, new CardData(id, id, Color.GRAY, 0, 0.5, List.of(), List.of(), false, false, false, false));
        }
        view.show(new Graph(cards.keySet().stream().map(id -> new Node(id, null, null)).toList(), ARROWS, links),
                cards, List.of());
        view.settle();
        view.frameImmediately();
        view.camera().jumpToTarget();
        view.drawNow();
        return view.canvas().snapshot(null, null);
    }

    private static boolean same(WritableImage one, WritableImage other) {
        if (one.getWidth() != other.getWidth() || one.getHeight() != other.getHeight()) {
            return false;
        }
        for (int y = 0; y < (int) one.getHeight(); y++) {
            for (int x = 0; x < (int) one.getWidth(); x++) {
                if (one.getPixelReader().getArgb(x, y) != other.getPixelReader().getArgb(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }
}
