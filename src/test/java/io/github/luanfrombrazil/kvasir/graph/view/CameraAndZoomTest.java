package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.view.camera.ZoomLevel;
import io.github.luanfrombrazil.kvasir.graph.view.camera.Camera;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.view.backdrop.common.TwoLevelGrid;
import javafx.application.Platform;
import javafx.scene.canvas.Canvas;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CameraAndZoomTest {

    @Test
    void zoomedAllTheWayInACardIsReadAtItsBestAndTheGridHasItsLargeSquares() throws Exception {
        Camera camera = new Camera();
        camera.zoomAtCursor(0, 0, 1000);
        camera.jumpToTarget();
        assertEquals(249, Node.WIDTH * camera.scale(), 2, "the width of a card at the closest zoom");
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<List<Double>> drawn = new CompletableFuture<>();
        Platform.runLater(() -> {
            List<Double> steps = new ArrayList<>();
            TwoLevelGrid.draw(new Canvas(10, 10).getGraphicsContext2D(), camera, (step, x0, y0) -> steps.add(step));
            drawn.complete(steps);
        });
        // The smaller squares, faint, and the larger ones, as the closest zoom showed them before.
        List<Double> steps = drawn.get(30, TimeUnit.SECONDS);
        assertEquals(23, steps.get(0), 0.5);
        assertEquals(115, steps.get(1), 0.5);
    }

    @Test
    void aStoppedCameraStaysWhereItIs() {
        Camera camera = new Camera();
        camera.centerOn(500, 300, 1000, 800);
        camera.update(0.02);
        double x = camera.screenX(0);
        camera.stop();
        for (int i = 0; i < 20; i++) {
            camera.update(0.02);
        }
        assertEquals(x, camera.screenX(0), 1e-9);
    }

    private static final double[] THRESHOLDS = {0.14, 0.55, 0.86};

    @Test
    void centerOnPutsThePointInTheMiddleAndKeepsTheZoom() {
        Camera c = new Camera();
        c.zoomAtCursor(0, 0, 0.5);
        c.jumpToTarget();
        c.centerOn(300, -200, 1000, 600);
        c.jumpToTarget();
        assertEquals(500, c.screenX(300), 1e-9);
        assertEquals(300, c.screenY(-200), 1e-9);
        assertEquals(0.5, c.scale(), 1e-9);
    }

    @Test
    void curveIsCutAtTheRequestedDistanceFromItsEnd() {
        double[] xs = {0, 100, 100, 200};
        double[] ys = {0, 0, 100, 100};
        double t = GraphRenderer.parameterAtDistance(xs, ys, 20);
        double x = GraphRenderer.subcurve(xs, t)[3];
        double y = GraphRenderer.subcurve(ys, t)[3];
        assertEquals(20, Math.hypot(200 - x, 100 - y), 1e-6);
        assertEquals(200, GraphRenderer.subcurve(xs, 1)[3], 1e-9);
    }

    @Test
    void connectionsFadeWithDistanceFromTheScreen() {
        assertEquals(1, GraphRenderer.closeness(500, 300, 1000, 600));
        assertEquals(0.5, GraphRenderer.closeness(1375, 300, 1000, 600), 1e-9);
        assertEquals(0, GraphRenderer.closeness(-5000, 300, 1000, 600));
    }

    @Test
    void linkedElementSlotsDoNotOverlapEachOtherOrTheCard() {
        double chipWidth = 150;
        double chipHeight = 40;
        for (int i = 0; i < 30; i++) {
            double[] a = GraphRenderer.slotOffset(i, Node.HEIGHT);
            assertTrue(Math.abs(a[1]) >= Node.HEIGHT / 2 + chipHeight / 2);
            for (int j = i + 1; j < 30; j++) {
                double[] b = GraphRenderer.slotOffset(j, Node.HEIGHT);
                assertTrue(Math.abs(a[0] - b[0]) >= chipWidth || Math.abs(a[1] - b[1]) >= chipHeight);
            }
        }
    }

    @Test
    void zoomKeepsPointUnderCursor() {
        Camera c = new Camera();
        c.drag(120, -40);
        double worldX = c.worldX(300);
        double worldY = c.worldY(200);
        c.zoomAtCursor(300, 200, 1.7);
        c.jumpToTarget();
        assertEquals(worldX, c.worldX(300), 1e-9);
        assertEquals(worldY, c.worldY(200), 1e-9);
    }

    @Test
    void eachScaleMapsToTheRightLevel() {
        assertEquals(ZoomLevel.FARTHEST, ZoomLevel.forScale(0.05, ZoomLevel.MEDIUM, THRESHOLDS));
        assertEquals(ZoomLevel.FAR, ZoomLevel.forScale(0.42, ZoomLevel.MEDIUM, THRESHOLDS));
        assertEquals(ZoomLevel.MEDIUM, ZoomLevel.forScale(0.72, ZoomLevel.MEDIUM, THRESHOLDS));
        assertEquals(ZoomLevel.NEAR, ZoomLevel.forScale(1, ZoomLevel.MEDIUM, THRESHOLDS));
    }

    @Test
    void hysteresisHoldsLevelNearThreshold() {
        assertEquals(ZoomLevel.MEDIUM, ZoomLevel.forScale(0.87, ZoomLevel.MEDIUM, THRESHOLDS));
        assertEquals(ZoomLevel.NEAR, ZoomLevel.forScale(0.84, ZoomLevel.NEAR, THRESHOLDS));
    }
}
