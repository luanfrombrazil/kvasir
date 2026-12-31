package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.Point;
import io.github.luanfrombrazil.kvasir.graph.layout.Layout;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.kvasir.graph.layout.force.ForceLayout;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.graph.view.shape.ExpandedForms;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The room an open Módulo takes (N-10): a drag and the force layout count from where the cards are drawn. */
class OpenModuloRoomTest {

    @Test
    void theColumnUnderTheMouseIsTheOneDrawnThere() throws Exception {
        onFx(() -> {
            GraphView view = view(new DependencyLayout());
            GraphView.Visual after = view.visuals.get("x");
            assertTrue(after.targetX > after.baseX, "the open Módulo did not push the card after it");
            assertEquals(1, view.columnUnder(after.targetX, "x"), "the column drawn under the mouse is not the one taken");
        });
    }

    @Test
    void theForceLayoutDoesNotPushTheCardsAgainAtEachPass() throws Exception {
        onFx(() -> {
            GraphView view = view(new ForceLayout());
            // The loose card far to the right of the Módulo feels no force: only the room moves it, once.
            double first = view.visuals.get("y").baseX;
            for (int pass = 0; pass < 4; pass++) {
                view.recompute();
                view.settle();
            }
            double grown = ExpandedForms.size(module())[0] - Node.WIDTH;
            double now = view.visuals.get("y").baseX;
            assertTrue(Math.abs(now - first) < grown / 2, "the room of the Módulo was added again: " + first + " -> " + now);
            assertEquals(now + grown, view.visuals.get("y").targetX, 1e-6, "the room is not drawn");
        });
    }

    private static CardData module() {
        return new CardData("m", "Derivadas", Color.GRAY, 0, 0.5, List.of(), List.of(), true, false, false, false,
                new Look.Container(List.of(), 0, 0), null, null);
    }

    private static GraphView view(Layout layout) {
        io.github.luanfrombrazil.kvasir.ui.Fonts.load();
        GraphView view = new GraphView(new ViewParameters(), layout);
        view.stopAnimation();
        new Scene(view, 1200, 700);
        view.resize(1200, 700);
        view.layout();
        Map<String, CardData> cards = new LinkedHashMap<>();
        cards.put("m", module());
        cards.put("x", new CardData("x", "Regra da cadeia", Color.GRAY, 0, 0.5, List.of(), List.of(), false, false,
                false, false));
        // Far from the others, a loose card feels no force: it stays where each pass starts it.
        cards.put("y", new CardData("y", "Solto", Color.GRAY, 0, 0.5, List.of(), List.of(), false, false, false, false));
        view.show(new Graph(List.of(new Node("m", null, null), new Node("x", null, null),
                new Node("y", null, new Point(3000, 0))), List.of(new Edge("m", "x")),
                List.of()), cards, List.of());
        view.settle();
        view.setExpanded("m", true);
        view.makeRoom();
        view.settle();
        return view;
    }

    private interface Step {
        void run() throws Exception;
    }

    private static void onFx(Step step) throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                step.run();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }
}
