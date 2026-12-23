package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.view.camera.Camera;
import io.github.luanfrombrazil.kvasir.graph.layout.Layout;
import io.github.luanfrombrazil.kvasir.graph.layout.Layouts;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.kvasir.graph.lab.Samples;
import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.Point;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Generates screenshots. Only runs with: mvn test -Dcapture=true -Dtest=ScreenshotTest */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ScreenshotTest {

    private static final int WIDTH = 1500;
    private static final int HEIGHT = 900;

    @Test
    void capture() throws Exception {
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        CountDownLatch end = new CountDownLatch(1);
        Platform.startup(() -> {
            try {
                generate(folder);
            } catch (Exception e) {
                throw new RuntimeException(e);
            } finally {
                end.countDown();
            }
        });
        assertTrue(end.await(120, TimeUnit.SECONDS));
        if (failure != null) {
            throw failure;
        }
    }

    private AssertionError failure;

    private void generate(Path folder) throws IOException {
        for (Layout type : Layouts.createAll()) {
            capture(folder, type, 50, null, type.getClass().getSimpleName().toLowerCase());
        }
        capture(folder, new DependencyLayout(), 200, null, "dependency-200");
        capture(folder, new DependencyLayout(), 10, 0.08, "zoom-farthest");
        capture(folder, new DependencyLayout(), 10, 0.42, "zoom-far");
        capture(folder, new DependencyLayout(), 10, 0.72, "zoom-medium");
        capture(folder, new DependencyLayout(), 10, 1.0, "zoom-near");
        dragFromHandleCreatesConnection();
        dragSidewaysChoosesColumn(folder);
        captureLinkedElements(folder);
        captureLevelTransition(folder);
        benchmark();
    }

    /** Prints the milliseconds per frame, including the GPU work forced by the snapshot. */
    private void benchmark() {
        for (int size : new int[]{200, 2000, 10000}) {
            GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
            view.stopAnimation();
            new Scene(view, WIDTH, HEIGHT);
            view.resize(WIDTH, HEIGHT);
            view.layout();
            Samples.Sample sample = Samples.generate(size);
            view.show(sample.graph(), sample.cards(), sample.pointNotes());
            view.settle();
            double fit = view.camera().scale();
            for (double scale : new double[]{fit, 0.08, 0.2, 0.42, 0.72, 1.0}) {
                view.camera().zoomAtCursor(WIDTH / 2.0, HEIGHT / 2.0, scale / view.camera().scale());
                view.settle();
                report(view, size, scale, "stable");
                view.levelTransition = 0.5;
                report(view, size, scale, "transition");
                view.levelTransition = 1;
            }
        }
    }

    private void report(GraphView view, int size, double scale, String phase) {
        view.canvas().snapshot(null, null);
        long start = System.nanoTime();
        int frames = 10;
        for (int i = 0; i < frames; i++) {
            view.drawNow();
            view.canvas().snapshot(null, null);
        }
        System.out.printf("BENCH %5d cards  zoom %.3f  %-10s %6.1f ms  (%d drawn)%n",
                size, scale, phase, (System.nanoTime() - start) / 1e6 / frames, view.drawn());
    }

    private void captureLinkedElements(Path folder) throws IOException {
        GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
        view.stopAnimation();
        new Scene(view, WIDTH, HEIGHT);
        view.resize(WIDTH, HEIGHT);
        view.layout();
        Samples.Sample sample = Samples.generate(10);
        view.show(sample.graph(), sample.cards(), sample.pointNotes());
        view.settle();
        view.selected = "c0000";
        GraphView.Visual card = view.visuals.get("c0000");
        Camera c = view.camera();
        c.zoomAtCursor(c.screenX(card.x), c.screenY(card.y), 1 / c.scale());
        view.settle();
        if (!"c0000".equals(view.focus) || view.focusProgress != 1) {
            failure = new AssertionError("Linked elements did not reach the focused card: " + view.focus);
        }
        view.drawNow();
        ImageIO.write(toBuffered(view.canvas().snapshot(null, null)), "png", folder.resolve("linked-elements.png").toFile());
    }

    /** Halfway between the near and the medium level, both drawings of each card show at half strength. */
    private void captureLevelTransition(Path folder) throws IOException {
        GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
        view.stopAnimation();
        new Scene(view, WIDTH, HEIGHT);
        view.resize(WIDTH, HEIGHT);
        view.layout();
        Samples.Sample sample = Samples.generate(6);
        view.show(sample.graph(), sample.cards(), sample.pointNotes());
        view.settle();
        view.camera().zoomAtCursor(WIDTH / 2.0, HEIGHT / 2.0, 0.9 / view.camera().scale());
        view.settle();
        view.previousLevel = io.github.luanfrombrazil.kvasir.graph.view.camera.ZoomLevel.NEAR;
        view.level = io.github.luanfrombrazil.kvasir.graph.view.camera.ZoomLevel.MEDIUM;
        view.levelTransition = 0.5;
        view.drawNow();
        ImageIO.write(toBuffered(view.canvas().snapshot(null, null)), "png", folder.resolve("level-transition.png").toFile());
        view.levelTransition = 1;
    }

    private void dragFromHandleCreatesConnection() {
        GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
        view.stopAnimation();
        new Scene(view, WIDTH, HEIGHT);
        view.resize(WIDTH, HEIGHT);
        view.layout();
        Samples.Sample empty = Samples.generate(0);
        view.show(empty.graph(), empty.cards(), empty.pointNotes());
        view.createLooseCard(-300, 0);
        view.createLooseCard(300, 0);
        view.settle();
        Camera c = view.camera();
        double fromX = c.screenX(-300 + Node.WIDTH / 2);
        double fromY = c.screenY(0);
        double toX = c.screenX(300);
        fire(view, MouseEvent.MOUSE_PRESSED, fromX, fromY);
        fire(view, MouseEvent.MOUSE_DRAGGED, toX, fromY);
        fire(view, MouseEvent.MOUSE_RELEASED, toX, fromY);
        if (view.graph.connections().size() != 1 || view.graph.node("loose-1").fixed() != null) {
            failure = new AssertionError("Dragging from the handle did not connect: " + view.graph.connections());
        }

        view.createLooseCard(0, 600);
        view.settle();
        double startX = c.screenX(0);
        double startY = c.screenY(600);
        double endX = c.screenX(view.visuals.get("loose-1").x);
        double endY = c.screenY(view.visuals.get("loose-1").y);
        fire(view, MouseEvent.MOUSE_PRESSED, startX, startY, MouseButton.SECONDARY);
        fire(view, MouseEvent.MOUSE_DRAGGED, endX, endY, MouseButton.SECONDARY);
        fire(view, MouseEvent.MOUSE_RELEASED, endX, endY, MouseButton.SECONDARY);
        if (!view.graph.dependenciesOf("loose-1").equals(java.util.List.of("loose-3"))) {
            failure = new AssertionError("Right drag did not connect: " + view.graph.connections());
        }
    }

    /** D-83: a card dragged sideways snaps to a column, and only keeps it between its prerequisites and dependents. */
    private void dragSidewaysChoosesColumn(Path folder) throws IOException {
        DependencyLayout layout = new DependencyLayout();
        GraphView view = new GraphView(new ViewParameters(), layout);
        view.stopAnimation();
        new Scene(view, WIDTH, HEIGHT);
        view.resize(WIDTH, HEIGHT);
        view.layout();
        java.util.Map<String, CardData> cards = new java.util.LinkedHashMap<>();
        for (String id : java.util.List.of("a", "b", "c", "x", "f")) {
            cards.put(id, new CardData(id, "Card " + id, Palette.AVAILABLE, 0, 0.5,
                    java.util.List.of(), java.util.List.of(), false, false, false, false));
        }
        Graph graph = new Graph(java.util.List.of(new Node("a", null, null), new Node("b", null, null),
                new Node("c", null, null), new Node("x", null, null), new Node("f", null, new Point(0, 600))),
                java.util.List.of(new Edge("a", "b"), new Edge("b", "c")), java.util.List.of());
        view.show(graph, cards, java.util.List.of());
        view.settle();
        double step = layout.columnX(1);

        dragCard(view, "c", step, folder.resolve("column-drag.png"));
        // Past c, which depends on it: b slides back.
        dragCard(view, "b", 3 * step, null);
        double bAfterRefusal = view.visuals.get("b").targetX;
        dragCard(view, "a", -3 * step, null);
        // The loose card leaves the strip, which starts under the leftmost column.
        int stripColumn = layout.columnAt(view.visuals.get("x").targetX);
        dragCard(view, "x", step, null);
        // A loose card pinned where it was created leaves its point for the column.
        dragCard(view, "f", 2 * step, null);
        if (!java.util.Objects.equals(view.graph.node("c").column(), 3)
                || view.graph.node("b").column() != null || bAfterRefusal != step
                || !java.util.Objects.equals(view.graph.node("a").column(), -3)
                || !java.util.Objects.equals(view.graph.node("x").column(), stripColumn + 1)
                || !java.util.Objects.equals(view.graph.node("f").column(), 2)
                || view.graph.node("f").fixed() != null || view.visuals.get("f").targetX != 2 * step) {
            failure = new AssertionError("Sideways drag chose the wrong columns: "
                    + view.graph.nodes() + " b at " + bAfterRefusal);
        }

        Camera c = view.camera();
        double before = c.screenX(0);
        fire(view, MouseEvent.MOUSE_PRESSED, 5, 5);
        fire(view, MouseEvent.MOUSE_DRAGGED, 105, 5);
        fire(view, MouseEvent.MOUSE_RELEASED, 105, 5);
        view.settle();
        if (Math.abs(c.screenX(0) - before - 100) > 1) {
            failure = new AssertionError("Dragging empty space no longer pans the camera");
        }
    }

    private void dragCard(GraphView view, String id, double byWorldX, Path capture) throws IOException {
        Camera c = view.camera();
        GraphView.Visual visual = view.visuals.get(id);
        double x = c.screenX(visual.x);
        double y = c.screenY(visual.y);
        double toX = c.screenX(visual.x + byWorldX);
        fire(view, MouseEvent.MOUSE_PRESSED, x, y);
        fire(view, MouseEvent.MOUSE_DRAGGED, (x + toX) / 2, y + 40);
        fire(view, MouseEvent.MOUSE_DRAGGED, toX, y + 80);
        if (capture != null) {
            view.settle();
            view.drawNow();
            ImageIO.write(toBuffered(view.canvas().snapshot(null, null)), "png", capture.toFile());
        }
        fire(view, MouseEvent.MOUSE_RELEASED, toX, y + 80);
        view.settle();
    }

    private void fire(GraphView view, EventType<MouseEvent> type, double x, double y) {
        fire(view, type, x, y, MouseButton.PRIMARY);
    }

    private void fire(GraphView view, EventType<MouseEvent> type, double x, double y, MouseButton button) {
        Event.fireEvent(view.canvas(), new MouseEvent(type, x, y, x, y, button, 1, false, false, false, false,
                button == MouseButton.PRIMARY, false, button == MouseButton.SECONDARY, false, false, false, null));
    }

    private void capture(Path folder, Layout type, int size, Double zoom, String name) throws IOException {
        GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
        view.stopAnimation();
        new Scene(view, WIDTH, HEIGHT);
        view.resize(WIDTH, HEIGHT);
        view.layout();
        Samples.Sample sample = Samples.generate(size);
        view.show(sample.graph(), sample.cards(), sample.pointNotes());
        view.reorganize(type);
        view.settle();
        view.frameImmediately();
        if (zoom != null) {
            double factor = zoom / view.camera().scale();
            view.camera().zoomAtCursor(WIDTH / 2.0, HEIGHT / 2.0, factor);
        }
        view.settle();
        view.drawNow();
        WritableImage image = view.canvas().snapshot(null, null);
        ImageIO.write(toBuffered(image), "png", folder.resolve(name + ".png").toFile());
    }

    private BufferedImage toBuffered(WritableImage image) {
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        BufferedImage output = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        return output;
    }
}
