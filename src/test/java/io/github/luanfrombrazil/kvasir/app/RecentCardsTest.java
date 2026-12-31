package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Recentes of the Início show each card by the title it has now (N-45). */
class RecentCardsTest {

    @TempDir
    Path root;

    @Test
    void aRecentCardRenamedInTheAppOrOutsideShowsItsNewName() throws Exception {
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
                    view.openHome();
                    assertTrue(titles(view).contains("Limites"), "the Início: " + titles(view));

                    // In the app, while the Início is on screen.
                    view.renameCard(card.id(), 100, 100, 200);
                    TextField field = (TextField) view.graphArea.lookup(".rename-field");
                    field.setText("Limites laterais");
                    field.fireEvent(new javafx.event.ActionEvent());
                    assertTrue(titles(view).contains("Limites laterais"), "renamed in the app: " + titles(view));

                    // Outside the app.
                    Path file = root.resolve(track.folder()).resolve(".properties/cards/" + card.id() + ".yaml");
                    Files.writeString(file, Files.readString(file).replace("Limites laterais", "Limites de fora"));
                    view.outside.seen(file);
                    view.outside.apply();
                    assertTrue(titles(view).contains("Limites de fora"), "renamed outside: " + titles(view));
                    view.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    /** The titles the Início shows; outside a window the scroll has no skin, so its content is read itself. */
    private static List<String> titles(MainView view) {
        return view.homeView.getContent().lookupAll(".home-title").stream().map(Node.class::cast)
                .filter(Label.class::isInstance).map(n -> ((Label) n).getText()).toList();
    }
}
