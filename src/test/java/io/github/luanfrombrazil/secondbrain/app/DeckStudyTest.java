package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.deck.DeckStore;
import io.github.luanfrombrazil.secondbrain.deck.Flashcard;
import io.github.luanfrombrazil.secondbrain.flashcard.Answer;
import io.github.luanfrombrazil.secondbrain.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Estudar a deck (R1 to R3): each answer is saved at once, and the end says the deck is up to date. */
class DeckStudyTest {

    @TempDir
    Path root;

    @Test
    void studyingADeckSavesEachAnswerAndEndsUpToDate() throws Exception {
        try (Vault vault = Vault.open(root)) {
            vault.createTrack("Cálculo");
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
                    Scene scene = new Scene(view, 1200, 800);
                    scene.getStylesheets().add(MainView.class.getResource("secondbrain.css").toExternalForm());
                    view.createDeck("Fórmulas");
                    var deck = view.decks().getFirst();
                    Flashcard card = new Flashcard();
                    card.setFront("Derivada de sen(x)");
                    card.setBack("cos(x)");
                    deck.flashcards().add(card);
                    view.startStudy(List.of(deck.id()));
                    var study = view.studyView();
                    assertTrue(texts(study).contains("1 de 1 hoje"));
                    press(study, KeyCode.SPACE);
                    press(study, KeyCode.DIGIT4);
                    assertEquals(1, card.history().size());
                    assertEquals(Answer.EASY, card.history().getFirst().answer());
                    var saved = new DeckStore(root).load().getFirst().flashcards().getFirst();
                    assertEquals(1, saved.history().size(), "saved at once");
                    assertTrue(texts(study).contains("Fórmulas em dia"));
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(30, TimeUnit.SECONDS);
        }
    }

    private static void press(javafx.scene.Node node, KeyCode code) {
        node.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static List<String> texts(javafx.scene.Node root) {
        root.applyCss();
        return root.lookupAll(".label").stream().filter(Label.class::isInstance).map(n -> ((Label) n).getText())
                .toList();
    }
}
