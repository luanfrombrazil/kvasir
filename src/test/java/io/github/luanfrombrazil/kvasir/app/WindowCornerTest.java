package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.ui.WindowFrame;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Maximized, the close button takes the corner pixel of the window and every window button
 * reaches its top pixel. Only runs with: mvn test -Dcapture=true -Dtest=WindowCornerTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class WindowCornerTest {

    @TempDir
    Path root;

    @Test
    void theCloseButtonTakesTheCornerWhenMaximized() throws Exception {
        try (Vault vault = Vault.open(root)) {
            vault.createTrack("Cálculo");
            CompletableFuture<Void> done = new CompletableFuture<>();
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.runLater(() -> {
                try {
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1200, 800);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    javafx.stage.Stage stage = new javafx.stage.Stage(javafx.stage.StageStyle.UNDECORATED);
                    stage.setScene(scene);
                    stage.show();
                    WindowFrame.toggleMaximize(stage);
                    view.applyCss();
                    view.layout();
                    double width = scene.getWidth();
                    for (Node button : view.lookupAll(".window-button")) {
                        Bounds box = button.localToScene(button.getBoundsInLocal());
                        if (box.getMinY() > 0.5) {
                            throw new AssertionError("A window button does not reach the top: " + box);
                        }
                        if (button.getStyleClass().contains("window-close") && box.getMaxX() < width - 0.5) {
                            throw new AssertionError("The close button does not reach the corner: " + box + " of " + width);
                        }
                    }
                    WindowFrame.toggleMaximize(stage);
                    view.applyCss();
                    view.layout();
                    Node close = view.lookup(".window-close");
                    if (close.localToScene(close.getBoundsInLocal()).getMaxX() > scene.getWidth() - 0.5) {
                        throw new AssertionError("Restored, the window has its border again");
                    }
                    stage.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(30, TimeUnit.SECONDS);
        }
    }
}
