package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Configurações › Estados: no category to choose, and no trash on the four base states. */
class StatesPageTest {

    @TempDir
    Path root;

    @Test
    void theStatesPageHasNoCategoryAndKeepsTheBaseStates() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            TrackOptions options = new TrackOptions(vault, track);
            StateOption mine = options.addState("Revisando", "#123456");
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    VBox page = SettingsPages.statesPage(track, options, change -> {
                        try {
                            change.run();
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                    }, () -> {
                    });
                    assertTrue(page.lookupAll(".combo-box").stream().noneMatch(n -> n instanceof ComboBox<?>),
                            "no category to choose");
                    long shown = page.lookupAll(".state-remove").stream().filter(Node::isVisible).count();
                    assertEquals(1, shown, "only " + mine.name() + " can be deleted");
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(20, TimeUnit.SECONDS);
        }
    }
}
