package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.Card;
import io.github.luanfrombrazil.secondbrain.track.StateOption.Category;
import io.github.luanfrombrazil.secondbrain.track.Track;
import io.github.luanfrombrazil.secondbrain.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Ordenar and Exibir in the menu of a track change the side explorer, with no window shown.
 * Only runs with: mvn test -Dcapture=true -Dtest=ExplorerOrderTreeTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ExplorerOrderTreeTest {

    @TempDir
    Path root;

    @Test
    void theTreeFollowsTheGraphAndLeavesOutTheHiddenStates() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Matemática");
            LevelEditor setup = new LevelEditor(vault, track);
            Card series = setup.createCard("Séries", null);
            Card integrals = setup.createCard("Integrais", null);
            Card limits = setup.createCard("Limites", null);
            Card derivatives = setup.createCard("Derivadas", null);
            setup.connect(limits.id(), derivatives.id());
            setup.connect(derivatives.id(), integrals.id());
            setup.connect(integrals.id(), series.id());
            setup.setState(limits, track.firstOption(Category.DONE).orElseThrow().id());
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
                    MainView view = new MainView(vault);
                    new Scene(view, 1200, 800);
                    view.changeExplorerOrder(track, t -> ExplorerOrder.setSorted(t, true));
                    check(List.of("Matemática", "  Limites", "  Derivadas", "  Integrais", "  Séries"), view.explorerLabels());
                    view.changeExplorerOrder(track, t -> ExplorerOrder.setHidden(t, Category.BLOCKED, true));
                    view.changeExplorerOrder(track, t -> ExplorerOrder.setHidden(t, Category.DONE, true));
                    check(List.of("Matemática", "  Derivadas"), view.explorerLabels());
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    private static void check(List<String> expected, List<String> actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("explorer " + actual + ", expected " + expected);
        }
    }
}
