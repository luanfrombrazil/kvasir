package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.Point;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.kvasir.graph.view.camera.ZoomLevel;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.graph.view.shape.ExpandedForms;
import io.github.luanfrombrazil.kvasir.graph.view.shape.ExpandedModule;
import io.github.luanfrombrazil.kvasir.graph.view.shape.Frame;
import io.github.luanfrombrazil.kvasir.graph.view.shape.Pen;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** What an open card takes the clicks of, and when it closes off the screen (N-22). */
class OpenCardReachTest {

    @Test
    void theRowsHalfOutOfTheColumnTakeNoClickOutsideIt() throws Exception {
        onFx(() -> {
            io.github.luanfrombrazil.kvasir.ui.Fonts.load();
            List<Look.Item> items = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                items.add(new Look.Item("c" + i, 0, "Tarefa " + i, null, false, null));
            }
            CardData module = new CardData("modulo-n22", "Derivadas", Color.GRAY, 0, 0.5, List.of(), List.of(), true,
                    false, false, false, new Look.Container(List.of(), 0, 0, List.of(), null,
                    List.of(new Look.Section("Regra da cadeia", Color.GRAY, items))), null, null);
            double[] size = ExpandedForms.size(module);
            Canvas canvas = new Canvas(size[0] + 40, size[1] + 40);
            List<GraphRenderer.Control> controls = new ArrayList<>();
            Frame.Controls record = (cardId, kind, index, x, y, w, h) -> {
                controls.add(new GraphRenderer.Control(cardId, kind, index, x, y, w, h));
                return false;
            };
            Frame frame = new Frame(20, 20, size[0], size[1], 1, ZoomLevel.NEAR, false, true, false, record);
            // Painted once to know how far it scrolls, then scrolled past the margin, the title of the
            // section and half a line: the first task shows only in part.
            ExpandedForms.paint(new Pen().use(canvas.getGraphicsContext2D()), module, frame);
            ExpandedModule.scroll(module.id(), 54);
            assertTrue(ExpandedModule.offset(module.id()) == 54, "the column did not scroll");
            controls.clear();
            ExpandedForms.paint(new Pen().use(canvas.getGraphicsContext2D()), module, frame);
            GraphRenderer.Control column = controls.stream().filter(c -> c.kind() == GraphRenderer.Control.Kind.SCROLL)
                    .findFirst().orElseThrow();
            for (GraphRenderer.Control row : controls) {
                if (row.kind() == GraphRenderer.Control.Kind.TASK) {
                    assertTrue(row.y() >= column.y() - 1e-6 && row.y() + row.height() <= column.y() + column.height() + 1e-6,
                            "a row reaches outside the column: " + row + " in " + column);
                }
            }
        });
    }

    @Test
    void anOpenCardStaysOpenWhileAPartOfItShows() throws Exception {
        onFx(() -> {
            io.github.luanfrombrazil.kvasir.ui.Fonts.load();
            GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
            view.stopAnimation();
            new Scene(view, 1200, 700);
            view.resize(1200, 700);
            view.layout();
            List<CardData.Task> tasks = new ArrayList<>();
            for (int i = 0; i < 25; i++) {
                tasks.add(new CardData.Task("Tarefa " + i, false));
            }
            Map<String, CardData> cards = new LinkedHashMap<>();
            cards.put("a", new CardData("a", "Lista", Color.GRAY, 0, 0.5, tasks, List.of(), false, true, false, false));
            view.show(new Graph(List.of(new Node("a", null, new Point(0, 0))), List.of(), List.of()), cards, List.of());
            view.settle();
            view.setExpanded("a", true);
            // The middle of the closed card is far above the screen; the open card still comes down into it.
            GraphView.Visual a = view.visuals.get("a");
            view.camera().centerOn(a.x, a.y + 650, 1200, 700);
            view.camera().jumpToTarget();
            view.drawNow();
            assertTrue(view.isExpanded("a"), "the open card closed while a part of it was on the screen");
        });
    }

    @Test
    void aChipUnderTheOpenCardTakesNoClick() throws Exception {
        onFx(() -> {
            io.github.luanfrombrazil.kvasir.ui.Fonts.load();
            GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
            view.stopAnimation();
            new Scene(view, 1200, 700);
            view.resize(1200, 700);
            view.layout();
            List<CardData.Task> tasks = new ArrayList<>();
            for (int i = 0; i < 25; i++) {
                tasks.add(new CardData.Task("Tarefa " + i, false));
            }
            Map<String, CardData> cards = new LinkedHashMap<>();
            cards.put("a", new CardData("a", "Lista", Color.GRAY, 0, 0.5, tasks, List.of(), false, true, false, false));
            view.show(new Graph(List.of(new Node("a", null, new Point(0, 0))), List.of(), List.of()), cards, List.of());
            view.setGhosts(Map.of("a", List.of("Um", "Dois", "Três", "Quatro")));
            view.settle();
            GraphView.Visual a = view.visuals.get("a");
            view.camera().centerOn(a.x, a.y + 200, 1200, 700);
            view.camera().jumpToTarget();
            view.settle();
            view.drawNow();
            // The fourth chip is below the closed card, where the open card will cover it.
            double x = view.camera().screenX(a.x);
            double y = view.camera().screenY(a.y + GraphRenderer.height(cards.get("a")) / 2 + 20 + 28);
            assertTrue(view.ghostAt(x, y) != null, "the chip below the closed card is not there to click");
            view.setExpanded("a", true);
            view.drawNow();
            assertTrue(view.ghostAt(x, y) == null, "a chip covered by the open card took the click");
        });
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
