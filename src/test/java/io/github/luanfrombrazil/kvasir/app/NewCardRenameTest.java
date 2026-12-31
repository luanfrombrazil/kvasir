package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * A new card is born with its title being edited where it was made: typing a name and Enter
 * names it, with no other click, in the graph, the explorer and the board.
 * Only runs with: mvn test -Dcapture=true -Dtest=NewCardRenameTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class NewCardRenameTest {

    @TempDir
    Path root;

    @Test
    void aNewCardIsNamedWhereItWasMade() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            new LevelEditor(vault, track).createCard("Primeiro", null);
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
                    javafx.stage.Stage stage = new javafx.stage.Stage();
                    stage.setScene(scene);
                    stage.show();
                    // The graph: Novo › Card, then the name.
                    view.showView("graph");
                    view.createCardAt(0, 0, 400, 300, null);
                    waitFor(() -> field(scene) != null, () -> {
                        typeAndEnter(scene, "Teste");
                        expectTitle(track, "Teste");
                        // The explorer: the + of the track.
                        view.createCardInTrack(track);
                        waitFor(() -> field(scene) != null, () -> {
                            typeAndEnter(scene, "Teste E");
                            expectTitle(track, "Teste E");
                            // The board: Novo card of a column.
                            view.showKanban(true);
                            view.createCardIn(null);
                            waitFor(() -> field(scene) != null, () -> {
                                typeAndEnter(scene, "Teste K");
                                expectTitle(track, "Teste K");
                                // Esc keeps "Novo card", and the card stays.
                                view.createCardIn(null);
                                waitFor(() -> field(scene) != null, () -> {
                                    field(scene).fireEvent(new javafx.scene.input.KeyEvent(
                                            javafx.scene.input.KeyEvent.KEY_PRESSED, "", "",
                                            javafx.scene.input.KeyCode.ESCAPE, false, false, false, false));
                                    expectTitle(track, "Novo card");
                                    done.complete(null);
                                }, done);
                            }, done);
                        }, done);
                    }, done);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    private static TextField field(Scene scene) {
        for (javafx.scene.Node node : scene.getRoot().lookupAll(".rename-field")) {
            if (node instanceof TextField field && field.isVisible() && field.getScene() != null) {
                return field;
            }
        }
        return null;
    }

    private static void typeAndEnter(Scene scene, String name) {
        TextField field = field(scene);
        if (!"Novo card".equals(field.getSelectedText())) {
            throw new AssertionError("The name was not all selected: " + field.getSelectedText());
        }
        field.replaceSelection(name);
        field.fireEvent(new javafx.event.ActionEvent());
    }

    private static void expectTitle(Track track, String title) {
        Card last = track.cards().getLast();
        if (!title.equals(last.title())) {
            throw new AssertionError("Expected " + title + ", got " + last.title());
        }
    }

    private interface Step {
        void run() throws Exception;
    }

    /** Waits on the FX thread, a pulse at a time, then goes on. */
    private static void waitFor(BooleanSupplier ready, Step then, CompletableFuture<Void> done) {
        javafx.animation.AnimationTimer timer = new javafx.animation.AnimationTimer() {
            private final long start = System.nanoTime();

            @Override
            public void handle(long now) {
                if (ready.getAsBoolean()) {
                    stop();
                    try {
                        then.run();
                    } catch (Throwable e) {
                        done.completeExceptionally(e);
                    }
                } else if (now - start > 5_000_000_000L) {
                    stop();
                    done.completeExceptionally(new AssertionError("Timed out waiting for the name field"));
                }
            }
        };
        timer.start();
    }
}
