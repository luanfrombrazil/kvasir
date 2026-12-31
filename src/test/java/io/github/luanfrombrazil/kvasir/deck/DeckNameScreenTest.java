package io.github.luanfrombrazil.kvasir.deck;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Novo baralho in a window, where the keys really leave the field (N-39): a name half typed, then
 * a click elsewhere or the list drawn again, is no deck; Enter is.
 * Only runs with: mvn test -Dcapture=true -Dtest=DeckNameScreenTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class DeckNameScreenTest {

    private static final List<DeckListView.Row> ROWS = List.of(
            new DeckListView.Row("a", "Cálculo", "#3574f0", "Cálculo", 5, 2, 12, List.of()));

    @Test
    void onlyEnterMakesADeckOfTheNameTyped() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        List<String> created = new ArrayList<>();
        DeckListView[] view = new DeckListView[1];
        Stage[] stage = new Stage[1];
        on(() -> {
            view[0] = new DeckListView();
            view[0].setActions(new DeckListView.Actions() {
                @Override
                public void create(String name) {
                    created.add(name);
                }

                @Override
                public void studyAll(List<String> deckIds) {
                }
            });
            Scene scene = new Scene(view[0], 1000, 600);
            scene.getStylesheets().add(DeckListView.class.getResource(
                    "/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
            stage[0] = new Stage();
            stage[0].setScene(scene);
            stage[0].show();
            view[0].show(ROWS);
            view[0].startNaming();
        });
        try {
            // A click elsewhere: the keys go to the search.
            on(() -> {
                TextField name = (TextField) view[0].lookup(".deck-name-field");
                assertTrue(name.isFocused(), "the name field has the keys");
                name.setText("Fís");
                view[0].lookupAll(".text-field").stream().filter(f -> f != name).findFirst().orElseThrow().requestFocus();
            });
            on(() -> assertEquals(List.of(), created, "a click elsewhere made a deck of a half name"));
            // The list drawn again while the name is typed.
            on(view[0]::startNaming);
            on(() -> {
                ((TextField) view[0].lookup(".deck-name-field")).setText("Quím");
                view[0].show(ROWS);
            });
            on(() -> assertEquals(List.of(), created, "drawing the list again made a deck of a half name"));
            // Enter.
            on(view[0]::startNaming);
            on(() -> {
                TextField name = (TextField) view[0].lookup(".deck-name-field");
                name.setText("Física");
                name.fireEvent(new javafx.event.ActionEvent());
            });
            on(() -> assertEquals(List.of("Física"), created));
        } finally {
            on(() -> stage[0].close());
        }
    }

    private interface Step {
        void run() throws Exception;
    }

    /** Runs the step on the screen's thread, after what the last one left for later. */
    private static void on(Step step) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> Platform.runLater(() -> {
            try {
                step.run();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        }));
        done.get(30, TimeUnit.SECONDS);
    }
}
