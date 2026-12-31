package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.graph.view.Proposal;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A link dragged to or from the ghost of a suggestion of the author is not a link (N-20). No window opens. */
class AuthorGhostLinkTest {

    @TempDir
    Path root;

    @Test
    void aLinkWithTheGhostOfTheAuthorIsNotWritten() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = new LevelEditor(vault, track).createCard("Limites", null);
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    MainView view = new MainView(vault);
                    new Scene(view, 1200, 800);
                    view.openTrack(track);
                    view.connect(card.id(), Proposal.AUTHOR + "derivadas");
                    view.connect(Proposal.AUTHOR + "derivadas", card.id());
                    assertEquals(Set.of(), card.links(), "a link to the ghost of the author was written");
                    view.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }
}
