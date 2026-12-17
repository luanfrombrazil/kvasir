package io.github.luanfrombrazil.secondbrain.graph.view;

import io.github.luanfrombrazil.secondbrain.graph.lab.Samples;
import io.github.luanfrombrazil.secondbrain.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.secondbrain.graph.view.data.Look;
import javafx.application.Platform;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** The closed Atividade: the circle before the name marks it done, and the ˅ opens it, as on the other cards. */
class ClosedTaskCircleTest {

    @Test
    void theCircleOfAClosedActivityIsAControl() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
                view.stopAnimation();
                new Scene(view, 1300, 820);
                view.resize(1300, 820);
                view.layout();
                Samples.Sample sample = Samples.shapes();
                view.show(sample.graph(), sample.cards(), sample.pointNotes());
                view.settle();
                view.frameImmediately();
                view.camera().zoomAtCursor(650, 410, 1 / view.camera().scale());
                view.camera().centerOn(0, 80, 1300, 820);
                view.camera().jumpToTarget();
                view.settle();
                view.drawNow();
                long tasks = sample.cards().values().stream().filter(c -> c.look() instanceof Look.Task).count();
                long circles = view.controls().stream().filter(c -> c.kind() == GraphRenderer.Control.Kind.DONE)
                        .filter(c -> sample.cards().get(c.cardId()).look() instanceof Look.Task).count();
                if (tasks == 0 || circles != tasks) {
                    throw new AssertionError(circles + " circles for " + tasks + " activities");
                }
                long arrows = view.controls().stream().filter(c -> c.kind() == GraphRenderer.Control.Kind.EXPAND)
                        .filter(c -> sample.cards().get(c.cardId()).look() instanceof Look.Task).count();
                if (arrows != tasks) {
                    throw new AssertionError(arrows + " ˅ for " + tasks + " activities");
                }
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(60, TimeUnit.SECONDS);
    }
}
