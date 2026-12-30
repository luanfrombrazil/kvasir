package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * Novo › Vídeo asks for the link, and nothing but a link takes the new card away (D-111);
 * Adicionar › puts the keyboard in the field of its section, even with another card open.
 * Only runs with: mvn test -Dcapture=true -Dtest=NewVideoAndAddFocusTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class NewVideoAndAddFocusTest {

    @TempDir
    Path root;

    @Test
    void aNewVideoWithNoLinkIsNotKept() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            new LevelEditor(vault, track).createCard("Primeiro", null);
            run(track, vault, (view, scene, done) -> {
                view.showView("graph");
                view.createCardAt(0, 0, 400, 300, LevelEditor.NEW_SHAPE + "video");
                waitFor(() -> field(scene) != null, () -> {
                    TextField field = field(scene);
                    expect(field.getText().isEmpty(), "the field starts empty, not with a name");
                    expect(!field.getPromptText().isEmpty(), "the field asks for the link");
                    expect(track.cards().size() == 2, "the card is there while the link is typed");
                    field.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED, "", "",
                            javafx.scene.input.KeyCode.ESCAPE, false, false, false, false));
                    waitFor(() -> track.cards().size() == 1, () -> {
                        // Not a link: the card goes away too.
                        view.createCardAt(0, 0, 400, 300, LevelEditor.NEW_SHAPE + "video");
                        waitFor(() -> field(scene) != null, () -> {
                            field(scene).setText("não é um link");
                            field(scene).fireEvent(new javafx.event.ActionEvent());
                            waitFor(() -> track.cards().size() == 1, () -> {
                                expect(track.cards().getFirst().title().equals("Primeiro"), "the other card stays");
                                done.complete(null);
                            }, done, "the card with no link stayed");
                        }, done, "no field for the second link");
                    }, done, "Esc left the empty Vídeo");
                }, done, "no field for the link");
            });
        }
    }

    @Test
    void addingPutsTheKeyboardInTheField() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card open = editor.createCard("Aberto", null);
            Card other = editor.createCard("Outro", null);
            run(track, vault, (view, scene, done) -> {
                view.showView("graph");
                view.openCard(open.id());
                // The editor is open on another card: Adicionar › Tarefa moves it and focuses the field.
                view.addToCard(other.id(), "tasks");
                waitFor(() -> focused(scene, "tasks-field"), () -> {
                    view.addToCard(other.id(), "bibliography");
                    waitFor(() -> focused(scene, "bibliography-field"), () -> {
                        view.addToCard(open.id(), "videos");
                        waitFor(() -> focused(scene, "videos-field"), () -> {
                            view.addToCard(open.id(), "dates");
                            // Data opens the calendar for the day, in place of "+ Adicionar data".
                            waitFor(() -> scene.lookup("#dates-new") != null, () -> {
                                ((javafx.scene.control.DatePicker) scene.lookup("#dates-new")).hide();
                                done.complete(null);
                            }, done, "Data did not open the calendar for the day");
                        }, done, "Vídeo did not focus its field");
                    }, done, "Bibliografia did not focus its field");
                }, done, "Tarefa did not focus its field");
            });
        }
    }

    private interface Body {
        void run(MainView view, Scene scene, CompletableFuture<Void> done) throws Exception;
    }

    private static void run(Track track, Vault vault, Body body) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        Platform.runLater(() -> {
            try {
                MainView view = new MainView(vault);
                Scene scene = new Scene(view, 1200, 800);
                scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                javafx.stage.Stage stage = new javafx.stage.Stage();
                stage.setScene(scene);
                stage.show();
                done.whenComplete((ok, error) -> Platform.runLater(stage::close));
                // The window's first focus (on the first button, Nova trilha) comes once it is shown:
                // the steps start after it, as a person's clicks would.
                javafx.animation.PauseTransition settle = new javafx.animation.PauseTransition(javafx.util.Duration.millis(500));
                settle.setOnFinished(e -> {
                    try {
                        body.run(view, scene, done);
                    } catch (Throwable error) {
                        done.completeExceptionally(error);
                    }
                });
                settle.play();
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(60, TimeUnit.SECONDS);
    }

    private static boolean focused(Scene scene, String id) {
        Node owner = scene.getFocusOwner();
        return owner != null && id.equals(owner.getId());
    }

    private static TextField field(Scene scene) {
        for (Node node : scene.getRoot().lookupAll(".rename-field")) {
            if (node instanceof TextField field && field.isVisible() && field.getScene() != null) {
                return field;
            }
        }
        return null;
    }

    private static void expect(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    private interface Step {
        void run() throws Exception;
    }

    private static void waitFor(BooleanSupplier ready, Step then, CompletableFuture<Void> done, String failure) {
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
                    done.completeExceptionally(new AssertionError(failure));
                }
            }
        };
        timer.start();
    }
}
