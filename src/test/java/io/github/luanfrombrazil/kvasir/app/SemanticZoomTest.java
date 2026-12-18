package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.graph.layout.Layout;
import io.github.luanfrombrazil.kvasir.graph.layout.Layouts;
import io.github.luanfrombrazil.kvasir.graph.view.ViewParameters;
import io.github.luanfrombrazil.kvasir.graph.view.camera.ZoomLevel;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The semantic zoom is fixed for the whole system, at the levels 5, 25 and 45 of the old setting. */
class SemanticZoomTest {

    @Test
    void theThresholdsAreFixedAndASavedValueIsIgnored() {
        assertArrayEquals(new double[]{0.14, 0.4125, 0.7025}, ViewParameters.ZOOM_THRESHOLDS);
        List<Layout> layouts = Layouts.createAll();
        ViewParameters view = new ViewParameters();
        GraphSettingsWindow.apply(Map.of("zoom0", 0.9, "zoom1", 1.2, "zoom2", 1.4), layouts, view);
        assertArrayEquals(ViewParameters.ZOOM_THRESHOLDS, view.zoomThresholds);
        Map<String, Object> saved = GraphSettingsWindow.collect(layouts, view);
        assertTrue(saved.keySet().stream().noneMatch(key -> key.startsWith("zoom")), "zoom keys are still saved: " + saved);
        assertEquals(ZoomLevel.FARTHEST, ZoomLevel.forScale(0.10, ZoomLevel.FARTHEST, view.zoomThresholds));
        assertEquals(ZoomLevel.FAR, ZoomLevel.forScale(0.30, ZoomLevel.FARTHEST, view.zoomThresholds));
        assertEquals(ZoomLevel.MEDIUM, ZoomLevel.forScale(0.50, ZoomLevel.FAR, view.zoomThresholds));
        assertEquals(ZoomLevel.NEAR, ZoomLevel.forScale(0.80, ZoomLevel.MEDIUM, view.zoomThresholds));
    }

    @Test
    void theGraphPageHasNoSemanticZoom() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                VBox page = GraphSettingsWindow.pane(Layouts.createAll(), new ViewParameters(), layout -> {
                }, () -> {
                });
                assertTrue(page.lookupAll(".label").stream().noneMatch(n -> n instanceof Label label
                        && label.getText().contains("Zoom")), "the page still shows the semantic zoom");
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(20, TimeUnit.SECONDS);
    }
}
