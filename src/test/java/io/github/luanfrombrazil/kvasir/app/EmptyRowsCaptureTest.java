package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TreeCell;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The mouse over the empty room under the explorer's list shows nothing; over a row, it does.
 * Only runs with: mvn test -Dcapture=true -Dtest=EmptyRowsCaptureTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class EmptyRowsCaptureTest {

    @TempDir
    Path root;

    @Test
    void onlyRowsWithSomethingLightUp() throws Exception {
        try (Vault vault = Vault.open(root)) {
            vault.createTrack("Engenharia");
            CompletableFuture<Void> finished = new CompletableFuture<>();
            Platform.startup(() -> {
                try {
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1200, 760);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    view.applyCss();
                    view.layout();
                    int empty = 0;
                    int filled = 0;
                    for (Node node : view.lookupAll(".explorer .tree-cell")) {
                        TreeCell<?> cell = (TreeCell<?>) node;
                        cell.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), true);
                        cell.applyCss();
                        boolean lit = cell.getBackground() != null && cell.getBackground().getFills().stream()
                                .anyMatch(f -> !(f.getFill() instanceof Color c) || c.getOpacity() > 0);
                        if (lit == cell.isEmpty()) {
                            throw new AssertionError((cell.isEmpty() ? "An empty row lights up: " : "A row does not light up: ") + cell);
                        }
                        empty += cell.isEmpty() ? 1 : 0;
                        filled += cell.isEmpty() ? 0 : 1;
                    }
                    if (empty == 0 || filled == 0) {
                        throw new AssertionError(empty + " empty rows and " + filled + " filled");
                    }
                    finished.complete(null);
                } catch (Throwable e) {
                    finished.completeExceptionally(e);
                }
            });
            finished.get(60, TimeUnit.SECONDS);
        }
    }
}
